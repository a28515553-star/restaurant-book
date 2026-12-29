package com.ibrahim.restaurantbook.platform

/**
 * Turns a spoken Arabic sentence into an entry, e.g.
 *  "اشتريت 5 كيس فول ب 300 ريال"      → expense 300, item فول, 5 كيس
 *  "دخل اليوم شبكة الفين وخمسمية"      → income 2500, card
 *  "سحب محمد 200"                      → withdrawal 200 for محمد
 *  "ملاحظة نتصل على مورد الدجاج"        → note
 * Pure Kotlin so it can be checked without a phone.
 */
object VoiceParser {

    enum class Kind { EXPENSE, INCOME, WITHDRAWAL, NOTE }

    data class Result(
        val kind: Kind,
        val text: String,
        val amount: Double? = null,
        val quantity: Double? = null,
        val unit: String = "",
        val item: String = "",
        /** Name of a known category found in the sentence. */
        val category: String? = null,
        val employee: String? = null,
        /** كاش / شبكة / توصيل */
        val method: String? = null,
        val deliveryApp: String = "",
        /** 0 = today, 1 = yesterday… */
        val daysAgo: Int = 0,
        val note: String = "",
    )

    /** Canonical unit → spoken forms (already normalized). */
    private val UNITS = linkedMapOf(
        "كيس" to listOf("كيس", "اكياس", "كياس"),
        "كرتون" to listOf("كرتون", "كرتونه", "كراتين"),
        "كيلو" to listOf("كيلو", "كيلوات", "كيلوهات", "كغ", "kg"),
        "حبة" to listOf("حبه", "حبات", "حبتين"),
        "علبة" to listOf("علبه", "علب"),
        "جالون" to listOf("جالون", "جوالين", "جالونات"),
        "أسطوانة" to listOf("اسطوانه", "اسطوانات", "انبوبه", "دبه", "دبات"),
        "ربطة" to listOf("ربطه", "ربطات"),
        "صندوق" to listOf("صندوق", "صناديق"),
        "لتر" to listOf("لتر", "لترات"),
        "طبق" to listOf("طبق", "اطباق"),
        "شدة" to listOf("شده", "شدات"),
        "درزن" to listOf("درزن", "دزينه"),
    )

    private val DELIVERY_SPOKEN = mapOf(
        "هنقرستيشن" to listOf("هنقرستيشن", "هنقر", "هنجرستيشن", "hungerstation"),
        "جاهز" to listOf("جاهز", "jahez"),
        "مرسول" to listOf("مرسول", "mrsool"),
        "كيتا" to listOf("كيتا", "keeta"),
        "ذا شفز" to listOf("ذا شفز", "شفز", "the chefz"),
        "تويو" to listOf("تويو", "toyou"),
    )

    private val INCOME_WORDS = listOf("دخل", "مبيعات", "مبيع", "بعنا", "بيعنا", "ايراد", "ايرادات", "غله", "الغله", "قبضنا", "توريد", "وردنا", "دخلنا")
    private val CARD_WORDS = listOf("شبكه", "مدى", "مدي", "بطاقه", "فيزا", "نقاط البيع")
    private val CASH_WORDS = listOf("كاش", "نقد", "نقدي", "نقدا", "كاشير")
    private val WITHDRAWAL_WORDS = listOf("سحب", "سحبه", "سحبيه", "سحبت", "سلفه", "سلف", "تسلف", "استلف", "عطيت", "اعطيت", "راتب")
    private val NOTE_WORDS = listOf("ملاحظه", "ملاحظات", "ذكرني", "تذكير", "سجل ملاحظه")
    private val CURRENCY = setOf("ريال", "ريالات", "رس", "sar", "دينار", "درهم", "جنيه")
    private val FILLER = setOf(
        "اشتريت", "اشترينا", "شريت", "شرينا", "شراء", "مصروف", "مصاريف", "دفعت", "دفعنا", "صرفت", "صرفنا",
        "اليوم", "امس", "البارحه", "اول", "من", "على", "في", "ب", "بـ", "مع", "حق", "حقت", "و", "سجل", "اضف",
        "مبلغ", "بمبلغ", "قيمه", "بقيمه", "ريال", "ريالات", "عدد", "يا", "ابي", "ابغى", "ابغي", "خلاص",
    )

