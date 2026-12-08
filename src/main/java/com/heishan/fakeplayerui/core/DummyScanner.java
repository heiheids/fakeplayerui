package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 已加载假人扫描器：把「不是本模组创建、但已在服务器里的 carpet 假人」
 * （例如玩家用 /player 指令生成的）收进注册表，让图形界面也能控制它们。
 *
 * <p>只在 carpet 存在时工作；用反射 isInstance 判断，carpet 缺席时本类不触碰任何 carpet 类型。
 * 扫描节拍用服务器 tick 计数（单调递增，不受维度时钟影响）。
 */
public final class DummyScanner {

    /** 扫描间隔（tick）。 */
    private static final int SCAN_INTERVAL = 40;

    private DummyScanner() {
    }

    /** 由注册表 tick 调用。 */
    public static void tick(MinecraftServer server) {
        if (!BackendDetector.carpetPresent()) {
            return;
        }
        if (server.getTickCount() % SCAN_INTERVAL != 0) {
            return;
        }
        try {
            Class<?> fakeClass = Class.forName("carpet.patches.EntityPlayerMPFake");
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (DummyRegistry.isDummy(player)) {
                    continue;
                }
                if (fakeClass.isInstance(player)) {
                    DummyRegistry.track(player);
                    FakePlayerUI.LOG.info("adopted external carpet fake player: {}",
                            player.getGameProfile().getName());
                }
            }
        } catch (Throwable t) {
            // 扫描是辅助功能：失败只意味着这轮没扫到，不能影响服务器
            FakePlayerUI.LOG.debug("dummy scan skipped: {}", t.toString());
        }
    }
}