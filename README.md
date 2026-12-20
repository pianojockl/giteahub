# GiteaHub

A small, ad-free Android client for reading repositories you care about on
**Gitea/Forgejo** and **GitHub**, with offline snapshots and opt-in editing.
Favorites from every source live in one list with configurable sorting, and files can be
read on any branch or tag.

Built with Kotlin and Jetpack Compose, in the Catppuccin colour palette.

## Features (0.5.0)

- [x] Local favorites from GitHub and self-hosted Gitea/Forgejo, added by URL
- [x] Browse an account's own/collaborator/organization repositories and its starred repositories, then add any of them to favorites
- [x] **Sortable favorites:** sort repositories by **last modified**, **name** or **size**, in ascending or descending order; the choice is remembered
- [x] Favorites ranked by the latest default-branch commit, with cached timestamps and an approximate metadata fallback
- [x] File browser with sorting by **name**, **size** or **last modified**, in ascending or descending order (folders stay first; the choice is remembered)
- [x] Branch and tag picker for browsing, READMEs, files, downloads, history and snapshots
- [x] Native Markdown reading with tables, task lists, code blocks and authenticated images
- [x] Markdown heading anchors: table-of-contents and other same-document links scroll to the matching heading
- [x] Source-code viewer with line numbers, syntax highlighting and wrap toggle
- [x] Image previews, plus a clear notice for binary files
- [x] **PDF files open directly:** tapping a PDF in the file list streams it to a temporary cache file and hands it to an installed PDF viewer (falling back to a share chooser); large PDFs bypass the 8 MB preview limit
- [x] Save a file through Android's document picker, or share it
- [x] Large files stream to disk: files over 8 MB can be downloaded or shared by streaming the original bytes without loading them into memory
- [x] Commit history for the selected branch or tag with "load more" pagination
- [x] Commit detail view with per-file additions/deletions, rename/binary status and unified diffs
- [x] **Offline copies of favorites:** download the default branch as a zip snapshot via WorkManager, browse files, README, Markdown images and source without a connection, and manage every snapshot in an offline storage overview
- [x] **Cached History:** the newest three pages of commit metadata are prefetched with each snapshot; viewed commit diffs are cached permanently for that SHA
- [x] **Opt-in editing:** add a separate write token per account, edit text/Markdown files in a Compose editor, switch branches, keep local drafts, preview a local diff, and commit with a message
- [x] **Conflict handling:** commits are based on the file's blob SHA, so a remote change is rejected by the forge and reported instead of being overwritten
- [x] GitHub fine-grained PAT and Gitea token accounts, encrypted with Android Keystore
- [x] Persistent caches for modified dates, directory listings, file bytes, commit history and diffs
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
| Directory listings | 10 minutes | Stale data is a fallback on network/rate-limit/server errors. |
| File bytes (README, Markdown, source, images) | 30 minutes | Shared 64 MB LRU cache; stale data is used on network failures. |
| Commit history pages | 10 minutes | Prefetched for snapshots; stale pages work offline. |
| Commit details/diffs | Indefinite (immutable per SHA) | Cached when viewed. |
| Local edit drafts | Until committed/discarded | Stored per favorite, branch and path. |

Stale fallback is not used for 401/404 responses. The repository refresh button forces fresh directory, README, date and history data for the current view; the current file list, sort order and date labels stay visible while the new sorting loads, then switch atomically when it arrives.

**Cheaper GitHub dates:** GitHub's REST API has no bulk endpoint for "last commit touching this file". GiteaHub uses a **batched GraphQL query** for signed-in GitHub accounts (up to 25 paths per HTTP request), falling back to REST if needed, and automatically uses a connected account for the same server when reading public favorites. Unauthenticated GitHub access remains limited to 60 requests/hour, so a GitHub account is strongly recommended for **Last modified** sorting.

## Editing

Editing is **off by default**. Add an optional **write token** when creating an account, or later with the account's **Write: off** button. The write token is validated against the same account, encrypted separately with Android Keystore and only used for editor reads and commits; the read token stays read-only. Use a fine-grained GitHub token with Contents read/write (or classic `repo`), or a Gitea token with repository write access.

- Files can be edited from the file viewer's pencil action when the favorite's account has a write token. Only UTF-8 text/Markdown up to **512 KB** is editable; binary files and larger files stay read-only.
- The editor loads the latest file from a chosen branch, lets you switch branches, and saves drafts locally per branch/path until you commit or discard them.
- **Preview diff** shows a compact local preview of the changed region before committing.
- **Commit changes** sends the blob SHA the edit was based on. If the file changed remotely, GitHub/Gitea rejects the update (HTTP 409/422); GiteaHub reports the conflict and disables the stale commit. Use **Reload latest** to discard the draft and start from the current version. Nothing is force-pushed.
- After a successful commit, related caches are invalidated, the favorite's commit metadata is updated, and the file/History reload so the new commit appears.

## Current limitations

- Snapshots cover the default branch only; browsing another branch/tag offline requires caching it while online or refreshing after switching the snapshot's branch by changing the favorite's default branch upstream.
- Offline History prefetches the newest three pages; older pages and unviewed diffs require a connection.
- Editing updates existing text files only; creating/deleting files, binary editing, renaming and pull requests are not implemented. Protected branches and server-side rules still apply.
- This version previews text/image files up to 8 MB in memory; larger files can be downloaded/shared but not viewed in-app. PDFs open externally regardless of size. Commit diffs are capped at 8 MB and very large patches may be omitted by the forge.
- PDFs are handed to an external viewer (or share target) from a temporary app-cache copy; GiteaHub has no built-in PDF renderer.
- Heading anchors scroll within the currently open Markdown document. A link to an anchor in a different file opens that file, but does not jump to the heading yet.
- Tokens are entered manually. Browser OAuth is not implemented yet.
- The selected branch or tag is remembered while you stay in a repository's navigation stack; returning later starts on the default branch again.

## Building

The Android SDK is **not** required on the development machine. GitHub Actions builds and
tests every push (JDK 21, Android SDK 37.2):

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Every successful run uploads a versioned APK as the `giteahub-debug` workflow artifact.
Tags named `v*` also publish a GitHub Release. The debug signing key is cached in CI, so
new builds install over older ones with `adb install -r`.

Latest APK: [v0.5.0](https://github.com/pianojockl/giteahub/releases/latest), or download
`giteahub-0.5.0-debug.apk` from the releases page and open it on the phone. With `gh`:

```sh
gh release download v0.5.0 --repo pianojockl/giteahub --pattern '*.apk'
adb install -r giteahub-0.5.0-debug.apk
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
