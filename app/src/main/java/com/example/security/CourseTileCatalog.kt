package com.example.security

import java.util.Locale

/**
 * Pure Kotlin course tile recognition and alternating pastel visual palette definitions
 * for the 11 official BanglaExamPreparation courses.
 *
 * NOTE: This does NOT define or replace the live course catalog or URLs.
 * It is used ONLY to classify existing live DOM course anchors/buttons so app-local
 * presentation styling applies accurately (including when labels contain line breaks,
 * "New" badges, or nested wrappers).
 */
object CourseTileCatalog {

  data class CardPalette(
    val name: String,
    val gradientStart: String,
    val gradientEnd: String,
    val borderHex: String,
    val iconBgHex: String,
    val accentHex: String,
  )

  val COURSE_PALETTES: Map<String, CardPalette> =
    mapOf(
      "jenpas_ug" to CardPalette("teal", "#e7f8f5", "#e7f8f5", "#b7e4dc", "#087d79", "#087d79"),
      "anm_gnm" to CardPalette("pink", "#fff0f5", "#fff0f5", "#f3cad8", "#d34b78", "#d34b78"),
      "culet" to CardPalette("purple", "#f2edff", "#f2edff", "#d4c8f2", "#7755c8", "#7755c8"),
      "jeca" to CardPalette("blue", "#edf3ff", "#edf3ff", "#c4d4f5", "#3168d0", "#3168d0"),
      "jelet" to CardPalette("amber", "#fff6e4", "#fff6e4", "#efd4a6", "#c77d19", "#c77d19"),
      "jemscn" to CardPalette("cyan", "#eaf8fe", "#eaf8fe", "#b6e0ef", "#147f9c", "#147f9c"),
      "jepbn" to CardPalette("green", "#eaf8f0", "#eaf8f0", "#b8e1c8", "#228a5a", "#228a5a"),
      "aibe" to CardPalette("purple", "#f3edff", "#f3edff", "#d4c7f2", "#7852d0", "#7852d0"),
      "pharmacist" to CardPalette("amber", "#fff7e5", "#fff7e5", "#eed3a5", "#c17b19", "#c17b19"),
      "wb_cho" to CardPalette("coral", "#fff0ef", "#fff0ef", "#f2c6c8", "#cf4e54", "#cf4e54"),
      "norcet" to CardPalette("teal", "#e7f8f5", "#e7f8f5", "#b7e4dc", "#087d79", "#087d79"),
    )

  val DEFAULT_PALETTE: CardPalette =
    CardPalette("teal", "#e7f8f5", "#e7f8f5", "#b7e4dc", "#087d79", "#087d79")

  val PALETTES: List<CardPalette> =
    listOf(
      COURSE_PALETTES.getValue("jenpas_ug"),
      COURSE_PALETTES.getValue("anm_gnm"),
      COURSE_PALETTES.getValue("culet"),
      COURSE_PALETTES.getValue("jeca"),
      COURSE_PALETTES.getValue("jelet"),
    )

  enum class IconKind {
    CROSS,
    HEART,
    SCALES,
    COMPUTER,
    GEAR,
    PULSE,
    PILL,
    BOOK,
  }

  data class CourseMatcher(
    val id: String,
    val iconKind: IconKind,
    val patterns: List<Regex>,
  )

  // All 11 official courses matching the live site labels and routes
  val MATCHERS: List<CourseMatcher> =
    listOf(
      CourseMatcher(
        id = "jenpas_ug",
        iconKind = IconKind.CROSS,
        patterns = listOf(Regex("\\bjenpas(?:[-\\s]*ug)?\\b")),
      ),
      CourseMatcher(
        id = "anm_gnm",
        iconKind = IconKind.HEART,
        patterns = listOf(Regex("\\banm\\s*(?:&|and|[-/])?\\s*gnm\\b")),
      ),
      CourseMatcher(
        id = "culet",
        iconKind = IconKind.SCALES,
        patterns = listOf(Regex("\\bculet\\b")),
      ),
      CourseMatcher(
        id = "jeca",
        iconKind = IconKind.COMPUTER,
        patterns = listOf(Regex("\\bjeca\\b")),
      ),
      CourseMatcher(
        id = "jelet",
        iconKind = IconKind.GEAR,
        patterns = listOf(Regex("\\bjelet\\b")),
      ),
      CourseMatcher(
        id = "jemscn",
        iconKind = IconKind.PULSE,
        patterns = listOf(Regex("\\bjemscn\\b")),
      ),
      CourseMatcher(
        id = "jepbn",
        iconKind = IconKind.CROSS,
        patterns = listOf(Regex("\\bjepbn\\b")),
      ),
      CourseMatcher(
        id = "aibe",
        iconKind = IconKind.SCALES,
        patterns = listOf(Regex("\\baibe(?:\\s*\\(?\\d+\\)?)?\\b")),
      ),
      CourseMatcher(
        id = "pharmacist",
        iconKind = IconKind.PILL,
        patterns = listOf(Regex("\\bpharmacist\\b")),
      ),
      CourseMatcher(
        id = "wb_cho",
        iconKind = IconKind.HEART,
        patterns = listOf(Regex("\\bwb\\s*cho\\b")),
      ),
      CourseMatcher(
        id = "norcet",
        iconKind = IconKind.PULSE,
        patterns = listOf(Regex("\\bnorcet\\b")),
      ),
    )

  /**
   * Normalizes live anchor text containing newlines, tabs, repeated spaces,
   * zero-width characters, or standalone "NEW" / test-count badge text.
   */
  fun normalizeCourseLabel(rawText: String?): String {
    if (rawText.isNullOrBlank()) return ""
    return rawText
      .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
      .replace(Regex("\\s+"), " ")
      .trim()
      .lowercase(Locale.ROOT)
  }

  /**
   * Classifies a live course label (and optional href) into one of the 11 course IDs,
   * or null if it does not match a known course tile.
   */
  fun classifyCourse(rawText: String?, rawHref: String? = null): CourseMatcher? {
    val label = normalizeCourseLabel(rawText)
    // Guard against huge article bodies or multi-course container text matching a single course
    if (label.length > 140) return null

    if (label.isNotEmpty()) {
      for (matcher in MATCHERS) {
        if (matcher.patterns.any { it.containsMatchIn(label) }) {
          // Ensure a multi-course paragraph isn't misclassified as a single course
          val distinctHits =
            MATCHERS.count { m -> m.patterns.any { p -> p.containsMatchIn(label) } }
          if (distinctHits == 1) {
            return matcher
          }
        }
      }
    }

    val href = rawHref?.lowercase(Locale.ROOT).orEmpty()
    if (href.isNotEmpty() && label.length <= 80) {
      for (matcher in MATCHERS) {
        if (matcher.patterns.any { it.containsMatchIn(href.replace('-', ' ').replace('_', ' ')) }) {
          return matcher
        }
      }
    }
    return null
  }

  fun paletteForCourseId(courseId: String?): CardPalette {
    if (courseId.isNullOrBlank()) return DEFAULT_PALETTE
    return COURSE_PALETTES[courseId] ?: DEFAULT_PALETTE
  }

  fun paletteForIndex(index: Int): CardPalette {
    val safeIndex = if (index < 0) 0 else index
    return PALETTES[safeIndex % PALETTES.size]
  }
}
