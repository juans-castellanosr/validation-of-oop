---
title: 'UML: aplicación'
---
Este diagrama muestra el paquete `app`, con las clases `AncientSeasApp` y `FileMuseumServices`. Las demás clases que aparecen son referencias a otros paquetes, marcadas con su paquete y con un enlace al diagrama donde se detallan.

### Clases del paquete

- `AncientSeasApp`: declara las constantes privadas estáticas `LOG`, `SPANISH` y `AA_PROPERTY`, un constructor privado y los métodos estáticos `main(args)`, `enableTextAntialiasingWhereTheDesktopGivesNoHints()` y `useCrossPlatformLook()`. No declara relaciones con otras clases.
- `FileMuseumServices`: declara atributos privados para los almacenes (`data`, `speciesCsv`, `settingsStore`, `adminStore`, `historyStore`, `saves`, `exporter`), para el estado (`catalog`, `catalogBackedUp`, `catalogProblems`, `startupProblems`, `history`, `settings`, `admin`) y un constructor de paquete `FileMuseumServices(data)`. Entre sus métodos públicos figuran `catalog()`, `settings()`, `leaderboard()`, `saveCatalog(...)`, `saveGame(...)`, `saveSettings(...)`, `resumeLatestGame()`, `recordScore(...)`, `recordEvent(...)`, `recordError(...)`, `exportReport(...)`, `exportScores()`, `changeAdminPin(...)`, `verifyAdminPin(...)`, `catalogProblems()` y `startupProblems()`.

### Relaciones

- **Implementación:** `FileMuseumServices` implementa `MuseumServices` (paquete `ui`).
- **Asociaciones de `FileMuseumServices`:** con `DataDirectory`, `SpeciesCsv`, `SettingsStore`, `AdminAccessStore`, `ScoreHistoryStore`, `SaveGameXml` y `XmlExporter` (paquete `persistence`); con `SpeciesCatalog` (`catalog`); con varios `ScoreEntry` (atributo `history`) y con `GameSettings` (`game`); y con `AdminAccess` (`admin`).

Los detalles de las clases externas están en [UML: interfaz de usuario](uml-ui.md), [UML: persistencia](uml-persistence.md), [UML: catálogo](uml-catalog.md), [UML: juego](uml-game.md) y [UML: administración](uml-admin.md).

![Diagrama UML: aplicación](docs/uml/svg/app.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/app.svg) · [Código fuente Mermaid en GitHub](docs/uml/app.mmd)
