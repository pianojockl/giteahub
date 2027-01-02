# GiteaHub Roadmap

Detailed, prioritized work plan for a follow-up agent (or future me). Baseline:
**v0.7.0** at commit `cfd31e0` (2026-12-21). Everything below was verified against the
code at that state, with file references. Tick items off by moving them into the README
feature list when shipped.

The app today in one sentence: an offline-first, token-only, privacy-preserving
GitHub/Gitea/Forgejo repository *reader* with opt-in write support, which just gained
repository discovery/management, read-only Issues/PRs/Releases and a Dashboard —
but the new screens are visually plain, several lists silently cap at 30 items,
and the interactive half of Issues/PRs is still missing.

---

## Progress log

### Shipped: v0.8.0, v0.8.x fixes and v0.9.0 "Discovery & adaptive" (2026-12-23, target 0.9.0)

- v0.8.0: §1 P0 items 1–8 (Markdown bodies, real feature toggles, removal undo, avatars
  via Coil, offline/stale banner, pull-to-refresh, searchable ref bottom sheet), §1 P1
  items 11 (pagination for issues/PRs/releases), 12 (shared chunked `DiffCard`, O(n²)
  fix), 14 (tappable checks + checks on PR detail) and Epic A.1–A.5 (comment on
  issues/PRs, create issues, close/reopen issues and PRs, merge PRs with
  merge/squash/rebase confirmation, PR comments/checks).
- v0.8.x: comment pagination (50/page, Load more), collapsible large diffs (160-line
  preview), true star/watch probes in repository browser, `canAdmin` gating in
  Repository settings, refresh errors keep the existing list visible.
- v0.9.0: item 9 (swipeable Files/README/History tabs with saved selection), item 10
  (adaptive bottom navigation bar / navigation rail), 15/16 (admin gating + star/watch
  truth), 18 (github.com deep links to favorite or prefilled Add repository), 19
  (branch/tag ZIP download via document picker), Epic B (notifications screen with
  unread filter, mark read/all read, open favorite or browser), Epic C (user/org
  profiles from Explore with paginated repos and favorite/open), Epic D (in-app release
  asset downloads streaming to a document picker).

### v0.9.1 hotfix (2026-01-02)

- Deep links fixed: `onDeepLinkHandled()` no longer cancels the suspend lookup before navigation; links route into repo/issue/PR/file/commit/releases screens. Added `www.github.com`, Android share-target (`ACTION_SEND`) for arbitrary Gitea/Forgejo URLs, and rotation-safe link consumption.
- File cache moved from SQLite BLOBs to filesystem files with metadata in Room (DB v5 migration drops the old regenerable `file_cache` table), fixing "Row too big to fit into CursorWindow" for files over ~2 MB. Cache manager clears the filesystem cache too.

### v1.0.0 "Polish & platform" (2026-01-02, target 1.0.0)

- UI/UX polish: pinch-zoom/pan/double-tap image viewer; Material You dynamic
  colour option (Android 12+); shared Markdown OkHttp client; debounced Explore
  search with IME Search; ErrorBanner retry slot; Settings Snackbar instead of
  Toast; offline snapshot commit age; Dashboard/favorite card polish; removal of
  dead components (`RoundedIcon`, `ScreenPadding`, unused BrowseViewModel method).
- Quality: `IssuesRepository`/`NotificationsRepository`/`ProfileRepository`
  gateways plus ViewModel tests for Issues (pagination/filter/create/detail/comment/
  close), Notifications (mark read/all read/errors) and Profiles (pagination/add
  favorite); Robolectric Compose tests for shared components; VisitStore test.
- Release: minified R8 release build with resource shrinking, rolling `latest`
  release and versioned tag releases including `mapping.txt.gz` (landed in
  commits 6225339/910f1f1 and verified on v0.9.1/v1.0.0).
- Deep-link and large-file hotfix from v0.9.1 verified.

Still deferred: full string resources/localization (item 17), two-pane tablet
list-detail layouts (item 20 remainder), full per-line virtualized diff
(item 12 remainder), and the feature epics left for post-1.0 (inline review
comments, wiki, OAuth device flow, tokenless Explore, multi-branch snapshots,
release editing, rename/move, share-target upload).

