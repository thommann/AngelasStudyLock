package ai.mannhart.angelasstudylock.ui.albums

import ai.mannhart.angelasstudylock.shared.Rewards
import ai.mannhart.angelasstudylock.shared.AlbumPaths
import ai.mannhart.angelasstudylock.shared.FlagReasons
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OutlinedFlag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ai.mannhart.angelasstudylock.data.model.Album
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.ui.common.StatusCountBar
import ai.mannhart.angelasstudylock.ui.study.HtmlText

@Composable
fun AlbumsScreen(
    viewModel: AlbumViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val albumCounts by viewModel.albumCounts.collectAsStateWithLifecycle()
    val albumStatusCounts by viewModel.albumStatusCounts.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val rewardState by viewModel.rewardState.collectAsStateWithLifecycle()
    var selectedStatuses by remember {
        mutableStateOf(StudyStatus.entries.filter { it != StudyStatus.FLAGGED }.toSet())
    }
    val onToggleStatus: (StudyStatus) -> Unit = { status ->
        selectedStatuses = if (status in selectedStatuses) {
            selectedStatuses - status
        } else {
            selectedStatuses + status
        }
    }

    if (importState.showImportScreen) {
        BackHandler { viewModel.dismissQuestionImport() }
        QuestionImportScreen(
            onAddQuestion = { q, a -> viewModel.addQuestion(q, a) },
            onImportApkg = { uri ->
                viewModel.importApkg(uri)
                viewModel.dismissQuestionImport()
            },
            onBack = { viewModel.dismissQuestionImport() },
            modifier = modifier
        )
        return
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        if (detail.target != null) {
            BackHandler { viewModel.navigateUp() }
            AlbumDetailView(
                detail = detail,
                viewModel = viewModel,
                selectedStatuses = selectedStatuses,
                onToggleStatus = onToggleStatus
            )
        } else {
            AlbumOverview(
                state = state,
                albumCounts = albumCounts,
                albumStatusCounts = albumStatusCounts,
                importState = importState,
                rewardState = rewardState,
                viewModel = viewModel,
                selectedStatuses = selectedStatuses,
                onToggleStatus = onToggleStatus
            )
        }
    }
}

private data class TreeNode(
    val album: Album? = null,
    val displayName: String,
    val fullPath: String,
    val ownCount: Int = 0,
    val children: List<TreeNode> = emptyList(),
    val ownStatusCounts: Map<StudyStatus, Int> = emptyMap()
) {
    val totalCount: Int get() = ownCount + children.sumOf { it.totalCount }
    val totalStatusCounts: Map<StudyStatus, Int> get() {
        val merged = ownStatusCounts.toMutableMap()
        for (child in children) {
            for ((status, count) in child.totalStatusCounts) {
                merged[status] = (merged[status] ?: 0) + count
            }
        }
        return merged
    }
}

private fun buildTree(
    albums: List<Album>,
    counts: Map<Long, Int>,
    statusCounts: Map<Long?, Map<StudyStatus, Int>>
): List<TreeNode> {
    data class AlbumInfo(val album: Album, val parts: List<String>, val count: Int)

    val infos = albums.map { album ->
        AlbumInfo(album, album.name.split(AlbumPaths.SEPARATOR).map { it.trim() }, counts[album.id] ?: 0)
    }.sortedBy { it.album.name.lowercase() }

    fun buildLevel(items: List<AlbumInfo>, depth: Int): List<TreeNode> {
        val groups = items.groupBy { it.parts.getOrElse(depth) { "" } }
        return groups.map { (name, group) ->
            val exactMatch = group.find { it.parts.size == depth + 1 }
            val deeper = group.filter { it.parts.size > depth + 1 }
            val children = if (deeper.isNotEmpty()) buildLevel(deeper, depth + 1) else emptyList()
            TreeNode(
                album = exactMatch?.album,
                displayName = name,
                fullPath = group.first().parts.take(depth + 1).joinToString(AlbumPaths.SEPARATOR),
                ownCount = exactMatch?.count ?: 0,
                children = children,
                ownStatusCounts = exactMatch?.album?.id?.let { statusCounts[it] } ?: emptyMap()
            )
        }
    }

    return buildLevel(infos, 0)
}

