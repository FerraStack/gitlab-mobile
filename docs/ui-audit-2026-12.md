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
- **Review evidence**: Android CI run `46979887054` failed 3 of 461 tests. Its two
  `job_failed_landscape_*` frames clip Retry job, and `readme_changes_light` shows placeholders
  where `readme_changes_dark` shows code. The diagnostics and reaction assertions aborted before
  recording their affected states. Run `46986775799` failed unit-test compilation, so it recorded
  no frames. Neither run is evidence for the fixes below; the verification run on the final head is.
- **Follow-up coverage**: the Android test job exercises the Compose fixtures below. The hosted
  emulator exercises real navigation bars, IME insets, an emulated side notch and Android's
  accessibility tree using the production scaffold and screen composables. Fixed means implemented.
  The follow-up run and its visual read-back are required before treating the fixes as verified.
- **TalkBack**: the emulator check reads the platform accessibility tree. It does not reproduce the
  announcements or focus order of the TalkBack service.
- Form factors: *phone* = Pixel 8 (412 dp wide) as in the existing screenshot tests, *tablet* = the existing
  tablet screenshots, *landscape* = a phone rotated (about 800 x 360 dp).

Severity: P0 crash or unusable, P1 core flow broken, P2 visible bug, P3 polish.

## Findings

