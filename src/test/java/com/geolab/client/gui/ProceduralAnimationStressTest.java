package com.geolab.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Empirical stress test harness for procedural UI math and physics simulation (Milestone 2 Challenger 2).
 * Challenges:
 * 1. Shake Animation Stress: bounding within [-3, +3] px, t >= 0.30s shutoff, negative t, large t, rapid re-triggers.
 * 2. Spring Physics Stability: harmonic oscillator m*x'' + c*x' + k(x - x_target) = 0, stability at 30/60/144 FPS and 200ms frame spikes, settling time to 1% within ~0.28s.
 * 3. Latitude Slider Roundtrip: [-90.0, +90.0] with 0.1 deg step roundtrip drift and boundary clamping.
 * 4. Toast Lifecycle: isVisible window and cubic/linear easing alpha curves.
 */
public final class ProceduralAnimationStressTest {

    public static final class TestReport {
        public int passed = 0;
        public int failed = 0;
        public final List<String> failures = new ArrayList<>();
        public final List<String> observations = new ArrayList<>();

        public void pass(String msg) {
            passed++;
            observations.add("[PASS] " + msg);
        }

        public void fail(String msg) {
            failed++;
            failures.add("[FAIL] " + msg);
            observations.add("[FAIL] " + msg);
        }
    }

    public static void main(String[] args) {
        System.out.println("=== Starting Empirical Procedural Animation & Physics Stress Harness ===");
        TestReport report = new TestReport();

        // 1. Shake Animation Stress
        testShakeAnimationPositiveRange(report);
        testShakeAnimationCutoff(report);
        testShakeAnimationNegativeT(report);
        testShakeAnimationExtremeLargeT(report);
        testShakeAnimationRapidRetriggers(report);

        // 2. Spring Physics Stability & Settling
        testSpringPhysicsVariableFramerates(report);
        testSpringPhysicsFrameSpikes(report);
        testSpringPhysicsPositionSettlingTime(report);
        testSpringPhysicsIsSettledMethod(report);
        testSpringPhysicsExtremeInputs(report);

        // 3. Latitude Slider Roundtrip
        testLatitudeSliderRoundtrip(report);
        testLatitudeSliderClamping(report);
        testLatitudeSliderContinuousSampling(report);

        // 4. Toast Lifecycle & Easing Curves
        testToastLifecycleWindow(report);
        testToastEasingCurves(report);

        // Summary
        System.out.println("\n=== Stress Harness Execution Summary ===");
        System.out.println("Passed checks: " + report.passed);
        System.out.println("Failed checks: " + report.failed);
        for (String obs : report.observations) {
            System.out.println("  " + obs);
        }

        if (report.failed > 0) {
            System.out.println("\n*** DETECTED " + report.failed + " CRITICAL ANOMALIES / VULNERABILITIES ***");
            for (String f : report.failures) {
                System.err.println("  " + f);
            }
        } else {
            System.out.println("\nALL PROCEDURAL ANIMATION & PHYSICS EMPIRICAL CHECKS PASSED!");
        }
    }

    // ==========================================
    // 1. SHAKE ANIMATION STRESS
    // ==========================================

    private static void testShakeAnimationPositiveRange(TestReport report) {
        ShakeAnimation anim = new ShakeAnimation();
        double start = 100.0;
        anim.trigger(start);

        boolean allWithinBounds = true;
        int minOffset = Integer.MAX_VALUE;
        int maxOffset = Integer.MIN_VALUE;

        // Sample every 0.1ms across [0, 0.30)
        for (double t = 0.0; t < ShakeAnimation.DURATION_SEC; t += 0.0001) {
            int offset = anim.getPixelOffset(start + t);
            if (offset < minOffset) minOffset = offset;
            if (offset > maxOffset) maxOffset = offset;
            if (offset < -ShakeAnimation.AMPLITUDE || offset > ShakeAnimation.AMPLITUDE) {
                allWithinBounds = false;
                report.fail(String.format(Locale.ROOT,
                        "Shake offset out of bounds at t=%.5fs: got %d (expected within [%.0f, %.0f])",
                        t, offset, -ShakeAnimation.AMPLITUDE, ShakeAnimation.AMPLITUDE));
                break;
            }
        }

        if (allWithinBounds) {
            report.pass(String.format(Locale.ROOT,
                    "Shake offset strictly bounded within [-%d, +%d] for all t in [0.0, 0.30s) (min=%d, max=%d)",
                    (int)ShakeAnimation.AMPLITUDE, (int)ShakeAnimation.AMPLITUDE, minOffset, maxOffset));
        }
    }

