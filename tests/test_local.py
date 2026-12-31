#!/usr/bin/env python3
"""Offline regression runner. Run after scripts/build.cmd or scripts/build.sh. No CI workflow required."""
import argparse
import hashlib
import json
import os
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parent.parent
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('host', type=Path)
mode = parser.add_mutually_exclusive_group()
mode.add_argument('--first-reveal', action='store_true')
mode.add_argument('--lid-timing', action='store_true', help='Detailed case timing, interruption and refresh cadence checks')
mode.add_argument('--skiko-runtime', type=Path, help='Also check the rendered pixels using a matching native Skiko runtime JAR')
profile = parser.add_mutually_exclusive_group()
profile.add_argument('--profile-vinyl', type=int, metavar='STEPS',
                     help='Compare solid and patterned vinyl in seven scenes with --skiko-runtime')
profile.add_argument('--profile-pickup', type=int, metavar='PAIRS',
                     help='Compare closed gatefold pickup using two cover sizes, save CSV in build/qa')
profile.add_argument('--profile-case', type=int, metavar='ROUNDS',
                     help='Profile paired case transitions with --skiko-runtime, save CSV in build/qa')
profile.add_argument('--profile-drag', type=int, metavar='FRAMES',
                    help='Run only the CPU drag benchmark with --skiko-runtime, save CSV in build/qa')
args = parser.parse_args()
host = args.host.resolve()
native = args.skiko_runtime.resolve() if args.skiko_runtime else None
if native and not native.is_file():
    parser.error(f'Missing Skiko runtime: {native}')
if args.profile_vinyl is not None and (not native or not 4 <= args.profile_vinyl <= 200):
    parser.error('--profile-vinyl needs --skiko-runtime and 4 to 200 steps per scene')
if args.profile_drag is not None and (not native or not 1 <= args.profile_drag <= 50000):
    parser.error('--profile-drag needs --skiko-runtime and 1 to 50000 frames per scene')
if args.profile_pickup is not None and (not native or not 10 <= args.profile_pickup <= 200):
    parser.error('--profile-pickup needs --skiko-runtime and 10 to 200 pairs per size')
if args.profile_case is not None and (not native or not 1 <= args.profile_case <= 100):
    parser.error('--profile-case needs --skiko-runtime and 1 to 100 rounds')
os.chdir(root)
first_reveal_only = args.first_reveal
java_home = Path(os.environ['JAVA_HOME'])
suffix = '.exe' if os.name == 'nt' else ''
java = java_home / 'bin' / ('java' + suffix)
javac = java_home / 'bin' / ('javac' + suffix)
classes = root / 'build/classes/java/main'
salt_classes = root / 'build/classes/kotlin/saltUi'
if not classes.is_dir() or not salt_classes.is_dir():
    sys.exit('Build the plugin first.')
output = root / 'build/tests'
output.mkdir(parents=True, exist_ok=True)
classpath = os.pathsep.join(map(str, [classes, salt_classes, host]))
subprocess.run([str(javac), '--release', '21', '-encoding', 'UTF-8', '-cp', classpath,
                '-d', str(output), *map(str, sorted(root.glob('tests/*.java')))], check=True)
