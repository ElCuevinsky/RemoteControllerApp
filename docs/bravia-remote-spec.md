# Bravia Remote — control para Sony KDL-55W950B

App móvil **sin anuncios y con latencia mínima** para controlar una sola TV: Sony Bravia KDL-55W950B (2014), por la red local (Wi-Fi). Sin nube, sin cuentas, sin telemetría.

> Para Claude Code: lee todo este archivo, empieza por la **Fase 0** (validación con curl) y no avances de fase sin que el criterio de aceptación se cumpla. Pregunta antes de cambiar de stack.

---

## 1. Objetivo y alcance

**MVP (solo lo que hoy hace la app de la captura):**

- Encender / apagar
- D-pad (arriba, abajo, izquierda, derecha) + OK
- Atrás, Home, Exit, Apps
- Volumen +/−, mute
- Canal +/−
- Reproducción: rewind, play, pause, forward
- Botones de color (rojo, verde, amarillo, azul)
- Entradas HDMI 1–4 y "Fuente"
- Teclado para escribir texto (fase posterior)

**Fuera de alcance por ahora:** otras TVs, descubrimiento automático, touchpad, widgets, Wear OS.

**Criterios de calidad:**

- Latencia percibida < 100 ms entre tap y respuesta de la TV (en la misma red).
- Cero anuncios, cero permisos innecesarios (solo `INTERNET` y `ACCESS_NETWORK_STATE`).
- Funciona con una sola mano, botones grandes, vibración corta al tocar.

---

## 2. Cómo se controla la TV

Sony expone dos APIs HTTP en la red local (las mismas que usa su app oficial). Ambas se autentican con una **Pre-Shared Key (PSK)** enviada en el header `X-Auth-PSK`.

| API | Endpoint | Para qué |
|---|---|---|
| **IRCC-IP** (SOAP/XML) | `POST http://<IP>/sony/IRCC` | Simula botones del control remoto (Home, flechas, volumen, etc.) |
| **REST JSON-RPC** | `POST http://<IP>/sony/<servicio>` | Estado de encendido, volumen, cambiar entrada, apps, info del sistema |

Servicios REST útiles: `/sony/system`, `/sony/audio`, `/sony/avContent`, `/sony/appControl`.

**Importante:** el W950B es de 2014. Hay que **verificar en la TV real** qué métodos soporta antes de construir la UI (Fase 0). No asumir nada de la documentación de modelos nuevos.

### 2.1 Configuración requerida en la TV

Menú de la TV (los nombres pueden variar un poco en 2014):

1. `Settings > Network > Home network setup > Remote device / Renderer > On`
2. `Settings > Network > Home network setup > IP Control > Authentication > Normal and Pre-Shared Key`
3. `Settings > Network > Home network setup > IP Control > Pre-Shared Key` → poner una clave (ej. `1234` para pruebas; cambiarla después).
4. Dejar la TV con **IP fija o reserva DHCP** en el router (así la app no pierde la TV).
5. Revisar si existe `Remote start` / modo de espera de red: se necesita para **encender** la TV desde espera.

---

## 3. Fase 0 — Validar que la TV responde (antes de escribir la app)

Desde una PC o desde Termux en el teléfono, en la **misma red Wi-Fi**. Sustituir `IP` y `PSK`.