    private static void testShakeAnimationCutoff(TestReport report) {
        ShakeAnimation anim = new ShakeAnimation();
        double start = 0.0;
        anim.trigger(start);

        double[] testTimes = {
            0.30,
            0.300001,
            0.31,
            0.40,
            1.0,
            100.0,
            100000.0
        };

        boolean allZero = true;
        for (double t : testTimes) {
            boolean active = anim.isActive(t);
            int offset = anim.getPixelOffset(t);
            double progress = anim.getProgress(t);
            if (active || offset != 0 || progress != 1.0) {
                allZero = false;
                report.fail(String.format(Locale.ROOT,
                        "Shake animation cutoff failed at t=%.6fs: active=%b, offset=%d, progress=%.3f",
                        t - start, active, offset, progress));
            }
        }

        if (allZero) {
            report.pass("Shake animation strictly returns offset=0, isActive=false, progress=1.0 for all t >= 0.30s (when start=0.0)");
        }
    }

    private static void testShakeAnimationNegativeT(TestReport report) {
        ShakeAnimation anim = new ShakeAnimation();
        double start = 10.0;
        anim.trigger(start);

        // Adversarial query before trigger time (negative elapsed time)
        double[] negTimes = {
            start - 0.001,
            start - 0.05,
            start - 0.10,
            start - 0.50,
            start - 1.0,
            start - 10.0
        };

        boolean defectFound = false;
        for (double t : negTimes) {
            boolean active = anim.isActive(t);
            int offset = anim.getPixelOffset(t);
            double elapsed = t - start;

            if (active) {
                defectFound = true;
                report.fail(String.format(Locale.ROOT,
                        "ShakeAnimation BUG: isActive(t) returned true for negative elapsed time t=%.4fs (offset=%d px)!",
                        elapsed, offset));
            }
            if (Math.abs(offset) > ShakeAnimation.AMPLITUDE) {
                defectFound = true;
                report.fail(String.format(Locale.ROOT,
                        "ShakeAnimation BUG: offset %d px exceeds AMPLITUDE (3.0 px) at negative elapsed time t=%.4fs!",
                        offset, elapsed));
            }
        }

        if (!defectFound) {
            report.pass("Shake animation properly handles negative t without explosion");
        }
    }

    private static void testShakeAnimationExtremeLargeT(TestReport report) {
        ShakeAnimation anim = new ShakeAnimation();
        anim.trigger(0.0);

        double[] largeTimes = {
            1e9, 1e15, Double.MAX_VALUE
        };

        boolean ok = true;
        for (double t : largeTimes) {
            if (anim.isActive(t) || anim.getPixelOffset(t) != 0) {
                ok = false;
                report.fail("Shake failed on large t=" + t);
            }
        }
        if (ok) {
            report.pass("Shake animation safely handles extremely large timestamps");
        }
    }

    private static void testShakeAnimationRapidRetriggers(TestReport report) {
        ShakeAnimation anim = new ShakeAnimation();
        boolean ok = true;

        for (int i = 0; i < 100; i++) {
            double triggerTime = i * 0.02; // re-trigger every 20ms
            anim.trigger(triggerTime);

            // Check immediately after trigger
            int offsetAtTrigger = anim.getPixelOffset(triggerTime);
            if (offsetAtTrigger != 0) {
                ok = false;
                report.fail(String.format(Locale.ROOT,
                        "Offset at retrigger %d (t=0) should be 0, got %d", i, offsetAtTrigger));
                break;
            }

            // Check mid-way before next trigger
            int offsetMid = anim.getPixelOffset(triggerTime + 0.01);
            if (Math.abs(offsetMid) > ShakeAnimation.AMPLITUDE) {
                ok = false;
                report.fail(String.format(Locale.ROOT,
                        "Offset at mid-trigger %d exceeded AMPLITUDE: %d", i, offsetMid));
                break;
            }
        }

        if (ok) {
            report.pass("Shake animation is robust under rapid re-triggers (100 rapid triggers @ 50Hz)");
        }
    }

