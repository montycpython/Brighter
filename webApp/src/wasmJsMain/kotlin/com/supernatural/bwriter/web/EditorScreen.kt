package com.supernatural.bwriter.web

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supernatural.bwriter.crypto.hexToBytes
import com.supernatural.bwriter.crypto.toHex
import com.supernatural.bwriter.currentTimeMillis
import com.supernatural.bwriter.randomUuidString
import kotlin.js.js
import kotlin.js.toJsString

private val WORK_TYPES = listOf("NOVEL", "BIOGRAPHY", "DOCUMENTARY", "MANUAL")

/** The known story archetypes a character is chosen from. */
private val ARCHETYPES = listOf(
  "Hero", "Mentor", "Ally", "Herald", "Trickster", "Shapeshifter",
  "Threshold Guardian", "Shadow", "Innocent", "Everyman", "Explorer",
  "Sage", "Outlaw", "Magician", "Ruler", "Creator", "Caregiver",
  "Lover", "Jester", "Femme Fatale", "Tragic Hero", "Anti-Hero"
)

private const val PANEL_OVERVIEW = 0
private const val PANEL_DETAILS = 1
private const val PANEL_FRONT_MATTER = 2
private const val PANEL_CHAPTERS = 3
private const val PANEL_CAST_WORLD = 4
private const val PANEL_AI_STUDIO = 5
private const val PANEL_COMMENTS = 6
private const val PANEL_GUIDED = 7

/** A book must run to more than this many words before it can be submitted. */
private const val SUBMISSION_WORD_FLOOR = 5000

/**
 * The book editor, arranged as a dashboard: an overview of the open
 * book, then focused panels for the book details, the front matter,
 * the chapters, and cast & world — the same separation the Android
 * app keeps. Within a panel, cards and field groups collapse to a
 * header row and expand on tap, so no panel is one long stack.
 * Editing is local first: every change persists to a
 * draft on this device (see LocalDrafts) and nothing reaches the
 * cloud while the author works. The Submit button is the one cloud
 * action — it signs the book with the account's author key and runs
 * the same stamp-and-submit path the Android app uses. It refuses a
 * book at or under the submission word floor before anything leaves
 * the device. Monetary features are not here; they live on Android.
 */