### v1.1.0 (2026-01-02, target 1.1.0)

- Exact notification deep links reused via shared `routeForFavorite`/`DeepLinkParser`
  (opens issue, pull request, commit, file or releases inside the matching favorite).
- Gitea/Forgejo wiki reader: page list + Markdown page view from the repository menu
  (`WikiScreen`, `WikiViewModel`, wiki APIs/parsers and MockWebServer tests).
- Remembered branch/tag per favorite (`RefStore` shared preferences; RepoViewModel
  restores it on open and saves every change).
- Configurable file/image cache limit (32–512 MB) in Settings → Storage & cache,
  persisted/backed up via SettingsRepository and enforced by the filesystem LRU trim.
- AMOLED Black theme mode added to the Catppuccin theme selector.
- New tests: Gitea wiki endpoints/base64 decoding, GitHub unsupported wiki, RefStore,
  SettingsRepository cache-limit/dynamic-color/backup round-trip.

### Still open after v0.9.0

- Item 17 (string resources/localization) and the two-pane list-detail part of item 20
  (navigation rail is done) remain open.
- Inline PR review comments, labels/milestones/assignees editing, notification deep
  link to the exact issue/PR (currently favorite repo or browser), Gitea wiki,
  OAuth device flow, tokenless Explore, multi-branch offline snapshots and release
  build hardening remain in later releases.

---

## 0. Working rules (read before touching anything)

- **No Android SDK on this machine (FreeBSD).** Never run `./gradlew` locally. Push to
  GitHub and let CI build: JDK 21, SDK 37.2, `assembleDebug testDebugUnitTest lintDebug`.
- Watch a run: `gh run watch <id> --exit-status`; inspect failures fast:
  `gh run view <id> --log-failed 2>/dev/null | grep -E "e: file://|FAILED|What went wrong|AssertionError"`.
- **Release flow:** bump `versionCode`/`versionName` in `app/build.gradle.kts` →
  push main → CI green → `git tag -a vX.Y.Z -m "GiteaHub X.Y.Z" && git push origin vX.Y.Z` →
  watch the tag workflow → `gh release edit vX.Y.Z --notes-file <notes>`.
  APK asset name comes from `versionName`.
- Keep the philosophy: **read-first, write opt-in** (separate encrypted write token),
  no analytics/backend, tokens never leave their server, Catppuccin theming,
  Markdown rendered natively (never load forge HTML).
- Gitea API reference: re-download with
  `curl -o /tmp/opencode/gitea-swagger.json https://gitea.com/api/swagger.v1.json`
  (a copy was at `/tmp/opencode/gitea-swagger.json` — `/tmp` does not persist).
  GitHub API: use `gh api` or the REST docs. Both forges are adapted in parallel:
  extend `ForgeApi.kt` (interface), `GitHubApi.kt`, `GiteaApi.kt`, then
  `RepositoryStore.kt` facade, then ViewModels/UI. Add unit tests for every new parser.
- **Known Kotlin/Compose pitfalls hit before:**
  - Delegated Compose state (`val error by vm.error.collectAsState…`) **cannot smart-cast
    across lambdas** — copy to a local `val` or use `state.error?.let { … }`.
  - `= runBlocking { … }` test expression bodies must end in `Unit` (JUnit
    `initializationError` otherwise).
  - Watch `$var` interpolation when editing Kotlin via shell/python heredocs.
  - New suspend methods on `ForgeApi` break any fake implementations in tests — the
    test suite currently only uses real adapters + MockWebServer, keep it that way.

### File map (where things live)

