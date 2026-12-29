package `in`.enterweb.slinger.core.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.data.local.RunbookDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class CliCheatsheetEntry(
    val vendor: String,
    val category: String,
    val description: String,
    val command: String,
    val explanation: String
)

data class KbSnippet(
    val source: String,
    val vendor: String,
    val category: String,
    val title: String,
    val content: String,
    val score: Double
)

@Singleton
open class LocalKbRetriever @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val runbookDao: RunbookDao
) {
    private val json = Json { ignoreUnknownKeys = true }
    private var cachedCheatsheets: List<CliCheatsheetEntry>? = null

    open suspend fun retrieveRelevantSnippets(
        query: String,
        maxCount: Int = 5,
        workspaceId: String? = null
    ): List<KbSnippet> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim().lowercase(Locale.ROOT)
        if (cleanQuery.isBlank()) return@withContext emptyList()

        val tokens = cleanQuery.split(Regex("""[\s,._\-:;/()]+""")).filter { it.length > 1 }
        val cheatsheets = loadCheatsheets()

        val scoredSnippets = mutableListOf<KbSnippet>()

        // 1. Score CLI Cheatsheet entries
        for (item in cheatsheets) {
            val score = calculateMatchScore(tokens, item.vendor, item.category, item.description, item.command)
            if (score > 0.0) {
                scoredSnippets.add(
                    KbSnippet(
                        source = "CLI Knowledge Base: ${item.vendor}",
                        vendor = item.vendor,
                        category = item.category,
                        title = item.description,
                        content = item.command,
                        score = score
                    )
                )
            }
        }

        // 2. Score Runbooks from Room database
        try {
            val runbooks = if (workspaceId != null) {
                runbookDao.getRunbooksListByWorkspace(workspaceId)
            } else {
                runbookDao.getRunbooksList()
            }
            for (rb in runbooks) {
                val score = calculateMatchScore(tokens, rb.title, rb.description, rb.stepsJson)
                if (score > 0.0) {
                    scoredSnippets.add(
                        KbSnippet(
                            source = "Workspace Runbook",
                            vendor = "Runbook",
                            category = "Automation",
                            title = rb.title,
                            content = rb.description,
                            score = score + 0.5 // Slight boost for user workspace runbooks
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        scoredSnippets.sortedByDescending { it.score }.take(maxCount)
    }

    private fun loadCheatsheets(): List<CliCheatsheetEntry> {
        cachedCheatsheets?.let { return it }
        return try {
            val jsonString = context.assets.open("cli_cheatsheets.json").bufferedReader().use { it.readText() }
            val list = json.decodeFromString<List<CliCheatsheetEntry>>(jsonString)
            cachedCheatsheets = list
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun calculateMatchScore(
        tokens: List<String>,
        vararg fields: String
    ): Double {
        var score = 0.0
        val combinedText = fields.joinToString(" ").lowercase(Locale.ROOT)

        for (token in tokens) {
            if (combinedText.contains(token)) {
                score += when {
                    // Exact match bonus for vendor name or command keyword
                    fields.getOrNull(0)?.lowercase(Locale.ROOT) == token -> 3.0
                    fields.getOrNull(1)?.lowercase(Locale.ROOT) == token -> 2.0
                    else -> 1.0
                }
            }
        }
        return score
    }
}