@Composable
fun EditorScreen(
  email: String,
  displayName: String,
  initial: EditableBook,
  onBack: () -> Unit,
  onOpenKey: () -> Unit
) {
  val (startBook, startRestored, startDraftUnreadable) = remember {
    if (initial.birthId.isBlank()) {
      initial.birthId = randomUuidString()
    }
    val draft = LocalDrafts.load(email, initial.birthId)
    val restored = if (draft != null && draft.second > initial.updatedAt) {
      parseEditableBook(draft.first)
    } else {
      null
    }
    Triple(
      restored ?: initial,
      restored != null,
      // A draft the device could not read is not "no draft": say so
      // instead of opening the older cloud copy in silence.
      draft == null && LocalDrafts.loadUnreadable(email, initial.birthId)
    )
  }
  var book by remember { mutableStateOf(startBook) }
  var draftNote by remember {
    mutableStateOf(
      when {
        startRestored -> {
          "Draft restored from this device — it has not been submitted since it was saved."
        }
        startDraftUnreadable -> {
          "Your saved draft could not be read on this device — storage is unavailable. Nothing has been submitted."
        }
        else -> {
          ""
        }
      }
    )
  }
  // The note persistDraft shows when storage refuses a write; kept in
  // one place so a later landed save can recognise and clear it.
  val draftSaveFailedNote =
    "Draft could not be saved on this device — storage is unavailable. Nothing has been submitted."
  var lastDraftSave by remember { mutableStateOf(0L) }
  var revision by remember { mutableStateOf(0) }
  var panel by remember { mutableStateOf(PANEL_OVERVIEW) }
  var selectedSection by remember { mutableStateOf(0) }
  // The studio pick survives a trip to Cast & World and back: the
  // author fills in a detail there, then returns to the same prompt.
  var studioMode by remember { mutableStateOf(STUDIO_WHOLE) }
  var studioCharacter by remember { mutableStateOf(0) }
  var studioSetting by remember { mutableStateOf(0) }
  var studioRequest by remember { mutableStateOf("") }
  var notice by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var unlockedHex by remember { mutableStateOf("") }
  var unlockPass by remember { mutableStateOf("") }
  val hasKey = KeyVault.sealed(email) != null
  val keyUnreadable = KeyVault.sealedUnreadable(email)

  fun persistDraft(): Boolean {
    val saved = LocalDrafts.store(
      email, book.birthId, book.title, buildPayload(book, email, displayName),
      book.updatedAt
    )
    if (!saved) {
      draftNote = draftSaveFailedNote
    } else if (draftNote == draftSaveFailedNote) {
      // A refused write said so; a later landed save takes it back,
      // so the editor never claims a failure that has since healed.
      draftNote = ""
    }
    return saved
  }

  fun touch() {
    book.updatedAt = currentTimeMillis()
    revision++
    if (book.updatedAt - lastDraftSave >= 3000L) {
      // Advance the throttle only on a landed save, so the next edit
      // retries after a refused write instead of waiting it out.
      if (persistDraft()) {
        lastDraftSave = book.updatedAt
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(AppleBackground)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      TextButton(onClick = onBack) {
        Text(text = "‹  My Books", color = BwriterGold, fontSize = 16.sp)
      }
      Spacer(modifier = Modifier.weight(1f))
      TextButton(
        onClick = {
          if (persistDraft()) {
            lastDraftSave = book.updatedAt
            draftNote = "Draft saved on this device. Nothing has been submitted."
          }
        },
        enabled = !busy
      ) {
        Text("Save Draft", color = BwriterGold, fontSize = 15.sp)
      }
      Button(
        onClick = {
          val words = book.totalWords()
          if (words <= SUBMISSION_WORD_FLOOR) {
            notice = "This book stands at $words words. A book must run to more than 5,000 words before it can be submitted — nothing has been sent."
          } else {
            driveWarmToken()
            val scalar = unlockedHex.hexToBytes()
            if (scalar == null) {
              notice = "Unlock your author key to submit."
            } else {
              busy = true
              notice = "Submitting…"
              // The fields stay live while a submit runs, and every
              // edit advances revision. Remember the revision being
              // submitted: if it has moved by the time success lands,
              // the newer edits were not in the submitted payload,
              // so their draft must be kept, never cleared.
              val submittedRevision = revision
              BookSync.save(email, displayName, book, scalar) { success, message ->
                busy = false
                notice = message
                if (success) {
                  if (revision == submittedRevision) {
                    draftNote = if (LocalDrafts.clear(email, book.birthId)) {
                      ""
                    } else {
                      "Submitted, but the local draft could not be cleared on this device — it may still appear in My Books."
                    }
                  } else if (persistDraft()) {
                    draftNote =
                      "Submitted. Edits made while it was submitting are saved as a draft on this device — submit again to send them."
                  } else {
                    // persistDraft's own failure note says nothing was
                    // submitted; here the submit did land, so say what
                    // actually stands.
                    draftNote =
                      "Submitted, but edits made while it was submitting could not be saved as a draft on this device — storage is unavailable."
                  }
                  revision++
                }
              }
            }
          }
        },
        enabled = !busy && unlockedHex.isNotBlank(),
        colors = ButtonDefaults.buttonColors(
          containerColor = AppleInk,
          contentColor = Color.White
        )
      ) {
        Text("Submit")
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 28.dp, vertical = 4.dp)
        .horizontalScroll(rememberScrollState())
    ) {
      Surface(
        color = Color(0xFFE8E8ED),
        shape = RoundedCornerShape(10.dp)
      ) {
        Row(modifier = Modifier.padding(2.dp)) {
          EditorSegmentButton("Overview", panel == PANEL_OVERVIEW) { panel = PANEL_OVERVIEW }
          EditorSegmentButton("Details", panel == PANEL_DETAILS) { panel = PANEL_DETAILS }
          EditorSegmentButton("Front Matter", panel == PANEL_FRONT_MATTER) {
            panel = PANEL_FRONT_MATTER
          }
          EditorSegmentButton("Chapters", panel == PANEL_CHAPTERS) { panel = PANEL_CHAPTERS }
          EditorSegmentButton("Cast & World", panel == PANEL_CAST_WORLD) {
            panel = PANEL_CAST_WORLD
          }
          EditorSegmentButton("Comments", panel == PANEL_COMMENTS) {
            panel = PANEL_COMMENTS
          }
          EditorSegmentButton("AI Studio", panel == PANEL_AI_STUDIO) {
            panel = PANEL_AI_STUDIO
          }
        }
      }
    }

    key(panel) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 28.dp, vertical = 4.dp)
      ) {
        // Reading the revision state subscribes this form to every edit.
        val editFrame = revision
        if (notice.isNotBlank()) {
          Text(
            text = notice,
            fontSize = 14.sp,
            color = BwriterGold,
            modifier = Modifier.padding(top = 6.dp)
          )
        }
        if (draftNote.isNotBlank()) {
          Text(
            text = draftNote,
            fontSize = 13.sp,
            color = AppleSecondary,
            modifier = Modifier.padding(top = 4.dp)
          )
        }

        if (keyUnreadable) {
          Surface(
            color = AppleSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 14.dp)
          ) {
            Column(modifier = Modifier.padding(20.dp)) {
              Text(
                text = "Your author key could not be read on this device — " +
                  "storage is unavailable. It may still be stored here.",
                fontSize = 14.sp,
                color = AppleInk
              )
              Button(
                onClick = onOpenKey,
                colors = ButtonDefaults.buttonColors(
                  containerColor = AppleInk,
                  contentColor = Color.White
                ),
                modifier = Modifier.padding(top = 12.dp)
              ) {
                Text("Open the key vault")
              }
            }
          }
        } else if (!hasKey) {
          Surface(
            color = AppleSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 14.dp)
          ) {
            Column(modifier = Modifier.padding(20.dp)) {
              Text(
                text = "This account has no author key on this device yet. " +
                  "Create or import one to save and submit books.",
                fontSize = 14.sp,
                color = AppleInk
              )
              Button(
                onClick = onOpenKey,
                colors = ButtonDefaults.buttonColors(
                  containerColor = AppleInk,
                  contentColor = Color.White
                ),
                modifier = Modifier.padding(top = 12.dp)
              ) {
                Text("Open the key vault")
              }
            }
          }
        } else if (unlockedHex.isBlank()) {
          Surface(
            color = AppleSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 14.dp)
          ) {
            Column(modifier = Modifier.padding(20.dp)) {
              Text(
                text = "Unlock your author key to submit. " +
                  "Drafts save on this device without it.",
                fontSize = 14.sp,
                color = AppleInk
              )
              Row(
                modifier = Modifier.padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                OutlinedTextField(
                  value = unlockPass,
                  onValueChange = { unlockPass = it },
                  label = { Text("Passphrase") },
                  visualTransformation = PasswordVisualTransformation(),
                  singleLine = true,
                  modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Button(
                  onClick = {
                    busy = true
                    KeyVault.unlock(email, unlockPass) { scalar ->
                      busy = false
                      if (scalar == null) {
                        notice = "That passphrase did not open the key."
                      } else {
                        unlockedHex = scalar.toHex()
                        notice = "Key unlocked."
                      }
                    }
                  },
                  enabled = !busy && unlockPass.isNotEmpty(),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = AppleInk,
                    contentColor = Color.White
                  )
                ) {
                  Text("Unlock")
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
        when (panel) {
          PANEL_DETAILS -> EditorDetailsPanel(book, editFrame) { touch() }
          PANEL_FRONT_MATTER -> EditorFrontMatterPanel(book, editFrame) { touch() }
          PANEL_CHAPTERS -> EditorChaptersPanel(
            book = book,
            displayName = displayName,
            frame = editFrame,
            selectedSection = selectedSection,
            onSelectSection = { selectedSection = it },
            touch = { touch() }
          )
          PANEL_CAST_WORLD -> EditorCastWorldPanel(book, editFrame) { touch() }
          PANEL_COMMENTS -> EditorCommentsPanel(
            book = book,
            displayName = displayName,
            frame = editFrame,
            selectedSection = selectedSection,
            onSelectSection = { selectedSection = it },
            touch = { touch() }
          )
          PANEL_AI_STUDIO -> EditorAiStudioPanel(
            book = book,
            displayName = displayName,
            frame = editFrame,
            mode = studioMode,
            onMode = { studioMode = it },
            characterIndex = studioCharacter,
            onCharacter = { studioCharacter = it },
            settingIndex = studioSetting,
            onSetting = { studioSetting = it },
            request = studioRequest,
            onRequest = { studioRequest = it }
          )
          PANEL_GUIDED -> EditorGuidedPanel(
            book = book,
            displayName = displayName,
            frame = editFrame,
            onOpenPanel = { panel = it },
            touch = { touch() }
          )
          else -> EditorOverviewPanel(book, displayName, editFrame) { panel = it }
        }
        Spacer(modifier = Modifier.height(48.dp))
      }
    }
  }
}

/**
 * The guided session: an optional quest path through building the
 * book, one step at a time. Every step is judged from the book's
 * real data — a step counts done when the fields hold the work,
 * never by tapping through — and every answer writes into the
 * same local draft the free editor saves. Leaving loses nothing;
 * reopening resumes at the first unfinished step.
 */
