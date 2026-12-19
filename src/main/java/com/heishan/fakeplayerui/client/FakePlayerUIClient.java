package com.heishan.fakeplayerui.client;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.config.UiConfig;
import com.heishan.fakeplayerui.net.ClientDummyCache;
import com.heishan.fakeplayerui.net.DummyInvClientState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/**
 * 客户端钩子：加载配置、注册快捷键、轮询按键、退世界时清空假人缓存。
 *
 * <p>NeoForge 版非独立入口：由主入口在客户端环境调用 {@link #register}。
 * 监听器按总线拆成两个载体（mod 总线：键位注册；游戏总线：tick / 断线），
 * 避免总线构造期校验崩溃。
 */
public final class FakePlayerUIClient {

    private FakePlayerUIClient() {
    }

    /** 由主入口在客户端环境调用一次。 */
    public static void register(IEventBus modBus, IEventBus gameBus) {
        UiConfig.load();
        modBus.register(new KeyMapListener());
        gameBus.register(new TickListener());
        FakePlayerUI.LOG.info("client init done");
    }

    /** mod 总线载体：键位注册。 */
    public static final class KeyMapListener {
        @SubscribeEvent
        public void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            DummyKeys.register(event);
        }
    }

    /** 游戏总线载体：tick 轮询与断线清理。 */
    public static final class TickListener {
        /** 客户端 tick 结束：轮询快捷键与右键开背包监听。 */
        @SubscribeEvent
        public void onClientTickPost(ClientTickEvent.Post event) {
            DummyKeys.poll();
            DummyInvWatcher.poll();
        }

        /** 断开连接：清空假人缓存。 */
        @SubscribeEvent
        public void onDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientDummyCache.clear();
            DummyInvClientState.clear();
            FakePlayerUI.LOG.info("client disconnected, dummy cache cleared");
        }
    }
}