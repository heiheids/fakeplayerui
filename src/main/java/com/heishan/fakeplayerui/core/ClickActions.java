package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 左右键动作引擎：有 Carpet 时走 carpet ActionPack（ATTACK/USE 语义），
 * 无 Carpet 时回退到原版射线+挖掘/使用实现，行为对齐原版。
 *
 * <p>持续性动作由 {@link DummyRegistry} 按间隔调用 {@link #tick}。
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
    /** 指令分发日志节流戳。 */
    private static long lastDispatchLog;
    /** 实体交互未消费落穿日志节流戳。 */
    private static long lastUseFallLog;
    /** carpet ActionPack 是否可用（缓存探测结果；null=未探测）。 */
    private static Boolean packAvailable;

    private ClickActions() {
    }

    /** 探测目标玩家是否带 carpet ActionPack（结果缓存）。 */
    public static boolean hasPack(ServerPlayer player) {
        if (packAvailable == null) {
            try {
                Object packObj = player.getClass().getMethod("getActionPack").invoke(player);
                packAvailable = packObj instanceof carpet.helpers.EntityPlayerActionPack;
            } catch (Throwable t) {
                packAvailable = false;
            }
            if (!packAvailable) {
                FakePlayerUI.LOG.info("[fakeplayerui] no carpet ActionPack, using vanilla fallback");
            }
        }
        return packAvailable;
    }

    /** 每 tick 由注册表调用：两侧按各自的方式独立执行。 */
    public static void tick(ServerPlayer player, DummyState state) {
        if (!state.clickRunning()) {
            if (state.leftHolding() || state.rightHolding()) {
                releaseHolds(player, state);
            }
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastRunLog > 1000) {
            lastRunLog = now;
            FakePlayerUI.LOG.info(
                    "[fakeplayerui] click run {} leftOn={} lMode={} rightOn={} rMode={} pack={}",
                    player.getGameProfile().name(), state.leftOn(), state.leftMode(),
                    state.rightOn(), state.rightMode(), hasPack(player));
        }
        if (hasPack(player)) {
            carpetTick(player, state);
        } else {
            vanillaTick(player, state);
        }
    }

    // ================= carpet 路径 =================

    private static void carpetTick(ServerPlayer player, DummyState state) {
        if (state.leftOn()) {
            switch (state.leftMode()) {
                case 0 -> {
                    if (!state.leftHolding()) {
                        startHold(player,
                                carpet.helpers.EntityPlayerActionPack.ActionType.ATTACK);
                        state.setLeftHolding(true);
                    }
                }
                case 2 -> {
                    if (state.leftHolding()) {
                        releaseHolds(player, state);
                    }
                    state.bumpLeftCounter();
                    int threshold = state.leftTicks();
                    if (state.leftCounter() >= threshold) {
                        state.resetLeftCounter();
                        dispatchOnce(player,
                                carpet.helpers.EntityPlayerActionPack.ActionType.ATTACK);
                    }
                }
                default -> {
                    if (state.leftHolding()) {
                        releaseHolds(player, state);
                    }
                }
            }
        }
        if (state.rightOn()) {
            switch (state.rightMode()) {
                case 0 -> {
                    if (!state.rightHolding()) {
                        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
                        if (held.get(net.minecraft.core.component.DataComponents.FOOD) != null) {
                            player.startUsingItem(InteractionHand.MAIN_HAND);
                        } else {
                            startHold(player,
                                    carpet.helpers.EntityPlayerActionPack.ActionType.USE);
                        }
                        state.setRightHolding(true);
                    }
                }
                case 2 -> {
                    if (state.rightHolding()) {
                        releaseHolds(player, state);
                    }
                    state.bumpRightCounter();
                    if (state.rightCounter() >= state.rightTicks()) {
                        state.resetRightCounter();
                        dispatchOnce(player,
                                carpet.helpers.EntityPlayerActionPack.ActionType.USE);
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

    // ================= 原版回退路径 =================

    private static void vanillaTick(ServerPlayer player, DummyState state) {
        if (state.leftOn()) {
            switch (state.leftMode()) {
                case 0 -> {
                    // 按住：每 10 tick 一次原版攻击/挖掘节拍
                    state.bumpHoldCounter();
                    if (state.holdCounter() >= 10) {
                        state.resetHoldCounter();
                        vanillaAttack(player, state, 10);
                    }
                }
                case 2 -> {
                    state.bumpLeftCounter();
                    int threshold = state.leftTicks();
                    if (state.leftCounter() >= threshold) {
                        state.resetLeftCounter();
                        vanillaAttack(player, state, threshold);
                    }
                }
                default -> {
                }
            }
        }
        if (state.rightOn()) {
            switch (state.rightMode()) {
                case 0 -> {
                    // 按住：每 10 tick 一次原版使用（食物经 useItem 自动开始吃；
                    // vanillaUse 带 isUsingItem 守卫，进食中不打断，吃完自动续）
                    state.bumpRightCounter();
                    if (state.rightCounter() >= 10) {
                        state.resetRightCounter();
                        vanillaUse(player);
                    }
                }
                case 2 -> {
                    state.bumpRightCounter();
                    if (state.rightCounter() >= state.rightTicks()) {
                        state.resetRightCounter();
                        vanillaUse(player);
                    }
                }
                default -> {
                }
            }
        }
    }

    /** 原版左键：射线命中实体攻击；命中方块按原版速率挖掘。 */
    private static void vanillaAttack(ServerPlayer player, DummyState state, int fireTicks) {
        HitResult hit = rayHit(player);
        long now = System.currentTimeMillis();
        if (now - lastHitLog > 1000) {
            lastHitLog = now;
            String detail = "-";
            if (hit instanceof EntityHitResult ehr && ehr.getEntity() != null) {
                detail = "entity=" + ehr.getEntity().getName().getString();
            } else if (hit instanceof BlockHitResult bhr) {
                detail = bhr.getBlockPos().toShortString();
            }
            FakePlayerUI.LOG.info("[fakeplayerui] vanilla attack hit={} {}",
                    hit == null ? "none" : String.valueOf(hit.getType()), detail);
        }
        // 注意：原版射线落空时返回的也是 BlockHitResult 实例（type=MISS），
        // 必须按类型排除，否则会拿垃圾坐标走 isAir 分支静默无动作
        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            return;
        }
        if (hit instanceof EntityHitResult ehr && ehr.getEntity() instanceof Entity entity) {
            // 攻击耐久：本版本 player.attack 链内未确认含消耗，用前后耐久值对比——
            // 原版链若已消耗则跳过，未消耗则按原版每次攻击 1 点补齐
            ItemStack hand = player.getMainHandItem();
            int dmgBefore = hand.isDamageableItem() ? hand.getDamageValue() : -1;
            player.attack(entity);
            swing(player);
            if (dmgBefore >= 0 && !hand.isEmpty() && hand.getDamageValue() == dmgBefore) {
                hand.hurtAndBreak(1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
            }
            state.resetMining();
            return;
        }
        if (hit instanceof BlockHitResult bhr) {
            BlockPos pos = bhr.getBlockPos();
            if (state.miningPos() == null || !state.miningPos().equals(pos)) {
                state.setMiningPos(pos);
            }
            mineBlock(player, state, pos, fireTicks);
        }
    }

    /**
     * 原版右键：实体 interact / 方块 useItemOn / 其余 useItem（吃食物等）。
     *
     * <p>关键修复：useItemOn 未消费时（如手持食物对着方块）不能直接 return，
     * 必须落到 useItem（Item.use → startUsingItem → CONSUME），
     * 否则只要视线不是对着空气，假人就永远无法开始进食。
     */
    private static void vanillaUse(ServerPlayer player) {
        HitResult hit = rayHit(player);
        if (hit != null && hit.getType() == HitResult.Type.MISS) {
            hit = null;
        }
        // 持手选择：主手优先；主手不是食物而副手是食物时改用副手，
        // 否则副手食物永远没机会被吃（原版玩家右键只走主手，假人要更宽容）
        ItemStack mainStack = player.getItemInHand(InteractionHand.MAIN_HAND);
        ItemStack offStack = player.getItemInHand(InteractionHand.OFF_HAND);
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (!isConsumable(mainStack) && isConsumable(offStack)) {
            hand = InteractionHand.OFF_HAND;
        }
ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        // 诊断日志（2 秒节流）：右键射线落点与手持物品，便于排查放置/使用问题
        long nowR = System.currentTimeMillis();
        if (nowR - lastUseLog > 2000) {
            lastUseLog = nowR;
            FakePlayerUI.LOG.info("[fakeplayerui] use: hit={} item={}",
                    hit == null ? "none" : String.valueOf(hit.getType()),
                    stack.getItem());
        }
        // 射线命中自身不算实体交互（否则方块分支被跳过，永远无法放置）
        if (hit instanceof EntityHitResult ehr && ehr.getEntity() instanceof Entity entity
                && ehr.getEntity() != player) {
            if (entity.interact(player, hand, ehr.getLocation())
                    .consumesAction()) {
                swing(player);
                return;
            }
            // 未消费（如手持食物对着玩家/生物）：不能在此 return，必须继续落到
            // 下面的方块/食物/使用逻辑——与方块分支「useItemOn 未消费必须落到
            // useItem」同一原则。实体射线是后加的，此前射线穿实体而过反而
            // 掩盖了该分支吞掉进食的问题。
            long nowU = System.currentTimeMillis();
            if (nowU - lastUseFallLog > 2000) {
                lastUseFallLog = nowU;
                FakePlayerUI.LOG.info(
                        "[fakeplayerui] use: interact not consumed ({}), fall through to item use",
                        entity.getName().getString());
            }
        }
        if (hit instanceof BlockHitResult bhr
                && player.gameMode.useItemOn(player, player.level(), stack,
                        hand, bhr).consumesAction()) {
            swing(player);
            return;
        }
        // 回退：BlockItem 未被 useItemOn 消费时，按原版约定放到命中面相邻空位
        if (hit instanceof BlockHitResult bhr2 && stack.getItem()
                instanceof net.minecraft.world.item.BlockItem bi) {
            placeBlockFallback(player, bi, bhr2);
            return;
        }
        // useItemOn 未消费（手持食物对着方块）或对着空气：
        // 走原版 useItem 开始使用/进食；已在使用中（正在吃）则跳过不打断
        if (player.isUsingItem()) {
            return;
        }
        // 食物：直接开始使用，绕过 canConsume 的「饱食不满不能吃」门槛
        // （原版链 useItem→startConsuming→canConsume→canEat 在假人满饱食时
        // 永远拒绝；carpet 后端按住食物走的就是 startUsingItem，此处对齐）
        if (isConsumable(stack)) {
            player.startUsingItem(hand);
            swing(player);
            return;
        }
        if (player.gameMode.useItem(player, player.level(), stack,
                hand).consumesAction()) {
            swing(player);
        }
    }

    /** 判定「吃喝」类物品：食物组件或药水/蜂蜜瓶/奶桶（都走 startUsingItem）。 */
    private static boolean isConsumable(ItemStack stack) {
        return stack.has(net.minecraft.core.component.DataComponents.FOOD)
                || stack.getItem() instanceof net.minecraft.world.item.PotionItem;
    }


    private static long lastUseLog;

    /**
     * 回退放置：BlockItem 未被 useItemOn 消费时，按原版约定放到命中面相邻空位
     * （保守：仅空气位，避免复杂碰撞检查）；消耗手持 1 个。
     */
    private static void placeBlockFallback(ServerPlayer player, net.minecraft.world.item.BlockItem bi,
                                           net.minecraft.world.phys.BlockHitResult bhr) {
        var level = player.level();
        BlockPos pos = bhr.getBlockPos().relative(bhr.getDirection());
        if (!level.getBlockState(pos).isAir()) {
            return;
        }
        level.setBlock(pos, bi.getBlock().defaultBlockState(), 3);
        ItemStack hand = player.getMainHandItem();
        if (hand.getItem() == bi) {
            hand.shrink(1);
            player.getInventory().setChanged();
        }
        swing(player);
    }

    /** 原版挖掘：创造直接破坏；生存按速率累计进度。 */
    private static void mineBlock(ServerPlayer player, DummyState state, BlockPos pos,
                                  int fireTicks) {
        var level = player.level();
        BlockState bs = level.getBlockState(pos);
        if (bs.isAir()) {
            state.resetMining();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastMineLog > 1000) {
            lastMineLog = now;
            FakePlayerUI.LOG.info("[fakeplayerui] mine {} pos={} mode={} progress={}",
                    player.getGameProfile().name(), pos.toShortString(),
                    player.gameMode.getGameModeForPlayer(), state.miningProgress());
        }
        if (player.gameMode.getGameModeForPlayer().isCreative()) {
            level.destroyBlock(pos, true, player);
            swing(player);
            state.resetMining();
            return;
        }
        float progress = bs.getDestroyProgress(player, level, pos);
        state.addMiningProgress(Math.max(0.001F, progress) * Math.max(1, fireTicks));
        level.destroyBlockProgress(player.getId(), pos,
                (int) (state.miningProgress() * 10.0F));
        swing(player);
        if (state.miningProgress() >= 1.0F) {
            level.destroyBlock(pos, true, player);
            // 原版挖掘耐久：手动挖掘链的掉落上下文不带工具（Level.destroyBlock
            // 传 ItemStack.EMPTY），故这里按原版「每破坏一方块 1 点」补齐；
            // 创造模式不消耗（上面创造分支已提前返回）
            ItemStack tool = player.getMainHandItem();
            if (tool.isDamageableItem()) {
                tool.hurtAndBreak(1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
            }
            state.resetMining();
        }
    }

    // ================= carpet 调用 =================

    private static void dispatchOnce(ServerPlayer player,
                                     carpet.helpers.EntityPlayerActionPack.ActionType type) {
        try {
            Object packObj = player.getClass().getMethod("getActionPack").invoke(player);
            if (packObj instanceof carpet.helpers.EntityPlayerActionPack pack) {
                pack.start(type, carpet.helpers.EntityPlayerActionPack.Action.once());
            }
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("action dispatch failed: {}", t.toString());
        }
    }

    private static void startHold(ServerPlayer player,
                                  carpet.helpers.EntityPlayerActionPack.ActionType type) {
        try {
            Object packObj = player.getClass().getMethod("getActionPack").invoke(player);
            if (packObj instanceof carpet.helpers.EntityPlayerActionPack pack) {
                pack.start(type, carpet.helpers.EntityPlayerActionPack.Action.continuous());
            }
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("hold start failed ({}): {}", type, t.toString());
        }
    }

    private static void releaseHolds(ServerPlayer player, DummyState state) {
        state.setLeftHolding(false);
        state.setRightHolding(false);
        if (player.isUsingItem()) {
            player.releaseUsingItem();
        }
        if (packAvailable == null || !packAvailable) {
            return;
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
            if (hasPack(player)) {
                dispatchOnce(player, carpet.helpers.EntityPlayerActionPack.ActionType.ATTACK);
            } else {
                vanillaAttack(player, state, 1);
            }
        }
        if (state.rightOn() && state.rightMode() == 1) {
            if (hasPack(player)) {
                dispatchOnce(player, carpet.helpers.EntityPlayerActionPack.ActionType.USE);
            } else {
                vanillaUse(player);
            }
        }
    }

    /** 「停止」：释放按住动作与任何持续使用。 */
    public static void stopAll(ServerPlayer player, DummyState state) {
        releaseHolds(player, state);
    }

    /** GUI「单次」按钮：左键一次。 */
    public static void attackOnce(ServerPlayer player) {
        vanillaAttack(player, new DummyState(player.getUUID()), 1);
    }

    /** GUI「单次」按钮：右键一次。 */
    public static void useOnce(ServerPlayer player) {
        vanillaUse(player);
    }

    /**
     * 丢弃手持物品：有 carpet 走其动作，无 carpet 原版生成掉落物。
     */
    public static void dropHeld(ServerPlayer player, boolean entireStack) {
        if (hasPack(player)) {
            dispatch(player, entireStack ? "dropStack mainhand" : "drop mainhand");
            return;
        }
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        ItemStack spawned;
        if (entireStack) {
            spawned = held.copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        } else {
            spawned = held.copy();
            spawned.setCount(1);
            held.setCount(held.getCount() - 1);
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    held.getCount() <= 0 ? ItemStack.EMPTY : held);
        }
        if (spawned.isEmpty()) {
            return;
        }
        var look = player.getLookAngle();
        double jx = (player.getRandom().nextDouble() - 0.5D) * 0.2D;
        double jz = (player.getRandom().nextDouble() - 0.5D) * 0.2D;
        net.minecraft.world.entity.item.ItemEntity entity =
                new net.minecraft.world.entity.item.ItemEntity(player.level(),
                        player.getX() + look.x * 0.5D,
                        player.getY() + player.getEyeHeight(),
                        player.getZ() + look.z * 0.5D, spawned);
        entity.setDeltaMovement(look.x * 0.3D + jx, 0.1D, look.z * 0.3D + jz);
        entity.setPickUpDelay(40);
        player.level().addFreshEntity(entity);
    }

    /** 旧 carpet 指令分发入口（保留给花名册动作等外部调用）。 */
    public static void dispatch(ServerPlayer dummy, String args) {
        switch (args) {
            case "attack" -> {
                if (hasPack(dummy)) {
                    dispatchOnce(dummy, carpet.helpers.EntityPlayerActionPack.ActionType.ATTACK);
                } else {
                    vanillaAttack(dummy, new DummyState(dummy.getUUID()), 1);
                }
            }
            case "use" -> {
                if (hasPack(dummy)) {
                    dispatchOnce(dummy, carpet.helpers.EntityPlayerActionPack.ActionType.USE);
                } else {
                    vanillaUse(dummy);
                }
            }
            case "drop mainhand" -> dropHeld(dummy, false);
            case "dropStack mainhand" -> dropHeld(dummy, true);
            default -> FakePlayerUI.LOG.warn("unknown action args {}", args);
        }
    }

    // ================= 工具 =================

    /**
     * 服务端射线检测：方块+实体（见 {@link RayPick}）。
     * 不能直接用 {@code level.clip}：它只测方块，永远不返回实体命中，
     * 左键攻击会因此永远打不到实体。
     */
    private static HitResult rayHit(ServerPlayer player) {
        return RayPick.pick(player, REACH, REACH);
    }

    private static void swing(ServerPlayer player) {
        try {
            player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
        } catch (Throwable t) {
            FakePlayerUI.LOG.debug("swing failed: {}", t.toString());
        }
    }
}
