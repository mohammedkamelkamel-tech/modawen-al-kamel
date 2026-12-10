package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.AccountEntity
import com.example.model.TransactionType
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.InputStream
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class PdfReportSection(
  val labelAr: String,
  val defaultTransactionType: TransactionType,
) {
  COLLECTION("تقرير التحصيل", TransactionType.CREDIT),
  DISTRIBUTION_DETAILS("تفاصيل التوزيع", TransactionType.DEBIT),
  DISTRIBUTION("قيمة التوزيع لكل محل", TransactionType.DEBIT),
  GENERAL("تقرير مستورد", TransactionType.DEBIT),
}

data class ParsedPdfEntry(
  val shopName: String,
  val amount: Double,
  val cardDetails: String,
  val formattedDetails: String,
  val transactionType: TransactionType,
  val section: PdfReportSection,
  val pageNumber: Int,
)

data class ParsedPdfReport(
  val reportTitle: String,
  val reportDateString: String?,
  val reportDateMillis: Long,
  val entries: List<ParsedPdfEntry>,
  val rawExtractedPreview: String = "",
)

data class AccountMatchCandidate(
  val account: AccountEntity,
  val isExactMatch: Boolean,
)

object SmartPdfReportParser {

  const val DEFAULT_COLLECTOR_PHRASE = "بيد محمد ثابت"

  private val DATE_REGEX = Regex("""(?:التاريخ|تاريخ)\s*[:：]?\s*(\d{4}[-/]\d{1,2}[-/]\d{1,2}|\d{1,2}[-/]\d{1,2}[-/]\d{4})""")
  private val FALLBACK_DATE_REGEX = Regex("""(\d{4}[-/]\d{1,2}[-/]\d{1,2}|\d{1,2}[-/]\d{1,2}[-/]\d{4})""")
  private val CARDS_REGEX = Regex("""(?<!\d)(\d{1,4}(?:\s*[-–—]\s*\d{1,4}){2,5})(?!\d)""")
  private val CURRENCY_WORDS = setOf("ريال", "ر.ي", "ر.س", "دولار", "سعودي", "يمني")
  private val AMOUNT_WITH_CURRENCY_REGEX = Regex("""(\d{1,3}(?:,\d{3})+|\d+(?:\.\d+)?)""")
  private val PURE_AMOUNT_REGEX = Regex("""^(?:(?:ريال|ر\.ي|ر\.س|دولار|سعودي|يمني)\s*)?(\d{1,3}(?:,\d{3})+|\d+(?:\.\d+)?)(?:\s*(?:ريال|ر\.ي|ر\.س|دولار|سعودي|يمني))?$""")

  private val IGNORED_KEYWORDS = listOf(
    "الكامل للتوزيع",
    "الصفحة الأولى",
    "الصفحة الاولى",
    "الصفحة الثانية",
    "الصفحة الثالثة",
    "تقرير التحصيل",
    "تفاصيل التوزيع",
    "قيمة التوزيع",
    "ترتيب الأعداد",
    "ترتيب الاعداد",
    "لنسخ التفاصيل",
    "اضغط مطولا",
    "تحديد الكل",
    "إجمالي",
    "اجمالي",
    "المجموع",
    "التاريخ",
    "الوقت",
    "عدد الكروت",
  )

  private val OPTIONAL_SHOP_PREFIXES = listOf(
    "بقالة ",
    "بقاله ",
    "سوبر ماركت ",
    "سوبرماركت ",
    "تموينات ",
    "محل ",
    "مؤسسة ",
    "مؤسسه ",
    "شركة ",
    "شركه ",
    "محطة ",
    "محطه ",
  )

  fun parseFromUri(
    context: Context,
    uri: Uri,
    collectorPhrase: String = DEFAULT_COLLECTOR_PHRASE,
  ): ParsedPdfReport {
    PDFBoxResourceLoader.init(context.applicationContext)
    val stream = context.contentResolver.openInputStream(uri)
      ?: throw IllegalStateException("تعذر فتح ملف الـ PDF المحدد")
    return stream.use { parseFromInputStream(it, collectorPhrase) }
  }

