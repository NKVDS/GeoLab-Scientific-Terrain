package com.geolab.client;

import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Keyboard, focus, tooltip and narration remain vanilla; only the visual treatment is custom. */
final class TerrainMenuButton extends Button {
    private final BooleanSupplier selected;
    TerrainMenuButton(int x, int y, int width, int height, Component label,
                      OnPress pressed, BooleanSupplier selected) {
        super(x, y, width, height, label, pressed, DEFAULT_NARRATION);
        this.selected = selected;
    }
    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        boolean chosen = selected.getAsBoolean();
        int background = !active ? 0xFF202A34 : chosen ? 0xFF294B4B : isHoveredOrFocused() ? 0xFF314353 : 0xFF233140;
        graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), background);
        if (chosen || isHoveredOrFocused())
            graphics.fill(getX(), getY(), getX() + 3, getY() + getHeight(), TerrainScreenStyle.ACCENT);
        var font = Minecraft.getInstance().font;
        graphics.centeredText(font, font.plainSubstrByWidth(getMessage().getString(), getWidth() - 16),
                getX() + getWidth() / 2, getY() + (getHeight() - 9) / 2,
                active ? TerrainScreenStyle.TEXT : TerrainScreenStyle.MUTED);
    }
}
