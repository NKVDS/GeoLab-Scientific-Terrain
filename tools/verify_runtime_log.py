"""Read-only isolated-run gate; success is NOT full-objective or release approval."""
import argparse
import re
from pathlib import Path

BASE_MARKERS = (
    "GEOLAB_V3_AUDIT_OK profiles=6 ticks=240",
    "GEOLAB_CLIMATE_AUDIT_OK managed_biomes=6 vanilla_controls=1",
    "GEOLAB_V3_SNOW_LIVE_OK ticks=240",
    "GEOLAB_V3_MATERIAL_LIVE_OK ticks=240",
    "GEOLAB_V3_SUBSURFACE_LIVE_OK ticks=240",
    "GEOLAB_V3_CODE_SOURCE file:",
    "GEOLAB_CLIMATE_CODE_SOURCE file:",
    "BUILD SUCCESSFUL",
)

FATAL_SERVER_ERROR = re.compile(
    r"java\.lang\.(?:StackOverflowError|OutOfMemoryError)|Exception stopping the server|Encountered an unexpected exception")


def validate(text: str, families=(), basin_classification=False, basin_opening=False, till_contract=False, moraine_geometry=False, basin_footprint=False):
    failures = []
    if FATAL_SERVER_ERROR.search(text):
        failures.append("Fatal server or shutdown error, regardless of success/save markers")
    if basin_footprint:
        footprints = re.findall(
            r"GEOLAB_V3_BASIN_FOOTPRINT_OK id=(\S+) available=(\d+) sampled=(\d+) full_census=(true|false) selection=solved_water_cells(?:\s|$)", text)
        if len(footprints) < 2 or len({f[0] for f in footprints}) != len(footprints):
            failures.append("Need distinct positive/counterexample basin footprint audits")
        census = False
        for identity, available, sampled, full in footprints:
            available, sampled = int(available), int(sampled)
            if not (8 <= sampled == min(available, 32) and available <= 129 * 129
                    and (full == "true") == (sampled == available)):
                failures.append("Invalid solved-water census/rank sample: " + identity)
            census |= available < 32 and full == "true"
        if not census:
            failures.append("Missing small-water full-census regression")
    if moraine_geometry:
        measured = re.search(
            r"GEOLAB_V3_MORAINE_GEOMETRY_OK bodies=(\d+) lateral=(\d+) margin=(\d+) breached=(\d+) "
            r"unbreached_margin=(\d+) sequence_members=(\d+) columns=(\d+) till_voxels=(\d+) "
            r"ancestry=model geometry=blocks client_tested=false(?:\s|$)", text)
        if not measured:
            failures.append("Missing actual-block moraine geometry and model-ancestry evidence")
        else:
            bodies, lateral, margin, breached, unbreached, sequence, columns, voxels = map(int, measured.groups())
            if not (min(lateral, margin, breached, unbreached, columns, voxels) > 0
                    and 2 <= sequence <= margin and lateral + margin <= bodies
                    and breached + unbreached == margin):
                failures.append("Incomplete or inconsistent moraine geometry counters")
    if re.search(r"GEOLAB_[A-Z0-9_]*AUDIT_FAILED", text):
        failures.append("An in-game audit failed, regardless of Gradle exit status")
    if "BUILD FAILED" in text or "FAILURE: Build failed" in text:
        failures.append("Gradle failed")
    for marker in BASE_MARKERS:
        if marker not in text:
            failures.append("Missing completion evidence: " + marker)
    if till_contract and not re.search(
            r"GEOLAB_V3_TILL_CONTRACT_OK checks=48 exact_recipe=true unsupported_gravel=stable_clast(?:\s|$)", text):
        failures.append("Missing exact source-recipe till oracle and unsupported-gravel regression")
    # There must be a complete save AFTER each final audit, not just a spawn save.
    for audit in ("GEOLAB_V3_AUDIT_OK", "GEOLAB_CLIMATE_AUDIT_OK"):
        position = text.find(audit)
        if position >= 0 and "All dimensions are saved" not in text[position:]:
            failures.append("No completed save after " + audit)
    for family in families:
        if family not in {"PEAK", "RIDGE", "COLLAPSE", "TALUS", "TROUGH", "RELICT", "OVERDEEPENING"}:
            failures.append("Unknown required family: " + family)
            continue
        for suffix in ("STATIC_OK", "COMMAND_OK"):
            marker = "GEOLAB_V3_" + family + "_" + suffix
            if marker not in text:
                failures.append("Missing family evidence: " + marker)
        expected = {
            "PEAK": ("asymmetric_horn", "toothed_summit"),
            "RIDGE": ("narrow_arete", "saddle_chain", "breached_crest", "branching_crest"),
            "COLLAPSE": ("collapsed_shoulder", "blockfall"),
            "TALUS": ("debris_cone", "scree_apron"),
            "TROUGH": ("broad_trough",),
            "RELICT": ("relict_tongue",),
            "OVERDEEPENING": ("overdeepened_basin",),
        }[family]
        for target in expected:
            if "GEOLAB_V3_" + family + "_TP_OK target=" + target not in text:
                failures.append("Missing verified teleport: " + target)
        if family == "PEAK" and "GEOLAB_V3_PEAK_COUNTEREXAMPLE_OK" not in text:
            failures.append("Peak positive samples do not replace counterexample verification")
        if family == "TROUGH" and "GEOLAB_V3_TROUGH_COUNTEREXAMPLE_OK" not in text:
            failures.append("Trough classification requires a verified negative example")
        if family == "RELICT" and "GEOLAB_V3_RELICT_COUNTEREXAMPLE_OK" not in text:
            failures.append("Relict classification requires a physically verified ordinary-talus counterexample")
        if family == "OVERDEEPENING":
            for kind in ("BROAD", "FLOW_ELONGATED", "ASYMMETRIC"):
                if "GEOLAB_V3_OVERDEEPENING_SAMPLE kind=" + kind + " " not in text:
                    failures.append("Missing actual overdeepening shape: " + kind)
            if "GEOLAB_V3_OVERDEEPENING_COUNTEREXAMPLE_OK" not in text:
                failures.append("Missing actual ordinary-lake counterexample")
            if "GEOLAB_V3_OVERDEEPENING_BURIED_OK" not in text:
                failures.append("Missing actual filled-substrate audit; exposure is not origin")
    if basin_classification:
        for marker in ("GEOLAB_V3_BASIN_CLASSIFICATION_OK bedrock_tarns=1 wet_counterexamples=1",
                       "GEOLAB_V3_BASIN_COMMAND_OK", "GEOLAB_V3_BASIN_TP_OK target=bedrock_tarn"):
            if marker not in text:
                failures.append("Missing partial basin-classification evidence: " + marker)
        if not re.search(r"GEOLAB_V3_BASIN_MORPHOLOGY_SAMPLE[^\n]*bedrock_tarn=true", text):
            failures.append("No actual bedrock-tarn sample")
        if not re.search(r"GEOLAB_V3_BASIN_MORPHOLOGY_SAMPLE[^\n]*bedrock_tarn=false", text):
            failures.append("No actual wet non-tarn counterexample")
    if basin_opening:
        # More than one lake can have an opening. Bind the witness by actual
        # profile/coordinates, never the first line or matching heights alone.
        openings = re.findall(
            r"GEOLAB_V3_BASIN_OPENING_OK x=(-?\d+) z=(-?\d+) nominal=(-?\d+) support=(-?\d+) profile=(\S+)(?:\s|$)", text)
        by_point = {}
        for x, z, nominal, support, profile in openings:
            pair = (int(nominal), int(support))
            by_point.setdefault((profile, int(x), int(z)), set()).add(pair)
            if pair[0] <= pair[1]:
                failures.append("Wet opening does not have lower solid support")
        if not openings:
            failures.append("Missing coordinate/profile-bound wet basin opening; legacy lines are insufficient")
        if any(len(values) != 1 for values in by_point.values()):
            failures.append("Conflicting wet opening witnesses at the same point")
        counterexamples = re.findall(
            r"GEOLAB_V3_OVERDEEPENING_COUNTEREXAMPLE_OK owner=-?\d+,-?\d+ x=(-?\d+) z=(-?\d+) profile=(\S+) "
            r"nominal_floor=(-?\d+) actual_support=(-?\d+) nominal_water_depth=([\d.eE+-]+) "
            r"local_water_depth=([\d.eE+-]+) passage_voxels=(\d+)(?:\s|$)", text)
        if not counterexamples:
            failures.append("Missing coordinate/profile-bound ordinary-lake counterexample")
        for x, z, profile, nominal, support, depth, local_depth, count in counterexamples:
            nominal, support, count = int(nominal), int(support), int(count)
            depth, local_depth = float(depth), float(local_depth)
            if not (depth > 0 and support < nominal and count >= nominal - support
                    and abs(local_depth - depth - (nominal - support)) < 1e-6):
                failures.append("Inconsistent wet opening counterexample measurements")
            if by_point.get((profile, int(x), int(z))) != {(nominal, support)}:
                failures.append("Opening and ordinary-lake identity/support evidence disagree")
    return failures


