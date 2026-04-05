package ai.mannhart.angelasstudylock.ui.settings

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ai.mannhart.angelasstudylock.data.model.BlockScheduleEntry

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.showAppPicker) {
        BackHandler { viewModel.dismissAppPicker() }
        AppPickerScreen(
            apps = uiState.installedApps,
            searchQuery = uiState.appSearchQuery,
            onSearchChange = { viewModel.updateAppSearch(it) },
            onToggle = { viewModel.toggleAppBlocked(it) },
            onBack = { viewModel.dismissAppPicker() },
            modifier = modifier
        )
        return
    }

    if (uiState.showQuestionImport) {
        BackHandler { viewModel.dismissQuestionImport() }
        QuestionImportScreen(
            onAddQuestion = { q, a, t -> viewModel.addQuestion(q, a, t) },
            onImportApkg = { uri ->
                viewModel.importApkg(uri)
                viewModel.dismissQuestionImport()
            },
            onBack = { viewModel.dismissQuestionImport() },
            modifier = modifier
        )
        return
    }

    if (uiState.showScheduleEditor) {
        BackHandler { viewModel.dismissScheduleEditor() }
        ScheduleEditorScreen(
            entries = state.scheduleEntries,
            onAdd = { viewModel.addScheduleEntry(it) },
            onDelete = { viewModel.deleteScheduleEntry(it) },
            onBack = { viewModel.dismissScheduleEditor() },
            modifier = modifier
        )
        return
    }

    if (uiState.showQuoteEditor) {
        BackHandler { viewModel.dismissQuoteEditor() }
        QuoteEditorScreen(
            quotes = state.quotes,
            onAdd = { viewModel.addQuote(it) },
            onDelete = { viewModel.deleteQuote(it) },
            onBack = { viewModel.dismissQuoteEditor() },
            modifier = modifier
        )
        return
    }

    val focusManager = LocalFocusManager.current

    Surface(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            ) { focusManager.clearFocus() },
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "Settings",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Service toggle
            item {
                SettingsCard(title = "Monitoring Service") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Enable app blocking")
                            Text(
                                text = if (state.serviceEnabled) "Active" else "Inactive",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.serviceEnabled,
                            onCheckedChange = { viewModel.toggleService(it) }
                        )
                    }
                }
            }

            // Blocked Apps
            item {
                SettingsCard(title = "Blocked Apps") {
                    if (state.blockedApps.isEmpty()) {
                        Text(
                            "No apps blocked",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    } else {
                        state.blockedApps.forEach { app ->
                            Text(
                                text = app.displayName,
                                modifier = Modifier.padding(vertical = 2.dp),
                                fontSize = 14.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.showAppPicker() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Manage Blocked Apps")
                    }
                }
            }

            // Daily Limits
            item {
                SettingsCard(title = "Daily Screen Time Limits") {
                    Text(
                        "Minutes per day for blocked apps (resets at 03:00)",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                    dayNames.forEachIndexed { index, name ->
                        val dayOfWeek = index + 1
                        val current = state.dailyLimits.find { it.dayOfWeek == dayOfWeek }?.maxMinutes ?: 30
                        LimitRow(
                            label = name,
                            value = current,
                            onValueChange = { viewModel.setDailyLimit(dayOfWeek, it) }
                        )
                    }
                }
            }

            // Hourly Limits
            item {
                SettingsCard(title = "Hourly Limits") {
                    Text(
                        "Minutes per hour for blocked apps",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                    dayNames.forEachIndexed { index, name ->
                        val dayOfWeek = index + 1
                        val current = state.hourlyLimits.find { it.dayOfWeek == dayOfWeek }?.maxMinutesPerHour ?: 15
                        LimitRow(
                            label = name,
                            value = current,
                            onValueChange = { viewModel.setHourlyLimit(dayOfWeek, it) }
                        )
                    }
                }
            }

            // Block Schedule
            item {
                SettingsCard(title = "Block Schedule") {
                    Text(
                        "Time ranges when apps are always blocked",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.scheduleEntries.isNotEmpty()) {
                        val dayNames = listOf("", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                        state.scheduleEntries.forEach { entry ->
                            Text(
                                text = "${dayNames.getOrElse(entry.dayOfWeek) { "?" }}: ${"%02d:%02d".format(entry.startHour, entry.startMinute)} - ${"%02d:%02d".format(entry.endHour, entry.endMinute)}",
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.showScheduleEditor() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Edit Schedule")
                    }
                }
            }

            // Questions
            item {
                SettingsCard(title = "Rewards") {
                    Text(
                        "Configure how many minutes are earned per correct answer",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LimitRow(
                        label = "Per correct",
                        value = state.minutesPerCorrect,
                        onValueChange = { viewModel.setMinutesPerCorrect(it) }
                    )
                    LimitRow(
                        label = "Streak",
                        value = state.streakLength,
                        onValueChange = { viewModel.setStreakLength(it) },
                        suffix = ""
                    )
                    LimitRow(
                        label = "Bonus",
                        value = state.streakBonus,
                        onValueChange = { viewModel.setStreakBonus(it) }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Every ${state.streakLength} correct in a row → +${state.streakBonus}m bonus",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quotes
            item {
                SettingsCard(title = "Inspirational Quotes") {
                    Text(
                        "${state.quotes.size} quotes",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.showQuoteEditor() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Manage Quotes")
                    }
                }
            }

            // Questions
            item {
                SettingsCard(title = "Questions") {
                    if (uiState.isImporting) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Importing\u2026", fontSize = 14.sp)
                        }
                    }
                    uiState.importMessage?.let { msg ->
                        Surface(
                            color = if (msg.startsWith("Import failed"))
                                MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                modifier = Modifier.padding(12.dp),
                                fontSize = 13.sp,
                                color = if (msg.startsWith("Import failed"))
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.clearImportMessage()
                            viewModel.showQuestionImport()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !uiState.isImporting
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add / Import Questions")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.showDeleteAllDialog() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete All Questions")
                    }
                }
            }

            // Factory Reset
            item {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = { viewModel.showFactoryResetDialog() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Text("Factory Reset")
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    if (uiState.showFactoryResetDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissFactoryResetDialog() },
            title = { Text("Factory Reset") },
            text = { Text("This will delete all questions, albums, and settings and restore the app to its default state. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { viewModel.factoryReset() }) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissFactoryResetDialog() }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (uiState.showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDeleteAllDialog() },
            title = { Text("Delete All Questions") },
            text = { Text("This will permanently delete all questions and cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAllQuestions()
                    viewModel.dismissDeleteAllDialog()
                }) {
                    Text("Delete All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDeleteAllDialog() }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun LimitRow(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    suffix: String = "min"
) {
    var textValue by remember(value) { mutableStateOf(value.toString()) }
    var isEditing by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 14.sp, modifier = Modifier.width(48.dp))
        OutlinedTextField(
            value = if (isEditing) textValue else value.toString(),
            onValueChange = { text ->
                textValue = text.filter { it.isDigit() }
                textValue.toIntOrNull()?.let { onValueChange(it.coerceIn(0, 1440)) }
            },
            modifier = Modifier.width(100.dp)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        isEditing = true
                        textValue = ""
                    } else {
                        isEditing = false
                        if (textValue.isBlank()) {
                            textValue = value.toString()
                        }
                    }
                },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            suffix = if (suffix.isNotEmpty()) {{ Text(suffix) }} else null
        )
    }
}

@Composable
private fun AppPickerScreen(
    apps: List<InstalledApp>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onToggle: (InstalledApp) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back")
            }
            Text("Select Apps to Block", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search apps...") },
            singleLine = true
        )
        Spacer(modifier = Modifier.height(8.dp))

        val filtered = if (searchQuery.isBlank()) apps
        else apps.filter { it.displayName.contains(searchQuery, ignoreCase = true) }

        LazyColumn {
            items(filtered, key = { it.packageName }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = app.isBlocked,
                        onCheckedChange = { onToggle(app) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(app.displayName, fontSize = 14.sp)
                        Text(
                            app.packageName,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionImportScreen(
    onAddQuestion: (String, String, String) -> Unit,
    onImportApkg: (Uri) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var questionText by remember { mutableStateOf("") }
    var answerText by remember { mutableStateOf("") }
    var topicTag by remember { mutableStateOf("") }

    val apkgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { onImportApkg(it) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back")
            }
            Text("Add Questions", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Manual add
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Add Single Question", fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = questionText,
                    onValueChange = { questionText = it },
                    label = { Text("Question") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = answerText,
                    onValueChange = { answerText = it },
                    label = { Text("Answer") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = topicTag,
                    onValueChange = { topicTag = it },
                    label = { Text("Topic (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (questionText.isNotBlank() && answerText.isNotBlank()) {
                            onAddQuestion(questionText, answerText, topicTag)
                            questionText = ""
                            answerText = ""
                            topicTag = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = questionText.isNotBlank() && answerText.isNotBlank()
                ) {
                    Text("Add Question")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Anki Import
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Import Anki Deck", fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Import .apkg files exported from Anki",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { apkgLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Choose .apkg File")
                }
            }
        }
    }
}

@Composable
private fun ScheduleEditorScreen(
    entries: List<BlockScheduleEntry>,
    onAdd: (BlockScheduleEntry) -> Unit,
    onDelete: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dayNames = listOf("", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back")
            }
            Text("Block Schedule", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(entries, key = { it.id }) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = dayNames.getOrElse(entry.dayOfWeek) { "?" },
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${"%02d:%02d".format(entry.startHour, entry.startMinute)} - ${"%02d:%02d".format(entry.endHour, entry.endMinute)}",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDelete(entry.id) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = { showAddDialog = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add Schedule Block")
        }
    }

    if (showAddDialog) {
        AddScheduleDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { entry ->
                onAdd(entry)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddScheduleDialog(
    onDismiss: () -> Unit,
    onConfirm: (BlockScheduleEntry) -> Unit
) {
    var selectedDay by remember { mutableIntStateOf(1) }
    var startHour by remember { mutableStateOf("22") }
    var startMinute by remember { mutableStateOf("00") }
    var endHour by remember { mutableStateOf("07") }
    var endMinute by remember { mutableStateOf("00") }
    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Schedule Block") },
        text = {
            Column {
                Text("Day:", fontSize = 14.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Column {
                    // First row: Mon-Thu
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        dayNames.take(4).forEachIndexed { index, name ->
                            val day = index + 1
                            DayChip(name, selected = selectedDay == day) { selectedDay = day }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    // Second row: Fri-Sun
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        dayNames.drop(4).forEachIndexed { index, name ->
                            val day = index + 5
                            DayChip(name, selected = selectedDay == day) { selectedDay = day }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextField(
                        value = startHour,
                        onValueChange = { startHour = it.take(2) },
                        modifier = Modifier.width(56.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Text(":", modifier = Modifier.padding(horizontal = 4.dp))
                    TextField(
                        value = startMinute,
                        onValueChange = { startMinute = it.take(2) },
                        modifier = Modifier.width(56.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Text(" - ", modifier = Modifier.padding(horizontal = 8.dp))
                    TextField(
                        value = endHour,
                        onValueChange = { endHour = it.take(2) },
                        modifier = Modifier.width(56.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Text(":", modifier = Modifier.padding(horizontal = 4.dp))
                    TextField(
                        value = endMinute,
                        onValueChange = { endMinute = it.take(2) },
                        modifier = Modifier.width(56.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        BlockScheduleEntry(
                            dayOfWeek = selectedDay,
                            startHour = startHour.toIntOrNull()?.coerceIn(0, 23) ?: 0,
                            startMinute = startMinute.toIntOrNull()?.coerceIn(0, 59) ?: 0,
                            endHour = endHour.toIntOrNull()?.coerceIn(0, 23) ?: 0,
                            endMinute = endMinute.toIntOrNull()?.coerceIn(0, 59) ?: 0
                        )
                    )
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun QuoteEditorScreen(
    quotes: List<ai.mannhart.angelasstudylock.data.model.Quote>,
    onAdd: (String) -> Unit,
    onDelete: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var newQuote by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back")
            }
            Text("Inspirational Quotes", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Add new quote
        OutlinedTextField(
            value = newQuote,
            onValueChange = { newQuote = it },
            label = { Text("New quote") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                if (newQuote.isNotBlank()) {
                    onAdd(newQuote.trim())
                    newQuote = ""
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = newQuote.isNotBlank()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add Quote")
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text("${quotes.size} quotes", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(quotes, key = { it.id }) { quote ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = quote.text,
                            modifier = Modifier.weight(1f),
                            fontSize = 13.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                        )
                        IconButton(onClick = { onDelete(quote.id) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayChip(name: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = name,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
