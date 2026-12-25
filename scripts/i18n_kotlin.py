"""The string literals of a Kotlin file, and which of them are words somebody reads.

Half of i18n_check.py, which is what to run.
"""

from __future__ import annotations

import re
from typing import NamedTuple

#: Stands for anything filled in at run time: ${..}, $name, %1$s.
SLOT = "\x00"
#: Stands for a whole string literal in the code around it.
LIT = "\x01"


class Literal(NamedTuple):
    line: int
    raw: str  # as written between the quotes, templates and all
    parts: str  # the same with each template replaced by SLOT
    plain_quotes: bool  # "..." rather than a raw string
    call: str  # the call, or block, it sits directly in
    segment: str  # the code of its own argument or statement, up to the literal
    head: str  # the code before the enclosing bracket, for `require(x) { "..." }`


# ---------------------------------------------------------------------------------------------
# Reading Kotlin: comments, nested block comments, char literals, raw strings and ${} nesting.
# ---------------------------------------------------------------------------------------------


class Reader:
    def __init__(self, text: str) -> None:
        self.text = text
        self.at = 0
        self.code: list[str] = []  # the code with comments gone and each literal as one LIT
        self.found: list[Literal] = []

    def starts(self, what: str) -> bool:
        return self.text.startswith(what, self.at)

    def block_comment(self) -> None:
        depth = 0
        while self.at < len(self.text):
            if self.starts("/*"):
                depth += 1
                self.at += 2
            elif self.starts("*/"):
                depth -= 1
                self.at += 2
                if depth == 0:
                    break
            else:
                self.at += 1
        self.code.append(" ")

    def read_code(self, in_template: bool = False) -> None:
        depth = 0
        text = self.text
        while self.at < len(text):
            char = text[self.at]
            if self.starts("//"):
                end = text.find("\n", self.at)
                self.at = len(text) if end < 0 else end
            elif self.starts("/*"):
                self.block_comment()
            elif char == '"':
                self.string()
            elif char == "'":
                end = self.at + 1
                while end < len(text) and text[end] != "'":
                    end += 2 if text[end] == "\\" else 1
                self.at = end + 1
                self.code.append("0")
            elif char == "`":
                end = text.find("`", self.at + 1)
                end = len(text) if end < 0 else end
                self.code.extend("x")
                self.at = end + 1
            else:
                if char == "{":
                    depth += 1
                elif char == "}":
                    if in_template and depth == 0:
                        return
                    depth -= 1
                self.code.append(char)
                self.at += 1

    def string(self) -> None:
        text = self.text
        raw_string = self.starts('"""')
        quote = '"""' if raw_string else '"'
        line = text.count("\n", 0, self.at) + 1
        context = self.context()
        self.at += len(quote)
        start = self.at
        parts: list[str] = []
        while self.at < len(text):
            if self.starts(quote):
                # A raw string may end with quotes of its own: the last three close it.
                if raw_string and self.text.startswith('"', self.at + 3):
                    parts.append('"')
                    self.at += 1
                    continue
                break
            char = text[self.at]
            if char == "\\" and not raw_string:
                parts.append(text[self.at : self.at + 2])
                self.at += 2
            elif self.starts("${"):
                self.at += 2
                self.code.append("{")
                self.read_code(in_template=True)
                self.code.append("}")
                self.at += 1
                parts.append(SLOT)
            elif char == "$" and re.match(r"\$[^\W\d]\w*", text[self.at : self.at + 80]):
                name = re.match(r"\$[^\W\d]\w*", text[self.at :]).group(0)
                self.at += len(name)
                parts.append(SLOT)
            else:
                parts.append(char)
                self.at += 1
        raw = text[start : self.at]
        self.at += len(quote)
        self.code.append(LIT)
        joined = "".join(parts)
        if not raw_string:
            joined = unescape_kotlin(joined)
        self.found.append(Literal(line, raw, joined, not raw_string, *context))

    def context(self) -> tuple[str, str, str]:
        """Which call or block the next literal is in, and the code of its own argument."""
        code = self.code
        depth = 0
        segment_start = None
        at = len(code) - 1
        while at >= 0:
            char = code[at]
            if char in ")]}":
                depth += 1
            elif char in "([{":
                if depth == 0:
                    break
                depth -= 1
            elif char == "," and depth == 0 and segment_start is None:
                segment_start = at + 1
            at -= 1
        if segment_start is None:
            segment_start = at + 1
        segment = "".join(code[segment_start:])
        head = "".join(code[max(0, at - 200) : max(0, at)])
        opener = code[at] if at >= 0 else ""
        call = ""
        if opener == "(":
            found = re.search(r"(@?[\w.?]+)\s*(?:<[\w<>, ?.*]*>)?\s*$", head)
            call = found.group(1) if found else ""
        elif opener == "{":
            found = re.search(r"([\w.]+)\s*(?:\([^(){}]*(?:\([^(){}]*\))?[^(){}]*\))?\s*$", head)
            call = found.group(1) if found else ""
        return call.replace("?", ""), segment[-300:], head