| Layer | Files |
| --- | --- |
| Models | `data/model/Models.kt` |
| Forge abstraction | `data/forge/ForgeApi.kt` (interface + limits), `ForgeHttp.kt` (shared HTTP + parsers), `ManageParsing.kt` (repo/issue/PR/release/status parsers), `DiffParser.kt`, `EditSupport.kt` |
| Adapters | `data/forge/GitHubApi.kt`, `GiteaApi.kt` |
| Facade | `data/RepositoryStore.kt` (caches, snapshots fallback, favorites, all feature calls) |
| Nav | `ui/GiteaHubNavHost.kt` (22 flat string routes; base64-tokens for ref/path) |
| Screens | `ui/{dashboard,browse,favorites,repo,file,commit,history,issues,pulls,releases,manage,accounts,add,offline,storage,settings,edit}` |
| Shared UI | `ui/components/{Common,LinkActions,SortMenu}.kt`, `ui/markdown/MarkdownView.kt` (Markwon), `ui/file/CodeView.kt` |
| Theme | `ui/theme/Theme.kt` (4 Catppuccin flavors + 9 accents) |

---

## 1. UI/UX improvements (prioritized)

### P0 — quick wins, big visible impact

**1. Render issue/PR/release bodies as Markdown.**
Why: `MarkdownView` already exists (Markwon, tables, anchors, authenticated images) but
IssuesScreens.kt:233–256, PullRequestsScreens.kt:262–264 and ReleasesScreen.kt:137–141
show plain `Text` — GitHub/Gitea content is Markdown, so release notes with headings/links
currently render raw. Highest value-per-effort item in this document.
How: extract a small `MarkdownCard`/`MarkdownBody` wrapper around the existing
`MarkdownView` (image loader can be a stub for these screens initially) and use it for
issue bodies, comments, PR bodies, release notes.
Done when: a release with `## Heading` and a table renders formatted; issue comments with
code fences render as code; existing anchor tests still pass.

**2. Make the repository settings feature toggles real.**
Why: `RepoSettingsScreen` shows *Issues/Wiki/Pull requests* chips hardcoded to `true`
(RepoSettingsScreen load state), because `RepositoryDetails` has no such fields — a save
silently re-enables features the owner disabled. Data-model bug, not just cosmetic.
How: parse `has_issues`, `has_wiki`, `has_pull_requests` (GitHub returns them; Gitea
returns them for repo detail responses) in `ManageParsing.kt` → add to
`RepositoryDetails` (Models.kt) → populate state from `details` in the ViewModel.
Done when: a repo with issues disabled shows the chip off, and a save round-trips it.

**3. Confirmation or undo for "Remove from favorites".**
Why: FavoritesScreen.kt:437–444 deletes instantly on a single tap; only an after-the-fact
snackbar. Accidental taps lose the favorite (and its offline snapshot, since
`removeFavorite` clears snapshots).
How: preferred: Snackbar with **Undo** action — keep the entity in the ViewModel for N
seconds and re-insert on undo (Room autoincrement id changes; key by `repoKey` and
restore via `addFavorite`-style path, or defer actual `removeFavorite` until snackbar
dismiss). Alternative: confirmation dialog. Keep "Remove offline copy" separate as today.
Done when: removing shows an undo affordance that restores the favorite and its position.

**4. Avatars.**
Why: `UserSummary.avatarUrl`, release authors and issue/PR authors carry avatar URLs but
**no avatar is rendered anywhere** — collaborators, social lists, comments and explore
results are name-only. Also `RepositoryDetails.canAdmin` parsed but unused (item 15).
How: add Coil (`io.coil-kt.coil3:coil3-compose` in `gradle/libs.versions.toml` +
`app/build.gradle.kts`), create an `Avatar(url, fallbackInitial)` composable (letter
fallback in a circle), use in: RepoSettings collaborators, social lists, issue/PR detail
authors + comments, Explore users/orgs, Browse cards optionally.
Note: private Gitea avatars may need the token — GitHub avatars are public. Start with
plain loading; only add an authenticated fetcher if a real private instance requires it.
Done when: issue comments show author avatars with letter fallback offline.

**5. Offline/stale-cache indicator in the repo.**
Why: `RepositoryStore` silently serves snapshot or stale cache when offline
(RepositoryStore.kt:236–279, 333–339) — the user cannot tell a live listing from a
1-day-old cache. This is the app's core promise, and it's invisible.
How: (a) expose a connectivity `Flow` (ConnectivityManager NetworkCallback, in
`OfflineStore` or a small `ConnectivityObserver`); (b) have the store report the data
source per load (e.g. wrap results in `Source` enum LIVE/CACHE/SNAPSHOT — the store
already knows which fallback fired); (c) show a small `InfoBanner`-style chip/banner in
RepoScreen header ("Offline · showing snapshot from …"). 
Done when: airplane mode + downloaded snapshot shows the banner; online shows none.

