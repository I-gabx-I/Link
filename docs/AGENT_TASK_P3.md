# Tarea para el agente — P3 Servicios (GUARDIAN)

Eres un agente de código trabajando en el repositorio `Link` (app **GUARDIAN**: asistente para adultos mayores con un cuidador). El dueño del proyecto (Marcos) no está presente mientras trabajas. Al volver va a revisar tu trabajo y tiene que poder **explicarlo y defenderlo ante una terna evaluadora**. Por eso el código debe ser simple, coherente con lo que ya existe y estar documentado.

Lee este documento completo antes de tocar nada.

---

## 0. Contexto mínimo del proyecto

- **Monorepo:** `gateway/`, `orchestrator/` y `agents/` son el backend en Python/FastAPI con Docker Compose. `android/` es la app en Kotlin/Jetpack Compose. `docs/` tiene los MD; en especial `docs/MD5_Plan_de_Producto.md` es el plan vigente.
- **Flujo de toda solicitud:**
  `App → Gateway (/app/message, valida X-App-Secret) → Orchestrator /process → LLM Planner (Gemini) elige UNA herramienta → Policy Engine (permiso + nivel de riesgo) → Agente (/execute) → respuesta {type, reply, summary?, action_url?} → App`
- **Tipos de respuesta** (`type`): `confirmation | result | denied | info | error`. La app los mapea en `android/.../data/AppModels.kt` y los muestra en `ui/screens/assistant/AssistantScreen.kt`. Si llega `action_url`, la app muestra un botón **"Abrir"** que abre el link con `LocalUriHandler`.
- **Riesgo** (`orchestrator/policy_engine/policy.py → RISK_LEVELS`): 0-2 se ejecuta directo; 3-4 pide confirmación (se guarda en Firestore como acción pendiente y se resuelve con "sí"/"no"); 5 se bloquea.
- **Agregar un agente nuevo** siempre implica, como en los ya existentes (`agent_navigation`, `agent_media`, `agent_notes`, `agent_ride`, `agent_store`):
  1. la carpeta `agents/agent_X/` con `Dockerfile`, `requirements.txt`, `capabilities.py` y `main.py`;
  2. el servicio en `docker-compose.yml`;
  3. las entradas en `AGENT_URLS` (`orchestrator/main.py`);
  4. las entradas en `RISK_LEVELS` (`policy.py`);
  5. la herramienta en `orchestrator/llm_planner/tools_registry.py`;
  6. si es riesgo ≥ 3, su texto en `_summarize_action` (`orchestrator/main.py`).
- **Puertos en uso:** 8000 gateway, 8001 orchestrator, 8003 echo, 8004 calendar, 8005 file, 8006 telegram, 8007 navigation, 8008 media, 8009 notes, 8010 ride, 8011 store. **Los nuevos van del 8012 en adelante.** El puerto del `Dockerfile` debe coincidir con el de `AGENT_URLS`: ya hubo un error por esto.

## 1. Reglas no negociables

1. **Branch:** trabaja solo en `p3-servicios`. Nunca en `main` ni en otro branch. Verifica con `git branch --show-current` antes de empezar.
2. **Secretos:**
   - Nunca commitees `.env`, nada de `database/`, `android/local.properties` ni `android/app/google-services.json`.
   - Nunca imprimas el contenido del `.env` ni de las credenciales en la salida.
   - Si necesitas el `APP_SHARED_SECRET` para probar, léelo en una variable sin mostrarlo.
3. **Commits:** haz **un commit local por tarea** (T1, T2, T3, T4) en `p3-servicios`, para que Marcos pueda revertir una sin perder las otras. **NO hagas `git push`.** Marcos revisa y sube.
4. **No cambies versiones de librerías ni de herramientas.** Hoy el proyecto usa Kotlin 2.4.10, Ktor 3.6.0, Firebase BoM 35.1.0, AGP 9.3.2, `compileSdk` 37, `minSdk` 24 y FastAPI 0.115.0.
   - Si necesitas una librería nueva, verifica su versión estable actual en una fuente oficial y que sea compatible con Kotlin 2.4.10.
   - Anótala en el reporte, con la fuente.
   - No "arregles" errores bajando o subiendo versiones sin documentarlo.
