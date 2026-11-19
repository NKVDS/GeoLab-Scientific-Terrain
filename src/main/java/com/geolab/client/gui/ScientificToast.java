package com.geolab.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * In-wizard floating frosted glass toast warning explaining scientific incompatibilities (C1 gate feedback).
 * Dynamically computes wrapped height and applies scissor clipping so long explanations never bleed past card bounds.
 */
public final class ScientificToast {
    private static final double TOTAL_DURATION_SEC = 3.5;
    private static final double FADE_IN_SEC = 0.20;
    private static final double FADE_OUT_START_SEC = 3.0;

    private Component title = Component.empty();
    private Component message = Component.empty();
    private double triggerTimeSec = -1.0;

    public void show(Component title, Component message, double currentTimeSec) {
        this.title = title != null ? title : Component.literal("⚠ [科学自洽预检]");
        this.message = message != null ? message : Component.empty();
        this.triggerTimeSec = currentTimeSec;
    }

    public boolean isVisible(double currentTimeSec) {
        return triggerTimeSec >= 0.0 && (currentTimeSec - triggerTimeSec) < TOTAL_DURATION_SEC;
    }

    public void dismiss() {
        this.triggerTimeSec = -1.0;
    }

    public void render(GuiGraphicsExtractor graphics, Font font, int screenWidth, int screenHeight, double currentTimeSec) {
        if (!isVisible(currentTimeSec)) return;

        double elapsed = currentTimeSec - triggerTimeSec;
        float alpha;
        if (elapsed < FADE_IN_SEC) {
            float progress = (float) (elapsed / FADE_IN_SEC);
            alpha = progress * progress * (3.0f - 2.0f * progress);
        } else if (elapsed > FADE_OUT_START_SEC) {
            float progress = (float) ((TOTAL_DURATION_SEC - elapsed) / (TOTAL_DURATION_SEC - FADE_OUT_START_SEC));
            alpha = Math.max(0.0f, Math.min(1.0f, progress));
        } else {
            alpha = 1.0f;
        }

        int a = Math.max(0, Math.min(255, (int) (alpha * 240)));
        int borderAlpha = Math.max(0, Math.min(255, (int) (alpha * 255)));

        int bgCol = (a << 24) | 0x240A0A;
        int borderCol = (borderAlpha << 24) | 0xFF5555;
        int titleCol = (borderAlpha << 24) | 0xFF8888;
        int textCol = (borderAlpha << 24) | 0xEEEEEE;

        int toastWidth = Math.max(160, Math.min(620, screenWidth - 32));
        int innerWidth = Math.max(80, toastWidth - 20);
        int wrappedH = font.wordWrapHeight(message, innerWidth);
        int toastHeight = Math.min(Math.max(40, 24 + wrappedH), Math.max(40, screenHeight - 60));

        int x0 = (screenWidth - toastWidth) / 2;
        int y0 = Math.max(12, screenHeight - toastHeight - 34);

        graphics.fill(x0, y0, x0 + toastWidth, y0 + toastHeight, bgCol);
        graphics.outline(x0, y0, toastWidth, toastHeight, borderCol);

        graphics.enableScissor(x0 + 2, y0 + 2, x0 + toastWidth - 2, y0 + toastHeight - 2);
        try {
            String safeTitle = font.plainSubstrByWidth(title.getString(), innerWidth);
            graphics.text(font, Component.literal(safeTitle), x0 + 10, y0 + 6, titleCol, true);
            graphics.textWithWordWrap(font, message, x0 + 10, y0 + 18, innerWidth, textCol);
        } finally {
            graphics.disableScissor();
        }
    }
}
