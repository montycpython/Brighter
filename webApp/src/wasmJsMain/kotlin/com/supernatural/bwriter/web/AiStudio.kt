package com.supernatural.bwriter.web

/**
 * The AI studio: prompts composed from the book's own cast and world.
 *
 * Composition is LOCAL and nothing else. These functions build plain
 * text from the fields already in the editor — the character and
 * setting records the author wrote in Cast & World, plus the book's
 * title, byline, and type. There is no network call, no Firestore
 * read or write, and no model API key anywhere in this file: the
 * author copies the finished prompt out and takes it to whatever
 * model they choose. Nothing is stored — the prompt is derived
 * fresh from the book each time it is shown, so it can never go
 * stale against an edit.
 *
 * Only fields the payload actually carries are used. The payload
 * has no relationships field, so no relationship is ever invented:
 * a blank field is left out of the prompt rather than filled in.
 */

const val STUDIO_CHARACTER = 0
const val STUDIO_SETTING = 1
const val STUDIO_CAST = 2
const val STUDIO_WORLD = 3
const val STUDIO_WHOLE = 4

/**
 * The prompt for the current studio selection. Returns "" when the
 * selection has nothing to compose from — no characters, no
 * settings, or an index past the end of its list — so the caller
 * can show guidance instead of an empty prompt.
 */
fun composeStudioPrompt(
  book: EditableBook,
  displayName: String,
  mode: Int,
  characterIndex: Int,
  settingIndex: Int
): String = when (mode) {
  STUDIO_CHARACTER -> {
    val character = book.characters.getOrNull(characterIndex)
      ?: book.characters.firstOrNull()
    if (character == null) "" else composeCharacterPrompt(book, character, displayName)
  }
  STUDIO_SETTING -> {
    val setting = book.settings.getOrNull(settingIndex)
      ?: book.settings.firstOrNull()
    if (setting == null) "" else composeSettingPrompt(book, setting, displayName)
  }
  STUDIO_CAST -> composeCastPrompt(book, displayName)
  STUDIO_WORLD -> composeWorldPrompt(book, displayName)
  else -> composeCastAndWorldPrompt(book, displayName)
}

/** One character, with the book it belongs to for context. */
fun composeCharacterPrompt(
  book: EditableBook,
  character: EditableCharacter,
  displayName: String
): String {
  val lines = mutableListOf(
    "Write with the character below. Keep the character consistent " +
      "with every detail given — appearance, psychology, backstory, and voice.",
    "",
    bookHeader(book, displayName),
    ""
  )
  lines += characterBlock(character)
  return lines.joinToString("\n")
}

/** One setting, with the book it belongs to for context. */
fun composeSettingPrompt(
  book: EditableBook,
  setting: EditableSetting,
  displayName: String
): String {
  val lines = mutableListOf(
    "Write with the setting below. Keep the place, period, and " +
      "atmosphere consistent with every detail given.",
    "",
    bookHeader(book, displayName),
    ""
  )
  lines += settingBlock(setting)
  return lines.joinToString("\n")
}

/** The whole cast, one block per character. */
fun composeCastPrompt(book: EditableBook, displayName: String): String {
  if (book.characters.isEmpty()) return ""
  val lines = mutableListOf(
    "Write with the cast below. Keep every character consistent " +
      "with their role, description, psychology, and voice.",
    "",
    bookHeader(book, displayName),
    "",
    "CAST"
  )
  book.characters.forEach { character ->
    lines.add("")
    lines += characterBlock(character)
  }
  return lines.joinToString("\n")
}

/** The whole world, one block per setting. */
fun composeWorldPrompt(book: EditableBook, displayName: String): String {
  if (book.settings.isEmpty()) return ""
  val lines = mutableListOf(
    "Write with the world below. Keep every place consistent with " +
      "its period, atmosphere, and details.",
    "",
    bookHeader(book, displayName),
    "",
    "WORLD"
  )
  book.settings.forEach { setting ->
    lines.add("")
    lines += settingBlock(setting)
  }
  return lines.joinToString("\n")
}

/** Cast and world together — the whole of what the book has built. */
fun composeCastAndWorldPrompt(book: EditableBook, displayName: String): String {
  if (book.characters.isEmpty() && book.settings.isEmpty()) return ""
  val lines = mutableListOf(
    "Write with the cast and world below. Keep every character and " +
      "every place consistent with the details given.",
    "",
    bookHeader(book, displayName)
  )
  if (book.characters.isNotEmpty()) {
    lines.add("")
    lines.add("CAST")
    book.characters.forEach { character ->
      lines.add("")
      lines += characterBlock(character)
    }
  }
  if (book.settings.isNotEmpty()) {
    lines.add("")
    lines.add("WORLD")
    book.settings.forEach { setting ->
      lines.add("")
      lines += settingBlock(setting)
    }
  }
  return lines.joinToString("\n")
}

private fun bookHeader(book: EditableBook, displayName: String): String {
  val title = book.title.trim().ifBlank { "Untitled book" }
  val author = book.resolvedAuthorName(displayName).trim()
  val type = book.workType.trim()
  return buildString {
    append("Book: $title")
    if (author.isNotBlank()) append(" by $author")
    if (type.isNotBlank()) append(" ($type)")
  }
}

/** One labelled line, only when the field holds something. */
private fun fieldLine(lines: MutableList<String>, label: String, value: String) {
  if (value.isNotBlank()) lines.add("$label: ${value.trim()}")
}

private fun characterBlock(character: EditableCharacter): List<String> {
  val lines = mutableListOf<String>()
  val name = character.name.trim().ifBlank { "Unnamed character" }
  val head = if (character.role.isNotBlank()) {
    "$name — ${character.role.trim()}"
  } else {
    name
  }
  lines.add("CHARACTER: $head")
  fieldLine(lines, "Physical description", character.physicalDescription)
  fieldLine(lines, "Psychology", character.psychologicalDescription)
  fieldLine(lines, "Backstory", character.backstory)
  fieldLine(lines, "Voice and mannerisms", character.voiceAndMannerisms)
  fieldLine(lines, "Archetype", character.intertextualArchetype)
  fieldLine(lines, "Other details", character.otherDetails)
  if (lines.size == 1) {
    lines.add("No further details recorded yet — add them in Cast & World.")
  }
  return lines
}

private fun settingBlock(setting: EditableSetting): List<String> {
  val lines = mutableListOf<String>()
  val name = setting.locationName.trim().ifBlank { "Unnamed setting" }
  val head = if (setting.timePeriodOrEra.isNotBlank()) {
    "$name — ${setting.timePeriodOrEra.trim()}"
  } else {
    name
  }
  lines.add("SETTING: $head")
  fieldLine(lines, "Atmosphere and sensory", setting.atmosphereAndSensory)
  fieldLine(lines, "Architecture and space", setting.architecturalOrSpatialDetails)
  fieldLine(lines, "Historical and cultural context", setting.historicalOrCulturalContext)
  fieldLine(lines, "Intertextual touchstones", setting.targetIntertextualTouchstones)
  fieldLine(lines, "Other notes", setting.otherNotes)
  if (lines.size == 1) {
    lines.add("No further details recorded yet — add them in Cast & World.")
  }
  return lines
}
