package com.example.excelsearch

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ExcelSearchScreen()
                }
            }
        }
    }
}

@Composable
fun ExcelSearchScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var excelData by remember { mutableStateOf<ExcelData?>(null) }
    var loadedFileName by remember { mutableStateOf<String?>(null) }
    var selectedColumn by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Automatically reload the last selected Excel file on app launch
    LaunchedEffect(Unit) {
        val saved = ExcelStorage.getSavedFile(context) ?: return@LaunchedEffect
        isLoading = true
        try {
            val data = withContext(Dispatchers.IO) {
                ExcelReader.readExcel(saved.file)
            }
            excelData = data
            loadedFileName = saved.displayName

            val savedCol = ExcelStorage.getSavedColumn(context)
            selectedColumn = when {
                savedCol != null && savedCol in data.headers -> savedCol
                else -> data.headers.firstOrNull {
                    it.contains("name", ignoreCase = true)
                } ?: data.headers.firstOrNull().orEmpty()
            }
        } catch (e: Exception) {
            errorMessage = "Could not reload saved file: ${e.localizedMessage}"
        } finally {
            isLoading = false
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isLoading = true
        errorMessage = null

        scope.launch {
            try {
                val (saved, data) = withContext(Dispatchers.IO) {
                    val savedFile = ExcelStorage.saveFromUri(context, uri)
                    val parsed = ExcelReader.readExcel(savedFile.file)
                    savedFile to parsed
                }
                excelData = data
                loadedFileName = saved.displayName

                val defaultCol = data.headers.firstOrNull {
                    it.contains("name", ignoreCase = true)
                } ?: data.headers.firstOrNull().orEmpty()

                selectedColumn = defaultCol
                ExcelStorage.saveSelectedColumn(context, defaultCol)
                searchQuery = ""
            } catch (e: Exception) {
                errorMessage = "Failed to read file: ${e.localizedMessage}"
            } finally {
                isLoading = false
            }
        }
    }

    val searchResults = remember(excelData, selectedColumn, searchQuery) {
        val data = excelData ?: return@remember emptyList()
        if (selectedColumn.isEmpty() || searchQuery.isBlank()) return@remember emptyList()
        FuzzyMatcher.search(data.rows, selectedColumn, searchQuery)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Excel Name Search", style = MaterialTheme.typography.headlineSmall)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    filePicker.launch(
                        arrayOf(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "application/vnd.ms-excel"
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (excelData == null) "Select Excel File (.xlsx / .xls)" else "Change Excel File")
            }

            if (excelData != null) {
                OutlinedButton(
                    onClick = {
                        ExcelStorage.clearSavedFile(context)
                        excelData = null
                        loadedFileName = null
                        selectedColumn = ""
                        searchQuery = ""
                        errorMessage = null
                    }
                ) {
                    Text("Clear")
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }

        excelData?.let { data ->
            Text(
                text = "${loadedFileName ?: "Spreadsheet"} (${data.rows.size} rows)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "Search in column:",
                style = MaterialTheme.typography.labelLarge
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(data.headers) { header ->
                    FilterChip(
                        selected = header == selectedColumn,
                        onClick = {
                            selectedColumn = header
                            ExcelStorage.saveSelectedColumn(context, header)
                        },
                        label = { Text(header) }
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Enter name (approximate match)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (searchQuery.isNotBlank() && searchResults.isEmpty()) {
                Text("No approximate matches found for \"$searchQuery\".")
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(searchResults) { result ->
                    ResultCard(result = result, nameColumn = selectedColumn)
                }
            }
        }
    }
}

@Composable
fun ResultCard(result: SearchResult, nameColumn: String) {
    val matchPercent = (result.score * 100).roundToInt()

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = result.row[nameColumn].orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                AssistChip(
                    onClick = {},
                    label = { Text("$matchPercent% match") }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            result.row.forEach { (column, value) ->
                if (column != nameColumn && value.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = "$column: ",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}
