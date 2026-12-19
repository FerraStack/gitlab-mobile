package com.cboyxd.gitlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Domain
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cboyxd.gitlab.data.model.GitLabEvent
import com.cboyxd.gitlab.data.model.GitLabGroup
import com.cboyxd.gitlab.data.model.GitLabInstance
import com.cboyxd.gitlab.data.model.GitLabIssue
import com.cboyxd.gitlab.data.model.GitLabMergeRequest
import com.cboyxd.gitlab.data.model.GitLabPipeline
import com.cboyxd.gitlab.data.model.GitLabProject
import com.cboyxd.gitlab.data.model.GitLabUser
import com.cboyxd.gitlab.ui.components.Avatar
import com.cboyxd.gitlab.ui.components.EmptyState
import com.cboyxd.gitlab.ui.components.EventRow
import com.cboyxd.gitlab.ui.components.GlButton
import com.cboyxd.gitlab.ui.components.GlButtonKind
import com.cboyxd.gitlab.ui.components.GlCard
import com.cboyxd.gitlab.ui.components.GlDivider
import com.cboyxd.gitlab.ui.components.GlIconAction
import com.cboyxd.gitlab.ui.components.GlLargeHeader
import com.cboyxd.gitlab.ui.components.GlRow
import com.cboyxd.gitlab.ui.components.GlSectionHeader
import com.cboyxd.gitlab.ui.components.IconTile
import com.cboyxd.gitlab.ui.components.InlineError
import com.cboyxd.gitlab.ui.components.LoadingPlaceholder
import com.cboyxd.gitlab.ui.components.LoadingState
import com.cboyxd.gitlab.ui.components.destination
import com.cboyxd.gitlab.ui.components.formatCompact
import com.cboyxd.gitlab.ui.theme.Gl
import com.cboyxd.gitlab.ui.theme.GlRadius
import com.cboyxd.gitlab.ui.theme.GlSpace
import com.cboyxd.gitlab.ui.viewmodel.BottomTab
import com.cboyxd.gitlab.ui.viewmodel.GitLabUiState
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.cboyxd.gitlab.ui.viewmodel.ScreenDestination
import com.cboyxd.gitlab.ui.viewmodel.SnippetsState

@Immutable
data class HomeUiSlice(
  val activeInstance: GitLabInstance?,
  val isSignedIn: Boolean,
  val sessionExpired: Boolean,
  val refreshing: Boolean,
  val currentUser: Loadable<GitLabUser?>,
  val issues: Loadable<List<GitLabIssue>>,
  val mergeRequests: Loadable<List<GitLabMergeRequest>>,
  val pipelines: Loadable<List<GitLabPipeline>>,
  val projects: Loadable<List<GitLabProject>>,
  val groups: Loadable<List<GitLabGroup>>,
  val snippets: SnippetsState = SnippetsState(),
  val activity: Loadable<List<GitLabEvent>>,
)

