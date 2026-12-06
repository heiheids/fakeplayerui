package com.heishan.fakeplayerui.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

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

    private static Identifier payloadId(String path) {
        return Identifier.fromNamespaceAndPath("fakeplayerui", path);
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
                            boolean online) {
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
                    }
                },
                buf -> {
                    String backend = buf.readUtf(64);
                    int n = buf.readVarInt();
                    java.util.ArrayList<DummyInfo> list = new java.util.ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        list.add(new DummyInfo(buf.readUUID(), buf.readUtf(16),
                                buf.readUtf(128), buf.readVarInt(), buf.readBoolean()));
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
     * @param mode     0 = 方向步进（按 dir 方向移动 units/16 格）；1 = 维度+坐标远程传送
     * @param dir      mode=0 时：0 前 / 1 后 / 2 左 / 3 右（相对假人朝向）
     * @param units    mode=0 时：距离，单位 1/16 格（跟随原版 tp 精度）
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
     * 左右键执行配置：两侧各自勾选 + 各自方式 + 各自间隔毫秒。
     *
     * @param mode 0 按住 / 1 单次 / 2 间隔
     */
    public record ClickSetup(UUID id, boolean leftOn, boolean rightOn,
                             int leftMode, int leftMs, int rightMode, int rightMs)
            implements CustomPacketPayload {

        public static final Type<ClickSetup> TYPE = new Type<>(payloadId("clicksetup"));
        public static final StreamCodec<FriendlyByteBuf, ClickSetup> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.id());
                    buf.writeBoolean(p.leftOn());
                    buf.writeBoolean(p.rightOn());
                    buf.writeVarInt(p.leftMode());
                    buf.writeVarInt(p.leftMs());
                    buf.writeVarInt(p.rightMode());
                    buf.writeVarInt(p.rightMs());
                },
                buf -> new ClickSetup(buf.readUUID(), buf.readBoolean(), buf.readBoolean(),
                        buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
