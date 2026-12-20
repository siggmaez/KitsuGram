/*
KitsuGram: feature switches and their screen. New file.
Licensed under GPLv3 like Telegram Desktop.
*/
#include "kitsu/kitsu_prefs.h"

#include "kitsu/kitsu_plugins.h"
#include "kitsu/kitsu_update.h"
#include "data/data_peer.h"
#include "data/data_session.h"
#include "history/history.h"
#include "history/history_item.h"
#include "main/main_session.h"
#include "ui/kitsu_glass.h"
#include "ui/layers/generic_box.h"
#include "ui/widgets/buttons.h"
#include "ui/widgets/labels.h"
#include "ui/wrap/vertical_layout.h"
#include "ui/vertical_list.h"
#include "window/themes/window_theme.h"

#include "styles/style_boxes.h"
#include "styles/style_layers.h"
#include "styles/style_settings.h"
#include "styles/style_widgets.h"

#include <QtCore/QDir>
#include <QtCore/QFile>
#include <QtCore/QSettings>
#include <QtCore/QStandardPaths>
#include <QtCore/QTextStream>

#include <atomic>
#include <mutex>
#include <set>

namespace Kitsu {
namespace {

enum Index {
	kOnline, kTyping, kRead, kStories, kViews, kKeepDeleted, kGlass, kCount
};

struct Entry {
	const char *key;
	bool fallback;
	std::atomic<bool> value = false;
};

Entry Entries[kCount] = {
	{ "ghost_online", false },
	{ "ghost_typing", false },
	{ "ghost_read", false },
	{ "ghost_stories", false },
	{ "ghost_views", false },
	{ "keep_deleted", true },
	{ "glass", false },
};
std::atomic<bool> Loaded = false;
std::atomic<int> Alpha = 60;

[[nodiscard]] QString Dir() {
	const auto dir = QStandardPaths::writableLocation(
		QStandardPaths::AppDataLocation) + u"/kitsu"_q;
	QDir().mkpath(dir);
	return dir;
}

[[nodiscard]] QString IniPath() {
	return Dir() + u"/prefs.ini"_q;
}

void Load() {
	if (Loaded.exchange(true)) {
		return;
	}
	QSettings settings(IniPath(), QSettings::IniFormat);
	for (auto &entry : Entries) {
		entry.value = settings.value(
			QString::fromLatin1(entry.key),
			entry.fallback).toBool();
	}
	Alpha = std::clamp(settings.value(u"deleted_alpha"_q, 60).toInt(), 10, 100);
}

[[nodiscard]] bool Get(int index) {
	Load();
	return Entries[index].value.load();
}

void Set(int index, bool on) {
	Load();
	Entries[index].value = on;
	QSettings settings(IniPath(), QSettings::IniFormat);
	settings.setValue(QString::fromLatin1(Entries[index].key), on);
	settings.sync();
}

[[nodiscard]] QString T(const QString &ru, const QString &en) {
	return IsRussian() ? ru : en;
}

// ---- deleted messages store ----------------------------------------------

std::mutex DeletedMutex;
std::set<std::pair<qint64, qint64>> DeletedSet;
bool DeletedLoaded = false;

void LoadDeletedLocked() {
	if (DeletedLoaded) {
		return;
	}
	DeletedLoaded = true;
	auto file = QFile(Dir() + u"/deleted.txt"_q);
	if (!file.open(QIODevice::ReadOnly | QIODevice::Text)) {
		return;
	}
	auto in = QTextStream(&file);
	while (!in.atEnd()) {
		const auto parts = in.readLine().split(' ');
		if (parts.size() == 2) {
			DeletedSet.emplace(parts[0].toLongLong(), parts[1].toLongLong());
		}
	}
}

void AppendDeleted(qint64 channel, qint64 id) {
	auto file = QFile(Dir() + u"/deleted.txt"_q);
	if (file.open(QIODevice::Append | QIODevice::Text)) {
		auto out = QTextStream(&file);
		out << channel << ' ' << id << '\n';
	}
}

[[nodiscard]] qint64 ChannelKey(PeerId peer) {
	return peerIsChannel(peer) ? qint64(peerToChannel(peer).bare) : 0;
}

// ---- styles ----------------------------------------------------------------

struct Palette {
	const char *name;
	const char *bg, *surface, *text, *sub, *primary, *inBubble, *outBubble, *over, *service;
};

const Palette Styles[3] = {
	{ "Material 3 Expressive", "#F3EDF7", "#FEF7FF", "#1D1B20", "#49454F", "#6750A4", "#FFFFFF", "#E8DEF8", "#ECE6F0", "#99352C45" },
	{ "Liquid Glass", "#E3EDFA", "#F4F8FE", "#0F172A", "#475569", "#3B82F6", "#FFFFFF", "#BFDBFE", "#E2ECF9", "#66FFFFFF" },
	{ "Fluent", "#F3F3F3", "#FFFFFF", "#242424", "#616161", "#0F6CBD", "#FFFFFF", "#CFE4FA", "#EBEBEB", "#99FFFFFF" },
};

[[nodiscard]] QByteArray BuildPalette(const Palette &s) {
	const auto line = [](const char *key, const char *value) {
		return QByteArray(key) + ": " + value + ";\n";
	};
	auto out = QByteArray();
	out += line("windowBg", s.surface);
	out += line("windowFg", s.text);
	out += line("windowBgOver", s.over);
	out += line("windowSubTextFg", s.sub);
	out += line("windowBgActive", s.primary);
	out += line("windowActiveTextFg", s.primary);
	out += line("activeButtonBg", s.primary);
	out += line("menuBg", s.surface);
	out += line("titleBg", s.bg);
	out += line("titleBgActive", s.bg);
	out += line("boxBg", s.surface);
	out += line("dialogsBg", s.surface);
	out += line("dialogsNameFg", s.text);
	out += line("dialogsTextFg", s.sub);
	out += line("dialogsUnreadBg", s.primary);
	out += line("dialogsBgOver", s.over);
	out += line("dialogsBgActive", s.primary);
	out += line("emojiPanBg", s.surface);
	out += line("historyTextInFg", s.text);
	out += line("historyTextOutFg", s.text);
	out += line("historyLinkInFg", s.primary);
	out += line("msgInBg", s.inBubble);
	out += line("msgOutBg", s.outBubble);
	out += line("msgInDateFg", s.sub);
	out += line("msgOutDateFg", s.sub);
	out += line("msgServiceBg", s.service);
	out += line("msgInReplyBarColor", s.primary);
	out += line("msgOutReplyBarColor", s.primary);
	out += line("historyToDownBg", s.surface);
	out += line("historyComposeAreaBg", s.surface);
	return out;
}

void ReopenFeatures(not_null<Ui::GenericBox*> box) {
	const auto delegate = box->getDelegate();
	box->closeBox();
	delegate->show(Box(FeaturesBox));
}

} // namespace

bool GhostOnline() { return Get(kOnline); }
bool GhostTyping() { return Get(kTyping); }
bool GhostRead() { return Get(kRead); }
bool GhostStories() { return Get(kStories); }
bool GhostViews() { return Get(kViews); }
bool KeepDeleted() { return Get(kKeepDeleted); }

int DeletedAlpha() {
	Load();
	return Alpha.load();
}

void ApplySavedGlass() {
	Ui::KitsuGlass::SetEnabled(Get(kGlass));
}

bool IsDeleted(not_null<const HistoryItem*> item) {
	if (!item->id.bare || item->id.bare < 0) {
		return false;
	}
	const auto key = std::make_pair(
		ChannelKey(item->history()->peer->id),
		qint64(item->id.bare));
	auto lock = std::lock_guard(DeletedMutex);
	LoadDeletedLocked();
	return DeletedSet.contains(key);
}

bool KeepDeletedIds(
		not_null<Main::Session*> session,
		PeerId channelPeer,
		const std::vector<int> &ids) {
	if (!KeepDeleted()) {
		return false;
	}
	const auto channel = ChannelKey(channelPeer);
	{
		auto lock = std::lock_guard(DeletedMutex);
		LoadDeletedLocked();
		for (const auto id : ids) {
			if (DeletedSet.emplace(channel, qint64(id)).second) {
				AppendDeleted(channel, id);
			}
		}
	}
	for (const auto id : ids) {
		const auto item = channel
			? session->data().message(channelPeer, MsgId(id))
			: session->data().nonChannelMessage(MsgId(id));
		if (item) {
			session->data().requestItemViewRefresh(item);
		}
	}
	return true;
}

QString FeaturesTitle() {
	return T(u"\u0424\u0443\u043d\u043a\u0446\u0438\u0438 KitsuGram"_q, u"KitsuGram features"_q);
}

void FeaturesBox(not_null<Ui::GenericBox*> box) {
	box->setTitle(FeaturesTitle());
	const auto layout = box->verticalLayout();

	const auto addToggle = [&](int index, const QString &text) {
		layout->add(object_ptr<Ui::SettingsButton>(
			layout,
			rpl::single(text),
			st::settingsButtonNoIcon
		))->toggleOn(
			rpl::single(Get(index))
		)->toggledChanges(
		) | rpl::on_next([=](bool on) {
			Set(index, on);
			if (index == kGlass) {
				Ui::KitsuGlass::SetEnabled(on);
				ReopenFeatures(box);
			}
		}, layout->lifetime());
	};
	const auto addAction = [&](const QString &text, Fn<void()> callback) {
		const auto button = layout->add(object_ptr<Ui::SettingsButton>(
			layout,
			rpl::single(text),
			st::settingsButtonNoIcon));
		button->setClickedCallback(std::move(callback));
	};
	const auto addTitle = [&](const QString &text) {
		Ui::AddSubsectionTitle(layout, rpl::single(text));
	};
	const auto addNote = [&](const QString &text) {
		Ui::AddDividerText(layout, rpl::single(text));
	};

	// -- ghost mode
	addTitle(T(u"\u0420\u0435\u0436\u0438\u043c \u043f\u0440\u0438\u0437\u0440\u0430\u043a\u0430"_q, u"Ghost mode"_q));
	{
		const auto allOn = Get(kOnline) && Get(kTyping) && Get(kRead) && Get(kStories) && Get(kViews);
		layout->add(object_ptr<Ui::SettingsButton>(
			layout,
			rpl::single(T(u"\u0412\u043a\u043b\u044e\u0447\u0438\u0442\u044c \u0432\u0441\u0451"_q, u"Enable all"_q)),
			st::settingsButtonNoIcon
		))->toggleOn(
			rpl::single(allOn)
		)->toggledChanges(
		) | rpl::on_next([=](bool on) {
			for (const auto index : { kOnline, kTyping, kRead, kStories, kViews }) {
				Set(index, on);
			}
			ReopenFeatures(box);
		}, layout->lifetime());
	}
	addToggle(kOnline, T(u"\u0421\u043a\u0440\u044b\u0432\u0430\u0442\u044c \u00ab\u0432 \u0441\u0435\u0442\u0438\u00bb"_q, u"Hide online status"_q));
	addToggle(kTyping, T(u"\u0421\u043a\u0440\u044b\u0432\u0430\u0442\u044c \u00ab\u043f\u0435\u0447\u0430\u0442\u0430\u0435\u0442\u00bb"_q, u"Hide typing"_q));
	addToggle(kRead, T(u"\u041d\u0435 \u043e\u0442\u043c\u0435\u0447\u0430\u0442\u044c \u043f\u0440\u043e\u0447\u0438\u0442\u0430\u043d\u043d\u044b\u043c"_q, u"No read receipts"_q));
	addToggle(kStories, T(u"\u041d\u0435 \u0437\u0430\u0441\u0447\u0438\u0442\u044b\u0432\u0430\u0442\u044c \u043f\u0440\u043e\u0441\u043c\u043e\u0442\u0440 \u0438\u0441\u0442\u043e\u0440\u0438\u0439"_q, u"Do not count story views"_q));
	addToggle(kViews, T(u"\u041d\u0435 \u0437\u0430\u0441\u0447\u0438\u0442\u044b\u0432\u0430\u0442\u044c \u043f\u0440\u043e\u0441\u043c\u043e\u0442\u0440\u044b \u043f\u043e\u0441\u0442\u043e\u0432"_q, u"Do not count post views"_q));
	addNote(T(u"\u0421\u043e\u0431\u0435\u0441\u0435\u0434\u043d\u0438\u043a\u0438 \u043d\u0435 \u0432\u0438\u0434\u044f\u0442, \u0447\u0442\u043e \u0432\u044b \u0432 \u0441\u0435\u0442\u0438, \u0447\u0442\u043e \u043f\u0435\u0447\u0430\u0442\u0430\u0435\u0442\u0435 \u0438 \u0447\u0442\u043e \u043f\u0440\u043e\u0447\u0438\u0442\u0430\u043b\u0438 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u0435."_q,
		u"Others cannot see that you are online, typing, or that you read their messages."_q));

	// -- deleted messages
	addTitle(T(u"\u0423\u0434\u0430\u043b\u0451\u043d\u043d\u044b\u0435 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u044f"_q, u"Deleted messages"_q));
	addToggle(kKeepDeleted, T(u"\u0421\u043e\u0445\u0440\u0430\u043d\u044f\u0442\u044c \u0443\u0434\u0430\u043b\u0451\u043d\u043d\u044b\u0435"_q, u"Keep deleted messages"_q));
	addAction(
		T(u"\u041f\u0440\u043e\u0437\u0440\u0430\u0447\u043d\u043e\u0441\u0442\u044c \u0443\u0434\u0430\u043b\u0451\u043d\u043d\u044b\u0445: "_q, u"Deleted messages opacity: "_q)
			+ QString::number(DeletedAlpha()) + u"%"_q,
		[=] {
			auto next = DeletedAlpha() - 20;
			if (next < 10) {
				next = 100;
			}
			Load();
			Alpha = next;
			QSettings settings(IniPath(), QSettings::IniFormat);
			settings.setValue(u"deleted_alpha"_q, next);
			settings.sync();
			ReopenFeatures(box);
		});
	addNote(T(u"\u0423\u0434\u0430\u043b\u0451\u043d\u043d\u044b\u0435 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u044f \u043e\u0441\u0442\u0430\u044e\u0442\u0441\u044f \u0432 \u0447\u0430\u0442\u0435, \u0440\u044f\u0434\u043e\u043c \u0441\u043e \u0432\u0440\u0435\u043c\u0435\u043d\u0435\u043c \u0441\u0442\u043e\u0438\u0442 \u043a\u043e\u0440\u0437\u0438\u043d\u0430. \u041d\u0430\u0436\u0430\u0442\u0438\u0435 \u043c\u0435\u043d\u044f\u0435\u0442 \u043f\u0440\u043e\u0437\u0440\u0430\u0447\u043d\u043e\u0441\u0442\u044c \u0448\u0430\u0433\u043e\u043c 20%."_q,
		u"Deleted messages stay in the chat with a trash mark by the time. Click to change opacity in steps of 20%."_q));

	// -- update
	addTitle(T(u"\u041e\u0431\u043d\u043e\u0432\u043b\u0435\u043d\u0438\u0435"_q, u"Update"_q));
	addAction(
		T(u"\u041e\u0431\u043d\u043e\u0432\u0438\u0442\u044c \u0438\u0437 \u043f\u0430\u0442\u0447\u0430 (.tgpcpatch)\u2026"_q, u"Update from a patch (.tgpcpatch)\u2026"_q),
		[] { UpdateFromPatchDialog(); });
	addNote(T(u"\u041f\u0430\u0442\u0447 \u2014 \u043d\u0435\u0431\u043e\u043b\u044c\u0448\u043e\u0439 \u0444\u0430\u0439\u043b \u0441 \u0440\u0430\u0437\u043d\u0438\u0446\u0435\u0439 \u043c\u0435\u0436\u0434\u0443 \u0432\u0435\u0440\u0441\u0438\u044f\u043c\u0438. \u041f\u0440\u043e\u0432\u0435\u0440\u044f\u0435\u0442\u0441\u044f \u043f\u043e\u0434\u043f\u0438\u0441\u044c\u044e \u0432\u044b\u043f\u0443\u0441\u043a\u0430, \u043f\u043e\u0441\u043b\u0435 \u043f\u0440\u0438\u043c\u0435\u043d\u0435\u043d\u0438\u044f \u043f\u0440\u0438\u043b\u043e\u0436\u0435\u043d\u0438\u0435 \u043f\u0435\u0440\u0435\u0437\u0430\u043f\u0443\u0441\u0442\u0438\u0442\u0441\u044f. \u0421\u0442\u0430\u0440\u044b\u0439 exe \u043e\u0441\u0442\u0430\u043d\u0435\u0442\u0441\u044f \u0440\u044f\u0434\u043e\u043c \u043a\u0430\u043a KitsuGram.exe.old."_q,
		u"A patch is a small file with the difference between versions. It is checked against the release signature and the app restarts after applying. The old exe stays next to it as KitsuGram.exe.old."_q));

	// -- appearance
	addTitle(T(u"\u041e\u0444\u043e\u0440\u043c\u043b\u0435\u043d\u0438\u0435"_q, u"Appearance"_q));
	addToggle(kGlass, T(u"Liquid Glass \u0432 \u0434\u0438\u0430\u043b\u043e\u0433\u0430\u0445"_q, u"Liquid Glass in dialogs"_q));
	for (const auto &style : Styles) {
		const auto palette = &style;
		addAction(QString::fromLatin1(style.name), [=] {
			Window::Theme::ApplyEditedPalette(BuildPalette(*palette));
		});
	}
	addNote(T(u"\u0421\u0442\u0438\u043b\u044c \u043c\u0435\u043d\u044f\u0435\u0442 \u043f\u0430\u043b\u0438\u0442\u0440\u0443 \u043f\u0440\u0438\u043b\u043e\u0436\u0435\u043d\u0438\u044f. \u0412\u0435\u0440\u043d\u0443\u0442\u044c \u0441\u0442\u0430\u043d\u0434\u0430\u0440\u0442\u043d\u0443\u044e \u0442\u0435\u043c\u0443 \u043c\u043e\u0436\u043d\u043e \u0432 \u041d\u0430\u0441\u0442\u0440\u043e\u0439\u043a\u0430\u0445 \u2192 \u041e\u0444\u043e\u0440\u043c\u043b\u0435\u043d\u0438\u0435. \u0421\u0442\u0438\u043b\u044c \u043d\u0435 \u0441\u043e\u0445\u0440\u0430\u043d\u044f\u0435\u0442\u0441\u044f \u043f\u043e\u0441\u043b\u0435 \u043f\u0435\u0440\u0435\u0437\u0430\u043f\u0443\u0441\u043a\u0430."_q,
		u"A style changes the app palette. Restore the default theme in Settings > Chat Settings. A style is not kept after restart."_q));

	box->addButton(
		rpl::single(T(u"\u0417\u0430\u043a\u0440\u044b\u0442\u044c"_q, u"Close"_q)),
		[=] { box->closeBox(); });
}

} // namespace Kitsu
