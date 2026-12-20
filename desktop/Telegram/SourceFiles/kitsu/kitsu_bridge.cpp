/*
KitsuGram: connects the plugin system to the app (messages, sending, toasts). New file, see docs/PLUGINS.md.
Licensed under GPLv3 like Telegram Desktop.
*/
#include "kitsu/kitsu_bridge.h"
#include "kitsu/kitsu_prefs.h"

#include "kitsu/kitsu_plugins.h"

#include "api/api_common.h"
#include "apiwrap.h"
#include "core/application.h"
#include "data/data_peer.h"
#include "data/data_session.h"
#include "history/history.h"
#include "history/history_item.h"
#include "main/main_domain.h"
#include "main/main_session.h"
#include "window/window_controller.h"

#include <QtCore/QJsonObject>

namespace Kitsu {
namespace {

Main::Session *CurrentSession = nullptr;
rpl::lifetime GlobalLifetime;
rpl::lifetime SessionLifetime;

void OnNewItem(not_null<HistoryItem*> item) {
	auto message = QJsonObject();
	message.insert(u"id"_q, double(item->id.bare));
	message.insert(u"chatId"_q, double(item->history()->peer->id.value));
	message.insert(u"senderId"_q, double(item->from()->id.value));
	message.insert(u"text"_q, item->originalText().text);
	message.insert(u"outgoing"_q, item->out());
	message.insert(u"date"_q, int(item->date()));
	Plugins::Instance().dispatchMessage(message);
}

void SendText(qint64 chatId, const QString &text) {
	if (!CurrentSession || text.isEmpty()) {
		return;
	}
	const auto peerId = PeerId(PeerIdHelper(uint64(chatId)));
	const auto history = CurrentSession->data().historyLoaded(peerId);
	if (!history) {
		return;
	}
	auto message = Api::MessageToSend(Api::SendAction(history));
	message.textWithTags.text = text;
	CurrentSession->api().sendMessage(std::move(message));
}

void ShowToast(const QString &text) {
	if (const auto window = Core::App().activeWindow()) {
		window->showToast(text);
	}
}

} // namespace

void Start() {
	ApplySavedGlass();
	auto hooks = Hooks();
	hooks.toast = ShowToast;
	hooks.sendMessage = SendText;
	Plugins::Instance().setHooks(std::move(hooks));
	Plugins::Instance().start();

	Core::App().domain().activeSessionValue(
	) | rpl::on_next([=](Main::Session *session) {
		SessionLifetime.destroy();
		CurrentSession = session;
		if (!session) {
			return;
		}
		session->data().newItemAdded(
		) | rpl::on_next([=](not_null<HistoryItem*> item) {
			OnNewItem(item);
		}, SessionLifetime);
	}, GlobalLifetime);
}

} // namespace Kitsu
