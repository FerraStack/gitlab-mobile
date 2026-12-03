package com.cboyxd.gitlab.ui.viewmodel

import android.app.Application
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.cboyxd.gitlab.GitLabApplication
import com.cboyxd.gitlab.data.api.GitLabApiClient
import com.cboyxd.gitlab.data.api.GitLabApiException
import com.cboyxd.gitlab.data.api.formatGitLabTime
import com.cboyxd.gitlab.data.auth.GitLabAuth
import com.cboyxd.gitlab.data.auth.GitLabAuthException
import com.cboyxd.gitlab.data.auth.GitLabSessionTokens
import com.cboyxd.gitlab.data.auth.GitLabTokenRevoker
import com.cboyxd.gitlab.data.auth.GitLabOAuth
import com.cboyxd.gitlab.data.auth.GitLabPasswordLogin
import com.cboyxd.gitlab.data.auth.PasswordLoginOutcome
import com.cboyxd.gitlab.data.model.GitLabAwardEmoji
import com.cboyxd.gitlab.data.model.GitLabGroup
import com.cboyxd.gitlab.data.model.GitLabInstance
import com.cboyxd.gitlab.data.model.GitLabIssue
import com.cboyxd.gitlab.data.model.GitLabIssueUpdate
import com.cboyxd.gitlab.data.model.GitLabMergeRequest
import com.cboyxd.gitlab.data.model.GitLabPipeline
import com.cboyxd.gitlab.data.model.GitLabProject
import com.cboyxd.gitlab.data.model.GitLabTodo
import com.cboyxd.gitlab.data.repository.GitLabRepository
import com.cboyxd.gitlab.data.storage.AppLockPolicy
import com.cboyxd.gitlab.data.storage.AppPreferencesStore
import com.cboyxd.gitlab.data.storage.DashboardSnapshot
import com.cboyxd.gitlab.data.storage.InstanceStore
import com.cboyxd.gitlab.data.storage.OfflineSnapshotStore
import com.cboyxd.gitlab.data.storage.SecurityPreferences
import com.cboyxd.gitlab.notifications.GitLabNotifications
import com.cboyxd.gitlab.notifications.NotificationStore
import com.cboyxd.gitlab.widget.GitLabWidgetProvider
import com.cboyxd.gitlab.widget.WidgetPipelineSummary
import com.cboyxd.gitlab.widget.WidgetStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

/**
 * Single owner of app state.
 *
 * Everything that talks to a server runs in [session], a scope that is cancelled and replaced
 * whenever the active server changes, so a slow response from the previous server can never land
 * in the new one's state. Storage (Keystore + SharedPreferences) only runs on [Dispatchers.IO].
 * State updates never suspend: values are computed first, then written with a pure `update {}`.
 */
