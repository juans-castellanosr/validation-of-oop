---
title: 'UML: catálogo'
---
Este diagrama muestra el paquete `catalog`, que modela las especies y sus datos. `DuplicateSpeciesException`, `InvalidScientificValueException` y `HabitatViolationException` aparecen solo como referencias al paquete `error`.

### Elementos

- **Clases:** `Species`, `Species.Builder`, `SpeciesCatalog`, `Coexistence` y la clase genérica `Range<T>`.
- **Interfaz:** `DisplayNamed`.
- **Enumeraciones:** `Behavior`, `BodyShape`, `Diet`, `PreyKind` y `Zone`.

### Relaciones

- **Implementación:** `Behavior`, `BodyShape`, `Diet` y `Zone` implementan `DisplayNamed`.
- **Agregación (`o--`):** `SpeciesCatalog` agrega varias `Species` (`byId`).
- **Asociaciones:**
  - `Species` con `Range` (`ageMa`), `Diet`, `Zone`, `Behavior` y `BodyShape`.
  - `Species.Builder` con `Diet`, `Zone`, `Behavior` y `BodyShape`.
  - `Coexistence` con `Range` (`sharedPeriod`) y con varias `Species` (`together` y `apart`).
  - `Diet` con varios `PreyKind` (`accepted`); `BodyShape` con `PreyKind` (`preyKind`).
  - `Zone` con `Range` (`band`).
- **Dependencias (`..>`):** `Species` depende de `Species.Builder`; `Species.Builder`, de `Species`, `InvalidScientificValueException` y `HabitatViolationException`; `SpeciesCatalog`, de `DuplicateSpeciesException`.

### Decisiones de diseño asociadas

[Análisis y diseño](analisis-diseno.md) indica que `Range<T extends Comparable<? super T>>` se reutiliza en edades, bandas de profundidad, rango de criaturas y coexistencia, y que `Coexistence` calcula, a partir de las edades del catálogo, la época que comparten las especies (`CoexistenceNote`, del paquete `ui`, la redacta).

Ver también [UML: errores](uml-error.md) y [UML: interfaz de usuario](uml-ui.md).

![Diagrama UML: catálogo](docs/uml/svg/catalog.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/catalog.svg) · [Código fuente Mermaid en GitHub](docs/uml/catalog.mmd)
