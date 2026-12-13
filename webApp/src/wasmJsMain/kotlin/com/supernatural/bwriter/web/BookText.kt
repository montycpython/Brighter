package com.supernatural.bwriter.web

// Reading a book's full-text payload. The payload is the manuscript JSON the
// Android build writes (buildManuscriptPayload in FirestoreNetworkService):
// a top-level object with the book's front-matter fields and a "sections"
// array whose objects carry "title", "orderIndex" and "content" — the
// fields read here, by the same names. Sections are presented in
// orderIndex order, as in the book.

data class BookSection(
  val id: String,
  val title: String,
  val orderIndex: Long,
  val content: String,
  val wordCount: Long,
  val headerIllustrationUri: String,
  val headerIllustrationCaption: String,
  val tailIllustrationUri: String,
  val tailIllustrationCaption: String
)

/** The book's title-page and copyright-page facts, as the author set them. */
data class BookFrontMatter(
  val subtitle: String,
  val authorName: String,
  val publisher: String,
  val edition: String,
  val year: String,
  val isbn: String,
  val copyrightText: String,
  val dedication: String,
  val epigraphText: String,
  val epigraphAuthor: String,
  val birthId: String
) {
  fun isEmpty(): Boolean =
    subtitle.isBlank() && authorName.isBlank() && publisher.isBlank() &&
      edition.isBlank() && year.isBlank() && isbn.isBlank() &&
      copyrightText.isBlank() && dedication.isBlank() &&
      epigraphText.isBlank() && epigraphAuthor.isBlank() && birthId.isBlank()
}

/** One of the book's characters, with the author's own notes. */
data class BookCharacter(
  val name: String,
  val role: String,
  val physicalDescription: String,
  val psychologicalDescription: String,
  val backstory: String,
  val voiceAndMannerisms: String,
  val intertextualArchetype: String,
  val otherDetails: String
)

/** One of the book's settings — a place in the world of the book. */
data class BookSetting(
  val locationName: String,
  val timePeriodOrEra: String,
  val atmosphereAndSensory: String,
  val architecturalOrSpatialDetails: String,
  val historicalOrCulturalContext: String,
  val targetIntertextualTouchstones: String,
  val otherNotes: String
)

data class ParsedBook(
  val frontMatter: BookFrontMatter,
  val sections: List<BookSection>,
  val characters: List<BookCharacter>,
  val settings: List<BookSetting>,
  val comments: List<BookComment>
)

/** One comment left on a section, by a reader, editor or the author. */
data class BookComment(
  val id: String,
  val sectionId: String,
  val authorName: String,
  val authorRole: String,
  val commentText: String,
  val cmosRuleReference: String,
  val isResolved: Boolean,
  val timestamp: Long
)

/** Parses the whole payload: front matter, sections, characters, settings. */
fun parseBook(payload: String): ParsedBook =
  ParsedBook(
    parseFrontMatter(payload),
    parseBookSections(payload),
    parseCharacters(payload),
    parseSettings(payload),
    parseComments(payload)
  )

fun parseComments(payload: String): List<BookComment> =
  jsonObjectArray(payload, "comments").map { obj ->
    BookComment(
      id = jsonStringField(obj, "id"),
      sectionId = jsonStringField(obj, "sectionId"),
      authorName = jsonStringField(obj, "authorName"),
      authorRole = jsonStringField(obj, "authorRole"),
      commentText = jsonStringField(obj, "commentText"),
      cmosRuleReference = jsonStringField(obj, "cmosRuleReference"),
      isResolved = jsonBoolField(obj, "isResolved"),
      timestamp = jsonLongField(obj, "timestamp")
    )
  }.sortedBy { it.timestamp }

fun parseCharacters(payload: String): List<BookCharacter> =
  jsonObjectArray(payload, "characters").map { obj ->
    BookCharacter(
      name = jsonStringField(obj, "name"),
      role = jsonStringField(obj, "role"),
      physicalDescription = jsonStringField(obj, "physicalDescription"),
      psychologicalDescription = jsonStringField(obj, "psychologicalDescription"),
      backstory = jsonStringField(obj, "backstory"),
      voiceAndMannerisms = jsonStringField(obj, "voiceAndMannerisms"),
      intertextualArchetype = jsonStringField(obj, "intertextualArchetype"),
      otherDetails = jsonStringField(obj, "otherDetails")
    )
  }

fun parseSettings(payload: String): List<BookSetting> =
  jsonObjectArray(payload, "settings").map { obj ->
    BookSetting(
      locationName = jsonStringField(obj, "locationName"),
      timePeriodOrEra = jsonStringField(obj, "timePeriodOrEra"),
      atmosphereAndSensory = jsonStringField(obj, "atmosphereAndSensory"),
      architecturalOrSpatialDetails = jsonStringField(obj, "architecturalOrSpatialDetails"),
      historicalOrCulturalContext = jsonStringField(obj, "historicalOrCulturalContext"),
      targetIntertextualTouchstones = jsonStringField(obj, "targetIntertextualTouchstones"),
      otherNotes = jsonStringField(obj, "otherNotes")
    )
  }

/** The object substrings of a top-level JSON array field, in order. */
internal fun jsonObjectArray(payload: String, key: String): List<String> {
  val arrayStart = jsonValueStart(payload, key) ?: return emptyList()
  if (arrayStart >= payload.length || payload[arrayStart] != '[') return emptyList()
  val out = ArrayList<String>()
  var i = arrayStart + 1
  while (i < payload.length) {
    when (payload[i]) {
      '{' -> {
        val end = jsonObjectEnd(payload, i)
        if (end < 0) break
        out.add(payload.substring(i, end + 1))
        i = end + 1
      }
      ']' -> break
      else -> i++
    }
  }
  return out
}

fun parseFrontMatter(payload: String): BookFrontMatter =
  BookFrontMatter(
    subtitle = jsonStringField(payload, "subtitle"),
    authorName = jsonStringField(payload, "authorName"),
    publisher = jsonStringField(payload, "publisher"),
    edition = jsonScalarField(payload, "edition"),
    year = jsonScalarField(payload, "year"),
    isbn = jsonStringField(payload, "isbn"),
    copyrightText = jsonStringField(payload, "copyrightText"),
    dedication = jsonStringField(payload, "dedication"),
    epigraphText = jsonStringField(payload, "epigraphText"),
    epigraphAuthor = jsonStringField(payload, "epigraphAuthor"),
    birthId = jsonStringField(payload, "birthId")
  )

/** The book's sections in reading order; empty when the payload has none. */
fun parseBookSections(payload: String): List<BookSection> =
  jsonObjectArray(payload, "sections").map { obj ->
    val content = jsonStringField(obj, "content")
    BookSection(
      id = jsonStringField(obj, "id"),
      title = jsonStringField(obj, "title"),
      orderIndex = jsonLongField(obj, "orderIndex"),
      content = content,
      // Counted from the content itself, never the stored field, so
      // a stale stored count cannot move the totals the author sees.
      wordCount = countWords(content).toLong(),
      headerIllustrationUri = jsonStringField(obj, "headerIllustrationUri"),
      headerIllustrationCaption = jsonStringField(obj, "headerIllustrationCaption"),
      tailIllustrationUri = jsonStringField(obj, "tailIllustrationUri"),
      tailIllustrationCaption = jsonStringField(obj, "tailIllustrationCaption")
    )
  }.sortedBy { it.orderIndex }
