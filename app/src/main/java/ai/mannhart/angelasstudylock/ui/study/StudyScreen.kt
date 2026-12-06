package ai.mannhart.angelasstudylock.ui.study

import ai.mannhart.angelasstudylock.shared.CardLayout
import ai.mannhart.angelasstudylock.shared.Defaults
import ai.mannhart.angelasstudylock.shared.AlbumPaths
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ai.mannhart.angelasstudylock.data.model.Album
import ai.mannhart.angelasstudylock.ui.common.StatusCountBar

@Composable
fun StudyScreen(
    viewModel: StudyViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Usage Stats
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UsageStat(Icons.Default.Schedule, "Today", state.usedTodayMinutes, state.dailyLimit)
                    UsageStat(Icons.Default.HourglassBottom, "This hour", state.usedThisHourMinutes, state.hourlyLimit)
                    IconStat(Icons.Default.Star, "Earned", "${state.earnedMinutesToday}m", MaterialTheme.colorScheme.primary)
                    IconStat(Icons.Default.LocalFireDepartment, "Streak", "${state.currentStreak}", MaterialTheme.colorScheme.primary)
                }
            }

            // Album filter
            if (state.albums.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                val selectedCount = state.selectedAlbumIds.size
                val filterLabel = when {
                    selectedCount == 0 -> "All Albums"
                    selectedCount == 1 -> state.albums.find { it.id in state.selectedAlbumIds }
                        ?.name?.let(AlbumPaths::leafName) ?: "1 album"
                    else -> "$selectedCount albums"
                }

                Box {
                    Surface(
                        onClick = { viewModel.toggleAlbumFilter() },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = filterLabel,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            StatusCountBar(counts = state.statusCounts)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (state.showAlbumFilter) "\u25B4" else "\u25BE",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = state.showAlbumFilter,
                        onDismissRequest = { viewModel.dismissAlbumFilter() }
                    ) {
                        // "All" option
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TriStateCheckbox(
                                        state = when {
                                            selectedCount == 0 -> ToggleableState.On
                                            selectedCount == state.albums.size -> ToggleableState.Off
                                            else -> ToggleableState.Indeterminate
                                        },
                                        onClick = { viewModel.selectAllAlbums() }
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("All Albums", fontWeight = if (selectedCount == 0) FontWeight.Bold else FontWeight.Normal)
                                }
                            },
                            onClick = { viewModel.selectAllAlbums() }
                        )

                        // Tree with checkboxes
                        val sorted = state.albums.sortedBy { it.name.lowercase() }
                        val childIdsMap = remember(sorted) {
                            sorted.associate { a ->
                                a.id to sorted.filter { AlbumPaths.isDescendant(it.name, a.name) }.map { it.id }.toSet()
                            }
                        }
                        for (album in sorted) {
                            val leaf = AlbumPaths.leafName(album.name)
                            val depth = AlbumPaths.depth(album.name)
                            val childrenIds = childIdsMap[album.id] ?: emptySet()
                            val hasChildren = childrenIds.isNotEmpty()
                            val childIds = childrenIds + album.id

                            val toggleState = when {
                                childIds.all { it in state.selectedAlbumIds } -> ToggleableState.On
                                childIds.any { it in state.selectedAlbumIds } -> ToggleableState.Indeterminate
                                else -> ToggleableState.Off
                            }

                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.padding(start = (depth * 24).dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TriStateCheckbox(
                                            state = toggleState,
                                            onClick = { viewModel.toggleAlbum(album) }
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = leaf,
                                            fontWeight = if (album.id in state.selectedAlbumIds) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                },
                                onClick = { viewModel.toggleAlbum(album) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (state.isLoading) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (state.noQuestionsAvailable) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (state.allOnCooldown) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "All questions are on cooldown",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Recently answered questions need time before they reappear. Come back in a few minutes!",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Text(
                                text = "No questions available",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Import questions in Settings to get started",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                state.currentQuestion?.let { question ->
                    // Album, topic, and status row — single line, no wrapping
                    // Priority: status (always full) > album (shrink 2nd) > topic (shrink 1st)
                    val albumName = state.albums.find { it.id == question.albumId }
                        ?.name?.let(AlbumPaths::leafName)
                    val hasAlbum = albumName != null

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasAlbum) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = albumName!!,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text(
                                text = question.studyStatus.displayName,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Question Card
                    val cardScrollState = rememberScrollState()
                    LaunchedEffect(state.isAnswerRevealed) {
                        if (state.isAnswerRevealed) {
                            cardScrollState.animateScrollTo(0)
                        }
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(cardScrollState)
                                .padding(24.dp),
                            verticalArrangement = if (state.isAnswerRevealed) Arrangement.Top else Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (state.isAnswerRevealed) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                "Correct answer",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        // A list of options (correct ones highlighted) reads best
                                        // left-aligned at normal size; a short answer big and bold.
                                        val answerIsOptions = CardLayout.hasAnswerOptions(question.answerText)
                                        HtmlText(
                                            html = CardLayout.highlightCorrectOptions(question.answerText),
                                            modifier = Modifier.fillMaxWidth(),
                                            fontSize = if (answerIsOptions) 17.sp else 22.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            textAlignment = if (answerIsOptions) android.view.View.TEXT_ALIGNMENT_VIEW_START
                                            else android.view.View.TEXT_ALIGNMENT_CENTER,
                                            bold = !answerIsOptions
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(24.dp))
                            }

                            HtmlText(
                                html = question.questionText,
                                modifier = Modifier.fillMaxWidth(),
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                // Multiple-choice options line up on the left
                                textAlignment = if (CardLayout.hasAnswerOptions(question.questionText))
                                    android.view.View.TEXT_ALIGNMENT_VIEW_START
                                else android.view.View.TEXT_ALIGNMENT_CENTER
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action buttons
                    if (!state.isAnswerRevealed) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { viewModel.showFlagDialog() }) {
                                Icon(
                                    Icons.Default.Flag,
                                    contentDescription = "Flag",
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Button(
                                onClick = { viewModel.revealAnswer() },
                                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Text("Show Answer", fontSize = 16.sp)
                            }
                            IconButton(onClick = { viewModel.skipQuestion() }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Skip",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.markWrong() },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.tertiary
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Wrong")
                            }
                            Button(
                                onClick = { viewModel.markCorrect() },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Correct")
                            }
                        }
                    }
                }
            }

            // Earned time notification
            if (state.lastEarnedAmount > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "+${state.lastEarnedAmount} min earned!",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }

    // Flag dialog
    if (state.showFlagDialog) {
        FlagDialog(
            onDismiss = { viewModel.dismissFlagDialog() },
            onConfirm = { reason -> viewModel.flagQuestion(reason) }
        )
    }
}



@Composable
private fun FlagDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val reasons = Defaults.flagReasons.toList()
    var selectedReason by remember { mutableStateOf("") }
    var customReason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Flag Question") },
        text = {
            Column {
                Text("Select a reason:", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                reasons.forEach { reason ->
                    OutlinedButton(
                        onClick = { selectedReason = reason },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        colors = if (selectedReason == reason) {
                            ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        } else {
                            ButtonDefaults.outlinedButtonColors()
                        }
                    ) {
                        Text(reason, fontSize = 13.sp)
                    }
                }
                if (selectedReason == Defaults.FLAG_REASON_OTHER) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextField(
                        value = customReason,
                        onValueChange = { customReason = it },
                        placeholder = { Text("Describe the issue") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val reason = if (selectedReason == Defaults.FLAG_REASON_OTHER) customReason else selectedReason
                    if (reason.isNotBlank()) onConfirm(reason)
                },
                enabled = selectedReason.isNotBlank() && (selectedReason != Defaults.FLAG_REASON_OTHER || customReason.isNotBlank())
            ) {
                Text("Flag")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun UsageStat(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, used: Long, limit: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp),
            tint = if (used >= limit) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = "${used}m / ${limit}m",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = if (used >= limit) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurface
        )
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun IconStat(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = color)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = color)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
