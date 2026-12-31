"""String resources read as Android reads them, and the rules every language has to meet.

Half of i18n_check.py, which is what to run.
"""

from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path
from typing import NamedTuple

RES = Path("app/src/main/res")
MARKERS = re.compile(r"\[(?:b|/b|a|/a|i)\]")


# ---------------------------------------------------------------------------------------------
# Resource values, as Android reads them.
# ---------------------------------------------------------------------------------------------


def android_value(raw: str) -> str:
    """Escapes read, quotes dropped, loose space squeezed: what getString hands out."""
    out: list[str] = []
    quoted = space = False
    at = 0
    while at < len(raw):
        char = raw[at]
        at += 1
        if not quoted and char.isspace():
            space = bool(out)
            continue
        if space:
            out.append(" ")
        space = False
        if char == '"':
            quoted = not quoted
        elif char != "\\" or at == len(raw):
            out.append(char)
        else:
            escaped = raw[at]
            at += 1
            if escaped == "u":
                out.append(chr(int(raw[at : at + 4], 16)))
                at += 4
            else:
                out.append({"n": "\n", "t": "\t"}.get(escaped, escaped))
    return "".join(out)


class Entry(NamedTuple):
    kind: str  # string or plurals
    forms: dict[str, str]  # quantity to text; a string has the one form ""
    translatable: bool
    file: str


def entries_of(xml: str, file: str) -> dict[str, Entry]:
    found = {}
    for node in ET.fromstring(xml.encode("utf-8")):
        if node.tag not in ("string", "plurals"):
            continue
        if node.tag == "string":
            forms = {"": android_value("".join(node.itertext()))}
        else:
            forms = {item.get("quantity"): android_value("".join(item.itertext())) for item in node}
        found[node.get("name")] = Entry(node.tag, forms, node.get("translatable") != "false", file)
    return found


def folder_entries(folder: Path) -> tuple[dict[str, Entry], list[str]]:
    found: dict[str, Entry] = {}
    twice = []
    for path in sorted(folder.glob("*.xml")):
        for key, entry in entries_of(path.read_text(encoding="utf-8"), path.name).items():
            if key in found:
                twice.append(f"{folder.name}/{path.name}: {key} is also in {found[key].file}")
            found[key] = entry
    return found, twice


# ---------------------------------------------------------------------------------------------
# --res
# ---------------------------------------------------------------------------------------------

LANGUAGE_FOLDER = re.compile(r"^values-(?:([a-z]{2,3})(?:-r[A-Z]{2})?|b\+([a-z]{2,3})(?:\+\w+)*)$")

PREFIXES = {
    "strings_common.xml": "common_",
    "strings_sys.xml": "sys_",
    "strings_chat.xml": "chat_",
    "strings_circle.xml": "circle_",
    "strings_review.xml": "review_",
    "strings_apps.xml": "apps_",
    "strings_you.xml": "you_",
    "strings_account.xml": "account_",
    "strings_seat.xml": "seat_",
    "strings_run.xml": "run_",
    "strings_crewpage.xml": "cpage_",
    "strings_lobby.xml": "lobby_",
    "strings_server.xml": "srv_",
    "strings_server_work.xml": "srv_",
    "strings_server_push.xml": "srv_",
}

#: The plural forms a language needs. One with none listed here, such as bn, takes "one" and "other".
PLURALS = {
    "ar": {"zero", "one", "two", "few", "many", "other"},
    "ko": {"other"},
    "ja": {"other"},
    "vi": {"other"},
    "id": {"other"},
    "in": {"other"},
    "pt": {"one", "many", "other"},
    "es": {"one", "many", "other"},
    "fr": {"one", "many", "other"},
    "ru": {"one", "few", "many", "other"},
}

PLACEHOLDER = re.compile(r"%\d+\$[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z]")
UNPLACED = re.compile(r"(?<!%)%(?!\d+\$|%)[-#+0,(]*\d*[sd]")
EM_DASH = "\u2014"


def placeholders(text: str) -> set[str]:
    return set(PLACEHOLDER.findall(text))


def form_problems(where: str, entry: Entry) -> list[str]:
    found = []
    for form in entry.forms.values():
        if EM_DASH in form:
            found.append(f"{where}: em dash")
        if UNPLACED.search(form) and placeholders(form):
            found.append(f"{where}: a placeholder without its position, such as %1$s")
        if "%%" in form and not placeholders(form):
            found.append(f"{where}: %% with nothing to fill in shows both signs; write %")
    return found


def used_keys() -> set[tuple[str, str]]:
    used = set()
    for root in (Path("app/src/main"), Path("app/src/debug")):
        for path in root.rglob("*"):
            if path.suffix == ".kt":
                pattern = r"\bR\.(string|plurals)\.(\w+)"
            elif path.suffix == ".xml":
                pattern = r"@(string|plurals)/([\w.]+)"
            else:
                continue
            for kind, name in re.findall(pattern, path.read_text(encoding="utf-8")):
                used.add((kind, name.replace(".", "_")))
    return used


# The places that each name the app's languages: a language is in all of them or in none.
LANGUAGES = RES / "values/languages.xml"
LOCALES_CONFIG = RES / "xml/locales_config.xml"
GRADLE = Path("app/build.gradle.kts")
LOCALE_NAME = "{http://schemas.android.com/apk/res/android}name"

