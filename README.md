# 假人UI / Fake Player UI

Minecraft 模组：全图形化控制假人，不依赖手敲指令。版本分支：Fabric 26.3（main）/ NeoForge 26.3（neoforge）/ NeoForge 1.21.1（neoforge-1.21.1）/ Fabric 26.4（fabric-26.4）/ NeoForge 26.4（neoforge-26.4）。
A Minecraft mod: fully graphical fake player control, no typing commands by hand. Version branches: Fabric 26.3 (`main`) / NeoForge 26.3 (`neoforge`) / NeoForge 1.21.1 (`neoforge-1.21.1`) / Fabric 26.4 (`fabric-26.4`) / NeoForge 26.4 (`neoforge-26.4`).
<img width="1280" height="720" alt="2026-12-08_18 09 17" src="https://github.com/user-attachments/assets/b6c2a07e-650c-4de7-9ab6-c176e49a05af" />
<img width="1280" height="720" alt="2026-12-08_18 09 22" src="https://github.com/user-attachments/assets/6c6e7b0b-7ca0-4e96-ae6c-e690d94504eb" />
<img width="1280" height="720" alt="2026-12-08_18 09 31" src="https://github.com/user-attachments/assets/5ba2c605-b26e-4fdd-a962-edd5067eff11" />

---

## 中文

### 功能简介

- **假人列表**：创建、上线、下线、删除假人；下线保留假人信息（坐标/视角/游戏模式），列表不消失，方便快速召回。
- **随游戏登录**：开启后假人数据随存档保存（`saves/<世界>/fakeplayerui_dummies.json`），进游戏只自动加载标记为上线的假人。
- **背包与装备持久化**：假人的背包、装备栏（头/胸/腿/脚/身体）与副手物品随存档保存；退出存档重进、上下线后完整恢复，不会丢失，也不会被错配到主手/副手。
- **控制台（快捷键 J 或列表进入）**，左右两侧布局、不暂停游戏、不遮画面：
  - 左侧 TP 移动：方向选择（前/后/左/右）+ 距离（1/16 格精度，跟随原版 tp）；四正方向朝向（北/南/东/西）；左右转身 + 度数；**视线俯仰调节（抬头/低头勾选 + 度数，夹原版 [-90,90] 范围）**；维度选择（本维度/主世界/下界/末地）+ 指定坐标远程传送。
  - 右侧动作：跳跃、丢单个、丢整组、换手、传送到我身边（复制坐标+视角）、清空背包（原版抛掷方式）、左右键执行配置（勾选 + 按住/单次/间隔毫秒 + 开始/停止）、生存/创造/旁观快切、关闭、杀死假人。
  - **护理三开关**：自动补货（手持方块低于 8 个自动合并补满）、工具防损坏（剩余耐久低于 10 收回背包）、自动替换工具武器（主手工具损坏/消失后从背包换回同类；副手只补方块不补工具）。
- **假人背包界面**：查看与整理假人背包、界面内左右键操作；周期同步实时刷新界面外变化；E 键或关闭按钮退出。
- **耐久消耗**：挖掘每破坏一方块消耗手持工具 1 点耐久；攻击按原版规则消耗（原版链未消耗时按每次 1 点补齐）。
- **手部优先拾取**：掉落物优先进空主手、再空副手、最后进背包。
- **召唤模式跟随召唤者**：新建假人的游戏模式与召唤者当前模式相同；控制台模式快切支持旁观；副手持食物/药水可直接右键使用（按住吃/喝）；退出存档重进后假人可重新上线。
- **后端自动检测**：装了 Carpet 用 Carpet 假人，没装用内置复刻（`PlayerList#placeNewPlayer` + 哑连接），只允许一套生效。
- **与 Carpet 的关系**：Carpet（gnembon 开发，MIT 许可）为可选依赖；本模组的内置后端**复刻了 Carpet 假人的入列流程**（`EntityPlayerMPFake.createFake` 的 placeNewPlayer 顺序与 `FakeClientConnection` 的 EmbeddedChannel 哑连接写法），Carpet 源码见 https://github.com/gnembon/fabric-carpet 。Carpet 的部分以 MIT 许可并入本模组（整体 GPL-3.0），署名保留于此。
- **中英双语界面**：主界面可切换语言（立即生效），语言文件随游戏语言加载。
- **Mod Menu 集成**：模组详情页显示中英简介，「模组选项」按钮直接打开假人 UI。

### 版本与分支

- **Fabric 版**：本仓库 `main` 分支（Fabric Loader + Fabric API；Carpet 可选）。
- **NeoForge 版**：本仓库 `neoforge` 分支（NeoForge 26.3；仅内置复刻后端，无 Carpet 路径）。
- **NeoForge 1.21.1 版**：本仓库 `neoforge-1.21.1` 分支（NeoForge 21.1 / MC 1.21.1；仅内置复刻后端）。
- **Fabric 26.4 版**：本仓库 `fabric-26.4` 分支。**NeoForge 26.4 版**：本仓库 `neoforge-26.4` 分支。五分支源码独立、互不混合。

