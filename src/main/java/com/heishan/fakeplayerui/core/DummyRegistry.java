package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.net.Net;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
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

    /** 本会话是否曾登记过假人（退出时区分「真删空」与「关机误清空」）。 */
    private static boolean everTracked;
    /** 用户是否主动删空过（只有主动删空才允许写空文件）。 */
    private static boolean clearedEmpty;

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

    /** 在服务端初始化阶段调用一次，挂接 tick。 */
    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(DummyRegistry::tick);
    }

    /** 登记一个新假人。 */
    public static void track(ServerPlayer player) {
        STATES.put(player.getUUID(), new DummyState(player.getUUID()));
        everTracked = true;
        // 花名册登记/刷新（在线）
        DummyRoster.fromPlayer(player);
        FakePlayerUI.LOG.info("[fakeplayerui] track {} ({}), registry size={}",
                player.getGameProfile().name(), player.getUUID(), STATES.size());
        Net.syncDummyList();
    }

    /** 注销假人（假人死亡/被移除时）。 */
    public static void untrack(UUID id) {
        if (STATES.remove(id) != null) {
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
        // 自动登录开启时周期增量保存：退出流程里玩家会先被移除，
        // 只靠 STOPPING 时机保存会写空，故运行中定期落盘
        if (com.heishan.fakeplayerui.config.UiConfig.dummyAutoLogin()
                && !STATES.isEmpty() && server.getTickCount() % 200 == 0) {
            DummyPersistence.save(server);
        }
        DummyScanner.tick(server);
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
                player.setLastClientInput(state.toInput());
                player.setShiftKeyDown(state.sneak());
                if (state.consumeJump()) {
                    player.jumpFromGround();
                }
                // carpet 假人忽略原版输入通道，需走 carpet ActionPack（见接口注释）
                var backend = BackendDetector.get();
                if (backend != null) {
                    backend.applyMovement(server, player, state);
                }
                ClickActions.tick(player, state);
            } catch (Throwable t) {
                // 铁律：诊断/驱动代码出 bug 的代价不能是玩家退出游戏
                FakePlayerUI.LOG.warn("dummy tick error for {}: {}", id, t.toString());
            }
        }
    }
}