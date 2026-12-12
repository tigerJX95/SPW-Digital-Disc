"""Bake the jewel case's stationary molded parts. Run with NumPy and Pillow."""
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

OUTPUT = Path(__file__).resolve().parents[1] / "plugin" / "cd-material"


def grid(width, height):
    y, x = np.mgrid[:height, :width].astype(np.float32)
    return (x + .5) / width, (y + .5) / height


def ramp(low, high, value):
    t = np.clip((value - low) / (high - low), 0, 1)
    return t * t * (3 - 2 * t)


def box(x, y, left, top, right, bottom, radius):
    """Positive signed distance inside a rounded rectangle."""
    dx = abs(x - (left + right) / 2) - ((right - left) / 2 - radius)
    dy = abs(y - (top + bottom) / 2) - ((bottom - top) / 2 - radius)
    return radius - np.hypot(np.maximum(dx, 0), np.maximum(dy, 0)) - np.minimum(np.maximum(dx, dy), 0)


def bump(distance, radius):
    return np.exp(-(distance / radius) ** 2)


def lighting(height, pixel):
    """Diffuse and broad reflected light from the same upper-left studio strip."""
    dy, dx = np.gradient(height, pixel)
    inv_norm = 1 / np.sqrt(1 + dx * dx + dy * dy)
    diffuse = np.maximum(0, (.54 * dx + .62 * dy + .57) * inv_norm)
    specular = np.maximum(0, (.35 * dx + .38 * dy + .857) * inv_norm) ** 18
    return diffuse, specular


def rgba(red, green, blue, alpha):
    channels = np.broadcast_arrays(red, green, blue, alpha)
    pixels = np.clip(np.stack(channels, axis=-1), 0, 255).astype(np.uint8)
    pixels[pixels[..., 3] == 0] = 0
    return Image.fromarray(pixels)


def tray(size=1024):
    x, y = grid(size, size)
    shell = box(x, y, .004, .003, .994, .992, .013)
    insert = box(x, y, .068, .021, .979, .971, .010)
    rail = box(x, y, .009, .014, .062, .980, .005)
    r = np.hypot(x - .535, y - .502)
    # A recessed disc well with a narrow raised lip and two opposed finger scoops.
    finger = np.zeros_like(x)
    for angle in (51, 231):
        a = np.deg2rad(angle)
        across = (x - .535) * np.cos(a) + (y - .502) * np.sin(a) - .456
        along = -(x - .535) * np.sin(a) + (y - .502) * np.cos(a)
        finger = np.maximum(finger, 1 - (across / .036) ** 2 - (along / .096) ** 2)
    scoops = ramp(0, .60, finger)
    deck = .0065 * ramp(0, .0065, insert)
    deck -= .011 * (1 - ramp(.441, .460, r))
    deck += .0034 * bump(r - .459, .0032) * (1 - scoops)
    deck -= .0065 * scoops * ramp(.424, .448, r)
    # Quiet concentric tool marks in the exposed corners of the molded insert.
    ribs = ramp(.473, .493, r) * ramp(.009, .027, insert)
    deck += .00048 * ribs * np.cos(2 * np.pi * r / .0083)
    for cx, cy in ((.111, .063), (.937, .926)):
        ring = np.hypot(x - cx, y - cy)
        deck -= .00060 * bump(ring - .008, .0015)
    window = box(x, y, .020, .130, .057, .868, .004)
    # The title sits in a shallow channel in the rail. Its walls and floor are part of
    # the same height field as the hinges, so they share the tray's grazing light.
    wall = ramp(0, .004, window)
    floor = ramp(.0035, .0065, window)
    spine = .008 * ramp(0, .004, rail) - .0031 * wall
    flutes = ramp(.011, .014, x) * (1 - ramp(.018, .021, x)) * ramp(0, .005, rail)
    spine += .00050 * np.cos(2 * np.pi * x / .0026) * flutes
    dark = 8 * wall + 4 * bump(window - .0032, .0018) * wall
    polish = np.zeros_like(x)
    for top in (.045, .885):
        socket = box(x, y, .006, top - .004, .051, top + .073, .006)
        journal = box(x, y, .010, top, .043, top + .066, .004)
        cylinder = np.sqrt(np.maximum(0, 1 - ((x - .0265) / .0167) ** 2))
        spine -= .009 * ramp(0, .003, socket)
        spine += (.006 + .011 * cylinder) * ramp(0, .0025, journal)
        for band in (.015, .051):
            spine -= .0022 * bump(y - top - band, .00125) * ramp(0, .003, journal)
        dark += 6 * ramp(0, .004, socket)
        polish += (13 + 29 * bump(x - .022, .0048)) * ramp(0, .003, journal)
    # Lock catches are rooted in the transparent outer wall and project over the tray.
    catches = np.zeros_like(x)
    for top in (.158, .787):
        socket = box(x, y, .958, top, .989, top + .060, .006)
        tongue = box(x, y, .963, top + .005, .990, top + .052, .006)
        catches -= .0028 * ramp(0, .003, socket)
        catches += .006 * ramp(0, .0055, tongue)
        dark += 5 * ramp(0, .003, socket)
        polish += (9 + 17 * bump(x - .968, .0024)) * ramp(0, .003, tongue)
    height = .0038 * ramp(0, .0055, shell) + np.where(insert > 0, deck, 0) + spine + catches
    diffuse, specular = lighting(height, 1 / size)
    rim = 1 - ramp(.008, .014, shell)
    cavity = (1 - ramp(.433, .456, r)) * ramp(0, .005, insert)
    # A low-frequency light field across charcoal plastic. Keep the disc seat matte.
    base = 24 + 9 * (1 - x) + 4 * (1 - y) - dark - 13 * cavity - 3.5 * scoops
    value = base + polish + 35 * diffuse + (39 + 71 * rim) * specular
    value += 29 * bump(shell - .0034, .0011) + 9 * bump(insert - .006, .0011)
    alpha = 255 * ramp(-.0007, .0007, shell) * (.77 + .23 * ramp(.004, .013, shell))
    # Fine longitudinal grain loses contrast towards the curved ends of the channel.
    grain = np.random.default_rng(37).normal(0, 1.15, x.shape)
    brushing = 1.3 * np.sin(2 * np.pi * (x * 199 + .18 * np.sin(y * 17)))
    value += floor * (grain + brushing)
    return rgba(value - 3 + 2 * floor, value, value + 5 - 3 * floor, alpha)