classpath = os.pathsep.join(map(str, [output, classes, salt_classes, host]))
tests = [
    'AlbumPickerRecoveryTest', 'DiscIdentityTest', 'DiscDirectoryBudgetTest', 'BookletCueBoundaryTest', 'GeneratedCdRecoveryTest', 'SpinePaletteTest', 'PatternEdgeTimingTest', 'OuterSpineLayoutTest', 'LogRotationTest',
    'RestoredPageTravelTest', 'PrimaryWindowPolicyTest', 'PrimaryResumeTest', 'ClosedCoverPolicyTest', 'FramePacingTest', 'FrameRecoveryTest', 'CaseLightTest', 'CaseDwellTest', 'CaseEarlyTraceTest', 'CaseHingeTraceTest', 'SecondaryWarmupTest', 'CaseTrialTest', 'OrbitShortDragTest',
    'CoverSignatureTest', 'CoverSignatureFadeTest', 'FirstRevealPreparationTest', 'EntryTimingTest', 'CaseClockTest', 'EntryTraceTest', 'CoverHandoffTest', 'CoverHoverTest', 'ReelEntryRasterTest', 'DiscSurfaceFailureTest', 'CoverAvailabilityTest', 'BlankDiscTest', 'CoverSelectionTest', 'CoverRecoveryTest', 'DiscTransitionTest', 'DiscMotionStyleTest', 'TrackEntryGateTest', 'GeneratedDiscFinishTest',
    'LocalDiscServiceTest', 'LocalDiscFixTest', 'NumberedDiscArtworkTest', 'BookletDiscOrderTest', 'DiscArtworkTest', 'HighResolutionArtworkTest', 'ReturnHandoffTest', 'CrossAlbumCacheTest', 'DiscGenerationTest', 'LocalDiscReuseTest', 'LocalDiscRetryTest',
    'ProductionResumeTest', 'ProductionLayoutRecoveryTest', 'ObservableHandoffTest', 'ProductionRotationHandoffTest', 'LidSpinSequenceTest', 'CaseLidBoundaryTest', 'CasePageEndpointTest',
    'HostEntryTest', 'HostImageDrawTest', 'RootRasterTest', 'SleeveEdgeTest', 'VinylRendererTest', 'VinylPickerTest', 'VinylPatternTest', 'VinylGrooveTest', 'VinylLabelFramingTest', 'CoverDiscTest',
    'LocalDiscRasterTest', 'DiscMotionRasterTest', 'ReflectionTest', 'RevealOrderTest',
    'RevealCycleTest', 'DiscExposureTest', 'DiscSettingsTest', 'CaseSettingsRecoveryTest', 'CoverFramingDialogTest', 'PlayingCoverPreviewTest', 'CoverPreviewShutdownTest', 'FramingAlbumLibraryTest', 'FlacPicturesTest', 'DiscPriorityTest', 'PreferenceSchemaTest', 'JewelCaseBookletTest', 'BookletScansTest', 'BookletZoomTest', 'JewelCaseOrbitTest', 'JewelCaseHingeTest', 'JewelCaseDiscTest', 'JewelCasePerformanceTest', 'CaseDrawTimingTest', 'CaseCompositionTest', 'JewelCaseIconsTest', 'BookletQueueTest', 'FrontSettingsTest', 'FrontRendererTest', 'FrontDiscMotionTest', 'DiscRotationTest', 'RotationSettingsTest', 'RotationRendererTest', 'DiscMotionContinuityTest', 'TimedDiscMotionRasterTest', 'RotationHandoffTest', 'HostCompatibilityTest', 'HostContractTest', 'HostVariantBootTest', 'HostArtworkTaskTest', 'HostDiagnosticsTest', 'HostLifecycleTest', 'CurrentPlaybackTest', 'WorkshopPlaybackTest', 'SaltToolbarTest', 'CaseBoundaryTest', 'CaseRefreshTest', 'BookletScopeTest', 'PluginSourceMetadataTest', 'HostBindingsTest', 'DynamicHostBindingsTest',
]
if first_reveal_only:
    tests = ['FirstRevealPreparationTest', 'ReflectionTest', 'EntryTimingTest', 'CaseClockTest', 'EntryTraceTest', 'CoverHandoffTest', 'ReelEntryRasterTest', 'VinylRendererTest']
if args.lid_timing:
    tests = ['LidSpinSequenceTest', 'CaseLidBoundaryTest', 'CasePageEndpointTest', 'CaseLidStressTest']
qa = root / 'build/qa'
qa.mkdir(parents=True, exist_ok=True)
if args.profile_vinyl is not None:
    native_cp = os.pathsep.join([classpath, str(root / 'plugin'), str(native)])
    with tempfile.NamedTemporaryFile(dir=qa, prefix='vinyl-', suffix='.csv', delete=False) as csv:
        for side in ('420', '678.48'):
            subprocess.run([str(java), '-ea', '--enable-native-access=ALL-UNNAMED', '-Xms256m',
                            '-Xmx1024m', '-Djava.awt.headless=true', '-cp', native_cp,
                            'io.github.tigerjx95.spwcdprobe.VinylPatternRasterTest', side, str(args.profile_vinyl)],
                           cwd=qa, stdout=csv, check=True)
        print(f'Paired CPU vinyl samples saved to {csv.name}')
    sys.exit(0)
