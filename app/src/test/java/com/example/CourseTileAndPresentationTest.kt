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
  fun coursePalettesMatchOwnerApprovedColorMapByCourseIdentity() {
    val expected =
      mapOf(
        "jenpas_ug" to Triple("#087d79", "#e7f8f5", CourseTileCatalog.IconKind.CROSS),
        "anm_gnm" to Triple("#d34b78", "#fff0f5", CourseTileCatalog.IconKind.HEART),
        "culet" to Triple("#7755c8", "#f2edff", CourseTileCatalog.IconKind.SCALES),
        "jeca" to Triple("#3168d0", "#edf3ff", CourseTileCatalog.IconKind.COMPUTER),
        "jelet" to Triple("#c77d19", "#fff6e4", CourseTileCatalog.IconKind.GEAR),
        "jemscn" to Triple("#147f9c", "#eaf8fe", CourseTileCatalog.IconKind.PULSE),
        "jepbn" to Triple("#228a5a", "#eaf8f0", CourseTileCatalog.IconKind.CROSS),
        "aibe" to Triple("#7852d0", "#f3edff", CourseTileCatalog.IconKind.SCALES),
        "pharmacist" to Triple("#c17b19", "#fff7e5", CourseTileCatalog.IconKind.PILL),
        "wb_cho" to Triple("#cf4e54", "#fff0ef", CourseTileCatalog.IconKind.HEART),
        "norcet" to Triple("#087d79", "#e7f8f5", CourseTileCatalog.IconKind.PULSE),
      )
    assertEquals(11, expected.size)
    expected.forEach { (id, spec) ->
      val (accent, bg, iconKind) = spec
      val palette = CourseTileCatalog.paletteForCourseId(id)
      assertEquals("Accent mismatch for $id", accent, palette.accentHex)
      assertEquals("Icon bg mismatch for $id", accent, palette.iconBgHex)
      assertEquals("Pastel bg mismatch for $id", bg, palette.gradientEnd)
      val matcher = CourseTileCatalog.MATCHERS.first { it.id == id }
      assertEquals("Icon mismatch for $id", iconKind, matcher.iconKind)
    }
  }

  @Test
  fun presentationScript_containsRequiredDesignTokensAndLoopGuards() {
    val js = AppPresentationScript.buildInjectScript(blockOptionalTrackers = true)

    // Owner-approved Modern pastel catalog design tokens
    assertTrue(js.contains("#f3f6fa"))
    assertTrue(js.contains("#102a3a"))
    assertTrue(js.contains("#087e79"))
    assertTrue(js.contains("Mock Test Series"))
    assertTrue(js.contains("19.5px"))
    assertTrue(js.contains("repeat(2,minmax(0,1fr))"))
    assertTrue(js.contains("gap:12px"))
    assertTrue(js.contains("padding:0 12px"))
    assertTrue(js.contains("min-height:106px"))
    assertTrue(js.contains("border-radius:15px"))
    assertTrue(js.contains("data-bep-fullwidth"))
    assertTrue(js.contains("bep-card-icon-badge"))
    assertTrue(js.contains("bep-card-chevron"))
    assertTrue(js.contains("bep-new-badge"))
    assertTrue(js.contains("bep-test-card"))
    // Breaking News completely removed from Android app Home ONLY (compact 6px heading spacing)
    assertTrue(js.contains("data-bep-hide=\"breaking\""))
    assertTrue(js.contains("hideHomeBreakingNews"))
    assertTrue(js.contains("collapseHomeTopSpacing"))
    assertTrue(js.contains("#HTML1"))
    assertTrue(js.contains("#HTML2 .widget-content.mt-6"))
    assertTrue(js.contains("padding-top:0!important"))
    assertTrue(js.contains("padding:6px 12px 10px 12px!important"))
    assertFalse(js.contains("max(118px,calc(3.4rem + 4.5em))"))
    assertFalse(js.contains("styleBreakingNewsStrip"))
    assertFalse(js.contains("applyBreakingCardStyles"))
    // Exact 11-course identity pastel colors
    listOf(
      "#087d79", "#e7f8f5",
      "#d34b78", "#fff0f5",
      "#7755c8", "#f2edff",
      "#3168d0", "#edf3ff",
      "#c77d19", "#fff6e4",
      "#147f9c", "#eaf8fe",
      "#228a5a", "#eaf8f0",
      "#7852d0", "#f3edff",
      "#c17b19", "#fff7e5",
      "#cf4e54", "#fff0ef",
    ).forEach { hex ->
      assertTrue("Missing color token $hex", js.contains(hex))
    }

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
