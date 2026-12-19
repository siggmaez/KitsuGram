/*
KitsuGram: plugin system (desktop). New file, see docs/PLUGINS.md and docs/UPSTREAM.md.
Licensed under GPLv3 like Telegram Desktop.
*/
#include "kitsu/kitsu_plugins.h"

#include "kitsu_js.h"
#include "kitsu_runtime_js.h"

#include <QtCore/QCoreApplication>
#include <QtCore/QDir>
#include <QtCore/QDirIterator>
#include <QtCore/QFile>
#include <QtCore/QFileInfo>
#include <QtCore/QJsonArray>
#include <QtCore/QJsonDocument>
#include <QtCore/QLocale>
#include <QtCore/QProcess>
#include <QtCore/QRegularExpression>
#include <QtCore/QSaveFile>
#include <QtCore/QStandardPaths>
#include <QtCore/QUrl>
#include <QtCore/QUuid>
#include <QtNetwork/QNetworkAccessManager>
#include <QtNetwork/QNetworkReply>
#include <QtNetwork/QNetworkRequest>

#include <QtCore/QDebug>
#include <QtCore/QPointer>

#include <algorithm>
#include <cstdlib>
#include <cstring>

namespace Kitsu {
namespace {

constexpr auto kMemoryLimit = size_t(16 * 1024 * 1024);
constexpr auto kStackSize = size_t(512 * 1024);
constexpr auto kTimeoutMs = 2000;
constexpr auto kMaxConsecutiveErrors = 5;
constexpr auto kMaxFiles = 200;
constexpr auto kMaxFileBytes = qint64(2 * 1024 * 1024);
constexpr auto kMaxTotalBytes = qint64(5 * 1024 * 1024);
constexpr auto kStorageQuota = qint64(1024 * 1024);
constexpr auto kMaxResponseBytes = qint64(2 * 1024 * 1024);
constexpr auto kHttpTimeoutMs = 10000;

const auto kAllPermissions = QStringList{
	u"messages.read"_q,
	u"messages.send"_q,
	u"ui"_q,
	u"storage"_q,
	u"network"_q,
};

[[nodiscard]] char *CopyString(const QByteArray &value) {
	auto result = static_cast<char*>(std::malloc(value.size() + 1));
	if (!result) {
		return nullptr;
	}
	std::memcpy(result, value.constData(), value.size());
	result[value.size()] = 0;
	return result;
}

[[nodiscard]] char *HostError(const QString &text) {
	return CopyString("E:" + text.toUtf8());
}

[[nodiscard]] QString StringField(
		const QJsonObject &object,
		const QString &key,
		int max,
		bool required,
		QString *error) {
	const auto value = object.value(key);
	if (value.isUndefined() || value.isNull()) {
		if (required) {
			*error = u"missing field: "_q + key;
		}
		return QString();
	} else if (!value.isString()) {
		*error = key + u" must be a string"_q;
		return QString();
	}
	const auto result = value.toString();
	if (result.size() > max) {
		*error = key + u" is too long"_q;
		return QString();
	} else if (required && result.trimmed().isEmpty()) {
		*error = u"empty field: "_q + key;
		return QString();
	}
	return result;
}

[[nodiscard]] bool IsPrivateHost(const QString &host) {
	const auto lower = host.toLower();
	if (lower.isEmpty()
		|| lower == u"localhost"_q
		|| lower.endsWith(u".localhost"_q)
		|| lower.endsWith(u".local"_q)
		|| lower.endsWith(u".internal"_q)) {
		return true;
	}
	// IP literals: block loopback, private, link-local ranges.
	static const auto v4 = QRegularExpression(
		u"^(\\d+)\\.(\\d+)\\.(\\d+)\\.(\\d+)$"_q);
	const auto match = v4.match(lower);
	if (match.hasMatch()) {
		const auto a = match.captured(1).toInt();
		const auto b = match.captured(2).toInt();
		return (a == 0)
			|| (a == 10)
			|| (a == 127)
			|| (a == 169 && b == 254)
			|| (a == 172 && b >= 16 && b <= 31)
			|| (a == 192 && b == 168)
			|| (a >= 224);
	}
	return lower.contains(':'); // IPv6 literals are not allowed at all
}

} // namespace

bool IsRussian() {
	return QLocale::system().language() == QLocale::Russian;
}

QString DescribePermission(const QString &permission) {
	const auto ru = IsRussian();
	if (permission == u"messages.read"_q) {
		return ru
			? u"\u0447\u0438\u0442\u0430\u0442\u044c \u0432\u0445\u043e\u0434\u044f\u0449\u0438\u0435 \u0438 \u0438\u0441\u0445\u043e\u0434\u044f\u0449\u0438\u0435 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u044f"_q
			: u"read incoming and outgoing messages"_q;
	} else if (permission == u"messages.send"_q) {
		return ru
			? u"\u043e\u0442\u043f\u0440\u0430\u0432\u043b\u044f\u0442\u044c \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u044f \u043e\u0442 \u0432\u0430\u0448\u0435\u0433\u043e \u0438\u043c\u0435\u043d\u0438"_q
			: u"send messages on your behalf"_q;
	} else if (permission == u"ui"_q) {
		return ru
			? u"\u043f\u043e\u043a\u0430\u0437\u044b\u0432\u0430\u0442\u044c \u0443\u0432\u0435\u0434\u043e\u043c\u043b\u0435\u043d\u0438\u044f \u0438 \u043f\u0443\u043d\u043a\u0442\u044b \u043c\u0435\u043d\u044e"_q
			: u"show toasts and menu items"_q;
	} else if (permission == u"storage"_q) {
		return ru
			? u"\u0445\u0440\u0430\u043d\u0438\u0442\u044c \u0441\u0432\u043e\u0438 \u0434\u0430\u043d\u043d\u044b\u0435 (\u0434\u043e 1 \u041c\u0411)"_q
			: u"store its own data (up to 1 MB)"_q;
	} else if (permission == u"network"_q) {
		return ru
			? u"\u043e\u0431\u0440\u0430\u0449\u0430\u0442\u044c\u0441\u044f \u0432 \u0438\u043d\u0442\u0435\u0440\u043d\u0435\u0442 (\u0442\u043e\u043b\u044c\u043a\u043e HTTPS)"_q
			: u"access the internet (HTTPS only)"_q;
	}
	return permission;
}

ManifestResult ParseManifest(const QByteArray &json) {
	auto result = ManifestResult();
	auto parseError = QJsonParseError();
	const auto document = QJsonDocument::fromJson(json, &parseError);
	if (parseError.error != QJsonParseError::NoError || !document.isObject()) {
		result.error = u"manifest.json is not valid JSON"_q;
		return result;
	}
	const auto object = document.object();
	static const auto known = QStringList{
		u"id"_q, u"name"_q, u"version"_q, u"author"_q, u"description"_q,
		u"apiVersion"_q, u"permissions"_q, u"entry"_q, u"$schema"_q,
	};
	for (const auto &key : object.keys()) {
		if (!known.contains(key)) {
			result.error = u"unknown field: "_q + key;
			return result;
		}
	}
	auto error = QString();
	auto &m = result.manifest;
	m.id = StringField(object, u"id"_q, 100, true, &error);
	if (error.isEmpty()) {
		m.name = StringField(object, u"name"_q, 64, true, &error);
	}
	if (error.isEmpty()) {
		m.version = StringField(object, u"version"_q, 40, true, &error);
	}
	if (error.isEmpty()) {
		m.author = StringField(object, u"author"_q, 64, true, &error);
	}
	if (error.isEmpty()) {
		m.description = StringField(object, u"description"_q, 500, false, &error);
	}
	if (!error.isEmpty()) {
		result.error = error;
		return result;
	}
	static const auto idRe = QRegularExpression(
		u"^[a-z0-9]+(\\.[a-z0-9_-]+)+$"_q);
	static const auto versionRe = QRegularExpression(
		u"^\\d+\\.\\d+\\.\\d+(-[0-9A-Za-z.-]+)?$"_q);
	static const auto entryRe = QRegularExpression(
		u"^[A-Za-z0-9_./-]+\\.js$"_q);
	if (!idRe.match(m.id).hasMatch()) {
		result.error = u"invalid id (use reverse-dns like app.kitsugram.hello)"_q;
		return result;
	} else if (!versionRe.match(m.version).hasMatch()) {
		result.error = u"invalid version, expected x.y.z"_q;
		return result;
	}
	if (object.contains(u"apiVersion"_q)) {
		m.apiVersion = object.value(u"apiVersion"_q).toInt(-1);
		if (m.apiVersion < 1) {
			result.error = u"invalid apiVersion"_q;
			return result;
		}
	}
	const auto permissions = object.value(u"permissions"_q);
	if (!permissions.isArray()) {
		result.error = u"permissions must be an array"_q;
		return result;
	}
	for (const auto &value : permissions.toArray()) {
		const auto permission = value.toString();
		if (!value.isString() || !kAllPermissions.contains(permission)) {
			result.error = u"unknown permission: "_q + permission;
			return result;
		} else if (m.permissions.contains(permission)) {
			result.error = u"duplicate permission: "_q + permission;
			return result;
		}
		m.permissions.push_back(permission);
	}
	if (object.contains(u"entry"_q)) {
		m.entry = StringField(object, u"entry"_q, 100, true, &error);
		if (!error.isEmpty()) {
			result.error = error;
			return result;
		}
	}
	if (!entryRe.match(m.entry).hasMatch()
		|| m.entry.contains(u".."_q)
		|| m.entry.startsWith('/')) {
		result.error = u"invalid entry"_q;
		return result;
	}
	result.ok = true;
	return result;
}

// One sandbox (QuickJS context) per plugin. Everything runs on the main thread.
class Runtime final {
public:
	Runtime(const Manifest &manifest, Plugins *owner)
	: _manifest(manifest)
	, _owner(owner) {
	}

