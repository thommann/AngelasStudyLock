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
    fun lockedByScheduleOrLimits() {
        // within the limits
        assertFalse(LockRules.isLocked(false, 0, 10, 30, 5, 15))
        // over a limit: locked unless there is earned time
        assertTrue(LockRules.isLocked(false, 0, 30, 30, 5, 15))
        assertTrue(LockRules.isLocked(false, 0, 20, 30, 15, 15))
        assertFalse(LockRules.isLocked(false, 3, 30, 30, 15, 15))
        // the schedule ignores earned time
        assertTrue(LockRules.isLocked(true, 3, 0, 30, 0, 15))
    }

    @Test
    fun flagFolders() {
        for (reason in FlagReasons.all) assertEquals(reason, FlagReasons.folder(reason))
        // reasons from before there were subfolders
        assertEquals(FlagReasons.MISTAKE, FlagReasons.folder("Mistake in question/answer"))
        assertEquals("Other", FlagReasons.folder("Duplicate question"))
        assertEquals("Other", FlagReasons.folder(null))

        assertEquals("Other", FlagReasons.withDescription("Other", "  "))
        assertEquals("Blurry image", FlagReasons.withDescription("Other", " Blurry image "))
        assertEquals("Other", FlagReasons.folder("Blurry image"))
        assertEquals(FlagReasons.MISTAKE, FlagReasons.withDescription(FlagReasons.MISTAKE, "ignored"))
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
        assertEquals(QuestionAnswer("Paris is in <b>[country]</b>", "France<br>extra"), qs[1])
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
    fun cardShowsAsAnkiDoes() {
        assertEquals("<div class=\"anki-root\"><div class=\"card nightMode night_mode\">Q</div></div>", CardDocument.body("Q", null))
        assertTrue(CardDocument.body("Q", "A").contains(">Q<hr id=answer>A</div>"))
        // The deck's CSS comes last, so it decides; cards without one get the default
        assertTrue(CardDocument.styles(".card{color:black}").endsWith(".card{color:black}"))
        assertTrue(CardDocument.styles(null).endsWith(CardDocument.DEFAULT_CSS))
        assertEquals("<span>a &amp; b<br>c</span>", CardDocument.contentHtml("a & b\nc"))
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