5. **No uses, no mergees y no copies código** del branch `codex/demo-telegram`.
6. **Arquitectura que se respeta siempre:**
   - El LLM solo planifica: no ejecuta nada ni ve secretos.
   - Toda capacidad nueva va declarada en el `capabilities.py` de su agente y en `RISK_LEVELS`.
   - **Menor privilegio en red:** un agente que no necesita internet ni Firestore va solo en `internal_net`; solo los que hablan con servicios externos llevan también `public_net`.
   - **Deep links:** el sistema nunca envía mensajes ni hace llamadas solo. Arma el link y la persona hace la acción final (tocar "Enviar" o "Llamar").
   - El Gateway no tiene lógica de negocio: valida, traduce identidad y reenvía.
7. **Textos para el usuario** en español claro, tuteando, para un adulto mayor. Mensajes de error que digan qué pasó y qué hacer.
8. **Si una tarea te bloquea más de ~40 minutos**, déjala en un estado que compile y funcione (o revierte esa tarea), documenta exactamente el problema y pasa a la siguiente. Hoy hay revisión: es preferible tener 3 tareas sólidas a 4 a medias.
9. **No escribas código "mágico":** nada de abstracciones innecesarias ni archivos enormes. Sigue el estilo de los agentes existentes. Comentarios cortos, en español, solo donde el "por qué" no sea obvio.

## 2. Tareas, en orden de prioridad

### T1 — Contactos con teléfono, WhatsApp y llamadas (prioridad máxima)

**Objetivo:** "Guarda a María, su número es 5555 1234", "Mándale por WhatsApp a María que ya llegué" y "Llama a María".

**Diseño acordado (modular: si un canal falla, los demás siguen):**

| Agente | Puerto | Red | Capacidades | Riesgo |
|---|---|---|---|---|
| `agent_contacts` (nuevo) | 8012 | `internal_net` + `public_net` (Firestore) | `contact_add(name, phone?, telegram_username?)`, `contact_list()`, `contact_resolve(name)` (interna, la usa el Orchestrator) | 0 |
| `agent_whatsapp` (nuevo) | 8013 | solo `internal_net` | `whatsapp_send(contact, message)` → `https://wa.me/<digitos>?text=<msg>` | 3 |
| `agent_phone` (nuevo) | 8014 | solo `internal_net` | `phone_call(contact)` → `tel:+<digitos>` | 3 |
| `agent_telegram` (simplificar) | 8006 | pasa a solo `internal_net` | `telegram_send(contact, message)` usando el usuario ya resuelto | 3 |

**Detalles:**

- **Modelo de datos.** Guarda los contactos en Firestore en `contact_book/{internal_user_id}/items/{nombre_normalizado}` con los campos `name`, `phone` (solo dígitos, con código de país) y `telegram_username`.
- **Compatibilidad con los contactos viejos.** Los contactos anteriores están en `contacts/{internal_user_id}`, como un mapa `nombre → usuario_telegram`. `contact_resolve` debe buscar primero en `contact_book` y, si no encuentra, en el mapa viejo, para que los contactos de Telegram ya guardados sigan funcionando.
- **`contact_add` con un nombre que ya existe** actualiza los campos que vengan, por ejemplo para agregar el teléfono a un contacto que ya tenía Telegram.
- **Normalización del teléfono:**
  - quita todo lo que no sea dígito;
  - si quedan **8 dígitos** (número de Guatemala), antepone `502`;
  - si no, déjalo como viene;
  - si el resultado tiene menos de 8 dígitos, devuelve error.
- **Resolución en el Orchestrator.**
  - Para `whatsapp_send`, `phone_call` y `telegram_send`, **antes** de evaluar la política y pedir confirmación, el Orchestrator llama a `agent_contacts` con `contact_resolve`.
  - Si el contacto no existe, o no tiene el dato que el canal necesita (teléfono para WhatsApp y llamadas, usuario para Telegram), responde `type: info` explicando cómo guardarlo, **sin pedir confirmación**. Esto arregla un bug conocido: antes pedía confirmar y recién después decía que el contacto no existía.
  - Si se resuelve, agrega a `params` el dato resuelto (`phone` o `telegram_username`) y sigue el flujo normal (política → confirmación → agente).
  - Si `agent_contacts` está caído, responde `type: error` "El servicio de contactos no está disponible…". Igual que `_execute_tool`, no debe tumbar el Orchestrator.
- **`contact_add` se mueve de `agent_telegram` a `agent_contacts`** (en `AGENT_URLS` y en el `tools_registry`, con una descripción que mencione teléfono y usuario de Telegram). `agent_telegram` ya no usa Firestore: quita `firebase-admin`, `env_file` y el volumen `database` de su servicio en compose.
- **`_summarize_action`** necesita textos para `whatsapp_send` ("Enviarle por WhatsApp a María: 'ya llegué'.") y `phone_call` ("Llamar a María."). El de `telegram_send` ya existe.
- **La app no debería necesitar cambios:** `tel:` y `https://wa.me/...` se abren con el botón "Abrir" existente. Verifica en el código que `openUri` funcione con `tel:`. Si no, ajusta lo mínimo.

