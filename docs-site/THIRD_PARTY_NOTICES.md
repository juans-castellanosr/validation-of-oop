# Third-party notices for the documentation build

The documentation site is generated with the software below. None of it is committed to this repository.

| Component                       | Version / source                                                | License      | How it is used                                              |
| ------------------------------- | --------------------------------------------------------------- | ------------ | ----------------------------------------------------------- |
| Orchid (Core, Wiki, Pages, Copper, Search, SyntaxHighlighter) | 0.21.1, JitPack, orchidhq/Orchid | LGPL-3.0     | Unmodified binaries run at build time. Their theme and search files are also copied, unmodified, into the published site: `Copper/assets/js/bulma.js`, `assets/js/orchidSearch.js`, `assets/css/orchidSearch.css`, `Copper/assets/css/extraCss.css` and the page templates' markup. Source: <https://github.com/orchidhq/Orchid/tree/0.21.1>; license text: `License.md` there. |
| Bulma                           | 0.7.1, bundled by Orchid Copper                                 | MIT          | Copied into the published site (`Copper/assets/css/bulma.css`; the file carries its license header). |
| bulma-accordion, bulma-tooltip  | Bundled by Orchid Copper; the files carry no version or license header | MIT, per their upstream project (Wikiki bulma-extensions) | Copied into the published site (`Copper/assets/css/bulma-accordion.min.css`, `bulma-tooltip.css`, `Copper/assets/js/bulma-accordion.min.js`). |
| bulma-tabs                      | Bundled by Orchid Copper (© 2019 Jens Törnell)                  | MIT          | Copied into the published site (`Copper/assets/js/bulma-tabs.js`; the file carries its license header). |
| Common (`com.eden:Common`)      | 1.12.1, copper-leaf/common @ `9c36d8414e82f0d4a9ec7d649f1ea3bbbf1cba31` | MIT          | Compiled from source at build time for Orchid.              |
| Clog, Clog4j (`com.eden`)       | 2.0.7, JavaEden/Clog @ `44699710f0611b57e1572464daab4876fc0644c7` | MIT          | Compiled from source at build time for Orchid.              |
| krow (`com.eden:krow`)          | 0.1.13, copper-leaf/krow @ `6fcd84f6e99e284f724ec97fcd6fcfa4da43dede` | BSD-3-Clause | Compiled from source at build time for Orchid.              |
| Font Awesome Free               | 5.4.0, downloaded by Orchid at build time                       | Icons CC BY 4.0, fonts SIL OFL 1.1, code MIT | Copied into the published site (`Copper/releases/v5.4.0/js/all.js`). |
| jQuery                          | 3.1.1, downloaded by Orchid at build time                       | MIT          | Copied into the published site (search).                    |
| lunr.js                         | 2.3.9, downloaded by Orchid at build time                       | MIT          | Copied into the published site (search).                    |

The upstream license texts ship in the source archives that `eden-libs` downloads and verifies (`LICENSE.md` /
`License.md` at the root of each archive). The checksums of every archive and of every downloaded script are pinned in
`eden-libs/build.gradle.kts` and `verify/external-assets.sha256`.
