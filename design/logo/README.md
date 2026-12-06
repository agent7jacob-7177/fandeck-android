# Launcher icon options (task 557)

Three adaptive launcher icon options for Jacob to choose from. **Jacob chose option 3 (Star player)
on 2026-12-06**; it is applied in `app/src/main/res/drawable/ic_launcher_*.xml` (task 557).

| Option | Idea | Background | Foreground |
|---|---|---|---|
| 1 Fanned hand | A hand of three cards fanned out, the front card with a star | Felt green `#14634A` | Foil cards, white front card, green star |
| 2 F card | A tilted green card with a bold F and a foil pip, a mint card behind | Linen `#F6FAF6` | Green card, white F, foil star |
| 3 Star player | A card with a generic head and shoulders under a star | Foil `#FFB86A` | Deep green card, white figure, foil star |

Each `option-N/` has `ic_launcher_background.xml`, `ic_launcher_foreground.xml` and
`ic_launcher_monochrome.xml`: VectorDrawables on the 108dp adaptive canvas, with everything that
matters inside the 66dp safe circle. The monochrome layer is its own drawing (cut-outs, no
overlapping colours) for Android 13+ themed icons. Colours come from `ui/theme/Theme.kt` and
`TableTokens.kt`. No crests, league marks or ball designs.

`preview.png` shows each option as a circle, a squircle and a themed (monochrome) icon at 48dp
(144px, xxhdpi) on a light and a dark wallpaper, plus a large squircle. It is rendered from the XML
files themselves, so it shows what they draw.

Regenerate both: `python3 design/logo/build_logo.py` (needs Pillow).

## Applying the chosen option (a later task)
Copy the three files of the chosen option into `app/src/main/res/drawable/` (replacing
`ic_launcher_background.xml`, a shape today, and `ic_launcher_foreground.xml`), add
`ic_launcher_monochrome.xml`, point `<monochrome>` in both `mipmap-anydpi-v26/ic_launcher*.xml` at
it, and drop `@color/ic_launcher_background` if nothing else uses it.
