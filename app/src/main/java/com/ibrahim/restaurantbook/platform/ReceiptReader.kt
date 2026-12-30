package com.ibrahim.restaurantbook.platform

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.time.Duration
import java.time.LocalDate

/**
 * Reads a photo of an invoice, receipt or handwritten daily sheet with Gemini (free key from
 * Google AI Studio, the default) or Claude (paid key, optional) and
 * returns the entries found on it. Nothing is saved here: the app shows the entries for
 * review and only saves what the owner approves.
 *
 * Pure JVM code (no Android types), so it can be compiled and tried outside the app.
 */
object ReceiptReader {

    const val CLAUDE_MODEL = "claude-opus-5-6"
    /**
     * Free-tier Gemini models, best first. The free tier is often overloaded (slow replies or
     * "high demand"), so when one is busy the next is tried. Aliases cover renamed models.
     */
    var geminiModels = listOf("gemini-3.6-flash", "gemini-flash-lite-latest", "gemini-flash-latest")

    enum class Provider { GEMINI, CLAUDE }

    enum class Kind { EXPENSE, INCOME, WITHDRAWAL }

    data class Entry(
        val kind: Kind,
        /** Empty when the paper shows no date for this line. */
        val date: LocalDate?,
        val amount: Double,
        val item: String,
        val quantity: Double?,
        val unit: String,
        /** One of the app's categories, or a short new name, or empty. */
        val category: String,
        val employee: String,
        /** "cash", "card", "delivery" or empty. */
        val incomeMethod: String,
        val deliveryApp: String,
        val note: String,
    )

    data class Result(
        val documentType: String,
        val supplier: String,
        val date: LocalDate?,
        val onCredit: Boolean,
        /** The grand total printed or written on the paper, to check the lines against. */
        val documentTotal: Double?,
        val entries: List<Entry>,
        val warnings: String,
    )

