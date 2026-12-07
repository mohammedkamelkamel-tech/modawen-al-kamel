package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.AccountSummary
import com.example.model.AppSettingsEntity
import com.example.model.LedgerTotals
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import com.example.model.TransactionWithBalance
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

enum class ReportType(val titleAr: String, val isAccountLevel: Boolean = false) {
  TOTAL_AMOUNTS("إجمالي المبالغ"),
  ALL_DETAILS("تفاصيل جميع المبالغ"),
  MONTHLY_TOTALS("إجمالي المبالغ شهرياً"),
  CATEGORIES_AND_CURRENCIES("إجمالي التصنيفات والعملات"),
  CATEGORY_MONTHLY("تفصيلي المبالغ شهرياً للتصنيف الحالي"),
  ACCOUNT_STATEMENT("تقرير كشف الحساب", isAccountLevel = true),
  ACCOUNT_STATEMENT_MONTHLY("تقرير كشف حساب شهري", isAccountLevel = true),
}

enum class ReportSortOption(val labelAr: String) {
  RECENT("الترتيب الافتراضي"),
  ALPHABETICAL("حسب الاسم أبجدياً"),
  HIGHEST_DEBIT("الأعلى مديونية (عليه)"),
  HIGHEST_CREDIT("الأعلى رصيداً (له)"),
}

enum class ReportExportFormat {
  PDF,
  EXCEL_CSV,
  WHATSAPP,
}

data class ReportRequest(
  val reportType: ReportType,
  val sortOption: ReportSortOption = ReportSortOption.RECENT,
  val startTimestamp: Long? = null,
  val endTimestamp: Long? = null,
)

internal data class ReportRowData(
  val col1: String,
  val col2: String,
  val col3: String,
  val col4: String,
)

private data class PdfTableSpec(
  val headers: List<String>,
  val rows: List<ReportRowData>,
  val columnWeights: List<Float>,
  val columnAlignments: List<Paint.Align>,
)

internal data class PdfTotalsSpec(
  val totalCredit: Double,
  val totalDebit: Double,
  val netBalance: Double,
  val currencyName: String,
)

object ReportExporter {

  private const val PAGE_WIDTH = 595
  private const val PAGE_HEIGHT = 842
  private const val MARGIN_X = 24f
  private const val TABLE_WIDTH = PAGE_WIDTH - (MARGIN_X * 2f)
  private const val HEADER_ROW_HEIGHT = 24f
  private const val DATA_ROW_HEIGHT = 22f
  private const val FOOTER_LINE_Y = PAGE_HEIGHT - 36f
  private const val SUMMARY_BOX_HEIGHT = 42f
  private const val SIGN_STAMP_HEIGHT = 94f

  fun generateDashboardPdfReport(
    context: Context,
    request: ReportRequest,
    accounts: List<AccountSummary>,
    transactions: List<TransactionEntity>,
    totals: LedgerTotals,
    settings: AppSettingsEntity,
    currencyName: String,
    categoryName: String? = null,
  ): File {
    val sortedAccounts = sortAccounts(accounts, request.sortOption)
    val accountMap = sortedAccounts.associateBy { it.id }
    val filteredTx = transactions.filter { it.accountId in accountMap.keys }

    val tableSpec = buildDashboardTableSpec(
      request = request,
      accounts = sortedAccounts,
      transactions = filteredTx,
      accountMap = accountMap,
      settings = settings,
    )

    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(exportsDir, "modawen_report_$timestamp.pdf")

    val reportTitle = buildDashboardReportTitle(
      reportType = request.reportType,
      categoryName = categoryName,
      currencyName = currencyName,
    )
    val subtitleParts = buildList {
      val range = formatRangeLabel(request.startTimestamp, request.endTimestamp)
      if (range.isNotBlank()) add(range)
      if (!categoryName.isNullOrBlank()) add("العملة: $currencyName")
    }

    writeBrandedTablePdf(
      context = context,
      file = file,
      reportTitle = reportTitle,
      subtitleText = subtitleParts.joinToString("  •  "),
      tableSpec = tableSpec,
      totalsSpec = PdfTotalsSpec(
        totalCredit = totals.totalCredit,
        totalDebit = totals.totalDebit,
        netBalance = totals.netBalance,
        currencyName = currencyName,
      ),
      settings = settings,
    )
    return file
  }

  fun generateDashboardCsvReport(
    context: Context,
    request: ReportRequest,
    accounts: List<AccountSummary>,
    transactions: List<TransactionEntity>,
    totals: LedgerTotals,
    settings: AppSettingsEntity,
  ): File {
    val sortedAccounts = sortAccounts(accounts, request.sortOption)
    val accountMap = sortedAccounts.associateBy { it.id }
    val filteredTx = transactions.filter { it.accountId in accountMap.keys }

    val tableSpec = buildDashboardTableSpec(
      request = request,
      accounts = sortedAccounts,
      transactions = filteredTx,
      accountMap = accountMap,
      settings = settings,
    )

    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(exportsDir, "modawen_report_$timestamp.csv")

    val sb = StringBuilder()
    sb.append('\uFEFF')
    sb.append("${escapeCsv(request.reportType.titleAr)},${escapeCsv(formatRangeLabel(request.startTimestamp, request.endTimestamp))}\n")
    sb.append(tableSpec.headers.joinToString(",") { escapeCsv(it) }).append('\n')
    tableSpec.rows.forEach { row ->
      sb.append(
        listOf(row.col1, row.col2, row.col3, row.col4).joinToString(",") { escapeCsv(it) }
      ).append('\n')
    }
    sb.append("الإجمالي,${settings.creditLabel}: ${totals.totalCredit},${settings.debitLabel}: ${totals.totalDebit},الصافي: ${totals.netBalance}\n")
    file.writeText(sb.toString(), Charsets.UTF_8)
    return file
  }

