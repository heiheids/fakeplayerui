package com.heishan.fakeplayerui.client.gui;

import com.heishan.fakeplayerui.client.DummySend;
import com.heishan.fakeplayerui.config.UiConfig;
import com.heishan.fakeplayerui.net.ClientDummyCache;
import com.heishan.fakeplayerui.net.Payloads.DummyInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 主界面：假人列表 + 创建/删除/控制入口 + 语言切换。
 *
 * <p>布局沿用「横向铺开」原则：每行一个假人（名字 + 控制 + 删除），
 * 超过一页用上一页/下一页翻页。
 */
public final class MainScreen extends Screen {

    /** 每页显示行数。 */
    private static final int PAGE_SIZE = 10;
    private static final int H = 20;
    private static final int GAP = 4;

    private final Screen parent;
    private int page;
    /** 已处理的列表版本号与重建防重入标志。 */
    private long lastRevision = -1;
    private boolean refreshPending;
    private int panelLeft;
    private int panelWidth;
    private int panelTop;

    public MainScreen(Screen parent) {
        super(Component.translatable("key.fakeplayerui.title"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        // 不暂停游戏、不遮画面
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor gfx) {
        // 不绘制背景遮罩/模糊
    }

    @Override
    protected void init() {
        List<DummyInfo> dummies = ClientDummyCache.list();
        int pageCount = Math.max(1, (dummies.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (page >= pageCount) {
            page = pageCount - 1;
        }

        panelWidth = Math.min(this.width - 16, 360);
        panelLeft = (this.width - panelWidth) / 2;

        int start = page * PAGE_SIZE;
        int end = Math.min(dummies.size(), start + PAGE_SIZE);
        int rows = Math.max(1, end - start);

        int totalH = rows * (H + GAP) + 6 + (H + GAP) * 2;
        // 顶部预留 62px 给标题/后端/提示/右键提示四行文字，避免窗口矮时文字顶出屏幕
        panelTop = Math.max(62, (this.height - totalH) / 2 + 10);
        int y = panelTop;

        // --- 假人行：名字 + 上/下线 + 控制 + 删除（右侧三个按钮从右往左排，互不重叠） ---
        for (int i = start; i < end; i++) {
            DummyInfo info = dummies.get(i);
            Component name = Component.literal(info.name())
                    .append(Component.literal("  [" + info.dimension() + "]"))
                    .append(Component.literal(info.online() ? "" : "  ○"));
            int rightEdge = panelLeft + panelWidth;
            addRenderableWidget(Button.builder(name, b -> openControl(info))
                    .bounds(panelLeft, y, panelWidth - 198 - GAP, H).build());
            addRenderableWidget(Button.builder(
                            Component.translatable(info.online()
                                    ? "key.fakeplayerui.offline" : "key.fakeplayerui.online"),
                            b -> {
                                DummySend.action(info.id(), info.online()
                                        ? com.heishan.fakeplayerui.net.Net.ACT_OFFLINE
                                        : com.heishan.fakeplayerui.net.Net.ACT_ONLINE, 0);
                            })
                    .bounds(rightEdge - 198, y, 50, H).build());
            addRenderableWidget(Button.builder(
                            Component.translatable("key.fakeplayerui.control"),
                            b -> openControl(info))
                    .bounds(rightEdge - 144, y, 70, H).build());
            addRenderableWidget(Button.builder(
                            Component.translatable("key.fakeplayerui.delete"),
                            b -> {
                                DummySend.despawn(info.id());
                            })
                    .bounds(rightEdge - 70, y, 70, H).build());
            y += H + GAP;
        }
        // 预留列表行的垂直空间：列表为空时循环不执行，
        // 不预留的话底部按钮会顶上来遮住空提示文字
        y = panelTop + Math.max(1, end - start) * (H + GAP) + 6;

        // --- 翻页 ---
        if (pageCount > 1) {
            int w2 = (panelWidth - GAP) / 2;
            final int cur = page;
            addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.prevpage"), b -> {
                page = Math.max(0, cur - 1);
                refresh();
            }).bounds(panelLeft, y, w2, H).build());
            addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.nextpage"), b -> {
                page = Math.min(pageCount - 1, cur + 1);
                refresh();
            }).bounds(panelLeft + w2 + GAP, y, w2, H).build());
            y += H + GAP;
        }

        // --- 底部：创建 / 假人随游戏登录 / 语言 / 完成 ---
        int w4 = (panelWidth - 3 * GAP) / 4;
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.create"), b -> {
            this.minecraft.setScreenAndShow(new CreateDummyScreen(this));
        }).bounds(panelLeft, y, w4, H).build());

        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.autologin")
                                .append(Component.literal(UiConfig.dummyAutoLogin()
                                        ? " ●" : " ○")),
                        b -> {
                            UiConfig.setDummyAutoLogin(!UiConfig.dummyAutoLogin());
                            refresh();
                        })
                .bounds(panelLeft + (w4 + GAP), y, w4, H).build());

        String lang = UiConfig.languageSetting();
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.language")
                                .append(Component.literal(": " + lang)),
                        b -> {
                            UiConfig.cycleLanguage();
                            applyLanguage();
                            refresh();
                        })
                .bounds(panelLeft + 2 * (w4 + GAP), y, w4, H).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> this.onClose())
                .bounds(panelLeft + 3 * (w4 + GAP), y, w4, H).build());
    }

    /** 把语言设置应用到游戏语言管理器（auto 不强制）。 */
    private void applyLanguage() {
        String lang = UiConfig.languageSetting();
        if (this.minecraft == null || this.minecraft.getLanguageManager() == null
                || UiConfig.LANG_AUTO.equals(lang)) {
            return;
        }
        this.minecraft.getLanguageManager().setSelected(lang);
        // 立即按新语言重解析语言文件，否则界面文字不刷新
        this.minecraft.getLanguageManager()
                .onResourceManagerReload(this.minecraft.getResourceManager());
    }

    private void openControl(DummyInfo info) {
        if (!info.online()) {
            // 下线条目没有实体，先上线再控制
            return;
        }
        com.heishan.fakeplayerui.FakePlayerUI.LOG.info(
                "[fakeplayerui] open control screen for {}", info.name());
        this.minecraft.setScreenAndShow(new ControlScreen(this, info));
    }

    /** 重建控件（沿用 groundline 验证过的 clearWidgets+init 模式）。 */
    private void refresh() {
        this.clearWidgets();
        this.init();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx) {
        super.extractRenderState(gfx);
        // 26.4: 渲染状态不再传鼠标参数，从抽取器取
        int mouseX = gfx.mouseX();
        int mouseY = gfx.mouseY();
        // 列表版本变化（创建/删除/自动登录推送）时即时重建控件
        long rev = ClientDummyCache.revision();
        if (rev != lastRevision && !refreshPending) {
            lastRevision = rev;
            refreshPending = true;
            this.minecraft.execute(() -> {
                refreshPending = false;
                refresh();
            });
        }
        gfx.centeredText(this.font, this.title, this.width / 2, panelTop - 56, 0xFFFFFFFF);
        gfx.centeredText(this.font,
                Component.translatable("key.fakeplayerui.backend")
                        .append(Component.translatable(ClientDummyCache.backendKey())),
                this.width / 2, panelTop - 44, 0xFFA0A0A0);
        if (ClientDummyCache.list().isEmpty()) {
            // 空列表：只画居中的空提示，画在行区域内，避免与底部按钮重叠
            gfx.centeredText(this.font, Component.translatable("key.fakeplayerui.empty"),
                    this.width / 2, panelTop + 7, 0xFFA0A0A0);
        } else {
            gfx.centeredText(this.font, Component.translatable("key.fakeplayerui.hint"),
                    this.width / 2, panelTop - 32, 0xFFA0A0A0);
            gfx.centeredText(this.font, Component.translatable("key.fakeplayerui.righthint"),
                    this.width / 2, panelTop - 20, 0xFFA0A0A0);
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }
}