    // --- number words (normalized spelling) ---
    private val ONES = mapOf(
        "صفر" to 0, "واحد" to 1, "واحده" to 1, "اثنين" to 2, "اثنان" to 2, "ثنين" to 2, "اتنين" to 2,
        "ثلاث" to 3, "ثلاثه" to 3, "تلات" to 3, "تلاته" to 3, "اربع" to 4, "اربعه" to 4,
        "خمس" to 5, "خمسه" to 5, "ست" to 6, "سته" to 6, "سبع" to 7, "سبعه" to 7,
        "ثمان" to 8, "ثماني" to 8, "ثمانيه" to 8, "تمن" to 8, "تمنيه" to 8, "تسع" to 9, "تسعه" to 9,
        "عشر" to 10, "عشره" to 10,
        "احدعش" to 11, "احدعشر" to 11, "حدعش" to 11, "اطنعش" to 12, "اثنعش" to 12, "اثنعشر" to 12, "ثنعش" to 12,
        "ثلطعش" to 13, "تلطعش" to 13, "ثلاثطعش" to 13, "اربعطعش" to 14, "خمسطعش" to 15, "ستطعش" to 16,
        "سبعطعش" to 17, "ثمنطعش" to 18, "تمنطعش" to 18, "تسعطعش" to 19,
        "عشرين" to 20, "عشرون" to 20, "ثلاثين" to 30, "تلاتين" to 30, "اربعين" to 40, "خمسين" to 50,
        "ستين" to 60, "سبعين" to 70, "ثمانين" to 80, "تمانين" to 80, "تسعين" to 90,
        "ميتين" to 200, "مائتين" to 200, "مئتين" to 200, "ثلاثميه" to 300, "تلتميه" to 300, "ثلثميه" to 300,
        "اربعميه" to 400, "خمسميه" to 500, "ستميه" to 600, "سبعميه" to 700, "ثمانميه" to 800,
        "ثمنميه" to 800, "تمنميه" to 800, "تسعميه" to 900,
        "الفين" to 2000, "الفان" to 2000,
    )
    private val HUNDRED = setOf("ميه", "مايه", "مائه", "مئه", "مية")
    private val THOUSAND = setOf("الف", "الاف", "آلاف")
    private val HALF = setOf("نص", "نصف")
    private val QUARTER = setOf("ربع")

    /** Lower-case, no diacritics, one spelling for أ/إ/آ, ة, ى, Western digits. */
    fun normalize(s: String): String = buildString {
        for (ch in s.lowercase()) {
            when (ch) {
                in '\u064B'..'\u0652', '\u0640' -> {} // tashkeel and tatweel
                'أ', 'إ', 'آ', 'ٱ' -> append('ا')
                'ة' -> append('ه')
                'ى' -> append('ي')
                'ؤ' -> append('و')
                'ئ' -> append('ي')
                in '٠'..'٩' -> append('0' + (ch - '٠'))
                in '۰'..'۹' -> append('0' + (ch - '۰'))
                '٫' -> append('.')
                '٬', '،', ',', '؟', '?', '!', ':', '-' -> append(' ')
                else -> append(ch)
            }
        }
    }.replace(Regex("(?<!\\d)\\.|\\.(?!\\d)"), " ")

    private class Num(val value: Double, val start: Int, val end: Int) // token range [start, end)

    private fun wordValue(t: String): Int? = ONES[t]

    /** Strips a leading و/ب/ل/بـ that is glued to a number word or digits. */
    private fun bare(t: String): String {
        for (p in listOf("بال", "وال", "ب", "و", "ل")) {
            if (t.length > p.length && t.startsWith(p)) {
                val rest = t.removePrefix(p)
                if (isNumberToken(rest) || rest in CURRENCY) return rest
            }
        }
        return t
    }

