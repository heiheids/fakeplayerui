package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * 后端检测器：决定本模组使用哪一套假人基础功能。
 *
 * <p>规则（单一生效原则）：
 * <ul>
 *   <li>检测到 carpet 模组（mod id = carpet）且其假人类可用 → 使用 carpet 的假人；</li>
 *   <li>否则 → 使用自带复刻假人。</li>
 * </ul>
 * 两套后端互斥，绝不会同时生效，避免双份假人基础功能冲突。
 */
public final class BackendDetector {

    /** carpet 模组的 fabric mod id。 */
    private static final String CARPET_MOD_ID = "carpet";

    /** carpet 假人核心类（编译期来自 libs/carpet-compile.jar，运行期由 carpet 提供）。 */
    private static final String CARPET_FAKE_CLASS = "carpet.patches.EntityPlayerMPFake";

    private static FakePlayerBackend backend;

    /** carpet 模组是否已加载（detect 之后才有值）。 */
    private static boolean carpetLoaded;

    private BackendDetector() {
    }

    /** 在服务端初始化阶段调用一次，确定并锁定后端。 */
    public static void detect() {
        if (backend != null) {
            return;
        }
        carpetLoaded = isCarpetModLoaded();
        if (carpetLoaded && carpetApiUsable()) {
            // 只有 carpet 确认存在时才触碰引用 carpet 类型的类，避免 NoClassDefFoundError
            backend = new CarpetBackend();
        } else {
            backend = new BuiltinBackend();
        }
    }

    /** carpet 模组是否安装（扫描器等辅助功能用；不要求 API 可用）。 */
    public static boolean carpetPresent() {
        return carpetLoaded;
    }

    private static boolean isCarpetModLoaded() {
        try {
            return FabricLoader.getInstance().isModLoaded(CARPET_MOD_ID);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean carpetApiUsable() {
        if (!isCarpetModLoaded()) {
            return false;
        }
        try {
            // 进一步确认静态生成方法存在，防止版本不兼容的 carpet 静默失效
            Class<?> c = Class.forName(CARPET_FAKE_CLASS);
            c.getMethod("createFake", String.class, MinecraftServer.class, Vec3.class,
                    double.class, double.class, ResourceKey.class, GameType.class, boolean.class);
            return true;
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("carpet loaded but fake player API unusable, fallback to builtin: {}", t.toString());
            return false;
        }
    }

    /** 当前激活的后端；未初始化时返回 null（正常流程不会发生）。 */
    public static FakePlayerBackend get() {
        return backend;
    }

    /** 给日志/界面用的后端描述（语言键）。 */
    public static String describe() {
        return backend == null ? "key.fakeplayerui.backend.unknown"
                : "key.fakeplayerui.backend." + backend.id();
    }
}