**6. Pull-to-refresh everywhere.**
Why: zero uses of M3 `PullToRefreshBox` in the app; refresh is a top-bar icon or absent
(Dashboard has no refresh at all).
How: wrap the list content of Dashboard, Favorites, Browse, RepoScreen (Files/README),
Issues, PRs, Releases, Offline in `PullToRefreshBox`; wire to the existing
`refresh()/load()` functions. Add `TopAppBarScrollBehavior` on the repo screen while at
it (header collapse) — optional.
Done when: every list screen supports the gesture; no screen still relies only on an icon.

**7. Ref picker as bottom sheet with search.**
Why: the branch/tag picker is an `AlertDialog` with a raw list and no search
(RepoScreen.kt:670–784) — unusable for repos with hundreds of refs (API caps:
50×10 pages Gitea, 100×10 GitHub).
How: `ModalBottomSheet` with an `OutlinedTextField` filter and a `LazyColumn`; 48dp
rows; branches and tags in sections or with a leading icon. Same for the unadopted-repos
dialog (BrowseScreen) and the branch manager (both currently AlertDialogs with
`heightIn` hacks).
Done when: a repo with 200 branches lets you find one by typing 3 letters.

**8. Stop silently truncating lists at 30.**
Why: issues, PRs, releases, PR commits, explore results are all capped at ~30 with no
indication (e.g. GiteaApi `?limit=30`); users think a repo has 30 issues.
How: minimum bar — add a footer "Showing the first 30 — more may exist" when the page is
full. Full fix is item 11 (pagination).
Done when: no list can silently lie about completeness.

### P1 — structural UX work

**9. Real tabs + swipe on RepoScreen.**
Files/README/History are three FilterChips (RepoScreen.kt:346–368). Replace with
`PrimaryTabRow` + `HorizontalPager`; store the selected tab in
`SavedStateHandle` so it survives process death (currently a plain `MutableStateFlow(0)`
in RepoViewModel). Keep `BackHandler` behavior per tab.

**10. Top-level navigation: bottom bar / nav rail.**
Why: there is no bottom bar, drawer or rail — top-level destinations are reachable only
via scattered icons, and Dashboard↔Favorites↔Explore flows feel like pushed screens.
How: `NavigationBar` (Dashboard, Favorites, Explore, Offline, Settings/Accounts under
"more" or a 5th slot) on compact widths; `NavigationRail` on medium/expanded (item 20).
Restructure `GiteaHubNavHost` so top-level routes live outside the repo back stack
(start destination stays Dashboard; repo/file routes push on top). This removes the
"navigate forward to dashboard with popUpTo" workaround in FavoritesScreen.kt:224–229.

**11. Real pagination for issues/PRs/releases (+ comments).**
Extend `ForgeApi.listIssues/listPullRequests/listReleases/listIssueComments` with
page/limit params and a "hasMore" signal (both adapters already paginate repos/commits —
copy that pattern: `ForgeLimits` + `candidatePages`). UI: auto-load on scroll near the
end (`LazyListState`) + a loading footer, replacing the manual "Load more" button for
issues/PRs/releases (commits already paginate manually — convert it too). Tests:
MockWebServer pagination test per adapter.

**12. One shared `DiffCard` composable — and make diffs lazy.**
Why: diff rendering is duplicated in CommitScreen.kt:324–341 and
PullRequestsScreens.kt:310–337, and both render each file's patch as **one** monospace
`Text` in a horizontal scroll — huge layout nodes on big PRs; plus an O(n²) bug:
`patch.split('\n')` is re-evaluated per line inside the loop (PullRequestsScreens.kt:322).
How: shared composable in `ui/components`; split the patch into lines once
(`remember(patch)`), render hunks lazily (chunked `LazyColumn` or `Text` per hunk),
add per-file collapse (expand/collapse state) and a "jump to next file" FAB when >5
files. Centralize the diff colors (added/removed/hunk) in `ui/theme` — they are
currently hardcoded copies of Catppuccin green/red/blue in 3 files (CommitScreen.kt:139–144,
PullRequestsScreens.kt:205–208, EditScreen.kt:372–374).

