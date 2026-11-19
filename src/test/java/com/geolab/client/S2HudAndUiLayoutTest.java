package com.geolab.client;

import com.geolab.client.gui.PlanetaryHeaderBanner;
import com.geolab.client.gui.ScientificToast;
import com.geolab.client.gui.StepTimelineHeader;
import com.geolab.worldgen.v5.S2PlanetaryHudPayload;
import com.geolab.worldgen.v5.S2WorldNbt;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Verifies real S2 Planetary HUD synchronization payloads/state machine,
 * responsive StepTimelineHeader & ScientificToast behavior, and ScientificTerrainPresetScreen reflection contract.
 */
public final class S2HudAndUiLayoutTest {

    public static void main(String[] args) throws Exception {
        int checks = 0;

        // 1. S2PlanetaryHudPayload FriendlyByteBuf round-trip
        S2WorldNbt.Identity id = S2WorldNbt.prepare(
                73L,
                "s2-layered-field-dag-v16",
                S2WorldNbt.generationIdentity("s2-layered-field-dag-v16"),
                90_000,
                32.5,
                32_500,
                0x123456789ABCDEF0L,
                "C",
                "Im-A",
                "w",
                "ALPINE_HIGH_MOUNTAIN",
                "FAULT_BLOCK_ESCARPMENT",
                2076,
                4000
        );
        S2PlanetaryHudPayload original = S2PlanetaryHudPayload.fromIdentity(id);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        S2PlanetaryHudPayload.STREAM_CODEC.encode(buf, original);
        S2PlanetaryHudPayload decoded = S2PlanetaryHudPayload.STREAM_CODEC.decode(buf);
        check(Objects.equals(original, decoded), "S2PlanetaryHudPayload roundtrip mismatch");
        check(decoded.active() && decoded.equatorZ() == 32_500 && "FAULT_BLOCK_ESCARPMENT".equals(decoded.landformSkeleton()),
                "Decoded S2PlanetaryHudPayload fields mismatch");
        checks += 2;

        // 2. Inactive payload & PlanetaryHeaderBanner sync state machine
        PlanetaryHeaderBanner.applySyncedIdentity(decoded);
        check(PlanetaryHeaderBanner.currentIdentity().active(), "Banner must store synced active identity");
        check(PlanetaryHeaderBanner.currentIdentity().equatorZ() == 32_500, "Banner must retain synced equatorZ");
        check(PlanetaryHeaderBanner.togglePinned(), "First togglePinned must enable pin");
        check(!PlanetaryHeaderBanner.togglePinned(), "Second togglePinned must disable pin");
        PlanetaryHeaderBanner.applySyncedIdentity(S2PlanetaryHudPayload.inactive());
        check(!PlanetaryHeaderBanner.currentIdentity().active(), "Non-scientific world sync must deactivate banner");
        checks += 5;

        // 3. Responsive StepTimelineHeader hit-testing at narrow (360px), scaled (427px), and wide (800px)
        List<Integer> picked = new ArrayList<>();
        StepTimelineHeader header = new StepTimelineHeader(picked::add);
        check(header.mouseClicked(30, 15, 360, 0) && picked.getLast() == 0, "Narrow width step 0 click failed");
        check(header.mouseClicked(30, 15, 427, 0) && picked.getLast() == 0, "427px step 0 click failed");
        check(header.mouseClicked(30, 15, 800, 0) && picked.getLast() == 0, "800px step 0 click failed");
        check(!header.mouseClicked(340, 15, 360, 0), "Top-right skip button zone must not hit timeline header");
        checks += 4;

        // 4. ScientificToast timer & dismissal
        ScientificToast toast = new ScientificToast();
        check(!toast.isVisible(0.0), "Toast initially hidden");
        toast.show(net.minecraft.network.chat.Component.literal("Title"),
                net.minecraft.network.chat.Component.literal("Long C1 warning message"), 1.0);
        check(toast.isVisible(2.0), "Toast visible within 3.5s");
        check(!toast.isVisible(5.0), "Toast expires after 3.5s");
        toast.show(null, null, 6.0);
        toast.dismiss();
        check(!toast.isVisible(6.5), "Toast dismiss hides immediately");
        checks += 4;

        // 5. Preserve Tier1UIWizardTest reflection contract & client hook signatures without booting LWJGL
        Class<?> screenClass = Class.forName(
                "com.geolab.client.ScientificTerrainPresetScreen",
                false,
                S2HudAndUiLayoutTest.class.getClassLoader());
        Field activePageField = screenClass.getDeclaredField("activePage");
        Field transNanoField = screenClass.getDeclaredField("pageTransitionNano");
        Field hoveredField = screenClass.getDeclaredField("hoveredOption");
        Method navMethod = screenClass.getDeclaredMethod("navigateToPage", int.class);
        Method copyMethod = screenClass.getDeclaredMethod("getCopyForHoverOrDraft");
        check(activePageField.getType() == int.class
                        && transNanoField.getType() == long.class
                        && hoveredField.getType() == Object.class
                        && navMethod.getReturnType() == void.class
                        && copyMethod.getReturnType().getSimpleName().equals("DualLayerCopy"),
                "ScientificTerrainPresetScreen reflection signatures drifted");
        checks++;

        System.out.println("S2_HUD_AND_UI_LAYOUT_TEST_OK checks=" + checks);
    }

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }
}
