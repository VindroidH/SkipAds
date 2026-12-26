# SkipAds v2: diseño

Fecha: 2026-12-25. Estado: borrador para aprobación. Las decisiones marcadas **[llamada mía]** las tomé yo y no fueron acordadas; el resto lo dijo o aceptó el usuario.

## Intención y por qué

El usuario usa un fork propio de SkipAds (`glgrcrtv-cr/SkipAds`, rama `mejoras`, APK por GitHub Actions, `applicationId` `com.vindroid.skipads.cr`) y una variante funcional llamada SkipAds Plus. Quiere reiniciar el proyecto con una arquitectura más técnica y profesional porque hoy no logra el objetivo: el salto o cierre de anuncios es lento y se nota.

La causa principal, dicha por el usuario: el auto-toque necesita varios toques por la cantidad de ventanas que aparecen antes de cerrar un anuncio (por ejemplo Instagram: menú, "Bloquear", "No es relevante"; YouTube: "Patrocinado", "Bloquear", etc.). Cada paso espera la siguiente ventana y esa espera es visible.

Resultado deseado: que el anuncio desaparezca casi sin que se perciba el anuncio ni el proceso, y que además se ejecute la cadena completa de feedback ("Bloquear", "No es relevante") para que la app muestre menos anuncios después. Se usará mejor Accessibility Services + Shizuku e IA que corra en el teléfono.

## Dispositivo y contexto

- Honor X7, Snapdragon, MagicOS 7.1 (Android 13).
- Herramientas ya instaladas: Shizuku, rish, Termux y otras.
- El usuario no tiene API key de ningún LLM, por lo que la IA no puede depender de un servicio en la nube.

## Objetivos

- Ocultar el anuncio al instante con un overlay mientras la cadena se ejecuta por detrás.
- Ejecutar la cadena de feedback completa, más rápida y sin parpadeos.
- Un solo salto por anuncio, con tiempos que se adapten solos al equipo y a la app.
- Silenciar y usar un fade discreto cuando haga falta (dicho antes por el usuario).
- Actuar solo en apps que contienen publicidad: Facebook (`com.facebook.katana`, Reels y feed), Instagram (`com.instagram.android`), YouTube (`com.google.android.youtube`) y Google Discover. No en apps del sistema ni en otras de usuario.
- Reglas declarativas por app, en texto, estilo uBlock con secuencias por app (el usuario ya pidió un motor así).
- IA local solamente: OCR en el dispositivo y aprendizaje de tiempos a partir de un log. Sin LLM.

## No objetivos (del primer hito) **[llamada mía]**

- Filtro DNS local (NXDOMAIN, `$dnsrewrite`, `@@`) y compatibilidad con listas Adblock Plus (Fanboy Anti-Facebook, `##`, `##var:href`). El usuario los pidió antes; los dejo para un hito posterior, no los descarto.
- Cualquier servicio en la nube o dependencia de API key.

## Antiobjetivos

- Parpadeos, scroll visible o pantallas intermedias a la vista.
- Toques a ciegas que cierren o pulsen contenido real.
- Actuar fuera de las apps listadas.
- Consumo notable de batería por vigilancia constante.

## Restricciones técnicas encontradas

- `AccessibilityService.takeScreenshot` tiene intervalo mínimo de 333 ms desde Android 12 (antes 1000 ms). Detectar por píxeles solo sirve como respaldo, no como vía rápida.
- Shizuku permite inyectar eventos de entrada directo al input dispatcher con UID shell, sin pasar por gestos de accesibilidad.
- Meta ensucia los datos de accesibilidad de anuncios y publicaciones patrocinadas (medido por terceros en la web); en la app nativa hay que medirlo en el equipo del usuario.
- OCR con ML Kit funciona 100 % en el dispositivo.
- Las animaciones del sistema alargan cada paso; se pueden poner a 0 con `settings put global animator_duration_scale 0` vía Shizuku. El efecto real en este equipo está por medir.

## Enfoques considerados

1. **Solo nodos de accesibilidad.** `performAction(ACTION_CLICK)` por nodo cuando aparece. Robusto y limpio, pero depende de que Meta exponga los nodos.
2. **Macro calibrada con Shizuku.** Toda la cadena inyectada con tiempos aprendidos. Lo más rápido, pero los toques a ciegas fallan si el layout cambia.
3. **Híbrido (elegido por el usuario).** Detalle abajo.

## Diseño elegido (enfoque 3)

Módulos **[llamada mía: nombres y límites]**:

