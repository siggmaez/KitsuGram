/*
KitsuGram: "liquid glass" background for dialogs (box layers). New file.
The effect is an independent implementation of the usual glass recipe
(blur + edge refraction + chromatic aberration + fresnel rim + specular).
Licensed under GPLv3 like Telegram Desktop.
*/
#pragma once

#include "base/basic_types.h"

#include <QtGui/QImage>
#include <QtGui/QPainter>
#include <QtWidgets/QWidget>

namespace Ui::KitsuGlass {

struct Params {
	float blur = 0.35f;         // 0..1, background blur strength
	float refraction = 0.69f;   // how much the edge bends the picture
	float chromatic = 0.05f;    // colour fringing at the edge
	float edge = 0.25f;         // rim light
	float specular = 0.35f;     // highlight
	float fresnel = 1.0f;       // grazing-angle reflection
	float tint = 0.15f;         // cool glass tint
	float cornerRadius = 16.f;  // device pixels
	float zRadius = 28.f;       // bevel width, device pixels
};

void SetEnabled(bool enabled);
[[nodiscard]] bool Enabled();

// backdrop: picture of what is behind the panel, bigger than the panel by margin on each side.
// Returns an ARGB32_Premultiplied image of the panel size.
[[nodiscard]] QImage Render(
	const QImage &backdrop,
	int margin,
	QSize size,
	const Params &params);

// Paints the glass background of a box layer. Returns false when the effect is off or not ready
// (the caller then paints the usual background).
bool PaintBackdrop(
	not_null<QWidget*> widget,
	QPainter &p,
	QColor veil,
	int cornerRadius);

} // namespace Ui::KitsuGlass
