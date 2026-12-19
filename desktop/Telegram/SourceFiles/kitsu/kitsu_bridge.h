/*
KitsuGram: connects the plugin system to the app (messages, sending, toasts). New file, see docs/PLUGINS.md.
Licensed under GPLv3 like Telegram Desktop.
*/
#pragma once

namespace Kitsu {

// Called once from Core::Application::run(). Never throws.
void Start();

} // namespace Kitsu
