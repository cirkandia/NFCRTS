# How it works? — Guía Absurdamente Detallada de NFCRTS (NFC Reader Tags for Software)

Esta guía explica **desde cero y con lupa** cómo funciona cada archivo, cada línea de lógica, cada tabla de base de datos, cada byte de NFC y cada paso de compilación del proyecto **NFCRTS (*NFC Reader Tags for Software*)**. Está escrita para que cualquier aprendiz de programación pueda leerla de principio a fin y entender **no solo qué hace el código, sino por qué está hecho así**.

---

## 1. La idea general (explicada con una analogía)

Imagina que **NFCRTS** es una pequeña estación de trabajo muy ordenada:

- **La antena NFC del celular** es el timbre de entrada: cada vez que acercas una etiqueta (`NTAG213` o `NTAG215`), toca el timbre y entrega unos bytes.
- **`NfcTagParser`** es el traductor: toma esos bytes crudos, entiende el formato de *NFC Tools* y saca un número limpio entre `0` y `800`.
- **`MainViewModel`** es el jefe de piso: recibe el número, pregunta a las reglas del negocio si cabe en la columna activa o si está repetido, actualiza el estado de la pantalla y ordena guardar datos.
- **`ScanQueueEngine`** es el reglamento escrito en piedra: decide exactamente en qué posición física (`1` a `6`) entra el número y bloquea duplicados en ambas columnas.
- **`Jetpack Compose` (las pantallas UI)** es el pizarrón visible: **no piensa ni guarda archivos**, solo dibuja lo que `MainViewModel` le dice y avisa cuando tú tocas un botón o escribes un decimal.
- **`NfcrtsRepository` + `Room (SQLite)`** es el archivador permanente: guarda tandas, notas, números calientes, eventos y logs dentro del teléfono para que nada se borre al cerrar la app.
- **`CsvExporter`** es la impresora de reportes: cuando el interruptor `ENABLE_CSV_EXPORT` está en `true`, toma los datos ya guardados y los escribe en `Descargas/NFCRTS/nfcrts_registros.csv`.
- **`WorkManager` (`ReminderScheduler`)** es el reloj despertador: recuerda avisarte con una notificación de Android en los minutos que programaste, incluso si cierras la app o reinicias el celular.

---

## 2. Arquitectura completa del sistema (MVVM + Flujo Unidireccional)

La app usa un patrón estándar en Android moderno llamado **MVVM (Model – View – ViewModel)** con **Flujo Unidireccional de Datos (UDF)**:

- **Los eventos suben** (tú tocas un botón o escaneas un tag → llega al `ViewModel`).
- **El estado baja** (el `ViewModel` actualiza un `StateFlow` → la pantalla se redibuja sola automáticamente).

```mermaid
flowchart TD
    Tag["Tag fisico NTAG213 / NTAG215"] --> Act["MainActivity (Antena NFC + Vibracion)"]
    Act --> Parser["NfcTagParser (Decodifica NDEF y valida 0-800)"]
    Parser --> VM["MainViewModel (Cerebro y estado MainUiState)"]
    UI["Pantallas Jetpack Compose (Scan, Lista, Logs, Config)"] -- "Eventos de usuario (clics, teclado)" --> VM
    VM -- "StateFlow reactivo (redibuja UI)" --> UI
    VM --> Engine["ScanQueueEngine (Cola 1-6 + bloqueo duplicados)"]
    VM --> Repo["NfcrtsRepository (Coordinador de datos)"]
    Repo --> DB["AppDatabase - Room / SQLite (6 tablas locales)"]
    Repo --> CSV["CsvExporter (Descargas/NFCRTS/*.csv si config=true)"]
    Repo --> Work["ReminderScheduler - WorkManager (Notificaciones)"]
```

### ¿Por qué separar el código en tantas carpetas?
Si metiéramos todo en un solo archivo de 2,000 líneas:
1. Cambiar un color podría romper la lectura NFC por accidente.
2. No podrías probar las reglas de duplicados sin conectar un teléfono real.
3. En 2 semanas ni tú mismo recordarías dónde estaba cada cosa.

Con esta separación, cada archivo tiene **una sola responsabilidad clara**.

---

## 3. Mapa completo de archivos del proyecto

