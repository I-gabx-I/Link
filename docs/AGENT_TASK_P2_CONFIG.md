# Tarea para el agente — Flujo de configuración del cuidador (demo de hoy)

Eres un agente de código en el repo `Link` (app **GUARDIAN**). Antes de empezar, lee `docs/AGENT_TASK_P3.md` (sección 0: contexto, y sección 1: reglas) y `docs/P3_REPORTE_AGENTE.md`. **Todas las reglas de la sección 1 de ese documento siguen vigentes:** no push, no `main`, no secretos, no cambiar versiones, menor privilegio, regresión, y un commit local por tarea.

**Objetivo de hoy:** hay una demo para recibir retroalimentación del ingeniero. Tiene que funcionar de punta a punta **el flujo con el que un cuidador configura Guardian para su adulto mayor**, y esa configuración tiene que **cambiar de verdad** lo que el adulto mayor puede hacer. Es preferible un flujo completo y simple que uno ambicioso a medias.

## Alcance y atajo aceptado para hoy (documéntalo en el reporte)

- **Un solo teléfono.** El cuidador inicia sesión (login de Firebase existente), configura y pasa a "Modo adulto mayor" en el mismo teléfono.
- **Identidad:** se mantiene la clave compartida y el `install_id`. La configuración se guarda sobre el usuario interno de esta instalación, que es el que usa el modo adulto mayor. Verificar el token de Firebase, los roles separados y los dos teléfonos se hará después. **No toques la autenticación hoy.** Anótalo como deuda explícita en el reporte.

## T0 — Preparación

1. `git checkout p3-servicios`, y después `git checkout -b p2-configuracion`. Todo se trabaja en este branch nuevo. Verifica con `git branch --show-current`.
2. Si existe `docs/AGENT TASK P3.md` (con espacios), renómbralo con `git mv` a `docs/AGENT_TASK_P3.md`.
3. Agrega `.claude/settings.local.json` al `.gitignore`.
4. Commit local: `P2 config T0: preparacion`.

## T1 — Backend: configuración con validación

**Catálogo único de servicios**, en el Orchestrator (por ejemplo `orchestrator/policy_engine/services.py`). Agrupa las herramientas en servicios que entienda una persona: Mensajes (WhatsApp/Telegram), Llamadas, Calendario, Transporte (Uber), Mapas y lugares, Música y videos, Documentos, Comida, Notas, Clima, Play Store, Linterna y cámara, Contactos.

- Cada servicio tiene `id`, `nombre`, `descripcion` corta, `tools` (lista) y `riesgo_max`, que es el mayor nivel de riesgo de sus herramientas según `RISK_LEVELS`.
- `chat` y `echo` no se muestran ni se pueden bloquear.
- Toda herramienta de `RISK_LEVELS` (salvo `chat` y `echo`) debe pertenecer a exactamente un servicio. Valídalo al arrancar y documenta la verificación.

**Datos en Firestore**, sobre el `internal_user_id`:
- `users/{id}`: `senior_name`, `preferred_name`, `setup_completed` (bool), `updated_at`.
- `permissions/{id}`: se mantiene `granted_tools` y se agrega `confirm_tools`, la lista de herramientas a las que el cuidador **obliga** a pedir confirmación aunque su riesgo sea menor que 3.

**Endpoints**, con el mismo patrón y la misma validación de clave que los existentes. El Gateway solo valida y reenvía; la lógica está en el Orchestrator.

- `GET /app/config` devuelve el perfil y, para cada servicio del catálogo: `enabled` y `mode` (`"auto"` o `"confirm"`), más `mode_locked: true` si el riesgo obliga a confirmar.
- `PUT /app/config` recibe el perfil y la lista de servicios con `enabled` y `mode`.

**Validación en el servidor (obligatoria; es lo que realmente protege):**
- **Perfil:** `senior_name` obligatorio, de 2 a 60 caracteres. `preferred_name` de 1 a 30 caracteres; si no viene, se usa `senior_name`. Se recortan espacios y se rechazan textos de solo espacios.
- **Servicios:** solo `id` que existan en el catálogo, sin duplicados, y `mode` solo puede ser `auto` o `confirm`.
- **Piso del sistema:** el cuidador puede **endurecer** las reglas, pero nunca aflojarlas.
  - Si un servicio tiene `riesgo_max >= 3`, `mode` siempre queda en `confirm`; si mandan `auto`, se ignora y se informa.
  - Nada de riesgo 5 se puede habilitar.
- **Errores:** si la validación falla, se responde `422` con mensajes en español, campo por campo, que la app pueda mostrar.

**Registro de cambios (adelanto de P4):** cada `PUT` exitoso agrega un documento a `config_audit/{id}/items` con la fecha, qué cambió (servicios habilitados o deshabilitados, cambios de modo y de perfil) y el origen (`"app"`). Es append-only: no se edita ni se borra.

