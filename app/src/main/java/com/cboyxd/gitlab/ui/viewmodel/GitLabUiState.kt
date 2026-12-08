package com.cboyxd.gitlab.ui.viewmodel

import com.cboyxd.gitlab.data.model.GitLabApprovals
import com.cboyxd.gitlab.data.model.GitLabAwardEmoji
import com.cboyxd.gitlab.data.model.GitLabBlobSearchResult
import com.cboyxd.gitlab.data.model.GitLabBranch
import com.cboyxd.gitlab.data.model.GitLabCiVariable
import com.cboyxd.gitlab.data.model.GitLabCommit
import com.cboyxd.gitlab.data.model.GitLabContributor
import com.cboyxd.gitlab.data.model.GitLabEnvironment
import com.cboyxd.gitlab.data.model.GitLabEvent
import com.cboyxd.gitlab.data.model.GitLabJob
import com.cboyxd.gitlab.data.model.GitLabLabel
import com.cboyxd.gitlab.data.model.GitLabMilestone
import com.cboyxd.gitlab.data.model.GitLabNoteSearchResult
import com.cboyxd.gitlab.data.model.GitLabRelease
import com.cboyxd.gitlab.data.model.GitLabSnippet
import com.cboyxd.gitlab.data.model.GitLabTag
import com.cboyxd.gitlab.data.repository.JobTrace
import com.cboyxd.gitlab.data.model.GitLabFileDiff
import com.cboyxd.gitlab.data.model.GitLabGroup
import com.cboyxd.gitlab.data.model.GitLabInstance
import com.cboyxd.gitlab.data.model.GitLabIssue
import com.cboyxd.gitlab.data.model.GitLabMergeRequest
import com.cboyxd.gitlab.data.model.GitLabNote
import com.cboyxd.gitlab.data.model.GitLabPipeline
import com.cboyxd.gitlab.data.model.GitLabProject
import com.cboyxd.gitlab.data.model.GitLabTreeItem
import com.cboyxd.gitlab.data.model.GitLabUser
import com.cboyxd.gitlab.data.model.GitLabUserStatus
import com.squareup.moshi.JsonClass

/**
 * A value that loads on its own: screens render data, a spinner, or an error with retry
 * independently of the rest of the screen.
 */
data class Loadable<T>(
  val data: T,
  val loading: Boolean = false,
  val error: String? = null,
  val loaded: Boolean = false,
) {
  /** First load in progress with nothing to show yet. */
  val initialLoading: Boolean get() = loading && !loaded

  fun start() = copy(loading = true, error = null)
  fun success(value: T) = copy(data = value, loading = false, error = null, loaded = true)
  fun failure(message: String) = copy(loading = false, error = message, loaded = true)
}

fun <T> emptyFeed(): Loadable<List<T>> = Loadable(emptyList())

sealed class ScreenDestination {
  data object MainTabs : ScreenDestination()
  data object UserProfile : ScreenDestination()
  data object Instances : ScreenDestination()
  data object NotificationSettings : ScreenDestination()
  data object NotificationDiagnostics : ScreenDestination()
  data object SecuritySettings : ScreenDestination()
  data object IssuesList : ScreenDestination()
  data object MergeRequestsList : ScreenDestination()
  data object PipelinesList : ScreenDestination()
  data object GroupsList : ScreenDestination()
  data class SnippetsList(val projectId: Long? = null) : ScreenDestination()
  data class SnippetDetail(val snippetId: Long, val projectId: Long? = null) : ScreenDestination()
  data class GroupProjects(val group: GitLabGroup) : ScreenDestination()
  data class ProjectDetail(val projectId: Long) : ScreenDestination()
  /** Repository browser; path and ref live in [ProjectDetailState]. */
  data class ProjectCode(val projectId: Long, val ref: String? = null, val path: String = "") : ScreenDestination()
  data class ProjectSectionList(val projectId: Long, val section: ProjectSection) : ScreenDestination()
  data class FileViewer(val projectId: Long, val filePath: String, val ref: String? = null, val snippetId: Long? = null) : ScreenDestination()
  data class CommitDetail(val projectId: Long, val sha: String) : ScreenDestination()
  /**
   * The "Run pipeline" form for a project. [entryId] tells two openings of the same project's form
   * apart, so a request started from one never lands on another.
   */
  data class RunPipeline(val projectId: Long, val entryId: Long = 0) : ScreenDestination() {
    companion object {
      private val nextEntryId = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())

