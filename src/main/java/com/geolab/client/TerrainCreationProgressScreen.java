package com.geolab.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A cancelable read-only planning screen. Closing invalidates the owner's completion callback. */
public final class TerrainCreationProgressScreen extends Screen {
    private final Screen parent;
    public TerrainCreationProgressScreen(Screen parent) {
        super(Component.translatable("geolab.terrain_creation.planning"));
        this.parent = parent;
    }
    @Override protected void init() {
        int buttonWidth = Math.min(180, width - 32);
        addRenderableWidget(new TerrainMenuButton((width - buttonWidth)/2, height - 46, buttonWidth, 24,
                Component.translatable("gui.cancel"), b -> onClose(), () -> false));
    }
    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xFF111923);
        g.centeredText(font, title, width/2, height/2 - 30, TerrainScreenStyle.TEXT);
        g.textWithWordWrap(font, Component.translatable("geolab.terrain_creation.detail"),
                24, height/2 - 8, width - 48, TerrainScreenStyle.MUTED);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }
}
