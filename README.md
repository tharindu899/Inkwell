# Inkwell Native - Parts 1 to 6 (Soft Bento UI + data layer + rich editor)

Package: `com.inkwell.notes` (copy the files under `app/src/main/java/com/inkwell/notes/` into your project).

## Part 6 (new): rich editor built from the web Editor.jsx
Everything is native Compose, no WebView. Notes are still saved as the same HTML the web editor uses (checklists, code blocks, figures, tables, text-align ...), so notes open fine in both apps.
- `editor/` is plain Kotlin (no Android): Model, Marks (inline format ranges), Html + HtmlImport (reads web HTML), HtmlExport (writes web HTML), Ops (typing, Enter, Backspace, markdown shortcuts, lists, undo-friendly immutable Doc). Unknown HTML blocks (e.g. details) are kept verbatim
- `ui/editor/` is the Compose layer: EditorController (history + focus), RichEditor (one text field per block), BlockViews, EditorToolbar
- Tools (same as web): undo / redo, markdown shortcuts on/off, bold, italic, underline, strike, H1-H3 / paragraph, bullet / numbered / checklist (animated checkbox) / quote, align left-center-right, indent / outdent (nested lists), highlight, date-time, superscript, subscript, link, divider, inline code, code block, clear formatting
- Markdown shortcuts: `# ` `## ` `### ` `- ` `* ` `1. ` `[] ` `> ` and `` ``` `` / `---` + Enter. Enter on an empty list item leaves the list, Backspace at the start of a block turns it into a paragraph or merges it with the previous one
- Auto-save 0.7 s after the last change, and when you leave the screen or the app goes to the background
- Table tool (edit cells, add / remove rows and columns; with Markdown off a table is shown as Markdown text), photo tool (gallery picker, S/M/L size), drawing tool (sketch pad), tag "+" with a tag dialog
- Badges: `[![alt](shields.io)](link)` lines become real badge pictures (SVG via coil-svg), side by side; tap opens the link in reading mode. Toolbar "Customize" button hides unused tools
- Select notes: long-press a note (Home, Tags, Notebook, Search) to start selecting, tap to add more, then delete them all at once
- Reminders: bell button in the editor (quick choices or exact date and time), notification opens the note, survives reboot (needs notification + "Alarms & reminders" permission on new Android)
- App lock: 4-digit PIN (Settings > Security) + fingerprint unlock (Android 9+); locks after 15 s in the background; 5 wrong PINs wait 30 s. Selecting notes can also pin / unpin them
- Layout switcher (cards / list / grid) + sort menu on Home, Notebooks list, Notebook and Tags pages; the choice is remembered. Notebook cards use the Home pastel colours (same palette as the Home note cards) with the note count at the top right
- Select across lines: press and hold a line, drag up / down over other lines (list scrolls at the edges), then Copy / Cut in the toolbar (reading mode: floating Copy)
- Still to come (next part): code block buttons (copy / bottom / delete), reading mode, markdown source mode, export, toolbar customiser
- `tools/editor-core-tests/` has the test file that was run against the `editor/` package (about 110 checks: HTML round trips, formatting, Enter / Backspace, lists, links)

## Part 5: real data layer
- Notes + notebooks are saved to files in the app's private folder (`iw_notes.json`, `iw_notebooks.json`) in the SAME JSON shape as the web app (ISO dates, notebookName/notebookColor, unknown fields kept). Saved ~0.4 s after every change. Settings, theme, recent searches and the signed-in profile are saved too, so the app opens straight into Home on the next launch
- First launch creates a Welcome note
- Real Google Sign-In (Credential Manager) + Drive `appDataFolder` backup / restore of `inkwell-sync.json` (same file and format as the web app, so both apps can restore each other's backups)
- Export / Import JSON through the system file picker (import skips duplicate ids, like the web app)
- Check for updates reads your GitHub Releases (repo comes from GITHUB_REPOSITORY at build time) and opens the APK download
- Profile photo from Google (Coil)
- Editor screen with title, tags, notebook, pin, delete and auto-save (the body is the rich editor from Part 6)

### One-time Google setup (same Cloud project as your web/Capacitor app)
1. GitHub secret `VITE_GOOGLE_CLIENT_ID` = your **Web** OAuth client ID (already used by the web build; the workflow passes it as GOOGLE_WEB_CLIENT_ID)
2. In Google Cloud > Credentials you need an **Android** OAuth client with package `com.inkwell.notes` and the SHA-1 of the keystore that signs the APK (the workflow prints the release SHA-1 in the run summary). Debug builds use a different SHA-1, so use the signed release APK to test sign-in
3. OAuth consent screen must include the scope `https://www.googleapis.com/auth/drive.appdata` (you already added it for the web app) and Drive API enabled

