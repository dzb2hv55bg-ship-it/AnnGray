"""Optional local visual regression evidence. Requires Playwright and Chromium."""
from argparse import ArgumentParser
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from shutil import which
from threading import Thread
from playwright.sync_api import sync_playwright

parser = ArgumentParser()
parser.add_argument("output", type=Path)
args = parser.parse_args()
args.output.mkdir(exist_ok=True, parents=True)
root = Path(__file__).resolve().parents[1] / "site"
with ThreadingHTTPServer(("127.0.0.1", 0), partial(SimpleHTTPRequestHandler, directory=root)) as http:
    Thread(target=http.serve_forever, daemon=True).start()
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=which("chromium"))
        for width in (320, 390, 1440):
            for theme in ("light", "dark"):
                page = browser.new_page(viewport=dict(width=width, height=844),
                                        color_scheme=theme, reduced_motion="reduce")
                page.goto(f"http://127.0.0.1:{http.server_port}/index.html")
                page.keyboard.press("Tab")
                for lang in ("ru", "en"):
                    assert page.locator("html").get_attribute("lang") == lang
                    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
                    assert page.evaluate("Array.from(document.images).every(i => i.naturalWidth > 0)")
                    assert page.evaluate("document.getAnimations().length === 0")
                    page.screenshot(path=args.output / f"{lang}-{width}-{theme}.png", full_page=True)
                    page.keyboard.press("Enter")
                page.locator("footer a").click()
                assert page.url.endswith("privacy.html")
                assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
                page.close()
        browser.close()
    http.shutdown()
print("12 landing combinations, 6 privacy checks")
