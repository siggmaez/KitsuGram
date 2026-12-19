# Plugins

Status: specification (API version 1). The engine is implemented in stages 4 (Android) and 5 (Windows).

## Format
A plugin is a folder or a `.zip` with `manifest.json` and the entry script (`main.js`).
See [`plugins-api/manifest.schema.json`](../plugins-api/manifest.schema.json).

## Engine
JavaScript in a [quickjs-ng](https://github.com/quickjs-ng/quickjs) sandbox (MIT, vendored in `plugins-api/quickjs`, without `quickjs-libc`),
the same C core on Android (JNI library `kitsujs`) and Windows (static library linked into the app).

## Permissions
Declared in the manifest, shown to the user and confirmed on install. A member of `kg` that needs a missing permission is not available.

| Permission | Gives |
|---|---|
| `messages.read` | `kg.on("message", cb)` |
| `messages.send` | `kg.sendMessage(chatId, text)` |
| `ui` | `kg.addMenuItem`, `kg.addMessageAction`, `kg.toast` |
| `storage` | `kg.storage.get/set` (own storage, 1 MB) |
| `network` | `kg.http.fetch` (https only) |

## Sandbox
* no file system, no access to login data or the session
* an error in a plugin is caught and never crashes the app
* per call timeout (default 2 s) and memory limit (default 16 MB) per plugin

## Plugin package
A `.zip` (files directly in the archive or inside one top-level folder) or a folder with `manifest.json` and the entry file (`main.js` by default).
Limits: 200 files, 2 MB per file, 5 MB total. Example: `plugins-api/examples/hello`.

## Plugins screen
List, enable/disable, delete, install from a file. Installing shows the plugin's name, author and permissions and asks for confirmation.
* Android: Settings -> "Plugins" (install from a .zip through the system file picker).
* Windows: About dialog -> "Plugins" button (install from a .zip or a folder; the .zip is unpacked with the system `tar.exe`).
Plugin menu items (`kg.addMenuItem`) are listed on this screen; `kg.addMessageAction` is accepted but not shown yet.

## Platform notes
* `chatId` in `kg.on("message")` and `kg.sendMessage` is the platform's own dialog id (Android: dialog id; Windows: tdesktop peer id value). Use the id you received.
* Android runs all plugin JS on one background thread; Windows runs it on the UI thread (the 2 s call limit bounds any stall).
* Windows only sees messages of the currently active account.

## Tests
`plugins-api/java-test` (JUnit 5) runs against the real native engine in the `Tests` workflow: sandbox limits, permission denial,
manifest/package validation, storage quota, https-only fetch, the hello example.

## Catalog (stage 6)
JSON, compatible with the future KitsuStore:
```json
{ "version": 1, "plugins": [
  { "id": "app.kitsugram.hello", "name": "Hello", "version": "1.0.0", "author": "KitsuGram",
    "description": "...", "permissions": ["ui"], "download_url": "https://.../hello.zip", "sha256": "..." } ] }
```
