package ai.mannhart.angelasstudylock.ui.albums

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ai.mannhart.angelasstudylock.data.model.Album
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.ui.study.HtmlText

@Composable
fun AlbumsScreen(
    viewModel: AlbumViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val albumCounts by viewModel.albumCounts.collectAsStateWithLifecycle()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        if (detail.target != null) {
            BackHandler { viewModel.clearSelection() }
            AlbumDetailView(
                detail = detail,
                viewModel = viewModel
            )
        } else {
            AlbumOverview(
                state = state,
                albumCounts = albumCounts,
                viewModel = viewModel
            )
        }
    }
}

private data class TreeNode(
    val album: Album? = null,
    val displayName: String,
    val fullPath: String,
    val ownCount: Int = 0,
    val children: List<TreeNode> = emptyList()
) {
    val totalCount: Int get() = ownCount + children.sumOf { it.totalCount }
}

private fun buildTree(albums: List<Album>, counts: Map<Long, Int>): List<TreeNode> {
    data class AlbumInfo(val album: Album, val parts: List<String>, val count: Int)

    val infos = albums.map { album ->
        AlbumInfo(album, album.name.split("::").map { it.trim() }, counts[album.id] ?: 0)
    }.sortedBy { it.album.name.lowercase() }

    fun buildLevel(items: List<AlbumInfo>, depth: Int): List<TreeNode> {
        val groups = items.groupBy { it.parts.getOrElse(depth) { "" } }
        return groups.map { (name, group) ->
            // Find the album that exactly matches this level (no deeper parts)
            val exactMatch = group.find { it.parts.size == depth + 1 }
            val deeper = group.filter { it.parts.size > depth + 1 }
            val children = if (deeper.isNotEmpty()) buildLevel(deeper, depth + 1) else emptyList()
            TreeNode(
                album = exactMatch?.album,
                displayName = name,
                fullPath = group.first().parts.take(depth + 1).joinToString("::"),
                ownCount = exactMatch?.count ?: 0,
                children = children
            )
        }
    }

    return buildLevel(infos, 0)
}

@Composable
private fun AlbumOverview(
    state: AlbumsScreenState,
    albumCounts: Map<Long, Int>,
    viewModel: AlbumViewModel
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    val tree = remember(state.albums, albumCounts) { buildTree(state.albums, albumCounts) }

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
                text = "${state.totalCount} questions total",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp
            )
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

        renderTree(tree, 0)

        if (state.uncategorizedCount > 0) {
            item {
                AlbumCard(
                    displayName = "Uncategorized",
                    fullName = "Uncategorized",
                    count = state.uncategorizedCount,
                    depth = 0,
                    onClick = { viewModel.selectUncategorized() }
                )
            }
        }

        if (state.flaggedCount > 0) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.selectFlagged() },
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
                        Text("Flagged", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            "${state.flaggedCount}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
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

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }

    if (showCreateDialog) {
        TextInputDialog(
            title = "New Album",
            label = "Album name",
            confirmText = "Create",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createAlbum(name)
                showCreateDialog = false
            }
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

    Column(modifier = Modifier.padding(start = (depth * 16).dp)) {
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
                Text(
                    text = node.displayName,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${node.totalCount}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                if (hasChildren) {
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(24.dp)
                    ) {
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
    viewModel: AlbumViewModel
) {
    val target = detail.target ?: return
    val title = when (target) {
        is AlbumDetailTarget.RealAlbum -> target.album.name
        is AlbumDetailTarget.Uncategorized -> "Uncategorized"
        is AlbumDetailTarget.Flagged -> "Flagged"
    }
    var showOverflow by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.clearSelection() }) {
                Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back")
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.split("::").last().trim(),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${detail.questions.size} questions",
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

        Spacer(modifier = Modifier.height(12.dp))

        if (detail.questions.isEmpty()) {
            Text(
                text = "No questions",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(detail.questions, key = { it.id }) { question ->
                    QuestionCard(
                        question = question,
                        showUnflag = target is AlbumDetailTarget.Flagged,
                        onUnflag = { viewModel.unflagQuestion(question) },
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
}

@Composable
private fun QuestionCard(
    question: Question,
    showUnflag: Boolean,
    onUnflag: () -> Unit,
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

            Spacer(modifier = Modifier.height(8.dp))

            HtmlText(
                html = question.questionText,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
            )

            Spacer(modifier = Modifier.height(4.dp))

            HtmlText(
                html = question.answerText,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
            )

            if (question.topicTag.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = question.topicTag,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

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
