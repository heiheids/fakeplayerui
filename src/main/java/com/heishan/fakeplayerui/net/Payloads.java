package com.heishan.fakeplayerui.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * 网络载荷定义：客户端意图（C2S）与服务端同步（S2C）。
 *
 * <p>所有载荷都是不可变 record + 手写 StreamCodec，不引入任何序列化库。
 * 载荷 ID 以模组 ID 为命名空间。
 */
public final class Payloads {

    private Payloads() {
    }

    private static ResourceLocation payloadId(String path) {
        return ResourceLocation.fromNamespaceAndPath("fakeplayerui", path);
    }

    // ================= C2S：创建假人 =================

    /** 创建一个假人。gamemode 用序号（0=冒险 1=生存 2=创造 3=旁观）。 */
    public record CreateDummy(String name, double x, double y, double z,
                              float yaw, float pitch, int gamemode, boolean op)
            implements CustomPacketPayload {

        public static final Type<CreateDummy> TYPE = new Type<>(payloadId("create"));
        public static final StreamCodec<FriendlyByteBuf, CreateDummy> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.name(), 16);
                    buf.writeDouble(p.x());
                    buf.writeDouble(p.y());
                    buf.writeDouble(p.z());
                    buf.writeFloat(p.yaw());
                    buf.writeFloat(p.pitch());
                    buf.writeVarInt(p.gamemode());
                    buf.writeBoolean(p.op());
                },
                buf -> new CreateDummy(buf.readUtf(16), buf.readDouble(), buf.readDouble(),
                        buf.readDouble(), buf.readFloat(), buf.readFloat(),
                        buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ================= C2S：移除假人 =================

    public record DespawnDummy(UUID id) implements CustomPacketPayload {

        public static final Type<DespawnDummy> TYPE = new Type<>(payloadId("despawn"));
        public static final StreamCodec<FriendlyByteBuf, DespawnDummy> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeUUID(p.id()),
                buf -> new DespawnDummy(buf.readUUID()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ================= C2S：移动意图（持续状态） =================

    public record MoveDummy(UUID id, boolean forward, boolean backward,
                            boolean left, boolean right, boolean sneak, boolean sprint)
            implements CustomPacketPayload {

        public static final Type<MoveDummy> TYPE = new Type<>(payloadId("move"));
        public static final StreamCodec<FriendlyByteBuf, MoveDummy> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.id());
                    buf.writeBoolean(p.forward());
                    buf.writeBoolean(p.backward());
                    buf.writeBoolean(p.left());
                    buf.writeBoolean(p.right());
                    buf.writeBoolean(p.sneak());
                    buf.writeBoolean(p.sprint());
                },
                buf -> new MoveDummy(buf.readUUID(), buf.readBoolean(), buf.readBoolean(),
                        buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ================= C2S：一次性动作 =================

    public record DoAction(UUID id, int kind, int arg) implements CustomPacketPayload {

        public static final Type<DoAction> TYPE = new Type<>(payloadId("action"));
        public static final StreamCodec<FriendlyByteBuf, DoAction> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.id());
                    buf.writeVarInt(p.kind());
                    buf.writeVarInt(p.arg());
                },
                buf -> new DoAction(buf.readUUID(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ================= S2C：假人列表同步 =================

    /** 单个假人的展示信息。 */
    public record DummyInfo(UUID id, String name, String dimension, int gamemode,
                            boolean online, float hp, float maxHp,
                            int food, int maxFood, boolean running,
                            UUID entityId,
                            boolean careRestock, boolean careProtect,
                            boolean careReplace,
                            /** 自动钓鱼是否开启（单按钮字样由它决定）。 */
                            boolean fishing) {
    }

    public record DummyList(List<DummyInfo> dummies, String backendKey) implements CustomPacketPayload {

        public static final Type<DummyList> TYPE = new Type<>(payloadId("list"));
        public static final StreamCodec<FriendlyByteBuf, DummyList> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.backendKey(), 64);
                    buf.writeVarInt(p.dummies().size());
                    for (DummyInfo d : p.dummies()) {
                        buf.writeUUID(d.id());
                        buf.writeUtf(d.name(), 16);
                        buf.writeUtf(d.dimension(), 128);
                        buf.writeVarInt(d.gamemode());
                        buf.writeBoolean(d.online());
                        buf.writeFloat(d.hp());
                        buf.writeFloat(d.maxHp());
                        buf.writeVarInt(d.food());
                        buf.writeVarInt(d.maxFood());
                        buf.writeBoolean(d.running());
                        buf.writeBoolean(d.entityId() != null);
                        if (d.entityId() != null) {
                            buf.writeUUID(d.entityId());
                        }
                        buf.writeBoolean(d.careRestock());
                        buf.writeBoolean(d.careProtect());
                        buf.writeBoolean(d.careReplace());
                        buf.writeBoolean(d.fishing());
                    }
                },
                buf -> {
                    String backend = buf.readUtf(64);
                    int n = buf.readVarInt();
                    java.util.ArrayList<DummyInfo> list = new java.util.ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        list.add(new DummyInfo(buf.readUUID(), buf.readUtf(16),
                                buf.readUtf(128), buf.readVarInt(), buf.readBoolean(),
                                buf.readFloat(), buf.readFloat(),
                                buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
                                buf.readBoolean() ? buf.readUUID() : null,
                                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
                                buf.readBoolean()));
                    }
                    return new DummyList(list, backend);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ================= C2S：左右键工作方式配置 =================

    /**
     * 设置某侧按键的工作方式与间隔。
     *
     * @param side     0 = 左键，1 = 右键
     * @param mode     0 关 / 1 单次 / 2 持续
     * @param interval 持续模式的间隔（tick），mode != 2 时忽略
     */
    public record ClickConfig(UUID id, int side, int mode, int interval)
            implements CustomPacketPayload {

        public static final Type<ClickConfig> TYPE = new Type<>(payloadId("clickcfg"));
        public static final StreamCodec<FriendlyByteBuf, ClickConfig> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.id());
                    buf.writeVarInt(p.side());
                    buf.writeVarInt(p.mode());
                    buf.writeVarInt(p.interval());
                },
                buf -> new ClickConfig(buf.readUUID(), buf.readVarInt(),
                        buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ================= C2S：传送移动 =================

    /**
     * 传送移动请求。
     *
     * @param mode     0 = 方向步进（按 dir 方向移动 units/100 格）；1 = 维度+坐标远程传送
     * @param dir      mode=0 时：0 前 / 1 后 / 2 左 / 3 右（相对假人朝向）
     * @param units    mode=0 时：距离，单位 1/100 格（最小步进 0.01 格）
     * @param dimIndex mode=1 时：-1 本维度 / 0 主世界 / 1 下界 / 2 末地
     * @param x        mode=1 时：目标坐标
     */
    public record Teleport(UUID id, int mode, int dir, int units,
                           int dimIndex, double x, double y, double z)
            implements CustomPacketPayload {

        public static final Type<Teleport> TYPE = new Type<>(payloadId("teleport"));
        public static final StreamCodec<FriendlyByteBuf, Teleport> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.id());
                    buf.writeVarInt(p.mode());
                    buf.writeVarInt(p.dir());
                    buf.writeVarInt(p.units());
                    buf.writeVarInt(p.dimIndex());
                    buf.writeDouble(p.x());
                    buf.writeDouble(p.y());
                    buf.writeDouble(p.z());
                },
                buf -> new Teleport(buf.readUUID(), buf.readVarInt(), buf.readVarInt(),
                        buf.readVarInt(), buf.readVarInt(), buf.readDouble(),
                        buf.readDouble(), buf.readDouble()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ================= C2S：左右键执行配置 =================

    /**
     * 左右键执行配置：两侧各自勾选 + 各自方式 + 各自间隔（游戏刻）。
     *
     * @param mode 0 按住 / 1 单次 / 2 间隔
     */
    public record ClickSetup(UUID id, boolean leftOn, boolean rightOn,
                             int leftMode, int leftTicks, int rightMode, int rightTicks)
            implements CustomPacketPayload {

        public static final Type<ClickSetup> TYPE = new Type<>(payloadId("clicksetup"));
        public static final StreamCodec<FriendlyByteBuf, ClickSetup> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.id());
                    buf.writeBoolean(p.leftOn());
                    buf.writeBoolean(p.rightOn());
                    buf.writeVarInt(p.leftMode());
                    buf.writeVarInt(p.leftTicks());
                    buf.writeVarInt(p.rightMode());
                    buf.writeVarInt(p.rightTicks());
                },
                buf -> new ClickSetup(buf.readUUID(), buf.readBoolean(), buf.readBoolean(),
                        buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ================= 假人背包（右键打开 / 槽位操作 / 状态同步） =================

    /**
     * 统一槽位编号（两侧分区各自独立编号）：
     * 假人区 0-4 装备（头/胸/腿/脚/副手），5-31 主背包 27 格，32-40 快捷栏 9 格；
     * 玩家区 0-26 主背包 27 格，27-35 快捷栏 9 格。
     */
    public static final int DUMMY_INV_SLOTS = 41;
    public static final int PLAYER_INV_SLOTS = 36;
    /** 假人区装备槽数量（头/胸/腿/脚/副手）。 */
    public static final int DUMMY_EQUIP_COUNT = 5;
    /** 假人区主背包起始编号。 */
    public static final int DUMMY_MAIN_START = 5;
    /** 假人区快捷栏起始编号。 */
    public static final int DUMMY_HOTBAR_START = 32;

    /** 打开/关闭假人背包：open=true 请求数据，false 界面关闭（服务端归还光标物品）。 */
    public record OpenDummyInv(UUID entityId, boolean open)
            implements CustomPacketPayload {

        public static final Type<OpenDummyInv> TYPE = new Type<>(payloadId("openinv"));
        public static final StreamCodec<FriendlyByteBuf, OpenDummyInv> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.entityId());
                    buf.writeBoolean(p.open());
                },
                buf -> new OpenDummyInv(buf.readUUID(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * 槽位点击意图：button 0 左键 / 1 右键 / 2 滚轮选中（仅假人快捷栏）。
     * 物品运算全部由服务端权威执行，客户端只发意图。
     */
    public record DummyInvClick(UUID entityId, int section, int slot,
                                int button, boolean shift)
            implements CustomPacketPayload {

        public static final Type<DummyInvClick> TYPE = new Type<>(payloadId("invclick"));
        public static final StreamCodec<FriendlyByteBuf, DummyInvClick> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.entityId());
                    buf.writeVarInt(p.section());
                    buf.writeVarInt(p.slot());
                    buf.writeVarInt(p.button());
                    buf.writeBoolean(p.shift());
                },
                buf -> new DummyInvClick(buf.readUUID(), buf.readVarInt(),
                        buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 单格数据：编号 + 物品。 */
    public record SlotEntry(int index, ItemStack stack) {

        static void write(FriendlyByteBuf buf, SlotEntry e) {
            buf.writeVarInt(e.index());
            writeStack(buf, e.stack());
        }

        static SlotEntry read(FriendlyByteBuf buf) {
            return new SlotEntry(buf.readVarInt(), readStack(buf));
        }
    }

    /** 背包全量状态：两侧槽位 + 当前选中快捷栏（假人主手）+ 光标物品 + 是否仍打开。 */
    public record DummyInvData(UUID entityId, SlotEntry[] slots, int selected,
                               ItemStack cursor, boolean open)
            implements CustomPacketPayload {

        public static final Type<DummyInvData> TYPE = new Type<>(payloadId("invdata"));
        public static final StreamCodec<FriendlyByteBuf, DummyInvData> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.entityId());
                    buf.writeVarInt(p.slots().length);
                    for (SlotEntry e : p.slots()) {
                        SlotEntry.write(buf, e);
                    }
                    buf.writeVarInt(p.selected());
                    writeStack(buf, p.cursor());
                    buf.writeBoolean(p.open());
                },
                buf -> {
                    UUID entityId = buf.readUUID();
                    int n = buf.readVarInt();
                    SlotEntry[] slots = new SlotEntry[n];
                    for (int i = 0; i < n; i++) {
                        slots[i] = SlotEntry.read(buf);
                    }
                    int selected = buf.readVarInt();
                    ItemStack cursor = readStack(buf);
                    boolean open = buf.readBoolean();
                    return new DummyInvData(entityId, slots, selected, cursor, open);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // —— 物品编解码辅助 ——
    // ItemStack 的流编解码器要求注册感知缓冲区（游玩载荷运行时实例即其子类），
    // 且拒绝编码空 ItemStack：先写存在性标志，仅非空时编码（空槽/空光标只占 1 字节）。

    /** 护理开关配置：C2S 切换自动补货 / 工具防损坏 / 自动替换工具武器。 */
    public record CareSetup(UUID id, boolean restock, boolean protect, boolean replace)
            implements CustomPacketPayload {

        public static final Type<CareSetup> TYPE = new Type<>(payloadId("caresetup"));
        public static final StreamCodec<FriendlyByteBuf, CareSetup> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.id());
                    buf.writeBoolean(p.restock());
                    buf.writeBoolean(p.protect());
                    buf.writeBoolean(p.replace());
                },
                buf -> new CareSetup(buf.readUUID(), buf.readBoolean(),
                        buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static void writeStack(FriendlyByteBuf buf, ItemStack stack) {
        boolean present = stack != null && !stack.isEmpty();
        buf.writeBoolean(present);
        if (present) {
            ItemStack.STREAM_CODEC.encode((net.minecraft.network.RegistryFriendlyByteBuf) buf, stack);
        }
    }

    private static ItemStack readStack(FriendlyByteBuf buf) {
        return buf.readBoolean()
                ? ItemStack.STREAM_CODEC.decode((net.minecraft.network.RegistryFriendlyByteBuf) buf)
                : ItemStack.EMPTY;
    }
}
