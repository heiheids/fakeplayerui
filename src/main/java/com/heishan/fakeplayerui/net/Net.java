package com.heishan.fakeplayerui.net;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.core.BackendDetector;
import com.heishan.fakeplayerui.core.ClickActions;
import com.heishan.fakeplayerui.core.DummyActions;
import com.heishan.fakeplayerui.core.DummyPersistence;
import com.heishan.fakeplayerui.core.DummyRoster;
import com.heishan.fakeplayerui.core.DummyRegistry;
import com.heishan.fakeplayerui.core.DummyState;
import com.heishan.fakeplayerui.core.ServerAccess;
import com.heishan.fakeplayerui.net.Payloads.ClickSetup;
import com.heishan.fakeplayerui.net.Payloads.Teleport;
import com.heishan.fakeplayerui.net.Payloads.CreateDummy;
import com.heishan.fakeplayerui.net.Payloads.DespawnDummy;
import com.heishan.fakeplayerui.net.Payloads.DoAction;
import com.heishan.fakeplayerui.net.Payloads.DummyInfo;
import com.heishan.fakeplayerui.net.Payloads.DummyList;
import com.heishan.fakeplayerui.net.Payloads.MoveDummy;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 网络层：载荷注册、服务端意图处理、客户端列表缓存同步。
 *
 * <p>设计原则：客户端只发「意图」，一切实体操作在服务端执行；
 * 客户端界面展示的假人列表完全由服务端推送（{@link DummyList}）。
 */
public final class Net {

    /** 动作种类编号（与客户端 DummyActionKind 一一对应，改这里必须同步改那边）。 */
    public static final int ACT_JUMP = 0;
    public static final int ACT_ATTACK = 1;
    public static final int ACT_DROP_ONE = 2;
    public static final int ACT_DROP_STACK = 3;
    public static final int ACT_SWAP_HANDS = 4;
    public static final int ACT_HOTBAR = 5;
    public static final int ACT_TURN = 6;
    public static final int ACT_TELEPORT_TO_EXECUTOR = 7;
    /** 右键单次（carpet USE 的单次版：射线命中实体/方块/手持使用）。 */
    public static final int ACT_USE_ONCE = 8;
    /** 开始执行左右键（按方式：按住/单次/间隔）。 */
    public static final int ACT_CLICK_START = 9;
    /** 停止执行左右键。 */
    public static final int ACT_CLICK_STOP = 10;
    /** 面向指定正方向（arg = 目标 yaw）。 */
    public static final int ACT_FACE = 11;
    /** 相对转身（arg = 带符号度数，左转为负）。 */
    public static final int ACT_TURN_BY = 12;
    /** 切换游戏模式（arg = 0 生存 / 1 创造 / 2 旁观）。 */
    public static final int ACT_GAMEMODE = 13;
    /** 清空背包：所有物品丢出。 */
    public static final int ACT_CLEAR_INV = 14;
    /** 上线：按花名册坐标召回下线假人。 */
    public static final int ACT_ONLINE = 15;
    /** 下线：移除实体但保留花名册条目。 */
    public static final int ACT_OFFLINE = 16;
    /** 杀死假人：实体死亡并下线（保留花名册条目）。 */
    public static final int ACT_KILL = 17;

    private Net() {
    }

    /** 在公共入口调用一次；服务端与客户端各自注册自己需要的收发器。 */
    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(CreateDummy.TYPE, CreateDummy.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DespawnDummy.TYPE, DespawnDummy.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(MoveDummy.TYPE, MoveDummy.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DoAction.TYPE, DoAction.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Teleport.TYPE, Teleport.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ClickSetup.TYPE, ClickSetup.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DummyList.TYPE, DummyList.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(CreateDummy.TYPE, Net::onCreate);
        ServerPlayNetworking.registerGlobalReceiver(DespawnDummy.TYPE, Net::onDespawn);
        ServerPlayNetworking.registerGlobalReceiver(MoveDummy.TYPE, Net::onMove);
        ServerPlayNetworking.registerGlobalReceiver(DoAction.TYPE, Net::onAction);
        ServerPlayNetworking.registerGlobalReceiver(Teleport.TYPE, Net::onTeleport);
        ServerPlayNetworking.registerGlobalReceiver(ClickSetup.TYPE, Net::onClickSetup);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                ServerPlayNetworking.send(handler.getPlayer(), buildList()));

        ClientPlayNetworking.registerGlobalReceiver(DummyList.TYPE, (payload, context) ->
                context.client().execute(() -> ClientDummyCache.set(payload)));
    }