## T2 — El Policy Engine respeta la configuración

En `evaluate()`:
- **Si la herramienta no está en `granted_tools`:** se deniega con razón `bloqueado_por_cuidador`, y `/process` responde `type: "denied"` con el texto "Tu cuidador desactivó este servicio. Si lo necesitas, pídele que lo active."
- **Si está en `confirm_tools`:** `requiere_confirmacion`, aunque su riesgo sea menor que 3. Agrega en `_summarize_action` un texto genérico decente para las herramientas que no tengan uno.
- **Riesgo ≥ 3:** sigue pidiendo confirmación siempre, como hoy.
- **Herramientas del teléfono** (`DEVICE_TOOLS`, por ejemplo la linterna): también pasan por esta evaluación.
- **Usuarios nuevos o sin configuración:** no cambia su comportamiento actual (todo habilitado según los valores por defecto).

**Prueba con `/app/message`:** deshabilitar Transporte → "pídeme un Uber" responde `denied`. Poner Música en `confirm` → pide confirmación. Intentar `auto` en Mensajes → queda en `confirm`. Rehabilitar → todo vuelve a funcionar.

## T3 — App: el flujo de configuración inicial deja de ser decorativo

Reutiliza las pantallas del mockup (`ui/screens/setup/SetupScreens.kt` y las de Configuración del cuidador) **manteniendo su diseño**. Toda la red pasa por `GuardianRepository`, con ViewModel por pantalla o uno compartido para el flujo.

1. **Tipo de cuenta:** se mantiene igual ("Para un familiar" / "Para mí"). Si elige "Para mí", el flujo sigue igual, pero los textos hablan en primera persona. No hace falta lógica extra hoy.
2. **Datos del adulto mayor:** campos reales (nombre completo y cómo quiere que lo llamen), con **validación en la app** igual a la del servidor: mensajes debajo del campo, y "Continuar" deshabilitado mientras haya errores.
3. **Contactos:** ya existe la importación (T11 de P3). Se mantiene.
4. **Aplicaciones:** la lista de servicios se **dibuja a partir de `GET /app/config`**, no está escrita en la app. Cada servicio tiene un interruptor de habilitado o deshabilitado, con nombre y descripción corta.
5. **Permisos:** por cada servicio habilitado, elegir "Automático" o "Pedir confirmación". Los servicios con `mode_locked` muestran "Siempre pide confirmación" sin opción de cambiarlo, con una línea que explique por qué ("porque envía mensajes o gasta dinero").
6. **Listo:** un resumen **con los datos reales**: nombre, cuántos contactos, servicios habilitados y cuáles piden confirmación. Al tocar "Finalizar" se hace el `PUT /app/config`, con `setup_completed = true`.
   - Si el servidor responde `422`, se muestran los errores y se vuelve a la pantalla correspondiente.
   - Si no hay conexión, un mensaje claro, y no se pierde lo ingresado.
7. **Al abrir la app otra vez, con sesión iniciada y `setup_completed = true`:** va directo al panel del cuidador, sin repetir la configuración.
8. **Configuración → Aplicaciones / Permisos / Datos:** abren las mismas pantallas, con los valores actuales cargados de `GET /app/config`, y guardan con `PUT`.
9. **Modo adulto mayor:** el saludo del inicio usa `preferred_name` (hoy dice "Don Carlos", fijo en el código).

**Compila con `.\gradlew.bat assembleDebug`.**

## T4 — Guion de demo y reporte

Agrega al final de `docs/P3_REPORTE_AGENTE.md`, o en un nuevo `docs/P2_CONFIG_REPORTE.md`, lo mismo que en P3 (qué cambió en cada archivo y por qué, decisiones, pruebas y deuda), más **un guion de demo de 3 a 5 minutos, paso a paso**:

1. Login del cuidador.
2. Configuración: nombre, importar contactos, deshabilitar Transporte y poner Música en confirmación.
3. Intentar poner Mensajes en automático, para mostrar que no se puede.
4. Finalizar y ver el resumen.
5. Modo adulto mayor: el saludo con su nombre.
6. "Pídeme un Uber" → denegado por el cuidador.
7. "Pon música" → pide confirmación.
8. "Mándale por WhatsApp a …" → pide confirmación.
9. Volver al cuidador, rehabilitar Transporte y probar otra vez.

Actualiza el MD5: en P2, qué parte del paso 5 (configuración real) quedó hecha y qué queda pendiente.

## Orden y tiempo

T0 → T1 → T2 → T3 → T4. **Regresión completa** (la lista de la sección 5 de `AGENT_TASK_P3.md`, más contactos, WhatsApp y PDF) después de T2 y después de T3. Si te bloqueas más de ~30 minutos en algo, simplifícalo, documéntalo y sigue. Lo importante hoy es que el guion de demo funcione completo.