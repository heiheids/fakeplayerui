package com.heishan.fakeplayerui.net;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.core.BackendDetector;
import com.heishan.fakeplayerui.core.ClickActions;
import com.heishan.fakeplayerui.core.DummyActions;
import com.heishan.fakeplayerui.core.DummyFishing;
import com.heishan.fakeplayerui.core.DummyInvOps;
import com.heishan.fakeplayerui.core.DummyPersistence;
import com.heishan.fakeplayerui.core.DummyRoster;
import com.heishan.fakeplayerui.core.DummyRegistry;
import com.heishan.fakeplayerui.core.DummyState;
import com.heishan.fakeplayerui.core.ServerAccess;
import com.heishan.fakeplayerui.net.Payloads.CareSetup;
import com.heishan.fakeplayerui.net.Payloads.ClickSetup;
import com.heishan.fakeplayerui.net.Payloads.Teleport;
import com.heishan.fakeplayerui.net.Payloads.CreateDummy;
import com.heishan.fakeplayerui.net.Payloads.DespawnDummy;
import com.heishan.fakeplayerui.net.Payloads.DoAction;
import com.heishan.fakeplayerui.net.Payloads.DummyInfo;
import com.heishan.fakeplayerui.net.Payloads.DummyInvClick;
import com.heishan.fakeplayerui.net.Payloads.DummyInvData;
import com.heishan.fakeplayerui.net.Payloads.DummyList;
import com.heishan.fakeplayerui.net.Payloads.MoveDummy;
import com.heishan.fakeplayerui.net.Payloads.OpenDummyInv;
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
import java.util.UUID;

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
    /** 相对俯仰（arg = 带符号度数，抬头为负、低头为正，服务端夹到 [-90,90]）。 */
    public static final int ACT_PITCH_BY = 18;
    /** 自动钓鱼开关（单按钮切换，服务端权威）。 */
    public static final int ACT_FISH_TOGGLE = 19;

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
        PayloadTypeRegistry.serverboundPlay().register(OpenDummyInv.TYPE, OpenDummyInv.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DummyInvClick.TYPE, DummyInvClick.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CareSetup.TYPE, CareSetup.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DummyList.TYPE, DummyList.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DummyInvData.TYPE, DummyInvData.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(CreateDummy.TYPE, Net::onCreate);
        ServerPlayNetworking.registerGlobalReceiver(DespawnDummy.TYPE, Net::onDespawn);
        ServerPlayNetworking.registerGlobalReceiver(MoveDummy.TYPE, Net::onMove);
        ServerPlayNetworking.registerGlobalReceiver(DoAction.TYPE, Net::onAction);
        ServerPlayNetworking.registerGlobalReceiver(Teleport.TYPE, Net::onTeleport);
        ServerPlayNetworking.registerGlobalReceiver(ClickSetup.TYPE, Net::onClickSetup);
        ServerPlayNetworking.registerGlobalReceiver(OpenDummyInv.TYPE, Net::onOpenDummyInv);
        ServerPlayNetworking.registerGlobalReceiver(DummyInvClick.TYPE, Net::onDummyInvClick);
        ServerPlayNetworking.registerGlobalReceiver(CareSetup.TYPE, Net::onCareSetup);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                ServerPlayNetworking.send(handler.getPlayer(), buildList()));

        ClientPlayNetworking.registerGlobalReceiver(DummyList.TYPE, (payload, context) ->
                context.client().execute(() -> ClientDummyCache.set(payload)));
        ClientPlayNetworking.registerGlobalReceiver(DummyInvData.TYPE, (payload, context) ->
                context.client().execute(() -> DummyInvClientState.set(payload)));
    }

    // ================= 服务端：意图处理 =================

    private static void onCreate(CreateDummy payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer executor = ctx.player();
        if (!(executor.level() instanceof ServerLevel level)) {
            return;
        }
        String name = sanitizeName(payload.name());
        // Summoned mode follows the summoner's current game mode (server-authoritative: the client cannot read its own
        // game mode; the gamemode field in the payload is only a protocol placeholder and no longer participates in the decision)
        GameType gamemode = executor.gameMode.getGameModeForPlayer();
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
        UUID entityId = DummyRoster.entityIdOf(payload.id());
        ServerPlayer player = entityId == null ? null : ServerAccess.player(entityId);
        // 删除 = 花名册条目一并移除；离线残条目（无实体）也要能删
        if (player != null && DummyRegistry.isDummy(player)) {
            var backend = BackendDetector.get();
            if (backend != null) {
                backend.despawn(ctx.server(), player);
            }
            DummyRegistry.untrack(payload.id());
        }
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
        UUID entityId = DummyRoster.entityIdOf(id);
        ServerPlayer player = entityId == null ? null : ServerAccess.player(entityId);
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
                            // 恢复下线前捕获的背包
                            DummyPersistence.applyInventory(d, entry.inventoryB64);
                            FakePlayerUI.LOG.info("[fakeplayerui] roster after online: {}",
                                    DummyRoster.ids());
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
                            player.gameMode.getGameModeForPlayer().ordinal());
                    // 必须在 despawn 之前捕获背包（之后实体不在，save 捕获不到）
                    entry.inventoryB64 = DummyPersistence.captureInventory(player);
                    var backend = BackendDetector.get();
                    if (backend != null) {
                        backend.despawn(server, player);
                    }
                    if (entityId != null) {
                        DummyRegistry.untrack(entityId);
                    }
                }
                DummyRoster.setOffline(id);
                FakePlayerUI.LOG.info("[fakeplayerui] roster offline {}", entry.name);
            }
            case ACT_KILL -> {
                if (player != null) {
                    // player.kill() 对哑连接假人不生效：死亡流程走不完，实体滞留
                    // 玩家列表，之后「上线」被同名检查拦截且旧实体不消失。
                    // 统一走 backend.despawn（移出列表+discard），与「下线」同路径；
                    // 先刷新坐标快照并捕获背包，保证之后可再次上线原样召回
                    DummyRoster.ensureOnline(entry.id, entry.name, entry.dimension,
                            player.getX(), player.getY(), player.getZ(),
                            player.getYRot(), player.getXRot(),
                            player.gameMode.getGameModeForPlayer().ordinal());
                    entry.inventoryB64 = DummyPersistence.captureInventory(player);
                    var backend = BackendDetector.get();
                    if (backend != null) {
                        backend.despawn(server, player);
                    }
                    if (entityId != null) {
                        DummyRegistry.untrack(entityId);
                    }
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
        UUID entityId = DummyRoster.entityIdOf(payload.id());
        DummyState state = entityId == null ? null : DummyRegistry.get(entityId);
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
        // 载荷里的 id 是花名册稳定 ID：映射到当前实体 UUID 再查实体/状态
        UUID entityId = DummyRoster.entityIdOf(payload.id());
        if (entityId == null) {
            return;
        }
        ServerPlayer dummy = ServerAccess.player(entityId);
        if (dummy == null || !DummyRegistry.isDummy(dummy)) {
            return;
        }
        DummyState state = DummyRegistry.get(entityId);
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
                    // 立即同步：开始按钮按下态即时更新
                    syncDummyList();
                }
            }
            case ACT_CLICK_STOP -> {
                FakePlayerUI.LOG.info("[fakeplayerui] act stop recv state={}",
                        state == null ? "null" : dummy.getGameProfile().name());
                if (state != null) {
                    state.stopClicking();
                    FakePlayerUI.LOG.info("[fakeplayerui] click stop {}",
                            dummy.getGameProfile().name());
                    ClickActions.stopAll(dummy, state);
                    // 立即同步：开始按钮恢复未按下态
                    syncDummyList();
                }
            }
            case ACT_FISH_TOGGLE -> {
                // 自动钓鱼开关：单按钮切换，全部逻辑在服务端
                if (state != null) {
                    DummyFishing.toggle(dummy, state);
                    // 立即同步：按钮字样即时切换
                    syncDummyList();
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
            case ACT_PITCH_BY -> {
                DummyActions.pitchBy(dummy, (float) payload.arg());
                fb(ctx, "key.fakeplayerui.fb.pitch", dummy.getGameProfile().name());
            }
            case ACT_GAMEMODE -> {
                DummyActions.setGamemode(dummy, payload.arg());
                fb(ctx, "key.fakeplayerui.fb.gamemode", dummy.getGameProfile().name());
                // 立即同步：控制页的游戏模式按钮按下态即时更新
                syncDummyList();
            }
            case ACT_CLEAR_INV -> DummyActions.clearInventory(dummy);
            default -> FakePlayerUI.LOG.warn("unknown dummy action kind {}", payload.kind());
        }
    }

    /** 左右键执行配置：勾选 + 方式 + 间隔毫秒。 */
    private static void onClickSetup(ClickSetup payload, ServerPlayNetworking.Context ctx) {
        UUID entityId = DummyRoster.entityIdOf(payload.id());
        DummyState state = entityId == null ? null : DummyRegistry.get(entityId);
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
        state.setLeftTicks(payload.leftTicks());
        state.setRightMode(payload.rightMode());
        state.setRightTicks(payload.rightTicks());
    }

    /** 打开/关闭假人背包：打开时记录打开者并推送全量内容，关闭时光标物品归还。 */
    private static void onOpenDummyInv(OpenDummyInv payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer player = ctx.player();
        ServerPlayer dummy = ServerAccess.player(payload.entityId());
        if (player == null || dummy == null || !DummyRegistry.isDummy(dummy)) {
            return;
        }
        if (payload.open()) {
            DummyInvOps.open(payload.entityId(), player);
        } else {
            DummyInvOps.close(payload.entityId());
        }
    }

    /** 假人背包槽位点击意图：服务端权威执行后回推全量内容。 */
    private static void onDummyInvClick(DummyInvClick payload, ServerPlayNetworking.Context ctx) {
        if (ctx.player() == null) {
            return;
        }
        DummyInvOps.click(payload.entityId(), payload.section(), payload.slot(),
                payload.button(), payload.shift());
    }

    /** 护理开关切换：写入花名册条目、持久化并立即同步客户端显示。 */
    private static void onCareSetup(CareSetup payload, ServerPlayNetworking.Context ctx) {
        DummyRoster.Entry e = DummyRoster.get(payload.id());
        if (e == null) {
            return;
        }
        e.careRestock = payload.restock();
        e.careProtect = payload.protect();
        e.careReplace = payload.replace();
        if (ctx.server() != null) {
            DummyPersistence.save(ctx.server());
        }
        syncDummyList();
    }

    /** 传送移动：方向步进 或 维度+坐标。 */
    private static void onTeleport(Teleport payload, ServerPlayNetworking.Context ctx) {
        UUID entityId = DummyRoster.entityIdOf(payload.id());
        ServerPlayer dummy = entityId == null ? null : ServerAccess.player(entityId);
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

    /** 饱食度满值（原版常量；此版本 FoodData 未提供满值 getter）。 */
    private static final int MAX_FOOD_LEVEL = 20;

    private static DummyList buildList() {
        // 列表来自花名册：在线 + 下线条目都展示
        List<DummyInfo> infos = new ArrayList<>();
        for (DummyRoster.Entry e : DummyRoster.all()) {
            infos.add(toInfo(e));
        }
        return new DummyList(infos, BackendDetector.describe());
    }

    /**
     * 花名册条目 → 同步载荷。
     * 在线时从实体取实时值（血量/饱食度/游戏模式/左右键运行态），
     * 离线或实体已不在时给零值占位。
     */
    private static DummyInfo toInfo(DummyRoster.Entry e) {
        ServerPlayer player = e.entityId == null ? null : ServerAccess.player(e.entityId);
        if (!e.online || player == null) {
            return new DummyInfo(e.id, e.name, e.dimension, e.gamemode, false,
                    0.0F, 0.0F, 0, 0, false, e.entityId,
                    e.careRestock, e.careProtect, e.careReplace, false);
        }
        DummyState state = DummyRegistry.get(player.getUUID());
        var foodData = player.getFoodData();
        return new DummyInfo(e.id, e.name, e.dimension,
                player.gameMode.getGameModeForPlayer().ordinal(), true,
                player.getHealth(), player.getMaxHealth(),
                foodData.getFoodLevel(), MAX_FOOD_LEVEL,
                state != null && state.clickRunning(), e.entityId,
                e.careRestock, e.careProtect, e.careReplace,
                state != null && state.fishing());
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