### 构建产物（v0.2.3，5 个）

`fakeplayerui-fabric-26.3-0.2.3.jar`、`fakeplayerui-neoforge-26.3-0.2.3.jar`、`fakeplayerui-neoforge-1.21.1-0.2.3.jar`、`fakeplayerui-fabric-26.4-0.2.3.jar`、`fakeplayerui-neoforge-26.4-0.2.3.jar`

### v0.2.3 变更

- 假人列表顶部新增一行提示：右键假人可以打开它的背包并设置自动钓鱼。
- 五个版本同步（Fabric 26.3/26.4、NeoForge 26.3/26.4、NeoForge 1.21.1）。

### v0.2.2 变更

- 新增背包与装备持久化：假人的背包、装备栏（头/胸/腿/脚/身体）与副手物品随存档保存，退出重进、上下线后完整恢复。
- 修复装备被错配到主手/副手的问题：槽位标识改用枚举序号（ordinal），避免与主/副手槽索引冲突；旧格式快照自动跳过、不再错配。
- 以上五个版本同步（Fabric 26.3/26.4、NeoForge 26.3/26.4、NeoForge 1.21.1）。

### v0.2.1 变更

- 召唤模式跟随召唤者当前游戏模式（创建界面不再选模式）。
- 修复旁观模式切换落到冒险（按钮索引错位）。
- 副手食物/药水可直接右键使用。
- 修复关闭存档时假人在线、重进后无法点上线（花名册过期在线标志复位，五版本同步）。
- 修复 1.21.1 版装备栏空槽底图缺材质棋盘格（改方块图集配方）。

### 安装

1. Fabric 版：需要 Fabric Loader 与 Fabric API（按件模块：key-mapping / lifecycle-events / networking / command）；可选 Carpet、Mod Menu。
2. NeoForge 版：需要对应版本的 NeoForge（`neoforge` / `neoforge-26.4` / `neoforge-1.21.1` 分支构建）。
3. 把对应分支构建的 `fakeplayerui-<loader>-<mc>-0.2.3.jar`（如 `fakeplayerui-fabric-26.3-0.2.3.jar`）放进 `mods/`。

### 操作

- 游戏内按 **J** 打开假人 UI；或在模组菜单点「模组选项」。
- 列表行按钮：名字（在线可进控制）、上线/下线、控制、删除。
- 控制台不暂停游戏、不绘制遮罩，中央世界画面原样可见。
- 假人背包界面按 **E** 或点关闭按钮退出。

### 从源码构建

- JDK + Gradle Wrapper：`./gradlew build`（Windows：`gradlew.bat build`）。Fabric 26.x 需 JDK 25（fabric-loom 要求），NeoForge 26.x / 1.21.1 用 JDK 21。
- Fabric 分支编译期依赖两个第三方 jar（仅编译、不随模组分发）：把 Carpet 与 Mod Menu 的 jar 从你的 `mods/` 复制为 `libs/carpet-compile.jar`、`libs/modmenu-compile.jar`。
- NeoForge 分支使用 ModDevGradle 插件，无需额外编译期 jar。
- `neoforge-1.21.1` 分支：JDK 21 + NeoForge 21.1（MC 1.21.1），ModDevGradle 自动 Mojang 映射。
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
- **Inventory & equipment persistence**: the dummy's inventory, equipment slots (head / chest / legs / feet / body) and off-hand are saved with the world; after re-entering a world or toggling online/offline they are fully restored — never lost, and never mis-assigned to the main hand / off-hand.
- **Control screen (key J or from the list)**, side-by-side layout, never pauses the game, no overlay:
  - Left: TP movement (direction select + distance at 1/16-block tp precision); face north/south/east/west; turn left/right by degrees; **view pitch adjustment (look up / look down select + degrees, clamped to the vanilla [-90,90] range)**; dimension pick (same/overworld/nether/end) plus exact-coordinate teleport.
  - Right: jump, drop one, drop stack, swap hands, teleport-to-me (copies position + look), clear inventory (vanilla throw), left/right click execution (enable checkboxes + hold/once/interval-ms + start/stop), survival/creative/spectator quick switch, close, kill dummy.
  - **Care toggles**: auto restock (held block stack below 8 auto-merges to full), tool protection (held tool below 10 durability is stowed into the inventory), auto tool replacement (a lost/broken main-hand tool is replaced from the inventory with the same kind; the off-hand only receives blocks, never tools).
