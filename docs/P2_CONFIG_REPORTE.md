# Reporte del agente — P2 Configuración del cuidador (demo)

Branch: `p2-configuracion` (creado desde `p3-servicios`). Un commit local por tarea, **sin push**.

## 1. Resumen

| Tarea | Estado | Commit |
|---|---|---|
| T0 Preparación | Hecha | `P2 config T0` |
| T1 Backend: catálogo de servicios y configuración con validación | Terminada y probada con `/app/config` | `P2 config T1` |
| T2 El Policy Engine respeta la configuración | Terminada y probada de punta a punta con `/app/message` | `P2 config T2` |
| T3 App: flujo de configuración real | Compila (`assembleDebug`); **no se pudo probar en teléfono** | `P2 config T3` |
| T4 Guion de demo y reporte | Este documento y el MD5 | `P2 config T4` |

**Atajo aceptado para hoy (deuda explícita):**
- **Un solo teléfono.** El cuidador inicia sesión con Firebase, configura y pasa al modo adulto mayor en el mismo teléfono.
- **La identidad no cambió.** Se mantienen la clave compartida (`X-App-Secret`) y el `install_id`. La configuración se guarda sobre el usuario interno de **esta instalación**, que es el mismo que usa el modo adulto mayor.
- **Consecuencia:** el Gateway **no verifica el token de Firebase**. Cualquiera que tenga la clave compartida y un `install_id` puede leer o cambiar su configuración. Verificar el token, separar los roles (cuidador y adulto mayor) y usar dos teléfonos queda para el resto de P2.
- No se tocó la autenticación.

## 2. Archivos creados o modificados, y por qué

### Backend — T1 (catálogo y configuración)
- `orchestrator/policy_engine/services.py` (nuevo): **catálogo único de 13 servicios** (Mensajes, Llamadas, Calendario, Transporte, Mapas y lugares, Música y videos, Documentos, Comida, Notas, Clima, Play Store, Linterna y cámara, Contactos). Cada uno tiene `id`, `nombre`, `descripcion`, `tools`, `riesgo_max` (calculado desde `RISK_LEVELS`, no escrito a mano) y `motivo` (por qué siempre confirma). `validate_catalog()` corre **al importar el módulo**, o sea al arrancar el Orchestrator: si una herramienta de `RISK_LEVELS` (salvo `chat` y `echo`) no está en ningún servicio, está en dos, o un servicio lista una herramienta que no existe, **el Orchestrator no arranca**. Es mejor que tener una herramienta que el cuidador no puede controlar.
- `orchestrator/policy_engine/config.py` (nuevo): toda la lógica de la configuración.
  - `get_config`: perfil + estado de cada servicio (`enabled`, `mode`, `mode_locked`).
  - `validate`: validación del `PUT`; devuelve errores por campo en español.
  - `save_config`: guarda `users/{id}`, `permissions/{id}` y agrega el registro de cambios.
- `orchestrator/policy_engine/sync_permissions.py`: ahora respeta lo que el cuidador desactivó (ver decisión 3).
- `orchestrator/main.py`: `GET /config` y `PUT /config`. Un `422` lleva `{"type":"validation_error","reply":…,"errors":{campo: mensaje}}`.
- `gateway/main.py`, `gateway/interfaces/app_adapter.py`: `GET /app/config?install_id=` y `PUT /app/config`. Solo validan la clave (`_check_app_secret`, la misma de los demás endpoints), resuelven el `install_id` y reenvían; **el `422` se reenvía tal cual**. El Gateway no valida los datos.

### Backend — T2 (Policy Engine)
- `orchestrator/policy_engine/policy.py`:
  - `get_or_create_permissions` (antes privada) devuelve `granted_tools` y `confirm_tools`.
  - `evaluate` ahora devuelve `bloqueado_por_cuidador` si la herramienta no está en `granted_tools` (reemplaza a `sin_permiso`).
  - Pide confirmación si el riesgo es ≥ 3 **o** la herramienta está en `confirm_tools`.
  - Un usuario sin configuración queda como antes: todo habilitado y sin confirmaciones extra.
