package com.heishan.fakeplayerui.client.gui;

import com.heishan.fakeplayerui.client.DummySend;
import com.heishan.fakeplayerui.net.ClientDummyCache;
import com.heishan.fakeplayerui.net.Net;
import com.heishan.fakeplayerui.net.Payloads.DummyInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 假人控制台：屏幕两侧布局，中央露出以便观察假人。
 *
 * <p>左侧为 tp 式移动：方向选择 + 距离（1/100 格精度，最小 0.01 格）步进传送，
 * 以及维度选择 + 坐标的远程传送；右侧为一次性动作与左右键工作方式配置。
 *
 * <p>本界面不暂停游戏、不绘制遮罩背景（{@link #isPauseScreen()} / {@link #extractBackground}），
 * 开着界面时相机静止，不影响玩家自身活动。
 */
public final class ControlScreen extends Screen {

    /** 跨界面实例保存的左右键配置（key = 假人 UUID，值 = [左模式,左间隔,右模式,右间隔]）。 */
    private static final Map<UUID, int[]> CLICK_CFG = new HashMap<>();

    /** 护理开关本地快照（key = 假人 UUID，值 = [补货, 防损坏, 替换]）；首开时由服务端状态播种。 */
    private static final Map<UUID, boolean[]> CARE_CFG = new HashMap<>();

    private static final int H = 20;
    private static final int GAP = 4;
    /** 侧栏宽度。 */
    private static final int COL_W = 190;

    /** 方向步进键语言键（顺序：前/后/左/右）。 */
    private static final String[] STEP_DIR_KEYS = {"key.fakeplayerui.forward",
            "key.fakeplayerui.backward", "key.fakeplayerui.left", "key.fakeplayerui.right"};

    private final Screen parent;
    private final DummyInfo dummy;

    // 左侧 tp 移动列几何
    private int lx;
    private int ly;

    // 右侧动作列几何
    private int colLeft;
    private int colTop;

    // 左侧控件状态
    private int stepDir;
    private String distText = "1.00";
    private int dimIndex = -1;
    private String xText = "0";
    private String yText = "64";
    private String zText = "0";
    /** 转身方向选择：false 左 / true 右。 */
    private boolean turnRight;
    private String degText = "90";
    /** 俯仰方向选择：false 抬头 / true 低头。 */
    private boolean pitchDown;
    private String pitchText = "45";

    /** 四方向朝向语言键（北/南/东/西）。 */
    private static final String[] FACE_KEYS = {"key.fakeplayerui.face.north",
            "key.fakeplayerui.face.south", "key.fakeplayerui.face.east",
            "key.fakeplayerui.face.west"};

    /** 渲染心跳日志节流戳。 */
    private long lastRenderLog;
    /** 相机旋转侦测用：上一帧角度与日志节流戳。 */
    private float lastYaw;
    private float lastPitch;
    private long lastRotLog;

    public ControlScreen(Screen parent, DummyInfo dummy) {
        super(Component.translatable("key.fakeplayerui.control"));
        this.parent = parent;
        this.dummy = dummy;
        this.dimIndex = -1;
    }

    /** 左右键勾选状态（与 cfg() 缓存同步）。 */
    private boolean leftOn;
    private boolean rightOn;

    /** 最近一次已渲染的游戏模式/运行态：tick() 据此判断是否重建按钮同步按下态。 */
    private int lastSeenGm = -1;
    private boolean lastSeenRunning;

    @Override
    public boolean isPauseScreen() {
        // 不暂停游戏：控制台悬浮在游戏画面上
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor gfx) {
        // 不绘制任何背景遮罩/模糊：世界画面原样透出，中央可见假人
    }

    // ================= 键盘：T 仅用于拦截原版聊天 =================

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.keycode() == com.mojang.blaze3d.platform.InputConstants.KEY_T
                || event.key() == 't' || event.key() == 'T') {
            return true;
        }
        return super.keyPressed(event);
    }

    // ================= 布局 =================

    @Override
    protected void init() {
        com.heishan.fakeplayerui.FakePlayerUI.LOG.info(
                "[fakeplayerui] ControlScreen init for {}", dummy.name());
        leftOn = cfg()[0] == 1;
        rightOn = cfg()[1] == 1;
        DummyInfo live0 = liveInfo();
        lastSeenGm = live0 == null ? -1 : live0.gamemode();
        lastSeenRunning = live0 != null && live0.running();

        // --- 左侧：tp 移动（方向+距离 / 维度+坐标） ---
        // 左右两列顶部对齐：尽量靠上，紧贴标题/血量行下方
        lx = 8;
        int top = 36;
        ly = top;
        int y = ly;

        // 游戏模式快切：生存 / 创造 / 旁观（当前模式对应按钮显示 ● 按下态）
        int gw = (COL_W - 2 * GAP) / 3;
        int curGm = liveInfo() == null ? -1 : liveInfo().gamemode();
        addRenderableWidget(gmButton("key.fakeplayerui.gm.survival", 0, curGm, lx, y, gw));
        addRenderableWidget(gmButton("key.fakeplayerui.gm.creative", 1, curGm,
                lx + gw + GAP, y, gw));
        // The numeric id/ordinal of Spectator's GameType is 3 (2 is Adventure), the button index must match this
        addRenderableWidget(gmButton("key.fakeplayerui.gm.spectator", 3, curGm,
                lx + 2 * (gw + GAP), y, gw));
        y += H + GAP;

        int w4 = (COL_W - 3 * GAP) / 4;
        for (int d = 0; d < 4; d++) {
            final int dir = d;
            addRenderableWidget(Button.builder(
                            Component.translatable(STEP_DIR_KEYS[d])
                                    .append(Component.literal(stepDir == dir ? " ●" : "  ")),
                            b -> {
                                stepDir = dir;
                                refresh();
                            })
                    .bounds(lx + d * (w4 + GAP), y, w4, H).build());
        }
        y += H + GAP;

        int dw = (COL_W - GAP) / 2;
        EditBox distBox = new EditBox(this.font, lx, y, dw, H,
                Component.translatable("key.fakeplayerui.distance"));
        distBox.setMaxLength(6);
        distBox.setValue(distText);
        distBox.setResponder(s -> distText = s);
        addRenderableWidget(distBox);
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.move"), b -> {
            int units = parseUnits(distText);
            if (units > 0) {
                DummySend.tpStep(dummy.id(), stepDir, units);
            }
        }).bounds(lx + dw + GAP, y, dw, H).build());
        y += H + GAP;

        addRenderableWidget(Button.builder(dimLabel(), b -> {
            dimIndex = dimIndex >= 2 ? -1 : dimIndex + 1;
            refresh();
        }).bounds(lx, y, COL_W, H).build());
        y += H + GAP;

        int w3 = (COL_W - 2 * GAP) / 3;
        addRenderableWidget(coordBox("key.fakeplayerui.x", xText, lx, y, w3, s -> xText = s));
        addRenderableWidget(coordBox("key.fakeplayerui.y", yText, lx + w3 + GAP, y, w3,
                s -> yText = s));
        addRenderableWidget(coordBox("key.fakeplayerui.z", zText, lx + 2 * (w3 + GAP), y, w3,
                s -> zText = s));
        y += H + GAP;
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.go"), b -> {
            double px = parseCoord(xText);
            double py = parseCoord(yText);
            double pz = parseCoord(zText);
            if (!Double.isNaN(px) && !Double.isNaN(py) && !Double.isNaN(pz)) {
                DummySend.tpTo(dummy.id(), dimIndex, px, py, pz);
            }
        }).bounds(lx, y, COL_W, H).build());
        y += H + GAP;

        // 四方向朝向：北/南/东/西（MC yaw：0南 90西 180北 270东）
        int fw = (COL_W - 3 * GAP) / 4;
        float[] faceYaws = {180.0F, 0.0F, 270.0F, 90.0F};
        for (int d = 0; d < 4; d++) {
            final int idx = d;
            addRenderableWidget(Button.builder(
                            Component.translatable(FACE_KEYS[idx]),
                            b -> DummySend.action(dummy.id(), Net.ACT_FACE,
                                    (int) faceYaws[idx]))
                    .bounds(lx + d * (fw + GAP), y, fw, H).build());
        }
        y += H + GAP;

        // 左右转身：勾选侧 + 度数 + 执行
        int tw = (COL_W - 2 * GAP - 70) / 2;
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.turnleft")
                                .append(Component.literal(!turnRight ? " ●" : " ○")),
                        b -> {
                            turnRight = false;
                            refresh();
                        })
                .bounds(lx, y, tw, H).build());
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.turnright")
                                .append(Component.literal(turnRight ? " ●" : " ○")),
                        b -> {
                            turnRight = true;
                            refresh();
                        })
                .bounds(lx + tw + GAP, y, tw, H).build());
        EditBox degBox = new EditBox(this.font, lx + 2 * (tw + GAP), y, 70, H,
                Component.translatable("key.fakeplayerui.degrees"));
        degBox.setMaxLength(5);
        degBox.setValue(degText);
        degBox.setResponder(s -> degText = s);
        addRenderableWidget(degBox);
        y += H + GAP;
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.exec"), b -> {
            float deg = parseFloat(degText, 0.0F);
            DummySend.action(dummy.id(), Net.ACT_TURN_BY, (int) (turnRight ? deg : -deg));
        }).bounds(lx, y, COL_W, H).build());
        y += H + GAP;

        // 俯仰调节：勾选方向 + 度数 + 执行（镜像左右转身交互，置于左列按钮底部）
        int pw = (COL_W - 2 * GAP - 70) / 2;
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.pitchup")
                                .append(Component.literal(!pitchDown ? " ●" : " ○")),
                        b -> {
                            pitchDown = false;
                            refresh();
                        })
                .bounds(lx, y, pw, H).build());
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.pitchdown")
                                .append(Component.literal(pitchDown ? " ●" : " ○")),
                        b -> {
                            pitchDown = true;
                            refresh();
                        })
                .bounds(lx + pw + GAP, y, pw, H).build());
        EditBox pitchBox = new EditBox(this.font, lx + 2 * (pw + GAP), y, 70, H,
                Component.translatable("key.fakeplayerui.degrees"));
        pitchBox.setMaxLength(5);
        pitchBox.setValue(pitchText);
        pitchBox.setResponder(s -> pitchText = s);
        addRenderableWidget(pitchBox);
        y += H + GAP;
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.exec"), b -> {
            float deg = parseFloat(pitchText, 45.0F);
            // MC 俯仰符号：抬头为负、低头为正
            DummySend.action(dummy.id(), Net.ACT_PITCH_BY, (int) (pitchDown ? deg : -deg));
        }).bounds(lx, y, COL_W, H).build());

        // --- 右侧：动作 + 左右键执行配置（顶部与左列对齐） ---
        colLeft = this.width - COL_W - 8;
        colTop = top;
        y = colTop;

        addRenderableWidget(simpleButton("key.fakeplayerui.jump", y,
                b -> DummySend.action(dummy.id(), Net.ACT_JUMP, 0)));
        y += H + GAP;

        // 护理开关：补货/防损坏 并排一行（短标签），替换工具武器独占一行
        int halfW = (COL_W - GAP) / 2;
        addCareButton("key.fakeplayerui.care.restock", 0, colLeft, y, halfW);
        addCareButton("key.fakeplayerui.care.protect", 1, colLeft + halfW + GAP, y, halfW);
        y += H + GAP;
        addCareButton("key.fakeplayerui.care.replace", 2, colLeft, y, COL_W);
        y += H + GAP;

        // 勾选行：左键/右键是否参与执行
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.leftclick")
                                .append(Component.literal(leftOn ? " ●" : " ○")),
                        b -> {
                            leftOn = !leftOn;
                            cfg()[0] = leftOn ? 1 : 0;
                            sendSetup();
                            refresh();
                        })
                .bounds(colLeft, y, halfW, H).build());
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.rightclick")
                                .append(Component.literal(rightOn ? " ●" : " ○")),
                        b -> {
                            rightOn = !rightOn;
                            cfg()[1] = rightOn ? 1 : 0;
                            sendSetup();
                            refresh();
                        })
                .bounds(colLeft + halfW + GAP, y, halfW, H).build());
        y += H + GAP;

        // 左键方式切换 + 左键间隔（游戏刻）
        int modeW = COL_W - 76 - GAP;
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.leftclick")
                                .append(Component.literal(": "))
                                .append(Component.translatable(MODE_KEYS[cfg()[2]])),
                        b -> {
                            cfg()[2] = (cfg()[2] + 1) % 3;
                            sendSetup();
                            refresh();
                        })
                .bounds(colLeft, y, modeW, H).build());
        EditBox leftTick = new EditBox(this.font, colLeft + modeW + GAP, y, 76, H,
                Component.translatable("key.fakeplayerui.delaytick"));
        leftTick.setMaxLength(4);
        leftTick.setValue(String.valueOf(cfg()[3]));
        leftTick.setResponder(s -> {
            try {
                cfg()[3] = Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                return;
            }
            sendSetup();
        });
        addRenderableWidget(leftTick);
        y += H + GAP;

        // 右键方式切换 + 右键间隔（游戏刻）
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.rightclick")
                                .append(Component.literal(": "))
                                .append(Component.translatable(MODE_KEYS[cfg()[4]])),
                        b -> {
                            cfg()[4] = (cfg()[4] + 1) % 3;
                            sendSetup();
                            refresh();
                        })
                .bounds(colLeft, y, modeW, H).build());
        EditBox rightTick = new EditBox(this.font, colLeft + modeW + GAP, y, 76, H,
                Component.translatable("key.fakeplayerui.delaytick"));
        rightTick.setMaxLength(4);
        rightTick.setValue(String.valueOf(cfg()[5]));
        rightTick.setResponder(s -> {
            try {
                cfg()[5] = Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                return;
            }
            sendSetup();
        });
        addRenderableWidget(rightTick);
        y += H + GAP;

        // 开始 / 停止（左右键运行中时开始按钮显示 ● 按下态）
        boolean running = liveInfo() != null && liveInfo().running();
        addRenderableWidget(Button.builder(
                        Component.translatable("key.fakeplayerui.start")
                                .append(Component.literal(running ? " ●" : "")),
                        b -> DummySend.action(dummy.id(), Net.ACT_CLICK_START, 0))
                .bounds(colLeft, y, halfW, H).build());
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.stop"),
                b -> DummySend.action(dummy.id(), Net.ACT_CLICK_STOP, 0))
                .bounds(colLeft + halfW + GAP, y, halfW, H).build());
        y += H + GAP;

        // 丢弃单个 / 丢弃整组
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.dropone"),
                b -> DummySend.action(dummy.id(), Net.ACT_DROP_ONE, 0))
                .bounds(colLeft, y, halfW, H).build());
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.dropstack"),
                b -> DummySend.action(dummy.id(), Net.ACT_DROP_STACK, 0))
                .bounds(colLeft + halfW + GAP, y, halfW, H).build());
        y += H + GAP;

        // 清空背包 / 换手（半宽，两个一排）
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.clearinv"),
                b -> DummySend.action(dummy.id(), Net.ACT_CLEAR_INV, 0))
                .bounds(colLeft, y, halfW, H).build());
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.saphands"),
                b -> DummySend.action(dummy.id(), Net.ACT_SWAP_HANDS, 0))
                .bounds(colLeft + halfW + GAP, y, halfW, H).build());
        y += H + GAP;

        // 传送到我身边 / 返回（半宽，两个一排）
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.tpme"),
                b -> DummySend.action(dummy.id(), Net.ACT_TELEPORT_TO_EXECUTOR, 0))
                .bounds(colLeft, y, halfW, H).build());
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.back"),
                b -> this.minecraft.setScreenAndShow(parent))
                .bounds(colLeft + halfW + GAP, y, halfW, H).build());
        y += H + GAP;

        // 关闭（回游戏）/ 杀死假人（半宽，两个一排）
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.closegame"),
                b -> this.minecraft.setScreenAndShow(null))
                .bounds(colLeft, y, halfW, H).build());
        addRenderableWidget(Button.builder(Component.translatable("key.fakeplayerui.kill"),
                b -> {
                    DummySend.action(dummy.id(), Net.ACT_KILL, 0);
                    this.minecraft.setScreenAndShow(parent);
                })
                .bounds(colLeft + halfW + GAP, y, halfW, H).build());
    }

    /** 左右键配置缓存：[左勾选, 右勾选, 左方式, 左间隔刻, 右方式, 右间隔刻]。 */
    private int[] cfg() {
        return CLICK_CFG.computeIfAbsent(dummy.id(), k -> new int[]{0, 0, 0, 10, 0, 10});
    }

    private void sendSetup() {
        int[] c = cfg();
        DummySend.clickSetup(dummy.id(), c[0] == 1, c[1] == 1,
                c[2], c[3], c[4], c[5]);
    }

    /** 客户端缓存中本假人的最新同步信息（未推送过时为 null）。 */
    private DummyInfo liveInfo() {
        for (DummyInfo d : ClientDummyCache.list()) {
            if (d.id().equals(dummy.id())) {
                return d;
            }
        }
        return null;
    }

    /** 游戏模式按钮：当前模式追加 ● 标记（按下态显示），其余无标记。 */
    private Button gmButton(String labelKey, int ordinal, int curGm, int x, int y, int w) {
        return Button.builder(
                        Component.translatable(labelKey)
                                .append(Component.literal(curGm == ordinal ? " ●" : "")),
                        b -> DummySend.action(dummy.id(), Net.ACT_GAMEMODE, ordinal))
                .bounds(x, y, w, H).build();
    }

    private static final String[] MODE_KEYS = {"key.fakeplayerui.mode.hold",
            "key.fakeplayerui.mode.once", "key.fakeplayerui.mode.interval"};

    private Button simpleButton(String key, int y, Button.OnPress onPress) {
        return Button.builder(Component.translatable(key), onPress)
                .bounds(colLeft, y, COL_W, H).build();
    }

    private Component dimLabel() {
        String key = switch (dimIndex) {
            case 0 -> "key.fakeplayerui.dim.overworld";
            case 1 -> "key.fakeplayerui.dim.nether";
            case 2 -> "key.fakeplayerui.dim.end";
            default -> "key.fakeplayerui.dim.same";
        };
        return Component.translatable("key.fakeplayerui.dimension").append(
                Component.literal(": ")).append(Component.translatable(key));
    }

    private EditBox coordBox(String labelKey, String value, int x, int y, int w,
                             Consumer<String> onSave) {
        EditBox box = new EditBox(this.font, x, y, w, H, Component.translatable(labelKey));
        box.setMaxLength(8);
        box.setValue(value);
        box.setResponder(onSave);
        return box;
    }

    /** 距离文本转 1/100 格单位（最小步进 0.01 格）；非法返回 -1。 */
    private static int parseUnits(String s) {
        try {
            return (int) Math.round(Double.parseDouble(s.trim()) * 100.0D);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** 坐标文本解析；非法返回 NaN。 */
    private static double parseCoord(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** 浮点文本解析；非法返回默认值。 */
    private static float parseFloat(String s, float def) {
        try {
            return Float.parseFloat(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** 护理开关本地快照：首开时由服务端同步状态播种，之后以本地翻转为准。 */
    private boolean[] careCfg() {
        return CARE_CFG.computeIfAbsent(dummy.id(), k -> {
            DummyInfo live = liveInfo();
            return new boolean[]{live != null && live.careRestock(),
                    live != null && live.careProtect(),
                    live != null && live.careReplace()};
        });
    }

    /** 护理开关按钮：标签 + ●/○；点击翻转对应开关、发服务端并立即重建显示。 */
    private void addCareButton(String key, int which, int x2, int y2, int w2) {
        boolean on = careCfg()[which];
        addRenderableWidget(Button.builder(
                Component.translatable(key).append(Component.literal(on ? " ●" : " ○")),
                b -> {
                    boolean[] cfg = careCfg();
                    cfg[which] = !cfg[which];
                    DummySend.careSetup(dummy.id(), cfg[0], cfg[1], cfg[2]);
                    refresh();
                })
                .bounds(x2, y2, w2, H).build());
    }

    private void refresh() {
        this.clearWidgets();
        this.init();
    }

    /** 每客户端 tick：游戏模式或运行态变化时重建按钮，同步按下态显示。 */
    @Override
    public void tick() {
        super.tick();
        DummyInfo live = liveInfo();
        if (live != null
                && (live.gamemode() != lastSeenGm || live.running() != lastSeenRunning)) {
            refresh();
        }
    }

    // ================= 渲染 =================

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx) {
        super.extractRenderState(gfx);
        // 26.4: 渲染状态不再传鼠标参数，从抽取器取
        int mouseX = gfx.mouseX();
        int mouseY = gfx.mouseY();
        // 渲染心跳日志（每秒一条）：证明界面确实在被绘制
        long now = System.currentTimeMillis();
        if (now - lastRenderLog > 1000) {
            lastRenderLog = now;
            com.heishan.fakeplayerui.FakePlayerUI.LOG.info(
                    "[fakeplayerui] ControlScreen rendering, size={}x{}",
                    this.width, this.height);
        }

        // 相机旋转侦测：界面打开期间若视角仍变化，记录幅度（定位外部旋转源）
        if (this.minecraft != null && this.minecraft.player != null) {
            float yaw = this.minecraft.player.getYRot();
            float pitch = this.minecraft.player.getXRot();
            if ((Math.abs(yaw - lastYaw) > 0.5D || Math.abs(pitch - lastPitch) > 0.5D)
                    && System.currentTimeMillis() - lastRotLog > 500) {
                lastRotLog = System.currentTimeMillis();
                com.heishan.fakeplayerui.FakePlayerUI.LOG.info(
                        "[fakeplayerui] camera moved dYaw={} dPitch={}",
                        yaw - lastYaw, pitch - lastPitch);
            }
            lastYaw = yaw;
            lastPitch = pitch;
        }

        gfx.centeredText(this.font,
                Component.translatable("key.fakeplayerui.controlof")
                        .append(Component.literal(" " + dummy.name())),
                this.width / 2, 12, 0xFFFFFFFF);
        // 顶部状态行：血量 / 饱食度（当前值/满值）。两段间隔刻意拉大，避免误读。
        DummyInfo live = liveInfo();
        if (live != null && live.online()) {
            Component hpText = Component.translatable("key.fakeplayerui.hp")
                    .append(Component.literal(": " + live.hp() + "/" + live.maxHp()));
            Component foodText = Component.translatable("key.fakeplayerui.food")
                    .append(Component.literal(": " + live.food() + "/" + live.maxFood()));
            int w1 = this.font.width(hpText);
            int w2 = this.font.width(foodText);
            int gap = 60;
            int startX = (this.width - w1 - gap - w2) / 2;
            gfx.centeredText(this.font, hpText, startX + w1 / 2, 26, 0xFFFFFFFF);
            gfx.centeredText(this.font, foodText, startX + w1 + gap + w2 / 2, 26, 0xFFFFFFFF);
        }
        // 控件均由原版 Button/EditBox 绘制，界面只补标题与状态行
    }

    @Override
    public void removed() {
        com.heishan.fakeplayerui.FakePlayerUI.LOG.info("[fakeplayerui] ControlScreen removed");
        super.removed();
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }
}
