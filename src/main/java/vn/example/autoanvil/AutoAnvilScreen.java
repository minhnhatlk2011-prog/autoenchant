package vn.example.autoanvil;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class AutoAnvilScreen extends Screen {

    private static final int PAGES = 2;
    private static int page = 0;

    public AutoAnvilScreen() {
        super(Text.literal("AutoAnvil"));
        page = 0;
    }

    private int top0() {
        return Math.max(30, this.height / 2 - 120);
    }

    @Override
    protected void init() {
        int w = 230;
        int h = 20;
        int gap = 22;
        int x = this.width / 2 - w / 2;
        int y = top0();

        if (page == 0) {
            // trang 1: lấy đồ và chế giáp
            toggle(x, y, w, h, "Tự động /order", () -> AutoPipeline.useOrder, v -> AutoPipeline.useOrder = v);
            y += gap;
            toggle(x, y, w, h, "Lấy sách enchant", () -> AutoPipeline.orderBooks, v -> AutoPipeline.orderBooks = v);
            y += gap;
            toggle(x, y, w, h, "Lấy block diamond", () -> AutoPipeline.orderBlocks, v -> AutoPipeline.orderBlocks = v);
            y += gap;
            toggle(x, y, w, h, "Tự chế tạo giáp", () -> AutoPipeline.useCraft, v -> AutoPipeline.useCraft = v);
            y += gap;
            int pw = (w - 6) / 4;
            small(x, y, pw, h, "Mũ", () -> AutoPipeline.pHelmet, v -> AutoPipeline.pHelmet = v);
            small(x + (pw + 2), y, pw, h, "Áo", () -> AutoPipeline.pChest, v -> AutoPipeline.pChest = v);
            small(x + (pw + 2) * 2, y, pw, h, "Quần", () -> AutoPipeline.pLegs, v -> AutoPipeline.pLegs = v);
            small(x + (pw + 2) * 3, y, pw, h, "Giày", () -> AutoPipeline.pBoots, v -> AutoPipeline.pBoots = v);
            y += gap;
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Số bộ giáp: " + AutoPipeline.sets), b -> {
                AutoPipeline.sets = AutoPipeline.sets >= 4 ? 1 : AutoPipeline.sets + 1;
                this.clearAndInit();
            }).dimensions(x, y, w, h).build());
            y += gap;
        } else {
            // trang 2: đe, exp, enchant
            toggle(x, y, w, h, "Tự mở đe và ghép", () -> AutoPipeline.useAnvil, v -> AutoPipeline.useAnvil = v);
            y += gap;
            toggle(x, y, w, h, "Tự mua và ném exp", () -> AutoPipeline.useXp, v -> AutoPipeline.useXp = v);
            y += gap;
                        toggle(x, y, w, h, "Mua exp 1 lần cho cả bộ", () -> AutoPipeline.bulkXp, v -> AutoPipeline.bulkXp = v);
            y += gap;
            toggle(x, y, w, h, "Lấy sách từ rương", () -> AutoAnvilMod.takeFromChest, v -> AutoAnvilMod.takeFromChest = v);
            y += gap + 6;
            toggle(x, y, w, h, "Blast Protection IV", () -> AutoAnvilMod.useBlast, v -> AutoAnvilMod.useBlast = v);
            y += gap;
            toggle(x, y, w, h, "Unbreaking III", () -> AutoAnvilMod.useUnbreaking, v -> AutoAnvilMod.useUnbreaking = v);
            y += gap;
            toggle(x, y, w, h, "Mending", () -> AutoAnvilMod.useMending, v -> AutoAnvilMod.useMending = v);
            y += gap;
        }

        // hàng chuyển trang
        y += 6;
        int half = (w - 4) / 2;
        ButtonWidget prev = ButtonWidget.builder(Text.literal("< Trang trước"), b -> {
            if (page > 0) page--;
            this.clearAndInit();
        }).dimensions(x, y, half, h).build();
        prev.active = page > 0;
        this.addDrawableChild(prev);
        ButtonWidget next = ButtonWidget.builder(Text.literal("Trang sau >"), b -> {
            if (page < PAGES - 1) page++;
            this.clearAndInit();
        }).dimensions(x + half + 4, y, half, h).build();
        next.active = page < PAGES - 1;
        this.addDrawableChild(next);
        y += gap;

        // nút dưới cùng
        this.addDrawableChild(ButtonWidget.builder(Text.literal("BẮT ĐẦU TỰ ĐỘNG"), b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            this.close();
            AutoPipeline.start(mc);
        }).dimensions(x, y, w, h).build());
        y += gap;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Đóng"), b -> this.close())
                .dimensions(x, y, w, h).build());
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
        Text t = Text.literal("AutoAnvil - trang " + (page + 1) + "/" + PAGES);
        context.drawCenteredTextWithShadow(this.textRenderer, t, this.width / 2, top0() - 16, 0xFFFFFF);
    }
}
