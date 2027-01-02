# GiteaHub

A small, ad-free Android client for reading repositories you care about on
**Gitea/Forgejo** and **GitHub**, with offline snapshots and opt-in editing.
Favorites from every source live in one list with configurable sorting, and files can be
read on any branch or tag.

Built with Kotlin and Jetpack Compose, in the Catppuccin colour palette.

Planned work (UI improvements, new features, technical debt) is tracked in
[ROADMAP.md](ROADMAP.md).

## Features (1.1.0)

- [x] Local favorites from GitHub and self-hosted Gitea/Forgejo, added by URL
- [x] Browse an account's own/collaborator/organization repositories and its starred repositories, then add any of them to favorites
- [x] **Dashboard:** a new start screen with a greeting, favorite/offline counts, quick links, recent favorites and the most-visited repositories (visit counts are tracked locally)
- [x] **Explore:** search repositories, issues, users and organizations on the selected account's forge; open results in the browser, star/watch/fork or add repositories to favorites
- [x] **Repository browser:** browse My repositories, Starred, Watched and Most visited sources for each account, with search/topic/archived/template filters, Add favorite, Star/Unstar, Watch/Unwatch, Fork and Create repository actions; Gitea/Forgejo admins can also adopt unadopted repositories
- [x] **Repository settings:** edit name, description, private/archived flags, feature toggles (issues/wiki/pull requests), default branch and topics; list/add/remove collaborators; list stargazers/watchers/forks; transfer ownership; delete the repository (with confirmation)
- [x] **Richer repository metadata:** archived/fork/private/template badges, topics, star/fork/watcher/open-issue counts and language percentages on the repository header
- [x] **Wiki reader (Gitea/Forgejo):** repository menu → Wiki lists wiki pages and renders page Markdown natively
- [x] **Notification deep links:** tapping a notification opens the exact issue, pull request, commit, file or releases screen in the matching favorite (or the browser if the repository is not a favorite)
- [x] **Remembered branch/tag:** each favorite remembers the last browsed branch or tag and returns to it next time
- [x] **Configurable file cache limit:** Settings → Storage & cache lets you choose 32/64/128/256/512 MB for the filesystem file/image LRU cache
- [x] **AMOLED Black theme:** pure-black dark theme variant alongside Latte, Mocha, Macchiato and Frappé
- [x] **Image viewer zoom & pan:** pinch to zoom, drag to pan, double-tap to toggle zoom, and Reset zoom in the image preview
- [x] **Material You option:** on Android 12+ Settings can use system dynamic colours instead of the Catppuccin palette
- [x] **UI polish:** debounced live Explore search with keyboard Search action, Snackbar notices in Settings, retry-capable error banners, shared Markdown image client, offline copy commit age, and dead-code cleanup
- [x] **Tests:** data/parser/adapter tests plus ViewModel tests (Issues, Notifications, Profiles), Robolectric Compose component tests and VisitStore/Room-compatible filesystem cache tests
- [x] **Minified release builds:** CI builds a minified/shrunk release APK with R8, publishes versioned and rolling `latest` APKs plus `mapping.txt.gz`
- [x] **Adaptive navigation:** bottom navigation on phones, navigation rail on wide screens (Dashboard, Favorites, Explore, Offline, Settings)
- [x] **Swipeable repository tabs:** Files / README / History use real tabs with horizontal swipe (selected tab survives configuration changes)
- [x] **Notifications:** per-account notification list with unread filter, pull-to-refresh, mark read, mark all read, type icons and tap-to-open (matching favorite repository or browser)
- [x] **User & organization profiles:** open profiles from Explore with avatar, bio, facts, counts, paginated repository list and Add favorite / Open actions
- [x] **In-app release asset downloads:** stream release assets to a document-picker location (works for private repos with the account token)
- [x] **Branch ZIP downloads:** download the current branch/tag archive as a ZIP from the repository overflow menu
- [x] **GitHub deep links & share target:** github.com/www.github.com links open the favorite directly (repository, issue, pull request, commit, file or releases) or pre-fill Add repository; URLs shared from any app (including self-hosted Gitea/Forgejo links) open GiteaHub via the Android share sheet
- [x] **Star/watch truth:** repository browser probes actual starred/watched state per visible card and updates after actions
- [x] **Comment pagination:** load more comments in issue and PR details (50 per page)
- [x] **Collapsible large diffs:** diffs over 160 lines collapse with a Show full diff toggle
- [x] **Admin gating:** Repository settings becomes read-only when the forge reports no admin rights
- [x] **Interactive Issues & Pull requests:** comment in Markdown, create issues, close/reopen issues and PRs, merge PRs (merge/squash/rebase) with confirmation; comments and merge/state actions require the opt-in write token
- [x] **Issues:** open/closed/all issue lists with pagination (auto-loads near the end), labels, Markdown body and comments, and a detail view
- [x] **Pull requests:** open/closed/all PR lists with pagination, PR detail with commits, Markdown body/comments, check statuses and the full file diff
- [x] **Markdown rendering** for issue/PR bodies, comments and release notes (tables, task lists, code blocks, links) while keeping HTML/scripts disabled
- [x] **Avatars:** user and organization avatars with offline letter fallbacks in Explore, collaborators, social lists, issues, PRs and releases
- [x] **Releases:** release list (paginated) with Markdown notes, author avatars and source ZIP/TAR and asset links opened in the browser
- [x] **Commit status:** commit detail and PR detail show the forge's combined check state and individual contexts; check entries with a target URL open in the browser
- [x] **Undo removal:** removing a favorite shows an Undo action to restore it
- [x] **Offline/stale banner:** the repository screen tells you when a listing came from an offline snapshot or a stale cache
- [x] **Pull-to-refresh** on Dashboard, Favorites, repository files, Issues, Pull requests and Releases
- [x] **Searchable branch/tag picker:** a bottom sheet with search over branches and tags (and 48dp rows) instead of a long unsearchable list
- [x] **Real repository feature toggles:** Issues/Wiki/Pull-request switches in Repository settings reflect and save the forge's actual values
- [x] **Shared chunked diff card:** commit and PR diffs share one component and render large patches in bounded text chunks
- [x] **Searchable, filterable, sortable favorites:** free-text search, forge and owner filters, and sorting by **last modified**, **name**, **size**, **stars** or **forks**, in ascending or descending order; the choice is remembered
- [x] Favorites ranked by the latest default-branch commit, with cached timestamps and an approximate metadata fallback
- [x] File browser with sorting by **name**, **size** or **last modified**, in ascending or descending order (folders stay first; the choice is remembered)
- [x] **Find file:** repository-wide quick search backed by a cached recursive tree (with an offline snapshot fallback)
- [x] Branch and tag picker (searchable bottom sheet) for browsing, READMEs, files, downloads, history and snapshots
- [x] Native Markdown reading with tables, task lists, code blocks and authenticated images
- [x] Markdown heading anchors: table-of-contents and other same-document links scroll to the matching heading
- [x] Source-code viewer with line numbers, syntax highlighting and wrap toggle
- [x] Image previews, plus a clear notice for binary files
- [x] **PDF files open directly:** tapping a PDF in the file list streams it to a temporary cache file and hands it to an installed PDF viewer (falling back to a share chooser); large PDFs bypass the 8 MB preview limit
- [x] Save a file through Android's document picker, or share it
- [x] Large files stream to disk: files over 8 MB can be downloaded or shared by streaming the original bytes without loading them into memory
- [x] Commit history for the selected branch or tag with "load more" pagination
- [x] Commit detail view with per-file additions/deletions, rename/binary status and unified diffs
- [x] **File-scoped history:** “History for this file” from the file viewer
- [x] **Open in browser / copy links:** repository, file and commit menus open the forge web UI and copy URLs or commit SHAs
- [x] **Offline copies of favorites:** download the default branch as a zip snapshot via WorkManager, browse files, README, Markdown images and source without a connection, and manage every snapshot in an offline storage overview
- [x] **Cached History:** the newest three pages of commit metadata are prefetched with each snapshot; viewed commit diffs are cached permanently for that SHA
- [x] **Opt-in editing:** add a separate write token per account, edit text/Markdown files in a Compose editor, switch branches, keep local drafts, preview a local diff, and commit with a message
- [x] **Authoring:** create new UTF-8 text files, upload binary files up to 2 MB, delete files with confirmation, create/delete branches
- [x] **Pull request workflow:** “Commit to a new branch and open a pull request” creates a branch from the current branch, commits there and opens a PR into the base branch; the base branch is never modified directly
- [x] **Conflict handling:** commits are based on the file's blob SHA, so a remote change is rejected by the forge and reported instead of being overwritten
- [x] GitHub fine-grained PAT and Gitea token accounts, encrypted with Android Keystore
- [x] Persistent caches for modified dates, directory listings, file bytes, commit history and diffs
- [x] **Storage & cache overview:** sizes and entry counts for directory, file, date, tree, history and diff caches, clearing individual caches or all regenerable caches, plus offline snapshot storage
- [x] **Backup & restore:** export/import settings, favorites, account details and local drafts as JSON; tokens and offline snapshots are excluded, and restored accounts get their tokens entered in Accounts
- [x] Catppuccin themes (Latte, Frappé, Macchiato, Mocha) and accent colours
- [x] Open-source license information in Settings

