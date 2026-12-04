"""Publish an immutable APK, corresponding GPL sources and app update manifest.

Uses the maintainer's existing gh login. No publishing credentials enter the APK.
Run with --dry-run first; Android SDK/JDK tools must already be installed.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import zipfile

REPO = 'zhuangyongzheng123-web/My-wallet'
LEGACY_REPO = 'zhuangyongzheng123-web/My-wallet-releases'
CERTIFICATE = '6ddfa89fdeda0b1edc6e7d27a2ec257b6b9f1f7716ef2e10f5c9b363901217fb'


def command(args):
    return subprocess.check_output([str(arg) for arg in args], encoding='utf-8', errors='replace')


def api(path, payload):
    return json.loads(subprocess.check_output(['gh', 'api', '--method', 'POST', path, '--input', '-'],
                                              input=json.dumps(payload).encode('utf-8')))


def sha256(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--apk', required=True, type=Path)
    parser.add_argument('--source', required=True, type=Path)
    parser.add_argument('--notes', required=True, type=Path, help='Plain-language release notes; also shown in the app.')
    parser.add_argument('--source-commit', required=True, help='Full commit of the development repository.')
    parser.add_argument('--legacy-bridge', action='store_true', help='Publish the migration update to the legacy repository, keeping its canonical URLs.')
    parser.add_argument('--sdk', type=Path, default=os.environ.get('ANDROID_HOME'))
    parser.add_argument('--build-tools', default='36.0.0')
    parser.add_argument('--dry-run', action='store_true')
    args = parser.parse_args()
    if not args.sdk:
        parser.error('Set ANDROID_HOME or supply --sdk')
    apk, source, notes_path = (p.resolve(strict=True) for p in (args.apk, args.source, args.notes))
    notes = notes_path.read_text(encoding='utf-8').strip()
    assert 0 < len(notes) <= 16000, 'Notes must contain 1..16000 characters'
    assert re.fullmatch(r'[a-f0-9]{40}', args.source_commit), 'Expected full source commit'
    tools = args.sdk / 'build-tools' / args.build_tools
    suffix = '.exe' if os.name == 'nt' else ''
    java = Path(os.environ['JAVA_HOME']) / 'bin' / ('java' + suffix) if 'JAVA_HOME' in os.environ else 'java'
    badging = command([tools / ('aapt' + suffix), 'dump', 'badging', apk])
    package = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging)
    assert package and package[1] == 'net.ankio.ledger', 'Wrong application package'
    code, version = int(package[2]), package[3]
    assert re.fullmatch(r'[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}', version), 'Stable version required'
    assert 0 < code <= 2147483647, 'Invalid version code'
    assert 'application-debuggable' not in badging, 'Publish a release build'
    assert "native-code: 'arm64-v8a'" in badging and "'x86_64'" not in badging, 'ARM64 APK required'
    min_sdk = int(re.search(r"sdkVersion:'(\d+)'", badging)[1])
    assert min_sdk >= 30, 'Unexpected Android minimum'
    signature = command([java, '-jar', tools / 'lib/apksigner.jar', 'verify', '--print-certs', apk])
    assert f'certificate SHA-256 digest: {CERTIFICATE}' in signature, 'Publishing certificate mismatch'
    assert apk.name == f'My-wallet-{version}-arm64-v8a.apk', 'Unexpected APK filename'
    assert source.name == f'My-wallet-{version}-source.zip', 'Unexpected source filename'
    with zipfile.ZipFile(source) as archive:
        names = archive.namelist()
        assert len(names) == len(set(names)) and all(not name.startswith('/') and '..' not in name.split('/') and '\\' not in name for name in names)
        manifest = json.loads(archive.read('SOURCE-MANIFEST.json'))
        assert set(names) == {item['path'] for item in manifest} | {'SOURCE-MANIFEST.json'}, 'Unexpected source archive content'
        for item in manifest:
            data = archive.read(item['path'])
            assert len(data) == item['bytes'] and hashlib.sha256(data).hexdigest() == item['sha256'], 'Source manifest mismatch'
        config = archive.read('app/build.gradle.kts').decode('utf-8')
        assert re.search(rf'versionCode\s*=\s*{code}\b', config), 'Source version code mismatch'
        assert re.search(rf'versionName\s*=\s*"{re.escape(version)}"', config), 'Source version mismatch'
        assert hashlib.sha256(archive.read('LICENSE')).hexdigest() == 'c7a7e34f4d1989d6ece859e33c2b484d6f09805f15997f8c799c6619437ec0d4'
    repo = LEGACY_REPO if args.legacy_bridge else REPO
    if args.legacy_bridge:
        assert (version, code) == ('1.0.4', 125), 'Only the 1.0.4 migration bridge belongs in the legacy repository'
    output = apk.parent / 'legacy-update' if args.legacy_bridge else apk.parent
    output.mkdir(parents=True, exist_ok=True)
    metadata = dict(schemaVersion=1, packageName=package[1], versionName=version, versionCode=code,
                    minSdk=min_sdk, abi='arm64-v8a', bytes=apk.stat().st_size, sha256=sha256(apk),
                    apkUrl=f'https://github.com/{repo}/releases/download/v{version}/{apk.name}',
                    notes=notes, sourceCommit=args.source_commit)
    latest = output / 'latest.json'
    latest.write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    checksums = output / 'SHA256SUMS.txt'
    checksums.write_text(''.join(f'{sha256(p)}  {p.name}\n' for p in (apk, source, latest)), encoding='utf-8')
    assets = (apk, source, latest, checksums)
    print(f'Verified My wallet {version} / {code}; signed release ARM64, source hashes and GPL license checked.')
    if args.dry_run:
        print('Dry run: metadata prepared; nothing uploaded.')
        return
    tag = f'v{version}'
    existing = subprocess.run(['gh', 'release', 'view', tag, '--repo', repo], capture_output=True)
    assert existing.returncode != 0, 'Release already exists; do not replace published update files'
    repository = json.loads(command(['gh', 'api', f'repos/{repo}']))
    branch = repository['default_branch']
    revision = json.loads(command(['gh', 'api', f'repos/{repo}/git/ref/heads/{branch}']))['object']['sha']
    tag_ref = subprocess.run(['gh', 'api', f'repos/{repo}/git/ref/tags/{tag}'], capture_output=True)
    if tag_ref.returncode != 0:
        api(f'repos/{repo}/git/refs', {'ref': f'refs/tags/{tag}', 'sha': revision})
    # Create a complete draft, then compare GitHub's digests before making it latest.
    command(['gh', 'release', 'create', tag, *assets, '--repo', repo, '--draft', '--verify-tag', '--title', f'My wallet {version}', '--notes-file', notes_path])
    release = json.loads(command(['gh', 'release', 'view', tag, '--repo', repo, '--json', 'assets,isDraft,databaseId']))
    assert release['isDraft'] and {asset['name'] for asset in release['assets']} == {p.name for p in assets}
    for asset in release['assets']:
        path = next(path for path in assets if path.name == asset['name'])
        assert asset['size'] == path.stat().st_size and asset['digest'] == 'sha256:' + sha256(path), 'Remote artifact mismatch; draft left unpublished'
    result = json.loads(subprocess.check_output(['gh', 'api', '--method', 'PATCH',
                        f'repos/{repo}/releases/{release["databaseId"]}', '--input', '-'],
                        input=json.dumps({'draft': False, 'make_latest': 'true'}).encode('utf-8')))
    assert not result['draft'] and result['tag_name'] == tag, 'Publication not confirmed'
    print(f'Published: https://github.com/{repo}/releases/tag/{tag}')


if __name__ == '__main__':
    main()
