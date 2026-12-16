# RemoteControllerApp

App Android (Kotlin + Jetpack Compose) sin anuncios y de baja latencia para controlar una Sony Bravia KDL-55W950B por la red local (IRCC-IP + REST).

- Especificación completa: [docs/bravia-remote-spec.md](docs/bravia-remote-spec.md)
- Estado: **Fase 0** (validar la TV con curl)

## Fase 0

1. Configura la TV (ver sección 2.1 de la spec): IP Control con PSK, IP fija.
2. Ejecuta el probe:

```bash
TV_IP=192.168.1.50 TV_PSK=1234 bash scripts/probe.sh
```

Los resultados quedan en `docs/probe-output/` (ignorado por git) con tiempos de respuesta. Con ellos se rellena `docs/tv-capabilities.md`.

## Compilar

Requiere JDK 17 y el SDK de Android (platform 35). Crea `local.properties` con `sdk.dir=...` y:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/`.
