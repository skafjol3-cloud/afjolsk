package com.example

import com.example.security.AppPresentationScript
import com.example.security.CourseTileCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseTileAndPresentationTest {

  @Test
  fun classifiesAllElevenOfficialCourseTitles_withBadgesAndLineBreaks() {
    val samples =
      listOf(
        "JENPAS-UG 2026" to "jenpas_ug",
        "ANM GNM\n2026\nNEW" to "anm_gnm",
        "  CULET   2026  " to "culet",
        "JECA 2026\nNew" to "jeca",
        "JELET\t2026" to "jelet",
        "JEMScN 2026" to "jemscn",
        "JEPBN 2026" to "jepbn",
        "AIBE (21)\n2026" to "aibe",
        "Pharmacist Grade-III\nMockTest" to "pharmacist",
        "WB CHO MockTest\nNEW" to "wb_cho",
        "NORCET 12\nMockTest" to "norcet",
      )

    samples.forEach { (rawLabel, expectedId) ->
      val match = CourseTileCatalog.classifyCourse(rawLabel)
      assertNotNull("Expected match for '$rawLabel'", match)
      assertEquals("Wrong id for '$rawLabel'", expectedId, match?.id)
    }
  }

  @Test
  fun fallsBackToHrefSlugWhenLabelIsMinimal_andRejectsMultiCourseParagraphs() {
    val byHref =
      CourseTileCatalog.classifyCourse(
        rawText = "Mock Test\nOpen",
        rawHref = "https://www.banglaexampreparation.in/norcet-12-mock-test/",
      )
    assertEquals("norcet", byHref?.id)

    val multiCourse =
      CourseTileCatalog.classifyCourse(
        "Prepare for NORCET 12, JEMScN 2026, JENPAS-UG 2026, and ANM GNM 2026 exams."
      )
    assertNull("Multi-course paragraph must not match a single card", multiCourse)
  }

  @Test
  fun palettesAlternateAcrossRequestedFivePastelColors() {
    val expectedEnds = listOf("#D5F5EF", "#DAE9FF", "#E7E0FC", "#FFF0D5", "#FCE4E7")
    expectedEnds.forEachIndexed { idx, expectedHex ->
      assertEquals(expectedHex, CourseTileCatalog.paletteForIndex(idx).gradientEnd)
    }
    // Wraparound for tile #6 (index 5) -> teal
    assertEquals("#D5F5EF", CourseTileCatalog.paletteForIndex(5).gradientEnd)
  }

  @Test
  fun presentationScript_containsRequiredDesignTokensAndLoopGuards() {
    val js = AppPresentationScript.buildInjectScript(blockOptionalTrackers = true)

    // Clean white full-width rounded card design tokens
    assertTrue(js.contains("#FFFFFF"))
    assertTrue(js.contains("Mock Test Series"))
    assertTrue(js.contains("repeat(2,minmax(0,1fr))"))
    assertTrue(js.contains("gap:12px"))
    assertTrue(js.contains("padding:2px 12px"))
    assertTrue(js.contains("min-height:88px"))
    assertTrue(js.contains("border-radius:16px"))
    assertTrue(js.contains("text-align:center"))
    assertTrue(js.contains("data-bep-fullwidth"))
    assertTrue(js.contains("bep-course-card-new"))
    assertTrue(js.contains("bep-new-badge"))
    assertTrue(js.contains("bep-test-card"))
    assertTrue(js.contains("bep-breaking-strip"))
    assertTrue(js.contains("bep-breaking-badge"))
    assertTrue(js.contains("BREAKING"))

    // Inline !important enforcement & MutationObserver loop guard
    assertTrue(js.contains("style.setProperty"))
    assertTrue(js.contains("observer.disconnect()"))
    assertTrue(js.contains("isApplying"))

    // Preserves live purchased/entitlement pills and persists ONLY via Supabase's exact public storage key
    assertTrue(js.contains("purchased|unlocked|active|enrolled"))
    assertTrue(js.contains("sb-hebeqacyfoljzrpyjbtr-auth-token"))
    assertTrue(js.contains("sb_publishable_AOSenLxyrOUOqOWS9T7xtA_C6x8xxVJ"))
    assertFalse(js.lowercase().contains("document.cookie"))
    assertFalse(js.contains("isCourseRequirementError"))
    assertFalse(js.contains("server requires a course selection"))
    assertFalse(js.contains("console.log"))
    assertFalse(js.contains("href=\"/norcet"))
  }

  @Test
  fun removeStylesForProtectedScript_cleansHeadingAndStyles() {
    val cleanup = AppPresentationScript.REMOVE_APP_STYLES_FOR_PROTECTED_JS
    assertTrue(cleanup.contains("bep-app-style"))
    assertTrue(cleanup.contains("bep-mock-test-heading"))
    assertTrue(cleanup.contains("protected"))
  }
}