- `orchestrator/main.py`:
  - La política se evalúa **antes** de resolver contactos o lugares (decisión 4).
  - Texto de bloqueo: "Tu cuidador desactivó este servicio. Si lo necesitas, pídele que lo active."
  - `_summarize_action` ahora tiene un texto para cada herramienta (antes solo para las de riesgo ≥ 3), porque ahora cualquiera puede pedir confirmación; el último caso es genérico: "Hacer lo que pediste."
  - Las herramientas del teléfono (`DEVICE_TOOLS`: linterna, cámara, PDF) pasan por la misma evaluación; si el cuidador las puso en confirmar, tras el "sí" devuelven el `device_action` (antes habrían caído en "No encontré una acción").
  - Al confirmar una acción pendiente se **vuelve a evaluar el permiso**: si el cuidador desactivó el servicio mientras esperaba, se deniega.
  - `/document` y `/contacts/import` solo rechazan si la política dice `False` (antes exigían `True`, y con "confirmar" habrían respondido "sin permiso").

### App — T3
- `data/AppModels.kt`, `data/GuardianRepository.kt`: modelos de la configuración y `getConfig`/`saveConfig`. Un `422` se convierte en `ConfigResult.Invalid(errors)`, y un fallo de red en `Failure` (los datos ingresados no se pierden). `encodeDefaults = true` en el JSON para que el `PUT` mande siempre todos los campos.
- `data/ConnectionStore.kt`: copia local de `setup_completed`, solo para poder abrir el panel sin conexión.
- `ui/screens/setup/ConfigViewModel.kt` (nuevo): **un ViewModel para todo el flujo y para las pantallas de Configuración**. Guarda el borrador, repite en la app las mismas validaciones del servidor (para mostrar el error bajo el campo y deshabilitar "Continuar") y hace el `PUT`.
- `ui/screens/setup/SetupScreens.kt`: mismas pantallas y mismo diseño, con datos reales:
  1. Tipo de cuenta: "Para mí" activa los textos en primera persona.
  2. Datos: campos reales con validación (el segundo es opcional).
  3. Contactos: sin cambios (importación de P3 T11), más el conteo para el resumen.
  4. Aplicaciones: la lista **se dibuja desde `GET /app/config`**.
  5. Permisos: "Automático" o "Pedir confirmación" por servicio; los `mode_locked` muestran "Siempre pide confirmación" y el motivo, sin opción.
  6. Listo: resumen con datos reales; "Finalizar" hace el `PUT` con `setup_completed = true`.
  - **Si el servidor responde `422`:** se muestran los errores y se vuelve a la pantalla correspondiente.
  - **Sin conexión:** mensaje claro en la pantalla "Listo", botón "Reintentar", y el borrador se conserva.
  - **Configuración → Datos / Aplicaciones / Permisos:** los mismos contenidos, cargados con `GET` al abrir y guardados con `PUT`. Si el servidor ajusta algo, muestra el aviso antes de salir.
- `ui/screens/start/StartScreen.kt` (nuevo): con sesión iniciada consulta `GET /app/config`. Si `setup_completed` es `true` va directo al panel; si no, a la configuración. Sin conexión y con la copia local en `true`, abre el panel; si no, ofrece reintentar.
- `navigation/LinkNavigation.kt`: ruta `Start`, ruta de Configuración → Datos, un `ConfigViewModel` compartido y `logout` único (borra la copia local de `setup_completed`).
- `ui/screens/caregiver/CaregiverScreens.kt`: se quitó "Don Carlos" fijo del panel, Configuración y Pausa; nueva fila "Datos del adulto mayor".
- `ui/screens/senior/SeniorScreens.kt`: el saludo del inicio usa el nombre configurado (`preferred_name`).
- `ui/components/LinkComponents.kt`: `SetupScaffold` acepta `continueEnabled`.
- `ui/screens/setup/ContactsImportViewModel.kt`: avisa cuántos contactos importó (callback opcional).

## 3. Decisiones de diseño que no estaban en el documento

