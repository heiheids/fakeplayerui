package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 假人花名册：在线 + 下线的全部假人信息（服务端内存 + 世界文件持久化）。
 *
 * <p>下线只移除实体、保留花名册条目（含坐标/视角/游戏模式/在线标记），
 * 列表里可随时「上线」召回；游戏登录只自动加载标记为上线的条目。
 */
public final class DummyRoster {

    /** 花名册条目（可变：在线标记与坐标快照会更新）。 */
    public static final class Entry {
        public final UUID id;
        public String name;
        public String dimension;
        public double x;
        public double y;
        public double z;
        public float yaw;
        public float pitch;
        public int gamemode;
        public boolean online;

        Entry(UUID id, String name, String dimension, double x, double y, double z,
              float yaw, float pitch, int gamemode, boolean online) {
            this.id = id;
            this.name = name;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.gamemode = gamemode;
            this.online = online;
        }
    }

    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();

    private DummyRoster() {
    }

    public static Collection<Entry> all() {
        return new ArrayList<>(ENTRIES.values());
    }

    public static Entry get(UUID id) {
        return ENTRIES.get(id);
    }

    /** 用假人实体刷新/登记条目。 */
    public static void fromPlayer(net.minecraft.server.level.ServerPlayer player) {
        Entry e = ENTRIES.computeIfAbsent(player.getUUID(), k -> new Entry(k,
                player.getGameProfile().name(),
                player.level().dimension().identifier().toString(),
                player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot(),
                player.gameMode.getGameModeForPlayer().getId(), true));
        e.name = player.getGameProfile().name();
        e.online = true;
    }

    /** 登记/更新一条上线条目（新召唤或上线召回时）。 */
    public static void ensureOnline(UUID id, String name, String dimension,
                                    double x, double y, double z,
                                    float yaw, float pitch, int gamemode) {
        Entry e = ENTRIES.get(id);
        if (e == null) {
            e = new Entry(id, name, dimension, x, y, z, yaw, pitch, gamemode, true);
            ENTRIES.put(id, e);
        }
        e.name = name;
        e.dimension = dimension;
        e.x = x;
        e.y = y;
        e.z = z;
        e.yaw = yaw;
        e.pitch = pitch;
        e.gamemode = gamemode;
        e.online = true;
    }

    /** 下线/杀死：保留条目，仅改标记（坐标由调用方先快照）。 */
    public static void setOffline(UUID id) {
        Entry e = ENTRIES.get(id);
        if (e != null) {
            e.online = false;
        }
    }

    public static void remove(UUID id) {
        ENTRIES.remove(id);
    }

    /** 从文件加载（服务器启动时）。 */
    public static void loadFrom(List<Entry> loaded) {
        ENTRIES.clear();
        for (Entry e : loaded) {
            ENTRIES.put(e.id, e);
        }
        FakePlayerUI.LOG.info("[fakeplayerui] roster loaded {} entries", ENTRIES.size());
    }

    /** 重建条目列表用于持久化。 */
    public static List<Entry> toList() {
        return new ArrayList<>(ENTRIES.values());
    }
}