    /** Shown to the owner as is, in Arabic. */
    class ReadError(message: String, cause: Throwable? = null) : Exception(message, cause) {
        /** Technical detail shown in small print, to find the real cause of a failure. */
        val detail: String? = cause?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}".take(200) }
    }

    data class Context(
        val categories: List<String>,
        val employees: List<String>,
        val suppliers: List<String>,
        val knownItems: List<String>,
        val today: LocalDate,
    )

    private val mapper = ObjectMapper()

    /** [jpegs] are base64 JPEG images, one per page/photo of the same paper or day. */
    fun read(provider: Provider, apiKey: String, jpegs: List<String>, ctx: Context): Result {
        if (apiKey.isBlank()) throw ReadError("أضف مفتاح القراءة من الإعدادات أول.")
        return when (provider) {
            Provider.GEMINI -> readGemini(apiKey.trim(), jpegs, ctx)
            Provider.CLAUDE -> readClaude(apiKey.trim(), jpegs, ctx)
        }
    }

    // --- Gemini (REST) ---

    private fun readGemini(apiKey: String, jpegs: List<String>, ctx: Context): Result {
        val body = mapOf(
            "system_instruction" to mapOf("parts" to listOf(mapOf("text" to SYSTEM_PROMPT))),
            "contents" to listOf(
                mapOf(
                    "role" to "user",
                    "parts" to jpegs.map { mapOf("inline_data" to mapOf("mime_type" to "image/jpeg", "data" to it)) } +
                        mapOf(
                            "text" to userPrompt(ctx) +
                                "\n\nReply with JSON only, matching this JSON Schema exactly (every field present):\n" +
                                mapper.writeValueAsString(schemaMap()),
                        ),
                ),
            ),
            "generationConfig" to mapOf("responseMimeType" to "application/json"),
        )
        val payload = mapper.writeValueAsBytes(body)

        for ((index, model) in geminiModels.withIndex()) {
            val last = index == geminiModels.lastIndex
            val (code, text) = try {
                // A busy model can sit for minutes; give up on it sooner and try the next.
                post("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent", apiKey, payload, if (last) 120_000 else 60_000)
            } catch (e: java.net.SocketTimeoutException) {
                if (!last) continue
                throw ReadError("خدمة Gemini المجانية مزحومة الحين وتأخرت. جرّب بعد شوي.", e)
            } catch (e: java.net.UnknownHostException) {
                throw ReadError("ما فيه اتصال بالإنترنت. تأكد من النت وجرّب.", e)
            } catch (e: java.io.IOException) {
                throw ReadError("ما قدرت أوصل لخدمة Gemini. جرّب مرة ثانية.", e)
            }
            if (!last && (code == 404 || code == 429 || code >= 500)) continue
            val lower = text.lowercase()
            val serverError = if (code != 200) Exception("HTTP $code ${text.take(300)}") else null
            when {
                "location is not supported" in lower -> throw ReadError("Gemini غير متاح في منطقتك. استخدم Claude من الإعدادات.", serverError)
                code == 400 && ("api key" in lower || "api_key" in lower) -> throw ReadError("مفتاح Gemini غير صحيح. تأكد منه في الإعدادات.", serverError)
                code == 401 || code == 403 -> throw ReadError("مفتاح Gemini ما عنده صلاحية. سوّ مفتاح جديد من Google AI Studio.", serverError)
                code == 429 -> throw ReadError("وصلت الحد المجاني لـ Gemini. انتظر دقيقة، ولو تكرر جرّب بكرة.", serverError)
                code >= 500 -> throw ReadError("خدمة Gemini المجانية مزحومة الحين. جرّب بعد دقائق.", serverError)
                code != 200 -> throw ReadError("صار خطأ من Gemini ($code). جرّب مرة ثانية.", serverError)
            }
            val root = mapper.readTree(text)
            if (root.path("promptFeedback").has("blockReason")) throw ReadError("ما قدرت أقرأ هذي الصورة. جرّب صورة ثانية.")
            val candidate = root.path("candidates").path(0)
            if (candidate.path("finishReason").asText() == "MAX_TOKENS") throw ReadError("الورقة طويلة جداً. صوّرها على أجزاء.")
            val json = candidate.path("content").path("parts").joinToString("") { it.path("text").asText("") }
                .trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            return runCatching { parse(mapper.readTree(json)) }
                .getOrElse { throw ReadError("ما طلعت قراءة واضحة. جرّب مرة ثانية.") }
        }
        throw ReadError("خدمة Gemini ما ردّت. جرّب بعد شوي.")
    }

    private fun post(url: String, apiKey: String, payload: ByteArray, readTimeout: Int): Pair<Int, String> {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = readTimeout
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("x-goog-api-key", apiKey)
            conn.setFixedLengthStreamingMode(payload.size)
            try {
                conn.outputStream.use { it.write(payload) }
            } catch (e: java.io.IOException) {
                // The server can reply (for example to a wrong key) and close before the whole
                // photo is sent; its answer is still readable.
                val code = runCatching { conn.responseCode }.getOrNull() ?: throw e
                return code to (conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return code to text
        } finally {
            conn.disconnect()
        }
    }

    // --- Claude (official SDK) ---

    private fun readClaude(apiKey: String, jpegs: List<String>, ctx: Context): Result {
        val client = AnthropicOkHttpClient.builder()
            .apiKey(apiKey.trim())
            .timeout(Duration.ofSeconds(180))
            .build()
        try {
            val blocks = jpegs.map { b64 ->
                BetaContentBlockParam.ofImage(
                    BetaImageBlockParam.builder()
                        .source(
                            BetaBase64ImageSource.builder()
                                .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                                .data(b64)
                                .build(),
                        )
                        .build(),
                )
            } + BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(userPrompt(ctx)).build())

            val params = MessageCreateParams.builder()
                .model(CLAUDE_MODEL)
                .maxTokens(16000L)
                .system(SYSTEM_PROMPT)
                .addUserMessageOfContentBlockParams(blocks)
                .outputConfig(
                    BetaOutputConfig.builder()
                        .effort(BetaOutputConfig.Effort.MEDIUM)
                        .format(BetaJsonOutputFormat.builder().schema(schema()).build())
                        .build(),
                )
                // If a safety check ever declines, the API retries on another model by itself.
                .fallbacksDefault()
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .build()

            // A schema slip can happen now and then; one more try usually succeeds.
            repeat(2) { attempt ->
                val message = client.beta().messages().create(params)
                val stop = message.stopReason().orElse(null)
                if (stop == BetaStopReason.REFUSAL) throw ReadError("ما قدرت أقرأ هذي الصورة. جرّب صورة ثانية.")
                if (stop == BetaStopReason.MAX_TOKENS) throw ReadError("الورقة طويلة جداً. صوّرها على أجزاء.")
                val json = message.content().mapNotNull { b -> b.text().orElse(null)?.text() }.lastOrNull()
                if (stop == BetaStopReason.END_TURN && json != null) {
                    runCatching { return parse(mapper.readTree(json)) }
                }
                if (attempt == 1) throw ReadError("ما طلعت قراءة واضحة. جرّب مرة ثانية.")
            }
            throw ReadError("ما طلعت قراءة واضحة. جرّب مرة ثانية.")
        } catch (e: ReadError) {
            throw e
        } catch (e: UnauthorizedException) {
            throw ReadError("مفتاح Claude غير صحيح. تأكد منه في الإعدادات.")
        } catch (e: PermissionDeniedException) {
            throw ReadError("المفتاح ما عنده صلاحية. تأكد من حسابك في Claude Console.")
        } catch (e: RateLimitException) {
            throw ReadError("ضغط على الخدمة، انتظر دقيقة وجرّب.")
        } catch (e: AnthropicServiceException) {
            val msg = e.message.orEmpty()
            if ("credit" in msg.lowercase()) throw ReadError("رصيد حساب Claude خلص. اشحن الرصيد من Claude Console.")
            throw ReadError("صار خطأ من الخدمة (${e.statusCode()}). جرّب بعد شوي.")
        } catch (e: AnthropicIoException) {
            throw ReadError("ما قدرت أوصل لخدمة Claude. تأكد من النت وجرّب.", e)
        } finally {
            client.close()
        }
    }

    // --- prompt and schema ---

    private const val SYSTEM_PROMPT = """You read photos for the owner of a small restaurant in Saudi Arabia and turn them into bookkeeping entries for an Arabic expenses app.

The photo is usually one of:
- a supplier invoice or shop receipt (printed, often bilingual Arabic/English, with 15% VAT),
- a handwritten daily sheet of income and expenses (Arabic handwriting, Arabic-Indic or Latin digits),
- a delivery-app or card-machine (شبكة/مدى) settlement slip.

Rules:
- Write every text field in Arabic, short, the way a restaurant owner would say it (e.g. "طماطم", "غاز", "كهرباء").
- Amounts are in SAR, as plain numbers. Read Arabic-Indic digits (٠١٢٣٤٥٦٧٨٩) correctly.
- Invoice/receipt: one expense entry per line item, with item, quantity and unit when shown. If VAT is added at the bottom, spread it over the lines in proportion so the lines add up to the grand total actually paid. Put the shop/supplier name in "supplier". If the paper says آجل / على الحساب / credit, set on_credit true.
- Handwritten sheet: one entry per line. Money that came in (مبيعات، دخل، كاش، شبكة، مدى، تطبيقات توصيل) is income; money that went out is expense. An advance or withdrawal taken by a worker (سلفة، سحب، سحبية) is a withdrawal with the worker's name in "employee".
- Income method: "cash" for كاش/نقد, "card" for شبكة/مدى/فيزا, "delivery" for delivery apps (put the app name in delivery_app, e.g. هنقرستيشن، جاهز، مرسول، كيتا، ذا شفز).
- Category: pick the closest name from the owner's categories list. Only if nothing fits, write a short new category name. Empty for income.
- Prefer the owner's known item and employee names when the paper clearly means them.
- Dates as YYYY-MM-DD. If a line has no date of its own, leave it empty (the document date is used). If the year is missing, use the year that makes the date closest to today without being in the future.
- quantity 0 means not shown. Leave unknown text fields empty. Never invent lines or amounts that are not on the paper.
- total_on_document is the grand total written on the paper (0 if there is none).
- warnings: one short Arabic sentence about anything unclear (blurry numbers, cut-off parts), or empty."""

    private fun userPrompt(ctx: Context): String = buildString {
        appendLine("Today is ${ctx.today}.")
        appendLine("Owner's expense categories: ${ctx.categories.joinToString("، ").ifEmpty { "(none yet)" }}")
        appendLine("Employees: ${ctx.employees.joinToString("، ").ifEmpty { "(none)" }}")
        appendLine("Suppliers: ${ctx.suppliers.joinToString("، ").ifEmpty { "(none)" }}")
        appendLine("Known items: ${ctx.knownItems.take(150).joinToString("، ").ifEmpty { "(none)" }}")
        append("Read the photo(s) above and return the entries.")
    }

    private fun str(desc: String) = mapOf("type" to "string", "description" to desc)
    private fun num(desc: String) = mapOf("type" to "number", "description" to desc)
    private fun obj(props: Map<String, Any>) = mapOf(
        "type" to "object",
        "properties" to props,
        "required" to props.keys.toList(),
        "additionalProperties" to false,
    )

    private fun schemaMap(): Map<String, Any> {
        val entry = obj(
            linkedMapOf(
                "kind" to mapOf("type" to "string", "enum" to listOf("expense", "income", "withdrawal")),
                "date" to str("YYYY-MM-DD or empty"),
                "amount" to num("SAR"),
                "item" to str("item or description"),
                "quantity" to num("0 if not shown"),
                "unit" to str("unit such as كيلو، كرتون، كيس، حبة"),
                "category" to str("expense category"),
                "employee" to str("worker name for a withdrawal"),
                "income_method" to mapOf("type" to "string", "enum" to listOf("cash", "card", "delivery", "")),
                "delivery_app" to str("delivery app name"),
                "note" to str("short note"),
            ),
        )
        val root = obj(
            linkedMapOf(
                "document_type" to mapOf("type" to "string", "enum" to listOf("invoice", "receipt", "daily_sheet", "settlement", "other")),
                "supplier" to str("shop or supplier name"),
                "date" to str("document date YYYY-MM-DD or empty"),
                "on_credit" to mapOf("type" to "boolean"),
                "total_on_document" to num("grand total on the paper, 0 if none"),
                "entries" to mapOf("type" to "array", "items" to entry),
                "warnings" to str("short Arabic note or empty"),
            ),
        )
        return root
    }

    private fun schema(): BetaJsonOutputFormat.Schema {
        val builder = BetaJsonOutputFormat.Schema.builder()
        schemaMap().forEach { (k, v) -> builder.putAdditionalProperty(k, JsonValue.from(v)) }
        return builder.build()
    }

    // --- parsing ---

    private fun date(text: String?): LocalDate? =
        text?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    internal fun parse(root: JsonNode): Result {
        val entries = root.path("entries").mapNotNull { e ->
            val amount = e.path("amount").asDouble(0.0)
            if (amount <= 0.0) return@mapNotNull null
            Entry(
                kind = when (e.path("kind").asText()) {
                    "income" -> Kind.INCOME
                    "withdrawal" -> Kind.WITHDRAWAL
                    else -> Kind.EXPENSE
                },
                date = date(e.path("date").asText()),
                amount = amount,
                item = e.path("item").asText("").trim(),
                quantity = e.path("quantity").asDouble(0.0).takeIf { it > 0 },
                unit = e.path("unit").asText("").trim(),
                category = e.path("category").asText("").trim(),
                employee = e.path("employee").asText("").trim(),
                incomeMethod = e.path("income_method").asText(""),
                deliveryApp = e.path("delivery_app").asText("").trim(),
                note = e.path("note").asText("").trim(),
            )
        }
        return Result(
            documentType = root.path("document_type").asText("other"),
            supplier = root.path("supplier").asText("").trim(),
            date = date(root.path("date").asText()),
            onCredit = root.path("on_credit").asBoolean(false),
            documentTotal = root.path("total_on_document").asDouble(0.0).takeIf { it > 0 },
            entries = entries,
            warnings = root.path("warnings").asText("").trim(),
        )
    }
}
