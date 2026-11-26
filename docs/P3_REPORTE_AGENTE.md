# Reporte del agente — P3 Servicios

Branch: `p3-servicios`. Un commit local por tarea, **sin push**.

## 1. Resumen

| Tarea | Estado | Commit |
|---|---|---|
| T1 Contactos con teléfono, WhatsApp y llamadas | Terminada y probada | `P3 T1` |
| T2 Leer y resumir PDF del teléfono | Terminada. Backend probado con `curl`; la app compila pero **no se pudo probar en teléfono** | `P3 T2` |
| T3 Linterna y cámara | Terminada. Backend probado; la app compila, falta probar en teléfono | `P3 T3` |
| T4 Clima (Open-Meteo) | Terminada y probada con datos reales | `P3 T4` |
| T5 Lugares guardados + favoritos de Waze | Terminada y probada (el favorito `home` no se probó en vivo, ver §6) | `P3 T5` |
| T6 Pedir comida por WhatsApp | Terminada y probada | `P3 T6` |
| T7 Pantalla "Mis notas" | Terminada, compila; falta probar en teléfono | `P3 T7` |
| T8 Fila "Cerrar sesión" | **Sin cambios: ya existía** (`CaregiverScreens.kt`, `SettingsScreen`, usa `onLogout`, está antes del texto final). Por eso no hay commit | — |
| Fix: el planner devolvía una lista (500 en `/process`) | Corregido y probado (ver §8) | `P3 fix` |
| T9 Robustez ante 503/UNAVAILABLE de Gemini | Terminada y probada (ver §8) | `P3 T9` |
| T11 Importar contactos del teléfono | Backend probado; app compila, **sin probar en teléfono** (ver §8) | `P3 T11` |
| T10 Voz nativa en la app | Terminada; compila, **sin probar en teléfono** (ver §8) | `P3 T10` |
| Opcional T2: botón "Escuchar" (TTS) | Hecho dentro de T10 | `P3 T10` |

Además: este reporte y la sección P3 de `docs/MD5_Plan_de_Producto.md` (servicios construidos; P3 **no** se marca como terminada).

## 2. Archivos creados o modificados, y por qué

### Backend — T1 (contactos)
- `agents/agent_contacts/*` (nuevo, 8012): guarda y resuelve contactos en `contact_book/{uid}/items/{nombre_normalizado}`. `contact_add` actualiza solo los campos que vienen (`merge`). `contact_resolve` busca en `contact_book` y completa el usuario de Telegram con el mapa viejo `contacts/{uid}`, para que los contactos anteriores sigan funcionando. Es el único agente de este grupo con Firestore.
- `agents/agent_whatsapp/*` (nuevo, 8013): arma `https://wa.me/<dígitos>?text=<msg>`. Solo `internal_net`.
- `agents/agent_phone/*` (nuevo, 8014): arma `tel:+<dígitos>`. Solo `internal_net`.
- `agents/agent_telegram/*`: ahora solo arma el link con el usuario que ya resolvió el Orchestrator. Se quitó `firebase-admin`.
- `docker-compose.yml`: servicios nuevos; `agent_telegram` pasa a solo `internal_net`, sin `env_file` ni volumen `database`.
- `orchestrator/main.py`: `CONTACT_TOOLS` y `_resolve_contact_params`. Antes de la política y de pedir confirmación, resuelve el contacto. Si no existe o falta el dato responde `info` con ejemplo de cómo guardarlo (arregla el bug de confirmar algo imposible). Si `agent_contacts` está caído responde `error` sin tumbar el Orchestrator. Textos en `_summarize_action` para WhatsApp y llamada.
- `orchestrator/policy_engine/policy.py`: `contact_list` 0, `whatsapp_send` 3, `phone_call` 3.
- `orchestrator/llm_planner/tools_registry.py`: `contact_add` (nombre + teléfono y/o usuario Telegram), `contact_list`, `whatsapp_send`, `phone_call`, `telegram_send` redescrito para distinguir canales.

### Backend — T2 (PDF)
- `agents/agent_file/main.py`, `capabilities.py`: capacidad `document_extract` (PDF en base64 → texto, tope 30 000 caracteres, indica si se recortó, maneja PDF cifrado o dañado). `file_read` queda igual. Sigue solo en `internal_net`.
- `orchestrator/llm_planner/planner.py`: `_call_gemini` acepta `as_json=False` y se agregó `answer_from_document`. Reutiliza el mismo cliente y la misma cadena de modelos (no se duplica la API key).
- `orchestrator/main.py`: `DEVICE_TOOLS` (tipo de respuesta `device_action` sin llamar agentes) y `POST /document` (política → `document_extract` con timeout de 60 s → Gemini solo con el texto; PDF sin texto responde "imagen escaneada").
- `gateway/main.py`, `gateway/interfaces/app_adapter.py`: `POST /app/document` (multipart). La validación de `X-App-Secret` se extrajo a `_check_app_secret` y la usan ambos endpoints. Límite 10 MB. Timeout de 90 s hacia el Orchestrator.
- `gateway/requirements.txt`: `python-multipart==0.0.34`.
- `orchestrator/policy_engine/policy.py`, `tools_registry.py`: `document_query` riesgo 0.
- App: `data/AppModels.kt` (`DEVICE_ACTION`, `action`, `params`), `data/DocumentsStore.kt` (consentimiento apagado por defecto, modo, URI de carpeta; `SharedPreferences` como `ConnectionStore`), `data/DocumentFinder.kt` (busca PDF por nombre sin tildes/mayúsculas, el más reciente; `DocumentsContract` para una carpeta, `File` para "Todos los archivos"; sin dependencias nuevas), `data/GuardianRepository.kt` (`sendDocument` multipart; error común en `callBackend`), `device/DeviceActions.kt` (ejecuta `device_action`; revisa consentimiento y 10 MB antes de subir), `ui/screens/documents/*` (pantalla Configuración → Documentos), `ui/screens/assistant/*` (muestra "Buscando el documento…" y luego la respuesta en la misma tarjeta), `GuardianApplication.kt`, `navigation/LinkNavigation.kt`, `ui/screens/caregiver/CaregiverScreens.kt` (fila "Documentos"), `AndroidManifest.xml` (`MANAGE_EXTERNAL_STORAGE`, solo se usa si la persona elige "Todos los archivos").

### Backend/App — T3 (linterna y cámara)
- `orchestrator/main.py` (`DEVICE_TOOLS`), `policy.py`, `tools_registry.py`: `flashlight(state)` y `camera_open()` riesgo 0, con descripciones que las distinguen.
- `device/DeviceActions.kt`: linterna con `CameraManager.setTorchMode` sobre la primera cámara con `FLASH_INFO_AVAILABLE` (mensaje claro si no hay flash); cámara con `MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA` (mensaje claro si no hay app).

