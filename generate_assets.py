import os
import math
from PIL import Image, ImageDraw, ImageFilter, ImageChops

UPLOAD_DIR = "/home/antigravity/upload/78aca488-a0a2-4315-831c-86c48cd28263"
RES_DIR = "/home/antigravity/LiquidGlassLauncher/app/src/main/res"
NODPI_DIR = os.path.join(RES_DIR, "drawable-nodpi")
os.makedirs(NODPI_DIR, exist_ok=True)


def clamp(v, lo=0.0, hi=255.0):
    return lo if v < lo else (hi if v > hi else v)


def make_squircle_mask(size, inset=2, exponent=4.6):
    """Smooth continuous-corner superellipse squircle mask (pure Pillow + bytes)."""
    half = (size - 1) / 2.0
    r = max(1.0, half - inset)
    buf = bytearray(size * size)
    idx = 0
    for y in range(size):
        ny = abs((y - half) / r)
        ny_p = ny ** exponent
        for x in range(size):
            nx = abs((x - half) / r)
            dist = (nx ** exponent + ny_p) ** (1.0 / exponent)
            a = clamp(((1.0 - dist) * r * 0.65 + 0.5) * 255.0)
            buf[idx] = int(a)
            idx += 1
    return Image.frombytes("L", (size, size), bytes(buf))


def process_icon(src_name, dst_name, crop_box_frac, mode="squircle", size=224, make_white_translucent=False, inset=2):
    path = os.path.join(UPLOAD_DIR, src_name)
    im = Image.open(path).convert("RGBA")
    w, h = im.size
    box = (int(w * crop_box_frac[0]), int(h * crop_box_frac[1]),
           int(w * crop_box_frac[2]), int(h * crop_box_frac[3]))
    im = im.crop(box).resize((size, size), Image.LANCZOS)

    if mode == "orb_flood":
        px = im.load()
        bg_r, bg_g, bg_b, _ = px[8, 8]
        mbuf = bytearray(size * size)
        half = size / 2.0
        idx = 0
        for y in range(size):
            dy = (y - half) / half
            for x in range(size):
                dx = (x - half) / half
                dc = math.sqrt(dx * dx + dy * dy)
                r, g, b, _ = px[x, y]
                diff = math.sqrt((r - bg_r) ** 2 + (g - bg_g) ** 2 + (b - bg_b) ** 2)
                if dc > 0.96:
                    a = 0.0
                elif dc > 0.72 and diff < 34.0:
                    a = 0.0
                elif dc > 0.69:
                    blend = min(1.0, (dc - 0.69) / 0.14)
                    soft_bg = max(0.0, min(1.0, (diff - 18.0) / 30.0))
                    a = 255.0 * (1.0 - blend * (1.0 - soft_bg))
                else:
                    a = 255.0
                mbuf[idx] = int(clamp(a))
                idx += 1
        mask = Image.frombytes("L", (size, size), bytes(mbuf)).filter(ImageFilter.GaussianBlur(1.1))
    else:
        mask = make_squircle_mask(size, inset=inset)

    out_px = im.load()
    m_px = mask.load()
    for y in range(size):
        for x in range(size):
            r, g, b, _ = out_px[x, y]
            ma = m_px[x, y]
            if make_white_translucent and ma > 0:
                lum = 0.299 * r + 0.587 * g + 0.114 * b
                sat = max(r, g, b) - min(r, g, b)
                if lum > 218 and sat < 32:
                    t = min(1.0, (lum - 218.0) / 37.0) * (1.0 - sat / 32.0)
                    ma = int(ma * (1.0 - 0.20 * t))
            out_px[x, y] = (r, g, b, ma)

    if mode == "squircle":
        edge = mask.filter(ImageFilter.FIND_EDGES)
        e_px = edge.load()
        rim = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        r_px = rim.load()
        for y in range(size):
            for x in range(size):
                ev = e_px[x, y]
                if ev > 4:
                    gloss = 0.55 + 0.45 * max(0.0, min(1.0, 1.0 - (x + y) / (size * 1.45)))
                    r_px[x, y] = (255, 255, 255, int(clamp(ev * 0.62 * gloss, 0, 185)))
        im = Image.alpha_composite(im, rim)

    im.save(os.path.join(NODPI_DIR, dst_name), optimize=True)
    print(f"Saved {dst_name}")


