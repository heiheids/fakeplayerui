package com.heishan.fakeplayerui.core;


import java.util.UUID;

/**
 * 单个假人的可变状态（仅服务端持有）。
 *
 * <p>记录 GUI 下发的持续性意图（移动方向、潜行、疾跑），
 * 由 {@link DummyRegistry} 在每个服务端 tick 应用到对应的 ServerPlayer 上。
 * 一次性动作（跳、丢弃、转身等）不在此保存，直接执行。
 */
public final class DummyState {

    private final UUID id;

    private boolean forward;
    private boolean backward;
    private boolean left;
    private boolean right;
    private boolean jump;
    private boolean sneak;
    private boolean sprint;

    // —— 挖掘进度跟踪（左键持续对方块时）——
    private net.minecraft.core.BlockPos miningPos;
    private float miningProgress;

    public net.minecraft.core.BlockPos miningPos() {
        return miningPos;
    }

    public void setMiningPos(net.minecraft.core.BlockPos pos) {
        this.miningPos = pos;
        this.miningProgress = 0.0F;
    }

    public float miningProgress() {
        return miningProgress;
    }

    public void addMiningProgress(float v) {
        this.miningProgress += v;
    }

    public void resetMining() {
        this.miningPos = null;
        this.miningProgress = 0.0F;
    }

    // —— 左右键执行配置（两侧各自勾选 + 各自方式 + 各自间隔，间隔单位为游戏刻）——
    private boolean leftOn;
    private boolean rightOn;
    /** 左键方式：0 按住 / 1 单次 / 2 间隔。 */
    private int leftMode;
    /** 右键方式：0 按住 / 1 单次 / 2 间隔。 */
    private int rightMode;
    /** 左键间隔模式延迟（游戏刻，1 刻 = 50ms；默认 10 刻 = 0.5 秒）。 */
    private int leftTicks = 10;
    /** 右键间隔模式延迟（游戏刻，1 刻 = 50ms；默认 10 刻 = 0.5 秒）。 */
    private int rightTicks = 10;
    /** 「开始」按钮已按下。 */
    private boolean clickRunning;
    /** 左键间隔模式 tick 计数。 */
    private int leftCounter;
    /** 右键间隔模式 tick 计数。 */
    private int rightCounter;
    /** 按住左键的攻击节拍计数。 */
    private int holdCounter;
    /** 最近一次操作执行者（真实玩家）UUID：carpet 指令需用其权限源分发。 */
    private java.util.UUID executorId;
    /** 左键是否正处于按住（continuous）状态。 */
    private boolean leftHolding;
    /** 右键是否正处于按住（continuous）状态。 */
    private boolean rightHolding;

    /** 移动输入只读访问器（1.21.1 无 Input 记录，注册表直接取用）。 */
    public boolean moveForward() {
        return forward;
    }

    /** 移动输入只读访问器。 */
    public boolean moveBackward() {
        return backward;
    }

    /** 移动输入只读访问器。 */
    public boolean moveLeft() {
        return left;
    }

    /** 移动输入只读访问器。 */
    public boolean moveRight() {
        return right;
    }

    public boolean leftHolding() {
        return leftHolding;
    }

    public boolean rightHolding() {
        return rightHolding;
    }

    public void setLeftHolding(boolean v) {
        this.leftHolding = v;
    }

    public void setRightHolding(boolean v) {
        this.rightHolding = v;
    }

    public java.util.UUID executorId() {
        return executorId;
    }

    public void setExecutorId(java.util.UUID v) {
        this.executorId = v;
    }

    /** 自动钓鱼开关（服务端权威，运行期状态，不落盘）。 */
    private boolean fishing;

    public boolean fishing() {
        return fishing;
    }

    public void setFishing(boolean v) {
        this.fishing = v;
    }

    public boolean leftOn() {
        return leftOn;
    }

    public boolean rightOn() {
        return rightOn;
    }

    public int leftMode() {
        return leftMode;
    }

    public int rightMode() {
        return rightMode;
    }

    public int leftTicks() {
        return leftTicks;
    }

    public int rightTicks() {
        return rightTicks;
    }

    public boolean clickRunning() {
        return clickRunning;
    }

    public int leftCounter() {
        return leftCounter;
    }

    public int rightCounter() {
        return rightCounter;
    }

    public int holdCounter() {
        return holdCounter;
    }

    public void setLeftOn(boolean v) {
        this.leftOn = v;
    }

    public void setRightOn(boolean v) {
        this.rightOn = v;
    }

    public void setLeftMode(int v) {
        this.leftMode = Math.max(0, Math.min(2, v));
    }

    public void setRightMode(int v) {
        this.rightMode = Math.max(0, Math.min(2, v));
    }

    /** 间隔钳制到 1–1200 刻（0.05 秒 – 60 秒）。 */
    private static int clampTicks(int v) {
        return Math.max(1, Math.min(1200, v));
    }

    public void setLeftTicks(int v) {
        this.leftTicks = clampTicks(v);
    }

    public void setRightTicks(int v) {
        this.rightTicks = clampTicks(v);
    }

    public void startClicking() {
        this.clickRunning = true;
        this.leftCounter = 0;
        this.rightCounter = 0;
        this.holdCounter = 0;
    }

    public void stopClicking() {
        this.clickRunning = false;
    }

    public void bumpLeftCounter() {
        this.leftCounter++;
    }

    public void resetLeftCounter() {
        this.leftCounter = 0;
    }

    public void bumpRightCounter() {
        this.rightCounter++;
    }

    public void resetRightCounter() {
        this.rightCounter = 0;
    }

    public void bumpHoldCounter() {
        this.holdCounter++;
    }

    public void resetHoldCounter() {
        this.holdCounter = 0;
    }

    public DummyState(UUID id) {
        this.id = id;
    }

    public UUID id() {
        return id;
    }

    public boolean forward() {
        return forward;
    }

    public boolean backward() {
        return backward;
    }

    public boolean left() {
        return left;
    }

    public boolean right() {
        return right;
    }

    public boolean sneak() {
        return sneak;
    }

    public boolean sprint() {
        return sprint;
    }

    public void setForward(boolean v) {
        this.forward = v;
    }

    public void setBackward(boolean v) {
        this.backward = v;
    }

    public void setLeft(boolean v) {
        this.left = v;
    }

    public void setRight(boolean v) {
        this.right = v;
    }

    public void setSneak(boolean v) {
        this.sneak = v;
    }

    public void setSprint(boolean v) {
        this.sprint = v;
    }

    /** 一次性跳跃意图：由注册表在应用输入时消费。 */
    public boolean consumeJump() {
        boolean v = jump;
        jump = false;
        return v;
    }

    public void requestJump() {
        this.jump = true;
    }

    /** 清空所有持续意图（「停止」按钮）。 */
    public void clearMovement() {
        forward = backward = left = right = false;
    }

    /** 生成当前持续意图对应的原版输入记录（跳跃为一次性动作，不进入输入）。 */
}