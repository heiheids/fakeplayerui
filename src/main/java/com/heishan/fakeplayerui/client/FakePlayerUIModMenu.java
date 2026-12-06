package com.heishan.fakeplayerui.client;

import com.heishan.fakeplayerui.client.gui.MainScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu 集成：模组详情页提供「模组选项」按钮打开假人 UI 主页面。
 *
 * <p>仅编译期依赖 Mod Menu；未安装 Mod Menu 时该入口点不会被加载，无副作用。
 */
public final class FakePlayerUIModMenu implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> new MainScreen(parent);
    }
}