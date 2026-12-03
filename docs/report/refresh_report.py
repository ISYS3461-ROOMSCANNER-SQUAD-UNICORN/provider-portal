# Re-embeds the current slice files into docs/design-report-draft.md.
# Usage: python3 refresh_report.py <repo-root>
import re, sys, os
root = sys.argv[1]
draft = os.path.join(root, 'docs/design-report-draft.md')
MAP = {
 '### 3.3 ': 's1-data.md', '### 3.4 ': 's2-data.md', '### 3.5 ': 's3-data.md',
 '### 3.6 ': 's4-data.md', '### 3.7 ': 's5-data.md',
 '### 5.1 ': 's1-walkthrough.md', '### 5.2 ': 's2-walkthrough.md', '### 5.3 ': 's3-walkthrough.md',
 '### 5.4 ': 's4-walkthrough.md', '### 5.5 ': 's5-walkthrough.md',
 '### 6.1 ': 'quality-maintainability.md', '### 6.2 ': 'quality-extensibility.md',
 '### 6.3 ': 'quality-resilience.md', '### 6.4 ': 'quality-scalability.md',
 '### 6.5 ': 'quality-security.md', '### 6.6 ': 'quality-performance.md',
}
REPORT_FILES = set(os.listdir(os.path.join(root, 'docs/report')))

def convert(src):
    lines = open(src).read().rstrip('\n').split('\n')
    if lines and lines[0].startswith('# '):
        lines = lines[1:]
    out = []
    fence = False
    for l in lines:
        if l.startswith('```'):
            fence = not fence
        if not fence and re.match(r'#{2,4} ', l):
            l = '##' + l          # ## -> ####, ### -> #####
        out.append(l)
    body = '\n'.join(out).strip('\n')
    body = body.replace('](../', '](')
    body = body.replace('](./', '](')
    # same-folder links like (s4-data.md) -> (report/s4-data.md)
    body = re.sub(r'\]\(([^)/#:]+\.md)([^)]*)\)',
                  lambda m: '](report/%s%s)' % (m.group(1), m.group(2)) if m.group(1) in REPORT_FILES else m.group(0), body)
    return body

text = open(draft).read().split('\n')
for prefix, fname in MAP.items():
    i = next(k for k, l in enumerate(text) if l.startswith(prefix))
    j = next((k for k in range(i + 1, len(text)) if text[k].startswith('## ') or text[k].startswith('### ')), len(text))
    keep = [text[i], '']
    # keep the "*Written by ...*" line if present
    for k in range(i + 1, min(i + 4, j)):
        if text[k].startswith('*Written by'):
            keep += [text[k], '']
            break
    new = keep + convert(os.path.join(root, 'docs/report', fname)).split('\n') + ['']
    text = text[:i] + new + text[j:]
open(draft, 'w').write('\n'.join(text))
print('refreshed', len(MAP), 'sections')
