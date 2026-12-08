package com.heishan.fakeplayerui.core;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * 服务端实例访问器。
 *
 * <p>26.3 没有静态的 getServer()，服务端实例由 {@link DummyRegistry}
 * 在首次 tick 时捕获；捕获前所有访问返回空集合/null，调用方自行容错。
 */
public final class ServerAccess {

    private static MinecraftServer server;

    private ServerAccess() {
    }

    /** 由注册表 tick 调用：记录服务端实例；退出存档再进后实例更换时自动更新。 */
    public static void capture(MinecraftServer s) {
        if (server != s) {
            server = s;
        }
    }

    public static MinecraftServer get() {
        return server;
    }

    public static Collection<ServerPlayer> onlinePlayers() {
        MinecraftServer s = server;
        return s == null ? List.of() : s.getPlayerList().getPlayers();
    }

    public static ServerPlayer player(UUID id) {
        MinecraftServer s = server;
        if (s == null) {
            return null;
        }
        // carpet 假人用 getPlayer(UUID) 可能查不到，遍历匹配兜底
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            if (p.getUUID().equals(id)) {
                return p;
            }
        }
        return s.getPlayerList().getPlayer(id);
    }
}