**Criterio de terminado:**
- [ ] `docker compose config --quiet` sin salida, y todos los agentes nuevos arriba en su puerto correcto.
- [ ] Probado con `curl` o `Invoke-RestMethod` contra `/app/message` (ver la sección 3): guardar un contacto con teléfono, WhatsApp con confirmación y `action_url` `wa.me`, llamada con confirmación y `action_url` `tel:`, Telegram con un contacto viejo, y un contacto inexistente que responde `info` sin pedir confirmación.
- [ ] `sync_permissions` ejecutado, para que los usuarios existentes tengan las herramientas nuevas.

---

### T2 — Leer y resumir PDF del teléfono (prioridad alta, la más grande)

**Objetivo:** "Busca el PDF del seguro y dime el número de póliza", "Resume el documento contrato". Los archivos están **en el teléfono**, así que el backend decide y la app ejecuta.

**Backend:**

1. **Tipo de respuesta nuevo, `device_action`:** `{"type": "device_action", "reply": "Buscando el documento…", "action": "<nombre>", "params": {...}}`. Lo genera el Orchestrator para las herramientas que ejecuta el teléfono, **sin llamar a ningún agente**. Haz una lista `DEVICE_TOOLS` en `orchestrator/main.py`; la van a reutilizar T3 y otras. Siguen pasando por el Policy Engine igual que todas.
2. **Herramienta `document_query(query, question)`**, riesgo 0. `query` es el nombre o palabra del archivo; `question` es lo que quiere saber (si solo pide "resúmelo", `question = "Haz un resumen breve"`).
3. **Endpoint `POST /app/document` en el Gateway**, multipart con `install_id`, `question` y `file`.
   - Misma validación de `X-App-Secret` que `/app/message`: reutiliza la lógica, no la dupliques.
   - Límite de **10 MB**: si se pasa, responde un `type: error` claro ("Ese PDF es muy grande; puedo leer documentos de hasta 10 MB.").
   - Agrega `python-multipart` a `gateway/requirements.txt` si hace falta; FastAPI lo necesita para recibir archivos.
   - Reenvía al Orchestrator.
4. **Orchestrator `POST /document`:**
   - Valida permiso con el Policy Engine (`document_query`).
   - Pide a `agent_file` la extracción del texto: capacidad nueva `document_extract`, que recibe el archivo en base64 y el nombre, y devuelve el texto. Límite de unos 30.000 caracteres, indicando si se recortó.
   - Llama a Gemini para responder la pregunta **solo con base en el texto**. Reutiliza el cliente y la cadena de modelos de `llm_planner/planner.py`; no dupliques la configuración de la API key.
   - Devuelve `type: result`.
   - Si el texto extraído está vacío, responde: "Ese PDF parece ser una imagen escaneada; todavía no puedo leer ese tipo de documento."
   - Usa un timeout mayor que 15 segundos para esta llamada.
5. **`agent_file` sigue solo en `internal_net`.** La IA la llama el Orchestrator, no el agente que toca los documentos. Mantén su capacidad `file_read` actual.

**App:**

1. En `AppModels.kt`: `ReplyType.DEVICE_ACTION` (`@SerialName("device_action")`), y en `AssistantReply` los campos `action: String? = null` y `params: Map<String, String> = emptyMap()`.
2. **Configuración → Documentos**, pantalla nueva con la misma navegación y componentes que "Conexión del asistente":
   - **Modo de acceso:**
     - (a) **Una carpeta**, el predeterminado: `ACTION_OPEN_DOCUMENT_TREE` con permiso persistente.
     - (b) **Todos los archivos**, opcional: `MANAGE_EXTERNAL_STORAGE`, llevando al usuario a la pantalla del sistema para concederlo.
     - Explica en pantalla la diferencia en una línea cada uno.
   - **Consentimiento** "Permitir que la IA lea mis documentos", **desactivado por defecto**. Si está desactivado y llega un `document_query`, la app responde localmente que primero debe activarlo en Configuración → Documentos, y no envía nada.
   - Guarda las preferencias con `SharedPreferences`, como `ConnectionStore`.
