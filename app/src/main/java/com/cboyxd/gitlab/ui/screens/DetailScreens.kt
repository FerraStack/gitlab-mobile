package com.cboyxd.gitlab.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.ScrollState
import com.cboyxd.gitlab.ui.components.DiffOptionsSheet
import com.cboyxd.gitlab.ui.components.LocalDiffDisplayOptions
import com.cboyxd.gitlab.ui.components.rememberDiffDisplayOptions
import com.cboyxd.gitlab.ui.components.LocalDiffScrollStates
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CallMerge
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Commit
import androidx.compose.material.icons.outlined.Difference
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cboyxd.gitlab.data.model.DiffLineAnchor
import com.cboyxd.gitlab.data.model.GitLabAwardEmoji
import com.cboyxd.gitlab.data.model.GitLabFileDiff
import com.cboyxd.gitlab.ui.components.DiffKind
import com.cboyxd.gitlab.ui.components.DiffLine
import com.cboyxd.gitlab.ui.components.anchorIn
import com.cboyxd.gitlab.ui.components.commentedLines
import com.cboyxd.gitlab.ui.components.ellipsizeStart
import com.cboyxd.gitlab.ui.components.rawNewLine
import androidx.compose.material.icons.outlined.EditNote
import com.cboyxd.gitlab.data.model.GitLabCommit
import com.cboyxd.gitlab.data.model.GitLabDiscussion
import com.cboyxd.gitlab.data.model.resolvable
import com.cboyxd.gitlab.data.model.resolved
import com.cboyxd.gitlab.data.model.GitLabIssue
import com.cboyxd.gitlab.data.model.GitLabIssueUpdate
import com.cboyxd.gitlab.data.model.GitLabLabel
import com.cboyxd.gitlab.data.model.GitLabMergeRequest
import com.cboyxd.gitlab.data.model.GitLabMergeRequestUpdate
import com.cboyxd.gitlab.data.model.GitLabMilestone
import com.cboyxd.gitlab.data.model.MergeOptions
import com.cboyxd.gitlab.ui.components.DiscussionDiffPreview
import com.cboyxd.gitlab.data.model.GitLabNote
import com.cboyxd.gitlab.data.model.GitLabPipeline
import com.cboyxd.gitlab.data.model.GitLabUser
import com.cboyxd.gitlab.ui.components.Avatar
import com.cboyxd.gitlab.ui.components.ColoredLabel
import com.cboyxd.gitlab.ui.components.EmptyState
import com.cboyxd.gitlab.ui.components.ErrorState
import com.cboyxd.gitlab.ui.components.FullScreenState
import com.cboyxd.gitlab.ui.components.GlBadge
import com.cboyxd.gitlab.ui.components.GlButton
import com.cboyxd.gitlab.ui.components.GlButtonKind
import com.cboyxd.gitlab.ui.components.GlDivider
import com.cboyxd.gitlab.ui.components.GlTopBar
import com.cboyxd.gitlab.ui.components.InlineError
import com.cboyxd.gitlab.ui.components.LabelRow
import com.cboyxd.gitlab.ui.components.LoadingState
import com.cboyxd.gitlab.ui.components.MarkdownContext
import com.cboyxd.gitlab.ui.components.MarkdownEditor
import com.cboyxd.gitlab.ui.components.MarkdownText
import com.cboyxd.gitlab.ui.components.PipelineCard
import com.cboyxd.gitlab.ui.components.PipelineStatusBadge
import com.cboyxd.gitlab.ui.components.Tone
import com.cboyxd.gitlab.ui.components.TruncationNotice
import com.cboyxd.gitlab.ui.components.diffFileItems
import com.cboyxd.gitlab.ui.components.diffStats
import com.cboyxd.gitlab.ui.components.issueStateStyle
import com.cboyxd.gitlab.ui.components.mergeRequestStateStyle
import com.cboyxd.gitlab.ui.components.pipelineStatusStyle
import com.cboyxd.gitlab.ui.components.pressable
import com.cboyxd.gitlab.ui.components.rememberPreparedDiffs
import com.cboyxd.gitlab.ui.components.toneColors
import com.cboyxd.gitlab.ui.theme.Gl
import com.cboyxd.gitlab.ui.theme.GlRadius
import com.cboyxd.gitlab.ui.theme.GlSpace
import com.cboyxd.gitlab.ui.viewmodel.IssueDetailState
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.cboyxd.gitlab.ui.viewmodel.MergeRequestDetailState
import com.cboyxd.gitlab.ui.viewmodel.emptyFeed
import java.util.Locale

/** Room under the list for the floating COMMENT and details buttons. */
private val FloatingActionsClearance = 96.dp

// ---------------------------------------------------------------------------------------------
// Issue detail
// ---------------------------------------------------------------------------------------------

private enum class TriageTarget { ASSIGNEES, REVIEWERS, LABELS, MILESTONE }

/**
 * An issue laid out like GitHub Mobile's: path and number, a big title with a filled state pill,
 * the author's post, then the timeline. Comment and details float at the bottom right; edit and
 * close live in the overflow menu.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IssueDetailScreen(
  state: IssueDetailState,
  labels: Map<String, GitLabLabel>,
  canWrite: Boolean,
  onLink: (String) -> Boolean,
  onRetry: () -> Unit,
  onComment: (String, (String?) -> Unit) -> Unit,
  onSetClosed: (Boolean) -> Unit,
  onEdit: (String, String, (String?) -> Unit) -> Unit,
  onOpenUser: (GitLabUser) -> Unit,
  onOpenInBrowser: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  showBack: Boolean = true,
  currentUsername: String? = null,
  currentUserId: Long = 0L,
  drafts: Map<String, String> = emptyMap(),
  onDraftChange: (String, String) -> Unit = { _, _ -> },
  onClearDraft: ((String) -> Unit)? = null,
  onToggleReaction: ((String) -> Unit)? = null,
  onToggleNoteReaction: ((Long, String) -> Unit)? = null,
  projectMembers: Loadable<List<GitLabUser>> = emptyFeed(),
  projectMilestones: Loadable<List<GitLabMilestone>> = emptyFeed(),
  onLoadTriageData: () -> Unit = {},
  onTriage: (GitLabIssueUpdate, (String?) -> Unit) -> Unit = { _, _ -> },
) {
  val c = Gl.colors
  val issue = state.issue.data
  var editing by rememberSaveable { mutableStateOf(false) }
  var composing by rememberSaveable { mutableStateOf(false) }
  var showInfo by rememberSaveable { mutableStateOf(false) }
  var triageTarget by rememberSaveable { mutableStateOf<TriageTarget?>(null) }
  LaunchedEffect(showInfo, triageTarget, canWrite) {
    if (canWrite && (showInfo || triageTarget != null)) onLoadTriageData()
  }
  val clipboard = LocalClipboardManager.current
  val context = remember(issue?.webUrl, onLink) {
    MarkdownContext(webBase = issue?.webUrl?.substringBefore("/-/")?.takeIf { it.isNotBlank() }, rawBase = null, onLink = onLink)
  }
  val listState = rememberLazyListState()
  val scrolledPastTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
  val reference = issue?.let { reference(it.references?.full, it.webUrl, "#", it.iid) } ?: "#${state.iid}"

  Column(modifier = modifier.fillMaxSize().background(c.bg)) {
    val menu = buildList {
      if (canWrite && issue != null) {
        add(DetailMenuItem("Edit", { editing = true }))
        val open = issue.state == "opened"
        add(DetailMenuItem(if (open) "Close issue" else "Reopen issue", { onSetClosed(open) }, enabled = !state.busy))
      }
      issue?.webUrl?.takeIf { it.isNotBlank() }?.let { web ->
        add(DetailMenuItem("Open in browser", { onOpenInBrowser(web) }))
        add(DetailMenuItem("Copy link", { clipboard.setText(AnnotatedString(web)) }))
      }
    }
    GlTopBar(
      title = issue?.title ?: "Issue",
      overline = reference,
      showTitle = scrolledPastTitle || issue == null,
      onBack = if (showBack) onBack else null,
    ) {
      DetailBarActions(webUrl = issue?.webUrl, title = issue?.title.orEmpty(), menu = menu)
    }
    if (scrolledPastTitle) GlDivider()
    when {
      issue == null && state.issue.error != null -> FullScreenState { ErrorState(state.issue.error, onRetry) }
      issue == null -> FullScreenState { LoadingState(label = "Loading issue") }
      else -> Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = FloatingActionsClearance),
        ) {
          item(key = "header") {
            DetailHeader(reference = reference, title = issue.title) {
              DetailStatePill(issueStateStyle(issue.state))
              if (issue.confidential) GlBadge("Confidential", tone = Tone.Warning, icon = Icons.Outlined.Lock)
              if (issue.discussionLocked == true) GlBadge("Locked", icon = Icons.Outlined.Lock)
              if (state.busy) BusyDot()
            }
          }
          if (state.issue.error != null) {
            item(key = "issue-error") {
              InlineError(state.issue.error, Modifier.padding(horizontal = GlSpace.margin, vertical = 4.dp), onRetry = onRetry)
            }
          }
          item(key = "post") {
            AuthorPost(
              author = issue.author,
              age = issue.createdAt,
              body = issue.description,
              context = context,
              onOpenUser = onOpenUser,
            ) {
              val tasks = issue.taskStatus
              if (tasks != null && tasks.count > 0) TaskProgress(tasks.completedCount, tasks.count)
              ReactionRow(
                reactions = summarizeReactions(
                  awards = state.awardEmojis,
                  currentUsername = currentUsername,
                  currentUserId = currentUserId,
                  fallbackUpvotes = issue.upvotes,
                  fallbackDownvotes = issue.downvotes,
                  awardsLoaded = state.awardEmojisLoaded,
                ),
                busyKeys = state.togglingReactions,
                keyPrefix = "issue",
                canReact = canWrite,
                onToggle = onToggleReaction,
              )
            }
          }
          item(key = "timeline-header") { DetailSectionHeader("Activity") }
          timeline(
            notes = state.notes,
            labels = labels,
            opener = issue.author,
            context = context,
            onOpenUser = onOpenUser,
            onRetry = onRetry,
            guest = !canWrite,
            noteAwardEmojis = state.noteAwardEmojis,
            togglingReactions = state.togglingReactions,
            currentUsername = currentUsername,
            currentUserId = currentUserId,
            canReact = canWrite,
            onToggleNoteReaction = onToggleNoteReaction,
          )
        }
        DetailFloatingActions(
          onComment = if (canWrite && issue.discussionLocked != true) ({ composing = true }) else null,
          onInfo = { showInfo = true },
        )
      }
    }
  }

  if (editing && issue != null) {
    EditIssueDialog(issue, context, onDismiss = { editing = false }, onSave = onEdit)
  }
  if (composing) {
    val draftKey = "issue:${state.projectId}:${state.iid}:comment"
    CommentSheet(
      posting = state.posting,
      previewContext = context,
      onDismiss = { composing = false },
      onSubmit = onComment,
      draftKey = draftKey,
      savedDraft = drafts[draftKey].orEmpty(),
      onDraftChange = { onDraftChange(draftKey, it) },
      onClearDraft = if (onClearDraft != null) ({ onClearDraft(draftKey) }) else null,
    )
  }
  if (showInfo && triageTarget == null && issue != null) {
    InfoSheet(title = "Details", onDismiss = { showInfo = false }) {
      MetaRow(
        label = "Assignees",
        actionLabel = if (canWrite) "Edit" else null,
        onAction = { triageTarget = TriageTarget.ASSIGNEES },
      ) {
        if (issue.assignees.isEmpty()) MetaValue("No one") else PeopleList(issue.assignees, onOpenUser)
      }
      MetaRow(
        label = "Labels",
        actionLabel = if (canWrite) "Edit" else null,
        onAction = { triageTarget = TriageTarget.LABELS },
      ) {
        if (issue.labels.isEmpty()) MetaValue("None") else LabelRow(issue.labels, labels)
      }
      MetaRow(
        label = "Milestone",
        actionLabel = if (canWrite) "Edit" else null,
        onAction = { triageTarget = TriageTarget.MILESTONE },
      ) {
        MetaValue(issue.milestone?.title?.takeIf { it.isNotBlank() } ?: "None")
      }
      issueMetaRows(issue).forEach { (label, content) -> MetaRow(label, content = content) }
    }
  }
  if (triageTarget != null && issue != null) {
    when (triageTarget) {
      TriageTarget.ASSIGNEES -> MemberPickerDialog(
        title = "Assignees",
        members = projectMembers,
        selected = issue.assignees,
        onRetry = onLoadTriageData,
        onDismiss = { triageTarget = null },
        onSave = { ids, done -> onTriage(GitLabIssueUpdate(assigneeIds = ids), done) },
      )
      TriageTarget.LABELS -> LabelPickerDialog(
        availableLabels = labels,
        currentLabels = issue.labels,
        onDismiss = { triageTarget = null },
        onSave = { add, remove, done -> onTriage(GitLabIssueUpdate(addLabels = add, removeLabels = remove), done) },
      )
      TriageTarget.MILESTONE -> MilestonePickerDialog(
        milestones = projectMilestones,
        current = issue.milestone,
        onRetry = onLoadTriageData,
        onDismiss = { triageTarget = null },
        onSave = { id, done -> onTriage(GitLabIssueUpdate(milestoneId = id), done) },
      )
      TriageTarget.REVIEWERS, null -> Unit
    }
  }
}

private fun issueMetaRows(
  issue: GitLabIssue,
): List<Pair<String, @Composable () -> Unit>> = buildList {
  issue.dueDate?.takeIf { it.isNotBlank() }?.let { add("Due date" to { MetaValue(it) }) }
  issue.weight?.let { add("Weight" to { MetaValue(it.toString()) }) }
  val time = issue.timeStats
  val timeText = listOfNotNull(time?.spent?.let { "$it spent" }, time?.estimate?.let { "$it estimated" }).joinToString(" · ")
  if (timeText.isNotBlank()) add("Time tracking" to { MetaValue(timeText) })
  if (issue.mergeRequestsCount > 0) {
    add("Merge requests" to { MetaValue(if (issue.mergeRequestsCount == 1) "1 related" else "${issue.mergeRequestsCount} related") })
  }
  add("Opened" to { MetaValue(listOf(issue.author.name.ifBlank { issue.author.username }, issue.createdAt).filter { it.isNotBlank() }.joinToString(" · ")) })
  if (issue.state != "opened") {
    val by = issue.closedBy?.let { it.name.ifBlank { it.username } }
    val text = listOfNotNull(by, issue.closedAt).joinToString(" · ")
    if (text.isNotBlank()) add("Closed" to { MetaValue(text) })
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditIssueDialog(
  issue: GitLabIssue,
  context: MarkdownContext,
  onDismiss: () -> Unit,
  onSave: (String, String, (String?) -> Unit) -> Unit,
) {
  val c = Gl.colors
  var title by rememberSaveable(issue.id) { mutableStateOf(issue.title) }
  var description by rememberSaveable(issue.id, stateSaver = TextFieldValue.Saver) {
    mutableStateOf(TextFieldValue(issue.description.orEmpty()))
  }
  var saving by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  var titleError by remember { mutableStateOf(false) }
  ModalBottomSheet(
    onDismissRequest = { if (!saving) onDismiss() },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !saving }),
    containerColor = c.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = GlSpace.margin, vertical = GlSpace.tight),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Edit issue", style = Gl.type.title, color = c.textPrimary, modifier = Modifier.semantics { heading() })
      OutlinedTextField(
        value = title,
        onValueChange = { title = it; titleError = false },
        label = { Text("Title") },
        isError = titleError,
        supportingText = if (titleError) ({ Text("Enter a title") }) else null,
        singleLine = true,
        enabled = !saving,
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth(),
      )
      MarkdownEditor(
        value = description,
        onValueChange = { description = it },
        label = "Description",
        minLines = 4,
        maxLines = 10,
        enabled = !saving,
        previewContext = context,
      )
      error?.let { InlineError(it) }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GlButton(text = "Cancel", onClick = onDismiss, kind = GlButtonKind.Ghost, enabled = !saving)
        GlButton(
          text = "Save changes",
          loading = saving,
          modifier = Modifier.weight(1f),
          onClick = {
            if (title.isBlank()) {
              titleError = true
            } else {
              saving = true
              error = null
              onSave(title, description.text) { result ->
                saving = false
                if (result == null) onDismiss() else error = result
              }
            }
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditMergeRequestDialog(
  mr: GitLabMergeRequest,
  context: MarkdownContext,
  onDismiss: () -> Unit,
  onSave: (String, String, (String?) -> Unit) -> Unit,
) {
  val c = Gl.colors
  var title by rememberSaveable(mr.id) { mutableStateOf(mr.title) }
  var description by rememberSaveable(mr.id, stateSaver = TextFieldValue.Saver) {
    mutableStateOf(TextFieldValue(mr.description.orEmpty()))
  }
  var saving by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  var titleError by remember { mutableStateOf(false) }
  ModalBottomSheet(
    onDismissRequest = { if (!saving) onDismiss() },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !saving }),
    containerColor = c.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = GlSpace.margin, vertical = GlSpace.tight),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Edit merge request", style = Gl.type.title, color = c.textPrimary, modifier = Modifier.semantics { heading() })
      OutlinedTextField(
        value = title,
        onValueChange = { title = it; titleError = false },
        label = { Text("Title") },
        isError = titleError,
        supportingText = if (titleError) ({ Text("Enter a title") }) else null,
        singleLine = true,
        enabled = !saving,
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth().testTag("edit_mr_title"),
      )
      MarkdownEditor(
        value = description,
        onValueChange = { description = it },
        label = "Description",
        minLines = 4,
        maxLines = 10,
        enabled = !saving,
        previewContext = context,
      )
      error?.let { InlineError(it) }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GlButton(text = "Cancel", onClick = onDismiss, kind = GlButtonKind.Ghost, enabled = !saving)
        GlButton(
          text = "Save changes",
          loading = saving,
          modifier = Modifier.weight(1f),
          onClick = {
            if (title.isBlank()) {
              titleError = true
            } else {
              saving = true
              error = null
              onSave(title.trim(), description.text) { result ->
                saving = false
                if (result == null) onDismiss() else error = result
              }
            }
          },
        )
      }
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Merge request detail
// ---------------------------------------------------------------------------------------------

/** Pages a merge request opens over itself; back returns to the overview. */
private enum class MrPage { OVERVIEW, FILES, COMMITS, PIPELINES }

