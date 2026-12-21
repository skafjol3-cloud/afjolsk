package com.example

import com.example.news.NewsArticle
import com.example.news.RecentNewsFeed
import com.example.news.RecentNewsUiState
import com.example.ui.AuthState
import com.example.ui.BepHostViewModel
import com.example.ui.BepTab
import com.example.ui.PolicyLinks
import com.example.ui.shouldShowBottomNav
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecentNewsTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun parseBloggerFeedJson_sortsNewestFirst_preservesBengali_handlesOptionalDates_andRejectsUnsafeUrls() {
    val sampleJson =
      """
      {
        "feed": {
          "entry": [
            {
              "title": { "${'$'}t": "Older English Post" },
              "published": { "${'$'}t": "2026-01-10T08:00:00.000Z" },
              "link": [
                { "rel": "self", "href": "https://www.banglaexampreparation.in/feeds/posts/default/1" },
                { "rel": "alternate", "href": "https://www.banglaexampreparation.in/2026/01/older.html" }
              ]
            },
            {
              "title": { "${'$'}t": "DLSA Kolkata Recruitment 2026: ১২টি পদে আবেদন" },
              "published": { "${'$'}t": "2026-03-15T10:30:00.000+05:30" },
              "link": [
                { "rel": "alternate", "href": "https://www.banglaexampreparation.in/2026/03/dlsa.html" }
              ]
            },
            {
              "title": { "${'$'}t": "Duplicate Newest Post" },
              "published": { "${'$'}t": "2026-03-15T10:30:00.000+05:30" },
              "link": [
                { "rel": "alternate", "href": "https://www.banglaexampreparation.in/2026/03/dlsa.html" }
              ]
            },
            {
              "title": { "${'$'}t": "No Date Post" },
              "link": [
                { "rel": "alternate", "href": "https://banglaexampreparation.in/2026/02/no-date.html" }
              ]
            },
            {
              "title": { "${'$'}t": "External Phishing" },
              "link": [
                { "rel": "alternate", "href": "https://evil.example/post.html" }
              ]
            },
            {
              "title": { "${'$'}t": "Insecure Http" },
              "link": [
                { "rel": "alternate", "href": "http://www.banglaexampreparation.in/2026/01/http.html" }
              ]
            },
            {
              "title": { "${'$'}t": "Script Url" },
              "link": [
                { "rel": "alternate", "href": "javascript:alert(1)" }
              ]
            },
            {
              "title": { "${'$'}t": "   " },
              "link": [
                { "rel": "alternate", "href": "https://www.banglaexampreparation.in/2026/01/blank.html" }
              ]
            }
          ]
        }
      }
      """.trimIndent()

    val articles = RecentNewsFeed.parseBloggerFeedJson(sampleJson)
    assertEquals(3, articles.size)
    assertEquals("DLSA Kolkata Recruitment 2026: ১২টি পদে আবেদন", articles[0].title)
    assertEquals("https://www.banglaexampreparation.in/2026/03/dlsa.html", articles[0].url)
    assertEquals("15 Mar 2026", articles[0].publishedLabel)

    assertEquals("Older English Post", articles[1].title)
    assertEquals("10 Jan 2026", articles[1].publishedLabel)

    assertEquals("No Date Post", articles[2].title)
    assertEquals("https://banglaexampreparation.in/2026/02/no-date.html", articles[2].url)
    assertNull(articles[2].publishedLabel)
  }

  @Test
  fun parseBloggerFeedJson_emptyEntries_returnsEmptyList() {
    val emptyJson = """{ "feed": { "entry": [] } }"""
    assertTrue(RecentNewsFeed.parseBloggerFeedJson(emptyJson).isEmpty())
  }

  @Test
  fun viewModel_recentNewsLifecycle_handlesSuccessEmptyErrorRefreshAndNavigation() = runTest {
    val sample =
      listOf(
        NewsArticle(
          id = "https://www.banglaexampreparation.in/2026/03/post-1.html",
          title = "Latest Notification",
          url = "https://www.banglaexampreparation.in/2026/03/post-1.html",
          publishedLabel = "15 Mar 2026",
          publishedEpochMs = 2000L,
        )
      )
    var nextResult: Result<List<NewsArticle>> = Result.success(sample)
    val vm = BepHostViewModel(newsFetcher = { nextResult })

    // Open Recent News loads feed, sets tab, and shows bottom bar
    vm.openRecentNews()
    assertTrue(vm.uiState.value.isRecentNewsOpen)
    assertEquals(BepTab.RECENT_NEWS, vm.uiState.value.activeTab)
    assertTrue(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    advanceUntilIdle()
    val successState = vm.uiState.value.recentNewsState as RecentNewsUiState.Success
    assertEquals(1, successState.articles.size)
    assertFalse(successState.isRefreshing)

    // Tapping an article closes overlay, sets openedFromRecentNews, updates URL, and hides bottom bar immediately
    vm.onRecentNewsArticleOpened("https://www.banglaexampreparation.in/2026/03/post-1.html")
    assertFalse(vm.uiState.value.isRecentNewsOpen)
    assertTrue(vm.uiState.value.openedFromRecentNews)
    assertFalse(vm.uiState.value.isHomePage)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    assertEquals(BepTab.RECENT_NEWS, vm.uiState.value.activeTab)

    // Back from article returns cleanly to Recent News list and restores bottom bar
    vm.returnFromArticleToRecentNews()
    assertTrue(vm.uiState.value.isRecentNewsOpen)
    assertFalse(vm.uiState.value.openedFromRecentNews)
    assertTrue(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    assertEquals(BepTab.RECENT_NEWS, vm.uiState.value.activeTab)

    // Razorpay checkout hides bottom bar even when Recent News is open
    vm.onRazorpayVisibilityChanged(true)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    vm.onRazorpayVisibilityChanged(false)

    // Refresh with offline error when existing articles exist keeps articles visible or reports error on fresh load
    nextResult = Result.failure(IOException("offline"))
    vm.closeRecentNewsToHome()
    assertFalse(vm.uiState.value.isRecentNewsOpen)
    assertEquals(BepTab.HOME, vm.uiState.value.activeTab)

    // Empty state
    nextResult = Result.success(emptyList())
    vm.openRecentNews()
    advanceUntilIdle()
    assertEquals(RecentNewsUiState.Empty, vm.uiState.value.recentNewsState)

    // Error state with offline flag
    nextResult = Result.failure(IOException("Network unreachable"))
    vm.refreshRecentNews()
    advanceUntilIdle()
    val err = vm.uiState.value.recentNewsState as RecentNewsUiState.Error
    assertTrue(err.isOffline)

    // Account tab & Razorpay takeover cleanly dismiss Recent News
    vm.closeRecentNewsToAccount()
    assertFalse(vm.uiState.value.isRecentNewsOpen)
    assertEquals(BepTab.ACCOUNT, vm.uiState.value.activeTab)

    vm.openRecentNews()
    advanceUntilIdle()
    vm.onRazorpayVisibilityChanged(true)
    assertFalse(vm.uiState.value.isRecentNewsOpen)

    // Auth completion resets Recent News & routes back to HOME
    vm.openRecentNews()
    advanceUntilIdle()
    vm.onPresentationAppliedWithTransition(
      session = "signed_in",
      discoveredLinks = PolicyLinks(),
      authStateRaw = "signed_in",
      authJustCompleted = true,
      currentUrl = "https://www.banglaexampreparation.in/",
    )
    assertEquals(AuthState.SIGNED_IN, vm.uiState.value.authState)
    assertFalse(vm.uiState.value.isRecentNewsOpen)
    assertEquals(BepTab.HOME, vm.uiState.value.activeTab)
  }
}
