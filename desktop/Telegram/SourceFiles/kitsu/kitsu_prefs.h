/*
KitsuGram: feature switches (ghost mode). New file.
Licensed under GPLv3 like Telegram Desktop.
*/
#pragma once

#include "base/basic_types.h"
#include "base/object_ptr.h"

namespace Ui {
class GenericBox;
} // namespace Ui

namespace Kitsu {

[[nodiscard]] bool GhostOnline();
[[nodiscard]] bool GhostTyping();
[[nodiscard]] bool GhostRead();
[[nodiscard]] bool GhostStories();
[[nodiscard]] bool GhostViews();

void FeaturesBox(not_null<Ui::GenericBox*> box);
[[nodiscard]] QString FeaturesTitle();

} // namespace Kitsu
