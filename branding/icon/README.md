# GitLab Mobile launcher icon: Ember Glow

A round branch-and-merge graph (two nodes joined by a vertical stem, with a curved
branch that merges into a third node) with a light-to-green gradient
(`#A6F7D8` to `#18BD92`) on a deep green tile (`#0C3029` to `#06150F`, with a soft
`#18BD92` glow at the upper left). Adaptive icon, 108 dp canvas, artwork inside the
66 dp safe circle.

| File | What it is |
| --- | --- |
| `icon.svg` | Background and foreground composed (108 x 108). |
| `ic_launcher_background.svg`, `ic_launcher_foreground.svg`, `ic_launcher_monochrome.svg` | The three adaptive-icon layers. Masters for the VectorDrawables. |
| `ic_notification.svg` | Status-bar icon, derived from the monochrome layer (see below). |
| `icon-512.png` | The 72 dp visible window, full-bleed at 512 px (store/listing icon). |
| `preview.png` | Circle, squircle and rounded-square masks, plus 48 px light/dark/themed checks. |

## Provenance

The SVG layers and `icon-512.png` are taken unchanged from the approved Ember Glow logo
proposal (December 2026, direction 2, GitLab Mobile mark). They are not generated in
this repository. `preview.png` stacks the proposal's mask preview and its 48 px
legibility preview (the latter enlarged 2x with nearest-neighbour sampling, centred on
the mask preview's background colour). Replace them by copying new proposal output over
them.

## Android resources

`app/src/main/res/drawable/ic_launcher_{background,foreground,monochrome}.xml` are
generated from the three layer SVGs (108 x 108 dp viewport, gradients as `aapt:attr`
gradients). `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` wire them as
adaptive icon plus monochrome (themed icon) layer.

The app's `minSdk` is 24, so devices on API 24 and 25, which cannot read adaptive icons,
use the legacy `mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher.webp` (rounded square) and
`ic_launcher_round.webp` (circle). They are lossless renders of `icon-512.png` at
48, 72, 96, 144 and 192 px with the mask applied. They are not covered by `verify.sh`;
regenerate them from `icon-512.png` whenever it changes.

The home-screen widget header does not use the adaptive layers: the foreground alone is a
pale glyph that disappears on the white widget card. It shows the launcher tile instead,
`drawable-nodpi/widget_header_art.webp` (128 px, the 192 px legacy `ic_launcher.webp` resized
losslessly, so it is the same approved art with the same rounded-square mask), through
`drawable/widget_header_icon.xml`. On the dark card the tile is almost the card colour (1.1 to
2.0:1), so `drawable-night/widget_header_icon.xml` adds a 1 dp rim in the widget's secondary
text colour (8.6:1). Regenerate the webp when `mipmap-xxxhdpi/ic_launcher.webp` changes:
`magick mipmap-xxxhdpi/ic_launcher.webp -filter Lanczos -resize 128x128 -define webp:lossless=true drawable-nodpi/widget_header_art.webp`
(run in `app/src/main/res`).

## App lock screen

The app lock screen shows the same mark through `EmberGlowMark` (`ui/components/CommonComponents.kt`):
the background and foreground VectorDrawables, cropped to the 72 dp visible window in a 48 dp rounded
square, with the widget header's 1 dp rim in the dark theme. It reads the generated drawables, so it
follows the SVG masters. Rows that name a GitLab server keep the GitLab mark.

## Notification icon

`ic_notification.svg` is the status-bar (small) icon, generated into
`app/src/main/res/drawable/ic_notification.xml`. Unlike the layers above it is derived here:
it is `ic_launcher_monochrome.svg` scaled uniformly by 20/54 and centred in a 24 x 24 canvas,
so the glyph is 20 dp tall with 2 dp above and below (3.3 dp left and right), painted solid
white. Android uses only its alpha and tints it. No shape or proportion differs from the
mark; at this scale the stem and curve are 3.5 dp wide, so nothing needed thickening. If the
monochrome layer changes, redo the scaling: `tools/test_verify.py` compares the two
silhouettes and fails when they differ. `verify.sh` does not cover this drawable.

```
branding/icon/tools/build.sh    # SVG sources -> VectorDrawables (python3)
branding/icon/tools/verify.sh   # (no arguments) VectorDrawables -> SVG -> PNG, compared with icon-512.png
```

`tools/svg2vd.py` converts these sources (it accepts only what they use: `<path>` and
`<rect>`, solid or gradient fills and strokes, `stop-opacity`) and refuses anything else:
an unsupported element or attribute (`opacity`, `fill-opacity`, `transform`, `style`, ...)
is an error rather than being dropped, and so is a stroke width of zero or less.
`tools/vd2svg.py` is its independent inverse, so `verify.sh` renders the shipped
VectorDrawables rather than the masters: it rasterises background plus foreground over
the 72 dp window at 512 px with `rsvg-convert`, compares the result with `icon-512.png`
with ImageMagick (limit: RMSE 1 % of full scale, at most 2 of 255 on any channel from
8-bit alpha rounding) and checks that the monochrome layer has the same alpha silhouette
as the foreground. `vd2svg.py` renders `fillAlpha`, `strokeAlpha`, `fillType`, stroke
width, cap and join, and solid or linear/radial gradient paints. It decodes all four
Android colour literals (`#RGB`, `#ARGB`, `#RRGGBB`, `#AARRGGBB`) and rejects any other
form. Anything it does not render is an error rather than ignored: any attribute on
`<vector>` other than the size and viewport (so `alpha`, `tint`, `tintMode`,
`autoMirrored`, ...), any element other than `<path>`, and any path or gradient attribute
outside the list above (`tools:` design-time attributes are allowed). It also rejects what
Android itself cannot draw or inflate, so the SVG render never stands in for a different
result: a painted stroke whose `strokeWidth` is zero or omitted (Android draws a hairline,
SVG draws nothing), a radial gradient with a radius of zero or less, a gradient with fewer
than two `<item>` stops, and an `<item>` that has child elements. `verify.sh` takes no
arguments (the limit is fixed at RMSE 0.01) and fails when the reference is missing or
unreadable or the comparison gives no numeric result.

```
python3 -I branding/icon/tools/test_verify.py   # probes: hostile variants must be rejected
```

CI runs both in the job "Icon verifier (tests + render check)".
