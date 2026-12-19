package com.heishan.fakeplayerui.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 假人护理循环（由注册表每秒驱动一次），三项开关独立受花名册条目控制：
 * <ul>
 *   <li>自动补货：主手（选中槽）或副手持有的方块堆低于 8 时，
 *       从背包同种类物品合并补满至该类堆叠上限；</li>
 *   <li>工具防损坏：主手或副手的可损耗物品剩余耐久低于 10 时收回背包空槽；</li>
 *   <li>自动替换工具武器：主手或副手曾持有的工具/武器消失（损坏/被移除）后，
 *       自动从背包换上同类（不换上残耐久低于阈值的）。</li>
 * </ul>
 * 物品操作全部在服务端权威执行，与背包界面同一套容器索引。
 */
public final class DummyCare {

    /** 补货阈值：手持方块堆低于此值触发补货。 */
    private static final int RESTOCK_THRESHOLD = 8;
    /** 防损坏阈值：剩余耐久低于此值收回背包。 */
    private static final int PROTECT_THRESHOLD = 10;
    /** 玩家背包容器槽数（9 快捷栏 + 27 主背包）。 */
    private static final int INV_SLOTS = 36;

    /** 上次手持工具/武器记录：假人实体 UUID → [主手物品, 副手物品]。 */
    private static final Map<UUID, Item[]> LAST_HAND = new ConcurrentHashMap<>();

    private DummyCare() {
    }

    /** 注册表循环每秒调用；内部自检开关。offHand=false 主手（sel 为选中槽），true 副手。 */
    public static void tick(ServerPlayer dummy, int sel, boolean offHand) {
        ItemStack stack = getHand(dummy, sel, offHand);
        // 只记录可损耗物品（工具/武器/护甲）：替换语义限于工具武器，
        // 方块补给由补货开关单独负责，不进替换记录
        if (!stack.isEmpty() && stack.isDamageableItem()) {
            remember(dummy.getUUID(), stack.getItem(), offHand);
        }
        DummyRoster.Entry entry = entryOf(dummy);
        if (entry == null) {
            return;
        }
        if (entry.careProtect) {
            stowLowDurability(dummy, sel, offHand, stack);
        }
        if (entry.careReplace) {
            // 替换只作用于主手：副手的补给了由补货开关负责（仅方块），
            // 若副手也跑替换，会把主手工具强行扫进副手槽
            replaceIfGone(dummy, sel, false);
        }
        if (entry.careRestock) {
            restock(dummy, sel, offHand);
        }
    }

    /** 主手与副手各跑一遍。 */
    public static void tickBoth(ServerPlayer dummy) {
        tick(dummy, dummy.getInventory().getSelectedSlot(), false);
        tick(dummy, 0, true);
    }

    /** 假人注销时清理手持记录。 */
    public static void forget(UUID entityId) {
        LAST_HAND.remove(entityId);
    }

    // ================= 工具防损坏 =================

    /** 剩余耐久低于阈值的可损耗手持物品收回背包第一个空槽；背包满则保留手持。 */
    private static void stowLowDurability(ServerPlayer dummy, int sel, boolean offHand,
                                          ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) {
            return;
        }
        if (stack.getMaxDamage() - stack.getDamageValue() >= PROTECT_THRESHOLD) {
            return;
        }
        var inv = dummy.getInventory();
        for (int i = 0; i < INV_SLOTS; i++) {
            if (!offHand && i == sel) {
                continue; // 主手收回不能收回选中槽自己
            }
            if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, stack);
                setHand(dummy, sel, offHand, ItemStack.EMPTY);
                return;
            }
        }
    }

    // ================= 自动替换工具武器 =================

    /** 手持槽空且曾记录工具/武器：从背包换回同类（跳过残耐久过低者）。 */
    private static void replaceIfGone(ServerPlayer dummy, int sel, boolean offHand) {
        if (!getHand(dummy, sel, offHand).isEmpty()) {
            return;
        }
        Item[] last = LAST_HAND.get(dummy.getUUID());
        Item lastItem = last == null ? null : last[offHand ? 1 : 0];
        if (lastItem == null) {
            return;
        }
        var inv = dummy.getInventory();
        for (int i = 0; i < INV_SLOTS; i++) {
            if (!offHand && i == sel) {
                continue;
            }
            ItemStack cand = inv.getItem(i);
            if (cand.isEmpty() || cand.getItem() != lastItem) {
                continue;
            }
            if (cand.isDamageableItem()
                    && cand.getMaxDamage() - cand.getDamageValue() < PROTECT_THRESHOLD) {
                continue; // 不换上残耐久过低的同类
            }
            setHand(dummy, sel, offHand, cand);
            inv.setItem(i, ItemStack.EMPTY);
            return;
        }
    }

    // ================= 自动补货 =================

    /** 手持方块堆低于阈值：从背包同种类合并补满至该类堆叠上限。 */
    private static void restock(ServerPlayer dummy, int sel, boolean offHand) {
        ItemStack stack = getHand(dummy, sel, offHand);
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem)) {
            return;
        }
        int max = stack.getItem().getDefaultMaxStackSize();
        if (stack.getCount() >= RESTOCK_THRESHOLD || max <= 1) {
            return;
        }
        var inv = dummy.getInventory();
        for (int i = 0; i < INV_SLOTS && stack.getCount() < max; i++) {
            if (!offHand && i == sel) {
                continue;
            }
            ItemStack other = inv.getItem(i);
            if (other.isEmpty() || other.getItem() != stack.getItem()) {
                continue;
            }
            int move = Math.min(max - stack.getCount(), other.getCount());
            stack.grow(move);
            other.shrink(move);
            if (other.isEmpty()) {
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
    }

    // ================= 存取辅助 =================

    private static ItemStack getHand(ServerPlayer dummy, int sel, boolean offHand) {
        return offHand ? dummy.getItemBySlot(EquipmentSlot.OFFHAND)
                : dummy.getInventory().getItem(sel);
    }

    private static void setHand(ServerPlayer dummy, int sel, boolean offHand,
                                ItemStack stack) {
        if (offHand) {
            dummy.setItemSlot(EquipmentSlot.OFFHAND, stack);
        } else {
            dummy.getInventory().setItem(sel, stack);
        }
    }

    private static void remember(UUID entityId, Item item, boolean offHand) {
        LAST_HAND.computeIfAbsent(entityId, k -> new Item[2])[offHand ? 1 : 0] = item;
    }

    private static DummyRoster.Entry entryOf(ServerPlayer dummy) {
        return DummyRoster.get(DummyRoster.stableId(dummy.getName().getString()));
    }
}