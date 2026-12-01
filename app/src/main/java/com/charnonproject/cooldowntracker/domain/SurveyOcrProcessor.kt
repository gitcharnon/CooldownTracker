package com.charnonproject.cooldowntracker.domain

/**
 * Project: CooldownTracker
 * File: SurveyOcrProcessor
 * Description: [...]
 * Created by lakec on 11/26/2026 at 10:40 AM
 * Update Logs:
 */

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrCounterResult(
    val peopleCount: Int?,
    val vehicleCount: Int?,
    val rawDetectedTokens: List<String> = emptyList()
) {
    val hasAnyValue: Boolean get() = peopleCount != null || vehicleCount != null
}

data class OcrTextToken(
    val text: String,
    val left: Int,
    val top: Int,
    val height: Int
)

class SurveyOcrProcessor(
    private val context: Context
) {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /**
     * อ่านตัวเลขจาก Bitmap (ใช้กับ Screen Capture บนแท็บเล็ต หรือภาพจากกล้อง)
     * หาก cropTopBand = true จะตัดเฉพาะแถบบน 28% ของจอเพื่อความแม่นยำและเร็วสูงสุด
     */
    suspend fun extractFromBitmap(
        bitmap: Bitmap,
        cropTopBand: Boolean = true
    ): Result<OcrCounterResult> = withContext(Dispatchers.Default) {
        runCatching {
            val targetBitmap = if (cropTopBand && bitmap.height > 200) {
                val roiHeight = (bitmap.height * 0.28f).toInt().coerceAtLeast(120)
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, roiHeight)
            } else {
                bitmap
            }
            val inputImage = InputImage.fromBitmap(targetBitmap, 0)
            val visionText = recognizeText(inputImage)
            parseCounterNumbers(visionText)
        }
    }

    /**
     * อ่านตัวเลขจากไฟล์รูปภาพ Uri (ใช้กับรูปถ่ายจากกล้องมือถือ หรือรูปแคปจอจากแกลเลอรี)
     */
    suspend fun extractFromUri(uri: Uri): Result<OcrCounterResult> = withContext(Dispatchers.IO) {
        runCatching {
            val inputImage = InputImage.fromFilePath(context, uri)
            val visionText = recognizeText(inputImage)
            parseCounterNumbers(visionText)
        }
    }

    private suspend fun recognizeText(image: InputImage): Text =
        suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }

    private fun parseCounterNumbers(visionText: Text): OcrCounterResult {
        val tokens = buildList {
            for (block in visionText.textBlocks) {
                for (line in block.lines) {
                    for (element in line.elements) {
                        val box = element.boundingBox ?: continue
                        add(
                            OcrTextToken(
                                text = element.text.trim(),
                                left = box.left,
                                top = box.top,
                                height = box.height().coerceAtLeast(1)
                            )
                        )
                    }
                }
            }
        }
        val result = parseTokens(tokens)
        Timber.d("OCR parsed: people=${result.peopleCount}, vehicle=${result.vehicleCount}, tokens=${result.rawDetectedTokens}")
        return result
    }

    companion object {
        /**
         * คัดแยกตัวเลขยอดรวม 2 ช่อง (ซ้าย = คนผ่าน, ขวา = รถผ่าน)
         * 1. ให้ความสำคัญสูงสุดกับตัวเลข 5 หลักติดกัน (เช่น 00001, 00081) เรียงจากซ้ายไปขวา
         * 2. ถ้าไม่ครบ 2 ตัว ให้สำรองหาตัวเลขล้วน 1–6 หลักที่อยู่ระดับบรรทัดเดียวกัน
         */
        internal fun parseTokens(tokens: List<OcrTextToken>): OcrCounterResult {
            data class DigitCandidate(
                val value: Int,
                val normalizedText: String,
                val left: Int,
                val top: Int,
                val height: Int
            )

            val candidates = mutableListOf<DigitCandidate>()

            for (token in tokens) {
                val raw = token.text.trim()
                // ข้ามคำที่มีขีดกลาง/โคลอน เช่น เวลา "23:53" หรือรหัสไซต์ "ONBG-26-142-0768"
                if (raw.contains(":") || raw.contains("-") || raw.contains("/")) continue

                // แก้อักขระที่ OCR มักจำสลับเฉพาะในโทเคนที่ส่วนใหญ่เป็นตัวเลข
                val normalized = raw
                    .replace('O', '0')
                    .replace('o', '0')
                    .replace('I', '1')
                    .replace('l', '1')

                if (normalized.matches(Regex("^\\d{1,6}$"))) {
                    val intVal = normalized.toIntOrNull() ?: continue
                    candidates.add(
                        DigitCandidate(
                            value = intVal,
                            normalizedText = normalized,
                            left = token.left,
                            top = token.top,
                            height = token.height.coerceAtLeast(1)
                        )
                    )
                }
            }

            // กฎที่ 1: หาตัวเลข 5 หลักเป๊ะ (เช่น 00001, 00081) ซึ่งตรงกับกล่องนับยอดของแอปหน้างาน
            val fiveDigit = candidates
                .filter { it.normalizedText.length == 5 }
                .sortedBy { it.left }

            if (fiveDigit.size >= 2) {
                return OcrCounterResult(
                    peopleCount = fiveDigit[0].value,
                    vehicleCount = fiveDigit[1].value,
                    rawDetectedTokens = fiveDigit.map { it.normalizedText }
                )
            }

            // กฎที่ 2 (สำรอง): เลือกคู่ตัวเลขที่อยู่ในแนวระดับเดียวกัน (top ใกล้เคียงกัน) ใกล้ด้านบนสุด
            val sortedByTop = candidates.sortedBy { it.top }
            for (i in sortedByTop.indices) {
                val anchor = sortedByTop[i]
                val sameRow = sortedByTop.filter {
                    kotlin.math.abs(it.top - anchor.top) <= maxOf(anchor.height, it.height) * 1.4
                }.sortedBy { it.left }

                if (sameRow.size >= 2) {
                    return OcrCounterResult(
                        peopleCount = sameRow[0].value,
                        vehicleCount = sameRow[1].value,
                        rawDetectedTokens = sameRow.map { it.normalizedText }
                    )
                }
            }

            // ถ้าเจอตัวเลขเดียว คืนใส่ช่องคนก่อนเพื่อให้ผู้ใช้ตรวจแก้ได้
            val single = candidates.firstOrNull()
            return OcrCounterResult(
                peopleCount = single?.value,
                vehicleCount = null,
                rawDetectedTokens = candidates.map { it.normalizedText }
            )
        }
    }
}