# Documentation site build

Standalone Gradle build that turns the repository's `README.md` and `docs/` into the Orchid site published under
`https://juans-castellanosr.github.io/validation-of-oop/docs/`. It is not part of the application build: the root
`settings.gradle.kts` does not include it.

```bash
./gradlew -p docs-site siteBuild
```

The result is `docs-site/build/site/`, the root of the published `docs/` folder. Requirements: a JDK 17 that Gradle can
find (CI uses `actions/setup-java` with Temurin 17; locally pass
`-Porg.gradle.java.installations.paths=<jdk17 dir>` on the command line, never commit it) and network access to JitPack,
Maven Central, the Gradle plugin portal, `github.com`, `unpkg.com`, `cdnjs.cloudflare.com` and `use.fontawesome.com`.

Gradle properties: `siteBaseUrl` (default `https://juans-castellanosr.github.io/validation-of-oop/docs/`) and
`siteRepositoryBlobUrl` (default `https://github.com/juans-castellanosr/validation-of-oop/blob/main/`, where links to
non-hosted files such as the `.mmd` sources point).

## Pipeline

| Task            | What it does                                                                                           |
| --------------- | ------------------------------------------------------------------------------------------------------ |
| `siteStage`     | Builds Orchid's `--src` tree in `build/orchid-src` (see below).                                        |
| `orchidBuild`   | Runs Orchid 0.21.1 (theme Copper; modules Core, Wiki, Pages, Copper, Search, SyntaxHighlighter).       |
| `stabilizeSite` | Copies the output to `build/site`, flattening the theme directory `Copper/<hex>/` into `Copper/`.      |
| `verifySite`    | Fails on empty files and files of unknown origin, and checks the build-time downloads against `verify/external-assets.sha256`. |
| `siteBuild`     | Lifecycle task over all of the above.                                                                  |

`stabilizeSite` exists because Orchid names that directory after the theme object's identity hash, which changes on every
run and would make the checksums of the files inside it impossible to pin. The theme name is defined once in
`build.gradle.kts` and passed to Orchid, `stabilizeSite` and `verifySite`.

Tests: `./gradlew -p docs-site :buildSrc:test` runs the JUnit tests of the build logic (link rewriting, staging, origin
audit) under the same `gradle/verification-metadata.xml` as the build; `python3 -I -m unittest discover -s
docs-site/verify/tests` runs the validator tests.

## Build logic notes

- Orchid runs Pebble over every page, so staged repository text sits inside a `verbatim` fence. A page containing an
  `endverbatim` tag fails the stage.
- `assets/media/` is the only directory Orchid copies to the site on its own; elsewhere an asset is emitted only if a
  page asks for it, so `pages.tsv` maps assets there.
- Orchid requires `summary.md` per wiki section; `src/orchid` authors it as `contents.md`. Its links name sibling pages
  for Orchid, not repository files, so they are not rewritten. Orchid takes a page title from the summary link, so the
  stage compares it with `pages.tsv`.
- A hand-written wiki page links to the pages of its section by bare file name (`uml-app.md`); the stage resolves those
  against the hand-written pages and the repository pages that `pages.tsv` places in that section.
- Links inside fenced code blocks and inline code spans are examples and are left untouched.
- `orchidBuild` passes `--add-opens=java.base/java.lang` because Guice 4.2.3 (cglib) calls `ClassLoader.defineClass`
  reflectively, which JDK 17 forbids otherwise. `java.io.tmpdir` points into `build/` because Orchid unpacks native
  libraries (jansi) there. Orchid's HTTP client (OkHttp) ignores Gradle's proxy settings, hence the `HTTPS_PROXY`
  forwarding below. Orchid exits 0 after a failed download and leaves an empty file, so `orchidBuild` fails on empty
  output files; without that, Gradle would cache the broken output as up to date.
- `docs.css` (published as `Copper/assets/css/docs.css`) breaks long link text and wide headings so narrow screens do
  not scroll sideways, lets wide tables scroll inside the article, and darkens Copper's link colour (3.1:1 on white) to
  the primary colour (5.5:1) to meet WCAG AA (4.5:1).
- `settings.gradle.kts` takes only `com.github.orchidhq.Orchid` from JitPack (Orchid 0.21.1 is published nowhere else)
  and excludes `com.eden` from Maven Central because `eden-libs` supplies it; resolving it remotely is a bug.
- `eden-libs` compiles with `--release 8` because the upstream sources target Java 7 and 8 is the oldest release JDK 17
  emits; Kotlin's JVM target matches. Each `fetch-*` task downloads one pinned archive, refuses it unless the SHA-256
  matches and strips the archive's top-level directory. Its inputs fully determine its output, so Gradle skips or
  caches it.

## Where to write content

Nothing under `docs/` is copied into `docs-site/`: the staging task reads `README.md` and `docs/**` in place, so the
repository stays the single source of truth. Orchid-only files are hand-written in `docs-site/src/orchid/`:

