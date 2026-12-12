import { chromium } from 'playwright-core';
import { mkdir, readFile, writeFile } from 'node:fs/promises';

const screenshots = {
  '01-diary': '/', '03-rooms': '/rooms',
  '04-profile': '/profile', '05-player-empty': '/player', '17-profile-settings':'/profile',
};

const photos = await Promise.all(['street','coffee','trees'].map(async name =>
  'data:image/jpeg;base64,' + (await readFile(`docs/previews/fixtures/${name}.jpg`)).toString('base64')));
const days = [0,1,2].map(offset => new Date(Date.UTC(2026, 11, 11 - offset, 9)));
const fixture = {rooms:[{id:7,name:'Тихие выходные'}], moments:days.flatMap((day, offset) =>
  photos.map((source, i) => ({id:offset * 3+i+1, uri:'', capturedAt:+day+i*105*60_000, duration:3+i*.5,
    poster:source, author:['@лена','@саша','@миша'][i], filterId:['warm','mono','cool'][i], location:['Город','Дома','За городом'][i], roomId:offset===0?7:null}))).reverse()};
const day = encodeURIComponent(days[0].toDateString());
const populated = {
  '02-camera':'/camera', '12-camera-filters':'/camera', '13-camera-recording':'/camera',
  '06-diary-filled':'/', '07-player-slide-1':`/player?day=${day}&clip=1`,
  '08-player-slide-2':`/player?day=${day}&clip=2`, '09-player-slide-3':`/player?day=${day}&clip=3`,
  '10-room-series':'/room?id=7', '11-room-player':'/player?room=7&clip=2',
  '14-day-recap':`/player?day=${day}&recap=day`,
  '16-recap-audio':`/player?day=${day}&recap=day`,
  '15-room-recap':`/player?room=7&recap=day&from=${Date.UTC(2026,11,11)}`,
};
const browser = await chromium.launch({
  executablePath: process.env.CHROMIUM_PATH || '/usr/bin/chromium',
  args: ['--no-sandbox'],
});
await mkdir('docs/previews', { recursive: true });
try {
  for (const mode of ['light', 'dark'] as const) {
    const page = await browser.newPage({ viewport: { width: 393, height: 852 }, colorScheme: mode });
    const pages = { ...(mode === 'light' ? {'00-design-system-and-icons': '/design-system', ...screenshots} : screenshots), ...populated };
    const seeded = await browser.newPage({ viewport: { width: 393, height: 852 }, colorScheme: mode, timezoneId:'UTC' });
    await seeded.addInitScript(data => { Object.assign(globalThis, data); }, {__momentoPreview:fixture,__momentoCameraPoster:photos[2]});
    await seeded.clock.setFixedTime(new Date('2026-12-11T19:00:00Z'));
    for (const [file, route] of Object.entries(pages)) {
      const mock = Object.hasOwn(populated,file);
      const screen = mock ? seeded : page;
      const response = await screen.goto(new URL(route, process.env.MOMENTO_PREVIEW_URL || 'http://127.0.0.1:4179').href);
      if (!response?.ok()) throw new Error(`Preview route ${route} returned ${response?.status()}`);
      if (route === '/camera') {
        const shutter = screen.getByRole('button', {name:'Запустить демозапись'});
        await shutter.waitFor();
        if (file === '12-camera-filters') {
          await screen.getByRole('button', {name:'Показать фильтры'}).click();
          await screen.getByRole('button', {name:'Тёплый', exact:true}).click();
        }
        if (file === '13-camera-recording') {
          await shutter.click();
          await screen.clock.setFixedTime(new Date('2026-12-11T19:00:01Z'));
          await screen.getByText('● 0:01 / 0:03').waitFor();
        }
      } else await screen.getByRole('heading').first().waitFor();
      if (file === '06-diary-filled') {
        await screen.getByRole('button', {name:'Неделя', exact:true}).click();
        await screen.getByRole('heading', {name:'9 декабря'}).waitFor();
      }
      if (/^0[789]-player/.test(file)) await screen.getByLabel(/^Момент [123] из 3$/).waitFor();
      if (file === '14-day-recap') {
        await screen.getByRole('progressbar',{name:'Прогресс подборки'}).waitFor();
        await screen.getByRole('button',{name:'Показать дату и время'}).click();
      }
      if (file === '16-recap-audio') {
        await screen.getByRole('button',{name:'Звук подборки'}).click();
        await screen.getByRole('button',{name:'Тёплая плёнка',exact:true}).click();
        await screen.getByRole('button',{name:'Оригинал + музыка 30%'}).waitFor();
      }
      if (file === '15-room-recap') {
        await screen.getByRole('progressbar',{name:'Прогресс подборки'}).waitFor();
        const reaction = screen.getByRole('button',{name:'Сердце'});
        await reaction.click();
        await screen.locator('[aria-label="Сердце"][aria-pressed="true"]').waitFor();
      }
      if (file === '17-profile-settings') await screen.getByRole('switch',{name:'Дата и время на видео'}).scrollIntoViewIfNeeded();
      if (file === '11-room-player') await screen.getByRole('button',{name:'Сердце'}).waitFor();
      if (file === '10-room-series') await screen.getByRole('heading',{name:'Тихие выходные'}).waitFor();
      await screen.evaluate(async () => { await document.fonts.ready; await Promise.all([...document.images].map(img => img.decode().catch(() => undefined))); });
      await screen.waitForTimeout(240);
      const markup = await screen.evaluate(() => {
        const escape = (s: string) => s.replace(/[&<>"']/g, char => ({
          '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&apos;',
        }[char] ?? char));
        const visible = (box: DOMRect) => box.width > 0 && box.height > 0 && box.bottom > 0 && box.top < 852;
        const opaque = (color: string) => color !== 'transparent' && color !== 'rgba(0, 0, 0, 0)';
        const chunks = ['<svg xmlns="http://www.w3.org/2000/svg" width="393" height="852" viewBox="0 0 393 852">'];
        function render(el: Element) {
          const css = getComputedStyle(el);
          const box = el.getBoundingClientRect();
          if (css.display === 'none' || css.visibility === 'hidden' || Number(css.opacity) === 0) return;
          if (!visible(box)) {
            // Modal portals can have zero-size wrappers around fixed-position content.
            if (!box.width || !box.height) for (const child of el.children) render(child);
            return;
          }
          if (el instanceof SVGSVGElement) {
            const clone = el.cloneNode(true) as SVGSVGElement;
            for (const [key, val] of Object.entries({ x: box.x, y: box.y, width: box.width, height: box.height })) clone.setAttribute(key, String(val));
            clone.setAttribute('color', css.color);
            chunks.push(new XMLSerializer().serializeToString(clone));
            return;
          }
          const filtered = css.filter !== 'none';
          if (filtered) chunks.push(`<g style="filter:${escape(css.filter)}">`);
          const border = parseFloat(css.borderTopWidth) || 0;
          if (opaque(css.backgroundColor) || border) {
            chunks.push(`<rect x="${box.x}" y="${box.y}" width="${box.width}" height="${box.height}" rx="${parseFloat(css.borderTopLeftRadius) || 0}" fill="${opaque(css.backgroundColor) ? css.backgroundColor : 'none'}" stroke="${css.borderTopColor}" stroke-width="${border}"/>`);
          }
          const source = /^url\("(data:image\/jpeg;base64,[A-Za-z0-9+/=]+)"\)$/.exec(css.backgroundImage)?.[1];
          if (source) {
            const id = 'photo-' + chunks.length;
            const radius = el.parentElement ? parseFloat(getComputedStyle(el.parentElement).borderTopLeftRadius) || 0 : 0;
            chunks.push(`<defs><clipPath id="${id}"><rect x="${box.x}" y="${box.y}" width="${box.width}" height="${box.height}" rx="${radius}"/></clipPath></defs>`);
            chunks.push(`<image href="${source}" x="${box.x}" y="${box.y}" width="${box.width}" height="${box.height}" preserveAspectRatio="xMidYMid slice" clip-path="url(#${id})"/>`);
          }
          const clips = [css.overflowX, css.overflowY].some(value => ['auto', 'scroll', 'hidden', 'clip'].includes(value));
          if (clips) {
            const id = 'overflow-' + chunks.length;
            const radius = parseFloat(css.borderTopLeftRadius) || 0;
            chunks.push(`<defs><clipPath id="${id}"><rect x="${box.x}" y="${box.y}" width="${box.width}" height="${box.height}" rx="${radius}"/></clipPath></defs><g clip-path="url(#${id})">`);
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
          if (clips) chunks.push('</g>');
          if (filtered) chunks.push('</g>');
        }
        render(document.body);
        return chunks.join('\n') + '\n</svg>\n';
      });
      const suffix = mode === 'dark' ? '-dark' : '';
      await writeFile(`docs/previews/${file}${suffix}.svg`, markup);
    }
    await page.close();
    await seeded.close();
  }
} finally { await browser.close(); }
