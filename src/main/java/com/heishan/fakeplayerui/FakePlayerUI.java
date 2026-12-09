package com.heishan.fakeplayerui;

import com.heishan.fakeplayerui.client.FakePlayerUIClient;
import com.heishan.fakeplayerui.commands.SelfTestCommand;
import com.heishan.fakeplayerui.core.DummyPersistence;
import com.heishan.fakeplayerui.core.DummyRegistry;
import com.heishan.fakeplayerui.net.Net;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 假人 UI（Fake Player UI）NeoForge 入口。
 *
 * <p>NeoForge 总线校验：注册到某总线的实例，其 @SubscribeEvent 方法参数
 * 必须是该总线接受的事件类型。故监听器按总线拆成两个载体：
 * {@link PayloadListener}（mod 总线，仅 IModBusEvent）与
 * {@link GameListener}（游戏总线，游戏事件），避免构造期校验崩溃。
 */
@Mod(FakePlayerUI.MOD_ID)
public final class FakePlayerUI {

    /** 模组 ID（资源目录、载荷 ID、配置名都以此为单一来源）。 */
    public static final String MOD_ID = "fakeplayerui";

    public static final Logger LOG = LoggerFactory.getLogger("[fakeplayerui]");

    public FakePlayerUI(IEventBus modBus, ModContainer container) {
        // mod 总线：载荷注册等 mod 生命周期事件
        modBus.register(new PayloadListener());
        // 游戏总线：tick / 服务器生命周期 / 命令 / 登录
        NeoForge.EVENT_BUS.register(new GameListener());
        // 客户端钩子（键位注册等）只在客户端环境挂接
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
            FakePlayerUIClient.register(modBus, NeoForge.EVENT_BUS);
        }
        LOG.info("initialized (neoforge), backend: builtin");
    }

    /** mod 总线载体：只放 IModBusEvent 方法。 */
    public static final class PayloadListener {
        /** 载荷注册：服务端/客户端共用同一份注册表，须在网络通道可用前完成。 */
        @SubscribeEvent
        public void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
            Net.register(event.registrar("1"));
        }
    }

    /** 游戏总线载体：游戏事件。 */
    public static final class GameListener {
        /** 花名册始终加载（列表含下线条目）；是否自动上线由开关决定。 */
        @SubscribeEvent
        public void onServerStarted(ServerStartedEvent event) {
            DummyPersistence.load(event.getServer());
        }

        /** 正常退出存档与关服都走这里：直接保存一次，不依赖周期窗口。 */
        @SubscribeEvent
        public void onServerStopped(ServerStoppedEvent event) {
            if (DummyRegistry.everTracked() || DummyRegistry.clearedEmpty()) {
                DummyPersistence.save(event.getServer());
                LOG.info("[fakeplayerui] server stopping: roster saved directly");
            }
        }

        /** 测试/运维命令（/dummyui selftest|list），日常操作仍走图形界面。 */
        @SubscribeEvent
        public void onRegisterCommands(RegisterCommandsEvent event) {
            SelfTestCommand.register(event.getDispatcher());
        }

        /** 玩家登录：推送全量列表（对应 Fabric 版 ServerPlayConnectionEvents.JOIN）。 */
        @SubscribeEvent
        public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                Net.onPlayerLoggedIn(sp);
            }
        }

        /** 服务端 tick：注册表循环（假人移动/护理/同步/周期保存）。 */
        @SubscribeEvent
        public void onServerTickPost(ServerTickEvent.Post event) {
            DummyRegistry.serverTick(event.getServer());
        }
    }
}