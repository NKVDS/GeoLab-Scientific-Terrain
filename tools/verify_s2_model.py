#!/usr/bin/env python3
"""Compile real S2 pure sources in a fresh directory with Java21+, then verify.
Optional --export exports the same v2 continuous surface used by world generation.
This does not compile Minecraft adapters or run Minecraft.
"""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
SOURCES = [
    ROOT / 'src/main/java/com/geolab/worldgen/v5' / (name + '.java')
    for name in ('S2SeededAlpineRegion', 'S2BoundedPatchCache', 'S2InheritedRelief', 'S2WeatheringHistory', 'S2HillslopeHistory', 'S2RockfallHistory', 'S2RunoffHistory', 'S2DrainageSurvey', 'S2GlenShear', 'S2IceSectionFlow', 'S2IceSectionMesh', 'S2IceSectionProfile', 'S2IceSectionStorage', 'S2SharedSummitApproaches')
] + [
    ROOT / 'src/test/java/com/geolab/worldgen/v5' / (name + '.java')
    for name in ('S2SeededAlpineRegionTest', 'S2BoundedPatchCacheTest', 'S2SurfaceCacheEquivalenceTest', 'S2InheritedReliefTest', 'S2WeatheringHistoryTest', 'S2HillslopeHistoryTest', 'S2RefinedHillslopeTest', 'S2RockfallHistoryTest', 'S2RunoffHistoryTest', 'S2DrainageSurveyTest', 'S2GlenShearTest', 'S2IceSectionFlowTest', 'S2IceSectionMeshTest', 'S2IceSectionProfileTest', 'S2IceSectionStorageTest', 'S2SharedSummitApproachesTest')
]

SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/natural/CoverLimitedWeathering.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/natural/SedimentDiffusionFlux.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2IceErosionLedger.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2IceErosionLedgerTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2TalusRedistribution.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2TalusRedistributionTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2HillslopeCausalHaloTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeededTalusTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2InheritedRockMass.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2InheritedRockMassTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2VariableRockTerrainTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2DrySlabHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2DrySlabHistoryTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeededDrySlabTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SectionErosionHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SectionErosionHistoryTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeededSectionHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SectionRockInventory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SectionRockInventoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SectionErosionFeedback.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SectionErosionFeedbackTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeededSectionFeedbackTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2IceSectionRemap.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2IceSectionRemapTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2IceBedEvolution.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2IceBedEvolutionTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2GlacialSectionScenario.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2GlacialSectionScenarioTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SharedRockLedger.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SharedRockLedgerTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SectionRockFootprint.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SectionRockFootprintTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2GlacialLongitudinalBalance.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2GlacialLongitudinalBalanceTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2InheritedValleyAxis.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2InheritedValleyAxisTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2InheritedAxisSections.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2InheritedAxisSectionsTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2InheritedAxisGlacialScenario.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2InheritedAxisGlacialScenarioTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2InheritedAxisOccupancyTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SurfaceIceHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SurfaceIceHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SeasonalSnowIceHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeasonalSnowIceHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2AlpineSnowHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2AlpineSnowHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SnowLayerHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SnowLayerHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SpatialSnowLayerHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SpatialSnowLayerHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SpatialSnowSourceHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SpatialSnowSourceHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2TransportedSnowLayerHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2TransportedSnowLayerHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SpatialGravitationalSnowRedistribution.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SpatialGravitationalSnowRedistributionTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2RunoffGravitationalSnowRedistribution.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2RunoffGravitationalSnowRedistributionTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2GravitationalSnowProvenanceTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SpatialIceHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SpatialIceHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2SpatialSeasonalSnowIceHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SpatialSeasonalSnowIceHistoryTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2IceReachTransport.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2IceReachTransportTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2VariableIceReachTransport.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2VariableIceReachTransportTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2IceReachClimateStep.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2IceReachClimateStepTest.java')

SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2BedrockRunoffHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2BedrockRunoffHistoryTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeededBedrockRunoffTest.java')

SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2DistributedRunoff.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2DistributedRunoffTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeededDistributedRunoffTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2RunoffTalusRedistribution.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2RunoffTalusRedistributionTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeededRunoffTalusTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2MaterialAwareRunoffHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2MaterialAwareRunoffHistoryTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeededMaterialAwareRunoffTest.java')
SOURCES.append(ROOT / 'src/main/java/com/geolab/worldgen/v5/S2PostRunoffSlabHistory.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2PostRunoffSlabHistoryTest.java')
SOURCES.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2SeededPostRunoffSlabTest.java')

