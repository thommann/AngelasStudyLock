package ai.mannhart.angelasstudylock.ui.study

import android.graphics.drawable.Drawable
import android.text.Html
import android.widget.TextView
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
    textAlignment: Int = android.view.View.TEXT_ALIGNMENT_CENTER
) {
    val hasHtml = html.contains('<') || html.contains("file://")

    if (!hasHtml) {
        // Plain text — use regular Text for performance
        androidx.compose.material3.Text(
            text = html,
            modifier = modifier,
            color = color,
            fontSize = fontSize,
            textAlign = if (textAlignment == android.view.View.TEXT_ALIGNMENT_CENTER)
                androidx.compose.ui.text.style.TextAlign.Center else null
        )
    } else {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                TextView(context).apply {
                    setTextColor(if (color != Color.Unspecified) color.toArgb()
                                else android.graphics.Color.WHITE)
                    textSize = fontSize.value
                    this.textAlignment = textAlignment
                }
            },
            update = { textView ->
                val imageGetter = Html.ImageGetter { source ->
                    try {
                        val path = source.removePrefix("file://")
                        val file = File(path)
                        if (file.exists()) {
                            val drawable = Drawable.createFromPath(file.absolutePath)
                            drawable?.let {
                                val maxWidth = textView.width.takeIf { w -> w > 0 } ?: 800
                                val ratio = it.intrinsicHeight.toFloat() / it.intrinsicWidth.toFloat()
                                val width = minOf(it.intrinsicWidth, maxWidth)
                                val height = (width * ratio).toInt()
                                it.setBounds(0, 0, width, height)
                            }
                            drawable
                        } else null
                    } catch (_: Exception) {
                        null
                    }
                }

                val spanned = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT, imageGetter, null)
                textView.text = spanned

                if (color != Color.Unspecified) {
                    textView.setTextColor(color.toArgb())
                }
            }
        )
    }
}
