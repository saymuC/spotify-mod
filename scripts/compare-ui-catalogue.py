#!/usr/bin/env python3
"""Compare real game fixture screenshots, normalized by known panel geometry.
Reports deterministic catalogue/login geometry and inventories actual screen evidence.
Only equivalent fixture regions are compared; never compare different player states.
"""
import argparse
import json
from pathlib import Path
from PIL import Image

PANEL = (25, 28, 32)
ACCENT = (30, 215, 96)

SCREENS = ("catalogue", "player", "settings", "hud", "hud-elements", "keys", "login", "report")


def locate(directory, name="catalogue"):
    matches = sorted(Path(directory).rglob(f"*spotify-sui-{name}.png"))
    if len(matches) != 1:
        raise ValueError(f"Expected exactly one {name} screenshot under {directory}; found {len(matches)}")
    return matches[0]

def normalize(path):
    image = Image.open(path).convert("RGB")
    points = [(i % image.width, i // image.width) for i, rgb in enumerate(image.getdata()) if rgb == PANEL]
    if not points:
        raise ValueError(f"Missing SUI surface pixels in {path}")
    xs, ys = zip(*points)
    box = min(xs), min(ys), max(xs) + 1, max(ys) + 1
    width, height = box[2] - box[0], box[3] - box[1]
    # Compare expected panel proportions, allowing one logical pixel of edge rounding.
    if abs(width / 360 - height / 232) > .03:
        raise ValueError(f"Panel geometry differs from the shared 360x232 fixture: {box}")
    crop = image.crop(box).resize((360, 232), Image.Resampling.BOX)
    data = list(crop.getdata())
    if sum(1 for rgb in data if rgb == ACCENT) < 20:
        raise ValueError(f"Missing expected accent in {path}")
    return crop, box

def ssim(a, b):
    # Standard global SSIM with L=255, k1=.01, k2=.03, separately per RGB channel.
    channels = []
    for x, y in zip(a.split(), b.split()):
        x, y = list(x.getdata()), list(y.getdata())
        n = len(x)
        mx, my = sum(x) / n, sum(y) / n
        vx = sum((v-mx)**2 for v in x) / (n-1)
        vy = sum((v-my)**2 for v in y) / (n-1)
        cov = sum((i-mx)*(j-my) for i,j in zip(x,y)) / (n-1)
        c1, c2 = (255*.01)**2, (255*.03)**2
        channels.append((2*mx*my+c1)*(2*cov+c2)/((mx*mx+my*my+c1)*(vx+vy+c2)))
    return sum(channels)/len(channels)

def login_region(path, scale):
    image = Image.open(path).convert("RGB")
    # The form has identical fixed-height rows and a centered 360px width.
    # The footer's position depends on the viewport height, so compare only
    # the title and authorization actions, not the unrelated empty area.
    logical_w = (image.width + scale - 1) // scale
    x = ((logical_w - 360) // 2) * scale
    y = 8 * scale
    box = (x, y, x + 360 * scale, y + 146 * scale)
    if x < 0 or box[2] > image.width or box[3] > image.height:
        raise ValueError(f"Login fixture viewport too small: {path} {image.size}")
    crop = image.crop(box).resize((360, 146), Image.Resampling.BOX)
    if sum(rgb == ACCENT for rgb in crop.getdata()) < 20:
        raise ValueError(f"Missing authorization action in {path}")
    return crop


def inventory(root):
    result = {}
    for name in SCREENS:
        path = locate(root, name)
        with Image.open(path) as image:
            image.load()
            if image.width < 320 or image.height < 240:
                raise ValueError(f"Invalid screenshot extent: {path} {image.size}")
            extrema = image.convert("RGB").getextrema()
            if all(high - low < 20 for low, high in extrema):
                raise ValueError(f"Blank screenshot: {path}")
            result[name] = list(image.size)
    return result


def main():
    p = argparse.ArgumentParser()
    p.add_argument("fabric")
    p.add_argument("forge")
    p.add_argument("--minimum", type=float, default=None,
                   help="Enable a strict SSIM gate after calibration; geometry and accent always required")
    p.add_argument("--require-production-screens", action="store_true",
                   help="Inventory the seven actual screens and compare the fixed login region")
    p.add_argument("--output", default="ui-catalogue-comparison")
    args = p.parse_args()
    modern, modern_box = normalize(locate(args.fabric))
    legacy, legacy_box = normalize(locate(args.forge))
    score = ssim(modern, legacy)
    report = {"global_rgb_ssim": score, "target": .99, "target_met": score >= .99,
              "fabric_panel": modern_box, "forge_panel": legacy_box}
    output = Path(args.output)
    output.mkdir(parents=True, exist_ok=True)
    modern.save(output/"fabric-normalized.png")
    legacy.save(output/"forge-normalized.png")
    if args.require_production_screens:
        report["screens"] = {"fabric": inventory(args.fabric), "forge": inventory(args.forge)}
        modern_scale = round((modern_box[2] - modern_box[0]) / 360)
        legacy_scale = round((legacy_box[2] - legacy_box[0]) / 360)
        if min(modern_scale, legacy_scale) < 1:
            raise ValueError("Invalid fixture GUI scale")
        m_login = login_region(locate(args.fabric,"login"), modern_scale)
        l_login = login_region(locate(args.forge,"login"), legacy_scale)
        m_login.save(output/"fabric-login-normalized.png")
        l_login.save(output/"forge-login-normalized.png")
        login_score = ssim(m_login, l_login)
        report["login_rgb_ssim"] = login_score
        report["login_target_met"] = login_score >= .99
    (output/"metrics.json").write_text(json.dumps(report, indent=2)+"\n")
    print(json.dumps(report, indent=2))
    if args.minimum is not None and min(score, report.get("login_rgb_ssim", score)) < args.minimum:
        raise SystemExit("SSIM below requested threshold")

if __name__ == "__main__":
    main()
