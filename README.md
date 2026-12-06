# 假人UI / Fake Player UI

Minecraft 26.3 Fabric 模组：全图形化控制假人（Carpet 兼容 / 内置复刻后端自动切换），不依赖手敲指令。
A Minecraft 26.3 Fabric mod: fully graphical fake player control (Carpet-compatible / builtin replica backend auto-switch), no typing commands by hand.

---

## 中文

### 功能简介

- **假人列表**：创建、上线、下线、删除假人；下线保留假人信息（坐标/视角/游戏模式），列表不消失，方便快速召回。
- **随游戏登录**：开启后假人数据随存档保存（`saves/<世界>/fakeplayerui_dummies.json`），进游戏只自动加载标记为上线的假人。
- **控制台（快捷键 J 或列表进入）**，左右两侧布局、不暂停游戏、不遮画面：
  - 左侧 TP 移动：方向选择（前/后/左/右）+ 距离（1/16 格精度，跟随原版 tp）；四正方向朝向（北/南/东/西）；左右转身 + 度数；维度选择（本维度/主世界/下界/末地）+ 指定坐标远程传送。
  - 右侧动作：跳跃、丢单个、丢整组、换手、传送到我身边（复制坐标+视角）、清空背包（原版抛掷方式）、左右键执行配置（勾选 + 按住/单次/间隔毫秒 + 开始/停止，走 Carpet 动作 API）、生存/创造/旁观快切、关闭、杀死假人。
- **后端自动检测**：装了 Carpet 用 Carpet 假人，没装用内置复刻（`PlayerList#placeNewPlayer` + 哑连接），只允许一套生效。
- **中英双语界面**：主界面可切换语言（立即生效），语言文件随游戏语言加载。
- **Mod Menu 集成**：模组详情页显示中英简介，「模组选项」按钮直接打开假人 UI。

### 安装

1. 需要 Fabric Loader 与 Fabric API（按件模块：key-mapping / lifecycle-events / networking / command）。
2. 可选：Carpet（装了体验完整假人动作）、Mod Menu（模组页集成按钮）。
3. 把 `fakeplayerui-0.1.0.jar` 放进 `mods/`。

### 操作

- 游戏内按 **J** 打开假人 UI；或在模组菜单点「模组选项」。
- 列表行按钮：名字（在线可进控制）、上线/下线、控制、删除。
- 控制台不暂停游戏、不绘制遮罩，中央世界画面原样可见。

### 从源码构建

- JDK 25 + Gradle Wrapper：`./gradlew build`（Windows：`gradlew.bat build`）。
- 编译期依赖两个第三方 jar（仅编译、不随模组分发）：把 Carpet 与 Mod Menu 的 jar 从你的 `mods/` 复制为 `libs/carpet-compile.jar`、`libs/modmenu-compile.jar`。
- 26.3 起本体不混淆，工程使用恒等映射 `mappings/identity.tiny`。

### 许可证

GPL-3.0，见 [LICENSE](LICENSE)。

作者：黑山大叔
- bilibili：https://space.bilibili.com/19428259
- GitHub：https://github.com/heiheids

---

## English

### Features

- **Dummy list**: create / online / offline / delete dummies. Offline keeps the dummy record (position, rotation, game mode) in the list for quick re-summon.
- **Auto-login on world start**: with the toggle on, dummy data is saved into the world folder (`saves/<world>/fakeplayerui_dummies.json`) and only entries marked online are respawned automatically.
- **Control screen (key J or from the list)**, side-by-side layout, never pauses the game, no overlay:
  - Left: TP movement (direction select + distance at 1/16-block tp precision); face north/south/east/west; turn left/right by degrees; dimension pick (same/overworld/nether/end) plus exact-coordinate teleport.
  - Right: jump, drop one, drop stack, swap hands, teleport-to-me (copies position + look), clear inventory (vanilla throw), left/right click execution (enable checkboxes + hold/once/interval-ms + start/stop, via Carpet action API), survival/creative/spectator quick switch, close, kill dummy.
- **Backend auto-detection**: uses Carpet fake players when Carpet is installed, otherwise a builtin replica (`PlayerList#placeNewPlayer` + dummy connection); exactly one backend is active.
- **Bilingual UI**: switch language on the main screen (applies immediately).
- **Mod Menu integration**: bilingual mod description plus a "Mod Options" button opening the fake player UI.

### Install

1. Requires Fabric Loader and Fabric API (per-module: key-mapping / lifecycle-events / networking / command).
2. Optional: Carpet (full fake player actions), Mod Menu (mod page integration).
3. Drop `fakeplayerui-0.1.0.jar` into `mods/`.

### Usage

- Press **J** in game, or click "Mod Options" in Mod Menu.
- List row buttons: name (opens control when online), online/offline, control, delete.
- The control screen never pauses the game and draws no mask; the world stays visible in the center.

### Build from source

- JDK 25 + Gradle Wrapper: `./gradlew build` (Windows: `gradlew.bat build`).
- Two compile-only third-party jars (not shipped with the mod): copy Carpet and Mod Menu jars from your `mods/` folder to `libs/carpet-compile.jar` and `libs/modmenu-compile.jar`.
- Minecraft 26.3 is unobfuscated; the project uses the identity mappings `mappings/identity.tiny`.

### License

GPL-3.0, see [LICENSE](LICENSE).

Author: 黑山大叔 (HeiShan DaShu)
- bilibili: https://space.bilibili.com/19428259
- GitHub: https://github.com/heiheids