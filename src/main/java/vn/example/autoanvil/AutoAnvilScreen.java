package vn.example.autoanvil;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class AutoAnvilScreen extends Screen {

    public AutoAnvilScreen() {
        super(Text.literal("AutoAnvil"));
    }

    @Override
    protected void init() {
        int w = 190;
        int h = 20;
        int gap = 22;
        int lx = this.width / 2 - w - 5;
        int rx = this.width / 2 + 5;
        int y0 = Math.max(30, this.height / 2 - 105);

        // cột trái: tự động toàn bộ
        int y = y0;
        toggle(lx, y, w, h, "Tự động /order", () -> AutoPipeline.useOrder, v -> AutoPipeline.useOrder = v);
        y += gap;
        toggle(lx, y, w, h, "Lấy sách enchant", () -> AutoPipeline.orderBooks, v -> AutoPipeline.orderBooks = v);
        y += gap;
        toggle(lx, y, w, h, "Lấy block diamond", () -> AutoPipeline.orderBlocks, v -> AutoPipeline.orderBlocks = v);
        y += gap;
        toggle(lx, y, w, h, "Tự chế tạo giáp", () -> AutoPipeline.useCraft, v -> AutoPipeline.useCraft = v);
        y += gap;
        int pw = (w - 6) / 4;
        small(lx, y, pw, h, "Mũ", () -> AutoPipeline.pHelmet, v -> AutoPipeline.pHelmet = v);
        small(lx + (pw + 2), y, pw, h, "Áo", () -> AutoPipeline.pChest, v -> AutoPipeline.pChest = v);
        small(lx + (pw + 2) * 2, y, pw, h, "Quần", () -> AutoPipeline.pLegs, v -> AutoPipeline.pLegs = v);
        small(lx + (pw + 2) * 3, y, pw, h, "Giày", () -> AutoPipeline.pBoots, v -> AutoPipeline.pBoots = v);
        y += gap;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Số bộ giáp: " + AutoPipeline.sets), b -> {
            AutoPipeline.sets = AutoPipeline.sets >= 4 ? 1 : AutoPipeline.sets + 1;
            this.clearAndInit();
        }).dimensions(lx, y, w, h).build());
        y += gap;
        toggle(lx, y, w, h, "Tự mở đe và ghép", () -> AutoPipeline.useAnvil, v -> AutoPipeline.useAnvil = v);
        y += gap;
        int yBottom = y;
                toggle(lx, y, w, h, "Tự mua và ném exp", () -> AutoPipeline.useXp, v -> AutoPipeline.useXp = v);
        y += gap;

        // cột phải: chỉnh tay
        int ry = y0;
        toggle(rx, ry, w, h, "AutoAnvil (đe đang mở)", () -> AutoAnvilMod.enabled, AutoAnvilMod::setEnabled);
        ry += gap;
        toggle(rx, ry, w, h, "Lấy sách từ rương", () -> AutoAnvilMod.takeFromChest, v -> AutoAnvilMod.takeFromChest = v);
        ry += gap + 6;
        toggle(rx, ry, w, h, "Blast Protection IV", () -> AutoAnvilMod.useBlast, v -> AutoAnvilMod.useBlast = v);
        ry += gap;
        toggle(rx, ry, w, h, "Unbreaking III", () -> AutoAnvilMod.useUnbreaking, v -> AutoAnvilMod.useUnbreaking = v);
        ry += gap;
        toggle(rx, ry, w, h, "Mending", () -> AutoAnvilMod.useMending, v -> AutoAnvilMod.useMending = v);

        // nút dưới cùng
        this.addDrawableChild(ButtonWidget.builder(Text.literal("BẮT ĐẦU TỰ ĐỘNG"), b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            this.close();
            AutoPipeline.start(mc);
        }).dimensions(lx, yBottom + 4, w * 2 + 10, h).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Đóng"), b -> this.close())
                .dimensions(lx, yBottom + 4 + gap, w * 2 + 10, h).build());
    }

    private void toggle(int x, int y, int w, int h, String name, BooleanSupplier get, Consumer<Boolean> set) {
        Text label = Text.literal(name + ": " + (get.getAsBoolean() ? "BẬT" : "TẮT"));
        this.addDrawableChild(ButtonWidget.builder(label, b -> {
            set.accept(!get.getAsBoolean());
            this.clearAndInit();
        }).dimensions(x, y, w, h).build());
    }

    private void small(int x, int y, int w, int h, String name, BooleanSupplier get, Consumer<Boolean> set) {
        Text label = Text.literal(name + (get.getAsBoolean() ? " ON" : " OFF"));
        this.addDrawableChild(ButtonWidget.builder(label, b -> {
            set.accept(!get.getAsBoolean());
            this.clearAndInit();
        }).dimensions(x, y, w, h).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, Math.max(30, this.height / 2 - 105) - 16, 0xFFFFFF);
    }
}
