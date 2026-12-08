package com.heishan.fakeplayerui.client.gui;

import com.heishan.fakeplayerui.client.DummySend;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 创建假人界面：名字 + 游戏模式 + 权限，位置固定取当前操作者所在位置。
 * 所有文案走语言键，不硬编码。
 */
public final class CreateDummyScreen extends Screen {

    /** 游戏模式语言键（序号必须与 GameType.values() 顺序一致：
     *  生存/创造/冒险/旁观——服务端按 values()[idx] 解读，错位会把「生存」造成创造）。 */
    private static final String[] GAMEMODE_KEYS = {
            "key.fakeplayerui.gamemode.survival",
            "key.fakeplayerui.gamemode.creative",
            "key.fakeplayerui.gamemode.adventure",
            "key.fakeplayerui.gamemode.spectator"
    };

    private static final int H = 20;
    private static final int GAP = 4;

    private final Screen parent;
    private int gamemodeIndex = 0; // 默认生存（values() 第 0 位）
    private boolean op;
    private int panelLeft;
    private int panelWidth;
    private int panelTop;
    private EditBox nameField;
    private String nameText = "";

    public CreateDummyScreen(Screen parent) {
        super(Component.translatable("key.fakeplayerui.create"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        // 不暂停游戏、不遮画面
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        // 不绘制背景遮罩/模糊
    }

    @Override
    protected void init() {
        panelWidth = Math.min(this.width - 16, 320);
        panelLeft = (this.width - panelWidth) / 2;

        int totalH = (H + GAP) * 4 + 8;
        panelTop = Math.max(10, (this.height - totalH) / 2 + 10);
        int y = panelTop;

        // 名字
        nameField = new EditBox(this.font, panelLeft, y, panelWidth, H,
                Component.translatable("key.fakeplayerui.namefield"));
        nameField.setMaxLength(15);
        nameField.setValue(nameText);
        nameField.setResponder(text -> nameText = text);
        addRenderableWidget(nameField);
        y += H + GAP + 6;

        // 游戏模式（点一下切换）
        addRenderableWidget(Button.builder(gameModeLabel(), b -> {
            gamemodeIndex = (gamemodeIndex + 1) % GAMEMODE_KEYS.length;
            refresh();
        }).bounds(panelLeft, y, panelWidth, H).build());
        y += H + GAP;

        // OP 开关
        addRenderableWidget(Button.builder(opLabel(), b -> {
            op = !op;
            refresh();
        }).bounds(panelLeft, y, panelWidth, H).build());
        y += H + GAP;

        // 创建 / 取消
        int w2 = (panelWidth - GAP) / 2;
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.spawn"), b -> {
            String name = nameField == null ? "" : nameField.getValue();
            spawnAtSelf(name);
            this.minecraft.setScreenAndShow(parent);
        }).bounds(panelLeft, y, w2, H).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> this.onClose())
                .bounds(panelLeft + w2 + GAP, y, w2, H).build());
    }

    private Component gameModeLabel() {
        return Component.translatable("key.fakeplayerui.gamemode")
                .append(Component.literal(": "))
                .append(Component.translatable(GAMEMODE_KEYS[gamemodeIndex]));
    }

    private Component opLabel() {
        return Component.translatable("key.fakeplayerui.op")
                .append(Component.literal(op ? " \u25CF" : " \u3000"));
    }

    /** 以当前操作者位置与视角生成假人。 */
    private void spawnAtSelf(String name) {
        if (this.minecraft.player == null) {
            return;
        }
        var p = this.minecraft.player;
        DummySend.create(name, p.getX(), p.getY(), p.getZ(),
                p.getYRot(), p.getXRot(), gamemodeIndex, op);
    }

    private void refresh() {
        this.clearWidgets();
        this.init();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        super.extractRenderState(gfx, mouseX, mouseY, delta);
        gfx.centeredText(this.font, this.title, this.width / 2, panelTop - 26, 0xFFFFFFFF);
        gfx.centeredText(this.font, Component.translatable("key.fakeplayerui.createhint"),
                this.width / 2, panelTop - 14, 0xFFA0A0A0);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }
}