@Composable
fun HomeScreen(
  state: GitLabUiState,
  onRefresh: () -> Unit,
  onOpenProfile: () -> Unit,
  onOpenSearch: () -> Unit,
  onAddServer: () -> Unit,
  onSignInAgain: () -> Unit,
  onNavigate: (ScreenDestination) -> Unit,
  onSwitchTab: (BottomTab) -> Unit,
  onToggleStar: (Long) -> Unit,
  modifier: Modifier = Modifier,
) = HomeScreen(
  state = remember(
    state.activeInstance,
    state.isSignedIn,
    state.sessionExpired,
    state.refreshing,
    state.currentUser,
    state.issues,
    state.mergeRequests,
    state.pipelines,
    state.projects,
    state.groups,
    state.snippets,
    state.activity,
  ) {
    HomeUiSlice(
      activeInstance = state.activeInstance,
      isSignedIn = state.isSignedIn,
      sessionExpired = state.sessionExpired,
      refreshing = state.refreshing,
      currentUser = state.currentUser,
      issues = state.issues,
      mergeRequests = state.mergeRequests,
      pipelines = state.pipelines,
      projects = state.projects,
      groups = state.groups,
      snippets = state.snippets,
      activity = state.activity,
    )
  },
  onRefresh = onRefresh,
  onOpenProfile = onOpenProfile,
  onOpenSearch = onOpenSearch,
  onAddServer = onAddServer,
  onSignInAgain = onSignInAgain,
  onNavigate = onNavigate,
  onSwitchTab = onSwitchTab,
  onToggleStar = onToggleStar,
  modifier = modifier,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  state: HomeUiSlice,
  onRefresh: () -> Unit,
  onOpenProfile: () -> Unit,
  onOpenSearch: () -> Unit,
  onAddServer: () -> Unit,
  onSignInAgain: () -> Unit,
  onNavigate: (ScreenDestination) -> Unit,
  onSwitchTab: (BottomTab) -> Unit,
  onToggleStar: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val instance = state.activeInstance
  PullToRefreshBox(
    isRefreshing = state.refreshing,
    onRefresh = onRefresh,
    modifier = modifier.fillMaxSize().background(Gl.colors.bg),
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = GlSpace.group),
    ) {
      item(key = "header") {
        GlLargeHeader(title = "Home", subtitle = instance?.name) {
          if (instance != null) {
            GlIconAction(Icons.Outlined.Search, "Search", onClick = onOpenSearch)
            GlIconAction(Icons.Outlined.Sync, "Refresh", onClick = onRefresh, enabled = !state.refreshing)
            IconButton(onClick = onOpenProfile) {
              val user = state.currentUser.data
              Avatar(
                url = user?.avatarUrl,
                name = user?.name?.ifBlank { user.username } ?: instance.username.ifBlank { instance.name },
                size = 30.dp,
                modifier = Modifier.semantics { contentDescription = if (state.isSignedIn) "Your profile" else "Sign in" },
              )
            }
          }
        }
      }

      if (instance == null) {
        item(key = "onboarding") {
          EmptyState(
            icon = Icons.Outlined.CloudOff,
            title = "Add a GitLab account",
            body = "Sign in to GitLab.com or your company's server to see your issues, merge requests and pipelines.",
            actionLabel = "Add account",
            onAction = onAddServer,
          )
        }
        return@LazyColumn
      }

      if (state.sessionExpired || state.activeInstance?.authFailure == true) {
        item(key = "expired") {
          SessionBanner(
            text = "Your session expired. Sign in again to keep loading data.",
            actionLabel = "Sign in",
            onAction = onSignInAgain,
          )
        }
      } else if (!state.isSignedIn) {
        item(key = "public") {
          SessionBanner(
            text = "You're browsing as a guest. Sign in to see your issues, merge requests and to-dos.",
            actionLabel = "Sign in",
            onAction = onSignInAgain,
            informational = true,
          )
        }
      }

      if (state.isSignedIn) {
        if (!state.sessionExpired) {
          item(key = "attention") { Attention(state, onNavigate) }
        }
        item(key = "work-header") { GlSectionHeader("My work") }
        item(key = "work") { WorkGrid(state, onNavigate, onSwitchTab) }
      }

      // Without an account there is nothing starred; the feed holds popular public projects.
      val browsing = !state.isSignedIn
      item(key = "starred-header") { GlSectionHeader(if (browsing) "Popular projects" else "Favorites") }
      val starred = if (browsing) state.projects.data.take(8) else state.projects.data.filter { it.isStarred }
      when {
        state.projects.initialLoading -> item(key = "starred-loading") { LoadingState(label = "Loading projects") }
        state.projects.error != null && starred.isEmpty() -> item(key = "starred-error") {
          InlineError(
            message = state.projects.error,
            onRetry = onRefresh,
            modifier = Modifier.padding(horizontal = GlSpace.margin),
          )
        }
        starred.isEmpty() -> item(key = "starred-empty") {
          Column(Modifier.padding(horizontal = GlSpace.margin)) {
            Text(
              text = "Star the projects you work on to keep them one tap away.",
              style = Gl.type.bodySmall,
              color = Gl.colors.textSecondary,
            )
            Spacer(Modifier.height(GlSpace.tight))
            GlButton(
              text = "Browse projects",
              onClick = { onSwitchTab(BottomTab.PROJECTS) },
              kind = GlButtonKind.Secondary,
            )
          }
        }
        else -> items(starred, key = { "fav-${it.id}" }) { project ->
          FavoriteProjectRow(
            project = project,
            onClick = { onNavigate(ScreenDestination.ProjectDetail(project.id)) },
          )
        }
      }

      if (state.isSignedIn) {
        item(key = "activity-divider") { GlDivider(Modifier.padding(top = GlSpace.tight)) }
        item(key = "activity-header") { GlSectionHeader("Recent activity") }
        val activity = state.activity
        when {
          activity.initialLoading -> item(key = "activity-loading") { LoadingState(label = "Loading activity") }
          activity.error != null && activity.data.isEmpty() -> item(key = "activity-error") {
            InlineError(
              message = activity.error,
              onRetry = onRefresh,
              modifier = Modifier.padding(horizontal = GlSpace.margin),
            )
          }
          activity.data.isEmpty() -> item(key = "activity-empty") {
            Text(
              text = "Your recent activity on this server shows up here.",
              style = Gl.type.bodySmall,
              color = Gl.colors.textSecondary,
              modifier = Modifier.padding(horizontal = GlSpace.margin),
            )
          }
          else -> items(activity.data.take(8), key = { "event-${it.id}-${it.createdAt}" }) { event ->
            EventRow(
              event = event,
              onClick = event.destination()?.let { dest -> { onNavigate(dest) } },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SessionBanner(text: String, actionLabel: String, onAction: () -> Unit, informational: Boolean = false) {
  val c = Gl.colors
  Row(
    modifier = Modifier
      .padding(start = GlSpace.margin, end = GlSpace.margin, top = GlSpace.tight)
      .fillMaxWidth()
      .clip(RoundedCornerShape(8.dp))
      .background(if (informational) c.infoBg else c.warningBg)
      .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      if (informational) Icons.Outlined.Info else Icons.Outlined.ErrorOutline,
      contentDescription = null,
      tint = if (informational) c.info else c.warning,
      modifier = Modifier.size(18.dp),
    )
    Spacer(Modifier.width(8.dp))
    Text(text, style = Gl.type.meta, color = c.textPrimary, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
    TextButton(onClick = onAction) { Text(actionLabel, style = Gl.type.label, color = Gl.colors.accent) }
  }
}

// A successful rerun on the same ref supersedes a failure. A different project or
// branch never does. The feeds are partial, so do not advertise totals from them.
internal fun latestFailedPipeline(pipelines: List<GitLabPipeline>): GitLabPipeline? =
  pipelines.asSequence()
    .filter { it.id > 0 && it.projectId > 0 && it.ref.isNotBlank() }
    .sortedByDescending { it.id }
    .distinctBy { it.projectId to it.ref }
    .firstOrNull { it.status == "failed" }

internal fun reviewFor(userId: Long?, requests: List<GitLabMergeRequest>): GitLabMergeRequest? {
  if (userId == null || userId <= 0) return null
  return requests.firstOrNull { mr ->
    mr.projectId > 0 && mr.iid > 0 && mr.state == "opened" && !mr.draft && !mr.workInProgress &&
      mr.author.id != userId && mr.reviewers.any { it.id == userId }
  }
}

@Composable
private fun Attention(state: HomeUiSlice, onNavigate: (ScreenDestination) -> Unit) {
  val failure = remember(state.pipelines) {
    if (state.pipelines.error == null) latestFailedPipeline(state.pipelines.data) else null
  }
  val review = remember(state.currentUser, state.mergeRequests) {
    if (state.mergeRequests.error == null && state.currentUser.error == null) {
      reviewFor(state.currentUser.data?.id, state.mergeRequests.data)
    } else null
  }
  if (failure == null && review == null) return
  fun path(id: Long) = state.projects.data.firstOrNull { it.id == id }?.pathWithNamespace ?: "Project #$id"
  val c = Gl.colors
  GlSectionHeader("Needs attention")
  GlCard(Modifier.padding(horizontal = GlSpace.margin)) {
    if (failure != null) {
      GlRow(
        title = "Failed pipeline #${failure.id}",
        subtitle = "${path(failure.projectId)} · ${failure.ref}",
        leading = { IconTile(Icons.Outlined.ErrorOutline, tint = c.danger, background = c.dangerBg) },
        trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = c.textTertiary) },
        onClick = { onNavigate(ScreenDestination.PipelineDetail(failure.projectId, failure.id)) },
      )
    }
    if (failure != null && review != null) GlDivider(inset = 64.dp)
    if (review != null) {
      GlRow(
        title = "Review !${review.iid} · ${review.title}",
        titleMaxLines = 2,
        subtitle = path(review.projectId),
        leading = { IconTile(Icons.Outlined.MergeType, tint = c.merged, background = c.mergedBg) },
        trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = c.textTertiary) },
        onClick = { onNavigate(ScreenDestination.MergeRequestDetail(review.projectId, review.iid)) },
      )
    }
  }
}

private class WorkLink(
  val title: String,
  val icon: ImageVector,
  val feed: Loadable<out List<*>>,
  val onClick: () -> Unit,
)

@Composable
private fun WorkGrid(
  state: HomeUiSlice,
  onNavigate: (ScreenDestination) -> Unit,
  onSwitchTab: (BottomTab) -> Unit,
) {
  val links = listOf(
    WorkLink("Issues", Icons.Outlined.Adjust, state.issues) { onNavigate(ScreenDestination.IssuesList) },
    WorkLink("Merge requests", Icons.Outlined.MergeType, state.mergeRequests) { onNavigate(ScreenDestination.MergeRequestsList) },
    WorkLink("Pipelines", Icons.Outlined.PlayCircleOutline, state.pipelines) { onNavigate(ScreenDestination.PipelinesList) },
    WorkLink("Your projects", Icons.Outlined.Book, state.projects) { onSwitchTab(BottomTab.PROJECTS) },
    WorkLink("Groups", Icons.Outlined.Domain, state.groups) { onNavigate(ScreenDestination.GroupsList) },
    WorkLink("Snippets", Icons.Outlined.Code, state.snippets.items) { onNavigate(ScreenDestination.SnippetsList(null)) },
  )
  BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = GlSpace.margin)) {
    val width = maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f)
    val columns = when {
      width >= 650.dp -> 6
      width >= 320.dp -> 3
      width >= 200.dp -> 2
      else -> 1
    }
    Column(verticalArrangement = Arrangement.spacedBy(GlSpace.tight)) {
      links.chunked(columns).forEach { row ->
        Row(
          modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
          horizontalArrangement = Arrangement.spacedBy(GlSpace.tight),
        ) {
          row.forEach { link -> WorkTile(link, Modifier.weight(1f).fillMaxHeight()) }
        }
      }
    }
  }
}

