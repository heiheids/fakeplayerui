package com.heishan.fakeplayerui.commands;

import com.heishan.fakeplayerui.core.BuiltinBackend;
import com.heishan.fakeplayerui.core.DummyRegistry;
import com.heishan.fakeplayerui.core.DummyState;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * 服务端自检命令（测试/运维用，日常操作一律走图形界面）：
 *
 * <pre>
 * /dummyui selftest   强制用「内置复刻」后端生成一个假人并验证入列与输入写入，随后清理
 * /dummyui list       列出当前在册假人
 * </pre>
 *
 * <p>selftest 刻意绕过 carpet 直接使用 BuiltinBackend：
 * 即使装了 carpet，也要证明无 carpet 时的回退实现本身可用。
 */
public final class SelfTestCommand {

    /** 自检假人固定名字，便于识别与清理。 */
    private static final String TEST_NAME = "UIAutoTest";

    private SelfTestCommand() {
    }

    /** 在服务端初始化阶段调用一次。 */
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
                dispatcher.register(
                        Commands.literal("dummyui")
                                .then(Commands.literal("selftest")
                                        .executes(ctx -> selftest(ctx.getSource())))
                                .then(Commands.literal("list")
                                        .executes(ctx -> list(ctx.getSource())))));
    }

    private static int selftest(CommandSourceStack source) {
        var server = source.getServer();
        ServerLevel level = source.getLevel() != null ? source.getLevel() : server.overworld();
        var pos = source.getPosition();

        BuiltinBackend backend = new BuiltinBackend();
        ServerPlayer dummy;
        try {
            dummy = backend.spawn(server, level, TEST_NAME,
                    new Vec3(pos.x + 0.5D, pos.y, pos.z + 0.5D),
                    0.0F, 0.0F, GameType.SURVIVAL, false);
        } catch (Throwable t) {
            source.sendFailure(Component.translatable("key.fakeplayerui.selftest.exception",
                    Component.literal(String.valueOf(t))));
            return 0;
        }
        if (dummy == null) {
            source.sendFailure(Component.translatable("key.fakeplayerui.selftest.fail.spawn"));
            return 0;
        }

        // 验证一：已进入玩家列表
        boolean inList = server.getPlayerList().getPlayer(dummy.getUUID()) != null;
        // 验证二：输入写入不抛异常（移动驱动通道）
        boolean inputOk;
        try {
            DummyState state = new DummyState(dummy.getUUID());
            state.setForward(true);
            dummy.setLastClientInput(state.toInput());
            inputOk = true;
        } catch (Throwable t) {
            inputOk = false;
        }

        // 清理：无论成败都移除测试假人
        try {
            backend.despawn(server, dummy);
        } catch (Throwable ignored) {
        }

        Component okMsg = Component.translatable("key.fakeplayerui.selftest.ok",
                Component.literal(inList ? "yes" : "NO"),
                Component.literal(inputOk ? "yes" : "NO"));
        source.sendSuccess(() -> okMsg, true);
        return inList && inputOk ? 1 : 0;
    }

    private static int list(CommandSourceStack source) {
        StringBuilder names = new StringBuilder();
        int count = 0;
        for (DummyState state : DummyRegistry.all()) {
            ServerPlayer player = com.heishan.fakeplayerui.core.ServerAccess.player(state.id());
            if (player == null) {
                continue;
            }
            if (count > 0) {
                names.append(", ");
            }
            names.append(player.getGameProfile().name());
            count++;
        }
        Component listMsg = Component.translatable("key.fakeplayerui.selftest.list",
                Component.literal(String.valueOf(count)),
                Component.literal(names.toString()));
        source.sendSuccess(() -> listMsg, true);
        return count;
    }
}