**13. Lazy code rendering in CodeView.**
Why: CodeView.kt:125–173 renders the entire file as one `Text` in a `verticalScroll`
Column — an 8 MB preview builds one giant AnnotatedString. Same fix style as item 12:
render per line (or per ~100-line block) in a `LazyColumn`, keep the highlighter's
per-line output, keep the wrap toggle (wrapped lines break the "one row per line" model —
use a fixed-height-unwrapped list and fall back to full-text scroll when wrapping is on,
documenting the tradeoff).
Done when: a 500k-line file opens and scrolls without jank (measure with
`androidx.compose.ui.test` Macrobenchmark optionally).

**14. Tappable CI statuses.**
`CommitStatusItem.targetUrl` is parsed but never rendered (CommitScreen.kt:204–222).
Render statuses as chips/rows that open `targetUrl` in the browser; add a
"Checks" section to PR detail using `getCommitStatus(ref, headSha)` (field exists,
currently unused). Color by state (success/failure/pending) with the Catppuccin
green/red/yellow.

**15. Gate repository management on `canAdmin`.**
`RepositoryDetails.canAdmin` is parsed (ManageParsing.kt:37) but the RepoScreen overflow
menu shows "Repository settings…" unconditionally. Hide or disable the entry when
`canAdmin == false` (still allow read-only viewing of settings? — decide: simplest is to
keep the screen read-only when `canAdmin` is false, hide save/collaborator/transfer/delete
sections). Same signal can gate Star/Watch correctness (item 16).

**16. Star/Watch state truth in Browse.**
The star/watch buttons derive their label from the *list source*
(BrowseScreen.kt:503–506), so "My repositories" shows "Star" on already-starred repos.
Fetch real state where cheap: GitHub `GET /repos/{o}/{r}` returns nothing for star state,
but `GET /user/starred/{o}/{r}` returns 204/404 (same for subscription); Gitea has
`GET /repos/{o}/{r}/subscription` with the current user. Add
`isStarred(ref)`/`isWatching(ref)` to ForgeApi (404-tolerant) and use per-card.
Also: one in-flight action currently disables **all** cards (`busy` passed globally) —
track busy per repo key instead.

**17. Strings → resources (+ localization ground work).**
Every UI string is hardcoded (strings.xml contains only `app_name`);
`relativeTime()` in ui/Format.kt emits English only. Move user-facing strings to
`res/values/strings.xml` incrementally (start with new work; convert old screens as they
are touched). Optional proof: a German `values-de`. Not strictly required for
single-user use, but it's the biggest structural hygiene item and blocks any future
locale support.

**18. Deep links.**
The app cannot claim repo URLs despite `data/RepoUrlParser.kt` existing. Add a `VIEW`
intent-filter (https + custom scheme) for `github.com/{o}/{r}…` and, at minimum, a
share-sheet/browser "Open in GiteaHub" for configured Gitea hosts (host allowlist from
accounts + favorites). Route: matching favorite → repo screen; else → Add favorite
prefilled. Start destination flows must be tested with process death.

**19. Download branch archives in-app.**
`ForgeApi.streamArchive` already exists and is only used by the offline worker. Add
"Download branch ZIP" to the repo overflow menu (stream to Downloads via the existing
file-streaming plumbing, FileProvider, like the file save path) — users expect the
GitHub "Code → Download ZIP" affordance.

**20. Adaptive/tablet layouts (list–detail).**
Zero `WindowSizeClass` usage; single-column phone layout. The sibling project
(`bornprowser`) targets tablets, and this app's RepoScreen (file list + preview) and
Issues (list + detail) are natural list-detail pairs. How: `WindowSizeClass` from
material3-adaptive; medium/expanded shows two panes in RepoScreen and a nav rail
(item 10); keep phone flow unchanged. `gradle/libs.versions.toml` needs
`material3-adaptive`.

### P2 — polish (do opportunistically)