    // ================= 服务端：意图处理 =================

    private static void onCreate(CreateDummy payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer executor = ctx.player();
        if (!(executor.level() instanceof ServerLevel level)) {
            return;
        }
        String name = sanitizeName(payload.name());
        GameType gamemode = gameTypeOf(payload.gamemode());
        var backend = BackendDetector.get();
        if (backend == null) {
            return;
        }
        ServerPlayer dummy = backend.spawn(ctx.server(), level, name,
                new net.minecraft.world.phys.Vec3(payload.x(), payload.y(), payload.z()),
                payload.yaw(), payload.pitch(), gamemode, payload.op());
        if (dummy != null) {
            DummyRegistry.track(dummy);
        }
        syncDummyList();
    }

    private static void onDespawn(DespawnDummy payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer executor = ctx.player();
        ServerPlayer player = ServerAccess.player(payload.id());
        if (player == null || !DummyRegistry.isDummy(player)) {
            return;
        }
        var backend = BackendDetector.get();
        if (backend != null) {
            backend.despawn(ctx.server(), player);
        }
        DummyRegistry.untrack(payload.id());
        // 删除 = 花名册条目一并移除
        DummyRoster.remove(payload.id());
        DummyPersistence.save(ctx.server());
        syncDummyList();
    }

    /** 花名册动作：上线召回 / 下线保留 / 杀死下线。 */
    private static void handleRosterAction(net.minecraft.server.MinecraftServer server,
                                           java.util.UUID id, int kind) {
        DummyRoster.Entry entry = DummyRoster.get(id);
        if (entry == null) {
            return;
        }
        ServerPlayer player = ServerAccess.player(id);
        switch (kind) {
            case ACT_ONLINE -> {
                if (!entry.online) {
                    var backend = BackendDetector.get();
                    ServerLevel level = DummyPersistence.findLevel(server, entry.dimension);
                    if (backend != null && level != null
                            && server.getPlayerList().getPlayerByName(entry.name) == null) {
                        net.minecraft.world.level.GameType gm =
                                net.minecraft.world.level.GameType.values()[
                                        Math.max(0, Math.min(
                                                net.minecraft.world.level.GameType.values().length - 1,
                                                entry.gamemode))];
                        ServerPlayer d = backend.spawn(server, level, entry.name,
                                new net.minecraft.world.phys.Vec3(entry.x, entry.y, entry.z),
                                entry.yaw, entry.pitch, gm, false);
                        if (d != null) {
                            DummyRegistry.track(d);
                        }
                    }
                    DummyRoster.ensureOnline(entry.id, entry.name, entry.dimension,
                            entry.x, entry.y, entry.z, entry.yaw, entry.pitch, entry.gamemode);
                    FakePlayerUI.LOG.info("[fakeplayerui] roster online {}", entry.name);
                }
            }
            case ACT_OFFLINE -> {
                if (player != null) {
                    DummyRoster.ensureOnline(entry.id, entry.name, entry.dimension,
                            player.getX(), player.getY(), player.getZ(),
                            player.getYRot(), player.getXRot(),
                            player.gameMode.getGameModeForPlayer().getId());
                    var backend = BackendDetector.get();
                    if (backend != null) {
                        backend.despawn(server, player);
                    }
                    DummyRegistry.untrack(id);
                }
                DummyRoster.setOffline(id);
                FakePlayerUI.LOG.info("[fakeplayerui] roster offline {}", entry.name);
            }
            case ACT_KILL -> {
                if (player != null) {
                    player.kill((ServerLevel) player.level());
                    DummyRegistry.untrack(id);
                }
                DummyRoster.setOffline(id);
                FakePlayerUI.LOG.info("[fakeplayerui] roster kill {}", entry.name);
            }
            default -> {
            }
        }
        DummyPersistence.save(server);
        syncDummyList();
    }

