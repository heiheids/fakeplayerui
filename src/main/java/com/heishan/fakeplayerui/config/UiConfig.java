package com.heishan.fakeplayerui.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.heishan.fakeplayerui.FakePlayerUI;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 界面配置：语言选择（自动 / 中文 / 英文）。
 *
 * <p>存储位置：config/fakeplayerui.json。用游戏自带的 Gson，不引入第三方库。
 * 语言解析规则见 {@link #resolveLanguage()}：
 * auto = 跟随游戏语言（游戏语言以 zh 开头 → 中文，否则英文）。
 */
public final class UiConfig {

    /** 语言设置取值。 */
    public static final String LANG_AUTO = "auto";
    public static final String LANG_ZH = "zh_cn";
    public static final String LANG_EN = "en_us";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve(FakePlayerUI.MOD_ID + ".json");
    }

    /** 内存中的当前设置（加载失败时保持默认，不影响游戏）。 */
    private static Data data = new Data();

    /** 可序列化的配置结构。 */
    public static final class Data {
        public String language = LANG_AUTO;
        /** 假人随游戏登录：退出保存、启动自动加载。 */
        public boolean dummyAutoLogin;
    }

    /** 模组初始化时调用一次。 */
    public static void load() {
        Path path = configFile();
        try {
            if (Files.exists(path)) {
                Data loaded = GSON.fromJson(Files.readString(path), Data.class);
                if (loaded != null && loaded.language != null) {
                    data = loaded;
                }
            } else {
                save();
            }
        } catch (Exception e) {
            FakePlayerUI.LOG.warn("config load failed, using defaults: {}", e.toString());
        }
    }

    public static void save() {
        try {
            Files.createDirectories(configFile().getParent());
            Files.writeString(configFile(), GSON.toJson(data));
        } catch (IOException e) {
            FakePlayerUI.LOG.warn("config save failed: {}", e.toString());
        }
    }

    public static String languageSetting() {
        return data.language;
    }

    /** 假人随游戏登录开关。 */
    public static boolean dummyAutoLogin() {
        return data.dummyAutoLogin;
    }

    public static void setDummyAutoLogin(boolean v) {
        data.dummyAutoLogin = v;
        save();
    }

    /** 切换语言：auto → zh_cn → en_us → auto，并持久化。返回新取值。 */
    public static String cycleLanguage() {
        data.language = switch (data.language) {
            case LANG_AUTO -> LANG_ZH;
            case LANG_ZH -> LANG_EN;
            default -> LANG_AUTO;
        };
        save();
        return data.language;
    }

    /**
     * 解析实际生效的语言代码。
     *
     * @param gameLanguage 游戏当前语言（如 zh_cn / en_us），由客户端传入
     */
    public static String resolveLanguage(String gameLanguage) {
        return switch (data.language) {
            case LANG_ZH -> LANG_ZH;
            case LANG_EN -> LANG_EN;
            default -> (gameLanguage != null && gameLanguage.toLowerCase().startsWith("zh"))
                    ? LANG_ZH : LANG_EN;
        };
    }
}