| # | Item | Where | Note |
| --- | --- | --- | --- |
| 21 | Predictive back for directory-up | RepoScreen.kt:168 | `PredictiveBackHandler` or push folder navigation as routes |
| 22 | Type-safe Navigation 3 DSL | GiteaHubNavHost.kt | Optional; current base64-token routes work |
| 23 | Skeleton loading, not full-screen spinner | Common.kt LoadingBox | Lists flash "empty" on first frame (initial `emptyList()`) |
| 24 | `collectAsStateWithLifecycle` in ReleasesScreen.kt:81 | Only screen still using plain `collectAsState` | |
| 25 | Image viewer with zoom/pan/full-screen | FileScreen.kt:477–517 | Photos open at fit-width only |
| 26 | Dynamic color (Material You) option | Theme.kt | Alongside, not replacing, Catppuccin |
| 27 | Remove deprecated `statusBarColor/navigationBarColor` writes | Theme.kt:219–220 | Migrate to insets controller/scrim defaults |
| 28 | Fix Markdown image loading | MarkdownView.kt:79,153 | `runBlocking` per image on a Markwon thread; fresh `OkHttpClient` per instance; add a memory/disk image cache |
| 29 | Dashboard polish | DashboardScreen.kt | Remember the visited-sort computation (72–75), remove redundant repo/subtitle duplication, use `EmptyState`, add refresh |
| 30 | Dead code | Common.kt:138–157, BrowseViewModel.kt:187 | Delete `RoundedIcon`, `ScreenPadding`, `dismissError()` |
| 31 | Search UX in Browse | BrowseScreen.kt | Debounced live search + IME `Search` action; stale-while-revalidate on source switch (currently clears list → flash) |
| 32 | ErrorBanner retry slot | Common.kt:60 | Add optional `onRetry` param; removes hand-rolled banner+button pairs everywhere |
| 33 | Offline snapshot progress | OfflineScreen.kt:180–192 | Worker only exposes a boolean; report bytes/percent via setProgress |
| 34 | Show snapshot `commitAt` | OfflineScreen.kt:203 | Field exists, unused; display "as of <commit/date>" |
| 35 | Toast → Snackbar in Settings/Edit/LinkActions | SettingsScreen.kt:78–83, EditScreen.kt:94 | Consistency |
| 36 | `Favorite.accountId` visibility | FavoritesScreen cards | Small chip "via @user" to explain which account backs a favorite |

---

## 2. New features (prioritized)

### A. Make Issues and Pull Requests interactive ⭐ the headline feature

The data layer follows a strict read/write split; everything below writes, so it all
goes through the existing **write-token** flow (`writeApiForFavorite` pattern in
RepositoryStore.kt) and only for accounts with a write token. Suggested order
(each is independently shippable):

1. **Comment on issues and PRs** — `POST /repos/{o}/{r}/issues/{index}/comments`
   works for both issues *and* PRs on both forges (Gitea & GitHub share the issue
   comments endpoint for PRs). Body `{text|body}`. Smallest possible write feature,
   perfect first step: comment field + send button at the bottom of issue/PR detail,
   optimistic append or reload.
2. **Create issues** — `POST /repos/{o}/{r}/issues` `{title, body, labels?}`.
   FAB on IssuesScreen → dialog/sheet with title/body (+ label picker as stage 2).
3. **Close/reopen issues** — `PATCH /repos/{o}/{r}/issues/{index}` `{state}`.
   State chip on issue detail.
4. **Close/reopen PRs** — Gitea: `PATCH /repos/{o}/{r}/pulls/{index}` `{state}`;
   GitHub: `PATCH /repos/{o}/{r}/pulls/{number}` `{state: closed}`. Note the
   "Read-only view" caption in PullRequestsScreens.kt:268 must go when this lands.
5. **Merge a PR** — Gitea: `POST /repos/{o}/{r}/pulls/{index}/merge`
   `{Do: "merge"}`; GitHub: `PUT /repos/{o}/{r}/pulls/{number}/merge`
   `{merge_method}`. Confirmation dialog naming the merge style (merge/rebase/squash
   where supported), gated on `mergeable == true` (field already parsed), disabled
   with an explanation when not. After merge: state refresh + option to delete the
   branch (branch deletion API already exists).
