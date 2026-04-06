package ai.mannhart.angelasstudylock.ui.lock

import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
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
fun LockScreen(
    viewModel: LockViewModel,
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
            serviceEnabled = state.serviceEnabled,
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
                    text = "Lock",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Service toggle
            item {
                val canDisable = !uiState.anyLimitReached || !state.serviceEnabled
                SectionCard(title = "Monitoring Service") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable app blocking")
                            Text(
                                text = if (state.serviceEnabled) "Active" else "Inactive",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!canDisable) {
                                Text(
                                    text = "Cannot disable while a limit is reached",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Switch(
                            checked = state.serviceEnabled,
                            onCheckedChange = { viewModel.toggleService(it) },
                            enabled = canDisable || !state.serviceEnabled
                        )
                    }
                }
            }

            // Blocked Apps
            item {
                SectionCard(title = "Blocked Apps") {
                    if (state.blockedApps.isEmpty()) {
                        Text("No apps blocked", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    } else {
                        state.blockedApps.forEach { app ->
                            Text(text = app.displayName, modifier = Modifier.padding(vertical = 2.dp), fontSize = 14.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { viewModel.showAppPicker() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Manage Blocked Apps")
                    }
                }
            }

            // Daily Limits
            item {
                SectionCard(title = "Daily Screen Time Limits") {
                    Text("Minutes per day for blocked apps (resets at 03:00)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (uiState.anyLimitReached) {
                        Text(
                            text = "Cannot edit while a limit is reached",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                    dayNames.forEachIndexed { index, name ->
                        val dayOfWeek = index + 1
                        val current = state.dailyLimits.find { it.dayOfWeek == dayOfWeek }?.maxMinutes ?: 30
                        LimitRow(label = name, value = current, onValueChange = { viewModel.setDailyLimit(dayOfWeek, it) }, enabled = !uiState.anyLimitReached)
                    }
                }
            }

            // Hourly Limits
            item {
                SectionCard(title = "Hourly Limits") {
                    Text("Minutes per hour for blocked apps", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (uiState.anyLimitReached) {
                        Text(
                            text = "Cannot edit while a limit is reached",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                    dayNames.forEachIndexed { index, name ->
                        val dayOfWeek = index + 1
                        val current = state.hourlyLimits.find { it.dayOfWeek == dayOfWeek }?.maxMinutesPerHour ?: 15
                        LimitRow(label = name, value = current, onValueChange = { viewModel.setHourlyLimit(dayOfWeek, it) }, enabled = !uiState.anyLimitReached)
                    }
                }
            }

            // Block Schedule
            item {
                SectionCard(title = "Block Schedule") {
                    Text("Time ranges when apps are always blocked", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (uiState.anyLimitReached) {
                        Text(
                            text = "Cannot edit while a limit is reached",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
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
                    OutlinedButton(onClick = { viewModel.showScheduleEditor() }, modifier = Modifier.fillMaxWidth(), enabled = !uiState.anyLimitReached) {
                        Text("Edit Schedule")
                    }
                }
            }

            // Quotes
            item {
                SectionCard(title = "Inspirational Quotes") {
                    Text("${state.quotes.size} quotes", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { viewModel.showQuoteEditor() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Manage Quotes")
                    }
                }
            }

            // Reset Lock Settings
            item {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = { viewModel.showResetDialog() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Text("Reset Lock Settings")
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    if (uiState.showResetDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissResetDialog() },
            title = { Text("Reset Lock Settings") },
            text = { Text("This will reset all blocking settings, limits, schedules, and quotes to defaults. Questions and albums are not affected.") },
            confirmButton = {
                TextButton(onClick = { viewModel.resetLockSettings() }) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissResetDialog() }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun LimitRow(label: String, value: Int, onValueChange: (Int) -> Unit, suffix: String = "min", enabled: Boolean = true) {
    var textValue by remember(value) { mutableStateOf(value.toString()) }
    var isEditing by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
                    if (state.isFocused) { isEditing = true; textValue = "" }
                    else { isEditing = false; if (textValue.isBlank()) textValue = value.toString() }
                },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            suffix = if (suffix.isNotEmpty()) {{ Text(suffix) }} else null,
            enabled = enabled
        )
    }
}

@Composable
private fun AppPickerScreen(
    apps: List<InstalledApp>, searchQuery: String, onSearchChange: (String) -> Unit,
    onToggle: (InstalledApp) -> Unit, onBack: () -> Unit, serviceEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back") }
            Text("Select Apps to Block", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (serviceEnabled) {
            Text(
                text = "Disable blocking to remove apps",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 48.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(value = searchQuery, onValueChange = onSearchChange, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Search apps...") }, singleLine = true)
        Spacer(modifier = Modifier.height(8.dp))
        val filtered = if (searchQuery.isBlank()) apps else apps.filter { it.displayName.contains(searchQuery, ignoreCase = true) }
        LazyColumn {
            items(filtered, key = { it.packageName }) { app ->
                val canToggle = !app.isBlocked || !serviceEnabled
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = app.isBlocked,
                        onCheckedChange = { if (canToggle) onToggle(app) },
                        enabled = canToggle
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(app.displayName, fontSize = 14.sp)
                        Text(app.packageName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleEditorScreen(
    entries: List<BlockScheduleEntry>, onAdd: (BlockScheduleEntry) -> Unit,
    onDelete: (Long) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier
) {
    val dayNames = listOf("", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    var showAddDialog by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back") }
            Text("Block Schedule", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(entries, key = { it.id }) { entry ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(text = dayNames.getOrElse(entry.dayOfWeek) { "?" }, fontWeight = FontWeight.SemiBold)
                            Text(text = "${"%02d:%02d".format(entry.startHour, entry.startMinute)} - ${"%02d:%02d".format(entry.endHour, entry.endMinute)}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDelete(entry.id) }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null); Spacer(modifier = Modifier.width(8.dp)); Text("Add Schedule Block")
        }
    }
    if (showAddDialog) {
        AddScheduleDialog(onDismiss = { showAddDialog = false }, onConfirm = { onAdd(it); showAddDialog = false })
    }
}

@Composable
private fun AddScheduleDialog(onDismiss: () -> Unit, onConfirm: (BlockScheduleEntry) -> Unit) {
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        dayNames.take(4).forEachIndexed { index, name -> DayChip(name, selected = selectedDay == index + 1) { selectedDay = index + 1 } }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        dayNames.drop(4).forEachIndexed { index, name -> DayChip(name, selected = selectedDay == index + 5) { selectedDay = index + 5 } }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextField(value = startHour, onValueChange = { startHour = it.take(2) }, modifier = Modifier.width(56.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Text(":", modifier = Modifier.padding(horizontal = 4.dp))
                    TextField(value = startMinute, onValueChange = { startMinute = it.take(2) }, modifier = Modifier.width(56.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Text(" - ", modifier = Modifier.padding(horizontal = 8.dp))
                    TextField(value = endHour, onValueChange = { endHour = it.take(2) }, modifier = Modifier.width(56.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Text(":", modifier = Modifier.padding(horizontal = 4.dp))
                    TextField(value = endMinute, onValueChange = { endMinute = it.take(2) }, modifier = Modifier.width(56.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(BlockScheduleEntry(dayOfWeek = selectedDay, startHour = startHour.toIntOrNull()?.coerceIn(0, 23) ?: 0, startMinute = startMinute.toIntOrNull()?.coerceIn(0, 59) ?: 0, endHour = endHour.toIntOrNull()?.coerceIn(0, 23) ?: 0, endMinute = endMinute.toIntOrNull()?.coerceIn(0, 59) ?: 0))
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun QuoteEditorScreen(
    quotes: List<ai.mannhart.angelasstudylock.data.model.Quote>, onAdd: (String) -> Unit,
    onDelete: (Long) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier
) {
    var newQuote by remember { mutableStateOf("") }
    Column(modifier = modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back") }
            Text("Inspirational Quotes", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(value = newQuote, onValueChange = { newQuote = it }, label = { Text("New quote") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = { if (newQuote.isNotBlank()) { onAdd(newQuote.trim()); newQuote = "" } }, modifier = Modifier.fillMaxWidth(), enabled = newQuote.isNotBlank()) {
            Icon(Icons.Default.Add, contentDescription = null); Spacer(modifier = Modifier.width(8.dp)); Text("Add Quote")
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("${quotes.size} quotes", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(quotes, key = { it.id }) { quote ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(text = quote.text, modifier = Modifier.weight(1f), fontSize = 13.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                        IconButton(onClick = { onDelete(quote.id) }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error) }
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
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = name, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