	~Runtime() {
		for (const auto &reply : _replies) {
			if (reply) {
				reply->abort();
				reply->deleteLater();
			}
		}
		if (_js) {
			kitsu_js_free(_js);
		}
	}

	[[nodiscard]] QString start(const QByteArray &mainJs) {
		_js = kitsu_js_new(kMemoryLimit, kStackSize, &Runtime::HostCallback, this);
		if (!_js) {
			return u"cannot create the JS engine"_q;
		}
		auto error = QString();
		if (!eval(
				QByteArray(
					reinterpret_cast<const char*>(kKitsuRuntimeJs),
					int(sizeof(kKitsuRuntimeJs) - 1)),
				"kitsu_runtime.js",
				&error)) {
			return error;
		}
		auto runtimeJson = QJsonObject();
		runtimeJson.insert(u"id"_q, _manifest.id);
		runtimeJson.insert(
			u"permissions"_q,
			QJsonArray::fromStringList(_manifest.permissions));
		if (!call(
				"__kitsu_init",
				QJsonDocument(runtimeJson).toJson(QJsonDocument::Compact),
				&error)) {
			return error;
		}
		if (!eval(mainJs, _manifest.entry.toUtf8().constData(), &error)) {
			return error;
		}
		return QString();
	}

	[[nodiscard]] bool broken() const {
		return _consecutiveErrors >= kMaxConsecutiveErrors;
	}