1. **Un servicio de riesgo alto no guarda `confirm_tools`.** Si `riesgo_max >= 3`, el modo es `confirm` siempre y lo impone la política por riesgo; solo se guardan en `confirm_tools` los servicios que el cuidador **endureció**. Por eso Calendario (que incluye `calendar_read`, riesgo 0) sigue leyendo sin confirmar; solo `calendar_create` pide confirmación.
2. **`mode` se recuerda aunque el servicio esté deshabilitado**, para que al rehabilitarlo vuelva como estaba.
3. **`known_tools` en `permissions/{id}`.** Al guardar la configuración se anota qué herramientas existían. `sync_permissions` solo agrega a ese usuario las que **no existían** entonces. Sin esto, correr `sync_permissions` tras agregar una herramienta **volvería a habilitar** lo que el cuidador desactivó.
4. **La política se evalúa antes de resolver el contacto.** Antes, un servicio desactivado respondía "no tengo guardado a X". Ahora responde que el cuidador lo desactivó.
5. **`auto` en un servicio bloqueado no es un error.** Se corrige a `confirm` y se informa en `avisos`, como pedía el documento. Los errores `422` quedan para datos inválidos.
6. **Un `preferred_name` vacío (`""` o ausente) usa el nombre completo** (recortado a 30). Uno de solo espacios **sí** es error.
7. **Los espacios repetidos se juntan** ("  Carlos   Hernández " → "Carlos Hernández").
8. **El registro de cambios** (`config_audit/{id}/items`) guarda `at`, `source: "app"` y `changes` con el antes y el ahora: `perfil`, `servicios_habilitados`, `servicios_deshabilitados`, `cambios_de_modo`. Se agrega siempre (aunque no cambie nada). Es append-only **por convención del código**: ninguna ruta lo edita ni lo borra, pero Firestore no lo impide; las reglas de seguridad quedan para P4.
9. **El conteo de contactos del resumen** es el de contactos importados **en esta sesión de la app**, no el total guardado en el servidor. Si no se importó nada, dice "aún no importaste ninguno".
10. **"Para mí"** solo cambia textos (primera persona), como pidió el documento. No hay lógica distinta.
11. **No se agregó ninguna dependencia ni se cambió ninguna versión.**

## 4. Pruebas hechas

Backend, contra `http://localhost:8000` con los `install_id` de prueba `agente-pruebas-01` y `-02` (nunca los datos del dueño). Docker reconstruido con `docker compose up -d --build`.

**Catálogo**
- 13 servicios; `riesgo_max` calculado. Riesgo 3: Mensajes, Llamadas, Calendario, Transporte y Comida (`mode_locked: true`); los demás, no.
- `validate_catalog()` **falla como debe**: agregar una herramienta a `RISK_LEVELS` sin servicio → "Herramientas sin servicio en el catálogo"; poner `calendar_read` en dos servicios → "está en dos servicios".

**Validación (`PUT /app/config`) → `422` con mensajes en español, campo por campo**
- `senior_name` solo espacios → "Escribe el nombre completo."; 1 letra → "debe tener al menos 2 letras."; 61 caracteres → "no puede pasar de 60 caracteres."
- `preferred_name` de 40 caracteres, y de solo espacios → errores propios.
- Servicio inexistente (`services`), repetido o con `enabled` no booleano (`services.musica`), `mode` inválido → errores.
- Sin `X-App-Secret` → `401`.
- `auto` en Mensajes → `200`, queda `confirm` y viene el aviso.
- Mismo cuerpo con espacios: "  Carlos   Hernández " se guarda como "Carlos Hernández".

**Política, de punta a punta** (usuario `agente-pruebas-02`, Gemini real)

| Paso | Resultado |
|---|---|
| Config: Transporte desactivado, Música en confirmar, Mensajes en auto | `200` + aviso de Mensajes |
| "pídeme un Uber a Cayalá" | `denied` "Tu cuidador desactivó este servicio…" |
| "pon música de Marco Antonio Solís" | `confirmation`; "no" → `info` (cancelado); "sí" → `result` con `action_url` de YouTube |
| "mándale por WhatsApp a María que ya llegué" | `confirmation` (Mensajes no quedó en automático) |
| `sync_permissions` con Transporte desactivado | 0 usuarios actualizados; "pídeme un Uber" **sigue** `denied` |
| Rehabilitar Transporte; repetir | `confirmation`; "sí" → `result` con `action_url` de Uber |
| Linterna en "confirmar" | `confirmation`; "sí" → `device_action flashlight` `state=on` |

- `config_audit` guarda una entrada por `PUT`, con el antes y el ahora.

