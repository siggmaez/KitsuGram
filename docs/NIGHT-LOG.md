# Night log (autonomous work)

Status per stage: **done** (workflow green + artifact exists) / **blocked** / **in progress**.
Nothing is called "done" before a green run is seen.

## Stages

| # | Stage | Status |
|---|---|---|
| 1 | Android: green APK (no plugins yet) | **done** - run 50498621331, artifact `KitsuGram-android-debug` (73 MB) |
| 2 | Android: plugin system + tests | **done** - run 50503956639, APK has `libkitsujs.so` + runtime; checked in an x86_64 emulator (API 34): app starts, a probe plugin runs, an infinite loop is stopped by the timeout. The Plugins screen needs a logged-in account, not checked |
| 3 | Windows: green build | **done** - run 50575037071, artifact `KitsuGram-windows-x64` (zip, `Telegram.exe` Debug build ~600 MB). Release link fails with LNK1102 (out of memory) on the free runner, so Debug is built like in the official CI |
| 4 | Windows: plugin system | **done** (builds, starts, a probe plugin runs and an infinite loop is stopped by the timeout, checked on a PC). The Plugins box (About dialog -> Plugins) and message/send bridge compile, but the UI needs a logged-in account and was not clicked through |
| 5 | Branding (spare Android icons, tray icons, exe name) | not started (only after 2-4 are green) |

## Runs
* Import upstream: https://github.com/siggmaez/KitsuGram/actions/runs/50497015572 (success)
* Android #1 (baseline, green): https://github.com/siggmaez/KitsuGram/actions/runs/50498621331
* Android #2 (with plugins): https://github.com/siggmaez/KitsuGram/actions/runs/50503956639
* Windows #1: https://github.com/siggmaez/KitsuGram/actions/runs/50498621250 - libraries failed at breakpad: `atlbase.h` not found
* Windows #2: https://github.com/siggmaez/KitsuGram/actions/runs/50503651513 - same error (installing ATL via the VS installer did not help, exit code 1)
* Windows #3: https://github.com/siggmaez/KitsuGram/actions/runs/50504720871 - ATL provided through a `VC\atlmfc` junction to the toolset's ATL; includes the plugin system
* Windows #4 (50527201497) cancelled: libraries were rebuilt because the finished cache could not be saved under the same key.
* Windows #5: https://github.com/siggmaez/KitsuGram/actions/runs/50529230235 - libraries OK, all 2536 compile steps OK (plugin code compiles), failed at link: `LNK1102 out of memory`.
* Windows #6: cancelled, same cache problem (save step skipped because the restore step hit the old key exactly).
* Windows #7: https://github.com/siggmaez/KitsuGram/actions/runs/50549932612 - release link without debug info (`/DEBUG:NONE`), caches now restored by prefix and always saved under a unique key.
* Windows #8 (Debug, no dnsapi): failed at link, `DnsQuery_W` unresolved -> `dnsapi.lib`.
* Windows #9: https://github.com/siggmaez/KitsuGram/actions/runs/50575037071 - **green**, artifact `KitsuGram-windows-x64`.
* Tests (plugin engine): all green, see Actions -> Tests

## Errors and fixes
* Tests: quickjs-ng `JSInterruptHandler` takes a `JSContext*` (not `JSRuntime*`); `intptr_t` needs `<stdint.h>`.
* Tests: in quickjs-ng `InternalError` is uncatchable by JS `try/catch`, so errors from the host are plain `Error`s.
* Windows: Telegram.exe link ran out of memory with full debug info on the 16 GB runner -> `/DEBUG:NONE` for Release (marked KITSU in `Telegram/CMakeLists.txt`).
* Windows: `actions/cache` cannot overwrite a key; a finished library cache was never saved. Now: restore by prefix, save as `...-<run id>`.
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
