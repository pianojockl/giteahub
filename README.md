# GiteaHub

A small, ad-free, read-only Android client for reading repositories you care about on
**Gitea/Forgejo** and **GitHub**. Favorites from every source live in one list, sorted by
the most recent commit on the default branch rather than by unreliable forge metadata.

Built with Kotlin and Jetpack Compose, in the Catppuccin colour palette.

## Features (planned for 0.1.0)

- [x] Project scaffold, CI, versioned debug APK artifacts, tagged releases
- [ ] Local favorites from GitHub and self-hosted Gitea/Forgejo, plus one-way import from starred repositories
- [ ] Favorites sorted newest-first by latest default-branch commit, cached locally with approximate metadata fallback
- [ ] Directory browsing for any repository you can read
- [ ] Native Markdown reading with tables, task lists, code blocks and authenticated images
- [ ] Source-code viewer with line numbers and syntax highlighting, plus image previews
- [ ] Save/download a file through Android's document picker, or share it
- [ ] GitHub fine-grained read-only PAT and Gitea token accounts, encrypted with Android Keystore
- [ ] Catppuccin themes (Latte, Frappé, Macchiato, Mocha) and accent colours
- [ ] Open-source license screen

## Roadmap

- [ ] Commit history and diffs
- [ ] Offline favorites (downloaded snapshots, readable without a connection)
- [ ] Branch and tag selection
- [ ] Editing files and committing changes (opt-in write tokens)

## Building

Android SDK is **not** required on the development machine. GitHub Actions builds and
tests every push (JDK 21, Android SDK 37.2):

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Every successful run uploads a versioned APK as the `giteahub-debug` workflow artifact.
Tags named `v*` also publish a GitHub Release. The debug signing key is cached in CI, so
new builds install over older ones with `adb install -r`.

Requires Android 8.0 (API 26) or newer; compiled and targeted against Android 17 (API 37).

## Privacy

GiteaHub talks directly to the forge you configure. There is no backend, analytics or
telemetry. Tokens are stored encrypted with a key in the Android Keystore, excluded from
backups, and only sent to the server they belong to.

## License

Apache License 2.0 — see [LICENSE](LICENSE). Third-party components are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
