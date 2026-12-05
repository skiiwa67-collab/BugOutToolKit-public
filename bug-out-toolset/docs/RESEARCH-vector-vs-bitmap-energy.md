# Vector vs bitmap energy: Bug-Out encyclopedia diagrams (enc_10 test, 2026-10-13)

## Plain answer
For a static encyclopedia diagram, the format barely affects battery. Once the screen is drawn, Android renders 0 new frames whether it's a vector or a PNG, so the steady-state cost is just the backlight. The Moto G stylus 2022 has an LCD panel, so dark pixels do not save power on it; screen brightness is what matters. Recommendation: use VectorDrawable. Its file is about 22–46× smaller, it stays sharp at any size and it's easy to recolor for a one-color minimal-power mode. Keep diagrams simple, because a vector costs a few ms extra on first draw.

## Device
moto g stylus (2022), codename "milan", Android 12, 1080×2460, density 446. Its panel is IPS LCD (backlit), not OLED. On this phone a black background saves ~0 power. Dark theme still helps readability at low brightness and saves real power on OLED phones, so keep it as the default.

## Method
- Throwaway APK `com.bugout.vtest` (debug build, no permissions, built by hand) showed enc_10 full screen in 3 modes:
  - `vec`: Da Vinci's enc_10 VectorDrawable on black
  - `dark`: 1080×1080 PNG, black background
  - `light`: 1080×1080 PNG, white background, full-color
- Brightness was fixed at 128/255 manual, then restored to auto.
- Each mode had 3 cold launches (`am start -S -W`), then 60 s idle on screen. Measured: `/proc/pid/stat` CPU ticks, `dumpsys gfxinfo` and `dumpsys meminfo`.
- The APK was uninstalled afterward (verified gone). Nothing else was touched.

## Results
| | VectorDrawable | Dark PNG | Light PNG |
|---|---|---|---|
| File size in APK | 2,842 B xml (1,292 B compressed) | 63,208 B (WebP lossless 20,188 B) | 61,769 B (WebP 20,110 B) |
| Drawable load (ms, 3 runs) | 5.8 / 15.6 / 11.5 | 22.2 / 22.4 / 26.3 | 25.1 / 27.6 / 23.9 |
| Cold start to first frame, TotalTime (ms) | 830*, 579, 610 | 585, 549, 562 | 548, 525, 593 |
| onCreate to first post (ms) | 419*, 293, 287 | 281, 262, 267 | 234, 244, 264 |
| Frames rendered during 60 s steady state | **0** | **0** | **0** |
| CPU during 60 s steady state | 52 ticks (0.52 s)** | 9 ticks | 8 ticks |
| Total PSS (KB) | 41,317 | 37,696 | 37,059 |

\* First launch after install, which adds dex/cache warm-up.
\** Vector was the first mode tested, so this likely includes post-install JIT/profile work. There were 0 frames, so no redraw happened. Treat it as noise until a re-run in a different order confirms it.

## Interpretation
- **First draw:** the PNG decodes more slowly (~22–27 ms vs ~6–16 ms), but the vector has to be rasterized on first draw. End to end, the vector was ~20–40 ms slower to show (single-digit percent of startup). That's a one-time cost per screen, and Android caches the rasterized bitmap after that until the size or tint changes.
- **Steady state:** 0 frames for every format. A static screen costs the display and backlight, not the image format.
- **Pixels:** on this LCD the backlight is the cost, so lower brightness saves power and black pixels don't. On OLED phones, power scales with lit pixels, so a dark theme saves a lot and the format still doesn't matter.
- **Memory:** the vector process used ~4 MB more PSS in this run (it was the first run, so this is a soft number). Either format is small.
- **Docs:** Android's guidance says VectorDrawable caches its rasterization, keeps vectors small (≤200×200 dp recommended) and simple, and avoids animating them. Bitmaps cost decode time and memory scales with pixels.

## Limits
- Battery level was 100% on USB power, so batterystats/power-rail energy (mAh) was not meaningful and wasn't used. CPU ticks and frame counts stand in for energy.
- No external power meter was used. Display power (the dominant cost) wasn't measured directly; panel type comes from the model specs.
- One diagram, 3 launches per mode and one 60 s window, so the numbers are small-sample.

Files: `/workspace/bugout-sec/vtest/` (source, APK, PNG/WebP).
