package com.heishan.fakeplayerui.core;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 服务端完整射线拾取：方块 + 实体。
 *
 * <p>背景：原版 {@code Level.clip} 与 {@code Entity.pick} 都只做方块射线，
 * 永远不会返回 {@link EntityHitResult}；客户端的实体拾取依赖本地操作符，
 * 服务端假人必须自己补实体检测，否则左键永远打不到实体。
 *
 * <p>规则（对齐原版交互语义）：
 * <ul>
 *   <li>先做方块射线（COLLIDER 模式，与原版挖掘一致）；</li>
 *   <li>再在视线方向扫描可拾取实体，取最近者；</li>
 *   <li>实体命中点比方块命中点更远时被方块遮挡，方块优先。</li>
 * </ul>
 */
public final class RayPick {

    /** 实体碰撞盒的宽容膨胀量（假人工具向，略大于原版严格盒）。 */
    private static final double ENTITY_BOX_PAD = 0.2D;

    private RayPick() {
    }

    /** 眼睛位置：手动构造（carpet 假人的插值 eye 不可靠）。 */
    public static Vec3 eye(Player player) {
        return player.position().add(0.0D, player.getEyeHeight(), 0.0D);
    }

    /**
     * 完整拾取。
     *
     * @param blockReach  方块射线长度
     * @param entityReach 实体射线长度
     * @return 实体命中返回 {@link EntityHitResult}；否则返回方块结果
     *         （可能为 MISS 类型，调用方须按类型判断）
     */
    public static HitResult pick(Player player, double blockReach, double entityReach) {
        Vec3 eye = eye(player);
        Vec3 look = player.getLookAngle();
        HitResult blockHit = player.level().clip(new ClipContext(eye,
                eye.add(look.scale(blockReach)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double blockDist = Double.MAX_VALUE;
        if (blockHit != null && blockHit.getType() != HitResult.Type.MISS) {
            blockDist = blockHit.getLocation().distanceTo(eye);
        }
        // 实体扫描：搜索盒覆盖最大射线长度，逐实体做射线-AABB 求交
        double limit = Math.min(entityReach, blockDist);
        Entity nearest = null;
        double nearestT = limit;
        for (Entity e : player.level().getEntities(player,
                player.getBoundingBox().inflate(entityReach + 2.0D),
                cand -> cand != player && cand.isPickable() && !cand.isRemoved())) {
            AABB box = e.getBoundingBox().inflate(ENTITY_BOX_PAD);
            double t = rayBoxT(eye, look, box);
            if (t >= 0.0D && t < nearestT) {
                nearestT = t;
                nearest = e;
            }
        }
        if (nearest != null) {
            return new EntityHitResult(nearest, eye.add(look.scale(nearestT)));
        }
        return blockHit;
    }

    /**
     * 射线与 AABB 的 slab 求交：返回最近命中距离 t（射线参数），
     * 未命中返回 -1。方向向量需为单位长度或任意长度均可（t 按该长度参数化）。
     */
    private static double rayBoxT(Vec3 o, Vec3 d, AABB box) {
        double tMin = Double.NEGATIVE_INFINITY;
        double tMax = Double.POSITIVE_INFINITY;
        double[] oc = {o.x, o.y, o.z};
        double[] dc = {d.x, d.y, d.z};
        double[] mins = {box.minX, box.minY, box.minZ};
        double[] maxs = {box.maxX, box.maxY, box.maxZ};
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(dc[axis]) < 1.0E-8D) {
                // 与该轴平行：起点不在盒范围内则必不交
                if (oc[axis] < mins[axis] || oc[axis] > maxs[axis]) {
                    return -1.0D;
                }
                continue;
            }
            double t1 = (mins[axis] - oc[axis]) / dc[axis];
            double t2 = (maxs[axis] - oc[axis]) / dc[axis];
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return -1.0D;
            }
        }
        return tMax < 0.0D ? -1.0D : Math.max(tMin, 0.0D);
    }
}