**Regresión completa** (lista de la sección 5 de `AGENT_TASK_P3.md` + contactos, WhatsApp, llamada, linterna, clima, PDF), después de T2: todo respondió bien — calendario → `result`; Cayalá → Google Maps; música → YouTube; "anota…" y "qué anoté" → `result`; Uber → `confirmation` y "sí" → `action_url` de Uber; sudoku → Play Store; guardar contacto → `result`; WhatsApp → `confirmation` y "sí" → `wa.me`; llamada → `confirmation` y "sí" → `tel:`; linterna → `device_action`; clima → `result`; "qué contactos tengo" → `result`; PDF con texto → resumen correcto; PDF escaneado → "imagen escaneada".
- Después de T3 el backend no cambió; la app compila con `.\gradlew.bat assembleDebug` (BUILD SUCCESSFUL).

## 5. Pruebas manuales en el teléfono

Preparación: instalar el APK, Configuración → Conexión del asistente con la URL del backend, e iniciar sesión.

1. **Primera vez:** tras iniciar sesión debe aparecer "Cargando tu configuración…" y luego el paso 1.
2. **Datos:** "Continuar" debe estar deshabilitado con el nombre vacío; al escribir 1 letra debe salir el error bajo el campo. Con un nombre válido se habilita.
3. **Aplicaciones:** la lista debe tener 13 servicios, con nombre y descripción, todos activados.
4. **Permisos:** Mensajes, Llamadas, Calendario, Transporte y Comida deben decir "Siempre pide confirmación porque…", sin opción. Los demás tienen "Automático" y "Pedir confirmación".
5. **Resumen:** debe mostrar el nombre, los servicios habilitados, cuáles piden confirmación y cuáles están desactivados.
6. **Finalizar:** debe ir al panel, que ya dice el nombre configurado (no "Don Carlos").
7. **Cerrar y abrir la app:** con sesión iniciada debe ir directo al panel, sin repetir la configuración.
8. **Sin conexión al finalizar:** con modo avión, "Finalizar" debe mostrar el mensaje y "Reintentar", con todo lo ingresado intacto.
9. **Configuración → Datos del adulto mayor / Aplicaciones / Permisos:** deben abrir con los valores actuales; al cambiar uno y guardar, debe volver al abrir.
10. **Modo adulto mayor:** el saludo debe ser "Buenos días, <nombre>".

## 6. Guion de demo (3 a 5 minutos)

Antes: Docker arriba (`docker compose up -d`), el teléfono con la URL del backend, un contacto de WhatsApp guardado o importable (por ejemplo "María"), y, si se quiere repetir la demo, **borrar los datos de la app** para empezar sin configuración (o usar otro `install_id`).

1. **Login del cuidador.** Entrar con la cuenta de Firebase. *Decir:* "Es el cuidador. Todavía no hay configuración; la app lo detecta y lo lleva al asistente de configuración."
2. **Configuración.**
   - Paso 1: "Para un familiar".
   - Paso 2: escribir nombre completo y "cómo lo llamo" (por ejemplo "Don Carlos"). *Mostrar* que con el nombre vacío no se puede continuar.
   - Paso 3: **Importar contactos** (aceptar el permiso y el consentimiento).
   - Paso 4: **desactivar Transporte (Uber)**.
   - Paso 5: poner **Música y videos en "Pedir confirmación"**.
3. **Intentar Mensajes en automático.** Mensajes aparece como "Siempre pide confirmación porque envía mensajes…", sin opción para cambiarlo. *Decir:* "El cuidador puede endurecer las reglas, nunca aflojarlas; y eso lo impone el servidor, no la app."
4. **Finalizar.** Ver el resumen: nombre, contactos, servicios habilitados, cuáles piden confirmación, Transporte desactivado.
5. **Modo adulto mayor** (Configuración → "Abrir modo adulto mayor"): el saludo dice **"Buenos días, Don Carlos"**.
6. **"Pídeme un Uber a Cayalá"** → "Tu cuidador desactivó este servicio. Si lo necesitas, pídele que lo active."
7. **"Pon música de Marco Antonio Solís"** → pide confirmación → "Sí" → botón "Abrir" (YouTube).
8. **"Mándale por WhatsApp a María que ya llegué"** → pide confirmación → "Sí" → "Abrir" abre WhatsApp con el mensaje listo (la persona toca Enviar).
9. **Volver al cuidador** ("Cuidador") → Configuración → Aplicaciones → **activar Transporte** → Guardar. Volver al modo adulto mayor y repetir "Pídeme un Uber a Cayalá": ahora pide confirmación y, con "sí", abre Uber.
   - *Cierre:* cada cambio quedó registrado en `config_audit`, que será la base del historial de P4.

