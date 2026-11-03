package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Unit-along-flow-width hypothetical, uncalibrated diagnostic, not a glacier history or terrain
 * generator. All ice, flow and erosion parameters are explicit caller inputs. Geometry is neither
 * repaired nor interpreted as evidence of glacial origin. The supplied ice must cover the selected
 * axis station; this necessary position check does not establish an actual ice-flow direction.
 * Provenance checks establish consistency,
 * not authenticity of caller-constructed inherited results. */
public final class S2InheritedAxisGlacialScenario {
    public static final String VERSION = "s2-inherited-axis-glacial-scenario-v2";
    private S2InheritedAxisGlacialScenario() {}

    public record Config(double iceSurfaceMetres, boolean lockSideWalls, double beta, int verticalLayers,
                         double glenA, double forcingNewtonsPerCubicMetre, int maxSweeps,
                         long maxVisits, double tolerance, S2IceErosionLedger.Inputs erosion,
                         String flowEvidence) {}

    public record Selection(String sourceIdentity, String networkFingerprint, String axisFingerprint,
                            String sectionsFingerprint, String axisId, int stationIndex,
                            S2InheritedValleyAxis.Point3 centre, int tangentGridX, int tangentGridZ,
                            String profileFingerprint) {}

    public record Result(S2GlacialSectionScenario.Status status, Selection selection,
                         S2GlacialSectionScenario.Result scenario, String fingerprint) {
        public Result {
            if (status == null) throw new IllegalArgumentException("Status required");
            if (status == S2GlacialSectionScenario.Status.COMPLETE) {
                if (selection == null || scenario == null || scenario.status() != status || !text(fingerprint))
                    throw new IllegalArgumentException("Complete paired diagnostic required");
            } else if (scenario != null || fingerprint != null)
                throw new IllegalArgumentException("Failure cannot publish diagnostics");
        }
    }