	[[nodiscard]] QString lastError() const {
		return _lastError;
	}

	[[nodiscard]] const std::vector<std::pair<int, QString>> &menu() const {
		return _menu;
	}

	[[nodiscard]] bool dispatch(const QJsonObject &event) {
		if (broken()) {
			return false;
		}
		auto error = QString();
		const auto ok = call(
			"__kitsu_dispatch",
			QJsonDocument(event).toJson(QJsonDocument::Compact),
			&error);
		if (ok) {
			_consecutiveErrors = 0;
		} else {
			_consecutiveErrors++;
			_lastError = error;
			log(u"error: "_q + error);
		}
		return ok;
	}

	void dispatchMessage(const QJsonObject &message) {
		if (!_manifest.has(u"messages.read"_q)) {
			return;
		}
		auto event = QJsonObject();
		event.insert(u"kind"_q, u"message"_q);
		event.insert(u"data"_q, message);
		(void)dispatch(event);
	}

	void runMenuItem(int id) {
		auto event = QJsonObject();
		event.insert(u"kind"_q, u"menu"_q);
		event.insert(u"id"_q, id);
		(void)dispatch(event);
	}

private:
	[[nodiscard]] bool eval(
			const QByteArray &code,
			const char *name,
			QString *error) {
		char *err = nullptr;
		char *result = kitsu_js_eval(_js, code.constData(), name, kTimeoutMs, &err);
		return finish(result, err, error);
	}

