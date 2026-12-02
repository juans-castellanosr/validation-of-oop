from __future__ import annotations

import contextlib
import hashlib
import io
import unittest

from site_fixture import PREFIX, VENDOR_BYTES, SiteTestCase, build_jar, validate_site


class ValidTreeTest(SiteTestCase):
    def test_every_check_passes(self) -> None:
        for name, result in self.results().items():
            self.assertEqual([], result.failures, name)

    def test_external_hosts_are_listed_not_fetched(self) -> None:
        notes = self.results()["links"].notes
        self.assertEqual(["external host: example.org (1)"], notes)


class GameCheckTest(SiteTestCase):
    def test_missing_game_file_fails(self) -> None:
        (self.site / "replay.js").unlink()
        self.assertIn("missing replay.js", self.failures_of("game"))

    def test_modified_index_fails(self) -> None:
        self.write_site("index.html", "<html>tampered</html>")
        self.assertIn("index.html differs from web/index.html", self.failures_of("game"))

    def test_jar_with_wrong_main_class_fails(self) -> None:
        self.write_site("ancient-seas.jar", build_jar("other.Main"))
        self.assertIn("Main-Class", self.failures_of("game"))

    def test_jar_that_is_not_a_zip_fails(self) -> None:
        self.write_site("ancient-seas.jar", b"not a zip")
        self.assertIn("not a usable jar", self.failures_of("game"))

    def test_folded_manifest_line_is_unfolded(self) -> None:
        main_class = validate_site.MAIN_CLASS
        self.write_site("ancient-seas.jar", build_jar(main_class[:10] + "\r\n " + main_class[10:]))
        self.assertEqual([], self.results()["game"].failures)


class InventoryCheckTest(SiteTestCase):
    def test_unmapped_doc_fails(self) -> None:
        self.write_repo("docs/extra.md", "# Extra\n")
        self.assertIn("unmapped: docs/extra.md", self.failures_of("inventory"))

    def test_missing_output_fails(self) -> None:
        (self.site / "docs" / "guia" / "index.html").unlink()
        self.assertIn("missing output docs/guia/index.html", self.failures_of("inventory"))

    def test_empty_output_fails(self) -> None:
        self.write_site("docs/guia/index.html", "")
        self.assertIn("empty output", self.failures_of("inventory"))

    def test_missing_source_fails(self) -> None:
        self.write_repo("docs-site/pages.tsv", "docs/guia.md\tguia/index.html\tG\ndocs/notes.txt\tEXCLUDED\tr\ndocs/ghost.md\tEXCLUDED\tr\n")
        self.assertIn("source does not exist: docs/ghost.md", self.failures_of("inventory"))

    def test_duplicate_source_fails(self) -> None:
        self.write_repo("docs-site/pages.tsv", "docs/guia.md\tguia/index.html\tG\ndocs/guia.md\tguia/index.html\tG\ndocs/notes.txt\tEXCLUDED\tr\n")
        self.assertIn("duplicate source", self.failures_of("inventory"))

    def test_missing_docs_index_fails(self) -> None:
        (self.site / "docs" / "index.html").unlink()
        self.assertIn("docs/index.html is missing", self.failures_of("inventory"))