- `homepage.md`: the landing page (currently navigation only).
- `wiki/<section>/contents.md`: each section's table of contents, staged as Orchid's required `summary.md`. The link text
  is the page title and must equal the title in `pages.tsv` for repository-backed pages (the build checks it).
- `wiki/arquitectura/uml-<name>.md`: one page per UML diagram; write prose above the embedded image.
- `config.yml`: site name, top menu, sidebar, search, wiki sections.

In those hand-written Markdown files, links to repository files are written repo-relative from the repository root (for
example `docs/uml/svg/app.svg` or `docs/manual-visitante.md`); staging rewrites them to site URLs.

## `pages.tsv`

Maps every repository file the site uses: `source<TAB>output<TAB>title`. `output` is the generated `index.html` of a page
(`wiki/<section>/<slug>/index.html`), the path of a copied asset (under `assets/media/`, the only directory Orchid copies
on its own), or `EXCLUDED`. `title` is the page title, `-` for assets, or the reason for an exclusion. `siteStage` fails
if a file under `docs/` is neither mapped nor `EXCLUDED`, if a mapped source is missing, or if a link in any staged file
points at something not listed.

Link rewriting applies to inline links and reference definitions outside code: a link to a mapped page becomes its URL
under `siteBaseUrl` (anchors are kept), a link to an asset becomes the asset URL, and a link to an `EXCLUDED` source
becomes a GitHub URL under `siteRepositoryBlobUrl`. Anchors match what Orchid generates (lowercased, punctuation removed).

The README is kept whole as one page (`wiki/inicio/ancient-seas`) instead of being split by section: its anchors, such as
`#speciescsv` linked from the administrator manual, stay valid and no section can be lost. The landing page is the
Orchid homepage.

## Supply chain

- `gradle/verification-metadata.xml` holds a SHA-256 for every external artifact, plugins included. One file covers the
  whole build, `eden-libs` included. Regenerate after changing a dependency:
  `./gradlew -p docs-site --write-verification-metadata sha256 siteBuild --rerun-tasks` and review the diff.
- Repositories: JitPack only for `com.github.orchidhq.Orchid`, Maven Central for everything else, the plugin portal for
  plugins, with `FAIL_ON_PROJECT_REPOS`.
- `eden-libs/` compiles `com.eden:Common:1.12.1`, `Clog:2.0.7`, `Clog4j:2.0.7` and `krow:0.1.13` from the official
  sources. `fetch-*` tasks download pinned commit archives, verify their SHA-256 and fail on a mismatch; they are
  up-to-date aware. Composite-build dependency substitution wires them into Orchid's dependency graph, so no jar is
  committed and no local Maven repository exists. See `THIRD_PARTY_NOTICES.md`.
- Orchid downloads Font Awesome, jQuery and lunr at build time and silently writes an empty file when a download fails.
  `verify/external-assets.sha256` (`sha256sum` format, paths relative to `build/site`) pins them. lunr is requested
  unversioned from unpkg, so a new lunr release fails the build until the pin is updated on purpose.
  To update a pin: `sha256sum` the file in `build/site` after reviewing it.
- Every file under `build/site` must have a known origin, checked by `verifySite`: generated output (`*.html`,
  `meta/*.json`, `sitemap*.xml`, `robots.txt`), a staged source file, a resource in an Orchid jar (`.scss` published as
  `.css`; theme files live under `Copper/`), or a pinned download. Anything else fails as an unpinned download. This rule
  lives in Gradle because it needs the jars; the Python validator re-checks only the pinned files (missing, empty,
  SHA-256) on the composed artifact.
- If `HTTPS_PROXY` is set, the Orchid JVM receives it as `http(s).proxyHost/proxyPort` system properties (its HTTP client
  ignores Gradle's proxy settings). Credentials in the URL are not forwarded because that client cannot send them.

## Kotlin standard library decision

krow is compiled by Kotlin 2.4. First attempt: the lowest `languageVersion`/`apiVersion` (2.0) against the 1.3.72 stdlib
Orchid declares. It compiled, but Orchid's build metrics failed at run time with
`NoClassDefFoundError: kotlin/enums/EnumEntriesKt`: Kotlin 2.x compiles enums (krow's `VerticalAlignment` and
`HorizontalAlignment`) against `kotlin.enums.EnumEntries`, which the 1.3.72 stdlib lacks. The stdlib is therefore pinned
explicitly to `2.4.21` in `eden-libs/krow/build.gradle.kts`, the compiler's own version, and Gradle's conflict resolution
upgrades Orchid's 1.3.72 to it. The rest of Orchid is compiled for old stdlibs and runs on the newer one.

## Known limits

- Orchid's own interface strings ("Search Results", "Previous", "Next") and its logo come from the theme and are not
  translated or replaced.
- Link rewriting treats a backtick as toggling an inline code span, so a literal `](path)` inside code that itself
  contains a backtick would be rewritten.
