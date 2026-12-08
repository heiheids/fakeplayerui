package com.heishan.fakeplayerui.core;

import com.heishan.fakeplayerui.FakePlayerUI;
import com.heishan.fakeplayerui.net.Payloads;
import com.heishan.fakeplayerui.net.Payloads.DummyInvData;
import com.heishan.fakeplayerui.net.Payloads.SlotEntry;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 假人背包服务端引擎：槽位存取、点击运算（左/右/滚轮/Shift 快速转移）、
 * 光标物品管理与全量状态推送。
 *
 * <p>物品运算全部在服务端权威执行（与原版容器同语义），客户端只发点击意图、
 * 只负责渲染。槽位编号见 {@link Payloads} 的分区常量：
 * 假人区 0-4 装备 / 5-31 主背包 / 32-40 快捷栏；玩家区 0-26 主背包 / 27-35 快捷栏。
 */
public final class DummyInvOps {

    /** 装备列顺序（与假人区编号 0-4 对应）。 */
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    /** 假人区装备槽数量 / 主背包格数 / 快捷栏格数（与 Payloads 常量一致）。 */
    private static final int EQ_COUNT = Payloads.DUMMY_EQUIP_COUNT;
    private static final int MAIN_START = Payloads.DUMMY_MAIN_START;
    private static final int HOTBAR_START = Payloads.DUMMY_HOTBAR_START;
    /** 玩家区在主背包起始（玩家区编号 0-26 主背包，27-35 快捷栏）。 */
    private static final int PLAYER_MAIN_COUNT = 27;
    /** 推送数组里玩家区编号偏移（与假人区 0-42 区分）。 */
    private static final int PLAYER_SECTION_OFFSET = 100;

    /** 光标物品：假人实体 UUID → 堆（服务端权威；界面关闭时归还玩家）。 */
    private static final Map<UUID, ItemStack> CURSORS = new ConcurrentHashMap<>();
    /** 打开者：假人实体 UUID → 玩家 UUID（状态只推给打开者，后开者接管）。 */
    private static final Map<UUID, UUID> VIEWERS = new ConcurrentHashMap<>();

    private DummyInvOps() {
    }

    // ================= 打开 / 关闭 =================

    /** 打开界面：记录打开者并推送全量状态。 */
    public static void open(UUID entityId, ServerPlayer viewer) {
        VIEWERS.put(entityId, viewer.getUUID());
        push(entityId);
    }

    /** 关闭界面：光标物品归还玩家（塞不进则丢在脚下），清理打开者。 */
    public static void close(UUID entityId) {
        UUID viewerId = VIEWERS.get(entityId);
        ItemStack cursor = CURSORS.remove(entityId);
        VIEWERS.remove(entityId);
        if (cursor == null || cursor.isEmpty()) {
            return;
        }
        ServerPlayer viewer = viewerId == null ? null : ServerAccess.player(viewerId);
        if (viewer == null) {
            return; // 打开者已离线：物品随会话丢弃，避免误丢进世界
        }
        viewer.getInventory().add(cursor);
        if (!cursor.isEmpty()) {
            FakePlayerUI.LOG.info("[fakeplayerui] inv cursor returned partially, {} left",
                    cursor.getCount());
        }
    }

    // ================= 点击运算 =================

    /**
     * 处理一次槽位点击。
     *
     * @param button 0 左键 / 1 右键 / 2 滚轮选中（仅假人快捷栏）
     */
    public static void click(UUID entityId, int section, int slot, int button,
                             boolean shift) {
        ServerPlayer dummy = ServerAccess.player(entityId);
        if (dummy == null || !DummyRegistry.isDummy(dummy)) {
            return;
        }
        UUID viewerId = VIEWERS.get(entityId);
        ServerPlayer viewer = viewerId == null ? null : ServerAccess.player(viewerId);
        if (viewer == null) {
            return;
        }
        if (section == 0 && (slot < 0 || slot >= EQ_COUNT + PLAYER_MAIN_COUNT + 9)) {
            return;
        }
        if (section == 1 && (slot < 0 || slot >= PLAYER_MAIN_COUNT + 9)) {
            return;
        }
        try {
            applyClick(dummy, viewer, section, slot, button, shift);
        } catch (Throwable t) {
            FakePlayerUI.LOG.warn("[fakeplayerui] inv click failed: {}", t.toString());
        }
        push(entityId);
    }

