"""Regenerate the shared cover-CD hub texture (requires Pillow)."""
from math import atan2, exp, hypot, remainder, sqrt, tau
from pathlib import Path

from PIL import Image


def smooth(start, end, value):
    t = max(0, min(1, (value - start) / (end - start)))
    return t * t * (3 - 2 * t)


def gaussian(x):
    return exp(-0.5 * x * x)


def angular_glint(angle, center, width):
    return gaussian(remainder(angle - center, tau) / width)


def polished_surface(r, angle):
    # All distances are fractions of the disc radius.
    key = angular_glint(angle, -2.25, 0.47)
    fill = angular_glint(angle, 0.83, 0.33)
    lips = gaussian((r - 0.213) / 0.00247) + 0.9 * gaussian((r - 0.1334) / 0.00277)
    grooves = gaussian((r - 0.2068) / 0.00283) + 0.9 * gaussian((r - 0.1401) / 0.00271)
    light = (0.26 + 0.71 * key + 0.43 * fill) * lips
    dark = (0.14 + 0.25 * angular_glint(angle, 2.65, 0.67)
            + 0.16 * angular_glint(angle, -0.40, 0.63)) * grooves

    # The reflection follows the curvature of the clear pressing between the two lips.
    glass = smooth(0.1446, 0.1536, r) * (1 - smooth(0.1967, 0.2057, r))
    across = (r - 0.1747) / 0.0361
    curve = -2.35 + 0.36 * across + 0.11 * across * across
    light += glass * ((0.36 + 0.14 * across) * angular_glint(angle, curve, 0.18)
                      + 0.20 * angular_glint(angle, curve - 0.15, 0.48)
                      + 0.12 * angular_glint(angle, 0.85 - 0.23 * across, 0.34))
    dark += 0.055 * glass * angular_glint(angle, curve + 0.38, 0.25)
    return light, dark


def pixel(x, y):
    r = hypot(x, y)
    if r <= 0.125 or r >= 0.22:
        return (0, 0, 0, 0)
    u, v = x / r, y / r
    # Reflect the view vector about the rounded annulus normal.
    t = max(0, min(1, (r - 0.138) / 0.067))
    slope = 0.43 * (1 - 2 * t)
    scale = -2 * slope / (1 + slope * slope)
    rx, ry = scale * u, scale * v
    room = gaussian((rx + 0.41) / 0.30) * gaussian((ry + 0.46) / 0.225)
    fill = gaussian((rx - 0.34) / 0.41) * gaussian((ry - 0.29) / 0.34)
    mask = smooth(0.138, 0.146, r) * (1 - smooth(0.197, 0.205, r))
    light = mask * (0.43 * room + 0.095 * fill)
    shade = mask * (0.065 * smooth(-0.05, 0.65, rx) + 0.055 * (1 - room))

    # Opposite faces of the shallow molded ridge catch light and shade.
    q = (r - 0.135) / 0.0042
    slope = -0.94 * q * gaussian(q)
    facing = (0.66 * u + 0.75 * v) * slope / sqrt(1 + slope * slope)
    relief = smooth(0.125, 0.127, r) * (1 - smooth(0.144, 0.150, r))
    light += relief * 0.62 * max(0, facing)
    shade += relief * (0.46 * max(0, -facing) + 0.13 * gaussian((r - 0.142) / 0.0026))
    alpha = 1 - (1 - shade) * (1 - light)
    polish, recess = polished_surface(r, atan2(y, x))
    transmission = (1 - polish) * (1 - recess)
    alpha = 1 - (1 - alpha) * transmission
    if round(255 * alpha) == 0:
        return (0, 0, 0, 0)
    return (*[round((c * light * transmission + 255 * polish) / alpha) for c in (251, 253, 255)], round(255 * alpha))


if __name__ == "__main__":
    size = 384
    coords = [(2 * (i + 0.5) / size - 1) * 0.224 for i in range(size)]
    image = Image.new("RGBA", (size, size))
    image.putdata([pixel(x, y) for y in coords for x in coords])
    image.save(Path(__file__).resolve().parents[1] / "plugin/cd-material/hub.png", optimize=True)
