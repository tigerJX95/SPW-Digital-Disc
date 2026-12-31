#!/usr/bin/env python3
"""Exercise the actual plugin classes against one locally verified host. Invoked by Gradle."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

# The reduced desktop profile used in Salt Artist 0.3.7's testHostRuntime.
# This is a compatibility probe, not a claim about the installed player's jlink image.
MODULES = (
    "java.base,java.compiler,java.datatransfer,java.xml,java.prefs,java.desktop,"
    "java.instrument,java.logging,java.management,java.security.sasl,java.naming,java.security.jgss,"
    "java.transaction.xa,java.sql,jdk.accessibility,jdk.internal.jvmstat,jdk.attach,jdk.crypto.ec,"
    "jdk.security.auth,jdk.unsupported"
)
CHECKS = (
    "HostRuntimeBindingsTest", "RestoredPageTravelTest", "HostCompatibilityTest", "DynamicHostBindingsTest", "HostContractTest",
    "HostBindingsTest", "HostEntryTest", "HostLifecycleTest", "HostDiagnosticsTest", "HostArtworkTaskTest",
    "CoverHandoffTest", "CoverAvailabilityTest", "CoverSelectionTest", "CaseClockTest",
    "FramePacingTest", "LocalDiscServiceTest", "LocalDiscReuseTest", "LocalDiscRetryTest",
    "BookletZoomTest", "BookletScansTest", "FlacPicturesTest", "DiscPriorityTest", "BookletScopeTest", "BookletQueueTest",
    "BookletCueBoundaryTest", "DiscIdentityTest", "AlbumPickerRecoveryTest",
    "GeneratedCdRecoveryTest",
)
ROOT = Path(__file__).resolve().parent.parent


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("host", type=Path)
    parser.add_argument("classes", type=Path, nargs="+")
    parser.add_argument("--jdk", type=Path, default=os.environ.get("JAVA_HOME"))
    args = parser.parse_args()
    if not args.jdk:
        parser.error("Set JAVA_HOME to JDK 25")
    binary = args.jdk.resolve() / "bin"
    host = args.host.resolve()
    cp = os.pathsep.join(str(p.resolve()) for p in [*args.classes, host])
    with tempfile.TemporaryDirectory(prefix="spw-host-runtime-") as tmp:
        # Exclude stale test bytecode and production doubles from the test class path.
        subprocess.run([str(binary / 'javac'), '--release', '21', '-proc:none', '-encoding', 'UTF-8',
                        '-classpath', cp, '-d', tmp, *map(str, sorted(ROOT.glob('tests/*.java')))], check=True)
        for limited in (False, True):
            flags = ['--limit-modules', MODULES, '-Dspw.test.limited=true'] if limited else []
            mode = 'limited' if limited else 'standard'
            for test in CHECKS:
                directory = Path(tmp, mode, test)
                directory.mkdir(parents=True)
                print(f'Host runtime {mode} / {test}', flush=True)
                subprocess.run([str(binary / 'java'), *flags, '-ea', '-Djava.awt.headless=true',
                                '-Dfile.encoding=UTF-8', '-cp', tmp + os.pathsep + cp,
                                'io.github.tigerjx95.spwcdprobe.' + test],
                               cwd=directory, check=True, timeout=90)
            print(f'PASS host runtime {mode}: {len(CHECKS)} checks', flush=True)


if __name__ == "__main__":
    main()