/**
 * A merge request laid out like a GitHub Mobile pull request: header with state and branches, the
 * description (collapsed when long), then Changes, Status and Conversation sections. Files,
 * commits and pipelines open as full pages inside the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergeRequestDetailScreen(
  state: MergeRequestDetailState,
  labels: Map<String, GitLabLabel>,
  canWrite: Boolean,
  onLink: (String) -> Boolean,
  onRetry: () -> Unit,
  onMerge: (MergeOptions) -> Unit,
  onSetClosed: (Boolean) -> Unit,
  onComment: (String, (String?) -> Unit) -> Unit,
  onOpenPipeline: (GitLabPipeline) -> Unit,
  onOpenCommit: (String) -> Unit,
  onOpenUser: (GitLabUser) -> Unit,
  onOpenInBrowser: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  /** The signed-in user, to tell whether they already approved. */
  currentUsername: String? = null,
  currentUserId: Long = 0L,
  onSetApproved: (Boolean) -> Unit = {},
  onReply: (discussionId: String, body: String, onResult: (String?) -> Unit) -> Unit = { _, _, _ -> },
  onSetResolved: (discussionId: String, resolved: Boolean) -> Unit = { _, _ -> },
  onCancelAutoMerge: () -> Unit = {},
  onMarkReady: () -> Unit = {},
  onRebase: () -> Unit = {},
  /** Starts a thread on a diff line; the callback gets null on success or the error message. */
  onCommentOnLine: (anchor: DiffLineAnchor, body: String, onResult: (String?) -> Unit) -> Unit = { _, _, _ -> },
  showBack: Boolean = true,
  drafts: Map<String, String> = emptyMap(),
  onDraftChange: (String, String) -> Unit = { _, _ -> },
  onClearDraft: ((String) -> Unit)? = null,
  onToggleReaction: ((String) -> Unit)? = null,
  onToggleNoteReaction: ((Long, String) -> Unit)? = null,
  projectMembers: Loadable<List<GitLabUser>> = emptyFeed(),
  projectMilestones: Loadable<List<GitLabMilestone>> = emptyFeed(),
  onLoadTriageData: () -> Unit = {},
  onUpdate: (GitLabMergeRequestUpdate, (String?) -> Unit) -> Unit = { _, _ -> },
) {
  val mr = state.mergeRequest.data
  var page by rememberSaveable { mutableStateOf(MrPage.OVERVIEW) }
  var editing by rememberSaveable { mutableStateOf(false) }
  var confirmMerge by rememberSaveable { mutableStateOf(false) }
  var confirmClose by rememberSaveable { mutableStateOf(false) }
  var composing by rememberSaveable { mutableStateOf(false) }
  var replyingTo by rememberSaveable { mutableStateOf<String?>(null) }
  var showInfo by rememberSaveable { mutableStateOf(false) }
  var triageTarget by rememberSaveable { mutableStateOf<TriageTarget?>(null) }
  LaunchedEffect(showInfo, triageTarget, canWrite) {
    if (canWrite && (showInfo || triageTarget != null)) onLoadTriageData()
  }
  val context = remember(mr?.webUrl, onLink) {
    MarkdownContext(webBase = mr?.webUrl?.substringBefore("/-/")?.takeIf { it.isNotBlank() }, rawBase = null, onLink = onLink)
  }
  BackHandler(enabled = page != MrPage.OVERVIEW) { page = MrPage.OVERVIEW }
  val reference = mr?.let { reference(it.references?.full, it.webUrl, "!", it.iid) } ?: "!${state.iid}"

  when (page) {
    MrPage.OVERVIEW -> MergeRequestOverview(
      state = state,
      reference = reference,
      labels = labels,
      context = context,
      canWrite = canWrite,
      onRetry = onRetry,
      onRequestMerge = { confirmMerge = true },
      onRequestClose = { confirmClose = true },
      onSetClosed = onSetClosed,
      onEdit = { editing = true },
      onOpenPage = { page = it },
      onOpenPipeline = onOpenPipeline,
      onOpenUser = onOpenUser,
      onOpenInBrowser = onOpenInBrowser,
      onComment = { composing = true },
      onInfo = { showInfo = true },
      onBack = onBack,
      modifier = modifier,
      currentUsername = currentUsername,
      currentUserId = currentUserId,
      onSetApproved = onSetApproved,
      onReply = { replyingTo = it },
      onSetResolved = onSetResolved,
      onCancelAutoMerge = onCancelAutoMerge,
      onMarkReady = onMarkReady,
      onRebase = onRebase,
      showBack = showBack,
      onToggleReaction = onToggleReaction,
      onToggleNoteReaction = onToggleNoteReaction,
    )
    MrPage.FILES -> FilesChangedPage(
      state, reference, onRetry, onOpenInBrowser = onOpenInBrowser, onBack = { page = MrPage.OVERVIEW }, modifier = modifier,
      // Comments are anchored to the version in diff_refs, which only the full merge request has.
      canComment = canWrite && mr?.diffRefs != null,
      previewContext = context,
      onCommentOnLine = onCommentOnLine,
      drafts = drafts,
      onDraftChange = onDraftChange,
      onClearDraft = onClearDraft,
    )
    MrPage.COMMITS -> SubPage(title = "Commits", overline = reference, onBack = { page = MrPage.OVERVIEW }, modifier = modifier) {
      loadableList(
        feed = state.commits,
        key = "commits",
        loadingLabel = "Loading commits",
        emptyTitle = "No commits",
        emptyBody = "This merge request has no commits yet.",
        onRetry = onRetry,
      ) { commits ->
        items(commits, key = { it.id }) { commit -> DetailCommitRow(commit, onClick = { onOpenCommit(commit.id) }) }
      }
    }
    MrPage.PIPELINES -> SubPage(title = "Pipelines", overline = reference, onBack = { page = MrPage.OVERVIEW }, modifier = modifier) {
      loadableList(
        feed = state.pipelines,
        key = "pipelines",
        loadingLabel = "Loading pipelines",
        emptyTitle = "No pipelines",
        emptyBody = "Pipelines that ran for this merge request appear here.",
        onRetry = onRetry,
      ) { pipelines ->
        items(pipelines, key = { it.id }) { pipeline ->
          PipelineCard(
            pipeline = pipeline,
            onRetry = null,
            onClick = { onOpenPipeline(pipeline) },
            modifier = Modifier.padding(horizontal = GlSpace.margin, vertical = 6.dp),
          )
        }
      }
    }
  }

  if (editing && mr != null) {
    EditMergeRequestDialog(
      mr = mr,
      context = context,
      onDismiss = { editing = false },
      onSave = { title, description, done ->
        onUpdate(GitLabMergeRequestUpdate(title = title, description = description), done)
      },
    )
  }
  if (confirmMerge && mr != null) {
    MergeDialog(
      mr = mr,
      onConfirm = { options ->
        confirmMerge = false
        onMerge(options)
      },
      onDismiss = { confirmMerge = false },
    )
  }
  if (confirmClose && mr != null) {
    AlertDialog(
      onDismissRequest = { confirmClose = false },
      containerColor = Gl.colors.surface,
      title = { Text("Close merge request !${mr.iid}?", style = Gl.type.title, color = Gl.colors.textPrimary) },
      text = {
        Text(
          "This closes !${mr.iid} without merging. You can reopen it later.",
          style = Gl.type.bodySmall,
          color = Gl.colors.textSecondary,
        )
      },
      confirmButton = {
        GlButton(
          text = "Close merge request",
          kind = GlButtonKind.Danger,
          onClick = {
            confirmClose = false
            onSetClosed(true)
          },
          modifier = Modifier.testTag("confirm_close_mr"),
        )
      },
      dismissButton = {
        GlButton(text = "Cancel", onClick = { confirmClose = false }, kind = GlButtonKind.Ghost)
      },
    )
  }
  if (composing) {
    val draftKey = "mr:${state.projectId}:${state.iid}:comment"
    CommentSheet(
      posting = state.posting,
      previewContext = context,
      onDismiss = { composing = false },
      onSubmit = onComment,
      draftKey = draftKey,
      savedDraft = drafts[draftKey].orEmpty(),
      onDraftChange = { onDraftChange(draftKey, it) },
      onClearDraft = if (onClearDraft != null) ({ onClearDraft(draftKey) }) else null,
    )
  }
  replyingTo?.let { discussionId ->
    val draftKey = "mr:${state.projectId}:${state.iid}:reply:$discussionId"
    CommentSheet(
      posting = state.posting,
      previewContext = context,
      onDismiss = { replyingTo = null },
      onSubmit = { body, done -> onReply(discussionId, body, done) },
      title = "Reply",
      draftKey = draftKey,
      savedDraft = drafts[draftKey].orEmpty(),
      onDraftChange = { onDraftChange(draftKey, it) },
      onClearDraft = if (onClearDraft != null) ({ onClearDraft(draftKey) }) else null,
    )
  }
  if (showInfo && triageTarget == null && mr != null) {
    InfoSheet(title = "Details", onDismiss = { showInfo = false }) {
      MetaRow(
        label = "Assignees",
        actionLabel = if (canWrite) "Edit" else null,
        onAction = { triageTarget = TriageTarget.ASSIGNEES },
      ) {
        if (mr.assignees.isEmpty()) MetaValue("No one") else PeopleList(mr.assignees, onOpenUser)
      }
      MetaRow(
        label = "Reviewers",
        actionLabel = if (canWrite) "Edit" else null,
        onAction = { triageTarget = TriageTarget.REVIEWERS },
      ) {
        if (mr.reviewers.isEmpty()) MetaValue("None requested") else PeopleList(mr.reviewers, onOpenUser)
      }
      MetaRow(
        label = "Labels",
        actionLabel = if (canWrite) "Edit" else null,
        onAction = { triageTarget = TriageTarget.LABELS },
      ) {
        if (mr.labels.isEmpty()) MetaValue("None") else LabelRow(mr.labels, labels)
      }
      MetaRow(
        label = "Milestone",
        actionLabel = if (canWrite) "Edit" else null,
        onAction = { triageTarget = TriageTarget.MILESTONE },
      ) {
        MetaValue(mr.milestone?.title?.takeIf { it.isNotBlank() } ?: "None")
      }
      MetaRow("Branches") { MetaValue("${mr.sourceBranch} → ${mr.targetBranch}") }
      MetaRow("Opened") { MetaValue(listOf(mr.author.name.ifBlank { mr.author.username }, mr.createdAt).filter { it.isNotBlank() }.joinToString(" · ")) }
      if (mr.squash == true) MetaRow("Merge options") { MetaValue("Squash commits when merging") }
    }
  }
  if (triageTarget != null && mr != null) {
    when (triageTarget) {
      TriageTarget.ASSIGNEES -> MemberPickerDialog(
        title = "Assignees",
        members = projectMembers,
        selected = mr.assignees,
        onRetry = onLoadTriageData,
        onDismiss = { triageTarget = null },
        onSave = { ids, done -> onUpdate(GitLabMergeRequestUpdate(assigneeIds = ids), done) },
      )
      TriageTarget.REVIEWERS -> MemberPickerDialog(
        title = "Reviewers",
        members = projectMembers,
        selected = mr.reviewers,
        onRetry = onLoadTriageData,
        onDismiss = { triageTarget = null },
        onSave = { ids, done -> onUpdate(GitLabMergeRequestUpdate(reviewerIds = ids), done) },
      )
      TriageTarget.LABELS -> LabelPickerDialog(
        availableLabels = labels,
        currentLabels = mr.labels,
        onDismiss = { triageTarget = null },
        onSave = { add, remove, done -> onUpdate(GitLabMergeRequestUpdate(addLabels = add, removeLabels = remove), done) },
      )
      TriageTarget.MILESTONE -> MilestonePickerDialog(
        milestones = projectMilestones,
        current = mr.milestone,
        onRetry = onLoadTriageData,
        onDismiss = { triageTarget = null },
        onSave = { id, done -> onUpdate(GitLabMergeRequestUpdate(milestoneId = id), done) },
      )
      null -> Unit
    }
  }
}