      /** A form entry no earlier one in this process, or in a restored back stack, shares. */
      fun open(projectId: Long) = RunPipeline(projectId, nextEntryId.incrementAndGet())
    }
  }
  data class PipelineDetail(val projectId: Long, val pipelineId: Long) : ScreenDestination()
  data class JobDetail(val projectId: Long, val jobId: Long) : ScreenDestination()
  data class ReleaseDetail(val projectId: Long, val tagName: String) : ScreenDestination()
  /** A person; [userId] 0 means "look up by [username]" (from an @mention). */
  data class UserDetail(val userId: Long, val username: String = "") : ScreenDestination()
  data class Search(val projectId: Long? = null, val projectName: String? = null) : ScreenDestination()
  data class IssueDetail(val projectId: Long, val iid: Long) : ScreenDestination()
  data class MergeRequestDetail(val projectId: Long, val iid: Long) : ScreenDestination()
}

enum class BottomTab(val title: String) {
  HOME("Home"),
  PROJECTS("Projects"),
  INBOX("Inbox")
}

/**
 * Stored by Moshi in the offline snapshot ([GitLabNotification.type]). Moshi reads enum constants by their field
 * names, and its bundled R8 rule keeps those names only on enums annotated with @JsonClass. Without it the minified
 * release renamed `ISSUE` and every dashboard refresh crashed with "Missing field in NotificationType".
 */
@JsonClass(generateAdapter = false)
enum class NotificationType {
  ISSUE,
  MERGE_REQUEST,
  PIPELINE,
  MENTION,
  DISCUSSION
}

enum class InboxFilter(val label: String) {
  ALL("All"),
  UNREAD("To do"),
  ASSIGNED("Assigned"),
  MENTIONED("Mentioned")
}

enum class InboxTypeFilter(val label: String, val apiType: String?) {
  ALL("All types", null),
  ISSUE("Issues", "Issue"),
  MERGE_REQUEST("Merge requests", "MergeRequest"),
}

@JsonClass(generateAdapter = true)
data class GitLabNotification(
  val id: String,
  val type: NotificationType,
  val title: String,
  val projectPath: String,
  val authorName: String,
  val authorUsername: String,
  val authorAvatarUrl: String?,
  val timestamp: String,
  val isUnread: Boolean,
  val actionName: String,
  val targetType: String?,
  val targetProjectId: Long?,
  val targetIid: Long?,
  val targetUrl: String?,
  val subtitle: String = "",
  val statusBadge: String? = null
)

data class LoginState(
  val inProgress: Boolean = false,
  val needsTwoFactor: Boolean = false,
  val awaitingBrowser: Boolean = false,
  val message: String? = null,
  val isError: Boolean = false,
  val finished: Boolean = false
)

/** Lists reachable from a project's page, GitHub style. */
enum class ProjectSection(val title: String) {
  ISSUES("Issues"),
  MERGE_REQUESTS("Merge requests"),
  PIPELINES("Pipelines"),
  ENVIRONMENTS("Environments"),
  CI_VARIABLES("CI/CD variables"),
  COMMITS("Commits"),
  BRANCHES("Branches"),
  TAGS("Tags"),
  RELEASES("Releases"),
  CONTRIBUTORS("Contributors"),
  ACTIVITY("Activity"),
}

