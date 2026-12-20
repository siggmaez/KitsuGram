/*
KitsuGram: update from a .tgpcpatch file. New file, see docs/PATCHES.md.
Licensed under GPLv3 like Telegram Desktop.
*/
#include "kitsu/kitsu_update.h"

#include "kitsu/kitsu_plugins.h"
#include "core/application.h"
#include "window/window_controller.h"

#include <QtCore/QCoreApplication>
#include <QtCore/QCryptographicHash>
#include <QtCore/QDir>
#include <QtCore/QFile>
#include <QtCore/QFileInfo>
#include <QtCore/QProcess>
#include <QtCore/QStandardPaths>
#include <QtCore/QTextStream>
#include <QtWidgets/QFileDialog>

#include <openssl/evp.h>
#include <openssl/x509.h>
#include <zlib.h>

#include <algorithm>
#include <cstring>
#include <thread>
#include <vector>

namespace Kitsu {
namespace {

// KitsuGram release key (ECDSA P-256, X.509 SubjectPublicKeyInfo). Patches signed with another key are rejected.
constexpr auto kPublicKeyBase64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAwYvtCwAXtTUAmrLOBM6fgr/d5zbh2T6Wa6VQg2dD3yxtEiQFvk/gdofEcgdwvZ3643dQoPg487pr76B3JsqfQ==";

[[nodiscard]] QString T(const QString &ru, const QString &en) {
	return IsRussian() ? ru : en;
}

struct Failure {
	QString text;
};

[[nodiscard]] quint64 ReadLE(QFile &file, int bytes) {
	auto buf = QByteArray(bytes, 0);
	if (file.read(buf.data(), bytes) != bytes) {
		throw Failure{ u"not a KitsuGram patch"_q };
	}
	auto result = quint64(0);
	for (auto i = 0; i != bytes; ++i) {
		result |= quint64(quint8(buf[i])) << (8 * i);
	}
	return result;
}

[[nodiscard]] QByteArray ReadBytes(QFile &file, qint64 size) {
	auto result = file.read(size);
	if (result.size() != size) {
		throw Failure{ u"not a KitsuGram patch"_q };
	}
	return result;
}

class InflateReader {
public:
	explicit InflateReader(QFile &file)
	: _file(file) {
		std::memset(&_z, 0, sizeof(_z));
		_ok = (inflateInit(&_z) == Z_OK);
		_in.resize(1 << 16);
		_out.resize(1 << 16);
	}
	~InflateReader() {
		if (_ok) {
			inflateEnd(&_z);
		}
	}
	void read(char *dst, qint64 size) {
		while (size > 0) {
			if (_pos == _len && !fill()) {
				throw Failure{ u"corrupt patch (data)"_q };
			}
			const auto n = std::min<qint64>(size, _len - _pos);
			std::memcpy(dst, _out.data() + _pos, size_t(n));
			dst += n;
			_pos += n;
			size -= n;
		}
	}
	[[nodiscard]] quint64 readLE(int bytes) {
		char buf[8] = {};
		read(buf, bytes);
		auto result = quint64(0);
		for (auto i = 0; i != bytes; ++i) {
			result |= quint64(quint8(buf[i])) << (8 * i);
		}
		return result;
	}

private:
	bool fill() {
		_pos = _len = 0;
		while (_len == 0) {
			if (_z.avail_in == 0) {
				const auto got = _file.read(_in.data(), qint64(_in.size()));
				if (got <= 0) {
					return false;
				}
				_z.next_in = reinterpret_cast<Bytef*>(_in.data());
				_z.avail_in = uInt(got);
			}
			_z.next_out = reinterpret_cast<Bytef*>(_out.data());
			_z.avail_out = uInt(_out.size());
			const auto r = inflate(&_z, Z_NO_FLUSH);
			if (r != Z_OK && r != Z_STREAM_END) {
				return false;
			}
			_len = qint64(_out.size()) - qint64(_z.avail_out);
			if (r == Z_STREAM_END && _len == 0) {
				return false;
			}
		}
		return true;
	}

