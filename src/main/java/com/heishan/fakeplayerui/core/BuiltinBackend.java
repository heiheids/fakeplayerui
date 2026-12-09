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

    /** spawn 进行中的假人 UUID：placeNewPlayer 内部会触发登录事件，
     *  此时 track 还没执行，下游需据此跳过假玩家（无真实网络通道）。 */
    private static final java.util.Set<java.util.UUID> SPAWNING =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 该 UUID 是否正在 spawn 中。 */
    public static boolean isSpawning(java.util.UUID id) {
        return SPAWNING.contains(id);
    }

    @Override
    public String id() {
        return "builtin";
    }

    @Override
    public ServerPlayer spawn(MinecraftServer server, ServerLevel level, String name,
                              Vec3 pos, float yaw, float pitch, GameType gamemode, boolean op) {
        UUID spawnId = null;
        try {
            GameProfile profile = new GameProfile(UUID.randomUUID(), name);
            // 复刻 carpet EntityPlayerMPFake.createFake 的入列顺序：
            // 先构造纯 ServerPlayer，再 placeNewPlayer（内部创建监听器并赋 player.connection），
            // 入列之后才能 teleport / 改游戏模式（入列前 connection 为 null 会 NPE）。
            ServerPlayer player = new ServerPlayer(server, level, profile,
                    ClientInformation.createDefault());
            spawnId = player.getUUID();
            SPAWNING.add(spawnId);
            BuiltinConnection conn = new BuiltinConnection();
            // NeoForge checkPacket 按连接校验载荷通道：假连接没有真实握手/协商，
            // 不挂通道注册表的话任何模组向假人 sendToPlayer 都会抛 UnsupportedOperationException
            // （中断 spawn、崩 tick 循环）。configureMockConnection 正是 NeoForge 给
            // 模拟连接挂全量 PAYLOAD_REGISTRATIONS 的入口，必须在 placeNewPlayer 前调用
            // （登录事件在其内部触发，其他模组会在那一刻向新玩家发包）
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(conn);
            // 26.4: 记录构造器扩到 5 参（含 ClientDebugInfo），改用原版工厂方法
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
            server.getPlayerList().placeNewPlayer(conn, player, cookie);
            player.teleportTo(level, pos.x, pos.y, pos.z, java.util.Set.of(), yaw, pitch, true);
            // 同维度传送不会走跨维度添加流程：显式 addDuringTeleport
            // 把实体注册进世界的实体管理/ tick 列表（否则假人不被 tick：
            // 无重力、不拾取、挖掘累计失效）
            level.addDuringTeleport(player);
            // 复刻 carpet：placeNewPlayer 后实体仍处于 removed 状态，
            // 必须 unsetRemoved 才会进入世界 tick（拾取/挖掘累计/移动都依赖 tick）
            // 26.3 中该方法是 protected，反射调用（carpet 靠子类/mixin 访问）
            java.lang.reflect.Method unset = net.minecraft.world.entity.Entity.class
                    .getDeclaredMethod("unsetRemoved");
            unset.setAccessible(true);
            unset.invoke(player);
            player.gameMode.changeGameModeForPlayer(gamemode);
            if (op) {
                server.getPlayerList().op(new NameAndId(profile));
            }
            FakePlayerUI.LOG.info("builtin fake player spawned: '{}' at {}", name, pos);
            return player;
        } catch (Throwable t) {
            FakePlayerUI.LOG.error("builtin fake player spawn failed for '{}': {}",
                    name, t.toString(), t);
            return null;
        } finally {
            // 登录事件在 placeNewPlayer 内同步触发，此处清理保证守卫不残留
            if (spawnId != null) {
                SPAWNING.remove(spawnId);
            }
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