data class ProjectDetailState(
  val projectId: Long = 0,
  val project: Loadable<GitLabProject?> = Loadable(null),
  val readme: Loadable<String?> = Loadable(null),
  val languages: Loadable<List<Pair<String, Double>>> = emptyFeed(),
  /** Exact open issue and merge request counts for the page's rows. */
  val counts: Loadable<com.cboyxd.gitlab.data.model.ProjectCounts?> = Loadable(null),
  /** Branch or tag the code browser, commits and README follow. Null means the default branch. */
  val ref: String? = null,
  val treePath: String = "",
  val tree: Loadable<List<GitLabTreeItem>> = emptyFeed(),
  val treeTotalCount: Int? = null,
  val treeTruncated: Boolean = false,
  val issues: Loadable<List<GitLabIssue>> = emptyFeed(),
  val mergeRequests: Loadable<List<GitLabMergeRequest>> = emptyFeed(),
  val pipelines: Loadable<List<GitLabPipeline>> = emptyFeed(),
  val environments: Loadable<List<GitLabEnvironment>> = emptyFeed(),
  val ciVariables: Loadable<List<GitLabCiVariable>> = emptyFeed(),
  val commits: Loadable<List<GitLabCommit>> = emptyFeed(),
  val branches: Loadable<List<GitLabBranch>> = emptyFeed(),
  val tags: Loadable<List<GitLabTag>> = emptyFeed(),
  val releases: Loadable<List<GitLabRelease>> = emptyFeed(),
  val contributors: Loadable<List<GitLabContributor>> = emptyFeed(),
  val events: Loadable<List<GitLabEvent>> = emptyFeed(),
  /** Server-side state filter of [issues]: "opened", "closed" or "all". */
  val issueState: String = "opened",
  val issuesNextPage: Int? = null,
  /** Exact totals per issue state; a state is missing when the server didn't say. */
  val issueCounts: Map<String, Int> = emptyMap(),
  /** Server-side state filter of [mergeRequests]: "opened", "merged", "closed" or "all". */
  val mergeRequestState: String = "opened",
  val mergeRequestsNextPage: Int? = null,
  val mergeRequestCounts: Map<String, Int> = emptyMap(),
  val pipelinesNextPage: Int? = null,
  val commitsNextPage: Int? = null,
  /** A "Load more" request for a paged project section is running. */
  val loadingMore: Boolean = false,
  /** The last "Load more" failed: the list waits for a tap instead of retrying as it scrolls. */
  val loadMoreFailed: Boolean = false,
) {
  val effectiveRef: String? get() = ref ?: project.data?.defaultBranch
  val webUrl: String? get() = project.data?.webUrl?.takeIf { it.isNotBlank() }
}

data class CommitDetailState(
  val projectId: Long = 0,
  val sha: String = "",
  val commit: Loadable<GitLabCommit?> = Loadable(null),
  val diffs: Loadable<List<GitLabFileDiff>> = emptyFeed(),
  val diffsTotalCount: Int? = null,
  val diffsTruncated: Boolean = false,
)

data class PipelineDetailState(
  val projectId: Long = 0,
  val pipelineId: Long = 0,
  val pipeline: Loadable<GitLabPipeline?> = Loadable(null),
  val jobs: Loadable<List<GitLabJob>> = emptyFeed(),
  val busy: Boolean = false,
)

data class JobDetailState(
  val projectId: Long = 0,
  val jobId: Long = 0,
  val job: Loadable<GitLabJob?> = Loadable(null),
  val trace: Loadable<JobTrace?> = Loadable(null),
  val busy: Boolean = false,
)

data class UserDetailState(
  val userId: Long = 0,
  val username: String = "",
  val user: Loadable<GitLabUser?> = Loadable(null),
  val projects: Loadable<List<GitLabProject>> = emptyFeed(),
  val events: Loadable<List<GitLabEvent>> = emptyFeed(),
)

data class GroupDetailState(
  val group: GitLabGroup? = null,
  val details: Loadable<GitLabGroup?> = Loadable(null),
  val subgroups: Loadable<List<GitLabGroup>> = emptyFeed(),
  val projects: Loadable<List<GitLabProject>> = emptyFeed(),
)

enum class SearchScope(val title: String) {
  PROJECTS("Projects"),
  ISSUES("Issues"),
  MERGE_REQUESTS("Merge requests"),
  BLOBS("Code"),
  COMMITS("Commits"),
  NOTES("Comments"),
  USERS("People"),
}