def validate_server_log(text: str, kind: str):
    """Check each server separately so one process cannot supply another's save."""
    names = {"scientific": ("GEOLAB_V3_AUDIT_OK", "GEOLAB_V3_CODE_SOURCE"),
             "climate": ("GEOLAB_CLIMATE_AUDIT_OK", "GEOLAB_CLIMATE_CODE_SOURCE")}
    if kind not in names:
        return ["Unknown server log kind: " + kind]
    audit, source = names[kind]
    failures = []
    if FATAL_SERVER_ERROR.search(text):
        failures.append(kind + " server has a fatal runtime/shutdown error")
    if re.search(r"GEOLAB_[A-Z0-9_]*AUDIT_FAILED", text):
        failures.append(kind + " server reported an audit failure")
    position = text.rfind(audit)
    if position < 0:
        failures.append(kind + " server lacks its own final audit")
    elif "All dimensions are saved" not in text[position:]:
        failures.append(kind + " server lacks its own completed save after final audit")
    if source + " file:" not in text:
        failures.append(kind + " server lacks its own packaged code source")
    other = names["climate" if kind == "scientific" else "scientific"][0]
    if other in text:
        failures.append(kind + " log mixes multiple server audits; use isolated latest.log copies")
    return failures


def validate_climate_v3(text: str):
    """Optional stronger scope: all six managed dimensions used seeded V3.
    Old shared-hook/V2 climate logs remain historical evidence, not this proof.
    """
    expected = {"minecraft:overworld": "typical_landscape"}
    expected.update({"geolabqa:" + p: p for p in
                    ("horn_peak", "u_valley", "talus_rock_glacier", "ridge_labyrinth", "cirque_lake")})
    rows = re.findall(r"GEOLAB_CLIMATE_GENERATOR_OK dimension=(\S+) profile=(\S+) revision=(\d+) seed=(-?\d+)(?:\s|$)", text)
    if len(rows) != 6 or len({row[0] for row in rows}) != 6:
        return ["Need six distinct managed V3 climate generator witnesses"]
    if {d: p for d, p, _, _ in rows} != expected or any(r != "3" for _, _, r, _ in rows):
        return ["Climate generator/profile identity or V3 revision mismatch"]
    if len({s for _, _, _, s in rows}) != 1:
        return ["Climate fixture world seeds disagree"]
    return []


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("log", type=Path)
    parser.add_argument("--family", choices=("PEAK", "RIDGE", "COLLAPSE", "TALUS", "TROUGH", "RELICT", "OVERDEEPENING"), action="append", default=[])
    parser.add_argument("--scientific-log", type=Path)
    parser.add_argument("--climate-log", type=Path)
    parser.add_argument("--climate-v3", action="store_true",
                        help="Require six actual seeded V3 climate generator witnesses; legacy hook tests are insufficient")
    parser.add_argument("--basin-classification", action="store_true",
                        help="Require substrate/control classification audit, NOT full basin-family coverage")
    parser.add_argument("--basin-opening", action="store_true",
                        help="Require regression of the declared wet lake-floor opening and its actual support")
    parser.add_argument("--till-contract", action="store_true",
                        help="Require exact till recipe and supported/unsupported material oracle regression")
    parser.add_argument("--moraine-geometry", action="store_true",
                        help="Require integer-block moraine shape, unbreached controls and multi-stage sequence; not client acceptance")
    parser.add_argument("--basin-footprint", action="store_true",
                        help="Require actual solved-water samples and a full small-water census")
    args = parser.parse_args()
    failures = validate(args.log.read_text(encoding="utf-8", errors="replace"), args.family, args.basin_classification, args.basin_opening, args.till_contract, args.moraine_geometry, args.basin_footprint)
    if bool(args.scientific_log) != bool(args.climate_log):
        failures.append("Supply both individual server logs, not just one")
    if args.climate_v3:
        climate_source = args.climate_log or args.log
        failures.extend(validate_climate_v3(climate_source.read_text(encoding="utf-8", errors="replace")))
    for kind, path in (("scientific", args.scientific_log), ("climate", args.climate_log)):
        if path:
            failures.extend(validate_server_log(path.read_text(encoding="utf-8", errors="replace"), kind))
    if failures:
        for failure in failures:
            print("RUNTIME_EVIDENCE_REJECTED: " + failure)
        return 1
    print("ISOLATED_RUNTIME_LOG_OK: completion markers and saves verified; bind JAR hashes separately")
    if args.basin_classification:
        print("BASIN_CLASSIFICATION_ONLY: this flag checks substrate/control; full S20 states NOT certified")
    if "OVERDEEPENING" in args.family:
        print("OVERDEEPENING_SAMPLES_OK: three exposed shapes, buried substrate, ordinary-lake counterexample and server TP verified")
    if args.basin_opening:
        print("BASIN_OPENING_OK: declared water passage and distinct nominal/support depths verified")
    if args.moraine_geometry:
        print("MORAINE_GEOMETRY_OK: actual integer-block shapes and exact till recipes; ancestry remains model evidence, client untested")
    if args.basin_footprint:
        print("BASIN_FOOTPRINT_OK: solved-water rank sampling and full small-water census, unchanged minimum evidence")
    if args.scientific_log and args.climate_log:
        print("INDIVIDUAL_SERVER_SAVES_OK: each process has its own post-audit save")
    else:
        print("COMBINED_LOG_ONLY: individual server saves still require separate verification")
    print("NOT_RELEASE_APPROVAL: content coverage, client, performance and deployment gates remain separate")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