private fun filterTree(nodes: List<TreeNode>, selectedStatuses: Set<StudyStatus>): List<TreeNode> {
    return nodes.mapNotNull { node ->
        val filteredChildren = filterTree(node.children, selectedStatuses)
        val filteredOwnCount = node.ownStatusCounts.entries
            .filter { it.key in selectedStatuses }
            .sumOf { it.value }
        val filteredNode = node.copy(
            ownCount = filteredOwnCount,
            children = filteredChildren,
            ownStatusCounts = node.ownStatusCounts.filterKeys { it in selectedStatuses }
        )
        if (filteredNode.totalCount > 0) filteredNode else null
    }
}

@Composable
private fun AlbumOverview(
    state: AlbumsScreenState,
    albumCounts: Map<Long, Int>,
    albumStatusCounts: Map<Long?, Map<StudyStatus, Int>>,
    importState: AlbumViewModel.ImportState,
    rewardState: AlbumViewModel.RewardConfig,
    viewModel: AlbumViewModel,
    selectedStatuses: Set<StudyStatus>,
    onToggleStatus: (StudyStatus) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    val tree = remember(state.albums, albumCounts, albumStatusCounts) {
        buildTree(state.albums, albumCounts, albumStatusCounts)
    }
    val filteredTree = remember(tree, selectedStatuses) {
        filterTree(tree, selectedStatuses)
    }
    val filteredTotalCount = remember(state.globalStatusCounts, selectedStatuses) {
        state.globalStatusCounts.entries
            .filter { it.key in selectedStatuses }
            .sumOf { it.value }
    }
    val filteredUncategorizedCount = remember(albumStatusCounts, selectedStatuses) {
        val uncatCounts = albumStatusCounts[null] ?: emptyMap()
        uncatCounts.entries.filter { it.key in selectedStatuses }.sumOf { it.value }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = "Albums",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${filteredTotalCount} questions total",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp
            )
            if (state.globalStatusCounts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                StatusCountBar(
                    counts = state.globalStatusCounts,
                    showLabels = true,
                    selectedStatuses = selectedStatuses,
                    onToggleStatus = onToggleStatus
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        fun renderTree(nodes: List<TreeNode>, depth: Int) {
            for (node in nodes) {
                item(key = "tree_${node.fullPath}") {
                    TreeAlbumCard(
                        node = node,
                        depth = depth,
                        onAlbumClick = { album -> viewModel.selectAlbum(album) }
                    )
                }
            }
        }

        renderTree(filteredTree, 0)

        if (filteredUncategorizedCount > 0) {
            item {
                AlbumCard(
                    displayName = "Uncategorized",
                    fullName = "Uncategorized",
                    count = filteredUncategorizedCount,
                    statusCounts = (albumStatusCounts[null] ?: emptyMap()).filterKeys { it in selectedStatuses },
                    depth = 0,
                    onClick = { viewModel.selectUncategorized() }
                )
            }
        }

        if (state.flaggedCount > 0) {
            item {
                FlagFolderCard(
                    name = "Flagged",
                    count = state.flaggedCount,
                    onClick = { viewModel.selectFlagged() }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("New Album")
            }
        }

        // Rewards config
        item {
            Spacer(modifier = Modifier.height(16.dp))
            SectionCard(title = "Rewards") {
                Text("Configure how many minutes are earned per correct answer", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                LimitRow(label = "Per correct", value = rewardState.minutesPerCorrect, onValueChange = { viewModel.setMinutesPerCorrect(it) })
                LimitRow(label = "Streak", value = rewardState.streakLength, onValueChange = { viewModel.setStreakLength(it) }, suffix = "")
                LimitRow(label = "Bonus", value = rewardState.streakBonus, onValueChange = { viewModel.setStreakBonus(it) })
                Spacer(modifier = Modifier.height(4.dp))
                Text("Every ${rewardState.streakLength} correct in a row \u2192 +${rewardState.streakBonus}m bonus", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Cooldown before a question reappears", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                LimitRow(label = "After wrong", value = rewardState.wrongCooldownMinutes, onValueChange = { viewModel.setWrongCooldown(it) })
                LimitRow(label = "After correct", value = rewardState.correctCooldownMinutes, onValueChange = { viewModel.setCorrectCooldown(it) })
            }
        }

        // Questions management
        item {
            SectionCard(title = "Questions") {
                if (importState.isImporting) {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Importing\u2026", fontSize = 14.sp)
                    }
                }
                importState.importMessage?.let { msg ->
                    Surface(
                        color = if (msg.startsWith("Import failed")) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = msg, modifier = Modifier.padding(12.dp), fontSize = 13.sp,
                            color = if (msg.startsWith("Import failed")) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                OutlinedButton(
                    onClick = { viewModel.clearImportMessage(); viewModel.showQuestionImport() },
                    modifier = Modifier.fillMaxWidth(), enabled = !importState.isImporting
                ) {
                    Icon(Icons.Default.Add, contentDescription = null); Spacer(modifier = Modifier.width(8.dp)); Text("Add / Import Questions")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.showDeleteAllDialog() }, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null); Spacer(modifier = Modifier.width(8.dp)); Text("Delete All Questions")
                }
            }
        }

        // Reset Questions
        item {
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedButton(
                onClick = { viewModel.showResetQuestionsDialog() }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
            ) { Text("Reset Questions & Albums") }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }

    if (showCreateDialog) {
        TextInputDialog(
            title = "New Album", label = "Album name", confirmText = "Create",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name -> viewModel.createAlbum(name); showCreateDialog = false }
        )
    }

    if (importState.showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDeleteAllDialog() },
            title = { Text("Delete All Questions") },
            text = { Text("This will permanently delete all questions and cannot be undone.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteAllQuestions(); viewModel.dismissDeleteAllDialog() }) { Text("Delete All", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { viewModel.dismissDeleteAllDialog() }) { Text("Cancel") } }
        )
    }

    if (importState.showResetDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissResetQuestionsDialog() },
            title = { Text("Reset Questions") },
            text = { Text("This will delete all questions, albums, and reward settings, then restore the default sample questions. Lock settings are not affected.") },
            confirmButton = { TextButton(onClick = { viewModel.resetQuestions() }) { Text("Reset", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { viewModel.dismissResetQuestionsDialog() }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun TreeAlbumCard(
    node: TreeNode,
    depth: Int,
    onAlbumClick: (Album) -> Unit
) {
    var expanded by remember { mutableStateOf(true) }
    val hasChildren = node.children.isNotEmpty()

    Column(modifier = Modifier.padding(start = if (depth > 0) 16.dp else 0.dp)) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (node.album != null) {
                        onAlbumClick(node.album)
                    } else if (hasChildren) {
                        expanded = !expanded
                    }
                },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.displayName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                    if (node.totalStatusCounts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        StatusCountBar(counts = node.totalStatusCounts)
                    }
                }
                if (hasChildren) {
                    IconButton(onClick = { expanded = !expanded }) {
                        Icon(
                            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (hasChildren && expanded) {
            Spacer(modifier = Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (child in node.children) {
                    TreeAlbumCard(
                        node = child,
                        depth = depth + 1,
                        onAlbumClick = onAlbumClick
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumCard(
    displayName: String,
    fullName: String,
    count: Int,
    statusCounts: Map<StudyStatus, Int> = emptyMap(),
    depth: Int,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 16).dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
                if (depth > 0) {
                    Text(
                        text = fullName,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (statusCounts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    StatusCountBar(counts = statusCounts)
                }
            }
            Text(
                text = "$count",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AlbumDetailView(
    detail: AlbumDetailState,
    viewModel: AlbumViewModel,
    selectedStatuses: Set<StudyStatus>,
    onToggleStatus: (StudyStatus) -> Unit
) {
    val target = detail.target ?: return
    val title = when (target) {
        is AlbumDetailTarget.RealAlbum -> target.album.name
        is AlbumDetailTarget.Uncategorized -> "Uncategorized"
        is AlbumDetailTarget.Flagged -> target.folder ?: "Flagged"
    }
    var showOverflow by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var editingQuestion by remember { mutableStateOf<Question?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.navigateUp() }) {
                Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back")
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AlbumPaths.leafName(title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${detail.visibleQuestions(selectedStatuses).size} questions",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (target is AlbumDetailTarget.RealAlbum) {
                IconButton(onClick = { showOverflow = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(
                    expanded = showOverflow,
                    onDismissRequest = { showOverflow = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            showOverflow = false
                            viewModel.showRenameDialog()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete album") },
                        onClick = {
                            showOverflow = false
                            viewModel.showDeleteDialog()
                        }
                    )
                    if (detail.questions.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Delete all questions", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showOverflow = false
                                showDeleteAllConfirm = true
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val detailStatusCounts = remember(detail.questions) {
            detail.questions
                .filter { !it.isFlagged }
                .groupBy { it.studyStatus }
                .mapValues { it.value.size }
        }
        if (detailStatusCounts.isNotEmpty()) {
            StatusCountBar(
                counts = detailStatusCounts,
                showLabels = true,
                selectedStatuses = selectedStatuses,
                onToggleStatus = onToggleStatus
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        val filteredQuestions = remember(detail.target, detail.questions, selectedStatuses) {
            detail.visibleQuestions(selectedStatuses)
        }

        if (target is AlbumDetailTarget.Flagged && target.folder == null) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(detail.flagFolders(), key = { it.first }) { (folder, count) ->
                    FlagFolderCard(name = folder, count = count, onClick = { viewModel.selectFlagFolder(folder) })
                }
            }
        } else if (filteredQuestions.isEmpty()) {
            Text(
                text = "No questions",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filteredQuestions, key = { it.id }) { question ->
                    QuestionCard(
                        question = question,
                        showUnflag = target is AlbumDetailTarget.Flagged,
                        onUnflag = { viewModel.unflagQuestion(question) },
                        onEdit = { editingQuestion = question },
                        onDelete = { viewModel.deleteQuestion(question.id) }
                    )
                }
            }
        }
    }

    // Rename dialog
    if (detail.showRenameDialog && target is AlbumDetailTarget.RealAlbum) {
        TextInputDialog(
            title = "Rename Album",
            label = "Album name",
            initialValue = target.album.name,
            confirmText = "Rename",
            onDismiss = { viewModel.dismissRenameDialog() },
            onConfirm = { name ->
                viewModel.renameAlbum(target.album.id, name)
            }
        )
    }

    // Delete dialog
    if (detail.showDeleteDialog && target is AlbumDetailTarget.RealAlbum) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDeleteDialog() },
            title = { Text("Delete Album") },
            text = { Text("What should happen to the ${detail.questions.size} questions in this album?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAlbum(target.album.id, deleteQuestions = true)
                }) {
                    Text("Delete questions too", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { viewModel.dismissDeleteDialog() }) {
                        Text("Cancel")
                    }
                    TextButton(onClick = {
                        viewModel.deleteAlbum(target.album.id, deleteQuestions = false)
                    }) {
                        Text("Keep questions")
                    }
                }
            }
        )
    }

    if (showDeleteAllConfirm && target is AlbumDetailTarget.RealAlbum) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text("Delete All Questions") },
            text = { Text("Delete all ${detail.questions.size} questions in this album? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteAllConfirm = false
                    viewModel.deleteAllQuestionsInAlbum(target.album.id)
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    editingQuestion?.let { question ->
        QuestionEditDialog(
            question = question,
            onDismiss = { editingQuestion = null },
            onConfirm = { questionText, answerText ->
                viewModel.updateQuestion(question.copy(questionText = questionText, answerText = answerText))
                editingQuestion = null
            }
        )
    }
}

@Composable
private fun QuestionEditDialog(
    question: Question,
    onDismiss: () -> Unit,
    onConfirm: (questionText: String, answerText: String) -> Unit
) {
    var questionText by remember { mutableStateOf(question.questionText) }
    var answerText by remember { mutableStateOf(question.answerText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Question") },
        text = {
            Column {
                OutlinedTextField(
                    value = questionText,
                    onValueChange = { questionText = it },
                    label = { Text("Question") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 6
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = answerText,
                    onValueChange = { answerText = it },
                    label = { Text("Answer") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 6
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(questionText, answerText) },
                enabled = questionText.isNotBlank() && answerText.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/** The Flagged folder or one of its subfolders */
@Composable
private fun FlagFolderCard(name: String, count: Int, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Flag,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(end = 8.dp)
            )
            Text(
                name,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text(
                "$count",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
private fun QuestionCard(
    question: Question,
    showUnflag: Boolean,
    onUnflag: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Status badge
            Surface(
                color = when (question.studyStatus) {
                    StudyStatus.NEVER_ASKED -> MaterialTheme.colorScheme.surfaceVariant
                    StudyStatus.WRONG -> MaterialTheme.colorScheme.tertiaryContainer
                    StudyStatus.CORRECT_ONCE -> MaterialTheme.colorScheme.primaryContainer
                    StudyStatus.MASTERED -> MaterialTheme.colorScheme.primaryContainer
                    StudyStatus.FLAGGED -> MaterialTheme.colorScheme.tertiaryContainer
                },
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = question.studyStatus.displayName,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    fontSize = 11.sp,
                    color = when (question.studyStatus) {
                        StudyStatus.NEVER_ASKED -> MaterialTheme.colorScheme.onSurfaceVariant
                        StudyStatus.WRONG -> MaterialTheme.colorScheme.onTertiaryContainer
                        StudyStatus.CORRECT_ONCE -> MaterialTheme.colorScheme.onPrimaryContainer
                        StudyStatus.MASTERED -> MaterialTheme.colorScheme.onPrimaryContainer
                        StudyStatus.FLAGGED -> MaterialTheme.colorScheme.onTertiaryContainer
                    }
                )
            }

            // Reasons that have no folder of their own
            val flagReason = question.flagReason
            if (question.isFlagged && flagReason != null && FlagReasons.folder(flagReason) != flagReason) {
                Text(
                    text = flagReason,
                    modifier = Modifier.padding(top = 4.dp),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            HtmlText(
                html = question.questionText,
                modifier = Modifier.fillMaxWidth(),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
            )

            Spacer(modifier = Modifier.height(4.dp))

            HtmlText(
                html = question.answerText,
                modifier = Modifier.fillMaxWidth(),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (showUnflag) {
                    IconButton(onClick = onUnflag) {
                        Icon(
                            Icons.Default.OutlinedFlag,
                            contentDescription = "Unflag",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Edit",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDelete) {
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

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String = "",
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                enabled = text.isNotBlank()
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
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
private fun LimitRow(label: String, value: Int, onValueChange: (Int) -> Unit, suffix: String = "min") {
    var textValue by remember(value) { mutableStateOf(value.toString()) }
    var isEditing by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 14.sp, modifier = Modifier.width(80.dp))
        OutlinedTextField(
            value = if (isEditing) textValue else value.toString(),
            onValueChange = { text -> textValue = text.filter { it.isDigit() }; textValue.toIntOrNull()?.let { onValueChange(Rewards.clampLimit(it)) } },
            modifier = Modifier.width(100.dp).onFocusChanged { state ->
                if (state.isFocused) { isEditing = true; textValue = "" }
                else { isEditing = false; if (textValue.isBlank()) textValue = value.toString() }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            suffix = if (suffix.isNotEmpty()) {{ Text(suffix) }} else null
        )
    }
}

@Composable
private fun QuestionImportScreen(
    onAddQuestion: (String, String) -> Unit,
    onImportApkg: (Uri) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var questionText by remember { mutableStateOf("") }
    var answerText by remember { mutableStateOf("") }
    val apkgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { onImportApkg(it) }
    }
    Column(modifier = modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back") }
            Text("Add Questions", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Add Single Question", fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = questionText, onValueChange = { questionText = it }, label = { Text("Question") }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = answerText, onValueChange = { answerText = it }, label = { Text("Answer") }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { if (questionText.isNotBlank() && answerText.isNotBlank()) { onAddQuestion(questionText, answerText); questionText = ""; answerText = "" } },
                    modifier = Modifier.fillMaxWidth(), enabled = questionText.isNotBlank() && answerText.isNotBlank()
                ) { Text("Add Question") }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Import Anki Deck", fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Import .apkg files exported from Anki", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = { apkgLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FileUpload, contentDescription = null); Spacer(modifier = Modifier.width(8.dp)); Text("Choose .apkg File")
                }
            }
        }
    }
}
