# GiteaHub

A small, ad-free, read-only Android client for reading repositories you care about on
**Gitea/Forgejo** and **GitHub**. Favorites from every source live in one list with
configurable sorting, and files can be read on any branch or tag.

Built with Kotlin and Jetpack Compose, in the Catppuccin colour palette.

## Features (0.3.0)

- [x] Local favorites from GitHub and self-hosted Gitea/Forgejo, added by URL
- [x] Browse an account's own/collaborator/organization repositories and its starred repositories, then add any of them to favorites
- [x] **Sortable favorites:** sort repositories by **last modified**, **name** or **size**, in ascending or descending order; the choice is remembered
- [x] Favorites ranked by the latest default-branch commit, with cached timestamps and an approximate metadata fallback
- [x] File browser with sorting by **name**, **size** or **last modified**, in ascending or descending order (folders stay first; the choice is remembered)
- [x] Branch and tag picker for browsing, READMEs, files, downloads and history
- [x] Native Markdown reading with tables, task lists, code blocks and authenticated images
- [x] **Markdown heading anchors:** table-of-contents and other same-document links scroll to the matching heading
- [x] Source-code viewer with line numbers, syntax highlighting and wrap toggle
- [x] Image previews, plus a clear notice for binary files
- [x] Save a file through Android's document picker, or share it
- [x] **Large files stream to disk:** files over 8 MB are not loaded for preview, but can be downloaded or shared by streaming directly to the destination
- [x] Commit history for the selected branch or tag with "load more" pagination
- [x] Commit detail view with per-file additions/deletions, rename/binary status and unified diffs
- [x] GitHub fine-grained read-only PAT and Gitea token accounts, encrypted with Android Keystore
- [x] **Persistent caches** for modified dates, directory listings, READMEs and viewed files
- [x] Catppuccin themes (Latte, Frappé, Macchiato, Mocha) and accent colours
- [x] Open-source license information in Settings

## Roadmap

- [ ] Offline favorites: downloaded snapshots readable without a connection
- [ ] Editing files and committing changes (opt-in write tokens)

## Caching and GitHub rate limits

GiteaHub keeps three caches in its local database so browsing stays fast and quiet:

| Cache | Lifetime | Notes |
| --- | --- | --- |
| Last-commit dates per path (for **Last modified** sorting) | **7 days** | Reused across app restarts; missing/expired dates are refreshed. Failed refreshes keep stale dates. |
| Directory listings | 10 minutes | Refreshed automatically, with stale data as a network-failure fallback. |
| File bytes (README, Markdown, source, images) | 30 minutes | Shared 64 MB cache with LRU eviction; stale data is used if the network fails. |

The repository screen's refresh button forces fresh data and dates for the current view.

**Cheaper GitHub dates:** GitHub's REST API has no bulk endpoint for "last commit touching this file"; the official way is one path-filtered request per entry. GiteaHub therefore:

1. caches dates for seven days;
2. uses a **batched GraphQL query** for signed-in GitHub accounts (up to 25 paths per HTTP request instead of 25 REST requests), falling back to REST only if GraphQL fails; and
3. automatically uses a connected account for the same server when reading public favorites, so existing GitHub favorites benefit from the higher authenticated rate limit (5,000 requests/hour) and the batched query without re-adding them.

Unauthenticated GitHub access remains limited to 60 requests/hour, so a GitHub account is strongly recommended for **Last modified** sorting. Gitea has no batched history query; its per-path lookups run concurrently and benefit from the seven-day cache.

## Current limitations

- Sorting by **Last modified** must fetch a commit date for directory entries that are not cached. On the first visit with many uncached entries the forge rate limit may leave some dates unavailable; entries without a date are placed at the end.
- This version only previews files up to 8 MB in memory; larger files can be downloaded/shared but not viewed in-app. Commit diffs are capped at 8 MB and very large patches may be omitted by the forge.
- Favorites created before 0.3.0 did not store their size; selecting **Size** sorting (or refreshing favorites) fetches that metadata automatically.
- Heading anchors scroll within the currently open Markdown document. A link to an anchor in a different file opens that file, but does not jump to the heading yet.
- Private-repository images whose URL is external to the forge are fetched without credentials, as browsers do; relative repository images use the account token.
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

Latest APK: [v0.3.0](https://github.com/pianojockl/giteahub/releases/latest), or download
`giteahub-0.3.0-debug.apk` from the releases page and open it on the phone. With `gh`:

```sh
gh release download v0.3.0 --repo pianojockl/giteahub --pattern '*.apk'
adb install -r giteahub-0.3.0-debug.apk
```

Requires Android 8.0 (API 26) or newer; compiled and targeted against Android 17 (API 37).

## Accounts and tokens

- **Public repositories** need no account. Add them by pasting `https://github.com/owner/repo` or `https://your-gitea/owner/repo`. If an account exists for that same server, public favorites automatically use its token for higher rate limits and batched GitHub date lookups.
- **GitHub private repositories / account lists:** create a fine-grained personal access token with read-only **Contents** and **Metadata** access for the repositories you want, or a classic token with `repo` scope. For public-only use, no token is needed; a token also gives a higher API rate limit. **My repositories** uses `/user/repos` (owner, collaborator and organization repositories visible to the token). **Starred** first calls `/user/starred`, then falls back to your visible stars through `/users/{username}/starred` if a fine-grained token lacks the Starring permission.
- **Gitea private repositories / account lists:** create a token under *Settings → Applications* with repository read access. *My repositories* uses `/user/repos` (repositories owned by the account); *Starred* uses `/user/starred`.
- Gitea servers must use HTTPS. A server hosted under a sub-path (for example `https://example.com/gitea`) works when that server's account is selected.

Tokens are encrypted with an AES-GCM key held in the Android Keystore, excluded from
backups, and only sent to the server they belong to. No token is ever put into a URL.

## Privacy

GiteaHub talks directly to the forge you configure. There is no backend, analytics or
telemetry. Markdown is rendered natively; repository HTML and scripts are never executed.
External images and links in Markdown are loaded/opened from their original host.

## License

Apache License 2.0 — see [LICENSE](LICENSE). Third-party components are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
