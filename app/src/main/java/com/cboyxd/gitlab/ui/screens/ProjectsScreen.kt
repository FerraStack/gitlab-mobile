package com.cboyxd.gitlab.ui.screens

import androidx.compose.material.icons.filled.Star
import com.cboyxd.gitlab.ui.components.ListsDropdownFilter
import com.cboyxd.gitlab.ui.components.ListsFilterBar
import com.cboyxd.gitlab.ui.components.ListsSearchField
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cboyxd.gitlab.data.model.GitLabProject
import com.cboyxd.gitlab.ui.components.EmptyState
import com.cboyxd.gitlab.ui.components.ErrorState
import com.cboyxd.gitlab.ui.components.GlBadge
import com.cboyxd.gitlab.ui.components.GlButton
import com.cboyxd.gitlab.ui.components.GlButtonKind
import com.cboyxd.gitlab.ui.components.GlChip
import com.cboyxd.gitlab.ui.components.GlDivider
import com.cboyxd.gitlab.ui.components.GlFilterRow
import com.cboyxd.gitlab.ui.components.GlIconAction
import com.cboyxd.gitlab.ui.components.GlLargeHeader
import com.cboyxd.gitlab.ui.components.GlTopBar
import com.cboyxd.gitlab.ui.components.InlineError
import com.cboyxd.gitlab.ui.components.LoadingState
import com.cboyxd.gitlab.ui.components.SwapIcon
import com.cboyxd.gitlab.ui.theme.Gl
import com.cboyxd.gitlab.ui.theme.GlRadius
import com.cboyxd.gitlab.ui.theme.GlSpace
import com.cboyxd.gitlab.ui.viewmodel.FormSubmission
import com.cboyxd.gitlab.ui.viewmodel.Loadable

private enum class ProjectFilter(val label: String) {
  ALL("All"),
  STARRED("Starred"),
  PRIVATE("Private"),
  INTERNAL("Internal"),
  PUBLIC("Public");

