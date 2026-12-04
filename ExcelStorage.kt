package com.example.excelsearch

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

data class SavedExcelFile(
    val file: File,
    val displayName: String
)

object ExcelStorage {
    private const val PREFS_NAME = "excel_search_prefs"
    private const val KEY_FILE_NAME = "last_file_name"
    private const val KEY_SELECTED_COLUMN = "last_selected_column"
    private const val LOCAL_FILENAME = "last_selected_spreadsheet"

    fun saveFromUri(context: Context, uri: Uri): SavedExcelFile {
        val displayName = resolveDisplayName(context, uri)
        val destFile = File(context.filesDir, LOCAL_FILENAME)

        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to open selected file.")

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FILE_NAME, displayName)
            .apply()

        return SavedExcelFile(destFile, displayName)
    }

    fun getSavedFile(context: Context): SavedExcelFile? {
        val file = File(context.filesDir, LOCAL_FILENAME)
        if (!file.exists() || file.length() == 0L) return null

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val displayName = prefs.getString(KEY_FILE_NAME, "Saved spreadsheet") ?: "Saved spreadsheet"
        return SavedExcelFile(file, displayName)
    }

    fun saveSelectedColumn(context: Context, column: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_COLUMN, column)
            .apply()
    }

    fun getSavedColumn(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED_COLUMN, null)
    }

    fun clearSavedFile(context: Context) {
        File(context.filesDir, LOCAL_FILENAME).delete()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_FILE_NAME)
            .remove(KEY_SELECTED_COLUMN)
            .apply()
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Spreadsheet.xlsx"
    }
}
