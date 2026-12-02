from __future__ import annotations

import hashlib
import io
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from typing import Dict, Tuple

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import validate_site  # noqa: E402

PREFIX = "/validation-of-oop/"
VENDOR_BYTES = b"console.log('vendor');\n"

GUIDE_MARKDOWN = """---
title: Guide
---

# Guide

## Install

| Name | Value |
|------|-------|
| alpha | **beta** |

```bash
run --fast
```
"""

GUIDE_HTML = """<html><head><title>Guide | Docs</title></head><body>
<h1>Guide</h1><h2 id="install">Install</h2>
<table><tr><th>Name</th><th>Value</th></tr><tr><td>alpha</td><td><strong>beta</strong></td></tr></table>
<pre><code>run --fast</code></pre>
<a href="../index.html#home">home</a>
</body></html>
"""

DOCS_INDEX_HTML = """<html><body><h1 id="home">Docs</h1>
<a href="guia/">guide</a>
<a href="/validation-of-oop/">game</a>
<a href="https://juans-castellanosr.github.io/validation-of-oop/docs/guia/index.html#install">abs</a>
<a href="https://example.org/page">ext</a>
<a href="mailto:someone@example.org">mail</a>
<link rel="stylesheet" href="style.css">
</body></html>
"""

STYLE_CSS = ".a { background: url('assets/vendor.js'); }\n"
PAGES_TSV = (
    "# source\toutput\ttitle\n"
    "\n"
    "docs/guia.md\tguia/index.html\tGuide\n"
    "docs/notes.txt\tEXCLUDED\tnot a page\n"
)


def write(path: Path, content: "str | bytes") -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(content, str):
        path.write_text(content, encoding="utf-8")
    else:
        path.write_bytes(content)


def build_jar(main_class: str) -> bytes:
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w") as archive:
        archive.writestr("META-INF/MANIFEST.MF", f"Manifest-Version: 1.0\r\nMain-Class: {main_class}\r\n")
    return buffer.getvalue()


def build_valid_tree(root: Path) -> Tuple[Path, Path]:
    site, repo = root / "_site", root / "repo"
    web = {"index.html": "<html>game</html>", "game-worker.js": "w", "replay.js": "r", "metrics.js": "m"}
    for name, content in web.items():
        write(repo / "web" / name, content)
        write(site / name, content)
    write(site / "ancient-seas.jar", build_jar(validate_site.MAIN_CLASS))
    write(site / ".nojekyll", b"")
    write(repo / "docs" / "guia.md", GUIDE_MARKDOWN)
    write(repo / "docs" / "notes.txt", "notes")
    write(repo / "docs-site" / "pages.tsv", PAGES_TSV)
    digest = hashlib.sha256(VENDOR_BYTES).hexdigest()
    write(repo / "docs-site" / "verify" / "external-assets.sha256", f"{digest}  assets/vendor.js\n")
    write(site / "docs" / "index.html", DOCS_INDEX_HTML)
    write(site / "docs" / "guia" / "index.html", GUIDE_HTML)
    write(site / "docs" / "style.css", STYLE_CSS)
    write(site / "docs" / "assets" / "vendor.js", VENDOR_BYTES)
    return site, repo


class SiteTestCase(unittest.TestCase):
    site: Path
    repo: Path

    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.site, self.repo = build_valid_tree(Path(temporary.name))

    def results(self) -> Dict[str, validate_site.CheckResult]:
        ctx = validate_site.build_context(self.site, self.repo, PREFIX)
        return {result.name: result for result in validate_site.run_checks(ctx)}

    def failures_of(self, check: str) -> str:
        return "\n".join(self.results()[check].failures)

    def write_site(self, relative: str, content: "str | bytes") -> None:
        write(self.site / relative, content)

    def write_repo(self, relative: str, content: "str | bytes") -> None:
        write(self.repo / relative, content)
