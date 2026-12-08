package com.heishan.fakeplayerui.client;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.config.UiConfig;
import com.heishan.fakeplayerui.net.ClientDummyCache;
import com.heishan.fakeplayerui.net.DummyInvClientState;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/**
 * 客户端入口：加载配置、注册快捷键、轮询按键、退世界时清空假人缓存。
 */
public final class FakePlayerUIClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        UiConfig.load();
        DummyKeys.register();

        ClientTickEvents.END_CLIENT_TICK.register(client -> DummyKeys.poll());
        ClientTickEvents.END_CLIENT_TICK.register(client -> DummyInvWatcher.poll());

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientDummyCache.clear();
            DummyInvClientState.clear();
            FakePlayerUI.LOG.info("client disconnected, dummy cache cleared");
        });

        FakePlayerUI.LOG.info("client init done");
    }
}