package vn.example.autoanvil;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AutoAnvilMod implements ClientModInitializer {

    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("autoanvil", "main"));
    private static KeyBinding toggleKey;
    private static KeyBinding menuKey;
    static boolean enabled = false;
    static boolean takeFromChest = true;
    static boolean useBlast = true;
    static boolean useUnbreaking = true;
    static boolean useMending = true;
    private static int cooldown = 0;
    private static int stuckTicks = 0;
    private static int notifiedSync = -1;
    private static final Set<String> skipped = new HashSet<>();

    private record Need(RegistryKey<Enchantment> key, int level) {}
    private static List<Need> needs() {
        List<Need> l = new ArrayList<>();
        if (useBlast) l.add(new Need(Enchantments.BLAST_PROTECTION, 4));
        if (useUnbreaking) l.add(new Need(Enchantments.UNBREAKING, 3));
        if (useMending) l.add(new Need(Enchantments.MENDING, 1));
        return l;
    }

    static void setEnabled(boolean v) {
        enabled = v;
        stuckTicks = 0;
        skipped.clear();
    }

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autoanvil.toggle", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K, CATEGORY));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autoanvil.menu", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient mc) {
        if (mc.player == null) 
            return;
    AutoPipeline.tick(mc);
    

        while (menuKey.wasPressed()) {
            if (mc.currentScreen == null) mc.setScreen(new AutoAnvilScreen());
        }

        while (toggleKey.wasPressed()) {
            if (AutoPipeline.running()) { AutoPipeline.cancel(mc); continue; }
            setEnabled(!enabled);
            mc.player.sendMessage(Text.literal("AutoAnvil: " + (enabled ? "BẬT" : "TẮT")), true);
        }
        if (!enabled) return;
        ScreenHandler cur = mc.player.currentScreenHandler;

        // Rương / thùng / shulker đang mở bằng tay -> lấy sách hữu ích về túi
        if (cur instanceof GenericContainerScreenHandler || cur instanceof ShulkerBoxScreenHandler) {
            if (!takeFromChest) return;
            if (cooldown-- > 0) return;
            cooldown = 3;
            takeBooks(mc, cur);
            return;
        }

        if (!(cur instanceof AnvilScreenHandler anvil)) return;
        if (cooldown-- > 0) return;
        cooldown = 3;

        PlayerEntity p = mc.player;
        int syncId = anvil.syncId;
        ItemStack in0 = anvil.getSlot(0).getStack();
        ItemStack in1 = anvil.getSlot(1).getStack();
        ItemStack out = anvil.getSlot(2).getStack();

        if (!out.isEmpty()) {
            stuckTicks = 0;
            int cost = anvil.getLevelCost();
            if (p.experienceLevel < cost && !p.isCreative()) {
                click(mc, syncId, 0);
                click(mc, syncId, 1);
                                if (AutoPipeline.xpWanted(mc, cost)) return;
                stop(mc, "Không đủ XP (cần " + cost + " level)");
                return;
            }
            boolean done = isComplete(out);
            click(mc, syncId, 2);
            if (done) p.sendMessage(Text.literal("Xong 1 món, qua món tiếp theo"), false);
            return;
        }

        if (in0.isEmpty()) {
            int slot = findInInventory(anvil, s -> isArmor(s) && !isComplete(s) && !skipped.contains(fingerprint(s)));
            if (slot == -1) {
                stop(mc, "Hết món để làm (đã xong hoặc thiếu sách)");
                return;
            }
            click(mc, syncId, slot);
            return;
        }

        if (in1.isEmpty()) {
            final ItemStack armor = in0;
            int slot = findInInventory(anvil, s -> s.isOf(Items.ENCHANTED_BOOK) && bookHelps(s, armor));
            if (slot == -1) {
                skipped.add(fingerprint(armor));
                click(mc, syncId, 0);
                return;
            }
            click(mc, syncId, slot);
            return;
        }

        if (++stuckTicks > 8) {
            stuckTicks = 0;
            skipped.add(fingerprint(in0));
            click(mc, syncId, 1);
            click(mc, syncId, 0);
        }
    }

    private static void click(MinecraftClient mc, int syncId, int slot) {
        mc.interactionManager.clickSlot(syncId, slot, 0, SlotActionType.QUICK_MOVE, mc.player);
    }

    private static void stop(MinecraftClient mc, String reason) {
        enabled = false;
        stuckTicks = 0;
        skipped.clear();
        mc.player.sendMessage(Text.literal("AutoAnvil tắt: " + reason), false);
    }

    private static String fingerprint(ItemStack s) {
        return s.getItem() + "|" + s.getDamage() + "|" + s.get(DataComponentTypes.ENCHANTMENTS);
    }

    private static int findInInventory(AnvilScreenHandler h, java.util.function.Predicate<ItemStack> pred) {
        for (int i = 3; i < h.slots.size(); i++) {
            ItemStack s = h.getSlot(i).getStack();
            if (!s.isEmpty() && pred.test(s)) return i;
        }
        return -1;
    }

    private static boolean isArmor(ItemStack s) {
        if (s.isOf(Items.ELYTRA)) return false;
        EquippableComponent eq = s.get(DataComponentTypes.EQUIPPABLE);
        return eq != null && eq.slot().isArmorSlot();
    }

    private static int levelOf(ItemEnchantmentsComponent c, RegistryKey<Enchantment> key) {
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : c.getEnchantmentEntries()) {
            if (e.getKey().matchesKey(key)) return e.getIntValue();
        }
        return 0;
    }

    private static ItemEnchantmentsComponent armorEnchants(ItemStack s) {
        ItemEnchantmentsComponent c = s.get(DataComponentTypes.ENCHANTMENTS);
        return c != null ? c : ItemEnchantmentsComponent.DEFAULT;
    }

    private static ItemEnchantmentsComponent bookEnchants(ItemStack s) {
        ItemEnchantmentsComponent c = s.get(DataComponentTypes.STORED_ENCHANTMENTS);
        return c != null ? c : ItemEnchantmentsComponent.DEFAULT;
    }

    private static boolean isComplete(ItemStack armor) {
        ItemEnchantmentsComponent c = armorEnchants(armor);
        for (Need n : needs()) if (levelOf(c, n.key()) < n.level()) return false;
        return true;
    }

    private static boolean bookHelps(ItemStack book, ItemStack armor) {
        ItemEnchantmentsComponent b = bookEnchants(book);
        ItemEnchantmentsComponent a = armorEnchants(armor);
        for (Need n : needs()) {
            if (levelOf(a, n.key()) < n.level() && levelOf(b, n.key()) >= n.level()) return true;
        }
        return false;
    }

    // ---------- lấy sách từ rương ----------

    private static void takeBooks(MinecraftClient mc, ScreenHandler h) {
        int containerSlots = h.slots.size() - 36; // 36 ô cuối là túi đồ + hotbar của người chơi

        boolean hasEmpty = false;
        for (int i = containerSlots; i < h.slots.size(); i++) {
            if (h.getSlot(i).getStack().isEmpty()) { hasEmpty = true; break; }
        }

        for (int i = 0; i < containerSlots; i++) {
            ItemStack st = h.getSlot(i).getStack();
            if (st.isOf(Items.ENCHANTED_BOOK) && isUsefulBook(st)) {
                if (!hasEmpty) {
                    stop(mc, "Túi đồ đầy, hãy dọn bớt chỗ trống");
                    return;
                }
                mc.interactionManager.clickSlot(h.syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
                return;
            }
        }

        if (notifiedSync != h.syncId) {
            notifiedSync = h.syncId;
            mc.player.sendMessage(Text.literal("Đã lấy hết sách hữu ích, mở đe để ghép"), false);
        }
    }

    private static boolean isUsefulBook(ItemStack book) {
        ItemEnchantmentsComponent b = bookEnchants(book);
        for (Need n : needs()) {
            if (levelOf(b, n.key()) >= n.level()) return true;
        }
        return false;
    }
}