    private fun isNumberToken(t: String) =
        t.toDoubleOrNull() != null || wordValue(t) != null || t in HUNDRED || t in THOUSAND || t in HALF

    private fun findNumbers(tokens: List<String>): List<Num> {
        val out = mutableListOf<Num>()
        var i = 0
        while (i < tokens.size) {
            val t = bare(tokens[i])
            if (!isNumberToken(t) || (t in HALF && out.none { it.end == i })) {
                i++
                continue
            }
            val start = i
            var total = 0.0
            var current = 0.0
            var any = false
            var lastWasDigits = false
            while (i < tokens.size) {
                val w = bare(tokens[i])
                val d = w.toDoubleOrNull()
                when {
                    d != null -> {
                        if (any && (lastWasDigits || current > 0)) break // "50 300" are two numbers
                        current += d; lastWasDigits = true
                    }
                    w in HUNDRED -> { current = (if (current == 0.0) 1.0 else current) * 100; lastWasDigits = false }
                    w in THOUSAND -> { total += (if (current == 0.0) 1.0 else current) * 1000; current = 0.0; lastWasDigits = false }
                    w in HALF -> { current += 0.5; lastWasDigits = false }
                    w in QUARTER && any -> { current += 0.25; lastWasDigits = false }
                    wordValue(w) != null -> {
                        val v = wordValue(w)!!
                        if (v >= 1000) { total += v; current = 0.0 } else current += v
                        lastWasDigits = false
                    }
                    w == "و" && any && i + 1 < tokens.size && isNumberToken(bare(tokens[i + 1])) -> {}
                    else -> break
                }
                any = true
                i++
            }
            val value = total + current
            if (any && value > 0) out += Num(value, start, i)
            if (i == start) i++
        }
        return out
    }

    private fun unitOf(token: String): String? {
        val t = token.removePrefix("ال")
        return UNITS.entries.firstOrNull { (_, forms) -> t in forms || token in forms }?.key
    }

    private fun containsWord(tokens: List<String>, norm: String, words: List<String>) =
        words.any { w -> if (w.contains(' ')) norm.contains(w) else tokens.any { it == w || it == "ال$w" || it == "و$w" || it == "ب$w" } }

    private fun findName(norm: String, tokens: List<String>, names: List<String>): String? =
        names.sortedByDescending { it.length }.firstOrNull { name ->
            val n = normalize(name).trim()
            if (n.isEmpty()) return@firstOrNull false
            if (n.contains(' ')) norm.contains(n)
            else tokens.any { t -> t == n || t == "ال$n" || t.removePrefix("ال") == n.removePrefix("ال") || t == "ل$n" || t == "و$n" ||
                t == "لل" + n.removePrefix("ال") || t == "بال" + n.removePrefix("ال") }
        }

