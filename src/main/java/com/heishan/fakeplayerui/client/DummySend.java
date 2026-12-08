package com.heishan.fakeplayerui.client;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.net.Payloads.ClickConfig;
import com.heishan.fakeplayerui.net.Payloads.ClickSetup;
import com.heishan.fakeplayerui.net.Payloads.CareSetup;
import com.heishan.fakeplayerui.net.Payloads.CreateDummy;
import com.heishan.fakeplayerui.net.Payloads.DummyInvClick;
import com.heishan.fakeplayerui.net.Payloads.OpenDummyInv;
import com.heishan.fakeplayerui.net.Payloads.Teleport;
import com.heishan.fakeplayerui.net.Payloads.DespawnDummy;
import com.heishan.fakeplayerui.net.Payloads.DoAction;
import com.heishan.fakeplayerui.net.Payloads.MoveDummy;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.UUID;

/**
 * 客户端发送助手：所有界面操作统一经此发出意图载荷。
 * 未连接服务器或载荷不可用时静默跳过并记日志，绝不抛异常炸掉界面。
 */
public final class DummySend {

    private DummySend() {
    }

    private static void safe(Runnable send) {
        try {
            send.run();
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("send dummy payload failed: {}", t.toString());
        }
    }

    public static void create(String name, double x, double y, double z,
                              float yaw, float pitch, int gamemode, boolean op) {
        safe(() -> ClientPacketDistributor.sendToServer(new CreateDummy(name, x, y, z, yaw, pitch, gamemode, op)));
    }

    public static void despawn(UUID id) {
        safe(() -> ClientPacketDistributor.sendToServer(new DespawnDummy(id)));
    }

    public static void move(UUID id, boolean forward, boolean backward,
                            boolean left, boolean right, boolean sneak, boolean sprint) {
        safe(() -> ClientPacketDistributor.sendToServer(new MoveDummy(id, forward, backward, left, right, sneak, sprint)));
    }

    public static void action(UUID id, int kind, int arg) {
        safe(() -> ClientPacketDistributor.sendToServer(new DoAction(id, kind, arg)));
    }

    /** 左右键工作方式：side 0=左 1=右；mode 0关/1单次/2持续；interval 间隔 tick。 */
    public static void clickConfig(UUID id, int side, int mode, int interval) {
        safe(() -> ClientPacketDistributor.sendToServer(new ClickConfig(id, side, mode, interval)));
    }

    /** 方向步进传送：dir 0前/1后/2左/3右；units 距离（1/100 格，最小 0.01 格）。 */
    public static void tpStep(UUID id, int dir, int units) {
        safe(() -> ClientPacketDistributor.sendToServer(
                new Teleport(id, 0, dir, units, -1, 0, 0, 0)));
    }

    /** 维度+坐标远程传送：dimIndex -1本维度/0主世界/1下界/2末地。 */
    public static void tpTo(UUID id, int dimIndex, double x, double y, double z) {
        safe(() -> ClientPacketDistributor.sendToServer(new Teleport(id, 1, 0, 0, dimIndex, x, y, z)));
    }

    /** 左右键执行配置：两侧各自勾选 + 各自方式(0按住/1单次/2间隔) + 各自间隔（游戏刻）。 */
    public static void clickSetup(UUID id, boolean leftOn, boolean rightOn,
                                  int leftMode, int leftTicks, int rightMode, int rightTicks) {
        safe(() -> ClientPacketDistributor.sendToServer(
                new ClickSetup(id, leftOn, rightOn, leftMode, leftTicks, rightMode, rightTicks)));
    }

    /** 打开/关闭假人背包：open=true 请求全量内容，false 界面关闭归还光标物品。 */
    public static void openDummyInv(UUID entityId, boolean open) {
        safe(() -> ClientPacketDistributor.sendToServer(new OpenDummyInv(entityId, open)));
    }

    /** 假人背包槽位点击：button 0 左键 / 1 右键 / 2 滚轮选中（仅假人快捷栏切主手）。 */
    public static void dummyInvClick(UUID entityId, int section, int slot,
                                     int button, boolean shift) {
        safe(() -> ClientPacketDistributor.sendToServer(
                new DummyInvClick(entityId, section, slot, button, shift)));
    }

    /** 护理开关：自动补货 / 工具防损坏 / 自动替换工具武器。 */
    public static void careSetup(UUID id, boolean restock, boolean protect, boolean replace) {
        safe(() -> ClientPacketDistributor.sendToServer(new CareSetup(id, restock, protect, replace)));
    }
}