6. **Inline PR review comments** (bigger; stage 2 of this epic) —
   GitHub `POST /repos/{o}/{r}/pulls/{n}/comments` (needs commit_id + position or
   side/line), Gitea `POST /repos/{o}/{r}/pulls/{index}/comments`. Tapping a diff
   line in `DiffCard` (item 12) opens a comment sheet. Rendering existing review
   comments on the diff: `GET pulls/{n}/comments`. This is the most involved item —
   treat as its own release.

All of the above needs: ForgeApi methods + both adapters + MockWebServer tests +
RepositoryStore facade functions returning `Result<…>` + ViewModel state + UI.
Existing PR creation (from the editor) already proves the write pipeline works.

Done when: an issue can be filed, discussed and closed in-app; a PR can be commented,
closed, reopened and merged — each with the write token and clear errors otherwise.

### B. Notifications

Gitea: `GET /notifications` (+ `/repos/{o}/{r}/notifications`, mark-read via
`PUT /notifications`); GitHub: `GET /notifications`. Both are token-scoped and cheap.
New top-level screen: list (unread filter), subject type icon (issue/PR/commit/repo),
tap → deep link into the issue/PR screen (needs repo routing by owner/name → favorite
lookup, or an "open in browser" fallback), mark-read on open, "mark all read".
Manual refresh only (no background polling initially); a periodic WorkManager check
with an opt-in setting is a nice follow-up. Pairs perfectly with item 10 (5th nav slot).

### C. User & organization profiles

Tappable authors everywhere (avatars, item 4) route to a new
`user/{accountId}/{login}` screen: bio, avatar, follower basics,
"Repositories" list with add-to-favorites/star actions (GitHub:
`users/{u}`, `users/{u}/repos`, orgs via `orgs/{o}/repos`; Gitea: `users/{username}`,
`users/{username}/repos`). Entry points: Explore users, social lists, issue/PR authors.
This is what makes Explore results feel like an app rather than a link list.

### D. Release asset downloads in-app (+ release management)

Today assets open in the browser — which **fails for private repos** (no auth header).
In-app download through the existing streaming/FileProvider plumbing fixes private
repos and is the primary goal; downloads should respect the write-token-free read path.
Stage 2 (write token): create/edit releases via `POST/PATCH /repos/{o}/{r}/releases`
(title, notes Markdown, tag, draft/prerelease flags).

### E. Easier token onboarding (OAuth / device flow)

GitHub supports the **OAuth device authorization flow** (no client secret in-app;
`verification_uri` + user_code, poll for the token) with fine-grained scopes — this fits
the app's token philosophy perfectly. Gitea instances vary (need an OAuth app per
instance; device flow exists for Gitea ≥1.17 behind instance settings) — offer PAT as
fallback, GitHub device flow first. Keep manual entry as the escape hatch.

### F. Wiki reading (Gitea/Forgejo first)