@Composable
private fun EditorGuidedPanel(
  book: EditableBook,
  displayName: String,
  frame: Int,
  onOpenPanel: (Int) -> Unit,
  touch: () -> Unit
) {
  val panelFrame = frame
  val words = book.totalWords()
  val namedCharacters = book.characters.count { it.name.isNotBlank() }
  val namedSettings = book.settings.count { it.locationName.isNotBlank() }
  val titledChapters = book.sections.count { it.title.isNotBlank() }
  val stepTitles = listOf(
    "Title", "First character", "Build the cast", "Build the world",
    "Outline the chapters", "Draft the book", "Ready to submit"
  )
  val stepDone = listOf(
    book.title.isNotBlank(),
    namedCharacters >= 1,
    namedCharacters >= 3,
    namedSettings >= 1,
    titledChapters >= 3,
    words > 500,
    words > SUBMISSION_WORD_FLOOR
  )
  val doneCount = stepDone.count { it }
  var step by remember {
    mutableStateOf(stepDone.indexOfFirst { !it }.let { if (it < 0) stepDone.lastIndex else it })
  }
  if (step !in stepTitles.indices) step = 0

  // Quest points are counted from real work only: a finished step
  // and each word milestone the draft has truly passed.
  val wordMilestones = listOf(500, 1000, 2500, 5000)
  val questPoints = doneCount * 100 +
    wordMilestones.count { words > it } * 50
  // The count when this session opened: finishing a step during
  // the session earns the celebration banner below.
  val openingDoneCount = remember { doneCount }
  val progress by animateFloatAsState(
    targetValue = doneCount.toFloat() / stepTitles.size.toFloat(),
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioMediumBouncy,
      stiffness = Spring.StiffnessLow
    ),
    label = "guidedProgress"
  )

  EditorPanelTitle("Guided Session")
  Text(
    text = "$doneCount of ${stepTitles.size} steps complete" +
      " \u00b7 $questPoints quest points",
    fontSize = 14.sp,
    color = BwriterGold,
    modifier = Modifier.padding(bottom = 6.dp)
  )
  // Progress bar: the gold fill springs to the share of steps
  // truly done whenever a step falls.
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(12.dp)
      .background(AppleSurface, RoundedCornerShape(6.dp))
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth(progress.coerceIn(0f, 1f))
        .height(12.dp)
        .background(BwriterGold, RoundedCornerShape(6.dp))
    )
  }
  Spacer(modifier = Modifier.height(12.dp))
  // The quest trail: seven ports on one road. A finished port is
  // gold with its check; the port the writer stands on breathes.
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth()
  ) {
    stepTitles.forEachIndexed { index, _ ->
      GuidedTrailNode(
        label = if (stepDone[index]) "\u2713" else "${index + 1}",
        done = stepDone[index],
        current = index == step,
        onClick = { step = index }
      )
      if (index < stepTitles.lastIndex) {
        Box(
          modifier = Modifier
            .weight(1f)
            .height(3.dp)
            .background(
              if (stepDone[index]) BwriterGold else AppleSurface
            )
        )
      }
    }
  }
  AnimatedVisibility(
    visible = doneCount > openingDoneCount,
    enter = fadeIn(animationSpec = tween(durationMillis = 350)) +
      expandVertically(animationSpec = tween(durationMillis = 350)),
    exit = fadeOut(animationSpec = tween(durationMillis = 200)) +
      shrinkVertically(animationSpec = tween(durationMillis = 200))
  ) {
    Surface(
      color = AppleSurface,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 12.dp)
    ) {
      Text(
        text = if (doneCount == stepTitles.size) {
          "\u2726 Every step complete. The book is ready to submit."
        } else {
          "\u2726 Step complete \u2014 $doneCount of " +
            "${stepTitles.size}. The road opens ahead."
        },
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = BwriterGold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
      )
    }
  }
  Spacer(modifier = Modifier.height(10.dp))
  stepTitles.forEachIndexed { index, title ->
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .background(
          if (index == step) AppleSurface else Color.Transparent,
          RoundedCornerShape(10.dp)
        )
        .clickable { step = index }
        .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
      Text(
        text = if (stepDone[index]) "✓" else "${index + 1}",
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (stepDone[index]) BwriterGold else AppleSecondary,
        modifier = Modifier.width(28.dp)
      )
      Text(
        text = title,
        fontSize = 15.sp,
        fontWeight = if (index == step) FontWeight.Bold else FontWeight.Normal,
        color = AppleInk
      )
    }
  }
  Spacer(modifier = Modifier.height(14.dp))

  when (step) {
    0 -> {
      Text("Name the book. The title can change later.", fontSize = 15.sp, color = AppleInk)
      EditorField("Title", book.title) { book.title = it; touch() }
      EditorField("Subtitle", book.subtitle) { book.subtitle = it; touch() }
      Row(modifier = Modifier.padding(top = 10.dp)) {
        Text(
          text = "Type: ${book.workType}",
          fontSize = 15.sp,
          color = AppleInk,
          modifier = Modifier.align(Alignment.CenterVertically)
        )
        TextButton(
          onClick = {
            val next = (WORK_TYPES.indexOf(book.workType) + 1) % WORK_TYPES.size
            book.workType = WORK_TYPES[next]
            touch()
          }
        ) { Text("Change", color = BwriterGold) }
      }
    }
    1, 2 -> {
      Text(
        if (step == 1) {
          "Create the first character. Give a name and choose an archetype."
        } else {
          "Grow the cast to three named characters. $namedCharacters named so far."
        },
        fontSize = 15.sp,
        color = AppleInk
      )
      book.characters.forEachIndexed { index, character ->
        EditorCharacterCard(
          character = character,
          startExpanded = character.name.isBlank(),
          frame = frame,
          touch = touch,
          onRemove = {
            book.characters = book.characters.filterIndexed { i, _ -> i != index }
            touch()
          }
        )
      }
      TextButton(
        onClick = {
          val fresh = EditableCharacter(id = currentTimeMillis() + book.characters.size)
          book.characters = book.characters + fresh
          touch()
        }
      ) { Text("Add character", color = BwriterGold) }
    }
    3 -> {
      Text(
        "Build the world. Name at least one setting and give it air.",
        fontSize = 15.sp,
        color = AppleInk
      )
      book.settings.forEachIndexed { index, setting ->
        EditorSettingCard(
          setting = setting,
          startExpanded = setting.locationName.isBlank(),
          frame = frame,
          touch = touch,
          onRemove = {
            book.settings = book.settings.filterIndexed { i, _ -> i != index }
            touch()
          }
        )
      }
      TextButton(
        onClick = {
          val fresh = EditableSetting(id = currentTimeMillis() + book.settings.size)
          book.settings = book.settings + fresh
          touch()
        }
      ) { Text("Add setting", color = BwriterGold) }
    }
    4 -> {
      Text(
        "Outline the chapters. Three titled chapters open the road.",
        fontSize = 15.sp,
        color = AppleInk
      )
      book.sections.forEachIndexed { index, section ->
        EditorField("Chapter ${index + 1} title", section.title) {
          section.title = it; touch()
        }
      }
      TextButton(
        onClick = {
          val next = EditableSection(
            id = currentTimeMillis() + book.sections.size,
            title = "",
            orderIndex = book.sections.size + 1,
            assignedAuthor = displayName
          )
          book.sections = book.sections + next
          book.sections.forEachIndexed { i, s -> s.orderIndex = i + 1 }
          touch()
        }
      ) { Text("Add chapter", color = BwriterGold) }
    }
    5 -> {
      Text(
        "Draft the book. $words words stand written. " +
          "Milestones: 500, 1,000, 2,500, then past 5,000 to submit.",
        fontSize = 15.sp,
        color = AppleInk
      )
      Spacer(modifier = Modifier.height(10.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        wordMilestones.forEachIndexed { index, milestone ->
          GuidedMilestoneChip(
            label = "$milestone",
            passed = words > milestone
          )
          if (index < wordMilestones.lastIndex) {
            Spacer(modifier = Modifier.width(6.dp))
          }
        }
      }
      TextButton(onClick = { onOpenPanel(PANEL_CHAPTERS) }) {
        Text("Write in Chapters", color = BwriterGold)
      }
      TextButton(onClick = { onOpenPanel(PANEL_AI_STUDIO) }) {
        Text("Build an AI prompt for the next scene", color = BwriterGold)
      }
    }
    else -> {
      Text(
        if (words > SUBMISSION_WORD_FLOOR) {
          "The book stands at $words words, past the floor. " +
            "Submit from the top of the editor when it is ready."
        } else {
          "The book stands at $words words. Past 5,000 words it can be submitted."
        },
        fontSize = 15.sp,
        color = AppleInk
      )
      TextButton(onClick = { onOpenPanel(PANEL_CHAPTERS) }) {
        Text("Keep writing", color = BwriterGold)
      }
    }
  }

  Spacer(modifier = Modifier.height(16.dp))
  Row(verticalAlignment = Alignment.CenterVertically) {
    if (step > 0) {
      TextButton(onClick = { step-- }) {
        Text("Back", color = AppleSecondary)
      }
    }
    Spacer(modifier = Modifier.weight(1f))
    if (step < stepTitles.lastIndex) {
      TextButton(onClick = { step++ }) {
        Text("Skip", color = AppleSecondary)
      }
      Button(
        onClick = { step++ },
        colors = ButtonDefaults.buttonColors(
          containerColor = AppleInk,
          contentColor = Color.White
        )
      ) { Text("Next step") }
    } else {
      Button(
        onClick = { onOpenPanel(PANEL_OVERVIEW) },
        colors = ButtonDefaults.buttonColors(
          containerColor = AppleInk,
          contentColor = Color.White
        )
      ) { Text("Finish") }
    }
  }
  TextButton(onClick = { onOpenPanel(PANEL_OVERVIEW) }) {
    Text("Write freely instead", color = AppleSecondary)
  }
}