// Header (including optional refresh error), changes, post, status header, status.
private const val MR_CONVERSATION_INDEX = 5

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MergeRequestOverview(
  state: MergeRequestDetailState,
  reference: String,
  labels: Map<String, GitLabLabel>,
  context: MarkdownContext,
  canWrite: Boolean,
  onRetry: () -> Unit,
  onRequestMerge: () -> Unit,
  onRequestClose: () -> Unit,
  onSetClosed: (Boolean) -> Unit,
  onEdit: () -> Unit,
  onOpenPage: (MrPage) -> Unit,
  onOpenPipeline: (GitLabPipeline) -> Unit,
  onOpenUser: (GitLabUser) -> Unit,
  onOpenInBrowser: (String) -> Unit,
  onComment: () -> Unit,
  onInfo: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier,
  currentUsername: String? = null,
  currentUserId: Long = 0L,
  onSetApproved: (Boolean) -> Unit = {},
  onReply: (discussionId: String) -> Unit = {},
  onSetResolved: (discussionId: String, resolved: Boolean) -> Unit = { _, _ -> },
  onCancelAutoMerge: () -> Unit = {},
  onMarkReady: () -> Unit = {},
  onRebase: () -> Unit = {},
  showBack: Boolean = true,
  onToggleReaction: ((String) -> Unit)? = null,
  onToggleNoteReaction: ((Long, String) -> Unit)? = null,
) {
  val c = Gl.colors
  val mr = state.mergeRequest.data
  val clipboard = LocalClipboardManager.current
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()
  var showAllActivity by rememberSaveable(state.projectId, state.iid) { mutableStateOf(false) }
  // The timeline falls back to flat notes while discussions are unavailable. GitLab.com
  // may hide both from guests, in which case the merge request still carries a count.
  val commentCount = remember(state.discussions, state.notes, state.discussionsTruncated, mr?.userNotesCount) {
    val visible = state.discussions.data.sumOf { d -> d.notes.count { !it.system } }
    val fallback = state.notes.data.count { !it.system }
    when {
      !state.discussions.loaded || state.discussions.error != null || state.discussionsTruncated ->
        maxOf(visible, fallback, mr?.userNotesCount ?: 0)
      visible == 0 -> fallback
      else -> visible
    }
  }
  val threads = remember(state.discussions.data, showAllActivity) {
    state.discussions.data.filter { d -> showAllActivity || d.notes.any { !it.system } }
  }
  val firstOpen = if (state.discussions.error != null) -1 else threads.indexOfFirst { thread ->
    !thread.individualNote && thread.notes.any { !it.system && it.resolvable && it.resolved != true }
  }
  val reducedMotion = Gl.reducedMotion
  fun jumpTo(index: Int) {
    scope.launch {
      if (reducedMotion) listState.scrollToItem(index) else listState.animateScrollToItem(index)
    }
  }
  val scrolledPastTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }

  Column(modifier = modifier.fillMaxSize().background(c.bg)) {
    val menu = buildList {
      if (canWrite && mr != null) {
        add(DetailMenuItem("Edit", onEdit, enabled = !state.busy))
        when (mr.state) {
          "opened" -> add(DetailMenuItem("Close merge request", onRequestClose, enabled = !state.busy))
          "closed" -> add(DetailMenuItem("Reopen merge request", { onSetClosed(false) }, enabled = !state.busy))
        }
      }
      mr?.webUrl?.takeIf { it.isNotBlank() }?.let { web ->
        add(DetailMenuItem("Open in browser", { onOpenInBrowser(web) }))
        add(DetailMenuItem("Copy link", { clipboard.setText(AnnotatedString(web)) }))
      }
    }
    GlTopBar(
      title = mr?.title ?: "Merge request",
      overline = reference,
      showTitle = scrolledPastTitle || mr == null,
      onBack = if (showBack) onBack else null,
    ) {
      DetailBarActions(webUrl = mr?.webUrl, title = mr?.title.orEmpty(), menu = menu)
    }
    if (scrolledPastTitle) GlDivider()
    when {
      mr == null && state.mergeRequest.error != null -> FullScreenState { ErrorState(state.mergeRequest.error, onRetry) }
      mr == null -> FullScreenState { LoadingState(label = "Loading merge request") }
      else -> {
        Box(Modifier.weight(1f).fillMaxWidth()) {
          LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
          ) {
            item(key = "header") {
              DetailHeader(reference = reference, title = mr.title) {
                DetailStatePill(mergeRequestStateStyle(mr.state, mr.isDraft))
                DetailRefPill(mr.sourceBranch)
                Icon(
                  Icons.AutoMirrored.Outlined.ArrowForward,
                  contentDescription = "into",
                  tint = c.textSecondary,
                  modifier = Modifier.size(18.dp).align(Alignment.CenterVertically),
                )
                DetailRefPill(mr.targetBranch)
                if (state.busy) BusyDot()
              }
              if (state.mergeRequest.error != null) {
                InlineError(state.mergeRequest.error, Modifier.padding(horizontal = GlSpace.margin, vertical = 4.dp), onRetry = onRetry)
              }
            }
            item(key = "changes") {
              Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                FlowRow(
                  modifier = Modifier.fillMaxWidth().padding(start = GlSpace.margin, end = 4.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    "Changes", color = c.textPrimary, style = Gl.type.sectionTitle,
                    modifier = Modifier.align(Alignment.CenterVertically).semantics { heading() },
                  )
                  GlButton(
                    plural(commentCount, "comment", "comments"),
                    onClick = { jumpTo(MR_CONVERSATION_INDEX) },
                    kind = GlButtonKind.Ghost,
                    icon = Icons.Outlined.ChatBubbleOutline,
                  )
                }
                ChangesRows(state, onOpenPage)
                if (firstOpen >= 0) {
                  // Timeline header and top rail are the two items before the filtered threads.
                  DetailRow(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    iconTint = c.warning,
                    title = "First unresolved thread",
                    onClick = { jumpTo(MR_CONVERSATION_INDEX + 2 + firstOpen) },
                  ) { Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.textSecondary) }
                }
              }
            }
            item(key = "post") {
              AuthorPost(
                author = mr.author,
                age = mr.createdAt,
                body = mr.description,
                context = context,
                onOpenUser = onOpenUser,
                collapsible = true,
              ) {
                ReactionRow(
                  reactions = summarizeReactions(
                    awards = state.awardEmojis,
                    currentUsername = currentUsername,
                    currentUserId = currentUserId,
                    fallbackUpvotes = mr.upvotes,
                    fallbackDownvotes = mr.downvotes,
                    awardsLoaded = state.awardEmojisLoaded,
                  ),
                  busyKeys = state.togglingReactions,
                  keyPrefix = "mr",
                  canReact = canWrite,
                  onToggle = onToggleReaction,
                )
              }
            }

            item(key = "status-header") { DetailSectionHeader("Status") }
            item(key = "status") {
              StatusRows(
                mr = mr,
                state = state,
                canWrite = canWrite,
                onRequestMerge = onRequestMerge,
                onRequestClose = onRequestClose,
                onSetClosed = onSetClosed,
                onOpenPipeline = onOpenPipeline,
                onOpenUser = onOpenUser,
                currentUsername = currentUsername,
                onSetApproved = onSetApproved,
                onCancelAutoMerge = onCancelAutoMerge,
                onMarkReady = onMarkReady,
                onRebase = onRebase,
              )
            }

            item(key = "timeline-header") {
              DetailSectionHeader("Conversation · $commentCount")
              FlowRow(Modifier.fillMaxWidth().padding(horizontal = GlSpace.margin), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlButton("Comments", { showAllActivity = false }, kind = if (!showAllActivity) GlButtonKind.Secondary else GlButtonKind.Ghost)
                GlButton("All activity", { showAllActivity = true }, kind = if (showAllActivity) GlButtonKind.Secondary else GlButtonKind.Ghost)
              }
            }
            if (threads.isEmpty() || state.discussions.error != null) {
              timeline(
                notes = state.notes.copy(data = if (showAllActivity) state.notes.data else state.notes.data.filterNot { it.system }),
                labels = labels,
                opener = mr.author,
                context = context,
                onOpenUser = onOpenUser,
                onRetry = onRetry,
                guest = !canWrite,
                noteAwardEmojis = state.noteAwardEmojis,
                togglingReactions = state.togglingReactions,
                currentUsername = currentUsername,
                currentUserId = currentUserId,
                canReact = canWrite,
                onToggleNoteReaction = onToggleNoteReaction,
              )
            } else {
              item(key = "rail-top") { RailGap() }
              items(threads, key = { "discussion-${it.id}" }) { discussion ->
                val visibleNotes = discussion.notes.filter { showAllActivity || !it.system }
                val positioned = discussion.notes.firstOrNull { it.position != null }
                if (positioned != null) {
                  DiscussionDiffPreview(positioned.position!!, state.discussionDiffs[discussion.id], earlierVersion = mr.sha != null && positioned.position.headSha != mr.sha, onOpen = { onOpenInBrowser("${mr.webUrl}#note_${positioned.id}") })
                }
                Column(Modifier.fillMaxWidth().then(if (visibleNotes.size > 1) Modifier.padding(start = 12.dp).border(width = 1.dp, color = c.border) else Modifier)) {
                  visibleNotes.forEachIndexed { index, note ->
                    if (note.system) SystemEvent(note, labels) else CommentPost(
                      note = note,
                      isOpener = note.author.id != 0L && note.author.id == mr.author.id,
                      context = context,
                      onOpenUser = onOpenUser,
                      isReply = index > 0,
                      noteAwards = state.noteAwardEmojis[note.id].orEmpty(),
                      togglingReactions = state.togglingReactions,
                      currentUsername = currentUsername,
                      currentUserId = currentUserId,
                      canReact = canWrite,
                      onToggleReaction = if (onToggleNoteReaction != null) ({ emoji -> onToggleNoteReaction(note.id, emoji) }) else null,
                    )
                  }
                  if (discussion.notes.any { !it.system }) {
                    ThreadActions(
                      discussion = discussion,
                      canWrite = canWrite,
                      resolving = discussion.id in state.resolvingThreads,
                      onReply = { onReply(discussion.id) },
                      onSetResolved = { onSetResolved(discussion.id, it) },
                    )
                  }
                }
                RailGap()
              }
              if (state.discussionsTruncated) {
                item(key = "discussions-truncated") {
                  val shown = state.discussions.data.size
                  val total = state.discussionsTotalCount
                  val message = if (total != null && total > shown) {
                    "Showing the first $shown of $total discussion threads."
                  } else {
                    "Showing the first $shown discussion threads."
                  }
                  TruncationNotice(
                    message = message,
                    modifier = Modifier.padding(horizontal = GlSpace.margin, vertical = GlSpace.tight),
                    onOpenInBrowser = mr.webUrl.takeIf { it.isNotBlank() }?.let { web -> { onOpenInBrowser(web) } },
                  )
                }
              }
            }
          }
        }
        GlDivider()
        Row(Modifier.fillMaxWidth().background(c.surface).navigationBarsPadding().testTag("mr_comment_footer").padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (canWrite) GlButton("Comment", onClick = onComment, kind = GlButtonKind.Secondary, icon = Icons.Outlined.ChatBubbleOutline, modifier = Modifier.weight(1f))
          GlButton("Details", onClick = onInfo, kind = GlButtonKind.Secondary, icon = Icons.Outlined.Info, modifier = Modifier.then(if (!canWrite) Modifier.weight(1f) else Modifier))
        }
      }
    }
  }
}

