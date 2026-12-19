# Branding and local changes to upstream code

Every touch point is marked `KITSU` (`grep -rn KITSU android desktop`).

## Keys
* Android: `android/TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java` (`APP_ID`, `APP_HASH`)
* Windows: `TDESKTOP_API_ID` / `TDESKTOP_API_HASH` in `.github/workflows/windows.yml` (passed to cmake)

## Android
* `gradle.properties`: `APP_PACKAGE=app.kitsugram`; debug build has no `.beta` suffix
* App name: `AppName` string in `values*/strings.xml`
* Telegram's Firebase config (`google-services.json`) and the google-services plugin are removed (it is the official app's project);
  `BuildVars`: update check, SafetyNet/Google keys, billing, passkeys/FPNV disabled (they only work for official ids)
* "About" row in Settings: `org/telegram/ui/kitsu/KitsuAbout.java` + 2 hook lines in `SettingsActivity.java`
* ABI filter for faster CI builds: `-PkitsuAbis=arm64-v8a` (`TMessagesProj_App/build.gradle`)
* Not changed yet: alternative launcher icons (`icon_2..6`, `*Icon` aliases) still show Telegram artwork.

## Windows (tdesktop)
* `core/version.h`: `AppName` = KitsuGram (also the data folder `%APPDATA%\KitsuGram`), own `AppId`
* `core/launcher.cpp`, `platform/win/windows_app_user_model_id.cpp`: application / user-model ids
* `Resources/winrc/Telegram.rc`: file properties
* `boxes/about_box.cpp`: unofficial-fork notice, links to this repository and the license
* Auto-update and crash reports are disabled via cmake flags in the workflow. The executable is still called `Telegram.exe` (rename planned).

## PLACEHOLDER ICONS - replace when ready
* Android: `android/TMessagesProj/src/main/res/drawable-nodpi/kitsu_icon_foreground.png` (432x432 adaptive foreground, art inside the central 66%),
  `mipmap-anydpi-v26/ic_launcher*.xml` (background color), legacy `mipmap-*/ic_launcher.png` and `ic_launcher_round.png`
* Windows: `desktop/Telegram/Resources/art/icon256.ico` (exe icon), `icon16..512(@2x).png`, `logo_256*.png`, `icon_round512@2x.png`;
  `icon_green.png` / `iconbig_green.png` (tray with unread) still show the Telegram logo.