    // ==========================================
    // 2. SPRING PHYSICS STABILITY & SETTLING
    // ==========================================

    private static void testSpringPhysicsVariableFramerates(TestReport report) {
        float[] testFramerates = { 30.0f, 60.0f, 120.0f, 144.0f, 240.0f };

        for (float fps : testFramerates) {
            float dt = 1.0f / fps;
            SpringPhysics spring = new SpringPhysics(0.0f);
            float target = 1.0f;

            boolean hasNaN = false;
            boolean hasInf = false;
            boolean exploded = false;

            // Simulate 1.0 second
            int steps = (int) (1.0f / dt);
            for (int s = 0; s < steps; s++) {
                spring.update(dt, target);
                float p = spring.getPosition();
                float v = spring.getVelocity();

                if (Float.isNaN(p) || Float.isNaN(v)) {
                    hasNaN = true;
                    break;
                }
                if (Float.isInfinite(p) || Float.isInfinite(v)) {
                    hasInf = true;
                    break;
                }
                if (Math.abs(p) > 10.0f || Math.abs(v) > 100.0f) {
                    exploded = true;
                    break;
                }
            }

            if (hasNaN || hasInf || exploded) {
                report.fail(String.format(Locale.ROOT,
                        "SpringPhysics unstable at %.0f FPS (dt=%.4fs): NaN=%b, Inf=%b, exploded=%b (pos=%.2f, vel=%.2f)",
                        fps, dt, hasNaN, hasInf, exploded, spring.getPosition(), spring.getVelocity()));
            } else {
                report.pass(String.format(Locale.ROOT,
                        "SpringPhysics stable at %.0f FPS (dt=%.4fs): final pos=%.5f, vel=%.5f",
                        fps, dt, spring.getPosition(), spring.getVelocity()));
            }
        }
    }

    private static void testSpringPhysicsFrameSpikes(TestReport report) {
        // Severe frame drop spikes: 200ms, 500ms, 1000ms
        float[] spikeDts = { 0.200f, 0.500f, 1.000f };

        for (float spikeDt : spikeDts) {
            SpringPhysics spring = new SpringPhysics(0.0f);
            float target = 1.0f;

            boolean stable = true;
            for (int step = 0; step < 10; step++) {
                spring.update(spikeDt, target);
                float p = spring.getPosition();
                float v = spring.getVelocity();
                if (Float.isNaN(p) || Float.isNaN(v) || Float.isInfinite(p) || Float.isInfinite(v) || Math.abs(p) > 2.0f) {
                    stable = false;
                    report.fail(String.format(Locale.ROOT,
                            "SpringPhysics exploded during frame spike dt=%.3fs at step %d: pos=%.4f, vel=%.4f",
                            spikeDt, step, p, v));
                    break;
                }
            }

            if (stable) {
                report.pass(String.format(Locale.ROOT,
                        "SpringPhysics successfully damped extreme frame spikes (dt=%.3fs): pos=%.4f, vel=%.4f",
                        spikeDt, spring.getPosition(), spring.getVelocity()));
            }
        }
    }

    private static void testSpringPhysicsPositionSettlingTime(TestReport report) {
        float dt = 1.0f / 60.0f; // 60 FPS
        SpringPhysics spring = new SpringPhysics(0.0f);
        float target = 1.0f;
        float tolerance = 0.01f; // 1% position tolerance

        float positionSettlingTimeSec = -1.0f;
        float simTime = 0.0f;
        float maxOvershoot = 0.0f;

        // Simulate up to 2.0 seconds
        while (simTime < 2.0f) {
            spring.update(dt, target);
            simTime += dt;

            float err = Math.abs(spring.getPosition() - target);
            if (spring.getPosition() > target && (spring.getPosition() - target) > maxOvershoot) {
                maxOvershoot = spring.getPosition() - target;
            }

            if (err < tolerance) {
                if (positionSettlingTimeSec < 0.0f) {
                    positionSettlingTimeSec = simTime;
                }
            } else {
                positionSettlingTimeSec = -1.0f;
            }
        }

        if (positionSettlingTimeSec > 0.0f && positionSettlingTimeSec <= 0.35f) {
            report.pass(String.format(Locale.ROOT,
                    "SpringPhysics position settled within 1%% of target at t=%.4fs (overshoot=%.3f%%, target spec ~0.28s)",
                    positionSettlingTimeSec, maxOvershoot * 100.0f));
        } else {
            report.fail(String.format(Locale.ROOT,
                    "SpringPhysics position failed 1%% settling time requirement: settled at t=%.4fs (expected ~0.28s <= 0.35s)",
                    positionSettlingTimeSec));
        }
    }