| Archivo | Qué hace exactamente |
|---|---|
| `app/src/main/AndroidManifest.xml` | "Cédula" de la app para Android: declara el ícono, permisos mínimos (`NFC`, `VIBRATE`, `POST_NOTIFICATIONS`), `allowBackup=false`, pantalla vertical y filtros de intents NFC. |
| `app/src/main/java/com/nfcrts/app/NfcrtsApplication.kt` | Se ejecuta una sola vez al arrancar el proceso de la app; crea el canal de notificaciones de Android. |
| `app/src/main/java/com/nfcrts/app/MainActivity.kt` | Puerta de entrada visual y puente con el hardware del teléfono: activa `NfcAdapter.enableReaderMode`, escucha tags NFC, dispara vibraciones y pide permiso de notificaciones en Android 13+. |
| `app/src/main/java/com/nfcrts/app/config/FeatureConfig.kt` | Interruptores y constantes globales: `ENABLE_CSV_EXPORT = false`, `MIN_TAG_ID = 0`, `MAX_TAG_ID = 800`, `MAX_ROWS_PER_COLUMN = 6`, `CSV_FILENAME`. |
| `app/src/main/java/com/nfcrts/app/model/DomainModels.kt` | Moldes de datos en memoria (`ColumnSide`, `ColumnSlot`, `NfcScanPayload`, `ColumnReviewSummary`, `ScanOverlayState`, `LogLevel`, `LogCategory`). |
| `app/src/main/java/com/nfcrts/app/model/ScanQueueEngine.kt` | Reglas puras (sin dependencias de Android): inserción FIFO 1..6, bloqueo global de duplicados entre columnas y lector de texto para lista caliente. |
| `app/src/main/java/com/nfcrts/app/nfc/NfcTagParser.kt` | Lee tags `Ndef` (NTAG213/215) o respaldo `MifareUltralight`, decodifica `RTD_TEXT`, aplica límite de 2048 bytes y valida enteros `0–800`. |
| `app/src/main/java/com/nfcrts/app/data/local/Entities.kt` | Define las 6 tablas de SQLite (`batches`, `batch_entries`, `hot_numbers`, `number_notes`, `scheduled_reminders`, `app_logs`). |
| `app/src/main/java/com/nfcrts/app/data/local/Daos.kt` | Define las consultas SQL seguras (insertar, listar en tiempo real con `Flow`, borrar, actualizar) para cada tabla. |
| `app/src/main/java/com/nfcrts/app/data/local/AppPreferences.kt` | Preferencias privadas (`SharedPreferences`) que guardan el interruptor de exportación CSV en caliente (sin recompilar) y el número de sesión actual (`sessionId`). |
| `app/src/main/java/com/nfcrts/app/data/local/AppDatabase.kt` | Abre y mantiene una única instancia (*Singleton*) de `nfcrts_database.db` con Room (`v2`, con migración automática `MIGRATION_1_2`). |
| `app/src/main/java/com/nfcrts/app/data/csv/CsvExporter.kt` | Formatea filas RFC-4180 (UTF-8 con BOM), protege contra inyección de fórmulas Excel y escribe en `Descargas/NFCRTS/` usando `MediaStore.Downloads`. |
| `app/src/main/java/com/nfcrts/app/data/repository/NfcrtsRepository.kt` | Junta Room + `CsvExporter` + `ReminderScheduler` en operaciones de alto nivel como `dispatchColumnBatch()`. |
| `app/src/main/java/com/nfcrts/app/reminders/ReminderScheduler.kt` | Programa tareas diferidas con `WorkManager` y muestra la notificación cuando llega la hora (`ReminderWorker`). |
| `app/src/main/java/com/nfcrts/app/ui/viewmodel/MainViewModel.kt` | Mantiene el estado vivo de las 2 columnas, anti-rebote NFC de 800 ms, overlay grande, sanitizador de decimales y acciones de toda la UI. |
| `app/src/main/java/com/nfcrts/app/ui/theme/Theme.kt` | Paleta sobria (fondos gris oscuro `#181818`/`#222222`, texto blanco `#FFFFFF`, botón verde `#2E7D32`, botones grises `#424242`). |
| `app/src/main/java/com/nfcrts/app/ui/NfcrtsApp.kt` | Marco principal (`Scaffold`) con barra superior (`Scan`, `Lista`, `Logs`, `Config`), snackbars y montaje de los diálogos. |
| `app/src/main/java/com/nfcrts/app/ui/screens/MainScanScreen.kt` | Pantalla principal con las 2 columnas de 6×3, encabezados seleccionables, botones verdes/grises y el número gigante al escanear. |
| `app/src/main/java/com/nfcrts/app/ui/screens/Dialogs.kt` | Los 3 diálogos emergentes: `ColumnReviewDialog` (al dar *Siguiente*), `NotesDialog` (Notas) y `ReminderDialog` (Eventos). |
| `app/src/main/java/com/nfcrts/app/ui/screens/HotlistScreen.kt` | Pantalla secundaria para escribir/pegar/borrar números calientes y ver pendientes. |
| `app/src/main/java/com/nfcrts/app/ui/screens/LogsScreen.kt` | Visor de logs con filtros (`TODOS`, `ALERTA`, `WARN`, `INFO`). |
| `app/src/main/java/com/nfcrts/app/ui/screens/ConfigScreen.kt` | Muestra estado de configuración (`ENABLE_CSV_EXPORT`) e incluye el **Simulador de Escaneo NFC** para pruebas sin tag físico. |
| `docker/Dockerfile`, `docker-compose.yml`, `docker/build_release.sh` | Entorno aislado con JDK 17 + Android SDK 35 + Gradle para compilar y firmar el APK sin instalar Android Studio. |
| `app/src/test/java/com/nfcrts/app/*.kt` | 16 pruebas unitarias automáticas que verifican el parser NFC, la cola/duplicados y el exportador CSV. |