/** "534 files changed +12,881 −6,776", commits and pipelines; each opens its own page. */
@Composable
private fun ChangeCard(
  icon: ImageVector,
  title: String,
  action: String,
  onClick: () -> Unit,
  modifier: Modifier,
  detail: @Composable () -> Unit,
) {
  val c = Gl.colors
  val shape = RoundedCornerShape(14.dp)
  Column(
    modifier = modifier.clip(shape).background(c.surface2).border(1.dp, c.border, shape)
      .pressable(onClick = onClick, onClickLabel = action)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
      Text(title, style = Gl.type.label, color = c.textPrimary)
    }
    Box(Modifier.heightIn(min = 22.dp), contentAlignment = Alignment.CenterStart) { detail() }
  }
}

@Composable
private fun ChangesRows(state: MergeRequestDetailState, onOpenPage: (MrPage) -> Unit) {
  val c = Gl.colors
  val diffs = state.diffs
  val commits = state.commits
  val partial = state.diffsTruncated || remember(diffs.data) { diffs.data.any { it.collapsed || it.tooLarge } }
  val stats = remember(diffs.data) { diffStats(diffs.data) }
  val fileCount = state.diffsTotalCount?.takeIf { it >= diffs.data.size }
  val files: @Composable (Modifier) -> Unit = { modifier ->
    ChangeCard(
      icon = Icons.Outlined.Difference,
      title = when {
        diffs.loaded && diffs.error == null && !state.diffsTruncated -> plural(diffs.data.size, "file changed", "files changed")
        fileCount != null -> plural(fileCount, "file changed", "files changed")
        state.mergeRequest.data?.changesCount == "1" -> "1 file changed"
        !state.mergeRequest.data?.changesCount.isNullOrBlank() -> "${state.mergeRequest.data?.changesCount} files changed"
        else -> "Files changed"
      },
      onClick = { onOpenPage(MrPage.FILES) },
      action = "Show changed files",
      modifier = modifier,
    ) {
      when {
        diffs.initialLoading -> SmallSpinner()
        diffs.error != null -> Text("Changes unavailable", style = Gl.type.meta, color = c.danger)
        partial -> Text("Partial diff", style = Gl.type.meta, color = c.warning)
        diffs.loaded -> DiffCounts(stats.added, stats.removed)
        else -> Text("View diff", style = Gl.type.meta, color = c.textSecondary)
      }
    }
  }
  val history: @Composable (Modifier) -> Unit = { modifier ->
    ChangeCard(
      icon = Icons.Outlined.Commit,
      title = if (commits.loaded && commits.error == null) plural(commits.data.size, "commit", "commits") else "Commits",
      onClick = { onOpenPage(MrPage.COMMITS) },
      action = "Show commits",
      modifier = modifier,
    ) {
      val head = commits.data.firstOrNull()
      when {
        commits.initialLoading -> SmallSpinner()
        commits.error != null -> Text("History unavailable", style = Gl.type.meta, color = c.danger)
        head != null -> Text(head.shortId.ifBlank { head.id.take(8) }, style = Gl.type.mono, color = c.textSecondary)
        else -> Text("View history", style = Gl.type.meta, color = c.textSecondary)
      }
    }
  }
  Column {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = GlSpace.margin, vertical = 4.dp)) {
      if (maxWidth / LocalDensity.current.fontScale < 304.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          files(Modifier.fillMaxWidth())
          history(Modifier.fillMaxWidth())
        }
      } else {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          files(Modifier.weight(1f).fillMaxHeight())
          history(Modifier.weight(1f).fillMaxHeight())
        }
      }
    }
    val pipelines = state.pipelines
    if (pipelines.data.isNotEmpty() || pipelines.initialLoading) {
      GlDivider()
      DetailRow(
        icon = Icons.Outlined.PlayCircleOutline,
        title = if (pipelines.loaded) plural(pipelines.data.size, "pipeline", "pipelines") else "Pipelines",
        onClick = { onOpenPage(MrPage.PIPELINES) },
        onClickLabel = "Show pipelines",
      ) {
        if (pipelines.initialLoading) SmallSpinner()
        else pipelines.data.firstOrNull()?.let { PipelineStatusBadge(it.status) }
      }
    }
  }
}

@Composable
private fun StatusRows(
  mr: GitLabMergeRequest,
  state: MergeRequestDetailState,
  canWrite: Boolean,
  onRequestMerge: () -> Unit,
  onRequestClose: () -> Unit,
  onSetClosed: (Boolean) -> Unit,
  onOpenPipeline: (GitLabPipeline) -> Unit,
  onOpenUser: (GitLabUser) -> Unit,
  currentUsername: String? = null,
  onSetApproved: (Boolean) -> Unit = {},
  onCancelAutoMerge: () -> Unit = {},
  onMarkReady: () -> Unit = {},
  onRebase: () -> Unit = {},
) {
  val c = Gl.colors
  var reviewsOpen by rememberSaveable { mutableStateOf(false) }
  val approvals = state.approvals.data
  val approvers = approvals?.approvedBy?.map { it.user }.orEmpty()
  Column {
    val reviewSummary = when {
      approvers.isNotEmpty() -> "Approved by ${approvers.joinToString { it.name.ifBlank { it.username } }}"
      state.approvals.initialLoading -> "Checking approvals…"
      (approvals?.approvalsLeft ?: 0) > 0 -> plural(approvals!!.approvalsLeft!!, "approval required", "approvals required")
      mr.reviewers.isNotEmpty() -> plural(mr.reviewers.size, "reviewer", "reviewers")
      else -> "None requested"
    }
    DetailRow(
      icon = Icons.Outlined.Person,
      title = "Reviews · $reviewSummary",
      onClick = { reviewsOpen = !reviewsOpen },
      onClickLabel = if (reviewsOpen) "Hide reviewers" else "Show reviewers",
    ) {
      Icon(if (reviewsOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = c.textSecondary)
    }
    if (reviewsOpen) {
      Column(Modifier.fillMaxWidth().background(c.bg).padding(start = 56.dp, end = GlSpace.margin, bottom = 12.dp)) {
        MetaRowCompact("Reviewers") { if (mr.reviewers.isEmpty()) MetaValue("None requested") else PeopleList(mr.reviewers, onOpenUser) }
        MetaRowCompact("Approved by") { if (approvers.isEmpty()) MetaValue("No one yet") else PeopleList(approvers, onOpenUser) }
      }
    }
    // Approvals load separately; the button waits for them so it never offers the wrong action.
    if (canWrite && mr.state == "opened" && state.approvals.loaded && state.approvals.data != null) {
      val approvedByMe = currentUsername != null && approvers.any { it.username.equals(currentUsername, ignoreCase = true) }
      Row(Modifier.fillMaxWidth().background(c.bg).padding(start = 56.dp, end = GlSpace.margin, bottom = 12.dp)) {
        GlButton(
          text = if (approvedByMe) "Revoke approval" else "Approve",
          onClick = { onSetApproved(!approvedByMe) },
          kind = GlButtonKind.Secondary,
          icon = if (approvedByMe) Icons.Outlined.Close else Icons.Outlined.Check,
          loading = state.busy,
          modifier = Modifier.testTag(if (approvedByMe) "revoke_approval" else "approve"),
        )
      }
    }
    mr.headPipeline?.let { pipeline ->
      GlDivider()
      val style = pipelineStatusStyle(pipeline.status)
      DetailRow(
        icon = style.icon,
        iconTint = toneColors(style.tone).first,
        title = "Pipeline #${pipeline.id} ${style.label.lowercase(Locale.ROOT)}",
        subtitle = listOfNotNull(pipeline.ref.takeIf { it.isNotBlank() }, pipeline.sha.take(8).takeIf { it.isNotBlank() }).joinToString(" · "),
        onClick = { onOpenPipeline(pipeline) },
        onClickLabel = "Open pipeline",
      ) {
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.textTertiary)
      }
    }
    GlDivider()
    when (mr.state) {
      "opened" -> {
        // Never say "Ready to merge" from list data: wait for the fresh merge request (its
        // detailed_merge_status and head pipeline) and the approvals before offering to merge.
        val checking = mergeStatusPending(state)
        // GitLab's merge status can lag behind approvals; required approvals always block.
        val approvalsMissing = (state.approvals.data?.approvalsLeft ?: 0) > 0
        val autoMerge = mr.mergeWhenPipelineSucceeds == true
        val (headline, detail, tone) = when {
          checking -> Triple("Checking merge status…", null, Tone.Neutral)
          autoMerge -> Triple("Set to auto-merge", "Merges into ${mr.targetBranch} when the pipeline succeeds.", Tone.Info)
          approvalsMissing -> Triple("Approval required", "This merge request needs approval before merging.", Tone.Warning)
          else -> mergeReadiness(mr)
        }
        val (fg, _) = toneColors(tone)
        DetailRow(
          icon = when (tone) {
            Tone.Success -> Icons.Outlined.CheckCircle
            Tone.Danger -> Icons.Outlined.ErrorOutline
            Tone.Warning, Tone.Info -> Icons.Outlined.Schedule
            else -> Icons.Outlined.RadioButtonUnchecked
          },
          iconTint = fg,
          title = headline,
          subtitle = detail,
        )
        if (canWrite) {
          val conflicts = mr.hasConflicts == true || mr.detailedMergeStatus == "conflict"
          val blockedReason = when {
            conflicts -> "Resolve conflicts first"
            mr.isDraft -> "Drafts can't be merged. Mark it as ready first."
            mr.detailedMergeStatus == "need_rebase" -> "Rebase onto ${mr.targetBranch} first."
            else -> null
          }
          Column(Modifier.fillMaxWidth().background(c.bg).padding(start = GlSpace.margin, end = GlSpace.margin, bottom = GlSpace.margin)) {
            if (autoMerge) {
              GlButton(
                text = "Cancel auto-merge",
                onClick = onCancelAutoMerge,
                kind = GlButtonKind.Secondary,
                loading = state.busy,
                modifier = Modifier.fillMaxWidth().testTag("cancel_auto_merge"),
              )
              return@Column
            }
            MergeSplitButton(
              enabled = !checking && !approvalsMissing && blockedReason == null && !state.busy,
              loading = state.busy,
              onMerge = onRequestMerge,
              onClose = onRequestClose,
            )
            if (blockedReason != null) {
              Spacer(Modifier.height(6.dp))
              Text(blockedReason, style = Gl.type.meta, color = c.textSecondary)
            }
            // The fixes GitLab offers for these blocks, so they don't need the website.
            if (mr.isDraft || mr.detailedMergeStatus == "need_rebase") {
              Spacer(Modifier.height(GlSpace.tight))
              Row(horizontalArrangement = Arrangement.spacedBy(GlSpace.tight)) {
                if (mr.isDraft) {
                  GlButton(
                    text = "Mark as ready",
                    onClick = onMarkReady,
                    kind = GlButtonKind.Secondary,
                    loading = state.busy,
                    modifier = Modifier.testTag("mark_ready"),
                  )
                }
                if (mr.detailedMergeStatus == "need_rebase") {
                  GlButton(
                    text = "Rebase",
                    onClick = onRebase,
                    kind = GlButtonKind.Secondary,
                    loading = state.busy,
                    modifier = Modifier.testTag("rebase"),
                  )
                }
              }
            }
          }
        }
      }
      "merged" -> {
        val by = (mr.mergedBy ?: mr.mergeUser)?.let { it.name.ifBlank { it.username } }
        DetailRow(
          icon = Icons.Outlined.CallMerge,
          iconTint = c.merged,
          title = "Merged",
          subtitle = listOfNotNull(by?.let { "by $it" }, mr.mergedAt).joinToString(" · ").ifBlank { null },
        )
      }
      "closed" -> {
        val by = mr.closedBy?.let { it.name.ifBlank { it.username } }
        DetailRow(
          icon = Icons.Outlined.Close,
          iconTint = c.danger,
          title = "Closed without merging",
          subtitle = listOfNotNull(by?.let { "by $it" }, mr.closedAt).joinToString(" · ").ifBlank { null },
        )
        if (canWrite) {
          GlButton(
            text = "Reopen merge request",
            onClick = { onSetClosed(false) },
            kind = GlButtonKind.Secondary,
            loading = state.busy,
            modifier = Modifier.fillMaxWidth().background(c.bg).padding(start = GlSpace.margin, end = GlSpace.margin, bottom = GlSpace.margin),
          )
        }
      }
    }
  }
}

