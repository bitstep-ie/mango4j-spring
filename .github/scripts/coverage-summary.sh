#!/usr/bin/env bash
# Prints a markdown table of line coverage per module from the JaCoCo reports (target/site/jacoco/jacoco.xml).
# Used for the job summary in CI: .github/scripts/coverage-summary.sh >> "$GITHUB_STEP_SUMMARY"
set -euo pipefail
cd "$(dirname "$0")/../.."
python3 - <<'PY'
import glob, xml.etree.ElementTree as ET
rows, tm, tc = [], 0, 0
for f in sorted(glob.glob('*/target/site/jacoco/jacoco.xml')):
    for c in ET.parse(f).getroot().findall('counter'):
        if c.get('type') == 'LINE':
            m, cv = int(c.get('missed')), int(c.get('covered'))
            tm += m; tc += cv
            rows.append((f.split('/')[0], cv, m + cv))
print('## Code coverage (lines)\n')
if not rows:
    print('No JaCoCo reports found.')
else:
    print('| Module | Covered | Lines | Coverage |\n|---|---:|---:|---:|')
    for n, cv, t in rows:
        print(f'| `{n}` | {cv} | {t} | {cv / t * 100:.1f}% |')
    print(f'| **Total** | **{tc}** | **{tm + tc}** | **{tc / (tm + tc) * 100:.1f}%** |')
PY
