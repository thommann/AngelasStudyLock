@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

@JsExport
data class SampleQuestion(val question: String, val answer: String, val album: String)

/** Content a fresh install starts with. */
@JsExport
object SeedData {
    const val APP_LOGO_IMAGE = "app_logo.png"
    const val LOCK_ICON_IMAGE = "lock_icon.png"

    val quotes: Array<String> = arrayOf(
        "The secret of getting ahead is getting started. — Mark Twain",
        "It does not matter how slowly you go as long as you do not stop. — Confucius",
        "Success is the sum of small efforts repeated day in and day out. — Robert Collier",
        "The only way to do great work is to love what you do. — Steve Jobs",
        "Education is the most powerful weapon which you can use to change the world. — Nelson Mandela",
        "The future belongs to those who believe in the beauty of their dreams. — Eleanor Roosevelt",
        "Don't watch the clock; do what it does. Keep going. — Sam Levenson",
        "Study hard what interests you the most in the most undisciplined, irreverent and original manner possible. — Richard Feynman"
    )

    /** Sample questions in hierarchical albums; image sources are [mediaPrefix] + file name. */
    fun sampleQuestions(mediaPrefix: String): Array<SampleQuestion> = arrayOf(
        SampleQuestion("What is the capital of France?", "Paris", "Science::Geography"),
        SampleQuestion("What is the largest planet in our solar system?", "Jupiter", "Science::Geography"),
        SampleQuestion("What is 7 × 8?", "56", "Science::Math"),
        SampleQuestion("What is the square root of 144?", "12", "Science::Math"),
        SampleQuestion("What is the chemical symbol for water?", "H₂O", "Science::Chemistry"),
        SampleQuestion("What is the powerhouse of the cell?", "Mitochondria", "Science::Biology"),
        SampleQuestion("What is the speed of light in km/s (approx)?", "300,000 km/s", "Science::Physics"),
        SampleQuestion("Who wrote 'Romeo and Juliet'?", "William Shakespeare", "Humanities::Literature"),
        SampleQuestion("In which year did World War II end?", "1945", "Humanities::History"),
        SampleQuestion("Who painted the Mona Lisa?", "Leonardo da Vinci", "Humanities::Art"),
        SampleQuestion(
            "What app does this logo belong to?<br><img src=\"$mediaPrefix$APP_LOGO_IMAGE\">",
            "Angela's Study Lock",
            "App::Visual"
        ),
        SampleQuestion(
            "What does this icon represent in the app?<br><img src=\"$mediaPrefix$LOCK_ICON_IMAGE\">",
            "The Lock tab — where you configure app blocking, limits, and schedules",
            "App::Visual"
        ),
        SampleQuestion(
            "What is the longest river in South America?",
            "The Amazon River (approximately 6,400 km)",
            "Science::Geography::South American Physical Features"
        ),
        SampleQuestion(
            "What was the significance of the Treaty of Westphalia?",
            "It established the principle of state sovereignty in international relations",
            "Humanities::History::European Diplomatic History and International Relations"
        ),
    )
}
