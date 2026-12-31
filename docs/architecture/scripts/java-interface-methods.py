#!/usr/bin/env python3
# ── Header ────────────────────────────────────────────────────────────
# Description: Prints the methods of one Java interface, one "return-type name(parameter-types)" line each.
# Usage: python3 java-interface-methods.py <Interface.java>
# Uses: python3 (standard library only).
# Env: None.
# Input: the source file of one Java interface.
# Outputs: one line per method on stdout.
# Returns: 0; non-zero when the file cannot be read, holds no interface or holds a method it cannot read.
# ──────────────────────────────────────────────────────────────────────
import re
import sys


def split_top(text):
    """Splits a parameter list on the commas that are outside generic brackets."""
    parts, depth, current = [], 0, ''
    for ch in text:
        depth += {'<': 1, '>': -1}.get(ch, 0)
        if ch == ',' and depth == 0:
            parts.append(current)
            current = ''
        else:
            current += ch
    return [p.strip() for p in parts + [current] if p.strip()]


with open(sys.argv[1], encoding='utf-8') as source_file:
    src = source_file.read()
src = re.sub(r'//[^\n]*|/\*.*?\*/', '', src, flags=re.S)
src = re.sub(r'@(?!interface)[\w.]+(\([^()]*\))?', '', src)
body = src[src.index('{', src.index(' interface ')) + 1:src.rindex('}')]
while re.search(r'\{[^{}]*\}', body):
    body = re.sub(r'\{[^{}]*\}', ';', body)
for chunk in body.split(';'):
    declaration = ' '.join(chunk.split())
    nested_type = re.match(r'(?:(?:public|static|sealed|non-sealed) )*(?:record|class|enum|interface) ', declaration)
    if '(' not in declaration or '=' in declaration or nested_type:
        continue
    match = re.match(r'(?:(?:public|default|static|abstract) )*(?:<(?:[^<>]|<[^<>]*>)*> )?(.+?) (\w+) ?\((.*)\)(?: throws [\w.<>, ]+)?$', declaration)
    if not match:
        sys.exit(f'{sys.argv[1]}: unreadable method: {declaration}')
    returns, name, params = match.groups()
    types = [p.rsplit(' ', 1)[0] for p in split_top(params)]
    print(f"{returns} {name}({', '.join(types)})")
