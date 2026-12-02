---
title: 'UML: persistencia'
---
Este diagrama muestra el paquete `persistence`, con 18 clases. Solo declara una asociación y dependencias de uso (`..>`); `AdminAccess`, `CorruptSaveException`, `IncompatibleSaveException`, `SpeciesCatalog` y `CatalogFormatException` aparecen como referencias a otros paquetes.

### Elementos

- **Almacenes y archivos:** `AdminAccessStore`, `ScoreHistoryStore`, `SettingsStore`, `SpeciesCsv`, `SaveGameXml`, `XmlExporter`, `DataDirectory`, `PropertiesFile` y `AtomicFile`.
- **Lectura y escritura de formatos:** `CsvParser`, `CsvWriter`, `XmlDocuments`, `SaveElement` y `EnumParser`.
- **Registro:** `ApplicationLog` y su clase interna `ApplicationLog.LineFormatter`.
- **Excepción:** `UnterminatedQuoteException`.
- **_Records_:** `CsvRecord` y `LoadResult<T>`.

### Relaciones

- **Asociación:** `UnterminatedQuoteException` con varios `CsvRecord` (`recordsBefore`).
- **Dependencias (`..>`):**
  - `AdminAccessStore` depende de `AdminAccess`.
  - `SpeciesCsv` depende de `SpeciesCatalog` y `CatalogFormatException`.
  - `XmlExporter` depende de `SpeciesCatalog`.
  - `SaveGameXml` depende de `CorruptSaveException` e `IncompatibleSaveException`.
  - `SaveElement` depende de `CorruptSaveException`.

### Decisiones de diseño asociadas

[Análisis y diseño](analisis-diseno.md) resume los formatos por dato (catálogo e historial en CSV, partidas en XML versionado, ajustes y PIN en `.properties`, exportación en XML y registro en texto plano). Indica además que `LoadResult<T>` lleva el valor cargado y sus problemas en cuatro cargadores, que las escrituras son atómicas y que el lector XML bloquea `DOCTYPE` y entidades externas.

Ver también [UML: administración](uml-admin.md), [UML: catálogo](uml-catalog.md) y [UML: errores](uml-error.md).

![Diagrama UML: persistencia](docs/uml/svg/persistence.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/persistence.svg) · [Código fuente Mermaid en GitHub](docs/uml/persistence.mmd)
