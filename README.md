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

## 0.14 - Scale & cross management
Logo library (3750 offline brand logos; Simple Icons CC0, Font Awesome Brands CC BY 4.0) + 640 curated platforms, own icons. New Accounts screen (grouping, sorting, operator search), account page, Cross tab (email impact, matrix, phones, gap finder, tags), Tools (CSV import/export, bulk creator, duplicate merger, find/replace, renewals). Extra attributes live in field_values (negative card ids), so no DB migration. Custom icons are not part of backups.

## 0.15 - Original-colour logos
assets/logos*.bin + logos.idx: 8124 logos rendered to 128px WebP from theSVG (MIT package), SVG Logos (CC0) and Simple Icons (CC0). Trademarks belong to their owners.

## 0.16 - Working at scale
Action Center (all problems, worst first), work queues (one-by-one processing with saved progress), Trash (30 days), undo snackbar, saved views, range selection and fast scroll, selection export/copy/share, reminders with alerts, organize folders/tags/platforms, cross analysis (master mailboxes, recovery loops, platform coverage, compare, move email, domains), batch Quick Add. No database migration: new data uses field_values pseudo-cards and filter_presets rows.

## 0.17 - Platforms, contacts, per-entry undo
A platform is the account type (created on demand; "common" fields have typeId 0). Emails and numbers are saved as their own entries (filter_presets, kind=contact) and offered in Quick Add; one login can create accounts on many platforms at once. Each change is snapshotted to filesDir/history so any Recent activity entry can be undone on its own without overwriting later edits. No database migration.

## 0.18 - Fields per platform
Every platform owns its field list (suggested by category, editable in Settings or from Quick Add). Former all-platform fields are copied into each platform and their values moved; snapshots from before that conversion are dropped. Account name is prefilled with the platform name and selected on tap.

## 0.19 - Live previews
The field editor shows the field working while it is configured, and each platform has a live preview of its form. The "Filterable" setting now actually controls which fields Filters offers.

## 0.20
The platform form preview is a compact card that is always shown, with no button to press.

## 0.21 - Simpler screens
Start-here steps for an empty app, zero counters hidden and statistics folded on Home, sort/group behind one button on Accounts, Tools grouped by purpose, plain-language labels on the Links tab.

## 0.22
Fixed: "Move to Trash" and "Delete forever" did nothing (the confirm dialog cleared the selection before acting). Platforms are picked from a logo grid. Each platform has its own login kinds (email, number, username). New password generator (random, easy to say, PIN, presets, exclusions). Form preview removed from the Fields screen; the New field window explains its box with examples.

## 0.23
Top platforms, Recently opened, Frequently used and Recently added on Home each have "All", showing the full set as a searchable logo grid.

## 0.24
Dark mode draws platform logos on black (black logos turn white) and accent swatches as dark mode uses them. Icons added to headers, counters and fields. Quick Add shows one "Select platform" button that opens a multi-select grid.

## 0.25
The account page opens read-only: tap a value or the platform name to copy it. "Edit" on the platform card switches to editing; unsaved text is saved when leaving. Reminder, website and the other actions moved into the ⋮ menu.