**Si algo falla en vivo:** Gemini a veces responde "El asistente está saturado…"; repetir la frase. Si la app no conecta, revisar la URL en Configuración → Conexión del asistente.

## 7. Problemas conocidos y deuda técnica

1. **Identidad (atajo de hoy).** Clave compartida + `install_id`: no hay verificación del token de Firebase, ni roles separados, ni segundo teléfono. Quien tenga la clave puede cambiar la configuración de cualquier `install_id`. Es lo siguiente de P2.
2. **El modo adulto mayor no pide credenciales** para salir al panel del cuidador (pasa por el botón "Cuidador"). Con un solo teléfono, el adulto mayor podría reactivar un servicio. Se resuelve con los roles separados.
3. **Sin probar en teléfono:** el flujo de la app solo está verificado con la compilación y con el backend. Ver la lista de la sección 5.
4. **`config_audit` es append-only solo por el código**; faltan reglas de Firestore (P4).
5. **El conteo de contactos del resumen** es el de la sesión, no el total del servidor.
6. **Las pantallas de contactos del mockup** (María, Dr. López) siguen siendo decorativas, como antes; el cambio de hoy es el resto del flujo y la importación real ya existía.
7. **Usuarios que ya existían** (por ejemplo los de Marcos): su `setup_completed` es `false`, así que la primera vez verán la configuración inicial. Sus permisos no cambian hasta que guarden la configuración.
8. **Acciones pendientes viejas** (guardadas antes de este cambio) siguen funcionando; ahora se vuelve a evaluar el permiso al confirmarlas.
9. **El commit de T1 por sí solo no arranca:** `config.py` usa `get_or_create_permissions`, que se agregó en el commit de T2. Se revierten juntos.
10. **Voseo en textos existentes** ("¿Confirmás…", "Tenés…") se dejó como estaba (ver el reporte de P3); los textos nuevos están tuteados.
11. Los datos de prueba quedaron en Firestore bajo `agente-pruebas-01` y `agente-pruebas-02`.

## 8. Fix — acceso a "Conexión del asistente" desde los errores

**Problema (visto en el teléfono):** con una URL de backend vieja, la app quedaba atrapada en "No pude cargar tu configuración". "Conexión del asistente" está dentro de Configuración, a la que no se llega sin pasar por esa carga.

**Qué cambió**
- Botón **"Revisar conexión"** en:
  - la pantalla de login;
  - el error al cargar la configuración, tanto al arrancar (`StartScreen`) como en Configuración → Datos, Aplicaciones y Permisos;
  - el error de guardado del paso "Listo" y de Configuración;
  - el error de conexión de la tarjeta de respuesta del asistente (escribir y voz) y de "Mis notas".
- Los fallos de red marcan `connectionError`: `ConfigResult.Failure(connection = true)` y `AssistantReply.connectionError` (no viene del servidor). El botón **solo aparece cuando el fallo fue de conexión**; no aparece en un `422` ni en una clave inválida.
- Ruta nueva `connection/check/{retry}` que reutiliza `ConnectionScreen`. Al guardar una dirección que responde (`ConnectionUiState.saved`):
  - vuelve a la pantalla anterior;
  - con `retry = config` (error de carga de configuración) reintenta `GET /app/config`;
  - con `retry = none` solo vuelve, y la persona repite la acción (en el asistente), pulsa "Reintentar" (en "Listo") o "Actualizar" (en notas).
- La entrada normal desde Configuración sigue igual (no se cierra sola).

**Prueba:** compila con `.\gradlew.bat assembleDebug`. **Sin probar en teléfono.** Manual: guardar una URL inválida, cerrar sesión y volver a entrar; debe aparecer "Revisar conexión" en el login y en "No pude cargar tu configuración". Corregir la URL con "Guardar y comprobar" debe volver y cargar sola.
