package id.financeplus.mobile.core.platform

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import id.financeplus.mobile.bridge.uniffi.FfiFinancialReport
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import java.io.ByteArrayOutputStream

object PdfReportGenerator {
    fun renderReportPdf(report: FfiFinancialReport): ByteArray {
        val doc = PdfDocument()
        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 10f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        val lines = buildList {
            add("FinancePlus Indonesia — Laporan Keuangan")
            add("Workspace: ${report.workspaceName} (${report.currency})")
            add("Periode  : ${report.periodLabel} (${report.startDate} s.d. ${report.endDate})")
            add("Jurnal   : ${report.postedJournalCount} transaksi terposting")
            add("")
            add("Pemasukan / Pendapatan : ${formatIdrMinor(report.incomeMinor)}")
            add("Pengeluaran / Beban    : ${formatIdrMinor(report.expenseMinor)}")
            add("Arus Bersih Periode    : ${formatIdrMinor(report.netCashflowMinor)}")
            add("Saldo Kas Akhir        : ${formatIdrMinor(report.endingCashMinor)}")
            add("Total Aset             : ${formatIdrMinor(report.totalAssetsMinor)}")
            add("Total Liabilitas       : ${formatIdrMinor(report.totalLiabilitiesMinor)}")
            add("Kekayaan Bersih        : ${formatIdrMinor(report.netWorthMinor)}")
            add("")
            add(String.format("%-6s %-24s %15s %15s", "Kode", "Akun", "Arus Periode", "Saldo Akhir"))
            add("-".repeat(66))
            for (row in report.rows) {
                add(
                    String.format(
                        "%-6s %-24s %15s %15s",
                        row.accountCode.take(6),
                        row.accountName.take(24),
                        formatIdrMinor(row.netFlowMinor).take(15),
                        formatIdrMinor(row.endingBalanceMinor).take(15),
                    ),
                )
            }
        }

        val linesPerPage = 42
        val chunks = lines.chunked(linesPerPage)
        chunks.forEachIndexed { idx, chunk ->
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, idx + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            var y = 48f
            chunk.forEachIndexed { lineIdx, line ->
                val paint = if (idx == 0 && lineIdx == 0) titlePaint else bodyPaint
                canvas.drawText(line, 36f, y, paint)
                y += 18f
            }
            doc.finishPage(page)
        }

        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }
}
