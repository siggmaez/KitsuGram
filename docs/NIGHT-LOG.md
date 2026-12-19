# Night log (autonomous work)

Status per stage: **done** (workflow green + artifact exists) / **blocked** / **in progress**.
Nothing is called "done" before a green run is seen.

## Stages

| # | Stage | Status |
|---|---|---|
| 1 | Android: green APK (no plugins yet) | **done** - run 50498621331, artifact `KitsuGram-android-debug` (73 MB) |
| 2 | Android: plugin system + tests | engine/runtime/Java core + tests **done** (Tests workflow green); app integration pushed, Android build with plugins **in progress** |
| 3 | Windows: green build | **in progress** (libraries step needed fixes, see below) |
| 4 | Windows: plugin system | code pushed together with the baseline, build **in progress** |
| 5 | Branding (spare Android icons, tray icons, exe name) | not started (only after 2-4 are green) |

## Runs
* Import upstream: https://github.com/siggmaez/KitsuGram/actions/runs/50497015572 (success)
* Android #1 (baseline, green): https://github.com/siggmaez/KitsuGram/actions/runs/50498621331
* Android #2 (with plugins): https://github.com/siggmaez/KitsuGram/actions/runs/50503956639
* Windows #1: https://github.com/siggmaez/KitsuGram/actions/runs/50498621250 - libraries failed at breakpad: `atlbase.h` not found
* Windows #2: https://github.com/siggmaez/KitsuGram/actions/runs/50503651513 - same error (installing ATL via the VS installer did not help, exit code 1)
* Windows #3: https://github.com/siggmaez/KitsuGram/actions/runs/50504720871 - ATL provided through a `VC\atlmfc` junction to the toolset's ATL; includes the plugin system
* Tests (plugin engine): all green, see Actions -> Tests

## Errors and fixes
* Tests: quickjs-ng `JSInterruptHandler` takes a `JSContext*` (not `JSRuntime*`); `intptr_t` needs `<stdint.h>`.
* Tests: in quickjs-ng `InternalError` is uncatchable by JS `try/catch`, so errors from the host are plain `Error`s.
* Windows: VS 2026 on `windows-latest` has ATL only inside `VC\Tools\MSVC\<ver>\atlmfc`, breakpad's `dump_syms` looks in `VC\atlmfc` -> junction.

## Decisions
* **Engine = quickjs-ng v0.18.0** (MIT), vendored in `plugins-api/quickjs`, without `quickjs-libc` (no file system / OS access by construction).
  Bellard's QuickJS 2026 needs pthread/stdatomic (no MSVC); `app.cash.quickjs` has no memory/time limit API.
* **One shared core** in `plugins-api/`: C sandbox (`native/kitsu_js.c`: memory limit, stack limit, per-call timeout, one host function),
  JS runtime (`runtime/kitsu_runtime.js` builds `kg` from granted permissions), Java API + tests. Android: JNI lib `kitsujs`; Windows: the same C code as a static lib, runtime JS embedded at configure time.
* Android: Java core compiled into `TMessagesProj` via `sourceSets` (srcDir `plugins-api/java`, assets `plugins-api/runtime`); hooks in upstream files are marked `KITSU`.
  `PluginManager` runs all JS on one background thread, `PluginsActivity` is the "Plugins" screen (settings row id 91).
* Windows: everything runs on the UI thread (2 s time limit per call), zip is unpacked with the system `tar.exe` into a temp folder, validated, then copied (size/file-count limits, symlinks skipped).
  The "Plugins" screen is a box opened from the About dialog ("Plugins" button on the left) - a settings-page entry is a follow-up.
  Messages are taken from the active account's `newItemAdded()`; `chatId` on Windows is tdesktop's internal peer id value.
* The CI copies `plugins-api/` next to `Telegram/` in the tdesktop tree (`tdesktop\plugins-api`), CMake reads it from there.
* Android builds `afat` flavor for `arm64-v8a` by default (`-PkitsuAbis`), debug-signed with upstream's debug keystore, package `app.kitsugram`.
* Firebase/Google services removed from the build (no `google-services.json`): push notifications through FCM are not available in this build.

## Known limitations
* Android: `addMessageAction` is accepted by the API but not shown in the UI yet.
* Windows: redirects of `kg.http.fetch` are not re-validated against private addresses (Qt follows only https->https).