	[[nodiscard]] bool call(
			const char *function,
			const QByteArray &argument,
			QString *error) {
		char *err = nullptr;
		char *result = kitsu_js_call(
			_js,
			function,
			argument.constData(),
			kTimeoutMs,
			&err);
		return finish(result, err, error);
	}

	[[nodiscard]] static bool finish(char *result, char *err, QString *error) {
		if (result) {
			kitsu_free(result);
			if (err) {
				kitsu_free(err);
			}
			return true;
		}
		*error = err ? QString::fromUtf8(err) : u"unknown error"_q;
		if (err) {
			kitsu_free(err);
		}
		return false;
	}

	void log(const QString &text) {
		qWarning() << "[kitsu plugin" << _manifest.id << "]" << text;
	}

	[[nodiscard]] static char *HostCallback(
			void *user,
			const char *op,
			const char *argsJson) {
		return static_cast<Runtime*>(user)->onHost(
			QString::fromUtf8(op),
			QByteArray(argsJson ? argsJson : ""));
	}

	[[nodiscard]] char *onHost(const QString &op, const QByteArray &argsJson) {
		auto args = QJsonObject();
		if (!argsJson.isEmpty()) {
			const auto document = QJsonDocument::fromJson(argsJson);
			if (!document.isObject()) {
				return HostError(u"bad arguments"_q);
			}
			args = document.object();
		}
		const auto require = [&](const QString &permission) {
			return _manifest.has(permission);
		};
		const auto denied = [&](const QString &permission) {
			return HostError(u"permission denied: "_q + permission);
		};
		if (op == u"log"_q) {
			log(args.value(u"text"_q).toString().left(2000));
			return nullptr;
		} else if (op == u"sendMessage"_q) {
			if (!require(u"messages.send"_q)) {
				return denied(u"messages.send"_q);
			}
			const auto &hooks = _owner->_hooks;
			if (hooks.sendMessage) {
				hooks.sendMessage(
					qint64(args.value(u"chatId"_q).toDouble()),
					args.value(u"text"_q).toString().left(4096));
			}
			return nullptr;
		} else if (op == u"toast"_q) {
			if (!require(u"ui"_q)) {
				return denied(u"ui"_q);
			}
			const auto &hooks = _owner->_hooks;
			if (hooks.toast) {
				hooks.toast(args.value(u"text"_q).toString().left(500));
			}
			return nullptr;
		} else if (op == u"addMenuItem"_q || op == u"addMessageAction"_q) {
			if (!require(u"ui"_q)) {
				return denied(u"ui"_q);
			}
			if (op == u"addMenuItem"_q) {
				_menu.emplace_back(
					args.value(u"id"_q).toInt(),
					args.value(u"title"_q).toString().left(100));
			}
			return nullptr;
		} else if (op == u"storage.get"_q) {
			if (!require(u"storage"_q)) {
				return denied(u"storage"_q);
			}
			const auto data = loadStorage();
			const auto key = args.value(u"key"_q).toString();
			if (!data.contains(key)) {
				return CopyString("R:null");
			}
			return CopyString("R:" + QJsonDocument(
				QJsonArray{ data.value(key) }).toJson(
					QJsonDocument::Compact).mid(1).chopped(1));
		} else if (op == u"storage.set"_q) {
			if (!require(u"storage"_q)) {
				return denied(u"storage"_q);
			}
			auto data = loadStorage();
			data.insert(
				args.value(u"key"_q).toString(),
				args.value(u"value"_q).toString());
			auto size = qint64(0);
			for (auto i = data.begin(); i != data.end(); ++i) {
				size += i.key().size() + i.value().toString().size();
			}
			if (size > kStorageQuota) {
				return HostError(u"quota exceeded"_q);
			}
			if (!saveStorage(data)) {
				return HostError(u"cannot save"_q);
			}
			return nullptr;
		} else if (op == u"http.fetch"_q) {
			if (!require(u"network"_q)) {
				return denied(u"network"_q);
			}
			return startFetch(args);
		}
		return HostError(u"unknown host call: "_q + op);
	}

