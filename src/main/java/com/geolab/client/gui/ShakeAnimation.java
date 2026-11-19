package com.geolab.client.gui;

/**
 * Procedural damped sine shake animation for UI elements on invalid action or C1 conflict.
 * Formula: dx(t) = A * exp(-gamma * t) * sin(2 * pi * f * t)
 * Parameters: A = +/-3.0 px, gamma = 8.0 s^-1, f = 16.0 Hz, duration = 0.25 - 0.30s.
 */
public final class ShakeAnimation {
    public static final double AMPLITUDE = 3.0;
    public static final double FREQUENCY = 16.0;
    public static final double DAMPING = 8.0;
    public static final double DURATION_SEC = 0.30;

    private double startTimeSec = -1.0;

    public void trigger(double currentTimeSec) {
        this.startTimeSec = currentTimeSec;
    }

    public boolean isActive(double currentTimeSec) {
        return startTimeSec >= 0.0 && (currentTimeSec - startTimeSec) < DURATION_SEC;
    }

    public int getPixelOffset(double currentTimeSec) {
        if (!isActive(currentTimeSec)) return 0;
        double t = currentTimeSec - startTimeSec;
        double decay = Math.exp(-DAMPING * t);
        double oscillation = Math.sin(2.0 * Math.PI * FREQUENCY * t);
        return (int) Math.round(AMPLITUDE * decay * oscillation);
    }

    public double getProgress(double currentTimeSec) {
        if (!isActive(currentTimeSec)) return 1.0;
        return Math.min(1.0, (currentTimeSec - startTimeSec) / DURATION_SEC);
    }
}
