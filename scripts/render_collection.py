"""Generate review-only art outside the APK. No model or media inputs."""
from pathlib import Path
from random import Random

directory = Path(__file__).resolve().parents[1] / "design" / "collection"
directory.mkdir(parents=True, exist_ok=True)
palettes = {
    "neutral": ("EAD4BC", "FCC77D", "9A806E", "4F453F"),
    "warm": ("EED1AC", "FFB654", "BE6B38", "603620"),
    "mono": ("DBDBDB", "FDFDFD", "898989", "383838"),
    "vintage": ("D2C69F", "EBC190", "9E7964", "564A42"),
}
for name, (sky, sun, stone, ink) in palettes.items():
    shapes = f'''<path fill="#{sky}" d="M0 0H320V400H0Z"/>
    <circle cx="206" cy="145" r="77" fill="#{sun}"/>
    <path d="M0 168Q82 222 320 152V400H0" fill="#{stone}"/>
    <path d="M0 192Q131 321 320 188V400H0Z" fill="#{ink}"/>
    <path d="M154 223Q263 253 181 287T237 400H74Q3 338 138 289T154 223Z" fill="#{sky}"/>
    <path d="M60 100q10 -7 20 3q8 -11 21 -10M108 60q8 -4 15 3q6 -10 15 -7" fill="none" stroke="#{ink}" stroke-width="4"/>'''
    (directory/f"study-{name}.svg").write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 400">{shapes}</svg>\n')

rng = Random(38)
dots = ''.join(f'<circle cx="{rng.randrange(128)}" cy="{rng.randrange(128)}" r=".65"/>' for _ in range(260))
(directory/'grain.svg').write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 128 128"><g fill="#30251d" opacity=".14">{dots}</g></svg>\n')
for name, symbol in {
    "reaction": "M80 114C-10 48 61 19 80 59C99 19 170 48 80 114Z",
    "milestone": "M80 30L91 66L127 80L91 93L80 130L69 93L33 80L69 66Z",
    "plan": "M36 58L60 76L80 42L100 76L124 58L112 108H48Z",
    "portrait": "M60 61a20 20 0 1 0 40 0a20 20 0 1 0 -40 0M42 117C45 73 115 73 118 117Z",
}.items():
    (directory/f"{name}.svg").write_text(f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 160 160">
    <defs><radialGradient id="light" cx=".35" cy=".2" r=".8">
    <stop stop-color="#f8c696"/><stop offset="1" stop-color="#b16b42"/></radialGradient></defs>
    <circle cx="80" cy="84" r="72" fill="#723e2a"/>
    <circle cx="80" cy="77" r="72" fill="url(#light)"/>
    <circle cx="80" cy="77" r="63" stroke="#ffe0bf" fill="none"/>
    <path d="{symbol}" fill="#80432d" transform="translate(0 3)"/>
    <path d="{symbol}" fill="#fff2ca"/></svg>\n''')
