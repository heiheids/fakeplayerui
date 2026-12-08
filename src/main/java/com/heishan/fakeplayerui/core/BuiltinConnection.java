package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.util.debugchart.LocalSampleLogger;

import javax.crypto.Cipher;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.function.Consumer;

/**
 * 自带后端的「哑连接」：一个不经过任何真实网络的 Connection 替身。
 *
 * <p>目的：让 {@code PlayerList#placeNewPlayer} 这类原版入列流程可以走通，
 * 而所有出向数据包都被静默丢弃（假人没有真实客户端可收）。
 * 只覆写会触碰真实管道/网络的方法，其余保持父类行为。
 */
public final class BuiltinConnection extends Connection {

    /** 假人没有真实远端，给一个无害的回环地址供日志与展示使用。 */
    private static final SocketAddress FAKE_ADDRESS = new InetSocketAddress("127.0.0.1", 0);

    public BuiltinConnection() {
        super(PacketFlow.SERVERBOUND);
        // 复刻 carpet FakeClientConnection：挂一个 EmbeddedChannel，
        // 让 isOpen() 等查询返回 true（传送球等机制可用），且不触发真实管道。
        try {
            java.lang.reflect.Field f = Connection.class.getDeclaredField("channel");
            f.setAccessible(true);
            f.set(this, new io.netty.channel.embedded.EmbeddedChannel());
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("builtin connection channel init failed: {}", t.toString());
        }
    }

    // —— 出向数据：全部静默丢弃 ——
    @Override
    public void send(Packet<?> packet) {
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener) {
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
    }

    @Override
    public void flushChannel() {
    }

    // —— 管道/协议装载：假人不装任何真实管道 ——
    @Override
    public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> info, T listener) {
    }

    @Override
    public void setupOutboundProtocol(ProtocolInfo<?> info) {
    }

    @Override
    public void setListenerForServerboundHandshake(PacketListener listener) {
    }

    @Override
    public void setupCompression(int id, boolean enabled) {
    }

    @Override
    public void setEncryptionKey(Cipher incoming, Cipher outgoing) {
    }

    @Override
    public void setReadOnly() {
    }

    // —— 生命周期：永远「已连接」，断开时什么都不做 ——
    @Override
    public void tick() {
    }

    @Override
    protected void tickSecond() {
    }

    @Override
    public void disconnect(Component reason) {
    }

    @Override
    public void disconnect(DisconnectionDetails details) {
    }

    @Override
    public void handleDisconnection() {
    }

    @Override
    public boolean isConnected() {
        return true;
    }

    @Override
    public boolean isConnecting() {
        return false;
    }

    @Override
    public boolean isMemoryConnection() {
        return true;
    }

    @Override
    public void runOnceConnected(Consumer<Connection> runnable) {
        // 已处于「连接完成」状态，立即执行等待者
        runnable.accept(this);
    }

    // —— 展示/统计：给无害默认值 ——
    @Override
    public SocketAddress getRemoteAddress() {
        return FAKE_ADDRESS;
    }

    @Override
    public String getLoggableAddress(boolean withPort) {
        return "builtin-fake";
    }

    @Override
    public PacketFlow getReceiving() {
        return PacketFlow.SERVERBOUND;
    }

    @Override
    public PacketFlow getSending() {
        return PacketFlow.CLIENTBOUND;
    }

    @Override
    public float getAverageReceivedPackets() {
        return 0.0F;
    }

    @Override
    public float getAverageSentPackets() {
        return 0.0F;
    }

    @Override
    public void setBandwidthLogger(LocalSampleLogger logger) {
    }
}