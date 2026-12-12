#!/usr/bin/env python3
"""Offline regression runner. Run after scripts/build.cmd or scripts/build.sh. No CI workflow required."""
import hashlib
import json
import os
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parent.parent
host = Path(sys.argv[1]).resolve()
os.chdir(root)
first_reveal_only = '--first-reveal' in sys.argv[2:]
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
    'CoverSignatureTest', 'CoverSignatureFadeTest', 'FirstRevealPreparationTest', 'EntryTimingTest', 'CoverHandoffTest', 'CoverHoverTest', 'ReelEntryRasterTest', 'DiscSurfaceFailureTest', 'CoverAvailabilityTest', 'BlankDiscTest', 'CoverSelectionTest', 'CoverRecoveryTest', 'DiscTransitionTest', 'DiscMotionStyleTest', 'TrackEntryGateTest', 'GeneratedDiscFinishTest',
    'LocalDiscServiceTest', 'LocalDiscFixTest', 'DiscArtworkTest', 'HighResolutionArtworkTest', 'ReturnHandoffTest', 'CrossAlbumCacheTest', 'DiscGenerationTest', 'LocalDiscReuseTest', 'LocalDiscRetryTest',
    'ProductionResumeTest', 'ProductionLayoutRecoveryTest', 'ObservableHandoffTest', 'ProductionRotationHandoffTest',
    'HostEntryTest', 'HostImageDrawTest', 'RootRasterTest', 'VinylRendererTest', 'VinylLabelFramingTest', 'CoverDiscTest',
    'LocalDiscRasterTest', 'DiscMotionRasterTest', 'ReflectionTest', 'RevealOrderTest',
    'RevealCycleTest', 'DiscExposureTest', 'DiscSettingsTest', 'CoverFramingDialogTest', 'PlayingCoverPreviewTest', 'CoverPreviewShutdownTest', 'FramingAlbumLibraryTest', 'PreferenceSchemaTest', 'JewelCaseBookletTest', 'JewelCaseOrbitTest', 'BookletQueueTest', 'FrontSettingsTest', 'FrontRendererTest', 'FrontDiscMotionTest', 'DiscRotationTest', 'RotationSettingsTest', 'RotationRendererTest', 'DiscMotionContinuityTest', 'TimedDiscMotionRasterTest', 'RotationHandoffTest', 'HostCompatibilityTest', 'HostDiagnosticsTest', 'HostLifecycleTest', 'CurrentPlaybackTest', 'BookletScopeTest', 'PluginSourceMetadataTest', 'HostBindingsTest', 'DynamicHostBindingsTest',
]
if first_reveal_only:
    tests = ['FirstRevealPreparationTest', 'ReflectionTest', 'EntryTimingTest', 'CoverHandoffTest', 'ReelEntryRasterTest', 'VinylRendererTest']
qa = root / 'build/qa'
qa.mkdir(parents=True, exist_ok=True)
for test in tests:
    subprocess.run([str(java), '-Djava.awt.headless=true', '-cp', classpath,
                    'io.github.tigerjx95.spwcdprobe.' + test, str(qa / (test + '.png'))], check=True)
if first_reveal_only:
    print('PASS: first-reveal preparation gate. Run the native SPW checks before release.')
    sys.exit(0)
with host.open('rb') as data:
    host_sha = hashlib.file_digest(data, 'sha256').hexdigest()
profiles = json.loads((root / 'scripts/host_builds.json').read_text(encoding='utf-8'))
fixture_version = next(profile['version'] for profile in profiles if profile['host_sha256'] == host_sha)
with tempfile.TemporaryDirectory(prefix='spw-rejected-host-') as shadow:
    playback = 'com/xuncorp/voxzen/service/PlaybackController.class'
    with zipfile.ZipFile(host) as archive:
        original = archive.read(playback)
    replacement = Path(shadow) / playback
    replacement.parent.mkdir(parents=True)
    replacement.write_bytes(original[:-1] + bytes([original[-1] ^ 1]))
    subprocess.run([str(java), '-Djava.awt.headless=true', '-Dspw.test.fixtureVersion=' + fixture_version,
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
                '-d', str(handoff), *map(str, sorted(root.glob('tests/handoff-double/*.java')))], check=True)
subprocess.run([str(java), '-Djava.awt.headless=true', '-cp', os.pathsep.join(map(str, [handoff, classes, salt_classes, host])),
                'io.github.tigerjx95.spwcdprobe.ContinuousCoverTest'], check=True)
print(f'PASS: {len(tests)+3} offline regression programs. OwnedCoverTest requires a matching native Skiko backend and is not run here.')
print('Offline scope excludes Windows SPW playback and native Skia decode.')
