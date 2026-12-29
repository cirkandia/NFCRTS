# NFCRTS — NFC Reader Tags for Software

Aplicación Android nativa (**Kotlin + Jetpack Compose + Room + WorkManager**) de uso privado/experimental para leer etiquetas NFC **NTAG213 / NTAG215**, organizarlas en doble columna física, validar números calientes, gestionar notas/eventos y exportar sesiones completas a CSV en Descargas.

> ¿Quieres entender paso a paso cómo funciona todo el sistema (con diagramas)? Lee [How it works.md](How%20it%20works.md).

---

## Descarga — Última versión (`v1.3.0-exp`)

Descarga el APK firmado (`release`, `debuggable=false`) directamente desde la sección **Releases** de este repositorio:
- Archivo: **`NFCRTS-v1.3.0-exp.apk`** (Android 8.0+ / API 26–35)
- Compatible con actualización directa sobre versiones anteriores sin perder datos.

### Instalar en Android
1. Descarga `NFCRTS-v1.3.0-exp.apk` en tu teléfono.
2. Ábrelo desde *Archivos / Descargas* y permite *"Instalar apps desconocidas"* para tu navegador o gestor de archivos.
   *(Al ser una app privada fuera de Google Play Store, Google Play Protect puede mostrar el aviso estándar de desarrollador no reconocido; pulsa "Instalar de todos modos").*
3. **Alternativa por USB (`adb`):**
   ```powershell
   adb install -r NFCRTS-v1.3.0-exp.apk
   ```

---

## Características principales

- **Lectura NFC NTAG213 / NTAG215:** decodifica registros NDEF Texto (`0–800`) compatibles con *NFC Tools*, con confirmación por vibración + número en grande (letra blanca sobre gris oscuro) y filtro anti-rebote de `800 ms`.
- **Doble columna paralela (Izquierda / Derecha):** 6 ubicaciones físicas fijas (`Posición 1` a `6`) en orden estricto FIFO (sin reordenar por valor) × 3 espacios (**ID NFC**, **Valor decimal**, **Campo futuro**).
- **Teclado numérico propio (`0–9` y `,`):** al tocar la celda **Dato** se abre una ventana numérica propia dentro de la app (`0–9`, `,`, `⌫`, `Limpiar` y `Guardar`), evitando que el teclado del sistema tape o desplace la grilla.
- **Bloqueo global de duplicados:** impide que un mismo ID exista dos veces en cualquiera de las dos columnas activas y deja registro `WARN`.
- **Botón verde `Siguiente` por tandas:** revisa espacios vacíos (generando `ALERTA` si continúas), muestra la info de **números calientes** detectados/pendientes, guarda esa tanda en la sesión actual y vacía la columna.
- **Botón gris pequeño `Exportar` + interruptor en `Config`:** activa o desactiva la exportación CSV en caliente desde **Config** sin recompilar (apagado por defecto). Al tocar **Exportar**, junta **todas las parejas de columnas acumuladas en la sesión** (más lo activo en pantalla) en un único archivo fechado **`Descargas/NFCRTS/CSV_Final_YYYY-MM-DD_HH-mm-ss.csv`** (RFC-4180 UTF-8 con BOM y protección contra inyección de fórmulas Excel).
- **Notas y eventos programados:** botones grises para anotar observaciones por ID y agendar notificaciones locales con `WorkManager`.
- **Privacidad y seguridad:** 100 % offline (sin permiso `INTERNET`), `allowBackup="false"`, `debuggable="false"`, sin permisos de almacenamiento invasivos ni `FOREGROUND_SERVICE`.

---

## Compilar desde código fuente con Docker (sin Android Studio)

Requisitos: solo **Docker Desktop**.

```powershell
# 1. Construir imagen de compilación Android (solo la primera vez)
docker compose build android-build

# 2. Ejecutar pruebas unitarias + compilar y firmar APK release (genera keystore privado local si no existe)
docker compose run --rm android-build bash docker/build_release.sh

# 3. Ejecutar solo pruebas unitarias
docker compose run --rm android-test
```

El APK firmado queda en `app/build/outputs/apk/release/app-release.apk`.

> **Nota sobre firma:** `keystore/` está excluido en `.gitignore` por seguridad; cada entorno genera su propia llave local privada al compilar `release`.