/**
 * Whether the merge decision can't be shown yet: the merge request itself (detailed_merge_status,
 * head pipeline) is still being fetched, or its approvals are.
 */
internal fun mergeStatusPending(state: MergeRequestDetailState): Boolean =
  state.mergeRequest.loading || state.approvals.loading

/** Headline, explanation and tone for an open merge request, from detailed_merge_status. */
private fun mergeReadiness(mr: GitLabMergeRequest): Triple<String, String?, Tone> {
  if (mr.isDraft) return Triple("Draft", "Mark it as ready before merging.", Tone.Neutral)
  return when (mr.detailedMergeStatus ?: mr.mergeStatus) {
    "mergeable", "can_be_merged" -> Triple("Ready to merge", "Merging can be performed automatically", Tone.Success)
    "conflict", "broken_status", "cannot_be_merged" -> Triple("Merge conflicts", "Resolve the conflicts on GitLab before merging.", Tone.Danger)
    "ci_must_pass", "ci_still_running" -> Triple("Waiting for the pipeline", "The pipeline must succeed before merging.", Tone.Warning)
    "discussions_not_resolved" -> Triple("Unresolved threads", "Resolve every thread before merging.", Tone.Warning)
    "not_approved" -> Triple("Approval required", "This merge request needs approval before merging.", Tone.Warning)
    "checking", "unchecked", "preparing" -> Triple("Checking mergeability", "GitLab is checking whether this can be merged.", Tone.Neutral)
    "need_rebase" -> Triple("Rebase required", "The source branch is behind the target branch.", Tone.Warning)
    "blocked_status" -> Triple("Blocked", "Another merge request must be merged first.", Tone.Warning)
    null -> Triple("Mergeability unknown", null, Tone.Neutral)
    else -> Triple((mr.detailedMergeStatus ?: "").replace('_', ' ').replaceFirstChar { it.uppercase() }, null, Tone.Neutral)
  }
}

/** Green MERGE button with a caret for the other ways to finish a merge request. */
@Composable
private fun MergeSplitButton(enabled: Boolean, loading: Boolean, onMerge: () -> Unit, onClose: () -> Unit) {
  val c = Gl.colors
  var menu by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(GlRadius.chip)
  val bg = if (enabled) c.successSolid else c.surface3
  val fg = if (enabled) Color.White else c.textTertiary
  Row(
    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(shape).background(bg),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 52.dp)
        .pressable(onClick = onMerge, enabled = enabled && !loading, scaleOnPress = false)
        .testTag("merge_button"),
      contentAlignment = Alignment.Center,
    ) {
      if (loading) {
        androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = fg)
      } else {
        Text("Merge", style = Gl.type.label.copy(fontWeight = FontWeight.SemiBold), color = fg)
      }
    }
    Box(Modifier.width(1.dp).fillMaxHeight().background(Color.Black.copy(alpha = 0.2f)))
    Box {
      Box(
        modifier = Modifier
          .size(width = 60.dp, height = 52.dp)
          .pressable(onClick = { menu = true }, enabled = !loading, scaleOnPress = false, onClickLabel = "More merge options"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "More merge options", tint = fg)
      }
      DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface2) {
        DropdownMenuItem(
          text = { Text("Merge", style = Gl.type.body, color = if (enabled) c.textPrimary else c.textTertiary) },
          enabled = enabled,
          onClick = { menu = false; onMerge() },
        )
        DropdownMenuItem(
          text = { Text("Close merge request", style = Gl.type.body, color = c.danger) },
          onClick = { menu = false; onClose() },
        )
      }
    }
  }
}

@Composable
private fun MergeButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .heightIn(min = GlSpace.touch)
      .clip(RoundedCornerShape(GlRadius.control))
      .background(Gl.colors.successSolid)
      .pressable(onClick = onClick)
      .padding(horizontal = 18.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(label, style = Gl.type.label, color = Color.White)
  }
}

/** Every changed file with sticky headers, a gutter and red/green lines. */
@Composable
private fun FilesChangedPage(
  state: MergeRequestDetailState, reference: String, onRetry: () -> Unit, onOpenInBrowser: (String) -> Unit, onBack: () -> Unit, modifier: Modifier,
  canComment: Boolean = false,
  previewContext: MarkdownContext? = null,
  onCommentOnLine: (DiffLineAnchor, String, (String?) -> Unit) -> Unit = { _, _, _ -> },
  drafts: Map<String, String> = emptyMap(),
  onDraftChange: (String, String) -> Unit = { _, _ -> },
  onClearDraft: ((String) -> Unit)? = null,
) {
  val c = Gl.colors
  val diffs = state.diffs
  var commentingOn by remember(diffs.data) { mutableStateOf<Pair<Int, DiffLine>?>(null) }
  val headSha = state.mergeRequest.data?.diffRefs?.headSha
  val commented = remember(state.discussions.data, headSha) { commentedLines(state.discussions.data, headSha) }
  val stats = remember(diffs.data) { diffStats(diffs.data) }
  val prepared = rememberPreparedDiffs(diffs.data)
  var collapsedPaths by rememberSaveable(state.projectId, state.iid, stateSaver = boundedStringSetSaver()) { mutableStateOf(emptySet<String>()) }
  var viewedPaths by rememberSaveable(state.projectId, state.iid, stateSaver = boundedStringSetSaver()) { mutableStateOf(emptySet<String>()) }
  var selectedPath by rememberSaveable(state.projectId, state.iid) { mutableStateOf<String?>(null) }
  val (options, changeOptions) = rememberDiffDisplayOptions()
  var showingOptions by rememberSaveable { mutableStateOf(false) }
  var pickingFile by rememberSaveable { mutableStateOf(false) }
  val scrollStates = remember(diffs.data) { mutableMapOf<Int, ScrollState>() }
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()
  fun path(index: Int) = diffs.data[index].newPath.ifBlank { diffs.data[index].oldPath }
  val collapsed = remember(diffs.data, collapsedPaths) {
    diffs.data.indices.filterTo(HashSet()) { path(it) in collapsedPaths }
  }
  val viewed = remember(diffs.data, viewedPaths) {
    diffs.data.indices.filterTo(HashSet()) { path(it) in viewedPaths }
  }
  val selectedFile = remember(diffs.data, selectedPath) {
    diffs.data.indices.firstOrNull { path(it) == selectedPath }
  }
  Column(modifier = modifier.fillMaxSize().background(c.bg)) {
    GlTopBar(
      title = "Files changed",
      subtitle = if (diffs.loaded) "+${grouped(stats.added)} −${grouped(stats.removed)} · ${plural(diffs.data.size, "file", "files")}" else null,
      onBack = onBack,
    ) {
      com.cboyxd.gitlab.ui.components.GlIconAction(Icons.Outlined.FolderOpen, "Choose changed file", onClick = { pickingFile = true }, enabled = diffs.data.isNotEmpty())
      com.cboyxd.gitlab.ui.components.GlIconAction(Icons.Outlined.Settings, "Code options", onClick = { showingOptions = true })
    }
    GlDivider()
    val error = diffs.error
    when {
      diffs.initialLoading -> FullScreenState { LoadingState(label = "Loading changes") }
      error != null && diffs.data.isEmpty() -> FullScreenState { ErrorState(error, onRetry) }
      diffs.data.isEmpty() -> FullScreenState {
        EmptyState(Icons.Outlined.Difference, "No changes available", "GitLab may still be preparing the changes for a new merge request. Refresh to check again.", actionLabel = "Refresh", onAction = onRetry)
      }
      else -> CompositionLocalProvider(LocalDiffScrollStates provides scrollStates, LocalDiffDisplayOptions provides options) {
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = GlSpace.group)) {
          if (error != null) item(key = "diff-error") { InlineError(error, onRetry = onRetry, modifier = Modifier.padding(16.dp)) }
          diffFileItems(
            diffs = diffs.data,
            parsed = prepared.parsed,
            prepared = prepared.texts,
            collapsed = collapsed,
            viewed = viewed,
            wrapLines = options.wrapLines,
            selectedFile = selectedFile,
            commented = commented,
            onLineClick = if (canComment) ({ file, line -> commentingOn = file to line }) else null,
            metrics = prepared.metrics,
            onToggleCollapsed = { i -> val key = path(i); collapsedPaths = if (key in collapsedPaths) collapsedPaths - key else collapsedPaths + key },
            onToggleViewed = { i ->
              val key = path(i)
              if (key in viewedPaths) {
                viewedPaths = viewedPaths - key
                collapsedPaths = collapsedPaths - key
              } else {
                viewedPaths = viewedPaths + key
                collapsedPaths = collapsedPaths + key
              }
            },
          )
          if (state.diffsTruncated) {
            item(key = "diffs-truncated") {
              val shown = diffs.data.size
              val total = state.diffsTotalCount
              val message = if (total != null && total > shown) {
                "Showing the first $shown of $total changed files."
              } else {
                "Showing the first $shown changed files."
              }
              TruncationNotice(
                message = message,
                modifier = Modifier.padding(horizontal = GlSpace.margin, vertical = GlSpace.tight),
                onOpenInBrowser = state.mergeRequest.data?.webUrl?.takeIf { it.isNotBlank() }?.let { url -> { onOpenInBrowser("$url/diffs") } },
              )
            }
          }
          item(key = "bottom") { Spacer(Modifier.navigationBarsPadding()) }
        }
      }
    }
  }
  commentingOn?.let { (file, line) ->
    val diff = diffs.data.getOrNull(file)
    val anchor = diff?.let { line.anchorIn(it) }
    if (diff != null && anchor != null && previewContext != null) {
      val draftKey = "mr:${state.projectId}:${state.iid}:diff:${anchor.oldPath}:${anchor.newPath}:${anchor.oldLine}:${anchor.newLine}"
      CommentSheet(
        posting = state.posting,
        previewContext = previewContext,
        onDismiss = { commentingOn = null },
        onSubmit = { body, done -> onCommentOnLine(anchor, body, done) },
        title = "Comment on line",
        quote = { DiffLineQuote(diff, line) },
        // GitLab applies suggestions to the new version, so removed lines can't have one.
        suggestion = line.newNo?.let { rawNewLine(diff.diff, it) },
        draftKey = draftKey,
        savedDraft = drafts[draftKey].orEmpty(),
        onDraftChange = { onDraftChange(draftKey, it) },
        onClearDraft = if (onClearDraft != null) ({ onClearDraft(draftKey) }) else null,
      )
    }
  }
  if (showingOptions) {
    DiffOptionsSheet(options, onChange = changeOptions, onDismiss = { showingOptions = false }) {
      Text("${viewed.size}/${diffs.data.size} files viewed", style = Gl.type.meta, color = c.textSecondary)
      GlButton("Choose file", onClick = { showingOptions = false; pickingFile = true }, kind = GlButtonKind.Ghost, modifier = Modifier.fillMaxWidth())
      val allCollapsed = collapsed.size == diffs.data.size
      GlButton(if (allCollapsed) "Expand all files" else "Collapse all files", onClick = {
        collapsedPaths = if (allCollapsed) emptySet() else diffs.data.indices.mapTo(HashSet()) { path(it) }
        showingOptions = false
      }, kind = GlButtonKind.Ghost, modifier = Modifier.fillMaxWidth())
      GlButton("Refresh changes", onClick = { showingOptions = false; onRetry() }, kind = GlButtonKind.Ghost, modifier = Modifier.fillMaxWidth())
      state.mergeRequest.data?.webUrl?.takeIf { it.isNotBlank() }?.let { url ->
        GlButton("Open in GitLab", onClick = { showingOptions = false; onOpenInBrowser("$url/diffs") }, kind = GlButtonKind.Ghost, modifier = Modifier.fillMaxWidth())
      }
    }
  }
  if (pickingFile) {
    var query by rememberSaveable { mutableStateOf("") }
    Dialog(onDismissRequest = { pickingFile = false }) {
      Surface(shape = MaterialTheme.shapes.large, color = c.surface) {
        Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Changed files", style = Gl.type.title, color = c.textPrimary)
          OutlinedTextField(query, onValueChange = { query = it }, label = { Text("Search files") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          GlButton("All ${diffs.data.size} files", onClick = {
            selectedPath = null
            pickingFile = false
            scope.launch { listState.scrollToItem(0) }
          }, kind = GlButtonKind.Ghost, modifier = Modifier.fillMaxWidth())
          val matching = diffs.data.indices.filter { path(it).contains(query, ignoreCase = true) }
          LazyColumn(Modifier.weight(1f, fill = false)) {
            if (matching.isEmpty()) item { Text("No matching files", style = Gl.type.meta, color = c.textSecondary) }
            items(matching, key = { it }) { index ->
              Column(Modifier.fillMaxWidth().clickable {
                selectedPath = path(index)
                collapsedPaths = collapsedPaths - path(index)
                pickingFile = false
                scope.launch { listState.scrollToItem(0) }
              }.padding(vertical = 12.dp)) {
                Text(path(index), style = Gl.type.mono, color = c.textPrimary)
                val fileStats = remember(diffs.data[index]) { diffStats(listOf(diffs.data[index])) }
                DiffCounts(fileStats.added, fileStats.removed)
              }
              GlDivider()
            }
          }
          GlButton("Cancel", onClick = { pickingFile = false }, kind = GlButtonKind.Ghost, modifier = Modifier.fillMaxWidth())
        }
      }
    }
  }
}