---

## 4. Cómo funciona la lectura NFC (NTAG213 / NTAG215) hasta el nivel de bytes

### 4.1. Dos caminos para recibir un tag en Android
1. **Con la app abierta (`enableReaderMode` en `MainActivity.onResume`):**
   - Le decimos a Android: *"Mientras esta pantalla esté visible, entrégame directamente cualquier tag NFC que toque la antena"*.
   - Activamos `FLAG_READER_NO_PLATFORM_SOUNDS`: esto silencia el "pip" ruidoso que suele hacer Android, dejando **únicamente la vibración limpia** que nuestra app dispara.
   - Configuramos `EXTRA_READER_PRESENCE_CHECK_DELAY = 400` ms para que la antena verifique con calma cuándo retiraste el tag.
   - Al salir o minimizar la app (`onPause`), llamamos a `disableReaderMode` para no consumir batería ni secuestrar el NFC de otras apps.
2. **Con la app cerrada (`Intent` en `AndroidManifest.xml`):**
   - Si tocas un tag con la app cerrada, Android puede abrir `MainActivity` enviando el tag dentro de `intent` (`EXTRA_TAG`).
   - `handleIntentIfTagPresent()` primero valida que `intent.action` sea realmente una acción NFC (seguridad) y luego despacha la lectura en `Dispatchers.IO` (hilo de fondo) para **nunca congelar la interfaz**.

### 4.2. ¿Qué hay adentro de un tag grabado con *NFC Tools*?
Cuando grabas el texto `"357"` en un NTAG213 o NTAG215 usando *NFC Tools*, el tag guarda un registro estándar llamado **NDEF `RTD_TEXT`**. En memoria, esos bytes se ven así:

```text
Byte 0 (status):  0x02  -> bit 7 = 0 (UTF-8), bits 0..5 = 2 (longitud del idioma)
Byte 1..2:        'e','s'  -> código de idioma ("es" o "en")
Byte 3..5:        '3','5','7' -> TU TEXTO REAL: "357"
```

Eso es exactamente lo que decodifica `NfcTagParser.decodeRtdTextPayload()`:
1. Verifica que el tamaño esté entre `1` y `2048` bytes (protección contra tags malformados).
2. Lee el bit 7 del byte 0 para saber si el texto viene en `UTF-8` o `UTF-16`.
3. Lee los 6 bits bajos (`statusByte and 0x3F`) para saltarse el código de idioma (`"es"`/`"en"`).
4. Convierte el resto a `String`, limpia espacios/bytes nulos (`\u0000`), y si en el futuro grabas varios campos separados por `|` (ej. `"357|extra"`), toma el primer segmento (`"357"`).
5. Comprueba que sea un número entero entre `0` y `800`.

### 4.3. Secuencia completa desde que acercas el tag hasta que vibra el teléfono