def create_launcher_app_icon():
    size = 256
    buf = bytearray(size * size * 4)
    half = size / 2.0
    idx = 0
    for y in range(size):
        ny = (y - half) / half
        for x in range(size):
            nx = (x - half) / half
            angle = math.atan2(ny, nx)
            rad = math.sqrt(nx * nx + ny * ny)
            h1 = 0.5 + 0.5 * math.sin(angle * 2.0 + rad * 2.4 + 0.5)
            h2 = 0.5 + 0.5 * math.sin(angle * 2.0 - rad * 1.8 + 2.5)
            h3 = 0.5 + 0.5 * math.sin(angle * 2.0 + rad * 1.5 + 4.4)
            r = 58.0 + 188.0 * h1 + 38.0 * (1.0 - rad)
            g = 115.0 + 140.0 * h2 + 30.0 * (1.0 - rad)
            b = 195.0 + 60.0 * h3 + 35.0 * (1.0 - rad)
            core = math.exp(-((rad / 0.72) ** 2.6))
            r = r * (0.65 + 0.35 * core) + 64.0 * core
            g = g * (0.65 + 0.35 * core) + 70.0 * core
            b = b * (0.65 + 0.35 * core) + 82.0 * core
            rim = math.exp(-(((rad - 0.85) / 0.085) ** 2))
            r += 125.0 * rim
            g += 135.0 * rim
            b += 150.0 * rim
            spec = math.exp(-(((nx + 0.32) ** 2) / 0.14 + ((ny + 0.38) ** 2) / 0.055))
            r += 225.0 * spec
            g += 225.0 * spec
            b += 235.0 * spec
            buf[idx] = int(clamp(r))
            buf[idx + 1] = int(clamp(g))
            buf[idx + 2] = int(clamp(b))
            buf[idx + 3] = 255
            idx += 4

    base = Image.frombytes("RGBA", (size, size), bytes(buf))
    base.putalpha(make_squircle_mask(size, inset=10))

    emblem = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(emblem)
    tiles = [(72, 72, 120, 120), (136, 72, 184, 120), (72, 136, 120, 184), (136, 136, 184, 184)]
    for i, box in enumerate(tiles):
        d.rounded_rectangle(box, radius=14, fill=(255, 255, 255, 228 if i != 3 else 172),
                            outline=(255, 255, 255, 252), width=3)
    sh = emblem.filter(ImageFilter.GaussianBlur(7))
    s_px = sh.load()
    for y in range(size):
        for x in range(size):
            _, _, _, a = s_px[x, y]
            if a > 0:
                s_px[x, y] = (18, 26, 48, int(a * 0.45))
    base = Image.alpha_composite(base, sh)
    base = Image.alpha_composite(base, emblem)

    for folder, sz in [("mipmap-xxxhdpi", 192), ("mipmap-xxhdpi", 144), ("mipmap-xhdpi", 96)]:
        p = os.path.join(RES_DIR, folder)
        os.makedirs(p, exist_ok=True)
        base.resize((sz, sz), Image.LANCZOS).save(os.path.join(p, "ic_launcher.png"), optimize=True)
        base.resize((sz, sz), Image.LANCZOS).save(os.path.join(p, "ic_launcher_round.png"), optimize=True)
    print("Saved ic_launcher mipmaps")


