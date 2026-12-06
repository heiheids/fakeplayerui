package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 自带复刻后端：不依赖任何外部模组，用原版入列流程
 * （{@code PlayerList#placeNewPlayer} + 哑连接 {@link BuiltinConnection}）
 * 生成一个真实的 ServerPlayer 作为假人。
 *
 * <p>仅在未检测到 carpet 时由 {@link BackendDetector} 启用。
 */
public final class BuiltinBackend implements FakePlayerBackend {

    @Override
    public String id() {
        return "builtin";
    }

    @Override
    public ServerPlayer spawn(MinecraftServer server, ServerLevel level, String name,
                              Vec3 pos, float yaw, float pitch, GameType gamemode, boolean op) {
        try {
            GameProfile profile = new GameProfile(UUID.randomUUID(), name);
            ServerPlayer player = new ServerPlayer(server, level, profile, defaultClientInformation());
            player.setGameMode(gamemode);
            player.setYRot(yaw);
            player.setXRot(pitch);
            player.teleportTo(pos.x, pos.y, pos.z);

            BuiltinConnection conn = new BuiltinConnection();
            CommonListenerCookie cookie =
                    new CommonListenerCookie(profile, 8, defaultClientInformation(), false);
            server.getPlayerList().placeNewPlayer(conn, player, cookie);

            if (op) {
                server.getPlayerList().op(new NameAndId(profile));
            }
            FakePlayerUI.LOG.info("builtin fake player spawned: '{}' at {}", name, pos);
            return player;
        } catch (Throwable t) {
            FakePlayerUI.LOG.error("builtin fake player spawn failed for '{}': {}", name, t.toString());
            return null;
        }
    }

    @Override
    public void despawn(MinecraftServer server, ServerPlayer player) {
        try {
            server.getPlayerList().remove(player);
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("builtin despawn: player list remove failed: {}", t.toString());
        }
        try {
            player.discard();
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("builtin despawn: entity discard failed: {}", t.toString());
        }
    }

    /** 假人用的默认客户端信息（界面参数对假人无实际意义，取无害默认值）。 */
    private static ClientInformation defaultClientInformation() {
        return new ClientInformation("en_us", 8, ChatVisiblity.FULL, true, 0,
                HumanoidArm.RIGHT, false, false, ParticleStatus.ALL);
    }
}