def unescape_kotlin(text: str) -> str:
    def one(found: re.Match[str]) -> str:
        code = found.group(1)
        if code.startswith("u"):
            return chr(int(code[1:], 16))
        return {"n": "\n", "t": "\t", "r": "\r", "b": "\b"}.get(code, code)

    return re.sub(r"\\(u[0-9a-fA-F]{4}|.)", one, text)


def read_kotlin(text: str) -> list[Literal]:
    reader = Reader(text.replace("\r\n", "\n"))
    reader.read_code()
    return sorted(reader.found, key=lambda lit: lit.line)


# ---------------------------------------------------------------------------------------------
# Which literals are words somebody reads.
# ---------------------------------------------------------------------------------------------

#: Exception messages. A sentence here may reach the screen, so only one that starts in lowercase,
#: as a note to a programmer does, is passed over.
THROWN = {"error", "require", "requireNotNull", "check", "checkNotNull", "IllegalStateException", "IllegalArgumentException"}
#: Calls whose literals are never shown: logs, telemetry, keys and headers.
NEVER_SHOWN = {
    "println", "header", "addHeader", "setHeader", "@Suppress", "@SuppressLint",
    "@SerialName", "@JsonNames", "@RequiresApi", "@OptIn", "@file", "getSharedPreferences",
    "deleteSharedPreferences", "putExtra", "getStringExtra", "getIntExtra", "getBooleanExtra",
    "getLongExtra", "getParcelableExtra", "removeExtra", "hasExtra", "putString", "putBoolean",
    "putInt", "putLong", "putFloat", "putStringSet", "getString", "getBoolean", "getInt",
    "getLong", "getFloat", "getStringSet", "Regex", "toRegex", "toMediaType", "toMediaTypeOrNull",
    "getIdentifier", "setAction", "createVirtualDisplay", "parse", "toUri", "toHttpUrl",
    "toHttpUrlOrNull", "navArgument", "getInstance", "forName", "testTag", "addCategory",
    "newWakeLock",
}
#: Calls whose literals are shown even when they are one lowercase word.
SHOWN_CALLS = re.compile(r"(?:^|\.)(?:\w*Text|append|Snack|pluralOf|ofPattern|QuietNote|FactTile|Figure)$|^Snacks\.\w+$")
#: Where a lone lowercase word is still a word: one of a pair chosen by a count, a fallback name,
#: or the words beside a figure.
BARE_WORD = re.compile(r"(?:[!=]= 1\)|[!=]= 1\)\s*\x01\s*else|\?:|\x01\s+to)\s*$")
#: Named arguments and properties that are read by somebody.
SHOWN_NAMES = re.compile(r"\b(?:contentDescription|label|title)\s*=(?!=)[^=]*$")
ANIMATION = re.compile(r"(?:^|\.)(?:animate\w*|\w*Transition|Animated\w+|Crossfade|Animatable)$")
KEY_CONSTANT = re.compile(r"\bconst\s+val\s+(?:\w*_)?(?:TAG|PREFS|KEY|ACTION|EXTRA|CHANNEL|DIR)(?:_\w+)?\s*(?::\s*String\s*)?=\s*$")
ADDRESS = re.compile(r"^\s*(?:https?|market|mailto|content|package|tg|whatsapp):")
MIME = re.compile(r"^[a-z]+/[\w.+*-]+(?:\s*;.*)?$")
WORD = re.compile(r"[^\W\d_]{2,}")


def shown(lit: Literal) -> bool:
    text = lit.parts.replace(SLOT, "{}")
    if not WORD.search(text):
        return False
    call = lit.call
    name = call.rsplit(".", 1)[-1]
    if call.startswith(("Telemetry.", "Log.")) or name in NEVER_SHOWN or call in NEVER_SHOWN:
        return False
    # `error("..")` is Kotlin's throw; `Snacks.error("..")` is shown. And `require(x) { ".." }`.
    thrown = call in THROWN or re.search(r"\b(?:require|requireNotNull|check|checkNotNull)\s*\([^{}]*\)\s*$", lit.head)
    if thrown and not text.lstrip()[:1].isupper():
        return False
    # A drawn icon's own name.
    if re.search(r"\bImageVector\s*\.\s*Builder\s*$", lit.head):
        return False
    if ANIMATION.search(call) and re.search(r"\blabel\s*=", lit.segment):
        return False
    if KEY_CONSTANT.search(lit.segment):
        return False
    if ADDRESS.match(text) or MIME.match(text):
        return False
    if SHOWN_CALLS.search(call) or SHOWN_NAMES.search(lit.segment):
        return True
    if re.fullmatch(r"[a-z]+", text) and BARE_WORD.search(lit.segment):
        return True
    words = text.strip()
    # HTTP verbs, algorithm names and the like.
    if re.fullmatch(r"[A-Z0-9_\-+.]{3,}", words):
        return False
    first = WORD.search(text).group(0)
    return " " in lit.parts or first[0].isupper()
