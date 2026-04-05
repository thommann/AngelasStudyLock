package ai.mannhart.angelasstudylock

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvParserTest {

    // Replicate the CSV parsing logic from SettingsViewModel
    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        var current = StringBuilder()
        var inQuotes = false
        for (c in line) {
            when {
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    result.add(current.toString().trim())
                    current = StringBuilder()
                }
                else -> current.append(c)
            }
        }
        result.add(current.toString().trim())
        return result
    }

    @Test
    fun `simple CSV line parses correctly`() {
        val result = parseCsvLine("question,answer,topic")
        assertEquals(3, result.size)
        assertEquals("question", result[0])
        assertEquals("answer", result[1])
        assertEquals("topic", result[2])
    }

    @Test
    fun `quoted fields with commas parse correctly`() {
        val result = parseCsvLine("\"What is 2+2, exactly?\",4,Math")
        assertEquals(3, result.size)
        assertEquals("What is 2+2, exactly?", result[0])
        assertEquals("4", result[1])
        assertEquals("Math", result[2])
    }

    @Test
    fun `two-field line works without topic`() {
        val result = parseCsvLine("question,answer")
        assertEquals(2, result.size)
        assertEquals("question", result[0])
        assertEquals("answer", result[1])
    }

    @Test
    fun `empty fields produce empty strings`() {
        val result = parseCsvLine("question,,")
        assertEquals(3, result.size)
        assertEquals("question", result[0])
        assertEquals("", result[1])
        assertEquals("", result[2])
    }

    @Test
    fun `quoted field with no commas strips quotes`() {
        val result = parseCsvLine("\"question\",\"answer\",\"topic\"")
        assertEquals(3, result.size)
        assertEquals("question", result[0])
        assertEquals("answer", result[1])
        assertEquals("topic", result[2])
    }

    @Test
    fun `whitespace around values is trimmed`() {
        val result = parseCsvLine("  question  ,  answer  ,  topic  ")
        assertEquals(3, result.size)
        assertEquals("question", result[0])
        assertEquals("answer", result[1])
        assertEquals("topic", result[2])
    }

    @Test
    fun `full CSV with header parses multiple lines`() {
        val csv = """
            question_text,answer_text,topic_tag
            "What is 2+2?","4","Math"
            "Capital of France?","Paris","Geography"
        """.trimIndent()

        val lines = csv.lines().drop(1).filter { it.isNotBlank() }
        assertEquals(2, lines.size)

        val first = parseCsvLine(lines[0])
        assertEquals("What is 2+2?", first[0])
        assertEquals("4", first[1])
        assertEquals("Math", first[2])

        val second = parseCsvLine(lines[1])
        assertEquals("Capital of France?", second[0])
        assertEquals("Paris", second[1])
        assertEquals("Geography", second[2])
    }
}
