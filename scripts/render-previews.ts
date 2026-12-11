import { chromium } from 'playwright-core';
import { mkdir, writeFile } from 'node:fs/promises';

const screenshots = {
  '01-diary': '/', '02-camera': '/camera', '03-rooms': '/rooms',
  '04-profile': '/profile', '05-player-empty': '/player',
};

const browser = await chromium.launch({
  executablePath: process.env.CHROMIUM_PATH || '/usr/bin/chromium',
  args: ['--no-sandbox'],
});
await mkdir('docs/previews', { recursive: true });
try {
  for (const mode of ['light', 'dark'] as const) {
    const page = await browser.newPage({ viewport: { width: 393, height: 852 }, colorScheme: mode });
    const pages = mode === 'light' ? {'00-design-system-and-icons': '/design-system', ...screenshots} : screenshots;
    for (const [file, route] of Object.entries(pages)) {
      await page.goto(new URL(route, process.env.MOMENTO_PREVIEW_URL || 'http://127.0.0.1:4179').href);
      await page.getByRole('heading').first().waitFor();
      await page.evaluate(() => document.fonts.ready);
      const markup = await page.evaluate(() => {
        const escape = (s: string) => s.replace(/[&<>"']/g, char => ({
          '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&apos;',
        }[char] ?? char));
        const visible = (box: DOMRect) => box.width > 0 && box.height > 0 && box.bottom > 0 && box.top < 852;
        const opaque = (color: string) => color !== 'transparent' && color !== 'rgba(0, 0, 0, 0)';
        const chunks = ['<svg xmlns="http://www.w3.org/2000/svg" width="393" height="852" viewBox="0 0 393 852">'];
        function render(el: Element) {
          const css = getComputedStyle(el);
          const box = el.getBoundingClientRect();
          if (!visible(box) || css.display === 'none' || css.visibility === 'hidden' || Number(css.opacity) === 0) return;
          if (el instanceof SVGSVGElement) {
            const clone = el.cloneNode(true) as SVGSVGElement;
            for (const [key, val] of Object.entries({ x: box.x, y: box.y, width: box.width, height: box.height })) clone.setAttribute(key, String(val));
            clone.setAttribute('color', css.color);
            chunks.push(new XMLSerializer().serializeToString(clone));
            return;
          }
          const border = parseFloat(css.borderTopWidth) || 0;
          if (opaque(css.backgroundColor) || border) {
            chunks.push(`<rect x="${box.x}" y="${box.y}" width="${box.width}" height="${box.height}" rx="${parseFloat(css.borderTopLeftRadius) || 0}" fill="${opaque(css.backgroundColor) ? css.backgroundColor : 'none'}" stroke="${css.borderTopColor}" stroke-width="${border}"/>`);
          }
          for (const child of el.childNodes) {
            if (child instanceof Element) render(child);
            else if (child instanceof Text && child.textContent?.trim()) {
              const lines = new Map<number, {x: number; height: number; text: string}>();
              const value = child.textContent;
              const range = document.createRange();
              for (let i = 0; i < value.length; i++) {
                range.setStart(child, i);
                range.setEnd(child, i + 1);
                const r = range.getBoundingClientRect();
                if (!visible(r)) continue;
                const line = lines.get(r.y);
                if (line) line.text += value[i];
                else lines.set(r.y, {x: r.x, height: r.height, text: value[i]});
              }
              for (const [y, line] of lines) {
                chunks.push(`<text x="${line.x}" y="${y + line.height * 0.79}" fill="${css.color}" font-family="${escape(css.fontFamily)}" font-size="${css.fontSize}" font-weight="${css.fontWeight}">${escape(line.text)}</text>`);
              }
            }
          }
        }
        render(document.body);
        return chunks.join('\n') + '\n</svg>\n';
      });
      const suffix = mode === 'dark' ? '-dark' : '';
      await writeFile(`docs/previews/${file}${suffix}.svg`, markup);
    }
    await page.close();
  }
} finally { await browser.close(); }
