/*
KitsuGram: feature switches (ghost mode) and their screen. New file.
Licensed under GPLv3 like Telegram Desktop.
*/
#include "kitsu/kitsu_prefs.h"

#include "kitsu/kitsu_plugins.h"
#include "ui/layers/generic_box.h"
#include "ui/widgets/buttons.h"
#include "ui/widgets/labels.h"
#include "ui/wrap/vertical_layout.h"
#include "ui/vertical_list.h"

#include "styles/style_boxes.h"
#include "styles/style_layers.h"
#include "styles/style_widgets.h"

#include <QtCore/QDir>
#include <QtCore/QSettings>
#include <QtCore/QStandardPaths>

#include <atomic>

namespace Kitsu {
namespace {

struct Entry {
	const char *key;
	std::atomic<bool> value = false;
};

Entry Entries[5] = {
	{ "ghost_online" },
	{ "ghost_typing" },
	{ "ghost_read" },
	{ "ghost_stories" },
	{ "ghost_views" },
};
std::atomic<bool> Loaded = false;

[[nodiscard]] QString IniPath() {
	const auto dir = QStandardPaths::writableLocation(
		QStandardPaths::AppDataLocation) + u"/kitsu"_q;
	QDir().mkpath(dir);
	return dir + u"/prefs.ini"_q;
}

void Load() {
	if (Loaded.exchange(true)) {
		return;
	}
	QSettings settings(IniPath(), QSettings::IniFormat);
	for (auto &entry : Entries) {
		entry.value = settings.value(QString::fromLatin1(entry.key), false).toBool();
	}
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

[[nodiscard]] QString OnOff(bool on) {
	return on
		? T(u"\u0412\u043a\u043b"_q, u"On"_q)
		: T(u"\u0412\u044b\u043a\u043b"_q, u"Off"_q);
}

void ReopenFeatures(not_null<Ui::GenericBox*> box) {
	const auto delegate = box->getDelegate();
	box->closeBox();
	delegate->show(Box(FeaturesBox));
}

} // namespace

bool GhostOnline() { return Get(0); }
bool GhostTyping() { return Get(1); }
bool GhostRead() { return Get(2); }
bool GhostStories() { return Get(3); }
bool GhostViews() { return Get(4); }

QString FeaturesTitle() {
	return T(u"\u0424\u0443\u043d\u043a\u0446\u0438\u0438 KitsuGram"_q, u"KitsuGram features"_q);
}

void FeaturesBox(not_null<Ui::GenericBox*> box) {
	box->setTitle(FeaturesTitle());
	const auto layout = box->verticalLayout();

	const auto addToggle = [&](int index, const QString &text) {
		const auto link = layout->add(
			object_ptr<Ui::LinkButton>(
				box,
				text + u": "_q + OnOff(Get(index)),
				st::defaultLinkButton),
			st::boxRowPadding);
		link->setClickedCallback([=] {
			Set(index, !Get(index));
			ReopenFeatures(box);
		});
	};
	const auto allOn = Get(0) && Get(1) && Get(2) && Get(3) && Get(4);
	const auto all = layout->add(
		object_ptr<Ui::LinkButton>(
			box,
			T(u"\u0420\u0435\u0436\u0438\u043c \u043f\u0440\u0438\u0437\u0440\u0430\u043a\u0430 (\u0432\u0441\u0451)"_q, u"Ghost mode (all)"_q)
				+ u": "_q + OnOff(allOn),
			st::defaultLinkButton),
		st::boxRowPadding);
	all->setClickedCallback([=] {
		for (auto i = 0; i != 5; ++i) {
			Set(i, !allOn);
		}
		ReopenFeatures(box);
	});
	Ui::AddSkip(layout);
	addToggle(0, T(u"\u0421\u043a\u0440\u044b\u0432\u0430\u0442\u044c \u00ab\u0432 \u0441\u0435\u0442\u0438\u00bb"_q, u"Hide online status"_q));
	addToggle(1, T(u"\u0421\u043a\u0440\u044b\u0432\u0430\u0442\u044c \u00ab\u043f\u0435\u0447\u0430\u0442\u0430\u0435\u0442\u00bb"_q, u"Hide typing"_q));
	addToggle(2, T(u"\u041d\u0435 \u043e\u0442\u043c\u0435\u0447\u0430\u0442\u044c \u043f\u0440\u043e\u0447\u0438\u0442\u0430\u043d\u043d\u044b\u043c"_q, u"Do not send read receipts"_q));
	addToggle(3, T(u"\u041d\u0435 \u0437\u0430\u0441\u0447\u0438\u0442\u044b\u0432\u0430\u0442\u044c \u043f\u0440\u043e\u0441\u043c\u043e\u0442\u0440 \u0438\u0441\u0442\u043e\u0440\u0438\u0439"_q, u"Do not count story views"_q));
	addToggle(4, T(u"\u041d\u0435 \u0437\u0430\u0441\u0447\u0438\u0442\u044b\u0432\u0430\u0442\u044c \u043f\u0440\u043e\u0441\u043c\u043e\u0442\u0440\u044b \u043f\u043e\u0441\u0442\u043e\u0432"_q, u"Do not count post views"_q));
	Ui::AddSkip(layout);
	layout->add(
		object_ptr<Ui::FlatLabel>(
			box,
			T(u"\u0421\u043e\u0431\u0435\u0441\u0435\u0434\u043d\u0438\u043a\u0438 \u043d\u0435 \u0432\u0438\u0434\u044f\u0442, \u0447\u0442\u043e \u0432\u044b \u0432 \u0441\u0435\u0442\u0438, \u0447\u0442\u043e \u043f\u0435\u0447\u0430\u0442\u0430\u0435\u0442\u0435 \u0438 \u0447\u0442\u043e \u043f\u0440\u043e\u0447\u0438\u0442\u0430\u043b\u0438 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u0435."_q,
			  u"Others cannot see that you are online, typing, or that you read their messages."_q),
			st::aboutLabel),
		st::boxRowPadding);
	box->addButton(
		rpl::single(T(u"\u0417\u0430\u043a\u0440\u044b\u0442\u044c"_q, u"Close"_q)),
		[=] { box->closeBox(); });
}

} // namespace Kitsu
