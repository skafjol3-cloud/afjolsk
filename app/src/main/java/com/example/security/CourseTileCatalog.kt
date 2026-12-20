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

  val PALETTES: List<CardPalette> =
    listOf(
      CardPalette("teal", "#E6FAF6", "#D5F5EF", "#8DDCCF", "#0F766E", "#0F766E"),
      CardPalette("blue", "#EEF5FF", "#DAE9FF", "#A3C7FA", "#2563EB", "#1D4ED8"),
      CardPalette("indigo", "#F2ECFE", "#E7E0FC", "#C2B2F5", "#6D28D9", "#5B21B6"),
      CardPalette("amber", "#FFF7E8", "#FFF0D5", "#F3C97F", "#D97706", "#B45309"),
      CardPalette("rose", "#FEF0F2", "#FCE4E7", "#F2AFB9", "#E11D48", "#BE123C"),
    )

  enum class IconKind {
    MEDICAL,
    PHARMACY,
    LAW,
    TECH,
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
        iconKind = IconKind.MEDICAL,
        patterns = listOf(Regex("\\bjenpas(?:[-\\s]*ug)?\\b")),
      ),
      CourseMatcher(
        id = "anm_gnm",
        iconKind = IconKind.MEDICAL,
        patterns = listOf(Regex("\\banm\\s*(?:&|and|[-/])?\\s*gnm\\b")),
      ),
      CourseMatcher(
        id = "culet",
        iconKind = IconKind.LAW,
        patterns = listOf(Regex("\\bculet\\b")),
      ),
      CourseMatcher(
        id = "jeca",
        iconKind = IconKind.TECH,
        patterns = listOf(Regex("\\bjeca\\b")),
      ),
      CourseMatcher(
        id = "jelet",
        iconKind = IconKind.TECH,
        patterns = listOf(Regex("\\bjelet\\b")),
      ),
      CourseMatcher(
        id = "jemscn",
        iconKind = IconKind.MEDICAL,
        patterns = listOf(Regex("\\bjemscn\\b")),
      ),
      CourseMatcher(
        id = "jepbn",
        iconKind = IconKind.MEDICAL,
        patterns = listOf(Regex("\\bjepbn\\b")),
      ),
      CourseMatcher(
        id = "aibe",
        iconKind = IconKind.LAW,
        patterns = listOf(Regex("\\baibe(?:\\s*\\(?\\d+\\)?)?\\b")),
      ),
      CourseMatcher(
        id = "pharmacist",
        iconKind = IconKind.PHARMACY,
        patterns = listOf(Regex("\\bpharmacist\\b")),
      ),
      CourseMatcher(
        id = "wb_cho",
        iconKind = IconKind.MEDICAL,
        patterns = listOf(Regex("\\bwb\\s*cho\\b")),
      ),
      CourseMatcher(
        id = "norcet",
        iconKind = IconKind.MEDICAL,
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

  fun paletteForIndex(index: Int): CardPalette {
    val safeIndex = if (index < 0) 0 else index
    return PALETTES[safeIndex % PALETTES.size]
  }
}