private fun boundedStringSetSaver(maxEntries: Int = 200, maxChars: Int = 16_384): Saver<Set<String>, ArrayList<String>> =
  Saver(
    save = { set ->
      if (set.size > maxEntries) ArrayList()
      else {
        var chars = 0
        for (s in set) {
          chars += s.length
          if (chars > maxChars) return@Saver ArrayList()
        }
        ArrayList(set)
      }
    },
    restore = { it.toSet() },
  )

@Composable
private fun SubPage(title: String, overline: String, onBack: () -> Unit, modifier: Modifier, content: LazyListScope.() -> Unit) {
  Column(modifier = modifier.fillMaxSize().background(Gl.colors.bg)) {
    GlTopBar(title = title, overline = overline, onBack = onBack)
    GlDivider()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = GlSpace.group), content = content)
  }
}

/** Commit in the GitHub manner: title and age on top, the author beneath. */
@Composable
internal fun DetailCommitRow(commit: GitLabCommit, onClick: () -> Unit) {
  val c = Gl.colors
  val author = commit.authorName.ifBlank { "Someone" }
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(role = Role.Button, onClickLabel = "Open commit", onClick = onClick)
      .padding(horizontal = GlSpace.margin, vertical = 12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        commit.title,
        style = Gl.type.rowTitle.copy(fontWeight = FontWeight.Medium),
        color = c.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Spacer(Modifier.width(12.dp))
      Text(shortAge(commit.createdAt), style = Gl.type.bodySmall, color = c.textSecondary)
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Avatar(null, author, 22.dp)
      Spacer(Modifier.width(8.dp))
      Text(
        text = androidx.compose.ui.text.buildAnnotatedString {
          pushStyle(androidx.compose.ui.text.SpanStyle(color = c.textPrimary, fontWeight = FontWeight.Medium))
          append(author)
          pop()
          append(" authored")
        },
        style = Gl.type.bodySmall,
        color = c.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Text(commit.shortId, style = Gl.type.monoSmall, color = c.textTertiary)
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

/** "group / project #12" from the API's full reference, or from the web URL when it is missing. */
private fun reference(full: String?, webUrl: String, sigil: String, iid: Long): String {
  val path = full?.substringBeforeLast(sigil)?.takeIf { it.isNotBlank() }
    ?: webUrl.substringAfter("://", "").substringAfter('/', "").substringBefore("/-/").takeIf { it.isNotBlank() }
  return if (path == null) "$sigil$iid" else path.replace("/", " / ") + " $sigil$iid"
}

/** Path above a big bold title, then a row of pills (state, branches). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailHeader(reference: String, title: String, pills: @Composable androidx.compose.foundation.layout.FlowRowScope.() -> Unit) {
  val c = Gl.colors
  Column(Modifier.fillMaxWidth().padding(start = GlSpace.margin, end = GlSpace.margin, top = 8.dp, bottom = 20.dp)) {
    Text(reference, style = Gl.type.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(10.dp))
    Text(
      title,
      style = Gl.type.headline,
      color = c.textPrimary,
      modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(14.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      content = pills,
    )
  }
}

/** The opening post: author with age, the Markdown body (optionally folded), then [footer]. */
@Composable
private fun AuthorPost(
  author: GitLabUser,
  age: String,
  body: String?,
  context: MarkdownContext,
  onOpenUser: (GitLabUser) -> Unit,
  collapsible: Boolean = false,
  footer: @Composable () -> Unit = {},
) {
  val c = Gl.colors
  Column(Modifier.fillMaxWidth().padding(bottom = GlSpace.margin)) {
    AuthorLine(author, age, badge = null, onOpenUser = onOpenUser)
    Box(Modifier.padding(horizontal = GlSpace.margin)) {
      if (body.isNullOrBlank()) {
        Text("No description provided.", style = Gl.type.body, color = c.textTertiary)
      } else if (collapsible && isLong(body)) {
        CollapsibleMarkdown(body, context)
      } else {
        MarkdownText(body, context = context)
      }
    }
    Column(Modifier.padding(horizontal = GlSpace.margin), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Spacer(Modifier.height(4.dp))
      footer()
    }
  }
}

private fun isLong(text: String) = text.length > 700 || text.count { it == '\n' } > 14

/** Long descriptions fold to a preview with a fade and a "Read more" pill. */
@Composable
private fun CollapsibleMarkdown(body: String, context: MarkdownContext) {
  val c = Gl.colors
  var expanded by rememberSaveable(body.hashCode()) { mutableStateOf(false) }
  if (expanded) {
    Column {
      MarkdownText(body, context = context)
      Spacer(Modifier.height(8.dp))
      ReadMorePill("Show less", Icons.Outlined.ExpandLess, Modifier.align(Alignment.CenterHorizontally)) { expanded = false }
    }
    return
  }
  Box {
    Box(Modifier.heightIn(max = 260.dp).clip(RoundedCornerShape(0.dp))) {
      MarkdownText(body, context = context)
    }
    Box(
      Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .height(96.dp)
        .background(Brush.verticalGradient(listOf(Color.Transparent, c.bg))),
    )
    ReadMorePill("Read more", Icons.Outlined.KeyboardArrowDown, Modifier.align(Alignment.BottomCenter)) { expanded = true }
  }
}

@Composable
private fun ReadMorePill(text: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
  val c = Gl.colors
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(50))
      .background(c.surface2)
      .border(1.dp, c.borderStrong, RoundedCornerShape(50))
      .pressable(onClick = onClick)
      .heightIn(min = 44.dp)
      .padding(horizontal = 20.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(text, style = Gl.type.label, color = c.textPrimary)
  }
}

/** Avatar, bold name, "· 3h", and an optional role badge ("Author"). */
@Composable
private fun AuthorLine(author: GitLabUser, age: String, badge: String?, onOpenUser: (GitLabUser) -> Unit, avatar: androidx.compose.ui.unit.Dp = 44.dp) {
  val c = Gl.colors
  val name = author.name.ifBlank { author.username }.ifBlank { "Someone" }
  val openable = author.username.isNotBlank() || author.id > 0
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .then(if (openable) Modifier.clickable(role = Role.Button, onClickLabel = "Open profile of $name") { onOpenUser(author) } else Modifier)
      .padding(horizontal = GlSpace.margin, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Avatar(author.avatarUrl, name, avatar)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          author.username.ifBlank { name },
          style = Gl.type.rowTitle.copy(fontWeight = FontWeight.SemiBold),
          color = c.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (age.isNotBlank()) {
          Text(" · ${shortAge(age)}", style = Gl.type.bodySmall, color = c.textSecondary, maxLines = 1)
        }
      }
      if (badge != null) {
        Spacer(Modifier.height(4.dp))
        RoleBadge(badge)
      }
    }
  }
}

@Composable
private fun RoleBadge(text: String) {
  val c = Gl.colors
  Text(
    text,
    style = Gl.type.badge,
    color = c.textSecondary,
    modifier = Modifier
      .clip(RoundedCornerShape(50))
      .background(c.surface2)
      .border(1.dp, c.border, RoundedCornerShape(50))
      .padding(horizontal = 10.dp, vertical = 3.dp),
  )
}

@Composable
private fun TaskProgress(done: Int, total: Int) {
  val c = Gl.colors
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text("$done of $total tasks completed", style = Gl.type.meta, color = c.textSecondary)
    LinearProgressIndicator(
      progress = { done.toFloat() / total },
      modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
      color = c.success,
      trackColor = c.surface3,
    )
  }
}

@Composable
private fun BusyDot() {
  CircularProgressIndicator(
    modifier = Modifier.size(16.dp).semantics { contentDescription = "Updating" },
    strokeWidth = 2.dp,
    color = Gl.colors.textSecondary,
  )
}

@Composable
private fun SmallSpinner() {
  com.cboyxd.gitlab.ui.components.LoadingPlaceholder()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiffCounts(added: Int, removed: Int) {
  val c = Gl.colors
  FlowRow(
    modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$added lines added, $removed removed" },
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text("+${grouped(added)}", style = Gl.type.numeric.copy(fontSize = Gl.type.rowTitle.fontSize), color = c.success)
    Text("−${grouped(removed)}", style = Gl.type.numeric.copy(fontSize = Gl.type.rowTitle.fontSize), color = c.danger)
  }
}

private fun grouped(value: Int): String = String.format(Locale.US, "%,d", value)

private fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "${grouped(n)} $many"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
  val c = Gl.colors
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = c.surface,
  ) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = GlSpace.margin)) {
      Text(
        title,
        style = Gl.type.title,
        color = c.textPrimary,
        modifier = Modifier.padding(horizontal = GlSpace.margin, vertical = 8.dp).semantics { heading() },
      )
      content()
    }
  }
}

@Composable
private fun MetaRow(
  label: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = GlSpace.touch)
      .padding(horizontal = GlSpace.margin, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (actionLabel != null && onAction != null) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Gl.type.meta, color = Gl.colors.textSecondary, modifier = Modifier.weight(1f))
        TextButton(
          onClick = onAction,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
          modifier = Modifier.heightIn(min = 32.dp).testTag("edit_${label.lowercase(Locale.ROOT)}"),
        ) {
          Text(actionLabel, style = Gl.type.label, color = Gl.colors.accent)
        }
      }
    } else {
      Text(label, style = Gl.type.meta, color = Gl.colors.textSecondary)
    }
    content()
  }
  GlDivider(inset = GlSpace.margin)
}

@Composable
private fun MetaRowCompact(label: String, content: @Composable () -> Unit) {
  Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, style = Gl.type.meta, color = Gl.colors.textSecondary)
    content()
  }
}

@Composable
private fun MetaValue(text: String) {
  Text(text, style = Gl.type.body, color = Gl.colors.textPrimary)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeopleList(users: List<GitLabUser>, onOpenUser: (GitLabUser) -> Unit) {
  FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    users.forEach { user ->
      val name = user.name.ifBlank { user.username }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .clip(RoundedCornerShape(GlRadius.chip))
          .clickable(role = Role.Button, onClickLabel = "Open profile of $name") { onOpenUser(user) }
          .defaultMinSize(minHeight = GlSpace.touch)
          .padding(end = 4.dp),
      ) {
        Avatar(user.avatarUrl, name, 24.dp)
        Spacer(Modifier.width(6.dp))
        Text(name, style = Gl.type.bodySmall, color = Gl.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
      }
    }
  }
}

