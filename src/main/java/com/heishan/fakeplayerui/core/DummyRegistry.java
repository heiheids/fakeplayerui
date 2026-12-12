package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.net.Net;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 假人注册表（服务端）：跟踪本模组创建的假人，并把 GUI 意图逐 tick 应用上去。
 *
 * <p>只登记经 {@link FakePlayerBackend} 创建的假人；玩家手动生成的实体不在册。
 * tick 循环内所有逻辑包 try/catch，单个假人异常不影响其它假人与服务器。
 */
public final class DummyRegistry {

    private static final Map<UUID, DummyState> STATES = new ConcurrentHashMap<>();

    /** tickcheck 诊断日志节流戳。 */
    private static long lastTickCheck;
    /** 手动 tick 前后 y 探针节流戳。 */
    private static long lastTickProbe;

    /** 本会话是否曾登记过假人（退出时区分「真删空」与「关机误清空」）。 */
    private static boolean everTracked;
    /** 用户是否主动删空过（只有主动删空才允许写空文件）。 */
    private static boolean clearedEmpty;

    /** 是否本模组登记的假人（注册表键即假人 UUID）。 */
    public static boolean isDummy(UUID id) {
        return STATES.containsKey(id);
    }

    public static boolean everTracked() {
        return everTracked;
    }

    public static boolean clearedEmpty() {
        return clearedEmpty;
    }

    /** 用户删空注册表时调用：允许退出保存写空。 */
    public static void markClearedEmpty() {
        clearedEmpty = true;
    }

    private DummyRegistry() {
    }

    /** 游戏总线入口（ServerTickEvent.Post）：驱动注册表循环。 */
    public static void serverTick(net.minecraft.server.MinecraftServer server) {
        tick(server);
    }

    /** 登记一个新假人。 */
    public static void track(ServerPlayer player) {
        STATES.put(player.getUUID(), new DummyState(player.getUUID()));
        everTracked = true;
        // 花名册登记/刷新（在线，按名字稳定键合并）
        DummyRoster.ensureOnline(player);
        FakePlayerUI.LOG.info("[fakeplayerui] track {} ({}), registry size={}",
                player.getGameProfile().name(), player.getUUID(), STATES.size());
        Net.syncDummyList();
    }

    /** 注销假人（假人死亡/被移除时）。 */
    public static void untrack(UUID id) {
        if (STATES.remove(id) != null) {
            // 背包会话安全网：界面还开着时把光标物品归还玩家
            DummyInvOps.close(id);
            DummyCare.forget(id);
            DummyFishing.forget(id);
            FakePlayerUI.LOG.info("[fakeplayerui] untrack {}, registry size={}", id, STATES.size());
            Net.syncDummyList();
        }
    }

    public static DummyState get(UUID id) {
        return STATES.get(id);
    }

    public static Collection<DummyState> all() {
        return Collections.unmodifiableCollection(STATES.values());
    }

    /** 判断某玩家是否是本模组在册假人。 */
    public static boolean isDummy(ServerPlayer player) {
        return STATES.containsKey(player.getUUID());
    }

