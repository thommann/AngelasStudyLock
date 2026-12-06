package ai.mannhart.angelasstudylock.ui.study

import android.graphics.drawable.Drawable
import android.text.Html
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File

@Composable
fun HtmlText(
    html: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = 16.sp,
    textAlignment: Int = android.view.View.TEXT_ALIGNMENT_CENTER,
    bold: Boolean = false
) {
    val hasHtml = html.contains('<') || html.contains("file://")

    if (!hasHtml) {
        androidx.compose.material3.Text(
            text = html,
            modifier = modifier,
            color = color,
            fontSize = fontSize,
            fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Bold else null,
            textAlign = if (textAlignment == android.view.View.TEXT_ALIGNMENT_CENTER)
                androidx.compose.ui.text.style.TextAlign.Center else null
        )
    } else {
        AndroidView(
            modifier = modifier.fillMaxWidth(),
            factory = { context ->
                TextView(context).apply {
                    setTextColor(
                        if (color != Color.Unspecified) color.toArgb()
                        else android.graphics.Color.WHITE
                    )
                    textSize = fontSize.value
                    this.textAlignment = textAlignment
                }
            },
            update = { textView ->
                textView.textAlignment = textAlignment
                textView.setTypeface(null, if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                fun renderHtml() {
                    val imageGetter = Html.ImageGetter { source ->
                        try {
                            val path = source.removePrefix("file://")
                            val file = File(path)
                            if (file.exists()) {
                                val drawable = Drawable.createFromPath(file.absolutePath)
                                drawable?.let {
                                    val maxWidth = textView.width.takeIf { w -> w > 0 } ?: 800
                                    val ratio = it.intrinsicHeight.toFloat() / it.intrinsicWidth.toFloat()
                                    val width = maxWidth
                                    val height = (width * ratio).toInt()
                                    it.setBounds(0, 0, width, height)
                                }
                                drawable
                            } else null
                        } catch (_: Exception) {
                            null
                        }
                    }
                    textView.text = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT, imageGetter, null)
                }

                renderHtml()
                // Re-render after layout when actual width is available for correct image sizing
                if (textView.width == 0) {
                    textView.post { renderHtml() }
                }

                if (color != Color.Unspecified) {
                    textView.setTextColor(color.toArgb())
                }
            }
        )
    }
}