    fun parse(
        spoken: String,
        categories: List<String>,
        employees: List<String>,
        knownItems: List<String>,
    ): Result {
        val text = spoken.trim()
        val norm = normalize(text)
        val tokens = norm.split(Regex("\\s+")).filter { it.isNotBlank() }

        if (tokens.firstOrNull() in NOTE_WORDS || norm.startsWith("سجل ملاحظه")) {
            val body = text.split(Regex("\\s+")).drop(if (norm.startsWith("سجل ملاحظه")) 2 else 1).joinToString(" ")
            return Result(Kind.NOTE, text, note = body.ifBlank { text })
        }

        val daysAgo = when {
            norm.contains("قبل امس") || norm.contains("اول امس") || norm.contains("قبل البارحه") -> 2
            containsWord(tokens, norm, listOf("امس", "البارحه", "مبارح")) -> 1
            else -> 0
        }

        val numbers = findNumbers(tokens)
        // A number followed by a unit word is a quantity; one followed by ريال or glued to ب is money.
        var quantity: Double? = null
        var unit = ""
        var unitEnd = -1
        var amount: Double? = null
        for (n in numbers) {
            val next = tokens.getOrNull(n.end)
            val u = next?.let(::unitOf)
            if (u != null && quantity == null) {
                quantity = n.value; unit = u; unitEnd = n.end + 1
            }
        }
        // "كيس فول 5" / "كيسين": a unit word before or without a number.
        if (quantity == null) {
            tokens.forEachIndexed { idx, t ->
                if (quantity == null) {
                    when {
                        t.endsWith("ين") && unitOf(t.dropLast(2)) != null && t !in listOf("كيلوين") -> {
                            quantity = 2.0; unit = unitOf(t.dropLast(2))!!; unitEnd = idx + 1
                        }
                        t.endsWith("تين") && unitOf(t.dropLast(3) + "ه") != null -> {
                            quantity = 2.0; unit = unitOf(t.dropLast(3) + "ه")!!; unitEnd = idx + 1
                        }
                    }
                }
            }
        }
        val money = numbers.filter { n ->
            !(quantity != null && n.value == quantity && unitEnd == n.end + 1)
        }
        amount = money.firstOrNull { n ->
            tokens.getOrNull(n.end)?.let { bare(it) in CURRENCY } == true ||
                tokens[n.start].let { it.startsWith("ب") && it != bare(it) } ||
                tokens.getOrNull(n.start - 1) in listOf("ب", "بـ", "بمبلغ", "مبلغ", "بقيمه", "قيمه", "سعر", "بسعر")
        }?.value ?: money.maxByOrNull { it.value }?.value

        val deliveryApp = DELIVERY_SPOKEN.entries.firstOrNull { (_, forms) -> forms.any { norm.contains(it) } }?.key ?: ""
        val isCard = containsWord(tokens, norm, CARD_WORDS)
        val isCash = containsWord(tokens, norm, CASH_WORDS)
        val incomeWord = containsWord(tokens, norm, INCOME_WORDS)

        val employee = findName(norm, tokens, employees)
        val withdrawalWord = containsWord(tokens, norm, WITHDRAWAL_WORDS)
        val category = findName(norm, tokens, categories)

        val kind = when {
            withdrawalWord && employee != null -> Kind.WITHDRAWAL
            incomeWord || deliveryApp.isNotEmpty() || (isCard && category == null) -> Kind.INCOME
            employee != null && category == null && quantity == null -> Kind.WITHDRAWAL
            else -> Kind.EXPENSE
        }

        if (kind == Kind.INCOME) {
            val method = when {
                deliveryApp.isNotEmpty() || containsWord(tokens, norm, listOf("توصيل", "تطبيق", "تطبيقات")) -> "توصيل"
                isCard -> "شبكة"
                isCash -> "كاش"
                else -> "كاش"
            }
            return Result(Kind.INCOME, text, amount = amount, method = method, deliveryApp = deliveryApp, daysAgo = daysAgo)
        }
        if (kind == Kind.WITHDRAWAL) {
            return Result(Kind.WITHDRAWAL, text, amount = amount, employee = employee, daysAgo = daysAgo)
        }

        // Item: a known item from earlier purchases, else the word after the unit ("كيس فول").
        val itemIndex = if (unitEnd <= 0) -1 else
            (unitEnd until tokens.size).firstOrNull { tokens[it] !in FILLER } ?: -1
        val item = findName(norm, tokens, knownItems)
            ?: tokens.getOrNull(itemIndex)
                ?.takeIf { !isNumberToken(bare(it)) && bare(it) !in CURRENCY && unitOf(it) == null }
                ?.let { t -> (spokenWord(text, itemIndex) ?: t).removePrefix("ال").let { w -> if (w.length > 1) w else t } }
            ?: ""

        return Result(
            Kind.EXPENSE, text,
            amount = amount, quantity = quantity, unit = unit, item = item,
            category = category, daysAgo = daysAgo,
        )
    }

    /** The original (un-normalized) word at [index], so the item keeps the user's spelling. */
    private fun spokenWord(text: String, index: Int): String? {
        val words = text.replace(Regex("[٬،,؟?!:\\-]"), " ").split(Regex("\\s+")).filter { it.isNotBlank() }
        return words.getOrNull(index)
    }
}
