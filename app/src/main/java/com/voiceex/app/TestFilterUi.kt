package com.voiceex.app

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private data class FilterRangeDraft(val lower: String = "", val upper: String = "")

@Composable
internal fun TestFilterButton(
    storageKey: String,
    selectedFilter: TestFilter?,
    hierarchyIds: List<Long>,
    onSelectFilter: (TestFilter?) -> Unit,
    onLoadSessions: (List<Long>) -> List<TestFilterSession>,
) {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("test_filters", Context.MODE_PRIVATE)
    }
    var filters by remember(storageKey) {
        mutableStateOf(decodeTestFilters(preferences.getString(storageKey, null)))
    }
    var pickerOpen by remember { mutableStateOf(false) }
    var editorOpen by remember { mutableStateOf(false) }
    var editingFilter by remember { mutableStateOf<TestFilter?>(null) }

    IconButton(
        onClick = { pickerOpen = true },
        modifier = Modifier.semantics { contentDescription = "Test filters" },
    ) {
        Canvas(Modifier.size(24.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.1f, size.height * 0.18f)
                lineTo(size.width * 0.9f, size.height * 0.18f)
                lineTo(size.width * 0.58f, size.height * 0.52f)
                lineTo(size.width * 0.58f, size.height * 0.82f)
                lineTo(size.width * 0.42f, size.height * 0.92f)
                lineTo(size.width * 0.42f, size.height * 0.52f)
                close()
            }
            drawPath(path, Color(0xFF105B49))
        }
    }

    if (pickerOpen) {
        AlertDialog(
            onDismissRequest = { pickerOpen = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Test filters", modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        editingFilter = null
                        editorOpen = true
                    }) {
                        PlusIcon()
                    }
                }
            },
            text = {
                if (filters.isEmpty()) {
                    Text("No saved filters for the selected dictionary.")
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        filters.forEach { filter ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        onSelectFilter(filter)
                                        pickerOpen = false
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        if (selectedFilter?.id == filter.id) "✓ ${filter.name}" else filter.name,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                TextButton(onClick = {
                                    editingFilter = filter
                                    editorOpen = true
                                }) {
                                    Text("Edit")
                                }
                                TextButton(onClick = {
                                    filters = filters.filterNot { it.id == filter.id }
                                    preferences.edit().putString(storageKey, encodeTestFilters(filters)).apply()
                                    if (selectedFilter?.id == filter.id) onSelectFilter(null)
                                }) {
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSelectFilter(null)
                    pickerOpen = false
                }) {
                    Text("No filter")
                }
            },
            dismissButton = {
                TextButton(onClick = { pickerOpen = false }) { Text("Close") }
            },
        )
    }

    if (editorOpen) {
        TestFilterEditor(
            initialFilter = editingFilter,
            hierarchyIds = hierarchyIds,
            onLoadSessions = onLoadSessions,
            onDismiss = { editorOpen = false },
            onSave = { filter ->
                filters = filters.filterNot { it.id == filter.id } + filter
                preferences.edit().putString(storageKey, encodeTestFilters(filters)).apply()
                onSelectFilter(filter)
                editorOpen = false
                pickerOpen = false
            },
        )
    }
}

