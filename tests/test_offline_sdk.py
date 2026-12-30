"""Exercise the local SDK lock against disposable copies without running a compiler."""
import argparse
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('sdk', type=Path, help='Directory containing the 18 offline JARs')
    opts = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    gradle = shutil.which('gradle')
    if not gradle:
        raise SystemExit('Gradle is required')
    with tempfile.TemporaryDirectory(prefix='spw sdk check ') as temp:
        folder = Path(temp)
        for line in (root / 'scripts/offline-sdk.sha256').read_text('ascii').splitlines():
            name = line.split()[1]
            if Path(name).name != name or not name.endswith('.jar'):
                raise ValueError('Unexpected SDK filename')
            shutil.copyfile(opts.sdk / name, folder / name)
        # Empty ZIPs simulate a different compiler and an unrelated desktop module.
        for name in ('kotlin-compiler-embeddable-0.0.0.jar', 'other-desktop-1.13.0.jar'):
            with zipfile.ZipFile(folder / name, 'w'):
                pass
        init = folder / 'inspect.gradle'
        init.write_text("""
gradle.afterProject { project, state ->
    if (project != project.rootProject) return
    def files = ['saltKotlinCompiler','saltComposeCompiler','saltUiSdk'].collectMany {
        project.configurations.getByName(it).files as List
    }
    def names = files.collect { it.name }.toSet()
    if (names.size()!=18 || names.contains('kotlin-compiler-embeddable-0.0.0.jar') ||
            names.contains('other-desktop-1.13.0.jar')) throw new GradleException('Unexpected SDK selection')
}
""", encoding='utf-8')

        def run(expect, success):
            proc = subprocess.run([gradle, '--offline', '--no-daemon', '--console=plain', '--no-configuration-cache',
                                   '--init-script', str(init), '-PsaltUiDependencyDir=' + str(folder),
                                   'verifyOfflineSdk'], cwd=root, stdout=subprocess.PIPE,
                                  stderr=subprocess.STDOUT, encoding='utf-8', errors='replace', timeout=180)
            if (proc.returncode == 0) != success or expect not in proc.stdout:
                raise AssertionError(proc.stdout)
            print('PASS', expect)

        run('Verified 18 offline SDK JARs', True)
        compiler = folder / 'kotlin-compiler-embeddable-2.4.20.jar'
        with compiler.open('ab') as stream:
            stream.write(b'changed test copy')
        run('Offline SDK SHA-256 mismatch: ' + compiler.name, False)
        compiler.unlink()
        run('Missing offline SDK file: ' + compiler.name, False)


if __name__ == '__main__':
    main()
