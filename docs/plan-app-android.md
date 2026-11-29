# Plan técnico — App Carioca para Android (online, video, voz y ubicación)

Fecha: 29/11/2026. Base: lo validado en el prototipo "Carioca de la casa" (reglas, planilla, estadísticas, mesa online, relojes) y esta primera APK.

## Dónde estamos
- **Versión 1 (este repositorio):** la app web completa empaquetada con **Capacitor** como APK de Android. Funciona sin internet y guarda los datos en el celular. Incluye Carioca, Truco, Mus, Rummy, Chinchón y Escoba de 15.
- La versión publicada en Claude además sincroniza entre celulares y tiene mesas online y chat, pero dentro de Claude **no se permite cámara, micrófono, ubicación ni llamadas**, y solo entran personas con cuenta de Claude. La APK propia sí puede pedir esos permisos y dejar que se registre quien quiera.

## Arquitectura propuesta para las próximas etapas
Se sigue con **Capacitor** (reutiliza todo el código actual) y se suman servicios:

| Pieza | Herramienta | Para qué |
|---|---|---|
| Login | **Firebase Authentication** (Google, número de celular) | Que se registre quien quiera con su cuenta |
| Datos en vivo | **Cloud Firestore** | Mesas, partidas, chat, estadísticas, perfiles (reemplaza la base de datos de Claude) |
| Árbitro del juego | **Cloud Functions** (servidor) | Baraja, reparte y valida cada jugada en el servidor: nadie ve las cartas ajenas ni puede hacer trampa |
| Avisos | **Firebase Cloud Messaging** (plugin de Capacitor) | "Te toca", "Te invitaron a una mesa" |
| Voz y video | **Agora** o **LiveKit** (SDK web, funciona dentro de la app con permisos de cámara y micrófono) | Hablar y verse durante la partida |
| Ubicación | **@capacitor/geolocation** + geohash en Firestore + mapa | Jugadores cerca, dónde se jugó, mapa de conectados |
| Cámara | **@capacitor/camera** + ML Kit / IA | Escanear el cuaderno |
| Sin internet | **Nearby Connections** (plugin nativo) | Mesa por WiFi/Bluetooth entre celulares cercanos |

Si más adelante se quiere una app 100 % nativa o para iPhone con mejor rendimiento, la alternativa es reescribir en **Flutter**; el motor de reglas y las pantallas ya validadas sirven de especificación.

## Ubicación (los tres usos pedidos)
Siempre **opcional** y con permiso explícito; se puede apagar en cualquier momento.
1. **Encontrar jugadores cerca:** cada jugador que lo activa publica una ubicación **aproximada** (barrio, ~1 km, nunca la exacta). La app muestra "jugadores a menos de X km que quieren jugar" y permite invitarlos.
2. **Anotar dónde se jugó:** al empezar una partida presencial se guarda el lugar. En estadísticas: partidas por lugar, dónde gana más cada uno.
3. **Mapa de dónde juega cada uno:** conectados con su ubicación aproximada (ciudad/barrio). Cada uno elige si aparece.

Privacidad: no guardar historial de posiciones, solo la última aproximada; borrarla al cerrar sesión; declararlo en la ficha de Google Play ("Seguridad de los datos").

## Cámara y micrófono
- **Voz por mesa**, con botón para silenciar.
- **Video opcional:** miniaturas de cada jugador arriba de la mesa.
- **Mensajes de voz**, reacciones y frases rápidas en el chat.
- La cámara también sirve para **escanear el cuaderno**.

## Costos aproximados (verificados en noviembre 2026)
- **Google Play:** registro único de **US$ 25** para publicar en la tienda (no hace falta para instalar la APK a mano).
- **Agora:** **10.000 minutos gratis por mes**; después, audio US$ 0,99 y video HD US$ 3,99 cada 1.000 minutos por participante. Ej.: 4 personas con audio 2 h por semana ≈ 2.000 min/mes → gratis.
- **LiveKit Cloud:** plan gratuito (Build) sin tarjeta, con límite fijo; el pago arranca en US$ 50/mes.
- **Firebase:** el plan gratuito alcanza para un grupo chico; las Cloud Functions requieren el plan por uso (Blaze), con costo bajo o nulo para pocas decenas de jugadores.
- **GitHub Actions:** compila la APK gratis en repositorios privados dentro de los minutos mensuales incluidos.

## Etapas
1. ✅ **APK base:** todos los juegos, reglamentos, anotadores, estadísticas, Carioca contra la máquina (datos en el celular).
2. **Cuentas y sincronización:** login y Firestore para compartir partidas y estadísticas entre celulares.
3. **Mesa online con árbitro en el servidor:** cartas privadas, turnos, relojes, chat, avisos, sumar máquina.
4. **Voz y video** por mesa.
5. **Ubicación:** jugadores cerca, lugar de cada partida, mapa.
6. **Escaneo del cuaderno con la cámara** y **juego sin internet por WiFi**.

## Decisiones pendientes
- ¿Login con Google, con número de celular o ambos?
- ¿Video desde el principio o solo voz?
- ¿App solo para el grupo (con invitación) o pública en Google Play?
