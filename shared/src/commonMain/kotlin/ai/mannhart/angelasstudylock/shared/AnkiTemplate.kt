package ai.mannhart.angelasstudylock.shared

/**
 * Minimal renderer for Anki card templates (`qfmt` / `afmt`): field replacements
 * (`{{Field}}`, with filters such as `{{text:Field}}`), conditional sections
 * (`{{#Field}}…{{/Field}}`) and inverted sections (`{{^Field}}…{{/Field}}`).
 */
internal object AnkiTemplate {

    private sealed class Node {
        class Text(val text: String) : Node()
        class Field(val spec: String) : Node()
        class Section(val name: String, val inverted: Boolean, val children: List<Node>) : Node()
    }

    private val mustacheTag = Regex("""\{\{([\s\S]*?)\}\}""")
    private val htmlTag = Regex("""<[^>]*>""")
    private val nbsp = Regex("""&nbsp;""", RegexOption.IGNORE_CASE)

    fun render(template: String, fields: Map<String, String>): String =
        renderNodes(parse(template), fields)

    /** Whether a field counts as filled in, as Anki decides for `{{#Field}}`. */
    fun isNonEmpty(value: String?): Boolean =
        value != null && value.replace(htmlTag, "").replace(nbsp, " ").isNotBlank()

    /** Text of [html] without tags, to test whether a rendered side has any content. */
    fun hasContent(html: String): Boolean =
        html.contains("<img", ignoreCase = true) || isNonEmpty(html)

    private fun parse(template: String): List<Node> {
        val root = mutableListOf<Node>()
        val stack = ArrayDeque<MutableList<Node>>()
        stack.addLast(root)
        // Names and kinds of open sections, parallel to [stack] (minus the root).
        val open = ArrayDeque<Pair<String, Boolean>>()
        var pos = 0
        for (m in mustacheTag.findAll(template)) {
            val current = stack.last()
            if (m.range.first > pos) current.add(Node.Text(template.substring(pos, m.range.first)))
            pos = m.range.last + 1
            val inner = m.groupValues[1].trim()
            when {
                inner.startsWith("#") || inner.startsWith("^") -> {
                    open.addLast(inner.substring(1).trim() to inner.startsWith("^"))
                    stack.addLast(mutableListOf())
                }
                inner.startsWith("/") -> {
                    val name = inner.substring(1).trim()
                    if (open.isNotEmpty() && open.last().first == name) {
                        val (sectionName, inverted) = open.removeLast()
                        val children = stack.removeLast()
                        stack.last().add(Node.Section(sectionName, inverted, children))
                    }
                    // A stray closing tag is ignored.
                }
                inner.startsWith("!") -> Unit // comment
                else -> current.add(Node.Field(inner))
            }
        }
        if (pos < template.length) stack.last().add(Node.Text(template.substring(pos)))
        // Close sections left open at the end of the template.
        while (open.isNotEmpty()) {
            val (sectionName, inverted) = open.removeLast()
            val children = stack.removeLast()
            stack.last().add(Node.Section(sectionName, inverted, children))
        }
        return root
    }

    private fun renderNodes(nodes: List<Node>, fields: Map<String, String>): String = buildString {
        for (node in nodes) when (node) {
            is Node.Text -> append(node.text)
            is Node.Field -> append(renderField(node.spec, fields))
            is Node.Section -> {
                val filled = isNonEmpty(fields[node.name])
                if (filled != node.inverted) append(renderNodes(node.children, fields))
            }
        }
    }

    private fun renderField(spec: String, fields: Map<String, String>): String {
        val parts = spec.split(":")
        val name = parts.last().trim()
        val filters = parts.dropLast(1).map { it.trim() }
        var value = fields[name] ?: return ""
        // Filters apply innermost (rightmost) first.
        for (filter in filters.asReversed()) {
            value = when (filter) {
                "text" -> value.replace(htmlTag, "")
                "type", "tts", "tts-voices" -> "" // typing boxes and text-to-speech don't apply here
                else -> value // hint, furigana, kana, … : show the content as is
            }
        }
        return value
    }
}