    private static void applyClick(ServerPlayer dummy, ServerPlayer viewer,
                                   int section, int slot, int button, boolean shift) {
        ServerPlayer src = section == 0 ? dummy : viewer;
        // 光标用局部变量流转，末尾一次性写回（ItemStack 可变，split/grow/shrink 原地生效）
        ItemStack cursor = CURSORS.getOrDefault(dummy.getUUID(), ItemStack.EMPTY);
        ItemStack held = getSlot(src, section, slot);

        if (button == 2) {
            // 滚轮：仅假人快捷栏 → 选中为主手
            if (section == 0 && slot >= HOTBAR_START) {
                dummy.getInventory().selected = (slot - HOTBAR_START);
            }
            return;
        }

        if (button == 0 && shift && cursor.isEmpty() && !held.isEmpty()) {
            // Shift 快速转移：整堆送到对面（装备优先穿到假人对应装备槽，
            // 否则先进对面通用容器，塞不下的回原槽）
            setSlot(src, section, slot, ItemStack.EMPTY);
            if (section == 1 && tryEquipIntoDummy(dummy, held)) {
                return;
            }
            ServerPlayer target = section == 0 ? viewer : dummy;
            target.getInventory().add(held);
            if (!held.isEmpty()) {
                setSlot(src, section, slot, held);
            }
            return;
        }

        if (button == 0) {
            cursor = leftClick(dummy, src, section, slot, cursor, held);
        } else if (button == 1) {
            cursor = rightClick(src, section, slot, cursor, held);
        }
        setCursor(dummy.getUUID(), cursor);
    }

    /**
     * 左键：空手取起整堆 / 持物放置、合并或交换。
     * 假人快捷栏空手且未选中时仅切换主手（不取物），再点一次才取物。
     *
     * @return 运算后的光标堆
     */
    private static ItemStack leftClick(ServerPlayer dummy, ServerPlayer src, int section,
                                       int slot, ItemStack cursor, ItemStack held) {
        if (cursor.isEmpty()) {
            if (held.isEmpty()) {
                return cursor;
            }
            // 注意：点热键排格子只做正常拿取/放置，不再自动切换主手；
            // 切换主手只由界面数字按钮（选中意图）触发
            setSlot(src, section, slot, ItemStack.EMPTY);
            return held;
        }
        if (held.isEmpty()) {
            if (!canPlace(cursor, src, section, slot)) {
                return cursor;
            }
            setSlot(src, section, slot, cursor);
            return ItemStack.EMPTY;
        }
        if (ItemStack.isSameItem(held, cursor) && held.getCount() < held.getItem().getDefaultMaxStackSize()) {
            int move = Math.min(held.getItem().getDefaultMaxStackSize() - held.getCount(), cursor.getCount());
            held.grow(move);
            cursor.shrink(move);
            return cursor.isEmpty() ? ItemStack.EMPTY : cursor;
        }
        if (canPlace(cursor, src, section, slot)) {
            setSlot(src, section, slot, cursor);
            return held; // 交换
        }
        return cursor;
    }

    /**
     * 右键：空手取一半 / 持物放一个或合并一个（空槽时放一个）。
     *
     * @return 运算后的光标堆
     */
    private static ItemStack rightClick(ServerPlayer src, int section, int slot,
                                        ItemStack cursor, ItemStack held) {
        if (cursor.isEmpty()) {
            if (held.isEmpty()) {
                return cursor;
            }
            int half = (held.getCount() + 1) / 2;
            return held.split(half); // held 原地缩减，返回取出的半堆
        }
        if (held.isEmpty()) {
            // 空槽：放一个（校验同左键放置）
            if (!canPlace(cursor, src, section, slot)) {
                return cursor;
            }
            if (cursor.getCount() <= 1) {
                setSlot(src, section, slot, cursor);
                return ItemStack.EMPTY;
            }
            ItemStack one = cursor.copy();
            one.setCount(1);
            setSlot(src, section, slot, one);
            cursor.shrink(1);
            return cursor;
        }
        if (ItemStack.isSameItem(held, cursor) && held.getCount() < held.getItem().getDefaultMaxStackSize()) {
            held.grow(1);
            cursor.shrink(1);
            return cursor.isEmpty() ? ItemStack.EMPTY : cursor;
        }
        return cursor;
    }

    /**
     * 快速转移时的装备优先路由：按物品类型找空槽穿上。
     * 1.21.1 没有 EQUIPPABLE 组件（26.3 才引入），按 ArmorItem 类型粗判；
     * 非装备或对应槽已占用时返回 false，走通用容器逻辑。
     */
    private static boolean tryEquipIntoDummy(ServerPlayer dummy, ItemStack stack) {
        EquipmentSlot target = armorSlotOf(stack);
        if (target == null) {
            return false;
        }
        for (int i = 0; i < EQ_COUNT; i++) {
            if (EQUIP_SLOTS[i] != target) {
                continue;
            }
            if (!dummy.getItemBySlot(EQUIP_SLOTS[i]).isEmpty()) {
                continue; // 已占用：不替换，走通用容器
            }
            dummy.setItemSlot(EQUIP_SLOTS[i], stack);
            return true;
        }
        return false;
    }

