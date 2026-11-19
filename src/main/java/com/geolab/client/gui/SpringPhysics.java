package com.geolab.client.gui;

/**
 * Critically damped / underdamped spring physics simulator for UI hover ghost preview.
 * Parameters: zeta = 0.85, omega_n = 19.35 rad/s, settling time ~ 0.28s.
 */
public final class SpringPhysics {
    private static final float K = 374.4f; // omega_n^2
    private static final float C = 32.9f;  // 2 * zeta * omega_n

    private float position;
    private float velocity;

    public SpringPhysics() {
        this(0.0f);
    }

    public SpringPhysics(float initialPosition) {
        this.position = initialPosition;
        this.velocity = 0.0f;
    }

    public void snapTo(float target) {
        this.position = target;
        this.velocity = 0.0f;
    }

    public void update(float dt, float target) {
        if (dt <= 0.0f) return;
        // Sub-step integration to maintain numerical stability even with frame spikes
        float remaining = Math.min(0.1f, dt);
        float step = 0.005f;
        while (remaining > 0.0f) {
            float h = Math.min(remaining, step);
            float a = -C * velocity - K * (position - target);
            velocity += a * h;
            position += velocity * h;
            remaining -= h;
        }
    }

    public float getPosition() {
        return position;
    }

    public float getVelocity() {
        return velocity;
    }

    public boolean isSettled(float target, float tolerance) {
        return Math.abs(position - target) < tolerance && Math.abs(velocity) < tolerance;
    }
}
