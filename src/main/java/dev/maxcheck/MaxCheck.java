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
            if (!shown.isEmpty()) lines.clear();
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

        // Keep the panel within the viewport at every GUI scale.
        int width = Math.min(420, screenWidth - 32);
        if (width < 80 || screenHeight < 70) return;
        int rowHeight = 13;
        int header = 49, footer = 20;
        int rows = Math.max(1, (screenHeight - 36 - header - footer) / rowHeight);
        int total = entries.size();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, total - rows)));
        int visible = Math.min(rows, total);
        int height = header + visible * rowHeight + footer;
        int x = (screenWidth - width) / 2, y = (screenHeight - height) / 2;
        int right = x + width, bottom = y + height;
        graphics.nextStratum();
        // Dark framed panel, accent rail, and distinct header/footer.
        graphics.fill(x-2, y-2, right+2, bottom+2, 0xD0000000);
        graphics.fill(x, y, right, bottom, 0xFF171B2B);
        graphics.fill(x, y, right, y+header, 0xFF242B40);
        graphics.fill(x, y, x+3, bottom, 0xFF55C9F5);
        graphics.fill(x, y, right, y+2, 0xFF55C9F5);
        graphics.text(font, "MAX CHECK  /  ITEM AUDIT", x+9, y+5, 0xFF74D8FF, false);
        graphics.text(font, fit(font, result.title(), width-18), x+9, y+17, 0xFFFFD16A, true);
        String progress = total == 0 ? "Loading / unavailable" : done + " / " + total + " complete  •  " + (100 * done / total) + "%";
        graphics.text(font, fit(font, progress, width-18), x+9, y+29, 0xFFE5EAF4, false);
        graphics.fill(x+9, y+41, right-9, y+44, 0xFF424B60);
        if (total > 0) graphics.fill(x+9, y+41, x+9+(int)((width-18)*done/total), y+44, 0xFF57DFA1);
        for (int i=0; i<visible; i++) {
            Checklist.Entry e = entries.get(scroll+i);
            int ry = y+header+i*rowHeight;
            graphics.fill(x+4, ry, right-4, ry+rowHeight, (scroll+i)%2==0 ? 0xFF202638 : 0xFF1B2030);
            int status = e.done() ? 0xFF57DFA1 : 0xFFFF787F;
            graphics.fill(x+9, ry+3, x+16, ry+10, status);
            graphics.fill(x+10, ry+4, x+15, ry+9, 0xFF202638);
            if (e.done()) graphics.fill(x+11, ry+5, x+14, ry+8, status);
            graphics.text(font, fit(font, e.text(), width-31), x+21, ry+2, e.done() ? 0xFF8CE9BA : 0xFFFFA1A5, false);
        }
        int fy = bottom-footer;
        graphics.fill(x+3, fy, right, bottom, 0xFF242B40);
        String hint;
        if (total == 0 && !result.notes().isEmpty()) hint = result.notes().get(0);
        else if (total > visible) hint = "Scroll  •  " + (scroll+1) + "–" + (scroll+visible) + " / " + total + "  |  M / Esc: close";
        else hint = "M / Esc: close  •  Optional upgrades included";
        graphics.text(font, fit(font, hint, width-18), x+9, fy+5, 0xFFB5C2D9, false);
    }

    private static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width-font.width("..."))) + "...";
    }
}
