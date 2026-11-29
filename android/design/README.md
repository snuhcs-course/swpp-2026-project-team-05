# Native artwork sources

`brand-mark.svg` and `ic_brand_mark.xml` share the existing Home badge's diagonal
blue/lilac/rose palette and white F. The F outline is from Noto Serif Bold
(SIL OFL 1.1), matching the prior system-serif text badge. The font itself is not
bundled. `python3 android/design/generate_brand.py` regenerates the in-app vector
the padded native launch vector, and the adaptive launcher icon from that same
SVG. The launcher uses a full gradient background and a white F inside the safe
zone; its monochrome layer also contains only the F. Android 12+ fades its two
paths through a native animated vector; earlier versions use the static badge.

`home-utilities/` contains original SVG sources for the compact weather and
finance illustrations. Matching Android VectorDrawables live in `res/drawable/`
as `ic_weather_*` and `ic_utility_*`. Keep path geometry, gradients and stroke
widths aligned when editing either format. Weather illustrations retain their
own colors on both app themes; finance symbols use the interface's muted tint.
No generated raster, remote icon download or invented quote chart is required.
