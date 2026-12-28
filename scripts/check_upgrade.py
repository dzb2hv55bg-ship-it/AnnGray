"""Fail closed for direct Android updates signed with the original certificate."""
import argparse
import re
import subprocess
from pathlib import Path


def check(badging, certificates, expected, previous):
    package = re.search(r"^package: name='([^']+)' versionCode='(\d+)'", badging, re.M)
    if not package or package[1] != 'ru.momento.app':
        raise ValueError('Unexpected application ID')
    if previous < 1 or int(package[2]) <= previous:
        raise ValueError('versionCode must exceed the installed version')
    expected = expected.strip().lower().replace(':', '')
    if not re.fullmatch('[a-f0-9]{64}', expected):
        raise ValueError('Missing or invalid trusted signing certificate fingerprint')
    signers = re.findall(r'^.*?certificate SHA-256 digest:\s*([0-9a-f]{64})\s*$', certificates, re.M | re.I)
    if {s.lower() for s in signers} != {expected}:
        raise ValueError('Signing identity mismatch. Do not uninstall or clear storage.')
    return int(package[2])


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('apk', type=Path)
    parser.add_argument('tools', type=Path)
    parser.add_argument('expected')
    parser.add_argument('previous', type=int)
    args = parser.parse_args()
    def run(tool, *options):
        return subprocess.check_output([args.tools / tool, *options, args.apk], text=True)
    identity = run('apksigner', 'verify', '--print-certs')
    version = check(run('aapt', 'dump', 'badging'), identity, args.expected, args.previous)
    print(f'Verified direct update identity and versionCode {version}')