```mermaid
sequenceDiagram
    participant U as Usuario + Tag NFC
    participant A as MainActivity
    participant P as NfcTagParser
    participant VM as MainViewModel
    participant Q as ScanQueueEngine
    participant R as Room (SQLite)

    U->>A: Acerca tag NTAG213/215 (ej. "357")
    A->>P: readTag(tag) en hilo de fondo
    P-->>A: NfcParseResult.Success(id=357, uid="04:A1:...", tipo="NTAG215")
    A->>VM: onNfcTagScanned(payload) en hilo principal
    Note over VM: Filtro anti-rebote (800ms mismo UID fisico)
    VM->>Q: insertScannedId(columnaActiva, izq, der, 357)
    alt ID nuevo y hay espacio (1..6)
        Q-->>VM: Inserted(side, posicion, listasActualizadas)
        VM->>A: HapticSignal.SCAN_OK (vibracion corta 90ms)
        Note over VM: Muestra "357" gigante (blanco sobre gris oscuro)
        VM->>R: markHotNumberScannedIfListed(357) + addLog(INFO)
    else ID repetido en IZQ o DER
        Q-->>VM: DuplicateBlocked(ladoExistente, posExistente)
        VM->>A: HapticSignal.WARNING (vibracion doble)
        Note over VM: Muestra overlay "DUPLICADO" (NO inserta)
        VM->>R: addLog(WARN / DUPLICADO)
    else Columna llena (6/6)
        Q-->>VM: ColumnFull(side)
        VM->>A: HapticSignal.WARNING
        VM->>R: addLog(WARN / SCAN)
    end
```

---

## 5. El motor de cola y bloqueo de duplicados (`ScanQueueEngine`)

Cada columna (Izquierda y Derecha) es una lista **siempre de tamaño 6**, donde cada elemento es un `ColumnSlot`:

```kotlin
data class ColumnSlot(
    val position: Int,        // 1..6 (ubicación física real, NUNCA cambia)
    val nfcId: Int? = null,   // null si está vacío, o 0..800 si hay tag
    val manualValue: String = "", // decimal que escribe el usuario
    val futureField: String = "", // espacio 3 reservado para el futuro
    val tagUid: String? = null,
    val scannedAtMillis: Long? = null
)
```

### Reglas exactas de `ScanQueueEngine.insertScannedId(...)`

```mermaid
flowchart TD
    Start["Llega ID escaneado"] --> Range{"Esta entre 0 y 800?"}
    Range -- "No" --> Invalid["Retorna InvalidId"]
    Range -- "Si" --> CheckL{"Existe ya en IZQUIERDA?"}
    CheckL -- "Si" --> DupL["Retorna DuplicateBlocked (IZQ, pos)"]
    CheckL -- "No" --> CheckR{"Existe ya en DERECHA?"}
    CheckR -- "Si" --> DupR["Retorna DuplicateBlocked (DER, pos)"]
    CheckR -- "No" --> Free{"Hay hueco libre en columna activa?"}
    Free -- "No (6/6 llenos)" --> Full["Retorna ColumnFull"]
    Free -- "Si (primer hueco 1..6)" --> Put["Coloca ID en esa posicion exacta sin ordenar"]
    Put --> Done["Retorna Inserted"]
```

**Puntos clave para un aprendiz:**
- **No ordenamos por número:** si escaneas `500`, luego `12`, luego `799`, quedan en Posición 1=`500`, Posición 2=`12`, Posición 3=`799` porque esa posición representa el lugar físico real.
- **Un ID solo puede existir en un solo lugar:** aunque tengas activa la columna Derecha, si el ID `77` ya está en la Izquierda, se bloquea y se avisa exactamente en qué lado y posición está.
- **Si borras una fila intermedia (ej. Posición 2):** al escanear el próximo tag, `indexOfFirst { !it.isOccupied }` encuentra el hueco de la Posición 2 y lo vuelve a llenar sin desordenar las demás ubicaciones físicas.

---

## 6. Pantallas, estado inmutable y navegación (Jetpack Compose)

En **Jetpack Compose** no se modifican cajas de texto manualmente como en programación clásica (`caja1.text = "50"`). En su lugar existe una sola "foto" del estado llamada `MainUiState` dentro de `MainViewModel`:

- Cuando ocurre algo (escaneo, tecla presionada, abrir diálogo), el `ViewModel` crea una **copia nueva** del estado con `_uiState.update { it.copy(...) }`.
- Compose compara la foto vieja con la nueva y **redibuja solo los pedacitos que cambiaron** (a esto se le llama **recomposición**).

