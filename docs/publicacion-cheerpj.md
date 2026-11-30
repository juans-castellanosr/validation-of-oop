# Publicación web con CheerpJ

La edición web de Ancient Seas está en <https://juans-castellanosr.github.io/validation-of-oop/>. Ejecuta en el navegador el mismo JAR de Java 17 que la edición de escritorio, con [CheerpJ 5.0](https://cheerpj.com/), así que el código del juego es el mismo y `java -jar` sigue funcionando igual.

## Cómo se publica

El workflow `.github/workflows/deploy-cheerpj-pages.yml` se ejecuta con cada _push_ a `main` (o a mano desde **Actions**). Compila y prueba el proyecto con `./gradlew build`, comprueba que el JAR tenga la clase principal y el catálogo, y publica en GitHub Pages un sitio con dos archivos: `index.html` (el lanzador de `web/index.html`) y `ancient-seas.jar`. Para que funcione, el repositorio debe tener **Settings > Pages > Source** en **GitHub Actions**.

## Cómo funciona en el navegador

- El lanzador inicia CheerpJ con Java 17 y ejecuta el JAR desde `/app/<ruta del sitio>/ancient-seas.jar`. En CheerpJ, `/app/` es la raíz del servidor, por eso la ruta incluye `/validation-of-oop/`.
- Los datos del juego (catálogo, ajustes, partidas, puntuaciones y registro) quedan en `/files/ancient-seas/data`, que CheerpJ guarda en el almacenamiento del navegador (IndexedDB). En el primer arranque se copian el catálogo y los ajustes incluidos en el JAR.
- Cada exportación se guarda como siempre en `data/exports` y además se copia a `/files/downloads`, cuyos archivos el navegador descarga al computador del visitante. El lanzador lo activa con la propiedad de Java `ancientseas.downloadsDir=/files/downloads`, que la edición de escritorio no usa.

## PIN de administración

En la edición de escritorio el PIN se guarda como una huella PBKDF2-HMAC-SHA256 con sal y 600 000 iteraciones, el mínimo que recomienda OWASP. Si un PIN guardado usa menos iteraciones, se vuelve a guardar con el costo actual la próxima vez que alguien entra con él.

En la edición web el PIN también empieza en **1234** y se cambia igual, con **Cambiar PIN**. El nuevo PIN se guarda en `admin.properties` dentro del almacenamiento de ese navegador, así que solo vale para ese navegador y perfil: no hay un PIN global ni se sincroniza entre visitantes o equipos, y otro navegador sigue empezando con 1234. Las huellas nuevas usan PBKDF2 con 1 000 iteraciones (propiedad `ancientseas.pinIterations=1000`). Ese costo **no es una protección criptográfica fuerte**: el PIN web es solo una barrera de uso local para que nadie entre al editor por descuido, no una autenticación de servidor, y cualquiera con acceso a ese navegador puede leer o editar sus datos. Un costo mayor congelaría la página, porque CheerpJ ejecuta Java en el hilo de la página (en las pruebas, 120 000 iteraciones tardaron unos tres minutos). Como la huella web ya tiene el costo configurado, entrar con ella no la vuelve a guardar con 600 000 iteraciones.

En ambas ediciones el PIN por defecto calcula su huella solo cuando alguien intenta entrar a la administración, no al abrir el juego.

## Rendimiento

CheerpJ ejecuta todos los hilos de Java en un solo hilo del navegador y no interrumpe a un hilo ocupado, y dibuja cada operación de Java2D por software, con un costo que crece con los píxeles de la pantalla. Por eso el mismo JAR que en escritorio va a 60 FPS es mucho más lento en el navegador, sobre todo en pantallas de alta densidad. Para reducir ese costo sin cambiar cómo se ve el juego:

- El fondo fijo del océano y el brillo de cada animal se dibujan una vez a la resolución real de la pantalla y luego solo se copian. Antes el fondo se guardaba a la mitad de resolución en pantallas de densidad 2, se veía borroso y copiarlo costaba unos 235 ms por fotograma.
- Las hojas de las algas usan el color que su degradado tiene a esa altura, en lugar de un degradado por hoja.
- Las animaciones del menú y de la pantalla final avanzan con el tiempo real, así que van a la misma velocidad aunque el navegador dibuje menos fotogramas.
- La huella del PIN se calcula fuera del hilo de la interfaz y en tramos cortos, con el mensaje «Comprobando el PIN…», para que la página no se congele. En el navegador la comprobación tarda un poco más porque comparte el hilo con las animaciones.

Mediciones en Chromium sin GPU (WSL2), ventana de 1400 × 767: el menú pasó de 14 a 18 FPS y la partida de 6 a 9 FPS con densidad 1; con densidad 2, el menú pasó de 3 a 8 FPS y la partida de 2 a 3 FPS. El objetivo de 60 FPS en el navegador sigue pendiente: en ese entorno, un repintado de Swing vacío en CheerpJ solo llega a unos 40 FPS.

## Limitaciones

- Los datos son de cada navegador: no se comparten entre visitantes ni entre equipos, y se pierden si se borran los datos del sitio o se usa una ventana privada.
- El PIN de la edición web es de cada navegador y perfil, usa una huella de bajo costo y solo protege la copia local de ese navegador; no es una autenticación de servidor. Si se borran los datos del sitio, vuelve a ser 1234.
- La primera carga descarga el entorno de Java y en las pruebas tardó cerca de un minuto en mostrar el menú; las siguientes aprovechan la caché del navegador.
- La edición web usa CheerpJ Community Edition, gratuita para uso personal y no comercial, como este proyecto académico. La página muestra la atribución "Built with CheerpJ".
- Se probó en Chromium. Firefox y Safari no se probaron.
- La fluidez depende de la velocidad del procesador y de la densidad de la pantalla, no de la tarjeta gráfica, porque CheerpJ dibuja por software. Con zoom del 150 % o 200 % el juego va más lento que al 100 %.

## Mantenimiento

Cada cambio que llega a `main` vuelve a publicar el sitio automáticamente. Mientras no cambie la carpeta `/files/ancient-seas/data` ni el formato de los archivos, las partidas y ajustes que cada visitante tiene en su navegador siguen funcionando con la versión nueva.