  fun matches(project: GitLabProject): Boolean = when (this) {
    ALL -> true
    STARRED -> project.isStarred
    PRIVATE -> project.visibility.equals("private", true)
    INTERNAL -> project.visibility.equals("internal", true)
    PUBLIC -> project.visibility.equals("public", true)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
  title: String,
  projects: Loadable<List<GitLabProject>>,
  searchQuery: String?,
  searchResults: Loadable<List<GitLabProject>>?,
  pendingStars: Set<Long>,
  canStar: Boolean,
  canCreate: Boolean,
  hasServer: Boolean,
  onSearchChange: (String) -> Unit,
  onRefresh: () -> Unit,
  refreshing: Boolean,
  onSelectProject: (Long) -> Unit,
  onToggleStar: (Long) -> Unit,
  createProjectSubmission: FormSubmission,
  onCreateProject: (name: String, description: String, visibility: String) -> Unit,
  onClearCreateProjectResult: () -> Unit,
  onClearCreateProjectFailure: () -> Unit,
  onAddServer: () -> Unit,
  onBack: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  var filter by rememberSaveable { mutableStateOf(ProjectFilter.ALL) }
  var showCreate by rememberSaveable { mutableStateOf(false) }
  // Every explicit opening starts from a clean result; a finished one is otherwise kept for the dialog that observes it.
  val openCreate = {
    onClearCreateProjectResult()
    showCreate = true
  }
  val searching = !searchQuery.isNullOrBlank() && searchResults != null
  val feed = if (searching) searchResults!! else projects
  val visible = feed.data.filter { filter.matches(it) }

  Column(modifier = modifier.fillMaxSize().background(Gl.colors.bg)) {
    if (onBack == null) {
      GlLargeHeader(title = title) {
        if (canCreate) {
          GlIconAction(icon = Icons.Outlined.Add, contentDescription = "New project", onClick = openCreate)
        }
      }
    } else {
      GlTopBar(title = title, onBack = onBack)
    }

    if (!hasServer) {
      EmptyState(
        icon = Icons.Outlined.CloudOff,
        title = "Add a GitLab account",
        body = "Your projects appear here once you add an account.",
        actionLabel = "Add account",
        onAction = onAddServer,
      )
      return@Column
    }

    if (searchQuery != null) {
      ListsSearchField(
        query = searchQuery,
        onChange = onSearchChange,
        placeholder = if (canStar) "Search projects" else "Search public projects",
        modifier = Modifier.fillMaxWidth().padding(horizontal = GlSpace.margin, vertical = 4.dp),
      )
    }
    ListsFilterBar {
      ListsDropdownFilter(
        name = "Show",
        options = ProjectFilter.entries.filter { canStar || it != ProjectFilter.STARRED },
        selected = filter,
        label = { if (it == ProjectFilter.ALL) "All projects" else it.label },
        onSelect = { filter = it },
        countOf = { option -> feed.data.count { option.matches(it) } },
        active = filter != ProjectFilter.ALL,
      )
      if (feed.loaded && feed.data.isNotEmpty()) {
        Text(
          if (visible.size == 1) "1 project" else "${visible.size} projects",
          style = Gl.type.bodySmall,
          color = Gl.colors.textSecondary,
        )
      }
    }
    GlDivider()

    val body: @Composable () -> Unit = {
      when {
        feed.initialLoading || (searching && feed.loading && feed.data.isEmpty()) ->
          LoadingState(label = if (searching) "Searching projects" else "Loading projects")
        feed.error != null && feed.data.isEmpty() -> ErrorState(message = feed.error, onRetry = if (searching) ({ onSearchChange(searchQuery.orEmpty()) }) else onRefresh)
        visible.isEmpty() -> LazyColumn(modifier = Modifier.fillMaxSize()) {
          item {
            when {
              searching -> EmptyState(
                icon = Icons.Outlined.Search,
                title = "No projects match “${searchQuery!!.trim()}”",
                body = "Check the spelling or search by the project's path.",
                actionLabel = "Clear search",
                onAction = { onSearchChange("") },
              )
              filter != ProjectFilter.ALL -> EmptyState(
                icon = Icons.Outlined.Folder,
                title = "No ${filter.label.lowercase()} projects",
                body = "Nothing here matches this filter.",
                actionLabel = "Show all projects",
                onAction = { filter = ProjectFilter.ALL },
              )
              else -> EmptyState(
                icon = Icons.Outlined.Folder,
                title = "No projects yet",
                body = when {
                  onBack != null -> "This group has no projects you can see."
                  !canStar -> "Search public projects by name, or paste a path like gitlab-org/gitlab."
                  else -> "Projects you're a member of or have starred appear here."
                },
                actionLabel = if (canCreate) "Create project" else null,
                onAction = if (canCreate) openCreate else null,
              )
            }
          }
        }
        else -> LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = GlSpace.group),
        ) {
          if (feed.error != null) {
            item(key = "error") {
              InlineError(
                message = feed.error,
                onRetry = onRefresh,
                modifier = Modifier.padding(horizontal = GlSpace.margin, vertical = 4.dp),
              )
            }
          }
          items(visible, key = { it.id }) { project ->
            ProjectRow(
              project = project,
              pending = project.id in pendingStars,
              onClick = { onSelectProject(project.id) },
              onToggleStar = if (canStar) ({ onToggleStar(project.id) }) else null,
            )
            GlDivider()
          }
        }
      }
    }

    if (onBack == null && !searching) {
      PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) { body() }
    } else {
      Box(modifier = Modifier.fillMaxSize()) { body() }
    }
  }

  if (showCreate && canCreate) {
    NewProjectDialog(
      submission = createProjectSubmission,
      // Keep a completed result until the next explicit opening. An outgoing activity may
      // dismiss after its state was already saved with the modal open.
      onDismiss = { showCreate = false },
      onCreate = onCreateProject,
      onClearFailure = onClearCreateProjectFailure,
    )
  }
}