```mermaid
stateDiagram-v2
    [*] --> MainScan: Inicio de app
    MainScan --> Hotlist: Boton "Lista"
    MainScan --> Logs: Boton "Logs"
    MainScan --> Config: Boton "Config"

    Hotlist --> MainScan: Boton "Scan"
    Logs --> MainScan: Boton "Scan"
    Config --> MainScan: Boton "Scan" o "Simular"

    MainScan --> ReviewDialog: Boton verde "Siguiente"
    ReviewDialog --> MainScan: "Volver" o "Confirmar y Siguiente"

    MainScan --> NotesDialog: Boton gris "Notas" o tocar ID
    NotesDialog --> MainScan: "Cerrar"

    MainScan --> ReminderDialog: Boton gris "Eventos" o tocar ID
    ReminderDialog --> MainScan: "Cerrar"
```

### Detalles pequeños que evitan problemas reales en el celular
1. **Sanitizador de decimales (`sanitizeDecimalInput` en `MainViewModel.kt`):**
   - Solo deja escribir dígitos, un único separador decimal (`.` o `,`) y un `-` opcional al inicio.
   - Al convertir a número (`ColumnSlot.parsedManualDouble()`), convierte la coma `,` en punto `.` para que funcione igual en teclados en español o inglés.
   - Si el usuario deja solo `"."`, `","` o `"-"` sin números, `hasValidManualNumber` devuelve `false` y el sistema lo trata como campo vacío/inválido (evita guardar basura silenciosa).
2. **`windowSoftInputMode="adjustPan"` en `AndroidManifest.xml`:**
   - Cuando se abre el teclado numérico, Android desplaza suavemente la vista hacia arriba en vez de encoger y aplastar las 6 filas y los 3 botones.
3. **Paleta sobria (texto blanco sobre gris oscuro):**
   - Al escanear no hay luces ni colores distractores: aparece el número gigante en blanco sobre gris oscuro + vibración. Toda la información extra de números calientes aparece **al terminar la columna**, dentro de `ColumnReviewDialog`.

---

## 7. Qué pasa paso a paso cuando presionas el botón verde "Siguiente"

Este es el flujo más importante de la app porque une revisión, alertas, números calientes, base de datos y CSV:

```mermaid
sequenceDiagram
    participant U as Usuario
    participant UI as MainScanScreen / Dialogs
    participant VM as MainViewModel
    participant Repo as NfcrtsRepository
    participant DB as Room (SQLite)
    participant CSV as CsvExporter

    U->>UI: Pulsa boton verde "Siguiente" (ej. IZQUIERDA)
    UI->>VM: requestColumnNext(LEFT)
    VM->>DB: Consulta lista caliente y notas de los IDs en columna
    Note over VM: Detecta posiciones sin decimal valido (hasValidManualNumber == false)
    VM-->>UI: Abre ColumnReviewDialog con aviso de vacios + info de calientes
    alt Usuario decide corregir
        U->>UI: Pulsa "Volver"
        UI->>VM: dismissReviewDialog()
    else Usuario confirma continuar
        U->>UI: Pulsa "Confirmar y Siguiente"
        UI->>VM: confirmColumnNext()
        VM->>Repo: dispatchColumnBatch(LEFT, slots, inicioColumna)
        Repo->>DB: Inserta BatchEntity (pairIndex = tandas previas de LEFT + 1)
        Repo->>DB: Inserta BatchEntryEntity (posiciones 1..6 con decimales y flag caliente)
        opt Hay campos manuales vacios o invalidos
            Repo->>DB: Inserta AppLogEntity (nivel = ALERTA, categoria = VACIO)
        end
        opt Hay numeros calientes en esta columna
            Repo->>DB: Inserta AppLogEntity (nivel = ALERTA, categoria = CALIENTE)
        end
        Repo->>DB: Inserta AppLogEntity (nivel = INFO, categoria = TANDA)
        Repo->>CSV: exportBatchIfEnabled(payload)
        alt FeatureConfig.ENABLE_CSV_EXPORT == true
            CSV-->>Repo: Exported("Descargas/NFCRTS/nfcrts_registros.csv")
            Repo->>DB: markCsvExported(batchId, true) + log INFO
        else ENABLE_CSV_EXPORT == false (actual)
            CSV-->>Repo: DisabledByConfig
        end
        Repo-->>VM: DispatchBatchOutcome
        VM-->>UI: Vacia los 6 espacios de IZQUIERDA y muestra confirmacion
    end
```