    public static Result evaluate(S2InheritedAxisSections.Result inherited, String axisId,
                                  int stationIndex, Config config, BooleanSupplier cancelled) {
        Selection selected = null;
        try {
            require(cancelled != null);
            poll(cancelled);
            require(inherited != null && inherited.status() == S2InheritedAxisSections.Status.COMPLETE
                    && text(inherited.sourceIdentity()) && text(inherited.networkFingerprint())
                    && text(inherited.axisFingerprint()) && text(inherited.fingerprint())
                    && text(axisId) && axisId.equals(inherited.axisId()) && stationIndex >= 0
                    && inherited.tangentRadiusNodes() > 0 && !inherited.sections().isEmpty()
                    && inherited.sections().size() <= S2InheritedAxisSections.MAX_SECTIONS);
            S2InheritedAxisSections.Section match = null;
            var seen = new HashSet<Integer>();
            var sectionsDigest = digest();
            for (String value : new String[] {S2InheritedAxisSections.VERSION, inherited.sourceIdentity(),
                    inherited.networkFingerprint(), inherited.axisFingerprint(), axisId,
                    "radius=" + inherited.tangentRadiusNodes()}) hash(sectionsDigest, value);
            for (var section : inherited.sections()) {
                poll(cancelled);
                require(section != null && axisId.equals(section.axisId()) && section.stationIndex() >= 0
                        && seen.add(section.stationIndex()) && section.centre() != null
                        && section.profile() != null && section.profile().coordinates() != null
                        && text(section.profile().fingerprint()));
                hash(sectionsDigest, section.axisId());
                hash(sectionsDigest, Integer.toString(section.stationIndex()));
                hash(sectionsDigest, section.centre().toString());
                hash(sectionsDigest, section.profile().coordinates().toString());
                hash(sectionsDigest, section.profile().fingerprint());
                if (section.stationIndex() == stationIndex) match = section;
            }
            require(inherited.fingerprint().equals(HexFormat.of().formatHex(sectionsDigest.digest())));
            require(match != null && match.centre() != null && match.profile() != null);
            var sampled = match.profile();
            var request = sampled.coordinates();
            require(request != null && inherited.sourceIdentity().equals(sampled.sourceIdentity())
                    && text(sampled.fingerprint()) && request.centreX() == match.centre().x()
                    && request.centreZ() == match.centre().z() && request.flowX() == match.tangentGridX()
                    && request.flowZ() == match.tangentGridZ()
                    && sampled.lateralMetres().size() == request.sampleCount()
                    && sampled.bedMetres().size() == request.sampleCount());
            // Reproduce the existing profile hash without consulting any elevation source.
            var profileDigest = digest();
            profileDigest.update((S2IceSectionProfile.VERSION + "\n" + sampled.sourceIdentity() + "\n")
                    .getBytes(StandardCharsets.UTF_8));
            profileDigest.update(ByteBuffer.allocate(40).putDouble(request.centreX()).putDouble(request.centreZ())
                    .putInt(request.flowX()).putInt(request.flowZ()).putDouble(request.halfWidthMetres())
                    .putDouble(request.spacingMetres()).array());
            for (int i = 0; i < request.sampleCount(); i++) {
                poll(cancelled);
                require(sampled.lateralMetres().get(i) == (i - request.sampleCount() / 2) * request.spacingMetres());
                profileDigest.update(ByteBuffer.allocate(16).putDouble(sampled.lateralMetres().get(i))
                        .putDouble(sampled.bedMetres().get(i)).array());
            }
            require(sampled.fingerprint().equals(HexFormat.of().formatHex(profileDigest.digest())));
            require(sampled.bedMetres().get(request.sampleCount() / 2) == match.centre().y());
            selected = new Selection(inherited.sourceIdentity(), inherited.networkFingerprint(),
                    inherited.axisFingerprint(), inherited.fingerprint(), axisId, stationIndex, match.centre(),
                    match.tangentGridX(), match.tangentGridZ(), sampled.fingerprint());
            require(config != null && config.erosion() != null && text(config.flowEvidence()));
            // A wet interval elsewhere on this sampling line cannot represent the selected axis.
            require(config.iceSurfaceMetres() > match.centre().y());
            String evidence = "hypothetical/uncalibrated unit-along-flow-width; source="
                    + selected.sourceIdentity() + "; sections=" + selected.sectionsFingerprint()
                    + "; profile=" + selected.profileFingerprint();
            var profile = sampled.toMeshProfile(config.iceSurfaceMetres(), config.lockSideWalls(),
                    config.beta(), evidence, config.verticalLayers());
            var scenario = S2GlacialSectionScenario.evaluate(profile, config.glenA(),
                    config.forcingNewtonsPerCubicMetre(), config.maxSweeps(), config.maxVisits(),
                    config.tolerance(), config.erosion(), config.flowEvidence(), cancelled);
            poll(cancelled);
            if (scenario.status() != S2GlacialSectionScenario.Status.COMPLETE)
                return failure(scenario.status(), selected);
            var fingerprint = digest();
            for (String value : new String[] {VERSION, selected.toString(), config.toString(),
                    scenario.meshFingerprint(), scenario.ledger().fingerprint()}) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                fingerprint.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
                fingerprint.update(bytes);
            }
            String hash = HexFormat.of().formatHex(fingerprint.digest());
            poll(cancelled);
            return new Result(S2GlacialSectionScenario.Status.COMPLETE, selected, scenario, hash);
        } catch (CancellationException stop) {
            return failure(S2GlacialSectionScenario.Status.CANCELLED, selected);
        } catch (IllegalArgumentException | NullPointerException invalid) {
            return failure(S2GlacialSectionScenario.Status.REJECTED, selected);
        }
    }
    private static Result failure(S2GlacialSectionScenario.Status status, Selection selection) {
        return new Result(status, selection, null, null);
    }
    private static boolean text(String value) { return value != null && !value.isBlank(); }
    private static void require(boolean value) { if (!value) throw new IllegalArgumentException("Invalid explicit inherited selection"); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) throw new CancellationException();
    }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void hash(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
