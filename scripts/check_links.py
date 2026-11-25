import os
import re
import sys

root = '.'
bad = []
files = []
for dirpath, dirnames, filenames in os.walk(root):
    dirnames[:] = [d for d in dirnames if d not in ('.git', '.ref', 'node_modules', '.tmp')]
    for name in filenames:
        if name.endswith('.md'):
            files.append(os.path.join(dirpath, name))

pattern = re.compile(r'\[([^\]]*)\]\(([^)\s]+)\)')
for path in files:
    with open(path, encoding='utf-8') as fh:
        text = fh.read()
    for match in pattern.finditer(text):
        link = match.group(2)
        if link.startswith(('http://', 'https://', 'mailto:', '#')):
            continue
        target = link.split('#')[0]
        if not target:
            continue
        if target.startswith('/'):
            continue
        full = os.path.normpath(os.path.join(os.path.dirname(path), target))
        if not os.path.exists(full):
            bad.append((path, link))

print('files', len(files), 'bad', len(bad))
for path, link in bad[:40]:
    print(path, '->', link)
sys.exit(1 if bad else 0)