## Offline snapshots

- Favorites have an overflow action **Download offline copy**; the same actions are available under **Offline copies** (also reachable from the favorites sort bar and Settings).
- A snapshot downloads the repository's **default branch** archive (GitHub zipball / Gitea archive) through WorkManager with a network constraint.
- Archives are capped at **200 MB downloaded**, **350 MB extracted** and **20,000 files** (single file max 100 MB). Extraction strips the archive's top-level wrapper, rejects absolute paths, backslashes and `..` traversal, and verifies every target stays inside the app-private snapshot directory.
- A new snapshot is extracted into a staging directory and replaces the previous one only after extraction succeeds; a failed refresh keeps the old snapshot usable.
- While offline (or when the network fails), the app serves directory listings, README, Markdown images, source and image previews from the snapshot. Files over 8 MB can still be shared/downloaded from the local snapshot without memory limits.
- The offline History tab has the first three commit pages (up to 90 commits) cached. Commit diffs are cached once viewed; an uncached diff is reported as not available offline rather than failing vaguely.
- **Offline copies** shows per-favorite state, size, branch, commit and storage total, with Download/Retry, Cancel, Refresh and Remove actions.

## Caching

| Cache | Lifetime | Notes |
| --- | --- | --- |
| Last-commit dates per path (for **Last modified** sorting) | Until refreshed | Persisted across restarts and never expires on a timer. Cached dates keep sorting until replacement dates have been loaded; only uncached paths or an explicit refresh fetch new dates, and failures keep the old dates. |
| Recursive file trees (for **Find file**) | 10 minutes | Cached persistently with offline snapshot fallback. |
| Directory listings | 10 minutes | Stale data is a fallback on network/rate-limit/server errors. |
| File bytes (README, Markdown, source, images) | 30 minutes | Shared 64 MB LRU cache stored on the filesystem with metadata in Room; stale data is used on network failures. Large files no longer hit SQLite's 2 MB CursorWindow limit. |
| Commit history pages | 10 minutes | Prefetched for snapshots; stale pages work offline. |
| Commit details/diffs | Indefinite (immutable per SHA) | Cached when viewed. |
| Local edit drafts | Until committed/discarded | Stored per favorite, branch and path. |