#: A values folder without a region that holds one region's words: values-pt is Brazilian.
FOLDER_TAGS = {"pt": "pt-BR"}


def tag_of(qualifier: str) -> str:
    """A resource qualifier as a language tag: "pt-rBR" is "pt-BR", "in" is "id", "b+zh+Hant" is "zh-Hant"."""
    tag = qualifier[2:].replace("+", "-") if qualifier.startswith("b+") else qualifier.replace("-r", "-")
    language, dash, rest = tag.partition("-")
    return {"in": "id", "iw": "he", "ji": "yi"}.get(language, language) + dash + rest


def language_problems() -> list[str]:
    listed = []
    found = []
    for item in ET.fromstring(LANGUAGES.read_text(encoding="utf-8").encode("utf-8")).iter("item"):
        tag, bar, name = (item.text or "").partition("|")
        if not (tag and bar and name.strip()):
            found.append(f"{LANGUAGES.name}: want tag|name, not {item.text!r}")
        listed.append(tag)
    if listed[:1] != ["en"]:
        found.append(f"{LANGUAGES.name}: English comes first")

    config = ET.fromstring(LOCALES_CONFIG.read_text(encoding="utf-8").encode("utf-8"))
    gradle = re.search(r"localeFilters\s*\+=\s*listOf\(([^)]*)\)", GRADLE.read_text(encoding="utf-8"))
    folders = [folder.name.removeprefix("values-") for folder in RES.iterdir() if LANGUAGE_FOLDER.match(folder.name)]
    places = {
        LOCALES_CONFIG.name: [locale.get(LOCALE_NAME, "") for locale in config.iter("locale")],
        f"localeFilters in {GRADLE.name}": [tag_of(q) for q in re.findall(r'"([^"]+)"', gradle[1] if gradle else "")],
        # The English is in values itself.
        "the values-xx folders": ["en", *(FOLDER_TAGS.get(tag_of(folder), tag_of(folder)) for folder in folders)],
    }
    for place, tags in {LANGUAGES.name: listed, **places}.items():
        found += [f"{place}: {tag} is there twice" for tag, count in Counter(tags).items() if count > 1]
    for place, tags in places.items():
        found += [f"{place}: {tag} is missing, {LANGUAGES.name} has it" for tag in listed if tag not in tags]
        found += [f"{place}: {tag} is not in {LANGUAGES.name}" for tag in tags if tag not in listed]
    return found


def res() -> int:
    english, found = folder_entries(RES / "values")
    found += language_problems()
    used = used_keys()

    for key, entry in english.items():
        where = f"values/{entry.file}: {key}"
        prefix = PREFIXES.get(entry.file)
        if prefix and not key.startswith(prefix) and key not in ("app_language_tag", "crew_number"):
            found.append(f"{where}: keys in this file start with {prefix}")
        if (entry.kind, key.replace(".", "_")) not in used:
            found.append(f"{where}: not used anywhere")
        if entry.kind == "plurals" and set(entry.forms) != {"one", "other"}:
            found.append(f"{where}: English plurals are exactly one and other")
        found += form_problems(where, entry)

    for folder in sorted(RES.iterdir()):
        match = LANGUAGE_FOLDER.match(folder.name)
        if not match:
            continue
        language = match.group(1) or match.group(2)
        theirs, twice = folder_entries(folder)
        found += twice
        wanted = {key for key, entry in english.items() if entry.translatable}
        found += [f"{folder.name}: missing {key}" for key in sorted(wanted - set(theirs))]
        found += [f"{folder.name}: {key} is not in the English" for key in sorted(set(theirs) - wanted)]

        tag = theirs.get("app_language_tag")
        if tag:
            said = tag.forms[""].split("-")[0]
            if {said, language} - {"id", "in"} and said != language:
                found.append(f"{folder.name}: app_language_tag says {tag.forms['']}")

        for key, their in theirs.items():
            found += form_problems(f"{folder.name}/{their.file}: {key}", their)

        for key in sorted(wanted & set(theirs)):
            ours, their = english[key], theirs[key]
            where = f"{folder.name}/{their.file}: {key}"
            if ours.kind != their.kind:
                found.append(f"{where}: is a {their.kind}, the English is a {ours.kind}")
                continue
            main = ours.forms["" if ours.kind == "string" else "other"]
            every = set().union(*(placeholders(form) for form in ours.forms.values()))
            marks = Counter(MARKERS.findall(main))
            if ours.kind == "plurals":
                needed = PLURALS.get(language, {"one", "other"})
                if set(their.forms) != needed:
                    found.append(f"{where}: plural forms {sorted(their.forms)}, want {sorted(needed)}")
            for quantity, form in their.forms.items():
                label = f"{where} ({quantity})" if quantity else where
                # A form such as "one" may say the number in words; it never adds a placeholder.
                whole = quantity in ("", "other")
                if (whole and placeholders(form) != placeholders(main)) or not placeholders(form) <= every:
                    found.append(f"{label}: placeholders differ from the English")
                if Counter(MARKERS.findall(form)) != marks:
                    found.append(f"{label}: markers differ from the English")

    for line in found:
        print(line)
    if found:
        print(f"\n{len(found)} resource problems", file=sys.stderr)
    return 1 if found else 0
