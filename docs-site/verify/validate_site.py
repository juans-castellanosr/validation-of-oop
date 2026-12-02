#!/usr/bin/env python3
"""Validates the composed Pages artifact; exits 0 when every check passes, 1 on failed checks, 2 on unusable input."""

from __future__ import annotations

import argparse
import filecmp
import hashlib
import html
import os
import posixpath
import re
import sys
import zipfile
from collections import Counter
from dataclasses import dataclass, field
from html.parser import HTMLParser
from pathlib import Path, PurePosixPath
from typing import Dict, FrozenSet, Iterable, List, Mapping, Optional, Sequence, Set, Tuple, Union
from urllib.parse import unquote, urlsplit

GAME_FILES: Tuple[str, ...] = (
    "index.html",
    "ancient-seas.jar",
    "game-worker.js",
    "replay.js",
    "metrics.js",
    ".nojekyll",
)
GAME_MIRRORED: Tuple[str, ...] = ("index.html", "game-worker.js", "replay.js", "metrics.js")
MAIN_CLASS = "co.edu.autonoma.ancientseas.app.AncientSeasApp"
SITE_HOST = "juans-castellanosr.github.io"
EXCLUDED = "EXCLUDED"
IGNORED_SCHEMES = frozenset({"mailto", "javascript", "data", "tel"})
# The JDK 17 javadoc tool itself emits these two dangling references; only these exact pairs are tolerated.
KNOWN_JAVADOC_DEFECTS: FrozenSet[Tuple[str, str]] = frozenset({
    ("docs/api/stylesheet.css", "resources/fonts/dejavu.css"),
    ("docs/api/constant-values.html", "#co.edu"),
})
MAX_LISTED = 25
MAX_ITEMS_PER_PAGE = 5
MAX_ITEM_WIDTH = 80


class InputError(Exception):
    pass


@dataclass
class CheckResult:
    name: str
    summary: str = ""
    failures: List[str] = field(default_factory=list)
    notes: List[str] = field(default_factory=list)

    @property
    def passed(self) -> bool:
        return not self.failures

    def fail(self, message: str) -> None:
        self.failures.append(message)


@dataclass(frozen=True)
class PageRow:
    source: str
    output: str
    title: str

    @property
    def excluded(self) -> bool:
        return self.output == EXCLUDED


@dataclass(frozen=True)
class Context:
    site: Path
    repo: Path
    prefix: str
    rows: Tuple[PageRow, ...]
    asset_hashes: Tuple[Tuple[str, str], ...]

    @property
    def docs_dir(self) -> Path:
        return self.site / "docs"


def safe_relative(raw: str, label: str) -> str:
    path = PurePosixPath(raw)
    if not raw or path.is_absolute() or ".." in path.parts or "\\" in raw or "\0" in raw:
        raise InputError(f"{label}: unsafe or empty path {raw!r}")
    return path.as_posix()


def read_text_input(path: Path) -> str:
    try:
        return path.read_text(encoding="utf-8-sig")
    except (OSError, UnicodeDecodeError) as error:
        raise InputError(f"cannot read {path}: {error}") from error


def load_pages(path: Path) -> Tuple[PageRow, ...]:
    rows: List[PageRow] = []
    for number, raw in enumerate(read_text_input(path).split("\n"), 1):
        line = raw.rstrip("\r")
        if not line.strip() or line.startswith("#"):
            continue
        columns = line.split("\t")
        if len(columns) != 3:
            raise InputError(f"{path}:{number}: expected 3 tab-separated columns, got {len(columns)}")
        source, output, title = columns
        label = f"{path}:{number}"
        output = output if output == EXCLUDED else safe_relative(output, label)
        rows.append(PageRow(safe_relative(source, label), output, title))
    return tuple(rows)


_HASH_LINE = re.compile(r"^([0-9a-fA-F]{64}) [ *](.+)$")


