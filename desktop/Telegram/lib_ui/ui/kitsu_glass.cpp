/*
KitsuGram: "liquid glass" background for dialogs (box layers). New file.
Licensed under GPLv3 like Telegram Desktop.
*/
#include "ui/kitsu_glass.h"

#include <QtCore/QMetaObject>
#include <QtCore/QPointer>
#include <QtGui/QPainterPath>
#include <QtGui/QPixmap>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <vector>

namespace Ui::KitsuGlass {
namespace {

std::atomic<bool> GlassEnabled = false;

struct Vec3 { float x, y, z; };

inline float Clamp(float v, float lo, float hi) {
	return v < lo ? lo : (v > hi ? hi : v);
}

// One box-blur pass over rows (horizontal) of a premultiplied ARGB32 image.
void BlurPass(QImage &img, int radius, bool horizontal) {
	if (radius < 1) {
		return;
	}
	const auto w = img.width();
	const auto h = img.height();
	const auto lines = horizontal ? h : w;
	const auto length = horizontal ? w : h;
	std::vector<unsigned> src(length * 4), dst(length * 4);
	for (auto line = 0; line != lines; ++line) {
		for (auto i = 0; i != length; ++i) {
			const auto x = horizontal ? i : line;
			const auto y = horizontal ? line : i;
			const auto px = reinterpret_cast<const QRgb*>(img.constScanLine(y))[x];
			src[i * 4 + 0] = qRed(px);
			src[i * 4 + 1] = qGreen(px);
			src[i * 4 + 2] = qBlue(px);
			src[i * 4 + 3] = qAlpha(px);
		}
		unsigned sum[4] = { 0, 0, 0, 0 };
		const auto at = [&](int i) { return std::clamp(i, 0, length - 1); };
		for (auto k = -radius; k <= radius; ++k) {
			for (auto c = 0; c != 4; ++c) {
				sum[c] += src[at(k) * 4 + c];
			}
		}
		const auto count = unsigned(2 * radius + 1);
		for (auto i = 0; i != length; ++i) {
			for (auto c = 0; c != 4; ++c) {
				dst[i * 4 + c] = sum[c] / count;
				sum[c] += src[at(i + radius + 1) * 4 + c];
				sum[c] -= src[at(i - radius) * 4 + c];
			}
			const auto x = horizontal ? i : line;
			const auto y = horizontal ? line : i;
			reinterpret_cast<QRgb*>(img.scanLine(y))[x] = qRgba(
				dst[i * 4 + 0], dst[i * 4 + 1], dst[i * 4 + 2], dst[i * 4 + 3]);
		}
	}
}

struct Sampler {
	const QImage &img;
	// bilinear sample, returns 0..255 floats
	void get(float fx, float fy, float *out) const {
		const auto w = img.width();
		const auto h = img.height();
		fx = Clamp(fx - 0.5f, 0.f, float(w - 1));
		fy = Clamp(fy - 0.5f, 0.f, float(h - 1));
		const auto x0 = int(fx), y0 = int(fy);
		const auto x1 = std::min(x0 + 1, w - 1), y1 = std::min(y0 + 1, h - 1);
		const auto tx = fx - x0, ty = fy - y0;
		const auto p00 = reinterpret_cast<const QRgb*>(img.constScanLine(y0))[x0];
		const auto p10 = reinterpret_cast<const QRgb*>(img.constScanLine(y0))[x1];
		const auto p01 = reinterpret_cast<const QRgb*>(img.constScanLine(y1))[x0];
		const auto p11 = reinterpret_cast<const QRgb*>(img.constScanLine(y1))[x1];
		const auto mix = [&](int a, int b, int c, int d) {
			const auto top = a + (b - a) * tx;
			const auto bottom = c + (d - c) * tx;
			return top + (bottom - top) * ty;
		};
		out[0] = mix(qRed(p00), qRed(p10), qRed(p01), qRed(p11));
		out[1] = mix(qGreen(p00), qGreen(p10), qGreen(p01), qGreen(p11));
		out[2] = mix(qBlue(p00), qBlue(p10), qBlue(p01), qBlue(p11));
	}
};

} // namespace

void SetEnabled(bool enabled) {
	GlassEnabled = enabled;
}

bool Enabled() {
	return GlassEnabled.load();
}

QImage Render(
		const QImage &backdropIn,
		int margin,
		QSize size,
		const Params &params) {
	auto result = QImage(size, QImage::Format_ARGB32_Premultiplied);
	result.fill(Qt::transparent);
	if (backdropIn.isNull() || size.isEmpty()) {
		return result;
	}
	auto backdrop = backdropIn.convertToFormat(QImage::Format_ARGB32_Premultiplied);

	// 1. blur
	const auto blurRadius = int(std::lround(params.blur * 18.f));
	for (auto pass = 0; pass != 3; ++pass) {
		BlurPass(backdrop, blurRadius / 2 + (blurRadius > 0 ? 1 : 0), true);
		BlurPass(backdrop, blurRadius / 2 + (blurRadius > 0 ? 1 : 0), false);
	}
	const auto sampler = Sampler{ backdrop };

	const auto W = float(size.width());
	const auto H = float(size.height());
	const auto R = Clamp(params.cornerRadius, 0.f, std::min(W, H) / 2.f);
	const auto Z = std::max(4.f, params.zRadius);
	const auto halfX = W / 2.f, halfY = H / 2.f;

	// light direction (from the top-left, towards the viewer)
	const auto lx = -0.45f, ly = -0.65f, lz = 0.62f;
	const auto ll = std::sqrt(lx * lx + ly * ly + lz * lz);
	const Vec3 L = { lx / ll, ly / ll, lz / ll };
	Vec3 Hv = { L.x, L.y, L.z + 1.f };
	const auto hl = std::sqrt(Hv.x * Hv.x + Hv.y * Hv.y + Hv.z * Hv.z);
	Hv = { Hv.x / hl, Hv.y / hl, Hv.z / hl };

	for (auto y = 0; y != size.height(); ++y) {
		auto line = reinterpret_cast<QRgb*>(result.scanLine(y));
		for (auto x = 0; x != size.width(); ++x) {
			const auto px = x + 0.5f - halfX;
			const auto py = y + 0.5f - halfY;
			const auto qx = std::abs(px) - (halfX - R);
			const auto qy = std::abs(py) - (halfY - R);
			const auto ox = std::max(qx, 0.f), oy = std::max(qy, 0.f);
			const auto outside = std::sqrt(ox * ox + oy * oy);
			const auto sdf = outside + std::min(std::max(qx, qy), 0.f) - R;
			const auto coverage = Clamp(0.5f - sdf, 0.f, 1.f);
			if (coverage <= 0.f) {
				continue;
			}
			// outward normal
			float nx, ny;
			if (outside > 0.0001f) {
				nx = (px < 0 ? -ox : ox) / outside;
				ny = (py < 0 ? -oy : oy) / outside;
			} else if (qx > qy) {
				nx = px < 0 ? -1.f : 1.f;
				ny = 0.f;
			} else {
				nx = 0.f;
				ny = py < 0 ? -1.f : 1.f;
			}
			const auto depth = std::max(0.f, -sdf);       // distance from the edge, inside
			const auto t = Clamp(depth / Z, 0.f, 1.f);
			const auto k = 1.f - t;
			const auto bend = params.refraction * Z * k * k; // pixels

			float color[3];
			const float scale[3] = {
				1.f + params.chromatic * 3.f,
				1.f,
				1.f - params.chromatic * 3.f,
			};
			for (auto c = 0; c != 3; ++c) {
				float rgb[3];
				sampler.get(
					x + margin + 0.5f + nx * bend * scale[c],
					y + margin + 0.5f + ny * bend * scale[c],
					rgb);
				color[c] = rgb[c];
			}

			// cool tint
			const float tintColor[3] = { 214.f, 232.f, 255.f };
			for (auto c = 0; c != 3; ++c) {
				color[c] += (tintColor[c] - color[c]) * params.tint * 0.5f;
			}

			// rim light + fresnel
			const auto rim = params.edge * k * k * k
				+ params.fresnel * 0.30f * k * k * k * k;
			// specular (Blinn-Phong on a bevel normal)
			const auto bz = 0.25f + 0.75f * t;
			auto bnx = nx * k, bny = ny * k;
			const auto bl = std::sqrt(bnx * bnx + bny * bny + bz * bz);
			bnx /= bl; bny /= bl;
			const auto bnz = bz / bl;
			const auto ndh = std::max(0.f, bnx * Hv.x + bny * Hv.y + bnz * Hv.z);
			const auto spec = params.specular * std::pow(ndh, 28.f) * (0.35f + 0.65f * k);

			const auto glow = Clamp(rim + spec, 0.f, 1.f) * 255.f;
			for (auto c = 0; c != 3; ++c) {
				color[c] = Clamp(color[c] + (255.f - color[c]) * (glow / 255.f), 0.f, 255.f);
			}
			const auto a = int(coverage * 255.f + 0.5f);
			line[x] = qRgba(
				int(color[0] * coverage + 0.5f),
				int(color[1] * coverage + 0.5f),
				int(color[2] * coverage + 0.5f),
				a);
		}
	}
	return result;
}

namespace {

constexpr auto kMargin = 48;

QImage CaptureBackdrop(QWidget *box, int marginLogical) {
	const auto stack = box->parentWidget();
	const auto root = stack ? stack->parentWidget() : nullptr;
	if (!root) {
		return QImage();
	}
	const auto ratio = box->devicePixelRatioF();
	const auto rootSize = (QSizeF(root->size()) * ratio).toSize();
	auto pixmap = QPixmap(rootSize);
	pixmap.setDevicePixelRatio(ratio);
	pixmap.fill(Qt::white);
	{
		auto painter = QPainter(&pixmap);
		const auto children = root->children();
		for (const auto child : children) {
			const auto widget = qobject_cast<QWidget*>(child);
			if (!widget || widget == stack || !widget->isVisible()) {
				continue;
			}
			widget->render(
				&painter,
				widget->pos(),
				QRegion(),
				QWidget::DrawChildren);
		}
	}
	const auto topLeft = box->mapTo(root, QPoint(0, 0));
	const auto logical = QRect(topLeft, box->size()).adjusted(
		-marginLogical,
		-marginLogical,
		marginLogical,
		marginLogical);
	const auto device = QRect(
		(QPointF(logical.topLeft()) * ratio).toPoint(),
		(QSizeF(logical.size()) * ratio).toSize());
	return pixmap.toImage().copy(device).convertToFormat(
		QImage::Format_ARGB32_Premultiplied);
}

} // namespace

bool PaintBackdrop(
		not_null<QWidget*> widget,
		QPainter &p,
		QColor veil,
		int cornerRadius) {
	if (!Enabled()) {
		return false;
	}
	const auto ratio = widget->devicePixelRatioF();
	const auto deviceSize = (QSizeF(widget->size()) * ratio).toSize();
	const auto cached = widget->property("kitsuGlassImage").value<QImage>();
	const auto ready = !cached.isNull() && cached.size() == deviceSize;
	if (!ready) {
		if (!widget->property("kitsuGlassPending").toBool()) {
			widget->setProperty("kitsuGlassPending", true);
			const auto weak = QPointer<QWidget>(widget.get());
			QMetaObject::invokeMethod(widget, [weak] {
				if (!weak) {
					return;
				}
				weak->setProperty("kitsuGlassPending", false);
				const auto ratio = weak->devicePixelRatioF();
				const auto size = (QSizeF(weak->size()) * ratio).toSize();
				if (size.isEmpty()) {
					return;
				}
				const auto backdrop = CaptureBackdrop(weak, kMargin);
				if (backdrop.isNull()) {
					return;
				}
				auto params = Params();
				params.cornerRadius = 12.f * float(ratio);
				params.zRadius = 28.f * float(ratio);
				const auto image = Render(
					backdrop,
					int(std::lround(kMargin * ratio)),
					size,
					params);
				weak->setProperty("kitsuGlassImage", image);
				weak->update();
			}, Qt::QueuedConnection);
		}
		return false;
	}
	p.save();
	auto path = QPainterPath();
	path.addRoundedRect(QRectF(QPointF(0, 0), QSizeF(widget->size())), cornerRadius, cornerRadius);
	p.setRenderHint(QPainter::Antialiasing, true);
	p.setClipPath(path);
	p.drawImage(QRectF(QPointF(0, 0), QSizeF(widget->size())), cached);
	p.fillRect(widget->rect(), veil);
	p.restore();
	return true;
}

} // namespace Ui::KitsuGlass