- **Detector.** Eventos de accesibilidad (`TYPE_WINDOW_CONTENT_CHANGED`, `TYPE_WINDOW_STATE_CHANGED`) filtrados por paquete. Busca marcadores ("Publicidad", "Patrocinado", "Sponsored"…). Si el árbol no trae texto, OCR local sobre captura como respaldo.
- **Motor de reglas.** Lee archivos `.txt` por app con secuencias de pasos (selector de texto o id, acción, verificación, espera máxima). Sustituye a `AppRules/reglas-reels.json`.
- **Masker.** Overlay `TYPE_ACCESSIBILITY_OVERLAY` que tapa el anuncio en cuanto el Detector lo marca, y se retira al terminar la cadena.
- **Ejecutor.** Por cada paso intenta primero clic por nodo; si no hay nodo, inyecta la coordenada calibrada vía Shizuku. Tras cada paso verifica con algo barato (cambió la ventana, apareció el siguiente nodo). Pone la escala de animación a 0 solo durante la cadena y la restaura después, incluso si falla.
- **Calibrador.** Aprende tiempos y coordenadas por app y por equipo a partir de un log, sin LLM.
- **Registro.** Mide latencias reales (detección → overlay → fin de cadena) para validar objetivos y alimentar al Calibrador.

Metas numéricas **[llamada mía, a validar con mediciones]**: overlay visible en ≤ 100 ms tras la detección; cadena completa en ≤ 600 ms en promedio.

Lenguaje y estructura **[llamada mía]**: Java (cambiado desde Kotlin: el proyecto existente y su CI ya compilan en Java), inyección con proceso `sh` persistente de Shizuku (no UserService), rama nueva `v2` del fork reutilizando `applicationId` y la CI existente. El constructor debe confirmar esto contra el código real del fork.

## Alcance del primer hito

Facebook (Reels y feed) e Instagram primero. YouTube y Google Discover se suman en hitos posteriores, una vez validada la fase 0. (El usuario aceptó la recomendación.)

## Decisiones añadidas tras la revisión **[todas llamadas mías]**

- **Fase 0 de medición, antes de construir.** Un APK de diagnóstico que el usuario instala en el Honor X7 y que vuelca el árbol de accesibilidad de cada app objetivo, mide latencias de eventos y registra las cadenas de ventanas. Con eso se decide si las metas de 100 ms y 600 ms son alcanzables y qué método de detección usa cada app. Si el árbol no da bounds fiables, el Masker cubre una zona fija (en Reels el anuncio ocupa la pantalla completa, así que se cubre toda) y el OCR queda para confirmar.
- **Reglas compiladas, sin temporizadores (idea del usuario: decidir como lo hacen las listas de bloqueo).** Las reglas `.txt` se compilan al arrancar el servicio a un índice en memoria por paquete. Detectar un anuncio es una búsqueda en ese índice por evento, sin sondeo ni `sleep`. Cada paso de la cadena espera un evento (aparece el nodo, cambia la ventana) con un tope de tiempo, nunca una espera fija. La fase 0 deja de ser solo medición: su volcado genera la primera lista de reglas por app. Bloqueo de red o DNS no sirve para anuncios dentro del feed de Meta porque salen del mismo dominio que el contenido (por lo que sé, a confirmar en la fase 0), así que la vía principal es la regla cosmética por app.
- **Masker.** Dirigido por eventos, con tope de duración (3 s) y cancelación al cambiar de ventana o de Reel. Nunca persiste sin una regla activa.
- **Shizuku.** La inyección y la escala de animación son una mejora, no un requisito. Sin Shizuku el Ejecutor opera solo con nodos de accesibilidad y la app avisa del modo degradado. Un watchdog restaura `animator_duration_scale` si el proceso muere a mitad de la cadena.
- **Cadena de feedback.** Cada paso se verifica; si la verificación falla, se aborta y se registra, nunca se continúa a ciegas. Hay un modo ensayo que ejecuta todo menos el último clic y registra lo que habría hecho.
- **Pruebas.** Sin emulador. Se prueba en el Honor X7 con el APK de diagnóstico y los registros que el usuario comparte. El motor de reglas tiene pruebas unitarias en la JVM.
- **Calibrador.** Percentil (p90) de las latencias observadas por app y paso, con ventana móvil. El registro es local, rota por tamaño y se puede borrar desde ajustes.
- **Google Discover.** Vive en `com.google.android.googlequicksearchbox`. Se permite ese paquete solo en la superficie Discover, como excepción a "no apps del sistema".
- **Código existente.** Se leerá el fork `glgrcrtv-cr/SkipAds` (rama `mejoras`) y el APK de SkipAds Plus durante la planificación; lo que Plus hace bien se enumerará ahí y se conservará.

## Pendiente de decidir por el constructor

- Sintaxis exacta del archivo de reglas.
- Pantalla de ajustes y activación por app.
- Estrategia de pruebas (harness de medición de latencia, tests del motor de reglas).
- Migración o descarte de `reglas-reels.json` y de lo que SkipAds Plus ya hace bien.
