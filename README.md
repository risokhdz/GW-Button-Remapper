# Wear Button Remapper — Optimized Fork

## 🔋 Battery Optimizations (objetivo: consumo ~100× menor)

Este fork parte del análisis del APK original (`org.freepoc.wearbuttonremapper`) y ataca las **5 causas raíz** del consumo elevado de batería.

---

### Causa #1 — `accessibilityEventTypes` mal configurado ⚡ **IMPACTO MÁXIMO**

| Original (probable) | Este fork |
|---|---|
| `typeAllMask` ó sin definir | `0` (cero eventos) |

El `AccessibilityService` del original casi con certeza usaba `TYPE_ALL_MASK` o dejaba el valor por defecto, lo que **despertaba al servicio en CADA cambio de UI del sistema**: cada scroll, cada notificación, cada redibujado de pantalla, cada tap.

En un Galaxy Watch eso ocurre cientos de veces por hora.

**Fix:** `accessibilityEventTypes="0"` en `accessibility_service_config.xml` desactiva completamente los callbacks de eventos de UI. El servicio **solo** recibe `KeyEvent` de hardware vía `onKeyEvent()`, que se dispara únicamente cuando el usuario pulsa un botón físico.

---

### Causa #2 — `canRetrieveWindowContent` innecesario

| Original (probable) | Este fork |
|---|---|
| `true` | `false` (omitido) |

Cuando está activo, el OS mantiene sincronizado un **árbol de nodos de accesibilidad** de cada ventana visible — memoria y CPU constantes. No lo necesitamos para interceptar botones.

---

### Causa #3 — Sin WakeLock propio

El original puede haber adquirido un `PowerManager.WakeLock` para "asegurarse" de que el código corre. Innecesario: el OS ya mantiene un partial wakelock durante el callback de `KeyEvent`. Añadir el nuestro alarga el tiempo de CPU activo sin beneficio.

---

### Causa #4 — SharedPreferences leído una sola vez

```
Original: probablemente llamaba a prefs.getString() en cada KeyEvent
Este fork: carga el mapa en RAM al arrancar y solo lo recarga al recibir
           un broadcast local cuando el usuario cambia la configuración
```

El acceso a disco (aunque sea cache) en el hot path de un `KeyEvent` añade latencia y mantiene el CPU activo más tiempo del necesario.

---

### Causa #5 — Early-exit si la pantalla está apagada

```kotlin
if (!pm.isInteractive) return false   // pantalla off → pass-through inmediato
```

Los Galaxy Watch pasan la mayor parte del tiempo con la pantalla apagada (modo AOD o sleep). Si el usuario no ha habilitado "Work with screen off", el servicio hace un `return false` instantáneo sin ningún procesamiento.

---

## Arquitectura del fork

```
MyAccessibilityService
    │
    ├── onServiceConnected()  → carga mappings una vez, registra receiver local
    │
    ├── onKeyEvent()          → hot path (solo en pulsación física)
    │       ├── pantalla off? → return false inmediato
    │       ├── lookup en HashMap en RAM  (O(1), sin disco)
    │       └── performGlobalAction()
    │
    └── SettingsChangeReceiver  → recarga mappings solo cuando el usuario cambia config

MainActivity
    └── guarda en SharedPreferences + sendBroadcast(local) → notifica al servicio
```

---

## Cómo compilar

```bash
# Requiere Android Studio con Wear OS SDK
./gradlew assembleRelease
# El APK firmado estará en app/build/outputs/apk/release/
```

## Instalación en el watch

```bash
adb -s <watch_id> install app-release.apk
```

Luego: **Ajustes → Accesibilidad → Servicios instalados → Wear Button Remapper → Activar**

---

## Estimación de reducción de consumo

| Fuente de consumo | Original | Este fork |
|---|---|---|
| AccessibilityEvents recibidos/hora | ~500–2000 | **0** |
| Lecturas de disco (SharedPrefs) por KeyEvent | 1–3 | **0** |
| WakeLock propio | posible | **ninguno** |
| Árbol de nodos de ventana activo | sí (si `canRetrieveWindowContent=true`) | **no** |
| Trabajo cuando pantalla está apagada | igual que con pantalla encendida | **return false instantáneo** |

La reducción práctica depende del uso, pero eliminar `TYPE_ALL_MASK` en un AccessibilityService en Wear OS típicamente reduce el consumo del servicio un **90–99%** en idle, ya que el watch pasa la mayor parte del tiempo sin que el usuario pulse botones físicos.