class LinksCheckTest(SiteTestCase):
    def test_broken_link_fails(self) -> None:
        self.write_site("docs/broken.html", '<a href="nowhere.html">x</a>')
        self.assertIn("target not found: docs/nowhere.html", self.failures_of("links"))

    def test_broken_anchor_fails(self) -> None:
        self.write_site("docs/broken.html", '<a href="guia/#missing">x</a>')
        self.assertIn("anchor #missing not found", self.failures_of("links"))

    def test_same_page_anchor_is_checked(self) -> None:
        self.write_site("docs/page.html", '<h1 id="a"></h1><a href="#a">ok</a><a href="#b">bad</a>')
        failures = self.failures_of("links")
        self.assertIn("anchor #b", failures)
        self.assertNotIn("anchor #a ", failures)

    def test_query_only_reference_checks_its_fragment(self) -> None:
        self.write_site("docs/page.html", '<h1 id="a"></h1><a href="?view=all#a">ok</a><a href="?view=all#missing">bad</a>')
        failures = self.failures_of("links")
        self.assertIn("anchor #missing", failures)
        self.assertNotIn("anchor #a ", failures)

    def test_query_only_and_empty_references_without_fragment_are_valid(self) -> None:
        self.write_site("docs/page.html", '<a href="?view=all">q</a><a href="">e</a><a href="#">t</a>')
        self.assertEqual([], self.results()["links"].failures)

    def test_known_javadoc_defect_is_a_note_not_a_failure(self) -> None:
        self.write_site("docs/api/stylesheet.css", "@import url('resources/fonts/dejavu.css');")
        links = self.results()["links"]
        self.assertEqual([], links.failures)
        self.assertTrue(any("known JDK 17 javadoc defect" in note for note in links.notes))

    def test_same_dangling_reference_elsewhere_still_fails(self) -> None:
        self.write_site("docs/other.css", "@import url('resources/fonts/dejavu.css');")
        self.assertIn("target not found", self.failures_of("links"))

    def test_name_attribute_counts_as_anchor(self) -> None:
        self.write_site("docs/page.html", '<a name="legacy"></a><a href="#legacy">ok</a>')
        self.assertEqual([], self.results()["links"].failures)

    def test_root_relative_path_without_prefix_fails(self) -> None:
        self.write_site("docs/broken.html", '<a href="/docs/index.html">x</a>')
        self.assertIn("outside the site prefix", self.failures_of("links"))

    def test_root_relative_path_with_prefix_resolves_to_game_root(self) -> None:
        self.write_site("docs/ok.html", f'<a href="{PREFIX}index.html">x</a><a href="{PREFIX}ancient-seas.jar">j</a>')
        self.assertEqual([], self.results()["links"].failures)

    def test_absolute_url_on_site_host_outside_prefix_fails(self) -> None:
        self.write_site("docs/broken.html", '<a href="https://juans-castellanosr.github.io/other/">x</a>')
        self.assertIn("outside the site prefix", self.failures_of("links"))

    def test_path_escaping_the_site_fails(self) -> None:
        self.write_site("docs/broken.html", '<a href="../../../etc/passwd">x</a>')
        self.assertIn("leaves the site", self.failures_of("links"))

    def test_css_url_is_checked(self) -> None:
        self.write_site("docs/style.css", ".a { background: url(missing.png); }")
        self.assertIn("docs/style.css: 'missing.png': target not found", self.failures_of("links"))

    def test_srcset_and_inline_style_are_checked(self) -> None:
        self.write_site("docs/img.html", '<img srcset="a.png 1x, b.png 2x"><p style="background:url(c.png)">')
        failures = self.failures_of("links")
        for name in ("a.png", "b.png", "c.png"):
            self.assertIn(name, failures)

    def test_ignored_schemes_and_empty_fragment_pass(self) -> None:
        self.write_site("docs/ok.html", '<a href="tel:1">t</a><a href="javascript:void(0)">j</a><a href="data:text/plain,a,b">d</a><a href="#">top</a>')
        self.assertEqual([], self.results()["links"].failures)


class EmptyFilesCheckTest(SiteTestCase):
    def test_zero_byte_file_fails(self) -> None:
        self.write_site("docs/assets/empty.txt", b"")
        self.assertIn("zero-byte file: docs/assets/empty.txt", self.failures_of("empty files"))


