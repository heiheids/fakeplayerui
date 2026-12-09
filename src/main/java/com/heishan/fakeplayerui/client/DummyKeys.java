package com.heishan.fakeplayerui.client;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.client.gui.MainScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * 快捷键注册与轮询（26.3 为 SDL 输入，禁止使用 GLFW 常量）。
 *
 * <p>必须在 onInitializeClient() 里主动调用 {@link #register()}：
 * 键位注册会触碰 Options，写在静态字段上会因初始化时序抛异常。
 */
public final class DummyKeys {

    /** 默认按键 J，可在按键设置里修改。 */
    private static final int DEFAULT_KEY = InputConstants.KEY_J;

    private static KeyMapping.Category category;
    private static KeyMapping openScreen;
    private static boolean registered;

    private DummyKeys() {
    }

    /** 自定义分类必须容错：失败时退回原版 GAMEPLAY，不能让模组起不来。 */
    private static KeyMapping.Category safeCategory() {
        try {
            return KeyMapping.Category.register(
                    Identifier.fromNamespaceAndPath(FakePlayerUI.MOD_ID, "main"));
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("custom keybind category unavailable, fallback to GAMEPLAY: {}",
                    t.toString());
            return KeyMapping.Category.GAMEPLAY;
        }
    }

    /** 在 RegisterKeyMappingsEvent（mod 总线）调用一次。 */
    public static void register(RegisterKeyMappingsEvent event) {
        if (registered) {
            return;
        }
        registered = true;
        category = safeCategory();
        openScreen = new KeyMapping(
                "key.fakeplayerui.open", InputConstants.Type.KEYBOARD, DEFAULT_KEY, category);
        event.register(openScreen);
        FakePlayerUI.LOG.info("keybind registered (default J)");
    }

    /** 在客户端 tick 里消费点击。 */
    public static void poll() {
        if (openScreen == null) {
            return;
        }
        while (openScreen.consumeClick()) {
            openMainScreen();
        }
    }

    /** 打开主界面（必须在客户端线程执行）。 */
    public static void openMainScreen() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.setScreenAndShow(new MainScreen(null)));
    }
}