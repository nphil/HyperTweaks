#!/usr/bin/env python3
"""HyperTweaks hook lookup aid (not the registry).

  scan_hooks.py lookup KEY [KEY...]   key -> hook rule classes, loader file, target package
  scan_hooks.py generate              write app/src/main/assets/hypertweaks/hook_keys.json
  scan_hooks.py check                 fail when hook_keys.json is out of date

hook_keys.json lists every preference key the hook code reads, split by type, and the
boolean keys whose hook-side default is ON when the key is absent. The app uses it so
that "hidden means off" can write an explicit off value for exactly those keys.
Keys are written without the "prefs_key_" prefix.
"""
import json
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
HOOK_SRC = os.path.join(ROOT, "library", "libhook", "src", "main", "java")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "hypertweaks", "hook_keys.json")
PREFIX = "prefs_key_"

READ_BOOL = ("getBoolean", "isFeatureEnabled", "readBoolean", "readBit")
READ_OTHER = ("getInt", "getString", "getStringAsInt", "getStringSet", "getLong", "getFloat", "readInt")
# Helpers whose first argument is the snapshot being read and the second the key.
SNAPSHOT_READERS = ("readBoolean", "readBit", "readInt")
# Files whose getBoolean/getInt/getString calls read Bundles and Settings.Global, never preferences (B6 gestures link).
NOT_PREFERENCE_READS = ("gestures/IconSync.java", "gestures/MiuiHomeSide.java", "gestures/InstantTransition.java")


def source_files():
    for base, _, names in os.walk(HOOK_SRC):
        for n in sorted(names):
            if n.endswith((".java", ".kt")):
                yield os.path.join(base, n)


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


def code(path):
    """Source text without whole-line comments (commented-out reads must not count)."""
    lines = []
    for line in read(path).splitlines():
        t = line.lstrip()
        lines.append("" if t.startswith(("//", "*", "/*")) else line)
    return "\n".join(lines)


def strip(key):
    return key[len(PREFIX):] if key.startswith(PREFIX) else key


def constants(files):
    table = {}
    pat = re.compile(r'(?:String|val)\s+([A-Z][A-Z0-9_]*)\s*(?::\s*String)?\s*=\s*"([^"\\]+)"')
    for path in files:
        for m in pat.finditer(read(path)):
            table.setdefault(m.group(1), m.group(2))
    return table


def balanced(text, start):
    """Return the text between the parenthesis at text[start] and its match."""
    depth = 0
    i = start
    in_str = False
    while i < len(text):
        c = text[i]
        if in_str:
            if c == "\\":
                i += 1
            elif c == '"':
                in_str = False
        elif c == '"':
            in_str = True
        elif c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return text[start + 1:i]
        i += 1
    return None


def split_args(args):
    out, depth, cur, in_str, i = [], 0, [], False, 0
    while i < len(args):
        c = args[i]
        if in_str:
            cur.append(c)
            if c == "\\":
                i += 1
                cur.append(args[i])
            elif c == '"':
                in_str = False
        elif c == '"':
            in_str = True
            cur.append(c)
        elif c in "([{<" and c != "<":
            depth += 1
            cur.append(c)
        elif c in ")]}":
            depth -= 1
            cur.append(c)
        elif c == "," and depth == 0:
            out.append("".join(cur).strip())
            cur = []
        else:
            cur.append(c)
        i += 1
    if cur:
        out.append("".join(cur).strip())
    return out


def is_pref_key(key):
    # System properties ("debug.hypertweaks.x") and templates ("debug_mode_$pkg") are not preferences.
    return "." not in key and "$" not in key


def resolve_key(arg, consts):
    arg = arg.strip()
    m = re.fullmatch(r'"([^"\\]+)"', arg)
    if m:
        return strip(m.group(1)) if is_pref_key(m.group(1)) else None
    m = re.fullmatch(r'(?:[A-Za-z_][A-Za-z0-9_]*\.)*([A-Z][A-Z0-9_]*)', arg)
    if m and m.group(1) in consts:
        value = consts[m.group(1)]
        return strip(value) if is_pref_key(value) else None
    return None


