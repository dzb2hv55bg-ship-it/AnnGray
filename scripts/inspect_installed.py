"""Read only the installed Android base APK. No install, data, or storage commands."""
import argparse
import json
from pathlib import Path
import re
import subprocess
import tempfile

def inspect(apk, tools):
    def run(program, *args):
        return subprocess.check_output([tools / program, *args, apk], text=True)
    identity = run('apksigner', 'verify', '--print-certs')
    hashes = set(re.findall(r'certificate SHA-256 digest: ([0-9a-f]{64})', identity, re.I))
    package = re.search(r"^package: name='ru\.momento\.app' versionCode='(\d+)'",
                        run('aapt', 'dump', 'badging'), re.M)
    if not package or len(hashes) != 1:
        raise ValueError('Expected ru.momento.app with exactly one signer')
    return int(package[1]), hashes.pop().lower()


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('tools', type=Path, help='Android SDK build-tools folder')
    choice = parser.add_mutually_exclusive_group(required=True)
    choice.add_argument('--serial')
    choice.add_argument('--apk', type=Path)
    args = parser.parse_args()
    with tempfile.TemporaryDirectory() as tmp:
        apk = args.apk
        if args.serial:
            adb = ['adb', '-s', args.serial]
            lines = subprocess.check_output(adb + ['shell', 'pm', 'path', 'ru.momento.app'], text=True).splitlines()
            base, = [line.removeprefix('package:') for line in lines if line.endswith('/base.apk')]
            apk = Path(tmp) / 'base.apk'
            subprocess.run(adb + ['pull', base, apk], check=True)
        version, signer = inspect(apk, args.tools)
    known = json.loads(Path(__file__).with_name('known_signers.json').read_text())
    print('versionCode', version)
    print('SHA-256', signer)
    print('Reference only:', known.get(signer, 'unknown signer'))