/**
 * One port on the guided quest trail. A finished port pops to
 * gold; the current port breathes on a slow pulse so the eye
 * always knows where the writer stands.
 */
@Composable
private fun GuidedTrailNode(
  label: String,
  done: Boolean,
  current: Boolean,
  onClick: () -> Unit
) {
  val popScale by animateFloatAsState(
    targetValue = if (done) 1.12f else 1f,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioMediumBouncy,
      stiffness = Spring.StiffnessMedium
    ),
    label = "guidedNodePop"
  )
  // Only the port the writer stands on runs the pulse; the other
  // six hold still and cost nothing.
  val scale = if (current && !done) {
    val pulse = rememberInfiniteTransition(label = "guidedPulse")
    val pulseScale by pulse.animateFloat(
      initialValue = 1f,
      targetValue = 1.18f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 750),
        repeatMode = RepeatMode.Reverse
      ),
      label = "guidedPulseScale"
    )
    pulseScale
  } else {
    popScale
  }
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(34.dp)
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .background(
        if (done) BwriterGold else AppleSurface,
        CircleShape
      )
      .clickable { onClick() }
  ) {
    Text(
      text = label,
      fontSize = 14.sp,
      fontWeight = FontWeight.Bold,
      color = if (done) Color.White else AppleSecondary
    )
  }
}

/** A word milestone on the drafting step; gold once truly passed. */
@Composable
private fun GuidedMilestoneChip(label: String, passed: Boolean) {
  val chipScale by animateFloatAsState(
    targetValue = if (passed) 1.1f else 1f,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioMediumBouncy,
      stiffness = Spring.StiffnessMedium
    ),
    label = "guidedMilestonePop"
  )
  Surface(
    color = if (passed) BwriterGold else AppleSurface,
    shape = RoundedCornerShape(50),
    modifier = Modifier.graphicsLayer {
      scaleX = chipScale
      scaleY = chipScale
    }
  ) {
    Text(
      text = if (passed) "\u2713 $label" else label,
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      color = if (passed) Color.White else AppleSecondary,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    )
  }
}

@Composable
private fun EditorSegmentButton(label: String, selected: Boolean, onClick: () -> Unit) {
  if (selected) {
    Surface(
      color = AppleSurface,
      shape = RoundedCornerShape(8.dp),
      shadowElevation = 1.dp
    ) {
      Text(
        text = label,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = AppleInk,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
      )
    }
  } else {
    TextButton(onClick = onClick) {
      Text(text = label, fontSize = 14.sp, color = AppleSecondary)
    }
  }
}

@Composable
private fun EditorPanelTitle(text: String) {
  Text(
    text = text,
    fontSize = 22.sp,
    fontWeight = FontWeight.Bold,
    color = AppleInk,
    modifier = Modifier.padding(bottom = 4.dp)
  )
}

@Composable
private fun EditorOverviewPanel(
  book: EditableBook,
  displayName: String,
  frame: Int,
  onOpenPanel: (Int) -> Unit
) {
  // Reading frame subscribes this panel to every edit.
  val panelFrame = frame
  Text(
    text = book.title.ifBlank { "Untitled book" },
    fontSize = 28.sp,
    fontWeight = FontWeight.Bold,
    color = AppleInk
  )
  Text(
    text = "by ${book.resolvedAuthorName(displayName)}",
    fontSize = 15.sp,
    color = AppleSecondary,
    modifier = Modifier.padding(top = 2.dp)
  )
  Text(
    text = "${book.totalWords()} words · ${book.sections.size} chapters",
    fontSize = 14.sp,
    color = BwriterGold,
    modifier = Modifier.padding(top = 6.dp)
  )

  Surface(
    color = AppleSurface,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 16.dp)
  ) {
    Column(modifier = Modifier.padding(20.dp)) {
      EditorStatRow("Words", "${book.totalWords()}")
      EditorStatRow("Chapters", "${book.sections.size}")
      EditorStatRow("Characters", "${book.characters.size}")
      EditorStatRow("Settings", "${book.settings.size}")
      EditorStatRow(
        "Open comments",
        "${book.comments.count { comment: EditableComment -> !comment.isResolved }}"
      )
      EditorStatRow("Type", book.workType)
      EditorStatRow(
        "Visibility",
        if (book.isPublicInCommunity) "Public in the library" else "Private"
      )
    }
  }

  Spacer(modifier = Modifier.height(16.dp))
  EditorEntryCard(
    title = "Guided Session",
    detail = "Step by step: title, cast, world, chapters, draft, submit"
  ) { onOpenPanel(PANEL_GUIDED) }
  EditorEntryCard(
    title = "Book details",
    detail = "Title, byline, type and visibility"
  ) { onOpenPanel(PANEL_DETAILS) }
  EditorEntryCard(
    title = "Front matter",
    detail = listOf(book.publisher, book.edition, book.year)
      .filter { it.isNotBlank() }
      .joinToString(" · ")
      .ifBlank { "Publisher, edition, ISBN, dedication and epigraph" }
  ) { onOpenPanel(PANEL_FRONT_MATTER) }
  EditorEntryCard(
    title = "Chapters",
    detail = "${book.sections.size} chapters · ${book.totalWords()} words"
  ) { onOpenPanel(PANEL_CHAPTERS) }
  EditorEntryCard(
    title = "Cast & World",
    detail = "${book.characters.size} characters · ${book.settings.size} settings"
  ) { onOpenPanel(PANEL_CAST_WORLD) }
  EditorEntryCard(
    title = "Comments",
    detail = "${book.comments.count { comment: EditableComment -> !comment.isResolved }} open · ${book.comments.size} total"
  ) { onOpenPanel(PANEL_COMMENTS) }
  EditorEntryCard(
    title = "AI Studio",
    detail = "Prompts from your cast and world, to take to any model"
  ) { onOpenPanel(PANEL_AI_STUDIO) }
}

@Composable
private fun EditorStatRow(label: String, value: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 3.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = label,
      fontSize = 14.sp,
      color = AppleSecondary,
      modifier = Modifier.weight(1f)
    )
    Text(
      text = value,
      fontSize = 14.sp,
      fontWeight = FontWeight.SemiBold,
      color = AppleInk
    )
  }
}

@Composable
private fun EditorEntryCard(title: String, detail: String, onClick: () -> Unit) {
  Surface(
    color = AppleSurface,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)
      .clickable { onClick() }
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          fontSize = 16.sp,
          fontWeight = FontWeight.SemiBold,
          color = AppleInk
        )
        Text(
          text = detail,
          fontSize = 13.sp,
          color = AppleSecondary,
          modifier = Modifier.padding(top = 2.dp)
        )
      }
      Text(text = "›", fontSize = 22.sp, color = BwriterGold)
    }
  }
}