Stale fallback is not used for 401/404 responses. The repository refresh button forces fresh directory, README, date and history data for the current view; the current file list, sort order and date labels stay visible while the new sorting loads, then switch atomically when it arrives.

**Storage & cache** (in Settings) shows each cache's size and entry count and can clear caches individually or all regenerable caches at once. Offline copies and local edit drafts are kept by “Clear all”; clearing drafts has its own confirmation.

**Cheaper GitHub dates:** GitHub's REST API has no bulk endpoint for "last commit touching this file". GiteaHub uses a **batched GraphQL query** for signed-in GitHub accounts (up to 25 paths per HTTP request), falling back to REST if needed, and automatically uses a connected account for the same server when reading public favorites. Unauthenticated GitHub access remains limited to 60 requests/hour, so a GitHub account is strongly recommended for **Last modified** sorting.

## Editing

Editing is **off by default**. Add an optional **write token** when creating an account, or later with the account's **Write: off** button. The write token is validated against the same account, encrypted separately with Android Keystore and only used for editor reads and commits; the read token stays read-only. Use a fine-grained GitHub token with Contents read/write (or classic `repo`), or a Gitea token with repository write access.

- Files can be edited from the file viewer's pencil action when the favorite's account has a write token. Only UTF-8 text/Markdown up to **512 KB** is editable; binary files and larger files stay read-only.
- The editor loads the latest file from a chosen branch, lets you switch branches, and saves drafts locally per branch/path until you commit or discard them.
- **Preview diff** shows a compact local preview of the changed region before committing.
- **Commit changes** sends the blob SHA the edit was based on. If the file changed remotely, GitHub/Gitea rejects the update (HTTP 409/422); GiteaHub reports the conflict and disables the stale commit. Use **Reload latest** to discard the draft and start from the current version. Nothing is force-pushed.
- After a successful commit, related caches are invalidated, the favorite's commit metadata is updated, and the file/History reload so the new commit appears.
- **Create/upload/delete:** with a write token, the repository overflow menu offers *New text file* (UTF-8 up to 512 KB) and *Upload file* (binary up to 2 MB). Existing paths are not overwritten; use editing for existing text files. File viewer menu has *Delete file…* with confirmation, which commits a delete on the current branch (or the default branch when viewing a tag).
- **Branches:** *Manage branches* creates branches from the favorite's default branch and deletes non-default branches with inline confirmation. Protected/default branches are rejected by the forge.
- **Pull requests:** the editor offers *Commit to a new branch and open a pull request*. It creates the branch from the current branch, commits the edit on the new branch, and opens a PR into the current branch. If the commit fails, the freshly created branch is removed; if the PR creation fails, the commit stays on the new branch and the failure is reported. The base branch is never modified directly.
- **Issues and PRs:** with a write token, comment (Markdown), create issues, close/reopen issues and PRs, and merge PRs with merge/squash/rebase. Merging is disabled when the forge reports the PR as not mergeable; confirmation names the method.

