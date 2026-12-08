package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.List;

/**
 * 一次性动作集合：全部在服务端线程执行，直接操作 ServerPlayer。
 *
 * <p>动作清单提取自 carpet 的 /player 指令（EntityPlayerActionPack）：
 * 攻击、丢弃、交换手、快捷栏选择、转身/视角、跳跃等。
 */
public final class DummyActions {

    /** 攻击面前最近的可攻击实体（视野盒扩展 2 格，与 carpet 同思路）。 */
    public static void attackNearest(ServerPlayer player) {
        List<Entity> targets = player.level().getEntities(player,
                player.getBoundingBox().inflate(2.0D),
                e -> e instanceof LivingEntity living && living.isAlive() && e != player);
        targets.stream()
                .filter(e -> e instanceof LivingEntity)
                .min(Comparator.comparingDouble(player::distanceToSqr))
                .ifPresentOrElse(target -> {
                    player.attack(target);
                    player.resetAttackStrengthTicker();
                }, () -> FakePlayerUI.LOG.debug("no attack target in range"));
    }

    /**
     * 丢弃当前主手物品。
     *
     * @param entireStack true = 整组丢弃，false = 丢一个
     */
    public static void dropHeldItem(ServerPlayer player, boolean entireStack) {
        // 有 carpet 走其动作 API，无 carpet 原版掉落物生成
        ClickActions.dropHeld(player, entireStack);
    }