  fun parseFromInputStream(
    inputStream: InputStream,
    collectorPhrase: String = DEFAULT_COLLECTOR_PHRASE,
  ): ParsedPdfReport {
    PDDocument.load(inputStream).use { document ->
      val pageCount = document.numberOfPages.coerceAtLeast(1)
      val pagesStreamOrder = mutableListOf<String>()
      val pagesVisualOrder = mutableListOf<String>()

      val stripper = PDFTextStripper().apply {
        sortByPosition = false
      }
      val visualStripper = PDFTextStripper().apply {
        sortByPosition = true
      }

      for (page in 1..pageCount) {
        stripper.startPage = page
        stripper.endPage = page
        pagesStreamOrder += stripper.getText(document).orEmpty()

        visualStripper.startPage = page
        visualStripper.endPage = page
        pagesVisualOrder += visualStripper.getText(document).orEmpty()
      }

      val primary = parseExtractedPages(pagesStreamOrder, collectorPhrase)
      if (primary.entries.isNotEmpty()) return primary

      return parseExtractedPages(pagesVisualOrder, collectorPhrase)
    }
  }

  fun parseExtractedPages(
    pagesText: List<String>,
    collectorPhrase: String = DEFAULT_COLLECTOR_PHRASE,
    referenceTimeMillis: Long = System.currentTimeMillis(),
  ): ParsedPdfReport {
    val normalizedPages = pagesText.map(::normalizePdfText)
    val combinedText = normalizedPages.joinToString("\n")
    val reportDateStr = extractDateString(combinedText)
    val reportDateMillis = parseDateMillis(reportDateStr, referenceTimeMillis)
    val reportTitle = extractTitle(combinedText)

    val cardDetailsMap = LinkedHashMap<String, String>()
    val distributionEntries = mutableListOf<ParsedPdfEntry>()
    val collectionEntries = mutableListOf<ParsedPdfEntry>()
    val generalEntries = mutableListOf<ParsedPdfEntry>()

    normalizedPages.forEachIndexed { pageIndex, pageText ->
      val pageNumber = pageIndex + 1
      val section = detectSection(pageText)
      val lines = pageText.lines().map { it.trim() }.filter { it.isNotEmpty() }

      when (section) {
        PdfReportSection.DISTRIBUTION_DETAILS -> {
          extractCardDetailsOnly(lines).forEach { (shop, cards) ->
            val normKey = normalizeArabicName(shop)
            cardDetailsMap[normKey] = cards
            val strippedKey = stripShopPrefix(normKey)
            if (strippedKey.isNotBlank() && !cardDetailsMap.containsKey(strippedKey)) {
              cardDetailsMap[strippedKey] = cards
            }
          }
        }
        PdfReportSection.DISTRIBUTION -> {
          distributionEntries += extractEntriesFromLines(
            lines = lines,
            section = PdfReportSection.DISTRIBUTION,
            pageNumber = pageNumber,
            defaultType = PdfReportSection.DISTRIBUTION.defaultTransactionType,
            collectorPhrase = collectorPhrase,
          )
        }
        PdfReportSection.COLLECTION -> {
          collectionEntries += extractEntriesFromLines(
            lines = lines,
            section = PdfReportSection.COLLECTION,
            pageNumber = pageNumber,
            defaultType = PdfReportSection.COLLECTION.defaultTransactionType,
            collectorPhrase = collectorPhrase,
          )
        }
        PdfReportSection.GENERAL -> {
          generalEntries += extractEntriesFromLines(
            lines = lines,
            section = PdfReportSection.GENERAL,
            pageNumber = pageNumber,
            defaultType = PdfReportSection.GENERAL.defaultTransactionType,
            collectorPhrase = collectorPhrase,
          )
        }
      }
    }

    // إثراء قيود التوزيع (عليه) بتفاصيل أعداد الكروت من قسم تفاصيل التوزيع مع إلحاق عبارة التفاصيل
    val enrichedDistribution = distributionEntries.map { entry ->
      val resolvedCards = if (entry.cardDetails.isBlank()) {
        findCardDetailsForShop(entry.shopName, cardDetailsMap).orEmpty()
      } else {
        entry.cardDetails
      }
      entry.copy(
        cardDetails = resolvedCards,
        formattedDetails = formatAutoDetails(resolvedCards, collectorPhrase),
        transactionType = TransactionType.DEBIT,
      )
    }

    // ضبط قيود التحصيل (له) بعبارة التفاصيل المحددة فقط دون خلطها بأعداد كروت التوزيع
    val enrichedCollection = collectionEntries.map { entry ->
      entry.copy(
        cardDetails = "",
        formattedDetails = formatAutoDetails("", collectorPhrase),
        transactionType = TransactionType.CREDIT,
      )
    }

    val allEntries = buildList {
      addAll(enrichedCollection)
      addAll(enrichedDistribution)
      addAll(generalEntries)
    }

    return ParsedPdfReport(
      reportTitle = reportTitle,
      reportDateString = reportDateStr,
      reportDateMillis = reportDateMillis,
      entries = allEntries,
      rawExtractedPreview = combinedText.take(1500),
    )
  }

