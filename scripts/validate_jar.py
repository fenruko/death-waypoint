#!/usr/bin/env python3
"""Validate a built Death Waypoint jar.

Checks that fabric.mod.json is valid and fully expanded, that every
declared entrypoint class is actually present in the jar, and that the
expected resources ship along. Exits non-zero (with messages) on failure.
"""
import json
import sys
import zipfile
from pathlib import Path


def fail(msg):
    print(f"VALIDATION FAILED: {msg}")


def main():
    if len(sys.argv) < 2:
        print("usage: validate_jar.py <jar-or-dir> [...]")
        return 2

    jars = []
    for arg in sys.argv[1:]:
        p = Path(arg)
        if p.is_dir():
            jars.extend(p.glob("*.jar"))
        elif p.is_file():
            jars.append(p)
    jars = [j for j in jars if "-sources" not in j.name]
    if not jars:
        fail("no (non-sources) jar found")
        return 1

    ok = True
    for jar in jars:
        print(f"validating {jar} ({jar.stat().st_size} bytes)")
        with zipfile.ZipFile(jar) as z:
            names = set(z.namelist())
            if len(names) != len(z.namelist()):
                fail("duplicate entries in jar")
                ok = False

            required = [
                "fabric.mod.json",
                "assets/deathwaypoint/icon.png",
                "assets/deathwaypoint/lang/en_us.json",
            ]
            for req in required:
                if req not in names:
                    fail(f"missing {req}")
                    ok = False

            try:
                meta = json.loads(z.read("fabric.mod.json").decode("utf-8"))
            except Exception as ex:
                fail(f"fabric.mod.json does not parse: {ex}")
                continue

            if meta.get("id") != "deathwaypoint":
                fail(f"unexpected mod id: {meta.get('id')!r}")
                ok = False
            version = str(meta.get("version", ""))
            if not version or "${" in version:
                fail(f"version not expanded: {version!r}")
                ok = False
            if meta.get("environment") != "*":
                fail(f"unexpected environment: {meta.get('environment')!r}")
                ok = False

            depends = meta.get("depends", {})
            for key in ("fabricloader", "minecraft", "java", "fabric-api"):
                if key not in depends:
                    fail(f"missing depends.{key}")
                    ok = False

            entrypoints = meta.get("entrypoints", {})
            for kind in ("main", "client", "modmenu"):
                classes = entrypoints.get(kind, [])
                if not classes:
                    fail(f"no entrypoint declared for '{kind}'")
                    ok = False
                for cls in classes:
                    path = cls.replace(".", "/") + ".class"
                    if path not in names:
                        fail(f"entrypoint class missing from jar: {path}")
                        ok = False
                    else:
                        print(f"  entrypoint {kind}: {path} OK")

            # No unexpanded property placeholders should remain anywhere obvious.
            for name in names:
                if name.endswith(".json") and name != "fabric.mod.json":
                    try:
                        txt = z.read(name).decode("utf-8")
                    except Exception:
                        continue
                    if "${version}" in txt:
                        fail(f"unexpanded placeholder in {name}")
                        ok = False

    if ok:
        print("JAR VALIDATION OK")
        return 0
    return 1


if __name__ == "__main__":
    sys.exit(main())
