---
title: 'UML: errores'
---
Este diagrama muestra la jerarquía de excepciones del paquete `error`, con ocho clases. [Análisis y diseño](analisis-diseno.md) la describe como una jerarquía de raíz comprobada, `AncientSeasException`, con mensaje amigable en español.

### Clases

| Clase | Tipo | Hereda de |
| --- | --- | --- |
| `AncientSeasException` | abstracta | (raíz) |
| `SaveGameException` | abstracta | `AncientSeasException` |
| `CatalogFormatException` | concreta | `AncientSeasException` |
| `DuplicateSpeciesException` | concreta | `AncientSeasException` |
| `HabitatViolationException` | concreta | `AncientSeasException` |
| `InvalidScientificValueException` | concreta | `AncientSeasException` |
| `CorruptSaveException` | concreta | `SaveGameException` |
| `IncompatibleSaveException` | concreta | `SaveGameException` |

### Miembros declarados

- `AncientSeasException` tiene el atributo privado `friendlyMessage`, dos constructores protegidos (con `technicalMessage` y `friendlyMessage`, con o sin `cause`) y el método `getFriendlyMessage()`.
- `SaveGameException` declara un constructor protegido con `technicalMessage`, `friendlyMessage` y `cause`.
- `InvalidScientificValueException` agrega el atributo `field`, el constructor `(field, reason)` y `getField()`.
- `CatalogFormatException` e `IncompatibleSaveException` declaran dos constructores cada una; `CorruptSaveException` recibe `technicalMessage` y `cause`; `DuplicateSpeciesException` recibe `speciesId`; `HabitatViolationException` recibe `speciesId` y `detail`.

Este diagrama declara solo herencia. Otros diagramas declaran dependencias hacia estas excepciones: [UML: catálogo](uml-catalog.md), [UML: persistencia](uml-persistence.md), [UML: simulación](uml-simulation.md) y [UML: juego](uml-game.md).

![Diagrama UML: errores](docs/uml/svg/error.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/error.svg) · [Código fuente Mermaid en GitHub](docs/uml/error.mmd)
