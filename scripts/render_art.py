"""Generate original MOMENTO landscapes in a 108-unit coordinate system."""
from pathlib import Path
root = Path(__file__).resolve().parents[1]
res = root / "app/src/main/res"
for folder in (res / "mipmap-anydpi-v26", root / "site/art"):
    folder.mkdir(exist_ok=True, parents=True)
for name, sky, ridge, ink, x in [
    ("horizon","C87C4C","934629","43271E",54),
    ("dawn","E6A47A","B06947","623C34",42),
    ("dusk","AD8675","704C45","362827",66),
    ("forest","C0BC98","788563","384437",48),
]:
    layers = [
        (sky,"M27 81V51C27 15 81 15 81 51V81Z"),
        ("FFF2CA",f"M{x-8} 44a8 8 0 1 0 16 0a8 8 0 1 0 -16 0"),
        (ridge,"M27 52Q40 49 56 60L81 48V81H27Z"),
        (ink,"M27 72Q44 54 81 61V81H27Z"),
        ("FCE1B8","M56 61Q72 64 58 70Q48 74 66 81H45Q36 74 53 69Q67 65 56 61"),
    ]
    svg = ''.join(f'<path fill="#{c}" d="{d}"/>' for c,d in layers)
    (root/f'site/art/{name}.svg').write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="24 21 60 63">{svg}</svg>\n')
    paths = ''.join(f'    <path android:fillColor="#{c}" android:pathData="{d}"/>\n' for c,d in layers)
    (res/f'drawable/{name}.xml').write_text('<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'+paths+'</vector>\n')
(res/'mipmap-anydpi-v26/momento.xml').write_text('''<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/launch"/>
    <foreground android:drawable="@drawable/horizon"/>
</adaptive-icon>
''')
(res/'mipmap-anydpi').mkdir(exist_ok=True)
(res/'mipmap-anydpi/momento.xml').write_bytes((res/'drawable/horizon.xml').read_bytes())
