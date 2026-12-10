# Integración: juegos y burbuja de regreso

Merge de `origin/bubble-and-games-added` sobre `p2-integracion` (que parte de `p2-auth-google`).

## Conflictos marcados por git

| Archivo | Cómo quedó |
|---|---|
| `ConnectionStore.kt` | Versión nuestra. Se eliminó la clave cifrada (Keystore, `appSecret`, `BuildConfig.APP_SECRET`). Se agregó la última pausa conocida. |
| `GuardianRepository.kt` | `getConfig` con token de Firebase. Se conservan de Samuel `followRedirects = false` y la comprobación de `"gateway alive"`. |
| `LinkNavigation.kt` | Todas las rutas de los dos lados. |
| `CaregiverScreens.kt` | Datos reales nuestros, más la fila "Volver a GUARDIAN", visible también en modo personal. |
| `SeniorScreens.kt` | Aviso de pausa y frase de ejemplo nuestros, más el botón "Juegos". |

## Roturas que git no marcó

Estos archivos se mezclaron "sin conflicto" pero estaban mal:

1. **La frase de juego se saltaba la pausa.** Se detectaba en el teléfono antes de hablar con el servidor. Ahora, si el asistente está en pausa, el mensaje sigue al servidor, que responde que está en pausa. Sin conexión se usa la última pausa conocida.
2. **`gateway/main.py` usaba `HTTPException` sin importarlo.** Habría fallado el webhook de Telegram sin token.
3. **Los juegos usan `LinkSurface` y `LinkDangerSoft`**, que la limpieza anterior había borrado. Se restituyeron.
4. **`ConnectionViewModel` y `ConnectionScreen`** entraron con el campo de clave, que ya no existe.

## Verificación de la conexión

1. `GET /` sin credenciales: debe responder como el Gateway. El token no se envía a un servidor que no lo haga.
2. `GET /app/config` con el token de Firebase. Solo un 200 guarda la dirección.
3. Un 401 reintenta una vez con token renovado, muestra el error y **no cierra la sesión**.

## Decisiones

- El botón "Juegos" del menú sigue activo en pausa: la pausa impide abrir juegos *desde el asistente*.
- Sin sesión, "Revisar conexión" del login ya no puede guardar (no hay token con qué verificar) y pide iniciar sesión.
- `followRedirects = false`: una dirección `http://` que redirija a `https://` se rechaza.
- Comentarios de Samuel: solo se quitó el de la clave. El resto explica un porqué.

## Para revisar con Samuel

- **El juego de palabras no es del todo offline.** `SpanishLookup.kt` consulta `es.wiktionary.org` con la palabra escrita cuando no está en el diccionario local, y el `User-Agent` incluye la URL del repositorio.
- **Permisos nuevos:** `SYSTEM_ALERT_WINDOW` (ventana sobre otras apps) y `POST_NOTIFICATIONS`. La burbuja viene desactivada y cada persona la activa.
- Abrir un juego no se registra en la actividad del cuidador.
- En teléfonos que usaron la rama de Samuel queda guardada la preferencia cifrada con la clave vieja; no se usa.

## Hallazgo ajeno al merge

La configuración inicial no tiene "Cerrar sesión". Quien entra con la cuenta equivocada queda en el paso 1 sin forma normal de salir.

## Probado

- `assembleDebug` y 20 tests, incluidos los 7 de `GameBoardsTest`.
- 16 de 16 servicios; Gateway sin token de Telegram (salud 200, webhook 503, `/app/*` 401) y con token (bot simulado).
- En el teléfono: login con Google, voz, clima, linterna, WhatsApp con confirmación, contacto ambiguo, recibo de luz (Q412.75), pausa, contactos, actividad, modo personal.
- Sudoku desde el menú, con "quiero jugar sudoku" escrito y por voz; en pausa no abre, con y sin conexión.
- La burbuja aparece sobre WhatsApp y regresa a Guardian.
- Conexión: rechaza texto que no es URL, dirección inexistente, puerto sin Gateway y servidor que responde 401.

## Sin probar

- Los otros seis juegos en el teléfono (solo sus tableros, por tests).
- Burbuja al abrir la cámara, arrastrarla, ocultarla con pulsación larga y la notificación de regreso.
- La consulta a Wiktionary del juego de palabras.
- El bot real de Telegram (requiere abrir un túnel).

## Pasos para probar en el teléfono

1. Modo adulto mayor → **Juegos**: abrir cada juego y volver.
2. Escribir o decir **"quiero jugar sudoku"**; pausar el asistente y repetir: no debe abrir.
3. **Ajustes → Volver a GUARDIAN**: activar y permitir el botón flotante.
4. Pedir un WhatsApp, confirmar, tocar **Abrir**: aparece el escudo. Arrastrarlo, tocarlo para volver y probar la pulsación larga.
5. "Abre la cámara": debe aparecer el escudo.
6. **Ajustes → Conexión del asistente**: escribir una URL mala; no debe guardarse.
