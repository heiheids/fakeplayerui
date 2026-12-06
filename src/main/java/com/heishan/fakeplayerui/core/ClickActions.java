package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 左右键动作引擎：复刻 carpet EntityPlayerActionPack 的 USE / ATTACK 语义。
 *
 * <p>carpet 的行为（字节码核实）：
 * <ul>
 *   <li>ATTACK（左键）：射线命中实体 → attack；命中方块 → 按
 *       {@code getDestroyProgress} 累计挖掘进度，进度满才破坏（创造模式直接破坏）；</li>
 *   <li>USE（右键）：命中实体 → entity.interact；命中方块 → gameMode.useItemOn；
 *       未命中 → gameMode.useItem（如吃食物）/ 释放使用中的物品；成功则挥臂。</li>
 * </ul>
 * 持续性动作由 {@link DummyRegistry} 按间隔调用 {@link #tick}。
 */
public final class ClickActions {

    /** 与原版生存攻击距离一致的射线长度。 */
    private static final double REACH = 4.5D;

    /** 运行状态日志节流戳。 */
    private static long lastRunLog;
    /** 命中诊断日志节流戳。 */
    private static long lastHitLog;
    /** 挖掘诊断日志节流戳。 */
    private static long lastMineLog;

    private ClickActions() {
    }

    /** 每 tick 由注册表调用：两侧按各自的方式独立执行。 */
    public static void tick(ServerPlayer player, DummyState state) {
        if (!state.clickRunning()) {
            // 停止运行：释放任何按住中的 continuous 动作
            if (state.leftHolding() || state.rightHolding()) {
                releaseHolds(player, state);
            }
            return;
        }
        // 节流诊断：每秒一条运行状态
        long now = System.currentTimeMillis();
        if (now - lastRunLog > 1000) {
            lastRunLog = now;
            com.heishan.fakeplayerui.FakePlayerUI.LOG.info(
                    "[fakeplayerui] click run {} leftOn={} lMode={} rightOn={} rMode={}",
                    player.getGameProfile().name(), state.leftOn(), state.leftMode(),
                    state.rightOn(), state.rightMode());
        }
        // 左键
        if (state.leftOn()) {
            switch (state.leftMode()) {
                case 0 -> {
                    // 按住：启动 continuous 攻击（carpet 每 tick 执行，直到停止）
                    if (!state.leftHolding()) {
                        startHold(player,
                                carpet.helpers.EntityPlayerActionPack.ActionType.ATTACK);
                        state.setLeftHolding(true);
                    }
                }
                case 2 -> {
                    // 间隔：每次触发一次单击动作
                    if (state.leftHolding()) {
                        releaseHolds(player, state);
                    }
                    state.bumpLeftCounter();
                    int threshold = Math.max(1, state.leftMs() / 50);
                    if (state.leftCounter() >= threshold) {
                        state.resetLeftCounter();
                        doAttack(player, state, threshold);
                    }
                }
                default -> {
                    if (state.leftHolding()) {
                        releaseHolds(player, state);
                    }
                }
            }
        }
        // 右键
        if (state.rightOn()) {
            switch (state.rightMode()) {
                case 0 -> {
                    // 按住：食物类直接持续使用（吃），其余走 carpet 持续使用动作
                    if (!state.rightHolding()) {
                        net.minecraft.world.item.ItemStack held =
                                player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND);
                        if (held.get(net.minecraft.core.component.DataComponents.FOOD) != null) {
                            player.startUsingItem(
                                    net.minecraft.world.InteractionHand.MAIN_HAND);
                        } else {
                            startHold(player,
                                    carpet.helpers.EntityPlayerActionPack.ActionType.USE);
                        }
                        state.setRightHolding(true);
                    }
                }
                case 2 -> {
                    // 间隔
                    if (state.rightHolding()) {
                        releaseHolds(player, state);
                    }
                    state.bumpRightCounter();
                    if (state.rightCounter() >= Math.max(1, state.rightMs() / 50)) {
                        state.resetRightCounter();
                        doUse(player, state);
                    }
                }
                default -> {
                    if (state.rightHolding()) {
                        releaseHolds(player, state);
                    }
                }
            }
        }
    }

    /** 启动按住型 continuous 动作。 */
    private static void startHold(ServerPlayer player,
                                  carpet.helpers.EntityPlayerActionPack.ActionType type) {
        try {
            Object packObj = player.getClass().getMethod("getActionPack").invoke(player);
            if (packObj instanceof carpet.helpers.EntityPlayerActionPack pack) {
                pack.start(type, carpet.helpers.EntityPlayerActionPack.Action.continuous());
            } else {
                FakePlayerUI.LOG.warn("getActionPack unavailable on {}",
                        player.getClass().getName());
            }
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("hold start failed ({}): {}", type, t.toString());
        }
    }

    /** 释放两侧的按住动作。 */
    private static void releaseHolds(ServerPlayer player, DummyState state) {
        state.setLeftHolding(false);
        state.setRightHolding(false);
        if (player.isUsingItem()) {
            player.releaseUsingItem();
        }
        try {
            Object packObj = player.getClass().getMethod("getActionPack").invoke(player);
            if (packObj instanceof carpet.helpers.EntityPlayerActionPack pack) {
                pack.stopAll();
            }
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("hold release failed: {}", t.toString());
        }
    }

    /** 「开始」时单次方式立即执行一次（仅勾选且方式为单次的侧）。 */
    public static void fireOnceSides(ServerPlayer player, DummyState state) {
        if (state.leftOn() && state.leftMode() == 1) {
            doAttack(player, state, 1);
        }
        if (state.rightOn() && state.rightMode() == 1) {
            doUse(player, state);
        }
    }

    /** 「停止」：释放按住动作与任何持续使用。 */
    public static void stopAll(ServerPlayer player, DummyState state) {
        releaseHolds(player, state);
        if (player.isUsingItem()) {
            player.releaseUsingItem();
        }
    }

    /** GUI「单次」按钮：左键一次。 */
    public static void attackOnce(ServerPlayer player) {
        doAttack(player, new DummyState(player.getUUID()), 1);
    }

    /** GUI「单次」按钮：右键一次。 */
    public static void useOnce(ServerPlayer player) {
        doUse(player, null);
    }

    // ================= 左键 =================

    private static void doAttack(ServerPlayer player, DummyState state, int fireTicks) {
        // 按用户要求：采用模组原有方式，自动发送地毯指令执行（稳妥可靠）
        dispatch(player, state, "attack");
    }

    /** 以 carpet 公开 API 执行动作（指令的底层本体，避开命令权限门槛）。 */
    public static void dispatch(ServerPlayer dummy, DummyState state, String args) {
        carpet.helpers.EntityPlayerActionPack.ActionType type = switch (args) {
            case "attack" -> carpet.helpers.EntityPlayerActionPack.ActionType.ATTACK;
            case "use" -> carpet.helpers.EntityPlayerActionPack.ActionType.USE;
            case "drop mainhand" -> carpet.helpers.EntityPlayerActionPack.ActionType.DROP_ITEM;
            case "dropStack mainhand" -> carpet.helpers.EntityPlayerActionPack.ActionType.DROP_STACK;
            default -> null;
        };
        if (type == null) {
            FakePlayerUI.LOG.warn("unknown action args {}", args);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastDispatchLog > 1000) {
            lastDispatchLog = now;
            FakePlayerUI.LOG.info("[fakeplayerui] dispatch {} on {}", type,
                    dummy.getGameProfile().name());
        }
        try {
            Object packObj = dummy.getClass().getMethod("getActionPack").invoke(dummy);
            if (packObj instanceof carpet.helpers.EntityPlayerActionPack pack) {
                pack.start(type, carpet.helpers.EntityPlayerActionPack.Action.once());
            } else {
                FakePlayerUI.LOG.warn("getActionPack unavailable on {}",
                        dummy.getClass().getName());
            }
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("action dispatch failed ({}): {}", args, t.toString());
        }
    }

    /** 指令分发日志节流戳。 */
    private static long lastDispatchLog;

    // ================= 右键 =================

    private static void doUse(ServerPlayer player, DummyState state) {
        // 同上：自动发送地毯使用指令
        dispatch(player, state, "use");
    }

    // ================= 工具 =================

    /** 服务端射线检测：eye 位置手动构造（carpet 假人的插值 eye 不可靠）。 */
    private static HitResult rayHit(ServerPlayer player) {
        Vec3 eye = player.position().add(0.0D, player.getEyeHeight(), 0.0D);
        Vec3 look = player.getLookAngle();
        ClipContext ctx = new ClipContext(eye, eye.add(look.scale(REACH)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        return player.level().clip(ctx);
    }

    private static void swing(ServerPlayer player) {
        try {
            player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
        } catch (Throwable t) {
            FakePlayerUI.LOG.debug("swing failed: {}", t.toString());
        }
    }
}
