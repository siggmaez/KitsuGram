# KitsuGram features (beyond stock Telegram)

Everything is off by default. Android: Settings -> "KitsuGram features". Windows: About -> Plugins -> "KitsuGram features".

## Ghost mode
| Switch | Android | Windows |
|---|---|---|
| Hide online status (no `account.updateStatus`) | yes | yes |
| Hide "typing..." (no `messages.setTyping`) | yes | yes |
| No read receipts (history read, voice/video "listened") | yes | yes |
| Do not count story views | yes | yes |
| Do not count post views (incl. forwarded posts) | yes | yes |

Messages still look read locally; the server just is not told. Code: `KitsuPrefs` (Android), `kitsu_prefs.*` (Windows); every hook in an original file is marked `KITSU`.

## Kept deleted messages (Android)
Messages deleted by the other side stay in the chat if they were already on the device. The time line shows a trash mark and the message is drawn with a configurable opacity (10-100 %). Messages you delete yourself are really deleted. Windows: not done yet.

## Styles (Android)
Material 3 Expressive, Liquid Glass, Fluent: a generated `.attheme` colour theme plus bubble corner radius. Liquid Glass uses translucent bubbles; real background blur is not implemented.

## Not done yet (AyuGram / exteraGram ideas)
Edit history, read-on-send exception, message ID display, custom fonts/icons, chat filters, Windows kept-deleted, Windows styles. Sponsored messages stay (mandatory Telegram element).
