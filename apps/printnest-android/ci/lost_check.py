#!/usr/bin/env python3
"""Finds results that are worked out and then dropped. Usage: lost_check.py BUILD_LOG

The compiler reports every "unused return value". Most of them are fine: add() tells whether something was added, and
nobody has to care. But when the result of copy() is dropped, a change never arrives. The design editor once lost every
change of size, colour and place that way, because the parameter of a function had the name of another function.
"""
import re
import sys
from collections import Counter

# These only work something out. Calling them without using the answer is always a mistake.
PURE = {
    'copy', 'invoke', 'plus', 'minus', 'map', 'mapNotNull', 'filter', 'filterNot', 'trim', 'replace', 'substring', 'coerceIn', 'coerceAtLeast', 'coerceAtMost',
    'sortedBy', 'sortedByDescending', 'distinctBy', 'toList', 'toSet', 'joinToString', 'at', 'numbered', 'moved', 'inStep', 'filled', 'remembered', 'fresh',
}
SEEN = re.compile(r"^w: (?:file://)?(\S+?\.kt):(\d+):\d+:? Unused return value of '([^']+)'", re.IGNORECASE)

found = {}
for line in open(sys.argv[1], encoding='utf-8', errors='replace'):
    hit = SEEN.match(line.strip())
    if hit:
        found[(hit[1].split('/apps/printnest-android/')[-1], int(hit[2]))] = hit[3]
if not found:
    sys.exit('LOST CHECK FAILED: the build log holds no answer of the compiler. Is -Xreturn-value-checker still on?')
print('Dropped on purpose:', ', '.join(f'{n} x {name}' for name, n in Counter(v for v in found.values() if v not in PURE).most_common()))
lost = sorted((place, name) for place, name in found.items() if name in PURE)
for (file, line), name in lost:
    print(f'LOST: {file}:{line} the result of {name}() goes nowhere')
if lost:
    sys.exit('LOST CHECK FAILED')
print(f'LOST CHECK PASSED, {len(found)} places looked at')
