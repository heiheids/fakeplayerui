package com.heishan.fakeplayerui.net;

import com.heishan.fakeplayerui.net.Payloads.DummyInfo;
import com.heishan.fakeplayerui.net.Payloads.DummyList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 客户端假人列表缓存：只保存服务端推送的展示信息，
 * 界面（主列表/控制台）从这里读取，不做任何实体操作。
 */
public final class ClientDummyCache {

    private static List<DummyInfo> dummies = List.of();
    private static String backendKey = "key.fakeplayerui.backend.unknown";
    /** 列表版本号：每次推送/清空自增，界面据此即时刷新。 */
    private static long revision;

    public static long revision() {
        return revision;
    }

    private ClientDummyCache() {
    }

    /** 由网络接收器在客户端线程调用。 */
    public static void set(DummyList payload) {
        dummies = Collections.unmodifiableList(new ArrayList<>(payload.dummies()));
        backendKey = payload.backendKey();
        revision++;
    }

    public static List<DummyInfo> list() {
        return dummies;
    }

    /** 当前后端描述的语言键（carpet / builtin / unknown）。 */
    public static String backendKey() {
        return backendKey;
    }

    public static void clear() {
        dummies = List.of();
        revision++;
    }
}