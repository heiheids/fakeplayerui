package com.heishan.fakeplayerui.core;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * 假人后端抽象：carpet 后端与自带复刻后端都实现它。
 *
 * <p>同一时刻只会有一个后端处于激活状态（见 {@link BackendDetector}），
 * 上层 GUI 与网络层只依赖本接口，不感知后端差异。
 */
public interface FakePlayerBackend {

    /** 后端标识，用于语言文件与日志（key.dummyui.backend.carpet / key.dummyui.backend.builtin）。 */
    String id();

    /**
     * 在指定世界生成一个假人。
     *
     * @return 生成后的 ServerPlayer；失败返回 null
     */
    ServerPlayer spawn(MinecraftServer server, ServerLevel level, String name,
                       Vec3 pos, float yaw, float pitch, GameType gamemode, boolean op);

    /** 移除（击杀）一个假人。 */
    void despawn(MinecraftServer server, ServerPlayer player);

    /**
     * 把注册表里的持续移动意图应用到假人身上（每 tick 调用）。
     *
     * <p>默认实现不做任何事：注册表已对假人调用原版
     * {@code setLastClientInput}；carpet 假人忽略原版输入通道，
     * 由 CarpetBackend 覆写为走 carpet 自己的 ActionPack。
     */
    default void applyMovement(MinecraftServer server, ServerPlayer player, DummyState state) {
    }
}