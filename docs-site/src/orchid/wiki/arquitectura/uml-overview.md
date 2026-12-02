---
title: 'UML: vista general'
---
Este diagrama muestra los nueve paquetes de `co.edu.autonoma.ancientseas` que declara `overview.mmd` y cuáles de sus clases se relacionan entre sí. Cada paquete aparece como un espacio de nombres con sus clases, interfaces (`<<interface>>`), clases abstractas (`<<abstract>>`), enumeraciones (`<<enumeration>>`) y _records_ (`<<record>>`), sin atributos ni métodos. Para ver el detalle de cada paquete, abre su página:

| Paquete | Página |
| --- | --- |
| `admin` | [UML: administración](uml-admin.md) |
| `app` | [UML: aplicación](uml-app.md) |
| `catalog` | [UML: catálogo](uml-catalog.md) |
| `error` | [UML: errores](uml-error.md) |
| `game` | [UML: juego](uml-game.md) |
| `model` | [UML: modelo](uml-model.md) |
| `persistence` | [UML: persistencia](uml-persistence.md) |
| `simulation` | [UML: simulación](uml-simulation.md) |
| `ui` | [UML: interfaz de usuario](uml-ui.md) |

### Qué declara cada paquete

- `admin`: `AdminAccess`.
- `app`: `AncientSeasApp` y `FileMuseumServices`.
- `catalog`: `Species`, `Species.Builder`, `SpeciesCatalog`, `Coexistence`, `Range`, la interfaz `DisplayNamed` y las enumeraciones `Behavior`, `BodyShape`, `Diet`, `PreyKind` y `Zone`.
- `error`: la clase abstracta `AncientSeasException`, la abstracta `SaveGameException` y las clases `CatalogFormatException`, `CorruptSaveException`, `DuplicateSpeciesException`, `HabitatViolationException`, `IncompatibleSaveException` e `InvalidScientificValueException`.
- `game`: `GameEngine`, `GameSession`, `Leaderboard`, la interfaz `GameListener`, los _records_ `EntityView`, `GameMemento`, `GameSettings`, `GameSnapshot` y `ScoreEntry`, y las enumeraciones `Difficulty`, `EventFrequency`, `GameStatus` e `InterfaceSize`.
- `model`: las abstractas `Entity` y `Creature`; las interfaces `AirBreather`, `Edible` y `Surroundings`; las clases `CreatureFactory`, `Drifter`, `FoodParticle`, `Hunter`, `Lungs`, `MarineReptile`, `PlayerCreature`, `SchoolingFish` y `SeafloorDweller`; los _records_ `CreatureState`, `FoodState` y `Vector2`; y la enumeración `GrowthStage`.
- `persistence`: `AdminAccessStore`, `ApplicationLog` (con `ApplicationLog.LineFormatter`), `AtomicFile`, `CsvParser`, `CsvRecord`, `CsvWriter`, `DataDirectory`, `EnumParser`, `LoadResult`, `PropertiesFile`, `SaveElement`, `SaveGameXml`, `ScoreHistoryStore`, `SettingsStore`, `SpeciesCsv`, `UnterminatedQuoteException`, `XmlDocuments` y `XmlExporter`.
- `simulation`: `Ocean`, `EventScheduler`, `ResumableRandom`, la abstracta `EnvironmentEvent` con `ColdSnap`, `FoodShower`, `OceanCurrent` y `PredatorArrival`, el _record_ `EventState` y la enumeración `EventType`.
- `ui`: `MainWindow`, `MenuScreen`, `GameScreen`, `ResultsDialog`, `ScoresDialog`, `SettingsDialog`, `SpeciesBrowserDialog`, `SpeciesFormDialog`, `SpeciesInfoDialog`, `CatalogAdminDialog`, `OceanRenderer`, `OceanScenery`, `HaloSprites`, `CreatureArt`, `BodyKit`, `HudBar`, `FeedbackEffects`, `Theme`, `UiFactory`, `UiScale`, `TableStyle`, `OceanButton`, `LeaderboardTable`, `CoexistenceNote`, `AnimationClock` y `BusyTask`, las interfaces `MuseumServices`, `CatalogAdminActions`, `GameScreenActions`, `CreaturePainter` y `BusyTask.Work`, los _records_ `CreaturePose` y `HaloSprites.Key`, `ResumeAttempt` y varias clases internas. Dentro del paquete, `OceanRenderer` se asocia con `HaloSprites`, que guarda varias `HaloSprites.Key`, y `GameScreen`, `MenuScreen` y `ResultsDialog.Banner` se asocian con `AnimationClock`. El detalle de este paquete está en [UML: interfaz de usuario](uml-ui.md).

### Relaciones entre paquetes

Este diagrama declara solo herencia, implementación, asociación, composición (`*--`) y agregación (`o--`). No dibuja las dependencias de uso (`..>`), que aparecen en la página de cada paquete. Entre paquetes, `overview.mmd` declara:

- `catalog`: `DisplayNamed` es implementada por `Behavior`, `BodyShape`, `Diet` y `Zone` (del mismo paquete) y por `Difficulty`, `EventFrequency` e `InterfaceSize` (de `game`).
- `model`: `Creature` se asocia con `Species` (`catalog`).
- `simulation`: `Ocean` implementa `Surroundings` (`model`), se asocia con `Species` (`residents`) y compone `Creature` (`creatures` y `births`), `FoodParticle` (`food`) y `EventScheduler`; `PredatorArrival` se asocia con `Species` (`predator`).
- `game`: `GameSession` compone `Ocean` (`simulation`) y se asocia con `PlayerCreature` y `GrowthStage` (`model`); `GameMemento` se asocia con `CreatureState` y `FoodState` (`model`) y con `EventState` (`simulation`); `EntityView` se asocia con `BodyShape` (`catalog`); `GameSnapshot` y `ScoreEntry` se asocian con `GrowthStage`.
- `app`: `FileMuseumServices` implementa `MuseumServices` (`ui`) y se asocia con `DataDirectory`, `SpeciesCsv`, `SettingsStore`, `AdminAccessStore`, `ScoreHistoryStore`, `SaveGameXml` y `XmlExporter` (`persistence`), con `SpeciesCatalog` (`catalog`), con `ScoreEntry` y `GameSettings` (`game`) y con `AdminAccess` (`admin`).
- `ui`: `MainWindow`, `GameScreen`, `HudBar`, `SettingsDialog`, `ResultsDialog.Banner`, `ResumeAttempt`, `SpeciesFormDialog`, `CatalogAdminDialog` y otras clases se asocian con tipos de `game`, `catalog` y `model` (por ejemplo `GameEngine`, `GameSnapshot`, `GameSettings`, `Species`, `SpeciesCatalog` y `Vector2`).
- `error`: las clases `CatalogFormatException`, `DuplicateSpeciesException`, `HabitatViolationException`, `InvalidScientificValueException` y `SaveGameException` heredan de `AncientSeasException`; `CorruptSaveException` e `IncompatibleSaveException` heredan de `SaveGameException`.

![Diagrama UML: vista general](docs/uml/svg/overview.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/overview.svg) · [Código fuente Mermaid en GitHub](docs/uml/overview.mmd)
