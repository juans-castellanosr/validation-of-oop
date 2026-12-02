# Distribución de Ancient Seas

## Qué se publica

Las versiones se publican en GitHub Releases (<https://github.com/juans-castellanosr/validation-of-oop/releases>) mediante el proceso descrito en «Cómo se publica una versión». Cada versión publicada incluye estos archivos:

| Archivo | Para qué sistema | Necesita Java |
| --- | --- | --- |
| `ancient-seas-X.Y.Z.jar` | Windows, Linux y macOS | Sí, 17 o posterior |
| `AncientSeas-X.Y.Z-windows-x64.zip` | Windows de 64 bits | No, lo trae incluido |
| `AncientSeas-X.Y.Z-linux-x64.deb` | Debian, Ubuntu y derivadas | No |
| `AncientSeas-X.Y.Z-linux-x64.tar.gz` | Cualquier Linux de 64 bits | No |
| `AncientSeas-X.Y.Z-macos-x64.dmg` | Mac con Intel | No |
| `AncientSeas-X.Y.Z-macos-arm64.dmg` | Mac con Apple Silicon (M1 en adelante) | No |
| `SHA256SUMS.txt` | Sumas de verificación de todo lo anterior | No aplica |

El JAR es el mismo para los tres sistemas: Swing, sin dependencias, compilado para Java 17. Los paquetes nativos lo envuelven con un Java propio, así que pesan bastante más (de 40 a 50 MB cada uno).

## Cómo ejecutarlo

- **JAR**: instala Java 17 o posterior (por ejemplo Temurin, de adoptium.net) y en una terminal ejecuta `java -jar ancient-seas-X.Y.Z.jar`. El doble clic también puede abrirlo si el sistema asocia los .jar con Java, algo que depende de cómo se instaló Java y que no se prueba automáticamente. Para usar otra carpeta de datos: `java -jar ancient-seas-X.Y.Z.jar /ruta/datos`.
- **Windows**: descomprime el .zip donde quieras y abre `AncientSeas\AncientSeas.exe`.
- **Linux**:
  - con el .deb: `sudo apt install ./AncientSeas-X.Y.Z-linux-x64.deb`. Queda en `/opt/ancient-seas` y, si el sistema tiene menú de aplicaciones, en el menú de juegos. Sin ese menú, la instalación termina igual con un aviso y el juego se abre con `/opt/ancient-seas/bin/AncientSeas`;
  - con el .tar.gz: descomprímelo y ejecuta `AncientSeas/bin/AncientSeas`.
- **macOS**: abre el .dmg y arrastra «AncientSeas» a Aplicaciones. Lee antes la sección de limitaciones.

Los datos (partidas, puntuaciones, ajustes y registro) se guardan en la carpeta `data` de la carpeta desde donde se inicia el juego, si existe y se puede escribir en ella; si no, en la carpeta de datos del usuario. Al abrir un paquete instalado desde el menú, normalmente es la carpeta del usuario. Las rutas exactas están en el README, en «Carpeta de datos». Instalar una versión nueva no borra ni sobrescribe esos datos.

## Limitaciones en macOS (Gatekeeper)

Los paquetes de macOS se firman solo «ad hoc» (`codesign --sign -`): una firma sin identidad, lo mínimo para que el código arranque en Apple Silicon. No tienen Developer ID de Apple ni notarización, porque ambos exigen una cuenta de pago del Apple Developer Program. En la práctica:

- **Gatekeeper los rechaza.** El flujo de publicación lo comprueba en cada versión con `spctl --assess` y deja el resultado en el resumen de la ejecución: el rechazo es lo esperado. Si algún día se firman con Developer ID y se notarizan, `spctl` debe aceptarlos.
- **Primera apertura.** Al abrir la aplicación descargada, macOS avisa de que no puede verificar al desarrollador y no la abre. Para permitirla una sola vez:
  1. intenta abrirla y cierra el aviso;
  2. ve a Ajustes del Sistema → Privacidad y seguridad y pulsa «Abrir igualmente»;
  3. confirma con tu contraseña.

  En macOS 15 (Sequoia) ya no sirve el atajo de Control + clic → Abrir: hay que pasar por Ajustes del Sistema.
- **«Está dañada y no se puede abrir».** Si aparece este mensaje, es la marca de cuarentena que el navegador pone a lo descargado, sobre una aplicación sin notarizar. Se quita con `xattr -dr com.apple.quarantine /Applications/AncientSeas.app` y luego se abre como en el punto anterior.
- **Arquitectura.** Hay un .dmg para Intel (`macos-x64`) y otro para Apple Silicon (`macos-arm64`); se ve en el menú Apple → Acerca de este Mac. El flujo comprueba con `lipo` que el lanzador y el Java incluido sean de la arquitectura de cada paquete. El JAR funciona en ambos si Java está instalado.
- **Pruebas.** Cada .dmg se crea, se verifica (`hdiutil verify`), se monta y la aplicación se arranca desde él en las máquinas macOS de GitHub (Intel con macOS 15 y Apple Silicon con macOS 15), comprobando que se crea su carpeta de datos. Esas máquinas no tienen la cuarentena de una descarga, así que el diálogo de Gatekeeper solo se ve en un Mac real al descargar. No se probó en un Mac propio.

## Cómo comprobar una descarga

En Linux o macOS: `sha256sum -c SHA256SUMS.txt --ignore-missing` (en macOS, `shasum -a 256 -c SHA256SUMS.txt --ignore-missing`). En Windows (PowerShell): `Get-FileHash .\AncientSeas-X.Y.Z-windows-x64.zip` y comparar con la línea correspondiente de `SHA256SUMS.txt`.

## Cómo se publica una versión

El flujo `.github/workflows/release.yml` publica **solo** cuando se sube una etiqueta `vX.Y.Z` y todas las verificaciones obligatorias pasan:

1. **Etiqueta**: el número debe tener la forma X.Y.Z con X mayor que 0, porque así lo exige el empaquetado de macOS.
2. **JAR** (Linux, Java 17):
   - compila y ejecuta todas las pruebas, y comprueba la primera ejecución del entregable;
   - verifica la integridad del JAR, la clase principal y los recursos (catálogo, ajustes, partida de ejemplo);
   - comprueba que todas las clases sean para Java 17.
3. **El JAR arranca con Java 17** en Windows, Linux, macOS Intel y macOS Apple Silicon. Se comprueba que el proceso sigue vivo, que el registro indica el arranque y que la carpeta de datos se crea en la ruta del usuario de cada sistema.
4. **Paquetes nativos** con `jpackage` en esas cuatro máquinas (`windows-latest`, `ubuntu-latest`, `macos-15-intel`, `macos-15`):
   - comprueba la arquitectura del lanzador y del Java incluido;
   - integridad de cada archivo y permisos de ejecución;
   - arranque automático desde la aplicación sin empaquetar y desde cada paquete: .zip extraído, .tar.gz extraído, .deb instalado y .dmg montado.
5. **Versión de GitHub**: solo si todo lo anterior pasó. Incluye los seis archivos, `SHA256SUMS.txt` y unas notas de instalación.

Lanzado a mano desde la pestaña Actions («Run workflow»), el flujo hace las mismas verificaciones y guarda los archivos como artefactos de la ejecución, pero **no publica nada**.
