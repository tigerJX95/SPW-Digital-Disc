#!/usr/bin/env python3
"""Reject mixed Alpha profiles and verify known host-specific artwork chains."""
from copy import deepcopy
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / 'scripts'))
from verify_host import verify


def main(archive):
    profiles = json.loads((ROOT / 'scripts/host_builds.json').read_text(encoding='utf-8'))
    result = verify(archive, profiles)
    if result['cover_layer'] is None:
        raise ValueError('Specify an Alpha archive for this test')
    current = next(p for p in profiles if p['host_sha256'] == result['host_sha256'])
    others = [p for p in profiles if p['version'] == current['version']
              and p['host_sha256'] != current['host_sha256']]
    if not others:
        raise ValueError('A second Alpha profile is required')

    def reject(candidates, reason):
        try:
            verify(archive, candidates)
        except (ValueError, KeyError):
            print('PASS rejected', reason)
            return
        raise AssertionError('Accepted ' + reason)

    reject([current, current], 'duplicate host profile')
    for other in others:
        for role in ('reader', 'recorder', 'painter'):
            wrong = deepcopy(current)
            wrong['cover_layer'][role] = other['cover_layer'][role]
            reject([wrong], 'foreign ' + role)
        for field in ('surface_sha256', 'screen_sha256'):
            reject([{**current, field: other[field]}], 'foreign ' + field)
    print('PASS', result['build'], 'positive and mixed-profile checks')


if __name__ == '__main__':
    if len(sys.argv) != 2:
        raise SystemExit('Usage: python tests/test_alpha_profiles.py <SPW Alpha archive>')
    main(Path(sys.argv[1]))