/** Renders a Loadable list with its loading, error and empty states. */
private fun <T> LazyListScope.loadableList(
  feed: Loadable<List<T>>,
  key: String,
  loadingLabel: String,
  emptyTitle: String,
  emptyBody: String,
  onRetry: () -> Unit,
  content: LazyListScope.(List<T>) -> Unit,
) {
  val error = feed.error
  when {
    feed.initialLoading -> item(key = "$key-loading") { LoadingState(label = loadingLabel) }
    error != null && feed.data.isEmpty() -> item(key = "$key-error") { ErrorState(error, onRetry) }
    feed.data.isEmpty() -> item(key = "$key-empty") { EmptyState(Icons.Outlined.Commit, emptyTitle, emptyBody) }
    else -> {
      if (error != null) {
        item(key = "$key-inline-error") {
          InlineError(error, Modifier.padding(horizontal = GlSpace.margin, vertical = 4.dp), onRetry = onRetry)
        }
      }
      content(feed.data)
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Timeline
// ---------------------------------------------------------------------------------------------

/** Left edge of the timeline rail, centred on the event icons. */
private val RailX = 40.dp

/**
 * Comments and events in order on a darker band, joined by a vertical rail like GitHub's
 * timeline: events are one line with an icon on the rail, comments are full posts.
 */
private fun LazyListScope.timeline(
  notes: Loadable<List<GitLabNote>>,
  labels: Map<String, GitLabLabel>,
  opener: GitLabUser,
  context: MarkdownContext,
  onOpenUser: (GitLabUser) -> Unit,
  onRetry: () -> Unit,
  guest: Boolean = false,
  noteAwardEmojis: Map<Long, List<GitLabAwardEmoji>> = emptyMap(),
  togglingReactions: Set<String> = emptySet(),
  currentUsername: String? = null,
  currentUserId: Long = 0L,
  canReact: Boolean = false,
  onToggleNoteReaction: ((Long, String) -> Unit)? = null,
) {
  val error = notes.error
  when {
    notes.initialLoading -> item(key = "notes-loading") { Box(Modifier.background(Gl.colors.sunken)) { LoadingState(label = "Loading activity") } }
    // GitLab.com hides comments from anonymous requests; for a guest that's expected, not an error.
    guest && error != null && notes.data.isEmpty() -> item(key = "notes-guest") {
      Row(
        modifier = Modifier.fillMaxWidth().background(Gl.colors.sunken).padding(horizontal = GlSpace.margin, vertical = GlSpace.margin),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Outlined.ChatBubbleOutline, null, tint = Gl.colors.textTertiary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Sign in to see comments and activity.", style = Gl.type.bodySmall, color = Gl.colors.textSecondary)
      }
    }
    error != null && notes.data.isEmpty() -> item(key = "notes-error") {
      Box(Modifier.fillMaxWidth().background(Gl.colors.sunken).padding(GlSpace.margin)) { InlineError(error, onRetry = onRetry) }
    }
    notes.data.isEmpty() -> item(key = "notes-empty") {
      Row(
        modifier = Modifier.fillMaxWidth().background(Gl.colors.sunken).padding(horizontal = GlSpace.margin, vertical = GlSpace.margin),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Outlined.ChatBubbleOutline, null, tint = Gl.colors.textTertiary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("No comments yet", style = Gl.type.bodySmall, color = Gl.colors.textSecondary)
      }
    }
    else -> {
      if (error != null) {
        item(key = "notes-inline-error") {
          Box(Modifier.fillMaxWidth().background(Gl.colors.sunken).padding(GlSpace.margin)) { InlineError(error, onRetry = onRetry) }
        }
      }
      item(key = "rail-top") { RailGap() }
      items(notes.data, key = { "note-${it.id}" }) { note ->
        if (note.system) SystemEvent(note, labels) else {
          CommentPost(
            note = note,
            isOpener = note.author.id != 0L && note.author.id == opener.id,
            context = context,
            onOpenUser = onOpenUser,
            noteAwards = noteAwardEmojis[note.id].orEmpty(),
            togglingReactions = togglingReactions,
            currentUsername = currentUsername,
            currentUserId = currentUserId,
            canReact = canReact,
            onToggleReaction = if (onToggleNoteReaction != null) ({ emoji -> onToggleNoteReaction(note.id, emoji) }) else null,
          )
          RailGap()
        }
      }
      item(key = "rail-end") { Box(Modifier.fillMaxWidth().height(GlSpace.margin).background(Gl.colors.sunken)) }
    }
  }
}

@Composable
private fun RailGap() {
  Box(Modifier.fillMaxWidth().height(16.dp).background(Gl.colors.sunken)) {
    Box(Modifier.padding(start = RailX).width(2.dp).fillMaxHeight().background(Gl.colors.border))
  }
}

@Composable
private fun CommentPost(
  note: GitLabNote,
  isOpener: Boolean,
  context: MarkdownContext,
  onOpenUser: (GitLabUser) -> Unit,
  isReply: Boolean = false,
  noteAwards: List<GitLabAwardEmoji> = emptyList(),
  togglingReactions: Set<String> = emptySet(),
  currentUsername: String? = null,
  currentUserId: Long = 0L,
  canReact: Boolean = false,
  onToggleReaction: ((String) -> Unit)? = null,
) {
  val c = Gl.colors
  val hasReactionsRow = noteAwards.isNotEmpty() || (canReact && onToggleReaction != null)
  Column(Modifier.fillMaxWidth().background(c.bg)) {
    GlDivider()
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f)) {
        AuthorLine(note.author, note.createdAt, badge = if (isOpener) "Author" else if (isReply) "Reply" else null, onOpenUser = onOpenUser, avatar = 36.dp)
      }
      Row(Modifier.padding(end = GlSpace.margin), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (note.internal == true) GlBadge("Internal", tone = Tone.Warning, icon = Icons.Outlined.Lock)
        if (note.resolved == true) GlBadge("Resolved", tone = Tone.Success)
      }
    }
    Box(Modifier.padding(start = GlSpace.margin, end = GlSpace.margin, bottom = if (hasReactionsRow) 8.dp else GlSpace.margin)) {
      MarkdownText(note.body, context = context)
    }
    if (hasReactionsRow) {
      ReactionRow(
        reactions = summarizeReactions(
          awards = noteAwards,
          currentUsername = currentUsername,
          currentUserId = currentUserId,
          awardsLoaded = true,
        ),
        busyKeys = togglingReactions,
        keyPrefix = "note:${note.id}",
        canReact = canReact,
        onToggle = onToggleReaction,
        modifier = Modifier.padding(start = GlSpace.margin, end = GlSpace.margin, bottom = 12.dp),
      )
    }
    GlDivider()
  }
}

private val LABEL_TOKEN = Regex("""~"[^"]+"|~[^\s,]+""")

/** "CBoYXD added the [bug] label · 3h" with the event's icon on the rail. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemEvent(note: GitLabNote, labels: Map<String, GitLabLabel>) {
  val c = Gl.colors
  val name = note.author.username.ifBlank { note.author.name }
  val line = note.body.lineSequence().firstOrNull().orEmpty().replace("**", "").replace("`", "")
  val icon = systemIcon(line)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(IntrinsicSize.Min)
      .background(c.sunken)
      .semantics(mergeDescendants = true) { contentDescription = "$name $line, ${note.createdAt}" },
  ) {
    Box(Modifier.width(RailX * 2 + 2.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
      Box(Modifier.align(Alignment.TopStart).padding(start = RailX).width(2.dp).fillMaxHeight().background(c.border))
      Box(
        Modifier.size(32.dp).clip(CircleShape).background(c.sunken),
        contentAlignment = Alignment.Center,
      ) {
        Icon(icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
      }
    }
    FlowRow(
      modifier = Modifier.weight(1f).padding(end = GlSpace.margin, top = 10.dp, bottom = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(name, style = Gl.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
      var rest = line
      var shown = 0
      while (rest.isNotEmpty() && shown < 40) {
        val match = LABEL_TOKEN.find(rest)
        val before = if (match == null) rest else rest.substring(0, match.range.first)
        before.split(' ').filter { it.isNotBlank() }.forEach { word ->
          Text(word, style = Gl.type.body, color = c.textSecondary)
          shown++
        }
        if (match == null) break
        val token = match.value.removePrefix("~").trim('"')
        val label = labels[token] ?: token.toLongOrNull()?.let { id -> labels.values.firstOrNull { it.id == id } }
        if (label != null) ColoredLabel(label.name, label) else if (token.toLongOrNull() == null) ColoredLabel(token, null)
        shown++
        rest = rest.substring(match.range.last + 1)
      }
      Text("· ${shortAge(note.createdAt)}", style = Gl.type.body, color = c.textTertiary)
    }
  }
}

private fun systemIcon(body: String): ImageVector {
  val text = body.lowercase(Locale.ROOT)
  return when {
    "label" in text -> Icons.Outlined.LocalOffer
    "assigned" in text || "review" in text -> Icons.Outlined.Person
    "reopened" in text -> Icons.Outlined.RadioButtonUnchecked
    "closed" in text -> Icons.Outlined.TaskAlt
    "merged" in text -> Icons.Outlined.CallMerge
    "milestone" in text -> Icons.Outlined.Flag
    "commit" in text -> Icons.Outlined.Commit
    "branch" in text -> Icons.Outlined.AccountTree
    "mentioned" in text || "marked" in text && "related" in text -> Icons.Outlined.Link
    "changed" in text || "edited" in text || "title" in text -> Icons.Outlined.Edit
    "locked" in text || "confidential" in text -> Icons.Outlined.Lock
    else -> Icons.Outlined.History
  }
}

/** Comment editor in a sheet over the page; it closes itself once the comment is posted. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentSheet(
  posting: Boolean,
  previewContext: MarkdownContext,
  onDismiss: () -> Unit,
  onSubmit: (String, (String?) -> Unit) -> Unit,
  title: String = "Comment",
  /** What the comment is about, shown above the editor. */
  quote: (@Composable () -> Unit)? = null,
  /** The line's current text: offers "Suggest a change" that starts a suggestion with it. */
  suggestion: String? = null,
  draftKey: String = "comment",
  savedDraft: String = "",
  onDraftChange: (String) -> Unit = {},
  onClearDraft: (() -> Unit)? = null,
) {
  val c = Gl.colors
  var draft by rememberSaveable(draftKey, stateSaver = TextFieldValue.Saver) {
    mutableStateOf(TextFieldValue(savedDraft))
  }
  var error by remember { mutableStateOf<String?>(null) }
  var emptyError by remember { mutableStateOf(false) }
  ModalBottomSheet(
    onDismissRequest = { if (!posting) onDismiss() },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !posting }),
    containerColor = c.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = GlSpace.margin, vertical = GlSpace.tight),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(title, style = Gl.type.title, color = c.textPrimary, modifier = Modifier.semantics { heading() })
      quote?.invoke()
      MarkdownEditor(
        value = draft,
        onValueChange = {
          draft = it
          emptyError = false
          onDraftChange(it.text)
        },
        label = "Add a comment",
        minLines = 4,
        maxLines = 12,
        enabled = !posting,
        isError = emptyError,
        supportingText = if (emptyError) "Write a comment first" else null,
        previewContext = previewContext,
      )
      error?.let { InlineError(it) }
      if (suggestion != null && !draft.text.contains("```suggestion")) {
        GlButton(
          text = "Suggest a change",
          onClick = {
            val updated = withSuggestion(draft, suggestion)
            draft = updated
            emptyError = false
            onDraftChange(updated.text)
          },
          kind = GlButtonKind.Ghost,
          icon = Icons.Outlined.EditNote,
          enabled = !posting,
          modifier = Modifier.testTag("suggest_change"),
        )
      }
      val submitClick: () -> Unit = {
        val body = draft.text.trim()
        if (body.isEmpty()) {
          emptyError = true
        } else {
          error = null
          onSubmit(body) { result ->
            if (result == null) {
              draft = TextFieldValue("")
              onClearDraft?.invoke()
              onDismiss()
            } else {
              error = result
            }
          }
        }
      }
      if (onClearDraft != null && draft.text.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GlButton(
            text = "Discard",
            onClick = {
              draft = TextFieldValue("")
              emptyError = false
              error = null
              onClearDraft()
            },
            kind = GlButtonKind.Ghost,
            enabled = !posting,
            modifier = Modifier.testTag("discard_draft"),
          )
          GlButton(
            text = title,
            loading = posting,
            modifier = Modifier.weight(1f),
            onClick = submitClick,
          )
        }
      } else {
        GlButton(
          text = title,
          loading = posting,
          modifier = Modifier.fillMaxWidth(),
          onClick = submitClick,
        )
      }
    }
  }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
  focusedBorderColor = Gl.colors.accent,
  unfocusedBorderColor = Gl.colors.borderStrong,
  focusedLabelColor = Gl.colors.accent,
  unfocusedLabelColor = Gl.colors.textSecondary,
  cursorColor = Gl.colors.accent,
  errorBorderColor = Gl.colors.danger,
  errorLabelColor = Gl.colors.danger,
  errorSupportingTextColor = Gl.colors.danger,
)

/**
 * Under a thread: reply, and resolve or reopen it when GitLab lets threads be resolved. Resolved
 * notes already carry their own "Resolved" badge.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThreadActions(
  discussion: GitLabDiscussion,
  canWrite: Boolean,
  resolving: Boolean,
  onReply: () -> Unit,
  onSetResolved: (Boolean) -> Unit,
) {
  val c = Gl.colors
  val resolved = discussion.resolved
  if (!canWrite) return
  val stackActions = LocalDensity.current.fontScale >= 1.5f
  FlowRow(
    modifier = Modifier.fillMaxWidth().padding(start = GlSpace.margin, end = GlSpace.margin, bottom = 8.dp),
    maxItemsInEachRow = if (stackActions) 1 else Int.MAX_VALUE,
    verticalArrangement = Arrangement.spacedBy(4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    GlButton("Reply", onClick = onReply, kind = GlButtonKind.Ghost, icon = Icons.Outlined.ChatBubbleOutline, modifier = Modifier.testTag("reply_${discussion.id}"))
    if (discussion.resolvable) {
      GlButton(
        text = if (resolved) "Unresolve" else "Resolve thread",
        onClick = { onSetResolved(!resolved) },
        kind = GlButtonKind.Secondary,
        loading = resolving,
        modifier = Modifier.testTag("resolve_${discussion.id}"),
      )
    }
  }
}

/**
 * Confirms a merge with the choices GitLab's web UI offers. Defaults come from the merge request
 * (the author's "delete source branch" and squash settings). While the pipeline still runs, the
 * action is to set the merge request to auto-merge instead.
 */