@Composable
private fun EditorDetailsPanel(book: EditableBook, frame: Int, touch: () -> Unit) {
  // Reading frame subscribes this panel to every edit.
  val panelFrame = frame
  EditorPanelTitle("Book details")
  EditorField("Title", book.title) { book.title = it; touch() }
  EditorField("Subtitle", book.subtitle) { book.subtitle = it; touch() }
  EditorField("Pen name", book.authorPenName) { book.authorPenName = it; touch() }
  EditorField("Author name", book.authorName) { book.authorName = it; touch() }
  Row(modifier = Modifier.padding(top = 10.dp)) {
    Text(
      text = "Type: ${book.workType}",
      fontSize = 15.sp,
      color = AppleInk,
      modifier = Modifier.align(Alignment.CenterVertically)
    )
    TextButton(
      onClick = {
        val next = (WORK_TYPES.indexOf(book.workType) + 1) % WORK_TYPES.size
        book.workType = WORK_TYPES[next]
        touch()
      }
    ) {
      Text("Change", color = BwriterGold)
    }
    Spacer(modifier = Modifier.width(16.dp))
    Text(
      text = if (book.isPublicInCommunity) "Public in the library" else "Private",
      fontSize = 15.sp,
      color = AppleInk,
      modifier = Modifier.align(Alignment.CenterVertically)
    )
    TextButton(
      onClick = {
        book.isPublicInCommunity = !book.isPublicInCommunity
        touch()
      }
    ) {
      Text("Change", color = BwriterGold)
    }
  }
}

@Composable
private fun EditorFrontMatterPanel(book: EditableBook, frame: Int, touch: () -> Unit) {
  // Reading frame subscribes this panel to every edit.
  val panelFrame = frame
  EditorPanelTitle("Front matter")
  EditorCollapsibleGroup("Publication", initiallyExpanded = true, frame = frame) {
    EditorField("Publisher", book.publisher) { book.publisher = it; touch() }
    EditorField("Edition", book.edition) { book.edition = it; touch() }
    EditorField("Year", book.year) { book.year = it; touch() }
    EditorField("ISBN", book.isbn) { book.isbn = it; touch() }
  }
  EditorCollapsibleGroup("Opening pages", initiallyExpanded = false, frame = frame) {
    EditorField("Dedication", book.dedication, tall = true) { book.dedication = it; touch() }
    EditorField("Epigraph", book.epigraphText, tall = true) { book.epigraphText = it; touch() }
    EditorField("Epigraph author", book.epigraphAuthor) { book.epigraphAuthor = it; touch() }
  }
  EditorCollapsibleGroup("Copyright page", initiallyExpanded = false, frame = frame) {
    EditorField("Copyright page text", book.copyrightText, tall = true) {
      book.copyrightText = it; touch()
    }
  }
}

@Composable
private fun EditorChaptersPanel(
  book: EditableBook,
  displayName: String,
  frame: Int,
  selectedSection: Int,
  onSelectSection: (Int) -> Unit,
  touch: () -> Unit
) {
  // Reading frame subscribes this panel to every edit.
  val panelFrame = frame
  EditorPanelTitle("Chapters")
  Text(
    text = "${book.sections.size} chapters · ${book.totalWords()} words total",
    fontSize = 13.sp,
    color = AppleSecondary,
    modifier = Modifier.padding(bottom = 6.dp)
  )
  if (book.sections.isEmpty()) {
    Text(
      text = "No chapters yet. Add the first one below.",
      fontSize = 14.sp,
      color = AppleInk,
      modifier = Modifier.padding(vertical = 8.dp)
    )
  }
  book.sections.forEachIndexed { index, section ->
    val isSelected = index == selectedSection
    Surface(
      color = if (isSelected) AppleSurface else AppleBackground,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 3.dp)
        .clickable { onSelectSection(index) }
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "${index + 1}. ${section.title.ifBlank { "Untitled" }}",
          fontSize = 15.sp,
          fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
          color = AppleInk,
          modifier = Modifier.weight(1f)
        )
        Text(
          text = "${countWords(section.content)} words",
          fontSize = 13.sp,
          color = AppleSecondary
        )
      }
    }
  }
  Row(modifier = Modifier.padding(top = 6.dp)) {
    TextButton(
      onClick = {
        val next = EditableSection(
          id = currentTimeMillis() + book.sections.size,
          title = "Chapter",
          orderIndex = book.sections.size + 1,
          assignedAuthor = displayName
        )
        book.sections = book.sections + next
        book.sections.forEachIndexed { i, s -> s.orderIndex = i + 1 }
        onSelectSection(book.sections.lastIndex)
        touch()
      }
    ) {
      Text("Add chapter", color = BwriterGold)
    }
    if (selectedSection in book.sections.indices) {
      TextButton(
        onClick = {
          val removed = selectedSection
          book.sections = book.sections.filterIndexed { i, _ -> i != removed }
          book.sections.forEachIndexed { i, s -> s.orderIndex = i + 1 }
          onSelectSection(
            if (book.sections.isEmpty()) 0 else minOf(removed, book.sections.lastIndex)
          )
          touch()
        }
      ) {
        Text("Delete selected", color = AppleSecondary)
      }
      if (selectedSection > 0) {
        TextButton(
          onClick = {
            val list = book.sections.toMutableList()
            val item = list.removeAt(selectedSection)
            list.add(selectedSection - 1, item)
            list.forEachIndexed { i, s -> s.orderIndex = i + 1 }
            book.sections = list
            onSelectSection(selectedSection - 1)
            touch()
          }
        ) {
          Text("Move up", color = AppleSecondary)
        }
      }
      if (selectedSection < book.sections.lastIndex) {
        TextButton(
          onClick = {
            val list = book.sections.toMutableList()
            val item = list.removeAt(selectedSection)
            list.add(selectedSection + 1, item)
            list.forEachIndexed { i, s -> s.orderIndex = i + 1 }
            book.sections = list
            onSelectSection(selectedSection + 1)
            touch()
          }
        ) {
          Text("Move down", color = AppleSecondary)
        }
      }
    }
  }

  val section = book.sections.getOrNull(selectedSection)
  if (section != null) {
    EditorField("Chapter title", section.title) { section.title = it; touch() }
    EditorField("Chapter subtitle", section.subtitle) { section.subtitle = it; touch() }
    EditorIllustrationControls(book, section, frame, touch)
    Text(
      text = "CONTENT",
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = AppleSecondary,
      modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
    )
    OutlinedTextField(
      value = section.content,
      onValueChange = {
        section.content = it
        section.wordCount = countWords(it)
        touch()
      },
      modifier = Modifier
        .fillMaxWidth()
        .height(300.dp)
    )
  }
}

/**
 * Picks one illustration on this device and hands back the image
 * itself, compressed in color to fit inside the book: longest
 * side capped, quality stepped down until the encoded text fits
 * the per-image ceiling. The callback receives the data URI, an
 * empty string on cancel, or a plain refusal beginning "ERROR:".
 * Nothing leaves the device; the image travels only at Submit,
 * inside the book document.
 */