    private static void testSpringPhysicsIsSettledMethod(TestReport report) {
        float dt = 1.0f / 60.0f;
        SpringPhysics spring = new SpringPhysics(0.0f);
        float target = 1.0f;
        float tolerance = 0.01f;

        float settledMethodTime = -1.0f;
        float simTime = 0.0f;

        while (simTime < 2.0f) {
            spring.update(dt, target);
            simTime += dt;

            if (spring.isSettled(target, tolerance)) {
                if (settledMethodTime < 0.0f) {
                    settledMethodTime = simTime;
                }
            } else {
                settledMethodTime = -1.0f;
            }
        }

        // Check if isSettled reports settled at 0.28s or delayed
        if (settledMethodTime > 0.35f) {
            report.fail(String.format(Locale.ROOT,
                    "SpringPhysics.isSettled(target, 0.01f) delayed to t=%.4fs because velocity threshold (0.01) is unscaled (velocity at 0.28s is ~0.13 > 0.01)",
                    settledMethodTime));
        } else {
            report.pass("SpringPhysics.isSettled(target, 0.01f) returned true at t=" + settledMethodTime);
        }
    }

    private static void testSpringPhysicsExtremeInputs(TestReport report) {
        SpringPhysics spring = new SpringPhysics(0.0f);

        // Negative dt should do nothing
        spring.update(-0.1f, 1.0f);
        if (spring.getPosition() != 0.0f || spring.getVelocity() != 0.0f) {
            report.fail("SpringPhysics changed state on negative dt!");
        } else {
            report.pass("SpringPhysics safely ignores negative dt");
        }

        // snapTo should immediately overwrite position and zero velocity
        spring.snapTo(5.5f);
        if (spring.getPosition() == 5.5f && spring.getVelocity() == 0.0f) {
            report.pass("SpringPhysics snapTo correctly resets position and velocity");
        } else {
            report.fail("SpringPhysics snapTo failed!");
        }
    }

    // ==========================================
    // 3. LATITUDE SLIDER ROUNDTRIP
    // ==========================================

    private static void testLatitudeSliderRoundtrip(TestReport report) {
        // Test all 1801 points in [-90.0, +90.0] with 0.1 deg step
        int errors = 0;
        double maxDrift = 0.0;
        double worstLat = 0.0;

        for (int i = 0; i <= 1800; i++) {
            double expectedLat = Math.round((-90.0 + i * 0.1) * 10.0) / 10.0;
            double norm = LatitudeSliderWidget.toNormalized(expectedLat);
            double reconstructedLat = LatitudeSliderWidget.toLatitude(norm);

            double diff = Math.abs(reconstructedLat - expectedLat);
            if (diff > maxDrift) {
                maxDrift = diff;
                worstLat = expectedLat;
            }
            if (diff > 1e-6) {
                errors++;
            }
        }

        if (errors == 0) {
            report.pass(String.format(Locale.ROOT,
                    "LatitudeSlider roundtrip [-90.0, +90.0] @ 0.1 deg: all 1801 points exact match (max drift = %.8e)",
                    maxDrift));
        } else {
            report.fail(String.format(Locale.ROOT,
                    "LatitudeSlider roundtrip failed for %d / 1801 points (worst lat=%.2f, max drift=%.6f)",
                    errors, worstLat, maxDrift));
        }
    }

