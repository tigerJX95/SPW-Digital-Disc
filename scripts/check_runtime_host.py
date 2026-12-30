"""Probe the installed plugin's binding logic against a trusted local SPW archive."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parent.parent


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('plugin', type=Path)
    parser.add_argument('host', type=Path)
    args = parser.parse_args()
    host = args.host.resolve(strict=True)
    java_home = os.environ.get('JAVA_HOME')
    java = Path(java_home, 'bin') if java_home else Path(shutil.which('javac') or 'javac').resolve().parent
    with tempfile.TemporaryDirectory(prefix='spw-bindings-') as d:
        # Only the plugin namespace enters the probe. No extraction to arbitrary paths.
        jar = Path(d, 'plugin.jar')
        with ZipFile(args.plugin) as source, ZipFile(jar, 'w') as out:
            for entry in source.infolist():
                if entry.filename.startswith('classes/io/github/tigerjx95/spwcdprobe/') and entry.filename.endswith('.class'):
                    out.writestr(entry.filename.removeprefix('classes/'), source.read(entry))
        cp = os.pathsep.join([d, str(jar), str(host)])
        subprocess.run([str(java / 'javac'), '-proc:none', '--release', '21', '-encoding', 'UTF-8',
                        '-cp', cp, '-d', d, str(ROOT / 'tests/RuntimeHostCheck.java')], cwd=d, check=True)
        subprocess.run([str(java / 'java'), '-Djava.awt.headless=true', '-cp', cp,
                        'io.github.tigerjx95.spwcdprobe.RuntimeHostCheck'], cwd=d, check=True)


if __name__ == '__main__':
    main()
