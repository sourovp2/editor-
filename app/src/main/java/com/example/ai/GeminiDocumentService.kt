package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiDocumentService"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val TIMEOUT_MS = 60_000L

data class AiDocumentSummary(
    val documentType: String,
    val title: String,
    val executiveSummary: String,
    val keyPoints: List<String>,
    val actionItems: List<String>,
    val readingTimeMinutes: Int
)

/**
 * Ephemeral, explicit-consent Gemini AI Document Service via Firebase AI Logic.
 * - Lazily initializes Firebase.ai models only when invoked after explicit user consent.
 * - Never persists document contents or AI conversations to disk or any database.
 */
class GeminiDocumentService {

    private val summarySchema = Schema.obj(
        properties = mapOf(
            "documentType" to Schema.string(description = "Category such as Contract, Invoice, Report, Notes, Receipt, Article"),
            "title" to Schema.string(description = "Concise descriptive title of the document"),
            "executiveSummary" to Schema.string(description = "Clear 2-4 sentence executive summary"),
            "keyPoints" to Schema.array(
                items = Schema.string(),
                description = "3 to 7 most important facts, figures, or takeaways"
            ),
            "actionItems" to Schema.array(
                items = Schema.string(),
                description = "Concrete next steps, deadlines, or obligations if any"
            ),
            "readingTimeMinutes" to Schema.integer(description = "Estimated reading time in whole minutes")
        ),
        optionalProperties = listOf("actionItems", "readingTimeMinutes")
    )

    private val structuredSummaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = summarySchema
            }
        )
    }

    private val streamingModel by lazy {
        Firebase.ai.generativeModel(modelName = MODEL_NAME)
    }

    suspend fun summarizeDocument(
        fileName: String,
        textContent: String?,
        pageBitmaps: List<Bitmap>,
        totalPageCount: Int?
    ): AiDocumentSummary {
        try {
            val promptContent = content {
                text(
                    buildString {
                        append("Analyze the provided document \"$fileName\"")
                        if (totalPageCount != null && totalPageCount > pageBitmaps.size) {
                            append(" (showing first ${pageBitmaps.size} of $totalPageCount pages)")
                        }
                        append(". Provide an accurate, concise structured JSON summary strictly grounded in the document contents.")
                    }
                )
                if (!textContent.isNullOrBlank()) {
                    text("Document text:\n\n$textContent")
                }
                pageBitmaps.forEach { bmp ->
                    image(bmp)
                }
            }

            val response = withTimeout(TIMEOUT_MS) {
                structuredSummaryModel.generateContent(promptContent)
            }
            val rawJson = response.text
                ?: throw IllegalStateException("Gemini returned an empty summary response.")

            val json = JSONObject(rawJson)
            val keyPointsArray = json.optJSONArray("keyPoints")
            val keyPoints = buildList {
                if (keyPointsArray != null) {
                    for (i in 0 until keyPointsArray.length()) {
                        add(keyPointsArray.getString(i))
                    }
                }
            }
            val actionsArray = json.optJSONArray("actionItems")
            val actionItems = buildList {
                if (actionsArray != null) {
                    for (i in 0 until actionsArray.length()) {
                        add(actionsArray.getString(i))
                    }
                }
            }

            return AiDocumentSummary(
                documentType = json.optString("documentType", "Document"),
                title = json.optString("title", fileName),
                executiveSummary = json.optString("executiveSummary", ""),
                keyPoints = keyPoints,
                actionItems = actionItems,
                readingTimeMinutes = json.optInt("readingTimeMinutes", 1).coerceAtLeast(1)
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI summary timed out", e)
            throw IllegalStateException("Gemini AI timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI summary failed", e)
            throw e
        }
    }

    fun streamDocumentQuestion(
        fileName: String,
        question: String,
        textContent: String?,
        pageBitmaps: List<Bitmap>
    ): Flow<String> = flow {
        val promptContent = content {
            text(
                "You are a privacy-first document analysis assistant. Answer the user's question accurately " +
                    "using ONLY the attached document \"$fileName\". If the information is not present in the document, say so clearly."
            )
            if (!textContent.isNullOrBlank()) {
                text("Document text:\n\n$textContent")
            }
            pageBitmaps.forEach { bmp ->
                image(bmp)
            }
            text("User question: $question")
        }

        val accumulated = StringBuilder()
        try {
            withTimeout(TIMEOUT_MS) {
                streamingModel.generateContentStream(promptContent).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("Gemini returned an empty response.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Q&A streaming timed out", e)
            throw IllegalStateException("Gemini AI request timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Q&A streaming failed", e)
            throw e
        }
    }

    fun streamTranslateOrRewrite(
        fileName: String,
        instruction: String,
        textContent: String?,
        pageBitmaps: List<Bitmap>
    ): Flow<String> = flow {
        val promptContent = content {
            text(
                "Transform the attached document \"$fileName\" according to the user's instruction. " +
                    "Output clean, well-formatted plain text ready to save as a document or PDF without meta commentary.\n" +
                    "Instruction: $instruction"
            )
            if (!textContent.isNullOrBlank()) {
                text("Document text:\n\n$textContent")
            }
            pageBitmaps.forEach { bmp ->
                image(bmp)
            }
        }

        val accumulated = StringBuilder()
        try {
            withTimeout(TIMEOUT_MS) {
                streamingModel.generateContentStream(promptContent).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("Gemini returned an empty response.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI translate/rewrite timed out", e)
            throw IllegalStateException("Gemini AI request timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI translate/rewrite failed", e)
            throw e
        }
    }

    suspend fun extractCsvTable(
        fileName: String,
        textContent: String?,
        pageBitmaps: List<Bitmap>
    ): String {
        try {
            val promptContent = content {
                text(
                    "Extract all tabular data, line items, key-value fields, dates, and amounts from \"$fileName\" " +
                        "as valid RFC 4180 CSV with a clear header row. Return ONLY raw CSV lines with no markdown code fences or prose."
                )
                if (!textContent.isNullOrBlank()) {
                    text("Document text:\n\n$textContent")
                }
                pageBitmaps.forEach { bmp ->
                    image(bmp)
                }
            }

            val response = withTimeout(TIMEOUT_MS) {
                streamingModel.generateContent(promptContent)
            }
            val raw = response.text?.trim()
                ?: throw IllegalStateException("Gemini returned no extractable data.")
            // Clean accidental code fences if model wraps CSV
            return raw
                .removePrefix("```csv")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI CSV extraction timed out", e)
            throw IllegalStateException("Gemini AI timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI CSV extraction failed", e)
            throw e
        }
    }
}