---

## 8. Base de datos local (Room / SQLite)

**SQLite** es una base de datos real que vive dentro de un único archivo en la memoria privada de tu app (`nfcrts_database.db`). **Room** es la librería oficial de Google que nos deja usar SQLite con clases Kotlin normales sin escribir código repetitivo ni arriesgarnos a errores de sintaxis SQL en tiempo de ejecución (Room verifica todas las consultas **mientras compila**!).

```mermaid
erDiagram
    batches ||--o{ batch_entries : "contiene 0..6 filas"
    batches {
        Long id PK
        Int pairIndex "Tanda #1 IZQ empareja con Tanda #1 DER"
        String side "IZQUIERDA o DERECHA"
        Long createdAtMillis
        Int entryCount
        Int emptyManualCount
        Boolean csvExported
    }
    batch_entries {
        Long id PK
        Long batchId FK
        String side
        Int position "Ubicacion fisica 1..6"
        Int nfcId "0..800"
        Double manualValue "Nullable si quedo vacio"
        String manualValueRaw
        String futureField
        Boolean wasHotNumber
        String tagUid
        Long scannedAtMillis
    }
    hot_numbers {
        Int nfcId PK "0..800"
        Long addedAtMillis
        Boolean scannedInSession
        Long lastScannedAtMillis
    }
    number_notes {
        Long id PK
        Int nfcId
        String content
        Long createdAtMillis
    }
    scheduled_reminders {
        Long id PK
        Int nfcId
        String title
        String message
        Long scheduledAtMillis
        String workRequestId "UUID de WorkManager"
        Long createdAtMillis
        Boolean completed
    }
    app_logs {
        Long id PK
        Long timestampMillis
        String level "INFO, WARN o ALERTA"
        String category "SCAN, DUPLICADO, VACIO, CALIENTE..."
        Int nfcId "Nullable"
        Long batchId "Nullable"
        String side "Nullable"
        String message
    }
```

### ¿Cómo funciona el emparejamiento de columnas (`pairIndex`)?
- Cada vez que despachas la columna **Izquierda**, su `pairIndex` cuenta `1, 2, 3...`.
- Cada vez que despachas la columna **Derecha**, su `pairIndex` también cuenta `1, 2, 3...`.
- Así, en el CSV y en la base de datos puedes filtrar fácilmente la pareja `par_tanda = 1` y comparar `lado = IZQUIERDA` frente a `lado = DERECHA`, incluso si no las presionaste al mismo tiempo.

---

## 9. Exportación CSV de sesión completa en Descargas y protección contra fórmulas

### 9.1. El interruptor en caliente (`Config` + `AppPreferences.kt`)
El valor inicial viene de `FeatureConfig.ENABLE_CSV_EXPORT = false`, pero en `v1.1.0-exp` puedes prenderlo o apagarlo **directo desde la pestaña `Config`** mediante un `Switch` guardado en `AppPreferences.kt`, sin necesidad de recompilar el APK.

### 9.2. Diferencia entre `Siguiente` y `Exportar`
- **Botón verde `Siguiente`:** guarda únicamente la tanda actual de 6 de esa columna dentro de la `sessionId` activa y vacía la columna para continuar escaneando.
- **Botón gris pequeño `Exportar`:** reúne **todas las parejas de columnas acumuladas en la sesión** (más lo que aún esté lleno en pantalla en Izquierda/Derecha — por ejemplo, 3 veces *Siguiente* + la 4.ª tanda actual = **4 parejas completas** ordenadas por `par_tanda 1..4`, `IZQUIERDA` y `DERECHA`) y genera **un solo CSV con fecha y hora**: `Descargas/NFCRTS/CSV_Final_YYYY-MM-DD_HH-mm-ss.csv`.
- Al confirmar te deja elegir entre **"Exportar y empezar nueva sesión"** (incrementa `sessionId` y limpia pantalla) o **"Exportar y mantener sesión actual"**.

### 9.3. Las 16 columnas del CSV
`fecha_hora`, `sesion`, `par_tanda`, `id_tanda`, `lado`, `posicion_fisica`, `id_nfc`, `Litros Leche`, `campo_futuro`, `es_numero_caliente`, `calientes_asignados`, `calientes_pendientes`, `calientes_no_en_columna`, `notas_id`, `logs_individuales`, `logs_generales_alertas`.