  fun buildDashboardWhatsAppSummary(
    request: ReportRequest,
    accounts: List<AccountSummary>,
    totals: LedgerTotals,
    settings: AppSettingsEntity,
    currencyName: String,
  ): String {
    val header = settings.businessNameAr.ifBlank { settings.msgBusinessName.ifBlank { "مدونة الكامل" } }
    val range = formatRangeLabel(request.startTimestamp, request.endTimestamp)
    return buildString {
      appendLine("*$header*")
      appendLine("التقرير: ${request.reportType.titleAr}")
      if (range.isNotBlank()) appendLine(range)
      appendLine("عدد الحسابات: ${accounts.size}")
      appendLine("إجمالي ${settings.creditLabel}: ${formatNumber(totals.totalCredit)} $currencyName")
      appendLine("إجمالي ${settings.debitLabel}: ${formatNumber(totals.totalDebit)} $currencyName")
      appendLine("الرصيد الصافي: ${formatNetText(totals.netBalance, settings, currencyName)}")
    }
  }

  fun generateAccountStatementPdf(
    context: Context,
    request: ReportRequest,
    account: AccountSummary,
    transactions: List<TransactionWithBalance>,
    settings: AppSettingsEntity,
  ): File {
    val filtered = filterAccountTransactions(transactions, request)
    val tableSpec = buildAccountStatementTableSpec(
      request = request,
      transactions = filtered,
      settings = settings,
    )

    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(exportsDir, "statement_${account.id}_$timestamp.pdf")

    val subtitleParts = buildList {
      if (account.phoneNumber.isNotBlank()) add("الهاتف: ${account.phoneNumber}")
      add("العملة: ${account.currencyName}")
      if (account.categoryName.isNotBlank()) add("التصنيف: ${account.categoryName}")
      val range = formatRangeLabel(request.startTimestamp, request.endTimestamp)
      if (range.isNotBlank()) add(range)
    }

    val totalsSpec = resolveAccountStatementTotals(
      account = account,
      filtered = filtered,
      request = request,
    )

    writeBrandedTablePdf(
      context = context,
      file = file,
      reportTitle = "${request.reportType.titleAr} - ${account.name}",
      subtitleText = subtitleParts.joinToString("  •  "),
      tableSpec = tableSpec,
      totalsSpec = totalsSpec,
      settings = settings,
    )
    return file
  }

  fun generateAccountStatementCsv(
    context: Context,
    request: ReportRequest,
    account: AccountSummary,
    transactions: List<TransactionWithBalance>,
    settings: AppSettingsEntity,
  ): File {
    val filtered = filterAccountTransactions(transactions, request)
    val tableSpec = buildAccountStatementTableSpec(
      request = request,
      transactions = filtered,
      settings = settings,
    )
    val totalsSpec = resolveAccountStatementTotals(
      account = account,
      filtered = filtered,
      request = request,
    )

    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(exportsDir, "statement_${account.id}_$timestamp.csv")

    val sb = StringBuilder()
    sb.append('\uFEFF')
    sb.append("الحساب,${escapeCsv(account.name)},العملة,${escapeCsv(account.currencyName)}\n")
    sb.append(tableSpec.headers.joinToString(",") { escapeCsv(it) }).append('\n')
    tableSpec.rows.forEach { row ->
      sb.append(
        listOf(row.col1, row.col2, row.col3, row.col4).joinToString(",") { escapeCsv(it) }
      ).append('\n')
    }
    sb.append("الإجمالي,${settings.creditLabel}: ${totalsSpec.totalCredit},${settings.debitLabel}: ${totalsSpec.totalDebit},الصافي: ${totalsSpec.netBalance}\n")
    file.writeText(sb.toString(), Charsets.UTF_8)
    return file
  }

  fun buildAccountWhatsAppStatement(
    account: AccountSummary,
    settings: AppSettingsEntity,
  ): String {
    return MessageDispatcher.formatBalanceNotification(
      account = account,
      settings = settings,
      latestTransaction = null,
      includeDetails = false,
    )
  }

  fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
    val uri: Uri = FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      file,
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, chooserTitle).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
  }

  fun shareText(context: Context, text: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(intent, chooserTitle).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
  }

  internal fun buildDashboardReportTitle(
    reportType: ReportType,
    categoryName: String?,
    currencyName: String,
  ): String {
    val cleanCategory = categoryName?.trim().orEmpty()
    return if (cleanCategory.isNotEmpty()) {
      "${reportType.titleAr} - $cleanCategory"
    } else {
      "${reportType.titleAr} - $currencyName"
    }
  }

  internal fun buildTotalAmountsRows(
    accounts: List<AccountSummary>,
    transactions: List<TransactionEntity>,
    settings: AppSettingsEntity,
  ): List<ReportRowData> {
    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val latestTimestampByAccount = transactions
      .groupBy { it.accountId }
      .mapValues { (_, list) -> list.maxOf { it.timestamp } }

    return accounts.map { acc ->
      val typeLabel = when {
        acc.netBalance > 0.0001 -> settings.creditLabel
        acc.netBalance < -0.0001 -> settings.debitLabel
        else -> "متزن"
      }
      val lastDate = latestTimestampByAccount[acc.id]?.let { dateFmt.format(Date(it)) } ?: "-"
      ReportRowData(
        col1 = acc.name,
        col2 = formatNumber(abs(acc.netBalance)),
        col3 = typeLabel,
        col4 = lastDate,
      )
    }
  }

  private fun buildDashboardTableSpec(
    request: ReportRequest,
    accounts: List<AccountSummary>,
    transactions: List<TransactionEntity>,
    accountMap: Map<Long, AccountSummary>,
    settings: AppSettingsEntity,
  ): PdfTableSpec {
    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)

    return when (request.reportType) {
      ReportType.TOTAL_AMOUNTS,
      ReportType.ACCOUNT_STATEMENT,
      -> {
        PdfTableSpec(
          headers = listOf("اسم الحساب", "الرصيد", "نوع الحساب", "التاريخ"),
          rows = buildTotalAmountsRows(accounts, transactions, settings),
          columnWeights = listOf(0.39f, 0.24f, 0.17f, 0.20f),
          columnAlignments = listOf(
            Paint.Align.RIGHT,
            Paint.Align.CENTER,
            Paint.Align.CENTER,
            Paint.Align.CENTER,
          ),
        )
      }

      ReportType.ALL_DETAILS -> {
        val orderedTx = when (request.sortOption) {
          ReportSortOption.ALPHABETICAL -> transactions.sortedBy { accountMap[it.accountId]?.name.orEmpty() }
          ReportSortOption.HIGHEST_CREDIT -> transactions.sortedByDescending { if (it.type == TransactionType.CREDIT) it.amount else 0.0 }
          ReportSortOption.HIGHEST_DEBIT -> transactions.sortedByDescending { if (it.type == TransactionType.DEBIT) it.amount else 0.0 }
          ReportSortOption.RECENT -> transactions
        }
        val rows = orderedTx.map { tx ->
          val accName = accountMap[tx.accountId]?.name ?: "-"
          val typeTag = if (tx.type == TransactionType.CREDIT) settings.creditLabel else settings.debitLabel
          ReportRowData(
            col1 = accName,
            col2 = "${formatNumber(tx.amount)} ($typeTag)",
            col3 = tx.details.ifBlank { "-" },
            col4 = dateFmt.format(Date(tx.timestamp)),
          )
        }
        PdfTableSpec(
          headers = listOf("اسم الحساب", "المبلغ والنوع", "التفاصيل", "التاريخ"),
          rows = rows,
          columnWeights = listOf(0.27f, 0.21f, 0.34f, 0.18f),
          columnAlignments = listOf(
            Paint.Align.RIGHT,
            Paint.Align.CENTER,
            Paint.Align.RIGHT,
            Paint.Align.CENTER,
          ),
        )
      }

      ReportType.MONTHLY_TOTALS,
      ReportType.CATEGORY_MONTHLY,
      ReportType.ACCOUNT_STATEMENT_MONTHLY,
      -> {
        val grouped = transactions.groupBy { monthFmt.format(Date(it.timestamp)) }
          .toSortedMap(compareByDescending { it })
        val rows = grouped.map { (month, txList) ->
          val credit = txList.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
          val debit = txList.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount }
          ReportRowData(
            col1 = month,
            col2 = formatNumber(credit),
            col3 = formatNumber(debit),
            col4 = formatNetText(credit - debit, settings, ""),
          )
        }
        PdfTableSpec(
          headers = listOf("الشهر", settings.creditLabel, settings.debitLabel, "صافي الشهر"),
          rows = rows,
          columnWeights = listOf(0.22f, 0.25f, 0.25f, 0.28f),
          columnAlignments = listOf(
            Paint.Align.CENTER,
            Paint.Align.CENTER,
            Paint.Align.CENTER,
            Paint.Align.CENTER,
          ),
        )
      }

      ReportType.CATEGORIES_AND_CURRENCIES -> {
        val grouped = accounts.groupBy { "${it.categoryName} (${it.currencyName})" }
        val rows = grouped.map { (groupTitle, accList) ->
          val credit = accList.sumOf { it.totalCredit }
          val debit = accList.sumOf { it.totalDebit }
          ReportRowData(
            col1 = "$groupTitle [${accList.size}]",
            col2 = formatNumber(credit),
            col3 = formatNumber(debit),
            col4 = formatNetText(credit - debit, settings, ""),
          )
        }
        PdfTableSpec(
          headers = listOf("التصنيف والعملة", settings.creditLabel, settings.debitLabel, "الصافي"),
          rows = rows,
          columnWeights = listOf(0.35f, 0.21f, 0.21f, 0.23f),
          columnAlignments = listOf(
            Paint.Align.RIGHT,
            Paint.Align.CENTER,
            Paint.Align.CENTER,
            Paint.Align.CENTER,
          ),
        )
      }
    }
  }

  private fun buildAccountStatementTableSpec(
    request: ReportRequest,
    transactions: List<TransactionWithBalance>,
    settings: AppSettingsEntity,
  ): PdfTableSpec {
    if (request.reportType == ReportType.ACCOUNT_STATEMENT_MONTHLY) {
      val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
      val grouped = transactions.groupBy { monthFmt.format(Date(it.transaction.timestamp)) }
        .toSortedMap(compareByDescending { it })
      val rows = grouped.map { (month, items) ->
        val credit = items.filter { it.transaction.type == TransactionType.CREDIT }.sumOf { it.transaction.amount }
        val debit = items.filter { it.transaction.type == TransactionType.DEBIT }.sumOf { it.transaction.amount }
        ReportRowData(
          col1 = month,
          col2 = formatNumber(credit),
          col3 = formatNumber(debit),
          col4 = formatNetText(credit - debit, settings, ""),
        )
      }
      return PdfTableSpec(
        headers = listOf("الشهر", settings.creditLabel, settings.debitLabel, "صافي الشهر"),
        rows = rows,
        columnWeights = listOf(0.22f, 0.25f, 0.25f, 0.28f),
        columnAlignments = listOf(
          Paint.Align.CENTER,
          Paint.Align.CENTER,
          Paint.Align.CENTER,
          Paint.Align.CENTER,
        ),
      )
    }

    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val rows = transactions.map { row ->
      val tx = row.transaction
      val typeLabel = if (tx.type == TransactionType.CREDIT) settings.creditLabel else settings.debitLabel
      ReportRowData(
        col1 = dateFmt.format(Date(tx.timestamp)),
        col2 = "${formatNumber(tx.amount)} $typeLabel",
        col3 = tx.details.ifBlank { "-" },
        col4 = formatNetText(row.runningBalance, settings, ""),
      )
    }
    return PdfTableSpec(
      headers = listOf("التاريخ", "المبلغ", "التفاصيل", "الرصيد"),
      rows = rows,
      columnWeights = listOf(0.18f, 0.21f, 0.37f, 0.24f),
      columnAlignments = listOf(
        Paint.Align.CENTER,
        Paint.Align.CENTER,
        Paint.Align.RIGHT,
        Paint.Align.CENTER,
      ),
    )
  }

  internal fun resolveAccountStatementTotals(
    account: AccountSummary,
    filtered: List<TransactionWithBalance>,
    request: ReportRequest,
  ): PdfTotalsSpec {
    if (request.startTimestamp == null && request.endTimestamp == null) {
      return PdfTotalsSpec(
        totalCredit = account.totalCredit,
        totalDebit = account.totalDebit,
        netBalance = account.netBalance,
        currencyName = account.currencyName,
      )
    }
    val periodCredit = filtered
      .filter { it.transaction.type == TransactionType.CREDIT }
      .sumOf { it.transaction.amount }
    val periodDebit = filtered
      .filter { it.transaction.type == TransactionType.DEBIT }
      .sumOf { it.transaction.amount }
    return PdfTotalsSpec(
      totalCredit = periodCredit,
      totalDebit = periodDebit,
      netBalance = periodCredit - periodDebit,
      currencyName = account.currencyName,
    )
  }

  internal fun filterAccountTransactions(
    transactions: List<TransactionWithBalance>,
    request: ReportRequest,
  ): List<TransactionWithBalance> {
    val filtered = transactions.filter { row ->
      val ts = row.transaction.timestamp
      val afterStart = request.startTimestamp == null || ts >= request.startTimestamp
      val beforeEnd = request.endTimestamp == null || ts <= request.endTimestamp
      afterStart && beforeEnd
    }
    return when (request.sortOption) {
      ReportSortOption.RECENT -> filtered
      ReportSortOption.ALPHABETICAL -> filtered.sortedBy { it.transaction.details }
      ReportSortOption.HIGHEST_CREDIT -> filtered.sortedByDescending {
        if (it.transaction.type == TransactionType.CREDIT) it.transaction.amount else 0.0
      }
      ReportSortOption.HIGHEST_DEBIT -> filtered.sortedByDescending {
        if (it.transaction.type == TransactionType.DEBIT) it.transaction.amount else 0.0
      }
    }
  }

  private fun sortAccounts(
    accounts: List<AccountSummary>,
    sortOption: ReportSortOption,
  ): List<AccountSummary> {
    return when (sortOption) {
      ReportSortOption.RECENT -> accounts
      ReportSortOption.ALPHABETICAL -> accounts.sortedBy { it.name }
      ReportSortOption.HIGHEST_DEBIT -> accounts.sortedBy { it.netBalance }
      ReportSortOption.HIGHEST_CREDIT -> accounts.sortedByDescending { it.netBalance }
    }
  }

  /**
   * مولّد تقارير PDF المطابق لبنية وتصميم التطبيق الأصلي:
   * - ترويسة ثلاثية (بيانات عربي يمين + شعار دائري وسط + بيانات إنجليزي يسار) تتكرر أعلى كل صفحة
   * - عنوان تقرير أزرق مسطّر في المنتصف
   * - جدول شبكي بحدود كاملة ورأس رمادي وعناوين زرقاء
   * - صندوق إجماليات دقيق (له / عليه / الصافي)
   * - إدراج التوقيع والختم في ذيل الصفحة الأخيرة عند تفعيلهما
   * - تذييل سفلي في كل صفحة يتضمن التاريخ ورقم الصفحة (1 / N)
   */
  private fun writeBrandedTablePdf(
    context: Context,
    file: File,
    reportTitle: String,
    subtitleText: String,
    tableSpec: PdfTableSpec,
    totalsSpec: PdfTotalsSpec,
    settings: AppSettingsEntity,
  ) {
    val logoBitmap = if (settings.isLogoHidden && settings.businessLogoUri.isNullOrBlank()) {
      null
    } else {
      ProfileBrandingStore.loadBitmap(
        context = context,
        pathOrUri = settings.businessLogoUri,
        fallbackResId = if (settings.isLogoHidden) null else R.drawable.ic_app_logo,
        maxDimensionPx = 256,
      )
    }
    val signatureBitmap = if (settings.signatureEnabled && !settings.signatureUri.isNullOrBlank()) {
      ProfileBrandingStore.loadBitmap(context, settings.signatureUri, maxDimensionPx = 420)
    } else {
      null
    }
    val stampBitmap = if (settings.stampEnabled && !settings.stampUri.isNullOrBlank()) {
      ProfileBrandingStore.loadBitmap(context, settings.stampUri, maxDimensionPx = 320)
    } else {
      null
    }

    val tableTopY = if (subtitleText.isNotBlank()) 126f else 112f
    val maxTableBottomY = FOOTER_LINE_Y - 12f
    val rowsPerPage = ((maxTableBottomY - tableTopY - HEADER_ROW_HEIGHT) / DATA_ROW_HEIGHT)
      .toInt()
      .coerceAtLeast(1)

    val rowPages: MutableList<List<ReportRowData>> = if (tableSpec.rows.isEmpty()) {
      mutableListOf(emptyList())
    } else {
      tableSpec.rows.chunked(rowsPerPage).toMutableList()
    }

    val hasSignOrStamp = signatureBitmap != null || stampBitmap != null
    val extraFooterNeeded = SUMMARY_BOX_HEIGHT + 14f + if (hasSignOrStamp) SIGN_STAMP_HEIGHT + 10f else 0f
    val lastPageUsedY = tableTopY + HEADER_ROW_HEIGHT + (rowPages.last().size * DATA_ROW_HEIGHT)
    val needsExtraFooterPage = (lastPageUsedY + extraFooterNeeded) > maxTableBottomY
    val totalPages = rowPages.size + if (needsExtraFooterPage) 1 else 0

    val colWidths = tableSpec.columnWeights.map { it * TABLE_WIDTH }
    // إحداثيات الأعمدة من اليمين إلى اليسار (RTL)
    val colBounds = mutableListOf<Pair<Float, Float>>()
    var cursorRight = PAGE_WIDTH - MARGIN_X
    for (width in colWidths) {
      val left = cursorRight - width
      colBounds += left to cursorRight
      cursorRight = left
    }

    val printDate = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())
    val pdf = PdfDocument()

    try {
      rowPages.forEachIndexed { pageIndex, pageRows ->
        val pageNum = pageIndex + 1
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        drawPageHeader(
          canvas = canvas,
          settings = settings,
          logoBitmap = logoBitmap,
          reportTitle = reportTitle,
          subtitleText = subtitleText,
        )

        var y = tableTopY
        drawTableHeaderRow(
          canvas = canvas,
          headers = tableSpec.headers,
          colBounds = colBounds,
          topY = y,
        )
        y += HEADER_ROW_HEIGHT

        if (pageRows.isEmpty()) {
          drawEmptyTableRow(canvas = canvas, topY = y)
          y += DATA_ROW_HEIGHT
        } else {
          pageRows.forEach { row ->
            drawTableDataRow(
              canvas = canvas,
              row = row,
              colBounds = colBounds,
              alignments = tableSpec.columnAlignments,
              topY = y,
            )
            y += DATA_ROW_HEIGHT
          }
        }

        val isLastRowPage = pageIndex == rowPages.lastIndex
        if (isLastRowPage && !needsExtraFooterPage) {
          y += 12f
          y = drawTotalsSummaryBox(
            canvas = canvas,
            totalsSpec = totalsSpec,
            settings = settings,
            topY = y,
          )
          if (hasSignOrStamp) {
            drawSignatureAndStampBlock(
              canvas = canvas,
              signatureBitmap = signatureBitmap,
              stampBitmap = stampBitmap,
              topY = y + 10f,
            )
          }
        }

        drawPageFooter(
          canvas = canvas,
          printDate = printDate,
          pageNumber = pageNum,
          totalPages = totalPages,
          currencyName = totalsSpec.currencyName,
        )
        pdf.finishPage(page)
      }

      if (needsExtraFooterPage) {
        val pageNum = totalPages
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        drawPageHeader(
          canvas = canvas,
          settings = settings,
          logoBitmap = logoBitmap,
          reportTitle = reportTitle,
          subtitleText = subtitleText,
        )

        var y = tableTopY
        y = drawTotalsSummaryBox(
          canvas = canvas,
          totalsSpec = totalsSpec,
          settings = settings,
          topY = y,
        )
        if (hasSignOrStamp) {
          drawSignatureAndStampBlock(
            canvas = canvas,
            signatureBitmap = signatureBitmap,
            stampBitmap = stampBitmap,
            topY = y + 14f,
          )
        }
        drawPageFooter(
          canvas = canvas,
          printDate = printDate,
          pageNumber = pageNum,
          totalPages = totalPages,
          currencyName = totalsSpec.currencyName,
        )
        pdf.finishPage(page)
      }

      FileOutputStream(file).use { out -> pdf.writeTo(out) }
    } finally {
      pdf.close()
      logoBitmap?.recycle()
      signatureBitmap?.recycle()
      stampBitmap?.recycle()
    }
  }

  private fun drawPageHeader(
    canvas: Canvas,
    settings: AppSettingsEntity,
    logoBitmap: Bitmap?,
    reportTitle: String,
    subtitleText: String,
  ) {
    canvas.drawColor(Color.WHITE)

    val rightBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(17, 24, 39)
      textSize = 10.5f
      isFakeBoldText = true
      textAlign = Paint.Align.RIGHT
    }
    val rightRegularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(31, 41, 55)
      textSize = 9.5f
      textAlign = Paint.Align.RIGHT
    }
    val leftBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(17, 24, 39)
      textSize = 10.5f
      isFakeBoldText = true
      textAlign = Paint.Align.LEFT
    }
    val leftRegularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(31, 41, 55)
      textSize = 9.5f
      textAlign = Paint.Align.LEFT
    }

    val maxSideWidth = (PAGE_WIDTH / 2f) - MARGIN_X - 42f
    val rightX = PAGE_WIDTH - MARGIN_X
    val leftX = MARGIN_X

    // العمود الأيمن: البيانات العربية
    val rightLines = buildList {
      add(settings.businessNameAr.ifBlank { "مدونة الكامل" } to true)
      if (settings.businessAddressAr.isNotBlank()) add(settings.businessAddressAr to false)
      if (settings.businessPhone.isNotBlank()) add(settings.businessPhone to false)
      if (settings.businessEmail.isNotBlank()) add(settings.businessEmail to false)
    }
    var rightY = 30f
    rightLines.forEach { (text, isBold) ->
      val paint = if (isBold) rightBoldPaint else rightRegularPaint
      canvas.drawText(ellipsizeText(text, paint, maxSideWidth), rightX, rightY, paint)
      rightY += 14.5f
    }

    // العمود الأيسر: البيانات الإنجليزية
    val leftLines = buildList {
      if (settings.businessNameEn.isNotBlank()) add(settings.businessNameEn to true)
      if (settings.businessAddressEn.isNotBlank()) add(settings.businessAddressEn to false)
      if (settings.businessPhone.isNotBlank()) add(settings.businessPhone to false)
      if (settings.businessEmail.isNotBlank()) add(settings.businessEmail to false)
    }
    var leftY = 30f
    leftLines.forEach { (text, isBold) ->
      val paint = if (isBold) leftBoldPaint else leftRegularPaint
      canvas.drawText(ellipsizeText(text, paint, maxSideWidth), leftX, leftY, paint)
      leftY += 14.5f
    }

    // المنتصف: الشعار الدائري
    if (logoBitmap != null) {
      val logoSize = 56f
      val cx = PAGE_WIDTH / 2f
      val cy = 46f
      val radius = logoSize / 2f
      val destRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
      val clipPath = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
      canvas.save()
      canvas.clipPath(clipPath)
      val srcRect = centerSquareCrop(logoBitmap.width, logoBitmap.height)
      canvas.drawBitmap(logoBitmap, srcRect, destRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
      canvas.restore()

      val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(203, 213, 225)
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
      }
      canvas.drawCircle(cx, cy, radius, ringPaint)
    }

    // عنوان التقرير الأزرق المسطّر في المنتصف
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(26, 61, 143)
      textSize = 13f
      isFakeBoldText = true
      textAlign = Paint.Align.CENTER
    }
    val titleY = 96f
    val fittedTitle = ellipsizeText(reportTitle, titlePaint, TABLE_WIDTH - 24f)
    canvas.drawText(fittedTitle, PAGE_WIDTH / 2f, titleY, titlePaint)

    val titleWidth = titlePaint.measureText(fittedTitle)
    val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(26, 61, 143)
      strokeWidth = 1.1f
    }
    canvas.drawLine(
      (PAGE_WIDTH - titleWidth) / 2f - 4f,
      titleY + 3.5f,
      (PAGE_WIDTH + titleWidth) / 2f + 4f,
      titleY + 3.5f,
      underlinePaint,
    )

    if (subtitleText.isNotBlank()) {
      val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(75, 85, 99)
        textSize = 9f
        textAlign = Paint.Align.CENTER
      }
      canvas.drawText(
        ellipsizeText(subtitleText, subPaint, TABLE_WIDTH),
        PAGE_WIDTH / 2f,
        114f,
        subPaint,
      )
    }
  }

  private fun drawTableHeaderRow(
    canvas: Canvas,
    headers: List<String>,
    colBounds: List<Pair<Float, Float>>,
    topY: Float,
  ) {
    val bottomY = topY + HEADER_ROW_HEIGHT
    val bgPaint = Paint().apply {
      color = Color.rgb(201, 205, 210)
      style = Paint.Style.FILL
    }
    val borderPaint = Paint().apply {
      color = Color.rgb(75, 85, 99)
      style = Paint.Style.STROKE
      strokeWidth = 0.8f
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(26, 61, 143)
      textSize = 10.5f
      isFakeBoldText = true
      textAlign = Paint.Align.CENTER
    }

    canvas.drawRect(MARGIN_X, topY, PAGE_WIDTH - MARGIN_X, bottomY, bgPaint)
    canvas.drawRect(MARGIN_X, topY, PAGE_WIDTH - MARGIN_X, bottomY, borderPaint)

    val textBaseline = topY + (HEADER_ROW_HEIGHT / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
    colBounds.forEachIndexed { idx, (left, right) ->
      if (idx > 0) {
        canvas.drawLine(right, topY, right, bottomY, borderPaint)
      }
      val label = headers.getOrElse(idx) { "" }
      val fitted = ellipsizeText(label, textPaint, (right - left) - 8f)
      canvas.drawText(fitted, (left + right) / 2f, textBaseline, textPaint)
    }
  }

  private fun drawTableDataRow(
    canvas: Canvas,
    row: ReportRowData,
    colBounds: List<Pair<Float, Float>>,
    alignments: List<Paint.Align>,
    topY: Float,
  ) {
    val bottomY = topY + DATA_ROW_HEIGHT
    val borderPaint = Paint().apply {
      color = Color.rgb(75, 85, 99)
      style = Paint.Style.STROKE
      strokeWidth = 0.65f
    }
    val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(17, 24, 39)
      textSize = 9.5f
    }

    canvas.drawRect(MARGIN_X, topY, PAGE_WIDTH - MARGIN_X, bottomY, borderPaint)

    val values = listOf(row.col1, row.col2, row.col3, row.col4)
    val textBaseline = topY + (DATA_ROW_HEIGHT / 2f) - ((cellPaint.descent() + cellPaint.ascent()) / 2f)

    colBounds.forEachIndexed { idx, (left, right) ->
      if (idx > 0) {
        canvas.drawLine(right, topY, right, bottomY, borderPaint)
      }
      val align = alignments.getOrElse(idx) { Paint.Align.CENTER }
      cellPaint.textAlign = align
      val maxTextWidth = (right - left) - 10f
      val fitted = ellipsizeText(values.getOrElse(idx) { "" }, cellPaint, maxTextWidth)
      val drawX = when (align) {
        Paint.Align.RIGHT -> right - 6f
        Paint.Align.LEFT -> left + 6f
        Paint.Align.CENTER -> (left + right) / 2f
      }
      canvas.drawText(fitted, drawX, textBaseline, cellPaint)
    }
  }

  private fun drawEmptyTableRow(canvas: Canvas, topY: Float) {
    val bottomY = topY + DATA_ROW_HEIGHT
    val borderPaint = Paint().apply {
      color = Color.rgb(75, 85, 99)
      style = Paint.Style.STROKE
      strokeWidth = 0.65f
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(107, 114, 128)
      textSize = 9.5f
      textAlign = Paint.Align.CENTER
    }
    canvas.drawRect(MARGIN_X, topY, PAGE_WIDTH - MARGIN_X, bottomY, borderPaint)
    val baseline = topY + (DATA_ROW_HEIGHT / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
    canvas.drawText("لا توجد بيانات ضمن هذا التقرير", PAGE_WIDTH / 2f, baseline, textPaint)
  }

  private fun drawTotalsSummaryBox(
    canvas: Canvas,
    totalsSpec: PdfTotalsSpec,
    settings: AppSettingsEntity,
    topY: Float,
  ): Float {
    val bottomY = topY + SUMMARY_BOX_HEIGHT
    val bgPaint = Paint().apply {
      color = Color.rgb(241, 245, 249)
      style = Paint.Style.FILL
    }
    val borderPaint = Paint().apply {
      color = Color.rgb(75, 85, 99)
      style = Paint.Style.STROKE
      strokeWidth = 0.8f
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(55, 65, 81)
      textSize = 9f
      isFakeBoldText = true
      textAlign = Paint.Align.CENTER
    }
    val creditValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(21, 128, 61)
      textSize = 10.5f
      isFakeBoldText = true
      textAlign = Paint.Align.CENTER
    }
    val debitValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(185, 28, 28)
      textSize = 10.5f
      isFakeBoldText = true
      textAlign = Paint.Align.CENTER
    }
    val netValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = when {
        totalsSpec.netBalance > 0.0001 -> Color.rgb(21, 128, 61)
        totalsSpec.netBalance < -0.0001 -> Color.rgb(185, 28, 28)
        else -> Color.rgb(26, 61, 143)
      }
      textSize = 10.5f
      isFakeBoldText = true
      textAlign = Paint.Align.CENTER
    }

    canvas.drawRect(MARGIN_X, topY, PAGE_WIDTH - MARGIN_X, bottomY, bgPaint)
    canvas.drawRect(MARGIN_X, topY, PAGE_WIDTH - MARGIN_X, bottomY, borderPaint)

    val third = TABLE_WIDTH / 3f
    val x1 = PAGE_WIDTH - MARGIN_X - third
    val x2 = x1 - third
    canvas.drawLine(x1, topY, x1, bottomY, borderPaint)
    canvas.drawLine(x2, topY, x2, bottomY, borderPaint)

    val rightCenter = PAGE_WIDTH - MARGIN_X - (third / 2f)
    val midCenter = x1 - (third / 2f)
    val leftCenter = MARGIN_X + (third / 2f)

    val labelY = topY + 15f
    val valueY = topY + 32f

    // اليمين: إجمالي له
    canvas.drawText("إجمالي ${settings.creditLabel}", rightCenter, labelY, labelPaint)
    canvas.drawText(
      ellipsizeText("${formatNumber(totalsSpec.totalCredit)} ${totalsSpec.currencyName}", creditValPaint, third - 10f),
      rightCenter,
      valueY,
      creditValPaint,
    )

    // الوسط: إجمالي عليه
    canvas.drawText("إجمالي ${settings.debitLabel}", midCenter, labelY, labelPaint)
    canvas.drawText(
      ellipsizeText("${formatNumber(totalsSpec.totalDebit)} ${totalsSpec.currencyName}", debitValPaint, third - 10f),
      midCenter,
      valueY,
      debitValPaint,
    )

    // اليسار: الرصيد الصافي
    canvas.drawText("الصافي", leftCenter, labelY, labelPaint)
    canvas.drawText(
      ellipsizeText(formatNetText(totalsSpec.netBalance, settings, totalsSpec.currencyName), netValPaint, third - 10f),
      leftCenter,
      valueY,
      netValPaint,
    )

    return bottomY
  }

  private fun drawSignatureAndStampBlock(
    canvas: Canvas,
    signatureBitmap: Bitmap?,
    stampBitmap: Bitmap?,
    topY: Float,
  ) {
    val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(55, 65, 81)
      textSize = 9.5f
      isFakeBoldText = true
      textAlign = Paint.Align.CENTER
    }
    val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    if (signatureBitmap != null) {
      val boxW = 150f
      val boxH = 62f
      val centerX = PAGE_WIDTH - MARGIN_X - 95f
      val fitRect = fitBitmapInside(signatureBitmap, centerX - boxW / 2f, topY + 4f, boxW, boxH)
      canvas.drawBitmap(signatureBitmap, null, fitRect, bmpPaint)
      canvas.drawText("التوقيع", centerX, topY + boxH + 18f, captionPaint)
    }

    if (stampBitmap != null) {
      val stampSize = 72f
      val centerX = MARGIN_X + 95f
      val fitRect = fitBitmapInside(stampBitmap, centerX - stampSize / 2f, topY, stampSize, stampSize)
      canvas.drawBitmap(stampBitmap, null, fitRect, bmpPaint)
      canvas.drawText("الختم", centerX, topY + stampSize + 14f, captionPaint)
    }
  }

  private fun drawPageFooter(
    canvas: Canvas,
    printDate: String,
    pageNumber: Int,
    totalPages: Int,
    currencyName: String,
  ) {
    val linePaint = Paint().apply {
      color = Color.rgb(156, 163, 175)
      strokeWidth = 0.7f
    }
    canvas.drawLine(MARGIN_X, FOOTER_LINE_Y, PAGE_WIDTH - MARGIN_X, FOOTER_LINE_Y, linePaint)

    val textY = FOOTER_LINE_Y + 15f
    val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(55, 65, 81)
      textSize = 8.5f
      textAlign = Paint.Align.LEFT
    }
    val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(55, 65, 81)
      textSize = 8.5f
      textAlign = Paint.Align.CENTER
    }
    val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(55, 65, 81)
      textSize = 8.5f
      textAlign = Paint.Align.RIGHT
    }

    canvas.drawText(printDate, MARGIN_X, textY, leftPaint)
    canvas.drawText("$pageNumber / $totalPages", PAGE_WIDTH / 2f, textY, centerPaint)
    canvas.drawText("العملة: $currencyName", PAGE_WIDTH - MARGIN_X, textY, rightPaint)
  }

  private fun centerSquareCrop(width: Int, height: Int): Rect {
    val size = min(width, height)
    val left = (width - size) / 2
    val top = (height - size) / 2
    return Rect(left, top, left + size, top + size)
  }

  private fun fitBitmapInside(
    bitmap: Bitmap,
    left: Float,
    top: Float,
    maxW: Float,
    maxH: Float,
  ): RectF {
    val scale = min(maxW / bitmap.width.toFloat(), maxH / bitmap.height.toFloat())
    val drawW = bitmap.width * scale
    val drawH = bitmap.height * scale
    val x = left + (maxW - drawW) / 2f
    val y = top + (maxH - drawH) / 2f
    return RectF(x, y, x + drawW, y + drawH)
  }

  private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
    if (text.isEmpty() || paint.measureText(text) <= maxWidth) return text
    val ellipsis = "…"
    val available = (maxWidth - paint.measureText(ellipsis)).coerceAtLeast(0f)
    var end = text.length
    while (end > 0 && paint.measureText(text, 0, end) > available) {
      end--
    }
    return if (end <= 0) ellipsis else text.substring(0, end).trimEnd() + ellipsis
  }

  private fun formatRangeLabel(start: Long?, end: Long?): String {
    if (start == null && end == null) return ""
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val startStr = start?.let { fmt.format(Date(it)) } ?: "البداية"
    val endStr = end?.let { fmt.format(Date(it)) } ?: "الآن"
    return "الفترة: من $startStr إلى $endStr"
  }

  private fun formatNetText(
    netBalance: Double,
    settings: AppSettingsEntity,
    currencyName: String,
  ): String {
    val suffix = if (currencyName.isNotBlank()) " $currencyName" else ""
    return when {
      netBalance > 0.0001 -> "${formatNumber(netBalance)} ${settings.creditLabel}$suffix"
      netBalance < -0.0001 -> "${formatNumber(abs(netBalance))} ${settings.debitLabel}$suffix"
      else -> "0$suffix"
    }
  }

  private fun escapeCsv(value: String): String {
    val clean = value.replace("\"", "\"\"")
    return "\"$clean\""
  }

  private fun formatNumber(value: Double): String {
    return NumberFormat.getNumberInstance(Locale.US).apply {
      maximumFractionDigits = 2
      minimumFractionDigits = 0
    }.format(value)
  }
}
