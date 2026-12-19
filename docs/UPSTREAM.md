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