private fun pickIllustrationJs(onPicked: (kotlin.js.JsString) -> Unit): Unit =
  js("{ const input = document.createElement('input'); input.type = 'file'; input.accept = 'image/*'; input.onchange = () => { const file = input.files && input.files[0]; if (!file) { onPicked(''); return; } const url = URL.createObjectURL(file); const img = new Image(); img.onload = () => { try { const maxSide = 1400; const scale = Math.min(1, maxSide / Math.max(img.naturalWidth, img.naturalHeight)); const canvas = document.createElement('canvas'); canvas.width = Math.max(1, Math.round(img.naturalWidth * scale)); canvas.height = Math.max(1, Math.round(img.naturalHeight * scale)); const ctx = canvas.getContext('2d'); ctx.drawImage(img, 0, 0, canvas.width, canvas.height); let out = ''; const qualities = [0.82, 0.72, 0.62, 0.52, 0.42, 0.34]; for (let i = 0; i < qualities.length; i++) { out = canvas.toDataURL('image/webp', qualities[i]); if (out.length <= 82000) break; out = canvas.toDataURL('image/jpeg', qualities[i]); if (out.length <= 82000) break; } URL.revokeObjectURL(url); if (!out || out.length > 82000) { onPicked('ERROR:That image will not compress small enough to live inside the book — not added.'); } else { onPicked(out); } } catch (e) { URL.revokeObjectURL(url); onPicked('ERROR:That image could not be read — not added.'); } }; img.onerror = () => { URL.revokeObjectURL(url); onPicked('ERROR:That image could not be read — not added.'); }; img.src = url; }; input.click(); }")

/** Whole-book ceiling for embedded illustration text, under the document limit. */
private const val ILLUSTRATION_BOOK_CAP = 700000

@Composable
private fun EditorIllustrationControls(
  book: EditableBook,
  section: EditableSection,
  frame: Int,
  touch: () -> Unit
) {
  // Reading frame forces recompose on every edit; the section is
  // mutated in place, so without it Compose can skip these
  // controls and the status and captions go stale.
  val controlsFrame = frame
  var note by remember(section.id) { mutableStateOf("") }
  fun status(uri: String): String = when {
    uri.isBlank() -> "None"
    uri.startsWith("data:image/") -> "Embedded in the book"
    uri.startsWith("drawable:") -> "Built-in plate"
    uri.startsWith("https://") || uri.startsWith("http://") -> "Remote image, shown for your own book"
    else -> "On the Android device only — choose again here to embed it"
  }
  fun choose(head: Boolean) {
    pickIllustrationJs { picked ->
      val value = picked.toString()
      when {
        value.isEmpty() -> Unit
        value.startsWith("ERROR:") -> note = value.removePrefix("ERROR:")
        else -> {
          val others = book.sections.sumOf { s ->
            (if (s === section && head) 0 else s.headerIllustrationUri.length) +
              (if (s === section && !head) 0 else s.tailIllustrationUri.length)
          }
          if (others + value.length > ILLUSTRATION_BOOK_CAP) {
            note = "The book's illustrations are at their size ceiling — not added."
          } else {
            if (head) section.headerIllustrationUri = value
            else section.tailIllustrationUri = value
            note = ""
            touch()
          }
        }
      }
    }
  }
  Text(
    text = "ILLUSTRATIONS",
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    color = AppleSecondary,
    modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
  )
  Text(
    text = "Head: ${status(section.headerIllustrationUri)}",
    fontSize = 14.sp,
    color = AppleInk
  )
  Row {
    TextButton(onClick = { choose(true) }) {
      Text(
        if (section.headerIllustrationUri.isBlank()) "Choose head image" else "Replace head image",
        color = BwriterGold
      )
    }
    if (section.headerIllustrationUri.isNotBlank()) {
      TextButton(onClick = {
        section.headerIllustrationUri = ""
        section.headerIllustrationCaption = ""
        touch()
      }) { Text("Remove", color = AppleSecondary) }
    }
  }
  EditorField("Head caption", section.headerIllustrationCaption) {
    section.headerIllustrationCaption = it; touch()
  }
  Text(
    text = "Tail: ${status(section.tailIllustrationUri)}",
    fontSize = 14.sp,
    color = AppleInk,
    modifier = Modifier.padding(top = 10.dp)
  )
  Row {
    TextButton(onClick = { choose(false) }) {
      Text(
        if (section.tailIllustrationUri.isBlank()) "Choose tail image" else "Replace tail image",
        color = BwriterGold
      )
    }
    if (section.tailIllustrationUri.isNotBlank()) {
      TextButton(onClick = {
        section.tailIllustrationUri = ""
        section.tailIllustrationCaption = ""
        touch()
      }) { Text("Remove", color = AppleSecondary) }
    }
  }
  EditorField("Tail caption", section.tailIllustrationCaption) {
    section.tailIllustrationCaption = it; touch()
  }
  if (note.isNotBlank()) {
    Text(
      text = note,
      fontSize = 13.sp,
      color = AppleSecondary,
      modifier = Modifier.padding(top = 6.dp)
    )
  }
}

@Composable
private fun EditorCommentsPanel(
  book: EditableBook,
  displayName: String,
  frame: Int,
  selectedSection: Int,
  onSelectSection: (Int) -> Unit,
  touch: () -> Unit
) {
  // Reading frame subscribes this panel to every edit.
  val panelFrame = frame
  val selectedSectionId: Long = book.sections.getOrNull(selectedSection)?.id ?: 0L
  var newCommentText by remember(selectedSectionId) { mutableStateOf("") }
  EditorPanelTitle("Comments")
  Text(
    text = "Editorial comments and Chicago style notes, by chapter.",
    fontSize = 13.sp,
    color = AppleSecondary,
    modifier = Modifier.padding(bottom = 6.dp)
  )
  if (book.sections.isEmpty()) {
    Text(
      text = "Add a chapter first; comments belong to a chapter.",
      fontSize = 14.sp,
      color = AppleInk,
      modifier = Modifier.padding(vertical = 8.dp)
    )
    return
  }
  book.sections.forEachIndexed { index: Int, section: EditableSection ->
    val isSelected: Boolean = index == selectedSection
    val openCount: Int = book.comments.count { comment: EditableComment ->
      comment.sectionId == section.id && !comment.isResolved
    }
    Surface(
      color = if (isSelected) AppleSurface else AppleBackground,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 3.dp)
        .clickable { onSelectSection(index) }
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "${index + 1}. ${section.title.ifBlank { "Untitled" }}",
          fontSize = 15.sp,
          fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
          color = AppleInk,
          modifier = Modifier.weight(1f)
        )
        Text(
          text = "$openCount open",
          fontSize = 13.sp,
          color = AppleSecondary
        )
      }
    }
  }

  val section: EditableSection? = book.sections.getOrNull(selectedSection)
  if (section == null) return
  val comments: List<EditableComment> = book.comments.filter { comment: EditableComment ->
    comment.sectionId == section.id
  }
  Spacer(modifier = Modifier.height(10.dp))
  if (comments.isEmpty()) {
    Text(
      text = "No editorial comments yet for this chapter.",
      fontSize = 14.sp,
      color = AppleSecondary,
      modifier = Modifier.padding(vertical = 8.dp)
    )
  }
  comments.forEach { comment: EditableComment ->
    Surface(
      color = AppleSurface,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp)
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Text(
          text = listOf(
            comment.authorName.ifBlank { "Reader" },
            comment.authorRole,
            if (comment.isResolved) "Resolved" else "Open"
          ).filter { part: String -> part.isNotBlank() }.joinToString(" · "),
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = AppleInk
        )
        EditorField("Comment", comment.commentText, tall = true) { value: String ->
          comment.commentText = value
          touch()
        }
        EditorField("CMOS reference", comment.cmosRuleReference) { value: String ->
          comment.cmosRuleReference = value
          touch()
        }
        Row(modifier = Modifier.padding(top = 4.dp)) {
          TextButton(
            onClick = {
              comment.isResolved = !comment.isResolved
              touch()
            }
          ) {
            Text(
              text = if (comment.isResolved) "Reopen" else "Resolve",
              color = BwriterGold
            )
          }
          TextButton(
            onClick = {
              book.comments = book.comments.filter { candidate: EditableComment ->
                candidate !== comment
              }
              touch()
            }
          ) {
            Text(text = "Delete", color = AppleSecondary)
          }
        }
      }
    }
  }

  EditorField("Add feedback or CMOS note", newCommentText, tall = true) { value: String ->
    newCommentText = value
  }
  Button(
    onClick = {
      val text: String = newCommentText.trim()
      if (text.isNotBlank()) {
        val now: Long = currentTimeMillis()
        val comment = EditableComment(
          id = now + book.comments.size,
          sectionId = section.id,
          authorName = displayName,
          authorRole = "AUTHOR",
          commentText = text,
          cmosRuleReference = "CMOS 17th Ed.",
          isResolved = false,
          timestamp = now
        )
        book.comments = book.comments + comment
        newCommentText = ""
        touch()
      }
    },
    enabled = newCommentText.isNotBlank(),
    colors = ButtonDefaults.buttonColors(
      containerColor = AppleInk,
      contentColor = Color.White
    ),
    modifier = Modifier.padding(top = 10.dp)
  ) {
    Text("Add comment")
  }
}

