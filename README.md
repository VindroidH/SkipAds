# SkipAds

android skip ads

Modified version (2026-12-05): Spanish/English keywords, retry and rule loading fixes, `cover`, `mute` and `swipe` actions, Shizuku activation, `scroll` action.

# How to use

1. Get accessibility permissions.  
   Each brand of mobile phone entrance has a slight difference, please find yourself.
2. Load the configuration file.  
   You can put the file(*.json) in the /sdcard root directory.

# Rule config

| Name         | Type      | Description                                        |
| :------------- | :---------- | :--------------------------------------------------- |
| package      | String    | `*Required*` package name                          |
| rule         | String    | `*Required*` value:`default`, `custom`             |
| custom_rules | JSONArray | when rule is`custom` need this, see `custom rules` |

`custom_rules`

| Name    | Type   | Description                                                              |
| :-------- | :------- | :------------------------------------------------------------------------- |
| keyword | String | `*Optional*` triggered keyword, default value:`跳过`                     |
| class   | String | `*Optional*` the class name of the triggered                             |
| action  | String | `*Optional*` value:`click`, `back`, default value: `click`, see `action` |

`action`

| Name  | Description           |
| :------ | :---------------------- |
| click | click the view        |
| back  | click the back button |

```json
[
{"package": "com.test.app1", "rule": "default"},
{"package": "com.test.app2", "rule": "custom", "custom_rules":[
    {"keyword": "以后再说", "class": "com.test.app2.MainActivity", "action": "click"},
    {"keyword": "马上更新", "action": "back"}
]}
]
```

## SkipAds v2 (rama `v2`)
Cierra anuncios de Facebook e Instagram con una cadena de toques guiada por eventos de accesibilidad y un overlay inmediato que tapa el anuncio mientras corre. El nucleo (`core`) es Java puro y tiene pruebas unitarias; la capa Android (`engine`) no se ha probado en un dispositivo.

### Instalacion v2
1. Descargue el artefacto `skipads-debug` del workflow `apk` de la rama `v2` e instale el APK. Convive con el original (`com.vindroid.skipads.cr`).
2. Active el servicio de accesibilidad (**Auth a11y service**).
3. Opcional: **Activar con Shizuku** para el respaldo de toques por shell y para poner las animaciones a 0 durante la cadena. Cualquier mejora de velocidad de esa inyeccion esta por medir en la fase 0; no se promete.

### Toque por uinput (opcional, con Shizuku)
Con Shizuku activo, SkipAds lanza un demonio nativo (`native/uinputd`, Rust) que crea una pantalla tactil virtual y recibe los toques por una linea de texto, sin lanzar un proceso por toque. Es la primera opcion cuando esta disponible (etiqueta de latencia `inject#uinput`). Orden de respaldo: uinput, luego `input tap` por Shizuku (`inject#shizuku`), luego gesto de accesibilidad (`inject#gesture`). Si el demonio no arranca o muere, se usa el siguiente automaticamente. La ganancia de velocidad se debe confirmar con los numeros de la fase 0; no se promete ninguna. No probado en dispositivo.

### Fase 0 (obligatoria antes de confiar en las reglas)
1. Pulse **Diagnóstico 180 s** y recorra, despacio y a mano (2 s por pantalla): **Facebook** (feed y un Reel); **Instagram** (feed); **YouTube** (inicio y un video con anuncio: toque los tres puntos del anuncio / "Por qué veo este anuncio"); **Google Discover** (deslice a la derecha desde el inicio o abra el feed de la app Google; abra el menú de una tarjeta patrocinada). Se registran las cuatro apps aunque no haya reglas; si no se puede crear el archivo, un aviso lo indica.
2. Al terminar (180 s) un aviso indica la ruta. El archivo `diag-*.txt` queda en **Descargas/SkipAds** (visible en el gestor de archivos, Android 10+) y tambien en `Android/data/com.vindroid.skipads.cr/files/` (oculto en Android 13: `adb pull` o `rish -c 'cat ...'`). Si el servicio de accesibilidad no esta activo, el boton abre sus ajustes en vez de grabar. Envie el nuevo archivo diag.
3. El archivo contiene texto visible en pantalla. Queda solo en el telefono; revisenlo antes de compartirlo.

### Reglas de cadena
Una regla por linea: `paquete##matcher=>paso->paso`
- Matcher: `campo<op>valor`. Campos: `text`, `desc`, `id`, `any`. Operadores: `=` igual, `~` contiene, `^` empieza, `$` termina.
- Pasos: `click matcher` o `back`. Tiempo limite por paso: 800 ms; si el paso no aparece, la cadena aborta y no continua.
- Comentarios: lineas que empiezan con `!`. Lineas en blanco se ignoran.
- Una linea con error se omite y se informa con su numero; el resto del archivo se carga.
- Cargue el archivo con **Cargar reglas de cadena (.txt)**. Ejemplo (`AppRules/reglas-cadena.txt`):

```
com.instagram.android##text=Patrocinado=>click desc~Más opciones->click text=Bloquear
```

(Ejemplo de sintaxis, no verificado.) El archivo `AppRules/reglas-cadena.txt` se entrega con todas las reglas comentadas con `!` y sin verificar: no hay pasos confirmados hasta el volcado de la fase 0.

### Modo ensayo
Interruptor "Modo ensayo" en la app (`SharedPreferences "chain"`, `dry`): detecta y muestra el destello, pero no toca.

### Limites conocidos
- Codigo Android sin probar en un dispositivo.
- Metas por validar con la fase 0: overlay <= 100 ms, cadena <= 600 ms.
- La calibracion solo registra latencias (p90); aun no ajusta tiempos.
- El filtro DNS y las listas Adblock Plus quedan para un hito posterior; YouTube y Google Discover, para el siguiente.

## Reglas incluidas (verificadas con volcados reales)

`AppRules/reglas-cadena.txt` trae reglas activas para Instagram y YouTube (Facebook y Discover aun sin regla). Cargalas con "Cargar reglas de cadena (.txt)". El paso intermedio de YouTube (menu tras "Mas opciones") no se capturo: si la cadena no cierra el anuncio, repite el diagnostico y mandalo.

## Si no hace nada

1. Abre la app y mira la linea de estado: servicio ACTIVO, cadenas > 0, y si "Eventos" sube al usar Instagram/YouTube. "Disparadores" sube cuando ve un anuncio. Las reglas vienen dentro del APK; "Usar reglas incluidas" las restablece.
2. Activa "Modo ensayo": si hay destello al salir un anuncio, la deteccion funciona y falla solo el toque.
3. Para mandarme el registro: `rish -c 'logcat -d | grep SkipAds'` y pega la salida.
