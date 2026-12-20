/*
KitsuGram: feature switches (ghost mode, kept deleted messages, styles, glass). New file.
Licensed under GPLv3 like Telegram Desktop.
*/
#pragma once

#include "base/basic_types.h"
#include "base/object_ptr.h"
#include "data/data_peer_id.h"

#include <QtGui/QPainter>

#include <vector>

class HistoryItem;

namespace Main {
class Session;
} // namespace Main

namespace Ui {
class GenericBox;
} // namespace Ui

namespace Kitsu {

[[nodiscard]] bool GhostOnline();
[[nodiscard]] bool GhostTyping();
[[nodiscard]] bool GhostRead();
[[nodiscard]] bool GhostStories();
[[nodiscard]] bool GhostViews();

[[nodiscard]] bool KeepDeleted();
[[nodiscard]] int DeletedAlpha(); // percent, 10..100
[[nodiscard]] bool IsDeleted(not_null<const HistoryItem*> item);

// Called for "messages deleted" updates. Returns true when the messages were kept
// (the caller must then skip the real deletion). channelPeer is PeerId() for private chats and groups.
[[nodiscard]] bool KeepDeletedIds(
	not_null<Main::Session*> session,
	PeerId channelPeer,
	const std::vector<int> &ids);

// Draws a kept deleted message faded for the lifetime of the object.
class OpacityGuard final {
public:
	OpacityGuard(QPainter &p, double factor)
	: _p(p)
	, _old(p.opacity()) {
		if (factor < 1.) {
			_p.setOpacity(_old * factor);
		}
	}
	~OpacityGuard() {
		_p.setOpacity(_old);
	}
	OpacityGuard(const OpacityGuard &) = delete;
	OpacityGuard &operator=(const OpacityGuard &) = delete;

private:
	QPainter &_p;
	double _old = 1.;

};

void FeaturesBox(not_null<Ui::GenericBox*> box);
[[nodiscard]] QString FeaturesTitle();

// Applies the saved liquid glass flag to the UI library; call once at start.
void ApplySavedGlass();

} // namespace Kitsu
