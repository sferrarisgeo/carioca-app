# Carioca y más

App para Android que lleva el **reglamento**, la **anotación** y las **estadísticas** de los juegos de cartas de la familia:

| Juego | Qué tiene |
|---|---|
| **Carioca** (versión de la casa) | Reglamento con cartas de ejemplo, planilla compartida, relojes por jugador, partida contra la máquina con animaciones, mesas online, estadísticas, pase del cuaderno |
| **Truco argentino** | A 15 o a 30 (malas y buenas), con o sin flor, 2/4/6 jugadores, botones de envido/truco/flor, fósforos, falta envido calculada |
| **Mus** | Piedras y amarracos, juegos, vacas y partida configurables, órdago |
| **Rummy** (cartas) | Planilla por rondas, límite de eliminación configurable |
| **Chinchón** | Cortar con −10, chinchón gana la partida, eliminación y reenganche |
| **Escoba de 15** | Escobas, cartas, oros, siete de oro y sietes por ronda, a 15/21/31 |
| **Splendor** | Reglamento con fichas de gema, anotador por turnos (cartas por color, prestigio y nobles), aviso de última ronda, desempate por menos cartas, estadísticas por jugador |
| **Feria de Gemas** (juego propio) | Contra la compu (1 a 3 rivales, fácil o normal): piedras, talleres con descuento y clientes, mesa en una sola pantalla, partida guardada, estadísticas |

## Instalar en el celular

1. Entrá a la pestaña **Releases** de este repositorio desde el celular.
2. Descargá el último archivo `carioca-y-mas-N.apk`.
3. Abrilo. La primera vez Android pide permitir *instalar apps de fuentes desconocidas* para el navegador.
4. Las versiones nuevas se instalan encima de la anterior sin perder los datos.

Cada vez que se sube un cambio a `main`, GitHub compila la APK sola (pestaña **Actions**) y publica una versión nueva.

## Estructura

```
www/index.html          La app completa (HTML + CSS + JS en un solo archivo)
android/                Proyecto Android generado con Capacitor
assets/                 Ícono de la app (fuente para generar los íconos de Android)
capacitor.config.json   Nombre e identificador de la app
.github/workflows/      Compilación automática de la APK
```

## Desarrollo

Requisitos: Node 22 y, para compilar en tu PC, Android Studio (JDK 21 + Android SDK).

```bash
npm ci
npx cap sync android        # copia www/ al proyecto Android
cd android && ./gradlew assembleRelease
# APK: android/app/build/outputs/apk/release/app-release.apk
```

Para probar la app sin compilar, abrí `www/index.html` en el navegador.

### Firma

La APK se firma con `android/app/carioca.keystore` para que las actualizaciones se instalen encima.
La contraseña por defecto está en `android/app/build.gradle`; para más seguridad, definí el secreto
`KEYSTORE_PASSWORD` en GitHub (y cambiá la del keystore con `keytool -storepasswd`).
**Mantené el repositorio privado.**

## Datos

- En la APK los datos se guardan **en el celular** (partidas, estadísticas, partida en curso).
- La versión web publicada en Claude ("Carioca de la casa") además sincroniza entre celulares, tiene mesas online y chat.

## Próximas etapas

Ver el plan técnico (login, juego online con árbitro en servidor, voz y video, ubicación) en `docs/plan-app-android.md`.