def clear_part(kind, size):
    width, height = size
    x, y = grid(width, height)
    bottom = kind == "bottom"
    z = 1 - y if bottom else y
    if kind == "arm":
        # Clear tapered hinge arm with a bearing around the pin.
        upper = .29 - .13 * ramp(.22, .85, x)
        lower = .64 + .18 * ramp(.18, .82, x)
        d = np.minimum(box(x, z, .06, .10, .955, .88, .085),
                       np.minimum(z - upper, lower - z) * height / width)
        ring = np.hypot((x - .795) * width / height, z - .49)
        d = np.minimum(d, (ring - .120) * height / width)
        ribs = .009 * bump(ring - .19, .043)
    else:
        # The tongue is an arched, polished lip. Its middle transmits the actual ink below.
        arch = np.sqrt(np.maximum(0, 1 - ((x - .5) / .406) ** 2))
        lip = .27 + .48 * arch
        d = np.minimum((lip - z) * height / width, box(x, z, .094, .115, .906, .79, .055))
        ribs = .0045 * bump(z - .245, .042)
    mask = ramp(-.003, .003, d)
    relief = (.014 * ramp(0, .033, d) + .009 * bump(d - .028, .015) + ribs) * mask
    diffuse, specular = lighting(relief, 1 / width)
    edge = 1 - ramp(.006, .058, d)
    glint = np.clip((diffuse - .53) * 1.7 + specular * .55, 0, 1)
    tint = 94 + 138 * glint
    alpha = mask * (48 + 91 * edge + 58 * glint)
    material = rgba(tint - 5, tint + 2, tint + 6, alpha)
    # A short, offset contact shadow lets the free end read above light and dark paper.
    shade = mask * (27 + 84 * (1 - ramp(.008, .063, d)))
    shadow = Image.fromarray(shade.astype(np.uint8)).filter(ImageFilter.GaussianBlur(width * .018))
    cast = Image.new("RGBA", size)
    cast.paste((15, 17, 20, 255), (round(width * .018), round(height * .065),
               width + round(width * .018), height + round(height * .065)), shadow)
    return Image.alpha_composite(cast, material)