@Composable
private fun WorkTile(link: WorkLink, modifier: Modifier) {
  val c = Gl.colors
  val shape = RoundedCornerShape(GlRadius.inner)
  val failed = link.feed.error != null && link.feed.data.isEmpty()
  Column(
    modifier.clip(shape).background(c.surface).border(1.dp, c.border, shape)
      .clickable(role = Role.Button, onClick = link.onClick)
      .padding(horizontal = 10.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Icon(link.icon, null, tint = c.accent, modifier = Modifier.size(22.dp))
      Spacer(Modifier.weight(1f))
      if (link.feed.initialLoading) LoadingPlaceholder()
      else if (failed) Icon(Icons.Outlined.ErrorOutline, "Unable to load. Open to try again.", tint = c.danger, modifier = Modifier.size(18.dp))
    }
    Text(link.title, style = Gl.type.label, color = c.textPrimary)
  }
}

@Composable
private fun FavoriteProjectRow(project: GitLabProject, onClick: () -> Unit) {
  val namespace = project.namespace?.name?.takeIf { it.isNotBlank() }
    ?: project.nameWithNamespace.substringBeforeLast("/", "").trim()
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick, role = Role.Button, onClickLabel = "Open ${project.name}")
      .heightIn(min = 64.dp)
      .padding(horizontal = GlSpace.margin, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    ProjectTile(project, size = 40.dp)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      if (namespace.isNotBlank()) {
        Text(namespace, style = Gl.type.bodySmall, color = Gl.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      Text(
        project.name,
        style = Gl.type.rowTitle.copy(fontWeight = FontWeight.SemiBold),
        color = Gl.colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      project.description?.trim()?.takeIf { it.isNotBlank() }?.let {
        Text(it, style = Gl.type.meta, color = Gl.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
    }
    if (project.starCount > 0) {
      Spacer(Modifier.width(12.dp))
      Icon(
        if (project.isStarred) Icons.Outlined.Star else Icons.Outlined.StarOutline,
        contentDescription = if (project.isStarred) "Starred project" else "Stars",
        tint = if (project.isStarred) Gl.colors.star else Gl.colors.textSecondary,
        modifier = Modifier.size(16.dp),
      )
      Spacer(Modifier.width(4.dp))
      Text(formatCompact(project.starCount), style = Gl.type.meta, color = Gl.colors.textSecondary)
    }
  }
}

/** Project avatar or its initial on a neutral tile. Shared by the project lists. */
@Composable
internal fun ProjectTile(project: GitLabProject, modifier: Modifier = Modifier, size: Dp = 36.dp) {
  val c = Gl.colors
  val shape = RoundedCornerShape(size / 4)
  // The initial sits underneath so a failed or private avatar still leaves a readable tile.
  Box(
    modifier = modifier.testTag(com.cboyxd.gitlab.ui.components.PERSONAL_IMAGE_TAG).size(size).clip(shape).background(c.surface2).border(1.dp, c.imageOutline, shape),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = project.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
      style = Gl.type.label,
      color = c.textSecondary,
    )
    if (!project.avatarUrl.isNullOrBlank()) {
      com.cboyxd.gitlab.ui.components.AvatarImage(
        url = project.avatarUrl,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}