def generate_depth_wallpapers():
    # Generate at 360x800 and upscale smoothly with bilinear/lanczos to 720x1600
    # Smooth gradients stay indistinguishable while running in <1s in pure Python!
    gw, gh = 270, 600
    W, H = 720, 1600

    themes = [
        ("0", (222, 232, 252), (238, 224, 250), (196, 218, 248), (105, 220, 255), (255, 162, 224),
         (186, 210, 245), (96, 134, 206), (255, 255, 255), 0.37, 0.062),  # Iridescent Glass Dunes
        ("1", (8, 18, 50), (18, 44, 92), (9, 20, 52), (0, 238, 255), (174, 92, 255),
         (22, 58, 114), (6, 14, 36), (118, 248, 255), 0.39, 0.072),        # Aurora Crystal Night
        ("2", (252, 232, 238), (244, 218, 248), (220, 204, 244), (255, 182, 198), (196, 162, 255),
         (236, 196, 222), (156, 126, 190), (255, 246, 252), 0.36, 0.058),  # Rose Quartz Mist
        ("3", (214, 242, 230), (192, 236, 224), (126, 196, 176), (82, 238, 178), (182, 255, 228),
         (120, 196, 164), (34, 96, 80), (238, 255, 246), 0.38, 0.068),     # Emerald Dew Meadow
        ("4", (30, 26, 74), (120, 54, 122), (234, 116, 102), (255, 196, 104), (112, 178, 255),
         (98, 48, 94), (24, 18, 46), (255, 216, 178), 0.39, 0.076),        # Prism Horizon
        ("5", (8, 10, 18), (18, 22, 38), (6, 8, 14), (82, 185, 255), (198, 105, 255),
         (22, 28, 48), (4, 6, 12), (142, 206, 255), 0.38, 0.064),          # Obsidian Liquid
    ]

    for idx, top_c, mid_c, bot_c, g1_c, g2_c, fg_t, fg_b, fg_rim, wy, amp in themes:
        bg_buf = bytearray(gw * gh * 3)
        bi = 0
        for y in range(gh):
            yn = y / float(gh - 1)
            if yn < 0.52:
                t = yn / 0.52
                br0 = top_c[0] * (1 - t) + mid_c[0] * t
                bg0 = top_c[1] * (1 - t) + mid_c[1] * t
                bb0 = top_c[2] * (1 - t) + mid_c[2] * t
            else:
                t = (yn - 0.52) / 0.48
                br0 = mid_c[0] * (1 - t) + bot_c[0] * t
                bg0 = mid_c[1] * (1 - t) + bot_c[1] * t
                bb0 = mid_c[2] * (1 - t) + bot_c[2] * t
            o1y = ((yn - 0.22) ** 2) / 0.048
            o2y = ((yn - 0.30) ** 2) / 0.056
            o3y = ((yn - 0.68) ** 2) / 0.095
            for x in range(gw):
                xn = x / float(gw - 1)
                r, g, b = br0, bg0, bb0
                orb1 = math.exp(-(((xn - 0.24) ** 2) / 0.13 + o1y))
                orb2 = math.exp(-(((xn - 0.78) ** 2) / 0.14 + o2y))
                orb3 = math.exp(-(((xn - 0.52) ** 2) / 0.22 + o3y))
                r += orb1 * (g1_c[0] - r) * 0.48 + orb2 * (g2_c[0] - r) * 0.44 + orb3 * (g1_c[0] - r) * 0.22
                g += orb1 * (g1_c[1] - g) * 0.48 + orb2 * (g2_c[1] - g) * 0.44 + orb3 * (g1_c[1] - g) * 0.22
                b += orb1 * (g1_c[2] - b) * 0.48 + orb2 * (g2_c[2] - b) * 0.44 + orb3 * (g1_c[2] - b) * 0.22
                mw = (wy - 0.065) + amp * 0.75 * math.sin(xn * math.pi * 1.6 + 0.8) + 0.022 * math.cos(xn * math.pi * 3.1)
                if yn > mw - 0.018:
                    mm = max(0.0, min(1.0, (yn - mw) * 140.0))
                    mr = math.exp(-(((yn - mw) / 0.0055) ** 2))
                    r = r * (1 - mm * 0.24) + g2_c[0] * (mm * 0.24)
                    g = g * (1 - mm * 0.24) + g2_c[1] * (mm * 0.24)
                    b = b * (1 - mm * 0.24) + g2_c[2] * (mm * 0.24)
                    r += (fg_rim[0] - r) * mr * 0.45
                    g += (fg_rim[1] - g) * mr * 0.45
                    b += (fg_rim[2] - b) * mr * 0.45
                bg_buf[bi] = int(clamp(r))
                bg_buf[bi + 1] = int(clamp(g))
                bg_buf[bi + 2] = int(clamp(b))
                bi += 3

        bg_img = Image.frombytes("RGB", (gw, gh), bytes(bg_buf)).resize((W, H), Image.BICUBIC)
        bd = ImageDraw.Draw(bg_img, "RGBA")
        for bx, by, br in [(0.16, 0.17, 56), (0.82, 0.13, 40), (0.76, 0.54, 72), (0.14, 0.66, 48)]:
            cx, cy = int(bx * W), int(by * H)
            bd.ellipse([cx - br, cy - br, cx + br, cy + br],
                       fill=(255, 255, 255, 22), outline=(255, 255, 255, 86), width=2)
            bd.arc([cx - br + 8, cy - br + 8, cx + br - 8, cy + br - 8],
                   start=200, end=318, fill=(255, 255, 255, 130), width=3)
        bg_img.save(os.path.join(NODPI_DIR, f"wp_bg_{idx}.jpg"), quality=86, optimize=True)

        # Foreground depth ridge (sharp 540x1200)
        fw, fh = 360, 800
        fg_buf = bytearray(fw * fh * 4)
        fi = 0
        # Precompute wave line per column
        wave_col = []
        wave2_col = []
        for x in range(fw):
            xn = x / float(fw - 1)
            fv = wy + amp * math.sin(xn * math.pi * 1.45 - 0.5) - amp * 0.42 * math.cos(xn * math.pi * 2.9 + 0.4)
            crest = -0.056 * math.exp(-(((xn - 0.50) / 0.24) ** 2))
            wave_col.append(fv + crest)
            wave2_col.append((wy + 0.145) + 0.048 * math.sin(xn * math.pi * 1.9 + 1.9))

        for y in range(fh):
            yn = y / float(fh - 1)
            for x in range(fw):
                fl = wave_col[x]
                if yn < fl - 0.015:
                    fi += 4
                    continue
                alpha = max(0.0, min(1.0, (yn - fl) * 240.0 + 0.5))
                grad = max(0.0, min(1.0, (yn - fl) / max(0.01, (1.0 - wy + 0.05))))
                r = fg_t[0] * (1 - grad) + fg_b[0] * grad
                g = fg_t[1] * (1 - grad) + fg_b[1] * grad
                b = fg_t[2] * (1 - grad) + fg_b[2] * grad
                sheen = math.exp(-(((yn - fl - 0.012) / 0.022) ** 2))
                rim_line = math.exp(-(((yn - fl) / 0.0042) ** 2))
                w2 = wave2_col[x]
                if yn > w2 - 0.015 and yn > fl:
                    w2f = max(0.0, min(1.0, (yn - w2) * 160.0))
                    s2 = math.exp(-(((yn - w2) / 0.0055) ** 2))
                    r = r * (1 - w2f * 0.22) + fg_b[0] * (w2f * 0.22) + (g1_c[0] - r) * s2 * 0.35
                    g = g * (1 - w2f * 0.22) + fg_b[1] * (w2f * 0.22) + (g1_c[1] - g) * s2 * 0.35
                    b = b * (1 - w2f * 0.22) + fg_b[2] * (w2f * 0.22) + (g1_c[2] - b) * s2 * 0.35
                r += (fg_rim[0] - r) * (sheen * 0.25 + rim_line * 0.88)
                g += (fg_rim[1] - g) * (sheen * 0.25 + rim_line * 0.88)
                b += (fg_rim[2] - b) * (sheen * 0.25 + rim_line * 0.88)
                g_op = min(1.0, 0.78 + 0.22 * (grad ** 0.55))
                a_out = alpha * g_op * 255.0
                if yn >= fl - 0.008:
                    a_out = max(a_out, rim_line * 225.0)
                fg_buf[fi] = int(clamp(r))
                fg_buf[fi + 1] = int(clamp(g))
                fg_buf[fi + 2] = int(clamp(b))
                fg_buf[fi + 3] = int(clamp(a_out))
                fi += 4

        fg_img = Image.frombytes("RGBA", (fw, fh), bytes(fg_buf)).resize((540, 1200), Image.LANCZOS)
        fg_img.save(os.path.join(NODPI_DIR, f"wp_fg_{idx}.png"), optimize=True)
        print(f"Saved wallpaper theme {idx}")


