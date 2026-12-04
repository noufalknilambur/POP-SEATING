package com.example.excelsearch

import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.WorkbookFactory
import java.io.File

data class ExcelData(
    val headers: List<String>,
    val rows: List<Map<String, String>>
)

object ExcelReader {
    fun readExcel(file: File): ExcelData {
        val formatter = DataFormatter()
        val headers = mutableListOf<String>()
        val rows = mutableListOf<Map<String, String>>()

        file.inputStream().use { inputStream ->
            WorkbookFactory.create(inputStream).use { workbook ->
                val sheet = workbook.getSheetAt(0) ?: return ExcelData(emptyList(), emptyList())
                val rowIterator = sheet.iterator()

                if (!rowIterator.hasNext()) return ExcelData(emptyList(), emptyList())

                val headerRow = rowIterator.next()
                val colCount = headerRow.lastCellNum.toInt().coerceAtLeast(0)
                for (i in 0 until colCount) {
                    val text = formatter.formatCellValue(headerRow.getCell(i)).trim()
                    headers.add(text.ifEmpty { "Column ${i + 1}" })
                }

                while (rowIterator.hasNext()) {
                    val row = rowIterator.next()
                    val rowMap = linkedMapOf<String, String>()
                    var hasData = false

                    for (i in headers.indices) {
                        val value = formatter.formatCellValue(row.getCell(i)).trim()
                        if (value.isNotEmpty()) hasData = true
                        rowMap[headers[i]] = value
                    }

                    if (hasData) rows.add(rowMap)
                }
            }
        }
        return ExcelData(headers, rows)
    }
}