data class SearchState(
  val query: String = "",
  val scope: SearchScope = SearchScope.PROJECTS,
  val projectId: Long? = null,
  val projectName: String? = null,
  val projects: Loadable<List<GitLabProject>> = emptyFeed(),
  val issues: Loadable<List<GitLabIssue>> = emptyFeed(),
  val mergeRequests: Loadable<List<GitLabMergeRequest>> = emptyFeed(),
  val blobs: Loadable<List<GitLabBlobSearchResult>> = emptyFeed(),
  val commits: Loadable<List<GitLabCommit>> = emptyFeed(),
  val notes: Loadable<List<GitLabNoteSearchResult>> = emptyFeed(),
  val users: Loadable<List<GitLabUser>> = emptyFeed(),
)

data class FileState(
  val projectId: Long = 0,
  val path: String = "",
  val content: Loadable<String?> = Loadable(null),
  val ref: String? = null,
  val snippetId: Long? = null,
  val snippetWebUrl: String? = null,
)

data class IssueDetailState(
  val projectId: Long = 0,
  val iid: Long = 0,
  val issue: Loadable<GitLabIssue?> = Loadable(null),
  val notes: Loadable<List<GitLabNote>> = emptyFeed(),
  val awardEmojis: List<GitLabAwardEmoji> = emptyList(),
  val awardEmojisLoaded: Boolean = false,
  val noteAwardEmojis: Map<Long, List<GitLabAwardEmoji>> = emptyMap(),
  val togglingReactions: Set<String> = emptySet(),
  val busy: Boolean = false,
  val posting: Boolean = false,
)

data class MergeRequestDetailState(
  val projectId: Long = 0,
  val iid: Long = 0,
  val mergeRequest: Loadable<GitLabMergeRequest?> = Loadable(null),
  val diffs: Loadable<List<GitLabFileDiff>> = emptyFeed(),
  val diffsTotalCount: Int? = null,
  val diffsTruncated: Boolean = false,
  val notes: Loadable<List<GitLabNote>> = emptyFeed(),
  val discussions: Loadable<List<com.cboyxd.gitlab.data.model.GitLabDiscussion>> = emptyFeed(),
  val discussionsTotalCount: Int? = null,
  val discussionsTruncated: Boolean = false,
  val discussionDiffs: Map<String, GitLabFileDiff> = emptyMap(),
  val commits: Loadable<List<GitLabCommit>> = emptyFeed(),
  val pipelines: Loadable<List<GitLabPipeline>> = emptyFeed(),
  val approvals: Loadable<GitLabApprovals?> = Loadable(null),
  val awardEmojis: List<GitLabAwardEmoji> = emptyList(),
  val awardEmojisLoaded: Boolean = false,
  val noteAwardEmojis: Map<Long, List<GitLabAwardEmoji>> = emptyMap(),
  val togglingReactions: Set<String> = emptySet(),
  val busy: Boolean = false,
  val posting: Boolean = false,
  /** Threads whose resolve or unresolve request is running. */
  val resolvingThreads: Set<String> = emptySet(),
)

/** An in-flight write only lives as long as its session, never in saved UI state. */
sealed interface FormSubmission {
  data object Idle : FormSubmission
  data object Pending : FormSubmission
  data object Succeeded : FormSubmission
  data class Failed(val message: String) : FormSubmission
}

