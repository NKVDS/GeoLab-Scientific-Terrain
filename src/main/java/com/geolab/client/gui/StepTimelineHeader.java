package com.geolab.client.gui;

import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Top timeline navigation header for the 4-page wizard.
 * Displays 4 responsive step capsules clipped cleanly to avoid text bleed across borders.
 */
public final class StepTimelineHeader {
    public static final String[] STEP_LABELS = {
        "1. 热量与纬度",
        "2. 水分与季节",
        "3. 地形与骨架",
        "4. 综合与锁定"
    };

    private static final String[] COMPACT_STEP_LABELS = {
        "1.热量/纬度",
        "2.水分/季节",
        "3.地形/骨架",
        "4.沙盘/锁定"
    };

    private static final String[] TINY_STEP_LABELS = {
        "1.热量",
        "2.水季",
        "3.地形",
        "4.锁定"
    };

    private final IntConsumer onStepSelected;

    public StepTimelineHeader(IntConsumer onStepSelected) {
        this.onStepSelected = onStepSelected;
    }

    public static int rightReserveWidth(int screenWidth) {
        int skipW = Math.min(116, Math.max(82, screenWidth / 5));
        return skipW + 24;
    }

    private static Layout computeLayout(int screenWidth) {
        int topY = 10;
        int capsuleHeight = 20;
        int startX = 16;
        int gap = screenWidth < 460 ? 6 : 10;
        int maxBarW = Math.max(180, screenWidth - startX - rightReserveWidth(screenWidth));
        int totalWidth = Math.min(600, maxBarW);
        int capsuleWidth = Math.max(36, (totalWidth - (STEP_LABELS.length - 1) * gap) / STEP_LABELS.length);
        return new Layout(startX, topY, capsuleWidth, capsuleHeight, gap);
    }

    private record Layout(int startX, int topY, int capsuleWidth, int capsuleHeight, int gap) {}

    public void render(GuiGraphicsExtractor graphics, Font font, int screenWidth, int activeStep,
                       boolean skipAnimations, float progress) {
        Layout layout = computeLayout(screenWidth);
        int numSteps = STEP_LABELS.length;

        for (int i = 0; i < numSteps; i++) {
            int cx = layout.startX + i * (layout.capsuleWidth + layout.gap);

            if (i < numSteps - 1) {
                int lineX1 = cx + layout.capsuleWidth;
                int lineX2 = lineX1 + layout.gap;
                int lineY = layout.topY + layout.capsuleHeight / 2;
                int lineColor = (i < activeStep) ? 0xFF40E0B0 : 0xFF354048;
                graphics.horizontalLine(lineX1, lineX2, lineY, lineColor);
            }

            boolean isActive = (i == activeStep);
            boolean isCompleted = (i < activeStep);

            int bgCol;
            int borderCol;
            int textCol;

            if (isActive) {
                bgCol = 0xDD1B3338;
                borderCol = 0xFF40E0B0;
                textCol = 0xFFFFFFFF;
            } else if (isCompleted) {
                bgCol = 0xAA162228;
                borderCol = 0xFF2A7865;
                textCol = 0xFF8AE0C8;
            } else {
                bgCol = 0x8812161A;
                borderCol = 0xFF2A3238;
                textCol = 0xFF707C86;
            }

            graphics.fill(cx, layout.topY, cx + layout.capsuleWidth, layout.topY + layout.capsuleHeight, bgCol);
            graphics.outline(cx, layout.topY, layout.capsuleWidth, layout.capsuleHeight, borderCol);

            int innerWidth = Math.max(8, layout.capsuleWidth - 6);
            String label = pickFittedLabel(font, i, innerWidth);
            int textWidth = font.width(label);
            int textX = cx + Math.max(3, (layout.capsuleWidth - textWidth) / 2);
            int textY = layout.topY + (layout.capsuleHeight - font.lineHeight) / 2 + 1;

            graphics.enableScissor(cx + 2, layout.topY + 2, cx + layout.capsuleWidth - 2, layout.topY + layout.capsuleHeight - 2);
            try {
                graphics.text(font, Component.literal(label), textX, textY, textCol, false);
            } finally {
                graphics.disableScissor();
            }
        }
    }

    private static String pickFittedLabel(Font font, int index, int innerWidth) {
        if (font.width(STEP_LABELS[index]) <= innerWidth) {
            return STEP_LABELS[index];
        }
        if (font.width(COMPACT_STEP_LABELS[index]) <= innerWidth) {
            return COMPACT_STEP_LABELS[index];
        }
        if (font.width(TINY_STEP_LABELS[index]) <= innerWidth) {
            return TINY_STEP_LABELS[index];
        }
        return font.plainSubstrByWidth(TINY_STEP_LABELS[index], innerWidth);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int screenWidth, int activeStep) {
        Layout layout = computeLayout(screenWidth);
        if (mouseY >= layout.topY && mouseY <= layout.topY + layout.capsuleHeight) {
            for (int i = 0; i < STEP_LABELS.length; i++) {
                int cx = layout.startX + i * (layout.capsuleWidth + layout.gap);
                if (mouseX >= cx && mouseX <= cx + layout.capsuleWidth) {
                    if (onStepSelected != null) {
                        onStepSelected.accept(i);
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
