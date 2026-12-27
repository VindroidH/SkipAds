Fork de SkipAds con acciones para saltar anuncios de Reels en Facebook. Compilacion de depuracion, sin probar de forma amplia.

## Acciones
- `swipe` y `scroll`: saltan el anuncio al detectar la etiqueta, un solo salto por anuncio.
- `mute`: silencia mientras la etiqueta esta visible.
- `fade`: capa oscura breve durante el salto (`alpha`, `hold`, `out`).
- `click` y `back`: pulsar un boton o volver.

## Filtros avanzados
`match`, `field`, `node`, `clickable`, `x_min`, `x_max`, `y_min`, `y_max`, `unless` e `inside`.

## Tiempos
Aprende la duracion de la transicion (salida, asentamiento, gesto) y ajusta espera, reintento y fundido. Reinicio desde la app.

## Otros
- Activacion del servicio con Shizuku.
- Filtro DNS local (NXDOMAIN) con lista de dominios desde archivo o URL.

## Instalacion
Instale `SkipAds-cr-*-debug.apk`, cargue `reglas-reels.json` con **Select rule config** y active el servicio de accesibilidad. El identificador es `com.vindroid.skipads.cr`, asi que se instala junto al original. Comprobacion de integridad en `SHA256.txt`.

## v2 (rama `v2`, sin probar en dispositivo)
- Cadena de toques guiada por eventos de accesibilidad con overlay inmediato (tope 3000 ms) para Facebook e Instagram.
- Reglas de texto (`AppRules/reglas-cadena.txt`), cargadas con **Cargar reglas de cadena (.txt)**. Una linea con error se omite y se informa con su numero.
- Instagram: la regla es provisional y sin verificar hasta tener el volcado de la fase 0.
- Fase 0: **Diagnóstico 180 s** graba 4 apps (Facebook, Instagram, YouTube, Discover; líneas `T <ms> <paquete>`, máx. 60 volcados por app) en `diag-*.txt` en `Android/data/com.vindroid.skipads.cr/files/`.
- Modo ensayo: preferencia `chain`/`dry`, sin interfaz todavia.
- Calibracion: solo registra latencias (p90); aun no ajusta tiempos.
- Pendiente: filtro DNS y listas Adblock Plus en el nuevo motor, YouTube y Google Discover.