class GitLabViewModel(
  application: Application,
  private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : AndroidViewModel(application) {

  private val store = InstanceStore.get(application)
  private val snapshotStore = OfflineSnapshotStore(application)
  private val prefsStore = AppPreferencesStore.get(application)
  private val repository = GitLabRepository()

  val securityPreferences: StateFlow<SecurityPreferences> = prefsStore.preferences
  private val _appLocked = MutableStateFlow(prefsStore.preferences.value.appLockEnabled)
  val appLocked: StateFlow<Boolean> = _appLocked.asStateFlow()
  private var backgroundedAtMs: Long = 0L
  private var firstForeground: Boolean = true
  private var wasOffline: Boolean = false

  private val _uiState = MutableStateFlow(GitLabUiState())
  val uiState: StateFlow<GitLabUiState> = _uiState.asStateFlow()

  private val _messages = Channel<UiMessage>(Channel.BUFFERED)
  val messages: Flow<UiMessage> = _messages.receiveAsFlow()

  /** URLs to open outside the app (browser), e.g. a link the app has no screen for. */
  private val _externalLinks = Channel<String>(Channel.BUFFERED)
  val externalLinks: Flow<String> = _externalLinks.receiveAsFlow()

  private var session: CoroutineScope = newSession()
  private var dashboardJob: Job? = null
  private var searchJob: Job? = null
  private var issueJob: Job? = null
  private var navigationJob: Job? = null
  private val _foreground = MutableStateFlow(true)

  fun setForeground(foreground: Boolean) {
    _foreground.value = foreground
  }
  private val pendingDone = mutableMapOf<String, Job>()
  private var pendingMarkAllJob: Job? = null
  private var pendingMarkAllIds: Set<String> = emptySet()
  internal var todoUndoDelayMs: Long = 5_000L

  fun onAppForegrounded(nowMs: Long = System.currentTimeMillis()) {
    val prefs = prefsStore.preferences.value
    val isInitial = firstForeground
    firstForeground = false
    if (AppLockPolicy.shouldLock(prefs.appLockEnabled, backgroundedAtMs, nowMs, prefs.lockTimeout, isInitial)) {
      _appLocked.value = true
    }
    backgroundedAtMs = 0L
  }

  fun onAppBackgrounded(nowMs: Long = System.currentTimeMillis()) {
    if (backgroundedAtMs == 0L) {
      backgroundedAtMs = nowMs
    }
  }

  fun unlockApp() {
    _appLocked.value = false
    backgroundedAtMs = 0L
  }

  internal fun onConnectivityChanged(online: Boolean) {
    val reconnected = wasOffline && online
    wasOffline = !online
    _uiState.update { it.copy(isOffline = !online) }
    if (reconnected) {
      refreshActiveScreen()
    }
  }

  private val host = object : SessionHost {
    override val repository: GitLabRepository get() = this@GitLabViewModel.repository
    override val session: CoroutineScope get() = this@GitLabViewModel.session
    override val state: MutableStateFlow<GitLabUiState> get() = _uiState
    override val foreground: StateFlow<Boolean> get() = _foreground.asStateFlow()
    override suspend fun <T> api(block: suspend (GitLabInstance) -> Result<T>): Result<T> = this@GitLabViewModel.api(block)
    override fun notify(text: String) {
      this@GitLabViewModel.notify(text)
    }
    override fun notifyError(text: String, retryAction: (() -> Unit)?) {
      this@GitLabViewModel.notifyError(text, retryAction)
    }
    override fun navigateTo(destination: ScreenDestination) {
      this@GitLabViewModel.navigateTo(destination)
    }
    override fun openExternal(url: String) {
      _externalLinks.trySend(url)
    }
  }

  /** Project page, lists, code browser, files and commits. */
  val code = ProjectFeature(host)

  /** Merge request detail and actions. */
  val review = ReviewFeature(host) { projectId -> code.ensureLabels(projectId) }

  /** Pipeline and job detail. */
  val ci = PipelineFeature(host)

  /** Groups, people, search and in-app links. */
  val explore = ExploreFeature(host)

  /** Personal and project snippets. */
  val snippet = SnippetFeature(host)

  private var passwordLogin: GitLabPasswordLogin? = null
  private var pendingServerName: String = ""
  private var pendingServerUrl: String = ""

  init {
    val app = getApplication<Application>() as? GitLabApplication
    if (app != null) {
      wasOffline = !app.online.value
      _uiState.update { it.copy(isOffline = wasOffline) }
      viewModelScope.launch {
        app.online.collect { online -> onConnectivityChanged(online) }
      }
    }
    viewModelScope.launch {
      prefsStore.preferences.collect { prefs ->
        if (!prefs.appLockEnabled) _appLocked.value = false
      }
    }
    viewModelScope.launch {
      uiState.map { it.mergeRequestDetail.mergeRequest.data }.distinctUntilChanged().collect { mr ->
        val instanceId = _uiState.value.activeInstance?.id ?: return@collect
        if (mr != null && !_uiState.value.isOffline) {
          _uiState.update { s ->
            val updated = (listOf(mr) + s.recentMergeRequests.filterNot { it.projectId == mr.projectId && it.iid == mr.iid }).take(15)
            s.copy(recentMergeRequests = updated)
          }
          withContext(Dispatchers.IO) { snapshotStore.recordRecentMergeRequest(instanceId, mr) }
        }
      }
    }
    bootstrap()
  }

  private fun newSession() = CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext.job))

  private fun resetSession() {
    pendingDone.values.forEach { it.cancel() }
    pendingDone.clear()
    pendingMarkAllJob?.cancel()
    pendingMarkAllJob = null
    pendingMarkAllIds = emptySet()
    session.cancel()
    session = newSession()
    navigationJob = null
    dashboardJob = null
    searchJob = null
    issueJob = null
    code.reset()
    review.reset()
    ci.reset()
    explore.reset()
    snippet.reset()
  }

  private fun persistNavState(state: GitLabUiState = _uiState.value) {
    val instanceId = state.activeInstance?.id ?: return
    savedStateHandle[KEY_NAV_STATE] = NavigationStateCodec.encode(
      PersistedNavState(
        instanceId = instanceId,
        tab = state.currentTab,
        backStack = state.backStack,
      )
    )
  }

  private fun GitLabUiState.withSnapshot(snapshot: DashboardSnapshot?): GitLabUiState {
    if (snapshot == null) return this
    return copy(
      offlineSnapshotSavedAtMs = snapshot.savedAtMs,
      currentUser = if (snapshot.currentUser != null) Loadable(snapshot.currentUser, loaded = true) else currentUser,
      userStatus = snapshot.userStatus ?: userStatus,
      profileReadme = snapshot.profileReadme ?: profileReadme,
      projects = Loadable(snapshot.projects, loaded = true),
      groups = Loadable(snapshot.groups, loaded = true),
      issues = Loadable(snapshot.issues, loaded = true),
      mergeRequests = Loadable(snapshot.mergeRequests, loaded = true),
      pipelines = Loadable(snapshot.pipelines, loaded = true),
      notifications = Loadable(snapshot.notifications, loaded = true),
      activity = Loadable(snapshot.activity, loaded = true),
      recentIssues = snapshot.recentIssues,
      recentMergeRequests = snapshot.recentMergeRequests,
    )
  }

  private fun bootstrap() {
    viewModelScope.launch {
      val loaded = runStorage {
        val instances = store.getInstances()
        val active = store.getActiveInstance()
        val clientId = store.getGitLabComClientId()
        val effective = active ?: GitLabAuth.GUEST
        val snapshot = snapshotStore.read(effective.id)
        BootstrapData(instances, effective, clientId, snapshot)
      }
      loaded.fold(
        onSuccess = { (instances, effective, clientId, snapshot) ->
          val restored = NavigationStateCodec.decode(savedStateHandle.get<String>(KEY_NAV_STATE))
            ?.takeIf { it.instanceId == effective.id }
          _uiState.update {
            it.copy(
              bootstrapped = true,
              savedInstances = instances,
              activeInstance = effective,
              gitLabComClientId = clientId,
              storageError = null,
              currentTab = restored?.tab ?: BottomTab.HOME,
              backStack = restored?.backStack.orEmpty(),
            ).withSnapshot(snapshot)
          }
          val top = restored?.backStack?.lastOrNull()
          if (top != null) {
            ci.onDestinationChanged(top)
            load(top, force = true)
          }
          refreshDashboard()
        },
        onFailure = { error ->
          _uiState.update { it.copy(bootstrapped = true, storageError = error.message ?: "Unable to read saved accounts.") }
        }
      )
    }
  }

  private data class BootstrapData(
    val instances: List<GitLabInstance>,
    val active: GitLabInstance,
    val clientId: String,
    val snapshot: DashboardSnapshot?,
  )

  fun retryBootstrap() {
    _uiState.update { it.copy(bootstrapped = false, storageError = null) }
    bootstrap()
  }

  /** Recovery when saved accounts can't be decrypted: forget them and start as a guest. */
  fun resetSavedAccounts() {
    viewModelScope.launch {
      runStorage {
        store.resetAll()
        snapshotStore.clearAll()
        GitLabApiClient.clearDiskCache()
      }
      savedStateHandle.remove<String>(KEY_NAV_STATE)
      retryBootstrap()
    }
  }

  // -------------------------------------------------------------------------------------------
  // Navigation
  // -------------------------------------------------------------------------------------------

  fun switchTab(tab: BottomTab) {
    navigationJob?.cancel()
    _uiState.update { it.copy(currentTab = tab, backStack = emptyList(), pendingDestination = null) }
    persistNavState()
    ci.onDestinationChanged(ScreenDestination.MainTabs)
  }

  fun navigateTo(destination: ScreenDestination) {
    navigationJob?.cancel()
    if (destination == ScreenDestination.MainTabs) {
      _uiState.update { it.copy(backStack = emptyList(), pendingDestination = null) }
      persistNavState()
      ci.onDestinationChanged(destination)
      return
    }
    if (_uiState.value.destination == destination) {
      _uiState.update { it.copy(pendingDestination = null) }
      return
    }
    _uiState.update { it.copy(pendingDestination = destination) }
    ci.onDestinationChanged(destination)
    load(destination, force = true)
    navigationJob = session.launch {
      _uiState.first { readyToOpen(it, destination) }
      _uiState.update {
        if (it.pendingDestination == destination) it.copy(backStack = it.backStack + destination, pendingDestination = null) else it
      }
      persistNavState()
    }
  }

  private fun readyToOpen(s: GitLabUiState, d: ScreenDestination): Boolean {
    fun ready(vararg values: Loadable<*>): Boolean = values.all { it.loaded && !it.loading }
    val p = s.project
    return when (d) {
      is ScreenDestination.ProjectDetail -> p.project.error != null || ready(p.project, p.counts, p.readme, p.languages, p.releases)
      is ScreenDestination.ProjectCode -> p.project.error != null || ready(p.tree)
      is ScreenDestination.ProjectSectionList -> p.project.error != null || ready(when (d.section) {
        ProjectSection.ISSUES -> p.issues
        ProjectSection.MERGE_REQUESTS -> p.mergeRequests
        ProjectSection.PIPELINES -> p.pipelines
        ProjectSection.ENVIRONMENTS -> p.environments
        ProjectSection.CI_VARIABLES -> p.ciVariables
        ProjectSection.COMMITS -> p.commits
        ProjectSection.BRANCHES -> p.branches
        ProjectSection.TAGS -> p.tags
        ProjectSection.RELEASES -> p.releases
        ProjectSection.CONTRIBUTORS -> p.contributors
        ProjectSection.ACTIVITY -> p.events
      })
      is ScreenDestination.ReleaseDetail -> p.project.error != null || ready(p.releases)
      is ScreenDestination.SnippetsList -> ready(s.snippets.items)
      is ScreenDestination.SnippetDetail -> ready(s.snippetDetail.snippet, s.snippetDetail.rawContent)
      is ScreenDestination.FileViewer -> ready(s.file.content)
      is ScreenDestination.CommitDetail -> ready(s.commitDetail.commit, s.commitDetail.diffs)
      is ScreenDestination.PipelineDetail -> ready(s.pipelineDetail.pipeline, s.pipelineDetail.jobs)
      is ScreenDestination.JobDetail -> ready(s.jobDetail.job, s.jobDetail.trace)
      is ScreenDestination.IssueDetail -> ready(s.issueDetail.issue, s.issueDetail.notes)
      is ScreenDestination.MergeRequestDetail -> mergeRequestReadyToOpen(s.mergeRequestDetail)
      is ScreenDestination.UserDetail -> s.userDetail.run { ready(user, projects, events) }
      is ScreenDestination.GroupProjects -> s.group.run { ready(details, subgroups, projects) }
      else -> true
    }
  }

  /** Returns false when already at the root so the activity can finish. */
  fun navigateBack(): Boolean {
    if (_uiState.value.pendingDestination != null) {
      navigationJob?.cancel()
      _uiState.update { it.copy(pendingDestination = null) }
      ci.onDestinationChanged(_uiState.value.destination)
      return true
    }
    val state = _uiState.value
    val current = state.destination
    if (current is ScreenDestination.ProjectCode && state.project.treePath.isNotEmpty()) {
      code.openPath(state.project.treePath.substringBeforeLast('/', ""))
      return true
    }
    if (state.backStack.isEmpty()) return false
    val remaining = state.backStack.dropLast(1)
    val next = remaining.lastOrNull() ?: ScreenDestination.MainTabs
    navigationJob?.cancel()
    _uiState.update { it.copy(pendingDestination = next) }
    ci.onDestinationChanged(next)
    load(next, force = false)
    navigationJob = session.launch {
      _uiState.first { readyToOpen(it, next) }
      _uiState.update { if (it.pendingDestination == next) it.copy(backStack = remaining, pendingDestination = null) else it }
      persistNavState()
    }
    return true
  }

  /** Refreshes the currently visible screen (for instance, right after reconnecting). */
  fun refreshActiveScreen() {
    val state = _uiState.value
    if (!state.bootstrapped) return
    when (val current = state.destination) {
      ScreenDestination.MainTabs,
      ScreenDestination.IssuesList,
      ScreenDestination.MergeRequestsList,
      ScreenDestination.PipelinesList,
      ScreenDestination.GroupsList,
      ScreenDestination.UserProfile -> refreshDashboard(userInitiated = false)
      else -> load(current, force = true)
    }
  }

  /** Loads what a destination shows, unless it already holds that entity. */
  private fun load(destination: ScreenDestination, force: Boolean) {
    val state = _uiState.value
    val projectLoaded = { id: Long -> state.project.projectId == id }
    when (destination) {
      is ScreenDestination.ProjectDetail ->
        if (force || !projectLoaded(destination.projectId)) code.open(destination.projectId)
      is ScreenDestination.ProjectCode -> {
        if (!projectLoaded(destination.projectId)) code.open(destination.projectId)
        if (destination.ref != null || destination.path.isNotEmpty()) {
          code.openCodeDestination(destination.projectId, destination.ref, destination.path)
        } else {
          code.ensureTree()
        }
      }
      is ScreenDestination.ProjectSectionList -> {
        if (!projectLoaded(destination.projectId)) code.open(destination.projectId)
        // Entering a list shows what's cached and refreshes it; coming back to it keeps it as it was.
        code.loadSection(destination.section, force = force)
      }
      is ScreenDestination.RunPipeline ->
        if (force || !projectLoaded(destination.projectId)) code.open(destination.projectId)
      is ScreenDestination.ReleaseDetail -> {
        if (!projectLoaded(destination.projectId)) code.open(destination.projectId)
        code.loadSection(ProjectSection.RELEASES)
      }
      is ScreenDestination.SnippetsList ->
        snippet.loadList(destination.projectId, force = force)
      is ScreenDestination.SnippetDetail ->
        snippet.loadDetail(destination.snippetId, destination.projectId, force = force)
      is ScreenDestination.FileViewer -> {
        val snippetId = destination.snippetId
        if (snippetId != null) {
          if (force || state.file.projectId != destination.projectId || state.file.snippetId != snippetId) {
            code.loadSnippet(destination.projectId, snippetId)
          }
        } else if (force || state.file.projectId != destination.projectId || state.file.path != destination.filePath || state.file.ref != destination.ref || state.file.snippetId != null) {
          code.loadFile(destination.projectId, destination.filePath, destination.ref)
        }
      }
      is ScreenDestination.CommitDetail ->
        if (force || state.commitDetail.projectId != destination.projectId || state.commitDetail.sha != destination.sha) {
          code.loadCommit(destination.projectId, destination.sha)
        }
      is ScreenDestination.PipelineDetail ->
        if (force || state.pipelineDetail.pipelineId != destination.pipelineId || state.pipelineDetail.pipeline.data?.status in setOf("running", "pending", "created")) {
          ci.loadPipeline(destination.projectId, destination.pipelineId)
        }
      is ScreenDestination.JobDetail ->
        if (force || state.jobDetail.jobId != destination.jobId || state.jobDetail.job.data?.status in setOf("running", "pending", "created")) {
          ci.loadJob(destination.projectId, destination.jobId)
        }
      is ScreenDestination.UserDetail ->
        if (force || state.userDetail.userId != destination.userId || state.userDetail.username != destination.username) {
          explore.loadUser(destination.userId, destination.username)
        }
      is ScreenDestination.Search ->
        if (state.search.projectId != destination.projectId) {
          explore.prepareSearch(destination.projectId, destination.projectName)
        }
      is ScreenDestination.IssueDetail ->
        if (force || state.issueDetail.projectId != destination.projectId || state.issueDetail.iid != destination.iid) {
          openIssue(destination.projectId, destination.iid)
        }
      is ScreenDestination.MergeRequestDetail ->
        if (force || state.mergeRequestDetail.projectId != destination.projectId || state.mergeRequestDetail.iid != destination.iid) {
          review.load(destination.projectId, destination.iid)
        }
      is ScreenDestination.GroupProjects ->
        if (force || state.group.group?.id != destination.group.id) explore.loadGroup(destination.group)
      else -> Unit
    }
  }

  fun openIssue(issue: GitLabIssue) {
    seedIssue(issue)
    navigateTo(ScreenDestination.IssueDetail(issue.projectId, issue.iid))
  }

  fun openIssueInPane(issue: GitLabIssue) {
    seedIssue(issue)
    openIssue(issue.projectId, issue.iid, seeded = true)
  }

  fun openMergeRequest(mr: GitLabMergeRequest) = review.open(mr)

  // -------------------------------------------------------------------------------------------
  // Dashboard
  // -------------------------------------------------------------------------------------------

  /** Loads every home section in parallel; each section publishes as soon as it arrives. */
  fun refreshDashboard(userInitiated: Boolean = false) {
    dashboardJob?.cancel()
    val instance = _uiState.value.activeInstance
    if (instance == null) {
      _uiState.update { clearedSessionState(it) }
      return
    }
    _uiState.update {
      it.copy(
        refreshing = userInitiated,
        currentUser = it.currentUser.start(),
        projects = it.projects.start(),
        groups = it.groups.start(),
        issues = it.issues.start(),
        mergeRequests = it.mergeRequests.start(),
        pipelines = it.pipelines.start(),
        notifications = it.notifications.start(),
        activity = if (instance.token.isBlank()) it.activity.success(emptyList()) else it.activity.start(),
      )
    }
    dashboardJob = session.launch {
      var reachedServer = false
      var anyFeedSucceeded = false
      var authFailed = false
      coroutineScope {
        launch {
          api { repository.getCurrentUser(it) }.fold(
            onSuccess = { user ->
              reachedServer = true
              anyFeedSucceeded = true
              _uiState.update { s -> s.copy(currentUser = s.currentUser.success(user)) }
              if (user != null) loadProfileExtras(user.username)
            },
            onFailure = { error ->
              authFailed = authFailed || error.isUnauthorized()
              _uiState.update { s -> s.copy(currentUser = s.currentUser.failure(error.userMessage())) }
            }
          )
        }
        launch {
          val projects = api { repository.getProjects(it) }
          projects.fold(
            onSuccess = { list ->
              reachedServer = true
              anyFeedSucceeded = true
              _uiState.update { s -> s.copy(projects = s.projects.success(list)) }
            },
            onFailure = { error -> _uiState.update { s -> s.copy(projects = s.projects.failure(error.userMessage())) } }
          )
          // Anonymous sessions have no "my pipelines"; skip the fan-out over popular projects.
          val pipelines = if (instance.token.isBlank()) Result.success(com.cboyxd.gitlab.data.repository.PagedSlice(emptyList()))
          else projects.getOrNull()?.let { list -> api { repository.getRecentPipelinesPage(it, list) } }
            ?: Result.failure(projects.exceptionOrNull() ?: IllegalStateException())
          pipelines.fold(
            onSuccess = { slice ->
              _uiState.update { s -> s.copy(pipelines = s.pipelines.success(slice.items), pipelinesTruncated = slice.truncated) }
              syncWidgetPipelines()
            },
            onFailure = { error -> _uiState.update { s -> s.copy(pipelines = s.pipelines.failure(error.userMessage())) } }
          )
        }
        launch {
          api { repository.getMyIssuesPage(it) }.fold(
            onSuccess = { slice ->
              anyFeedSucceeded = true
              _uiState.update { s -> s.copy(issues = s.issues.success(slice.items), issuesTruncated = slice.truncated) }
            },
            onFailure = { error -> _uiState.update { s -> s.copy(issues = s.issues.failure(error.userMessage())) } }
          )
        }
        launch {
          api { repository.getMyMergeRequestsPage(it) }.fold(
            onSuccess = { slice ->
              anyFeedSucceeded = true
              _uiState.update { s -> s.copy(mergeRequests = s.mergeRequests.success(slice.items), mergeRequestsTruncated = slice.truncated) }
            },
            onFailure = { error -> _uiState.update { s -> s.copy(mergeRequests = s.mergeRequests.failure(error.userMessage())) } }
          )
        }
        launch {
          val filters = currentTodoFilters()
          api {
            repository.getTodos(
              it,
              state = filters.state,
              action = filters.action,
              type = filters.type,
              projectId = filters.projectId,
              authorId = filters.authorId,
            )
          }.fold(
            onSuccess = { list ->
              anyFeedSucceeded = true
              val mapped = mapTodosWithPendingUndo(list)
              _uiState.update { s -> s.copy(notifications = s.notifications.success(mapped)) }
              syncWidgetTodos()
            },
            onFailure = { error -> _uiState.update { s -> s.copy(notifications = s.notifications.failure(error.userMessage())) } }
          )
        }
        launch {
          api { repository.getMyEvents(it) }.fold(
            onSuccess = { list -> _uiState.update { s -> s.copy(activity = s.activity.success(list)) } },
            onFailure = { error -> _uiState.update { s -> s.copy(activity = s.activity.failure(error.userMessage())) } }
          )
        }
        launch {
          api { repository.getGroups(it) }.fold(
            onSuccess = { list ->
              anyFeedSucceeded = true
              _uiState.update { s -> s.copy(groups = s.groups.success(list)) }
            },
            onFailure = { error -> _uiState.update { s -> s.copy(groups = s.groups.failure(error.userMessage())) } }
          )
        }
      }
      _uiState.update { it.copy(refreshing = false) }
      if (anyFeedSucceeded) {
        val snap = _uiState.value
        val snapshot = DashboardSnapshot(
          savedAtMs = System.currentTimeMillis(),
          currentUser = snap.currentUser.data,
          userStatus = snap.userStatus,
          profileReadme = snap.profileReadme,
          projects = snap.projects.data.take(50),
          groups = snap.groups.data.take(50),
          issues = snap.issues.data.take(50),
          mergeRequests = snap.mergeRequests.data.take(50),
          pipelines = snap.pipelines.data.take(30),
          notifications = snap.notifications.data.take(50),
          activity = snap.activity.data.take(50),
          recentIssues = snap.recentIssues,
          recentMergeRequests = snap.recentMergeRequests,
        )
        withContext(Dispatchers.IO) { snapshotStore.write(instance.id, snapshot) }
        _uiState.update { it.copy(offlineSnapshotSavedAtMs = snapshot.savedAtMs) }
      }
      val user = _uiState.value.currentUser.data
      persistServerMeta(instance.id, username = user?.username, reachable = reachedServer, authFailed = authFailed)
    }
  }

  private fun loadProfileExtras(username: String) {
    session.launch {
      val status = api { repository.getUserStatus(it) }.getOrNull()
      val readme = api { repository.getProfileReadme(it, username) }.getOrNull()
      _uiState.update { it.copy(userStatus = status, profileReadme = readme) }
    }
  }

  /** Patches only metadata on the freshly stored record, so a newer token is never overwritten. */
  private suspend fun persistServerMeta(instanceId: String, username: String?, reachable: Boolean, authFailed: Boolean) {
    val version = if (reachable) {
      val current = _uiState.value.activeInstance
      if (current?.id == instanceId && current.version.isBlank()) api { repository.getVersion(it) }.getOrNull() else null
    } else null
    val updated = runStorage {
      var clearedAuthFailure = false
      store.patch(instanceId) { latest ->
        if (!authFailed && latest.authFailure) clearedAuthFailure = true
        latest.copy(
          username = username?.takeIf { it.isNotBlank() } ?: latest.username,
          version = version?.takeIf { it.isNotBlank() } ?: latest.version,
          statusOk = reachable && !authFailed,
          authFailure = authFailed,
        )
      } ?: return@runStorage null
      if (clearedAuthFailure) {
        NotificationStore(getApplication()).setAuthFailureNotified(instanceId, false)
        GitLabNotifications.clearAuthFailure(getApplication(), instanceId)
      }
      store.getInstances() to store.getActiveInstance()
    }.getOrNull() ?: return
    publishInstances(updated.first, updated.second)
    if (authFailed) _uiState.update { it.copy(sessionExpired = true) }
  }

  private fun clearedSessionState(state: GitLabUiState) = state.copy(
    pendingDestination = null,
    refreshing = false,
    sessionExpired = false,
    offlineSnapshotSavedAtMs = null,
    currentUser = Loadable(null),
    userStatus = null,
    profileReadme = null,
    projects = emptyFeed(),
    groups = emptyFeed(),
    issues = emptyFeed(),
    issuesTruncated = false,
    mergeRequests = emptyFeed(),
    mergeRequestsTruncated = false,
    pipelines = emptyFeed(),
    pipelinesTruncated = false,
    notifications = emptyFeed(),
    inboxTypeFilter = InboxTypeFilter.ALL,
    inboxProjectId = null,
    inboxAuthorId = null,
    searchQuery = "",
    searchResults = emptyFeed(),
    group = GroupDetailState(),
    activity = emptyFeed(),
    commitDetail = CommitDetailState(),
    pipelineDetail = PipelineDetailState(),
    jobDetail = JobDetailState(),
    userDetail = UserDetailState(),
    search = SearchState(),
    snippets = SnippetsState(),
    snippetDetail = SnippetDetailState(),
    labels = emptyMap(),
    projectMembers = emptyMap(),
    projectMilestones = emptyMap(),
    drafts = emptyMap(),
    pendingStars = emptySet(),
    createProjectSubmission = FormSubmission.Idle,
    createIssueSubmission = FormSubmission.Idle,
    createMergeRequestSubmission = FormSubmission.Idle,
    runPipelineSubmissions = emptyMap(),
    project = ProjectDetailState(),
    file = FileState(),
    issueDetail = IssueDetailState(),
    mergeRequestDetail = MergeRequestDetailState(),
    recentIssues = emptyList(),
    recentMergeRequests = emptyList(),
  )

  // -------------------------------------------------------------------------------------------
  // Servers and sign-in
  // -------------------------------------------------------------------------------------------

  fun switchInstance(instanceId: String) {
    if (_uiState.value.activeInstance?.id == instanceId) return
    resetSession()
    _uiState.update { clearedSessionState(it).copy(backStack = emptyList(), currentTab = BottomTab.HOME) }
    viewModelScope.launch {
      runStorage {
        GitLabApiClient.clearDiskCache()
        store.setActiveInstance(instanceId)
        val instances = store.getInstances()
        val active = store.getActiveInstance()
        val snapshot = snapshotStore.read((active ?: GitLabAuth.GUEST).id)
        Triple(instances, active, snapshot)
      }.fold(
        onSuccess = { (instances, active, snapshot) ->
          publishInstances(instances, active)
          _uiState.update { it.withSnapshot(snapshot) }
          persistNavState()
          active?.let { notify("Switched to ${it.name}") }
          refreshDashboard()
        },
        onFailure = { error -> notifyError(error.message ?: "Unable to switch accounts.") { switchInstance(instanceId) } }
      )
    }
  }

  fun deleteInstance(instanceId: String) {
    val snapshot = _uiState.value.savedInstances.firstOrNull { it.id == instanceId }
      ?: _uiState.value.activeInstance?.takeIf { it.id == instanceId }
    val fallbackClientId = _uiState.value.gitLabComClientId
    val wasActive = _uiState.value.activeInstance?.id == instanceId
    if (wasActive) {
      resetSession()
      _uiState.update { clearedSessionState(it).copy(backStack = emptyList(), currentTab = BottomTab.HOME) }
    }
    GitLabApiClient.forget(instanceId)
    GitLabNotifications.clearAuthFailure(getApplication(), instanceId)
    viewModelScope.launch {
      runStorage {
        GitLabApiClient.clearDiskCache()
        val removed = store.getInstances().firstOrNull { it.id == instanceId } ?: snapshot
        val clientId = fallbackClientId.ifBlank { store.getGitLabComClientId() }
        snapshotStore.delete(instanceId)
        store.deleteInstance(instanceId)
        val instances = store.getInstances()
        val active = store.getActiveInstance()
        val cachedSnapshot = if (wasActive) snapshotStore.read((active ?: GitLabAuth.GUEST).id) else null
        DeletedAccountResult(removed, instances, active, clientId, cachedSnapshot)
      }.fold(
        onSuccess = { (removed, instances, active, clientId, cachedSnapshot) ->
          publishInstances(instances, active)
          if (wasActive) {
            _uiState.update { it.withSnapshot(cachedSnapshot) }
            persistNavState()
          }
          notify("Account removed")
          if (wasActive) refreshDashboard()
          if (removed != null && removed.token.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
              GitLabTokenRevoker.revoke(removed, fallbackClientId = clientId)
            }
          }
        },
        onFailure = { error -> notifyError(error.message ?: "Unable to remove the account.") { deleteInstance(instanceId) } }
      )
    }
  }

  private fun publishInstances(instances: List<GitLabInstance>, active: GitLabInstance?) {
    _uiState.update { it.copy(savedInstances = instances, activeInstance = active ?: GitLabAuth.GUEST) }
    val signedInIds = instances.filter { it.token.isNotBlank() }.map { it.id }.toSet()
    val app = getApplication<Application>()
    if (signedInIds.isEmpty()) {
      WidgetStore.clear(app)
      GitLabWidgetProvider.refreshAll(app)
    } else {
      WidgetStore.saveAccountTodos(app, signedInIds, emptyMap())
      GitLabWidgetProvider.refreshAll(app)
    }
  }

  fun clearLoginState() {
    passwordLogin = null
    pendingServerName = ""
    pendingServerUrl = ""
    _uiState.update { it.copy(loginState = LoginState()) }
  }

  fun signInWithPassword(name: String, url: String, username: String, password: String) {
    if (_uiState.value.loginState.inProgress) return
    pendingServerName = name
    pendingServerUrl = url
    viewModelScope.launch {
      _uiState.update { it.copy(loginState = LoginState(inProgress = true)) }
      val login = GitLabPasswordLogin()
      passwordLogin = login
      val outcome = withContext(Dispatchers.IO) { login.signIn(url, username, password) }
      handlePasswordOutcome(outcome, duringTwoFactor = false)
    }
  }

  fun submitTwoFactor(code: String) {
    val login = passwordLogin
    if (login == null || pendingServerUrl.isBlank()) {
      _uiState.update { it.copy(loginState = LoginState(isError = true, message = "Sign in again, then enter the code.")) }
      return
    }
    if (_uiState.value.loginState.inProgress) return
    viewModelScope.launch {
      _uiState.update { it.copy(loginState = LoginState(inProgress = true, needsTwoFactor = true)) }
      val outcome = withContext(Dispatchers.IO) { login.submitOtp(code) }
      handlePasswordOutcome(outcome, duringTwoFactor = true)
    }
  }

  fun startOAuthSignIn(name: String, url: String, clientId: String) {
    if (_uiState.value.loginState.inProgress) return
    val id = clientId.trim()
    if (id.isEmpty()) {
      _uiState.update { it.copy(loginState = LoginState(isError = true, message = "Enter the OAuth application ID from your GitLab server.")) }
      return
    }
    val pending = try {
      GitLabOAuth.begin(name, id, url)
    } catch (error: IllegalArgumentException) {
      _uiState.update { it.copy(loginState = LoginState(isError = true, message = error.message ?: "Check the server address.")) }
      return
    }
    _uiState.update { it.copy(loginState = LoginState(inProgress = true)) }
    viewModelScope.launch {
      val saved = runStorage {
        store.setGitLabComClientId(id)
        GitLabOAuth.savePending(getApplication(), pending)
      }
      if (saved.isFailure) {
        _uiState.update { it.copy(loginState = LoginState(isError = true, message = "Unable to start sign-in. Try again.")) }
        return@launch
      }
      try {
        GitLabOAuth.openBrowser(getApplication(), pending)
        _uiState.update { it.copy(gitLabComClientId = id, loginState = LoginState(awaitingBrowser = true)) }
      } catch (_: ActivityNotFoundException) {
        _uiState.update { it.copy(loginState = LoginState(isError = true, message = "Install or enable a web browser to sign in with OAuth.")) }
      }
    }
  }

  fun signInWithToken(name: String, url: String, token: String) {
    if (token.isBlank()) {
      _uiState.update { it.copy(loginState = LoginState(isError = true, message = "Paste a personal access token with the api scope.")) }
      return
    }
    if (_uiState.value.loginState.inProgress) return
    saveConnectedInstance(name, url, token.trim(), GitLabAuth.KIND_PAT)
  }

  /** Connects without credentials to browse public projects. Nothing can be changed in this mode. */
  fun completeOAuthRedirect(uri: Uri) {
    val state = uri.getQueryParameter("state")
    if (state.isNullOrBlank()) return
    viewModelScope.launch {
      val pending = runStorage { GitLabOAuth.consumePendingIfStateMatches(getApplication(), state) }.getOrNull() ?: return@launch
      val error = uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error")
      val code = uri.getQueryParameter("code")
      if (!error.isNullOrBlank()) {
        _uiState.update { it.copy(loginState = LoginState(isError = true, message = error)) }
        notifyError(error)
        return@launch
      }
      if (code.isNullOrBlank()) {
        val message = "GitLab sign-in didn't finish. Try again from Add account."
        _uiState.update { it.copy(loginState = LoginState(isError = true, message = message)) }
        notifyError(message)
        return@launch
      }
      _uiState.update { it.copy(loginState = LoginState(inProgress = true)) }
      val tokens = try {
        Result.success(withContext(Dispatchers.IO) { GitLabOAuth.exchange(pending, code) })
      } catch (cancel: CancellationException) {
        throw cancel
      } catch (failure: Exception) {
        Result.failure(failure)
      }
      tokens.fold(
        onSuccess = { set ->
          saveConnectedInstance(
            name = pending.name,
            url = pending.baseUrl,
            token = set.accessToken,
            authKind = GitLabAuth.KIND_OAUTH,
            refreshToken = set.refreshToken,
            tokenExpiresAt = set.expiresAtEpochSec,
            oauthClientId = pending.clientId
          )
        },
        onFailure = { failure ->
          val message = failure.message ?: "GitLab sign-in failed. Try again."
          _uiState.update { it.copy(loginState = LoginState(isError = true, message = message)) }
          notifyError(message)
        }
      )
    }
  }

  private fun handlePasswordOutcome(outcome: PasswordLoginOutcome, duringTwoFactor: Boolean) {
    when (outcome) {
      PasswordLoginOutcome.NeedsTwoFactor -> {
        _uiState.update { it.copy(loginState = LoginState(needsTwoFactor = true)) }
      }
      is PasswordLoginOutcome.Failed -> {
        _uiState.update {
          it.copy(loginState = LoginState(isError = true, message = outcome.message, needsTwoFactor = duringTwoFactor))
        }
      }
      is PasswordLoginOutcome.TokenReady -> {
        saveConnectedInstance(
          name = pendingServerName,
          url = pendingServerUrl,
          token = outcome.token,
          authKind = GitLabAuth.KIND_PASSWORD
        )
      }
    }
  }

  private fun saveConnectedInstance(
    name: String,
    url: String,
    token: String,
    authKind: String,
    refreshToken: String = "",
    tokenExpiresAt: Long = 0L,
    oauthClientId: String = ""
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(loginState = LoginState(inProgress = true)) }
      val trimmedUrl = url.trim()
      if (trimmedUrl.isBlank() || trimmedUrl == "https://") {
        _uiState.update { it.copy(loginState = LoginState(isError = true, message = "Enter your GitLab server address, for example https://gitlab.example.com.")) }
        return@launch
      }
      val official = GitLabAuth.isGitLabCom(trimmedUrl)
      val host = trimmedUrl.removePrefix("https://").removePrefix("http://").trimEnd('/')
      val draft = GitLabInstance(
        name = name.trim().ifBlank { if (official) "GitLab.com" else host.substringBefore('/') },
        url = trimmedUrl,
        token = token,
        isActive = true,
        isCustom = !official,
        authKind = authKind,
        refreshToken = refreshToken,
        tokenExpiresAt = tokenExpiresAt,
        oauthClientId = oauthClientId
      )
      repository.testConnection(draft).fold(
        onSuccess = { probe ->
          passwordLogin = null
          val fallbackClientId = _uiState.value.gitLabComClientId
          val saved = runStorage {
            GitLabApiClient.clearDiskCache()
            val candidate = draft.copy(username = probe.username, version = probe.version, statusOk = true, authFailure = false)
            val replaced = store.findExistingAccount(candidate)
            val added = store.addInstance(candidate)
            NotificationStore(getApplication()).setAuthFailureNotified(added.id, false)
            GitLabNotifications.clearAuthFailure(getApplication(), added.id)
            val clientId = fallbackClientId.ifBlank { store.getGitLabComClientId() }
            SavedAccountResult(added, store.getInstances(), store.getActiveInstance(), replaced, clientId)
          }
          saved.fold(
            onSuccess = { result ->
              val added = result.added
              val instances = result.instances
              val active = result.active
              val replaced = result.replaced
              val clientId = result.clientId
              resetSession()
              GitLabApiClient.forget(added.id)
              _uiState.update {
                clearedSessionState(it).copy(
                  savedInstances = instances,
                  activeInstance = active ?: GitLabAuth.GUEST,
                  loginState = LoginState(finished = true),
                  backStack = emptyList(),
                  currentTab = BottomTab.HOME,
                )
              }
              persistNavState()
              notify(if (added.token.isBlank()) "Connected to ${added.name} without signing in" else "Signed in to ${added.name}")
              refreshDashboard()
              if (replaced != null && replaced.token.isNotBlank() && replaced.token != added.token) {
                viewModelScope.launch(Dispatchers.IO) {
                  GitLabTokenRevoker.revoke(replaced, fallbackClientId = clientId)
                }
              }
            },
            onFailure = { error ->
              _uiState.update { it.copy(loginState = LoginState(isError = true, message = error.message ?: "Unable to save the account.")) }
            }
          )
        },
        onFailure = { error ->
          _uiState.update { it.copy(loginState = LoginState(isError = true, message = error.userMessage())) }
        }
      )
    }
  }

  /**
   * Returns the active server with a valid OAuth token. Refresh runs once at a time and is not
   * cancellable: GitLab refresh tokens are single-use, so an interrupted refresh that the server
   * accepted but we never stored would lock the account out.
   */
  private suspend fun freshInstance(forceRefresh: Boolean = false, staleToken: String? = null): GitLabInstance? {
    val current = _uiState.value.activeInstance ?: return null
    if (current.token.isBlank()) return current
    val updated = try {
      GitLabSessionTokens.fresh(store, current.id, forceRefresh, staleToken) ?: return null
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (error: Exception) {
      // Only GitLab refusing the refresh means signing in again; no network just means "later".
      if (error is GitLabAuthException && error.rejected) {
        val dropped = runStorage { store.getInstances().firstOrNull { it.id == current.id } }.getOrNull() ?: current
        _uiState.update { state ->
          if (state.activeInstance?.id != current.id) state
          else state.copy(
            sessionExpired = true,
            activeInstance = dropped,
            savedInstances = state.savedInstances.map { if (it.id == dropped.id) dropped else it },
          )
        }
        return dropped
      }
      return current
    }
    if (updated != current) {
      _uiState.update { state ->
        state.copy(
          activeInstance = if (state.activeInstance?.id == updated.id) updated else state.activeInstance,
          savedInstances = state.savedInstances.map { if (it.id == updated.id) updated else it },
          sessionExpired = if (state.activeInstance?.id == updated.id && updated.token != current.token) false else state.sessionExpired,
        )
      }
    }
    return updated.takeIf { _uiState.value.activeInstance?.id == current.id }
  }

  /** Runs a request against the active server; on 401 with OAuth, refreshes once and retries. */
  private suspend fun <T> api(block: suspend (GitLabInstance) -> Result<T>): Result<T> {
    val instance = freshInstance() ?: return Result.failure(GitLabApiException(0, "Add a GitLab account first."))
    val first = block(instance).let { result ->
      // Without an account a 401 means "sign in to see this", not an expired session.
      val code = (result.exceptionOrNull() as? GitLabApiException)?.code
      if (instance.token.isBlank() && (code == 401 || code == 403)) {
        Result.failure(GitLabApiException(code, "Sign in to see this. The server only shows it to signed-in users."))
      } else result
    }
    val error = first.exceptionOrNull()
    if (error.isUnauthorized() && instance.authKind == GitLabAuth.KIND_OAUTH && instance.token.isNotBlank()) {
      val retried = if (instance.refreshToken.isNotBlank()) freshInstance(forceRefresh = true, staleToken = instance.token) else null
      if (retried != null && retried.token != instance.token) return block(retried)
      // A 401 with no refresh token left (GitLab rejected it earlier): only signing in helps.
      if ((retried ?: instance).refreshToken.isBlank()) {
        _uiState.update { if (it.activeInstance?.id == instance.id) it.copy(sessionExpired = true) else it }
      }
    }
    return first
  }

  private suspend fun <T> runStorage(block: () -> T): Result<T> = withContext(Dispatchers.IO) {
    try {
      Result.success(block())
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (error: Exception) {
      Result.failure(error)
    }
  }

  // -------------------------------------------------------------------------------------------
  // Projects, search, groups
  // -------------------------------------------------------------------------------------------

  fun setSearchQuery(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
    searchJob?.cancel()
    val trimmed = query.trim()
    if (trimmed.isEmpty()) {
      _uiState.update { it.copy(searchResults = emptyFeed()) }
      return
    }
    searchJob = session.launch {
      delay(350)
      _uiState.update { it.copy(searchResults = it.searchResults.start()) }
      api { repository.getProjects(it, trimmed) }.fold(
        onSuccess = { list -> _uiState.update { s -> s.copy(searchResults = s.searchResults.success(list)) } },
        onFailure = { error -> _uiState.update { s -> s.copy(searchResults = s.searchResults.failure(error.userMessage())) } }
      )
    }
  }

  fun toggleProjectStar(projectId: Long) {
    val state = _uiState.value
    if (projectId in state.pendingStars) return
    val known = (state.projects.data + state.searchResults.data + state.group.projects.data + listOfNotNull(state.project.project.data))
      .firstOrNull { it.id == projectId }
    val starred = known?.isStarred ?: false
    _uiState.update { it.copy(pendingStars = it.pendingStars + projectId) }
    session.launch {
      val result = api { repository.setProjectStarred(it, projectId, starred = !starred) }
      _uiState.update { it.copy(pendingStars = it.pendingStars - projectId) }
      result.fold(
        onSuccess = { updated ->
          _uiState.update { s ->
            fun List<GitLabProject>.swap() = map { if (it.id == projectId) updated else it }
            val projects = if (s.projects.data.any { it.id == projectId }) s.projects.data.swap()
            else if (updated.isStarred) listOf(updated) + s.projects.data else s.projects.data
            s.copy(
              projects = s.projects.copy(data = projects),
              searchResults = s.searchResults.copy(data = s.searchResults.data.swap()),
              group = s.group.copy(projects = s.group.projects.copy(data = s.group.projects.data.swap())),
              project = if (s.project.project.data?.id == projectId) s.project.copy(project = s.project.project.copy(data = updated)) else s.project,
            )
          }
        },
        onFailure = { error -> notifyError(error.userMessage()) { toggleProjectStar(projectId) } }
      )
    }
  }

  /** Explicit reopening of the dialog: drops a finished result, never a request in flight. */
  fun clearCreateProjectResult() {
    _uiState.update {
      if (it.createProjectSubmission == FormSubmission.Pending) it
      else it.copy(createProjectSubmission = FormSubmission.Idle)
    }
  }

  /** An edit may only discard a failure. Success stays terminal for the dialog that observes it. */
  fun clearCreateProjectFailure() {
    _uiState.update {
      if (it.createProjectSubmission is FormSubmission.Failed) it.copy(createProjectSubmission = FormSubmission.Idle)
      else it
    }
  }

  fun createProject(name: String, description: String, visibility: String) {
    // Accept a request only from Idle or Failed: after Succeeded the dialog is about to close, and a
    // queued second tap must not create a second project.
    val current = _uiState.value.createProjectSubmission
    if (current == FormSubmission.Pending || current == FormSubmission.Succeeded) return
    _uiState.update { it.copy(createProjectSubmission = FormSubmission.Pending) }
    session.launch {
      api { repository.createProject(it, name.trim(), description, visibility) }.fold(
        onSuccess = { project ->
          _uiState.update { s -> s.copy(
            projects = s.projects.copy(data = listOf(project) + s.projects.data.filterNot { it.id == project.id }),
            createProjectSubmission = FormSubmission.Succeeded,
          ) }
          notify("Created ${project.name}")
        },
        onFailure = { error -> _uiState.update { it.copy(createProjectSubmission = FormSubmission.Failed(error.userMessage())) } }
      )
    }
  }

  fun runPipeline(form: ScreenDestination.RunPipeline, ref: String) {
    val state = _uiState.value
    if (state.destination != form || state.pendingDestination != null) return
    ci.runPipeline(form, ref) {
      val current = _uiState.value
      if (current.destination == form && current.pendingDestination == null) {
        // Pop synchronously: opening the new pipeline cancels any pending navigation.
        _uiState.update { it.copy(backStack = it.backStack.dropLast(1)) }
        persistNavState()
        code.retrySection(ProjectSection.PIPELINES)
        true
      } else false
    }
  }

  // -------------------------------------------------------------------------------------------
  // Comment drafts
  // -------------------------------------------------------------------------------------------

  fun setDraft(key: String, text: String) {
    _uiState.update { s ->
      val updated = if (text.isEmpty()) s.drafts - key else s.drafts + (key to text)
      if (updated == s.drafts) s else s.copy(drafts = updated)
    }
  }

  fun clearDraft(key: String) {
    _uiState.update { s -> if (key in s.drafts) s.copy(drafts = s.drafts - key) else s }
  }

  // -------------------------------------------------------------------------------------------
  // Issues
  // -------------------------------------------------------------------------------------------

  private fun seedIssue(issue: GitLabIssue) {
    _uiState.update {
      it.copy(issueDetail = IssueDetailState(issue.projectId, issue.iid, Loadable<GitLabIssue?>(issue, loaded = true)))
    }
  }

  private fun openIssue(projectId: Long, iid: Long, seeded: Boolean = false) {
    code.ensureLabels(projectId)
    issueJob?.cancel()
    if (!seeded) {
      val known = _uiState.value.let { s ->
        (s.issues.data + s.project.issues.data + s.recentIssues)
          .firstOrNull { it.projectId == projectId && it.iid == iid }
      }
      _uiState.update { it.copy(issueDetail = IssueDetailState(projectId, iid, Loadable<GitLabIssue?>(known, loaded = known != null))) }
    }
    _uiState.update { s -> s.copy(issueDetail = s.issueDetail.copy(issue = s.issueDetail.issue.start(), notes = s.issueDetail.notes.start())) }
    issueJob = session.launch {
      coroutineScope {
        launch {
          api { repository.getIssue(it, projectId, iid) }.fold(
            onSuccess = { issue ->
              var merged = issue
              updateIssueDetail(projectId, iid) { d ->
                val known = d.issue.data?.labelDetails.orEmpty()
                merged = issue.copy(labelDetails = issue.labelDetails.ifEmpty { known })
                d.copy(issue = d.issue.success(merged))
              }
              val instanceId = _uiState.value.activeInstance?.id
              if (instanceId != null && !_uiState.value.isOffline) {
                _uiState.update { s ->
                  val updated = (listOf(merged) + s.recentIssues.filterNot { it.projectId == merged.projectId && it.iid == merged.iid }).take(15)
                  s.copy(recentIssues = updated)
                }
                withContext(Dispatchers.IO) { snapshotStore.recordRecentIssue(instanceId, merged) }
              }
            },
            onFailure = { error -> updateIssueDetail(projectId, iid) { d -> d.copy(issue = d.issue.failure(error.userMessage())) } }
          )
        }
        launch {
          api { repository.getIssueNotes(it, projectId, iid) }.fold(
            onSuccess = { notes ->
              updateIssueDetail(projectId, iid) { d -> d.copy(notes = d.notes.success(notes)) }
              val noteIds = notes.filterNot { it.system }.map { it.id }.distinct()
              if (noteIds.isNotEmpty()) {
                launch {
                  val gate = Semaphore(6)
                  val awards = coroutineScope {
                    noteIds.map { noteId ->
                      async {
                        gate.withPermit {
                          api { repository.getIssueNoteAwardEmojis(it, projectId, iid, noteId) }
                            .getOrNull()?.let { noteId to it }
                        }
                      }
                    }.awaitAll().filterNotNull().toMap()
                  }
                  if (awards.isNotEmpty()) {
                    updateIssueDetail(projectId, iid) { d -> d.copy(noteAwardEmojis = d.noteAwardEmojis + awards) }
                  }
                }
              }
            },
            onFailure = { error -> updateIssueDetail(projectId, iid) { d -> d.copy(notes = d.notes.failure(error.userMessage())) } }
          )
        }
        launch {
          api { repository.getIssueAwardEmojis(it, projectId, iid) }.onSuccess { awards ->
            updateIssueDetail(projectId, iid) { d -> d.copy(awardEmojis = awards, awardEmojisLoaded = true) }
          }
        }
      }
    }
  }

  fun retryIssue() {
    val d = _uiState.value.issueDetail
    if (d.projectId > 0) openIssue(d.projectId, d.iid, seeded = true)
  }

  private inline fun updateIssueDetail(projectId: Long, iid: Long, crossinline transform: (IssueDetailState) -> IssueDetailState) {
    _uiState.update { s -> if (s.issueDetail.projectId == projectId && s.issueDetail.iid == iid) s.copy(issueDetail = transform(s.issueDetail)) else s }
  }

  private fun replaceIssue(updated: GitLabIssue) {
    _uiState.update { s ->
      val currentDetail = s.issueDetail
      val labelMap = s.labels[updated.projectId].orEmpty() + currentDetail.issue.data?.labelDetails.orEmpty().associateBy { it.name }
      val withColors = if (updated.labelDetails.isEmpty() && updated.labels.isNotEmpty()) {
        updated.copy(labelDetails = updated.labels.mapNotNull { labelMap[it] })
      } else updated
      fun List<GitLabIssue>.swap() = map { if (it.projectId == withColors.projectId && it.iid == withColors.iid) withColors else it }
      s.copy(
        issues = s.issues.copy(data = s.issues.data.swap()),
        project = s.project.copy(issues = s.project.issues.copy(data = s.project.issues.data.swap())),
        recentIssues = s.recentIssues.swap(),
        issueDetail = if (currentDetail.projectId == withColors.projectId && currentDetail.iid == withColors.iid) {
          currentDetail.copy(issue = currentDetail.issue.success(withColors), busy = false)
        } else currentDetail,
      )
    }
  }

  /** Explicit reopening of the New issue sheet: drops a finished result, never a request in flight. */
  fun clearCreateIssueResult() {
    _uiState.update {
      if (it.createIssueSubmission == FormSubmission.Pending) it else it.copy(createIssueSubmission = FormSubmission.Idle)
    }
  }

  fun createIssue(projectId: Long, title: String, description: String?, labels: String?) {
    // One request at a time, and none after success: a tap queued behind a rotation must not post twice.
    val current = _uiState.value.createIssueSubmission
    if (current == FormSubmission.Pending || current == FormSubmission.Succeeded) return
    _uiState.update { it.copy(createIssueSubmission = FormSubmission.Pending) }
    session.launch {
      api { repository.createIssue(it, projectId, title.trim(), description?.takeIf { d -> d.isNotBlank() }, labels?.takeIf { l -> l.isNotBlank() }) }.fold(
        onSuccess = { issue ->
          _uiState.update { s ->
            s.copy(
              issues = s.issues.copy(data = listOf(issue) + s.issues.data),
              project = if (s.project.projectId == projectId && s.project.issues.loaded) {
                s.project.copy(issues = s.project.issues.copy(data = listOf(issue) + s.project.issues.data))
              } else s.project,
              createIssueSubmission = FormSubmission.Succeeded,
            )
          }
          notify("Issue #${issue.iid} created")
        },
        onFailure = { error -> _uiState.update { it.copy(createIssueSubmission = FormSubmission.Failed(error.userMessage())) } }
      )
    }
  }

  fun setIssueClosed(closed: Boolean) {
    val issue = _uiState.value.issueDetail.issue.data ?: return
    if (_uiState.value.issueDetail.busy) return
    updateIssueDetail(issue.projectId, issue.iid) { it.copy(busy = true) }
    session.launch {
      api { repository.setIssueState(it, issue, closed) }.fold(
        onSuccess = { updated ->
          replaceIssue(updated)
          notify(if (closed) "Issue closed" else "Issue reopened")
        },
        onFailure = { error ->
          updateIssueDetail(issue.projectId, issue.iid) { it.copy(busy = false) }
          notifyError(error.userMessage()) { setIssueClosed(closed) }
        }
      )
    }
  }

  fun updateIssue(title: String, description: String, onResult: (String?) -> Unit) {
    val issue = _uiState.value.issueDetail.issue.data ?: return
    session.launch {
      api { repository.updateIssue(it, issue, title.trim(), description) }.fold(
        onSuccess = { updated ->
          replaceIssue(updated)
          onResult(null)
          notify("Issue updated")
        },
        onFailure = { error -> onResult(error.userMessage()) }
      )
    }
  }

  fun triageIssue(update: GitLabIssueUpdate, onResult: ((String?) -> Unit)? = null) {
    val detail = _uiState.value.issueDetail
    val issue = detail.issue.data ?: return
    if (detail.busy) {
      val msg = "An update is already in progress."
      if (onResult != null) onResult(msg) else notifyError(msg)
      return
    }
    updateIssueDetail(issue.projectId, issue.iid) { it.copy(busy = true) }
    session.launch {
      api { repository.triageIssue(it, issue.projectId, issue.iid, update) }.fold(
        onSuccess = { updated ->
          replaceIssue(updated)
          onResult?.invoke(null)
          notify("Issue updated")
        },
        onFailure = { error ->
          updateIssueDetail(issue.projectId, issue.iid) { it.copy(busy = false) }
          val message = error.userMessage()
          if (onResult != null) onResult(message) else notifyError(message)
        },
      )
    }
  }

  fun toggleIssueReaction(name: String) {
    val detail = _uiState.value.issueDetail
    val issue = detail.issue.data ?: return
    val key = "issue:$name"
    if (key in detail.togglingReactions) return
    val existing = detail.awardEmojis.firstOrNull { it.name == name && isCurrentUsersAward(it) }
    updateIssueDetail(issue.projectId, issue.iid) { it.copy(togglingReactions = it.togglingReactions + key) }
    session.launch {
      if (existing != null) {
        api { repository.deleteIssueAwardEmoji(it, issue.projectId, issue.iid, existing.id) }.fold(
          onSuccess = {
            updateIssueDetail(issue.projectId, issue.iid) { d ->
              d.copy(
                awardEmojis = d.awardEmojis.filterNot { it.id == existing.id },
                togglingReactions = d.togglingReactions - key,
              )
            }
          },
          onFailure = { error ->
            updateIssueDetail(issue.projectId, issue.iid) { it.copy(togglingReactions = it.togglingReactions - key) }
            notifyError(error.userMessage())
          },
        )
      } else {
        api { repository.addIssueAwardEmoji(it, issue.projectId, issue.iid, name) }.fold(
          onSuccess = { added ->
            updateIssueDetail(issue.projectId, issue.iid) { d ->
              d.copy(
                awardEmojis = d.awardEmojis.filterNot { it.id == added.id } + added,
                awardEmojisLoaded = true,
                togglingReactions = d.togglingReactions - key,
              )
            }
          },
          onFailure = { error ->
            updateIssueDetail(issue.projectId, issue.iid) { it.copy(togglingReactions = it.togglingReactions - key) }
            notifyError(error.userMessage())
          },
        )
      }
    }
  }

  fun toggleIssueNoteReaction(noteId: Long, name: String) {
    val detail = _uiState.value.issueDetail
    val issue = detail.issue.data ?: return
    val key = "note:$noteId:$name"
    if (key in detail.togglingReactions) return
    val existing = detail.noteAwardEmojis[noteId].orEmpty().firstOrNull { it.name == name && isCurrentUsersAward(it) }
    updateIssueDetail(issue.projectId, issue.iid) { it.copy(togglingReactions = it.togglingReactions + key) }
    session.launch {
      if (existing != null) {
        api { repository.deleteIssueNoteAwardEmoji(it, issue.projectId, issue.iid, noteId, existing.id) }.fold(
          onSuccess = {
            updateIssueDetail(issue.projectId, issue.iid) { d ->
              val updated = d.noteAwardEmojis[noteId].orEmpty().filterNot { it.id == existing.id }
              d.copy(
                noteAwardEmojis = d.noteAwardEmojis + (noteId to updated),
                togglingReactions = d.togglingReactions - key,
              )
            }
          },
          onFailure = { error ->
            updateIssueDetail(issue.projectId, issue.iid) { it.copy(togglingReactions = it.togglingReactions - key) }
            notifyError(error.userMessage())
          },
        )
      } else {
        api { repository.addIssueNoteAwardEmoji(it, issue.projectId, issue.iid, noteId, name) }.fold(
          onSuccess = { added ->
            updateIssueDetail(issue.projectId, issue.iid) { d ->
              val updated = d.noteAwardEmojis[noteId].orEmpty().filterNot { it.id == added.id } + added
              d.copy(
                noteAwardEmojis = d.noteAwardEmojis + (noteId to updated),
                togglingReactions = d.togglingReactions - key,
              )
            }
          },
          onFailure = { error ->
            updateIssueDetail(issue.projectId, issue.iid) { it.copy(togglingReactions = it.togglingReactions - key) }
            notifyError(error.userMessage())
          },
        )
      }
    }
  }

  private fun isCurrentUsersAward(award: GitLabAwardEmoji): Boolean {
    val s = _uiState.value
    val uid = s.currentUser.data?.id ?: 0L
    val uname = (s.currentUser.data?.username ?: s.activeInstance?.username).orEmpty()
    return (uid > 0L && award.user.id == uid) || (uname.isNotBlank() && award.user.username.equals(uname, ignoreCase = true))
  }

  fun postIssueNote(body: String, onResult: (String?) -> Unit) {
    val detail = _uiState.value.issueDetail
    val issue = detail.issue.data ?: return
    if (detail.posting) return
    updateIssueDetail(issue.projectId, issue.iid) { it.copy(posting = true) }
    session.launch {
      api { repository.createIssueNote(it, issue.projectId, issue.iid, body) }.fold(
        onSuccess = { note ->
          updateIssueDetail(issue.projectId, issue.iid) { it.copy(posting = false, notes = it.notes.copy(data = it.notes.data + note)) }
          onResult(null)
        },
        onFailure = { error ->
          updateIssueDetail(issue.projectId, issue.iid) { it.copy(posting = false) }
          onResult(error.userMessage())
        }
      )
    }
  }

  // -------------------------------------------------------------------------------------------
  // Pipelines, profile, inbox
  // -------------------------------------------------------------------------------------------

  fun retryPipeline(pipeline: GitLabPipeline) {
    session.launch {
      api { repository.retryPipeline(it, pipeline.projectId, pipeline.id) }.fold(
        onSuccess = { retried ->
          _uiState.update { s ->
            fun List<GitLabPipeline>.swap() = map { if (it.id == retried.id) retried else it }
            s.copy(
              pipelines = s.pipelines.copy(data = s.pipelines.data.swap()),
              project = s.project.copy(pipelines = s.project.pipelines.copy(data = s.project.pipelines.data.swap())),
              mergeRequestDetail = s.mergeRequestDetail.copy(pipelines = s.mergeRequestDetail.pipelines.copy(data = s.mergeRequestDetail.pipelines.data.swap())),
            )
          }
          syncWidgetPipelines()
          notify("Pipeline #${retried.id} restarted")
          if (_uiState.value.pipelineDetail.pipelineId == retried.id) ci.loadPipeline(retried.projectId, retried.id)
        },
        onFailure = { error -> notifyError(error.userMessage()) { retryPipeline(pipeline) } }
      )
    }
  }

  fun setUserStatus(message: String) {
    session.launch {
      api { repository.setUserStatus(it, message) }.fold(
        onSuccess = { status ->
          _uiState.update { it.copy(userStatus = status) }
          notify(if (message.isBlank()) "Status cleared" else "Status updated")
        },
        onFailure = { error -> notifyError(error.userMessage()) { setUserStatus(message) } }
      )
    }
  }

  private data class TodoFilterArgs(
    val state: String? = null,
    val action: String? = null,
    val type: String? = null,
    val projectId: Long? = null,
    val authorId: Long? = null,
  )

  private fun currentTodoFilters(s: GitLabUiState = _uiState.value): TodoFilterArgs {
    val todoState = if (s.inboxFilter == InboxFilter.UNREAD) "pending" else null
    return TodoFilterArgs(
      state = todoState,
      action = null,
      type = s.inboxTypeFilter.apiType,
      projectId = s.inboxProjectId,
      authorId = s.inboxAuthorId,
    )
  }

  private fun mapTodosWithPendingUndo(list: List<GitLabTodo>): List<GitLabNotification> {
    val suppressed = pendingDone.keys + pendingMarkAllIds
    return list.map { todo ->
      val mapped = todo.toNotification()
      if (mapped.id in suppressed) mapped.copy(isUnread = false) else mapped
    }
  }

  fun setInboxFilter(filter: InboxFilter) {
    val changed = _uiState.value.inboxFilter != filter
    _uiState.update { it.copy(inboxFilter = filter) }
    if (changed) refreshNotificationInbox()
  }

  fun setInboxTypeFilter(filter: InboxTypeFilter) {
    val changed = _uiState.value.inboxTypeFilter != filter
    _uiState.update { it.copy(inboxTypeFilter = filter) }
    if (changed) refreshNotificationInbox()
  }

  fun setInboxProjectFilter(projectId: Long?) {
    val changed = _uiState.value.inboxProjectId != projectId
    _uiState.update { it.copy(inboxProjectId = projectId) }
    if (changed) refreshNotificationInbox()
  }

  fun setInboxAuthorFilter(authorId: Long?) {
    val changed = _uiState.value.inboxAuthorId != authorId
    _uiState.update { it.copy(inboxAuthorId = authorId) }
    if (changed) refreshNotificationInbox()
  }

  fun refreshNotificationInbox() {
    if (!_uiState.value.isSignedIn) return
    val filters = currentTodoFilters()
    session.launch {
      api {
        repository.getTodos(
          it,
          state = filters.state,
          action = filters.action,
          type = filters.type,
          projectId = filters.projectId,
          authorId = filters.authorId,
        )
      }.onSuccess { list ->
        val mapped = mapTodosWithPendingUndo(list)
        _uiState.update { it.copy(notifications = it.notifications.success(mapped)) }
        syncWidgetTodos()
      }
    }
  }

  fun openAccountsScreen() {
    viewModelScope.launch {
      _uiState.first { it.bootstrapped }
      navigateTo(ScreenDestination.Instances)
    }
  }

  /**
   * A gitlab.com link, or a URL shared into the app. Waits until the active server is known.
   * [ExploreFeature.handleLink] returns false for another server or a screen the app lacks;
   * that link is opened outside the app, the same as one tapped in Markdown.
   */
  fun openIncomingLink(url: String) {
    val target = url.trim()
    if (target.isBlank()) return
    viewModelScope.launch {
      _uiState.first { it.bootstrapped }
      if (!explore.handleLink(target)) host.openExternal(target)
    }
  }

  fun openSystemNotification(accountId: String, targetType: String, projectId: Long, iid: Long, url: String) {
    viewModelScope.launch {
      _uiState.first { it.bootstrapped }
      if (_uiState.value.savedInstances.none { it.id == accountId && it.token.isNotBlank() }) {
        notify("This account is no longer signed in")
        return@launch
      }
      if (_uiState.value.activeInstance?.id != accountId) {
        switchInstance(accountId)
        if (withTimeoutOrNull(15_000) { _uiState.first { it.activeInstance?.id == accountId } } == null) return@launch
      }
      when {
        targetType == "MergeRequest" && projectId > 0 && iid > 0 -> navigateTo(ScreenDestination.MergeRequestDetail(projectId, iid))
        targetType == "Issue" && projectId > 0 && iid > 0 -> navigateTo(ScreenDestination.IssueDetail(projectId, iid))
        url.isNotBlank() -> if (!explore.handleLink(url)) host.openExternal(url)
        else -> switchTab(BottomTab.INBOX)
      }
    }
  }

  fun openWidgetInbox() {
    viewModelScope.launch {
      _uiState.first { it.bootstrapped }
      switchTab(BottomTab.INBOX)
    }
  }

  fun openWidgetPipeline(projectId: Long, pipelineId: Long) {
    viewModelScope.launch {
      _uiState.first { it.bootstrapped }
      if (projectId > 0L && pipelineId > 0L && _uiState.value.isSignedIn) {
        navigateTo(ScreenDestination.PipelineDetail(projectId, pipelineId))
      } else {
        switchTab(BottomTab.HOME)
      }
    }
  }

  fun markNotificationDone(id: String) {
    val current = _uiState.value.notifications.data.find { it.id == id } ?: return
    if (!current.isUnread) return
    val todoId = id.toLongOrNull() ?: return
    if (id in pendingDone) return
    setNotificationUnread(id, false)
    syncWidgetTodos()
    pendingDone[id] = session.launch {
      delay(todoUndoDelayMs)
      pendingDone.remove(id)
      api { repository.markTodoDone(it, todoId) }.onFailure { error ->
        setNotificationUnread(id, true)
        syncWidgetTodos()
        notifyError(error.userMessage()) { markNotificationDone(id) }
      }
    }
    _messages.trySend(
      UiMessage(
        text = "Marked as done",
        actionLabel = "Undo",
        action = { undoNotificationDone(id) },
      )
    )
  }

  fun undoNotificationDone(id: String) {
    pendingDone.remove(id)?.cancel()
    setNotificationUnread(id, true)
    syncWidgetTodos()
  }

  private fun setNotificationUnread(id: String, unread: Boolean) {
    _uiState.update { s ->
      s.copy(notifications = s.notifications.copy(data = s.notifications.data.map { if (it.id == id) it.copy(isUnread = unread) else it }))
    }
  }

  fun markAllNotificationsDone() {
    val before = _uiState.value.notifications.data
    val unreadIds = before.filter { it.isUnread }.map { it.id }.toSet()
    if (unreadIds.isEmpty()) return
    pendingMarkAllJob?.cancel()
    pendingMarkAllIds = unreadIds
    _uiState.update { s ->
      s.copy(notifications = s.notifications.copy(data = s.notifications.data.map {
        if (it.id in unreadIds) it.copy(isUnread = false) else it
      }))
    }
    syncWidgetTodos()
    pendingMarkAllJob = session.launch {
      delay(todoUndoDelayMs)
      val committedIds = pendingMarkAllIds
      pendingMarkAllIds = emptySet()
      pendingMarkAllJob = null
      api { repository.markAllTodosDone(it) }.onFailure { error ->
        _uiState.update { s ->
          s.copy(notifications = s.notifications.copy(data = s.notifications.data.map {
            if (it.id in committedIds) it.copy(isUnread = true) else it
          }))
        }
        syncWidgetTodos()
        notifyError(error.userMessage()) { markAllNotificationsDone() }
      }
    }
    _messages.trySend(
      UiMessage(
        text = "All to-dos marked as done",
        actionLabel = "Undo",
        action = { undoMarkAllNotificationsDone(unreadIds) },
      )
    )
  }

  fun undoMarkAllNotificationsDone(restoredIds: Set<String> = pendingMarkAllIds) {
    pendingMarkAllJob?.cancel()
    pendingMarkAllJob = null
    pendingMarkAllIds = emptySet()
    if (restoredIds.isEmpty()) return
    _uiState.update { s ->
      s.copy(notifications = s.notifications.copy(data = s.notifications.data.map {
        if (it.id in restoredIds) it.copy(isUnread = true) else it
      }))
    }
    syncWidgetTodos()
  }

  private fun syncWidgetTodos() {
    val state = _uiState.value
    val signedIn = state.savedInstances.filter { it.token.isNotBlank() }.map { it.id }.toSet()
    val app = getApplication<Application>()
    if (signedIn.isEmpty()) {
      WidgetStore.clear(app)
      GitLabWidgetProvider.refreshAll(app)
      return
    }
    val active = state.activeInstance?.takeIf { it.token.isNotBlank() }
    val observed = if (active != null && state.notifications.loaded && state.notifications.error == null) {
      mapOf(active.id to state.notifications.data.count { it.isUnread })
    } else emptyMap()
    WidgetStore.saveAccountTodos(app, signedIn, observed)
    GitLabWidgetProvider.refreshAll(app)
  }

  private fun syncWidgetPipelines() {
    val state = _uiState.value
    val app = getApplication<Application>()
    if (state.savedInstances.none { it.token.isNotBlank() }) return
    val projectsById = state.projects.data.associateBy { it.id }
    val summaries = state.pipelines.data.take(3).map { pipeline ->
      WidgetPipelineSummary(
        id = pipeline.id,
        projectId = pipeline.projectId,
        projectPath = projectsById[pipeline.projectId]?.pathWithNamespace.orEmpty(),
        ref = pipeline.ref,
        status = pipeline.status,
      )
    }
    WidgetStore.savePipelines(app, summaries)
    GitLabWidgetProvider.refreshAll(app)
  }

  /** Opens what a to-do points at. Returns the URL to open externally when the app has no screen for it. */
  fun openNotification(notification: GitLabNotification): String? {
    markNotificationDone(notification.id)
    val projectId = notification.targetProjectId
    val iid = notification.targetIid
    return when {
      projectId != null && iid != null && notification.targetType == "Issue" -> {
        navigateTo(ScreenDestination.IssueDetail(projectId, iid)); null
      }
      projectId != null && iid != null && notification.targetType == "MergeRequest" -> {
        navigateTo(ScreenDestination.MergeRequestDetail(projectId, iid)); null
      }
      else -> notification.targetUrl
    }
  }

  /**
   * Loads a to-do target into the detail pane without leaving Inbox on expanded layouts.
   * Returns `"Issue"` or `"MergeRequest"` when handled in-pane, or `null` with an optional
   * external URL when the target cannot be shown inline.
   */
  fun openNotificationInPane(notification: GitLabNotification): Pair<String?, String?> {
    markNotificationDone(notification.id)
    val projectId = notification.targetProjectId
    val iid = notification.targetIid
    return when {
      projectId != null && iid != null && notification.targetType == "Issue" -> {
        openIssue(projectId, iid)
        "Issue" to null
      }
      projectId != null && iid != null && notification.targetType == "MergeRequest" -> {
        review.load(projectId, iid)
        "MergeRequest" to null
      }
      else -> null to notification.targetUrl
    }
  }

  // -------------------------------------------------------------------------------------------
  // Messages
  // -------------------------------------------------------------------------------------------

  private fun notify(text: String) {
    _messages.trySend(UiMessage(text))
  }

  private fun notifyError(text: String, retryAction: (() -> Unit)? = null) {
    _messages.trySend(
      UiMessage(
        text = text,
        isError = true,
        actionLabel = if (retryAction != null) "Retry" else null,
        action = retryAction,
      )
    )
  }

  companion object {
    internal const val KEY_NAV_STATE = "nav_state"
  }
}


private fun GitLabTodo.toNotification(): GitLabNotification {
  val type = when {
    actionName == "build_failed" -> NotificationType.PIPELINE
    actionName == "mentioned" || actionName == "directly_addressed" -> NotificationType.MENTION
    targetType == "MergeRequest" -> NotificationType.MERGE_REQUEST
    targetType == "Issue" -> NotificationType.ISSUE
    else -> NotificationType.DISCUSSION
  }
  val badge = when (actionName) {
    "assigned" -> "Assigned"
    "mentioned", "directly_addressed" -> "Mentioned"
    "review_requested" -> "Review requested"
    "approval_required" -> "Approval required"
    "build_failed" -> "Pipeline failed"
    "marked" -> "To-do"
    "unmergeable" -> "Can't merge"
    "merge_train_removed" -> "Removed from merge train"
    "member_access_requested" -> "Access requested"
    else -> actionName.replace('_', ' ').replaceFirstChar { char ->
      if (char.isLowerCase()) char.titlecase() else char.toString()
    }
  }
  val iid = target?.iid?.takeIf { it > 0 }
  val prefix = if (targetType == "MergeRequest") "!" else "#"
  val targetTitle = target?.title?.takeIf { it.isNotBlank() }
  val title = when {
    targetTitle != null && iid != null -> "$prefix$iid $targetTitle"
    targetTitle != null -> targetTitle
    else -> body?.lineSequence()?.firstOrNull()?.trim()?.take(140)?.ifBlank { null } ?: badge
  }
  return GitLabNotification(
    id = id.toString(),
    type = type,
    title = title,
    projectPath = project?.pathWithNamespace.orEmpty(),
    authorName = author.name.ifBlank { author.username },
    authorUsername = author.username,
    authorAvatarUrl = author.avatarUrl,
    timestamp = formatGitLabTime(createdAt),
    isUnread = state == "pending",
    actionName = actionName,
    targetType = targetType,
    targetProjectId = target?.projectId ?: project?.id,
    targetIid = iid,
    targetUrl = targetUrl,
    subtitle = body?.lineSequence()?.firstOrNull()?.trim()?.take(180).orEmpty().takeIf { it != targetTitle }.orEmpty(),
    statusBadge = badge.ifBlank { null }
  )
}

/**
 * A merge request opens as soon as its own summary is there: at once when a list already had it,
 * otherwise after the single-MR request. Changes, threads, commits, pipelines and approvals keep
 * loading on the page with their own spinners; a large MR's hundred diff pages no longer hold
 * the screen on "Opening…".
 */
internal fun mergeRequestReadyToOpen(d: MergeRequestDetailState): Boolean =
  d.mergeRequest.error != null || (d.mergeRequest.loaded && d.mergeRequest.data != null)

private data class SavedAccountResult(
  val added: GitLabInstance,
  val instances: List<GitLabInstance>,
  val active: GitLabInstance?,
  val replaced: GitLabInstance?,
  val clientId: String,
)

private data class DeletedAccountResult(
  val removed: GitLabInstance?,
  val instances: List<GitLabInstance>,
  val active: GitLabInstance?,
  val clientId: String,
  val snapshot: DashboardSnapshot?,
)