def load_asset_hashes(path: Path) -> Tuple[Tuple[str, str], ...]:
    entries: List[Tuple[str, str]] = []
    for number, raw in enumerate(read_text_input(path).split("\n"), 1):
        line = raw.rstrip("\r")
        if not line.strip() or line.startswith("#"):
            continue
        match = _HASH_LINE.match(line)
        if match is None:
            raise InputError(f"{path}:{number}: not in sha256sum format")
        entries.append((match.group(1).lower(), safe_relative(match.group(2), f"{path}:{number}")))
    return tuple(entries)


def list_files(root: Path) -> List[Path]:
    return [Path(directory) / name for directory, _, names in os.walk(root) for name in names]


def sha256_of(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def read_lossy(path: Path) -> str:
    return path.read_bytes().decode("utf-8", errors="replace")


def posix_relative(path: Path, root: Path) -> str:
    return path.relative_to(root).as_posix()


def manifest_main_class(jar: Path) -> Optional[str]:
    with zipfile.ZipFile(jar) as archive:
        manifest = archive.read("META-INF/MANIFEST.MF").decode("utf-8", errors="replace")
    unfolded = re.sub(r"\r?\n ", "", manifest)
    for line in unfolded.splitlines():
        key, _, value = line.partition(":")
        if key.strip().lower() == "main-class":
            return value.strip()
    return None


def check_jar(jar: Path, result: CheckResult) -> None:
    try:
        main_class = manifest_main_class(jar)
    except (zipfile.BadZipFile, KeyError, OSError) as error:
        result.fail(f"ancient-seas.jar is not a usable jar with META-INF/MANIFEST.MF ({error})")
        return
    if main_class != MAIN_CLASS:
        result.fail(f"ancient-seas.jar Main-Class is {main_class!r}, expected {MAIN_CLASS!r}")


def check_game(ctx: Context) -> CheckResult:
    result = CheckResult("game")
    for name in GAME_FILES:
        if not (ctx.site / name).is_file():
            result.fail(f"missing {name}")
    for name in GAME_MIRRORED:
        deployed, reference = ctx.site / name, ctx.repo / "web" / name
        if not reference.is_file():
            result.fail(f"reference web/{name} is missing from the repository")
        elif deployed.is_file() and not filecmp.cmp(deployed, reference, shallow=False):
            result.fail(f"{name} differs from web/{name}")
    if (ctx.site / "ancient-seas.jar").is_file():
        check_jar(ctx.site / "ancient-seas.jar", result)
    result.summary = f"{len(GAME_FILES)} required files, {len(GAME_MIRRORED)} compared with web/"
    return result


def check_inventory(ctx: Context) -> CheckResult:
    result = CheckResult("inventory")
    if not (ctx.docs_dir / "index.html").is_file():
        result.fail("docs/index.html is missing")
    for source, count in Counter(row.source for row in ctx.rows).items():
        if count > 1:
            result.fail(f"duplicate source in pages.tsv: {source} ({count} rows)")
    mapped = Counter(row.output for row in ctx.rows if not row.excluded)
    for output, count in mapped.items():
        if count > 1:
            result.fail(f"output produced by {count} sources: {output}")
    for row in ctx.rows:
        if not (ctx.repo / row.source).is_file():
            result.fail(f"source does not exist: {row.source}")
        if not row.excluded:
            check_mapped_output(ctx, row, result)
    listed = {row.source for row in ctx.rows}
    repo_docs = list_files(ctx.repo / "docs")
    for path in sorted(repo_docs):
        relative = posix_relative(path, ctx.repo)
        if relative not in listed:
            result.fail(f"unmapped: {relative} is not in pages.tsv")
    excluded = sum(1 for row in ctx.rows if row.excluded)
    result.summary = (
        f"{len(repo_docs)} files under docs/, {len(ctx.rows)} rows "
        f"({len(ctx.rows) - excluded} mapped, {excluded} excluded)"
    )
    return result


def check_mapped_output(ctx: Context, row: PageRow, result: CheckResult) -> None:
    target = ctx.docs_dir / row.output
    if not target.is_file():
        result.fail(f"missing output docs/{row.output} (source {row.source})")
    elif target.stat().st_size == 0:
        result.fail(f"empty output docs/{row.output} (source {row.source})")


@dataclass(frozen=True)
class External:
    host: str


@dataclass(frozen=True)
class Local:
    target: Path
    fragment: str


@dataclass(frozen=True)
class Broken:
    reason: str


Reference = Union[External, Local, Broken]

_CSS_COMMENT = re.compile(r"/\*.*?\*/", re.DOTALL)
_CSS_URL = re.compile(r"""url\(\s*(?:"([^"]*)"|'([^']*)'|([^)\s]*))\s*\)""", re.IGNORECASE)
_CSS_IMPORT = re.compile(r"""@import\s+(?:"([^"]*)"|'([^']*)')""", re.IGNORECASE)


def css_references(css: str) -> List[str]:
    stripped = _CSS_COMMENT.sub("", css)
    found = [next(group for group in match.groups() if group is not None) for match in _CSS_URL.finditer(stripped)]
    found += [next(group for group in match.groups() if group is not None) for match in _CSS_IMPORT.finditer(stripped)]
    return [reference for reference in found if reference.strip()]


def srcset_references(srcset: str) -> List[str]:
    if srcset.lstrip().lower().startswith("data:"):
        return []
    candidates = (part.strip().split(None, 1) for part in srcset.split(","))
    return [candidate[0] for candidate in candidates if candidate]


@dataclass(frozen=True)
class ParsedHtml:
    references: Tuple[str, ...]
    anchors: FrozenSet[str]


class _HtmlScanner(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.references: List[str] = []
        self.anchors: Set[str] = set()
        self._style_chunks: Optional[List[str]] = None

    def handle_starttag(self, tag: str, attrs: List[Tuple[str, Optional[str]]]) -> None:
        for name, value in attrs:
            if value is None:
                continue
            if name in ("id", "name"):
                self.anchors.add(value)
            elif name in ("href", "src", "xlink:href"):
                self.references.append(value)
            elif name == "srcset":
                self.references.extend(srcset_references(value))
            elif name == "style":
                self.references.extend(css_references(value))
        if tag == "style":
            self._style_chunks = []

    def handle_endtag(self, tag: str) -> None:
        if tag == "style" and self._style_chunks is not None:
            self.references.extend(css_references("".join(self._style_chunks)))
            self._style_chunks = None

    def handle_data(self, data: str) -> None:
        if self._style_chunks is not None:
            self._style_chunks.append(data)


def parse_html(path: Path) -> ParsedHtml:
    scanner = _HtmlScanner()
    scanner.feed(read_lossy(path))
    scanner.close()
    return ParsedHtml(tuple(scanner.references), frozenset(scanner.anchors))


def map_site_path(raw: str, fragment: str, site: Path) -> Union[Local, Broken]:
    normalized = posixpath.normpath(raw) if raw else "."
    if raw.startswith("/") or "\0" in raw or normalized == ".." or normalized.startswith("../"):
        return Broken(f"path {raw!r} leaves the site")
    target = site / normalized
    if target.is_dir():
        target = target / "index.html"
    if not target.is_file():
        return Broken(f"target not found: {posix_relative(target, site)}")
    return Local(target, unquote(fragment))


def resolve_absolute_url(host: str, path: str, fragment: str, site: Path, prefix: str) -> Reference:
    if host != SITE_HOST:
        return External(host)
    return resolve_root_relative(path or "/", fragment, site, prefix)


def resolve_root_relative(path: str, fragment: str, site: Path, prefix: str) -> Reference:
    if path == prefix.rstrip("/") or path.startswith(prefix):
        return map_site_path(unquote(path[len(prefix):]), fragment, site)
    return Broken(f"root-relative path outside the site prefix {prefix}")


def resolve_reference(reference: str, source_dir: str, site: Path, prefix: str) -> Optional[Reference]:
    reference = reference.strip()
    if not reference:
        return None
    try:
        parts = urlsplit(reference)
    except ValueError:
        return Broken("malformed URL")
    scheme = parts.scheme.lower()
    if scheme in IGNORED_SCHEMES:
        return None
    if scheme in ("http", "https") or (not scheme and parts.netloc):
        return resolve_absolute_url((parts.hostname or "").lower(), parts.path, parts.fragment, site, prefix)
    if scheme:
        return External(f"{scheme}:")
    if parts.path.startswith("/"):
        return resolve_root_relative(parts.path, parts.fragment, site, prefix)
    if not parts.path:
        return None
    return map_site_path(posixpath.join(source_dir, unquote(parts.path)), parts.fragment, site)


class LinkChecker:
    def __init__(self, ctx: Context) -> None:
        self._site = ctx.site
        self._prefix = ctx.prefix
        self._parsed: Dict[Path, ParsedHtml] = {}
        self._resolved: Dict[Tuple[str, str], Optional[Reference]] = {}
        self.externals: Counter[str] = Counter()
        self.known_defects: List[str] = []
        self.checked = 0

    def parsed(self, path: Path) -> ParsedHtml:
        if path not in self._parsed:
            self._parsed[path] = parse_html(path)
        return self._parsed[path]

    def references_of(self, path: Path) -> Sequence[str]:
        if path.suffix.lower() == ".css":
            return css_references(read_lossy(path))
        return self.parsed(path).references

    def check_file(self, path: Path, result: CheckResult) -> None:
        source_dir = posix_relative(path.parent, self._site)
        source_dir = "" if source_dir == "." else source_dir
        reported: Set[str] = set()
        for reference in self.references_of(path):
            problem = self.problem_with(reference, source_dir, path)
            if problem is not None and reference not in reported:
                reported.add(reference)
                location = posix_relative(path, self._site)
                message = f"{location}: {reference!r}: {problem}"
                if (location, reference) in KNOWN_JAVADOC_DEFECTS:
                    self.known_defects.append(message)
                else:
                    result.fail(message)

    def problem_with(self, reference: str, source_dir: str, source: Path) -> Optional[str]:
        if reference.strip().startswith(("#", "?")):
            self.checked += 1
            return self.fragment_problem(Local(source, unquote(reference.strip().partition("#")[2])))
        key = (source_dir, reference)
        if key not in self._resolved:
            self._resolved[key] = resolve_reference(reference, source_dir, self._site, self._prefix)
        resolved = self._resolved[key]
        if resolved is None:
            return None
        self.checked += 1
        if isinstance(resolved, External):
            self.externals[resolved.host] += 1
            return None
        if isinstance(resolved, Broken):
            return resolved.reason
        return self.fragment_problem(resolved)

    def fragment_problem(self, local: Local) -> Optional[str]:
        fragment, target = local.fragment, local.target
        if not fragment or fragment == "top" or fragment.startswith(":~:"):
            return None
        if target.suffix.lower() not in (".html", ".htm"):
            return None
        if fragment in self.parsed(target).anchors:
            return None
        return f"anchor #{fragment} not found in {posix_relative(target, self._site)}"


def check_links(ctx: Context, docs_files: Iterable[Path]) -> CheckResult:
    result = CheckResult("links")
    checker = LinkChecker(ctx)
    scanned = [path for path in docs_files if path.suffix.lower() in (".html", ".css")]
    for path in sorted(scanned):
        checker.check_file(path, result)
    result.summary = (
        f"{len(scanned)} html/css files scanned, {checker.checked} references checked, "
        f"{len(result.failures)} broken, {sum(checker.externals.values())} external (not fetched)"
    )
    result.notes = [f"external host: {host} ({count})" for host, count in sorted(checker.externals.items())]
    result.notes.extend(f"known JDK 17 javadoc defect, not ours: {message}" for message in checker.known_defects)
    return result


def check_empty_files(ctx: Context, docs_files: Iterable[Path]) -> CheckResult:
    result = CheckResult("empty files")
    total = 0
    for path in sorted(docs_files):
        total += 1
        try:
            empty = path.stat().st_size == 0
        except OSError as error:
            result.fail(f"unreadable: docs/{posix_relative(path, ctx.docs_dir)} ({error})")
            continue
        if empty:
            result.fail(f"zero-byte file: docs/{posix_relative(path, ctx.docs_dir)}")
    result.summary = f"{total} files under docs/"
    return result


def check_external_assets(ctx: Context) -> CheckResult:
    result = CheckResult("external assets")
    for expected, relative in ctx.asset_hashes:
        path = ctx.docs_dir / relative
        if not path.is_file():
            result.fail(f"missing external asset docs/{relative}")
        elif path.stat().st_size == 0:
            result.fail(f"empty external asset docs/{relative}")
        elif sha256_of(path) != expected:
            result.fail(f"sha256 mismatch for docs/{relative}")
    result.summary = f"{len(ctx.asset_hashes)} pinned assets verified"
    return result


@dataclass(frozen=True)
class ExpectedItem:
    kind: str
    text: str
    may_be_title: bool = False


HEADING = "heading"
TABLE_CELL = "table cell"
CODE_LINE = "code line"


@dataclass(frozen=True)
class PageText:
    title: str
    structures: Mapping[str, FrozenSet[str]]


_PLACEHOLDER = re.compile("\ue000(\\d+)\ue001")
_CODE_SPAN = re.compile(r"(?<!`)(`+)(?!`)(.+?)(?<!`)\1(?!`)", re.DOTALL)
_ESCAPE = re.compile(r"\\([!-/:-@\[-`{-~])")
_IMAGE = re.compile(r"!\[[^\]]*\](?:\([^)]*\)|\[[^\]]*\])")
_INLINE_LINK = re.compile(
    r"\[((?:[^\[\]]|\[[^\]]*\])*)\]\((?:[^()\s]|\([^()]*\))*(?:\s+(?:\"[^\"]*\"|'[^']*'))?\s*\)"
)
_REFERENCE_LINK = re.compile(r"\[([^\]]+)\]\[[^\]]*\]")
_SHORTCUT_LINK = re.compile(r"\[([^\]\[]+)\](?![(\[:])")
_AUTOLINK = re.compile(r"<((?:https?|mailto):[^>\s]+)>")
_LINE_BREAK_TAG = re.compile(r"<br\s*/?>", re.IGNORECASE)
_HTML_TAG = re.compile(r"</?[A-Za-z][^>]*>")
_STAR_EMPHASIS = re.compile(r"(\*{1,3})(?=\S)(.+?)(?<=\S)\1")
_UNDERSCORE_EMPHASIS = re.compile(r"(?<![\w])(_{1,3})(?=\S)(.+?)(?<=\S)\1(?!\w)")
_STRIKETHROUGH = re.compile(r"~~(?=\S)(.+?)(?<=\S)~~")
_REFERENCE_DEFINITION = re.compile(r"^ {0,3}\[([^\]]+)\]:\s*\S+")
_ATX_HEADING = re.compile(r"^ {0,3}(#{1,6})[ \t]+(.+?)[ \t]*$")
_HEADING_CLOSER = re.compile(r"(?:^|[ \t]+)#+$")
_HEADING_ATTRIBUTES = re.compile(r"[ \t]*\{#[^}]*\}$")
_FENCE_OPENER = re.compile(r"^\s*(`{3,}|~{3,})(.*)$")
_TABLE_SEPARATOR = re.compile(r"^\s*\|?\s*:?-+:?\s*(\|\s*:?-+:?\s*)*\|?\s*$")
_UNESCAPED_PIPE = re.compile(r"(?<!\\)\|")
_WHITESPACE = re.compile(r"\s+")


def collapse_whitespace(text: str) -> str:
    return _WHITESPACE.sub(" ", text).strip()


def strip_front_matter(markdown: str) -> str:
    lines = markdown.split("\n")
    if lines and lines[0].rstrip("\r").strip() == "---":
        for index in range(1, len(lines)):
            if lines[index].rstrip("\r").strip() in ("---", "..."):
                return "\n".join(lines[index + 1:])
    return markdown


def normalize_inline(text: str, reference_labels: FrozenSet[str] = frozenset()) -> str:
    protected: List[str] = []

    def protect(value: str) -> str:
        protected.append(value)
        return f"\ue000{len(protected) - 1}\ue001"

    def protect_code(match: "re.Match[str]") -> str:
        content = match.group(2)
        if len(content) > 2 and content[0] == " " and content[-1] == " " and content.strip():
            content = content[1:-1]
        return protect(content)

    def shortcut(match: "re.Match[str]") -> str:
        return match.group(1) if match.group(1).lower() in reference_labels else match.group(0)

    text = _CODE_SPAN.sub(protect_code, text)
    text = _ESCAPE.sub(lambda match: protect(match.group(1)), text)
    text = _IMAGE.sub(" ", text)
    text = _INLINE_LINK.sub(r"\1", text)
    text = _REFERENCE_LINK.sub(r"\1", text)
    text = _SHORTCUT_LINK.sub(shortcut, text)
    text = _AUTOLINK.sub(r"\1", text)
    text = _LINE_BREAK_TAG.sub(" ", text)
    text = _HTML_TAG.sub("", text)
    text = _STAR_EMPHASIS.sub(r"\2", text)
    text = _UNDERSCORE_EMPHASIS.sub(r"\2", text)
    text = _STRIKETHROUGH.sub(r"\1", text)
    text = html.unescape(text)
    text = _PLACEHOLDER.sub(lambda match: protected[int(match.group(1))], text)
    return collapse_whitespace(text)


def split_table_cells(line: str) -> List[str]:
    stripped = line.strip()
    if stripped.startswith("|"):
        stripped = stripped[1:]
    if stripped.endswith("|") and not stripped.endswith("\\|"):
        stripped = stripped[:-1]
    return [cell.replace("\\|", "|") for cell in _UNESCAPED_PIPE.split(stripped)]


def starts_table(lines: Sequence[str], index: int) -> bool:
    if index + 1 >= len(lines) or "|" not in lines[index]:
        return False
    separator = lines[index + 1]
    if "|" not in separator or not _TABLE_SEPARATOR.match(separator):
        return False
    return len(split_table_cells(lines[index])) == len(split_table_cells(separator))


def closes_fence(line: str, fence: Tuple[str, int]) -> bool:
    stripped = line.strip()
    character, length = fence
    return len(stripped) >= length and set(stripped) == {character}


def opens_fence(line: str) -> Optional[Tuple[str, int]]:
    match = _FENCE_OPENER.match(line)
    if match is None:
        return None
    marker = match.group(1)
    if marker[0] == "`" and "`" in match.group(2):
        return None
    return marker[0], len(marker)


def heading_text(raw: str) -> str:
    without_attributes = _HEADING_ATTRIBUTES.sub("", raw)
    return _HEADING_CLOSER.sub("", without_attributes)


def extract_expected(markdown: str) -> List[ExpectedItem]:
    lines = [line.rstrip("\r") for line in strip_front_matter(markdown).split("\n")]
    labels = frozenset(
        match.group(1).lower() for match in map(_REFERENCE_DEFINITION.match, lines) if match is not None
    )
    items: List[ExpectedItem] = []
    fence: Optional[Tuple[str, int]] = None
    headings_seen = 0
    index = 0
    while index < len(lines):
        line = lines[index]
        if fence is not None:
            if closes_fence(line, fence):
                fence = None
            elif line.strip():
                items.append(ExpectedItem(CODE_LINE, collapse_whitespace(line)))
            index += 1
            continue
        fence = opens_fence(line)
        heading = _ATX_HEADING.match(line)
        if fence is not None:
            index += 1
        elif heading is not None:
            text = normalize_inline(heading_text(heading.group(2)), labels)
            if text:
                leading = len(heading.group(1)) == 1 and headings_seen == 0
                items.append(ExpectedItem(HEADING, text, may_be_title=leading))
            headings_seen += 1
            index += 1
        elif starts_table(lines, index):
            collect_table_row(lines[index], labels, items)
            index = collect_table_body(lines, index + 2, labels, items)
        else:
            index += 1
    return items


def collect_table_row(line: str, labels: FrozenSet[str], items: List[ExpectedItem]) -> None:
    for cell in split_table_cells(line):
        text = normalize_inline(cell, labels)
        if text:
            items.append(ExpectedItem(TABLE_CELL, text))


def collect_table_body(
    lines: Sequence[str], index: int, labels: FrozenSet[str], items: List[ExpectedItem]
) -> int:
    while index < len(lines) and lines[index].strip() and "|" in lines[index]:
        collect_table_row(lines[index], labels, items)
        index += 1
    return index


_BLOCK_TAGS = frozenset(
    {
        "address", "article", "aside", "blockquote", "br", "dd", "div", "dl", "dt", "figcaption",
        "figure", "footer", "h1", "h2", "h3", "h4", "h5", "h6", "header", "hr", "li", "main",
        "nav", "ol", "p", "pre", "section", "table", "tbody", "td", "tfoot", "th", "thead", "tr",
        "ul",
    }
)
_HIDDEN_TAGS = frozenset({"script", "style", "template"})


_STRUCTURE_BY_TAG = {
    "h1": HEADING, "h2": HEADING, "h3": HEADING, "h4": HEADING, "h5": HEADING, "h6": HEADING,
    "th": TABLE_CELL, "td": TABLE_CELL,
    "pre": CODE_LINE, "code": CODE_LINE,
}


class _VisibleTextParser(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.title: List[str] = []
        self.structures: Dict[str, Set[str]] = {kind: set() for kind in (HEADING, TABLE_CELL, CODE_LINE)}
        self._open: List[Tuple[str, List[str]]] = []
        self._hidden: Optional[str] = None
        self._in_title = False

    def handle_starttag(self, tag: str, attrs: List[Tuple[str, Optional[str]]]) -> None:
        if tag in _HIDDEN_TAGS:
            self._hidden = tag
        elif tag == "title":
            self._in_title = True
        if tag in _STRUCTURE_BY_TAG:
            self._open.append((tag, []))
        self._separate(tag)

    def handle_endtag(self, tag: str) -> None:
        if tag == self._hidden:
            self._hidden = None
        elif tag == "title":
            self._in_title = False
        self._separate(tag)
        for position in range(len(self._open) - 1, -1, -1):
            if self._open[position][0] == tag:
                self._close(self._open.pop(position))
                break

    def handle_data(self, data: str) -> None:
        if self._hidden is not None:
            return
        if self._in_title:
            self.title.append(data)
        for _, chunks in self._open:
            chunks.append(data)

    def _separate(self, tag: str) -> None:
        if tag in _BLOCK_TAGS:
            for _, chunks in self._open:
                chunks.append("\n" if tag == "br" else " ")

    def _close(self, collected: Tuple[str, List[str]]) -> None:
        tag, chunks = collected
        kind = _STRUCTURE_BY_TAG[tag]
        text = "".join(chunks)
        texts = text.split("\n") if kind == CODE_LINE else [text]
        self.structures[kind].update(collapsed for collapsed in map(collapse_whitespace, texts) if collapsed)


def extract_page_text(document: str) -> PageText:
    parser = _VisibleTextParser()
    parser.feed(document)
    parser.close()
    structures = {kind: frozenset(texts) for kind, texts in parser.structures.items()}
    return PageText(collapse_whitespace("".join(parser.title)), structures)


def missing_items(items: Sequence[ExpectedItem], page: PageText) -> List[ExpectedItem]:
    unique = list(dict.fromkeys(items))
    return [
        item
        for item in unique
        if item.text not in page.structures[item.kind] and not (item.may_be_title and item.text in page.title)
    ]


def clip(text: str) -> str:
    return text if len(text) <= MAX_ITEM_WIDTH else text[: MAX_ITEM_WIDTH - 3] + "..."


def describe_missing(row: PageRow, missing: Sequence[ExpectedItem], total: int) -> str:
    shown = "; ".join(f"{item.kind} {clip(item.text)!r}" for item in missing[:MAX_ITEMS_PER_PAGE])
    hidden = len(missing) - MAX_ITEMS_PER_PAGE
    suffix = f"; (+{hidden} more)" if hidden > 0 else ""
    return f"{row.source} -> docs/{row.output}: {len(missing)} of {total} items missing: {shown}{suffix}"


def check_fidelity(ctx: Context) -> CheckResult:
    result = CheckResult("fidelity")
    pages = skipped = items_checked = missing_total = 0
    for row in ctx.rows:
        if row.excluded or not row.source.endswith(".md") or not row.output.endswith(".html"):
            continue
        source, output = ctx.repo / row.source, ctx.docs_dir / row.output
        if not source.is_file() or not output.is_file():
            skipped += 1
            continue
        items = list(dict.fromkeys(extract_expected(read_lossy(source))))
        missing = missing_items(items, extract_page_text(read_lossy(output)))
        pages += 1
        items_checked += len(items)
        missing_total += len(missing)
        if missing:
            result.fail(describe_missing(row, missing, len(items)))
    result.summary = f"{pages} pages, {items_checked} items checked, {missing_total} missing"
    if skipped:
        result.notes.append(f"{skipped} page(s) skipped because source or output is missing (see inventory)")
    return result


def build_context(site: Path, repo: Path, prefix: str) -> Context:
    if not site.is_dir():
        raise InputError(f"--site is not a directory: {site}")
    if not repo.is_dir():
        raise InputError(f"--repo is not a directory: {repo}")
    if not (prefix.startswith("/") and prefix.endswith("/")):
        raise InputError(f"--prefix must start and end with '/': {prefix!r}")
    return Context(
        site=site.resolve(),
        repo=repo.resolve(),
        prefix=prefix,
        rows=load_pages(repo / "docs-site" / "pages.tsv"),
        asset_hashes=load_asset_hashes(repo / "docs-site" / "verify" / "external-assets.sha256"),
    )


def run_checks(ctx: Context) -> List[CheckResult]:
    docs_files = list_files(ctx.docs_dir)
    return [
        check_game(ctx),
        check_inventory(ctx),
        check_links(ctx, docs_files),
        check_empty_files(ctx, docs_files),
        check_external_assets(ctx),
        check_fidelity(ctx),
    ]


def format_report(results: Sequence[CheckResult]) -> str:
    lines: List[str] = []
    for result in results:
        status = "PASS" if result.passed else "FAIL"
        lines.append(f"[{status}] {result.name}: {result.summary}")
        lines.extend(f"    note: {note}" for note in result.notes)
        lines.extend(f"    - {failure}" for failure in result.failures[:MAX_LISTED])
        if len(result.failures) > MAX_LISTED:
            lines.append(f"    ... and {len(result.failures) - MAX_LISTED} more failures")
    passed = sum(1 for result in results if result.passed)
    lines.append(f"Result: {'PASSED' if passed == len(results) else 'FAILED'} ({passed}/{len(results)} checks passed)")
    return "\n".join(lines)


def parse_arguments(argv: Sequence[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Validate the composed GitHub Pages artifact.")
    parser.add_argument("--site", required=True, type=Path, help="composed _site directory")
    parser.add_argument("--repo", required=True, type=Path, help="repository root")
    parser.add_argument("--prefix", required=True, help="Pages path prefix, e.g. /validation-of-oop/")
    return parser.parse_args(argv)


def main(argv: Optional[Sequence[str]] = None) -> int:
    try:
        arguments = parse_arguments(sys.argv[1:] if argv is None else argv)
    except SystemExit as exit_request:
        return 0 if exit_request.code in (0, None) else 2
    try:
        ctx = build_context(arguments.site, arguments.repo, arguments.prefix)
    except InputError as error:
        print(f"error: {error}", file=sys.stderr)
        return 2
    results = run_checks(ctx)
    print(format_report(results))
    return 0 if all(result.passed for result in results) else 1


if __name__ == "__main__":
    sys.exit(main())
