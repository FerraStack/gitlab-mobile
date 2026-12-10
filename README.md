<div align="center">

<img src="docs/icon-512.png" width="128" alt="GitLab Mobile logo">

# GitLab Mobile

**Code, merge requests and pipelines from GitLab.com or your own GitLab server, in a native Android app.**

[![Latest release](https://img.shields.io/github/v/release/FerraStack/gitlab-mobile)](https://github.com/FerraStack/gitlab-mobile/releases/latest)
[![License](https://img.shields.io/github/license/FerraStack/gitlab-mobile)](LICENSE)
[![CI](https://github.com/FerraStack/gitlab-mobile/actions/workflows/ci.yml/badge.svg)](https://github.com/FerraStack/gitlab-mobile/actions/workflows/ci.yml)

<a href="https://github.com/FerraStack/gitlab-mobile/releases/latest"><img src="https://img.shields.io/badge/Download-latest%20APK-FC6D26?style=for-the-badge&logo=android&logoColor=white" height="48" alt="Download the latest APK"></a>

Android 7.0 or newer · free and open source (Apache-2.0)

<img src="docs/screenshots/light/home.webp" width="200" alt="Home with popular projects and the guest banner, light theme">
<img src="docs/screenshots/dark/project.webp" width="200" alt="Project page, dark theme">
<img src="docs/screenshots/light/merge-request.webp" width="200" alt="Merge request overview, light theme">
<img src="docs/screenshots/dark/pipeline.webp" width="200" alt="Pipeline with jobs by stage, dark theme">

<sub>Screenshots from the app's screenshot tests, with sample data.</sub>

</div>

## Download

### ⬇️ [Get the latest release](https://github.com/FerraStack/gitlab-mobile/releases/latest)

**On a phone, download `gitlab-mobile-<version>.apk`.** It is the only APK in a release: this one file
covers arm64-v8a phones, as well as 32-bit ARM and x86 devices such as emulators and Chromebooks. It
needs **Android 7.0 or newer**.

| Other release files | What they are |
|---|---|
| `gitlab-mobile-<version>.aab` | App-store bundle; **not installable** on a device |
| `SHA256SUMS` | Checksums, see [Verify your download](#verify-your-download) |

### Install

1. On your phone, open the [latest release](https://github.com/FerraStack/gitlab-mobile/releases/latest) and download `gitlab-mobile-<version>.apk`.
2. Open the downloaded file. If Android asks, allow your browser or file manager to
   **install unknown apps**, then go back.
3. Tap **Install**, then **Open**.

The app opens as a guest on GitLab.com; see [Signing in](#signing-in) to use your account or server.

### Update

To update, install the new APK over the old one; you don't need to uninstall first. A development (debug) build is a separate app, "GitLab (debug)", that installs beside the release app and cannot take its place or block its next update. If Android still refuses to install over an existing copy, one possible cause is an older development build from before debug builds had their own app ID: it has the release app's ID but a different signature. Uninstalling that copy clears the conflict, but it also deletes its in-app data, including saved accounts, so you sign in again.

### Verify your download

The latest release carries a `SHA256SUMS` file next to the APK. With both in one folder:

```sh
sha256sum --check --ignore-missing SHA256SUMS
```

To check who signed it, run `apksigner verify --print-certs` on the APK (from the Android SDK
build tools). The certificate SHA-256 digest of the current release is:

```
dac226a9a8cae13a9761c26ce0e692a063e8514f33df46ec15c2a098b3587b38
```

## Features

**Home and navigation**
- Three tabs: Home, Projects and Inbox
- Home lists your work (issues, merge requests, pipelines, your projects, groups), your starred projects as favorites and your recent activity
- As a guest: popular public projects on GitLab.com and a banner that offers to sign in

**Projects and code**
- Project page in the manner of a GitHub repository: name, visibility, stars and forks, topics, star/fork/clone actions, then Issues, Merge requests, Pipelines, Releases (with the latest one), Contributors, the current branch, Code, Commits, Branches and Tags
- Exact open issue and merge request counts, and pull to refresh
- Rendered README (GitLab Flavored Markdown: tables, task lists, code blocks, images, badges, emoji)
- Code browser with branch and tag switching, breadcrumbs and file and folder icons from Material Icon Theme
- File viewer with syntax highlighting, line numbers, wrapped lines, Markdown preview and images; tap lines to select a range and share a link to it or copy it
- Commits, branches, tags, releases (with notes and assets), contributors and project activity

**Merge requests and issues**
- Lists with dropdown filters, colored labels (including scoped labels), comment counts and pipeline status
- Issue page with its timeline: comments, label changes and other events, plus a details sheet (assignees, labels, milestone, due date, weight, time tracking)
- Create merge requests between branches with searchable source and target selection
- Merge request page with source and target branches, a folding description, Changes (files, commits, pipelines), Status (approvals, pipeline, whether it can merge) and Conversation
- Grouped discussion threads and replies, with highlighted diff context from the original revision, a comments/activity filter and a quick jump to comments
- Files changed view with sticky file headers, hunk headers, syntax highlighting, additions and deletions down to the changed words, and files you can mark as viewed
- Searchable file navigation and saved diff preferences: wrapping, line numbers, syntax colors and font size
- Markdown editor with a formatting toolbar and live preview for comments, descriptions and new issues
- Merge, close, reopen, comment and edit when signed in

**CI/CD**
- Pipelines across your projects and per project, with stages
- Pipeline detail with jobs grouped by stage; running pipelines refresh on their own
- Job detail with the log rendered in color (ANSI), collapsed section markers and a jump to the end
- Retry pipelines and jobs, cancel running pipelines

**Everything else**
- Inbox for GitLab to-dos, with filters and mark as done
- Opt-in instant notifications: a foreground service checks every 60–120 s with one light request per account, so notifications don't wait for Android's background scheduler ([details](docs/notifications.md))
- Notification diagnostics: what can delay background checks on this phone (permission, categories, standby bucket, battery optimization, background restriction, Data Saver), when checks really ran, per-account errors and a Check now button
- Global search for projects, issues, merge requests and people
- User profiles with status, links, followers and profile README; groups with subgroups and projects
- GitLab links inside Markdown open the matching screen in the app
- Several accounts side by side, on GitLab.com or your own servers; switch from your profile
- Light and near-black dark themes, reduced-motion support, 48dp touch targets and screen-reader labels throughout

## Screenshots

| Light | Dark |
| --- | --- |
| <img src="docs/screenshots/light/project.webp" width="260" alt="Project page, light"> | <img src="docs/screenshots/dark/project.webp" width="260" alt="Project page, dark"> |
| <img src="docs/screenshots/light/readme.webp" width="260" alt="Rendered README, light"> | <img src="docs/screenshots/dark/readme.webp" width="260" alt="Rendered README, dark"> |
| <img src="docs/screenshots/light/code.webp" width="260" alt="Code browser, light"> | <img src="docs/screenshots/dark/code.webp" width="260" alt="Code browser, dark"> |
| <img src="docs/screenshots/light/file.webp" width="260" alt="File with syntax highlighting, light"> | <img src="docs/screenshots/dark/file.webp" width="260" alt="File with syntax highlighting, dark"> |
| <img src="docs/screenshots/light/merge-requests.webp" width="260" alt="Merge requests with labels, light"> | <img src="docs/screenshots/dark/merge-requests.webp" width="260" alt="Merge requests with labels, dark"> |
| <img src="docs/screenshots/light/merge-request.webp" width="260" alt="Merge request overview, light"> | <img src="docs/screenshots/dark/merge-request.webp" width="260" alt="Merge request overview, dark"> |
| <img src="docs/screenshots/light/changes.webp" width="260" alt="Merge request diff, light"> | <img src="docs/screenshots/dark/changes.webp" width="260" alt="Merge request diff, dark"> |
| <img src="docs/screenshots/light/pipeline.webp" width="260" alt="Pipeline detail, light"> | <img src="docs/screenshots/dark/pipeline.webp" width="260" alt="Pipeline detail, dark"> |
| <img src="docs/screenshots/light/release.webp" width="260" alt="Release notes, light"> | <img src="docs/screenshots/dark/release.webp" width="260" alt="Release notes, dark"> |

All screenshots, here and at the top, are recorded by the app's screenshot tests (`ReadmeScreenshotTest`) with invented sample data. The [Update README screenshots](.github/workflows/readme-screenshots.yml) workflow records them again.

## About

A native Android client for GitLab.com and self-hosted GitLab servers, built with Jetpack Compose. It is laid out like GitHub Mobile and colored like GitLab: read code with syntax highlighting, review merge requests and diffs, follow pipelines down to the job log, and write Markdown with a real editor. Without an account it opens as a guest on GitLab.com's public projects.

## Signing in

Without an account the app opens as a guest on GitLab.com: public projects, code, issues, merge requests and pipelines can be read, nothing can be changed, and a banner offers to sign in. Signing in replaces the guest mode; signing out of the last account returns to it.

| Method | When to use it |
| --- | --- |
| **Access token** | Any server. Create a personal access token with the `api` scope under *Preferences → Access tokens* (`read_api` is enough to browse). |
| **OAuth** | Servers where you can register an application: non-confidential, `api` scope, redirect URI `com.cboyxd.gitlab://oauth`. Works with SSO. Tokens refresh automatically. |
| **Password** | Servers that allow password sign-in. The app creates a personal access token for itself. Supports two-factor codes. |

Credentials are encrypted with a key held in Android Keystore and never leave the device except as the auth header to the server you added. Backups are disabled for the app.

Project and group avatars use authenticated API download endpoints. On servers that restrict public visibility, uploaded user avatars may remain unavailable: GitLab's web image routes require a browser session and do not accept API tokens. The app keeps an initial for these images.

## Architecture

- **UI:** Jetpack Compose with a small design system (`ui/theme`, `ui/components`): semantic color tokens with GitLab's status and accent colors, colored navigation tiles, a named type scale, motion tokens that respect *Remove animations*.
- **State:** one `GitLabViewModel` owning a `StateFlow<GitLabUiState>`, split into features (`ProjectFeature`, `ReviewFeature`, `PipelineFeature`, `ExploreFeature`). Every section is a `Loadable` with its own loading, error and empty states.
- **Sessions:** all network work runs in a coroutine scope tied to the active server and is cancelled when you switch servers, so a slow response from one server never lands in another's screens.
- **Networking:** Retrofit and OkHttp on a single shared client. Lists are paged with hard limits (the app never walks a whole history), cancellation always propagates, and expired OAuth tokens are refreshed once under a mutex with a retry.
- **Markdown:** parsed with `org.jetbrains:markdown` (GFM) and rendered natively; highlighting uses `dev.snipme:highlights`, both off the main thread.
- **File icons:** SVGs from Material Icon Theme in `assets/file-icons`, drawn with AndroidSVG, parsed off the main thread and cached.

## Building

Requirements: JDK 25 (used in CI), Android SDK 36.1 and build-tools 36.0.0. The checked-in Gradle wrapper installs Gradle 9.3.1.

```bash
./gradlew :app:assembleDebug          # build
./gradlew :app:testDebugUnitTest      # unit and UI tests (MockWebServer, Robolectric)
./gradlew :app:lintDebug              # Android lint
./gradlew :app:recordRoborazziDebug   # re-record the screenshot tests
./gradlew :app:installDebug           # install on a connected device or emulator
```

The tests cover the API layer (pagination limits, cancellation, JSON null handling, project counts, token parsing, error messages), guest mode and saved accounts, file-icon lookup (and that every shipped icon renders), Markdown parsing and the editor, and the main screens in Compose: Home, accounts, project page, code browser and file viewer with line selection, issue and merge request lists and pages. `ReadmeScreenshotTest` records the 20 README screenshots, 10 surfaces in light and dark, with invented sample data; the committed images live in `docs/screenshots`, and the [Update README screenshots](.github/workflows/readme-screenshots.yml) workflow records them again.

## CI and releases

GitHub Actions runs tests, Android Lint and debug builds for pull requests into `main` and pushes to `main` that change the app, Gradle build files or CI configuration. Documentation-only changes skip CI entirely. Download the debug APK and test/lint reports from the run's **Artifacts**. A clean checkout generates a debug signing key automatically; a local `debug.keystore`, when present, is still used for existing local installs.

Pushing a version tag such as `v1.5.0` runs the same checks, builds signed APK/AAB files and publishes a GitHub Release with release notes generated from commit messages and SHA-256 checksums. `feat:`, `fix:` and `perf:` commits are grouped into features, fixes and performance improvements; documentation, CI and internal maintenance commits are omitted. The tag must match `versionName` in `app/build.gradle.kts`; increase `versionCode` for each release. Tags such as `v1.5.0-rc.1` publish prereleases.

See [the release guide](docs/releases.md) for signing secrets, release commands and retries.

## Credits

File and folder icons are a curated subset of [Material Icon Theme](https://github.com/material-extensions/vscode-material-icon-theme) (MIT, license in `app/src/main/assets/file-icons/LICENSE`). Refresh them with `tools/update_file_icons.py`; the popular set it keeps is listed at the top of that script.

Code and job logs use bundled [Liberation Mono](https://github.com/liberationfonts/liberation-fonts) (SIL Open Font License, license in `app/src/main/assets/licenses/liberation-mono.txt`).

## License

Licensed under the [Apache License 2.0](LICENSE). Part of [FerraStack](https://github.com/FerraStack), a set of open-source developer tools for Android.