### 9.4. ¿Cómo guarda en "Descargas" sin pedir permisos peligrosos?
En Android 10–15 usa **`MediaStore.Downloads`**: crea el archivo nuevo con nombre fechado dentro de `Download/NFCRTS/`, escribe el **BOM UTF-8** (`0xEF 0xBB 0xBF` para que Excel muestre tildes y `ñ`), el encabezado y todas las filas de la sesión.

### 9.5. Protección contra inyección de fórmulas en Excel
- `escapeCsvText()` revisa todas las celdas de texto libre (`campo_futuro`, `notas_id`, `logs`): si empiezan con `=`, `+`, `-`, `@`, `\t` o `\r`, antepone un apóstrofe (`'`) para que Excel lo trate como texto inofensivo.
- En cambio, `Litros Leche` usa `escapeCsv()` normal porque un número como `9,0` o `-3,25` sí es un decimal válido (y al llevar coma decimal queda entrecomillado según RFC-4180).

---

## 10. Notificaciones y eventos agendados (`WorkManager`)

Cuando pulsas el botón gris **Eventos** y agendas un recordatorio en `X` minutos:
1. `ReminderScheduler.scheduleReminder()` crea un `OneTimeWorkRequest` de **WorkManager** con `setInitialDelay(X, TimeUnit.MINUTES)` y le pasa `nfcId`, `title` y `message`.
2. Guardamos el `UUID` de esa tarea en la tabla `scheduled_reminders` para que puedas verla en pantalla o cancelarla si te arrepientes (`WorkManager.cancelWorkById`).
3. Cuando pasa el tiempo (aunque hayas cerrado la app o reiniciado el celular), Android despierta a `ReminderWorker.doWork()`.
4. `ReminderWorker` verifica si Android 13+ tiene permiso `POST_NOTIFICATIONS`, muestra la notificación de alta prioridad y marca el recordatorio como `completed = true` en SQLite.

---

## 11. Seguridad y permisos: por qué la app está endurecida

| Decisión de seguridad | Qué protege |
|---|---|
| **Sin `INTERNET`** | Imposibilidad física a nivel de sistema operativo de que la app envíe datos a ningún servidor. |
| **`allowBackup="false"`** | Impide que Android suba `nfcrts_database.db` a copias de seguridad en la nube o por `adb backup`. |
| **Eliminación de `FOREGROUND_SERVICE` y `ACCESS_NETWORK_STATE`** | `WorkManager` los añade por defecto; los quitamos con `tools:node="remove"` aplicando el principio de mínimo privilegio. |
| **`isDebuggable = false` en `release`** | Impide adjuntar depuradores externos para leer la memoria o archivos privados de la app. |
| **Firma RSA 2048 (`keystore/nfcrts-release.jks`)** | Garantiza integridad criptográfica del APK (si alguien alterara 1 solo byte del APK, Android rechaza instalarlo). Además `keystore/` está en `.gitignore` para nunca subir contraseñas ni llaves. |
| **Validación estricta de `Intent` y tamaño NFC (`<= 2048 B`)** | Evita que apps externas o tags maliciosos/gigantes inyecten basura o congelen el lector. |

---

## 12. Cómo funciona la compilación dentro de Docker

En vez de instalar Android Studio (varios GB) en tu Windows, metimos el compilador dentro de un contenedor Linux limpio (`nfcrts-android-builder:latest`). Así viaja tu código hasta convertirse en un `.apk` instalable:

```mermaid
flowchart LR
    Src["Codigo .kt + .xml + Iconos PNG"] --> KSP["KSP (Genera codigo SQL de Room)"]
    KSP --> Kotlinc["Compilador Kotlin + Compose (Bytecode .class)"]
    Kotlinc --> D8["D8 / Dexer (Convierte a bytecode Android .dex)"]
    Src --> AAPT["aapt2 (Empaqueta XML, iconos y recursos)"]
    D8 --> Pack["Empaquetador Gradle + Lint Vital"]
    AAPT --> Pack
    Pack --> Sign["apksigner (Firma RSA v2 con keystore privado)"]
    Sign --> APK["app/build/outputs/apk/release/app-release.apk"]
```