- **Dummy inventory screen**: view and rearrange the dummy's inventory with in-screen click actions; periodic sync keeps it fresh against out-of-screen changes; close with E or the close button.
- **Durability consumption**: mining costs 1 durability of the held tool per broken block; attacking consumes by vanilla rules (topped up to 1 point per attack when the vanilla chain did not consume).
- **Hand-priority pickup**: drops go to the empty main hand first, then the empty off-hand, and into the inventory last.
- **Summon mode follows the summoner**: newly created dummies spawn in the summoner's current game mode; the control screen's mode quick-switch supports spectator; off-hand food/potions are usable with right click (hold to eat/drink); dummies can come back online after re-entering a world.
- **Backend auto-detection**: uses Carpet fake players when Carpet is installed, otherwise a builtin replica (`PlayerList#placeNewPlayer` + dummy connection); exactly one backend is active.
- **Relationship to Carpet**: Carpet (by gnembon, MIT license) is an optional dependency; the builtin backend **replicates Carpet's fake player join flow** (the `EntityPlayerMPFake.createFake` placeNewPlayer ordering and `FakeClientConnection`'s EmbeddedChannel dummy connection), see https://github.com/gnembon/fabric-carpet . Carpet-derived parts are incorporated under their MIT license into this GPL-3.0 project, with attribution kept here.
- **Bilingual UI**: switch language on the main screen (applies immediately).
- **Mod Menu integration**: bilingual mod description plus a "Mod Options" button opening the fake player UI.

### Versions and branches

- **Fabric build**: `main` branch of this repo (Fabric Loader + Fabric API; Carpet optional).
- **NeoForge build**: `neoforge` branch of this repo (NeoForge 26.3; builtin replica backend only, no Carpet path).
- **NeoForge 1.21.1 build**: `neoforge-1.21.1` branch (NeoForge 21.1 / MC 1.21.1; builtin replica backend only).
- **Fabric 26.4 build**: `fabric-26.4` branch. **NeoForge 26.4 build**: `neoforge-26.4` branch. The five branches are independent sources, never mixed.

### Builds (v0.2.3, five)

`fakeplayerui-fabric-26.3-0.2.3.jar`, `fakeplayerui-neoforge-26.3-0.2.3.jar`, `fakeplayerui-neoforge-1.21.1-0.2.3.jar`, `fakeplayerui-fabric-26.4-0.2.3.jar`, `fakeplayerui-neoforge-26.4-0.2.3.jar`

### v0.2.3 changelog

- Added a hint line at the top of the dummy list: right-click a dummy to open its inventory and set up auto-fishing.
- Applied to all five builds (Fabric 26.3/26.4, NeoForge 26.3/26.4, NeoForge 1.21.1).

### v0.2.2 changelog

- Added inventory & equipment persistence: a dummy's inventory, equipment slots (head / chest / legs / feet / body) and off-hand are saved with the world and fully restored after re-entering or toggling online/offline.
- Fixed equipment being mis-assigned to the main hand / off-hand: slot identity now uses the enum ordinal, avoiding a collision with the hand slots; old-format snapshots are skipped instead of mis-assigned.
- Applied to all five builds (Fabric 26.3/26.4, NeoForge 26.3/26.4, NeoForge 1.21.1).

### v0.2.1 changelog

- Summon mode follows the summoner's current game mode (the create screen no longer picks a mode).
- Fixed spectator mode switching falling to adventure (button index mismatch).
- Off-hand food/potions are usable with a right click.
- Fixed dummies being unspawnable after closing a world while they were online (stale roster online flags are now reset; applied to all five builds).
- Fixed missing-texture checkerboard on empty equipment slots in the 1.21.1 build (block-atlas recipe).

### Install

1. Fabric build: requires Fabric Loader and Fabric API (per-module: key-mapping / lifecycle-events / networking / command); optional Carpet and Mod Menu.
2. NeoForge build: requires the matching NeoForge (built from the `neoforge` / `neoforge-26.4` / `neoforge-1.21.1` branch).
3. Drop the `fakeplayerui-<loader>-<mc>-0.2.3.jar` built from the matching branch (e.g. `fakeplayerui-fabric-26.3-0.2.3.jar`) into `mods/`.

### Usage

- Press **J** in game, or click "Mod Options" in Mod Menu.
- List row buttons: name (opens control when online), online/offline, control, delete.
- The control screen never pauses the game and draws no mask; the world stays visible in the center.
- In the dummy inventory screen, press **E** or click the close button to exit.

### Build from source

- JDK + Gradle Wrapper: `./gradlew build` (Windows: `gradlew.bat build`). Fabric 26.x needs JDK 25 (fabric-loom requirement); NeoForge 26.x / 1.21.1 use JDK 21.
- The Fabric branch needs two compile-only third-party jars (not shipped with the mod): copy Carpet and Mod Menu jars from your `mods/` folder to `libs/carpet-compile.jar` and `libs/modmenu-compile.jar`.
- The NeoForge branch uses the ModDevGradle plugin and needs no extra compile-time jars.
- The `neoforge-1.21.1` branch: JDK 21 + NeoForge 21.1 (MC 1.21.1); ModDevGradle applies Mojang mappings automatically.
- Minecraft 26.3 is unobfuscated; the projects use the identity mappings `mappings/identity.tiny`.

### License

GPL-3.0, see [LICENSE](LICENSE).

Author: 黑山大叔 (HeiShan DaShu)
- bilibili: https://space.bilibili.com/19428259
- GitHub: https://github.com/heiheids