    /** 清空背包：容器内所有物品（含副手槽）丢出。 */
    public static void clearInventory(ServerPlayer player) {
        var inv = player.getInventory();
        var level = player.level();
        int dropped = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            net.minecraft.world.item.ItemStack s = inv.getItem(i);
            if (s.isEmpty()) {
                continue;
            }
            inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
            // 原版丢物方式：眼高生成 + 朝向 0.3 倍速 + 微随机偏移
            var look = player.getLookAngle();
            double jitterX = (player.getRandom().nextDouble() - 0.5D) * 0.2D;
            double jitterZ = (player.getRandom().nextDouble() - 0.5D) * 0.2D;
            net.minecraft.world.entity.item.ItemEntity entity =
                    new net.minecraft.world.entity.item.ItemEntity(level,
                            player.getX() + look.x * 0.5D,
                            player.getY() + player.getEyeHeight(),
                            player.getZ() + look.z * 0.5D, s);
            entity.setDeltaMovement(look.x * 0.3D + jitterX, 0.1D,
                    look.z * 0.3D + jitterZ);
            entity.setPickUpDelay(40);
            level.addFreshEntity(entity);
            dropped++;
        }
        FakePlayerUI.LOG.info("[fakeplayerui] clearInventory {} dropped={}",
                player.getGameProfile().getName(), dropped);
    }

    /** 主副手交换。 */
    public static void swapHands(ServerPlayer player) {
        ItemStack main = player.getItemInHand(InteractionHand.MAIN_HAND);
        ItemStack off = player.getItemInHand(InteractionHand.OFF_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, off);
        player.setItemInHand(InteractionHand.OFF_HAND, main);
    }

    /** 选择快捷栏槽位（0-8）。 */
    public static void selectHotbarSlot(ServerPlayer player, int slot) {
        int size = player.getInventory().getContainerSize();
        int clamped = Math.max(0, Math.min(size - 1, slot));
        player.getInventory().selected = (clamped);
    }

    /** 相对转身：deltaYaw 度，正值向左。 */
    public static void turn(ServerPlayer player, float deltaYaw) {
        player.setYRot(player.getYRot() + deltaYaw);
    }

    /** 看向指定绝对角度。 */
    public static void look(ServerPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setXRot(pitch);
    }

    /** 丢一个的剩余部分（原组减一）。 */
    private static ItemStack shrinkByOne(ItemStack full) {
        ItemStack rest = full.copy();
        rest.setCount(full.getCount() - 1);
        return rest.isEmpty() ? ItemStack.EMPTY : rest;
    }

    /** 供 GUI 预览的无效 AABB 占位（保留给未来朝向盒扩展）。 */
    static AABB attackBox(Entity entity) {
        return entity.getBoundingBox().inflate(2.0D);
    }

    // ================= 传送移动（跟随原版 tp 精度） =================

    /** 方向步进传送：相对假人朝向移动 units/100 格（最小精度 0.01 格）。dir：0前 1后 2左 3右。 */
    public static void tpStep(ServerPlayer player, int dir, int units) {
        double dist = units / 100.0D;
        double yawRad = Math.toRadians(player.getYRot());
        // 原版 yaw：0=南(+z)，90=西(-x)；前向量 = (-sin, cos)
        double fx = -Math.sin(yawRad);
        double fz = Math.cos(yawRad);
        double dx;
        double dz;
        switch (dir) {
            case 1 -> { dx = -fx; dz = -fz; }   // 后
            case 2 -> { dx = fz; dz = -fx; }    // 左
            case 3 -> { dx = -fz; dz = fx; }    // 右
            default -> { dx = fx; dz = fz; }    // 前
        }
        double tx = player.getX() + dx * dist;
        double tz = player.getZ() + dz * dist;
        player.teleportTo(tx, player.getY(), tz);
        FakePlayerUI.LOG.info("[fakeplayerui] tpStep {} dir={} units={} -> ({}, {})",
                player.getGameProfile().getName(), dir, units, tx, tz);
    }

    /** 维度+坐标远程传送：dimIndex -1 本维度 / 0 主世界 / 1 下界 / 2 末地。 */
    public static void tpToDimension(ServerPlayer player, int dimIndex,
                                     double x, double y, double z) {
        net.minecraft.server.level.ServerLevel target =
                (net.minecraft.server.level.ServerLevel) player.level();
        if (dimIndex >= 0) {
            var server = ServerAccess.get();
            if (server == null) {
                return;
            }
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key =
                    switch (dimIndex) {
                        case 1 -> net.minecraft.world.level.Level.NETHER;
                        case 2 -> net.minecraft.world.level.Level.END;
                        default -> net.minecraft.world.level.Level.OVERWORLD;
                    };
            net.minecraft.server.level.ServerLevel lvl = server.getLevel(key);
            if (lvl != null) {
                target = lvl;
            }
        }
        player.teleportTo(target, x, y, z,
                java.util.Set.<net.minecraft.world.entity.RelativeMovement>of(),
                player.getYRot(), player.getXRot());
        FakePlayerUI.LOG.info("[fakeplayerui] tpTo {} dim={} -> ({}, {}, {})",
                player.getGameProfile().getName(), dimIndex, x, y, z);
    }

    // ================= 朝向 =================

    /** 切换游戏模式：0 生存 / 1 创造 / 2 旁观。 */
    public static void setGamemode(ServerPlayer player, int modeId) {
        net.minecraft.world.level.GameType type =
                net.minecraft.world.level.GameType.byId(modeId);
        if (type != null) {
            player.setGameMode(type);
            FakePlayerUI.LOG.info("[fakeplayerui] gamemode {} -> {}",
                    player.getGameProfile().getName(), type);
        }
    }

    /** 面向指定正方向：直接设置 yaw（俯仰保持不变）。 */
    public static void faceYaw(ServerPlayer player, float yaw) {
        player.setYRot(yaw);
        syncHeadRotation(player);
        FakePlayerUI.LOG.info("[fakeplayerui] face {} yaw={}", player.getGameProfile().getName(), yaw);
    }

    /** 相对转身：degrees 带符号（左转为负、右转为正）。 */
    public static void turnBy(ServerPlayer player, float degrees) {
        float yaw = player.getYRot() + degrees;
        // 归一化到 [0,360)
        yaw = yaw % 360.0F;
        if (yaw < 0) {
            yaw += 360.0F;
        }
        player.setYRot(yaw);
        syncHeadRotation(player);
        FakePlayerUI.LOG.info("[fakeplayerui] turn {} by {} -> yaw={}",
                player.getGameProfile().getName(), degrees, yaw);
    }

    /** 相对俯仰：degrees 带符号（抬头为负、低头为正），夹到原版范围 [-90,90]。 */
    public static void pitchBy(ServerPlayer player, float degrees) {
        float pitch = player.getXRot() + degrees;
        if (pitch < -90.0F) {
            pitch = -90.0F;
        }
        if (pitch > 90.0F) {
            pitch = 90.0F;
        }
        player.setXRot(pitch);
        syncHeadRotation(player);
        FakePlayerUI.LOG.info("[fakeplayerui] pitch {} by {} -> {}",
                player.getGameProfile().getName(), degrees, pitch);
    }

    /** 朝向变化后广播头部旋转包（复刻 carpet：客户端假人头部才会跟着转）。 */
    private static void syncHeadRotation(ServerPlayer player) {
        try {
            byte head = (byte) (player.getYRot() * 256 / 360);
            player.level().getServer().getPlayerList().broadcastAll(
                    new net.minecraft.network.protocol.game.ClientboundRotateHeadPacket(player, head),
                    player.level().dimension());
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("head rotation sync failed: {}", t.toString());
        }
    }
}