if args.profile_pickup is not None:
    native_cp = os.pathsep.join([classpath, str(root / 'plugin'), str(native)])
    with tempfile.NamedTemporaryFile(dir=qa, prefix='pickup-', suffix='.csv', delete=False) as csv:
        subprocess.run([str(java), '-ea', '--enable-native-access=ALL-UNNAMED', '-Xms256m',
                        '-Xmx1024m', '-Djava.awt.headless=true', '-cp', native_cp,
                        'io.github.tigerjx95.spwcdprobe.PickupBackingProbe', str(args.profile_pickup)],
                       cwd=qa, stdout=csv, check=True)
        print(f'Paired CPU pickup samples saved to {csv.name}')
    sys.exit(0)
if args.profile_case is not None:
    native_cp = os.pathsep.join([classpath, str(root / 'plugin'), str(native)])
    with tempfile.NamedTemporaryFile(dir=qa, prefix='case-', suffix='.csv', delete=False) as csv:
        subprocess.run([str(java), '-ea', '--enable-native-access=ALL-UNNAMED', '-Xms256m',
                        '-Xmx1024m', '-Djava.awt.headless=true', '-cp', native_cp,
                        'io.github.tigerjx95.spwcdprobe.CaseTransitionTest', str(args.profile_case)],
                       cwd=qa, stdout=csv, check=True)
        print(f'Paired CPU raster samples saved to {csv.name}')
    sys.exit(0)
if args.profile_drag is not None:
    native_cp = os.pathsep.join([classpath, str(root / 'plugin'), str(native)])
    with tempfile.TemporaryDirectory(prefix='spw-pan-') as work:
        with tempfile.NamedTemporaryFile(dir=qa, prefix='drag-', suffix='.csv', delete=False) as csv:
            subprocess.run([str(java), '-ea', '--enable-native-access=ALL-UNNAMED', '-Xms256m',
                            '-Xmx1024m', '-Djava.awt.headless=true', '-cp', native_cp,
                            'io.github.tigerjx95.spwcdprobe.LongFrameProbe', str(args.profile_drag),
                            'pan', 'panStill', 'panOnly', 'zoom', 'replay'], cwd=work, stdout=csv, check=True)
            print(f'CPU raster samples saved to {csv.name}')
    sys.exit(0)
for test in tests:
    # The appearance dialog reads the same PNG masks as the packaged plugin.
    test_cp = os.pathsep.join([classpath, str(root / 'plugin')]) if test in ('VinylPatternTest','VinylPickerTest','VinylGrooveTest') else classpath
    subprocess.run([str(java), '-Djava.awt.headless=true', '-cp', test_cp,
                    'io.github.tigerjx95.spwcdprobe.' + test, str(qa / (test + '.png'))], check=True)
if args.lid_timing:
    print('PASS: case timing checks with a simulated clock. Windows playback still requires a live check.')
    sys.exit(0)
if first_reveal_only:
    print('PASS: first-reveal preparation gate. Run the native SPW checks before release.')
    sys.exit(0)
with host.open('rb') as data:
    host_sha = hashlib.file_digest(data, 'sha256').hexdigest()
profiles = json.loads((root / 'scripts/host_builds.json').read_text(encoding='utf-8'))
fixture = next(profile for profile in profiles if profile['host_sha256'] == host_sha)
with tempfile.TemporaryDirectory(prefix='spw-rejected-host-') as shadow:
    playback = 'com/xuncorp/voxzen/service/PlaybackController.class'
    with zipfile.ZipFile(host) as archive:
        original = archive.read(playback)
    replacement = Path(shadow) / playback
    replacement.parent.mkdir(parents=True)
    # An unrelated change to the class file can be compatible. Remove an
    # actual queue entry point to verify rejection before hook registration.
    broken = original.replace(b'setPlaybackQueue', b'badPlaybackQueue')
    if broken == original:
        raise AssertionError('missing test queue method')
    replacement.write_bytes(broken)
    subprocess.run([str(java), '-Djava.awt.headless=true', '-Dspw.test.fixtureVersion=' + fixture['version'],
                    '-Dspw.test.fixtureBuild=' + fixture['build'],
                    '-cp', shadow + os.pathsep + classpath, 'io.github.tigerjx95.spwcdprobe.HostDiagnosticsTest',
                    '--unverified-host'], check=True)
