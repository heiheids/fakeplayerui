package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 假人花名册：在线 + 下线的全部假人信息（服务端内存 + 世界文件持久化）。
 *
 * <p>条目以「名字派生的稳定 UUID」为键（nameUUIDFromBytes）：
 * 同一名字无论下线/上线/重启多少次都只有一条条目；实体 UUID 单独存
 * {@code entityId}，供网络层把稳定 ID 映射到当前实体。
 */
public final class DummyRoster {

    /** 花名册条目（可变：在线标记、坐标快照、当前实体 UUID 会更新）。 */
    public static final class Entry {
        /** 稳定 ID（名字派生），花名册键。 */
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
        /** 当前实体 UUID（下线时为 null）。 */
        public UUID entityId;
        /** 背包快照（压缩 NBT 的 Base64）：下线/关机时捕获，上线时恢复。 */
        public String inventoryB64;
        /** 护理开关：自动补货（默认开）。 */
        public boolean careRestock = true;
        /** 护理开关：工具防损坏（默认开）。 */
        public boolean careProtect = true;
        /** 护理开关：自动替换工具武器（默认开）。 */
        public boolean careReplace = true;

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

    /** 名字派生的稳定 UUID。 */
    public static UUID stableId(String name) {
        return UUID.nameUUIDFromBytes(
                ("fakeplayerui:" + name.toLowerCase(Locale.ROOT))
                        .getBytes(StandardCharsets.UTF_8));
    }

    public static Collection<Entry> all() {
        return new ArrayList<>(ENTRIES.values());
    }

    public static Entry get(UUID stableId) {
        return ENTRIES.get(stableId);
    }

    /** 稳定 ID → 当前实体 UUID（无实体返回 null）。 */
    public static UUID entityIdOf(UUID stableId) {
        Entry e = ENTRIES.get(stableId);
        return e == null ? null : e.entityId;
    }

    /** 登记/刷新条目（track 时调用）：按名字稳定键合并，绝不新增重复。 */
    public static Entry ensureOnline(net.minecraft.server.level.ServerPlayer player) {
        UUID stable = stableId(player.getGameProfile().getName());
        Entry e = ENTRIES.computeIfAbsent(stable, k -> new Entry(k,
                player.getGameProfile().getName(),
                player.level().dimension().location().toString(),
                player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot(),
                // 与读取侧 GameType.values()[gamemode] 保持同一 ordinal 空间
                player.gameMode.getGameModeForPlayer().ordinal(), true));
        e.name = player.getGameProfile().getName();
        e.dimension = player.level().dimension().location().toString();
        e.x = player.getX();
        e.y = player.getY();
        e.z = player.getZ();
        e.yaw = player.getYRot();
        e.pitch = player.getXRot();
        e.gamemode = player.gameMode.getGameModeForPlayer().ordinal();
        e.entityId = player.getUUID();
        e.online = true;
        return e;
    }

    /** 用坐标快照登记/更新条目（上线召回时，实体尚未存在）。 */
    public static Entry ensureOnline(UUID stable, String name, String dimension,
                                     double x, double y, double z,
                                     float yaw, float pitch, int gamemode) {
        Entry e = ENTRIES.computeIfAbsent(stable, k -> new Entry(k, name, dimension,
                x, y, z, yaw, pitch, gamemode, true));
        e.name = name;
        e.dimension = dimension;
        e.x = x;
        e.y = y;
        e.z = z;
        e.yaw = yaw;
        e.pitch = pitch;
        e.gamemode = gamemode;
        e.online = true;
        return e;
    }

    /** 下线/杀死：保留条目，仅改标记并清实体引用。 */
    public static void setOffline(UUID stableId) {
        Entry e = ENTRIES.get(stableId);
        if (e != null) {
            e.online = false;
            e.entityId = null;
        }
    }

    public static void remove(UUID stableId) {
        ENTRIES.remove(stableId);
    }

    /** 从文件加载（服务器启动时）；按稳定键重映射 + 同名去重（历史数据自清理）。 */
    public static void loadFrom(List<Entry> loaded) {
        ENTRIES.clear();
        Set<String> seenNames = new HashSet<>();
        for (Entry e : loaded) {
            String key = e.name.toLowerCase(Locale.ROOT);
            if (!seenNames.add(key)) {
                continue;
            }
            UUID stable = stableId(e.name);
            ENTRIES.put(stable, e);
        }
        FakePlayerUI.LOG.info("[fakeplayerui] roster loaded {} entries", ENTRIES.size());
    }

    /** 重建条目列表用于持久化。 */
    /**
     * 复位所有在线标志。
     * 花名册落盘时带着 online=true，但新服务端上并没有实体；
     * 不复位的话过期标志会让主界面「上线」与自动加载全部空转
     * （退出存档重进后假人无法再上线的根因）。
     */
    public static void resetOnlineFlags() {
        for (Entry e : ENTRIES.values()) {
            e.online = false;
        }
    }

    public static List<Entry> toList() {
        return new ArrayList<>(ENTRIES.values());
    }

    /** 诊断：当前条目列表字符串。 */
    public static String ids() {
        StringBuilder sb = new StringBuilder();
        for (Entry e : ENTRIES.values()) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(e.name).append('=').append(e.id)
                    .append("(ent=").append(e.entityId).append(')');
        }
        return sb.toString();
    }
}