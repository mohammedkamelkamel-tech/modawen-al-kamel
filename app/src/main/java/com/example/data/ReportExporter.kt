package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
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

private data class ReportRowData(
  val col1: String,
  val col2: String,
  val col3: String,
  val col4: String,
)

object ReportExporter {

  fun generateDashboardPdfReport(
    context: Context,
    request: ReportRequest,
    accounts: List<AccountSummary>,
    transactions: List<TransactionEntity>,
    totals: LedgerTotals,
    settings: AppSettingsEntity,
    currencyName: String,
  ): File {
    val sortedAccounts = sortAccounts(accounts, request.sortOption)
    val accountMap = sortedAccounts.associateBy { it.id }
    val filteredTx = transactions.filter { it.accountId in accountMap.keys }

    val (headers, rows) = buildDashboardTable(
      request = request,
      accounts = sortedAccounts,
      transactions = filteredTx,
      accountMap = accountMap,
      settings = settings,
    )

    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(exportsDir, "modawen_report_$timestamp.pdf")

    writeTablePdf(
      file = file,
      reportTitle = "${request.reportType.titleAr} — $currencyName",
      dateRangeLabel = formatRangeLabel(request.startTimestamp, request.endTimestamp),
      headers = headers,
      rows = rows,
      footerText = "الإجمالي — ${settings.creditLabel}: ${formatNumber(totals.totalCredit)} | ${settings.debitLabel}: ${formatNumber(totals.totalDebit)} | الصافي: ${formatNetText(totals.netBalance, settings, currencyName)}",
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

    val (headers, rows) = buildDashboardTable(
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
    sb.append(headers.joinToString(",") { escapeCsv(it) }).append('\n')
    rows.forEach { row ->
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
    val (headers, rows) = buildAccountStatementTable(
      request = request,
      transactions = filtered,
      settings = settings,
    )

    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(exportsDir, "statement_${account.id}_$timestamp.pdf")

    writeTablePdf(
      file = file,
      reportTitle = "${request.reportType.titleAr}: ${account.name} (${account.currencyName})",
      dateRangeLabel = formatRangeLabel(request.startTimestamp, request.endTimestamp),
      headers = headers,
      rows = rows,
      footerText = "${settings.creditLabel}: ${formatNumber(account.totalCredit)} | ${settings.debitLabel}: ${formatNumber(account.totalDebit)} | الرصيد: ${formatNetText(account.netBalance, settings, account.currencyName)}",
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
    val (headers, rows) = buildAccountStatementTable(
      request = request,
      transactions = filtered,
      settings = settings,
    )

    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(exportsDir, "statement_${account.id}_$timestamp.csv")

    val sb = StringBuilder()
    sb.append('\uFEFF')
    sb.append("الحساب,${escapeCsv(account.name)},العملة,${escapeCsv(account.currencyName)}\n")
    sb.append(headers.joinToString(",") { escapeCsv(it) }).append('\n')
    rows.forEach { row ->
      sb.append(
        listOf(row.col1, row.col2, row.col3, row.col4).joinToString(",") { escapeCsv(it) }
      ).append('\n')
    }
    sb.append("الإجمالي,${settings.creditLabel}: ${account.totalCredit},${settings.debitLabel}: ${account.totalDebit},الصافي: ${account.netBalance}\n")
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

  private fun buildDashboardTable(
    request: ReportRequest,
    accounts: List<AccountSummary>,
    transactions: List<TransactionEntity>,
    accountMap: Map<Long, AccountSummary>,
    settings: AppSettingsEntity,
  ): Pair<List<String>, List<ReportRowData>> {
    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)

    return when (request.reportType) {
      ReportType.TOTAL_AMOUNTS,
      ReportType.ACCOUNT_STATEMENT,
      -> {
        val headers = listOf("الحساب", settings.creditLabel, settings.debitLabel, "الصافي")
        val rows = accounts.map { acc ->
          ReportRowData(
            col1 = acc.name,
            col2 = formatNumber(acc.totalCredit),
            col3 = formatNumber(acc.totalDebit),
            col4 = formatNetText(acc.netBalance, settings, ""),
          )
        }
        headers to rows
      }

      ReportType.ALL_DETAILS -> {
        val headers = listOf("التاريخ", "الحساب", "المبلغ والنوع", "التفاصيل")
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
            col1 = dateFmt.format(Date(tx.timestamp)),
            col2 = accName,
            col3 = "${formatNumber(tx.amount)} ($typeTag)",
            col4 = tx.details.ifBlank { "-" },
          )
        }
        headers to rows
      }

      ReportType.MONTHLY_TOTALS,
      ReportType.CATEGORY_MONTHLY,
      ReportType.ACCOUNT_STATEMENT_MONTHLY,
      -> {
        val headers = listOf("الشهر", settings.creditLabel, settings.debitLabel, "صافي الشهر")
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
        headers to rows
      }

      ReportType.CATEGORIES_AND_CURRENCIES -> {
        val headers = listOf("التصنيف والعملة", settings.creditLabel, settings.debitLabel, "الصافي")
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
        headers to rows
      }
    }
  }

  private fun buildAccountStatementTable(
    request: ReportRequest,
    transactions: List<TransactionWithBalance>,
    settings: AppSettingsEntity,
  ): Pair<List<String>, List<ReportRowData>> {
    if (request.reportType == ReportType.ACCOUNT_STATEMENT_MONTHLY) {
      val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
      val headers = listOf("الشهر", settings.creditLabel, settings.debitLabel, "صافي الشهر")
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
      return headers to rows
    }

    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val headers = listOf("التاريخ", "المبلغ", "التفاصيل", "الرصيد")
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
    return headers to rows
  }

  private fun filterAccountTransactions(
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

  private fun writeTablePdf(
    file: File,
    reportTitle: String,
    dateRangeLabel: String,
    headers: List<String>,
    rows: List<ReportRowData>,
    footerText: String,
    settings: AppSettingsEntity,
  ) {
    val pdf = PdfDocument()
    val pageWidth = 595
    val pageHeight = 842
    var pageNumber = 1
    var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
    var page = pdf.startPage(pageInfo)
    var canvas: Canvas = page.canvas

    val headerPaint = Paint().apply {
      color = Color.rgb(3, 155, 229)
      style = Paint.Style.FILL
    }
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 18f
      textAlign = Paint.Align.RIGHT
      isFakeBoldText = true
    }
    val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 11f
      textAlign = Paint.Align.RIGHT
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(28, 36, 43)
      textSize = 11f
      textAlign = Paint.Align.RIGHT
    }
    val boldBodyPaint = Paint(bodyPaint).apply { isFakeBoldText = true }
    val linePaint = Paint().apply {
      color = Color.rgb(210, 220, 228)
      strokeWidth = 1f
    }

    val bizName = settings.businessNameAr.ifBlank { "مدونة الكامل" }
    val bizContact = listOf(settings.businessAddressAr, settings.businessPhone)
      .filter { it.isNotBlank() }
      .joinToString(" • ")

    canvas.drawRect(0f, 0f, pageWidth.toFloat(), 94f, headerPaint)
    canvas.drawText(bizName, pageWidth - 28f, 34f, titlePaint)
    canvas.drawText(reportTitle, pageWidth - 28f, 58f, subHeaderPaint)
    if (bizContact.isNotBlank()) {
      canvas.drawText(bizContact, pageWidth - 28f, 78f, subHeaderPaint)
    }

    var y = 118f
    val nowLabel = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
    val metaText = if (dateRangeLabel.isNotBlank()) {
      "تاريخ التقرير: $nowLabel  |  $dateRangeLabel"
    } else {
      "تاريخ التقرير: $nowLabel"
    }
    canvas.drawText(metaText, pageWidth - 28f, y, bodyPaint)
    y += 24f

    val colPositions = listOf(pageWidth - 28f, pageWidth - 210f, pageWidth - 335f, pageWidth - 455f)
    headers.take(4).forEachIndexed { index, title ->
      canvas.drawText(title, colPositions[index], y, boldBodyPaint)
    }
    y += 10f
    canvas.drawLine(28f, y, pageWidth - 28f, y, linePaint)
    y += 20f

    for (row in rows) {
      if (y > pageHeight - 85f) {
        pdf.finishPage(page)
        pageNumber += 1
        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        page = pdf.startPage(pageInfo)
        canvas = page.canvas
        y = 48f
        headers.take(4).forEachIndexed { index, title ->
          canvas.drawText(title, colPositions[index], y, boldBodyPaint)
        }
        y += 10f
        canvas.drawLine(28f, y, pageWidth - 28f, y, linePaint)
        y += 20f
      }
      canvas.drawText(row.col1.take(24), colPositions[0], y, bodyPaint)
      canvas.drawText(row.col2.take(18), colPositions[1], y, bodyPaint)
      canvas.drawText(row.col3.take(20), colPositions[2], y, bodyPaint)
      canvas.drawText(row.col4.take(22), colPositions[3], y, bodyPaint)
      y += 20f
    }

    y += 10f
    canvas.drawLine(28f, y, pageWidth - 28f, y, linePaint)
    y += 22f
    canvas.drawText(footerText.take(88), pageWidth - 28f, y, boldBodyPaint)

    pdf.finishPage(page)
    FileOutputStream(file).use { out -> pdf.writeTo(out) }
    pdf.close()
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
      netBalance > 0.0 -> "${formatNumber(netBalance)} ${settings.creditLabel}$suffix"
      netBalance < 0.0 -> "${formatNumber(abs(netBalance))} ${settings.debitLabel}$suffix"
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
