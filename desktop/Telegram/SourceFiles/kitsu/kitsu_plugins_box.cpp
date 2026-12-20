/*
KitsuGram: "Plugins" screen (desktop). New file, see docs/PLUGINS.md.
Licensed under GPLv3 like Telegram Desktop.
*/
#include "kitsu/kitsu_plugins_box.h"

#include "kitsu/kitsu_plugins.h"
#include "kitsu/kitsu_prefs.h"
#include "ui/boxes/confirm_box.h"
#include "ui/layers/generic_box.h"
#include "ui/text/text_utilities.h"
#include "ui/widgets/buttons.h"
#include "ui/widgets/labels.h"
#include "ui/wrap/vertical_layout.h"
#include "ui/vertical_list.h"

#include "styles/style_boxes.h"
#include "styles/style_layers.h"
#include "styles/style_settings.h"
#include "styles/style_widgets.h"

#include <QtWidgets/QFileDialog>

namespace Kitsu {
namespace {

[[nodiscard]] QString T(const QString &ru, const QString &en) {
	return IsRussian() ? ru : en;
}

void ReopenBox(not_null<Ui::GenericBox*> box) {
	const auto delegate = box->getDelegate();
	box->closeBox();
	delegate->show(Box(PluginsBox));
}

void ConfirmInstall(
		not_null<Ui::GenericBox*> box,
		const Prepared &prepared) {
	auto text = prepared.manifest.name + ' ' + prepared.manifest.version;
	if (!prepared.manifest.author.isEmpty()) {
		text += '\n' + T(u"\u0410\u0432\u0442\u043e\u0440: "_q, u"Author: "_q) + prepared.manifest.author;
	}
	text += u"\n\n"_q;
	if (prepared.manifest.permissions.isEmpty()) {
		text += T(
			u"\u041f\u043b\u0430\u0433\u0438\u043d\u0443 \u043d\u0435 \u043d\u0443\u0436\u043d\u044b \u0440\u0430\u0437\u0440\u0435\u0448\u0435\u043d\u0438\u044f."_q,
			u"This plugin needs no permissions."_q);
	} else {
		text += T(u"\u041f\u043b\u0430\u0433\u0438\u043d \u0441\u043c\u043e\u0436\u0435\u0442:"_q, u"This plugin will be able to:"_q);
		for (const auto &permission : prepared.manifest.permissions) {
			text += u"\n\u2022 "_q + DescribePermission(permission);
		}
	}
	text += u"\n\n"_q + T(
		u"\u0423\u0441\u0442\u0430\u043d\u0430\u0432\u043b\u0438\u0432\u0430\u0439\u0442\u0435 \u043f\u043b\u0430\u0433\u0438\u043d\u044b \u0442\u043e\u043b\u044c\u043a\u043e \u0438\u0437 \u0438\u0441\u0442\u043e\u0447\u043d\u0438\u043a\u043e\u0432, \u043a\u043e\u0442\u043e\u0440\u044b\u043c \u0434\u043e\u0432\u0435\u0440\u044f\u0435\u0442\u0435."_q,
		u"Only install plugins from sources you trust."_q);
	const auto delegate = box->getDelegate();
	box->closeBox();
	delegate->show(Ui::MakeConfirmBox({
		.text = text,
		.confirmed = [=](Fn<void()> close) {
			const auto error = Plugins::Instance().install(prepared);
			close();
			if (!error.isEmpty()) {
				delegate->show(Ui::MakeInformBox(error));
			} else {
				delegate->show(Box(PluginsBox));
			}
		},
		.cancelled = [=](Fn<void()> close) {
			Plugins::Instance().discard(prepared);
			close();
			delegate->show(Box(PluginsBox));
		},
		.confirmText = T(u"\u0423\u0441\u0442\u0430\u043d\u043e\u0432\u0438\u0442\u044c"_q, u"Install"_q),
		.cancelText = T(u"\u041e\u0442\u043c\u0435\u043d\u0430"_q, u"Cancel"_q),
	}));
}

void InstallFrom(not_null<Ui::GenericBox*> box, const QString &path) {
	if (path.isEmpty()) {
		return;
	}
	const auto prepared = Plugins::Instance().prepare(path);
	if (!prepared.ok) {
		box->getDelegate()->show(Ui::MakeInformBox(
			T(u"\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u043f\u0440\u043e\u0447\u0438\u0442\u0430\u0442\u044c \u043f\u043b\u0430\u0433\u0438\u043d: "_q,
				u"Cannot read plugin: "_q) + prepared.error));
		return;
	}
	ConfirmInstall(box, prepared);
}

void ConfirmDelete(
		not_null<Ui::GenericBox*> box,
		const Plugins::Info &info) {
	const auto id = info.manifest.id;
	const auto delegate = box->getDelegate();
	box->closeBox();
	delegate->show(Ui::MakeConfirmBox({
		.text = T(u"\u0423\u0434\u0430\u043b\u0438\u0442\u044c \u043f\u043b\u0430\u0433\u0438\u043d \u00ab"_q, u"Delete plugin \""_q)
			+ info.manifest.name
			+ T(u"\u00bb? \u0414\u0430\u043d\u043d\u044b\u0435 \u043f\u043b\u0430\u0433\u0438\u043d\u0430 \u0442\u043e\u0436\u0435 \u0431\u0443\u0434\u0443\u0442 \u0443\u0434\u0430\u043b\u0435\u043d\u044b."_q,
				u"\"? The plugin's data will be deleted too."_q),
		.confirmed = [=](Fn<void()> close) {
			Plugins::Instance().remove(id);
			close();
			delegate->show(Box(PluginsBox));
		},
		.cancelled = [=](Fn<void()> close) {
			close();
			delegate->show(Box(PluginsBox));
		},
		.confirmText = T(u"\u0423\u0434\u0430\u043b\u0438\u0442\u044c"_q, u"Delete"_q),
		.cancelText = T(u"\u041e\u0442\u043c\u0435\u043d\u0430"_q, u"Cancel"_q),
	}));
}

} // namespace

QString PluginsTitle() {
	return T(u"\u041f\u043b\u0430\u0433\u0438\u043d\u044b"_q, u"Plugins"_q);
}

void PluginsBox(not_null<Ui::GenericBox*> box) {
	box->setTitle(PluginsTitle());
	const auto layout = box->verticalLayout();

	const auto addLink = [&](const QString &text, Fn<void()> callback) {
		const auto link = layout->add(
			object_ptr<Ui::LinkButton>(box, text, st::defaultLinkButton),
			st::boxRowPadding);
		link->setClickedCallback(std::move(callback));
		return link;
	};
	const auto addLabel = [&](const QString &text) {
		layout->add(
			object_ptr<Ui::FlatLabel>(box, text, st::aboutLabel),
			st::boxRowPadding);
	};

	addLink(
		T(u"\u0423\u0441\u0442\u0430\u043d\u043e\u0432\u0438\u0442\u044c \u043f\u043b\u0430\u0433\u0438\u043d \u0438\u0437 \u0444\u0430\u0439\u043b\u0430 (.zip)\u2026"_q,
			u"Install plugin from file (.zip)\u2026"_q),
		[=] {
			InstallFrom(box, QFileDialog::getOpenFileName(
				nullptr,
				T(u"\u041f\u043b\u0430\u0433\u0438\u043d (.zip)"_q, u"Plugin (.zip)"_q),
				QString(),
				u"Plugins (*.zip)"_q));
		});
	addLink(
		T(u"\u0423\u0441\u0442\u0430\u043d\u043e\u0432\u0438\u0442\u044c \u043f\u043b\u0430\u0433\u0438\u043d \u0438\u0437 \u043f\u0430\u043f\u043a\u0438\u2026"_q,
			u"Install plugin from folder\u2026"_q),
		[=] {
			InstallFrom(box, QFileDialog::getExistingDirectory(
				nullptr,
				T(u"\u041f\u0430\u043f\u043a\u0430 \u043f\u043b\u0430\u0433\u0438\u043d\u0430"_q, u"Plugin folder"_q)));
		});
	addLink(FeaturesTitle() + u"\u2026"_q, [=] {
		const auto delegate = box->getDelegate();
		box->closeBox();
		delegate->show(Box(FeaturesBox));
	});
	Ui::AddSkip(layout);

	const auto plugins = Plugins::Instance().list();
	if (plugins.empty()) {
		addLabel(T(
			u"\u041f\u043b\u0430\u0433\u0438\u043d\u043e\u0432 \u043f\u043e\u043a\u0430 \u043d\u0435\u0442. \u041f\u043b\u0430\u0433\u0438\u043d \u2014 \u044d\u0442\u043e .zip \u0441 manifest.json \u0438 main.js. "
			u"\u041e\u043f\u0438\u0441\u0430\u043d\u0438\u0435: docs/PLUGINS.md \u0432 \u0440\u0435\u043f\u043e\u0437\u0438\u0442\u043e\u0440\u0438\u0438."_q,
			u"No plugins yet. A plugin is a .zip with manifest.json and "
			u"main.js. See docs/PLUGINS.md in the repository."_q));
	}
	for (const auto &info : plugins) {
		const auto id = info.manifest.id;
		auto title = info.manifest.name + u" \u00B7 "_q + info.manifest.version;
		if (!info.enabled) {
			title += u" \u00B7 "_q + T(u"\u0432\u044b\u043a\u043b\u044e\u0447\u0435\u043d"_q, u"disabled"_q);
		} else if (!info.error.isEmpty()) {
			title += u" \u00B7 "_q + T(u"\u043e\u0448\u0438\u0431\u043a\u0430"_q, u"error"_q);
		}
		addLabel(title);
		if (!info.error.isEmpty()) {
			addLabel(info.error.left(300));
		}
		for (const auto &item : info.menuItems) {
			const auto itemId = item.first;
			addLink(u"\u25B6 "_q + item.second, [=] {
				Plugins::Instance().runMenuItem(id, itemId);
			});
		}
		addLink(
			info.enabled
				? T(u"\u0412\u044b\u043a\u043b\u044e\u0447\u0438\u0442\u044c"_q, u"Disable"_q)
				: T(u"\u0412\u043a\u043b\u044e\u0447\u0438\u0442\u044c"_q, u"Enable"_q),
			[=] {
				Plugins::Instance().setEnabled(id, !info.enabled);
				ReopenBox(box);
			});
		addLink(T(u"\u0423\u0434\u0430\u043b\u0438\u0442\u044c"_q, u"Delete"_q), [=] {
			ConfirmDelete(box, info);
		});
		Ui::AddSkip(layout);
	}

	box->addButton(
		rpl::single(T(u"\u0417\u0430\u043a\u0440\u044b\u0442\u044c"_q, u"Close"_q)),
		[=] { box->closeBox(); });
}

} // namespace Kitsu
