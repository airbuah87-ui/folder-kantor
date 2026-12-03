#!/usr/bin/env python3
"""Resolve AndroidX/Kotlin deps from Google Maven + Maven Central, Gradle-style:
for each module only the HIGHEST version seen wins (conflict resolution);
POMs of lower versions are never read. Downloads .aar/.jar + .pom into
manual-deps/<group>/<artifact>/<version>/ and writes manual-deps.txt with
one line per selected artifact.

Usage: python3 -u resolve_deps.py
"""
import os
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET
from collections import deque

GOOGLE = "https://dl.google.com/dl/android/maven2"
CENTRAL = "https://repo.maven.apache.org/maven2"
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "manual-deps")

DIRECT = [
    ("androidx.appcompat", "appcompat", "1.7.0", GOOGLE),
    ("androidx.core", "core-ktx", "1.13.1", GOOGLE),
    ("androidx.activity", "activity-ktx", "1.9.2", GOOGLE),
    # v5: profil bernama AndroidX WebKit kembali (isolasi per tab).
    ("androidx.webkit", "webkit", "1.12.1", GOOGLE),
]

SKIP_SCOPES = {"test", "provided", "system", "import"}


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "folder-kantor-poc/0.1"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def ver_key(v):
    """Sortable key for dotted versions like 1.13.1, 2.0.0-rc1."""
    parts = []
    for tok in re.split(r"[.\-]", v):
        if tok.isdigit():
            parts.append((0, int(tok), ""))
        else:
            parts.append((1, 0, tok))
    return parts


def norm_version(v):
    """'[2.2.0]' (exact range) -> '2.2.0'; ranges like '[1.0,2.0)' -> None."""
    v = v.strip()
    m = re.fullmatch(r"\[([^\],]+)\]", v)
    if m:
        return m.group(1)
    if "[" in v or "(" in v:
        return None
    return v


def parse_pom(data):
    root = ET.fromstring(data)
    ns = {"m": "http://maven.apache.org/POM/4.0.0"}

    def txt(el, name):
        e = el.find(f"m:{name}", ns)
        return e.text.strip() if e is not None and e.text else None

    packaging = txt(root, "packaging") or "jar"
    props = {}
    props_el = root.find("m:properties", ns)
    if props_el is not None:
        for p in props_el:
            props[p.tag.split("}", 1)[1]] = p.text or ""
    parent = root.find("m:parent", ns)
    parent_ver = txt(parent, "version") if parent is not None else None

    def subst(v):
        if v is None:
            return None
        v = v.strip()
        if v.startswith("${") and v.endswith("}"):
            return props.get(v[2:-1], parent_ver if v[2:-1] == "project.version" else v)
        return v

    deps = []
    deps_el = root.find("m:dependencies", ns)
    if deps_el is not None:
        for d in deps_el.findall("m:dependency", ns):
            g, a = txt(d, "groupId"), txt(d, "artifactId")
            v = norm_version(subst(txt(d, "version")) or "")
            scope = txt(d, "scope") or "compile"
            opt = txt(d, "optional") == "true"
            if not v:
                if g and a:
                    print(f"WARN: unresolvable version for {g}:{a} — skipped", file=sys.stderr)
                continue
            if g and a and scope not in SKIP_SCOPES and not opt:
                deps.append((g, a, v))
    return packaging, deps


def main():
    queue = deque(DIRECT)
    selected = {}   # (g, a) -> version (highest)
    processed = set()
    order = []
    while queue:
        g, a, v, base = queue.popleft()
        cur = selected.get((g, a))
        if cur is not None and ver_key(v) < ver_key(cur):
            continue  # a higher version already won; never read this POM
        if (g, a, v) in processed:
            continue
        if cur is None or ver_key(v) > ver_key(cur):
            selected[(g, a)] = v
        processed.add((g, a, v))

        pom_data = None
        used_base = base
        for b in (base, GOOGLE, CENTRAL):
            try:
                pom_data = fetch(
                    f"{b}/{g.replace('.', '/')}/{a}/{v}/{a}-{v}.pom"
                )
                used_base = b
                break
            except Exception:
                continue
        if pom_data is None:
            print(f"WARN: no POM for {g}:{a}:{v}", file=sys.stderr)
            continue
        d = os.path.join(OUT, g, a, v)
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, f"{a}-{v}.pom"), "wb") as f:
            f.write(pom_data)
        packaging, deps = parse_pom(pom_data)
        ext = "aar" if packaging == "aar" else "jar"
        dest = os.path.join(d, f"{a}-{v}.{ext}")
        if not os.path.exists(dest):
            try:
                data = fetch(
                    f"{used_base}/{g.replace('.', '/')}/{a}/{v}/{a}-{v}.{ext}"
                )
                with open(dest, "wb") as f:
                    f.write(data)
                print(f"OK  {g}:{a}:{v} ({ext}, {len(data)} bytes)")
            except Exception as e:
                print(f"WARN: no artifact {g}:{a}:{v}.{ext}: {e}", file=sys.stderr)
                continue
        else:
            print(f"have {g}:{a}:{v} ({ext})")
        order.append((g, a, v, ext))
        for dg, da, dv in deps:
            queue.append((dg, da, dv, used_base))

    # Keep only the selected (highest) version per module in the list.
    final = [(g, a, selected[(g, a)], ext) for (g, a, _v, ext) in order
             if selected.get((g, a)) == _v]
    # Dedupe (a module may appear twice if re-processed at same version).
    seen = set()
    final = [x for x in final if not (x in seen or seen.add(x))]
    print(f"\nResolved {len(final)} artifacts (highest version per module)")
    with open(os.path.join(HERE, "manual-deps.txt"), "w") as f:
        for g, a, v, ext in sorted(final):
            f.write(f"{g}:{a}:{v}:{ext}\n")
    for g, a, v, ext in sorted(final):
        print(f"  {g}:{a}:{v}:{ext}")


if __name__ == "__main__":
    main()
