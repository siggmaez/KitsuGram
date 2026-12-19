/*
KitsuGram: plugin system (desktop). New file, see docs/PLUGINS.md and docs/UPSTREAM.md.
Same engine, runtime and API as on Android (plugins-api/); licensed under GPLv3 like Telegram Desktop.
*/
#pragma once

#include "base/basic_types.h"

#include <QtCore/QByteArray>
#include <QtCore/QHash>
#include <QtCore/QJsonObject>
#include <QtCore/QObject>
#include <QtCore/QString>
#include <QtCore/QStringList>

#include <functional>
#include <memory>
#include <vector>

namespace Kitsu {

struct Manifest {
	QString id;
	QString name;
	QString version;
	QString author;
	QString description;
	QString entry = u"main.js"_q;
	int apiVersion = 1;
	QStringList permissions;

	[[nodiscard]] bool has(const QString &permission) const {
		return permissions.contains(permission);
	}
};

struct ManifestResult {
	bool ok = false;
	QString error;
	Manifest manifest;
};

[[nodiscard]] ManifestResult ParseManifest(const QByteArray &json);

// Human readable (en/ru) explanation of a permission, for the install confirmation.
[[nodiscard]] QString DescribePermission(const QString &permission);
[[nodiscard]] bool IsRussian();

// A plugin that was read and validated, but not installed yet.
struct Prepared {
	bool ok = false;
	QString error;
	Manifest manifest;
	QString directory; // temporary directory with the plugin files
};

struct Hooks {
	std::function<void(const QString &text)> toast;
	std::function<void(qint64 chatId, const QString &text)> sendMessage;
};

class Runtime;

class Plugins final : public QObject {
public:
	struct Info {
		Manifest manifest;
		bool enabled = false;
		bool running = false;
		QString error;
		std::vector<std::pair<int, QString>> menuItems;
	};

	[[nodiscard]] static Plugins &Instance();

	// Loads all enabled plugins. Never throws, a broken plugin only disables itself.
	void start();
	void setHooks(Hooks hooks);

	[[nodiscard]] std::vector<Info> list();

	// Reads a .zip file or a folder (with manifest.json inside, directly or in one top-level folder).
	[[nodiscard]] Prepared prepare(const QString &path);
	void discard(const Prepared &prepared);
	[[nodiscard]] QString install(const Prepared &prepared); // returns an error or an empty string

	void setEnabled(const QString &id, bool enabled);
	void remove(const QString &id);
	void runMenuItem(const QString &id, int itemId);

	// Events from the app. `message` is {id, chatId, senderId, text, outgoing, date}.
	void dispatchMessage(const QJsonObject &message);

	[[nodiscard]] QString pluginsPath() const;

private:
	friend class Runtime;

	Plugins() = default;

	void startPlugin(const Manifest &manifest);
	void stopPlugin(const QString &id);
	[[nodiscard]] QString dataPath(const QString &id) const;

	Hooks _hooks;
	QHash<QString, Runtime*> _running;
	QHash<QString, QString> _errors;
	bool _started = false;

};

} // namespace Kitsu
