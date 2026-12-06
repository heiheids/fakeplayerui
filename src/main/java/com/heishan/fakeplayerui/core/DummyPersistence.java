package com.heishan.fakeplayerui.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.config.UiConfig;
import com.heishan.fakeplayerui.net.Net;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 假人花名册持久化：世界文件夹内 fakeplayerui_dummies.json（Gson）。
 *
 * <p>记录全部花名册条目（含下线），每条带在线标记；
 * 游戏登录只自动加载标记为上线的条目。
 */
public final class DummyPersistence {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** JSON 记录结构。 */
    public static final class Record {
        public String uuid;
        public String name;
        public String dimension;
        public double x;
        public double y;
        public double z;
        public float yaw;
        public float pitch;
        public int gamemode;
        public boolean online;
    }

    private DummyPersistence() {
    }

    private static Path file(MinecraftServer server) {
        // 按用户要求：记录数据存放在对应存档文件夹内（与 level.dat 同目录）
        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("fakeplayerui_dummies.json");
    }

    /** 把在线假人的最新坐标快照回花名册后写文件。 */
    public static void save(MinecraftServer server) {
        try {
            for (DummyState state : DummyRegistry.all()) {
                ServerPlayer player = ServerAccess.player(state.id());
                DummyRoster.Entry e = DummyRoster.get(state.id());
                if (player != null && e != null) {
                    e.x = player.getX();
                    e.y = player.getY();
                    e.z = player.getZ();
                    e.yaw = player.getYRot();
                    e.pitch = player.getXRot();
                    e.gamemode = player.gameMode.getGameModeForPlayer().getId();
                    e.online = true;
                }
            }
            List<Record> records = new ArrayList<>();
            for (DummyRoster.Entry e : DummyRoster.toList()) {
                Record r = new Record();
                r.uuid = e.id.toString();
                r.name = e.name;
                r.dimension = e.dimension;
                r.x = e.x;
                r.y = e.y;
                r.z = e.z;
                r.yaw = e.yaw;
                r.pitch = e.pitch;
                r.gamemode = e.gamemode;
                r.online = e.online;
                records.add(r);
            }
            Path path = file(server);
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(records));
            FakePlayerUI.LOG.info("[fakeplayerui] saved {} roster entries to {}",
                    records.size(), path);
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("[fakeplayerui] save roster failed: {}", t.toString());
        }
    }

    /** 服务器启动后调用：读花名册；自动登录开启时生成上线条目。 */
    public static void load(MinecraftServer server) {
        try {
            Path path = file(server);
            if (Files.exists(path)) {
                List<Record> records = GSON.fromJson(Files.readString(path),
                        new TypeToken<List<Record>>() {
                        }.getType());
                if (records != null) {
                    List<DummyRoster.Entry> entries = new ArrayList<>();
                    for (Record r : records) {
                        try {
                            entries.add(new DummyRoster.Entry(UUID.fromString(r.uuid),
                                    r.name, r.dimension, r.x, r.y, r.z,
                                    r.yaw, r.pitch, r.gamemode, r.online));
                        } catch (Exception ignored) {
                            // 单条坏记录跳过
                        }
                    }
                    DummyRoster.loadFrom(entries);
                }
            }
            if (!UiConfig.dummyAutoLogin()) {
                Net.syncDummyList();
                return;
            }
            spawnOnline(server);
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("[fakeplayerui] load roster failed: {}", t.toString());
        }
    }

    /** 生成花名册中所有上线条目（启动自动加载与「上线」按钮共用）。 */
    public static void spawnOnline(MinecraftServer server) {
        var backend = BackendDetector.get();
        if (backend == null) {
            return;
        }
        int spawned = 0;
        for (DummyRoster.Entry e : DummyRoster.toList()) {
            if (!e.online) {
                continue;
            }
            if (server.getPlayerList().getPlayerByName(e.name) != null) {
                continue;
            }
            ServerLevel level = findLevel(server, e.dimension);
            if (level == null) {
                continue;
            }
            GameType gamemode = GameType.values()[
                    Math.max(0, Math.min(GameType.values().length - 1, e.gamemode))];
            ServerPlayer dummy = backend.spawn(server, level, e.name,
                    new Vec3(e.x, e.y, e.z), e.yaw, e.pitch, gamemode, false);
            if (dummy != null) {
                DummyRegistry.track(dummy);
                spawned++;
            }
        }
        FakePlayerUI.LOG.info("[fakeplayerui] auto-login spawned {} dummy(s)", spawned);
        Net.syncDummyList();
    }

    /** 按维度标识找世界，找不到返回 null。 */
    public static ServerLevel findLevel(MinecraftServer server, String dimensionId) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(dimensionId)) {
                return level;
            }
        }
        return null;
    }
}