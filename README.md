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
3. Opcional: **Activar con Shizuku** para la inyeccion rapida de toques y para poner las animaciones a 0 durante la cadena.

### Fase 0 (obligatoria antes de confiar en las reglas)
1. Pulse **Diagnóstico 60 s** y desplacese por Facebook e Instagram.
2. Recupere `diag-*.txt` de `Android/data/com.vindroid.skipads.cr/files/`.
3. El archivo contiene texto visible en pantalla. Queda solo en el telefono; revisenlo antes de compartirlo.

### Reglas de cadena
Una regla por linea: `paquete##matcher=>paso->paso`
- Matcher: `campo<op>valor`. Campos: `text`, `desc`, `id`, `any`. Operadores: `=` igual, `~` contiene, `^` empieza, `$` termina.
- Pasos: `click matcher` o `back`. Tiempo limite por paso: 800 ms; si el paso no aparece, la cadena aborta y no continua.
- Comentarios: lineas que empiezan con `!`. Lineas en blanco se ignoran.
- Una linea con error se omite y se informa con su numero; el resto del archivo se carga.
- Cargue el archivo con **Cargar reglas de cadena (.txt)**. Ejemplo (`AppRules/reglas-cadena.txt`):

```
com.instagram.android##text=Cotizar=>click text=Bloquear->click text=No es relevante
```

La regla de Instagram de ese archivo es provisional y sin verificar: ajustela con el volcado de la fase 0.

### Modo ensayo
Existe la preferencia `SharedPreferences "chain"`, clave booleana `dry`. Todavia no tiene interfaz para activarla.

### Limites conocidos
- Codigo Android sin probar en un dispositivo.
- Metas por validar con la fase 0: overlay <= 100 ms, cadena <= 600 ms.
- La calibracion solo registra latencias (p90); aun no ajusta tiempos.
- El filtro DNS y las listas Adblock Plus quedan para un hito posterior; YouTube y Google Discover, para el siguiente.
