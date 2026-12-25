"""Proof that the app's words are in string resources, and unchanged on the way there.

    python scripts/i18n_check.py --literals [files]     # text still written in the Kotlin
    python scripts/i18n_check.py --same <base-rev>      # English that moved, or appeared, changed
    python scripts/i18n_check.py --res                  # every language says everything

See docs/plans/i18n-plan.md, section 9. Standard library only, like check_app.py.
"""

from __future__ import annotations

import argparse
import fnmatch
import re
import subprocess
import sys
from collections import Counter
from pathlib import Path
from typing import NamedTuple

from i18n_kotlin import SLOT, Literal, read_kotlin, shown
from i18n_res import MARKERS, RES, Entry, entries_of, folder_entries, res

SRC = Path("app/src/main/java/com/eazyverse/testtrack")
ALLOW = Path("scripts/i18n-allow.txt")


# ---------------------------------------------------------------------------------------------
# --literals
# ---------------------------------------------------------------------------------------------


class Allowed(NamedTuple):
    path: str
    literal: str
    reason: str


def allow_list() -> list[Allowed]:
    entries = []
    for number, line in enumerate(ALLOW.read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip() or line.startswith("#"):
            continue
        parts = [part.strip() for part in line.split(" | ")]
        if len(parts) != 3 or not all(parts):
            sys.exit(f"{ALLOW}:{number}: want `file | literal | reason`")
        # Quoted to keep a space at either end: "Also: ".
        if len(parts[1]) > 1 and parts[1].startswith('"') and parts[1].endswith('"'):
            parts[1] = parts[1][1:-1]
        entries.append(Allowed(*parts))
    return entries


def relative(path: Path) -> str:
    return path.resolve().relative_to(SRC.resolve()).as_posix()


def source_file(named: str) -> Path:
    for candidate in (Path(named), SRC / named, SRC / f"{named}.kt"):
        if candidate.is_file():
            return candidate
    sys.exit(f"no such source file: {named}")


def flagged(text: str, rel: str, allowed: list[Allowed], used: set[Allowed] | None = None) -> list[Literal]:
    found = []
    here = [entry for entry in allowed if fnmatch.fnmatchcase(rel, entry.path)]
    for lit in read_kotlin(text):
        if not shown(lit):
            continue
        match = next((entry for entry in here if entry.literal in ("*", lit.raw)), None)
        if match is None:
            found.append(lit)
        elif used is not None:
            used.add(match)
    return found


def literals(files: list[str]) -> int:
    allowed = allow_list()
    used: set[Allowed] = set()
    paths = [source_file(named) for named in files] if files else sorted(SRC.rglob("*.kt"))
    count = in_files = 0
    for path in paths:
        rel = relative(path)
        found = flagged(path.read_text(encoding="utf-8"), rel, allowed, used)
        for lit in found:
            written = lit.raw.replace("\n", "\\n")
            print(f'{rel}:{lit.line}: "{written}"')
        count += len(found)
        in_files += bool(found)
    if not files:
        for entry in allowed:
            if entry not in used:
                print(f"note: {ALLOW} entry no longer matches: {entry.path} | {entry.literal}", file=sys.stderr)
    if count:
        print(f"\n{count} literals in {in_files} files", file=sys.stderr)
    return 1 if count else 0


# ---------------------------------------------------------------------------------------------
# --same
# ---------------------------------------------------------------------------------------------

FORMAT = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdf]")


def same_shape(text: str) -> str:
    return FORMAT.sub(SLOT, MARKERS.sub("", text)).replace("%%", "%")


def readable(text: str) -> str:
    return text.replace(SLOT, "{}").replace("\n", "\\n")


def git(*args: str) -> str:
    done = subprocess.run(["git", "-c", "core.quotepath=off", *args], capture_output=True, encoding="utf-8")
    if done.returncode:
        sys.exit(done.stderr.strip())
    return done.stdout


def at_revision(rev: str, path: str) -> str | None:
    done = subprocess.run(["git", "show", f"{rev}:{path}"], capture_output=True, encoding="utf-8")
    return done.stdout if done.returncode == 0 else None


def same(rev: str) -> int:
    git("rev-parse", "--verify", rev)
    allowed = allow_list()
    roots = [SRC.as_posix(), RES.as_posix()]
    changed = set(git("diff", "--name-only", "--no-renames", rev, "--", *roots).split("\n"))
    changed |= set(git("ls-files", "--others", "--exclude-standard", "--", *roots).split("\n"))

    before_code: Counter[str] = Counter()
    after_code: Counter[str] = Counter()
    # Every old literal, words or not, so that a short one such as "${days}d" still vouches for "%1$dd".
    said_before: set[str] = set()
    for path in sorted(p for p in changed if p.endswith(".kt") and p.startswith(SRC.as_posix())):
        rel = Path(path).relative_to(SRC).as_posix()
        old = at_revision(rev, path)
        if old is not None:
            before_code.update(same_shape(lit.parts) for lit in flagged(old, rel, allowed))
            said_before.update(same_shape(lit.parts) for lit in read_kotlin(old))
        if Path(path).is_file():
            new = Path(path).read_text(encoding="utf-8")
            after_code.update(same_shape(lit.parts) for lit in flagged(new, rel, allowed))

    now, _ = folder_entries(RES / "values")
    then: dict[str, Entry] = {}
    for path in git("ls-tree", "--name-only", rev, f"{RES.as_posix()}/values/").split():
        xml = at_revision(rev, path)
        if xml is not None:
            then.update(entries_of(xml, path))

    values_now = {same_shape(form) for entry in now.values() for form in entry.forms.values()}
    values_then = {same_shape(form) for entry in then.values() for form in entry.forms.values()}

    lost = sorted(text for text in before_code - after_code if text not in values_now)
    new = []
    for key, entry in now.items():
        if key == "app_language_tag":
            continue
        for quantity, form in entry.forms.items():
            old_form = then[key].forms.get(quantity) if key in then else None
            shape = same_shape(form)
            if form != old_form and shape not in said_before and shape not in values_then:
                label = f"{key} ({quantity})" if quantity else key
                new.append(f"{entry.file}: {label}: {readable(shape)}")

    if lost:
        print("Text that left the code and equals no English string:")
        for text in lost:
            print(f"  {readable(text)}")
    if new:
        print("English strings that equal nothing the code said before:")
        for line in new:
            print(f"  {line}")
    return 1 if lost or new else 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    what = parser.add_mutually_exclusive_group(required=True)
    what.add_argument("--literals", nargs="*", metavar="FILE", help="text still written in the Kotlin")
    what.add_argument("--same", metavar="BASE", help="compare moved English with the revision BASE")
    what.add_argument("--res", action="store_true", help="check the string resources of every language")
    args = parser.parse_args()

    if not SRC.is_dir():
        print(f"run this from the repository root; {SRC} not found", file=sys.stderr)
        return 2
    # Windows consoles default to a codepage that cannot print every letter.
    sys.stdout.reconfigure(encoding="utf-8")
    if args.literals is not None:
        return literals(args.literals)
    if args.same:
        return same(args.same)
    return res()


if __name__ == "__main__":
    sys.exit(main())
