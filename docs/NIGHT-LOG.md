# Night log (autonomous work)

Decisions are recorded here. Status per stage: done / blocked / in progress.

## Decisions
* **Plugin engine = quickjs-ng v0.18.0** (MIT), vendored in `plugins-api/quickjs`, not Bellard's QuickJS:
  the 2026 Bellard release needs pthread/stdatomic (no MSVC), quickjs-ng builds with MSVC and Android NDK and has the same C API.
  Only the engine is built (no `quickjs-libc`), so plugins have no file system / OS access by construction.
* **One shared core** in `plugins-api/`: C sandbox (`native/kitsu_js.c`: memory limit, stack limit, per-call timeout via interrupt handler,
  single host function), JS runtime (`runtime/kitsu_runtime.js`: builds `kg` from granted permissions), Java API (`java/`).
  Android uses it through JNI; Windows will link the same C code and embed the same runtime JS.
* In quickjs-ng `InternalError` is uncatchable by `try/catch`, so errors raised by the host are plain `Error`s.
* Tests run in `tests.yml` against the real native engine compiled on the runner (JUnit 5, no Gradle needed).
* Android: the plugin Java core is compiled into TMessagesProj from `plugins-api/java` (gradle srcDir), minimal hooks in upstream files are marked `KITSU`.

## Stages
| # | Stage | Status |
|---|---|---|
| 1 | Android APK build | in progress (first run started 14:24 UTC) |
| 2 | Android plugins + tests | engine, runtime, tests: **done, 25 tests green**; app integration in progress |
| 3 | Windows build | in progress (first run, building libraries) |
| 4 | Windows plugins | not started |
| 5 | Branding (icons, exe name) | not started |

## Runs
* Import upstream: https://github.com/siggmaez/KitsuGram/actions/runs/50497015572 (success)
* Android #1: https://github.com/siggmaez/KitsuGram/actions/runs/50498621331
* Windows #1: https://github.com/siggmaez/KitsuGram/actions/runs/50498621250
* Tests (plugin engine, green): see Actions -> Tests
