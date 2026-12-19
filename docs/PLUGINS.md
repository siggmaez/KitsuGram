# Plugins

Status: specification (API version 1). The engine is implemented in stages 4 (Android) and 5 (Windows).

## Format
A plugin is a folder or a `.zip` with `manifest.json` and the entry script (`main.js`).
See [`plugins-api/manifest.schema.json`](../plugins-api/manifest.schema.json).

## Engine
JavaScript in a [QuickJS](https://bellard.org/quickjs/) sandbox, the same engine on Android (JNI) and Windows (linked into the app).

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

## Plugins screen
List, enable/disable, delete, install from a file (.zip or folder).

## Catalog (stage 6)
JSON, compatible with the future KitsuStore:
```json
{ "version": 1, "plugins": [
  { "id": "app.kitsugram.hello", "name": "Hello", "version": "1.0.0", "author": "KitsuGram",
    "description": "...", "permissions": ["ui"], "download_url": "https://.../hello.zip", "sha256": "..." } ] }
```