class ExternalAssetsCheckTest(SiteTestCase):
    def test_hash_mismatch_fails(self) -> None:
        self.write_site("docs/assets/vendor.js", b"changed")
        self.assertIn("sha256 mismatch for docs/assets/vendor.js", self.failures_of("external assets"))

    def test_missing_asset_fails(self) -> None:
        (self.site / "docs" / "assets" / "vendor.js").unlink()
        self.assertIn("missing external asset", self.failures_of("external assets"))

    def test_empty_asset_fails(self) -> None:
        self.write_site("docs/assets/vendor.js", b"")
        self.assertIn("empty external asset docs/assets/vendor.js", self.failures_of("external assets"))

    def test_second_pinned_asset_with_star_marker_passes(self) -> None:
        self.write_site("docs/unpkg.com/x.js", b"x")
        vendor = hashlib.sha256(VENDOR_BYTES).hexdigest()
        extra = hashlib.sha256(b"x").hexdigest()
        self.write_repo(
            "docs-site/verify/external-assets.sha256",
            f"{vendor}  assets/vendor.js\n{extra} *unpkg.com/x.js\n",
        )
        self.assertEqual([], self.results()["external assets"].failures)


class FidelityCheckTest(SiteTestCase):
    def test_missing_heading_fails(self) -> None:
        self.write_site("docs/guia/index.html", "<title>Guide</title><h1>Guide</h1><table><tr><td>alpha</td><td>beta</td></tr></table><pre>run --fast</pre>")
        self.assertIn("heading 'Install'", self.failures_of("fidelity"))

    def test_missing_table_cell_fails(self) -> None:
        self.write_site("docs/guia/index.html", "<h1>Guide</h1><h2>Install</h2><td>alpha</td><pre>run --fast</pre>")
        self.assertIn("table cell 'beta'", self.failures_of("fidelity"))

    def test_missing_code_line_fails(self) -> None:
        self.write_site("docs/guia/index.html", "<h1>Guide</h1><h2>Install</h2><td>alpha</td><td>beta</td>")
        self.assertIn("code line 'run --fast'", self.failures_of("fidelity"))

    def test_leading_h1_may_appear_only_as_title(self) -> None:
        self.write_site("docs/guia/index.html", "<title>Guide</title><h2>Install</h2><th>Name</th><th>Value</th><td>alpha</td><td>beta</td><pre>run --fast</pre>")
        self.assertEqual([], self.results()["fidelity"].failures)

    def test_missing_table_header_cell_fails(self) -> None:
        self.write_site("docs/guia/index.html", "<h1>Guide</h1><h2>Install</h2><th>Name</th><td>alpha</td><td>beta</td><pre>run --fast</pre>")
        self.assertIn("table cell 'Value'", self.failures_of("fidelity"))

    def test_heading_is_not_satisfied_by_longer_heading(self) -> None:
        self.write_site("docs/guia/index.html", "<h1>Guide</h1><h2>Installation instructions</h2><th>Name</th><th>Value</th><td>alpha</td><td>beta</td><pre>run --fast</pre>")
        self.assertIn("heading 'Install'", self.failures_of("fidelity"))

    def test_heading_text_in_a_paragraph_is_not_a_heading(self) -> None:
        self.write_site("docs/guia/index.html", "<h1>Guide</h1><p>Install</p><th>Name</th><th>Value</th><td>alpha</td><td>beta</td><pre>run --fast</pre>")
        self.assertIn("heading 'Install'", self.failures_of("fidelity"))

    def test_table_cell_is_not_satisfied_by_longer_cell(self) -> None:
        self.write_site("docs/guia/index.html", "<h1>Guide</h1><h2>Install</h2><th>Name</th><th>Value</th><td>alpha</td><td>betamax</td><pre>run --fast</pre>")
        self.assertIn("table cell 'beta'", self.failures_of("fidelity"))

    def test_code_line_is_not_satisfied_by_longer_line(self) -> None:
        self.write_site("docs/guia/index.html", "<h1>Guide</h1><h2>Install</h2><th>Name</th><th>Value</th><td>alpha</td><td>beta</td><pre>run --fast now</pre>")
        self.assertIn("code line 'run --fast'", self.failures_of("fidelity"))

    def test_code_lines_match_individual_rendered_lines(self) -> None:
        self.write_repo("docs/guia.md", "# Guide\n\n```\none\ntwo\n```\n")
        self.write_site("docs/guia/index.html", "<h1>Guide</h1><pre><code>one\ntwo\n</code></pre>")
        self.assertEqual([], self.results()["fidelity"].failures)

    def test_non_leading_heading_is_not_satisfied_by_title(self) -> None:
        self.write_site("docs/guia/index.html", "<title>Install</title><h1>Guide</h1><td>alpha</td><td>beta</td><pre>run --fast</pre>")
        self.assertIn("heading 'Install'", self.failures_of("fidelity"))

    def test_script_text_is_not_visible_content(self) -> None:
        self.write_site("docs/guia/index.html", "<h1>Guide</h1><td>alpha</td><td>beta</td><pre>run --fast</pre><script>var h='Install'</script>")
        self.assertIn("heading 'Install'", self.failures_of("fidelity"))

    def test_listing_is_capped_with_counts(self) -> None:
        body = "\n".join(f"## Section {number}" for number in range(12))
        self.write_repo("docs/guia.md", body)
        self.write_site("docs/guia/index.html", "<p>nothing</p>")
        failure = self.failures_of("fidelity")
        self.assertIn("12 of 12 items missing", failure)
        self.assertIn("(+7 more)", failure)


