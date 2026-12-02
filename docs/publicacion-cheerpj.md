# Publicación web con CheerpJ

La edición web de Ancient Seas está en <https://juans-castellanosr.github.io/validation-of-oop/>. Ejecuta en el navegador el mismo JAR de Java 17 que la edición de escritorio, con [CheerpJ 5.0](https://cheerpj.com/), así que el código del juego es el mismo y `java -jar` sigue funcionando igual.

## Cómo se publica

El workflow `.github/workflows/deploy-cheerpj-pages.yml` se ejecuta con cada _push_ a `main` (o a mano desde **Actions**). Compila y prueba el proyecto con `./gradlew build`, comprueba que el JAR tenga la clase principal y el catálogo, y publica en GitHub Pages el juego en cinco archivos: `index.html` (el lanzador de `web/index.html`), `ancient-seas.jar` y los tres scripts del motor en segundo plano (`game-worker.js`, `replay.js` y `metrics.js`). El mismo workflow construye el sitio de documentación con Orchid y lo publica bajo `/docs/`, con el Javadoc en `/docs/api/`; antes de subir el sitio, un validador comprueba sus enlaces y archivos. Para que funcione, el repositorio debe tener **Settings > Pages > Source** en **GitHub Actions**.

## Cómo funciona en el navegador

- El lanzador inicia CheerpJ con Java 17 y ejecuta el JAR desde `/app/<ruta del sitio>/ancient-seas.jar`. En CheerpJ, `/app/` es la raíz del servidor, por eso la ruta incluye `/validation-of-oop/`.
- Los datos del juego (catálogo, ajustes, partidas, puntuaciones y registro) quedan en `/files/ancient-seas/data`, que CheerpJ guarda en el almacenamiento del navegador (IndexedDB). En el primer arranque se copian el catálogo y los ajustes incluidos en el JAR.
- La partida corre en un Web Worker, con su propio CheerpJ: ahí avanzan la simulación y el dibujo del océano, que Java2D graba como una lista de órdenes y el worker repite con Canvas2D sobre un `OffscreenCanvas` a la resolución real de la pantalla. La página conserva Swing (menús, HUD, diálogos, guardado y administración) y el hilo de la página queda libre para la interfaz.
- El motor en segundo plano nunca escribe en la carpeta de datos del jugador: las partidas, puntuaciones y ajustes los guarda la página. Su máquina virtual usa carpetas propias (`/files/.game-worker/`).
- Si el worker falla, la página lo reinicia y la partida sigue desde el último punto guardado en memoria (cada 5 segundos), en pausa. Tras tres fallos automáticos la página deja de reintentar y lo avisa.
- Un navegador sin `OffscreenCanvas` en workers ejecuta todo el juego en la página, como la primera edición web: funciona igual, pero más lento.
- Cada exportación se guarda como siempre en `data/exports` y además se copia a `/files/downloads`, cuyos archivos el navegador descarga al computador del visitante. El lanzador lo activa con la propiedad de Java `ancientseas.downloadsDir=/files/downloads`, que la edición de escritorio no usa.

## PIN de administración

En la edición de escritorio el PIN se guarda como una huella PBKDF2-HMAC-SHA256 con sal y 600 000 iteraciones, el mínimo que recomienda OWASP. Si un PIN guardado usa menos iteraciones, se vuelve a guardar con el costo actual la próxima vez que alguien entra con él.

En la edición web el PIN también empieza en **1234** y se cambia igual, con **Cambiar PIN**. El nuevo PIN se guarda en `admin.properties` dentro del almacenamiento de ese navegador, así que solo vale para ese navegador y perfil: no hay un PIN global ni se sincroniza entre visitantes o equipos, y otro navegador sigue empezando con 1234. Las huellas nuevas usan PBKDF2 con 1 000 iteraciones (propiedad `ancientseas.pinIterations=1000`). Ese costo **no es una protección criptográfica fuerte**: el PIN web es solo una barrera de uso local para que nadie entre al editor por descuido, no una autenticación de servidor, y cualquiera con acceso a ese navegador puede leer o editar sus datos. Un costo mayor congelaría la página, porque CheerpJ ejecuta Java en el hilo de la página (en las pruebas, 120 000 iteraciones tardaron unos tres minutos). Como la huella web ya tiene el costo configurado, entrar con ella no la vuelve a guardar con 600 000 iteraciones.

En ambas ediciones el PIN por defecto calcula su huella solo cuando alguien intenta entrar a la administración, no al abrir el juego.

## Rendimiento

CheerpJ ejecuta todos los hilos de Java en un solo hilo del navegador y dibuja Java2D por software. En la primera edición web eso dejaba la partida en unos 9 FPS a densidad 1 y 3 FPS a densidad 2 (Chromium sin GPU, 1400 × 767). La edición actual separa el trabajo:

- la simulación y el dibujo del océano van en el worker, y el océano se pinta con Canvas2D del navegador en lugar de rasterizar Java2D en CheerpJ;
- el brillo de los animales usa degradados nativos de Canvas2D;
- las distancias entre vectores usan `Math.sqrt` en lugar de `Math.hypot`, con el mismo resultado y mucho menos costo en CheerpJ;
- el HUD de Swing se repinta solo cuando llega un estado nuevo del juego.

Las reglas, las criaturas, los efectos y la resolución son los mismos que en escritorio. Criterio de aceptación: al menos 35 estados nuevos de la simulación dibujados por segundo, de forma estable, durante una partida. Medido en Windows con Brave, densidad 1,25 y la ventana completa: más de 58 por segundo. El rendimiento depende del procesador del equipo.

La página tiene un modo de laboratorio (`?lab=1`) con el panel de mediciones, la prueba automática de 60 segundos y el reinicio manual del worker. Sin ese parámetro no se mide nada ni se muestran esos controles.

## Limitaciones

- Los datos son de cada navegador: no se comparten entre visitantes ni entre equipos, y se pierden si se borran los datos del sitio o se usa una ventana privada.
- El PIN de la edición web es de cada navegador y perfil, usa una huella de bajo costo y solo protege la copia local de ese navegador; no es una autenticación de servidor. Si se borran los datos del sitio, vuelve a ser 1234.
- La primera carga descarga el entorno de Java y en las pruebas tardó cerca de un minuto en mostrar el menú; las siguientes aprovechan la caché del navegador.
- La edición web usa CheerpJ Community Edition, gratuita para uso personal y no comercial, como este proyecto académico. La página muestra la atribución "Built with CheerpJ".
- Se probó en Chromium (Linux) y en Brave (Windows). Firefox y Safari no se probaron.
- La fluidez depende sobre todo del procesador. Los menús y diálogos de Swing siguen dibujándose por software en la página, así que con zoom del 150 % o 200 % van más lentos que al 100 %.
- Durante unos minutos después de publicar una versión nueva, el navegador puede tener en caché parte de los archivos anteriores. Si el juego no arranca justo después de una actualización, basta con recargar la página.

## Mantenimiento

Cada cambio que llega a `main` vuelve a publicar el sitio automáticamente. Mientras no cambie la carpeta `/files/ancient-seas/data` ni el formato de los archivos, las partidas y ajustes que cada visitante tiene en su navegador siguen funcionando con la versión nueva.
