package com.example.data.ai

import android.util.Log
import com.example.model.BLOCK_CATALOG
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.RoomBlock
import com.example.model.StairPosition
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

private const val TAG = "AuroGeminiService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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
    "deadline exceeded"
)

data class GeneratedAiPlan(
    val plotW: Float,
    val plotL: Float,
    val facing: String,
    val floors: Int,
    val summary: String,
    val blocks: List<RoomBlock>
)

data class AiChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String
)

class AuroGeminiService {

    private val allowedTypes = BLOCK_CATALOG.map { it.type }
    private val catalogColorMap = BLOCK_CATALOG.associate { it.type to it.colorHex }

    private val architectSystemInstruction: Content by lazy {
        content {
            text(
                "You are an expert Indian residential architect, structural planner, and Vastu Shastra consultant inside the Aura design house planning app. " +
                    "Give practical, concise, well-structured guidance suited for Indian plots (20x40, 30x50, narrow plots, duplexes, external stairs, parking, passages, shops, puja rooms, OTS ducts). " +
                    "Respond in the same language the user uses (English or Hindi/Devanagari)."
            )
        }
    }

    private val planSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "plotW" to Schema.double(description = "Plot width in feet, between 5 and 500"),
                "plotL" to Schema.double(description = "Plot length/depth in feet, between 5 and 500"),
                "facing" to Schema.enumeration(
                    values = listOf("East", "North", "West", "South"),
                    description = "Road-facing direction of the plot"
                ),
                "floors" to Schema.integer(description = "Total floors between 1 (Ground) and 4 (G+3)"),
                "summary" to Schema.string(description = "Short 2-3 sentence architectural summary of the generated layout"),
                "blocks" to Schema.array(
                    description = "Non-overlapping room blocks covering the Ground Floor inside [0..plotW, 0..plotL]",
                    items = Schema.obj(
                        properties = mapOf(
                            "type" to Schema.enumeration(
                                values = allowedTypes,
                                description = "Room block category"
                            ),
                            "label" to Schema.string(description = "Short display label like Master Bed, Kitchen, Staircase"),
                            "x" to Schema.double(description = "Left X coordinate in feet (0 is left wall)"),
                            "y" to Schema.double(description = "Top Y coordinate in feet (0 is rear wall, plotL is road/front edge)"),
                            "w" to Schema.double(description = "Width in feet"),
                            "h" to Schema.double(description = "Length/depth in feet"),
                            "wallThickness" to Schema.double(description = "0.75 for 9-inch outer wall, 0.38 for 4.5-inch partition, 0.0 for open parking/gate"),
                            "door" to Schema.enumeration(
                                values = listOf("none", "bottom", "top", "left", "right"),
                                description = "Door edge on block"
                            ),
                            "window" to Schema.enumeration(
                                values = listOf("none", "bottom", "top", "left", "right"),
                                description = "Window edge on block"
                            )
                        )
                    )
                )
            )
        )
    }

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = architectSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createPlanModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = architectSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTextModel by lazy {
        createTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL)
    }

    private val primaryPlanModel by lazy {
        createPlanModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW)
    }

    private val fallbackPlanModel by lazy {
        createPlanModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL)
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
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateFloorPlan(
        currentProject: HouseProject,
        requirementsText: String,
        stairPosition: StairPosition,
        bedrooms: Int
    ): GeneratedAiPlan {
        val prompt = buildString {
            appendLine("Design an optimal Ground Floor house plan in JSON format for an Indian residential plot.")
            appendLine("Current plot defaults: Width=${currentProject.plotW} ft, Length=${currentProject.plotL} ft, Facing=${currentProject.facing}, Floors=${currentProject.floors}.")
            appendLine("Preferred staircase placement: ${stairPosition.label}. Preferred bedrooms: $bedrooms.")
            if (requirementsText.isNotBlank()) {
                appendLine("User requirements: $requirementsText")
            }
            appendLine("Coordinate system: X goes 0 (left) to plotW (right). Y goes 0 (rear/back) to plotL (front road edge).")
            appendLine("Rules:")
            appendLine("1. If the user specifies new plot dimensions in their requirements (e.g. 30x40), use those as plotW and plotL.")
            appendLine("2. Every block must lie strictly inside [0..plotW, 0..plotL] with x + w <= plotW and y + h <= plotL.")
            appendLine("3. Avoid overlapping rooms; use clean 0.5 ft multiples for sizes and positions.")
            appendLine("4. Place front road-access items (parking, shop, external stairs, main gate) near y + h = plotL.")
            appendLine("5. Use 'passage' (3-4 ft wide) whenever circulation corridors are needed to connect rooms without walking through bedrooms.")
            appendLine("6. Place bedrooms, kitchen, bath, living hall, and puja thoughtfully following practical Vastu.")
            if (currentProject.lang == "hi") {
                appendLine("Write the 'summary' field in Hindi (Devanagari), keeping room labels concise in English.")
            }
        }

        val jsonString = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty floor plan response.")
        }

        return parsePlanJson(jsonString, currentProject)
    }

    private fun parsePlanJson(rawJson: String, fallbackProject: HouseProject): GeneratedAiPlan {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        val jsonPayload = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned

        val root = JSONObject(jsonPayload)
        val plotW = root.optDouble("plotW", fallbackProject.plotW.toDouble()).toFloat().coerceIn(5f, 500f)
        val plotL = root.optDouble("plotL", fallbackProject.plotL.toDouble()).toFloat().coerceIn(5f, 500f)
        val facingRaw = root.optString("facing", fallbackProject.facing)
        val facing = listOf("East", "North", "West", "South")
            .firstOrNull { it.equals(facingRaw, ignoreCase = true) } ?: fallbackProject.facing
        val floors = root.optInt("floors", fallbackProject.floors).coerceIn(1, 4)
        val summary = root.optString("summary", "Generated custom floor plan layout.").trim()
            .ifEmpty { "Generated custom floor plan layout." }

        val blocksArray = root.optJSONArray("blocks")
            ?: throw IllegalStateException("Gemini did not include a blocks array in the floor plan response.")
        val blocks = mutableListOf<RoomBlock>()
        for (i in 0 until blocksArray.length()) {
            val obj = blocksArray.optJSONObject(i) ?: continue
            val type = obj.optString("type", "bedroom").lowercase()
            val safeType = if (type in allowedTypes) type else "bedroom"
            val label = obj.optString("label", safeType.replaceFirstChar { it.uppercase() }).trim().ifEmpty { "Room" }

            val rawW = obj.optDouble("w", 8.0).toFloat()
            val rawH = obj.optDouble("h", 8.0).toFloat()
            val rawX = obj.optDouble("x", 0.0).toFloat()
            val rawY = obj.optDouble("y", 0.0).toFloat()

            val clampedW = round2(rawW.coerceIn(0.5f, plotW))
            val clampedH = round2(rawH.coerceIn(0.5f, plotL))
            val clampedX = round2(rawX.coerceIn(0f, max(0f, plotW - clampedW)))
            val clampedY = round2(rawY.coerceIn(0f, max(0f, plotL - clampedH)))
            val safeW = min(clampedW, plotW - clampedX)
            val safeH = min(clampedH, plotL - clampedY)

            val wallThickness = when (val wt = obj.optDouble("wallThickness", 0.38).toFloat()) {
                in 0f..0.15f -> 0f
                in 0.15f..0.55f -> 0.38f
                else -> 0.75f
            }

            blocks.add(
                RoomBlock(
                    type = safeType,
                    label = label,
                    colorHex = catalogColorMap[safeType] ?: 0xFF3B82F6L,
                    x = clampedX,
                    y = clampedY,
                    w = max(0.5f, safeW),
                    h = max(0.5f, safeH),
                    wallThickness = wallThickness,
                    door = BlockSide.fromKey(obj.optString("door", "bottom")),
                    window = BlockSide.fromKey(obj.optString("window", "none")),
                    locked = false
                )
            )
        }

        if (blocks.isEmpty()) {
            throw IllegalStateException("Gemini did not return any room blocks.")
        }

        return GeneratedAiPlan(
            plotW = round2(plotW),
            plotL = round2(plotL),
            facing = facing,
            floors = floors,
            summary = summary,
            blocks = blocks
        )
    }

    suspend fun streamArchitectChat(
        project: HouseProject,
        history: List<AiChatMessage>,
        userMessage: String,
        onChunk: (String) -> Unit
    ): String {
        val projectContext = buildProjectContext(project)
        val sdkHistory = buildList {
            add(content("user") { text("Current Aura design project context:\n$projectContext") })
            add(content("model") { text("Understood. I have your current plot dimensions, facing, floors, and room block layout ready.") })

            // Sanitize history so roles strictly alternate user -> model and end on model
            // before startChat().sendMessageStream(userMessage).
            val alternating = mutableListOf<Pair<String, String>>()
            history.takeLast(12).forEach { msg ->
                val text = msg.text.trim()
                if (text.isEmpty()) return@forEach
                val role = if (msg.isUser) "user" else "model"
                if (alternating.isEmpty()) {
                    if (role == "user") alternating.add(role to text)
                } else if (alternating.last().first == role) {
                    // Merge consecutive same-role entries rather than violating turn alternation
                    val prev = alternating.removeAt(alternating.lastIndex)
                    alternating.add(role to "${prev.second}\n\n$text")
                } else {
                    alternating.add(role to text)
                }
            }
            while (alternating.isNotEmpty() && alternating.last().first == "user") {
                alternating.removeAt(alternating.lastIndex)
            }
            alternating.forEach { (role, text) ->
                add(content(role) { text(text) })
            }
        }

        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val chat = model.startChat(history = sdkHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun streamVastuAudit(
        project: HouseProject,
        onChunk: (String) -> Unit
    ): String {
        val projectContext = buildProjectContext(project)
        val langInstruction = if (project.lang == "hi") {
            "Respond clearly in Hindi (Devanagari) using concise bullet points."
        } else {
            "Respond clearly in English using concise bullet points."
        }
        val prompt = """
            Analyze this actual Aura design house plan and provide:
            1. Top 3 Vastu strengths or issues (with practical non-demolition remedies).
            2. Ventilation & natural lighting suggestions.
            3. One practical tip to optimize construction cost or space efficiency.
            Keep the total response concise (under 180 words). $langInstruction

            $projectContext
        """.trimIndent()

        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    private fun buildProjectContext(project: HouseProject): String {
        val sb = StringBuilder()
        sb.appendLine("Plot: ${project.plotW} ft x ${project.plotL} ft (${project.plotAreaSqFt.toInt()} sq.ft), Facing: ${project.facing}, Floors: ${project.floors} (G+${project.floors - 1}), Cost Rate: Rs ${project.ratePerSqft}/sq.ft.")
        val ground = project.floorBlocks.firstOrNull().orEmpty()
        if (ground.isEmpty()) {
            sb.appendLine("Ground Floor Blocks: None yet.")
        } else {
            sb.appendLine("Ground Floor Blocks (x=0 left, y=0 back, y=${project.plotL} front road):")
            ground.forEach { b ->
                sb.appendLine("- ${b.label} (${b.type}): x=${b.x}', y=${b.y}', w=${b.w}', h=${b.h}', door=${b.door.key}, win=${b.window.key}")
            }
        }
        return sb.toString()
    }

    private fun round2(v: Float): Float = round(v * 100f) / 100f
}
