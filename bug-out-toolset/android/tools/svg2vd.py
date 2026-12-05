"""Convert Da Vinci v3 single-path 24dp SVG icons to Android VectorDrawables, validating each."""
import re, sys, os, xml.etree.ElementTree as ET
src, dst = sys.argv[1], sys.argv[2]
ok = []
for f in sorted(os.listdir(src)):
    if not f.endswith('.svg'): continue
    root = ET.parse(os.path.join(src, f)).getroot()
    ns = '{http://www.w3.org/2000/svg}'
    paths = root.findall(f'.//{ns}path')
    vb = root.get('viewBox', '0 0 24 24').split()
    assert len(paths) == 1, f'{f}: expected 1 path, got {len(paths)}'
    p = paths[0]; d = p.get('d'); assert d and re.match(r'^\s*[Mm]', d), f'{f}: bad d'
    assert not re.search(r'[^MmLlHhVvCcSsQqTtAaZz0-9eE.,\s+-]', d), f'{f}: unexpected path chars'
    ft = 'evenOdd' if p.get('fill-rule') == 'evenodd' else 'nonZero'
    name = 'ic_' + f[:-4].replace('-', '_')
    open(os.path.join(dst, name + '.xml'), 'w').write(
        f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" '
        f'android:viewportWidth="{vb[2]}" android:viewportHeight="{vb[3]}">\n'
        f'  <path android:fillColor="#FF000000" android:fillType="{ft}" android:pathData="{d}"/>\n</vector>\n')
    ok.append(f'{name} ({ft})')
print(len(ok), 'icons OK:', ', '.join(ok))
