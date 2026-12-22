package vn.example.autoanvil;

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
        int w = 220;
        int h = 20;
        int x = this.width / 2 - w / 2;
        int y = this.height / 2 - 90;
        int gap = 24;

        toggle(x, y, w, h, "AutoAnvil", () -> AutoAnvilMod.enabled, AutoAnvilMod::setEnabled);
        toggle(x, y + gap, w, h, "Lấy sách từ rương", () -> AutoAnvilMod.takeFromChest, v -> AutoAnvilMod.takeFromChest = v);
        toggle(x, y + gap * 2 + 8, w, h, "Blast Protection IV", () -> AutoAnvilMod.useBlast, v -> AutoAnvilMod.useBlast = v);
        toggle(x, y + gap * 3 + 8, w, h, "Unbreaking III", () -> AutoAnvilMod.useUnbreaking, v -> AutoAnvilMod.useUnbreaking = v);
        toggle(x, y + gap * 4 + 8, w, h, "Mending", () -> AutoAnvilMod.useMending, v -> AutoAnvilMod.useMending = v);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Đóng"), b -> this.close())
                .dimensions(x, y + gap * 5 + 20, w, h).build());
    }

    private void toggle(int x, int y, int w, int h, String name, BooleanSupplier get, Consumer<Boolean> set) {
        Text label = Text.literal(name + ": " + (get.getAsBoolean() ? "BẬT" : "TẮT"));
        this.addDrawableChild(ButtonWidget.builder(label, b -> {
            set.accept(!get.getAsBoolean());
            this.clearAndInit();
        }).dimensions(x, y, w, h).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, this.height / 2 - 112, 0xFFFFFF);
    }
}