@Composable
private fun TestFilterEditor(
    initialFilter: TestFilter?,
    hierarchyIds: List<Long>,
    onLoadSessions: (List<Long>) -> List<TestFilterSession>,
    onDismiss: () -> Unit,
    onSave: (TestFilter) -> Unit,
) {
    var name by remember(initialFilter?.id) { mutableStateOf(initialFilter?.name.orEmpty()) }
    var questionRanges by remember(initialFilter?.id) {
        mutableStateOf(initialFilter?.questionRanges.toDrafts())
    }
    var errorRanges by remember(initialFilter?.id) {
        mutableStateOf(initialFilter?.errorRanges.toDrafts())
    }
    var passiveRanges by remember(initialFilter?.id) {
        mutableStateOf(initialFilter?.passiveErrorRanges.toDrafts())
    }
    var selectedSessionIds by remember(initialFilter?.id) {
        mutableStateOf(initialFilter?.sessionIds.orEmpty())
    }
    var sessionPickerOpen by remember { mutableStateOf(false) }
    var sessions by remember(hierarchyIds) { mutableStateOf<List<TestFilterSession>>(emptyList()) }
    var sessionsLoading by remember { mutableStateOf(false) }
    var sessionsError by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sessionPickerOpen, hierarchyIds) {
        if (sessionPickerOpen) {
            sessionsLoading = true
            sessionsError = null
            try {
                sessions = withContext(Dispatchers.IO) { onLoadSessions(hierarchyIds) }
            } catch (error: Exception) {
                sessionsError = "Could not load matching sessions: ${error.message ?: error.javaClass.simpleName}"
            } finally {
                sessionsLoading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialFilter == null) "Add test filter" else "Edit test filter") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Filter name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FilterRangeEditor(
                    title = "Question number (ID)",
                    ranges = questionRanges,
                    onChange = { questionRanges = it },
                )
                OutlinedButton(
                    onClick = { sessionPickerOpen = true },
                    enabled = hierarchyIds.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Add questions from a session (${selectedSessionIds.size})")
                }
                FilterRangeEditor(
                    title = "ERROR_COUNT",
                    ranges = errorRanges,
                    onChange = { errorRanges = it },
                )
                FilterRangeEditor(
                    title = "ERROR_COUNT_PASSIVE",
                    ranges = passiveRanges,
                    onChange = { passiveRanges = it },
                )
                validationError?.let { Text(it, color = Color(0xFFC85C47)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsedQuestionRanges = questionRanges.parseDrafts()
                val parsedErrorRanges = errorRanges.parseDrafts()
                val parsedPassiveRanges = passiveRanges.parseDrafts()
                val invalid = parsedQuestionRanges == null ||
                    parsedErrorRanges == null ||
                    parsedPassiveRanges == null ||
                    name.isBlank()
                val nextFilter = if (invalid) null else TestFilter(
                    id = initialFilter?.id ?: UUID.randomUUID().toString(),
                    name = name.trim(),
                    questionRanges = parsedQuestionRanges.orEmpty(),
                    sessionIds = selectedSessionIds,
                    errorRanges = parsedErrorRanges.orEmpty(),
                    passiveErrorRanges = parsedPassiveRanges.orEmpty(),
                )
                when {
                    invalid -> validationError = "Enter a name and valid whole-number range bounds."
                    nextFilter?.hasConditions != true ->
                        validationError = "Add at least one question, error, or passive-error condition."
                    else -> onSave(checkNotNull(nextFilter))
                }
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )

    if (sessionPickerOpen) {
        AlertDialog(
            onDismissRequest = { sessionPickerOpen = false },
            title = { Text("Sessions for this dictionary") },
            text = {
                when {
                    sessionsLoading -> Text("Loading sessions...")
                    sessionsError != null -> Text(sessionsError.orEmpty(), color = Color(0xFFC85C47))
                    sessions.isEmpty() -> Text("No completed sessions contain questions from this dictionary.")
                    else -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        sessions.forEach { session ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSessionIds = if (session.id in selectedSessionIds) {
                                            selectedSessionIds - session.id
                                        } else {
                                            selectedSessionIds + session.id
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = session.id in selectedSessionIds,
                                    onCheckedChange = { checked ->
                                        selectedSessionIds = if (checked) {
                                            selectedSessionIds + session.id
                                        } else {
                                            selectedSessionIds - session.id
                                        }
                                    },
                                )
                                Column {
                                    Text(formatFilterSessionDate(session.startedAt))
                                    Text(
                                        "${session.questionCount} questions · session ${session.id}",
                                        color = Color(0xFF74817B),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sessionPickerOpen = false }) { Text("Done") }
            },
        )
    }
}

@Composable
private fun FilterRangeEditor(
    title: String,
    ranges: List<FilterRangeDraft>,
    onChange: (List<FilterRangeDraft>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Color(0xFF1C2926))
        ranges.forEachIndexed { index, range ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = range.lower,
                    onValueChange = { value ->
                        onChange(ranges.replace(index, range.copy(lower = value)))
                    },
                    label = { Text("From") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = range.upper,
                    onValueChange = { value ->
                        onChange(ranges.replace(index, range.copy(upper = value)))
                    },
                    label = { Text("To") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onChange(ranges.filterIndexed { rangeIndex, _ -> rangeIndex != index }) }) {
                    Text("×")
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange(ranges + FilterRangeDraft()) }) { PlusIcon() }
            Spacer(Modifier.width(4.dp))
            Text("Add range (OR)", color = Color(0xFF74817B))
        }
    }
}

@Composable
private fun PlusIcon() {
    Canvas(Modifier.size(22.dp)) {
        val strokeWidth = size.width * 0.12f
        drawLine(
            Color(0xFF105B49),
            androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.16f),
            androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.84f),
            strokeWidth,
        )
        drawLine(
            Color(0xFF105B49),
            androidx.compose.ui.geometry.Offset(size.width * 0.16f, size.height * 0.5f),
            androidx.compose.ui.geometry.Offset(size.width * 0.84f, size.height * 0.5f),
            strokeWidth,
        )
    }
}

private fun List<TestFilterRange>?.toDrafts(): List<FilterRangeDraft> =
    this.orEmpty().map { FilterRangeDraft(it.lowerBound?.toString().orEmpty(), it.upperBound?.toString().orEmpty()) }
        .ifEmpty { listOf(FilterRangeDraft()) }

private fun List<FilterRangeDraft>.replace(index: Int, value: FilterRangeDraft): List<FilterRangeDraft> =
    mapIndexed { currentIndex, range -> if (currentIndex == index) value else range }

private fun List<FilterRangeDraft>.parseDrafts(): List<TestFilterRange>? {
    val parsed = mutableListOf<TestFilterRange>()
    for (draft in this) {
        val lower = draft.lower.trim().takeIf(String::isNotEmpty)?.toLongOrNull()
        val upper = draft.upper.trim().takeIf(String::isNotEmpty)?.toLongOrNull()
        if ((draft.lower.isNotBlank() && lower == null) ||
            (draft.upper.isNotBlank() && upper == null) ||
            (lower == null && upper == null) ||
            (lower != null && upper != null && lower > upper)
        ) {
            if (draft.lower.isNotBlank() || draft.upper.isNotBlank()) return null
            continue
        }
        parsed += TestFilterRange(lower, upper)
    }
    return parsed
}

private fun formatFilterSessionDate(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