3. **Al recibir `device_action` con `action = document_query`:**
   - busca PDFs cuyo nombre contenga `query`, sin distinguir mayúsculas ni tildes, en el alcance autorizado;
   - si hay varios, toma el más reciente;
   - si no hay ninguno: "No encontré un PDF llamado …";
   - revisa el tamaño (10 MB) antes de subir;
   - súbelo con Ktor en multipart a `/app/document`;
   - muestra la respuesta en la misma tarjeta.
   - Toda la red sigue pasando por `GuardianRepository`; ninguna pantalla llama a la red directamente.
4. Si necesitas `androidx.documentfile`, verifica la versión estable en la fuente oficial y anótala. Si puedes resolverlo con `DocumentsContract` sin agregar una dependencia, mejor.
5. **Opcional, solo si sobra tiempo:** un botón **"Escuchar"** en la tarjeta de respuesta que lea `reply` con `android.speech.tts.TextToSpeech` en español. Libera el motor de voz al salir de la pantalla.

**Criterio de terminado:**
- [ ] El backend se prueba con `curl -F` contra `/app/document` usando un PDF de prueba (crea uno pequeño con texto si hace falta; no uses documentos personales): resume y responde una pregunta.
- [ ] Probado también un PDF de más de 10 MB y un PDF sin texto.
- [ ] La app compila con `.\gradlew.bat assembleDebug`, desde `android/`.
- [ ] El flujo en el teléfono queda descrito en la lista de pruebas manuales del reporte (no puedes probarlo tú).

---

### T3 — Linterna y cámara (rápida, reutiliza `device_action`)

- **Herramientas:**
  - `flashlight(state: "on" | "off")`, riesgo 0;
  - `camera_open()`, riesgo 0. Abre la app de cámara del sistema para tomar una foto. No es leer con visión; eso es una tarea futura.
- **Las dos están en `DEVICE_TOOLS`**: el Orchestrator devuelve `device_action` sin llamar agentes.
- **Linterna en la app:**
  - `CameraManager.setTorchMode` sobre la primera cámara con flash (`FLASH_INFO_AVAILABLE`);
  - respuesta local "Linterna encendida." o "Linterna apagada.";
  - si el teléfono no tiene flash, un mensaje claro.
- **Cámara en la app:** `Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)`. Si no hay app que lo maneje, un mensaje claro.
- Agrega los textos al `tools_registry` para que el Planner distinga "prende la linterna" de "abre la cámara".

**Criterio de terminado:** compila, y el backend responde `device_action` correcto para las dos herramientas, probado con `curl`.

---

### T4 — Clima (rápida)

- **`agent_weather`**, puerto 8015, `internal_net` + `public_net`, capacidad `weather_get(place?)`, riesgo 0.
- **Usa Open-Meteo**: API de geocodificación y de pronóstico, sin llave. **Verifica primero en su documentación oficial** el formato exacto de las URLs y los términos de uso, y anótalos en el reporte.
- **Sin lugar**, usa Ciudad de Guatemala. Zona horaria `America/Guatemala`.
- **Respuesta en español, corta**: hoy y mañana, con máxima, mínima y probabilidad de lluvia. Ejemplo: "Hoy en Ciudad de Guatemala: entre 15 °C y 24 °C, 60 % de probabilidad de lluvia. Mañana: …".
- **Si la API falla**, devuelve `error` con un mensaje claro. El agente usa `httpx`, con timeout corto.

**Criterio de terminado:** `curl` a `/app/message` con "¿va a llover hoy?" y "¿cómo está el clima en Antigua?" devuelve datos reales.

## 3. Cómo probar el backend

Desde la raíz del repo, en PowerShell, con Docker Desktop corriendo:

```powershell
docker compose config --quiet
docker compose up -d --build
docker compose ps
docker compose logs <servicio> | Select-String "Uvicorn running"
docker compose exec orchestrator python -m policy_engine.sync_permissions
```

Prueba de mensajes, sin mostrar la clave:

```powershell
$secret = ((Get-Content .env | Where-Object { $_ -match '^\s*APP_SHARED_SECRET\s*=' }) -split '=', 2)[1].Trim()
$h = @{ "X-App-Secret" = $secret }
$json = @{ install_id = "agente-pruebas-01"; message = "guarda a Prueba, su número es 5555 1234" } | ConvertTo-Json
$body = [System.Text.Encoding]::UTF8.GetBytes($json)
Invoke-RestMethod -Uri "http://localhost:8000/app/message" -Method Post -Headers $h -Body $body -ContentType "application/json; charset=utf-8" | Format-List
```

