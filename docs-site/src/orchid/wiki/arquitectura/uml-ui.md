---
title: 'UML: interfaz de usuario'
---
Este diagrama muestra el paquete `ui`. Aparecen como referencias a otros paquetes `SpeciesCatalog`, `Species`, `Diet`, `Zone`, `Behavior` y `BodyShape` (`catalog`), `GameSnapshot`, `GameEngine`, `GameListener`, `Leaderboard`, `GameStatus`, `GameSession`, `Difficulty`, `EventFrequency`, `InterfaceSize` y `GameSettings` (`game`), y `Vector2` y `GrowthStage` (`model`).

### Elementos

- **Ventana y pantallas:** `MainWindow`, `MenuScreen` (con `MenuScreen.Emblem`, `MenuScreen.HowToPlay` y `MenuScreen.Title`) y `GameScreen` (con `GameScreen.Direction` y `GameScreen.OceanView`).
- **Diálogos:** `ResultsDialog` (con `ResultsDialog.Banner` y `ResultsDialog.Choice`), `ScoresDialog`, `SettingsDialog`, `SpeciesBrowserDialog`, `SpeciesFormDialog`, `SpeciesInfoDialog` (con `SpeciesInfoDialog.Portrait`) y `CatalogAdminDialog` (con `CatalogAdminDialog.SpeciesTableModel`).
- **Dibujo:** `OceanRenderer` (con `OceanRenderer.Look`), `OceanScenery`, `HaloSprites` (con `HaloSprites.Key`), `CreatureArt`, `CreaturePose`, `BodyKit` (con `BodyKit.Palette`), `HudBar` (con `HudBar.Caption` y `HudBar.Icon`) y `FeedbackEffects` (con `FeedbackEffects.Effect` y `FeedbackEffects.Kind`).
- **Estilo y apoyo:** `Theme`, `UiFactory`, `UiScale`, `TableStyle` (con `TableStyle.Stripes`), `OceanButton`, `LeaderboardTable`, `CoexistenceNote`, `AnimationClock` y `BusyTask` (con `BusyTask.Work`).
- **Interfaces:** `MuseumServices`, `CatalogAdminActions`, `GameScreenActions`, `CreaturePainter`, `MainWindow.Export` y `BusyTask.Work`.
- **_Records_:** `CreaturePose`, `BodyKit.Palette`, `HaloSprites.Key`, `HudBar.Caption`, `MainWindow.DialogPause` y `ResumeAttempt`.
- **Enumeraciones:** `FeedbackEffects.Kind`, `GameScreen.Direction`, `HudBar.Icon` y `ResultsDialog.Choice`.
- **Otras clases internas:** `MainWindow.AdminActions` y `MainWindow.GameActions`.

### Relaciones

- **Implementación:** `MainWindow.AdminActions` implementa `CatalogAdminActions`; `MainWindow.GameActions` implementa `GameScreenActions`.
- **Asociaciones de `MainWindow`:** con `MuseumServices` (`services`), `MenuScreen` (`menu`), `GameScreen` (`game`) y `GameEngine` (`engine`). `MainWindow.DialogPause` se asocia con `GameEngine`.
- **Asociaciones de `GameScreen`:** con `GameScreenActions`, `OceanRenderer`, `FeedbackEffects`, `HudBar`, `GameScreen.OceanView`, `GameEngine`, `AnimationClock` y varias `GameScreen.Direction` (`held`). `GameScreen.Direction` se asocia con `Vector2` (`vector`).
- **Asociaciones de dibujo:** `MenuScreen` con `OceanRenderer` y `AnimationClock`; `OceanRenderer` con `OceanScenery`, `HaloSprites` y varias `OceanRenderer.Look`; `HaloSprites` con varias `HaloSprites.Key`; `HudBar` con `GameSnapshot`; `FeedbackEffects` con varias `FeedbackEffects.Effect` y con `GameSnapshot`; `FeedbackEffects.Effect` con `FeedbackEffects.Kind`; `ResultsDialog.Banner` con `GameStatus`, `GrowthStage` y `AnimationClock`; `ResultsDialog` con `ResultsDialog.Choice`.
- **Asociaciones de diálogos de datos:** `CatalogAdminDialog` con `SpeciesCatalog`, `CatalogAdminActions` y `CatalogAdminDialog.SpeciesTableModel` (`model` y `sorter`); `CatalogAdminDialog.SpeciesTableModel` con `SpeciesCatalog` y varias `Species` (`rows`); `SettingsDialog` con `Difficulty`, `EventFrequency`, `InterfaceSize` y `GameSettings` (`result`); `SpeciesFormDialog` con `Diet`, `Zone`, `Behavior`, `BodyShape` y `Species` (`result`); `SpeciesInfoDialog.Portrait` con `Species`; `ResumeAttempt` con `GameSession` (multiplicidad `0..1`).
- **Dependencias (`..>`):** `CatalogAdminActions`, `MuseumServices`, `CoexistenceNote` y `SpeciesBrowserDialog` dependen de `SpeciesCatalog`; `MuseumServices` depende además de `Leaderboard`; `CoexistenceNote` y `SpeciesInfoDialog`, de `Species`; `CreatureArt`, de `CreaturePainter`; `GameScreen`, de `GameListener`; `GameScreen.OceanView`, de `GameScreen`; `OceanRenderer`, de `FeedbackEffects`; `BusyTask`, de `BusyTask.Work`; `MainWindow` y `CatalogAdminDialog`, de `BusyTask`.

### Decisiones de diseño asociadas

[Análisis y diseño](analisis-diseno.md) señala que los pintores de cada forma están en un `EnumMap` y que `CoexistenceNote` redacta la época compartida que calcula `Coexistence`.

Ver también [UML: juego](uml-game.md), [UML: catálogo](uml-catalog.md) y [UML: aplicación](uml-app.md).

![Diagrama UML: interfaz de usuario](docs/uml/svg/ui.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/ui.svg) · [Código fuente Mermaid en GitHub](docs/uml/ui.mmd)
