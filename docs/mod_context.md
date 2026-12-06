# mod_context — 假人 UI（fakeplayerui）

## 基本坐标
- mod id: `fakeplayerui`
- 加载器: Fabric（fabric-loader >= 0.20.0）
- MC 版本: 26.3（未混淆，恒等映射 `mappings/identity.tiny`）
- Java: 25（构建需 `JAVA_HOME` 指向 jdk-25，loom 1.18.4 要求 JVM 25）
- fabric-api: 0.166.2+26.3（modImplementation）
- 构建: `gradlew.bat build` → `build/libs/fakeplayerui-0.1.0.jar`
- 作者: 黑山大叔（bilibili 19428259 / github heiheids）

## 功能
快捷键（默认 J，可在按键设置改）打开假人界面，全图形化创建/控制假人，
不依赖玩家手敲指令。自动检测 carpet：
- 有 carpet（mod id = `carpet`，核心类 `carpet.patches.EntityPlayerMPFake`）→ 用 carpet 假人；
- 无 → 用自带复刻（`PlayerList#placeNewPlayer` + 哑连接 `BuiltinConnection`）。
两套后端互斥，只有一套生效（`BackendDetector` 单一入口锁定）。

## 已验证
- 构建通过；jar_check 全绿（元数据、42 语言键 ×2、无游离入口）。
- carpet 26.3 的 `/player` 指令族与 `EntityPlayerMPFake.createFake(String, MinecraftServer, Vec3, double, double, ResourceKey<Level>, GameType, boolean)` 签名（字节码核实）。

## 未验证（需进世界/服务器实测）
- BuiltinBackend 的哑连接能否走通 `placeNewPlayer`（carpet 缺席时的回退路径）。
- GUI 三个界面的实际渲染与交互（26.3 提取式 GUI，参照 groundline 已验证模式编写）。
- 假人移动意图 `setLastClientInput` 的实际驱动效果。

## 关键 API 备忘（26.3，javap 核实）
- `ServerPlayer` 构造: `(MinecraftServer, ServerLevel, GameProfile, ClientInformation)`
- `PlayerList#placeNewPlayer(Connection, ServerPlayer, CommonListenerCookie)`
- `ServerPlayer#setLastClientInput(Input)` / `getLastClientInput()`
- `Input` 记录: `(forward, backward, left, right, jump, shift, sprint)`
- `ServerPlayer#setShiftKeyDown(Z)`、`setSprinting(Z)`、`jumpFromGround()`（LivingEntity）
- `getItemInHand/setItemInHand(InteractionHand)`；`Inventory#getSelectedSlot/setSelectedSlot`
- `ChatVisiblity.FULL/SYSTEM/HIDDEN`；`ParticleStatus` 在 `net.minecraft.server.level`
- `ResourceKey#identifier()`（不是 location()）；`GameProfile` 是 record（`.name()`）
- fabric 网络: `PayloadTypeRegistry.serverboundPlay()/clientboundPlay()`，
  服务端 handler 签名 `(T, ServerPlayNetworking.Context)`，Context 有 `player()/server()`
- 客户端: `KeyMappingHelper.registerKeyMapping`、SDL 输入 `InputConstants.KEY_*`、
  `mc.setScreenAndShow`、Screen 渲染 `extractRenderState(GuiGraphicsExtractor, int, int, float)`

## 模块划分
- 根: `FakePlayerUI`（公共入口）
- `core/`: 后端抽象 + carpet/内置两实现 + 检测器 + 注册表 + 动作 + 状态
- `client/`: 客户端入口、快捷键、发送助手
- `client/gui/`: 主界面 / 创建界面 / 控制台
- `net/`: 载荷定义、网络层、客户端缓存
- `config/`: 语言配置（config/fakeplayerui.json，auto/zh_cn/en_us）
- `tools/`: backup.ps1（备份）、MakeIcon.java（图标生成）