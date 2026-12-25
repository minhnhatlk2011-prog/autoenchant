package vn.example.autoanvil;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AutoPipeline {

    enum Stage { IDLE, ORDER, CRAFT, ANVIL, XP }

    interface Step { boolean run(MinecraftClient mc, ScreenHandler h); }

    // ---- cấu hình (menu chỉnh) ----
    static boolean useOrder = true;
    static boolean orderBooks = true;
    static boolean orderBlocks = true;
    static boolean useCraft = true;
    static boolean pHelmet = true;
    static boolean pChest = true;
    static boolean pLegs = true;
    static boolean pBoots = true;
    static int sets = 1;
    static boolean useAnvil = true;
    static boolean useXp = true;
    static boolean bulkXp = true;

    // ---- trạng thái ----
    private static Stage stage = Stage.IDLE;
    private static int delay = 0;
    private static final Deque<Step> steps = new ArrayDeque<>();

    private static BlockPos openTarget = null;
    private static boolean interacted = false;
    private static int openWait = 0;
    private static int openRetries = 0;

    private static boolean cmdSent = false;
    private static int waitTicks = 0;
    private static int unknownTicks = 0;
    private static int reopens = 0;
    private static int claimClicks = 0;
    private static int lastTotal = -1;
    private static int strikes = 0;
    private static final Set<String> doneOrders = new HashSet<>();
    private static Item curItem = null;
    private static int curGoal = 0;
    private static int curBase = 0;
    private static int curDropped = 0;
    private static int claimedOrders = 0;
    private static final Set<String> typeDone = new HashSet<>();
    private static String curKey = null;
    private static int stageTicks = 0;
    private static int strayTicks = 0;
    private static boolean dumped = false;

    private static boolean planBuilt = false;
    private static int clearTries = 0;
    private static boolean anvilStarted = false;

    private static int xpCost = 0;
    private static int xpTarget = 0;
    private static int xpRound = 0;
    private static int xpRounds = 0;
    private static int xpPhase = 0;
    private static boolean shopCmd = false;
    private static boolean confirmed = false;
    private static int buyTarget = 0;
    private static int buyQtyEst = -1;
    private static int buyClicks = 0;
    private static int buyWait = 0;
    private static int offSlot = -1;
    private static int throwLeft = 0;
    private static boolean xpChecked = false;
    private static boolean xpBulk = false;
    private static final Pattern ADD = Pattern.compile("them\\s*(\\d+)");

    private static final Pattern DROP = Pattern.compile("vut\\s*(\\d+)\\s*stack");
    private static final Pattern UNCLAIMED = Pattern.compile("chua lay\\s*:?\\s*([0-9.,]+)");

    private static final int[] HELMET = {1, 2, 3, 4, 6};
    private static final int[] CHEST = {1, 3, 4, 5, 6, 7, 8, 9};
    private static final int[] LEGS = {1, 2, 3, 4, 6, 7, 9};
    private static final int[] BOOTS = {4, 6, 7, 9};

    // ---------- điều khiển ----------

    static boolean running() { return stage != Stage.IDLE; }

    static void start(MinecraftClient mc) {
        if (mc.player == null) return;
        AutoAnvilMod.setEnabled(false);
        steps.clear();
        doneOrders.clear();
        resetOpen();
        cmdSent = false; waitTicks = 0; unknownTicks = 0; reopens = 0;
        claimClicks = 0; lastTotal = -1; strikes = 0;
        curItem = null; curGoal = 0; curBase = 0; curDropped = 0; claimedOrders = 0;
        typeDone.clear(); curKey = null;
        stageTicks = 0; strayTicks = 0; dumped = false;
        planBuilt = false; clearTries = 0; anvilStarted = false;
        xpCost = 0; xpTarget = 0; xpRound = 0; xpRounds = 0; xpPhase = 0;
        shopCmd = false; confirmed = false; offSlot = -1;
        xpChecked = false; xpBulk = false; throwLeft = 0;
        delay = 0;
        msg(mc, "Auto: bắt đầu (bấm K để dừng)");
        if (useOrder && (orderBooks || orderBlocks)) stage = Stage.ORDER;
        else go(mc, afterOrder());
    }

    static void cancel(MinecraftClient mc) {
        stage = Stage.IDLE;
        steps.clear();
        AutoAnvilMod.setEnabled(false);
        if (mc.player != null) {
            restoreOffhand(mc);
            closeScreen(mc);
            msg(mc, "Auto: đã dừng");
        }
    }

    private static void abort(MinecraftClient mc, String why) {
        stage = Stage.IDLE;
        steps.clear();
        AutoAnvilMod.setEnabled(false);
        restoreOffhand(mc);
        closeScreen(mc);
        msg(mc, "Auto dừng: " + why);
    }

    private static void go(MinecraftClient mc, Stage s) {
        stage = s;
        resetOpen();
        planBuilt = false;
        stageTicks = 0;
        strayTicks = 0;
        if (s == Stage.IDLE) msg(mc, "Auto: hoàn tất");
    }

    private static Stage afterOrder() {
        if (useCraft && !pieceList().isEmpty()) return Stage.CRAFT;
        return afterCraft();
    }

    private static Stage afterCraft() {
        return useAnvil ? Stage.ANVIL : Stage.IDLE;
    }

    // ---------- tick ----------

    static void tick(MinecraftClient mc) {
        if (stage == Stage.IDLE || mc.player == null) return;
        stageTicks++;
        if (stage == Stage.ORDER || (stage == Stage.XP && xpPhase == 2)) mc.player.setPitch(90.0f);
        if (stage == Stage.ORDER && stageTicks > 6000) {
            finishOrderStage(mc, "Lấy đồ quá lâu, chuyển sang bước tiếp");
            return;
        }
        if (stage == Stage.CRAFT && stageTicks > 1800) {
            msg(mc, "Chế giáp quá lâu, thoát giao diện");
            steps.clear();
            closeScreen(mc);
            go(mc, afterCraft());
            return;
        }
        if (stage == Stage.ANVIL && stageTicks > 3600) {
            abort(mc, "Ghép đe quá lâu");
            return;
        }
        if (stage == Stage.XP && stageTicks > 24000) {
            abort(mc, "Mua và ném exp quá lâu");
            return;
        }
        if (delay > 0) { delay--; return; }
        if (stage == Stage.ORDER) tickOrder(mc);
        else if (stage == Stage.CRAFT) tickCraft(mc);
        else if (stage == Stage.ANVIL) tickAnvil(mc);
        else if (stage == Stage.XP) tickXp(mc);
    }

    // ---------- giai đoạn 1: /order ----------

    private static void tickOrder(MinecraftClient mc) {
        ScreenHandler h = mc.player.currentScreenHandler;
        if (!(h instanceof GenericContainerScreenHandler)) {
            if (mc.currentScreen != null) return;
            if (!cmdSent) {
                mc.player.networkHandler.sendChatCommand("order");
                cmdSent = true;
                waitTicks = 0;
                delay = 2;
                return;
            }
            if (++waitTicks > 100) abort(mc, "Không mở được menu /order");
            return;
        }
        waitTicks = 0;
        int top = top(h);
        String title = mc.currentScreen == null ? "" : norm(mc.currentScreen.getTitle().getString());

        // (a) menu quản lý đơn: có nút "Vứt N stack"
        int dropSlot = -1;
        int dropN = Integer.MAX_VALUE;
        for (int i = 0; i < top; i++) {
            ItemStack s = h.getSlot(i).getStack();
            if (s.isEmpty()) continue;
            Matcher m = DROP.matcher(nameOf(s));
            if (m.find()) {
                int n = toInt(m.group(1), 1);
                if (n < dropN) { dropN = n; dropSlot = i; }
            }
        }
        if (dropSlot != -1) {
            unknownTicks = 0;
            ItemStack btn = h.getSlot(dropSlot).getStack();
            Matcher um = UNCLAIMED.matcher(loreOf(btn));
            if (um.find() && toInt(um.group(1), -1) == 0) {
                nextOrder(mc);
                return;
            }
            if (curItem != null && (count(h, top, h.slots.size(), curItem) >= curGoal
                    || curBase + curDropped >= curGoal)) {
                nextOrder(mc);
                return;
            }
            if (invFree(h, top) == 0) {
                finishOrderStage(mc, "Túi đồ đầy, hãy dọn bớt rồi chạy lại để lấy tiếp");
                return;
            }
            int total = invTotal(h, top);
            if (lastTotal >= 0) {
                if (total <= lastTotal) strikes++; else strikes = 0;
            }
            lastTotal = total;
            if (strikes >= 80) {
                finishOrderStage(mc, "Không nhặt được đồ vừa vứt, kiểm tra lại túi đồ");
                return;
            }
            if (++claimClicks > 600) {
                finishOrderStage(mc, "Đã bấm quá nhiều lần, dừng lấy đồ");
                return;
            }
            if (curKey != null && typeDone.add(curKey)) msg(mc, "Đang lấy: " + curKey);
            curDropped += curItem != null ? Math.max(1, curItem.getDefaultStack().getMaxCount()) : 1;
            click(mc, h, dropSlot, 0, SlotActionType.PICKUP);
            delay = 1;
            return;
        }

        // (b) danh sách "Đơn của bạn"
        if (title.contains("cua ban")) {
            unknownTicks = 0;
            for (int i = 0; i < top; i++) {
                ItemStack s = h.getSlot(i).getStack();
                if (s.isEmpty() || !nameOf(s).contains("don hang cua")) continue;
                String lore = loreOf(s);
                String key = null;
                int goal = -1;
                if (s.isOf(Items.ENCHANTED_BOOK) && orderBooks) {
                    key = bookKey(s, nameOf(s) + "\n" + lore);
                    if (key != null) {
                        int needB = booksNeeded(mc, key);
                        if (needB > 0) goal = count(h, top, h.slots.size(), Items.ENCHANTED_BOOK) + needB;
                    }
                } else if (s.isOf(Items.DIAMOND_BLOCK) && orderBlocks) {
                    key = "block";
                    int need = blocksStillNeeded(h, top);
                    if (need > 0) goal = count(h, top, h.slots.size(), Items.DIAMOND_BLOCK) + need;
                }
                if (goal < 0 || key == null) continue;
                if (typeDone.contains(key)) continue;
                String fp = i + "|" + key;
                if (doneOrders.contains(fp)) continue;
                doneOrders.add(fp);
                curKey = key;
                curItem = s.getItem();
                curGoal = goal;
                curBase = count(h, top, h.slots.size(), s.getItem());
                curDropped = 0;
                claimedOrders++;
                claimClicks = 0; lastTotal = -1; strikes = 0;
                click(mc, h, i, 0, SlotActionType.PICKUP);
                delay = 3;
                return;
            }
            if (!dumped) { dumped = true; dumpOrders(mc, h, top); }
            finishOrderStage(mc, null);
            return;
        }

        // (c) menu chính: bấm "Đơn hàng của bạn"
        for (int i = 0; i < top; i++) {
            ItemStack s = h.getSlot(i).getStack();
            if (!s.isEmpty() && isMyOrdersButton(s)) {
                unknownTicks = 0;
                click(mc, h, i, 0, SlotActionType.PICKUP);
                delay = 3;
                return;
            }
        }

        // không nhận ra menu (ví dụ đơn đã lấy hết, không có nút gì)
        if (++unknownTicks > 25) {
            unknownTicks = 0;
            if (reopens <= 2) {
                StringBuilder sb = new StringBuilder("[Debug] Tiêu đề: " + title + " | Ô: ");
                int shown = 0;
                for (int i = 0; i < top && shown < 12; i++) {
                    ItemStack s = h.getSlot(i).getStack();
                    if (s.isEmpty()) continue;
                    sb.append(i).append("=").append(s.getName().getString()).append("; ");
                    shown++;
                }
                msg(mc, sb.toString());
            }
            nextOrder(mc);
        }
    }

    private static boolean isMyOrdersButton(ItemStack s) {
        String n = nameOf(s).trim();
        return n.equals("don hang cua ban") || loreOf(s).contains("xem don hang cua ban");
    }

    private static void nextOrder(MinecraftClient mc) {
        if (++reopens > 40) {
            finishOrderStage(mc, "Mở lại /order quá nhiều lần, dừng");
            return;
        }
        closeScreen(mc);
        cmdSent = false;
        claimClicks = 0; lastTotal = -1; strikes = 0;
        delay = 4;
    }

    private static void finishOrderStage(MinecraftClient mc, String note) {
        if (note == null && claimedOrders == 0) {
            note = "Không có đơn nào cần lấy (đã đủ đồ, hoặc không có đơn Blast Protection IV, Unbreaking III, Mending, block diamond)";
        }
        if (note != null) msg(mc, note);
        closeScreen(mc);
        go(mc, afterOrder());
        delay = 25; // chờ nhặt đồ rơi dưới đất
    }

    // ---------- giai đoạn 2: chế tạo giáp ----------

    private static List<int[]> pieceList() {
        List<int[]> l = new ArrayList<>();
        for (int s = 0; s < sets; s++) {
            if (pHelmet) l.add(HELMET);
            if (pChest) l.add(CHEST);
            if (pLegs) l.add(LEGS);
            if (pBoots) l.add(BOOTS);
        }
        return l;
    }

    private static void tickCraft(MinecraftClient mc) {
        ScreenHandler h = mc.player.currentScreenHandler;
        if (!(h instanceof CraftingScreenHandler)) {
            if (mc.currentScreen != null) {
                if (++strayTicks > 20) { strayTicks = 0; closeScreen(mc); }
                return;
            }
            strayTicks = 0;
            planBuilt = false;
            steps.clear();
            openNearest(mc, s -> s.isOf(Blocks.CRAFTING_TABLE), "bàn chế tạo");
            return;
        }
        resetOpen();
        if (!planBuilt) {
            buildCraftPlan(mc, h);
            planBuilt = true;
            delay = 5;
            return;
        }
        if (steps.isEmpty()) {
            msg(mc, "Chế giáp xong, thoát bàn chế tạo");
            closeScreen(mc);
            go(mc, afterCraft());
            delay = 10;
            return;
        }
        Step st = steps.peekFirst();
        if (st.run(mc, h)) steps.pollFirst();
        delay = 3;
    }

    private static void buildCraftPlan(MinecraftClient mc, ScreenHandler h) {
        steps.clear();
        clearTries = 0;
        List<int[]> pieces = pieceList();
        int need = 0;
        for (int[] p : pieces) need += p.length;
        int haveD = count(h, 10, 46, Items.DIAMOND);

        if (haveD < need) {
            int blocksNeeded = (need - haveD + 8) / 9;
            int haveB = count(h, 10, 46, Items.DIAMOND_BLOCK);
            if (haveB < blocksNeeded) {
                msg(mc, "Thiếu block diamond (cần " + blocksNeeded + ", có " + haveB + "), sẽ chế được ít món hơn");
                blocksNeeded = haveB;
            }
            int remaining = blocksNeeded;
            for (int i = 10; i < 46 && remaining > 0; i++) {
                ItemStack st = h.getSlot(i).getStack();
                if (!st.isOf(Items.DIAMOND_BLOCK)) continue;
                final int src = i;
                final int c = st.getCount();
                final int n = Math.min(remaining, c);
                remaining -= n;
                steps.add((m, hh) -> { click(m, hh, src, 0, SlotActionType.PICKUP); return true; });
                if (n == c) {
                    steps.add((m, hh) -> { click(m, hh, 1, 0, SlotActionType.PICKUP); return true; });
                } else {
                    for (int k = 0; k < n; k++) {
                        steps.add((m, hh) -> { click(m, hh, 1, 1, SlotActionType.PICKUP); return true; });
                    }
                    steps.add((m, hh) -> { click(m, hh, src, 0, SlotActionType.PICKUP); return true; });
                }
                steps.add((m, hh) -> { click(m, hh, 0, 0, SlotActionType.QUICK_MOVE); return true; });
                steps.add(clearGridStep());
            }
        }

        for (int[] cells : pieces) {
            for (int cell : cells) steps.add(placeCellStep(cell));
            steps.add(returnCursorStep());
            steps.add(takeResultStep());
        }
        steps.add(clearGridStep());
    }

    private static void failCraft(MinecraftClient mc, String why) {
        msg(mc, "Chế giáp dừng: " + why);
        steps.clear();
        steps.add(returnCursorStep());
        steps.add(clearGridStep());
    }

    private static Step placeCellStep(int cell) {
        return (m, h) -> {
            ItemStack cur = h.getCursorStack();
            if (!cur.isOf(Items.DIAMOND)) {
                if (!cur.isEmpty()) {
                    int e = findEmpty(h, 10, 46);
                    if (e == -1) { failCraft(m, "Túi đồ đầy"); return true; }
                    click(m, h, e, 0, SlotActionType.PICKUP);
                    return false;
                }
                int s = findItem(h, 10, 46, Items.DIAMOND);
                if (s == -1) { failCraft(m, "Hết diamond"); return true; }
                click(m, h, s, 0, SlotActionType.PICKUP);
                return false;
            }
            click(m, h, cell, 1, SlotActionType.PICKUP);
            return true;
        };
    }

    private static Step returnCursorStep() {
        return (m, h) -> {
            ItemStack cur = h.getCursorStack();
            if (cur.isEmpty()) return true;
            int target = -1;
            for (int i = 10; i < 46; i++) {
                ItemStack s = h.getSlot(i).getStack();
                if (!s.isEmpty() && ItemStack.areItemsAndComponentsEqual(s, cur) && s.getCount() < s.getMaxCount()) {
                    target = i;
                    break;
                }
            }
            if (target == -1) target = findEmpty(h, 10, 46);
            if (target == -1) return true;
            click(m, h, target, 0, SlotActionType.PICKUP);
            return true;
        };
    }

    private static Step takeResultStep() {
        return (m, h) -> {
            if (h.getSlot(0).getStack().isEmpty()) {
                failCraft(m, "Công thức không ra giáp");
                return true;
            }
            click(m, h, 0, 0, SlotActionType.QUICK_MOVE);
            return true;
        };
    }

    private static Step clearGridStep() {
        return (m, h) -> {
            for (int g = 1; g <= 9; g++) {
                if (!h.getSlot(g).getStack().isEmpty()) {
                    if (++clearTries > 40) return true;
                    click(m, h, g, 0, SlotActionType.QUICK_MOVE);
                    return false;
                }
            }
            return true;
        };
    }

    // ---------- giai đoạn 3: đe ----------

    private static void tickAnvil(MinecraftClient mc) {
        ScreenHandler h = mc.player.currentScreenHandler;
        if (useXp && bulkXp && !xpChecked && !anvilStarted && !(h instanceof AnvilScreenHandler)
                && mc.currentScreen == null) {
            xpChecked = true;
            int levels = estimateLevels(mc);
            if (levels > 0 && mc.player.experienceLevel < levels + 1) {
                startBulkXp(mc, levels);
                return;
            }
        }
        if (h instanceof AnvilScreenHandler) {
            resetOpen();
            if (!anvilStarted) {
                anvilStarted = true;
                AutoAnvilMod.setEnabled(true);
                delay = 5;
                return;
            }
            if (!AutoAnvilMod.enabled) {
                closeScreen(mc);
                anvilStarted = false;
                go(mc, Stage.IDLE);
            }
            return;
        }
        if (anvilStarted) {
            AutoAnvilMod.setEnabled(false);
            anvilStarted = false;
            go(mc, Stage.IDLE);
            return;
        }
        if (mc.currentScreen != null) {
            if (++strayTicks > 20) { strayTicks = 0; closeScreen(mc); }
            return;
        }
        strayTicks = 0;
        openNearest(mc, s -> s.isIn(BlockTags.ANVIL), "đe");
    }

    // ---------- mở block (bàn chế tạo / đe) trong tầm tay ----------

    private static void openNearest(MinecraftClient mc, Predicate<BlockState> pred, String what) {
        if (openTarget == null) {
            openTarget = findBlock(mc, pred);
            if (openTarget == null) {
                abort(mc, "Không thấy " + what + " trong tầm 4,5 block, hãy đứng gần hơn");
                return;
            }
            lookAt(mc, openTarget);
            interacted = false;
            openWait = 0;
            delay = 4;
            return;
        }
        if (!interacted) {
            Vec3d hit = Vec3d.ofCenter(openTarget);
            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                    new BlockHitResult(hit, Direction.UP, openTarget, false));
            interacted = true;
            openWait = 0;
            delay = 10;
            return;
        }
        if (++openWait > 2) {
            openTarget = null;
            interacted = false;
            delay = 10;
            if (++openRetries > 5) abort(mc, "Không mở được " + what);
        }
    }

    private static BlockPos findBlock(MinecraftClient mc, Predicate<BlockState> pred) {
        BlockPos base = mc.player.getBlockPos();
        Vec3d eye = mc.player.getEyePos();
        double best = 4.5 * 4.5;
        BlockPos bestPos = null;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dy = -5; dy <= 5; dy++) {
                for (int dz = -5; dz <= 5; dz++) {
                    BlockPos p = base.add(dx, dy, dz);
                    if (!pred.test(mc.world.getBlockState(p))) continue;
                    double d = eye.squaredDistanceTo(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
                    if (d < best) {
                        best = d;
                        bestPos = p.toImmutable();
                    }
                }
            }
        }
        return bestPos;
    }

    private static void lookAt(MinecraftClient mc, BlockPos p) {
        Vec3d eye = mc.player.getEyePos();
        double dx = p.getX() + 0.5 - eye.x;
        double dy = p.getY() + 0.5 - eye.y;
        double dz = p.getZ() + 0.5 - eye.z;
        double dh = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, dh));
        mc.player.setYaw(yaw);
        mc.player.setPitch(pitch);
    }

    private static void resetOpen() {
        openTarget = null;
        interacted = false;
        openWait = 0;
        openRetries = 0;
    }

    // ---------- sách cần lấy (chỉ giáp còn thiếu enchant đó, trừ số sách đã có) ----------

    private static boolean hasEnch(ItemEnchantmentsComponent c, String key) {
        if (c == null) return false;
        if (key.equals("blast")) return levelIn(c, Enchantments.BLAST_PROTECTION) >= 4;
        if (key.equals("unbreaking")) return levelIn(c, Enchantments.UNBREAKING) >= 3;
        return levelIn(c, Enchantments.MENDING) >= 1;
    }

    private static int booksNeeded(MinecraftClient mc, String key) {
        int need = useCraft ? pieceList().size() : 0;
        int have = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isEmpty()) continue;
            if (st.isOf(Items.ENCHANTED_BOOK)) {
                if (hasEnch(st.get(DataComponentTypes.STORED_ENCHANTMENTS), key)) have += st.getCount();
                continue;
            }
            if (st.isOf(Items.ELYTRA)) continue;
            EquippableComponent eq = st.get(DataComponentTypes.EQUIPPABLE);
            if (eq != null && eq.slot().isArmorSlot() && !hasEnch(st.get(DataComponentTypes.ENCHANTMENTS), key)) need++;
        }
        return Math.max(0, need - have);
    }

    // ---------- ước tính level cần cho tất cả giáp (mua exp 1 lần) ----------

    private static int pieceCost(int rc, boolean blast, boolean unb, boolean mend) {
        int t = 0;
        if (blast) { t += 8 + rc; rc = rc * 2 + 1; }
        if (unb) { t += 3 + rc; rc = rc * 2 + 1; }
        if (mend) { t += 2 + rc; rc = rc * 2 + 1; }
        return t;
    }

    private static int estimateLevels(MinecraftClient mc) {
        int total = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isEmpty() || st.isOf(Items.ELYTRA) || st.isOf(Items.ENCHANTED_BOOK)) continue;
            EquippableComponent eq = st.get(DataComponentTypes.EQUIPPABLE);
            if (eq == null || !eq.slot().isArmorSlot()) continue;
            ItemEnchantmentsComponent ec = st.get(DataComponentTypes.ENCHANTMENTS);
            boolean mb = AutoAnvilMod.useBlast && !hasEnch(ec, "blast");
            boolean mu = AutoAnvilMod.useUnbreaking && !hasEnch(ec, "unbreaking");
            boolean mm = AutoAnvilMod.useMending && !hasEnch(ec, "mending");
            int rc = st.getOrDefault(DataComponentTypes.REPAIR_COST, 0);
            total += pieceCost(rc, mb, mu, mm);
        }
        return total;
    }

    private static void startBulkXp(MinecraftClient mc, int levels) {
        AutoAnvilMod.setEnabled(false);
        anvilStarted = false;
        xpBulk = true;
        xpCost = levels;
        xpTarget = Math.min(100, levels + 2);
        xpRound = 0;
        xpPhase = 0;
        shopCmd = false;
        confirmed = false;
        int pts = xpPointsNeeded(mc, xpTarget);
        msg(mc, "Cần khoảng " + levels + " level cho tất cả giáp, mua trước khoảng "
                + (int) Math.ceil(Math.max(0, pts) / 7.0 * 1.15) + " chai exp");
        go(mc, Stage.XP);
        delay = 3;
    }

    // ---------- giai đoạn XP: mua chai exp ở /shop rồi ném ----------

    static boolean xpWanted(MinecraftClient mc, int cost) {
        if (!useXp || stage != Stage.ANVIL) return false;
        if (++xpRounds > 6) return false;
        AutoAnvilMod.setEnabled(false);
        anvilStarted = false;
        xpBulk = false;
        xpCost = cost;
        xpTarget = Math.min(45, cost + 15);
        xpRound = 0;
        xpPhase = 0;
        shopCmd = false;
        confirmed = false;
        msg(mc, "Thiếu XP (cần " + cost + " level), tự mua và ném exp");
        go(mc, Stage.XP);
        delay = 10;
        return true;
    }

    private static int xpForLevel(int l) {
        if (l <= 16) return l * l + 6 * l;
        if (l <= 31) return (int) (2.5 * l * l - 40.5 * l + 360);
        return (int) (4.5 * l * l - 162.5 * l + 2220);
    }

    private static int xpToNext(int l) {
        if (l <= 15) return 2 * l + 7;
        if (l <= 30) return 5 * l - 38;
        return 9 * l - 158;
    }

    private static int xpPointsNeeded(MinecraftClient mc, int targetLevel) {
        int lvl = mc.player.experienceLevel;
        int now = xpForLevel(lvl) + (int) (mc.player.experienceProgress * xpToNext(lvl));
        return xpForLevel(targetLevel) - now;
    }

    private static int invCount(MinecraftClient mc, Item item) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isOf(item)) n += st.getCount();
        }
        return n;
    }

    private static int invIndexOf(MinecraftClient mc, Item item) {
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }

    private static void restoreOffhand(MinecraftClient mc) {
        if (offSlot != -1 && mc.player != null && mc.interactionManager != null) {
            mc.interactionManager.clickSlot(0, offSlot, 40, SlotActionType.SWAP, mc.player);
        }
        offSlot = -1;
    }

    private static void backToAnvil(MinecraftClient mc) {
        restoreOffhand(mc);
        msg(mc, "Đủ XP (level " + mc.player.experienceLevel + "), quay lại đe");
        anvilStarted = false;
        go(mc, Stage.ANVIL);
        delay = 3;
    }

    private static void tickXp(MinecraftClient mc) {
        if (xpPhase == 0) { decideXp(mc); return; }
        if (xpPhase == 1) { tickBuy(mc); return; }
        if (xpPhase == 2) { tickThrow(mc); return; }
        // xpPhase == 3: đã ném xong, chờ orb bay vào người
        if (mc.player.experienceLevel >= xpCost) backToAnvil(mc);
        else xpPhase = 0;
    }

    private static void decideXp(MinecraftClient mc) {
        if (mc.currentScreen != null) { closeScreen(mc); delay = 2; return; }
        int need = xpPointsNeeded(mc, xpTarget);
        if (need <= 0) { backToAnvil(mc); return; }
        int bottlesNeed = (int) Math.ceil(need / 7.0 * 1.15);
        int have = invCount(mc, Items.EXPERIENCE_BOTTLE);
        int free = 0;
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getStack(i).isEmpty()) free++;
        int batch = Math.min(bottlesNeed, have + 64 * Math.max(1, free - 1));
        int toBuy = batch - have;
        if (toBuy > 0) {
            if (++xpRound > 60) { abort(mc, "Mua exp nhiều lần vẫn thiếu"); return; }
            buyTarget = toBuy;
            buyQtyEst = -1;
            buyClicks = 0;
            buyWait = 0;
            shopCmd = false;
            confirmed = false;
            waitTicks = 0;
            xpPhase = 1;
        } else {
            throwLeft = Math.max(1, (int) Math.ceil(need / 7.0 * 1.1));
            xpPhase = 2;
        }
    }

    private static void tickBuy(MinecraftClient mc) {
        ScreenHandler h = mc.player.currentScreenHandler;
        if (!(h instanceof GenericContainerScreenHandler)) {
            if (mc.currentScreen != null) return;
            if (confirmed) { xpPhase = 0; delay = 3; return; }
            if (!shopCmd) {
                mc.player.networkHandler.sendChatCommand("shop");
                shopCmd = true;
                waitTicks = 0;
                delay = 2;
                return;
            }
            if (++waitTicks > 100) abort(mc, "Không mở được menu /shop");
            return;
        }
        waitTicks = 0;
        if (confirmed) { closeScreen(mc); xpPhase = 0; delay = 3; return; }
        int top = top(h);
        String title = mc.currentScreen == null ? "" : norm(mc.currentScreen.getTitle().getString());

        if (title.startsWith("mua")) { buyMenu(mc, h, top); return; }

        String want = title.contains("gear") ? "chai kinh nghiem" : "gear";
        for (int i = 0; i < top; i++) {
            ItemStack st = h.getSlot(i).getStack();
            if (!st.isEmpty() && nameOf(st).contains(want)) {
                buyWait = 0;
                click(mc, h, i, 0, SlotActionType.PICKUP);
                delay = 3;
                return;
            }
        }
        if (++buyWait > 25) {
            dumpSlots(mc, h, top, "Shop (" + title + ")");
            abort(mc, "Không tìm thấy nút trong /shop");
        }
    }

    private static void buyMenu(MinecraftClient mc, ScreenHandler h, int top) {
        int q = 0;
        for (int i = 0; i < top; i++) {
            ItemStack st = h.getSlot(i).getStack();
            if (st.isOf(Items.EXPERIENCE_BOTTLE)) { q = st.getCount(); break; }
        }
        if (buyQtyEst < 0) buyQtyEst = q;
        int remaining = buyTarget - buyQtyEst;

        int bestAdd = -1;
        int bestK = -1;
        int minAdd = -1;
        int minK = Integer.MAX_VALUE;
        int confirm = -1;
        for (int i = 0; i < top; i++) {
            ItemStack st = h.getSlot(i).getStack();
            if (st.isEmpty()) continue;
            String n = nameOf(st);
            if (n.contains("xac nhan")) confirm = i;
            Matcher m = ADD.matcher(n);
            if (m.find()) {
                int k = toInt(m.group(1), 0);
                if (k <= 0) continue;
                if (k <= remaining && k > bestK) { bestK = k; bestAdd = i; }
                if (k < minK) { minK = k; minAdd = i; }
            }
        }
        if (remaining > 0 && bestAdd != -1 && ++buyClicks <= 60) {
            click(mc, h, bestAdd, 0, SlotActionType.PICKUP);
            buyQtyEst += bestK;
            delay = 2;
            return;
        }
        if (confirm != -1) {
            click(mc, h, confirm, 0, SlotActionType.PICKUP);
            confirmed = true;
            msg(mc, "Đã mua khoảng " + buyQtyEst + " chai exp");
            delay = 5;
            return;
        }
        if (++buyWait > 25) {
            dumpSlots(mc, h, top, "Mua chai exp");
            abort(mc, "Không nhận ra menu mua chai exp");
        }
    }

    private static void tickThrow(MinecraftClient mc) {
        if (mc.currentScreen != null) { closeScreen(mc); delay = 2; return; }
        int lvl = mc.player.experienceLevel;
        boolean inHand = mc.player.getOffHandStack().isOf(Items.EXPERIENCE_BOTTLE);
        int idx = invIndexOf(mc, Items.EXPERIENCE_BOTTLE);
        if (lvl >= xpTarget || throwLeft <= 0 || (!inHand && idx == -1)) {
            restoreOffhand(mc);
            xpPhase = 3;
            delay = 25;
            return;
        }
        if (!inHand) {
            offSlot = idx < 9 ? 36 + idx : idx;
            mc.interactionManager.clickSlot(0, offSlot, 40, SlotActionType.SWAP, mc.player);
            delay = 2;
            return;
        }
        mc.interactionManager.interactItem(mc.player, Hand.OFF_HAND);
        throwLeft--;
        delay = 0;
    }

    private static void dumpSlots(MinecraftClient mc, ScreenHandler h, int top, String label) {
        StringBuilder sb = new StringBuilder("[Debug] " + label + ": ");
        int shown = 0;
        for (int i = 0; i < top && shown < 14; i++) {
            ItemStack st = h.getSlot(i).getStack();
            if (st.isEmpty()) continue;
            sb.append(i).append("=").append(st.getName().getString()).append("; ");
            shown++;
        }
        msg(mc, sb.toString());
    }

    // ---------- tính số lượng cần lấy ----------

    private static int totalDiamondsNeeded() {
        int need = 0;
        for (int[] p : pieceList()) need += p.length;
        return need;
    }

    private static int blocksStillNeeded(ScreenHandler h, int top) {
        if (!useCraft) return 0;
        int need = totalDiamondsNeeded();
        int haveD = count(h, top, h.slots.size(), Items.DIAMOND);
        int haveB = count(h, top, h.slots.size(), Items.DIAMOND_BLOCK);
        int left = need - haveD - haveB * 9;
        return left <= 0 ? 0 : (left + 8) / 9;
    }

    private static int bookCap(MinecraftClient mc) {
        int pieces = useCraft ? pieceList().size() : 0;
        for (int i = 0; i < 36; i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isEmpty() || st.isOf(Items.ELYTRA)) continue;
            EquippableComponent eq = st.get(DataComponentTypes.EQUIPPABLE);
            if (eq != null && eq.slot().isArmorSlot()) pieces++;
        }
        return Math.max(1, pieces);
    }

    private static String bookKey(ItemStack stack, String text) {
        ItemEnchantmentsComponent c = stack.get(DataComponentTypes.STORED_ENCHANTMENTS);
        if (c != null) {
            if (AutoAnvilMod.useBlast && levelIn(c, Enchantments.BLAST_PROTECTION) >= 4) return "blast";
            if (AutoAnvilMod.useUnbreaking && levelIn(c, Enchantments.UNBREAKING) >= 3) return "unbreaking";
            if (AutoAnvilMod.useMending && levelIn(c, Enchantments.MENDING) >= 1) return "mending";
        }
        if (AutoAnvilMod.useBlast && text.contains("blast protection iv")) return "blast";
        if (AutoAnvilMod.useUnbreaking && text.contains("unbreaking iii")) return "unbreaking";
        if (AutoAnvilMod.useMending && text.contains("mending")) return "mending";
        return null;
    }

    private static int levelIn(ItemEnchantmentsComponent c, RegistryKey<Enchantment> key) {
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : c.getEnchantmentEntries()) {
            if (e.getKey().matchesKey(key)) return e.getIntValue();
        }
        return 0;
    }

    private static void dumpOrders(MinecraftClient mc, ScreenHandler h, int top) {
        StringBuilder sb = new StringBuilder("[Debug] Đơn: ");
        int shown = 0;
        for (int i = 0; i < top && shown < 10; i++) {
            ItemStack st = h.getSlot(i).getStack();
            if (st.isEmpty() || !nameOf(st).contains("don hang cua")) continue;
            String lo = loreOf(st).replace('\n', ' ');
            if (lo.length() > 70) lo = lo.substring(0, 70);
            String k = st.isOf(Items.ENCHANTED_BOOK) ? bookKey(st, nameOf(st) + "\n" + loreOf(st))
                    : (st.isOf(Items.DIAMOND_BLOCK) ? "block" : "-");
            sb.append(i).append("[").append(st.getItem()).append("->").append(k).append("] ").append(lo).append(" ; ");
            shown++;
        }
        msg(mc, sb.toString());
    }

    // ---------- tiện ích ----------

    private static void click(MinecraftClient mc, ScreenHandler h, int slot, int button, SlotActionType type) {
        mc.interactionManager.clickSlot(h.syncId, slot, button, type, mc.player);
    }

    private static void closeScreen(MinecraftClient mc) {
        if (mc.player == null) return;
        if (mc.currentScreen != null) mc.player.closeHandledScreen();
        if (mc.currentScreen != null) mc.setScreen(null);
    }

    private static void msg(MinecraftClient mc, String t) {
        if (mc.player != null) mc.player.sendMessage(Text.literal(t), false);
    }

    private static int top(ScreenHandler h) { return h.slots.size() - 36; }

    private static int invFree(ScreenHandler h, int top) {
        int n = 0;
        for (int i = top; i < h.slots.size(); i++) if (h.getSlot(i).getStack().isEmpty()) n++;
        return n;
    }

    private static int invTotal(ScreenHandler h, int top) {
        int n = 0;
        for (int i = top; i < h.slots.size(); i++) n += h.getSlot(i).getStack().getCount();
        return n;
    }

    private static int count(ScreenHandler h, int from, int to, Item item) {
        int n = 0;
        for (int i = from; i < to && i < h.slots.size(); i++) {
            ItemStack s = h.getSlot(i).getStack();
            if (s.isOf(item)) n += s.getCount();
        }
        return n;
    }

    private static int findItem(ScreenHandler h, int from, int to, Item item) {
        for (int i = from; i < to && i < h.slots.size(); i++) {
            if (h.getSlot(i).getStack().isOf(item)) return i;
        }
        return -1;
    }

    private static int findEmpty(ScreenHandler h, int from, int to) {
        for (int i = from; i < to && i < h.slots.size(); i++) {
            if (h.getSlot(i).getStack().isEmpty()) return i;
        }
        return -1;
    }

    private static int toInt(String s, int def) {
        String d = s.replaceAll("[^0-9]", "");
        if (d.isEmpty()) return def;
        try { return Integer.parseInt(d); } catch (NumberFormatException e) { return def; }
    }

    private static final String SMALL_FROM = "\u1D00\u0299\u1D04\u1D05\u1D07\uA730\u0262\u029C\u026A\u1D0A\u1D0B\u029F\u1D0D\u0274\u1D0F\u1D18\u0280\uA731\u1D1B\u1D1C\u1D20\u1D21\u028F\u1D22";
    private static final String SMALL_TO = "abcdefghijklmnoprstuvwyz";

    static String norm(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            int idx = SMALL_FROM.indexOf(ch);
            sb.append(idx >= 0 ? SMALL_TO.charAt(idx) : ch);
        }
        String n = Normalizer.normalize(sb.toString(), Normalizer.Form.NFKD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }

    private static String nameOf(ItemStack s) {
        return norm(s.getName().getString());
    }

    private static String loreOf(ItemStack s) {
        LoreComponent l = s.get(DataComponentTypes.LORE);
        if (l == null) return "";
        StringBuilder sb = new StringBuilder();
        for (Text t : l.lines()) sb.append(norm(t.getString())).append('\n');
        return sb.toString();
    }
}
