"""Create a read-only exact-identifier reconciliation for prepared KPI/site CSVs."""
import argparse
import csv
import hashlib
import json
from collections import defaultdict
from pathlib import Path


def normalized(value):
    return (value or '').strip().casefold()


def spreadsheet_text(value):
    text = str(value)
    return "'" + text if text.lstrip().startswith(('=', '+', '-', '@')) else text


def checksum(path):
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(block)
    return digest.hexdigest()


def reconcile(site_path, kpi_paths, output):
    inventory = defaultdict(list)
    sites = defaultdict(set)
    with site_path.open(encoding='utf-8-sig', newline='') as stream:
        reader = csv.DictReader(stream)
        required = {'4G Cell Name', '4G Site Name'}
        if not required.issubset(reader.fieldnames or []):
            raise ValueError('Site file requires 4G Cell Name and 4G Site Name headers.')
        for row in reader:
            cell = (row.get('4G Cell Name') or '').strip()
            if cell:
                inventory[normalized(cell)].append(normalized(row.get('4G Site Name')))
                sites[normalized(row.get('4G Site Name'))].add(cell)
    results = []
    files = []
    for path in kpi_paths:
        cells = {}
        missing = 0
        with path.open(encoding='utf-8-sig', newline='') as stream:
            reader = csv.DictReader(stream)
            if not {'cell_name', 'Site'}.issubset(reader.fieldnames or []):
                raise ValueError(f'{path.name} requires cell_name and Site headers.')
            for row in reader:
                cell = (row.get('cell_name') or '').strip()
                if not cell:
                    missing += 1
                    continue
                identity = normalized(cell)
                item = cells.setdefault(identity, {'cell': cell, 'sites': set(), 'count': 0, 'missing_site_rows': 0})
                item['count'] += 1
                if row.get('Site', '').strip():
                    item['sites'].add(row['Site'].strip())
                else:
                    item['missing_site_rows'] += 1
        unresolved = []
        reasons = defaultdict(int)
        for key, item in cells.items():
            inventory_sites = inventory.get(key, [])
            source_sites = {normalized(site) for site in item['sites']}
            if not inventory_sites:
                reason = 'CELL_NOT_IN_INVENTORY'
            elif len(inventory_sites) > 1:
                reason = 'DUPLICATE_INVENTORY_CELL'
            elif item['missing_site_rows'] or not source_sites or not inventory_sites[0]:
                reason = 'SITE_NOT_PROVIDED'
            elif source_sites != {inventory_sites[0]}:
                reason = 'SITE_CONFLICT'
            else:
                continue
            reasons[reason] += 1
            unresolved.append((item, reason, inventory_sites))
        files.append({'file': path.name, 'sha256': checksum(path), 'distinct_cells': len(cells),
                      'matched_cells': len(cells) - len(unresolved), 'unmatched_cells': len(unresolved),
                      'unresolved_by_reason': dict(reasons), 'rows_missing_cell': missing})
        for item, reason, inventory_sites in sorted(unresolved, key=lambda x: normalized(x[0]['cell'])):
            context = set()
            for site in item['sites']:
                context.update(sites.get(normalized(site), set()))
            results.append({'source_file': path.name, 'unmatched_cell': item['cell'],
                            'source_sites': ' | '.join(sorted(item['sites'])), 'source_rows': item['count'],
                            'inventory_cells_at_same_site': ' | '.join(sorted(context)),
                            'inventory_sites_for_cell': ' | '.join(sorted(set(inventory_sites))), 'reason': reason,
                            'decision': 'UNRESOLVED - customer mapping required'})
    output.mkdir(parents=True, exist_ok=True)
    if (output / 'unmatched-cells.csv').exists() or (output / 'summary.json').exists():
        raise FileExistsError('Output files already exist; choose a new output directory.')
    with (output / 'unmatched-cells.csv').open('x', encoding='utf-8-sig', newline='') as stream:
        fields = ['source_file', 'unmatched_cell', 'source_sites', 'source_rows', 'inventory_cells_at_same_site', 'inventory_sites_for_cell', 'reason', 'decision']
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows({key: spreadsheet_text(value) if isinstance(value, str) else value
                          for key, value in row.items()} for row in results)
    summary = {'site_file': site_path.name, 'site_sha256': checksum(site_path), 'files': files,
               'method': 'trimmed, case-insensitive exact cell and site; duplicate inventory cells, missing sites and conflicts require review; no mapping inferred'}
    with (output / 'summary.json').open('x', encoding='utf-8') as stream:
        stream.write(json.dumps(summary, indent=2) + '\n')
    return summary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--sites', required=True, type=Path)
    parser.add_argument('--kpi', required=True, nargs='+', type=Path)
    parser.add_argument('--output', required=True, type=Path)
    args = parser.parse_args()
    summary = reconcile(args.sites, args.kpi, args.output)
    for item in summary['files']:
        print(f"{item['file']}: {item['matched_cells']}/{item['distinct_cells']} exact matches; {item['unmatched_cells']} unresolved")


if __name__ == '__main__':
    main()
