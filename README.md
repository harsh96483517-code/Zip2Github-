# GitHub Hub Pro

Android (Kotlin, Compose Material 3, MVVM) GitHub + build studio: PAT accounts (Keystore-encrypted), repo manager, ZIP/folder upload via the Git Data API, branches/commits, GitHub Actions Build Center, local log analyzer, fix assistant (diff + approval + rollback), project inspector, APK/AAB artifact manager, build reports (Room) with TXT/PDF export and build comparison.

## Build the APK
1. Create a GitHub repo, upload this folder's contents (keep `.github/workflows/build.yml`).
2. Actions > "Build GitHub Hub Pro" > Run workflow. The debug APK is the `GitHubHubPro-debug-apk` artifact.
3. Release APK: Actions > "Build Release APK" > Run workflow. Without secrets a one-time key is generated (private repos also get it as an artifact: keep it). For stable updates add secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

## Token permissions
Classic: `repo`, `workflow` (`delete_repo` to delete repos). Fine-grained: Contents RW, Actions RW, Metadata R, Administration RW.

## Known limits (honest list)
- Single `app` module with clean packages (`data`, `domain`, `ui`, `core`) instead of 20 Gradle modules.
- No JGit: Git operations use the GitHub REST API. "Clone" downloads a local snapshot; no local pull/push or local merge-conflict detection.
- Repository secrets are not set from the app (needs libsodium sealed boxes).
- Fix Assistant rules: missing imports (known symbols), `android.useAndroidX`, Gradle heap, JDK version in workflows. Everything else shows cause + recommended fix only.
- Log console: search, error/warning filters, paging, copy, share; no collapsible groups.
- Unit tests cover analyzer, ZIP safety, fix engine, diff, inspector, templates. No live-API integration tests (they need a real token and network).
- Optional AI explanations are not included.
