package com.example.news

import com.example.security.UrlPolicy
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class NewsArticle(
  val id: String,
  val title: String,
  val url: String,
  val publishedLabel: String?,
  val publishedEpochMs: Long,
)

sealed class RecentNewsUiState {
  data object Loading : RecentNewsUiState()

  data class Success(val articles: List<NewsArticle>, val isRefreshing: Boolean = false) :
    RecentNewsUiState()

  data object Empty : RecentNewsUiState()

  data class Error(val isOffline: Boolean = false) : RecentNewsUiState()
}

/**
 * Read-only loader and parser for the official public Blogger feed on banglaexampreparation.in.
 * Sends zero cookies, credentials, or API keys, validates every URL strictly against first-party
 * HTTPS rules via [UrlPolicy], and never returns fabricated headlines.
 */
object RecentNewsFeed {
  const val FEED_URL =
    "https://www.banglaexampreparation.in/feeds/posts/default?alt=json&max-results=25&orderby=published"

  private const val CONNECT_TIMEOUT_MS = 8_000
  private const val READ_TIMEOUT_MS = 10_000
  private const val MAX_RESPONSE_BYTES = 1_048_576
  private const val MAX_REDIRECTS = 3

  private val ISO_DATE_PREFIX = Regex("""^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2}):(\d{2}))?""")

  suspend fun fetchLatestArticles(
    feedUrl: String = FEED_URL
  ): Result<List<NewsArticle>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val rawJson = downloadReadOnlyJson(feedUrl)
        parseBloggerFeedJson(rawJson)
      }
    }

  private fun downloadReadOnlyJson(initialUrl: String): String {
    var currentUrl = initialUrl
    repeat(MAX_REDIRECTS + 1) {
      if (!UrlPolicy.isFirstPartyHttps(currentUrl)) {
        throw SecurityException("Rejected non-first-party feed URL")
      }
      val conn =
        (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          instanceFollowRedirects = false
          useCaches = false
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
          setRequestProperty("Accept", "application/json")
        }
      try {
        val status = conn.responseCode
        if (status in 301..308) {
          val location = conn.getHeaderField("Location")?.trim().orEmpty()
          if (location.isEmpty()) throw IllegalStateException("Empty redirect from news feed")
          val resolved = URL(URL(currentUrl), location).toString()
          if (!UrlPolicy.isFirstPartyHttps(resolved)) {
            throw SecurityException("Rejected external redirect from news feed")
          }
          currentUrl = resolved
        } else if (status in 200..299) {
          conn.inputStream.use { input ->
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
              val read = input.read(buffer)
              if (read == -1) break
              total += read
              if (total > MAX_RESPONSE_BYTES) {
                throw IllegalStateException("News feed response too large")
              }
              out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
          }
        } else {
          throw IllegalStateException("News feed returned HTTP $status")
        }
      } finally {
        conn.disconnect()
      }
    }
    throw IllegalStateException("Too many redirects while loading news feed")
  }

  /**
   * Pure parser for Blogger's public JSON feed (`feed.entry[]`).
   * Keeps only entries with a non-blank title and a valid first-party HTTPS `alternate` URL,
   * deduplicates by URL, and returns entries newest first.
   */
  fun parseBloggerFeedJson(rawJson: String): List<NewsArticle> {
    if (rawJson.isBlank()) return emptyList()
    val root = JSONObject(rawJson)
    val feed = root.optJSONObject("feed") ?: return emptyList()
    val entries = feed.optJSONArray("entry") ?: return emptyList()

    val seenUrls = LinkedHashSet<String>()
    val parsed = mutableListOf<Pair<Int, NewsArticle>>()

    for (i in 0 until entries.length()) {
      val entry = entries.optJSONObject(i) ?: continue
      val title = entry.optJSONObject("title")?.optString("\$t")?.trim().orEmpty()
      if (title.isBlank()) continue

      val link = extractFirstPartyArticleUrl(entry.optJSONArray("link")) ?: continue
      if (!seenUrls.add(link)) continue

      val rawId = entry.optJSONObject("id")?.optString("\$t")?.trim().orEmpty().ifBlank { link }
      val rawDate =
        entry.optJSONObject("published")?.optString("\$t")?.trim().orEmpty()
          .ifBlank { entry.optJSONObject("updated")?.optString("\$t")?.trim().orEmpty() }

      val (epochMs, label) = parseOptionalDate(rawDate)
      parsed.add(
        i to
          NewsArticle(
            id = rawId,
            title = title,
            url = link,
            publishedLabel = label,
            publishedEpochMs = epochMs,
          )
      )
    }

    return parsed
      .sortedWith(
        compareByDescending<Pair<Int, NewsArticle>> { it.second.publishedEpochMs }
          .thenBy { it.first }
      )
      .map { it.second }
  }

  private fun extractFirstPartyArticleUrl(links: JSONArray?): String? {
    if (links == null) return null
    var fallbackUrl: String? = null
    for (i in 0 until links.length()) {
      val item = links.optJSONObject(i) ?: continue
      val rel = item.optString("rel").lowercase(Locale.ROOT)
      if (rel != "alternate") continue
      val href = item.optString("href").trim()
      if (!UrlPolicy.isFirstPartyHttps(href)) continue
      val type = item.optString("type").lowercase(Locale.ROOT)
      if (type == "text/html") return href
      if (fallbackUrl == null) fallbackUrl = href
    }
    return fallbackUrl
  }

  private fun parseOptionalDate(rawDate: String): Pair<Long, String?> {
    if (rawDate.isBlank()) return 0L to null
    val match = ISO_DATE_PREFIX.find(rawDate) ?: return 0L to null
    val year = match.groupValues[1]
    val month = match.groupValues[2]
    val day = match.groupValues[3]
    val hour = match.groupValues[4].ifBlank { "00" }
    val minute = match.groupValues[5].ifBlank { "00" }
    val second = match.groupValues[6].ifBlank { "00" }

    val parser =
      SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
      }
    val date =
      try {
        parser.parse("$year-$month-$day $hour:$minute:$second")
      } catch (_: Exception) {
        return 0L to null
      } ?: return 0L to null

    val formatter =
      SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
    return date.time to formatter.format(date)
  }
}
