package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max

private const val TAG = "PetCardScanner"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_SIDE_PX = 1600

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ScannedPetCard(
    val isPetCard: Boolean,
    val petSpecies: String,
    val rarity: String,
    val nickname: String,
    val currentWeightKg: Double?,
    val currentAge: Int?,
    val expText: String,
    val hungerText: String,
    val mutationName: String,
    val mutationNote: String,
    val passiveSummary: String,
    val confidenceNote: String
)

class PetCardScanner {

    private val cardSchema = Schema.obj(
        properties = mapOf(
            "isPetCard" to Schema.boolean(
                description = "True jika gambar menampilkan kartu/status pet dari game Grow a Garden."
            ),
            "petSpecies" to Schema.string(
                description = "Nama spesies pet tanpa tag rarity, contoh: Glacier Turtle."
            ),
            "rarity" to Schema.string(
                description = "Rarity pet di dalam tanda kurung siku jika ada, contoh: Divine, Mythical, Legendary."
            ),
            "nickname" to Schema.string(
                description = "Nama panggilan pet di kotak gambar pet, contoh: Zyra."
            ),
            "currentWeightKg" to Schema.double(
                description = "Angka berat pet saat ini dalam kilogram (Weight), contoh: 18.36.",
                nullable = true
            ),
            "currentAge" to Schema.integer(
                description = "Angka umur pet saat ini (Age), contoh: 50.",
                nullable = true
            ),
            "expText" to Schema.string(
                description = "Teks bar EXP jika terbaca, contoh: 48003.49 / 54069 EXP."
            ),
            "hungerText" to Schema.string(
                description = "Teks bar Hunger jika terbaca, contoh: 364717.87 / 400000 HGR."
            ),
            "mutationName" to Schema.string(
                description = "Nama mutasi atau efek spesial berwarna di deskripsi pet, contoh: HIERO VENOM."
            ),
            "mutationNote" to Schema.string(
                description = "Ringkasan singkat efek mutasi dalam bahasa Indonesia."
            ),
            "passiveSummary" to Schema.string(
                description = "Ringkasan singkat kemampuan pasif pet dalam bahasa Indonesia."
            ),
            "confidenceNote" to Schema.string(
                description = "Catatan singkat keterbacaan foto dalam bahasa Indonesia, misalnya jika miring/silau/buram."
            )
        ),
        optionalProperties = listOf(
            "rarity",
            "nickname",
            "currentWeightKg",
            "currentAge",
            "expText",
            "hungerText",
            "mutationName",
            "mutationNote",
            "passiveSummary",
            "confidenceNote"
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = cardSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzePetPhoto(context: Context, imageUri: Uri): ScannedPetCard {
        val bitmap = withContext(Dispatchers.IO) {
            decodeAndScaleBitmap(context, imageUri)
        } ?: throw IllegalStateException("Foto tidak dapat dibuka. Coba pilih gambar lain.")

        val promptText = """
            Baca kartu statistik pet dari game Roblox "Grow a Garden" pada foto ini (foto bisa miring, agak buram, atau dipotret dari layar monitor).
            Ekstrak secara teliti:
            - petSpecies: nama spesies pet di judul atas (tanpa [Rarity])
            - rarity: teks di dalam [ ] di sebelah nama spesies (misal Divine)
            - nickname: nama panggilan di area gambar pet (misal Zyra)
            - currentWeightKg: angka desimal setelah "Weight:" dalam KG (pastikan titik desimal terbaca tepat, misal 18.36)
            - currentAge: bilangan bulat setelah "Age:" (misal 50)
            - expText: teks lengkap di bar EXP hijau/biru
            - hungerText: teks lengkap di bar Hunger kuning/merah muda
            - mutationName: nama mutasi huruf besar atau berwarna jika tertera (misal HIERO VENOM), kosongkan jika tidak ada
            - mutationNote: penjelasan singkat efek mutasi dalam bahasa Indonesia (kosongkan jika tidak ada)
            - passiveSummary: ringkasan singkat kemampuan pasif pet dalam bahasa Indonesia
            - confidenceNote: catatan singkat kejelasan angka Weight & Age dalam bahasa Indonesia (misal "Angka terbaca jelas" atau "Layar agak silau, mohon cek ulang angka desimal Weight").
            Jika gambar bukan kartu pet Grow a Garden, set isPetCard = false dan isi confidenceNote.
        """.trimIndent()

        val promptContent = content {
            image(bitmap)
            text(promptText)
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Model AI mengembalikan respons kosong. Silakan coba lagi.")
        }

        val json = JSONObject(jsonString)
        val weightVal = if (json.has("currentWeightKg") && !json.isNull("currentWeightKg")) {
            json.optDouble("currentWeightKg").takeIf { it.isFinite() && it > 0.0 }
        } else {
            null
        }
        val ageVal = if (json.has("currentAge") && !json.isNull("currentAge")) {
            json.optInt("currentAge").takeIf { it in 0..500 }
        } else {
            null
        }

        return ScannedPetCard(
            isPetCard = json.optBoolean("isPetCard", true),
            petSpecies = json.optString("petSpecies", "").trim(),
            rarity = json.optString("rarity", "").trim(),
            nickname = json.optString("nickname", "").trim(),
            currentWeightKg = weightVal,
            currentAge = ageVal,
            expText = json.optString("expText", "").trim(),
            hungerText = json.optString("hungerText", "").trim(),
            mutationName = json.optString("mutationName", "").trim(),
            mutationNote = json.optString("mutationNote", "").trim(),
            passiveSummary = json.optString("passiveSummary", "").trim(),
            confidenceNote = json.optString("confidenceNote", "").trim()
        )
    }

    private fun decodeAndScaleBitmap(context: Context, uri: Uri): Bitmap? {
        val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val maxDim = max(info.size.width, info.size.height)
                if (maxDim > MAX_IMAGE_SIDE_PX) {
                    val sample = (maxDim.toFloat() / MAX_IMAGE_SIDE_PX).toInt().coerceAtLeast(1)
                    decoder.setTargetSampleSize(sample)
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var inSample = 1
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            while (maxDim / inSample > MAX_IMAGE_SIDE_PX * 2) {
                inSample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotation = readLegacyExifRotation(context, uri)
            if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else {
                decoded
            }
        }

        val width = rawBitmap.width
        val height = rawBitmap.height
        val maxSide = max(width, height)
        return if (maxSide > MAX_IMAGE_SIDE_PX) {
            val scale = MAX_IMAGE_SIDE_PX.toFloat() / maxSide.toFloat()
            val targetW = (width * scale).toInt().coerceAtLeast(1)
            val targetH = (height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
        } else {
            rawBitmap
        }
    }

    private fun readLegacyExifRotation(context: Context, uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                when (exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }
}
