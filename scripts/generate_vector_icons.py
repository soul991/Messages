from PIL import Image
import numpy as np
import os

im = Image.open(r'C:\Users\hyper\.gemini\antigravity\brain\c531f580-4bf7-4838-99cb-e33239c89979\.user_uploaded\media_1794597492153_f8a28e12.png').convert('RGBA')
arr = np.array(im)

def trace_boundary(mask):
    h, w = mask.shape
    start = None
    for y in range(h):
        for x in range(w):
            if mask[y, x]:
                start = (x, y)
                break
        if start:
            break
    if not start:
        return []
    
    dirs = [(0, -1), (1, -1), (1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0), (-1, -1)]
    cx, cy = start
    backtrack = 6
    contour = [(cx, cy)]
    
    while True:
        found = False
        for i in range(8):
            d_idx = (backtrack + i) % 8
            dx, dy = dirs[d_idx]
            nx, ny = cx + dx, cy + dy
            if 0 <= nx < w and 0 <= ny < h and mask[ny, nx]:
                cx, cy = nx, ny
                contour.append((cx, cy))
                backtrack = (d_idx + 5) % 8
                found = True
                break
        if not found or (cx, cy) == start:
            break
        if len(contour) > 2000:
            break
    return contour

def rdp(points, epsilon):
    if len(points) < 3:
        return points
    p1 = np.array(points[0])
    p2 = np.array(points[-1])
    line_vec = p2 - p1
    line_len = np.linalg.norm(line_vec)
    if line_len == 0:
        dists = [np.linalg.norm(np.array(p) - p1) for p in points]
    else:
        line_unit = line_vec / line_len
        dists = []
        for p in points:
            pv = np.array(p) - p1
            proj = np.dot(pv, line_unit)
            proj_pt = p1 + proj * line_unit
            dists.append(np.linalg.norm(np.array(p) - proj_pt))
    dmax = max(dists)
    index = dists.index(dmax)
    if dmax > epsilon:
        res1 = rdp(points[:index+1], epsilon)
        res2 = rdp(points[index:], epsilon)
        return res1[:-1] + res2
    else:
        return [points[0], points[-1]]

blue_mask = (arr[:, :, 2] > 180) & (arr[:, :, 0] < 100) & (arr[:, :, 3] > 80)
orange_mask = (arr[:, :, 0] > 180) & (arr[:, :, 2] < 100) & (arr[:, :, 3] > 80)

bc = rdp(trace_boundary(blue_mask), 0.35)
oc = rdp(trace_boundary(orange_mask), 0.35)

def make_svg_path(pts, target_size, target_view):
    scale = target_size / 62.0
    ox = target_view / 2.0 - 31.5 * scale
    oy = target_view / 2.0 - 31.5 * scale
    d = []
    for i, (x, y) in enumerate(pts):
        nx = round(x * scale + ox, 2)
        ny = round(y * scale + oy, 2)
        if i == 0:
            d.append(f'M{nx},{ny}')
        else:
            d.append(f'L{nx},{ny}')
    d.append('Z')
    return ''.join(d)

blue_108 = make_svg_path(bc, 62.0, 108.0)
orange_108 = make_svg_path(oc, 62.0, 108.0)

blue_24 = make_svg_path(bc, 20.0, 24.0)
orange_24 = make_svg_path(oc, 20.0, 24.0)

# 1. ic_launcher_foreground.xml
with open(r'app\src\main\res\drawable\ic_launcher_foreground.xml', 'w') as f:
    f.write(f'''<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#1B6EF3"
        android:pathData="{blue_108}" />
    <path
        android:fillColor="#E86E00"
        android:pathData="{orange_108}" />
</vector>
''')

# 2. ic_launcher_monochrome.xml
with open(r'app\src\main\res\drawable\ic_launcher_monochrome.xml', 'w') as f:
    f.write(f'''<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="{blue_108}{orange_108}" />
</vector>
''')

# 3. ic_splash_logo.xml
with open(r'app\src\main\res\drawable\ic_splash_logo.xml', 'w') as f:
    f.write(f'''<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="160dp"
    android:height="160dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#1B6EF3"
        android:pathData="{blue_108}" />
    <path
        android:fillColor="#E86E00"
        android:pathData="{orange_108}" />
</vector>
''')

# 4. ic_stat_message.xml
with open(r'app\src\main\res\drawable\ic_stat_message.xml', 'w') as f:
    f.write(f'''<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="{blue_24}{orange_24}" />
</vector>
''')

print('All vector drawables updated successfully!')