Gitea has wiki APIs (`/repos/{o}/{r}/wiki/page/{pageName}`, `/wiki/pages`). Add a
"Wiki" tab/entry on RepoScreen rendering pages through `MarkdownView`; offline-friendly
since pages are just Markdown. GitHub wikis have no REST API (they're a git repo) —
either skip GitHub or clone via the git protocol (large effort; skip initially).

### G. Explore without an account + cross-account search

Explore currently requires a connected account with a read token. GitHub public search
works unauthenticated (rate-limited) and Gitea `/repos/search` is usually public — allow
account-less Explore with a rate-limit notice; adding to favorites already works
tokenless for public repos. Stage 2: federated search across *all* connected accounts in
one result list (badge per forge).

### H. Multi-branch offline snapshots

The single biggest offline limitation (README.md:95): snapshots cover only the default
branch. Extend the offline schema to key snapshots by `(favoriteId, ref)`, allow
"Download this branch/tag for offline" from the repo screen's current ref, and let the
offline fallback serve whatever branch was last browsed. Watch the caps (200 MB/350 MB)
— show total snapshot storage per repo in the Offline screen with per-branch chips.

### I. First-class PR creation from the repo (beyond the editor)

Today PR creation is hidden inside the file editor flow. Add "Open pull request" in
the repo overflow when `canWrite`: pick head branch (from `listRefs`), base branch,
title/body → `createPullRequest` (API already exists and tested). Pairs with branch
manager ("branch created → open PR?" hint).

### J. File rename/move

README.md:97 lists it as a limitation. Gitea contents API supports a `from_path` on
PUT (move); GitHub needs delete+create in one commit via the git data API (two calls) or
the contents API delete+create (two commits). Start with Gitea `from_path`, GitHub
delete+create with a clear "two commits" caveat, both in the file viewer's edit affordance.

### K. Share-target upload

`ACTION_SEND`/`SEND_MULTIPLE` intent-filter: "Upload to GiteaHub" → pick favorite +
branch + path → reuse the existing upload pipeline. Small, very handy on Android.

### L. Settings & personalization

- **Cache size limits** (the Settings roadmap card admits it): user-configurable cap
  for the 64 MB file LRU and per-cache limits in StorageScreen.
- **Remember the last-browsed ref per favorite** (README.md:106) — persist
  `selectedRef` on the favorite; today every visit resets to the default branch.
- **Default account for Explore**, so it doesn't always pick the first account.
- **AMOLED theme**: pure-black background variant of the dark Catppuccin flavors.

### M. In-app PDF rendering (optional, heavy)

`pdfium-android` or similar to render PDFs without leaving the app (README.md:103).
Large effort, external viewer works fine — do only if the tablet use case demands it.

### Explicitly NOT planned (rejected)

- Active-account switching UI (deliberately kept per-flow account selection).
- Browser OAuth on Gitea instances without device flow (PAT stays the answer).
- Any analytics/telemetry/backend — permanent "no".

---

## 3. Quality & technical debt

| Item | Where | Note |
| --- | --- | --- |
| ViewModel/Compose tests | none exist | Robolectric test for `VisitStore`; plain JUnit for new ViewModels' state machines (they're pure Kotlin + interfaces); screenshot tests optional (Roborazzi) |
| Release build hardening | app/build.gradle.kts | `isMinifyEnabled = false` today; enable R8 with proguard rules for kotlinx-serialization/OkHttp/Markwon and ship a *release* APK artifact (currently debug only) |
| Baseline profiles | none | Startup perf; `androidx.profileinstaller` + macrobenchmark module, or skip until 1.0 |
| Per-item P2 performance fixes | see P2 table | items 13, 28, 31 (+ Dashboard remember) |
| Lint hygiene | `lintDebug` in CI | keep at zero errors; add `testTag`s while touching screens |
| README + Settings roadmap card | README.md, SettingsScreen.kt:245 | Update on every release; link this file from both |

---

## 4. Suggested release sequence

**v0.8.0 — "Interactive"** (make the 0.7.0 features feel finished)
Items: 1 (Markdown bodies), 2 (settings toggles), 3 (remove undo), 4 (avatars),
5 (offline banner), 6 (pull-to-refresh), 7 (ref sheet), 8 (truncation notices),
11 (pagination), 12 (DiffCard + lazy diffs), 14 (tappable statuses), and epic **A.1–A.5**
(issue/PR comment, create, close/reopen, merge) as the headline.
This is a coherent "Issues & PRs are real now" release.

**v0.9.0 — "Discovery & adaptive"**
Items: 9 (tabs), 10 (bottom nav/rail), 15/16 (admin/star truth), 17 (strings groundwork),
18 (deep links), 19 (branch ZIP), 20 (tablet list-detail), epics **B** (notifications),
**C** (profiles), **D** (in-app asset downloads).

**v1.0.0 — "Polish & platform"**
Items: 13 (lazy code), 21–28 polish sweep, 29–36 table, epics **E** (device flow),
**F** (wiki), **G** (tokenless explore), **H** (multi-branch snapshots), release build
hardening + baseline profiles.

Each release: green CI, tests for every new parser/adapter call, README feature list and
limitations updated, `ROADMAP.md` ticks moved over, tag + notes as per §0.
