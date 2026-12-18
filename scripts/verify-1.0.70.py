#!/usr/bin/env python3
"""Read-only host check for the signed 10069 -> 10070 upgrade. No adb required."""
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path
from zipfile import ZipFile

PACKAGE = 'com.tmwrath.evokb'
REFERENCE = 'e1372a3e8236ca32398513619c2ca5a4e78a6330e849d25e37877fdbbd56e6b0'
CERT = '4e3b4ea83c19566c596d612d0e7c74f2f5eb5b6712664ccbaa6e01ffbe94e973'
PERMISSIONS = {'android.permission.RECORD_AUDIO', 'android.permission.VIBRATE',
               PACKAGE + '.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'}
ROOT = Path(__file__).resolve().parents[1]


def require(condition, reason):
    if not condition:
        raise SystemExit('FAIL: ' + reason)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def output(*args):
    return subprocess.check_output(args, text=True)


def identity(apk, code, name):
    badging = output('aapt', 'dump', 'badging', apk)
    require(badging.startswith(f"package: name='{PACKAGE}' versionCode='{code}' versionName='{name}'"),
            f'{apk}: unexpected package/version')
    perms = set(re.findall(r"^uses-permission[^:]*: name='([^']+)'", badging, re.M))
    require(perms == PERMISSIONS, f'{apk}: unexpected permissions {perms}')
    manifest = output('aapt', 'dump', 'xmltree', apk, 'AndroidManifest.xml')
    require('android.permission.INTERNET' not in manifest, 'INTERNET in packaged manifest')
    require('application-debuggable' not in badging, 'debuggable APK')
    require("sdkVersion:'24'" in badging and "targetSdkVersion:'35'" in badging, 'SDK levels changed')
    verify = output('apksigner', 'verify', '--verbose', '--print-certs', apk)
    require(re.findall(r'^Signer #\d+ certificate SHA-256 digest: (\w+)$', verify, re.M) == [CERT],
            f'{apk}: not the single accepted signer')
    output('zipalign', '-c', '4', apk)
    print(name, code, PACKAGE, 'cert', CERT, 'sha256', digest(apk.read_bytes()), 'bytes', apk.stat().st_size)
    print('  permissions:', ', '.join(sorted(perms)))


def assets(z):
    files = z.namelist()
    require(len(files) == len(set(files)), 'duplicate ZIP entries')
    require(z.testzip() is None, 'ZIP integrity')
    require(not any(n.startswith('lib/') for n in files), 'unexpected native library directory')
    # These two generated ART profiles may change with the program, not app-owned data.
    profiles = {'assets/dexopt/baseline.prof', 'assets/dexopt/baseline.profm'}
    return {n for n in files if n.startswith('assets/') and not n.endswith('/')} - profiles


def main(old, new):
    require(digest(old.read_bytes()) == REFERENCE, 'unrecognized reference archive')
    identity(old, 10069, '1.0.69')
    identity(new, 10070, '1.0.70')
    with ZipFile(old) as a, ZipFile(new) as b:
        source = ROOT / 'app/src/main'
        names = assets(a)
        require(names == assets(b) == {p.relative_to(source).as_posix() for p in (source / 'assets').rglob('*')
                                       if p.is_file()}, 'app-owned asset inventory changed')
        for n in sorted(names):
            require(a.read(n) == b.read(n) == (source / n).read_bytes(), 'asset mismatch: ' + n)
        manifest = json.loads(b.read('assets/voice/manifest.json'))
        require(manifest == json.loads((ROOT / 'scripts/voice/voice-assets.lock.json').read_bytes()), 'voice lock mismatch')
        for pin in manifest['files']:
            data = b.read('assets/voice/' + pin['path'])
            require(len(data) == pin['bytes'] and digest(data) == pin['sha256'], 'voice pin: ' + pin['path'])
        print(f"PASS: {len(names)} app-owned assets identical, including "
              f"{sum(n.startswith('assets/voice/') for n in names)} voice assets; {len(manifest['files'])} pins verified.")


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit(f'usage: {sys.argv[0]} ACCEPTED_10069.apk CANDIDATE_10070.apk')
    main(*map(Path, sys.argv[1:]))
