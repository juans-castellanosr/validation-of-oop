---
title: 'UML: juego'
---
Este diagrama muestra el paquete `game`. Aparecen además, como referencias a otros paquetes, `DisplayNamed`, `BodyShape` y `SpeciesCatalog` (`catalog`), `CreatureState`, `FoodState`, `PlayerCreature`, `GrowthStage` y `Vector2` (`model`), `EventState` y `Ocean` (`simulation`) y `SaveGameException` (`error`).

### Elementos

- **Clases:** `GameEngine`, `GameSession` y `Leaderboard`.
- **Interfaz:** `GameListener`.
- **_Records_:** `EntityView`, `GameMemento`, `GameSettings`, `GameSnapshot` y `ScoreEntry`.
- **Enumeraciones:** `Difficulty`, `EventFrequency`, `GameStatus` e `InterfaceSize`.

### Relaciones

- **Implementación:** `Difficulty`, `EventFrequency` e `InterfaceSize` implementan `DisplayNamed`.
- **Composición (`*--`):** `GameEngine` contiene una `GameSession` (`session`); `GameSession` contiene un `Ocean` (`ocean`).
- **Agregación (`o--`):** `Leaderboard` agrega varios `ScoreEntry` (`entries`).
- **Asociaciones:**
  - `GameEngine` con `GameListener` (`listener`) y `GameSnapshot` (`latest`).
  - `GameSession` con `PlayerCreature` (`player`), `GameSettings` (`settings`), `GameStatus` (`status`) y `GrowthStage` (`lastStage`).
  - `GameSettings` con `Difficulty`, `EventFrequency` e `InterfaceSize`.
  - `GameSnapshot` con `GameStatus` (`status`), `GrowthStage` (`stage`), varios `EntityView` (`creatures`), varios `Vector2` (`food`) y `Vector2` (`current`).
  - `GameMemento` con `GameSettings` y con varios `CreatureState`, `FoodState` y `EventState`.
  - `EntityView` con `BodyShape` (`shape`).
  - `ScoreEntry` con `GrowthStage` (`stage`), `GameStatus` (`outcome`) y `Difficulty`.
- **Dependencias (`..>`):** `GameSession` depende de `SpeciesCatalog` y `SaveGameException`.

### Decisiones de diseño asociadas

[Análisis y diseño](analisis-diseno.md) explica que un único hilo de simulación (`GameEngine`, 60 pasos por segundo) es dueño de `GameSession`, que tras cada paso se publica una instantánea inmutable (`GameSnapshot`) que el EDT dibuja y que `GameSession` contiene el océano y al jugador. Indica también que `Leaderboard` extiende `AbstractCollection<ScoreEntry>`; esa herencia de la biblioteca estándar no se dibuja en este diagrama.

Ver también [UML: modelo](uml-model.md), [UML: simulación](uml-simulation.md) y [UML: catálogo](uml-catalog.md).

![Diagrama UML: juego](docs/uml/svg/game.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/game.svg) · [Código fuente Mermaid en GitHub](docs/uml/game.mmd)
