package com.heishan.fakeplayerui.client;

import com.heishan.fakeplayerui.client.gui.DummyInventoryScreen;
import com.heishan.fakeplayerui.net.ClientDummyCache;
import com.heishan.fakeplayerui.net.Payloads.DummyInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

/**
 * 右键开背包检测：每客户端刻检查使用键的按下沿，
 * 准星命中在线假人时打开其背包界面并请求数据。
 *
 * <p>原版右键玩家实体本就无交互效果，这里接管不损失任何原版行为。
 */
public final class DummyInvWatcher {

    private static boolean useDown;

    private DummyInvWatcher() {
    }

    /** 由客户端 tick 事件轮询。 */
    public static void poll() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null) {
            useDown = false;
            return;
        }
        boolean down = mc.options.keyUse.isDown();
        if (down && !useDown) {
            Entity hit = mc.crosshairPickEntity;
            if (hit != null) {
                UUID hitId = hit.getUUID();
                for (DummyInfo dummy : ClientDummyCache.list()) {
                    if (dummy.online() && dummy.entityId() != null
                            && dummy.entityId().equals(hitId)) {
                        mc.setScreenAndShow(new DummyInventoryScreen(dummy));
                        DummySend.openDummyInv(dummy.entityId(), true);
                        return;
                    }
                }
            }
        }
        useDown = down;
    }
}