### T4 (clima)
- `agents/agent_weather/*` (nuevo, 8015, `internal_net` + `public_net`): geocodifica y consulta el pronóstico con `httpx` (timeout 8 s). Sin lugar usa Ciudad de Guatemala. Errores claros.
- `docker-compose.yml`, `main.py`, `policy.py`, `tools_registry.py`: cableado.

### T5 (lugares)
- `agents/agent_places/*` (nuevo, 8016): `place_add`, `place_list`, `place_resolve` (interna) en `places/{uid}/items/{nombre_normalizado}`. Ignora "mi/la/el" al inicio para que "mi casa" y "casa" sean lo mismo.
- `orchestrator/main.py`: `_resolve_place_params` cambia el destino de `navigate_to` y `ride_request` por la dirección guardada. Si no hay coincidencia o el agente está caído, deja el destino tal cual (un servicio caído no debe impedir navegar).
- `agents/agent_navigation/main.py`: con Waze y destino "casa/home/trabajo/work" que llega sin resolver, usa `https://waze.com/ul?favorite=home|work&navigate=yes`.

### T6 (comida)
- `orchestrator/main.py`: `food_order(restaurant, order)` se resuelve como contacto (campo `restaurant`), arma el mensaje y al ejecutar se traduce a `whatsapp_send`. No hay agente nuevo. `CONTACT_TOOLS` ahora indica qué parámetro lleva el nombre.
- `policy.py` (riesgo 3), `tools_registry.py`.

### T7 (notas)
- `ui/screens/notes/NotesScreen.kt`, `NotesViewModel.kt`; `SeniorScreens.kt` (botón "Mis notas"); `LinkNavigation.kt` (ruta).

## 3. Decisiones de diseño que no estaban en el documento
1. **`contact_resolve`, `place_resolve` y `document_extract` no están en `RISK_LEVELS` ni en el registry.** Son internas: el LLM no las puede elegir, y si las inventara, la política respondería "herramienta no reconocida".
2. **Nombre normalizado = minúsculas sin tildes** (y sin "/"), para que "María" y "maria" sean el mismo contacto.
3. **La resolución del contacto se hace antes de la política**, como pide el documento. Consecuencia menor: un usuario sin permiso sobre `whatsapp_send` ve primero "no tengo guardado a X" si el contacto no existe.
4. **Geocodificación primero con `countryCode=GT`** y sin país como respaldo, para que "Antigua" sea Antigua Guatemala y no Antigua y Barbuda.
5. **Lugares: si `agent_places` falla se navega igual.** En contactos, en cambio, se responde error: un mensaje a la persona equivocada es peor que no enviarlo.
6. **"Mis notas" reutiliza la ruta del chat** (`sendMessage("Muéstrame mis notas")`) y separa las líneas `- …`. Evité crear un endpoint nuevo en el Gateway (no debe tener lógica de negocio). Es frágil si cambia el formato de `note_list`.
7. **El PDF viaja Gateway → Orchestrator en JSON/base64** (≈13 MB para 10 MB). Es simple y suficiente para el límite actual.
8. **El texto del PDF se trata como dato, no como instrucciones** (el prompt lo dice). Gemini aquí no tiene herramientas.
9. **Nombre del archivo en el multipart: solo ASCII** (se reemplaza lo demás por `_`) para no romper el encabezado HTTP.
10. **T8 sin commit** porque no hubo cambios.

