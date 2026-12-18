package com.nfcrts.app.config

/**
 * Configuración centralizada de banderas (feature flags) y constantes de NFCRTS.
 */
object FeatureConfig {
    /**
     * Controla la escritura automática al archivo CSV al presionar "Siguiente".
     * Desactivado por defecto según especificación; cambiar a `true` para habilitar.
     */
    const val ENABLE_CSV_EXPORT: Boolean = false

    /**
     * Reservado para futura escritura directa de tags NTAG213/215 desde la app.
     * Actualmente la grabación de tags se realiza manualmente con NFC Tools.
     */
    const val ENABLE_NFC_TAG_WRITING: Boolean = false

    /**
     * Rango válido de identificadores leídos desde el tag NFC.
     */
    const val MIN_TAG_ID: Int = 0
    const val MAX_TAG_ID: Int = 800

    /**
     * Cantidad máxima de ubicaciones físicas por columna (cola estricta 1..6).
     */
    const val MAX_ROWS_PER_COLUMN: Int = 6

    /**
     * Nombre del archivo CSV de salida cuando ENABLE_CSV_EXPORT = true.
     */
    const val CSV_FILENAME: String = "nfcrts_registros.csv"
}
