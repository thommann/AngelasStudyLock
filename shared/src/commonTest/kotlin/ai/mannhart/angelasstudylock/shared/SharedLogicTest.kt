package ai.mannhart.angelasstudylock.shared

import ai.mannhart.angelasstudylock.data.model.StudyStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedLogicTest {

    @Test
    fun rewardsAddBonusOnStreakMultiples() {
        assertEquals(1, Rewards.minutesForCorrect(0, 1, 10, 10))
        assertEquals(11, Rewards.minutesForCorrect(9, 1, 10, 10))
        assertEquals(2, Rewards.minutesForCorrect(10, 2, 10, 10))
        assertEquals(13, Rewards.minutesForCorrect(19, 3, 10, 10))
    }

    @Test
    fun rewardClamps() {
        assertEquals(1, Rewards.clampMinutesPerCorrect(0))
        assertEquals(2, Rewards.clampStreakLength(1))
        assertEquals(1440, Rewards.clampLimit(5000))
        assertEquals(0, Rewards.clampCooldown(-3))
    }

    @Test
    fun cooldownDependsOnStatus() {
        val now = 100.0 * 60_000
        assertTrue(StudyRules.isOffCooldown(StudyStatus.WRONG, null, now, 5, 10))
        assertTrue(StudyRules.isOffCooldown(StudyStatus.WRONG, now - 6 * 60_000, now, 5, 10))
        assertFalse(StudyRules.isOffCooldown(StudyStatus.CORRECT_ONCE, now - 6 * 60_000, now, 5, 10))
        assertTrue(StudyRules.isOffCooldown(StudyStatus.MASTERED, now - 11 * 60_000, now, 5, 10))
    }

    @Test
    fun priorityOrderStartsWithNewQuestions() {
        assertEquals(
            listOf(StudyStatus.NEVER_ASKED, StudyStatus.WRONG, StudyStatus.CORRECT_ONCE, StudyStatus.MASTERED),
            StudyRules.priorityStatuses.toList()
        )
    }

    @Test
    fun scheduleWindows() {
        val at = { h: Int, m: Int -> h * 3600 + m * 60 }
        assertTrue(LockRules.isInWindow(9, 0, 17, 0, at(12, 0)))
        assertFalse(LockRules.isInWindow(9, 0, 17, 0, at(17, 1)))
        // spans midnight
        assertTrue(LockRules.isInWindow(22, 0, 7, 0, at(23, 30)))
        assertTrue(LockRules.isInWindow(22, 0, 7, 0, at(6, 59)))
        assertFalse(LockRules.isInWindow(22, 0, 7, 0, at(12, 0)))
    }

    @Test
    fun blockReasons() {
        assertNull(LockRules.blockReason(10, 30, 5, 15))
        assertEquals("Daily limit reached: 30m / 30m", LockRules.blockReason(30, 30, 5, 15))
        assertEquals("Hourly limit reached: 15m / 15m", LockRules.blockReason(20, 30, 15, 15))
        assertEquals("Hourly and daily limits reached", LockRules.blockReason(30, 30, 15, 15))
        assertEquals("07:05", LockRules.formatTime(7, 5))
    }

    @Test
    fun albumPaths() {
        assertEquals("Math", AlbumPaths.leafName("Science::Math"))
        assertEquals(1, AlbumPaths.depth("Science::Math"))
        assertTrue(AlbumPaths.isDescendant("Science::Math", "Science"))
        assertFalse(AlbumPaths.isDescendant("Sciences", "Science"))
        assertEquals(
            listOf("A", "A::B", "A::B::C", "D"),
            AlbumPaths.withParents(arrayOf("A::B::C", "D", "A::B")).toList()
        )
    }

    @Test
    fun ankiBasicNote() {
        val fields = AnkiNotes.splitFields("Front <img src=\"a.png\">\u001fBack [sound:x.mp3]", "media/")
        val qs = AnkiNotes.parseNote(fields, isCloze = false)
        assertEquals(1, qs.size)
        assertEquals("Front <img src=\"media/a.png\">", qs[0].question)
        assertEquals("Back", qs[0].answer)
    }

    @Test
    fun ankiKeepsAbsoluteImageSources() {
        val html = "<img src=\"https://x.org/a.png\"><img src=\"file:///a.png\">"
        assertEquals(html, AnkiNotes.resolveMediaPaths(html, "media/"))
    }

    @Test
    fun ankiClozeCreatesOneQuestionPerNumber() {
        val qs = AnkiNotes.parseNote(arrayOf("{{c1::Paris}} is in {{c2::France::country}}", "extra"), isCloze = true)
        assertEquals(2, qs.size)
        assertEquals(QuestionAnswer("<b>[...]</b> is in France", "Paris<br>extra"), qs[0])
        assertEquals(QuestionAnswer("Paris is in <b>[country]</b>", "France<br>extra", 1), qs[1])
    }

    @Test
    fun ankiRendersCardTemplates() {
        val names = arrayOf("Frage", "Optionen", "Antwort", "Kommentar")
        val qfmt = "<div>{{Frage}}</div>{{#Optionen}}<div class=\"opts\">{{Optionen}}</div>{{/Optionen}}"
        val afmt = "{{FrontSide}}<hr id=answer>{{#Antwort}}<b>{{Antwort}}</b>{{/Antwort}}" +
            "{{#Kommentar}}<i>{{Kommentar}}</i>{{/Kommentar}}{{^Kommentar}}-{{/Kommentar}}"
        val qs = AnkiNotes.parseNoteWithTemplates(
            arrayOf("Q?", "a) x<br>b) y", "b) y", "<br>"), names, arrayOf(qfmt), arrayOf(afmt), isCloze = false
        )
        assertEquals(1, qs.size)
        assertEquals("<div>Q?</div><div class=\"opts\">a) x<br>b) y</div>", qs[0].question)
        assertEquals("<b>b) y</b>-", qs[0].answer)
    }

    @Test
    fun ankiSkipsTemplatesWithEmptyFront() {
        val qs = AnkiNotes.parseNoteWithTemplates(
            arrayOf("Front", ""), arrayOf("Front", "Back"),
            arrayOf("{{Front}}", "{{Back}}"), arrayOf("{{Back}}", "{{text:Front}}"), isCloze = false
        )
        assertEquals(0, qs.size) // the first card's back is empty, the second's front is
    }

    @Test
    fun correctOptionsAreHighlighted() {
        val answer = "<div class=\"ln\">a) x</div><div class=\"ln ok\"><b>b) y (X)</b></div>"
        val out = CardLayout.highlightCorrectOptions(answer)
        assertTrue(out.startsWith("<div class=\"ln\">a) x</div><div style="))
        assertTrue(out.contains("><b>b) y (X)</b></span></div>"))
        assertEquals("<b>56</b>", CardLayout.highlightCorrectOptions("<b>56</b>"))
    }

    @Test
    fun answerLabelsGetSpace() {
        assertEquals(
            "<div><small>RICHTIGE ANTWORT</small></div><div class=\"ans\">x</div><br><div><small>KOMMENTAR</small></div><div>y</div>",
            CardLayout.answerHtml("<div class=\"lbl\">Richtige Antwort</div><div class=\"ans\">x</div><div class=\"lbl\">Kommentar</div><div>y</div>")
        )
    }

    @Test
    fun ankiCardsKeepTheirTemplateNumber() {
        val qs = AnkiNotes.parseNoteWithTemplates(
            arrayOf("F", "B"), arrayOf("Front", "Back"),
            arrayOf("{{Front}}", "{{Back}}"), arrayOf("{{Back}}", "{{Front}}"), isCloze = false
        )
        assertEquals(listOf(0, 1), qs.map { it.ord })
        assertEquals("anki:abc/1", AnkiNotes.sourceId("abc", 1))
    }

    @Test
    fun cardCssIsSanitized() {
        val css = "@import url('https://x.test/a.css');.a{background:url(https://x.test/t.png)}</style><script>"
        val clean = CardDocument.sanitizeCss(css)
        assertFalse(clean.contains("x.test"))
        assertFalse(clean.contains("</style", ignoreCase = true))
        assertTrue(clean.contains(".a{background:none}"))
    }

    @Test
    fun cardsWithoutDarkVariantShowLight() {
        val nightCss = ".nightMode .card{color:#eee}"
        val lightCss = ".card{color:black}"
        assertFalse(CardDocument.isLight(nightCss))
        assertFalse(CardDocument.isLight("")) // no deck CSS: the app's dark style
        assertTrue(CardDocument.isLight(lightCss))
        assertFalse(CardDocument.styles(nightCss).contains("background: transparent !important"))
        assertTrue(CardDocument.styles("").contains("background: transparent !important"))
        assertTrue(CardDocument.styles(lightCss).contains(".card { color: #000; background-color: #fff; }"))
        assertTrue(CardDocument.body("Q", null, nightCss).contains("card nightMode night_mode"))
        assertFalse(CardDocument.body("Q", null, lightCss).contains("nightMode"))
    }

    @Test
    fun cardBodyPutsAnswerAboveQuestion() {
        val body = CardDocument.body("Q", "A", "")
        assertTrue(body.indexOf(">A<") < body.indexOf(">Q<"))
        assertFalse(CardDocument.body("Q", null, "").contains("sl-answer"))
        assertEquals("<span class=\"plain\">a &lt; b</span>", CardDocument.plainText("a < b"))
    }

    @Test
    fun fallbackDeck() {
        assertEquals("Bio", AnkiNotes.fallbackDeckName(arrayOf("Default", "Bio")))
        assertEquals("Default", AnkiNotes.fallbackDeckName(arrayOf("Default")))
        assertEquals("Anki Import", AnkiNotes.fallbackDeckName(emptyArray()))
    }

    @Test
    fun seedData() {
        val qs = SeedData.sampleQuestions("img/")
        assertEquals(14, qs.size)
        assertTrue(qs.any { it.question.contains("src=\"img/app_logo.png\"") })
        assertEquals(8, SeedData.quotes.size)
    }

    @Test
    fun paletteHex() {
        assertEquals("#12111a", Palette.hex(Palette.BACKGROUND))
        assertEquals("#9b6dbf", Palette.hex(Palette.ACCENT))
    }
}