- **¿Por qué usamos un volumen llamado `nfcrts-gradle-cache` en `docker-compose.yml`?**
  Porque las librerías de Android (Compose, Room, WorkManager) pesan cientos de MB. Guardándolas en ese volumen de Docker, solo se descargan la primera vez y las siguientes compilaciones son mucho más rápidas.
- **¿Por qué `docker/build_release.sh` ejecuta tests y release por separado con `--max-workers=2`?**
  Para evitar que compilar `debug` y `release` al mismo tiempo sature la memoria RAM asignada al contenedor Docker.

---

## 13. Pruebas automáticas (Unit Tests)

En `app/src/test/java/com/nfcrts/app/` hay **16 pruebas unitarias** que corren en segundos en la JVM (sin necesidad de celular):

1. **`NfcTagParserTest.kt` (5 pruebas):**
   - Bordes `0`, `425`, `800`.
   - Formato futuro con separadores (`"123|extra_info|v2"`) y limpieza de bytes nulos (`\u0000`).
   - Rechazo de `-1`, `801`, texto no numérico y cadenas vacías.
   - Decodificación exacta de bytes `RTD_TEXT` tal como los graba *NFC Tools*.
   - Protección contra payloads corruptos o mayores a `2048` bytes.
2. **`ScanQueueEngineTest.kt` (6 pruebas):**
   - Inserción FIFO estricta sin ordenar (`500, 12, 799, 0` conserva ese orden exacto).
   - Bloqueo de duplicado en la misma columna **y** en la columna opuesta.
   - Reutilización del primer hueco libre al borrar una posición intermedia.
   - Rechazo cuando una columna llega a `6/6` y rechazo de IDs fuera de rango.
   - Validación de decimales (`""`, `"."`, `","`, `"-"` son inválidos; `"0"`, `"12,5"`, `"-3.25"` son válidos).
   - Lectura de lista caliente con comas, espacios, puntos y coma y saltos de línea.
3. **`CsvExporterTest.kt` (5 pruebas):**
   - Confirma que `FeatureConfig.ENABLE_CSV_EXPORT` arranca en `false`.
   - Verifica las 15 columnas tabulares con `IZQUIERDA`/`DERECHA`, `par_tanda`, calientes, notas y logs.
   - Verifica que una tanda vacía (0 tags) igual genere 1 fila de trazabilidad con las 15 columnas alineadas.
   - Verifica escape RFC-4180 (comas, comillas dobles, saltos de línea).
   - Verifica bloqueo de inyección de fórmulas (`=`, `+`, `-`, `@`) en celdas de texto.

---

## 14. Mini-recetario para cuando quieras modificar o expandir el proyecto

### 1. Activar la exportación real del CSV a Descargas
1. Abre `app/src/main/java/com/nfcrts/app/config/FeatureConfig.kt`.
2. Cambia `const val ENABLE_CSV_EXPORT: Boolean = false` a `true`.
3. Recompila con:
   ```powershell
   docker compose run --rm android-build bash docker/build_release.sh
   ```
4. Instala el nuevo `app/build/outputs/apk/release/app-release.apk`.

### 2. Cambiar el rango de IDs (ej. de `0–800` a `0–1500`) o el número de filas
Solo cambias las constantes `MAX_TAG_ID` o `MAX_ROWS_PER_COLUMN` en `FeatureConfig.kt`; tanto el parser NFC como la cola y la lista caliente leen esas mismas constantes automáticamente.

### 3. Darle una función real al tercer espacio ("Extra" / `futureField`)
Ese campo ya viaja conectado de punta a punta:
- Se edita en `MainScanScreen.kt` → se guarda en `ColumnSlot.futureField` → se persiste en `BatchEntryEntity.futureField` (Room) → se exporta en la columna `campo_futuro` del CSV.
- Solo tendrás que cambiar su etiqueta en `MainScanScreen.kt` y, si quieres, agregar validaciones en `MainViewModel.updateFutureField()`.

### 4. Agregar grabación de tags NFC en el futuro
- Ya existe la bandera `FeatureConfig.ENABLE_NFC_TAG_WRITING = false`.
- El lugar limpio para agregar el escritor es una nueva función `writeIdToTag(tag: Tag, id: Int)` dentro de `NfcTagParser.kt` (usando `Ndef.writeNdefMessage(NdefMessage(NdefRecord.createTextRecord("es", id.toString())))`), sin tener que tocar ni la base de datos ni la cola.
