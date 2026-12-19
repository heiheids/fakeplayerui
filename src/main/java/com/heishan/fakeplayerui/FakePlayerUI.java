package com.heishan.fakeplayerui;

import com.heishan.fakeplayerui.commands.SelfTestCommand;
import com.heishan.fakeplayerui.config.UiConfig;
import com.heishan.fakeplayerui.core.BackendDetector;
import com.heishan.fakeplayerui.core.DummyPersistence;
import com.heishan.fakeplayerui.core.DummyRegistry;
import com.heishan.fakeplayerui.net.Net;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 假人 UI（Fake Player UI）公共入口。
 *
 * <p>职责：声明模组常量、注册服务端网络载荷、初始化假人后端检测与注册表。
 * 客户端入口见 {@code client.FakePlayerUIClient}。
 */
public final class FakePlayerUI implements ModInitializer {

    /** 模组 ID（资源目录、载荷 ID、配置名都以此为单一来源）。 */
    public static final String MOD_ID = "fakeplayerui";

    public static final Logger LOG = LoggerFactory.getLogger("[fakeplayerui]");

    @Override
    public void onInitialize() {
        // 载荷注册必须发生在网络通道可用之前（服务端/客户端共用同一份注册表）
        Net.register();
        // 检测 carpet：装了就用 carpet 的假人（EntityPlayerMPFake），没装就用自带复刻。
        // 只允许一套后端生效，检测逻辑与结论都在 BackendDetector 里。
        BackendDetector.detect();
        DummyRegistry.init();
        // 测试/运维命令（/dummyui selftest|list），日常操作仍走图形界面
        SelfTestCommand.register();
        // 假人随游戏登录：启动自动加载、停止前保存（受主界面开关控制）
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            // 花名册始终加载（列表含下线条目）；是否自动上线由开关决定
            DummyPersistence.load(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            // 正常退出存档（退回标题/关闭游戏）与关服都走这里：直接保存一次，
            // 不依赖周期窗口，操作完立即退出也不丢（仅当本会话有假人活动或
            // 用户主动清空过才写盘，防关机流程把文件覆盖为空）
            if (DummyRegistry.everTracked() || DummyRegistry.clearedEmpty()) {
                DummyPersistence.save(server);
                LOG.info("[fakeplayerui] server stopping: roster saved directly");
            }
        });
        LOG.info("initialized, fake player backend: {}", BackendDetector.describe());
    }
}