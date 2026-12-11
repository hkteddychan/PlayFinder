#!/usr/bin/env python3
"""Play Finder Data mirror — fetch all 6 open-data datasets, compact + save.
Run by GitHub Actions every 15 min; commits only changed files.

Writes are atomic (temp file in the same directory, fsync, os.replace) so
an interrupted run can never leave a half-written data/*.json behind: each
file is either the previous complete version or the new complete version.
"""
import gzip
import json
import os
import time
import urllib.request
from datetime import datetime, timedelta, timezone

BASE = 'https://data.smartplay.lcsd.gov.hk/rest/cms/api/v1/publ/contents/open-data'
DATASETS = ['badminton', 'basketball', 'volleyball', 'tennis', 'turf-soccer-pitch', 'activity-prog']
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'data')
os.makedirs(OUT, exist_ok=True)
HTTP_TIMEOUT = 120
ATTEMPTS = 3
RETRY_DELAY = 5


def fetch(name):
    """Fetch one dataset with a hard timeout; return the decoded record list."""
    url = f'{BASE}/{name}/file'
    req = urllib.request.Request(
        url,
        headers={'User-Agent': 'Mozilla/5.0 PlayFinder-Data-Mirror',
                 'Accept-Encoding': 'gzip'},
    )
    with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as r:
        raw = r.read()
        # urllib does not decompress on its own: asking for gzip without
        # handling it would hand compressed bytes to the JSON decoder.
        if r.headers.get('Content-Encoding', '').lower() == 'gzip':
            raw = gzip.decompress(raw)
    data = json.loads(raw.decode('utf-8'))
    if not isinstance(data, list):
        raise ValueError(f'{name}: expected a JSON list, got {type(data).__name__}')
    return data


def atomic_write(path, payload):
    """Write payload to path atomically: temp file, fsync, os.replace."""
    tmp = path + '.tmp'
    try:
        with open(tmp, 'wb') as f:
            f.write(payload)
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp, path)
    except BaseException:
        try:
            os.unlink(tmp)
        except OSError:
            pass
        raise


def main():
    total = 0
    failed = []
    succeeded = []
    dataset_records = {}
    for ds in DATASETS:
        for attempt in range(ATTEMPTS):
            try:
                data = fetch(ds)
                payload = json.dumps(
                    data, ensure_ascii=False, separators=(',', ':')
                ).encode('utf-8')
                atomic_write(os.path.join(OUT, f'{ds}.json'), payload)
                n = len(data)
                total += n
                succeeded.append(ds)
                dataset_records[ds] = n
                print(f'✅ {ds}: {n} records, {len(payload)/1024:.0f} KB')
                break
            except Exception as e:
                print(f'⚠️  {ds} attempt {attempt+1}: {e}')
                if attempt + 1 < ATTEMPTS:
                    time.sleep(RETRY_DELAY)
        else:
            failed.append(ds)
            print(f'❌ {ds}: failed all attempts')

    now_utc = datetime.now(timezone.utc)
    meta = {
        'generated_utc': now_utc.isoformat(),
        # Same instant in Hong Kong time, matching the worker-written
        # meta.json shape so consumers see one format from either writer.
        'generated_hk': now_utc.astimezone(
            timezone(timedelta(hours=8))).strftime('%Y-%m-%d %H:%M'),
        'source': BASE,
        'datasets': DATASETS,
        'total_records': total,
        'dataset_records': dataset_records,
        'succeeded_datasets': succeeded,
        'failed_datasets': failed,
        'success_count': len(succeeded),
        'failure_count': len(failed),
    }
    atomic_write(
        os.path.join(OUT, 'meta.json'),
        json.dumps(meta, ensure_ascii=False, indent=1).encode('utf-8'),
    )
    print(f'\n📦 Total: {total} records → {OUT}/')
    if failed:
        print(f'⚠️  Failed datasets (previous files kept): {", ".join(failed)}')


if __name__ == '__main__':
    main()