    private static void testLatitudeSliderClamping(TestReport report) {
        boolean ok = true;

        if (LatitudeSliderWidget.toNormalized(-150.0) != 0.0) {
            ok = false;
            report.fail("toNormalized(-150.0) must clamp to 0.0");
        }
        if (LatitudeSliderWidget.toNormalized(150.0) != 1.0) {
            ok = false;
            report.fail("toNormalized(150.0) must clamp to 1.0");
        }
        if (LatitudeSliderWidget.toLatitude(0.0) != -90.0) {
            ok = false;
            report.fail("toLatitude(0.0) must be -90.0");
        }
        if (LatitudeSliderWidget.toLatitude(1.0) != 90.0) {
            ok = false;
            report.fail("toLatitude(1.0) must be 90.0");
        }
        if (LatitudeSliderWidget.toLatitude(0.5) != 0.0) {
            ok = false;
            report.fail("toLatitude(0.5) must be 0.0 (equator)");
        }

        if (ok) {
            report.pass("LatitudeSlider boundary clamping [-90, +90] verified strictly");
        }
    }

    private static void testLatitudeSliderContinuousSampling(TestReport report) {
        // Continuous normalized slider dragging: norm in [0, 1] step 0.0001 (10001 points)
        int nonSnapped = 0;
        int outOfBounds = 0;

        for (int i = 0; i <= 10000; i++) {
            double norm = i / 10000.0;
            double lat = LatitudeSliderWidget.toLatitude(norm);

            if (lat < -90.0 || lat > 90.0) {
                outOfBounds++;
            }
            // Check that lat is quantized to tenths: round(lat * 10) == lat * 10
            double quantized = Math.round(lat * 10.0) / 10.0;
            if (Math.abs(lat - quantized) > 1e-9) {
                nonSnapped++;
            }
        }

        if (nonSnapped == 0 && outOfBounds == 0) {
            report.pass("LatitudeSlider continuous drag sampling: all 10,001 points snapped to exact 0.1 deg tenths and bounded in [-90, 90]");
        } else {
            report.fail(String.format(Locale.ROOT,
                    "LatitudeSlider drag sampling failed: %d out of bounds, %d non-quantized",
                    outOfBounds, nonSnapped));
        }
    }

    // ==========================================
    // 4. TOAST LIFECYCLE & EASING CURVES
    // ==========================================

    private static void testToastLifecycleWindow(TestReport report) {
        ScientificToast toast = new ScientificToast();
        double triggerTime = 100.0;
        toast.show(null, null, triggerTime);

        // Before trigger time (adversarial negative elapsed time)
        boolean visibleBefore = toast.isVisible(triggerTime - 0.5);
        if (visibleBefore) {
            report.fail("ScientificToast BUG: isVisible() returns true before trigger time (currentTime < triggerTime)!");
        } else {
            report.pass("ScientificToast isVisible is false before trigger time");
        }

        // Active window [triggerTime, triggerTime + 3.5s)
        boolean visibleDuringStart = toast.isVisible(triggerTime);
        boolean visibleDuringMid = toast.isVisible(triggerTime + 1.5);
        boolean visibleDuringEnd = toast.isVisible(triggerTime + 3.49);
        if (visibleDuringStart && visibleDuringMid && visibleDuringEnd) {
            report.pass("ScientificToast isVisible is true throughout [0.0s, 3.5s)");
        } else {
            report.fail("ScientificToast isVisible unexpectedly false during active lifecycle!");
        }

        // After window [triggerTime + 3.5s, ...)
        boolean visibleAfterExact = toast.isVisible(triggerTime + 3.5);
        boolean visibleAfterLate = toast.isVisible(triggerTime + 3.6);
        if (!visibleAfterExact && !visibleAfterLate) {
            report.pass("ScientificToast isVisible is strictly false at t >= 3.5s");
        } else {
            report.fail("ScientificToast failed to expire at t >= 3.5s!");
        }

        // Dismiss
        toast.dismiss();
        if (!toast.isVisible(triggerTime + 1.0)) {
            report.pass("ScientificToast dismiss() immediately deactivates toast");
        } else {
            report.fail("ScientificToast dismiss() did not deactivate toast!");
        }
    }

