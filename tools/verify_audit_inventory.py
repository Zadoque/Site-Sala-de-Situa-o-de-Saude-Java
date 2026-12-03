#!/usr/bin/env python3
"""Check that the production Java file set matches the architecture inventory."""

import csv
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
INVENTORY = ROOT / "docs/audit/architecture/INVENTORY.csv"
SOURCE_ROOT = ROOT / "src/main/java"
BASELINE = "baseline: grafo pré-refatoração"


def main() -> int:
    with INVENTORY.open(newline="", encoding="utf-8") as file:
        rows = list(csv.DictReader(file))
    paths = [row["arquivo"] for row in rows]
    inventory = set(paths)
    source = {path.relative_to(ROOT).as_posix() for path in SOURCE_ROOT.rglob("*.java")}
    duplicates = [path for path, count in Counter(paths).items() if count > 1]
    missing = sorted(source - inventory)
    removed = sorted(
        path
        for path in inventory - source
        if not next(row for row in rows if row["arquivo"] == path)["analise_semantica"].startswith("REMOVIDO:")
    )
    documented_removed = sorted(inventory - source - set(removed))
    origins = Counter(row["origem_auditoria"] for row in rows)
    baseline = origins[BASELINE]
    added = len(rows) - baseline

    print(
        f"inventory={len(rows)} unique={len(inventory)} production={len(source)} "
        f"baseline={baseline} added={added}"
    )
    if duplicates or missing or removed or len(rows) != len(inventory):
        for label, values in (("duplicates", duplicates), ("missing", missing), ("unexplained stale", removed)):
            if values:
                print(f"{label}: " + ", ".join(values))
        return 1
    print(
        f"paths: consistent; {len(documented_removed)} removed baseline files documented "
        "(semantic audit status remains evidence-driven)"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