## Part 4: Login + Profile + Settings
- Login: floating blobs, Canvas ink-drop logo, feature list, Google button (Canvas "G", spinner while signing in). App starts here, fades into the app after sign in
- Profile: avatar + Google badge, count-up stats, writing streak, 14-week activity heat-map (Canvas, cells pop in), Settings / My notebooks, Sign out with confirm
- Settings: Drive sync rows (Back up / Restore with spinners), Check for updates, Theme tiles (Light / Dark / GitHub, whole app fades to the new colours), font size with live preview, editor switches, Export / Import / Manage tags, storage usage, danger zone (Delete all notes / Reset all data), About
- Home Settings icon now opens the real Settings screen
- DEMO parts: sign-in, backup, restore, export, import, update check only show the UI + toasts. Real Google Sign-In, Drive appData sync and file export/import come in the data-layer part

## Part 3: Tags + Search
- Tags: "All tags" cloud with counts, tap a tag to filter (accent chip + removable label), "All notes" by default, help card when there are no tags
- Search: auto-focused search bar with clear button, modes (All / Title / Content / Tags), notebook filter chips, result count, matches highlighted in title/preview/tags, recent searches (last 8, tap to reuse, Clear all)
- FAB now matches the web menu: Search notes / Create tag (name dialog) / New notebook / New note
- `store.pendingNewTag` holds the tag from "Create tag" for the editor part to pick up

## Part 2: Notebooks + Notebook detail
- Notebooks: total bar (count-up), sort chips (Name / Notes / Created), 2-column cards tinted with the notebook colour, reorder animation when sorting
- Notebook card menu: Edit / View notes / Delete (bottom sheet that slides out properly)
- Create / edit dialog: name, 8 colours, 18 icons (same colours and icon keys as the web app)
- Delete confirm: "Notes in this notebook will not be deleted"
- Notebook detail: hero (icon, name, count), sort chips, note list, FAB "new note in notebook", options sheet (All notebooks / Search in all notes / Delete)
- Toast pill ("Notebook created / updated / deleted"), springy dialog pop-in
- `InkStore` = in-memory data holder (notes, notebooks, sort, toast). Replaced by real storage + Drive sync in the data-layer part
- Home FAB "New notebook" opens the Notebooks tab with the create dialog

## What is in Part 1
- Theme: Light / Dark / GitHub (same GitHub colors as the web app), colors animate when you switch
- Components: pressScale, staggeredEntrance, InkChip, PastelCard, StatCard, floating sliding bottom bar, speed-dial FAB
- Navigation: same routes as the web app, animated screen transitions, bottom bar only on Home / Tags / Notebook
- Home screen: greeting top bar, count-up stats, sort chips, wide pinned card + staggered bento grid
- Temporary: the Settings icon on Home cycles the theme so you can preview all three

## Dependencies (app/build.gradle.kts)
```kotlin
implementation(platform("androidx.compose:compose-bom:2024.10.01")) // or your latest BOM
implementation("androidx.compose.ui:ui")
implementation("androidx.compose.material3:material3")
implementation("androidx.compose.material:material-icons-extended")
implementation("androidx.compose.ui:ui-tooling-preview")
implementation("androidx.activity:activity-compose:1.9.3")
implementation("androidx.navigation:navigation-compose:2.8.3")
```
Needs Kotlin 2.x with the Compose compiler plugin, `SortOrder.entries` needs Kotlin 1.9+.
Manifest: set `android:name` of the activity to `.MainActivity` and use a NoActionBar theme.

## Build on GitHub (no Android Studio needed)
1. Put the contents of this folder at the **root** of a GitHub repo (the `.github`, `app`, `build.gradle.kts` ... all at top level).
2. Push to `main`. `.github/workflows/build-apk.yml` builds the APK, uploads it as an artifact and makes a GitHub Release.
3. Optional signed release APK: add the same 4 secrets as your web repo: `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD`, `STORE_PASSWORD`.
   Without them it builds a debug APK instead. Same keystore + same package = it updates your installed Inkwell.
4. `VERSION_CODE_OFFSET` (top of the yml) keeps versionCode above your old Capacitor builds.

## Next parts
6 your rich Kotlin editor (parts 1-8) into EditorScreen.