## 4. Versiones y APIs nuevas (con fuente)
- **`python-multipart==0.0.34`** (Gateway). Versión estable más reciente al consultar PyPI con `pip index versions`; https://pypi.org/project/python-multipart/. Compatible con FastAPI 0.115.0 (verificado: el endpoint funciona).
- **Open-Meteo** (sin llave):
  - Geocodificación: `https://geocoding-api.open-meteo.com/v1/search?name=…&count=1&language=es&countryCode=GT` — https://open-meteo.com/en/docs/geocoding-api
  - Pronóstico: `https://api.open-meteo.com/v1/forecast?latitude=…&longitude=…&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=America/Guatemala&forecast_days=2` — https://open-meteo.com/en/docs (con `daily`, `timezone` es obligatorio).
  - **Términos** (https://open-meteo.com/en/terms): la API gratuita es **solo para uso no comercial**; límites de 600/min, 5 000/h, 10 000/día; licencia CC-BY 4.0 (atribución). **Si la alianza con Castor's Pizza vuelve comercial la app, hay que pasar al plan de pago o cambiar de proveedor.**
- **Waze**: `https://waze.com/ul?favorite=home|work&navigate=yes` según el documento de la tarea (no se verificó en fuente nueva).
- No se agregaron dependencias de Android (ni `androidx.documentfile`). Ninguna versión existente cambió.

## 5. Pruebas hechas

Todas contra `http://localhost:8000/app/message` y `/app/document` con `install_id = agente-pruebas-01`.

**T1**
- Guardar "Prueba" con "5555 1234" → `50255551234`. ✔
- WhatsApp → `confirmation`; "sí" → `action_url` `https://wa.me/50255551234?text=Ya%20llegu%C3%A9`. ✔
- Llamada → `confirmation`; "sí" → `tel:+50255551234`. ✔
- Telegram con contacto viejo (mapa `contacts/{uid}`, escrito para la prueba) → `https://t.me/lucia_tg?...`. ✔
- Agregar teléfono a un contacto existente (`+502 4444-9999`) → conserva Telegram y agrega teléfono; "llama a Lucía" (con tilde) funciona. ✔
- Contacto inexistente y contacto sin teléfono → `info`, **sin pedir confirmación**. ✔
- `agent_contacts` detenido → `error` "El servicio de contactos no está disponible…", el Orchestrator sigue vivo. ✔
- `contact_list` → "Tus contactos: Lucia, Prueba." ✔
- `docker compose config --quiet` sin salida; todos los agentes arriba; puertos de los `Dockerfile` coinciden con `AGENT_URLS` (8012–8016). `sync_permissions` ejecutado tras cada tarea (8 usuarios).

**T2** (PDFs sintéticos creados para la prueba, sin datos personales)
- "¿Cuál es el número de póliza?" → "AB-123456". ✔ Resumen correcto. ✔
- Pregunta cuya respuesta no está en el PDF → "El documento no menciona…". ✔
- PDF sin texto → "Ese PDF parece ser una imagen escaneada…" (`info`). ✔
- PDF de 11 MB → `error` "Ese PDF es muy grande; puedo leer documentos de hasta 10 MB." ✔
- Sin `X-App-Secret` → 401. ✔
- `/app/message` "busca el PDF del seguro y dime el número de póliza" → `device_action` `document_query` con `query=seguro`. ✔
- La app compila con `.\gradlew.bat assembleDebug`. ✔

**T3**: "prende/apaga la linterna" → `device_action flashlight` con `state` `on`/`off`; "abre la cámara" y "quiero tomar una foto" → `camera_open`. ✔ Compila. ✔

**T4**: "¿va a llover hoy?" → "Hoy en Ciudad de Guatemala: entre 15 °C y 24 °C, 60 % de probabilidad de lluvia. Mañana: …". "¿cómo está el clima en Antigua?" → datos de Antigua Guatemala. Lugar inexistente → error claro. ✔

**T5**: guardar "mi casa", listar, "llévame a casa" (Maps con la dirección), "casa en Waze" (Waze con la dirección), "trabajo en Waze" sin lugar guardado → `favorite=work`, "Cayalá en Waze" → búsqueda normal. ✔

**T6**: restaurante sin guardar → `info`; guardado → `confirmation` "Pedir por WhatsApp a …"; "sí" → `wa.me` con el mensaje del pedido. ✔

**T7**: compila; el mensaje que usa la pantalla devuelve la lista de notas. ✔

**Verificación de regresión (sección 5), repetida al terminar cada tarea (T1–T6)** con `agente-pruebas-01`: calendario → `result`; "quiero ir a Cayalá" → `action_url` de Google Maps; música → YouTube; "anota…" y "qué anoté" → `result`; "pídeme un Uber" → `confirmation` y "sí" → `action_url` de Uber; "juego de sudoku" → Play Store. **Todo respondió bien al final.** Hubo cuatro fallos aislados ("No pude comunicarme con el asistente") en el calendario (T1), el Uber (T4) y las notas (T5); en los logs del Orchestrator aparecía `503 UNAVAILABLE` de Gemini (alta demanda), y **al repetir la misma petición pasó**. Ver §6.

## 6. Problemas conocidos o deuda técnica
1. **Saturación de Gemini (503).** Resuelto en T9 (§8): la cadena tiene presupuesto de tiempo y un reintento, y si falla la app recibe un `error` claro, no "No pude comunicarme".
2. **No probé nada en un teléfono.** Es obligatorio probar a mano el flujo de PDF, linterna, cámara y notas (ver §7).
3. **PDF escaneados:** sin OCR; solo se avisa. Hay que decidir si el tema de visión/OCR entra en una fase futura.
3b. **El botón "Escuchar" opcional de T2 quedó hecho dentro de T10** (§8).
4. **`MANAGE_EXTERNAL_STORAGE`:** Google Play lo restringe a casos concretos y exige declaración. Para publicar, conviene dejar solo el modo "Una carpeta" o justificar el permiso. Solo funciona en Android 11+; en versiones anteriores la pantalla lo avisa.
5. **Favorito `home` de Waze** no se probó en vivo (comparte código con `work`, que sí). Marcos debe probar el link en un teléfono con Waze.
6. **Voseo en textos existentes** ("¿Confirmás…", "Respondé…", "Tenés…", "Intentá…") en `orchestrator/main.py` y el Gateway. Mi regla 7 pide tutear; no lo cambié para no tocar comportamiento que ya funcionaba. Los textos nuevos están tuteados.
7. **Acciones pendientes viejas de `telegram_send`** guardadas antes de este cambio no traen `telegram_username`; si alguien las confirma, el agente responde un error claro.
8. **"Mis notas" parsea texto.** Si cambia el formato de `note_list` hay que ajustar `NotesViewModel`.
9. **Datos de prueba en Firestore** bajo `agente-pruebas-01`: contactos (Prueba, Lucía, Restaurante Prueba), lugar "casa", varias notas "esto es una prueba" y un contacto en el mapa viejo `contacts`. No tocan los datos de Marcos.
10. **`sync_permissions` modificó los permisos de los 8 usuarios existentes** (agregó las herramientas nuevas), como pedía la tarea.
11. **Archivos sin commitear a propósito:** `.claude/` y `docs/AGENT TASK P3.md` (el documento se llama con espacios, no con guiones bajos como dice el pedido).
12. El historial de commits de `main` y el branch de Codex **no se tocaron**.

## 7. Pruebas manuales en el teléfono (paso a paso)

**Preparación general:** instalar el APK debug, iniciar sesión, en Configuración → Conexión del asistente poner la URL del backend y tocar "Guardar y comprobar".

**T1 — Contactos, WhatsApp y llamadas**
1. En "Escribir una solicitud": "Guarda a María, su número es 5555 1234". Debe decir que guardó el teléfono.
2. "Mándale por WhatsApp a María que ya llegué" → tarjeta de confirmación → "Sí, confirmar" → botón "Abrir" → debe abrir WhatsApp con el mensaje escrito, **sin enviarlo** (la persona toca Enviar).
3. "Llama a María" → confirmar → "Abrir" → debe abrir el marcador con el número, **sin llamar** hasta tocar el botón verde.
4. "Mándale un mensaje por WhatsApp a Pedro" (no guardado) → debe explicar cómo guardarlo, sin pedir confirmación.

**T2 — PDF**
1. Poner un PDF con texto (por ejemplo `seguro.pdf`) en una carpeta del teléfono.
2. Pedir "busca el PDF del seguro y dime el número de póliza" **sin** activar nada → debe decir que primero active Configuración → Documentos, y no subir nada.
3. Configuración → Documentos → activar "Permitir que la IA lea mis documentos", dejar "Una carpeta", "Elegir carpeta" y escoger la carpeta del PDF.
4. Repetir la pregunta → "Buscando el documento…" y luego la respuesta en la misma tarjeta.
5. Pedir un PDF que no existe → "No encontré un PDF llamado…".
6. Probar con un PDF de más de 10 MB → mensaje de límite. Con un PDF escaneado (solo imagen) → mensaje de imagen escaneada.
7. (Android 11+) Elegir "Todos los archivos" → "Ir a conceder el permiso" → conceder → al volver debe decir "Permiso concedido" → repetir la búsqueda con un PDF fuera de la carpeta anterior.

**T3 — Linterna y cámara**
1. "Prende la linterna" → debe encender y decir "Linterna encendida."; "apaga la linterna" → "Linterna apagada."
2. "Abre la cámara" → debe abrir la cámara del sistema.
3. En un teléfono o emulador sin flash/sin cámara debe salir el mensaje claro correspondiente.

**T4 — Clima**: "¿Va a llover hoy?" y "¿Cómo está el clima en Antigua?" → texto con hoy y mañana.

**T5 — Lugares y Waze**
1. "Guarda mi casa: 5a avenida 10-20 zona 14", luego "llévame a casa" → "Abrir" → debe abrir Google Maps con esa dirección.
2. Sin lugar "casa" guardado, "quiero ir a casa en Waze" → debe abrir el favorito Casa de Waze (hay que tener Casa configurado en Waze).

**T6 — Comida**: guardar "Castor's" como contacto con su número real; pedir "quiero una pizza grande de pepperoni de Castor's" → confirmar → "Abrir" → WhatsApp con el pedido listo, sin enviar. (No se inventó ni buscó ningún número.)

**T7 — Mis notas**: decir "anota que compré pan"; ir al modo adulto mayor → "Mis notas" → debe listar la nota; "Actualizar" recarga.

**T8 — Cerrar sesión**: Configuración → "Cerrar sesión" → debe volver al login.

## 8. Tareas adicionales

### T9 — Robustez ante 503/UNAVAILABLE de Gemini

**Qué cambió y por qué**
- `orchestrator/llm_planner/planner.py`:
  - `_call_gemini` recorre la cadena de modelos existente (`GEMINI_MODELS`). Ante cualquier fallo pasa al siguiente modelo. Si **todos** fallan por un motivo temporal (429, 500, 503, 504 o timeout) espera 1,5 s y recorre la cadena **una vez más**. Un error no temporal (por ejemplo un modelo inexistente, 404) no se reintenta.
  - Presupuesto de tiempo: `PLANNER_BUDGET_SECONDS = 20`. Cada llamada tiene tope de 10 s y **solo se inicia si cabe completa** en lo que queda del presupuesto, así el peor caso es 20 s, con 10 s de margen frente al timeout de 30 s del Gateway.
  - Se creó `LLMUnavailable`. `plan_action` la convierte en `error: llm_unavailable`, como antes.
  - `answer_from_document` (la llamada de `/document`) usa la misma función con su propio presupuesto (45 s, llamadas de 20 s; el Gateway espera 90 s en ese endpoint) y devuelve `None` si falla.
- `orchestrator/main.py`:
  - Texto único `SATURATED_REPLY` = "El asistente está saturado en este momento, intenta de nuevo en unos segundos." (también para `/document`).
  - `plan_action` se ejecuta con `asyncio.to_thread`: es síncrono y, con reintentos, bloqueaba a todas las demás peticiones del Orchestrator.
  - Un manejador global de excepciones devuelve `{"type":"error","reply":"Algo salió mal de mi lado…"}` en vez de un 500. Escribe el traceback en el log. (No lo pude disparar de forma controlada; es una red de seguridad.)

**Hallazgo al probar:** la forma obvia de poner un tope por llamada (`HttpOptions.timeout`) hace que el SDK mande un *deadline* a Gemini, y la API **rechaza menos de 10 s con un 400** (`Manually set deadline 7s is too short. Minimum allowed deadline is 10s`). El timeout del cliente httpx (`client_args`) no lo respeta el SDK. Por eso el tope por llamada es de 10 s y la lógica de presupuesto está en nuestro código. Ese 400, de no haberlo probado, habría tumbado todas las consultas.

**Cómo lo probé** (script en el contenedor, con `monkeypatch` sobre `planner`; no está en el repo):
1. Modelo inválido primero en la cadena + los reales detrás → pasa al siguiente y responde (1,8 s).
2. Toda la cadena inválida (404, no temporal) → `llm_unavailable` en 0,2 s, sin reintento.
3. 503 simulado en todos los modelos → 6 intentos (cadena × 2) con una espera de 1,5 s; falla en 1,5 s.
4. 503 en la primera pasada y luego bien → el reintento lo rescata y responde (3,8 s).
5. Modelos lentos (3 s cada uno, presupuesto 8 s) → se hacen 2 llamadas y la tercera no se inicia; corta a los 6 s.
6. `answer_from_document` con 503 → devuelve `None` (el endpoint responde `error` "saturado").
7. **Extremo a extremo:** levanté el Orchestrator con `GEMINI_MODELS=modelo-invalido-1,modelo-invalido-2` mediante un archivo override temporal (fuera del repo, `docker compose -f docker-compose.yml -f override.yml`). Por `/app/message` ("hola", "qué tengo en mi calendario") respondió `{"type":"error","reply":"El asistente está saturado…"}` en ~1 s; por `/app/document` igual. Después restauré el Orchestrator normal.
8. Regresión de la sección 5 completa + pregunta de PDF: sin cambios.

**Límite:** la prueba 7 usa 404; un 503 real de Gemini solo se simuló (pruebas 3 y 4), porque no se puede provocar a voluntad.

### T10 — Voz nativa en la app (adelanto de P5)

**Estado:** compila con `.\gradlew.bat assembleDebug` y el APK declara `RECORD_AUDIO`. **No se pudo probar en un teléfono** (el reconocimiento de voz no existe en este entorno); todo el flujo está pendiente de la lista de pruebas manuales de abajo.

**Qué cambió y por qué**
- `voice/SpeechEngine.kt` (nuevo): interfaz `SpeechEngine` (`isAvailable`, `startListening(listener)`, `stopListening()`, `destroy()`), `SpeechListener` (`onReady`, `onPartial`, `onFinal`, `onError`), `SpeechError` y la interfaz `TextSpeaker` (voz de salida). Las pantallas y el ViewModel solo conocen estas interfaces.
- `voice/AndroidSpeechEngine.kt` (nuevo): implementación con `android.speech.SpeechRecognizer`. Resultados parciales en vivo (`EXTRA_PARTIAL_RESULTS`), idioma `es-419` (alternativa más local: `es-GT`, una constante), un reconocedor nuevo por escucha para evitar estados raros tras un error, y `isAvailable` con `SpeechRecognizer.isRecognitionAvailable()`. Los códigos de error de Android se traducen a `SpeechError`.
- `voice/AndroidTextSpeaker.kt` (nuevo): `TextToSpeech` en español (prueba `es-GT`, `es-419`, `es-MX`, `es-US`, `es-ES`, `es`; usa el primero con voz instalada). La inicialización es asíncrona: el texto queda pendiente hasta que el motor esté listo. Si no hay voz en español avisa con un mensaje; no falla en silencio.
- `ui/screens/assistant/AssistantViewModel.kt`: **el mismo ViewModel** sirve a escribir y a hablar. Se le agregaron `startListening/stopListening/speak/stopSpeaking`, el texto en vivo (`heard`) y `voiceMessage`. Cuando termina de hablar, `onFinal` llama al **mismo `submit`** que el botón "Enviar": mismo repositorio, misma confirmación ("sí"/"no"), mismo `action_url` y mismo `device_action`. No hay lógica duplicada. En el flujo de voz la respuesta se lee sola (en una confirmación, se lee el resumen y "¿Confirmas esta acción?"; el aviso intermedio "Buscando el documento…" no se lee). `onCleared()` destruye el reconocedor y el motor de voz: **se liberan al salir de la pantalla**.
- `ui/screens/assistant/AssistantScreen.kt`: `ReplyCard` ahora es pública y compartida; se le agregó el botón **"Escuchar"** (flujo escrito y de voz). Muestra `voiceMessage` si la voz de salida no está disponible.
- `ui/screens/senior/SeniorScreens.kt`: `ListeningScreen` ya no es una simulación: usa el `AssistantViewModel`, conserva el diseño (círculo, onda, tarjeta "LO QUE ESCUCHÉ" / "ENTENDÍ") y muestra el texto en vivo. Fases: pide permiso (con explicación) → escuchando ("Ya terminé" cierra la escucha) → procesando → respuesta en la `ReplyCard` compartida + "Hablar de nuevo". También maneja: permiso denegado (botones "Permitir el micrófono", "Abrir ajustes" y "Escribir una solicitud"), sin reconocimiento de voz, no se entendió nada, y sin internet. Al salir de la app (`ON_STOP`) cierra el micrófono y calla la voz; al volver revisa si se concedió el permiso en ajustes.
- `navigation/LinkNavigation.kt`: el botón **HABLAR** y el micrófono del inicio ya llevan a la voz real. Cada pantalla de asistente crea su ViewModel con su propio motor de voz (`newAssistantViewModel`). Se quitó la ruta `senior/confirmation`, que era la simulación del mockup; el composable `ConfirmationScreen` quedó sin uso en `SeniorScreens.kt` (no lo borré, es del diseño original).
- `AndroidManifest.xml`: permiso `RECORD_AUDIO` y `<queries>` para `android.speech.RecognitionService` y `TTS_SERVICE`. Sin los `<queries>`, en Android 11+ el sistema oculta los servicios de voz y `isRecognitionAvailable()` devolvería `false` aunque el teléfono tenga voz.

**Decisiones**
1. **No se usa la API de Gemini para la voz**: la llave no puede ir en el APK. `SpeechEngine` es el punto de cambio: para pasar más adelante a Gemini (tokens efímeros emitidos por el backend, o Firebase AI Logic) basta con **escribir otra implementación de `SpeechEngine`** y cambiarla en `newAssistantViewModel`; las pantallas y el ViewModel no se tocan. Lo mismo vale para `TextSpeaker`.
2. Un solo ViewModel para escribir y hablar (en vez de uno de voz que reenvíe) para no duplicar el envío ni la confirmación.
3. La pantalla de voz y la escrita son rutas distintas, cada una con su ViewModel y su motor; así cada motor se libera al salir de su pantalla.
4. En el flujo de voz no se interpreta "sí"/"no" hablado como botón: se puede decir "sí" y se envía como mensaje (el backend ya lo trata como confirmación), o tocar los botones.

**Limitaciones conocidas**
- El reconocimiento con `SpeechRecognizer` suele usar el servicio de Google y **puede necesitar internet**; sin conexión puede fallar según el teléfono (se avisa con un mensaje).
- Algunos teléfonos (sin servicios de Google) no traen reconocimiento de voz: se avisa y se ofrece escribir.
- Android reproduce un sonido al abrir/cerrar el micrófono; no se puede quitar desde la app.

**Pruebas manuales en el teléfono (T10)**
1. Instalar el APK. Entrar al modo adulto mayor (Configuración → "Abrir modo adulto mayor", o "Cuidador" ↔ modo mayor).
2. **Permiso:** con la app recién instalada, tocar HABLAR (o el micrófono grande) → debe verse "Necesito tu micrófono" con la explicación, **sin** el diálogo del sistema todavía. Tocar "Permitir el micrófono" → aparece el diálogo del sistema → "Mientras la app está en uso".
3. **Escucha en vivo:** debe cambiar a "Te estoy escuchando...". Decir "¿Qué tengo en mi calendario?" → el texto debe aparecer **mientras hablas** en "LO QUE ESCUCHÉ". Al terminar, pasa solo a "Un momento..." y luego a "Entendido" con la tarjeta de respuesta.
4. **Voz de salida:** la respuesta debe leerse en voz alta, en español, automáticamente. Probar el botón "Escuchar" de la tarjeta (debe repetirla).
5. **Confirmación por voz:** decir "Pídeme un Uber a Cayalá" → tarjeta "ANTES DE CONTINUAR" y se lee "¿Confirmas esta acción?…". Tocar "Sí, confirmar" (o tocar "Hablar de nuevo" y decir "sí") → botón "Abrir" con el link de Uber.
6. **`device_action` por voz:** decir "Prende la linterna" → se enciende; con Documentos activado, "Busca el PDF del seguro y dime el número de póliza".
7. **Botón "Ya terminé":** hablar y tocar "Ya terminé" sin esperar → envía lo dicho.
8. **Sin hablar:** tocar HABLAR y callar unos segundos → debe decir "No te escuché bien…" y ofrecer "Hablar de nuevo" y "Escribir una solicitud".
9. **Permiso denegado:** desinstalar/limpiar datos, tocar HABLAR y denegar → mensaje de que sin permiso no puede escuchar; probar "Abrir ajustes" (conceder allí) y volver: la pantalla debe detectar el permiso y dejar usar HABLAR. Probar también "Escribir una solicitud".
10. **Sin internet:** activar modo avión y hablar → mensaje de conexión (o funciona si el teléfono tiene reconocimiento sin conexión).
11. **Flujo escrito:** "Escribir una solicitud" → enviar algo → la tarjeta debe tener el botón "Escuchar" y leerlo; **no** debe leer solo.
12. **Liberación:** mientras la respuesta se está leyendo, salir con "Volver"/atrás: debe callarse. Mandar la app a segundo plano mientras escucha: el micrófono debe cerrarse (el icono de micrófono del sistema desaparece).
13. Teléfono sin servicio de voz (o emulador sin Google): HABLAR debe decir que no hay reconocimiento de voz y ofrecer escribir.

### Fix — el planner devolvía una lista (`AttributeError: 'list' object has no attribute 'get'`)

**Síntoma (visto en pruebas desde el teléfono):** en `/process`, `decision.get("error")` fallaba con `AttributeError` porque Gemini devolvió una **lista JSON** en vez de un objeto. Pasa cuando el mensaje pide dos cosas a la vez. El Orchestrator respondía 500 y la app mostraba "No pude comunicarme con el asistente".

**Reproducción:** "guarda a Juan, su número es 5555 1234, y mándale por WhatsApp que hola". En los logs del planner (`/app/logs`) el `raw_response` real fue `[{"tool":"contact_add",…},{"tool":"whatsapp_send",…}]`.

**Qué cambió y por qué**
- `orchestrator/llm_planner/planner.py`: nueva `_normalize_decision`. Si la salida es una lista, toma el **primer elemento que sea un dict válido** (con `tool` u `out_of_scope`) y anota en `extra_actions` cuántas acciones válidas más venían. Si no hay ninguno, o la salida no es un dict/lista (texto, número, `null`), devuelve `{"error": "llm_invalid"}`. Además fuerza `params` a un dict (un `params: null` también habría roto `params.get`).
- `orchestrator/main.py`:
  - `/process`: si `decision` no es un dict o trae `llm_invalid`, responde `info` "No te entendí bien. ¿Me lo puedes decir de otra forma, una cosa a la vez?".
  - Si venía más de una acción, ejecuta solo la primera y agrega al `reply`: "Hice lo primero que pediste; para lo demás, pídemelo de nuevo."
  - La lógica de decidir/ejecutar pasó a `_handle_decision` (sin cambios de comportamiento) para poder agregar ese aviso en un solo lugar.
- **`/document`:** no usa la salida JSON del planner (la respuesta de Gemini ahí es texto libre), así que no tiene este bug; ya devuelve `error` claro si Gemini falla (T9).

**Decisiones**
1. **El aviso solo se agrega a respuestas `result` y `confirmation`.** En una confirmación, "Hice lo primero" sería falso (aún no se hizo nada), así que ahí dice: "Primero confirma esto; para lo demás, pídemelo de nuevo." En `info`/`error`/`denied` no se agrega nada (lo primero no se hizo). En `device_action` tampoco, porque la app reemplaza ese texto por el resultado local.
2. Un `bad_json` (texto que no es JSON) se sigue tratando como antes ("No encontré una acción…").

**Cómo lo probé**
- Unitario, dentro del contenedor: lista de 2 → primera acción con `extra_actions: 1`; lista de 1; basura + acción válida; lista vacía, lista de basura, dict sin `tool`, string y `null` → `llm_invalid`; `params: null` → `{}`; `out_of_scope` se conserva.
- `/process` real con la salida del LLM simulada (sin llamar a Gemini): lista `[contact_add, whatsapp_send]` → `result` "Guardé a Juan… Hice lo primero que pediste; para lo demás, pídemelo de nuevo."; lista de basura, lista vacía, dict sin `tool` y `null` → `info` "No te entendí bien…".
- Con Gemini real por el Gateway: "guarda a Juan, su número es 5555 1234, y mándale por WhatsApp que hola" → "Guardé a Juan con teléfono 50255551234. Hice lo primero que pediste…". "llama a Juan y mándale un WhatsApp a Juan que ya voy" → `confirmation` "Llamar a Juan." con el aviso de confirmación. (Una de las llamadas cayó en "saturado" por un 503 real de Gemini: ahora llega como `error` claro, no como 500.)
- **Regresión** (ahora con el caso de Juan como primer elemento): calendario, Cayalá (Maps), música (YouTube), anota/qué anoté, Uber (confirmación y "sí" con `action_url` de Uber) y sudoku (Play Store) → todo `result`/`confirmation` correcto. Dos mensajes cayeron en "saturado" (503 real) y pasaron al repetirlos.

### T11 — Importar contactos del teléfono

**Estado:** backend probado; la app compila con `.\gradlew.bat assembleDebug` pero **no se pudo probar en un teléfono** (pruebas manuales abajo).

**Qué cambió y por qué**

Backend
- `agents/agent_contacts/main.py`, `capabilities.py`:
  - Capacidad nueva `contact_import(contacts)` (declarada en `capabilities.py`): normaliza nombre y teléfono con **las mismas funciones** que `contact_add`, descarta los que no tienen nombre o tienen número inválido (los cuenta como `skipped`) y escribe todo con **un batch de Firestore** sobre `contact_book/{uid}/items/{nombre_normalizado}`. Usa `set(..., merge=True)`: **volver a importar actualiza, no duplica**, y si el contacto ya existía se actualiza el teléfono **sin borrar el usuario de Telegram**. Si el mismo nombre viene dos veces en el lote, gana el último.
  - `contact_resolve` ahora busca **primero coincidencia exacta del nombre completo** (en `contact_book` y en el mapa viejo) y, si no hay, contactos cuyo nombre **contenga** lo pedido. Con una sola coincidencia la usa; con varias **no elige**: devuelve `{"found": false, "ambiguous": [nombres]}`.
  - `contact_list` muestra como máximo 30 nombres y "y N más" (con la agenda completa la lista sería enorme).
- `orchestrator/main.py`: `POST /contacts/import`. Valida el permiso `contact_add` con el Policy Engine y llama a `agent_contacts` (`contact_import`); nunca del Gateway al agente. Máximo 200 por llamada. `_resolve_contact_params`, cuando hay ambigüedad, responde `info` con hasta 5 nombres completos y "y otros" si hay más: "Tengo varios contactos llamados María: María López, María Pérez. ¿A cuál le escribo? Dime el nombre completo." **No pide confirmación ni elige solo.** Aplica a `whatsapp_send`, `phone_call`, `telegram_send` (y `food_order`, que usa el mismo mecanismo; para llamadas dice "¿A cuál llamo?").
- `orchestrator/policy_engine/policy.py`: `contact_import` riesgo 0 (se declara por la regla de que toda capacidad va en `RISK_LEVELS`; el permiso que se valida en el endpoint es `contact_add`, como se pidió). `sync_permissions` ejecutado (9 usuarios).
- `gateway/main.py`, `gateway/interfaces/app_adapter.py`: `POST /app/contacts/import` con la misma validación de secreto (`_check_app_secret`), lista de `{name, phone}`, máximo 200 por llamada (si no, `error`), y reenvío al Orchestrator. Sin lógica de negocio.

App
- `data/PhoneContactsReader.kt` (nuevo): lee la agenda con `ContactsContract` (nombre y número); si un contacto tiene varios números toma el **móvil** o, si no hay, el primero.
- `data/TextUtils.kt` (nuevo): `normalizedForSearch()` (minúsculas y sin tildes). `DocumentFinder` ahora la usa en vez de su copia privada.
- `data/AppModels.kt`, `GuardianRepository.kt`: `importContacts(lote)` (toda la red pasa por `GuardianRepository`); `AssistantReply` suma `imported` y `skipped`.
- `ui/screens/setup/ContactsImportViewModel.kt` (nuevo): máquina de estados del flujo: permiso → (selector) → consentimiento → lectura → envío en **lotes de 200** con progreso → resultado. Si un lote falla, se detiene y dice cuántos alcanzó a importar (reintentar es seguro: no duplica).
- `ui/screens/setup/ContactsImportSection.kt` (nuevo): bloque "Importar desde el teléfono" con el botón principal **"Importar todos mis contactos"**, el secundario **"Elegir cuáles importar"** (pantalla completa con buscador por nombre o número, casillas, "Marcar los que se ven" y "Quitar marcas"), barra de progreso y resultado ("Importé 342 contactos; 5 no tenían un número válido."). Diálogo de **explicación antes del permiso del sistema** y diálogo de **consentimiento** con el texto pedido (Aceptar/Cancelar).
- `ui/screens/setup/SetupScreens.kt`, `navigation/LinkNavigation.kt`, `GuardianApplication.kt`: el bloque se agregó a `ContactsScreen` (configuración inicial) y a `ContactsSettingsScreen` (Configuración → Contactos), debajo de las tarjetas del mockup, que no se tocaron.
- `AndroidManifest.xml`: `READ_CONTACTS`.

**Decisiones**
1. **El consentimiento se pide justo antes de subir**, en ambos caminos. En "Elegir cuáles" la persona primero ve su propia lista (todo local, no se sube nada) y el consentimiento aparece al tocar "Importar (N)". Sin aceptar, no sale nada del teléfono.
2. **Dos contactos con exactamente el mismo nombre completo se funden en uno** (el id es el nombre normalizado, como ya era el modelo): gana el último. Es la consecuencia del modelo `contact_book` por nombre; si en la práctica molesta, habría que cambiar el id.
3. `contact_resolve` lee **toda** la agenda del usuario solo cuando no hay coincidencia exacta. Con miles de contactos eso son muchas lecturas de Firestore por consulta: es aceptable hoy, pero conviene indexar en una fase posterior.
4. Si la persona dice un nombre parcial con **una sola** coincidencia ("llama a Pérez" → María Pérez), se usa sin preguntar; el resumen de la confirmación muestra el nombre completo para que lo verifique.
5. El texto de resultado ("Importé N contactos; M no tenían un número válido.") lo arma la app sumando los lotes.

**Pruebas del backend** (`/app/contacts/import` y `/app/message`, `install_id` de pruebas)
- Importar 6 filas: María López, María Pérez, un número inválido ("abc"), un nombre vacío, y Ana Ruiz dos veces → "Importé 3 contactos; 2 no tenían un número válido." (gana el último Ana: `…9999`). ✔
- Más de 200 contactos → `error` "Envía los contactos en grupos de máximo 200." ✔ Sin secreto → 401. ✔
- "mándale por WhatsApp a María que hola" → `info` "Tengo varios contactos llamados María: María López, María Pérez. ¿A cuál le escribo? Dime el nombre completo." (**sin confirmación**). ✔
- "…a María López que hola" → confirmación normal; "sí" → `https://wa.me/50255551111?text=hola`. ✔
- "llama a Ana" (una sola coincidencia parcial) → confirmación "Llamar a Ana Ruiz"; `tel:+50255559999`. ✔
- **Reimportar actualiza sin duplicar y conserva Telegram:** a María Pérez le guardé `@mperez`, la reimporté con otro teléfono → "llama a Pérez" usa el teléfono nuevo y "mándale un mensaje por Telegram a María Pérez" sigue dando `https://t.me/mperez?...`; la lista de contactos no creció. ✔
- Más de 5 coincidencias ("Rosa" con 6 "Rosa María X") → lista 5 nombres y "y otros". ✔
- Regresión completa (incluye el caso de Juan y WhatsApp/llamadas): todo bien; dos mensajes cayeron en "saturado" (503 real de Gemini) y pasaron al repetirlos.

**Pruebas manuales en el teléfono (T11)**
1. Instalar el APK; en el teléfono tener contactos de prueba, incluyendo dos o más con el mismo primer nombre (por ejemplo "María López" y "María Pérez"), uno con varios números (uno de tipo móvil) y uno sin número.
2. Ir a Configuración → Contactos (o a la configuración inicial, paso de contactos). Debe verse el bloque "Importar desde el teléfono" debajo de las tarjetas.
3. **Permiso:** tocar "Importar todos mis contactos" → primero un diálogo propio "Permiso para leer tus contactos" (explicación) → "Continuar" → diálogo del sistema. Probar **denegar**: debe salir un mensaje claro y la pantalla debe seguir funcionando (se puede continuar sin importar). Tocar de nuevo y **permitir**.
4. **Consentimiento:** debe aparecer "Se guardarán los nombres y números de tus contactos para que Guardian pueda llamarlos o escribirles. Puedes volver a importarlos cuando quieras." Tocar **Cancelar** → no debe subirse nada (el backend no recibe llamadas). Repetir y tocar **Aceptar**.
5. **Progreso y resultado:** debe mostrar "Importando… N de M" con la barra y al final "Importé N contactos; X no tenían un número válido." Con más de 200 contactos debe avanzar en tramos de 200.
6. **Elegir cuáles:** tocar "Elegir cuáles importar" → lista con buscador (escribir "maria" debe encontrar "María", sin importar tildes) y casillas; "Marcar los que se ven" y "Quitar marcas"; el botón "Importar (N)" solo se activa con selección → consentimiento → resultado con N contactos.
7. **Reimportar:** repetir "Importar todos" → el resultado debe ser parecido y en el asistente no deben aparecer contactos duplicados ("¿qué contactos tengo?").
8. **Número elegido:** el contacto con varios números debe quedar con el móvil (probar "llama a <ese contacto>" y comprobar que el marcador abre con el móvil).
9. **Ambigüedad por voz o texto:** "Mándale por WhatsApp a María que hola" → debe responder listando "María López, María Pérez…" y **no** pedir confirmación; repetir con el nombre completo → confirmación y botón "Abrir".
10. Fallo de red a mitad de importación (apagar datos durante una importación grande): debe mostrar el error y cuántos alcanzó a importar; reintentar no duplica.

### T12 — Búsqueda de PDF tolerante

**Problema (visto en pruebas reales):** los PDF se guardan con números, guiones y guiones bajos ("Poliza_GT-2026_0012.pdf") y la búsqueda por subcadena exacta no los encontraba.

**Estado:** backend probado con `curl`; el buscador local tiene 11 pruebas unitarias que pasan; la app compila (`assembleDebug`) y se instaló en el teléfono de Marcos con `adb install -r`. **El flujo en la app no se probó**: no manejé la interfaz del teléfono (solo instalé el APK y copié PDF de prueba). Está pendiente de la lista manual de abajo.

**Cómo busca ahora** (`DeviceActions.documentQuery`)
1. Lista los PDF del alcance autorizado, del más reciente al más antiguo.
2. **"El último PDF" / "el PDF que descargué" / "el PDF"** a secas: usa el más reciente. Con un tema ("el último contrato"), el más reciente de ese tema.
3. **Búsqueda local tolerante** (`data/DocumentMatcher.kt`, lógica pura):
   - nombre y consulta pasan a palabras sueltas (minúsculas, sin tildes; `_ - .`, paréntesis y dígitos son separadores);
   - se ignoran palabras de relleno ("el", "del", "pdf", "busca"…);
   - cada palabra pedida puntúa 3 si es igual a una del nombre, 2 si es parcial ("poliz" ↔ "poliza", en cualquier dirección) y 1 si está contenida;
   - es **clara** si el puntaje es ≥ 2 y cubre al menos la mitad de las palabras pedidas; ante un empate gana el más reciente.
4. **Sin coincidencia clara:** `POST /app/document/match` con **solo los nombres** de los 50 PDF más recientes. Gemini devuelve el número de la lista o ninguno, y se valida contra la lista (no puede inventar un nombre). Si el servicio falla, no es un error: se sigue al paso 5.
5. **Sin match:** la tarjeta dice "No encontré un PDF llamado … ¿Es alguno de estos?" con los **5 más recientes como botones**; al tocar uno se sigue el flujo normal con la misma pregunta.

**Archivos**
- `orchestrator/llm_planner/planner.py`: `match_document_name`, con la misma `_call_gemini` robusta de T9 (cadena de modelos, reintento y presupuesto de 20 s). Recibe nombres numerados y responde `{"index": n | null}`. El texto del prompt trata los nombres como datos.
- `orchestrator/main.py`: `POST /document/match`. Valida el permiso de `document_query`, recorta a 50 nombres de 200 caracteres y responde `{"type","match"}`; con el LLM caído, `error` "saturado".
- `gateway/main.py`, `gateway/interfaces/app_adapter.py`: `POST /app/document/match` (misma validación de clave, máximo 50 nombres, sin lógica de negocio).
- `data/DocumentMatcher.kt` (nuevo) y `test/.../DocumentMatcherTest.kt` (11 pruebas).
- `data/DocumentFinder.kt`: `find` se reemplazó por `list` (todos los PDF del alcance, ordenados). Recorre subcarpetas con tope de **8 niveles y 20 000 entradas**.
- `device/DeviceActions.kt`, `data/GuardianRepository.kt`, `data/AppModels.kt`, `AssistantViewModel.kt`, `AssistantScreen.kt` (`ReplyCard`), `SeniorScreens.kt`: flujo de arriba y botones de sugerencia (también en la pantalla de voz).

**Qué carpetas alcanza cada modo**
- **Una carpeta:** la carpeta elegida y todas sus subcarpetas (hasta 8 niveles). **Nada fuera de ella.** Los documentos de WhatsApp quedan fuera salvo que la persona elija esa carpeta; en Android 11+ el selector del sistema puede no permitir elegir `Android/media` (no lo verifiqué).
- **Todos los archivos** (Android 11+, permiso especial): todo el almacenamiento compartido (Download, Documents, DCIM…) hasta 8 niveles. De `Android/` solo `Android/media`, donde WhatsApp guarda hoy sus documentos (`Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents`). `Android/data` y `Android/obb` se saltan. **Antes se saltaba todo `Android/`.** Esa ruta de WhatsApp no la probé (no listé nada del teléfono fuera de mi carpeta de pruebas).
- Aviso: si el teléfono tiene más de 20 000 entradas en el alcance, el recorrido se corta y el PDF buscado podría quedar fuera.

**Privacidad:** al asistente (Gemini) solo viaja la **lista de nombres** y lo que la persona dijo para buscar, nunca el contenido, y solo con el consentimiento de documentos activo (la app revisa el consentimiento antes de listar nada). Un nombre de archivo puede ser sensible (por ejemplo "Diagnostico_Juan.pdf"); está dicho aquí para que Marcos pueda mencionarlo.

**Pruebas hechas**
- `/app/document/match` con la lista [`Doc_20261103_0012.pdf`, `Poliza_Seguro-GT_2026_0012.pdf`, `contrato-arrendamiento_v3 (1).pdf`, `IMG_4421.pdf`, `recibo_luz_nov.pdf`]:
  - "el PDF del seguro" → `Poliza_Seguro-GT_2026_0012.pdf`
  - "el contrato" → `contrato-arrendamiento_v3 (1).pdf`
  - "el último PDF" → el primero de la lista (la app ni llega a llamarlo: lo resuelve localmente)
  - "las instrucciones del horno de microondas" y "receta de cocina" → `match: null`
  - sin clave → 401
- `testDebugUnitTest`: 11 de 11 (palabra completa, tildes y mayúsculas, parcial, relleno, "último", empates, sin coincidencia, no es suficiente 1 de 3 palabras).
- Los 3 PDF de prueba se leen bien con `/app/document` (póliza GT-2026-0012, renta Q3,500, recibo Q412.75).
- APK instalado con `adb install -r` (conserva los datos de la app). PDF de prueba copiados **solo** a `/sdcard/Download/GuardianPruebas/`.
- **Regresión completa** (calendario, Cayalá, música, notas, Uber, sudoku, WhatsApp, llamada, linterna, clima, PDF → `device_action`): todo bien.

**PDF de prueba en el teléfono** (no se borran; son ficticios, de la demo):
`Poliza_Seguro-GT_2026_0012.pdf`, `contrato-arrendamiento_v3 (1).pdf`, `Doc_20261103_0012.pdf` en `/sdcard/Download/GuardianPruebas/`. Contenido: póliza **GT-2026-0012**, renta mensual **Q3,500.00** y recibo de luz total **Q412.75**.

**Pruebas manuales en el teléfono (T12)**
1. Configuración → Documentos: activar "Permitir que la IA lea mis documentos", "Una carpeta", elegir `Download/GuardianPruebas`.
2. "Busca el PDF del seguro y dime el número de póliza" → debe responder **GT-2026-0012** (coincidencia local, sin pasar por el asistente).
3. "Resume el contrato" → renta de Q3,500 y 12 meses. "Busca la poliz…" (parcial) también debe encontrar la póliza.
4. "Léeme el último PDF" y "el PDF que descargué" → el más reciente (el de los tres que se copió último).
5. "¿Cuánto es el recibo de luz?" → la palabra "luz" no está en el nombre (`Doc_20261103_0012.pdf`): debe pasar por el asistente o mostrar sugerencias. Si sale "¿Es alguno de estos?", tocar `Doc_20261103_0012.pdf` debe responder **Q412.75** con la misma pregunta.
6. Pedir algo inexistente ("la receta de cocina") → mensaje y hasta 5 botones con los PDF recientes.
7. Con el consentimiento apagado debe seguir diciendo que lo active, **sin enviar nada** (ni nombres).
8. Modo "Todos los archivos" (Android 11+): repetir 2 y 4; comprobar si encuentra PDF de otras carpetas, incluidos los de WhatsApp.
9. Con el celular sin internet: "Léeme el último PDF" falla al subir (mensaje de conexión); la búsqueda local sigue funcionando.