  fun formatAutoDetails(
    cardDetails: String,
    collectorPhrase: String = DEFAULT_COLLECTOR_PHRASE,
  ): String {
    val normalizedCards = normalizeCardDetails(cardDetails)
    val suffix = collectorPhrase.trim().ifBlank { DEFAULT_COLLECTOR_PHRASE }
    return if (normalizedCards.isNotBlank()) {
      "$normalizedCards $suffix"
    } else {
      suffix
    }
  }

  fun normalizeCardDetails(rawCards: String): String {
    val clean = normalizePdfText(rawCards)
    if (clean.isBlank()) return ""
    val parts = clean.split(Regex("""\s*[-–—]\s*"""))
      .map { it.trim() }
      .filter { it.isNotEmpty() && it.all(Char::isDigit) }
    return if (parts.size >= 3) {
      parts.joinToString(" - ")
    } else {
      clean
    }
  }

  fun matchAccount(shopName: String, accounts: List<AccountEntity>): AccountMatchCandidate? {
    val targetFull = normalizeArabicName(shopName)
    if (targetFull.isBlank()) return null

    // 1. مطابقة تامة بعد التطبيع
    accounts.firstOrNull { normalizeArabicName(it.name) == targetFull }?.let {
      return AccountMatchCandidate(account = it, isExactMatch = true)
    }

    // 2. مطابقة مع إزالة البادئات الشائعة (مثل بقالة، محل...)
    val targetStripped = stripShopPrefix(targetFull)
    accounts.firstOrNull {
      val accNorm = normalizeArabicName(it.name)
      accNorm == targetStripped || stripShopPrefix(accNorm) == targetStripped
    }?.let {
      return AccountMatchCandidate(account = it, isExactMatch = true)
    }

    // 3. مطابقة جزئية غير ملتبسة إذا كان الاسم بطول كافٍ
    if (targetStripped.length >= 3) {
      val partials = accounts.filter { acc ->
        val accStripped = stripShopPrefix(normalizeArabicName(acc.name))
        accStripped.length >= 3 && (accStripped.contains(targetStripped) || targetStripped.contains(accStripped))
      }
      if (partials.size == 1) {
        return AccountMatchCandidate(account = partials.first(), isExactMatch = false)
      }
    }

    return null
  }