POST_RUNOFF_TESTS = ('S2PostRunoffSlabHistoryTest', 'S2SeededPostRunoffSlabTest')
SUPPORT_TESTS = ('S2HillslopeCausalHaloTest',)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java', default='java')
    parser.add_argument('--export', action='store_true')
    parser.add_argument('--only', choices=SUPPORT_TESTS + POST_RUNOFF_TESTS + ('S2AlpineSnowHistoryTest', 'S2GravitationalSnowProvenanceTest', 'S2RunoffGravitationalSnowRedistributionTest', 'S2TransportedSnowLayerHistoryTest', 'S2SpatialGravitationalSnowRedistributionTest', 'S2SpatialSnowSourceHistoryTest', 'S2SpatialSnowLayerHistoryTest', 'S2SpatialSeasonalSnowIceHistoryTest', 'S2VariableIceReachTransportTest', 'S2SeasonalSnowIceHistoryTest', 'S2SnowLayerHistoryTest', 'S2IceReachClimateStepTest', 'S2IceReachTransportTest', 'S2SpatialIceHistoryTest', 'S2SurfaceIceHistoryTest', 'S2InheritedAxisOccupancyTest', 'S2InheritedAxisGlacialScenarioTest', 'S2InheritedAxisSectionsTest', 'S2InheritedValleyAxisTest', 'S2SharedSummitApproachesTest', 'S2SectionRockFootprintTest', 'S2SharedRockLedgerTest', 'S2RockfallHistoryTest', 'S2RunoffHistoryTest', 'S2DrainageSurveyTest', 'S2GlenShearTest', 'S2IceSectionFlowTest', 'S2IceSectionMeshTest', 'S2IceSectionProfileTest', 'S2IceSectionStorageTest', 'S2IceErosionLedgerTest', 'S2IceBedEvolutionTest', 'S2IceSectionRemapTest', 'S2SectionErosionFeedbackTest', 'S2SectionRockInventoryTest', 'S2DrySlabHistoryTest', 'S2InheritedRockMassTest', 'S2VariableRockTerrainTest', 'S2BedrockRunoffHistoryTest', 'S2DistributedRunoffTest', 'S2SeededDistributedRunoffTest', 'S2MaterialAwareRunoffHistoryTest', 'S2SeededMaterialAwareRunoffTest', 'S2RunoffTalusRedistributionTest', 'S2SeededRunoffTalusTest', 'S2SeededBedrockRunoffTest', 'S2TalusRedistributionTest', 'S2SeededTalusTest', 'S2SeededDrySlabTest', 'S2SectionErosionHistoryTest', 'S2SeededSectionHistoryTest', 'S2SeededSectionFeedbackTest', 'S2GlacialSectionScenarioTest', 'S2GlacialLongitudinalBalanceTest'),
                        help='Run only the selected checks after compiling all S2 sources')
    args = parser.parse_args()
    base = ROOT / 'work/s2-model'
    base.mkdir(parents=True, exist_ok=True)
    run = Path(tempfile.mkdtemp(prefix='run-', dir=base))
    classes = run / 'classes'
    classes.mkdir()
    hashes = lambda: {str(p.relative_to(ROOT)): hashlib.sha256(p.read_bytes()).hexdigest() for p in SOURCES}
    report = {'sources_before': hashes(), 'commands': [], 'minecraft_tested': False}
    commands = [[args.java, '-m', 'jdk.compiler/com.sun.tools.javac.Main', '-implicit:none',
                 '-classpath', str(classes), '-d', str(classes), *map(str, SOURCES)]]
    for name in (args.only,) if args.only else ('S2SeededAlpineRegionTest', 'S2InheritedReliefTest', 'S2WeatheringHistoryTest', 'S2HillslopeHistoryTest', 'S2RefinedHillslopeTest', 'S2RockfallHistoryTest', 'S2RunoffHistoryTest', 'S2DrainageSurveyTest', 'S2InheritedValleyAxisTest', 'S2InheritedAxisSectionsTest', 'S2InheritedAxisOccupancyTest', 'S2InheritedAxisGlacialScenarioTest', 'S2GlenShearTest', 'S2IceSectionFlowTest', 'S2IceSectionMeshTest', 'S2IceSectionProfileTest', 'S2IceSectionStorageTest', 'S2IceReachTransportTest', 'S2VariableIceReachTransportTest', 'S2IceReachClimateStepTest', 'S2IceErosionLedgerTest', 'S2IceBedEvolutionTest', 'S2IceSectionRemapTest', 'S2SectionErosionFeedbackTest', 'S2SectionRockInventoryTest', 'S2DrySlabHistoryTest', 'S2InheritedRockMassTest', 'S2VariableRockTerrainTest', 'S2BedrockRunoffHistoryTest', 'S2DistributedRunoffTest', 'S2SeededDistributedRunoffTest', 'S2MaterialAwareRunoffHistoryTest', 'S2SeededMaterialAwareRunoffTest', 'S2RunoffTalusRedistributionTest', 'S2SeededRunoffTalusTest', 'S2SeededBedrockRunoffTest', 'S2TalusRedistributionTest', 'S2SeededTalusTest', 'S2SeededDrySlabTest', 'S2SectionErosionHistoryTest', 'S2SeededSectionHistoryTest', 'S2SeededSectionFeedbackTest', 'S2GlacialSectionScenarioTest', 'S2SharedRockLedgerTest', 'S2SectionRockFootprintTest', 'S2GlacialLongitudinalBalanceTest', 'S2SurfaceIceHistoryTest', 'S2SpatialIceHistoryTest'):
        cmd = [args.java, '-Xmx512m', '-cp', str(classes), 'com.geolab.worldgen.v5.' + name]
        if args.export and name == 'S2InheritedReliefTest':
            cmd.append(str(run / 'surface.csv'))
        if args.export and name == 'S2SeededDistributedRunoffTest':
            cmd.append(str(run / 'distributed.csv'))
        if args.export and name == 'S2SeededBedrockRunoffTest':
            cmd.append(str(run / 'incision.csv'))
        if args.export and name == 'S2VariableRockTerrainTest':
            cmd.append(str(run / 'variable-rock-surface.csv'))
        if args.export and name == 'S2SeededTalusTest':
            cmd.append(str(run / 'talus-surface.csv'))
        if args.export and name == 'S2SeededDrySlabTest':
            cmd.append(str(run / 'dry-slab-surface.csv'))
        if args.export and name == 'S2SeededSectionFeedbackTest':
            cmd.append(str(run / 'section-feedback.csv'))
        commands.append(cmd)
    if args.only == 'S2AlpineSnowHistoryTest':
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2SurfaceCacheEquivalenceTest',
                         str(ROOT / 'build/libs/geolab-0.3.8-playtest.41.jar')])
    if not args.only:
        for name in SUPPORT_TESTS + POST_RUNOFF_TESTS:
            commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                             'com.geolab.worldgen.v5.' + name])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2SpatialSeasonalSnowIceHistoryTest'])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2SeasonalSnowIceHistoryTest'])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2AlpineSnowHistoryTest'])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2SnowLayerHistoryTest'])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2SpatialSnowLayerHistoryTest'])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2SpatialSnowSourceHistoryTest'])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2TransportedSnowLayerHistoryTest'])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2SpatialGravitationalSnowRedistributionTest'])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2RunoffGravitationalSnowRedistributionTest'])
        commands.append([args.java, '-Xmx512m', '-cp', str(classes),
                         'com.geolab.worldgen.v5.S2GravitationalSnowProvenanceTest'])
    passed = True
    for index, command in enumerate(commands):
        log = run / f'{index}.log'
        with log.open('w') as stream:
            try:
                code = subprocess.run(command, cwd=ROOT, stdout=stream, stderr=subprocess.STDOUT,
                                      timeout=120, check=False).returncode
            except (OSError, subprocess.TimeoutExpired) as error:
                stream.write(str(error))
                code = -1
        report['commands'].append({'argv': command, 'exit_code': code, 'log': log.name})
        print(log.read_text(), end='')
        if code:
            passed = False
            break
    report['sources_after'] = hashes()
    report['passed'] = passed and report['sources_before'] == report['sources_after']
    (run / 'results.json').write_text(json.dumps(report, indent=2) + '\n')
    print(run / 'results.json')
    return 0 if report['passed'] else 1


if __name__ == '__main__':
    raise SystemExit(main())
