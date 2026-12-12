package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 自动钓鱼控制器（服务端权威）。
 *
 * <p>行为契约：
 * <ul>
 *   <li>开关由背包界面的单个按钮控制（{@code ACT_FISH_TOGGLE}）；</li>
 *   <li>主手有鱼竿就用主手；没有则依次在快捷栏、主背包里找，找到就换到主手；</li>
 *   <li>鱼竿用坏（耐久归零被原版销毁）后自动换下一根；</li>
 *   <li>快捷栏与背包都没有鱼竿时自动停止并提示；</li>
 *   <li>浮标咬钩（biting）瞬间收竿，收货后立刻重新抛竿。</li>
 * </ul>
 *
 * <p>与玩家手动钓鱼完全同一条原版链路：抛竿/收竿都走
 * {@code gameMode.useItem(..., MAIN_HAND)} → {@link FishingRodItem#use}，
 * 因此耐久消耗、战利品表、经验、附魔（海之眷顾/诱饵）全部按原版结算。
 */
public final class DummyFishing {

    /** 抛竿重试间隔（刻）：右键后浮标出现有延迟，避免每刻连点。 */
    private static final int CAST_INTERVAL = 10;
    /** 浮标存在超过该刻数视为挂住（方块/树/生物），强制收竿重抛。 */
    private static final int MAX_HOOK_TICKS = 1400;

    /** 每个假人的运行期数据（收竿后清理，不参与存档）。 */
    private static final Map<UUID, Runtime> RUNTIMES = new ConcurrentHashMap<>();

    /**
     * 反射句柄：{@code nibble}（服务端咬钩计数，主判据）与 {@code biting}
     * （客户端同步字段，仅回退）。NeoForge 运行时按 Mojang 映射重映射本体，
     * 字段名与开发期一致；若查找失败则回退到浮标下沉速度。
     */
    private static final Field NIBBLE = findField("nibble");
    private static final Field BITING = findField("biting");

    private DummyFishing() {
    }

    /** 单个假人的钓鱼运行期数据。 */
    private static final class Runtime {
        /** 上次抛竿的游戏刻。 */
        long lastCastTick;
        /** 当前浮标已存在的刻数。 */
        int hookTicks;
    }

    /**
     * 切换钓鱼开关（按钮点击入口）。
     *
     * @return 切换后是否处于钓鱼状态
     */
    public static boolean toggle(ServerPlayer player, DummyState state) {
        if (state.fishing()) {
            stop(player, state);
            return false;
        }
        return start(player, state);
    }

    /** 开启钓鱼：先确认有鱼竿，没有就拒绝并提示。 */
    public static boolean start(ServerPlayer player, DummyState state) {
        if (!ensureRod(player)) {
            state.setFishing(false);
            notify(state, "key.fakeplayerui.fb.fish.norod", name(player));
            FakePlayerUI.LOG.info("[fakeplayerui] fish start refused, no rod: {}",
                    name(player));
            return false;
        }
        RUNTIMES.put(player.getUUID(), new Runtime());
        state.setFishing(true);
        notify(state, "key.fakeplayerui.fb.fish.start", name(player));
        FakePlayerUI.LOG.info("[fakeplayerui] fish start {}", name(player));
        return true;
    }

    /** 关闭钓鱼：钩子还挂着就先收竿，避免浮标留在世界里。 */
    public static void stop(ServerPlayer player, DummyState state) {
        state.setFishing(false);
        RUNTIMES.remove(player.getUUID());
        if (player.fishing != null) {
            ItemStack rod = player.getMainHandItem();
            if (isRod(rod)) {
                player.gameMode.useItem(player, player.level(), rod,
                        InteractionHand.MAIN_HAND);
            }
        }
        notify(state, "key.fakeplayerui.fb.fish.stop", name(player));
        FakePlayerUI.LOG.info("[fakeplayerui] fish stop {}", name(player));
    }

    /** 每刻驱动：确保手持鱼竿 → 没浮标就抛竿 → 咬钩就收竿。 */
    public static void tick(ServerPlayer player, DummyState state) {
        Runtime rt = RUNTIMES.computeIfAbsent(player.getUUID(), k -> new Runtime());
        if (!ensureRod(player)) {
            // 鱼竿全没了（用完/被拿走）：停止工作并提示
            stop(player, state);
            notify(state, "key.fakeplayerui.fb.fish.norod", name(player));
            return;
        }
        ItemStack rod = player.getMainHandItem();
        long now = player.level().getGameTime();
        FishingHook hook = player.fishing;
        if (hook == null) {
            rt.hookTicks = 0;
            if (now - rt.lastCastTick >= CAST_INTERVAL) {
                rt.lastCastTick = now;
                player.gameMode.useItem(player, player.level(), rod,
                        InteractionHand.MAIN_HAND);
            }
            return;
        }
        rt.hookTicks++;
        if (isBiting(hook) || rt.hookTicks > MAX_HOOK_TICKS) {
            // 咬钩（或挂住太久）：收竿，下一轮自动重新抛竿
            player.gameMode.useItem(player, player.level(), rod,
                    InteractionHand.MAIN_HAND);
            rt.lastCastTick = now;
            rt.hookTicks = 0;
        }
    }

    /** 假人下线/被移除时清理运行期数据。 */
    public static void forget(UUID entityId) {
        RUNTIMES.remove(entityId);
    }

    // ================= 鱼竿选择 =================

    /**
     * 保证主手持鱼竿：主手已是鱼竿直接通过；否则快捷栏优先、再主背包，
     * 找到就换到当前选中槽（背包内用交换，不丢物品）。
     *
     * @return 主手是否已持鱼竿
     */
    private static boolean ensureRod(ServerPlayer player) {
        if (isRod(player.getMainHandItem())) {
            return true;
        }
        Inventory inv = player.getInventory();
        // 快捷栏 0-8：直接切选中槽
        for (int i = 0; i < 9; i++) {
            if (isRod(inv.getItem(i))) {
                inv.selected = i;
                return true;
            }
        }
        // 主背包 9-35：与当前选中槽交换，保持背包内容不增不减
        int sel = inv.selected;
        for (int i = 9; i < 36; i++) {
            ItemStack candidate = inv.getItem(i);
            if (!isRod(candidate)) {
                continue;
            }
            ItemStack held = inv.getItem(sel);
            inv.setItem(i, held);
            inv.setItem(sel, candidate);
            return true;
        }
        return false;
    }

    /** 是否鱼竿。 */
    private static boolean isRod(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.getItem() instanceof FishingRodItem;
    }

    // ================= 咬钩判定 =================

    /** 按名查找 {@link FishingHook} 字段（反射）；失败返回 null（各判据自行回退）。 */
    private static Field findField(String name) {
        try {
            Field f = FishingHook.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn(
                    "[fakeplayerui] fishing field unavailable ({}), use fallback: {}",
                    name, t.toString());
            return null;
        }
    }

    /**
     * 浮标是否正在咬钩。
     *
     * <p>主判据为 {@code nibble > 0}：这是服务端权威的咬钩计数，{@code nibble}
     * 在鱼咬钩时被设为 20~40 并逐刻递减，且 {@link FishingHook#retrieve} 正是以
     * {@code nibble > 0} 决定生成战利品（并据此消耗鱼竿耐久）。而 {@code biting}
     * 字段只在客户端 {@code onSyncedDataUpdated} 回调里赋值，专用服务端上恒为
     * false，故仅作回退；最后再回退到浮标下沉速度。
     */
    private static boolean isBiting(FishingHook hook) {
        if (NIBBLE != null) {
            try {
                return NIBBLE.getInt(hook) > 0;
            } catch (Throwable ignored) {
                // 落到 biting / 动作回退
            }
        }
        if (BITING != null) {
            try {
                return BITING.getBoolean(hook);
            } catch (Throwable ignored) {
                // 落到动作回退
            }
        }
        // 回退：咬钩瞬间原版给浮标一个明显的下沉速度
        return hook.getDeltaMovement().y < -0.15D;
    }

    // ================= 提示 =================

    /** 把提示发给假人的操作者（假人自己看不到聊天栏）。 */
    private static void notify(DummyState state, String key, Object... args) {
        UUID executorId = state.executorId();
        if (executorId == null) {
            return;
        }
        ServerPlayer executor = ServerAccess.player(executorId);
        if (executor == null) {
            return;
        }
        try {
            executor.sendSystemMessage(Component.translatable(key, args));
        } catch (Throwable ignored) {
            // 提示失败不影响钓鱼
        }
    }

    private static String name(ServerPlayer player) {
        // 1.21.1 的 GameProfile 是 getName() 访问器（不是 26.x 的 name()）
        return player.getGameProfile().getName();
    }
}