if __name__ == "__main__":
    process_icon("photo-20261222-215328-uhc6g9.jpg", "glass_icon_instagram.png", (0.12, 0.09, 0.88, 0.86), mode="squircle", make_white_translucent=True)
    process_icon("photo-20261222-215328-0nu7gi.jpg", "glass_icon_instagram_orb.png", (0.11, 0.09, 0.89, 0.87), mode="orb_flood")
    process_icon("photo-20261222-215328-3rksu7.jpg", "glass_icon_gmail.png", (0.04, 0.04, 0.96, 0.96), mode="squircle", make_white_translucent=True)
    process_icon("photo-20261222-215328-bj72n7.jpg", "glass_icon_chrome.png", (0.02, 0.02, 0.98, 0.98), mode="squircle", make_white_translucent=True)
    process_icon("photo-20261222-215328-6vdudb.jpg", "glass_icon_photos_petal.png", (0.14, 0.13, 0.86, 0.85), mode="squircle", make_white_translucent=True)
    process_icon("photo-20261222-215328-qgoab6.jpg", "glass_icon_photos.png", (0.02, 0.02, 0.98, 0.98), mode="squircle", make_white_translucent=True)
    process_icon("photo-20261222-215328-j58p5p.jpg", "glass_icon_youtube.png", (0.02, 0.02, 0.98, 0.98), mode="squircle")
    process_icon("photo-20261222-215328-o1yyto.jpg", "glass_icon_calculator.png", (0.02, 0.02, 0.98, 0.98), mode="squircle")
    process_icon("photo-20261222-215328-gpx5xx.jpg", "glass_icon_phone.png", (0.08, 0.07, 0.92, 0.91), mode="squircle", make_white_translucent=True)
    create_launcher_app_icon()
    generate_depth_wallpapers()
    print("ALL ASSETS GENERATED SUCCESSFULLY!")
