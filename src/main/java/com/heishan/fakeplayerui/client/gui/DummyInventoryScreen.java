package com.heishan.fakeplayerui.client.gui;

import com.heishan.fakeplayerui.client.DummySend;
import com.heishan.fakeplayerui.net.ClientDummyCache;
import com.heishan.fakeplayerui.net.DummyInvClientState;
import com.heishan.fakeplayerui.net.Payloads;
import com.heishan.fakeplayerui.net.Payloads.DummyInfo;
import com.heishan.fakeplayerui.net.Payloads.SlotEntry;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 假人背包界面：借用原版玩家背包的版式（装备列 + 主背包 + 快捷栏），
 * 上半为假人背包，下半为玩家自己的背包，支持两侧直接拖放转移。
 *
 * <p>物品运算全部由服务端权威执行（{@code DummyInvOps}），本界面只渲染状态、
 * 发送点击意图。交互约定：
 * <ul>
 *   <li>左键：取起/放置/合并/交换；假人快捷栏空手点击未选中槽 = 切换主手；</li>
 *   <li>右键：取一半 / 放一个 / 合并一个；</li>
 *   <li>Shift+左键：整堆在假人与玩家之间快速转移；</li>
 *   <li>滚轮悬停假人快捷栏：切换主手。</li>
 * </ul>
 * 界面不暂停游戏；关闭时光标物品由服务端归还玩家背包。
 */
public final class DummyInventoryScreen extends Screen {

    /** 槽位格子尺寸（原版 18px 一格）。 */
    private static final int SLOT = 18;
    /** 关闭按钮矩形（自绘 + 命中测试）。 */
    private int closeX;
    private int closeY;
    private static final int CLOSE_W = 34;
    private static final int CLOSE_H = 16;
    /** 右上角自动钓鱼开关（单按钮：未开显示「开始钓鱼」，开启后显示「停止钓鱼」）。 */
    private int fishX;
    private static final int FISH_Y = 8;
    private static final int FISH_W = 68;
    /** 顶部按钮排：假人列表 / 行为控制 / 停止工作（自绘 + 命中测试）。 */
    private int stopX = 128;
    private int stopY = 8;
    private int ctrlX = 68;
    private int listX = 8;
    private static final int STOP_W = 64;
    private static final int NAV_W = 56;
    private static final int NAV_H = 16;
    /** 悬停高亮与点击闪白的按钮身份（坐标即身份）。 */
    private int hoverX = -999;
    private int hoverY = -999;
    private int flashX = -999;
    private int flashY = -999;
    private long flashUntil;
    /** 玩家区在推送数组中的编号偏移（与 {@code DummyInvOps} 一致）。 */
    private static final int PLAYER_OFFSET = 100;

    /** 一个可点击槽位：分区（0 假人 / 1 玩家）+ 区内编号 + 屏幕坐标。 */
    private record Cell(int section, int index, int x, int y) {
    }

    /**
     * 装备槽空槽底图精灵（顺序与装备列 0-4 一致：头/胸/腿/脚/副手），
     * 直接复用原版 {@link InventoryMenu} 的公开常量，与原版背包完全一致。
     */
    private static final Identifier[] GHOST_ICONS = {
            InventoryMenu.EMPTY_ARMOR_SLOT_HELMET,
            InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE,
            InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS,
            InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS,
            InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD};

    /** 主手按钮排高度。 */
    private static final int BTN_H = 14;

    private final DummyInfo dummy;
    private final UUID entityId;

    private final List<Cell> cells = new ArrayList<>();
    private final Map<Integer, ItemStack> slotMap = new HashMap<>();

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int playerLabelY;
    /** 格子列左缘（主背包/快捷栏/按钮排共用）。 */
    private int gridX;
    /** 主手按钮排顶边 y。 */
    private int buttonY;

    private int selected;
    private ItemStack cursor = ItemStack.EMPTY;
    private long seenRevision = -1;
    private boolean pendingClose;

