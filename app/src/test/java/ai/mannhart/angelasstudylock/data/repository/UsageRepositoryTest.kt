package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class UsageRepositoryTest {

    private lateinit var repo: UsageRepository
    private lateinit var prefs: UsagePreferences
    private lateinit var dataStore: DataStore<Preferences>

    @Before
    fun setup() {
        // Create a temporary file-backed DataStore for testing
        val testFile = File.createTempFile("test_prefs", ".preferences_pb")
        testFile.deleteOnExit()
        dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        ) { testFile }
        prefs = UsagePreferences(dataStore)
        repo = UsageRepository(prefs)
    }

    @Test
    fun `initial earned minutes is 0`() = runBlocking {
        assertEquals(0, repo.earnedMinutes.first())
    }

    @Test
    fun `recordCorrectAnswer earns 1 minute on normal answer`() = runBlocking {
        val earned = repo.recordCorrectAnswer(currentStreak = 0)
        assertEquals(1, earned)
        assertEquals(1, repo.earnedMinutes.first())
    }

    @Test
    fun `recordCorrectAnswer earns 11 minutes on 10th streak`() = runBlocking {
        // Streak is 9, so this answer makes it 10 (10 % 10 == 0)
        val earned = repo.recordCorrectAnswer(currentStreak = 9)
        assertEquals(11, earned) // 1 normal + 10 bonus
        assertEquals(11, repo.earnedMinutes.first())
    }

    @Test
    fun `recordCorrectAnswer earns 1 minute on non-10 streak`() = runBlocking {
        val earned = repo.recordCorrectAnswer(currentStreak = 4)
        assertEquals(1, earned)
    }

    @Test
    fun `recordCorrectAnswer earns 11 minutes on 20th streak`() = runBlocking {
        val earned = repo.recordCorrectAnswer(currentStreak = 19)
        assertEquals(11, earned) // 1 normal + 10 bonus
    }

    @Test
    fun `recordWrongAnswer resets streak to 0`() = runBlocking {
        // First earn some streak
        repo.recordCorrectAnswer(currentStreak = 0) // streak becomes 1
        repo.recordCorrectAnswer(currentStreak = 1) // streak becomes 2

        repo.recordWrongAnswer()
        assertEquals(0, prefs.currentStreak.first())
    }

    @Test
    fun `recordWrongAnswer does not remove earned minutes`() = runBlocking {
        repo.recordCorrectAnswer(currentStreak = 0) // earns 1 min
        repo.recordCorrectAnswer(currentStreak = 1) // earns 1 min
        val earnedBefore = repo.earnedMinutes.first()
        assertEquals(2, earnedBefore)

        repo.recordWrongAnswer()
        val earnedAfter = repo.earnedMinutes.first()
        assertEquals(2, earnedAfter) // unchanged
    }

    @Test
    fun `multiple correct answers accumulate earned minutes`() = runBlocking {
        repo.recordCorrectAnswer(currentStreak = 0) // 1 min
        repo.recordCorrectAnswer(currentStreak = 1) // 1 min
        repo.recordCorrectAnswer(currentStreak = 2) // 1 min
        assertEquals(3, repo.earnedMinutes.first())
    }

    @Test
    fun `resetDaily clears everything`() = runBlocking {
        repo.recordCorrectAnswer(currentStreak = 0)
        repo.recordCorrectAnswer(currentStreak = 1)
        repo.resetDaily()

        assertEquals(0, repo.earnedMinutes.first())
        assertEquals(0, repo.currentStreak.first())
        assertEquals(0, repo.totalAnsweredToday.first())
    }

    @Test
    fun `service enabled state persists`() = runBlocking {
        assertEquals(false, repo.serviceEnabled.first())
        repo.setServiceEnabled(true)
        assertEquals(true, repo.serviceEnabled.first())
        repo.setServiceEnabled(false)
        assertEquals(false, repo.serviceEnabled.first())
    }

    @Test
    fun `total answered increments on correct and wrong`() = runBlocking {
        repo.recordCorrectAnswer(currentStreak = 0)
        repo.recordWrongAnswer()
        repo.recordCorrectAnswer(currentStreak = 0)
        assertEquals(3, repo.totalAnsweredToday.first())
    }

    @Test
    fun `streak bonus at exactly 10 answers`() = runBlocking {
        // Simulate 10 correct answers in a row
        var totalEarned = 0
        for (i in 0 until 10) {
            totalEarned += repo.recordCorrectAnswer(currentStreak = i)
        }
        // 9 normal (1 each) + 1 bonus (1 + 10) = 9 + 11 = 20
        assertEquals(20, totalEarned)
        assertEquals(20, repo.earnedMinutes.first())
    }
}