class CommandLineTest(SiteTestCase):
    def run_main(self, *arguments: str) -> int:
        with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            return validate_site.main(list(arguments))

    def arguments(self) -> list[str]:
        return ["--site", str(self.site), "--repo", str(self.repo), "--prefix", PREFIX]

    def test_valid_site_exits_zero(self) -> None:
        self.assertEqual(0, self.run_main(*self.arguments()))

    def test_validation_failure_exits_one(self) -> None:
        (self.site / "metrics.js").unlink()
        self.assertEqual(1, self.run_main(*self.arguments()))

    def test_missing_arguments_exit_two(self) -> None:
        self.assertEqual(2, self.run_main("--site", str(self.site)))

    def test_bad_prefix_exits_two(self) -> None:
        self.assertEqual(2, self.run_main("--site", str(self.site), "--repo", str(self.repo), "--prefix", "oop"))

    def test_malformed_pages_tsv_exits_two(self) -> None:
        self.write_repo("docs-site/pages.tsv", "only\ttwo\n")
        self.assertEqual(2, self.run_main(*self.arguments()))

    def test_malformed_hash_file_exits_two(self) -> None:
        self.write_repo("docs-site/verify/external-assets.sha256", "nothex  file\n")
        self.assertEqual(2, self.run_main(*self.arguments()))

    def test_report_groups_by_check_with_counts(self) -> None:
        buffer = io.StringIO()
        with contextlib.redirect_stdout(buffer):
            validate_site.main(self.arguments())
        report = buffer.getvalue()
        for name in ("game", "inventory", "links", "empty files", "external assets", "fidelity"):
            self.assertIn(f"[PASS] {name}:", report)
        self.assertIn("6/6 checks passed", report)


class NormalizationTest(unittest.TestCase):
    def test_inline_syntax_is_stripped(self) -> None:
        text = "**Bold** and `code_x` with [a link](http://x.y/z_(1)) &amp; ![img](p.png) <b>tag</b> snake_case"
        self.assertEqual("Bold and code_x with a link & tag snake_case", validate_site.normalize_inline(text))

    def test_escaped_characters_survive(self) -> None:
        self.assertEqual("2 * 3 * 4", validate_site.normalize_inline(r"2 \* 3 \* 4"))

    def test_extract_skips_fenced_headings_and_front_matter(self) -> None:
        markdown = "---\ntitle: T\n---\n# Top\n```\n# not a heading\n\n  indented   line\n```\n"
        items = [(item.kind, item.text) for item in validate_site.extract_expected(markdown)]
        self.assertEqual([("heading", "Top"), ("code line", "# not a heading"), ("code line", "indented line")], items)

    def test_table_with_escaped_pipe_and_empty_cell(self) -> None:
        markdown = "| a | b |\n|---|---|\n| x \\| y |  |\n"
        cells = [item.text for item in validate_site.extract_expected(markdown) if item.kind == "table cell"]
        self.assertEqual(["a", "b", "x | y"], cells)


if __name__ == "__main__":
    unittest.main()
