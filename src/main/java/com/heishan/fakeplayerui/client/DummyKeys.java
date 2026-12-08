package com.heishan.fakeplayerui.client;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.client.gui.MainScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * 快捷键注册与轮询（1.21.1 为 GLFW 输入，InputConstants.KEY_J）。
 *
 * <p>必须在 onInitializeClient() 里主动调用 {@link #register()}：
 * 键位注册会触碰 Options，写在静态字段上会因初始化时序抛异常。
 */
public final class DummyKeys {

    /** 默认按键 J，可在按键设置里修改。 */
    private static final int DEFAULT_KEY = InputConstants.KEY_J;

    /** 分类名：1.21.1 的 KeyMapping 分类是字符串翻译键；与 26.3 Category 自动派生键保持一致。 */
    private static final String CATEGORY = "key.categories.fakeplayerui.main";

    private static KeyMapping openScreen;
    private static boolean registered;

    private DummyKeys() {
    }

    /** 在 RegisterKeyMappingsEvent（mod 总线）调用一次。 */
    public static void register(RegisterKeyMappingsEvent event) {
        if (registered) {
            return;
        }
        registered = true;
        // 1.21.1 vanilla 同款 3 参构造：(翻译键, GLFW 键值, 分类)
        openScreen = new KeyMapping("key.fakeplayerui.open", DEFAULT_KEY, CATEGORY);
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
        mc.execute(() -> mc.setScreen(new MainScreen(null)));
    }
}