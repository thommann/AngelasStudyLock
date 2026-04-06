package ai.mannhart.angelasstudylock.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.mannhart.angelasstudylock.data.model.StudyStatus

@Composable
fun StatusCountBar(
    counts: Map<StudyStatus, Int>,
    modifier: Modifier = Modifier,
    showLabels: Boolean = false
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StudyStatus.entries
            .filter { it != StudyStatus.FLAGGED }
            .sortedBy { it.drawPriority }
            .forEach { status ->
                StatusChip(status = status, count = counts[status] ?: 0, showLabel = showLabels)
            }
    }
}

@Composable
private fun StatusChip(status: StudyStatus, count: Int, showLabel: Boolean = false) {
    val bgColor = when (status) {
        StudyStatus.NEVER_ASKED -> MaterialTheme.colorScheme.surfaceVariant
        StudyStatus.WRONG -> MaterialTheme.colorScheme.tertiaryContainer
        StudyStatus.CORRECT_ONCE -> MaterialTheme.colorScheme.primaryContainer
        StudyStatus.MASTERED -> MaterialTheme.colorScheme.primary
        StudyStatus.FLAGGED -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val textColor = when (status) {
        StudyStatus.NEVER_ASKED -> MaterialTheme.colorScheme.onSurfaceVariant
        StudyStatus.WRONG -> MaterialTheme.colorScheme.onTertiaryContainer
        StudyStatus.CORRECT_ONCE -> MaterialTheme.colorScheme.onPrimaryContainer
        StudyStatus.MASTERED -> MaterialTheme.colorScheme.onPrimary
        StudyStatus.FLAGGED -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = if (showLabel) "${status.displayName} $count" else "$count",
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}