	QFile &_file;
	z_stream _z;
	bool _ok = false;
	std::vector<char> _in, _out;
	qint64 _pos = 0, _len = 0;

};

[[nodiscard]] bool VerifySignature(
		const QByteArray &signature,
		const QByteArray &newSha,
		int platform) {
	const auto der = QByteArray::fromBase64(QByteArray(kPublicKeyBase64));
	auto data = reinterpret_cast<const unsigned char*>(der.constData());
	const auto key = d2i_PUBKEY(nullptr, &data, long(der.size()));
	if (!key) {
		return false;
	}
	auto message = QByteArray("KGPATCH1");
	message.append(char(platform));
	message.append(newSha);
	const auto ctx = EVP_MD_CTX_new();
	auto ok = false;
	if (ctx
		&& EVP_DigestVerifyInit(ctx, nullptr, EVP_sha256(), nullptr, key) == 1
		&& EVP_DigestVerify(
			ctx,
			reinterpret_cast<const unsigned char*>(signature.constData()),
			size_t(signature.size()),
			reinterpret_cast<const unsigned char*>(message.constData()),
			size_t(message.size())) == 1) {
		ok = true;
	}
	if (ctx) {
		EVP_MD_CTX_free(ctx);
	}
	EVP_PKEY_free(key);
	return ok;
}

[[nodiscard]] QByteArray Sha256(const QString &path) {
	auto file = QFile(path);
	if (!file.open(QIODevice::ReadOnly)) {
		throw Failure{ u"cannot read "_q + path };
	}
	auto hash = QCryptographicHash(QCryptographicHash::Sha256);
	if (!hash.addData(&file)) {
		throw Failure{ u"cannot read "_q + path };
	}
	return hash.result();
}

// Returns "from -> to" on success and the path of the new exe in `newPath`.
QString ApplyPatch(const QString &patchPath, const QString &exePath, QString *newPath) {
	auto patch = QFile(patchPath);
	if (!patch.open(QIODevice::ReadOnly)) {
		throw Failure{ u"cannot open the patch"_q };
	}
	if (ReadBytes(patch, 8) != "KGPATCH1") {
		throw Failure{ u"not a KitsuGram patch"_q };
	}
	const auto platform = int(ReadLE(patch, 1));
	if (platform != 2) {
		throw Failure{ u"the patch is for another platform"_q };
	}
	const auto from = QString::fromUtf8(ReadBytes(patch, qint64(ReadLE(patch, 2))));
	const auto to = QString::fromUtf8(ReadBytes(patch, qint64(ReadLE(patch, 2))));
	const auto oldSha = ReadBytes(patch, 32);
	const auto newSha = ReadBytes(patch, 32);
	const auto oldSize = qint64(ReadLE(patch, 8));
	const auto newSize = qint64(ReadLE(patch, 8));
	const auto signature = ReadBytes(patch, qint64(ReadLE(patch, 2)));

	if (!VerifySignature(signature, newSha, platform)) {
		throw Failure{ u"bad signature: the patch is not from the KitsuGram release key"_q };
	}
	if (QFileInfo(exePath).size() != oldSize || Sha256(exePath) != oldSha) {
		throw Failure{ u"the patch is not for the installed version ("_q + from + u" -> "_q + to + u")"_q };
	}

	*newPath = QFileInfo(exePath).absolutePath() + u"/KitsuGram.update.exe"_q;
	auto out = QFile(*newPath);
	if (!out.open(QIODevice::WriteOnly | QIODevice::Truncate)) {
		throw Failure{ u"cannot write "_q + *newPath + u" (is the folder writable?)"_q };
	}
	auto old = QFile(exePath);
	if (!old.open(QIODevice::ReadOnly)) {
		throw Failure{ u"cannot read the installed exe"_q };
	}
	auto hash = QCryptographicHash(QCryptographicHash::Sha256);
	auto written = qint64(0);
	auto ok = false;
	try {
		auto ops = InflateReader(patch);
		auto buffer = std::vector<char>(1 << 16);
		while (true) {
			const auto type = int(ops.readLE(1));
			if (type == 0) {
				break;
			} else if (type == 1) {
				const auto offset = qint64(ops.readLE(8));
				auto left = qint64(ops.readLE(4));
				if (offset < 0 || offset + left > oldSize || written + left > newSize) {
					throw Failure{ u"corrupt patch (copy)"_q };
				}
				old.seek(offset);
				written += left;
				while (left > 0) {
					const auto n = old.read(
						buffer.data(),
						std::min<qint64>(qint64(buffer.size()), left));
					if (n <= 0) {
						throw Failure{ u"corrupt patch (short read)"_q };
					}
					out.write(buffer.data(), n);
					hash.addData(QByteArrayView(buffer.data(), n));
					left -= n;
				}
			} else if (type == 2) {
				auto left = qint64(ops.readLE(4));
				if (written + left > newSize) {
					throw Failure{ u"corrupt patch (insert)"_q };
				}
				written += left;
				while (left > 0) {
					const auto n = std::min<qint64>(qint64(buffer.size()), left);
					ops.read(buffer.data(), n);
					out.write(buffer.data(), n);
					hash.addData(QByteArrayView(buffer.data(), n));
					left -= n;
				}
			} else {
				throw Failure{ u"corrupt patch (operation)"_q };
			}
		}
		ok = (written == newSize) && (hash.result() == newSha);
		if (!ok) {
			throw Failure{ u"the result does not match the expected checksum"_q };
		}
	} catch (...) {
		out.close();
		QFile::remove(*newPath);
		throw;
	}
	out.close();
	return from + u" -> "_q + to;
}

void ShowToast(const QString &text) {
	if (const auto window = Core::App().activeWindow()) {
		window->showToast(text);
	}
}

void Restart(const QString &exePath, const QString &newPath) {
	const auto script = QStandardPaths::writableLocation(QStandardPaths::TempLocation)
		+ u"/kitsugram-update.cmd"_q;
	auto file = QFile(script);
	if (file.open(QIODevice::WriteOnly | QIODevice::Truncate | QIODevice::Text)) {
		auto out = QTextStream(&file);
		const auto exe = QDir::toNativeSeparators(exePath);
		const auto fresh = QDir::toNativeSeparators(newPath);
		out << "@echo off\r\n"
			<< "timeout /t 3 /nobreak >nul\r\n"
			<< "move /y \"" << exe << "\" \"" << exe << ".old\" >nul\r\n"
			<< "move /y \"" << fresh << "\" \"" << exe << "\" >nul\r\n"
			<< "start \"\" \"" << exe << "\"\r\n";
		file.close();
		QProcess::startDetached(
			u"cmd.exe"_q,
			{ u"/c"_q, QDir::toNativeSeparators(script) });
		Core::Quit();
	}
}

} // namespace

void UpdateFromPatchDialog() {
	const auto patch = QFileDialog::getOpenFileName(
		nullptr,
		T(u"\u041f\u0430\u0442\u0447 KitsuGram"_q, u"KitsuGram patch"_q),
		QString(),
		u"KitsuGram patch (*.tgpcpatch)"_q);
	if (patch.isEmpty()) {
		return;
	}
	ShowToast(T(u"\u041f\u0440\u0438\u043c\u0435\u043d\u044f\u044e \u043f\u0430\u0442\u0447\u2026"_q, u"Applying the patch\u2026"_q));
	const auto exe = QCoreApplication::applicationFilePath();
	std::thread([=] {
		auto message = QString();
		auto newPath = QString();
		auto success = false;
		try {
			message = ApplyPatch(patch, exe, &newPath);
			success = true;
		} catch (const Failure &failure) {
			message = failure.text;
		} catch (...) {
			message = u"unknown error"_q;
		}
		QMetaObject::invokeMethod(qApp, [=] {
			if (success) {
				ShowToast(T(u"\u041f\u0430\u0442\u0447 \u043f\u0440\u0438\u043c\u0435\u043d\u0451\u043d: "_q, u"Patch applied: "_q) + message);
				Restart(exe, newPath);
			} else {
				ShowToast(T(u"\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u043f\u0440\u0438\u043c\u0435\u043d\u0438\u0442\u044c \u043f\u0430\u0442\u0447: "_q, u"Cannot apply the patch: "_q) + message);
			}
		}, Qt::QueuedConnection);
	}).detach();
}

} // namespace Kitsu