| ID | Screen / state | Problem | Theme / form factor | Evidence | Sev | Status |
| --- | --- | --- | --- | --- | --- | --- |
| UI-01 | Pushed screens and the keyboard | Scaffold padding was applied a second time by descendant navigation-bar and IME padding. | both / phone (the emulator job has no tablet profile; the tablet rail shares `AppScaffoldLayout` but its insets are not measured) | Base `MainScreen.kt:276`; `DetailScreens.kt:1109`, `RunPipelineScreen.kt:61`, `ProjectSectionScreen.kt:376` | P2 | **Fixed**: the route row consumes its scaffold padding. `UiAuditDeviceTest` compares the merge-request footer and project list foot with the nav edge and the Run pipeline form with the nav and IME edges. Gesture and three-button captures in both themes. |
| UI-02 | Back button and first content column, side notch | System bar insets alone do not keep content outside a display cutout. | both / landscape | Base `MainScreen.kt:231` | P2 | **Fixed**: scaffold insets unite system bars and cutout. `UiAuditDeviceTest.landscape_cutout_clears_back_and_first_column` asserts position against the real reported cutout. |
| UI-03 | Failed and finished jobs with artifacts on short windows | The job header could push the log offscreen. The first fix made the log visible but left Retry job clipped at the scroll edge and Download artifacts below it. | both / 800 × 360 dp, 100% and 200% text | Base `PipelineDetailScreen.kt:432-509`; run `46979887054` `job_failed_landscape_*` | P1 | **Fixed**: place actions outside the scrolling facts and reserve log space even above 400 dp. `UiAuditFixesTest` measures both labels against the log, checks callbacks and captures before and after summary scrolling. |
| UI-04 | Buttons with long labels or a narrow width | Single-line button labels were clipped at large font. The two-line follow-up could still cut the label after the leading icon. | both / phone | Base `Design.kt:443`; diagnostics failure in run `46979887054` | P2 | **Fixed**: give label text the width left after the icon or spinner and allow it to take the lines it needs. See `button_large_font_*` and the tests for real diagnostics, thread and job actions. |
| UI-05 | Signed-in merge-request thread, open or resolved | Reply and Resolve thread or Unresolve did not fit a single row at large font. | both / Pixel 8 at 200% text | Base `DetailScreens.kt:2372`; ordinary-font `merge_request_thread_actions_*` does not show the failure | P2 | **Fixed**: wrap actions, putting them on separate rows at large text scale. `ThreadActionsTest` checks glyph bounds, row positions and clicks in the real thread. |
| UI-06 | Notification diagnostics | Check now clipped at 200%, even with the initial flow-row change. Android settings was not reached by that test. | both / Pixel 8 at 200% text | `NotificationScreens.kt:299-305`; run `46979887054`, two diagnostics failures | P2 | **Fixed**: stack both actions across the available width at large text scale. `UiAuditFixesTest` asserts visible glyph bounds and invokes both actions before accepting the state. |
| UI-07 | Signed-in issue and merge-request reactions | Reserving space outside the pill did not enlarge its accessibility node. The old assertion measured a 24.76 dp reaction node and did not test input near either edge. | both / phone | Base `DetailParts.kt:283,401`; run `46979887054` | P2 | **Fixed**: the reaction and add clickables cover their own 48 dp targets. Tests measure actionable bounds and tap adjacent row edges. `UiAuditVisualStatesTest` captures both signed-in surfaces. |
| UI-08 | Issue and merge-request details, people list | A long name could overflow its row and the clickable row was only 40 dp high. | both / phone | Base `DetailScreens.kt:1974-1979` | P3 | **Fixed**: 48 dp minimum and constrained ellipsis. `UiAuditVisualStatesTest` captures the long assignee and opens the profile. |
| UI-09 | Narrow error state with large font | The title wrapped left-aligned under a centered icon. | both / narrow phone | Base `Design.kt:587` | P3 | **Fixed**: center the title. `UiAuditVisualStatesTest` verifies that the title wraps and captures it in both themes. |
| UI-10 | Mark-all-done dialog, remove-account dialog, diff options sheet and file picker | Their open flags used `remember`, so rotating dismissed them. | both / phone rotating to landscape | Base `InboxScreen.kt:154`, `InstancesScreen.kt:109`, `DetailScreens.kt:1468-1469` | P3 | **Fixed**: use saved state and store the account by ID. Restoration tests in `FeatureScreensUiTest`, `InstancesScreenTest`, and `ThreadActionsTest`. |
| UI-11 | Active and inactive saved account rows | The original diagnosis was wrong. The base Remove control is an independent Material IconButton on both rows. A child that merges its own descendants does not merge into its clickable parent. The first audit fix added a duplicate custom action. | both / phone | Base `InstancesScreen.kt:160-181`, `Design.kt:217-226,302-308`; [Compose semantics](https://developer.android.com/develop/ui/compose/accessibility/merging-clearing#merge-semantics) | P2 | **Fixed**: remove the duplicate. Merged Compose tests and hosted Android accessibility-tree checks require one removal control per row, a confirmation, and a separate switch action. TalkBack itself was not exercised. |
| UI-12 | Sign-in sheet, keyboard Done | Access token, application ID, password and 2FA offered Done without submitting. | both / phone | Base `InstancesScreen.kt:486,510,557,570` | P3 | **Fixed**: validate and submit via the same path as the button. Busy submissions are ignored. `InstancesScreenTest` invokes the IME action for each empty and valid field. |
| UI-13 | Starred project in project list and details | The two surfaces used different shades of yellow, and that yellow (`#E3B341`) is 1.95:1 on the white list and 1.71:1 on the detail button in light theme, under the 3:1 non-text contrast benchmark ([WCAG 1.4.11](https://www.w3.org/WAI/WCAG22/Understanding/non-text-contrast.html)). | light mainly / phone | Base `ProjectDetailScreen.kt:511` and `ProjectsScreen.kt:276`; `Color.kt` | P2 | **Fixed**: one theme-aware `GlColors.star` (dark amber on light, the old yellow on dark) used by both surfaces. `StarContrastTest` asserts 3:1 on bg, surface, surface2 and sunken in both themes. `UiAuditVisualStatesTest` captures starred and unstarred on the list and the detail page in both themes. |
| UI-14 | README and Changes screenshot tests | Waiting only for idle can capture raw Markdown or diff placeholders because parsing happens off the UI thread. | both / phone | `ReadmeScreenshotTest.kt`; run `46979887054` `readme_changes_light` vs dark; the retained PR 104 light frame shows real rows | P3 | **Fixed** in the test: require the rendered README heading, and require visible code from both changed files before capture. This is a capture race, not a new app regression. |
| UI-15 | Run pipeline, delayed failure after rotating | The restored form was disabled indefinitely because the request wrote its error into the discarded composition. | both / phone, rotation | Base `RunPipelineScreen.kt:48-58` and `PipelineFeature.kt:69-78` | P2 | **Fixed**: keep the request state in the session ViewModel. The restored form keeps its ref, prevents a second request and shows the error with retry enabled. `RunPipelineTest` and delayed requests in `GitLabViewModelTest`. |
| UI-16 | Project page, signed out | The star button is disabled for guests with no hint when tapped (its description says "Sign in to star"). | both / phone | `ProjectDetailScreen.kt:497-503` | P3 | **Deferred**: wiring it to the sign-in sheet is new behaviour; needs a product decision. |
| UI-17 | Error and empty states (`FullScreenState`) on a short landscape window | The centered state is not scrollable, so with a large font the retry button can fall below the window. | both / landscape | `Design.kt:674` (about 40 call sites) | P3 | **Deferred**: making the shared container scrollable touches every screen; unconfirmed on a device. |
| UI-18 | Projects tab, Search and issue list with the keyboard open (unconfirmed) | The lists have no `imePadding`, so the last results stay behind the keyboard. | both / phone | `ProjectsScreen.kt:144`, `SearchScreen.kt:104`, `IssuesScreen.kt:124` | P3 | **Deferred**: unconfirmed without a device; low impact because the results scroll. |
| UI-19 | Whole app | All user-visible strings are hard-coded English literals; `strings.xml` holds only the app and widget names. | both / all | e.g. `MainScreen.kt:387`, `DetailScreens.kt:2377`; `res/values/strings.xml` | P3 | **Deferred**: the app ships English only; moving about a thousand strings to resources is a separate task and no user sees a bug today. |
| UI-20 | Notification settings | The battery advice is shown twice on one screen when the card is visible (the card and the Battery section), and the diagnostics page repeats "Last background check" in the findings card and in the table. | both / phone | `shot:notification_settings_instant_light`, `shot:notification_diagnostics_light` | P3 | **Deferred**: copy and layout decision for the owner of the notification pages. |
| UI-21 | Notification diagnostics history | Times use `Locale.US` and a 24 h clock regardless of the phone's settings. | both / phone | `NotificationScreens.kt:424` | P3 | **Deferred**: needs the same decision for all date formats in the app. |
| UI-22 | Widget rows | The three widget rows are about 32 dp high and tappable. | both / widget | `res/layout/gitlab_widget.xml:62-155` | P3 | **Deferred**: unconfirmed on a launcher; widget row height is a layout redesign. |
| UI-23 | Job log at 200 % font with timestamps on | The timestamp column leaves 3 to 8 characters per wrapped line ("Starting / build"). | both / phone | `shot:large_font_job_log_dark` | P3 | **Deferred**: it follows from the user turning on Time at a very large font; the Wrap toggle already gives a way out. |
| UI-24 | Tablet issue page, "Comment" and details buttons | The floating buttons carry a 6 dp shadow that looks heavier in light theme than the rest of the flat UI. | light / tablet | `shot:tablet_two_pane_issues_light`, `DetailParts.kt:232` | P3 | **Deferred**: a visual style choice, not a defect. |
| UI-25 | New project dialog with a pending request, then rotation | A restored busy flag outlives the old dialog callback. Success or failure leaves the new dialog spinning, with Cancel, Back and outside dismissal blocked. On a short window or at large text the name, description, visibility choices and the error did not fit and were cut. | both / phone, rotation, landscape with the keyboard up, 200% text, tablet | Base `ProjectsScreen.kt:283-291,325-344` and `GitLabViewModel.kt:1188-1197` | P1 | **Fixed**: ViewModel-owned request and result. Success is terminal for its dialog: a later submit is ignored and a name edit clears only a failure; only an explicit reopening clears a finished result. The dialog content scrolls and the visibility choices wrap. `CreateProjectRestorationTest` checks the restored modal (with a non-default visibility) closes on success, shows the error and allows retry, and captures restored pending and failed frames. `NewProjectDialogLayoutTest` scrolls every control and the error into view at 200% text, in a 200 dp-high landscape window standing in for the keyboard, and on a tablet window, in both themes. `GitLabViewModelTest` holds the request on a gate and checks duplicate and stale callbacks. |

## Looked at and found correct

- Ordinary-font home, project, code, file, issue list, merge-request overview and storage-error
  fixtures show no additional overlap in the retained baseline. State colors use both icon and text.
  This does not extend to the compact and high-font states listed in the findings.
- The pipeline header shows a lone dot after the branch chip in the screenshots. It is the small
  "refreshes while running" spinner captured on its first frame (`PipelineDetailScreen.kt:254`), not stray
  text.
- Back handling (`MainScreen.kt:200`, file-viewer selection, modal sheets), draft keeping in comment sheets,
  text fields in sheets (`rememberSaveable` with `TextFieldValue.Saver`), the account switcher sheet and
  the job-log toggles survive rotation.
- Disabled controls (Merge while checking, Time with no timestamps) use low contrast on purpose.

## Not covered

The device fixtures do not exercise live TalkBack announcements, vendor keyboards or physical cutouts. The
keyboard-up dialog frame uses a short window, not a real IME. The emulator job runs one phone profile, so
tablet navigation insets are not measured. At 200% text in a window only 200 dp high the title and the two
dialog buttons alone fill the window; that is a platform limit and is not asserted.
The screenshot tests have no right-to-left or foldable variants. No local Gradle or emulator run was
used for this audit.
