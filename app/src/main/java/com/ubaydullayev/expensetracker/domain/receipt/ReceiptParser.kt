package com.ubaydullayev.expensetracker.domain.receipt

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Chekdan topilgan ma'lumot. Topilmagan maydon - null (foydalanuvchi o'zi kiritadi). */
data class ReceiptData(
    val amount: Double?,
    val merchant: String?,
    /** Sana (kun boshi, millisekund). */
    val date: Long?,
) {
    val isEmpty: Boolean get() = amount == null && merchant == null && date == null
}

/**
 * OCR matnidan (ML Kit) jami summa, sana va do'kon nomini ajratadi.
 * Android'ga bog'liq emas - unit test qilinadi.
 *
 * Summa: avval "JAMI / TOTAL / ITOGO / К ОПЛАТЕ" qatoridagi son; topilmasa - chekdagi eng katta
 * pul summasi (STIR/INN, telefon, chek raqami kabi qatorlar hisobga olinmaydi).
 */
object ReceiptParser {

    /** Jami summa yoziladigan qator belgilari (katta harf, apostrofsiz). */
    private val TOTAL_KEYWORDS = listOf(
        "JAMI", "TOLOVGA", "TOLOV", "TOTAL", "ITOGO", "ITOG", "VSEGO", "K OPLATE",
        "ИТОГО", "ИТОГ", "ВСЕГО", "К ОПЛАТЕ", "AMOUNT DUE", "GRAND TOTAL", "SUMMA JAMI",
    )

    /** Jami summa emas: oraliq jami, soliq, qaytim. */
    private val NOT_TOTAL = listOf(
        "SUBTOTAL", "SUB TOTAL", "QQS", "NDS", "НДС", "VAT", "TAX", "QAYTIM", "СДАЧА", "CHANGE",
        "CHEGIRMA", "СКИДКА", "DISCOUNT",
    )

    /**
     * Bu qatorlardagi sonlar pul emas (STIR, telefon, chek/terminal raqami, karta).
     * Butun so'z bo'yicha: "ID" "PAID" ichida topilmasin. (?U) - kirill harflari ham so'z harfi.
     */
    private val NOT_MONEY = Regex(
        "(?U)\\b(STIR|INN|ИНН|TEL|ТЕЛ|PHONE|FISKAL\\w*|ФИСКАЛ\\w*|ФП|FP|ZN|ЗН|KKM|ККМ|RRN|" +
            "TERMINAL|ТЕРМИНАЛ|ID|SMENA|СМЕНА|QR|KARTA|CARD|КАРТА)\\b|№|\\*\\*"
    )

    /** Do'kon nomi bo'la olmaydigan qatorlar. */
    private val NOT_MERCHANT = listOf(
        "CHEK", "ЧЕК", "KASSA", "КАССА", "KASSIR", "КАССИР", "STIR", "INN", "ИНН", "TEL", "ТЕЛ",
        "XUSH KELIBSIZ", "ДОБРО ПОЖАЛОВАТЬ", "WELCOME", "FISKAL", "ФИСКАЛ", "SANA", "DATE", "ДАТА",
        "MANZIL", "АДРЕС", "ADDRESS", "SAVDO CHEKI", "TOVAR", "ТОВАР",
    )

    private val LEGAL_FORMS = Regex(
        "^(MCHJ|MChJ|OOO|ООО|LLC|XK|ИП|ЧП|AJ|АО|QK|YaTT|YATT)\\s+|\\s+(MCHJ|MChJ|OOO|ООО|LLC|XK|AJ|АО|QK)$",
        RegexOption.IGNORE_CASE
    )

    /** "125 000,00", "125,000.00", "12.99", "1 250 000" */
    private val NUMBER = Regex("\\d[\\d \\u00A0.,']*\\d|\\d")

    private val DATE_DMY = Regex("\\b(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4}|\\d{2})\\b")
    private val DATE_YMD = Regex("\\b(\\d{4})[./-](\\d{1,2})[./-](\\d{1,2})\\b")

