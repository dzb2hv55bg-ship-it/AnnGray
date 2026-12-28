"""Create draft store artwork with actual emulator screenshots, never generated UI."""
from argparse import ArgumentParser
from base64 import b64encode
from pathlib import Path
from shutil import which
from playwright.sync_api import sync_playwright

parser = ArgumentParser()
parser.add_argument("screens", type=Path)
parser.add_argument("output", type=Path)
args = parser.parse_args()
args.output.mkdir(parents=True, exist_ok=True)
labels = {
    "rooms": ("Дни в комнатах", "Days in rooms"),
    "camera": ("Сохрани мгновение", "Capture a moment"),
    "profile": ("Твой дневник", "Your diary"),
}
with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=which("chromium"))
    page = browser.new_page(viewport=dict(width=1080, height=1920))
    for screen, captions in labels.items():
        data = b64encode((args.screens / f"constellation-{screen}.png").read_bytes()).decode()
        for lang, caption in zip(("ru", "en"), captions):
            note = "Тестовая версия" if lang == "ru" else "Preview · Russian interface"
            page.set_content(f"""<!doctype html><html lang="{lang}">
                <style>
                body{{background:#f7f0e7;color:#27211b;text-align:center;margin:0}}
                header{{font:bold 36px system-ui;letter-spacing:9px;color:#854322;padding-top:68px}}
                h1{{font:normal 92px Georgia,serif;letter-spacing:-3px;margin:32px 0 52px}}
                img{{display:block;height:1460px;border-radius:52px;margin:auto;
                     outline:10px solid #27211b;box-shadow:0 25px 55px #4e291e35}}
                footer{{font:32px system-ui;margin-top:55px}}
                </style><header>MOMENTO</header><h1>{caption}</h1>
                <img alt="" src="data:image/png;base64,{data}"><footer>{note}</footer>""")
            assert page.evaluate("document.body.scrollHeight<=innerHeight && document.images[0].naturalWidth>0")
            page.screenshot(path=args.output / f"{lang}-{screen}.png")
    browser.close()
