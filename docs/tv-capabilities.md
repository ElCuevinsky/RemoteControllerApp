# Capacidades de la TV (resultado Fase 0)

TV: Sony KDL-55W950B (firmware API 2.5.0, región MEX). Control remoto emulado: `RM-J1100`.
Auth: PSK en header `X-Auth-PSK`, HTTP sin cifrar, puerto 80.

## Pruebas

| Prueba | Resultado | Tiempo |
|---|---|---|
| `system/getSystemInformation` | OK | ~90 ms |
| `system/getPowerStatus` | OK (`active`) | ~100 ms |
| `system/getRemoteControllerInfo` | OK (lista de códigos IRCC) | ~120 ms |
| `audio/getVolumeInformation` | OK | ~105 ms |
| `avContent/getCurrentExternalInputsStatus` | OK | ~120 ms |
| `IRCC` Home (`AAAAAQAAAAEAAABgAw==`) | OK, HTTP 200 | ~30–175 ms |
| `avContent/setPlayContent` HDMI 2 | OK | ~175 ms |
| `appControl/getApplicationList` | OK | ~190 ms |

Todo respondió 200 en < 200 ms. **Criterio de la Fase 0 cumplido** (Home, HDMI y descubrimiento de códigos). Flechas/OK/volumen por IRCC no se probaron una a una, pero los códigos existen en la lista.

## Códigos IRCC relevantes (de `getRemoteControllerInfo`)

Los valores completos se cargan de la TV en tiempo de ejecución; no se hardcodean.

- Navegación: `Up Down Left Right Confirm Return Home Exit Options`
- Volumen/canal: `VolumeUp VolumeDown Mute ChannelUp ChannelDown`
- Reproducción: `Rewind Play Pause Forward Stop Prev Next`
- Colores: `Red Green Yellow Blue`
- Otros: `Input` (Fuente), `PowerOff`, `Display`, `Netflix`, `Num0-9`, `KeyPad`, `Enter`
- **No hay `PowerOn`/`WakeUp`**: encender requiere otra vía (ver abajo).
- **No hay código "Apps"** dedicado: se usa `Home` o la lista de apps REST (`appControl`).

## REST disponible

- `system`: `getPowerStatus`, `setPowerStatus`, `getWolMode`/`setWolMode`, `getNetworkSettings`, `getSystemInformation`
- `audio`: `getVolumeInformation`, `setAudioVolume`, `setAudioMute` (volumen y mute por REST sí funcionan; targets `speaker` y `headphone`)
- `avContent`: `setPlayContent` (HDMI: `extInput:hdmi?port=N`), `getCurrentExternalInputsStatus`, `getPlayingContentInfo`
- `appControl`: `getApplicationList` (apps con URI `kamaji://...`)

## Entradas detectadas

HDMI 1/MHL, HDMI 2 (conectadas), HDMI 3 y 4 (sin señal), Video 1, Video 2/Componente. URIs: `extInput:hdmi?port=1..4`.

## Pendiente de probar

- **Encender desde espera**: REST `setPowerStatus true` devuelve "power on not supported" (error 15). **Wake-on-LAN funciona** (paquete mágico UDP a broadcast 192.168.1.255:9 con la MAC de `getSystemInformation`, con "Remote start" activado en la TV). Encender = WoL; apagar = IRCC `PowerOff`.
- Tecla de Apps: decidir entre `Home` y lanzar apps por `setActiveApp` si existe.
- Latencia con conexión keep-alive reutilizada (las cifras de arriba son con `curl` nuevo cada vez).
