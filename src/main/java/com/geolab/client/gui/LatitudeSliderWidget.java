package com.geolab.client.gui;

import java.util.Locale;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/**
 * Responsive slider widget for planetary latitude selection [-90.0°, +90.0°].
 * 1 block = 1 metre, 1,000 blocks = 1° latitude.
 */
public final class LatitudeSliderWidget extends AbstractSliderButton {
    private final DoubleConsumer onLatitudeChanged;

    public LatitudeSliderWidget(int x, int y, int width, int height, double initialLatDeg, DoubleConsumer onLatitudeChanged) {
        super(x, y, width, height, Component.empty(), toNormalized(initialLatDeg));
        this.onLatitudeChanged = onLatitudeChanged;
        updateMessage();
    }

    public static double toNormalized(double latDeg) {
        return Math.max(0.0, Math.min(1.0, (latDeg + 90.0) / 180.0));
    }

    public static double toLatitude(double normalized) {
        return Math.round((-90.0 + normalized * 180.0) * 10.0) / 10.0;
    }

    public double getLatitude() {
        return toLatitude(this.value);
    }

    public void setLatitude(double latDeg) {
        this.value = toNormalized(latDeg);
        updateMessage();
    }

    @Override
    protected void updateMessage() {
        double lat = getLatitude();
        String latStr;
        if (Math.abs(lat) < 0.05) {
            latStr = "0.0° (赤道 / Equator)";
        } else if (lat > 0) {
            latStr = String.format(Locale.ROOT, "+%.1f° N (北半球)", lat);
        } else {
            latStr = String.format(Locale.ROOT, "%.1f° S (南半球)", Math.abs(lat));
        }
        long equatorZ = Math.round(1000.0 * lat);
        setMessage(Component.literal("出生点纬度: " + latStr + " [Z_eq = " + equatorZ + "]"));
    }

    @Override
    protected void applyValue() {
        if (onLatitudeChanged != null) {
            onLatitudeChanged.accept(getLatitude());
        }
    }
}