    private static void onMove(MoveDummy payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer executor = ctx.player();
        DummyState state = DummyRegistry.get(payload.id());
        if (state == null) {
            FakePlayerUI.LOG.info("[fakeplayerui] move for untracked dummy {}", payload.id());
            return;
        }
        // 链路诊断：节流记录移动载荷到达与内容
        long now = System.currentTimeMillis();
        if (now - lastMoveLog > 1000) {
            lastMoveLog = now;
            FakePlayerUI.LOG.info(
                    "[fakeplayerui] onMove {} f={} b={} l={} r={} sk={} sp={}",
                    payload.id(), payload.forward(), payload.backward(), payload.left(),
                    payload.right(), payload.sneak(), payload.sprint());
        }
        state.setForward(payload.forward());
        state.setBackward(payload.backward());
        state.setLeft(payload.left());
        state.setRight(payload.right());
        state.setSneak(payload.sneak());
        state.setSprint(payload.sprint());
    }

    /** onMove 诊断日志节流戳。 */
    private static long lastMoveLog;

    private static void onAction(DoAction payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer executor = ctx.player();
        // 花名册动作（上线/下线/杀死）对离线条目也要生效，先于在册检查处理
        if (payload.kind() == ACT_ONLINE || payload.kind() == ACT_OFFLINE
                || payload.kind() == ACT_KILL) {
            handleRosterAction(ctx.server(), payload.id(), payload.kind());
            return;
        }
        ServerPlayer dummy = ServerAccess.player(payload.id());
        if (dummy == null || !DummyRegistry.isDummy(dummy)) {
            return;
        }
        DummyState state = DummyRegistry.get(payload.id());
        if (state != null && executor != null) {
            state.setExecutorId(executor.getUUID());
        }
        switch (payload.kind()) {
            case ACT_JUMP -> {
                if (state != null) {
                    state.requestJump();
                }
            }
            case ACT_ATTACK -> ClickActions.attackOnce(dummy);
            case ACT_USE_ONCE -> ClickActions.useOnce(dummy);
            case ACT_DROP_ONE -> DummyActions.dropHeldItem(dummy, false);
            case ACT_DROP_STACK -> DummyActions.dropHeldItem(dummy, true);
            case ACT_SWAP_HANDS -> DummyActions.swapHands(dummy);
            case ACT_HOTBAR -> DummyActions.selectHotbarSlot(dummy, payload.arg());
            case ACT_TURN -> DummyActions.turn(dummy, (float) payload.arg());
            case ACT_TELEPORT_TO_EXECUTOR -> {
                // 坐标+视角完全复制执行者（跨维度也走同一调用）
                dummy.teleportTo((ServerLevel) executor.level(),
                        executor.getX(), executor.getY(), executor.getZ(),
                        Set.of(), executor.getYRot(), executor.getXRot(), true);
            }
            case ACT_CLICK_START -> {
                if (state != null) {
                    state.startClicking();
                    FakePlayerUI.LOG.info(
                            "[fakeplayerui] click start {} leftOn={} lMode={} rightOn={} rMode={}",
                            dummy.getGameProfile().name(), state.leftOn(), state.leftMode(),
                            state.rightOn(), state.rightMode());
                    ClickActions.fireOnceSides(dummy, state);
                }
            }
            case ACT_CLICK_STOP -> {
                if (state != null) {
                    state.stopClicking();
                    FakePlayerUI.LOG.info("[fakeplayerui] click stop {}",
                            dummy.getGameProfile().name());
                    ClickActions.stopAll(dummy, state);
                }
            }
            case ACT_FACE -> {
                DummyActions.faceYaw(dummy, (float) payload.arg());
                fb(ctx, "key.fakeplayerui.fb.face", dummy.getGameProfile().name());
            }
            case ACT_TURN_BY -> {
                DummyActions.turnBy(dummy, (float) payload.arg());
                fb(ctx, "key.fakeplayerui.fb.turn", dummy.getGameProfile().name());
            }
            case ACT_GAMEMODE -> {
                DummyActions.setGamemode(dummy, payload.arg());
                fb(ctx, "key.fakeplayerui.fb.gamemode", dummy.getGameProfile().name());
            }
            case ACT_CLEAR_INV -> DummyActions.clearInventory(dummy);
            default -> FakePlayerUI.LOG.warn("unknown dummy action kind {}", payload.kind());
        }
    }