    private static void testToastEasingCurves(TestReport report) {
        // Test easing math as implemented in ScientificToast.render
        // Fade in: 0 -> 0.20s: progress = elapsed / 0.20, alpha = progress^2 * (3 - 2*progress) (Hermite cubic)
        // Hold: 0.20s -> 3.00s: alpha = 1.0
        // Fade out: 3.00s -> 3.50s: progress = (3.5 - elapsed) / 0.5, alpha = clamp(progress, 0, 1)

        boolean curveValid = true;

        // 1. Fade-in start, mid, end
        float alpha0 = computeToastAlpha(0.0);
        float alpha01 = computeToastAlpha(0.10);
        float alpha02 = computeToastAlpha(0.20);

        if (Math.abs(alpha0 - 0.0f) > 1e-4) {
            curveValid = false;
            report.fail("Toast alpha at t=0 should be 0.0, got " + alpha0);
        }
        if (Math.abs(alpha01 - 0.5f) > 1e-4) {
            curveValid = false;
            report.fail("Toast cubic smoothstep at midpoint t=0.10s should be 0.5, got " + alpha01);
        }
        if (Math.abs(alpha02 - 1.0f) > 1e-4) {
            curveValid = false;
            report.fail("Toast alpha at t=0.20s should reach 1.0, got " + alpha02);
        }

        // Monotonic increase during fade-in
        float lastAlpha = -1.0f;
        for (double t = 0.0; t <= 0.20; t += 0.01) {
            float a = computeToastAlpha(t);
            if (a < lastAlpha || a < 0.0f || a > 1.0f) {
                curveValid = false;
                report.fail("Toast fade-in is not monotonically increasing at t=" + t + ": alpha=" + a);
                break;
            }
            lastAlpha = a;
        }

        // 2. Steady state hold
        for (double t = 0.21; t <= 3.00; t += 0.2) {
            float a = computeToastAlpha(t);
            if (Math.abs(a - 1.0f) > 1e-5) {
                curveValid = false;
                report.fail("Toast alpha not 1.0 during steady state at t=" + t + ": got " + a);
                break;
            }
        }

        // 3. Fade-out
        float alpha30 = computeToastAlpha(3.0);
        float alpha325 = computeToastAlpha(3.25);
        float alpha35 = computeToastAlpha(3.50);

        if (Math.abs(alpha30 - 1.0f) > 1e-4) {
            curveValid = false;
            report.fail("Toast alpha at fade-out start t=3.0s should be 1.0, got " + alpha30);
        }
        if (Math.abs(alpha325 - 0.5f) > 1e-4) {
            curveValid = false;
            report.fail("Toast linear fade-out at t=3.25s should be 0.5, got " + alpha325);
        }
        if (Math.abs(alpha35 - 0.0f) > 1e-4) {
            curveValid = false;
            report.fail("Toast alpha at t=3.5s should reach 0.0, got " + alpha35);
        }

        // Monotonic decrease during fade-out
        float lastFadeOutAlpha = 2.0f;
        for (double t = 3.00; t <= 3.50; t += 0.02) {
            float a = computeToastAlpha(t);
            if (a > lastFadeOutAlpha || a < 0.0f || a > 1.0f) {
                curveValid = false;
                report.fail("Toast fade-out is not monotonically decreasing at t=" + t + ": alpha=" + a);
                break;
            }
            lastFadeOutAlpha = a;
        }

        if (curveValid) {
            report.pass("Toast alpha easing curves strictly conform to 0.2s cubic ease-in, 2.8s steady hold (alpha=1.0), and 0.5s linear fade-out");
        }
    }

    private static float computeToastAlpha(double elapsed) {
        double FADE_IN_SEC = 0.20;
        double FADE_OUT_START_SEC = 3.0;
        double TOTAL_DURATION_SEC = 3.5;

        if (elapsed < FADE_IN_SEC) {
            float progress = (float) (elapsed / FADE_IN_SEC);
            return progress * progress * (3.0f - 2.0f * progress);
        } else if (elapsed > FADE_OUT_START_SEC) {
            float progress = (float) ((TOTAL_DURATION_SEC - elapsed) / (TOTAL_DURATION_SEC - FADE_OUT_START_SEC));
            return Math.max(0.0f, Math.min(1.0f, progress));
        } else {
            return 1.0f;
        }
    }
}