def hub(size=256):
    x, y = grid(size, size)
    x, y = (x - .5) * 2, (y - .5) * 2
    r, theta = np.hypot(x, y), np.arctan2(y, x)
    lobe = np.cos(theta * 12)
    crown = ramp(.34, .52, r) * (1 - ramp(.70, .86, r))
    fingers = crown * ramp(-.27, .22, lobe)
    h = .020 * ramp(.92, .85, r) + .065 * bump(r - .83, .065)
    h += .118 * fingers - .046 * (1 - ramp(.29, .39, r))
    diffuse, specular = lighting(h, 2 / size)
    value = 25 + 39 * diffuse + 65 * specular + 9 * fingers
    value -= 13 * crown * (1 - ramp(-.69, -.16, lobe))
    alpha = 255 * (1 - ramp(.90, .923, r))
    material = rgba(value - 1, value + 1, value + 3, alpha)
    shadow = rgba(6, 8, 11, 95 * (1 - ramp(.87, .997, np.hypot(x - .015, y - .035))))
    return Image.alpha_composite(shadow, material)


def spindle(teeth, size=256):
    x, y = grid(size, size)
    x, y = (x - .5) * 2, (y - .5) * 2
    r, angle = np.hypot(x, y), np.arctan2(y, x)
    lobe = .5 + .5 * np.cos(teeth * (angle + np.pi / 2))
    edge = .63 + .28 * lobe
    fingers = ramp(.26, .47, r) * ramp(.09, .58, lobe) * (1 - ramp(edge - .12, edge, r))
    crown = .082 * bump(r - .32, .09)
    height = .086 * (1 - ramp(edge - .09, edge, r)) + .145 * fingers + crown
    diffuse, specular = lighting(height, 2 / size)
    tone = 32 + 58 * diffuse + 91 * specular + 18 * fingers - 18 * (1 - ramp(.14, .25, r))
    alpha = 255 * (1 - ramp(edge - .025, edge + .012, r))
    body = rgba(tone - 1, tone + 2, tone + 4, alpha)
    shade = rgba(7, 9, 11, 90 * (1 - ramp(.76, .98, np.hypot(x - .015, y - .035))))
    return Image.alpha_composite(shade, body).resize((64, 64), Image.Resampling.LANCZOS)


def spine_paper(width=64, height=1024):
    x, y = grid(width, height)
    rng = np.random.default_rng(2008)
    fleck = rng.uniform(0, 255, (height, width)).astype(np.uint8)
    fibers = np.asarray(Image.fromarray(fleck).filter(ImageFilter.GaussianBlur(.8)), dtype=np.float32)
    edge = np.minimum(x, 1 - x)
    tone = 232 - 6 * y + .13 * (fibers - 127) + .018 * (fleck.astype(np.float32) - 127)
    tone += 9 * bump(x - .056, .041)
    tone -= 22 * (1 - ramp(0, .056, edge))
    tone -= 9 * (1 - ramp(0, .004, np.minimum(y, 1 - y)))
    return Image.fromarray(np.clip(np.stack((tone + 4, tone - 3, tone - 24), axis=-1), 0, 255).astype(np.uint8))


def main():
    tray().save(OUTPUT / "case-tray.png", optimize=True)
    spine_paper().save(OUTPUT / "case-spine.png", optimize=True)
    # Sprite bounds are also defined in JewelCaseMaterial. The empty gutters avoid edge bleed.
    atlas = Image.new("RGBA", (512, 256))
    atlas.paste(hub(), (256, 0))
    atlas.paste(spindle(4), (192, 0))
    atlas.paste(spindle(3), (192, 64))
    atlas.paste(clear_part("top", (192, 80)), (0, 0))
    atlas.paste(clear_part("bottom", (192, 80)), (0, 80))
    atlas.paste(clear_part("arm", (192, 96)), (0, 160))
    atlas.save(OUTPUT / "case-fittings.png", optimize=True)


if __name__ == "__main__":
    main()
