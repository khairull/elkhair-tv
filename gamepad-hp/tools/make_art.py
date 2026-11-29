"""Membuat banner TV (640x360, drawable-xhdpi) dan ikon peluncur PNG untuk Gamepad TV.

Jalankan: python tools/make_art.py   (butuh Pillow; font Segoe UI dari Windows)
"""
import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'res')
FONT_B = 'C:/Windows/Fonts/segoeuib.ttf'
FONT_R = 'C:/Windows/Fonts/segoeui.ttf'
CYAN = (38, 198, 218)
S = 4  # supersampling


def gradient(w, h, c1, c2):
    img = Image.new('RGB', (w, h), c1)
    px = img.load()
    for y in range(h):
        for x in range(w):
            t = (x / w * 0.6 + y / h * 0.4)
            px[x, y] = tuple(int(c1[i] + (c2[i] - c1[i]) * t) for i in range(3))
    return img


def gamepad(d, cx, cy, w, body=(30, 41, 54), outline=CYAN):
    """Siluet gamepad modern: badan membulat + dua pegangan."""
    h = w * 0.55
    lw = max(2, int(w * 0.025))
    # pegangan
    for sx in (-1, 1):
        gx = cx + sx * w * 0.33
        d.ellipse([gx - w * 0.2, cy - h * 0.25, gx + w * 0.2, cy + h * 0.75], fill=body, outline=outline, width=lw)
    # badan
    d.rounded_rectangle([cx - w / 2, cy - h / 2, cx + w / 2, cy + h * 0.32], radius=h * 0.42, fill=body, outline=outline, width=lw)
    # tutup garis dalam supaya badan & pegangan menyatu
    d.rounded_rectangle([cx - w / 2 + lw, cy - h / 2 + lw, cx + w / 2 - lw, cy + h * 0.32 - lw], radius=h * 0.4, fill=body)
    for sx in (-1, 1):
        gx = cx + sx * w * 0.33
        d.ellipse([gx - w * 0.2 + lw, cy - h * 0.1, gx + w * 0.2 - lw, cy + h * 0.75 - lw], fill=body)
    # joystick kiri
    jx, jy, jr = cx - w * 0.25, cy - h * 0.05, w * 0.1
    d.ellipse([jx - jr, jy - jr, jx + jr, jy + jr], fill=(18, 24, 32), outline=(85, 104, 124), width=lw)
    d.ellipse([jx - jr * 0.55, jy - jr * 0.55, jx + jr * 0.55, jy + jr * 0.55], fill=(74, 90, 108))
    # tombol kanan (Y X B A)
    bx, by, br, gap = cx + w * 0.25, cy - h * 0.05, w * 0.045, w * 0.085
    for (dx, dy, col) in ((0, -1, (255, 202, 40)), (-1, 0, (66, 165, 245)), (1, 0, (239, 83, 80)), (0, 1, (102, 187, 106))):
        x, y = bx + dx * gap, by + dy * gap
        d.ellipse([x - br, y - br, x + br, y + br], fill=col)
    # wifi kecil di tengah atas
    wx, wy = cx, cy - h * 0.12
    for i, r in enumerate((w * 0.09, w * 0.06, w * 0.03)):
        d.arc([wx - r, wy - r, wx + r, wy + r], 225, 315, fill=outline, width=lw)


def banner():
    W, H = 640 * S, 360 * S
    img = gradient(W, H, (10, 15, 22), (14, 40, 56))
    glow = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([W * 0.02, H * 0.05, W * 0.5, H * 0.95], fill=CYAN + (70,))
    glow = glow.filter(ImageFilter.GaussianBlur(60 * S))
    img = Image.alpha_composite(img.convert('RGBA'), glow)
    d = ImageDraw.Draw(img)
    gamepad(d, W * 0.26, H * 0.47, W * 0.36)
    fb = ImageFont.truetype(FONT_B, 66 * S)
    fr = ImageFont.truetype(FONT_R, 26 * S)
    d.text((W * 0.5, H * 0.3), 'Gamepad', font=fb, fill=(240, 248, 250))
    d.text((W * 0.5, H * 0.3 + 70 * S), 'TV', font=fb, fill=CYAN)
    d.text((W * 0.5, H * 0.3 + 158 * S), 'HP jadi gamepad', font=fr, fill=(150, 170, 185))
    out = img.resize((640, 360), Image.LANCZOS).convert('RGB')
    os.makedirs(os.path.join(ROOT, 'drawable-xhdpi'), exist_ok=True)
    out.save(os.path.join(ROOT, 'drawable-xhdpi', 'banner.png'), optimize=True)


def icon(size, path):
    W = size * S
    img = gradient(W, W, (12, 20, 30), (16, 52, 70)).convert('RGBA')
    mask = Image.new('L', (W, W), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, W - 1, W - 1], radius=W * 0.22, fill=255)
    d = ImageDraw.Draw(img)
    gamepad(d, W * 0.5, W * 0.47, W * 0.78)
    img.putalpha(mask)
    img.resize((size, size), Image.LANCZOS).save(path, optimize=True)


if __name__ == '__main__':
    banner()
    for dens, px in (('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144), ('xxxhdpi', 192)):
        d = os.path.join(ROOT, 'mipmap-' + dens)
        os.makedirs(d, exist_ok=True)
        icon(px, os.path.join(d, 'ic_launcher.png'))
    print('selesai')