Usa siempre `install_id = "agente-pruebas-01"`, para no tocar los datos de Marcos. Las confirmaciones se responden enviando `"sí"` con el mismo `install_id`.

La app compila desde `android/` con `.\gradlew.bat assembleDebug`. No es necesario instalarla en un teléfono.

## 4. Entregables al terminar

1. **Commits locales en `p3-servicios`, uno por tarea, sin push.** Mensajes en español: `P3 T1: contactos con telefono, WhatsApp y llamadas`, etcétera.
2. **`docs/P3_REPORTE_AGENTE.md`** con:
   - **Resumen:** qué tareas quedaron terminadas, cuáles a medias y por qué.
   - **Por cada archivo creado o modificado:** qué cambió y **por qué**, en 1 a 3 líneas. Esto es lo que Marcos va a estudiar para defenderlo.
   - **Decisiones de diseño** que tomaste y que no estaban en este documento, con su razón.
   - **Versiones o APIs nuevas**, con el link a la fuente que usaste para verificarlas.
   - **Pruebas que hiciste** y su resultado.
   - **Lista de pruebas manuales en el teléfono**, paso a paso, por tarea.
   - **Problemas conocidos o deuda técnica.**
3. **Actualiza `docs/MD5_Plan_de_Producto.md`, sección P3:** agrega los servicios terminados con su agente, riesgo y red. No marques P3 como terminada.
4. **No toques** `main`, el `.env`, las credenciales ni el branch de Codex.


## 5. Regla de regresión (obligatoria) y tareas extra

### Regresión: nada de lo que ya funcionaba puede romperse
Hoy hay revisión y Marcos no tendrá tiempo de corregir. Al terminar CADA tarea, y antes de su commit, verifica con `/app/message` (install_id "agente-pruebas-01") que siguen respondiendo bien:
- "qué tengo en mi calendario" → result
- "quiero ir a Cayalá" → result con action_url de Google Maps
- "pon música de Marco Antonio Solís" → result con action_url de YouTube
- "anota que esto es una prueba" y "qué anoté" → result
- "pídeme un Uber a Cayalá" → confirmation, y "sí" → result con action_url de Uber
- "busca un juego de sudoku" → result con action_url de Play Store
Si algo de esto se rompe, arréglalo o revierte la tarea antes de seguir. Anota el resultado de esta verificación en el reporte.

### Tareas extra, solo si T1 a T4 están terminadas y sin regresiones (en este orden)

**T5 — Lugares guardados + favoritos de Waze.**
- `agent_places` (puerto 8016, internal_net + public_net), con `place_add(name, address)` y `place_list()`, riesgo 0. Firestore: `places/{internal_user_id}/items/{nombre_normalizado}`.
- En el Orchestrator, igual que con los contactos: antes de `navigate_to` y `ride_request`, si el destino coincide con un lugar guardado ("casa", "hospital"), reemplazarlo por su dirección.
- En `agent_navigation`: si la app es Waze y el destino es "casa"/"home" o "trabajo"/"work" y NO hay un lugar guardado con ese nombre, usar el favorito oficial de Waze: `https://waze.com/ul?favorite=home&navigate=yes` (o `favorite=work`). Waze solo documenta esos dos.

**T6 — Pedir comida por WhatsApp (base para la alianza con Castor's Pizza).**
- Herramienta `food_order(restaurant, order)`, riesgo 3. El Orchestrator resuelve `restaurant` como un contacto (por ejemplo "Castor's" guardado con su número) y arma el mensaje del pedido ("Hola, quiero pedir: 1 pizza grande de pepperoni. ¿Me confirman el total y el tiempo de entrega?"). Reutiliza `agent_whatsapp` para el link.
- NO inventes ni busques el número de ningún restaurante. El usuario lo guarda como contacto. Documenta en el reporte cómo probarlo.

**T7 — Pantalla "Mis notas" en la app.**
- Desde el panel o desde el modo adulto mayor, una lista de las notas que trae `note_list`. Reutiliza `GuardianRepository` y el mismo patrón de ViewModel que `AssistantViewModel`.

**T8 — Fila "Cerrar sesión" en Configuración.**
- Verifica que `SettingsScreen` (`ui/screens/caregiver/CaregiverScreens.kt`) realmente muestre la fila "Cerrar sesión" que usa `onLogout`. Si falta, agrégala antes del texto final.

Cada tarea extra lleva su propio commit local (`P3 T5: ...`) y su sección en el reporte.