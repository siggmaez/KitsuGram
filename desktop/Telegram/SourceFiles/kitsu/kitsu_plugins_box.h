/*
KitsuGram: "Plugins" screen (desktop). New file, see docs/PLUGINS.md.
Licensed under GPLv3 like Telegram Desktop.
*/
#pragma once

#include "base/basic_types.h"
#include "base/object_ptr.h"

namespace Ui {
class GenericBox;
} // namespace Ui

namespace Kitsu {

// The list of installed plugins: install from a file or a folder, enable/disable, delete, run menu items.
void PluginsBox(not_null<Ui::GenericBox*> box);

[[nodiscard]] QString PluginsTitle();

} // namespace Kitsu