## Current limitations

- Snapshots cover the default branch only; browsing another branch/tag offline requires caching it while online or refreshing after switching the snapshot's branch by changing the favorite's default branch upstream.
- Offline History prefetches the newest three pages; older pages and unviewed diffs require a connection.
- Editing supports existing UTF-8 text files up to 512 KB. New files can be text up to 512 KB or uploaded binary files up to 2 MB; binary files cannot be edited, renamed or downloaded in-app afterwards (view/share/download existing binaries as before). Renaming is not implemented. Protected branches and server-side rules still apply.
- Inline code-review comments on diff lines, review approval/request-changes flows, labels/milestones/assignees editing, editing existing issue/PR text, and issue/PR deletion are not implemented yet. Releases remain read-only (asset downloads are supported); all issue/PR write actions use the opt-in write token.
- Comment-on-comment threading is shown as a flat list (the forge's parent relationship is not represented yet). Comment pagination loads 50 at a time via Load more.
- Deep links cover github.com and www.github.com; arbitrary self-hosted Gitea/Forgejo hosts use the Android share sheet (Share → GiteaHub) or Add repository. Notification taps open the exact issue/PR/commit/file/releases screen when the repository is a favorite, otherwise the browser.
- Wide screens get a navigation rail, but full two-pane tablet list-detail layouts are not implemented yet. UI strings remain mostly hardcoded in Kotlin; localization groundwork is still open. Material You colours require Android 12+; older devices keep the Catppuccin palette.
- Explore and repository browsing require a connected account with a read token; public unauthenticated search is not supported yet. Starred/Watched lists and star/watch toggles are best-effort and depend on the forge's API permissions.
- File-scoped history is fetched live and is not cached for offline use.
- Backups exclude tokens, offline snapshots, cached files and account write tokens. Restored accounts without tokens show *Set token* in Accounts; existing favorites/accounts are kept when restoring (merge, not replace).
- This version previews text/image files up to 8 MB in memory; larger files can be downloaded/shared but not viewed in-app. PDFs open externally regardless of size. Commit diffs are capped at 8 MB and very large patches may be omitted by the forge.
- PDFs are handed to an external viewer (or share target) from a temporary app-cache copy; GiteaHub has no built-in PDF renderer.
- Heading anchors scroll within the currently open Markdown document. A link to an anchor in a different file opens that file, but does not jump to the heading yet.
- Tokens are entered manually. Browser OAuth is not implemented yet.
- The selected branch or tag is remembered per favorite and restored when you open it again. If the branch was deleted upstream, switch to another branch or tag from the picker.
- Wiki reading is Gitea/Forgejo-only (GitHub wikis have no matching REST API; open them in the browser). Wiki links inside page Markdown are not rewritten to other wiki pages yet; external links and images work.

## APK herunterladen

Nach jedem grünen Build auf `main` wird ein minifizierter Release-Build
(R8 + Resource-Shrinking) als Rolling Release `latest` aktualisiert:

**[giteahub.apk herunterladen](https://github.com/pianojockl/giteahub/releases/download/latest/giteahub.apk)**

- Signiert mit dem CI-Debug-Keystore, damit Test-APKs über bestehende
  Installationen aktualisieren.
- `giteahub-<version>.apk` und `mapping.txt.gz` liegen ebenfalls im Release.
- Installation: Datei aufs Gerät kopieren und öffnen, oder
  `adb install -r giteahub.apk`.

## Building

The Android SDK is **not** required on the development machine. GitHub Actions builds and
tests every push (JDK 21, Android SDK 37.2):

```sh
./gradlew assembleRelease testDebugUnitTest lintDebug
```

Every successful run uploads `giteahub-<version>.apk`, `giteahub.apk` and `mapping.txt.gz`
as the `giteahub-apk` workflow artifact and updates the rolling `latest` release on
`main`. Tags named `v*` also publish a versioned GitHub Release. The signing key is
cached in CI, so new builds install over older ones with `adb install -r`.

Latest APK: [giteahub.apk](https://github.com/pianojockl/giteahub/releases/download/latest/giteahub.apk).
With `gh`:

```sh
gh release download latest --repo pianojockl/giteahub --pattern 'giteahub.apk'
adb install -r giteahub.apk
```

Requires Android 8.0 (API 26) or newer; compiled and targeted against Android 17 (API 37).

## Privacy

GiteaHub talks directly to the forge you configure. There is no backend, analytics or
telemetry. Markdown is rendered natively; repository HTML and scripts are never executed.
Tokens are encrypted with a Keystore AES-GCM key, excluded from backups, and only sent to
their own server. Drafts and offline snapshots stay in app-private storage.

## License

Apache License 2.0 — see [LICENSE](LICENSE). Third-party components are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
