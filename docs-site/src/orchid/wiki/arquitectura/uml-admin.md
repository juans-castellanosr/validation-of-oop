---
title: 'UML: administración'
---
Este diagrama contiene una sola clase, `AdminAccess`, del paquete `admin`. No declara herencia, interfaces ni relaciones con otras clases.

Lo que muestra `admin.mmd` es estructural:

- **Constantes públicas estáticas:** `DEFAULT_PIN`, `MIN_DIGITS` y `MAX_DIGITS`.
- **Constantes privadas estáticas:** `SCHEME`, `HMAC`, `SLICE_NANOS`, `ITERATIONS`, `ITERATIONS_PROPERTY`, `MAX_ITERATIONS`, `SALT_BYTES`, `HASH_BYTES` y `RANDOM` (de tipo `SecureRandom`).
- **Atributos privados de instancia:** `iterations`, `salt` y `hash`.
- **Constructor privado:** `AdminAccess(iterations, salt, hash)`.
- **Métodos públicos:** `encode()`, `needsRehash()`, `verify(pin)` y las fábricas estáticas `fromPin(pin)`, `parse(encoded)` y `withDefaultPin()`.
- **Métodos privados:** `derive(...)`, `hash()`, `isWellFormed(...)` y `newHashIterations()`.

En otras páginas, `FileMuseumServices` se asocia con `AdminAccess` (atributo `admin`, ver [UML: aplicación](uml-app.md)) y `AdminAccessStore` depende de `AdminAccess` (ver [UML: persistencia](uml-persistence.md)).

![Diagrama UML: administración](docs/uml/svg/admin.svg)

[Abrir el diagrama a tamaño completo](docs/uml/svg/admin.svg) · [Código fuente Mermaid en GitHub](docs/uml/admin.mmd)