    /** 左右键执行配置：勾选 + 方式 + 间隔毫秒。 */
    private static void onClickSetup(ClickSetup payload, ServerPlayNetworking.Context ctx) {
        DummyState state = DummyRegistry.get(payload.id());
        if (state == null) {
            return;
        }
        ServerPlayer executor = ctx.player();
        if (executor != null) {
            state.setExecutorId(executor.getUUID());
        }
        state.setLeftOn(payload.leftOn());
        state.setRightOn(payload.rightOn());
        state.setLeftMode(payload.leftMode());
        state.setLeftMs(payload.leftMs());
        state.setRightMode(payload.rightMode());
        state.setRightMs(payload.rightMs());
    }

    /** 传送移动：方向步进 或 维度+坐标。 */
    private static void onTeleport(Teleport payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer dummy = ServerAccess.player(payload.id());
        if (dummy == null || !DummyRegistry.isDummy(dummy)) {
            return;
        }
        if (payload.mode() == 0) {
            DummyActions.tpStep(dummy, payload.dir(), payload.units());
            fb(ctx, "key.fakeplayerui.fb.tpstep", dummy.getGameProfile().name());
        } else {
            DummyActions.tpToDimension(dummy, payload.dimIndex(),
                    payload.x(), payload.y(), payload.z());
            fb(ctx, "key.fakeplayerui.fb.tpto", dummy.getGameProfile().name());
        }
    }

    /** 给执行者发一条系统反馈消息，便于在聊天栏确认操作生效。 */
    private static void fb(ServerPlayNetworking.Context ctx, String key, Object... args) {
        try {
            ctx.player().sendSystemMessage(
                    net.minecraft.network.chat.Component.translatable(key, args));
        } catch (Throwable ignored) {
        }
    }

    // ================= 同步 =================

    /** 向所有在线玩家推送当前假人列表。 */
    public static void syncDummyList() {
        DummyList list = buildList();
        for (ServerPlayer player : ServerAccess.onlinePlayers()) {
            ServerPlayNetworking.send(player, list);
        }
    }

    private static DummyList buildList() {
        // 列表来自花名册：在线 + 下线条目都展示
        List<DummyInfo> infos = new ArrayList<>();
        for (DummyRoster.Entry e : DummyRoster.all()) {
            infos.add(new DummyInfo(e.id, e.name, e.dimension, e.gamemode, e.online));
        }
        return new DummyList(infos, BackendDetector.describe());
    }


    /** 从玩家所在服务端关卡取服务器实例（26.3 无 player.server()）。 */
    private static net.minecraft.server.MinecraftServer serverOf(ServerPlayer player) {
        return ((ServerLevel) player.level()).getServer();
    }

    // ================= 工具 =================

    /** 名称清洗：去掉会破坏显示与指令的字符，限长。 */
    static String sanitizeName(String raw) {
        String cleaned = raw == null ? "" : raw.replaceAll("[^\\w\\u4e00-\\u9fa5 -]", "").trim();
        if (cleaned.isEmpty()) {
            cleaned = "Dummy" + System.currentTimeMillis() % 10000;
        }
        return cleaned.length() > 15 ? cleaned.substring(0, 15) : cleaned;
    }

    /** 序号转游戏模式，越界回退生存。 */
    static GameType gameTypeOf(int ordinal) {
        GameType[] values = GameType.values();
        if (ordinal < 0 || ordinal >= values.length) {
            return GameType.SURVIVAL;
        }
        return values[ordinal];
    }
}




