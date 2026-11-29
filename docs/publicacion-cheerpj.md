# Publicar Ancient Seas con CheerpJ y GitHub Pages

## Qué hace esta integración

GitHub Actions compila el JAR Java 17 y lo publica con `web/index.html`.
CheerpJ 5.0 carga el JAR en el navegador como una aplicación Swing.

## Activar GitHub Pages

1. Fusionar la rama `feature/cheerpj-github-pages` con `main`.
2. En GitHub, abrir **Settings > Pages** del repositorio.
3. En **Build and deployment > Source**, seleccionar **GitHub Actions**.
4. Ir a **Actions** y comprobar el workflow "Publicar Ancient Seas en GitHub Pages (CheerpJ)". Si es necesario, ejecutarlo desde `main` mediante **Run workflow**.
5. Después de una publicación exitosa, abrir:
   https://juans-castellanosr.github.io/validation-of-oop/

## Cómo funciona

- Runtime: CheerpJ 5.0, Java 17.
- Archivo del juego: `/app/ancient-seas.jar`, servido por GitHub Pages en modo lectura.
- Carpeta de datos: `/files/ancient-seas/data`, creada por Java y persistente por navegador (IndexedDB).
- El JAR incluye `src/main/resources/data/species.csv` y `settings.properties`: `DataDirectory.seedIfMissing()` los copia a la carpeta de datos durante el primer inicio.
- El workflow ejecuta `./gradlew --no-daemon test jar` antes de preparar el artefacto de Pages.
- La página incorpora la atribución "Built with CheerpJ".

## Limitaciones y precauciones

- La compatibilidad real de cada ruta Swing, `java.util.logging.FileHandler`, XML, CSV, directorios y partidas debe verificarse en navegador. No se ha ejecutado una prueba en CheerpJ en esta preparación.
- Datos, guardados, PIN y puntuaciones son **locales de cada navegador**. No hay sincronización multiusuario ni servidor que reciba los cambios.
- El PIN de administración no protege recursos compartidos ni equivale a autorización de servidor: cada visitante tiene su propia copia local.
- Si el usuario borra el almacenamiento del sitio o usa incógnito, puede perder sus partidas.
- Los XML que se generan dentro de `/files/ancient-seas/data/exports/` están en el sistema de archivos virtual. Para exportarlos directamente al PC, adaptar la ruta a `/files/downloads/` o implementar un botón de descarga con `cjFileBlob`.
- GitHub Pages no garantiza por sí solo que el navegador cargue CheerpJ si una política de red bloquea su CDN.
- No incluir datos personales, PINs privados ni partidas de usuarios reales en el repositorio público.

## Diagnóstico

- Si falla el workflow: revisar **Actions > Publicar Ancient Seas... > build**. El paso de compilación indica fallos de Java o pruebas.
- Si el sitio muestra 404: comprobar **Settings > Pages > Source = GitHub Actions**, y que el workflow `deploy` terminó correctamente.
- Si aparece el sitio pero no inicia el juego: abrir herramientas de desarrollador del navegador (F12), revisar consola y la solicitud a `ancient-seas.jar`.
- Si el juego no puede crear carpetas: comprobar que el segundo argumento de `cheerpjRunJar` apunta a `/files/...`, nunca a `/app/...`.
- Si no se ve la ventana Swing: revisar la consola para detectar incompatibilidades de CheerpJ, errores de AWT o un tamaño de ventana insuficiente.

## Documentación oficial

- https://cheerpj.com/docs/getting-started/Java-app
- https://cheerpj.com/docs/guides/filesystem
- https://cheerpj.com/docs/reference/cheerpjCreateDisplay
- https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site