```bash
IP=192.168.1.50
PSK=1234

# 1) ¿Responde y con qué info?
curl -s -X POST http://$IP/sony/system \
  -H "Content-Type: application/json" -H "X-Auth-PSK: $PSK" \
  -d '{"method":"getSystemInformation","params":[],"id":1,"version":"1.0"}'

# 2) ¿Está encendida?
curl -s -X POST http://$IP/sony/system \
  -H "Content-Type: application/json" -H "X-Auth-PSK: $PSK" \
  -d '{"method":"getPowerStatus","params":[],"id":1,"version":"1.0"}'

# 3) Lista de códigos IRCC que soporta ESTA TV (guardar la respuesta completa)
curl -s -X POST http://$IP/sony/system \
  -H "Content-Type: application/json" -H "X-Auth-PSK: $PSK" \
  -d '{"method":"getRemoteControllerInfo","params":[],"id":1,"version":"1.0"}' \
  > ircc_codes.json

# 4) Enviar un botón (ejemplo: Home)
curl -s -X POST http://$IP/sony/IRCC \
  -H 'Content-Type: text/xml; charset=UTF-8' \
  -H 'SOAPACTION: "urn:schemas-sony-com:service:IRCC:1#X_SendIRCC"' \
  -H "X-Auth-PSK: $PSK" \
  -d '<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:X_SendIRCC xmlns:u="urn:schemas-sony-com:service:IRCC:1"><IRCCCode>AAAAAQAAAAEAAABgAw==</IRCCCode></u:X_SendIRCC></s:Body></s:Envelope>'

# 5) Cambiar a HDMI 2
curl -s -X POST http://$IP/sony/avContent \
  -H "Content-Type: application/json" -H "X-Auth-PSK: $PSK" \
  -d '{"method":"setPlayContent","version":"1.0","id":1,"params":[{"uri":"extInput:hdmi?port=2"}]}'
```

**Anotar resultados** en `docs/tv-capabilities.md`:

- ¿Qué pruebas funcionaron y cuáles dieron error (401, 403, 404, timeout)?
- Lista completa de nombres y códigos de `getRemoteControllerInfo` → **de ahí se sacan los códigos de los botones**, no se hardcodean de memoria.
- ¿Funciona volumen por REST (`/sony/audio`: `getVolumeInformation`, `setAudioVolume`) o solo por IRCC?
- ¿La TV acepta comandos en espera? ¿Se puede encender (IRCC "PowerOn"/"WakeUp", REST `setPowerStatus`, o Wake-on-LAN con la MAC de `getSystemInformation`)?
- Tiempo de respuesta de cada comando (`curl -w "%{time_total}\n"`).

**Criterio de aceptación Fase 0:** al menos Home, flechas, OK, volumen y HDMI funcionan por curl. Si algo no funciona, documentar la alternativa antes de seguir.

---

## 4. Stack recomendado

**Android nativo: Kotlin + Jetpack Compose.** Es lo que da menos latencia y control fino (vibración, mantener presionado para repetir, foreground sin anuncios).

| Pieza | Elección |
|---|---|
| UI | Jetpack Compose (Material 3, tema oscuro) |
| HTTP | OkHttp con **conexión keep-alive reutilizada** y timeouts cortos (connect 1.5 s, read 2 s) |
| XML SOAP | Plantilla de string (no hace falta librería) |
| JSON | `kotlinx.serialization` |
| Almacenamiento | DataStore (IP, PSK, mapa de códigos) |
| Concurrencia | Coroutines; un `Channel`/cola para no bloquear la UI |
| Min SDK | 26 |

Alternativa si se prefiere Python: Flet (ya usado en otros proyectos). Es más lento de arrancar y de enviar toques; solo recomendable para prototipo. **Mantener la capa de protocolo (sección 5) separada de la UI** para poder migrar.

---

## 5. Arquitectura

```
app/
  data/
    BraviaClient.kt        // OkHttp, headers, X-Auth-PSK, sendIrcc(), rpc()
    IrccCodes.kt           // mapa nombre -> código (cargado de getRemoteControllerInfo y cacheado)
    TvSettingsStore.kt     // DataStore: ip, psk
  domain/
    RemoteCommand.kt       // sealed class: Key(name), Volume(+/-), Input(hdmiN), Power(on/off)
    RemoteRepository.kt    // traduce comandos a llamadas del cliente
  ui/
    RemoteScreen.kt        // layout principal
    SettingsScreen.kt      // IP, PSK, probar conexión
    components/            // DPad, RepeatButton, ColorButtons
  MainActivity.kt
docs/
  tv-capabilities.md       // resultado de la Fase 0
```

**Reglas de rendimiento (para evitar el "delay" de la app actual):**

