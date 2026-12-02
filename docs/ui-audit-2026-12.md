# UI audit, December 2026

Scope: every Compose screen, dialog, sheet, menu and list in `app/src/main/java/com/cboyxd/gitlab/ui`, the
home-screen widget layout, the notification screens and the settings pages, read at release 1.5.0
(`1e670ed`). States traced: empty, loading, error, long text, large font scale, landscape, tablet, keyboard
open, edge-to-edge insets, system bars, TalkBack labels, state across rotation.

## How this was checked

- **Screenshots opened** (light and dark, from the `ci-screenshots` branch, run `pr-104/44371367484-1`,
  the newest run that has the full set): `home_guest`, `home_signed_in`, `project`, `project_issues_paged`,
  `merge_request_loading`, `merge_request_approve`, `merge_request_ready_rebase`,
  `merge_request_thread_actions`, `merge_auto_dialog`, `diff_comment_sheet`, `diff_commented_line`,
  `diff_long_line_wrapped`, `diff_long_line_unwrapped`, `large_font_diff`, `large_font_job_log`,
  `job_artifacts`, `job_manual`, `pipeline_manual_job`, `run_pipeline`, `notification_settings`,
  `notification_settings_instant`, `notification_diagnostics`, `notification_battery_card`,
  `storage_error`, `tablet_home`, `tablet_two_pane_issues` and the ten `readme_*` screens.
  Evidence below is written `shot:<name>` for these files.
- **Code**: all screens and shared components were read; evidence is `file:line` at `1e670ed`.
- **Not testable here**: real window insets, a display cutout, the keyboard, TalkBack and a device in
  landscape do not exist in the Robolectric screenshot setup, and no emulator or Gradle run was allowed on
  the audit host. Findings that depend on them are marked **unconfirmed** (read from the code, not seen on a
  device).
- Form factors: *phone* = Pixel 8 (412 dp wide) as in the existing screenshot tests, *tablet* = the existing
  tablet screenshots, *landscape* = a phone rotated (about 800 x 360 dp).

Severity: P0 crash or unusable, P1 core flow broken, P2 visible bug, P3 polish.

## Findings

