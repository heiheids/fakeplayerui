package com.heishan.fakeplayerui.core;

/**
 * 后端检测器（NeoForge 版）：恒返回自带复刻后端（builtin）。
 *
 * <p>Fabric 版会检测 carpet 模组并优先使用其假人实现；NeoForge 版不含
 * carpet 分支（carpet 无对应 NeoForge 后端类），仅保留同名 API 以兼容
 * 既有调用点（DummyScanner 等）。
 */
public final class BackendDetector {

    /** 自带复刻后端单例。 */
    private static final FakePlayerBackend BACKEND = new BuiltinBackend();

    private BackendDetector() {
    }

    /** 保留给旧调用点；NeoForge 版无操作。 */
    public static void detect() {
    }

    /** 当前后端（恒为 builtin）。 */
    public static FakePlayerBackend get() {
        return BACKEND;
    }

    /** carpet 是否安装：NeoForge 版恒 false。 */
    public static boolean carpetPresent() {
        return false;
    }

    /** 后端描述键（语言文件 backend.builtin）。 */
    public static String describe() {
        return "builtin";
    }
}