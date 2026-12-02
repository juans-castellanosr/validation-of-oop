---
title: 'UML: simulación'
---
Este diagrama muestra el paquete `simulation`: el océano, sus eventos ambientales y la secuencia aleatoria. Aparecen también, como referencias a otros paquetes, `Species` (`catalog`), `Surroundings`, `Creature`, `FoodParticle` y `Vector2` (`model`) y `HabitatViolationException` (`error`).

### Elementos

- `Ocean`, `EventScheduler` y `ResumableRandom`.
- `EnvironmentEvent` (abstracta) y sus subclases `ColdSnap`, `FoodShower`, `OceanCurrent` y `PredatorArrival`.
- `EventState` (_record_) y `EventType` (enumeración).

### Relaciones

- **Herencia:** `ColdSnap`, `FoodShower`, `OceanCurrent` y `PredatorArrival` extienden `EnvironmentEvent`.
- **Implementación:** `Ocean` implementa `Surroundings`.
- **Composición (`*--`):** `Ocean` contiene un `EventScheduler` (`events`), varias `Creature` (`creatures` y `births`) y varias `FoodParticle` (`food`); `EventScheduler` contiene varios `EnvironmentEvent` (`active`).
- **Asociaciones:** `Ocean` con `ResumableRandom` (`random`), con varias `Species` (`residents`) y con `Vector2` (`current`); `PredatorArrival` con `Species` (`predator`); `EventState` con `EventType` (`type`).
- **Dependencias (`..>`):** `EnvironmentEvent` depende de `Ocean`; `EventScheduler`, de `Species` y `Ocean`; `Ocean`, de `HabitatViolationException`.

### Decisiones de diseño asociadas

[Análisis y diseño](analisis-diseno.md) menciona los eventos ambientales (corriente, agua fría, lluvia de comida y llegada de un depredador), que `Ocean` contiene criaturas, comida y eventos, y que `ResumableRandom` reproduce `java.util.Random` y deja leer su estado, para que la partida restaurada continúe igual que la original.

Para los tipos externos, ver [UML: modelo](uml-model.md), [UML: catálogo](uml-catalog.md) y [UML: errores](uml-error.md).

![Diagrama UML: simulación](docs/uml/svg/simulation.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/simulation.svg) · [Código fuente Mermaid en GitHub](docs/uml/simulation.mmd)
