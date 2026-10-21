"""Converts design-assets/incoming/illus_*.png into app drawables: light WebP + a dark-theme recolour.

Dark: ink (#101820-ish) -> #E8EDF2, light-grey fills (#E9EDF1-ish) -> #2A3440; line colours unchanged.
Usage: python3 tools/illustrations.py <repo-root>
"""
import os, subprocess, sys
from PIL import Image

root = sys.argv[1]
src = os.path.join(root, "design-assets/incoming")
light_dir = os.path.join(root, "app/src/main/res/drawable-nodpi")
dark_dir = os.path.join(root, "app/src/main/res/drawable-night-nodpi")
os.makedirs(light_dir, exist_ok=True); os.makedirs(dark_dir, exist_ok=True)

def lerp(a, b, t): return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))
INK, INK_DARK = (16, 24, 32), (232, 237, 242)
GREY, GREY_DARK = (233, 237, 241), (42, 52, 64)

def recolour(px):
    r, g, b, a = px
    if a == 0: return px
    lum = (r * 299 + g * 587 + b * 114) / 1000
    sat = max(r, g, b) - min(r, g, b)
    if sat > 40: return px  # a line colour: keep
    # Neutral: map the ink..grey ramp (incl. antialiasing) onto the dark-theme ramp.
    t = max(0.0, min(1.0, (lum - 24) / (237 - 24)))
    return (*lerp(INK_DARK, GREY_DARK, t), a)

for name in sorted(os.listdir(src)):
    if not (name.startswith("illus_") and name.endswith(".png")): continue
    im = Image.open(os.path.join(src, name)).convert("RGBA")
    corners = [im.getpixel(p)[3] for p in [(0, 0), (im.width - 1, 0), (0, im.height - 1), (im.width - 1, im.height - 1)]]
    assert max(corners) == 0, f"{name}: background is not transparent"
    im = im.resize((im.width * 2 // 3, im.height * 2 // 3), Image.LANCZOS)  # 800px wide: xxxhdpi at ~200dp
    base = name[:-4]
    for out_dir, img in [(light_dir, im), (dark_dir, im.copy())]:
        if out_dir == dark_dir:
            img.putdata([recolour(p) for p in img.getdata()])
        tmp = os.path.join(out_dir, base + ".png")
        img.save(tmp)
        subprocess.run(["cwebp", "-quiet", "-q", "90", "-alpha_q", "100", tmp, "-o", os.path.join(out_dir, base + ".webp")], check=True)
        os.remove(tmp)
    print(base, "ok")

# Auth skyline: one-colour silhouette on white -> white alpha mask (ink = opaque, white sky and windows = clear),
# cropped to the buildings and 1440px wide. Tinted in code, so it ships once (no night variant).
SKYLINE = "auth_skyline_c.png"  # chosen of a/b/c
im = Image.open(os.path.join(src, SKYLINE)).convert("L")
mask = im.point(lambda v: 255 - v)
mask = mask.crop(mask.getbbox())
mask = mask.resize((1440, mask.height * 1440 // mask.width), Image.LANCZOS)
out = Image.new("RGBA", mask.size, (255, 255, 255, 0)); out.putalpha(mask)
tmp = os.path.join(light_dir, "auth_skyline.png"); out.save(tmp)
subprocess.run(["cwebp", "-quiet", "-lossless", tmp, "-o", os.path.join(light_dir, "auth_skyline.webp")], check=True)
os.remove(tmp)
print("auth_skyline ok", mask.size)