@Composable
private fun EditorCollapseHeader(title: String, expanded: Boolean, onToggle: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onToggle() }
      .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = title,
      fontSize = 15.sp,
      fontWeight = FontWeight.SemiBold,
      color = AppleInk,
      modifier = Modifier.weight(1f)
    )
    Text(
      text = if (expanded) "⌄" else "›",
      fontSize = 20.sp,
      color = BwriterGold
    )
  }
}

@Composable
private fun EditorCollapsibleGroup(
  title: String,
  initiallyExpanded: Boolean,
  frame: Int,
  content: @Composable () -> Unit
) {
  // Reading frame forces this group to recompose on every edit. The
  // book object is mutated in place, so without a changing parameter
  // Compose can skip the group and its text fields revert.
  val groupFrame = frame
  var expanded by remember { mutableStateOf(initiallyExpanded) }
  Surface(
    color = AppleSurface,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)
  ) {
    Column {
      EditorCollapseHeader(title, expanded) { expanded = !expanded }
      if (expanded) {
        Column(
          modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
          content()
        }
      }
    }
  }
}

@Composable
private fun EditorCharacterCard(
  character: EditableCharacter,
  startExpanded: Boolean,
  frame: Int,
  touch: () -> Unit,
  onRemove: () -> Unit
) {
  // Reading frame forces this card to recompose on every edit. The
  // character object is mutated in place, so without a changing
  // parameter Compose can skip the card and the text field reverts.
  val cardFrame = frame
  var expanded by remember { mutableStateOf(startExpanded) }
  Surface(
    color = AppleSurface,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)
  ) {
    Column {
      EditorCollapseHeader(
        title = character.name.ifBlank { "Unnamed character" },
        expanded = expanded
      ) { expanded = !expanded }
      if (expanded) {
        Column(
          modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
          EditorField("Name", character.name) { character.name = it; touch() }
          EditorField("Role", character.role) { character.role = it; touch() }
          EditorField("Physical description", character.physicalDescription, tall = true) {
            character.physicalDescription = it; touch()
          }
          EditorField("Psychology", character.psychologicalDescription, tall = true) {
            character.psychologicalDescription = it; touch()
          }
          EditorField("Backstory", character.backstory, tall = true) {
            character.backstory = it; touch()
          }
          EditorField("Voice and mannerisms", character.voiceAndMannerisms, tall = true) {
            character.voiceAndMannerisms = it; touch()
          }
          EditorArchetypePicker(character.intertextualArchetype) {
            character.intertextualArchetype = it; touch()
          }
          EditorField("Other details", character.otherDetails, tall = true) {
            character.otherDetails = it; touch()
          }
          TextButton(onClick = onRemove) {
            Text("Remove character", color = AppleSecondary)
          }
        }
      }
    }
  }
}

/**
 * Archetype is chosen from the known list, never typed. A value
 * already on the character that is not on the list stays shown
 * until a listed archetype replaces it, so older books keep
 * their text.
 */
@Composable
private fun EditorArchetypePicker(selected: String, onSelect: (String) -> Unit) {
  var open by remember { mutableStateOf(false) }
  Column(modifier = Modifier.padding(top = 8.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .clickable { open = !open }
        .padding(vertical = 10.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = "Archetype", fontSize = 12.sp, color = AppleSecondary)
        Text(
          text = selected.ifBlank { "Choose an archetype" },
          fontSize = 16.sp,
          color = if (selected.isBlank()) AppleSecondary else AppleInk
        )
      }
      Text(text = if (open) "\u2212" else "+", fontSize = 20.sp, color = AppleSecondary)
    }
    if (open) {
      ARCHETYPES.forEach { archetype ->
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect(archetype); open = false }
            .padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
          Text(
            text = archetype,
            fontSize = 15.sp,
            fontWeight = if (archetype == selected) FontWeight.SemiBold else FontWeight.Normal,
            color = AppleInk,
            modifier = Modifier.weight(1f)
          )
          if (archetype == selected) {
            Text(text = "\u2713", fontSize = 15.sp, color = AppleSecondary)
          }
        }
      }
    }
  }
}

@Composable
private fun EditorSettingCard(
  setting: EditableSetting,
  startExpanded: Boolean,
  frame: Int,
  touch: () -> Unit,
  onRemove: () -> Unit
) {
  // Reading frame forces this card to recompose on every edit. The
  // setting object is mutated in place, so without a changing
  // parameter Compose can skip the card and the text field reverts.
  val cardFrame = frame
  var expanded by remember { mutableStateOf(startExpanded) }
  Surface(
    color = AppleSurface,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)
  ) {
    Column {
      EditorCollapseHeader(
        title = setting.locationName.ifBlank { "Unnamed setting" },
        expanded = expanded
      ) { expanded = !expanded }
      if (expanded) {
        Column(
          modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
          EditorField("Location", setting.locationName) { setting.locationName = it; touch() }
          EditorField("Time period or era", setting.timePeriodOrEra) {
            setting.timePeriodOrEra = it; touch()
          }
          EditorField("Atmosphere and sensory", setting.atmosphereAndSensory, tall = true) {
            setting.atmosphereAndSensory = it; touch()
          }
          EditorField("Architecture and space", setting.architecturalOrSpatialDetails, tall = true) {
            setting.architecturalOrSpatialDetails = it; touch()
          }
          EditorField("Historical and cultural context", setting.historicalOrCulturalContext, tall = true) {
            setting.historicalOrCulturalContext = it; touch()
          }
          EditorField("Intertextual touchstones", setting.targetIntertextualTouchstones, tall = true) {
            setting.targetIntertextualTouchstones = it; touch()
          }
          EditorField("Other notes", setting.otherNotes, tall = true) {
            setting.otherNotes = it; touch()
          }
          TextButton(onClick = onRemove) {
            Text("Remove setting", color = AppleSecondary)
          }
        }
      }
    }
  }
}