	[[nodiscard]] QJsonObject loadStorage() const {
		auto file = QFile(_owner->dataPath(_manifest.id));
		if (!file.open(QIODevice::ReadOnly)) {
			return QJsonObject();
		}
		return QJsonDocument::fromJson(file.readAll()).object();
	}

	[[nodiscard]] bool saveStorage(const QJsonObject &data) const {
		const auto path = _owner->dataPath(_manifest.id);
		QDir().mkpath(QFileInfo(path).absolutePath());
		auto file = QSaveFile(path);
		if (!file.open(QIODevice::WriteOnly)) {
			return false;
		}
		file.write(QJsonDocument(data).toJson(QJsonDocument::Compact));
		return file.commit();
	}

	[[nodiscard]] char *startFetch(const QJsonObject &args) {
		const auto url = QUrl(args.value(u"url"_q).toString());
		if (!url.isValid() || url.scheme().toLower() != u"https"_q) {
			return HostError(u"only https:// URLs are allowed"_q);
		} else if (IsPrivateHost(url.host())) {
			return HostError(u"this host is not allowed"_q);
		}
		const auto method = args.value(u"method"_q).toString().toUpper();
		if (method != u"GET"_q
			&& method != u"POST"_q
			&& method != u"PUT"_q
			&& method != u"DELETE"_q) {
			return HostError(u"unsupported method"_q);
		}
		const auto requestId = args.value(u"id"_q).toInt();
		static auto manager = new QNetworkAccessManager();
		auto request = QNetworkRequest(url);
		request.setTransferTimeout(kHttpTimeoutMs);
		request.setAttribute(
			QNetworkRequest::RedirectPolicyAttribute,
			int(QNetworkRequest::NoLessSafeRedirectPolicy));
		request.setHeader(
			QNetworkRequest::UserAgentHeader,
			QString(u"KitsuGram-Plugin/1"_q));
		const auto headers = args.value(u"headers"_q).toObject();
		for (auto i = headers.begin(); i != headers.end(); ++i) {
			const auto name = i.key().toLower();
			if (name == u"host"_q
				|| name == u"content-length"_q
				|| name == u"connection"_q
				|| name == u"transfer-encoding"_q
				|| name == u"upgrade"_q) {
				continue;
			}
			request.setRawHeader(
				i.key().toUtf8(),
				i.value().toVariant().toString().toUtf8());
		}
		const auto body = args.value(u"body"_q).isString()
			? args.value(u"body"_q).toString().toUtf8()
			: QByteArray();
		auto reply = (QNetworkReply*)nullptr;
		if (method == u"GET"_q) {
			reply = manager->get(request);
		} else if (method == u"POST"_q) {
			reply = manager->post(request, body);
		} else if (method == u"PUT"_q) {
			reply = manager->put(request, body);
		} else {
			reply = manager->deleteResource(request);
		}
		_replies.push_back(reply);
		const auto owner = _owner;
		const auto id = _manifest.id;
		QObject::connect(reply, &QNetworkReply::readyRead, reply, [=] {
			if (reply->bytesAvailable() > kMaxResponseBytes) {
				reply->abort();
			}
		});
		QObject::connect(reply, &QNetworkReply::finished, reply, [=] {
			const auto data = reply->read(kMaxResponseBytes + 1);
			const auto tooLarge = (data.size() > kMaxResponseBytes);
			const auto status = reply->attribute(
				QNetworkRequest::HttpStatusCodeAttribute).toInt();
			const auto failed = (status == 0) || tooLarge;
			const auto errorText = tooLarge
				? u"response too large"_q
				: reply->errorString();
			const auto text = QString::fromUtf8(data);
			reply->deleteLater();
			const auto it = owner->_running.constFind(id);
			if (it == owner->_running.constEnd()) {
				return;
			}
			(*it)->finishFetch(requestId, failed, errorText, status, text);
		});
		return nullptr;
	}

