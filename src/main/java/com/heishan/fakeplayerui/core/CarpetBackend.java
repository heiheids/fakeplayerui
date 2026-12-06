package com.heishan.fakeplayerui.core;

import carpet.helpers.EntityPlayerActionPack;
import carpet.patches.EntityPlayerMPFake;
import com.heishan.fakeplayerui.FakePlayerUI;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * carpet 后端：直接复用 carpet 的假人实现（carpet.patches.EntityPlayerMPFake）。
 *
 * <p>本类是全工程唯一 import carpet 类型的地方；仅在 {@link BackendDetector}
 * 确认 carpet 存在后才会被实例化/加载，因此没装 carpet 的环境不受影响。
 */
public final class CarpetBackend implements FakePlayerBackend {

    @Override
    public String id() {
        return "carpet";
    }

    @Override
    public ServerPlayer spawn(MinecraftServer server, ServerLevel level, String name,
                              Vec3 pos, float yaw, float pitch, GameType gamemode, boolean op) {
        ResourceKey<Level> dimension = level.dimension();
        boolean ok = EntityPlayerMPFake.createFake(name, server, pos, yaw, pitch,
                dimension, gamemode, op);
        if (!ok) {
            FakePlayerUI.LOG.warn("carpet createFake refused for '{}'", name);
            return null;
        }
        // createFake 成功即已入列；按名字取回实体供注册表跟踪
        return server.getPlayerList().getPlayerByName(name);
    }

    @Override
    public void despawn(MinecraftServer server, ServerPlayer player) {
        if (player instanceof EntityPlayerMPFake fake) {
            if (player.level() instanceof ServerLevel sl) {
                fake.kill(sl);
            }
        }
    }

    /**
     * carpet 假人忽略原版输入通道，移动必须走 carpet 自己的 ActionPack：
     * setForward/setStrafing 每 tick 写入，由 ActionPack.onUpdate 落到 xxa/zzb。
     */
    @Override
    public void applyMovement(MinecraftServer server, ServerPlayer player, DummyState state) {
        // 首次调用无条件记录（诊断链路用）
        if (!firstCallLogged) {
            firstCallLogged = true;
            FakePlayerUI.LOG.info("[fakeplayerui] applyMovement first call on {}",
                    player.getClass().getName());
        }
        // 不用 instanceof：carpet 的 getActionPack 经 mixin 注入到假人类上，
        // 实现列表里可能看不到该接口，反射取方法最稳。
        Object packObj;
        try {
            java.lang.reflect.Method m = player.getClass().getMethod("getActionPack");
            packObj = m.invoke(player);
        } catch (Throwable t) {
            if (!warnedNoPack) {
                warnedNoPack = true;
                FakePlayerUI.LOG.warn("getActionPack unavailable on {}: {}",
                        player.getClass().getName(), t.toString());
            }
            return;
        }
        if (!(packObj instanceof EntityPlayerActionPack pack)) {
            FakePlayerUI.LOG.warn("getActionPack returned {}",
                    packObj == null ? "null" : packObj.getClass().getName());
            return;
        }
        float forward = state.forward() ? 1.0F : (state.backward() ? -1.0F : 0.0F);
        float strafe = state.right() ? 1.0F : (state.left() ? -1.0F : 0.0F);
        if (forward != lastForward || strafe != lastStrafe) {
            lastForward = forward;
            lastStrafe = strafe;
            FakePlayerUI.LOG.info("[fakeplayerui] applyMovement {} forward={} strafe={}",
                    player.getGameProfile().name(), forward, strafe);
        }
        pack.setForward(forward);
        pack.setStrafing(strafe);
        pack.setSneaking(state.sneak());
        pack.setSprinting(state.sprint() && forward != 0.0F);
    }

    /** 诊断用：上一次应用的移动量（变化时打日志）。 */
    private float lastForward;
    private float lastStrafe;
    /** getActionPack 缺失只警告一次。 */
    private boolean warnedNoPack;
    /** 首次调用诊断日志只打一次。 */
    private boolean firstCallLogged;
}