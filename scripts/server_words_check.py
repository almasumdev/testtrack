"""The app's copy of the server's sentences, compared with the server's own list.

    python scripts/server_words_check.py ../test_track_backend/docs/wording-keys.md

The argument is the backend's docs/wording-keys.md. Checked: every key a member can see has its
string and its line in domain/ServerWords*.kt, the English is the server's template word for word,
and the values are in the places and of the kinds the server sends. Run from the repository root.
"""

from __future__ import annotations

import re
import sys
from fnmatch import fnmatchcase
from pathlib import Path

from i18n_res import RES, Entry, folder_entries

DOMAIN = Path("app/src/main/java/com/eazyverse/testtrack/domain")

#: Keys the app has no words for, and why. A pattern may end in *.
SKIPPED = {
    "activity.no_notice": "admin panel only",
    "auth.sign_in_on_panel": "admin panel only",
    "case.jury_only": "admin panel only",
    "case.not_found": "admin panel only",
    "case.already_voted": "admin panel only",
    "case.settled": "admin panel only",
    "case.you_are_part": "admin panel only",
    "crew.excuse_*": "admin panel only",
    "notice.*": "admin panel only",
    "review.reviewer_can_still_answer": "admin panel only",
    "seat.no_appeal_waiting": "admin panel only",
    "case.team_decides": "only an app too old to have these strings still votes",
    "drive.*": "the app no longer uses Google Drive",
    "group.unknown": "the app only asks about groups the server named",
    "upload.update_for_drive": "only an app too old to have these strings uploads that way",
}

#: Keys the server sends no more, kept for one from before the change.
RETIRED = {
    "push.feedback_due_body",
    "push.seat_in_play_body",
    "push.two_installed_body",
    "seat.crew_full_admin_only",
}

ROW = re.compile(r"^\| `([a-z_.0-9]+)` \| (.*?) \| ([^|]*) \|$", re.M)
ENTRY = re.compile(r'"([a-z_.0-9]+)" to\s+(line|counted)\(')
RESOURCE = re.compile(r"R\.(?:string|plurals)\.(\w+)")
VALUE = re.compile(r'\b(txt|num|problem|phrase|amount)\(\s*"(\w+)"(?:,\s*R\.plurals\.(\w+))?\s*\)')
COUNTED_BY = re.compile(r'R\.plurals\.\w+,\s*"(\w+)"')
NAMED = re.compile(r"\{(\w+)(?::(?:plural\|[^|{}]*\|([^{}]*)|report))?\}")
POSITION = re.compile(r"%(\d+)\$[sd]")
KINDS = {"txt": "text", "phrase": "text", "num": "int", "amount": "int", "problem": "report code"}


def server_keys(path: Path) -> dict[str, tuple[str, dict[str, str]]]:
    keys = {}
    for key, english, args in ROW.findall(path.read_text(encoding="utf-8")):
        kinds = dict(part.split(": ") for part in args.strip().split(", ")) if args.strip() else {}
        keys[key] = (english.replace("\\|", "|"), kinds)
    return keys


def app_lines() -> dict[str, str]:
    """Each mapped key and what is written inside its line(..) or counted(..)."""
    found = {}
    for path in sorted(DOMAIN.glob("ServerWords*.kt")):
        text = path.read_text(encoding="utf-8")
        for entry in ENTRY.finditer(text):
            depth, at = 1, entry.end()
            while depth:
                depth += {"(": 1, ")": -1}.get(text[at], 0)
                at += 1
            found[entry.group(1)] = text[entry.end() : at - 1]
    return found


def plain(template: str) -> str:
    """The server's template with each place as {name}, a plural word in its many form."""

    def one(found: re.Match[str]) -> str:
        return found.group(2) if found.group(2) else "{%s}" % found.group(1)

    return NAMED.sub(one, template)


def compare(key: str, english: str, kinds: dict[str, str], written: str, strings: dict[str, Entry]) -> list[str]:
    resource = RESOURCE.search(written)
    entry = strings.get(resource.group(1)) if resource else None
    if entry is None:
        return [f"{key}: no string for it"]
    if entry.file.startswith("strings_server") and resource.group(1) != "srv_" + key.replace(".", "_"):
        return [f"{key}: its string is named {resource.group(1)}"]

    found = []
    args = VALUE.findall(written)
    for helper, name, _ in args:
        if kinds.get(name) != KINDS[helper]:
            found.append(f"{key}: {name} is {kinds.get(name, 'not an arg')} on the server, {helper}() here")
    # A value may be given twice, as a count with its noun and again as a bare number.
    if {name for _, name, _ in args} != set(kinds):
        found.append(f"{key}: takes {sorted(kinds)}, the line gives {sorted(n for _, n, _ in args)}")

    counted = COUNTED_BY.search(written)
    if (entry.kind == "plurals") != bool(counted):
        found.append(f"{key}: a plural needs counted(), a string line()")
    if counted and kinds.get(counted.group(1)) != "int":
        found.append(f"{key}: counted by {counted.group(1)}, which is not a number")
    if "|" in english and not counted:
        found.append(f"{key}: the server picks a plural word, so this needs <plurals>")

    def named(position: re.Match[str]) -> str:
        index = int(position.group(1)) - 1
        if index >= len(args):
            return position.group(0)
        _, name, unit = args[index]
        if unit:
            many = strings[unit].forms["other"]
            return POSITION.sub("{%s}" % name, many)
        return "{%s}" % name

    wanted = plain(english)
    ours = POSITION.sub(named, entry.forms["other" if entry.kind == "plurals" else ""])
    if ours != wanted:
        found.append(f"{key}: the English differs\n    server: {wanted}\n    app:    {ours}")
    if entry.kind == "plurals":
        places = set(POSITION.findall(entry.forms["other"]))
        if set(POSITION.findall(entry.forms.get("one", ""))) != places:
            found.append(f"{key}: the one form has other places than the many form")
    return found


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    sys.stdout.reconfigure(encoding="utf-8")
    server = server_keys(Path(sys.argv[1]))
    lines = app_lines()
    strings, _ = folder_entries(RES / "values")

    found, skipped = [], 0
    for key, (english, kinds) in server.items():
        skip = next((why for pattern, why in SKIPPED.items() if fnmatchcase(key, pattern)), None)
        if key in lines:
            found += compare(key, english, kinds, lines[key], strings)
        elif skip:
            skipped += 1
        else:
            found.append(f"{key}: the app has no words for it: {english}")
    found += [f"{key}: the server no longer has it" for key in sorted(set(lines) - set(server) - RETIRED)]

    for line in found:
        print(line)
    print(f"{len(server)} server keys, {len(lines)} in the app, {skipped} left out, {len(found)} differences")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
