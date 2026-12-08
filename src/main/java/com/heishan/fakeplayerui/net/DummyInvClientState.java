package com.heishan.fakeplayerui.net;

/**
 * 客户端假人背包数据缓存：保存最近一次服务端推送的全量状态与版本号。
 * 界面按版本号变化刷新，避免每帧重复解析。
 */
public final class DummyInvClientState {

    private static Payloads.DummyInvData latest;
    private static long revision;

    private DummyInvClientState() {
    }

    public static void set(Payloads.DummyInvData payload) {
        latest = payload;
        revision++;
    }

    public static Payloads.DummyInvData latest() {
        return latest;
    }

    public static long revision() {
        return revision;
    }

    /** 退世界/关闭界面时清空，避免旧数据被误用。 */
    public static void clear() {
        latest = null;
        revision++;
    }
}