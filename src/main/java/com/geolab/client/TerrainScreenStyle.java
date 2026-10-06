package com.geolab.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** GeoLab's plain sidebar and content cards, in scaled screen coordinates. */
final class TerrainScreenStyle {
    static final int TEXT = 0xFFE6ECF2;
    static final int MUTED = 0xFF9CABB9;
    static final int ACCENT = 0xFF76C7BA;
    record Layout(int sidebarWidth, int contentLeft, int contentWidth, int footerY) {}
    private TerrainScreenStyle() {}
    static Layout layout(int width, int height) {
        int sidebar = Math.min(176, Math.max(104, width / 3));
        return new Layout(sidebar, sidebar + 18, Math.max(80, width - sidebar - 34), height - 34);
    }
    static void background(GuiGraphicsExtractor graphics, Font font, int width, int height, Component section) {
        var l = layout(width, height);
        graphics.fill(0, 0, width, height, 0xFF111923);
        graphics.fill(0, 0, l.sidebarWidth(), height, 0xFF192431);
        graphics.fill(l.sidebarWidth() - 1, 0, l.sidebarWidth(), height, 0xFF344451);
        graphics.text(font, Component.literal("GEOLAB"), 16, 18, ACCENT, false);
        graphics.text(font, section, 16, 42, MUTED, false);
    }
    static void card(GuiGraphicsExtractor graphics, int left, int top, int width, int height) {
        graphics.fill(left, top, left + width, top + height, 0xFF1D2A37);
        graphics.fill(left, top, left + 3, top + height, ACCENT);
    }
}