    /** 装备/副手槽的放置校验：护甲物品须对应槽位；副手任意物品可放。 */
    private static boolean canPlace(ItemStack stack, ServerPlayer owner,
                                    int section, int slot) {
        if (section != 0 || slot >= EQ_COUNT) {
            return true; // 通用容器槽不校验
        }
        EquipmentSlot eq = EQUIP_SLOTS[slot];
        if (eq == EquipmentSlot.OFFHAND) {
            return true; // 副手任意物品可放
        }
        return eq == armorSlotOf(stack);
    }

    /** 1.21.1 装备槽粗判：仅护甲物品有槽位声明（getEquipmentSlot）。 */
    private static EquipmentSlot armorSlotOf(ItemStack stack) {
        if (stack.isEmpty()
                || !(stack.getItem() instanceof net.minecraft.world.item.ArmorItem armor)) {
            return null;
        }
        return armor.getEquipmentSlot();
    }

    // ================= 槽位存取 =================

    private static ItemStack getSlot(ServerPlayer owner, int section, int index) {
        if (section == 0) {
            if (index < EQ_COUNT) {
                return owner.getItemBySlot(EQUIP_SLOTS[index]);
            }
            if (index < HOTBAR_START) {
                return owner.getInventory().getItem(9 + (index - MAIN_START));
            }
            return owner.getInventory().getItem(index - HOTBAR_START);
        }
        if (index < PLAYER_MAIN_COUNT) {
            return owner.getInventory().getItem(9 + index);
        }
        return owner.getInventory().getItem(index - PLAYER_MAIN_COUNT);
    }

    private static void setSlot(ServerPlayer owner, int section, int index, ItemStack stack) {
        if (section == 0) {
            if (index < EQ_COUNT) {
                owner.setItemSlot(EQUIP_SLOTS[index], stack);
                return;
            }
            if (index < HOTBAR_START) {
                owner.getInventory().setItem(9 + (index - MAIN_START), stack);
                return;
            }
            owner.getInventory().setItem(index - HOTBAR_START, stack);
            return;
        }
        if (index < PLAYER_MAIN_COUNT) {
            owner.getInventory().setItem(9 + index, stack);
        } else {
            owner.getInventory().setItem(index - PLAYER_MAIN_COUNT, stack);
        }
    }

    // ================= 光标管理 =================

    private static void setCursor(UUID entityId, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            CURSORS.remove(entityId);
        } else {
            CURSORS.put(entityId, stack);
        }
    }

    // ================= 状态推送 =================

    /**
     * 有人开着界面时推送一次全量状态：供注册表每秒调用，
     * 让护理/拾取/损坏等界面外变化实时反映到打开的背包界面。
     */
    public static void syncOpen(UUID entityId) {
        if (VIEWERS.containsKey(entityId)) {
            push(entityId);
        }
    }

    /** 组装并推送全量状态给打开者。 */
    private static void push(UUID entityId) {
        UUID viewerId = VIEWERS.get(entityId);
        if (viewerId == null) {
            return;
        }
        ServerPlayer viewer = ServerAccess.player(viewerId);
        ServerPlayer dummy = ServerAccess.player(entityId);
        if (viewer == null || dummy == null) {
            VIEWERS.remove(entityId);
            return;
        }
        PacketDistributor.sendToPlayer(viewer, buildData(entityId, dummy, viewer));
    }

    private static DummyInvData buildData(UUID entityId, ServerPlayer dummy,
                                          ServerPlayer viewer) {
        int total = Payloads.DUMMY_INV_SLOTS + Payloads.PLAYER_INV_SLOTS;
        SlotEntry[] slots = new SlotEntry[total];
        int i = 0;
        for (int s = 0; s < Payloads.DUMMY_INV_SLOTS; s++) {
            slots[i++] = new SlotEntry(s, getSlot(dummy, 0, s).copy());
        }
        for (int s = 0; s < Payloads.PLAYER_INV_SLOTS; s++) {
            slots[i++] = new SlotEntry(PLAYER_SECTION_OFFSET + s, getSlot(viewer, 1, s).copy());
        }
        ItemStack cursor = CURSORS.getOrDefault(entityId, ItemStack.EMPTY).copy();
        return new DummyInvData(entityId, slots,
                dummy.getInventory().selected, cursor, true);
    }
}