live = root / 'build/tests-live'
live.mkdir(parents=True, exist_ok=True)
subprocess.run([str(javac), '--release', '21', '-encoding', 'UTF-8', '-cp', classpath,
                '-d', str(live), *map(str, sorted(root.glob('tests/live-node-double/*.java')))], check=True)
subprocess.run([str(java), '-Djava.awt.headless=true', '-cp', os.pathsep.join(map(str, [live, classes, salt_classes, host])),
                'io.github.tigerjx95.spwcdprobe.SourceSwitchTest'], check=True)
handoff = root / 'build/tests-handoff'
handoff.mkdir(parents=True, exist_ok=True)
subprocess.run([str(javac), '--release', '21', '-encoding', 'UTF-8', '-cp', classpath,
                '-d', str(handoff), 'tests/SheetFixture.java', *map(str, sorted(root.glob('tests/handoff-double/*.java')))], check=True)
subprocess.run([str(java), '-Djava.awt.headless=true', '-cp', os.pathsep.join(map(str, [handoff, classes, salt_classes, host])),
                'io.github.tigerjx95.spwcdprobe.ContinuousCoverTest'], check=True)
print(f'PASS: {len(tests)+3} offline regression programs.')
if native:
    native_tests = ['GeneratedCdRecoveryNativeTest', 'SpinePaletteNativeTest', 'SleeveEdgeNativeTest', 'NumberedDiscNativeTest', 'BookletMarqueeNativeTest', 'PlaybackLayerTest', 'PatternEdgeRasterTest', 'OuterSpineCenterTest', 'ClosedCoverRasterTest', 'TransitionWarmupTest', 'CaseResourceTrialTest', 'CaseTrialRasterTest', 'CaseCdStudyTest', 'CaseCdHandoffTest', 'CaseLightRasterTest', 'CaseSwingTest', 'CaseSpineFadeTest', 'ClearRimTest', 'CaseVinylHandoffTest', 'CaseImageCodecTest', 'CaseArtworkReuseTest', 'SaltToolbarSceneTest', 'ViewerInputSceneTest', 'HoverInputSceneTest', 'OwnedCoverTest', 'JewelCaseGlareTest', 'JewelCaseFooterTest', 'JewelCaseOpeningTest', 'BookletInputTest', 'BookletReaderTest', 'BookletPaperTest', 'JewelCaseTrayTest', 'BookletReadingTest', 'DiscClipTest', 'FlatArtworkLayerTest', 'PrimaryArtworkLayerTest', 'HandoffPrintTest', 'BookletDragFrameTest', 'CaseTransitionTest', 'CasePackagingTest', 'PaperBindingTest', 'VinylPatternRasterTest']
    native_tests.extend(['RestoredPageSceneTest','OpenDiscPageRasterTest','NativeCoverHoverTest'])
    native_cp = os.pathsep.join([classpath, str(root / 'plugin'), str(native)])
    for test in native_tests:
        subprocess.run([str(java), '-ea', '--enable-native-access=ALL-UNNAMED', '-Djava.awt.headless=true',
                        '-cp', native_cp, 'io.github.tigerjx95.spwcdprobe.' + test], cwd=qa, check=True)
    # The real desktop pointer test needs the same controlled player sheet as the handoff tests.
    subprocess.run([str(java), '-ea', '--enable-native-access=ALL-UNNAMED', '-Djava.awt.headless=true',
                    '-cp', str(handoff) + os.pathsep + native_cp,
                    'io.github.tigerjx95.spwcdprobe.CoverClickSceneTest'], cwd=qa, check=True)
    print(f'PASS: {len(native_tests)+1} native Skiko regression programs.')
else:
    print('Native drawing tests skipped. Supply --skiko-runtime JAR to include them.')
print('Offline scope excludes live SPW playback and display timing.')