data class GitLabUiState(
  /** False until saved accounts have been read from encrypted storage. */
  val bootstrapped: Boolean = false,
  val storageError: String? = null,
  val activeInstance: GitLabInstance? = null,
  val savedInstances: List<GitLabInstance> = emptyList(),
  val gitLabComClientId: String = "",
  val sessionExpired: Boolean = false,

  val currentTab: BottomTab = BottomTab.HOME,
  val backStack: List<ScreenDestination> = emptyList(),
  val pendingDestination: ScreenDestination? = null,

  val refreshing: Boolean = false,
  val currentUser: Loadable<GitLabUser?> = Loadable(null),
  val userStatus: GitLabUserStatus? = null,
  val profileReadme: String? = null,
  val projects: Loadable<List<GitLabProject>> = emptyFeed(),
  val groups: Loadable<List<GitLabGroup>> = emptyFeed(),
  val issues: Loadable<List<GitLabIssue>> = emptyFeed(),
  val issuesTruncated: Boolean = false,
  val mergeRequests: Loadable<List<GitLabMergeRequest>> = emptyFeed(),
  val mergeRequestsTruncated: Boolean = false,
  val pipelines: Loadable<List<GitLabPipeline>> = emptyFeed(),
  val pipelinesTruncated: Boolean = false,
  val notifications: Loadable<List<GitLabNotification>> = emptyFeed(),
  val inboxFilter: InboxFilter = InboxFilter.ALL,
  val inboxTypeFilter: InboxTypeFilter = InboxTypeFilter.ALL,
  val inboxProjectId: Long? = null,
  val inboxAuthorId: Long? = null,

  val searchQuery: String = "",
  val searchResults: Loadable<List<GitLabProject>> = emptyFeed(),
  val group: GroupDetailState = GroupDetailState(),
  val activity: Loadable<List<GitLabEvent>> = emptyFeed(),
  val pendingStars: Set<Long> = emptySet(),

  val createProjectSubmission: FormSubmission = FormSubmission.Idle,
  /** The New issue and New merge request sheets: owned here so a rotation neither repeats nor loses a request. */
  val createIssueSubmission: FormSubmission = FormSubmission.Idle,
  val createMergeRequestSubmission: FormSubmission = FormSubmission.Idle,
  /** Run pipeline requests by the form entry that made them: one entry never blocks another. */
  val runPipelineSubmissions: Map<ScreenDestination.RunPipeline, FormSubmission> = emptyMap(),

  val project: ProjectDetailState = ProjectDetailState(),
  val file: FileState = FileState(),
  val issueDetail: IssueDetailState = IssueDetailState(),
  val mergeRequestDetail: MergeRequestDetailState = MergeRequestDetailState(),
  val commitDetail: CommitDetailState = CommitDetailState(),
  val pipelineDetail: PipelineDetailState = PipelineDetailState(),
  val jobDetail: JobDetailState = JobDetailState(),
  val userDetail: UserDetailState = UserDetailState(),
  val search: SearchState = SearchState(),
  val snippets: SnippetsState = SnippetsState(),
  val snippetDetail: SnippetDetailState = SnippetDetailState(),
  /** Label colors per project id, fetched once per project. */
  val labels: Map<Long, Map<String, GitLabLabel>> = emptyMap(),
  val isOffline: Boolean = false,
  val offlineSnapshotSavedAtMs: Long? = null,
  val recentIssues: List<GitLabIssue> = emptyList(),
  val recentMergeRequests: List<GitLabMergeRequest> = emptyList(),
  val projectMembers: Map<Long, Loadable<List<GitLabUser>>> = emptyMap(),
  val projectMilestones: Map<Long, Loadable<List<GitLabMilestone>>> = emptyMap(),
  val drafts: Map<String, String> = emptyMap(),

  val loginState: LoginState = LoginState(),
) {
  val destination: ScreenDestination get() = backStack.lastOrNull() ?: ScreenDestination.MainTabs
  val isSignedIn: Boolean get() = activeInstance?.token?.isNotBlank() == true
  val unreadCount: Int get() = notifications.data.count { it.isUnread }
}

data class SnippetsState(
  val projectId: Long? = null,
  val items: Loadable<List<GitLabSnippet>> = emptyFeed(),
)

data class SnippetDetailState(
  val snippetId: Long = 0,
  val projectId: Long? = null,
  val snippet: Loadable<GitLabSnippet?> = Loadable(null),
  val rawContent: Loadable<String?> = Loadable(null),
)

/** One-off message shown as a snackbar. Errors with an action stay until dismissed. */
data class UiMessage(
  val text: String,
  val isError: Boolean = false,
  val actionLabel: String? = null,
  val action: (() -> Unit)? = null,
)
