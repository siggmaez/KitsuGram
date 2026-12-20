# Updating with patch files

* Android: `.tgapatch`   * Windows: `.tgpcpatch`

A patch is the difference between two builds. It is applied to the **installed** app, so it is much smaller than the whole APK/exe, and it is checked twice: the release signature (ECDSA P-256) and the SHA-256 of the result.

## For the user
* Android: Settings -> "KitsuGram features" -> Update -> "Update from a patch". After applying, Android asks to confirm the installation (the first time you must allow "install unknown apps" for KitsuGram).
* Windows: Settings -> "KitsuGram features" -> Update -> "Update from a patch". The app restarts into the new exe; the old one stays as `KitsuGram.exe.old`. The folder must be writable.

A patch only works for the exact version it was made from (the file name says `<from>-to-<to>`, the commit ids of the builds).

## Making a patch
Actions -> "Make patch" -> Run workflow, give the run ids of the old and the new build (the number in the URL of a run). The artifact `KitsuGram-patches` contains the patch files. The signing key is the repository secret `KG_PATCH_SIGN_KEY`; the matching public key is built into the apps (`KitsuUpdater.java`, `kitsu_update.cpp`). A copy of the private key is kept by the maintainer outside the repository: if it is lost, new apps with a new public key must be installed by hand once.

## Format KGPATCH1 (little endian)
```
"KGPATCH1" | u8 platform (1 android, 2 windows)
u16 len + from-version | u16 len + to-version
sha256(old) 32 | sha256(new) 32 | u64 oldSize | u64 newSize
u16 sigLen + DER ECDSA signature of "KGPATCH1" + platform + sha256(new)
zlib stream of operations:
  0                      end
  1 u64 offset u32 len   copy from the old file
  2 u32 len + bytes      insert
```
Tools: `tools/kgpatch/kgdiff.c` (rsync-style delta), `tools/kgpatch/make_patch.py` (header, signature, zlib), appliers: `plugins-api/java/app/kitsugram/update/PatchApplier.java` (Android, tested in the Tests workflow) and `desktop/Telegram/SourceFiles/kitsu/kitsu_update.cpp` (Windows).

## Limits
Android: the patch needs the installed APK to be byte-identical to the build the patch was made from (a normal install of the CI APK is). Windows: whole-exe delta; the exe is a Debug build, so patches are large when code moves around.

## KitsuStore (PC)
KitsuStore reads GitHub releases of this repository through the GitHub API, like the KitsuneT releases. Publish one with Actions -> "Release PC (for KitsuStore)": give the run id of the Windows build, optionally the run id of the previously released build (adds a `.tgpcpatch` from it) and a version. A release has `KitsuGram-windows-x64.zip`, `KitsuGram.json` (version, commit, SHA-256 of the zip and exe) and optionally `KitsuGram-<from>-to-<to>.tgpcpatch`. Hashes are also available from GitHub's own asset digests. Nothing is published automatically.
