# Updating from the original projects

KitsuGram is a fork of the **official** sources only:

* Android: https://github.com/DrKLO/Telegram (`TelegramMessenger/Telegram-Android`), branch `master`
* Desktop: https://github.com/telegramdesktop/tdesktop, branch `dev`

The imported commits are recorded in [upstream-versions.txt](upstream-versions.txt).
Third-party mods (Nekogram, AyuGram, exteraGram, ...) are never used.

## Our changes live in
* Branding / keys: a small, listed set of files (see `docs/BRANDING.md`, created by the import workflow).
* Plugin engine: new separate folders only (`android/.../kitsu/`, `desktop/Telegram/SourceFiles/kitsu/`), hooks in original files kept to a few lines marked with `KITSU`.
  `grep -rn KITSU android desktop` lists every touch point.

## Taking a new upstream version
1. Clone the original at the wanted tag/commit with submodules and diff it against the commit in `upstream-versions.txt`:
   `git diff <old>..<new>` in the original repo gives the patch of upstream changes.
2. Apply that patch to the corresponding folder (`git apply --directory=android patch.diff`), resolve conflicts in the `KITSU` places.
3. Update `upstream-versions.txt`, run the `Android` / `Windows` workflows.

`Import upstream` workflow (manual) replaces a folder with a fresh copy and is meant for the first import only,
because it overwrites our changes.

## Where the plugin system lives
* Shared core: `plugins-api/` (C sandbox, JS runtime, Java API, tests, vendored quickjs-ng).
* Android: `android/TMessagesProj/src/main/java/org/telegram/ui/kitsu/` (+ `KITSU` lines in `SettingsActivity.java`, `ApplicationLoader.java`,
  `TMessagesProj/build.gradle`, `TMessagesProj_App/build.gradle`, `jni/CMakeLists.txt`).
* Windows: `desktop/Telegram/SourceFiles/kitsu/` (+ `KITSU` lines in `Telegram/CMakeLists.txt`, `core/application.cpp`, `boxes/about_box.cpp`).
  The CI copies `plugins-api/` into the tdesktop tree (`tdesktop/plugins-api`).
After an upstream update re-check these few files; tdesktop APIs used by `kitsu_bridge.cpp` (`Data::Session::newItemAdded`, `Api::MessageToSend`,
`Window::Controller::showToast`) are the most likely to change.
