# KitsuGram

Неофициальный клиент Telegram для Android и Windows (Kotlin + Compose Multiplatform + TDLib) с системой JS-плагинов.
**KitsuGram не связан с Telegram.** Данные аккаунта хранятся только локально, телеметрии нет.

## Сборка (только GitHub Actions)

| Workflow | Что делает | Результат |
|---|---|---|
| `TDLib natives` | **Один раз** собирает официальный TDLib и публикует Release `tdlib-1.8.72` | Release |
| `Android` | `assembleDebug` | Artifact `KitsuGram-android-debug` (APK) |
| `Windows` | `packageMsi` + portable zip | Artifacts `KitsuGram-windows-msi`, `KitsuGram-windows-portable` |
| `Tests` | unit-тесты на каждый push | отчёты в Artifacts |

Порядок первого запуска: `TDLib natives` → затем `Android` / `Windows`.

## Модули
`shared` (конфиг, версии) · `core` (TDLib) · `ui` (Compose, M3) · `plugins` (движок плагинов, этап 4) · `androidApp` · `desktopApp`