    public DummyInventoryScreen(DummyInfo dummy) {
        super(Component.translatable("key.fakeplayerui.invtitle", dummy.name()));
        this.dummy = dummy;
        this.entityId = dummy.entityId() == null ? dummy.id() : dummy.entityId();
    }

    @Override
    public boolean isPauseScreen() {
        // 不暂停游戏：整理假人背包时世界照常运行
        return false;
    }

    @Override
    protected void init() {
        cells.clear();
        panelW = 9 * SLOT + 6;
        panelX = (this.width - panelW) / 2;
        panelY = 16;
        int gx = panelX + 3;
        int y = panelY + 13;

        // 装备行：头/胸/腿/脚/副手（5 格居中）
        int eqN = GHOST_ICONS.length;
        int eqX = panelX + (panelW - eqN * SLOT) / 2;
        for (int i = 0; i < eqN; i++) {
            cells.add(new Cell(0, i, eqX + i * SLOT, y));
        }
        // 副手格右侧的关闭按钮（自绘 + 命中测试：widget 层会被面板底盖住）
        closeX = eqX + eqN * SLOT + 6;
        closeY = y + 1;
        // 钓鱼开关固定在屏幕右上角（与左侧列表/控制/停止工作排同一行）
        fishX = this.width - FISH_W - 8;
        y += SLOT + 8;

        // 假人主背包 3x9
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                cells.add(new Cell(0, Payloads.DUMMY_MAIN_START + r * 9 + c,
                        gx + c * SLOT, y + r * SLOT));
            }
        }
        y += 3 * SLOT + 4;

        // 假人快捷栏 1x9
        for (int c = 0; c < 9; c++) {
            cells.add(new Cell(0, Payloads.DUMMY_HOTBAR_START + c, gx + c * SLOT, y));
        }
        y += SLOT + 4;

        // 主手按钮排几何（自绘高对比样式，点击命中在 mouseClicked 处理）
        gridX = gx;
        buttonY = y;
        y += BTN_H + 8;

        playerLabelY = y;
        y += 10;

        // 玩家主背包 3x9
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                cells.add(new Cell(1, r * 9 + c, gx + c * SLOT, y + r * SLOT));
            }
        }
        y += 3 * SLOT + 4;

        // 玩家快捷栏 1x9
        for (int c = 0; c < 9; c++) {
            cells.add(new Cell(1, 27 + c, gx + c * SLOT, y));
        }
        y += SLOT + 8;
        panelH = y - panelY;
        super.init();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor gfx) {
        // 不绘制原版遮罩：世界画面透出，面板自绘
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx) {
        // 26.4: 渲染状态不再传鼠标参数，从抽取器取
        int mouseX = gfx.mouseX();
        int mouseY = gfx.mouseY();
        // 悬停命中：哪个自绘按钮正被鼠标指着（渲染时增亮反馈）
        if (overAt(mouseX, mouseY, listX, stopY, NAV_W)) {
            hoverX = listX;
            hoverY = stopY;
        } else if (overAt(mouseX, mouseY, ctrlX, stopY, NAV_W)) {
            hoverX = ctrlX;
            hoverY = stopY;
        } else if (overAt(mouseX, mouseY, stopX, stopY, STOP_W)) {
            hoverX = stopX;
            hoverY = stopY;
        } else if (overAt(mouseX, mouseY, fishX, FISH_Y, FISH_W)) {
            hoverX = fishX;
            hoverY = FISH_Y;
        } else if (overAt(mouseX, mouseY, closeX, closeY, CLOSE_W)) {
            hoverX = closeX;
            hoverY = closeY;
        } else {
            hoverX = -999;
            hoverY = -999;
        }
        updateData();

        // 面板底（fill 为对角坐标语义：x1,y1 → x2,y2；留白 3px，仅比格子略大）
        gfx.fill(panelX - 3, panelY - 3, panelX + panelW + 3, panelY + panelH + 3, 0xB0181818);
        // 标题（面板内顶部）
        gfx.centeredText(this.font,
                Component.translatable("key.fakeplayerui.invtitle", dummy.name()),
                panelX + panelW / 2, panelY + 1, 0xFFFFFFFF);
        // 顶部按钮排：假人列表 / 行为控制 / 停止工作
        drawTopButton(gfx, listX, stopY, "key.fakeplayerui.dumplist", NAV_W);
        drawTopButton(gfx, ctrlX, stopY, "key.fakeplayerui.behavior", NAV_W);
        drawTopButton(gfx, stopX, stopY, "key.fakeplayerui.stopwork", STOP_W);
        // 关闭按钮（副手格右侧）
        drawTopButton(gfx, closeX, closeY, "key.fakeplayerui.closegame", CLOSE_W);
        // 右上角钓鱼开关：字样随服务端实时状态切换
        drawTopButton(gfx, fishX, FISH_Y, fishingLive()
                ? "key.fakeplayerui.fish.stop"
                : "key.fakeplayerui.fish.start", FISH_W);
        // 玩家背包分区标签
        gfx.text(this.font, Component.translatable("key.fakeplayerui.inv.player"),
                panelX + 8, playerLabelY, 0xC0C0C0);

        for (Cell cell : cells) {
            boolean hovered = mouseX >= cell.x() && mouseX < cell.x() + SLOT
                    && mouseY >= cell.y() && mouseY < cell.y() + SLOT;
            boolean mainHand = cell.section() == 0 && cell.index() >= Payloads.DUMMY_HOTBAR_START
                    && cell.index() - Payloads.DUMMY_HOTBAR_START == selected;
            // 边框：主手槽高亮；槽底仿原版灰（对角坐标）
            gfx.fill(cell.x(), cell.y(), cell.x() + SLOT, cell.y() + SLOT,
                    mainHand ? 0xFFFFFF55 : 0xFF373737);
            gfx.fill(cell.x() + 1, cell.y() + 1, cell.x() + SLOT - 1, cell.y() + SLOT - 1,
                    hovered ? 0xFFC6C6C6 : 0xFF8B8B8B);
            ItemStack stack = slotMap.get(
                    cell.section() == 0 ? cell.index() : PLAYER_OFFSET + cell.index());
            if (stack != null && !stack.isEmpty()) {
                gfx.item(stack, cell.x() + 1, cell.y() + 1);
                gfx.itemDecorations(this.font, stack, cell.x() + 1, cell.y() + 1);
                if (hovered) {
                    gfx.setTooltipForNextFrame(stack.getHoverName(), mouseX, mouseY);
                }
            } else if (cell.section() == 0 && cell.index() < GHOST_ICONS.length
                    && GHOST_ICONS[cell.index()] != null) {
                // 空装备槽：原版类型底图精灵（与原版背包同一资源）
                gfx.blitSprite(GuiPipeline.TEXTURED, GHOST_ICONS[cell.index()],
                        cell.x() + 1, cell.y() + 1, 16, 16);
            }
        }

        // 主手按钮排：自绘高对比格子 + 序号，选中格黄框亮底
        for (int c = 0; c < 9; c++) {
            int bx = gridX + c * SLOT;
            boolean sel = c == selected;
            boolean hov = mouseX >= bx && mouseX < bx + SLOT
                    && mouseY >= buttonY && mouseY < buttonY + BTN_H;
            gfx.fill(bx, buttonY, bx + SLOT, buttonY + BTN_H,
                    sel ? 0xFFFFFF55 : (hov ? 0xFFB0B0B0 : 0xFF5A5A5A));
            gfx.fill(bx + 1, buttonY + 1, bx + SLOT - 1, buttonY + BTN_H - 1,
                    sel ? 0xFFFFF0A0 : 0xFF9A9A9A);
            gfx.centeredText(this.font, Component.literal(String.valueOf(c + 1)),
                    bx + SLOT / 2, buttonY + 3, 0xFF202020);
        }

        // 光标物品跟随鼠标
        if (cursor != null && !cursor.isEmpty()) {
            gfx.item(cursor, mouseX - 8, mouseY - 8);
            gfx.itemDecorations(this.font, cursor, mouseX - 8, mouseY - 8);
        }

        // 底部操作提示
        gfx.centeredText(this.font, Component.translatable("key.fakeplayerui.inv.tip"),
                this.width / 2, panelY + panelH + 2, 0x808080);
    }

    // ================= 输入 =================

    /** 顶部自绘按钮：高对比灰底白字；悬停增亮、点击闪白短反馈。 */
    private void drawTopButton(GuiGraphicsExtractor gfx, int x2, int y2, String key, int w2) {
        int inner = 0xFF8B8B8B;
        if (flashX == x2 && flashY == y2 && System.currentTimeMillis() < flashUntil) {
            inner = 0xFFE8E8E8; // 点击闪白
        } else if (hoverX == x2 && hoverY == y2) {
            inner = 0xFFA8A8A8; // 悬停增亮
        }
        gfx.fill(x2, y2, x2 + w2, y2 + NAV_H, 0xFF5A5A5A);
        gfx.fill(x2 + 1, y2 + 1, x2 + w2 - 1, y2 + NAV_H - 1, inner);
        gfx.centeredText(this.font, Component.translatable(key),
                x2 + w2 / 2, y2 + 4, 0xFFFFFFFF);
    }

    /** 矩形命中（按钮高统一 NAV_H=16）。 */
    private static boolean overAt(int mx, int my, int x2, int y2, int w2) {
        return mx >= x2 && mx < x2 + w2 && my >= y2 && my < y2 + NAV_H;
    }

    /** 记录点击闪白（约 180ms）。 */
    private void flashAt(int x2, int y2) {
        flashX = x2;
        flashY = y2;
        flashUntil = System.currentTimeMillis() + 180;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // 假人列表按钮命中：回模组主界面（列表）
        if (overAt((int) event.x(), (int) event.y(), listX, stopY, NAV_W)) {
            flashAt(listX, stopY);
            if (this.minecraft != null) {
                this.minecraft.setScreenAndShow(new MainScreen(this));
            }
            return true;
        }
        // 行为控制按钮命中：打开该假人的控制台
        if (overAt((int) event.x(), (int) event.y(), ctrlX, stopY, NAV_W)) {
            flashAt(ctrlX, stopY);
            if (this.minecraft != null) {
                this.minecraft.setScreenAndShow(new ControlScreen(this, dummy));
            }
            return true;
        }
        // 停止工作按钮命中：发送与控制台「停止」相同的命令
        // （DummySend.action 第一参是列表 ID dummy.id()，传实体 UUID 会被服务端丢弃）
        if (overAt((int) event.x(), (int) event.y(), stopX, stopY, STOP_W)) {
            flashAt(stopX, stopY);
            DummySend.action(dummy.id(),
                    com.heishan.fakeplayerui.net.Net.ACT_CLICK_STOP, 0);
            return true;
        }
        // 钓鱼开关命中：切换自动钓鱼（服务端权威，字样由同步状态决定）
        if (overAt((int) event.x(), (int) event.y(), fishX, FISH_Y, FISH_W)) {
            flashAt(fishX, FISH_Y);
            DummySend.action(dummy.id(),
                    com.heishan.fakeplayerui.net.Net.ACT_FISH_TOGGLE, 0);
            return true;
        }
        // 关闭按钮命中：关屏（onClose 负责归还光标物品）
        if (overAt((int) event.x(), (int) event.y(), closeX, closeY, CLOSE_W)) {
            flashAt(closeX, closeY);
            if (this.minecraft != null) {
                this.minecraft.setScreenAndShow(null);
            }
            return true;
        }
        // 主手按钮排命中：发送滚轮选中意图切换主手
        if (event.y() >= buttonY && event.y() < buttonY + BTN_H
                && event.x() >= gridX && event.x() < gridX + 9 * SLOT) {
            int idx = (int) ((event.x() - gridX) / SLOT);
            if (idx >= 0 && idx < 9) {
                DummySend.dummyInvClick(entityId, 0,
                        Payloads.DUMMY_HOTBAR_START + idx, 2, false);
                return true;
            }
        }
        Cell cell = cellAt(event.x(), event.y());
        if (cell != null) {
            // SDL 按钮码为 1 基且顺序为 LEFT=1 / MIDDLE=2 / RIGHT=3（构造器不归一化），
            // 映射到协议值 0=左 / 1=右 / 2=选中（中键按选中处理）
            int sdlButton = event.button();
            int button = sdlButton == 1 ? 0 : sdlButton == 3 ? 1 : 2;
            // modifiers 为 SDL_GetModState() 原始键模位：LSHIFT=0x0001 / RSHIFT=0x0002
            boolean shift = (event.modifiers() & 0x3) != 0;
            DummySend.dummyInvClick(entityId, cell.section(), cell.index(),
                    button, shift);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        // E（背包快捷键）：关闭本界面，与玩家自己背包界面的开合逻辑同步。
        // 注意：SDL 输入后端下 keycode 为 SDL_Keycode（ASCII，'e'=101）、
        // key() 为扫描码，与 GLFW 通道（69/字符）都不同，故多通道匹配
        int kc = event.keycode();
        if (kc == com.mojang.blaze3d.platform.InputConstants.KEY_E
                || kc == 'e' || kc == 'E'
                || event.key() == 'e' || event.key() == 'E') {
            if (this.minecraft != null) {
                this.minecraft.setScreenAndShow(null); // onClose 归还光标物品
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY,
                                 double scrollDelta, double horizontal) {
        Cell cell = cellAt(mouseX, mouseY);
        if (cell != null && cell.section() == 0
                && cell.index() >= Payloads.DUMMY_HOTBAR_START) {
            DummySend.dummyInvClick(entityId, 0, cell.index(), 2, false);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollDelta, horizontal);
    }

    @Override
    public void tick() {
        if (pendingClose && this.minecraft != null) {
            pendingClose = false;
            this.minecraft.setScreenAndShow(null);
        }
    }

    @Override
    public void onClose() {
        // 通知服务端归还光标物品并清理会话
        DummySend.openDummyInv(entityId, false);
        DummyInvClientState.clear();
        super.onClose();
    }

    // ================= 数据同步 =================

    /** 每帧同步：接收服务端全量状态；假人消失或服务端要求关闭时自动关界面。 */
    private void updateData() {
        Payloads.DummyInvData data = DummyInvClientState.latest();
        if (data != null && data.entityId().equals(entityId)) {
            if (!data.open()) {
                pendingClose = true;
            } else if (DummyInvClientState.revision() != seenRevision) {
                seenRevision = DummyInvClientState.revision();
                slotMap.clear();
                for (SlotEntry entry : data.slots()) {
                    slotMap.put(entry.index(), entry.stack());
                }
                selected = data.selected();
                cursor = data.cursor();
            }
        }
        // 假人不再在线（被杀/下线/移除）：自动关闭
        for (DummyInfo info : ClientDummyCache.list()) {
            if (info.entityId() != null && info.entityId().equals(entityId) && info.online()) {
                return;
            }
        }
        pendingClose = true;
    }

    /** 实时钓鱼状态（来自服务端同步的假人列表；点击后立即刷新按钮字样）。 */
    private boolean fishingLive() {
        for (DummyInfo info : ClientDummyCache.list()) {
            if (info.entityId() != null && info.entityId().equals(entityId)
                    && info.online()) {
                return info.fishing();
            }
        }
        return false;
    }

    private Cell cellAt(double x, double y) {
        for (Cell cell : cells) {
            if (x >= cell.x() && x < cell.x() + SLOT
                    && y >= cell.y() && y < cell.y() + SLOT) {
                return cell;
            }
        }
        return null;
    }
}