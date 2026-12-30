# Accora - Account Management (Android)

Offline-first account tracker. Kotlin, Jetpack Compose, Room. No internet permission. Icons: [Lucide](https://lucide.dev).
Updates: every build is signed with the same committed key (app/accora.jks), so a new APK installs over the old one. Keep the repo private.
Build: push to GitHub, run the **Build APK** workflow, download the APK from Artifacts.

## Phases
1. **Foundation** - project, CI, Room schema (generic key-value fields), Quick Add, account list.
2. **Customization** - Account Type manager and Input Card builder (create/edit/reorder/archive), English UI, validation, Lucide icons.
3. **Filters** - account and input-card conditions, ALL/ANY matching, saved presets, inline editing in results (DB migration 1->2).
4. **Editing** - multi-select, bulk edit (set/append/clear a field, archive, delete), snapshot-based undo/redo for every data change. *(planned)*
5. **Insights** - Home dashboard (counts, missing info, duplicates, recent/frequent accounts, activity log), global search, expandable inline-edit account rows (DB migration 2->3).
6. **Polish** - app icon and name "Accora", new Home UI, theme mode/accent/font, JSON import/export, app lock (device credentials), screenshot block, sensitive-value masking, archive screen. 7 (v0.8): new premium icon, security health score, tags and linked accounts, type template copy, review reminders (WorkManager), share-sheet + widget + launcher shortcut for Quick Add, auto backup to a chosen folder. 0.9: neutral premium theme, Indigo and Gold accents, new dashboard hero with health ring, password generator, labelled navigation. 6.1: brand icons, drag-to-reorder, quick-access editor, double-back exit, edge-to-edge theme-matched system bars, fixed signing key.