	void finishFetch(
			int requestId,
			bool failed,
			const QString &errorText,
			int status,
			const QString &body) {
		_replies.erase(
			std::remove_if(
				_replies.begin(),
				_replies.end(),
				[](const QPointer<QNetworkReply> &r) { return r.isNull(); }),
			_replies.end());
		auto event = QJsonObject();
		event.insert(u"kind"_q, u"fetch"_q);
		event.insert(u"id"_q, requestId);
		if (failed) {
			event.insert(u"error"_q, errorText);
		} else {
			auto data = QJsonObject();
			data.insert(u"status"_q, status);
			data.insert(u"headers"_q, QJsonObject());
			data.insert(u"body"_q, body);
			event.insert(u"data"_q, data);
		}
		(void)dispatch(event);
	}

	Manifest _manifest;
	Plugins *_owner = nullptr;
	KitsuJs *_js = nullptr;
	int _consecutiveErrors = 0;
	QString _lastError;
	std::vector<std::pair<int, QString>> _menu;
	std::vector<QPointer<QNetworkReply>> _replies;

};

Plugins &Plugins::Instance() {
	static auto instance = std::unique_ptr<Plugins>(new Plugins());
	return *instance;
}

QString Plugins::pluginsPath() const {
	return QStandardPaths::writableLocation(QStandardPaths::AppDataLocation)
		+ u"/kitsu/plugins"_q;
}

QString Plugins::dataPath(const QString &id) const {
	return QStandardPaths::writableLocation(QStandardPaths::AppDataLocation)
		+ u"/kitsu/plugin-data/"_q
		+ id
		+ u".json"_q;
}

void Plugins::setHooks(Hooks hooks) {
	_hooks = std::move(hooks);
}

void Plugins::start() {
	if (_started) {
		return;
	}
	_started = true;
	QDir().mkpath(pluginsPath());
	for (const auto &info : list()) {
		if (info.enabled) {
			startPlugin(info.manifest);
		}
	}
}

std::vector<Plugins::Info> Plugins::list() {
	auto result = std::vector<Info>();
	const auto root = QDir(pluginsPath());
	for (const auto &name : root.entryList(QDir::Dirs | QDir::NoDotAndDotDot)) {
		if (name.startsWith('.')) {
			continue;
		}
		auto file = QFile(root.filePath(name + u"/manifest.json"_q));
		if (!file.open(QIODevice::ReadOnly)) {
			continue;
		}
		const auto parsed = ParseManifest(file.readAll());
		if (!parsed.ok || parsed.manifest.id != name) {
			continue;
		}
		auto info = Info();
		info.manifest = parsed.manifest;
		info.enabled = !QFile::exists(root.filePath(name + u"/.disabled"_q));
		const auto running = _running.constFind(name);
		if (running != _running.constEnd()) {
			info.running = !(*running)->broken();
			info.menuItems = (*running)->menu();
			if ((*running)->broken()) {
				info.error = (*running)->lastError();
			}
		}
		const auto error = _errors.constFind(name);
		if (error != _errors.constEnd()) {
			info.error = *error;
		}
		result.push_back(std::move(info));
	}
	std::sort(result.begin(), result.end(), [](const Info &a, const Info &b) {
		return a.manifest.name.toLower() < b.manifest.name.toLower();
	});
	return result;
}

void Plugins::startPlugin(const Manifest &manifest) {
	stopPlugin(manifest.id);
	_errors.remove(manifest.id);
	auto file = QFile(
		pluginsPath() + '/' + manifest.id + '/' + manifest.entry);
	if (!file.open(QIODevice::ReadOnly)) {
		_errors.insert(manifest.id, u"cannot read "_q + manifest.entry);
		return;
	}
	const auto code = file.readAll();
	auto runtime = std::make_unique<Runtime>(manifest, this);
	const auto error = runtime->start(code);
	if (!error.isEmpty()) {
		_errors.insert(manifest.id, error);
		return;
	}
	_running.insert(manifest.id, runtime.release());
}

void Plugins::stopPlugin(const QString &id) {
	delete _running.take(id);
}

namespace {

[[nodiscard]] bool CopyTree(
		const QString &from,
		const QString &to,
		int *files,
		qint64 *bytes,
		QString *error) {
	QDir().mkpath(to);
	const auto source = QDir(from);
	const auto entries = source.entryInfoList(
		QDir::Files | QDir::Dirs | QDir::NoDotAndDotDot | QDir::Hidden);
	for (const auto &entry : entries) {
		if (entry.isSymLink()
			|| entry.fileName() == u".disabled"_q
			|| entry.fileName() == u"__MACOSX"_q) {
			continue;
		}
		const auto target = to + '/' + entry.fileName();
		if (entry.isDir()) {
			if (!CopyTree(entry.absoluteFilePath(), target, files, bytes, error)) {
				return false;
			}
			continue;
		}
		++*files;
		*bytes += entry.size();
		if (*files > kMaxFiles) {
			*error = u"too many files in the plugin"_q;
			return false;
		} else if (entry.size() > kMaxFileBytes || *bytes > kMaxTotalBytes) {
			*error = u"the plugin is too large"_q;
			return false;
		} else if (!QFile::copy(entry.absoluteFilePath(), target)) {
			*error = u"cannot copy "_q + entry.fileName();
			return false;
		}
	}
	return true;
}

[[nodiscard]] QString FindRoot(const QString &directory) {
	if (QFile::exists(directory + u"/manifest.json"_q)) {
		return directory;
	}
	const auto subdirs = QDir(directory).entryList(
		QDir::Dirs | QDir::NoDotAndDotDot);
	auto candidates = QStringList();
	for (const auto &name : subdirs) {
		if (name != u"__MACOSX"_q) {
			candidates.push_back(name);
		}
	}
	if (candidates.size() == 1
		&& QFile::exists(
			directory + '/' + candidates[0] + u"/manifest.json"_q)) {
		return directory + '/' + candidates[0];
	}
	return QString();
}

} // namespace

Prepared Plugins::prepare(const QString &path) {
	auto result = Prepared();
	const auto temp = QStandardPaths::writableLocation(QStandardPaths::AppDataLocation)
		+ u"/kitsu/tmp-"_q
		+ QUuid::createUuid().toString(QUuid::Id128);
	QDir(temp).removeRecursively();
	QDir().mkpath(temp);
	auto source = QString();
	const auto info = QFileInfo(path);
	if (info.isDir()) {
		source = info.absoluteFilePath();
	} else if (info.isFile()) {
		// Windows 10+ ships bsdtar, which reads .zip and refuses paths outside of the target.
		const auto extracted = temp + u"/unzipped"_q;
		QDir().mkpath(extracted);
		auto process = QProcess();
		process.start(
			u"tar"_q,
			{ u"-xf"_q, QDir::toNativeSeparators(info.absoluteFilePath()),
				u"-C"_q, QDir::toNativeSeparators(extracted) });
		if (!process.waitForFinished(30000) || process.exitCode() != 0) {
			process.kill();
			QDir(temp).removeRecursively();
			result.error = u"cannot read the .zip file"_q;
			return result;
		}
		source = extracted;
	} else {
		QDir(temp).removeRecursively();
		result.error = u"file not found"_q;
		return result;
	}
	const auto root = FindRoot(source);
	if (root.isEmpty()) {
		QDir(temp).removeRecursively();
		result.error = u"manifest.json not found"_q;
		return result;
	}
	auto files = 0;
	auto bytes = qint64(0);
	auto error = QString();
	const auto clean = temp + u"/plugin"_q;
	if (!CopyTree(root, clean, &files, &bytes, &error)) {
		QDir(temp).removeRecursively();
		result.error = error;
		return result;
	}
	auto manifestFile = QFile(clean + u"/manifest.json"_q);
	if (!manifestFile.open(QIODevice::ReadOnly)) {
		QDir(temp).removeRecursively();
		result.error = u"manifest.json not found"_q;
		return result;
	}
	const auto parsed = ParseManifest(manifestFile.readAll());
	manifestFile.close();
	if (!parsed.ok) {
		QDir(temp).removeRecursively();
		result.error = parsed.error;
		return result;
	}
	const auto entryPath = QFileInfo(clean + '/' + parsed.manifest.entry);
	if (!entryPath.isFile()
		|| !entryPath.canonicalFilePath().startsWith(
			QFileInfo(clean).canonicalFilePath() + '/')) {
		QDir(temp).removeRecursively();
		result.error = u"entry file not found: "_q + parsed.manifest.entry;
		return result;
	}
	result.ok = true;
	result.manifest = parsed.manifest;
	result.directory = temp;
	return result;
}

void Plugins::discard(const Prepared &prepared) {
	if (!prepared.directory.isEmpty()) {
		QDir(prepared.directory).removeRecursively();
	}
}

QString Plugins::install(const Prepared &prepared) {
	if (!prepared.ok) {
		return prepared.error;
	}
	const auto id = prepared.manifest.id;
	stopPlugin(id);
	const auto target = pluginsPath() + '/' + id;
	QDir().mkpath(pluginsPath());
	QDir(target).removeRecursively();
	if (!QDir().rename(prepared.directory + u"/plugin"_q, target)) {
		discard(prepared);
		return u"cannot install the plugin"_q;
	}
	discard(prepared);
	startPlugin(prepared.manifest);
	return QString();
}

void Plugins::setEnabled(const QString &id, bool enabled) {
	const auto marker = pluginsPath() + '/' + id + u"/.disabled"_q;
	if (enabled) {
		QFile::remove(marker);
		for (const auto &info : list()) {
			if (info.manifest.id == id) {
				startPlugin(info.manifest);
			}
		}
	} else {
		auto file = QFile(marker);
		if (file.open(QIODevice::WriteOnly)) {
			file.close();
		}
		stopPlugin(id);
	}
}

void Plugins::remove(const QString &id) {
	stopPlugin(id);
	_errors.remove(id);
	QDir(pluginsPath() + '/' + id).removeRecursively();
	QFile::remove(dataPath(id));
}

void Plugins::runMenuItem(const QString &id, int itemId) {
	const auto it = _running.constFind(id);
	if (it != _running.constEnd()) {
		(*it)->runMenuItem(itemId);
	}
}

void Plugins::dispatchMessage(const QJsonObject &message) {
	for (const auto runtime : std::as_const(_running)) {
		runtime->dispatchMessage(message);
	}
}

} // namespace Kitsu
