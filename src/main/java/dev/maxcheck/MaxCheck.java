package dev.maxcheck;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class MaxCheck implements ClientModInitializer {
    private static KeyMapping key;
    private static ItemStack hovered = ItemStack.EMPTY;
    private static long hoveredAt;
    private static ItemStack shown = ItemStack.EMPTY;
    private static int scroll;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("maxcheck", "main"));
        key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.maxcheck.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, category));
        Checklist.fetchItems();

        // Remember whatever item's tooltip was drawn last: that's the hovered item.
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            hovered = stack;
            hoveredAt = System.currentTimeMillis();
            // Hide tooltips while the panel is open so they don't cover it.
            if (!shown.isEmpty() && Minecraft.getInstance().screen instanceof AbstractContainerScreen<?>) lines.clear();
        });

        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?>)) return;
            shown = ItemStack.EMPTY;

            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
                if (!shown.isEmpty() && event.key() == GLFW.GLFW_KEY_ESCAPE) {
                    shown = ItemStack.EMPTY;
                    return false;
                }
                if (!key.matches(event)) return true;
                if (!shown.isEmpty()) {
                    shown = ItemStack.EMPTY;
                    return false;
                }
                boolean fresh = System.currentTimeMillis() - hoveredAt < 250;
                if (fresh && Checklist.of(hovered) != null) {
                    shown = hovered.copy();
                    scroll = 0;
                    return false;
                }
                return true;
            });
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) -> {
                if (shown.isEmpty()) return true;
                scroll -= (int) Math.signum(vertical) * 3;
                return false;
            });
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
                if (!shown.isEmpty()) draw(graphics, client.font, s.width, s.height);
            });
        });
    }

    private static void draw(GuiGraphicsExtractor graphics, Font font, int screenWidth, int screenHeight) {
        Checklist.Result result = Checklist.of(shown);
        if (result == null) return;
        List<Checklist.Entry> entries = result.entries();
        long done = entries.stream().filter(Checklist.Entry::done).count();

        int width = Math.min(260, screenWidth - 10);
        int rows = Math.max(1, (screenHeight - 80) / 10);
        int total = entries.size() + result.notes().size();
        scroll = Math.max(0, Math.min(scroll, total - rows));
        int visible = Math.min(rows, total);
        int height = visible * 10 + 46;
        int x = (screenWidth - width) / 2;
        int y = (screenHeight - height) / 2;

        graphics.nextStratum();
        graphics.fill(x, y, x + width, y + height, 0xF0101018);
        graphics.text(font, font.plainSubstrByWidth(result.title(), width - 12), x + 6, y + 6, 0xFFFFAA00, true);
        if (!entries.isEmpty()) {
            graphics.text(font, done + "/" + entries.size() + " done (" + (100 * done / entries.size()) + "%)", x + 6, y + 18, 0xFFFFFFFF, true);
            graphics.fill(x + 6, y + 29, x + width - 6, y + 33, 0xFF404040);
            graphics.fill(x + 6, y + 29, x + 6 + (int) ((width - 12) * done / entries.size()), y + 33, 0xFF55FF55);
        }
        for (int i = 0; i < visible; i++) {
            int index = scroll + i;
            String text;
            int color;
            if (index < entries.size()) {
                Checklist.Entry e = entries.get(index);
                text = (e.done() ? "[x] " : "[ ] ") + e.text();
                color = e.done() ? 0xFF55FF55 : 0xFFFF7777;
            } else {
                text = result.notes().get(index - entries.size());
                color = 0xFFAAAAAA;
            }
            graphics.text(font, font.plainSubstrByWidth(text, width - 12), x + 6, y + 38 + i * 10, color, true);
        }
    }
}