@Composable
private fun MergeDialog(mr: GitLabMergeRequest, onConfirm: (MergeOptions) -> Unit, onDismiss: () -> Unit) {
  val c = Gl.colors
  var deleteBranch by rememberSaveable(mr.iid) { mutableStateOf(mr.forceRemoveSourceBranch ?: mr.removeSourceBranch ?: false) }
  var squash by rememberSaveable(mr.iid) { mutableStateOf(mr.squash ?: false) }
  val pipelineRunning = mergeWaitsForPipeline(mr)
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = c.surface,
    title = {
      Text(
        if (pipelineRunning) "Auto-merge !${mr.iid}?" else "Merge !${mr.iid} into ${mr.targetBranch}?",
        style = Gl.type.title,
        color = c.textPrimary,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          if (pipelineRunning) "The pipeline is still running. GitLab merges ${mr.sourceBranch} into ${mr.targetBranch} when it succeeds."
          else "Merging adds the changes from ${mr.sourceBranch} to ${mr.targetBranch}. This can't be undone from the app.",
          style = Gl.type.bodySmall,
          color = c.textSecondary,
        )
        MergeOption("Delete source branch", deleteBranch, { deleteBranch = it }, Modifier.testTag("merge_delete_branch"))
        MergeOption("Squash commits", squash, { squash = it }, Modifier.testTag("merge_squash"))
      }
    },
    confirmButton = {
      MergeButton(
        label = if (pipelineRunning) "Set to auto-merge" else "Merge",
        onClick = { onConfirm(MergeOptions(deleteSourceBranch = deleteBranch, squash = squash, whenPipelineSucceeds = pipelineRunning)) },
        modifier = Modifier.testTag("merge_confirm"),
      )
    },
    dismissButton = { GlButton(text = "Cancel", onClick = onDismiss, kind = GlButtonKind.Ghost) },
  )
}

@Composable
private fun MergeOption(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
      .heightIn(min = GlSpace.touch),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(checked = checked, onCheckedChange = null)
    Spacer(Modifier.width(8.dp))
    Text(label, style = Gl.type.body, color = Gl.colors.textPrimary)
  }
}

/** The head pipeline is still going, so merging now would fail; offer auto-merge instead. */
internal fun mergeWaitsForPipeline(mr: GitLabMergeRequest): Boolean =
  mr.headPipeline?.status in setOf("running", "pending", "created", "preparing", "waiting_for_resource") ||
    mr.detailedMergeStatus == "ci_still_running"

/** Adds a GitLab suggestion block for [line] after the draft, with the cursor inside it to edit. */
internal fun withSuggestion(draft: TextFieldValue, line: String): TextFieldValue {
  val before = draft.text.trimEnd().let { if (it.isEmpty()) "" else "$it\n\n" }
  val opening = "$before```suggestion:-0+0\n"
  val text = "$opening$line\n```\n"
  return TextFieldValue(text, selection = androidx.compose.ui.text.TextRange(opening.length, opening.length + line.length))
}

/** The line a comment is about: file and line number, then the code on its add/remove color. */
@Composable
private fun DiffLineQuote(diff: GitLabFileDiff, line: DiffLine) {
  val c = Gl.colors
  val (path, number, bg) = when (line.kind) {
    DiffKind.Remove -> Triple(diff.oldPath, "Removed line ${line.oldNo}", c.diffRemoveBg)
    DiffKind.Add -> Triple(diff.newPath, "Added line ${line.newNo}", c.diffAddBg)
    else -> Triple(diff.newPath, "Line ${line.newNo}", c.sunken)
  }
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text("${ellipsizeStart(path, 48)} · $number", style = Gl.type.meta, color = c.textSecondary)
    Text(
      text = line.text.ifBlank { " " },
      style = Gl.type.mono,
      color = c.textPrimary,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(6.dp))
        .background(bg)
        .padding(horizontal = 10.dp, vertical = 8.dp),
    )
  }
}

private val longSetSaver = listSaver<Set<Long>, Long>(
  save = { it.toList() },
  restore = { it.toSet() },
)

private val stringSetSaver = listSaver<Set<String>, String>(
  save = { it.toList() },
  restore = { it.toSet() },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberPickerDialog(
  title: String,
  members: Loadable<List<GitLabUser>>,
  selected: List<GitLabUser>,
  onRetry: () -> Unit,
  onDismiss: () -> Unit,
  onSave: (List<Long>, (String?) -> Unit) -> Unit,
) {
  val c = Gl.colors
  var query by rememberSaveable(title) { mutableStateOf("") }
  var selectedIds by rememberSaveable(title, selected, stateSaver = longSetSaver) {
    mutableStateOf(selected.map { it.id }.toSet())
  }
  var saving by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  val allMembers = remember(members.data, selected) {
    (members.data + selected).filter { it.id > 0L }.distinctBy { it.id }
  }
  val filtered = remember(allMembers, query) {
    val q = query.trim()
    if (q.isEmpty()) allMembers
    else allMembers.filter {
      it.name.contains(q, ignoreCase = true) || it.username.contains(q, ignoreCase = true)
    }
  }
  ModalBottomSheet(
    onDismissRequest = { if (!saving) onDismiss() },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !saving }),
    containerColor = c.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = GlSpace.margin, vertical = GlSpace.tight),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(title, style = Gl.type.title, color = c.textPrimary, modifier = Modifier.semantics { heading() })
      if (allMembers.isNotEmpty()) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("Filter members") },
          singleLine = true,
          enabled = !saving,
          colors = fieldColors(),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      when {
        members.initialLoading && allMembers.isEmpty() -> Box(
          modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = c.accent)
        }
        members.error != null && allMembers.isEmpty() -> InlineError(members.error, onRetry = onRetry)
        allMembers.isEmpty() -> Text("No project members found.", style = Gl.type.bodySmall, color = c.textSecondary)
        filtered.isEmpty() -> Text("No matching members.", style = Gl.type.bodySmall, color = c.textSecondary)
        else -> Column(modifier = Modifier.fillMaxWidth()) {
          filtered.forEach { user ->
            val checked = user.id in selectedIds
            val display = user.name.ifBlank { user.username }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                  value = checked,
                  enabled = !saving,
                  role = Role.Checkbox,
                  onValueChange = { isChecked ->
                    selectedIds = if (isChecked) selectedIds + user.id else selectedIds - user.id
                  },
                )
                .heightIn(min = GlSpace.touch)
                .padding(vertical = 4.dp)
                .testTag("pick_member_${user.id}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(checked = checked, onCheckedChange = null, enabled = !saving)
              Spacer(Modifier.width(8.dp))
              Avatar(user.avatarUrl, display, 28.dp)
              Spacer(Modifier.width(10.dp))
              Column(Modifier.weight(1f)) {
                Text(display, style = Gl.type.body, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (user.username.isNotBlank()) {
                  Text("@${user.username}", style = Gl.type.meta, color = c.textSecondary, maxLines = 1)
                }
              }
            }
          }
        }
      }
      error?.let { InlineError(it) }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GlButton(text = "Cancel", onClick = onDismiss, kind = GlButtonKind.Ghost, enabled = !saving)
        GlButton(
          text = "Save",
          loading = saving,
          enabled = !saving && (allMembers.isNotEmpty() || selectedIds.isNotEmpty()),
          modifier = Modifier.weight(1f).testTag("triage_save"),
          onClick = {
            val initial = selected.map { it.id }.toSet()
            if (selectedIds == initial) {
              onDismiss()
            } else {
              saving = true
              error = null
              onSave(selectedIds.toList()) { result ->
                saving = false
                if (result == null) onDismiss() else error = result
              }
            }
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabelPickerDialog(
  availableLabels: Map<String, GitLabLabel>,
  currentLabels: List<String>,
  onDismiss: () -> Unit,
  onSave: (add: String?, remove: String?, (String?) -> Unit) -> Unit,
) {
  val c = Gl.colors
  var query by rememberSaveable { mutableStateOf("") }
  var selected by rememberSaveable(currentLabels, stateSaver = stringSetSaver) {
    mutableStateOf(currentLabels.toSet())
  }
  var saving by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  val allNames = remember(availableLabels, currentLabels) {
    (availableLabels.keys + currentLabels).distinct().sortedBy { it.lowercase(Locale.ROOT) }
  }
  val filtered = remember(allNames, query) {
    val q = query.trim()
    if (q.isEmpty()) allNames else allNames.filter { it.contains(q, ignoreCase = true) }
  }
  ModalBottomSheet(
    onDismissRequest = { if (!saving) onDismiss() },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !saving }),
    containerColor = c.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = GlSpace.margin, vertical = GlSpace.tight),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Labels", style = Gl.type.title, color = c.textPrimary, modifier = Modifier.semantics { heading() })
      if (allNames.isNotEmpty()) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("Filter labels") },
          singleLine = true,
          enabled = !saving,
          colors = fieldColors(),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      when {
        allNames.isEmpty() -> Text("No project labels found.", style = Gl.type.bodySmall, color = c.textSecondary)
        filtered.isEmpty() -> Text("No matching labels.", style = Gl.type.bodySmall, color = c.textSecondary)
        else -> Column(modifier = Modifier.fillMaxWidth()) {
          filtered.forEach { name ->
            val checked = name in selected
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                  value = checked,
                  enabled = !saving,
                  role = Role.Checkbox,
                  onValueChange = { isChecked ->
                    selected = if (isChecked) selected + name else selected - name
                  },
                )
                .heightIn(min = GlSpace.touch)
                .padding(vertical = 4.dp)
                .testTag("pick_label_$name"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(checked = checked, onCheckedChange = null, enabled = !saving)
              Spacer(Modifier.width(8.dp))
              ColoredLabel(name, availableLabels[name])
            }
          }
        }
      }
      error?.let { InlineError(it) }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GlButton(text = "Cancel", onClick = onDismiss, kind = GlButtonKind.Ghost, enabled = !saving)
        GlButton(
          text = "Save",
          loading = saving,
          enabled = !saving && allNames.isNotEmpty(),
          modifier = Modifier.weight(1f).testTag("triage_save"),
          onClick = {
            val initial = currentLabels.toSet()
            val add = selected.filter { it !in initial }.takeIf { it.isNotEmpty() }?.joinToString(",")
            val remove = initial.filter { it !in selected }.takeIf { it.isNotEmpty() }?.joinToString(",")
            if (add == null && remove == null) {
              onDismiss()
            } else {
              saving = true
              error = null
              onSave(add, remove) { result ->
                saving = false
                if (result == null) onDismiss() else error = result
              }
            }
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MilestonePickerDialog(
  milestones: Loadable<List<GitLabMilestone>>,
  current: GitLabMilestone?,
  onRetry: () -> Unit,
  onDismiss: () -> Unit,
  onSave: (Long?, (String?) -> Unit) -> Unit,
) {
  val c = Gl.colors
  var selectedId by rememberSaveable(current?.id) { mutableStateOf(current?.id ?: 0L) }
  var saving by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  val allMilestones = remember(milestones.data, current) {
    (listOfNotNull(current?.takeIf { it.id > 0L }) + milestones.data).distinctBy { it.id }
  }
  ModalBottomSheet(
    onDismissRequest = { if (!saving) onDismiss() },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !saving }),
    containerColor = c.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = GlSpace.margin, vertical = GlSpace.tight),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Milestone", style = Gl.type.title, color = c.textPrimary, modifier = Modifier.semantics { heading() })
      when {
        milestones.initialLoading && allMilestones.isEmpty() -> Box(
          modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = c.accent)
        }
        milestones.error != null && allMilestones.isEmpty() -> InlineError(milestones.error, onRetry = onRetry)
        else -> Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .selectable(
                selected = selectedId == 0L,
                enabled = !saving,
                role = Role.RadioButton,
                onClick = { selectedId = 0L },
              )
              .heightIn(min = GlSpace.touch)
              .testTag("pick_milestone_none"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = selectedId == 0L, onClick = null, enabled = !saving)
            Spacer(Modifier.width(8.dp))
            Text("No milestone", style = Gl.type.body, color = c.textSecondary)
          }
          allMilestones.forEach { milestone ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .selectable(
                  selected = selectedId == milestone.id,
                  enabled = !saving,
                  role = Role.RadioButton,
                  onClick = { selectedId = milestone.id },
                )
                .heightIn(min = GlSpace.touch)
                .padding(vertical = 4.dp)
                .testTag("pick_milestone_${milestone.id}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = selectedId == milestone.id, onClick = null, enabled = !saving)
              Spacer(Modifier.width(8.dp))
              Column(Modifier.weight(1f)) {
                Text(milestone.title, style = Gl.type.body, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(
                  milestone.dueDate?.takeIf { it.isNotBlank() }?.let { "Due $it" },
                  milestone.state.takeIf { it.isNotBlank() && it != "active" },
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                  Text(meta, style = Gl.type.meta, color = c.textSecondary, maxLines = 1)
                }
              }
            }
          }
        }
      }
      error?.let { InlineError(it) }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GlButton(text = "Cancel", onClick = onDismiss, kind = GlButtonKind.Ghost, enabled = !saving)
        GlButton(
          text = "Save",
          loading = saving,
          enabled = !saving,
          modifier = Modifier.weight(1f).testTag("triage_save"),
          onClick = {
            if (selectedId == (current?.id ?: 0L)) {
              onDismiss()
            } else {
              saving = true
              error = null
              onSave(selectedId) { result ->
                saving = false
                if (result == null) onDismiss() else error = result
              }
            }
          },
        )
      }
    }
  }
}