| ID | Screen / state | Problem | Theme / form factor | Evidence | Sev | Status |
| --- | --- | --- | --- | --- | --- | --- |
| UI-01 | Every pushed screen, edge-to-edge (unconfirmed) | `Scaffold` pads its content with the system-bar insets but does not mark them consumed, so a screen's own `navigationBarsPadding()` / `imePadding()` adds the same inset again: the merge request Comment/Details bar, the run-pipeline form and the list footers float 24 to 48 dp above the bottom edge, and with the keyboard open the form sits a nav-bar height too high. | both / phone, tablet | `MainScreen.kt:276` (padding without `consumeWindowInsets`); 34 `navigationBarsPadding`/`imePadding` sites, e.g. `DetailScreens.kt:1109`, `RunPipelineScreen.kt:61`, `ProjectSectionScreen.kt:376` | P2 | **Fixed**: the content row consumes the Scaffold padding. Not unit-testable (Robolectric has no insets); verify on a device with gesture and three-button navigation. |
| UI-02 | Every screen, phone in landscape with a camera cutout (unconfirmed) | `Scaffold` insets were `systemBars` only, so on a notched phone in landscape the back arrow and the first column of text can sit under the cutout. | both / landscape | `MainScreen.kt:231` (default `contentWindowInsets`) | P2 | **Fixed**: insets are `systemBars` united with `displayCutout`. Not unit-testable (no cutout in Robolectric). |
| UI-03 | Job page, failed or finished job with artifacts, phone in landscape or very large font | The status block (badge, facts, failure text, Retry, Download artifacts) is a plain column above the log; on a 360 dp-high window it takes the whole height and the log, the point of the page, is pushed off screen. | both / landscape | `PipelineDetailScreen.kt:432-509` (header column with no height limit above `JobLog(... weight(1f))`) | P1 | **Fixed**: on a window under 400 dp high the block is capped at half and scrolls. Tests: `UiAuditFixesTest.failed_job_log_is_visible_in_landscape_*` (also record `job_failed_landscape_*` screenshots). |
| UI-04 | All buttons (`GlButton`), large font or narrow width | Labels were `maxLines = 1` with no overflow handling, so "Resolve thread", "Download artifacts · 18 MB", "Android settings" and the like were cut mid-word at 150-200 % font size or in a half-width button. | both / phone | `Design.kt:443` | P2 | **Fixed**: labels wrap to two lines, then ellipsize, centered. Test: `UiAuditFixesTest.button_label_wraps_at_200_percent_*`. |
| UI-05 | Merge request thread, Reply and Resolve buttons, large font | The two buttons sit in a non-wrapping `Row`, so at a large font the second one runs off the edge. | both / phone | `DetailScreens.kt:2372` (`Row`), `shot:merge_request_thread_actions_*` shows the buttons already filling most of the width at 100 % | P2 | **Fixed**: `FlowRow`. Covered by the UI-04 label test and the flow-row change; no separate screenshot. |
| UI-06 | Notification diagnostics, "Check now" and "Android settings", large font | Same non-wrapping `Row` of two buttons. | both / phone | `NotificationScreens.kt:295`, `shot:notification_diagnostics_*` | P3 | **Fixed**: `FlowRow`. Test: `UiAuditFixesTest.diagnostics_buttons_fit_at_200_percent_*`. |
| UI-07 | Issue and merge request reactions, chips and "+" button | The chips are about 28 dp and the add button about 24 dp tall, below the 48 dp target the README promises. | both / phone | `DetailParts.kt:283` (`padding(vertical = 4.dp)`), `DetailParts.kt:401` | P2 | **Fixed**: `minimumInteractiveComponentSize()` on tappable chips and the add button. Test: `UiAuditFixesTest.reaction_chips_and_the_add_button_are_at_least_48dp`. |
| UI-08 | Issue and merge request details sheet, people list | Rows are 40 dp high (target below 48 dp) and a long name is neither ellipsized nor limited to the row width. | both / phone | `DetailScreens.kt:1974-1979` | P3 | **Fixed**: 48 dp minimum and an ellipsis. |
| UI-09 | Every error state | "Unable to load" is not center-aligned, so on a narrow screen with a large font it wraps left-aligned under a centered icon. | both / phone | `Design.kt:587` | P3 | **Fixed**: `textAlign = Center`. |
| UI-10 | Mark-all-done dialog, remove-account dialog, diff options sheet and file picker | The visible flag lives in `remember`, so the dialog or sheet closes when the phone is rotated. | both / landscape | `InboxScreen.kt:154`, `InstancesScreen.kt:109`, `DetailScreens.kt:1468-1469` | P3 | **Fixed**: `rememberSaveable` (the account is kept by id). |
| UI-11 | Accounts list, TalkBack (unconfirmed) | The delete button sits inside a clickable row that merges its children into one node, so TalkBack users can only reach "Switch to …" and the remove button is unreachable. | both / phone | `InstancesScreen.kt:131-153` and `Design.kt:306` (`GlRow` merges descendants) | P2 | **Fixed**: the row exposes "Remove <name>" as a custom accessibility action. Not unit-testable without TalkBack. |
| UI-12 | Sign-in sheet, keyboard Done key | The access token, application ID, password and 2FA fields use `ImeAction.Done` but no action, so the key only hides the keyboard. | both / phone | `InstancesScreen.kt:486, 510, 557, 570` | P3 | **Fixed**: Done submits the form, like the button. |
| UI-13 | Project page and project list | The starred star uses two different yellows (`E9B825` and `E3B341`). | both / phone | `ProjectDetailScreen.kt:511` vs `ProjectsScreen.kt:276`; `shot:project_light` | P3 | **Fixed**: one shared `StarYellow`. |
| UI-14 | README screenshot test (tooling) | The README is parsed off the main thread and cached, so the dark capture sometimes shows the raw Markdown source (`# Rocket`, `**…**`) instead of the rendered page. | dark / phone | `shot:readme_readme_dark` (raw text) vs `shot:readme_readme_light` (rendered); `ReadmeScreenshotTest.kt` waits for idle only | P3 | **Fixed** in the test: waits until the raw `## Quick start` source is gone. |
| UI-15 | Run pipeline, request fails after a rotation | `running` is `rememberSaveable`, but the result callback writes to the state of the old composition, so after a rotation during the request the button spins and the field stays disabled until the user leaves the page. | both / phone | `RunPipelineScreen.kt:48-58` | P3 | **Deferred**: a safe fix needs a busy flag in the view model (a `remember` fix would allow a second tap to start a second pipeline). |
| UI-16 | Project page, signed out | The star button is disabled for guests with no hint when tapped (its description says "Sign in to star"). | both / phone | `ProjectDetailScreen.kt:497-503` | P3 | **Deferred**: wiring it to the sign-in sheet is new behaviour; needs a product decision. |
| UI-17 | Error and empty states (`FullScreenState`) on a short landscape window | The centered state is not scrollable, so with a large font the retry button can fall below the window. | both / landscape | `Design.kt:674` (about 40 call sites) | P3 | **Deferred**: making the shared container scrollable touches every screen; unconfirmed on a device. |
| UI-18 | Projects tab, Search and issue list with the keyboard open (unconfirmed) | The lists have no `imePadding`, so the last results stay behind the keyboard. | both / phone | `ProjectsScreen.kt:144`, `SearchScreen.kt:104`, `IssuesScreen.kt:124` | P3 | **Deferred**: unconfirmed without a device; low impact because the results scroll. |
| UI-19 | Whole app | All user-visible strings are hard-coded English literals; `strings.xml` holds only the app and widget names. | both / all | e.g. `MainScreen.kt:387`, `DetailScreens.kt:2377`; `res/values/strings.xml` | P3 | **Deferred**: the app ships English only; moving about a thousand strings to resources is a separate task and no user sees a bug today. |
| UI-20 | Notification settings | The battery advice is shown twice on one screen when the card is visible (the card and the Battery section), and the diagnostics page repeats "Last background check" in the findings card and in the table. | both / phone | `shot:notification_settings_instant_light`, `shot:notification_diagnostics_light` | P3 | **Deferred**: copy and layout decision for the owner of the notification pages. |
| UI-21 | Notification diagnostics history | Times use `Locale.US` and a 24 h clock regardless of the phone's settings. | both / phone | `NotificationScreens.kt:424` | P3 | **Deferred**: needs the same decision for all date formats in the app. |
| UI-22 | Widget rows | The three widget rows are about 32 dp high and tappable. | both / widget | `res/layout/gitlab_widget.xml:62-155` | P3 | **Deferred**: unconfirmed on a launcher; widget row height is a layout redesign. |
| UI-23 | Job log at 200 % font with timestamps on | The timestamp column leaves 3 to 8 characters per wrapped line ("Starting / build"). | both / phone | `shot:large_font_job_log_dark` | P3 | **Deferred**: it follows from the user turning on Time at a very large font; the Wrap toggle already gives a way out. |
| UI-24 | Tablet issue page, "Comment" and details buttons | The floating buttons carry a 6 dp shadow that looks heavier in light theme than the rest of the flat UI. | light / tablet | `shot:tablet_two_pane_issues_light`, `DetailParts.kt:232` | P3 | **Deferred**: a visual style choice, not a defect. |

## Looked at and found correct

- Home (guest and signed in), project page, README, code browser, file viewer, merge request list, overview,
  diff, comment sheet, merge dialog, issue list, pipeline, job log, run pipeline, notification settings and
  diagnostics, storage error, tablet home and tablet two-pane: no clipped or overlapping text, dark colours
  correct, state colours distinct by icon and text as well as colour in both themes.
- The pipeline header shows a lone dot after the branch chip in the screenshots. It is the small
  "refreshes while running" spinner captured on its first frame (`PipelineDetailScreen.kt:254`), not stray
  text.
- Back handling (`MainScreen.kt:200`, file-viewer selection, modal sheets), draft keeping in comment sheets,
  text fields in sheets (`rememberSaveable` with `TextFieldValue.Saver`), the account switcher sheet and
  the job-log toggles survive rotation.
- Disabled controls (Merge while checking, Time with no timestamps) use low contrast on purpose.

## Not covered

TalkBack and device-level inset behaviour could only be read from code (UI-01, UI-02, UI-11 are fixed from the
code but unconfirmed on hardware). The screenshot tests have no right-to-left or foldable variants.