@Composable
private fun EditorCastWorldPanel(book: EditableBook, frame: Int, touch: () -> Unit) {
  // Reading frame subscribes this panel to every edit.
  val panelFrame = frame
  var freshCharacterId by remember { mutableStateOf(-1L) }
  var freshSettingId by remember { mutableStateOf(-1L) }
  EditorPanelTitle("Cast & World")
  Text(
    text = "CAST",
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    color = AppleSecondary,
    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
  )
  book.characters.forEachIndexed { index, character ->
    EditorCharacterCard(
      character = character,
      startExpanded = character.id == freshCharacterId,
      frame = frame,
      touch = touch,
      onRemove = {
        book.characters = book.characters.filterIndexed { i, _ -> i != index }
        touch()
      }
    )
  }
  TextButton(
    onClick = {
      val fresh = EditableCharacter(id = currentTimeMillis() + book.characters.size)
      book.characters = book.characters + fresh
      freshCharacterId = fresh.id
      touch()
    }
  ) {
    Text("Add character", color = BwriterGold)
  }

  Text(
    text = "WORLD",
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    color = AppleSecondary,
    modifier = Modifier.padding(top = 22.dp, bottom = 4.dp)
  )
  book.settings.forEachIndexed { index, setting ->
    EditorSettingCard(
      setting = setting,
      startExpanded = setting.id == freshSettingId,
      frame = frame,
      touch = touch,
      onRemove = {
        book.settings = book.settings.filterIndexed { i, _ -> i != index }
        touch()
      }
    )
  }
  TextButton(
    onClick = {
      val fresh = EditableSetting(id = currentTimeMillis() + book.settings.size)
      book.settings = book.settings + fresh
      freshSettingId = fresh.id
      touch()
    }
  ) {
    Text("Add setting", color = BwriterGold)
  }
}

/**
 * The AI studio: pick a character, a setting, or the whole cast and
 * world, and the prompt is composed on this device from the book's
 * own fields (see AiStudio.kt) — no network, no cloud, no key. The
 * author also has an open field for their own prompt — what they
 * want written for the pick — and those words ride at the end of
 * the composed prompt under YOUR REQUEST. The finished prompt
 * sits in a read-only field the author can select and copy,
 * with a Copy button that uses the clipboard where the device
 * offers it. The prompt is derived, never stored, so it always
 * reflects the latest edit.
 */
@Composable
private fun EditorAiStudioPanel(
  book: EditableBook,
  displayName: String,
  frame: Int,
  mode: Int,
  onMode: (Int) -> Unit,
  characterIndex: Int,
  onCharacter: (Int) -> Unit,
  settingIndex: Int,
  onSetting: (Int) -> Unit,
  request: String,
  onRequest: (String) -> Unit
) {
  // Reading frame subscribes this panel to every edit.
  val panelFrame = frame
  var copyNote by remember { mutableStateOf("") }
  EditorPanelTitle("AI Studio")
  Text(
    text = "Pick a character, a setting, or the whole cast and world. " +
      "The prompt is composed on this device from your book — " +
      "nothing is sent anywhere. Copy it and take it to any model you choose.",
    fontSize = 14.sp,
    color = AppleSecondary,
    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
  )

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState())
  ) {
    Surface(
      color = Color(0xFFE8E8ED),
      shape = RoundedCornerShape(10.dp)
    ) {
      Row(modifier = Modifier.padding(2.dp)) {
        EditorSegmentButton("Character", mode == STUDIO_CHARACTER) {
          onMode(STUDIO_CHARACTER)
        }
        EditorSegmentButton("Setting", mode == STUDIO_SETTING) {
          onMode(STUDIO_SETTING)
        }
        EditorSegmentButton("Whole cast", mode == STUDIO_CAST) {
          onMode(STUDIO_CAST)
        }
        EditorSegmentButton("Whole world", mode == STUDIO_WORLD) {
          onMode(STUDIO_WORLD)
        }
        EditorSegmentButton("Cast & world", mode == STUDIO_WHOLE) {
          onMode(STUDIO_WHOLE)
        }
      }
    }
  }

  if (mode == STUDIO_CHARACTER) {
    if (book.characters.isEmpty()) {
      Text(
        text = "No characters yet — add one in Cast & World first.",
        fontSize = 14.sp,
        color = AppleInk,
        modifier = Modifier.padding(top = 12.dp)
      )
    } else {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 10.dp)
          .horizontalScroll(rememberScrollState())
      ) {
        book.characters.forEachIndexed { index, character ->
          EditorSegmentButton(
            character.name.ifBlank { "Unnamed character" },
            index == characterIndex
          ) { onCharacter(index) }
        }
      }
    }
  }
  if (mode == STUDIO_SETTING) {
    if (book.settings.isEmpty()) {
      Text(
        text = "No settings yet — add one in Cast & World first.",
        fontSize = 14.sp,
        color = AppleInk,
        modifier = Modifier.padding(top = 12.dp)
      )
    } else {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 10.dp)
          .horizontalScroll(rememberScrollState())
      ) {
        book.settings.forEachIndexed { index, setting ->
          EditorSegmentButton(
            setting.locationName.ifBlank { "Unnamed setting" },
            index == settingIndex
          ) { onSetting(index) }
        }
      }
    }
  }

  Text(
    text = "YOUR PROMPT",
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    color = AppleSecondary,
    modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
  )
  OutlinedTextField(
    value = request,
    onValueChange = onRequest,
    placeholder = {
      Text(
        "Say what you want written — a scene, a chapter, a passage — " +
          "for the character or setting picked above."
      )
    },
    modifier = Modifier
      .fillMaxWidth()
      .height(120.dp)
  )

  val composed = composeStudioPrompt(book, displayName, mode, characterIndex, settingIndex)
  val prompt = if (composed.isBlank() || request.isBlank()) {
    composed
  } else {
    composed + "\n\nYOUR REQUEST\n" + request.trim()
  }
  if (prompt.isBlank()) {
    Text(
      text = "Nothing to compose from yet — add characters and settings " +
        "in Cast & World, then come back here.",
      fontSize = 14.sp,
      color = AppleInk,
      modifier = Modifier.padding(top = 14.dp)
    )
  } else {
    Text(
      text = "PROMPT",
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = AppleSecondary,
      modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
    )
    OutlinedTextField(
      value = prompt,
      onValueChange = {},
      readOnly = true,
      modifier = Modifier
        .fillMaxWidth()
        .height(340.dp)
    )
    Row(
      modifier = Modifier.padding(top = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Button(
        onClick = {
          if (clipboardAvailableJs().toString() == "yes") {
            copyTextJs(prompt.toJsString())
            copyNote = "Copied to clipboard — paste it into any model."
          } else {
            copyNote = "Clipboard is not available here — " +
              "select the text above and copy it by hand."
          }
        },
        colors = ButtonDefaults.buttonColors(
          containerColor = AppleInk,
          contentColor = Color.White
        )
      ) {
        Text("Copy prompt")
      }
      if (copyNote.isNotBlank()) {
        Text(
          text = copyNote,
          fontSize = 13.sp,
          color = AppleSecondary,
          modifier = Modifier.padding(start = 12.dp)
        )
      }
    }
  }
}

/** Whether the device offers navigator.clipboard.writeText: "yes" or "no". */
private fun clipboardAvailableJs(): kotlin.js.JsString =
  js("{ return (navigator.clipboard && navigator.clipboard.writeText) ? 'yes' : 'no'; }")

/** Copies text to the clipboard; call only after clipboardAvailableJs says yes. */
private fun copyTextJs(text: kotlin.js.JsString): Unit =
  js("{ navigator.clipboard.writeText(text); }")

@Composable
private fun EditorField(
  label: String,
  value: String,
  tall: Boolean = false,
  onChange: (String) -> Unit
) {
  OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 8.dp)
      .then(if (tall) Modifier.height(110.dp) else Modifier)
  )
}
