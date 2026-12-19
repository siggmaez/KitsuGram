# KitsuGram

**KitsuGram is an unofficial Telegram client. It is not affiliated with, endorsed by or sponsored by Telegram.**
Неофициальный клиент на основе открытого кода Telegram. С Telegram не связан.

It is a fork of the official open-source Telegram apps:

| Folder | Based on | License |
|---|---|---|
| [`/android`](android) | [Telegram for Android](https://github.com/DrKLO/Telegram) (official repo `TelegramMessenger/Telegram-Android`) | GPL-2.0 (see `android/LICENSE`) |
| [`/desktop`](desktop) | [Telegram Desktop](https://github.com/telegramdesktop/tdesktop) | GPL-3.0 with OpenSSL exception (see `desktop/LICENSE`) |

KitsuGram adds a JavaScript (QuickJS) plugin system, see [docs/PLUGINS.md](docs/PLUGINS.md) and [`/plugins-api`](plugins-api).
Original licenses and copyright notices of both projects are kept unchanged inside their folders; copies are in [`/LICENSES`](LICENSES).
All our modifications are published under the same licenses (GPL), the source is this repository.

* No telemetry is added. Account data stays on the device.
* Mandatory Telegram elements (e.g. sponsored messages in channels) are not removed or hidden.
* The Telegram name and logo are not used as our own; the app is branded **KitsuGram** (package `app.kitsugram`).

## Layout

```
/android        Telegram for Android (imported as plain files, no submodules)
/desktop        Telegram Desktop (imported as plain files, no submodules)
/plugins-api    plugin specification: manifest schema, JS API typings, examples
/docs           UPSTREAM.md (updating from originals), PLUGINS.md
/.github/workflows   android.yml, windows.yml, import-upstream.yml
```

## Building (GitHub Actions only)

| Workflow | Result |
|---|---|
| `Android` | debug APK in Artifacts |
| `Windows` | Release x64 zip in Artifacts (heavy build, 1-2 h, dependencies cached) |
| `Import upstream` | maintenance: re-imports the original sources (see docs/UPSTREAM.md) |