    fun parse(
        text: String,
        now: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ReceiptData {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return ReceiptData(
            amount = findTotal(lines),
            merchant = findMerchant(lines),
            date = findDate(lines, now, timeZone),
        )
    }

    // ---------------- Summa ----------------

    fun findTotal(lines: List<String>): Double? {
        // 1) "JAMI" qatori: shu qatordagi yoki keyingi qatordagi son
        for ((i, raw) in lines.withIndex()) {
            val key = normalize(raw)
            if (TOTAL_KEYWORDS.none { key.contains(it) } || NOT_TOTAL.any { key.contains(it) }) continue
            amountsIn(raw).maxOrNull()?.let { return it }
            lines.getOrNull(i + 1)?.let { next -> amountsIn(next).maxOrNull()?.let { return it } }
        }
        // 2) Eng katta pul summasi
        return lines
            .filterNot { NOT_MONEY.containsMatchIn(normalize(it)) }
            .filterNot { DATE_DMY.containsMatchIn(it) || DATE_YMD.containsMatchIn(it) }
            .flatMap { amountsIn(it, requireMoneyShape = true) }
            .maxOrNull()
    }

    /**
     * Qatordagi pul summalari. [requireMoneyShape] - faqat kasr qismi yoki minglik ajratkichi bor
     * sonlar (oddiy "3" yoki "12" - miqdor/raqam bo'lishi mumkin).
     */
    fun amountsIn(line: String, requireMoneyShape: Boolean = false): List<Double> =
        NUMBER.findAll(line.replace(TIME, " ")).mapNotNull { match ->
            val token = match.value.trim().trimEnd('.', ',', '\'', ' ')
            if (requireMoneyShape && !token.any { it in ".,  '" }) return@mapNotNull null
            parseNumber(token)
        }.filter { it > 0.0 && it < 1_000_000_000.0 }.toList()

    private val TIME = Regex("\\b\\d{1,2}:\\d{2}(:\\d{2})?\\b")

    /** Ajratkichlarni aniqlab songa aylantiradi. Uzun raqam qatorlari (STIR, karta) rad etiladi. */
    fun parseNumber(token: String): Double? {
        val compact = token.replace(" ", "").replace(" ", "").replace("'", "")
        if (compact.isEmpty() || compact.count { it.isDigit() } > 12) return null
        val lastDot = compact.lastIndexOf('.')
        val lastComma = compact.lastIndexOf(',')
        val normalized = when {
            lastDot >= 0 && lastComma >= 0 -> {
                // Ikkalasi bor: oxirgisi - kasr ajratkichi
                val decimal = if (lastDot > lastComma) '.' else ','
                val grouping = if (decimal == '.') ',' else '.'
                compact.replace(grouping.toString(), "").replace(decimal, '.')
            }
            lastDot >= 0 || lastComma >= 0 -> {
                val sep = if (lastDot >= 0) '.' else ','
                val count = compact.count { it == sep }
                val digitsAfter = compact.length - compact.lastIndexOf(sep) - 1
                // "125.000" yoki "1,250,000" - minglik; "12.50" / "12,5" - kasr
                if (count > 1 || digitsAfter == 3) compact.replace(sep.toString(), "")
                else compact.replace(sep, '.')
            }
            else -> {
                // Ajratkichsiz uzun son (>9 raqam) - pul emas (STIR, chek raqami)
                if (compact.length > 9) return null
                compact
            }
        }
        return normalized.toDoubleOrNull()
    }

    // ---------------- Sana ----------------

    fun findDate(lines: List<String>, now: Long, timeZone: TimeZone): Long? {
        val earliest = now - 2L * 366 * 24 * 60 * 60 * 1000
        val latest = now + 24L * 60 * 60 * 1000
        for (line in lines) {
            val candidates = DATE_YMD.findAll(line).map { m ->
                Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
            } + DATE_DMY.findAll(line).map { m ->
                val y = m.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
                Triple(y, m.groupValues[2].toInt(), m.groupValues[1].toInt())
            }
            for ((y, month, d) in candidates) {
                if (month !in 1..12 || d !in 1..31) continue
                val cal = Calendar.getInstance(timeZone).apply {
                    clear()
                    set(y, month - 1, 1)
                }
                if (d > cal.getActualMaximum(Calendar.DAY_OF_MONTH)) continue
                cal.set(Calendar.DAY_OF_MONTH, d)
                if (cal.timeInMillis in earliest..latest) return cal.timeInMillis
            }
        }
        return null
    }

    // ---------------- Do'kon nomi ----------------

    fun findMerchant(lines: List<String>): String? {
        for (raw in lines.take(5)) {
            val key = normalize(raw)
            if (NOT_MERCHANT.any { key.contains(it) }) continue
            val letters = raw.count { it.isLetter() }
            val digits = raw.count { it.isDigit() }
            if (letters < 3 || digits > letters) continue
            val cleaned = raw
                .replace(Regex("[\"«»“”*=#_]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .replace(LEGAL_FORMS, "")
                .trim(' ', '-', ',', '.')
            if (cleaned.count { it.isLetter() } < 3) continue
            return prettify(cleaned).take(40)
        }
        return null
    }

    /** "KORZINKA" -> "Korzinka"; aralash harfli nomlar ("iMarket") o'zgarmaydi. */
    private fun prettify(name: String): String {
        val isAllCaps = name.filter { it.isLetter() }.all { it.isUpperCase() }
        if (!isAllCaps) return name
        return name.lowercase(Locale.ROOT).split(' ').joinToString(" ") { word ->
            word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        }
    }

    /** Katta harf, apostroflarsiz: "Jami to'lov" -> "JAMI TOLOV". */
    private fun normalize(line: String): String =
        line.uppercase(Locale.ROOT).replace(Regex("[’'`ʻʼ‘]"), "")
}
