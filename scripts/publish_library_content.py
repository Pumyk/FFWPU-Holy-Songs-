"""Build an Android-compatible content manifest from plain text and PDF files."""
import argparse
import hashlib
import json
import re
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ID = re.compile(r'[a-z0-9][a-z0-9_-]{0,95}')
PDF = re.compile(r'[A-Za-z0-9][A-Za-z0-9_.-]{0,119}\.pdf', re.I)
BASE = 'https://raw.githubusercontent.com/Pumyk/FFWPU-Holy-Songs-/main/'
RESERVED = {'mother-of-peace', 'way-of-tradition', 'exposition'}
MAX = 9007199254740991

def require(ok, message):
    if not ok:
        raise ValueError(message)

def records(values, limit, label):
    require(isinstance(values, list) and len(values) <= limit, f'Invalid {label} list')
    result = {}
    for row in values:
        ident = row.get('id') if isinstance(row, dict) else None
        require(isinstance(ident, str) and ID.fullmatch(ident) and ident not in result,
                f'Invalid or duplicate {label} ID: {ident!r}')
        result[ident] = row
    return result

def field(row, name, limit, required=False):
    value = row.get(name)
    require((value is None and not required) or (isinstance(value, str)
            and len(value.encode('utf-16-le')) // 2 <= limit and '\x00' not in value
            and (not required or value.strip())), f'Invalid {name} for {row.get("id")}')

def build(root, old):
    revision = old.get('revision', 1)
    require(type(old.get('version')) is int and old['version'] == 1, 'Expected manifest version 1')
    require(type(revision) is int and 1 <= revision <= MAX, 'Invalid manifest revision')
    songs = records(old['songs'], 1000, 'song')
    books = records(old['books'], 400, 'book')
    bundled = records(json.loads((root / 'native/app/src/main/assets/songs.json').read_text(encoding='utf-8')), 1000, 'bundled song')
    source = root / 'content/song-edits'
    prior = old.get('managedSongIds', [])
    require(isinstance(prior, list) and all(isinstance(i, str) and i in bundled for i in prior),
            'Invalid managedSongIds')
    managed = set(prior)
    for file in sorted(source.glob('*.txt')):
        ident = file.stem
        require(not file.is_symlink() and ident in bundled, f'{file.name}: choose an existing song ID')
        require(file.stat().st_size <= 250_000, f'{file.name}: lyric file too large')
        lyrics = file.read_text(encoding='utf-8-sig').strip()
        require(lyrics, f'{file.name}: lyrics are empty')
        baseline = bundled[ident].get('lyrics', '').strip()
        if lyrics == baseline:
            if ident in managed:
                songs.pop(ident, None)
                managed.remove(ident)
            continue
        songs[ident] = dict(songs.get(ident, bundled[ident]), lyrics=lyrics)
        managed.add(ident)
    paths = {}
    for ident, row in books.items():
        url = row.get('url')
        require(isinstance(url, str), f'{ident}: missing book URL')
        path = url.removeprefix(BASE)
        require(path.startswith('content/books/') and PDF.fullmatch(path.removeprefix('content/books/')),
                f'{ident}: invalid book path')
        require(path.lower() not in paths, f'Duplicate PDF path: {path}')
        paths[path.lower()] = ident

    found = set()
    folder = root / 'content/books'
    for file in sorted(folder.iterdir() if folder.is_dir() else []):
        if file.suffix.lower() != '.pdf':
            continue
        require(not file.is_symlink() and file.is_file() and PDF.fullmatch(file.name),
                f'Invalid PDF filename: {file.name} (use letters, digits or hyphens)')
        require(file.stat().st_size <= 20 * 1024 * 1024, f'{file.name}: PDF exceeds 20 MiB')
        data = file.read_bytes()
        require(b'%PDF-' in data[:1024] and data.rstrip().endswith(b'%%EOF'), f'{file.name}: not a complete PDF')
        path = file.relative_to(root).as_posix()
        require(path.lower() not in found, f'Duplicate PDF filename: {file.name}')
        found.add(path.lower())
        ident = paths.get(path.lower())
        if ident is None:
            stem = re.sub(r'[^a-z0-9]+', '-', file.stem.lower()).strip('-')
            require(stem and len(stem) <= 87, f'{file.name}: use a shorter PDF name')
            ident = 'book-' + stem
            require(ident not in books and ident not in RESERVED, f'Book ID collision for {file.name}; rename it')
        title = re.sub(r'[-_.]+', ' ', file.stem).strip()
        books[ident] = dict(books.get(ident, dict(id=ident, title=title)), url=path,
                            sha256=hashlib.sha256(data).hexdigest())

    missing = set(paths) - found
    require(not missing, 'Published PDF missing from content/books/: ' + ', '.join(sorted(missing)))
    for row in songs.values():
        for name, limit in [('title',240),('lyrics',60000),('number',32),('artist',240),('album',240),('category',96)]:
            field(row, name, limit, name in {'title','lyrics'})
    for ident, row in books.items():
        require(ident not in RESERVED, f'Built-in book ID is reserved: {ident}')
        for name, limit in [('title',240),('author',240),('note',1000),('url',2048)]:
            field(row, name, limit, name in {'title','url'})
    require(len(songs) <= 1000 and len(books) <= 400, 'Too many content entries')
    new = dict(old, songs=list(songs.values()), books=list(books.values()))
    if managed or prior:
        new['managedSongIds'] = sorted(managed)
    changed = new != old
    if changed:
        require(revision < MAX, 'Manifest revision exhausted')
        new.update(revision=revision + 1, updatedAt=datetime.now(timezone.utc).isoformat(timespec='seconds'))
    encoded = (json.dumps(new, ensure_ascii=False, indent=2) + '\n').encode('utf-8')
    require(len(encoded) <= 2 * 1024 * 1024, 'Manifest exceeds 2 MiB')
    return changed, encoded

def main():
    cli = argparse.ArgumentParser()
    cli.add_argument('--check',action='store_true',help='validate without writing')
    args = cli.parse_args()
    manifest = ROOT / 'content/manifest.json'
    try:
        changed, payload = build(ROOT, json.loads(manifest.read_text(encoding='utf-8')))
    except (ValueError, KeyError, TypeError, OSError) as err:
        raise SystemExit(f'Content check failed: {err}') from None
    if changed and not args.check:
        temp = manifest.with_suffix('.json.tmp')
        temp.write_bytes(payload)
        temp.replace(manifest)
    print('Content validated; ' + ('new revision needed.' if changed else 'already current.'))

if __name__ == '__main__':
    main()
