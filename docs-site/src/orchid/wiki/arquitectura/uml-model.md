---
title: 'UML: modelo'
---
Este diagrama muestra el paquete `model`, que reúne las entidades del océano. `Species` y `Range` aparecen solo como referencias al paquete `catalog`.

### Elementos

- **Clases abstractas:** `Entity` y `Creature`.
- **Interfaces:** `Edible`, `AirBreather` y `Surroundings`.
- **Clases concretas:** `Drifter`, `FoodParticle`, `Hunter`, `MarineReptile`, `PlayerCreature`, `SchoolingFish`, `SeafloorDweller`, `Lungs` y `CreatureFactory`.
- **_Records_:** `Vector2`, `CreatureState` y `FoodState`.
- **Enumeración:** `GrowthStage`.

### Relaciones

- **Herencia:** `Creature` y `FoodParticle` extienden `Entity`; `Drifter`, `Hunter`, `PlayerCreature`, `SchoolingFish` y `SeafloorDweller` extienden `Creature`; `MarineReptile` extiende `Hunter`.
- **Implementación:** `Creature` y `FoodParticle` implementan `Edible`; `MarineReptile` y `PlayerCreature` implementan `AirBreather`.
- **Composición (`*--`, multiplicidad 1):** `MarineReptile` y `PlayerCreature` contienen cada una un `Lungs` (atributo `lungs`).
- **Asociaciones:** `Entity` con `Vector2` (`position`); `Creature` con `Species` (`species`) y con `Vector2` (`velocity`); `Drifter` con `Vector2` (`jetDirection`); `PlayerCreature` con `Vector2` (`direction` y `destination`); `CreatureState` con `Vector2` (`destination`).
- **Dependencias (`..>`):** `AirBreather` depende de `Lungs`; `Creature`, de `Range` y `Surroundings`; `CreatureFactory`, de `Species`, `Creature` y `PlayerCreature`; `Edible`, de `Species`; `Surroundings`, de `Creature` y `Edible`.

### Decisiones de diseño asociadas

[Análisis y diseño](analisis-diseno.md) explica que `Entity` y `Creature` son abstractas, que `Edible` la implementan la comida y todas las criaturas, que `AirBreather` la implementan `PlayerCreature` y `MarineReptile` (en ramas distintas) y que `Surroundings` desacopla las criaturas de la escena concreta y permite probarlas aisladas. Añade que la respiración vive en `Lungs`, compartida por clases sin herencia común.

Quien implementa `Surroundings` está en [UML: simulación](uml-simulation.md); el uso de estos tipos en el estado de la partida, en [UML: juego](uml-game.md).

![Diagrama UML: modelo](docs/uml/svg/model.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/model.svg) · [Código fuente Mermaid en GitHub](docs/uml/model.mmd)
