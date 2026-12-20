/*
KitsuGram: update from a .tgpcpatch file (delta of KitsuGram.exe). New file, see docs/PATCHES.md.
Licensed under GPLv3 like Telegram Desktop.
*/
#pragma once

#include "base/basic_types.h"

namespace Kitsu {

// Asks for a .tgpcpatch file, applies it in a background thread, then restarts into the new exe.
void UpdateFromPatchDialog();

} // namespace Kitsu
