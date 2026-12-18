# GiteaHub

A small, ad-free, read-only Android client for reading repositories you care about on
**Gitea/Forgejo** and **GitHub**. Favorites from every source live in one list, sorted by
the most recent commit on the default branch rather than by unreliable forge metadata.

Built with Kotlin and Jetpack Compose, in the Catppuccin colour palette.

## Features (0.1.1)

- [x] Local favorites from GitHub and self-hosted Gitea/Forgejo, added by URL
- [x] One-way import from the repositories you have starred on a connected account
- [x] Favorites sorted newest-first by the latest default-branch commit, with cached timestamps and an approximate metadata fallback
- [x] Directory browsing for repositories you can read
- [x] Native Markdown reading with tables, task lists, code blocks and authenticated images
- [x] Source-code viewer with line numbers, syntax highlighting and wrap toggle
- [x] Image previews, plus a clear notice for binary files
- [x] Save a file through Android's document picker, or share it
- [x] GitHub fine-grained read-only PAT and Gitea token accounts, encrypted with Android Keystore
- [x] Catppuccin themes (Latte, Frappé, Macchiato, Mocha) and accent colours
- [x] Open-source license information in Settings

## Roadmap

- [ ] Commit history and diffs
- [ ] Offline favorites: downloaded snapshots readable without a connection
- [ ] Branch and tag selection
- [ ] Editing files and committing changes (opt-in write tokens)

## Current limitations

- Only the default branch is browsed; there is no branch/tag picker yet.
- Same-document anchor links (a table of contents, for example) do not scroll to the heading yet.
- Files up to 8 MB are fetched and can be viewed, saved and shared. Larger files are reported rather than partially loaded.
- Private-repository images whose URL is external to the forge are fetched without credentials, as browsers do; relative repository images use the account token.
- Tokens are entered manually. Browser OAuth is not implemented yet.

## Building

The Android SDK is **not** required on the development machine. GitHub Actions builds and
tests every push (JDK 21, Android SDK 37.2):

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Every successful run uploads a versioned APK as the `giteahub-debug` workflow artifact.
Tags named `v*` also publish a GitHub Release. The debug signing key is cached in CI, so
new builds install over older ones with `adb install -r`.

Latest APK: [v0.1.1](https://github.com/pianojockl/giteahub/releases/latest), or download
`giteahub-0.1.1-debug.apk` from the releases page and open it on the phone. With `gh`:

```sh
gh release download v0.1.1 --repo pianojockl/giteahub --pattern '*.apk'
adb install -r giteahub-0.1.1-debug.apk
```

Requires Android 8.0 (API 26) or newer; compiled and targeted against Android 17 (API 37).

## Accounts and tokens

- **Public repositories** need no account. Add them by pasting `https://github.com/owner/repo` or `https://your-gitea/owner/repo`.
- **GitHub private repositories / star import:** create a fine-grained personal access token with read-only **Contents** and **Metadata** access for the repositories you want, or a classic token with `repo` scope. For public-only use, no token is needed; a token also gives a higher API rate limit. Star import first calls `/user/starred`, then falls back to your visible stars through `/users/{username}/starred` if a fine-grained token lacks the Starring permission.
- **Gitea private repositories / star import:** create a token under *Settings → Applications* with repository read access.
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