@Composable
private fun ProjectRow(
  project: GitLabProject,
  pending: Boolean,
  onClick: () -> Unit,
  onToggleStar: (() -> Unit)?,
) {
  ListsProjectRow(
    project = project,
    onClick = onClick,
    trailing = if (onToggleStar == null) null else {
      {
        IconButton(onClick = onToggleStar, enabled = !pending) {
          SwapIcon(
            target = project.isStarred,
            on = Icons.Filled.Star,
            off = Icons.Outlined.StarOutline,
            contentDescription = if (project.isStarred) "Unstar ${project.name}" else "Star ${project.name}",
            tintOn = Gl.colors.star,
            tintOff = Gl.colors.textTertiary,
          )
        }
      }
    },
  )
}

/**
 * Lines the Description field reserves before it grows. In a compact window (a landscape phone with the keyboard up)
 * the scrolling area above the pinned actions is about one field tall, and a second reserved line pushed the field's
 * floating label under the top scroll edge.
 */
internal fun descriptionMinLines(compact: Boolean): Int = if (compact) 1 else 2

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewProjectDialog(
  submission: FormSubmission,
  onDismiss: () -> Unit,
  onCreate: (name: String, description: String, visibility: String) -> Unit,
  onClearFailure: () -> Unit,
) {
  var name by rememberSaveable { mutableStateOf("") }
  var description by rememberSaveable { mutableStateOf("") }
  var visibility by rememberSaveable { mutableStateOf("private") }
  var invalidName by rememberSaveable { mutableStateOf(false) }
  val busy = submission == FormSubmission.Pending || submission == FormSubmission.Succeeded
  val error = if (invalidName) "Enter a name for the project." else (submission as? FormSubmission.Failed)?.message
  LaunchedEffect(submission) {
    if (submission == FormSubmission.Succeeded) onDismiss()
  }
  val c = Gl.colors

  // A landscape phone with the keyboard up leaves about 120 dp for the dialog. The standard dialog padding
  // (24 dp on every side, 48 dp of buttons) used all of it, so there the padding is tighter. The pinned actions take
  // 48 dp and a Description field with its floating label 64 dp, which leaves under 10 dp for the padding and gap.
  val compact = LocalConfiguration.current.screenHeightDp < 480
  val edge = if (compact) 4.dp else 24.dp
  val gap = if (compact) 0.dp else 16.dp
  Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
    Surface(
      shape = AlertDialogDefaults.shape,
      color = c.surface,
      tonalElevation = AlertDialogDefaults.TonalElevation,
      // The dialog ends above the keyboard, so Cancel and Create project stay in view while typing.
      modifier = Modifier.sizeIn(minWidth = 280.dp, maxWidth = 560.dp).imePadding().semantics { paneTitle = "New project" },
    ) {
      Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = edge, bottom = edge)) {
        // Scrolls so the title, the fields, the visibility choices and the error stay reachable above the
        // keyboard or in landscape; only the actions are pinned.
        Column(
          modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text("New project", style = Gl.type.title, color = c.textPrimary, modifier = Modifier.semantics { heading() })
          OutlinedTextField(
            value = name,
            onValueChange = {
              name = it
              invalidName = false
              onClearFailure()
            },
            label = { Text("Name") },
            placeholder = { Text("my-project") },
            singleLine = true,
            enabled = !busy,
            isError = error != null && name.isBlank(),
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description (optional)") },
            minLines = descriptionMinLines(compact),
            maxLines = 4,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
          )
          Text("Visibility", style = Gl.type.label, color = c.textSecondary)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(GlSpace.tight), verticalArrangement = Arrangement.spacedBy(GlSpace.tight)) {
            listOf("private" to "Private", "internal" to "Internal", "public" to "Public").forEach { (value, label) ->
              GlChip(text = label, selected = visibility == value, enabled = !busy, onClick = { visibility = value })
            }
          }
          error?.let { Text(it, style = Gl.type.meta, color = c.danger) }
        }
        FlowRow(
          modifier = Modifier.fillMaxWidth().padding(top = gap),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          GlButton(text = "Cancel", onClick = onDismiss, kind = GlButtonKind.Ghost, enabled = !busy)
          GlButton(
            text = "Create project",
            loading = busy,
            onClick = {
              if (name.isBlank()) {
                invalidName = true
                return@GlButton
              }
              invalidName = false
              onCreate(name, description, visibility)
            },
          )
        }
      }
    }
  }
}