    /**
     * 每服务端 tick：把在册假人的持续意图应用到实体。
     * 实体已不在玩家列表 → 自动注销并同步客户端。
     */
    private static void tick(MinecraftServer server) {
        ServerAccess.capture(server);
        // 周期增量保存（每 5 秒）：退出流程里玩家会先被移除，
        // 只靠 STOPPING 时机保存会写空，故运行中定期落盘（不再仅限自动登录开启）。
        // 5 秒窗口同时兜底崩溃/强退进程等非正常退出场景（正常退出由 STOPPING 直接保存）。
        if (!STATES.isEmpty() && server.getTickCount() % 100 == 0) {
            DummyPersistence.save(server);
        }
        DummyScanner.tick(server);
        // 周期同步：控制页顶部血量/饱食度与按钮状态每秒刷新（在册假人才需要）
        if (!STATES.isEmpty() && server.getTickCount() % 20 == 0) {
            Net.syncDummyList();
        }
        for (Map.Entry<UUID, DummyState> entry : STATES.entrySet()) {
            UUID id = entry.getKey();
            DummyState state = entry.getValue();
            try {
                ServerPlayer player = ServerAccess.player(id);
                if (player == null) {
                    STATES.remove(id);
                    FakePlayerUI.LOG.info("[fakeplayerui] dummy vanished, registry size={}",
                            STATES.size());
                    Net.syncDummyList();
                    continue;
                }
                // 节流诊断：每 5 秒一条 tick 状态（定位拾取/跳跃不生效问题）
                long nowMs = System.currentTimeMillis();
                if (nowMs - lastTickCheck > 5000) {
                    lastTickCheck = nowMs;
                    FakePlayerUI.LOG.info(
                            "[fakeplayerui] tickcheck {} removed={} onGround={} y={} xz={}/{} rot={}/{} inv={} gm={} flying={}",
                            player.getGameProfile().name(), player.isRemoved(),
                            player.onGround(), player.getY(),
                            player.getX(), player.getZ(),
                            player.getYRot(), player.getXRot(),
                            player.getInventory().getContainerSize(),
                            player.gameMode.getGameModeForPlayer(),
                            player.getAbilities().flying);
                }
                // —— 复刻 carpet EntityPlayerMPFake 的 tick 驱动序列（根因修复）——
                // 对比 carpet 源码与原版字节码的结论：ServerPlayer.tick() 只做服务端记账
                // （容器广播/冷却/进度触发），物理（重力/行走/跳跃）全部在 doTick() →
                // Player.tick → aiStep → travel 里。真实玩家的 doTick 由
                // ServerGamePacketListenerImpl.tick() 驱动；假人的哑连接不被服务端驱动，
                // 所以必须像 carpet 那样手动调（carpet：super.tick() + doTick()）。
                // 此前只调 player.tick()，travel 从未执行 → y 永远不变、跳跃无效。
                net.minecraft.world.entity.player.Input input = state.toInput();
                player.setLastClientInput(input);
                player.setShiftKeyDown(state.sneak());
                if (state.consumeJump()) {
                    player.jumpFromGround();
                    FakePlayerUI.LOG.info("[fakeplayerui] jump {} onGround={} y={}",
                            player.getGameProfile().name(), player.onGround(), player.getY());
                }
                if (BackendDetector.get() == null || !"carpet".equals(BackendDetector.get().id())) {
                    if (!player.isRemoved()) {
                        // 写入移动输入（符号同原版客户端 applyInput / getLastClientMoveIntent）：
                        // xxa 左+1/右-1，zza 前+1/后-1；travel 经 moveRelative 消费这两字段
                        player.xxa = (input.left() ? 1.0F : 0.0F) - (input.right() ? 1.0F : 0.0F);
                        player.zza = (input.forward() ? 1.0F : 0.0F) - (input.backward() ? 1.0F : 0.0F);
                        // 手部优先拾取：主手 → 副手 → 背包
                        pickupNearbyItems(player);
                        double yBefore = player.getY();
                        player.tick();    // 服务端记账（同 carpet 的 super.tick()）
                        player.doTick();  // 物理：重力/行走/跳跃（同 carpet 的 doTick()）
                        // carpet 同款位置重同步：让跟踪中的客户端看到假人移动
                        if (player.level() instanceof ServerLevel serverLevel) {
                            serverLevel.getChunkSource().move(player);
                        }
                        // 护理循环：每秒一次（补货/防损坏/替换，主副手）
                        if (server.getTickCount() % 20 == 0) {
                            DummyCare.tickBoth(player);
                            // 背包界面周期同步：护理/拾取等界面外变化实时刷新
                            DummyInvOps.syncOpen(id);
                        }
                        long nowD = System.currentTimeMillis();
                        if (nowD - lastTickProbe > 5000) {
                            lastTickProbe = nowD;
                            FakePlayerUI.LOG.info(
                                    "[fakeplayerui] manual tick {} y {} -> {}",
                                    player.getGameProfile().name(), yBefore, player.getY());
                        }
                    }
                }
                // carpet 假人忽略原版输入通道，需走 carpet ActionPack（见接口注释）
                var backend = BackendDetector.get();
                if (backend != null) {
                    backend.applyMovement(server, player, state);
                }
                ClickActions.tick(player, state);
                // 自动钓鱼：独立开关，与点击动作互不干扰
                if (state.fishing()) {
                    DummyFishing.tick(player, state);
                }
            } catch (Throwable t) {
                // 铁律：诊断/驱动代码出 bug 的代价不能是玩家退出游戏
                FakePlayerUI.LOG.warn("dummy tick error for {}: {}", id, t.toString());
            }
        }
    }

    /**
     * 手部优先拾取（替代原版 {@code ItemEntity.playerTouch} 的「只进背包」行为）：
     * 空主手优先装入 → 空副手 → 最后合并进背包。
     *
     * <p>尊重拾取延迟（{@code hasPickUpDelay}，掉落物自身 tick 会递减）；
     * 装不下的部分留在原地，下个 tick 再试。范围同原版碰撞拾取略大（2x1x2）。
     */
    private static void pickupNearbyItems(ServerPlayer player) {
        var items = player.level().getEntities(player,
                player.getBoundingBox().inflate(2.0D, 1.0D, 2.0D),
                e -> e instanceof net.minecraft.world.entity.item.ItemEntity);
        for (net.minecraft.world.entity.Entity e : items) {
            net.minecraft.world.entity.item.ItemEntity item =
                    (net.minecraft.world.entity.item.ItemEntity) e;
            if (item.isRemoved() || item.hasPickUpDelay()) {
                continue;
            }
            net.minecraft.world.item.ItemStack stack = item.getItem();
            if (stack.isEmpty()) {
                item.discard();
                continue;
            }
            net.minecraft.world.item.ItemStack remainder = stack.copy();
            // 1) 空主手优先 2) 空副手
            if (player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND).isEmpty()) {
                player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, remainder);
                remainder = net.minecraft.world.item.ItemStack.EMPTY;
            } else if (player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND).isEmpty()) {
                player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, remainder);
                remainder = net.minecraft.world.item.ItemStack.EMPTY;
            }
            // 3) 最后进背包：add 会就地修改 remainder（装不下的留在 remainder 里）
            if (!remainder.isEmpty()) {
                player.getInventory().add(remainder);
            }
            if (remainder.isEmpty()) {
                item.discard();
            } else {
                item.setItem(remainder); // 部分拾取：剩余留在原地
            }
        }
    }
}