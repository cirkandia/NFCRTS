package com.nfcrts.app.nfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.MifareUltralight
import android.nfc.tech.Ndef
import com.nfcrts.app.config.FeatureConfig
import com.nfcrts.app.model.NfcScanPayload
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

sealed class NfcParseResult {
    data class Success(val payload: NfcScanPayload) : NfcParseResult()
    data class Error(val reason: String, val uidHex: String = "") : NfcParseResult()
}

/**
 * Lector y decodificador de tags NFC NTAG213 / NTAG215.
 * Diseñado para leer registros NDEF de texto (ej. grabados con NFC Tools),
 * dejando la estructura preparada para aprovechar más páginas de memoria en el futuro.
 */
object NfcTagParser {

    /**
     * Límite defensivo de bytes por registro NDEF (NTAG213 <= 144B, NTAG215 <= 504B).
     */
    const val MAX_RECORD_PAYLOAD_BYTES: Int = 2048

    fun readTag(tag: Tag): NfcParseResult {
        val uidHex = tag.id?.joinToString(":") { "%02X".format(it) }.orEmpty()
        val ndef = Ndef.get(tag)

        if (ndef != null) {
            return try {
                ndef.connect()
                val tagType = detectNtagType(ndef.maxSize, tag)
                val message: NdefMessage? = ndef.ndefMessage ?: ndef.cachedNdefMessage
                if (message == null || message.records.isEmpty()) {
                    NfcParseResult.Error("Tag vacío (sin registros NDEF)", uidHex)
                } else {
                    parseNdefMessage(message, uidHex, tagType)
                }
            } catch (e: Exception) {
                NfcParseResult.Error("Error leyendo NDEF: ${e.message ?: "desconocido"}", uidHex)
            } finally {
                runCatching { ndef.close() }
            }
        }

        // Respaldo si el tag no tiene formato NDEF pero soporta MifareUltralight (NTAG213/215)
        val ultralight = MifareUltralight.get(tag)
        if (ultralight != null) {
            return try {
                ultralight.connect()
                // Páginas 4..7 son inicio de memoria de usuario en NTAG213/215
                val bytes = ultralight.readPages(4)
                val raw = bytes.toString(StandardCharsets.UTF_8).trim('\u0000', ' ', '\n', '\r', '\t')
                val parsed = parseIdFromText(raw)
                parsed.fold(
                    onSuccess = { id ->
                        NfcParseResult.Success(
                            NfcScanPayload(
                                nfcId = id,
                                rawText = raw.trim(),
                                uidHex = uidHex,
                                tagType = "NTAG/Ultralight"
                            )
                        )
                    },
                    onFailure = { err ->
                        NfcParseResult.Error(err.message ?: "Tag sin ID válido", uidHex)
                    }
                )
            } catch (e: Exception) {
                NfcParseResult.Error("Error leyendo memoria cruda: ${e.message ?: "desconocido"}", uidHex)
            } finally {
                runCatching { ultralight.close() }
            }
        }

        return NfcParseResult.Error("Tecnología NFC no compatible con NDEF/NTAG", uidHex)
    }

    private fun detectNtagType(maxSize: Int, tag: Tag): String {
        return when {
            maxSize in 120..160 -> "NTAG213"
            maxSize in 460..540 -> "NTAG215"
            maxSize > 540 -> "NTAG216/Otro"
            tag.techList.any { it.contains("MifareUltralight") } -> "NTAG"
            else -> "NDEF"
        }
    }

    private fun parseNdefMessage(
        message: NdefMessage,
        uidHex: String,
        tagType: String
    ): NfcParseResult {
        var firstError: String? = null
        for (record in message.records) {
            val extractedText = extractTextFromRecord(record)
            if (extractedText != null) {
                val parsed = parseIdFromText(extractedText)
                if (parsed.isSuccess) {
                    return NfcParseResult.Success(
                        NfcScanPayload(
                            nfcId = parsed.getOrThrow(),
                            rawText = extractedText,
                            uidHex = uidHex,
                            tagType = tagType
                        )
                    )
                } else if (firstError == null) {
                    firstError = parsed.exceptionOrNull()?.message ?: "Número fuera de rango"
                }
            }
        }
        return NfcParseResult.Error(
            firstError ?: "No se encontró texto con número (0-800) en el tag",
            uidHex
        )
    }

    private fun extractTextFromRecord(record: NdefRecord): String? {
        val payload = record.payload ?: return null
        if (payload.isEmpty() || payload.size > MAX_RECORD_PAYLOAD_BYTES) return null

        // Registro estándar RTD_TEXT (usado por NFC Tools al grabar Texto)
        if (record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_TEXT)) {
            return decodeRtdTextPayload(payload)
        }

        // Registro MIME text/plain o texto plano genérico
        val mime = runCatching { String(record.type, StandardCharsets.US_ASCII) }.getOrDefault("")
        if (record.tnf == NdefRecord.TNF_MIME_MEDIA && mime.startsWith("text/")) {
            return String(payload, StandardCharsets.UTF_8).trim()
        }

        return null
    }

    /**
     * Decodifica el formato estándar NDEF RTD_TEXT (status byte + código idioma + texto).
     */
    fun decodeRtdTextPayload(payload: ByteArray): String? {
        if (payload.isEmpty() || payload.size > MAX_RECORD_PAYLOAD_BYTES) return null
        val statusByte = payload[0].toInt()
        val isUtf16 = (statusByte and 0x80) != 0
        val langCodeLen = statusByte and 0x3F
        if (1 + langCodeLen > payload.size) return null
        val charset: Charset = if (isUtf16) StandardCharsets.UTF_16 else StandardCharsets.UTF_8
        return String(payload, 1 + langCodeLen, payload.size - 1 - langCodeLen, charset).trim()
    }

    /**
     * Extrae y valida un número entero en el rango 0..800 a partir del texto del tag.
     * Soporta texto limpio ("245") o futuros formatos con separadores ("245|extra").
     */
    fun parseIdFromText(rawText: String): Result<Int> {
        val cleaned = rawText.replace("\u0000", "").trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Contenido del tag vacío"))
        }

        // Si en el futuro el tag guarda más campos separados por '|' o ';' o salto de línea,
        // el primer segmento representa el ID principal.
        val primaryToken = cleaned.split("|", ";", ",", "\n", "\r").first().trim()
        val safeTokenForLog = primaryToken.filter { !it.isISOControl() }.take(32)
        val number = primaryToken.toIntOrNull()
            ?: return Result.failure(
                IllegalArgumentException("Texto inválido en tag: \"$safeTokenForLog\" (se esperaba 0-${FeatureConfig.MAX_TAG_ID})")
            )

        if (number !in FeatureConfig.MIN_TAG_ID..FeatureConfig.MAX_TAG_ID) {
            return Result.failure(
                IllegalArgumentException("ID $number fuera de rango (${FeatureConfig.MIN_TAG_ID}-${FeatureConfig.MAX_TAG_ID})")
            )
        }

        return Result.success(number)
    }
}
