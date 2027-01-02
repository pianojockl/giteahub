@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.repo

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.DataOrigin
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.FileSortField
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.RefInfo
import org.pianojockl.giteahub.data.model.RefKind
import org.pianojockl.giteahub.data.model.RefSet
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepositoryDetails
import org.pianojockl.giteahub.data.model.SortDirection
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.ForgeBadge
import org.pianojockl.giteahub.ui.components.InfoBanner
import org.pianojockl.giteahub.ui.components.LinkMenuButton
import org.pianojockl.giteahub.ui.components.LinkMenuCopyItem
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.components.SortMenuButton
import org.pianojockl.giteahub.ui.markdown.MarkdownView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.ui.relativeTime
import java.io.OutputStream
import kotlinx.coroutines.launch

@Composable
fun RepoScreen(
    favorite: Favorite?,
    ref: String,
    path: String,
    repositoryDetails: RepositoryDetails?,
    languages: Map<String, Long>,
    dataOrigin: DataOrigin?,
    entries: List<RepoEntry>,
    loading: Boolean,
    error: String?,
    datesLoading: Boolean,
    datesError: String?,
    sortField: FileSortField,
    sortDirection: SortDirection,
    readme: ReadmeState,
    tab: Int,
    refs: RefSet?,
    refsLoading: Boolean,
    refsError: String?,
    commits: List<CommitInfo>,
    commitsLoading: Boolean,
    commitsLoadingMore: Boolean,
    commitsError: String?,
    hasMoreCommits: Boolean,
    treeEntries: List<RepoEntry>,
    treeLoading: Boolean,
    treeError: String?,
    treeTruncated: Boolean,
    onLoadTree: (Boolean) -> Unit,
    canWrite: Boolean,
    branchBusy: Boolean,
    branchError: String?,
    branchMessage: String?,
    onNewFile: () -> Unit,
    onUploadFile: () -> Unit,
    onCreateBranch: (String) -> Unit,
    onDeleteBranch: (String) -> Unit,
    onClearBranchMessage: () -> Unit,
    loadImage: suspend (String) -> FilePayload,
    saveArchive: suspend (OutputStream) -> Unit,
    onLoadDirectory: (String) -> Unit,
    onSelectTab: (Int) -> Unit,
    onOpenFile: (String) -> Unit,
    onOpenPdf: (String) -> Unit,
    onOpenReleases: () -> Unit,
    onOpenWiki: () -> Unit,
    onOpenIssues: () -> Unit,
    onOpenPullRequests: () -> Unit,
    onOpenRepoSettings: () -> Unit,
    onOpenCommit: (String) -> Unit,
    onGoUp: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onSortFieldChange: (FileSortField) -> Unit,
    onSortDirectionChange: (SortDirection) -> Unit,
    onLoadRefs: () -> Unit,
    onSelectRef: (String) -> Unit,
    onLoadMoreCommits: () -> Unit,
    onRetryCommits: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRefPicker by remember { mutableStateOf(false) }
    var showFinder by remember { mutableStateOf(false) }
    var showBranchManager by remember { mutableStateOf(false) }
    var authoringMenuOpen by remember { mutableStateOf(false) }
    var localTab by rememberSaveable { mutableIntStateOf(tab) }
    LaunchedEffect(Unit) { if (localTab != tab) onSelectTab(localTab) }
    LaunchedEffect(tab) { if (localTab != tab) localTab = tab }
    val pagerState = rememberPagerState(initialPage = localTab, pageCount = { 3 })
    LaunchedEffect(localTab) { if (pagerState.currentPage != localTab) pagerState.scrollToPage(localTab) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            if (page != localTab) {
                localTab = page
                onSelectTab(page)
            }
        }
    }
    val repoUrl = favorite?.let { f ->
        f.htmlUrl.ifBlank {
            if (f.kind == ForgeKind.GITHUB) {
                "https://github.com/${f.owner}/${f.repo}"
            } else {
                "${f.serverUrl.trimEnd('/')}/${f.owner}/${f.repo}"
            }
        }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val saveZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val out = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open the chosen file.")
                        out.use { saveArchive(it) }
                    }
                }
                snackbarHostState.showSnackbar(
                    result.fold(
                        { "ZIP archive saved." },
                        { "Could not save ZIP: ${it.message ?: "unknown error"}" },
                    ),
                )
            }
        }
    }
    BackHandler(enabled = localTab == 0 && path.isNotBlank()) { onGoUp() }

    if (showRefPicker) {
        RefPickerDialog(
            currentRef = ref,
            refs = refs,
            loading = refsLoading,
            error = refsError,
            onRetry = onLoadRefs,
            onSelect = { name ->
                showRefPicker = false
                onSelectRef(name)
            },
            onDismiss = { showRefPicker = false },
        )
    }

    if (showBranchManager && favorite != null) {
        BranchManagerDialog(
            branches = refs?.branches.orEmpty(),
            defaultBranch = favorite.defaultBranch,
            loading = refsLoading,
            loadError = refsError,
            busy = branchBusy,
            error = branchError,
            message = branchMessage,
            onReload = onLoadRefs,
            onCreate = onCreateBranch,
            onDelete = onDeleteBranch,
            onDismiss = {
                showBranchManager = false
                onClearBranchMessage()
            },
        )
    }
    if (showFinder) {
        FileFinderDialog(
            entries = treeEntries,
            loading = treeLoading,
            error = treeError,
            truncated = treeTruncated,
            onRetry = { onLoadTree(true) },
            onSelect = { entry ->
                showFinder = false
                when {
                    entry.isDirectory -> {
                        onSelectTab(0)
                        onLoadDirectory(entry.path)
                    }
                    FileTypes.isPdf(entry.path) -> onOpenPdf(entry.path)
                    else -> onOpenFile(entry.path)
                }
            },
            onDismiss = { showFinder = false },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = favorite?.let { "${it.owner}/${it.repo}" } ?: "Repository",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (favorite != null) {
                            Text(
                                text = favorite.kind.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = { if (localTab == 0 && path.isNotBlank()) onGoUp() else onBack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (localTab == 0 && path.isNotBlank()) "Up one directory" else "Back",
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            onLoadTree(false)
                            showFinder = true
                        },
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Find file in repository")
                    }
                    if (repoUrl != null) {
                        LinkMenuButton(
                            url = repoUrl,
                            copyItems = listOf(LinkMenuCopyItem("Copy repository URL", repoUrl)),
                        )
                    }
                    Box {
                        IconButton(onClick = { authoringMenuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Repository actions")
                        }
                        DropdownMenu(
                            expanded = authoringMenuOpen,
                            onDismissRequest = { authoringMenuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Download ZIP archive") },
                                onClick = {
                                    authoringMenuOpen = false
                                    saveZipLauncher.launch("${favorite?.repo ?: "repository"}-${ref.replace('/', '_')}.zip")
                                },
                            )
                            DropdownMenuItem(text = { Text("Releases") }, onClick = { authoringMenuOpen = false; onOpenReleases() })
                            if (favorite?.kind == ForgeKind.GITEA) {
                                DropdownMenuItem(text = { Text("Wiki") }, onClick = { authoringMenuOpen = false; onOpenWiki() })
                            }
                            DropdownMenuItem(text = { Text("Issues") }, onClick = { authoringMenuOpen = false; onOpenIssues() })
                            DropdownMenuItem(text = { Text("Pull requests") }, onClick = { authoringMenuOpen = false; onOpenPullRequests() })
                            if (canWrite) {
                                DropdownMenuItem(
                                    text = { Text("Repository settings, collaborators & social") },
                                    onClick = { authoringMenuOpen = false; onOpenRepoSettings() },
                                )
                                DropdownMenuItem(
                                    text = { Text("New text file") },
                                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                    onClick = { authoringMenuOpen = false; onNewFile() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Upload file") },
                                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                    onClick = { authoringMenuOpen = false; onUploadFile() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Manage branches") },
                                    leadingIcon = { Icon(Icons.Filled.CallSplit, contentDescription = null) },
                                    onClick = {
                                        authoringMenuOpen = false
                                        onClearBranchMessage()
                                        onLoadRefs()
                                        showBranchManager = true
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh repository")
                    }
                },
            )
        },
    ) { padding ->
        if (favorite == null) {
            if (error != null) {
                Box(Modifier.padding(padding).padding(16.dp)) { ErrorBanner(error) }
            } else {
                LoadingBox(modifier = Modifier.padding(padding))
            }
            return@Scaffold
        }
        PullToRefreshBox(
            isRefreshing = loading,
            onRefresh = onRefresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    RepoHeader(
                        favorite = favorite,
                        ref = ref,
                        details = repositoryDetails,
                        languages = languages,
                        onChooseRef = {
                            onLoadRefs()
                            showRefPicker = true
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    PrimaryTabRow(
                        selectedTabIndex = localTab,
                        containerColor = MaterialTheme.colorScheme.background,
                    ) {
                        listOf("Files", "README", "History").forEachIndexed { index, label ->
                            Tab(
                                selected = localTab == index,
                                onClick = {
                                    localTab = index
                                    onSelectTab(index)
                                },
                                text = { Text(label) },
                            )
                        }
                    }
                }
                if (dataOrigin == DataOrigin.SNAPSHOT || dataOrigin == DataOrigin.STALE_CACHE) {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        InfoBanner(
                            if (dataOrigin == DataOrigin.SNAPSHOT) {
                                "Offline copy — showing the downloaded snapshot."
                            } else {
                                "Showing a cached listing — the forge could not be reached."
                            },
                        )
                    }
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) { page ->
                    when (page) {
                        0 -> LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "sort") {
                                SortControls(
                                    field = sortField,
                                    direction = sortDirection,
                                    datesLoading = datesLoading,
                                    datesError = datesError,
                                    onFieldChange = onSortFieldChange,
                                    onDirectionChange = onSortDirectionChange,
                                )
                            }
                            if (path.isNotBlank()) {
                                item(key = "breadcrumb") {
                                    Breadcrumbs(favorite, path, onLoadDirectory)
                                }
                            }
                            if (loading) {
                                item(key = "loading") {
                                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp))
                                }
                            }
                            if (error != null) {
                                item(key = "error") {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ErrorBanner(error)
                                        TextButton(onClick = onRefresh) { Text("Try again") }
                                    }
                                }
                            } else if (!loading && entries.isEmpty()) {
                                item(key = "empty") {
                                    EmptyState(
                                        title = if (path.isBlank()) "This repository is empty" else "This directory is empty",
                                        body = "There are no files to show at this revision.",
                                    )
                                }
                            }
                            items(entries, key = { it.path }) { entry ->
                                EntryRow(
                                    entry = entry,
                                    sortField = sortField,
                                    datesLoading = datesLoading,
                                    modifiedAt = if (sortField == FileSortField.LAST_MODIFIED) entry.lastModifiedAt else null,
                                    onClick = {
                                        when {
                                            entry.isDirectory -> onLoadDirectory(entry.path)
                                            FileTypes.isPdf(entry.path) -> onOpenPdf(entry.path)
                                            else -> onOpenFile(entry.path)
                                        }
                                    },
                                )
                            }
                        }

                        1 -> {
                            val readmeScroll = rememberScrollState()
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(readmeScroll)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                ReadmePane(
                                    readme = readme,
                                    loadImage = loadImage,
                                    onOpenFile = onOpenFile,
                                    onRetry = onRefresh,
                                    onScrollToOffset = { y ->
                                        scope.launch { readmeScroll.animateScrollTo(y.coerceAtLeast(0)) }
                                    },
                                )
                            }
                        }

                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (commitsLoading) {
                                item(key = "commits-loading") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Text("Loading commits on $ref…")
                                    }
                                }
                            }
                            if (commitsError != null && commits.isEmpty()) {
                                item(key = "commits-error") {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ErrorBanner(commitsError)
                                        TextButton(onClick = onRetryCommits) { Text("Try again") }
                                    }
                                }
                            } else if (!commitsLoading && commits.isEmpty() && commitsError == null) {
                                item(key = "commits-empty") {
                                    EmptyState(
                                        title = "No commits found",
                                        body = "This revision has no commit history that the account can read.",
                                    )
                                }
                            }
                            items(commits, key = { it.sha }) { commit ->
                                CommitRow(commit = commit, onClick = { onOpenCommit(commit.sha) })
                            }
                            if (commitsError != null && commits.isNotEmpty()) {
                                item(key = "commits-more-error") {
                                    Text(
                                        commitsError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            if (commitsLoadingMore) {
                                item(key = "commits-loading-more") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Text("Loading more commits…")
                                    }
                                }
                            } else if (hasMoreCommits) {
                                item(key = "commits-more") {
                                    TextButton(
                                        onClick = onLoadMoreCommits,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text("Load more commits") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoHeader(
    favorite: Favorite,
    ref: String,
    details: RepositoryDetails?,
    languages: Map<String, Long>,
    onChooseRef: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgeBadge(favorite.kind)
                Text(
                    text = favorite.serverUrl.removePrefix("https://").removePrefix("http://"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (details != null) {
                val badges = buildList {
                    if (details.isArchived) add("Archived")
                    if (details.isFork) add("Fork")
                    if (details.isPrivate) add("Private")
                    if (details.isTemplate) add("Template")
                }
                if (badges.isNotEmpty()) {
                    Spacer(Modifier.height(5.dp))
                    Text(badges.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "★ ${details.stars} · Forks ${details.forks} · Watchers ${details.watchers} · Open issues ${details.openIssues}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (details.topics.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Topics: ${details.topics.joinToString(" · ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (languages.isNotEmpty()) {
                    val total = languages.values.sum().coerceAtLeast(1L)
                    val summary = languages.entries.sortedByDescending { it.value }.take(3).joinToString(" · ") {
                        "${it.key} ${(it.value * 100 / total)}%"
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(summary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                details.parent?.let {
                    Text("Fork of $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (favorite.description.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                Text(
                    text = favorite.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(9.dp))
            if (favorite.lastCommitTitle != null) {
                Text(
                    text = favorite.lastCommitTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
            }
            Text(
                text = buildString {
                    if (favorite.isApproximate) append("~ ")
                    append(relativeTime(favorite.sortTimestamp.takeIf { it > 0 }))
                    if (favorite.lastCommitAuthor != null) {
                        append(" · ")
                        append(favorite.lastCommitAuthor)
                    }
                    append(" · default branch ")
                    append(favorite.defaultBranch)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (favorite.lastError != null) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "Refresh failed: ${favorite.lastError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(9.dp))
            OutlinedButton(
                onClick = onChooseRef,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Icon(Icons.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Revision: ${ref.ifBlank { favorite.defaultBranch }}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose branch or tag")
            }
        }
    }
}

@Composable
private fun SortControls(
    field: FileSortField,
    direction: SortDirection,
    datesLoading: Boolean,
    datesError: String?,
    onFieldChange: (FileSortField) -> Unit,
    onDirectionChange: (SortDirection) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SortMenuButton(
                field = field,
                direction = direction,
                options = FileSortField.entries,
                optionLabel = { it.label },
                onFieldChange = onFieldChange,
                onDirectionChange = onDirectionChange,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Folders first",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (field == FileSortField.LAST_MODIFIED && datesLoading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            Text(
                "Loading last-modified dates…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (field == FileSortField.LAST_MODIFIED && datesError != null) {
            Text(
                text = datesError,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun RefPickerDialog(
    currentRef: String,
    refs: RefSet?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Branch or tag",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search branches and tags") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (loading && refs == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Loading branches and tags…")
                }
            }
            if (error != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ErrorBanner(error)
                    TextButton(onClick = onRetry) { Text("Try again") }
                }
            }
            if (refs != null) {
                val q = query.trim()
                val filteredBranches = refs.branches.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
                val filteredTags = refs.tags.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
                if (filteredBranches.isEmpty() && filteredTags.isEmpty()) {
                    Text(
                        if (q.isEmpty()) "This repository has no branches or tags." else "No branches or tags match “$q”.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (filteredBranches.isNotEmpty()) {
                            item(key = "branches-header") {
                                RefSectionLabel("Branches (${filteredBranches.size})")
                            }
                            items(filteredBranches, key = { "branch-${it.name}" }) { info ->
                                RefOptionRow(info, selected = info.name == currentRef, onClick = { onSelect(info.name) })
                            }
                        }
                        if (filteredTags.isNotEmpty()) {
                            item(key = "tags-header") {
                                RefSectionLabel("Tags (${filteredTags.size})")
                            }
                            items(filteredTags, key = { "tag-${it.name}" }) { info ->
                                RefOptionRow(info, selected = info.name == currentRef, onClick = { onSelect(info.name) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RefSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun RefOptionRow(info: RefInfo, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = info.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (info.isDefault || info.sha.isNotBlank()) {
                Text(
                    text = buildString {
                        if (info.isDefault) append("default branch")
                        if (info.isDefault && info.sha.isNotBlank()) append(" · ")
                        if (info.sha.isNotBlank()) append(info.sha.take(7))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Filled.Check,
                contentDescription = "Selected revision",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun CommitRow(commit: CommitInfo, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Text(
                text = commit.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = buildString {
                        if (commit.authorName.isNotBlank()) append(commit.authorName)
                        if (commit.authorName.isNotBlank()) append(" · ")
                        append(relativeTime(commit.date.takeIf { it > 0 }))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = commit.sha.take(8),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun Breadcrumbs(
    favorite: Favorite,
    path: String,
    onLoadDirectory: (String) -> Unit,
) {
    val segments = path.split('/').filter { it.isNotBlank() }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = { onLoadDirectory("") }) {
            Text("${favorite.owner}/${favorite.repo}", maxLines = 1)
        }
        var prefix = ""
        segments.forEach { segment ->
            prefix = if (prefix.isEmpty()) segment else "$prefix/$segment"
            val target = prefix
            Text("/", color = MaterialTheme.colorScheme.outline)
            TextButton(onClick = { onLoadDirectory(target) }) {
                Text(segment, maxLines = 1)
            }
        }
    }
}

@Composable
private fun EntryRow(
    entry: RepoEntry,
    sortField: FileSortField,
    datesLoading: Boolean,
    modifiedAt: Long?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = entryIcon(entry),
            contentDescription = null,
            tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (entry.isDirectory) FontWeight.Medium else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.isSubmodule) {
                Text(
                    "Submodule",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (sortField == FileSortField.LAST_MODIFIED) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    modifiedAt != null -> relativeTime(modifiedAt)
                    datesLoading -> "…"
                    else -> "—"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (!entry.isDirectory && entry.size != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = FileTypes.formatSize(entry.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun entryIcon(entry: RepoEntry): ImageVector = when {
    entry.isDirectory -> Icons.Filled.Folder
    entry.isSubmodule -> Icons.Filled.InsertDriveFile
    FileTypes.isMarkdown(entry.path) -> Icons.Filled.Description
    FileTypes.isImage(entry.path) -> Icons.Filled.Image
    FileTypes.isPdf(entry.path) -> Icons.Filled.PictureAsPdf
    FileTypes.isKnownBinary(entry.path) -> Icons.Filled.InsertDriveFile
    else -> Icons.Filled.Code
}

@Composable
private fun ReadmePane(
    readme: ReadmeState,
    loadImage: suspend (String) -> FilePayload,
    onOpenFile: (String) -> Unit,
    onRetry: () -> Unit,
    onScrollToOffset: (Int) -> Unit,
) {
    when {
        readme.loading -> Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
            Spacer(Modifier.width(12.dp))
            Text("Loading README…")
        }
        readme.error != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ErrorBanner(readme.error)
            TextButton(onClick = onRetry) { Text("Try again") }
        }
        readme.content == null -> EmptyState(
            title = "No README found",
            body = "This repository has no README at its root for the selected revision, or it could not be read.",
        )
        else -> Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            MarkdownView(
                markdown = readme.content,
                currentPath = "README.md",
                loadImage = loadImage,
                onOpenInternal = onOpenFile,
                onScrollToOffset = onScrollToOffset,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