  fun normalizeArabicName(raw: String): String {
    val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC)
    val sb = StringBuilder(nfkc.length)
    for (ch in nfkc) {
      when {
        ch in '\u064B'..'\u065F' || ch == '\u0670' || ch == '\u0640' -> Unit // تشكيل وتطويل
        ch == '\u200E' || ch == '\u200F' || ch in '\u202A'..'\u202E' || ch in '\u2066'..'\u2069' -> Unit
        ch == 'أ' || ch == 'إ' || ch == 'آ' -> sb.append('ا')
        ch == 'ة' -> sb.append('ه')
        ch == 'ى' -> sb.append('ي')
        ch in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
        ch in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
        ch.isLetterOrDigit() || ch.isWhitespace() -> sb.append(ch.lowercaseChar())
        else -> sb.append(' ')
      }
    }
    return sb.toString().trim().replace(Regex("""\s+"""), " ")
  }

  private fun stripShopPrefix(normalizedName: String): String {
    var result = normalizedName
    for (prefix in OPTIONAL_SHOP_PREFIXES) {
      val normPrefix = normalizeArabicName(prefix) + " "
      if (result.startsWith(normPrefix) && result.length > normPrefix.length + 1) {
        result = result.removePrefix(normPrefix).trim()
      }
    }
    return result
  }

  private fun findCardDetailsForShop(
    shopName: String,
    cardDetailsMap: Map<String, String>,
  ): String? {
    if (cardDetailsMap.isEmpty()) return null
    val norm = normalizeArabicName(shopName)
    cardDetailsMap[norm]?.let { return it }
    val stripped = stripShopPrefix(norm)
    cardDetailsMap[stripped]?.let { return it }
    return cardDetailsMap.entries.firstOrNull { (key, _) ->
      stripShopPrefix(key) == stripped
    }?.value
  }

  private fun detectSection(pageText: String): PdfReportSection {
    val norm = normalizeArabicName(pageText)
    return when {
      norm.contains("قيمه التوزيع") || norm.contains("الصفحه الثالثه") -> PdfReportSection.DISTRIBUTION
      norm.contains("تفاصيل التوزيع") || norm.contains("الصفحه الثانيه") || norm.contains("عدد الكروت") -> PdfReportSection.DISTRIBUTION_DETAILS
      norm.contains("تقرير التحصيل") || norm.contains("الصفحه الاولي") -> PdfReportSection.COLLECTION
      else -> PdfReportSection.GENERAL
    }
  }

  private fun extractCardDetailsOnly(lines: List<String>): List<Pair<String, String>> {
    val result = mutableListOf<Pair<String, String>>()
    var currentShop: String? = null
    for (line in lines) {
      if (isNoiseLine(line)) continue
      val cards = extractCardsToken(line)
      if (cards != null) {
        val inlineShop = line.replace(CARDS_REGEX, "").trim()
        val shop = inlineShop.takeIf { isValidShopName(it) } ?: currentShop
        if (shop != null) {
          result += shop to cards
          currentShop = null
        }
      } else if (isValidShopName(line)) {
        currentShop = line
      }
    }
    return result
  }

  private fun extractEntriesFromLines(
    lines: List<String>,
    section: PdfReportSection,
    pageNumber: Int,
    defaultType: TransactionType,
    collectorPhrase: String,
  ): List<ParsedPdfEntry> {
    val entries = mutableListOf<ParsedPdfEntry>()
    var pendingShop: String? = null
    var pendingAmount: Double? = null

    fun flushPending(cards: String = "") {
      val shop = pendingShop
      val amount = pendingAmount
      if (shop != null && amount != null && amount > 0.0) {
        val normCards = normalizeCardDetails(cards)
        entries += ParsedPdfEntry(
          shopName = shop,
          amount = amount,
          cardDetails = normCards,
          formattedDetails = formatAutoDetails(normCards, collectorPhrase),
          transactionType = defaultType,
          section = section,
          pageNumber = pageNumber,
        )
      }
      pendingShop = null
      pendingAmount = null
    }

    for (rawLine in lines) {
      val line = rawLine.trim()
      if (line.isEmpty() || isNoiseLine(line)) continue

      // محاولة التحقق من وجود تفاصيل كروت في السطر
      val cardsMatch = CARDS_REGEX.find(line)
      val cardsToken = cardsMatch?.value?.takeIf { !isDateLike(it) }?.let(::normalizeCardDetails)

      // إذا كان لدينا اسم محل ومبلغ منتظر، وجاء سطر الكروت
      if (pendingShop != null && pendingAmount != null && cardsToken != null) {
        val remainder = line.replace(CARDS_REGEX, "").trim()
        if (remainder.isEmpty()) {
          flushPending(cards = cardsToken)
          continue
        }
      }

      // فحص السطر الذي يجمع بين اسم المحل والمبلغ (وربما الكروت) في نفس السطر
      val inlineParsed = parseSingleLineEntry(line)
      if (inlineParsed != null) {
        flushPending()
        val (shop, amount, inlineCards) = inlineParsed
        if (inlineCards.isNotEmpty()) {
          entries += ParsedPdfEntry(
            shopName = shop,
            amount = amount,
            cardDetails = inlineCards,
            formattedDetails = formatAutoDetails(inlineCards, collectorPhrase),
            transactionType = defaultType,
            section = section,
            pageNumber = pageNumber,
          )
        } else {
          pendingShop = shop
          pendingAmount = amount
        }
        continue
      }

      // سطر مبلغ مستقل (مثل: 5,850 ريال)
      val pureAmount = extractPureAmount(line)
      if (pureAmount != null && pendingShop != null) {
        if (pendingAmount != null) {
          // مبلغ جديد يعني بدء سجل جديد بدون اسم متوقع
          flushPending()
        } else {
          pendingAmount = pureAmount
        }
        continue
      }

      // سطر اسم محل
      if (isValidShopName(line)) {
        if (pendingShop != null && pendingAmount != null) {
          flushPending()
        }
        pendingShop = cleanShopName(line)
        pendingAmount = null
      }
    }

    flushPending()
    return entries
  }

  private fun parseSingleLineEntry(line: String): Triple<String, Double, String>? {
    val cardsMatch = CARDS_REGEX.find(line)?.takeIf { !isDateLike(it.value) }
    val cards = cardsMatch?.value?.let(::normalizeCardDetails).orEmpty()
    val lineWithoutCards = if (cardsMatch != null) {
      line.replace(cardsMatch.value, " ")
    } else {
      line
    }

    val amountMatch = AMOUNT_WITH_CURRENCY_REGEX.find(lineWithoutCards) ?: return null
    val amountVal = amountMatch.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
    if (amountVal <= 0.0) return null

    val shopCandidate = stripCurrencyTokens(lineWithoutCards.removeRange(amountMatch.range))

    if (!isValidShopName(shopCandidate)) return null
    return Triple(cleanShopName(shopCandidate), amountVal, cards)
  }

  private fun stripCurrencyTokens(text: String): String {
    var cleaned = text
    for (currency in CURRENCY_WORDS) {
      cleaned = cleaned.replace(currency, " ")
    }
    return cleaned.replace(Regex("""\s+"""), " ").trim()
  }

  private fun extractCardsToken(line: String): String? {
    val match = CARDS_REGEX.find(line) ?: return null
    if (isDateLike(match.value)) return null
    return normalizeCardDetails(match.value)
  }

  private fun extractPureAmount(line: String): Double? {
    val match = PURE_AMOUNT_REGEX.matchEntire(line.trim()) ?: return null
    val parsed = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
    return parsed.takeIf { it > 0.0 }
  }

  private fun isDateLike(token: String): Boolean {
    val compact = token.replace(" ", "")
    return Regex("""^\d{4}[-/]\d{1,2}[-/]\d{1,2}$""").matches(compact) ||
      Regex("""^\d{1,2}[-/]\d{1,2}[-/]\d{4}$""").matches(compact)
  }

  private fun isNoiseLine(line: String): Boolean {
    val norm = normalizeArabicName(line)
    if (norm.isBlank()) return true
    if (norm in CURRENCY_WORDS) return true
    if (IGNORED_KEYWORDS.any { norm.contains(normalizeArabicName(it)) }) return true
    if (Regex("""^(?:pm|am)?\s*\d{1,2}:\d{2}\s*(?:pm|am)?$""", RegexOption.IGNORE_CASE).matches(line.trim())) {
      return true
    }
    if (isDateLike(line.trim())) return true
    return false
  }

  private fun isValidShopName(text: String): Boolean {
    val clean = cleanShopName(text)
    if (clean.length < 2) return false
    if (clean in CURRENCY_WORDS) return false
    if (isNoiseLine(clean)) return false
    if (CARDS_REGEX.containsMatchIn(clean) && clean.replace(CARDS_REGEX, "").trim().isEmpty()) return false
    if (PURE_AMOUNT_REGEX.matches(clean)) return false
    return clean.any { it.isLetter() }
  }

  private fun cleanShopName(raw: String): String {
    return raw.trim()
      .trim(':', '-', '•', '|')
      .replace(Regex("""\s+"""), " ")
      .trim()
  }

  private fun extractTitle(text: String): String {
    val firstMeaningful = text.lines()
      .map { it.trim() }
      .firstOrNull { it.contains("الكامل") || it.contains("تقرير") }
    return firstMeaningful ?: "تقرير PDF مستورد"
  }

  private fun extractDateString(text: String): String? {
    val explicit = DATE_REGEX.find(text)?.groupValues?.getOrNull(1)
    val raw = (explicit ?: FALLBACK_DATE_REGEX.find(text)?.groupValues?.getOrNull(1))
      ?.replace('/', '-')
      ?: return null

    val dmyMatch = Regex("""^(\d{1,2})-(\d{1,2})-(\d{4})$""").matchEntire(raw)
    return if (dmyMatch != null) {
      val day = dmyMatch.groupValues[1].padStart(2, '0')
      val month = dmyMatch.groupValues[2].padStart(2, '0')
      val year = dmyMatch.groupValues[3]
      "$year-$month-$day"
    } else {
      raw
    }
  }

  /**
   * Combines the calendar date (year/month/day) of [reportDateMillis] with the
   * current wall-clock time (hour/minute/second/millisecond) of [referenceTimeMillis].
   */
  fun combineReportDateWithTime(
    reportDateMillis: Long,
    referenceTimeMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Long {
    val dateCal = Calendar.getInstance(timeZone).apply {
      timeInMillis = reportDateMillis
    }
    val timeCal = Calendar.getInstance(timeZone).apply {
      timeInMillis = referenceTimeMillis
    }
    return Calendar.getInstance(timeZone).apply {
      clear()
      set(Calendar.YEAR, dateCal.get(Calendar.YEAR))
      set(Calendar.MONTH, dateCal.get(Calendar.MONTH))
      set(Calendar.DAY_OF_MONTH, dateCal.get(Calendar.DAY_OF_MONTH))
      set(Calendar.HOUR_OF_DAY, timeCal.get(Calendar.HOUR_OF_DAY))
      set(Calendar.MINUTE, timeCal.get(Calendar.MINUTE))
      set(Calendar.SECOND, timeCal.get(Calendar.SECOND))
      set(Calendar.MILLISECOND, timeCal.get(Calendar.MILLISECOND))
    }.timeInMillis
  }

  /**
   * Generates deterministic timestamps for a batch of imported PDF transactions,
   * preserving the PDF report's date while applying the real device posting time
   * (hour/minute/second) without rolling over midnight into the next day.
   */
  fun buildBatchPostingTimestamps(
    reportDateMillis: Long,
    itemCount: Int,
    postingTimeMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): List<Long> {
    if (itemCount <= 0) return emptyList()
    val combined = combineReportDateWithTime(
      reportDateMillis = reportDateMillis,
      referenceTimeMillis = postingTimeMillis,
      timeZone = timeZone,
    )
    val dayStart = Calendar.getInstance(timeZone).apply {
      timeInMillis = combined
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val dayEnd = Calendar.getInstance(timeZone).apply {
      timeInMillis = combined
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    }.timeInMillis
    val maxOffset = (itemCount - 1).toLong()
    val safeBase = combined.coerceAtMost((dayEnd - maxOffset).coerceAtLeast(dayStart))
    return List(itemCount) { index ->
      (safeBase + index.toLong()).coerceAtMost(dayEnd)
    }
  }

  private fun parseDateMillis(
    dateStr: String?,
    referenceTimeMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Long {
    if (dateStr.isNullOrBlank()) return referenceTimeMillis
    return runCatching {
      val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        isLenient = false
        this.timeZone = timeZone
      }.parse(dateStr) ?: return@runCatching referenceTimeMillis
      combineReportDateWithTime(
        reportDateMillis = parsed.time,
        referenceTimeMillis = referenceTimeMillis,
        timeZone = timeZone,
      )
    }.getOrElse { referenceTimeMillis }
  }

  fun normalizePdfText(raw: String): String {
    val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC)
    val sb = StringBuilder(nfkc.length)
    for (ch in nfkc) {
      when {
        ch == '\u200E' || ch == '\u200F' || ch in '\u202A'..'\u202E' || ch in '\u2066'..'\u2069' -> Unit
        ch == '\u0640' -> Unit
        ch in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
        ch in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
        ch == '٬' -> sb.append(',')
        ch == '٫' -> sb.append('.')
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }
}