1. Reutilizar un solo `OkHttpClient` y la conexión HTTP abierta (keep-alive); no crear cliente por tap.
2. Enviar el comando en el **tap-down**, no al soltar.
3. Disparar en una coroutine de IO; la UI nunca espera la respuesta (solo marca error si falla).
4. Botones de volumen y flechas: **repetición al mantener** cada ~150 ms.
5. No hacer polling constante. Consultar `getPowerStatus` solo al abrir la app.
6. Sin librerías de anuncios, analítica ni SDKs de terceros.

---

## 6. UI

Tema oscuro, un solo pantalla, de arriba hacia abajo (inspirada en la captura del usuario):

1. Barra superior: botón **power** (rojo), nombre del modelo, engrane de ajustes.
2. **D-pad circular** grande con OK al centro.
3. Fila: Atrás · Home · (teclado, fase posterior)
4. Fila: Mute · Apps · Fuente
5. Fila: ⏪ ▶ ⏸ ⏩
6. Columna izquierda: **VOL +/−**; columna derecha: **CH ▲/▼**
7. Botones de color (rojo, verde, amarillo, azul)
8. Fila: Exit · (3 espacios para atajos personalizados, ahora vacíos)
9. Fila: **HDMI 1 / 2 / 3 / 4**

Estados: conectado / sin conexión (banner discreto), vibración corta al tocar, botones mínimo 48 dp.

**Pantalla de ajustes:** IP de la TV, PSK, botón "Probar conexión" (llama `getSystemInformation` y muestra modelo).

---

## 6.1 Seguridad

- La PSK se guarda localmente (DataStore; opcional: EncryptedSharedPreferences).
- Todo el tráfico es HTTP en la LAN (la TV no ofrece HTTPS en este modelo, hay que verificarlo). Declarar `usesCleartextTraffic` **solo** para la IP configurada con `network_security_config`.
- No registrar la PSK en logs.

---

## 7. Plan por fases

| Fase | Entregable | Criterio de aceptación |
|---|---|---|
| **0** | `docs/tv-capabilities.md` con resultados de curl | Home, flechas, OK, volumen y HDMI funcionan por curl |
| **1** | Proyecto Android + `BraviaClient` + pantalla de ajustes + botón "Probar conexión" | Muestra el modelo de la TV al probar |
| **2** | Pantalla principal con D-pad, OK, Atrás, Home, Exit, Apps | Todos los botones responden en < 100 ms |
| **3** | Volumen (con repetición), mute, canal, reproducción, colores, Fuente | Mantener presionado repite sin trabarse |
| **4** | Encendido/apagado y HDMI 1–4 | La TV enciende desde espera (o se documenta la limitación) |
| **5** | Pulido: vibración, estados de error, ícono, tema | Prueba de uso real durante 1 día sin fallos |
| **6** (opcional) | Teclado de texto, atajos personalizables, widget | — |

---

## 8. Riesgos y pendientes

- **Encender desde espera:** muchos modelos viejos no aceptan IP en standby. Alternativas: Wake-on-LAN, "Remote start", o dejar el botón solo para apagar y explicar la limitación.
- **Menús de 2014:** los nombres de los ajustes pueden diferir. Si no aparece IP Control, probar el método de registro con PIN (`/sony/accessControl`, `actRegister`) como plan B.
- **Códigos IRCC:** deben salir de la propia TV (`getRemoteControllerInfo`), no de listas de internet.
- **Cambios de IP:** reservar IP en el router.
- **Seguridad:** cualquier dispositivo en la LAN con la PSK puede controlar la TV; usar una clave no trivial.

---

## 9. Primer prompt sugerido para Claude Code

> Lee `bravia-remote-spec.md`. Empieza por la Fase 0: dame un script `scripts/probe.sh` que ejecute las pruebas de la sección 3 contra la IP y PSK que le pase por variables de entorno, guarde las respuestas en `docs/` y mida los tiempos. Después de que yo lo ejecute y te pase los resultados, creamos el proyecto Android (Fase 1).

## 10. Referencias

- Sony BRAVIA — IRCC-IP: https://pro-bravia.sony.net/remote-display-control/ircc-ip/
- Sony BRAVIA — REST API: https://pro-bravia.sony.net/remote-display-control/rest-api/guide/
- Sony BRAVIA — Simple IP control: https://pro-bravia.sony.net/remote-display-control/simple-ip-control/