def scan_reads(files, consts):
    booleans, other, default_on = set(), set(), set()
    call = re.compile(r'\b(' + "|".join(READ_BOOL + READ_OTHER) + r')\(')
    for path in files:
        if path.replace(os.sep, "/").endswith(NOT_PREFERENCE_READS):
            continue
        text = code(path)
        for m in call.finditer(text):
            name = m.group(1)
            args = balanced(text, m.end() - 1)
            if args is None:
                continue
            parts = split_args(args)
            if name in SNAPSHOT_READERS:
                parts = parts[1:]
            if not parts:
                continue
            key = resolve_key(parts[0], consts)
            if key is None:
                continue
            if name in READ_BOOL:
                booleans.add(key)
                if len(parts) > 1 and parts[1] == "true":
                    default_on.add(key)
            else:
                other.add(key)
        # ReturnConstant(key, value) is enabled while its key is absent (default true).
        for m in re.finditer(r'new ReturnConstant\(', text):
            args = balanced(text, m.end() - 1)
            parts = split_args(args or "")
            key = resolve_key(parts[0], consts) if parts else None
            if key:
                booleans.add(key)
                default_on.add(key)
    return booleans, other, default_on


def build_index():
    files = list(source_files())
    consts = constants(files)
    booleans, other, default_on = scan_reads(files, consts)
    other -= booleans
    return {
        "generatedBy": "tools/hypertweaks/scan_hooks.py generate",
        "booleans": sorted(booleans),
        "other": sorted(other),
        "defaultOn": sorted(default_on),
    }


def class_index(files):
    """simple class name -> list of fully qualified names under rules/ and appbase/."""
    idx = {}
    for path in files:
        rel = os.path.relpath(path, HOOK_SRC)
        text = read(path)
        pkg = re.search(r'^package\s+([\w.]+)', text, re.M)
        if not pkg:
            continue
        base = os.path.splitext(os.path.basename(path))[0]
        for m in re.finditer(r'^\s*(?:public\s+|internal\s+|final\s+|abstract\s+|open\s+)*(?:class|object)\s+(\w+)', text, re.M):
            idx.setdefault(m.group(1), []).append(pkg.group(1) + "." + m.group(1))
        if base not in idx:
            idx.setdefault(base, []).append(pkg.group(1) + "." + base)
    return idx


def lookup(keys):
    files = list(source_files())
    consts = constants(files)
    idx = class_index(files)
    result = {k: [] for k in keys}
    for path in files:
        text = read(path)
        if "initHook(" not in text:
            continue
        hb = re.search(r'@HookBase\(([^)]*)\)', text)
        annotation = re.sub(r'\s+', ' ', hb.group(1)).strip() if hb else ""
        imports = {}
        for m in re.finditer(r'^import\s+([\w.]+)\.(\w+)\s*;?', text, re.M):
            imports[m.group(2)] = m.group(1) + "." + m.group(2)
        for m in re.finditer(r'\binitHook\(', text):
            args = balanced(text, m.end() - 1)
            if args is None:
                continue
            parts = split_args(args)
            if len(parts) < 2:
                continue
            first = re.sub(r'^new\s+', '', parts[0])
            first = re.sub(r'\(\s*\)$', '', first)
            first = re.sub(r'\.INSTANCE$', '', first)
            simple = first.split(".")[-1]
            if first.startswith("com."):
                fqn = first
            elif simple in imports:
                fqn = imports[simple]
            else:
                cands = idx.get(simple, [])
                fqn = cands[0] if len(cands) == 1 else (",".join(cands) or simple)
            cond = " ".join(parts[1:])
            for lit in re.findall(r'"([^"\\]+)"', cond):
                if strip(lit) in result:
                    result[strip(lit)].append({
                        "class": fqn,
                        "loader": os.path.relpath(path, HOOK_SRC).replace(os.sep, "/"),
                        "hookBase": annotation,
                    })
    return result


def main(argv):
    if len(argv) >= 2 and argv[1] == "lookup":
        print(json.dumps(lookup(argv[2:]), indent=2))
    elif len(argv) == 2 and argv[1] in ("generate", "check"):
        text = json.dumps(build_index(), indent=1) + "\n"
        if argv[1] == "generate":
            os.makedirs(os.path.dirname(OUT), exist_ok=True)
            with open(OUT, "w", encoding="utf-8") as f:
                f.write(text)
            print("wrote", OUT)
        else:
            current = read(OUT) if os.path.exists(OUT) else ""
            if current != text:
                print("hook_keys.json is out of date: run tools/hypertweaks/scan_hooks.py generate")
                return 1
            print("hook_keys.json is up to date")
    else:
        print(__doc__)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
