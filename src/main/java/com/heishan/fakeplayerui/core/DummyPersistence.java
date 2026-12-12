package com.heishan.fakeplayerui.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.config.UiConfig;
import com.heishan.fakeplayerui.net.Net;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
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
        public String entityId;
        public String name;
        public String dimension;
        public double x;
        public double y;
        public double z;
        public float yaw;
        public float pitch;
        public int gamemode;
        public boolean online;
        /** 背包快照（压缩 NBT 的 Base64；无背包数据时为 null）。 */
        public String inventoryB64;
        public boolean careRestock = true;
        public boolean careProtect = true;
        public boolean careReplace = true;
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
                if (player == null) {
                    continue;
                }
                // 花名册以「名字派生的稳定 UUID」为键，state.id() 是实体 UUID，
                // 不能直接查（此前错配导致本刷新块从未执行，背包/坐标全部丢失）
                DummyRoster.Entry e = DummyRoster.get(
                        DummyRoster.stableId(player.getGameProfile().name()));
                if (e != null) {
                    e.x = player.getX();
                    e.y = player.getY();
                    e.z = player.getZ();
                    e.yaw = player.getYRot();
                    e.pitch = player.getXRot();
                    // 与读取侧 GameType.values()[gamemode] 保持同一 ordinal 空间
                    e.gamemode = player.gameMode.getGameModeForPlayer().ordinal();
                    e.online = true;
                    // 背包快照随每次保存刷新（周期保存/下线/关机都会走到这里）
                    e.inventoryB64 = captureInventory(player);
                }
            }
            List<Record> records = new ArrayList<>();
            for (DummyRoster.Entry e : DummyRoster.toList()) {
                Record r = new Record();
                r.uuid = e.id.toString();
                r.entityId = e.entityId == null ? null : e.entityId.toString();
                r.name = e.name;
                r.dimension = e.dimension;
                r.x = e.x;
                r.y = e.y;
                r.z = e.z;
                r.yaw = e.yaw;
                r.pitch = e.pitch;
                r.gamemode = e.gamemode;
                r.online = e.online;
                r.inventoryB64 = e.inventoryB64;
        r.careRestock = e.careRestock;
        r.careProtect = e.careProtect;
        r.careReplace = e.careReplace;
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
                            // 稳定键由名字派生；文件里的旧 uuid 仅当 entityId 参考
                            DummyRoster.Entry e = new DummyRoster.Entry(
                                    DummyRoster.stableId(r.name),
                                    r.name, r.dimension, r.x, r.y, r.z,
                                    r.yaw, r.pitch, r.gamemode, r.online);
                            if (r.entityId != null && !r.entityId.isEmpty()) {
                                e.entityId = UUID.fromString(r.entityId);
                            }
                            e.inventoryB64 = r.inventoryB64;
        e.careRestock = r.careRestock;
        e.careProtect = r.careProtect;
        e.careReplace = r.careReplace;
                            entries.add(e);
                        } catch (Exception ignored) {
                            // 单条坏记录跳过
                        }
                    }
                    DummyRoster.loadFrom(entries);
                }
            }
            // 落盘时带着 online=true，但本服务端上没有实体：先记下该上线的名字，
            // 再复位过期标志，否则过期标志会让「上线」按钮与自动加载全部空转
            List<String> savedOnline = new ArrayList<>();
            for (DummyRoster.Entry e : DummyRoster.toList()) {
            if (e.online) {
            savedOnline.add(e.name);
            }
            }
            DummyRoster.resetOnlineFlags();
            if (!UiConfig.dummyAutoLogin()) {
                Net.syncDummyList();
                return;
            }
            spawnOnline(server, savedOnline);
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("[fakeplayerui] load roster failed: {}", t.toString());
        }
    }

        /** 生成落盘时在线的条目（启动自动加载用；名单由 load 在复位标志前捕获）。 */
    public static void spawnOnline(MinecraftServer server, List<String> savedOnline) {
        var backend = BackendDetector.get();
        if (backend == null) {
            return;
        }
        int spawned = 0;
        for (String name : savedOnline) {
            DummyRoster.Entry e = null;
            for (DummyRoster.Entry c : DummyRoster.toList()) {
                if (c.name.equals(name)) {
                    e = c;
                    break;
                }
            }
            if (e == null) {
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
                // 花名册按名字稳定键合并，track 内部已更新同一条目
                applyInventory(dummy, e.inventoryB64);
                FakePlayerUI.LOG.info("[fakeplayerui] roster after spawn: {}",
                        DummyRoster.ids());
                spawned++;
            }
        }
        FakePlayerUI.LOG.info("[fakeplayerui] auto-login spawned {} dummy(s)", spawned);
        Net.syncDummyList();
    }

    // ================= 背包快照（Base64 压缩 NBT，原版同款序列化配方） =================

    /**
     * 捕获玩家背包 → Base64 压缩 NBT。
     * 序列化与原版玩家存档同一配方：
     * {@code TagValueOutput.list("Inventory", ItemStackWithSlot.CODEC)} +
     * {@code SelectedItemSlot}；读取侧见 {@link #applyInventory}。
     */
    public static String captureInventory(ServerPlayer player) {
        try {
            TagValueOutput out = TagValueOutput.createWithContext(
                    ProblemReporter.DISCARDING, player.registryAccess());
            player.getInventory().save(out.list("Inventory", ItemStackWithSlot.CODEC));
            out.putInt("SelectedItemSlot", player.getInventory().getSelectedSlot());
            // 装备栏（头/胸/腿/脚/身体）+ 副手：EntityEquipment 不在 Inventory.save 覆盖范围，
            // 单独快照；用 ItemStackWithSlot（槽位序号 + 物品）只存非空槽，恢复时按序号归位。
            // 序号用 EquipmentSlot.ordinal()：枚举内唯一且稳定。不能用 getIndex()——它与
            // 主/副手槽的索引存在重叠，会把护甲错配到手上（装备跑到主手/副手的根源）。
            // EquipmentFmt=2 标记序号格式；旧格式（getIndex）快照恢复时跳过，避免错配。
            out.putInt("EquipmentFmt", 2);
            EquipmentSlot[] equipSlots = {
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                    EquipmentSlot.FEET, EquipmentSlot.BODY, EquipmentSlot.OFFHAND };
            ValueOutput.TypedOutputList<ItemStackWithSlot> equipOut =
                    out.list("Equipment", ItemStackWithSlot.CODEC);
            for (EquipmentSlot slot : equipSlots) {
                ItemStack stack = player.getItemBySlot(slot);
                if (!stack.isEmpty()) {
                    equipOut.add(new ItemStackWithSlot(slot.ordinal(), stack));
                }
            }
            CompoundTag tag = out.buildResult();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            NbtIo.writeCompressed(tag, bos);
            return Base64.getEncoder().encodeToString(bos.toByteArray());
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("[fakeplayerui] capture inventory failed: {}", t.toString());
            return null;
        }
    }

    /** 恢复 {@link #captureInventory} 捕获的背包；失败只记日志，保持现状。 */
    public static void applyInventory(ServerPlayer player, String b64) {
        if (b64 == null || b64.isEmpty()) {
            return;
        }
        try {
            CompoundTag tag;
            try (ByteArrayInputStream in =
                         new ByteArrayInputStream(Base64.getDecoder().decode(b64))) {
                tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            }
            ValueInput input = TagValueInput.create(
                    ProblemReporter.DISCARDING, player.registryAccess(), tag);
            player.getInventory().load(input.listOrEmpty("Inventory", ItemStackWithSlot.CODEC));
            player.getInventory().setSelectedSlot(input.getIntOr("SelectedItemSlot", 0));
            // 恢复装备栏 + 副手：按枚举序号归位。仅 EquipmentFmt=2 的序号格式快照才恢复；
            // 旧格式（getIndex）快照没有该标记，跳过，避免索引重叠把装备错配到主/副手。
            if (input.getIntOr("EquipmentFmt", 0) == 2) {
                for (ItemStackWithSlot entry : input.listOrEmpty("Equipment", ItemStackWithSlot.CODEC)) {
                    EquipmentSlot slot = slotByOrdinal(entry.slot());
                    if (slot != null) {
                        player.setItemSlot(slot, entry.stack());
                    }
                }
            }
            FakePlayerUI.LOG.info("[fakeplayerui] inventory restored for {}",
                    player.getGameProfile().name());
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("[fakeplayerui] apply inventory failed: {}", t.toString());
        }
    }

    /** 按枚举序号找回装备槽（与 captureInventory 写入的 ordinal() 对应；序号唯一，不会重叠）。 */
    private static EquipmentSlot slotByOrdinal(int ordinal) {
        EquipmentSlot[] slots = EquipmentSlot.values();
        return (ordinal >= 0 && ordinal < slots.length) ? slots[ordinal] : null;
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