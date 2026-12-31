# Colored vinyl · Pattern and color guide

SPW Digital Disc v1.23.0 · [User guide](README_EN.md) · [中文](VINYL.md)

See the [English illustrated guide](../manual/SPW_Digital_Disc_v1.23.0_Guide_EN.pdf) in `manual/`. Page 4 compares the six motifs with a solid record. Page 5 shows the two color editors side by side and walks through Pick color.

## Where is Pick color?

> **Only Disc for this album lets you pick a color by hand or enter a hex code.**
>
> If the window title is **Default disc**, the bottom row of the Color tab shows only **Random** and **Match cover**. Play a track with album information, return to the plugin settings and open **Disc for this album → Colored vinyl → Color → Pick color**.

| Default disc | Disc for this album |
| --- | --- |
| ![Default disc, with Random and Match cover on the bottom row.](images/vinyl-color-default-en.png) | ![Disc for this album, with the Pick color eyedropper at the bottom right of the color grid.](images/vinyl-color-album-en.png) |
| Six presets, Random and Match cover apply to albums without their own settings. | The extra **Pick color** button is at the right end of the bottom row. Your choice applies only to this album. |

Click the cover to sample a color or enter a six-digit hex code such as `#603247` in the lower-left field. Click **Use this color** to return to the editor, then **Apply** to save.

## Try a color and pattern

**Start with an amber record.** Play a track with album information and no custom disc image. Open **Disc for this album → Colored vinyl** in the plugin settings. Choose **Amber gold** under **Color** and **Amber** under **Pattern**. Check the pairing at the bottom and click **Apply**. Click the album cover on the lyrics page to see the disc. Set exposure above zero. Colored vinyl works with Slide, Roll and both case styles.

## Compare all six patterns

The plugin rendered the seven samples below using one fictional cover and the same Amber gold base (`#FFAA16`). The letters identify the samples in this guide. **E is the solid reference**. Click the image to inspect the grooves at full size.

[![A Marble, B Feathered, C Fireworks, D Amber, E Solid, F Cloud and G Splatter](images/vinyl-patterns-en.png)](images/vinyl-patterns-en.png)

| Sample and menu label | What to look for | Suggested first color |
| --- | --- | --- |
| A · Marble | Long, winding ribbons of varying width | Jade green |
| B · Feathered | Fine rays that fan out and soften near the rim | Iris purple |
| C · Fireworks | Dense clusters of streaks of different lengths | Rose red |
| D · Amber | Curved veins and bright flecks suspended in a translucent base | Amber gold |
| E · Solid (no pattern) | An uninterrupted base color with grooves and reflections | Any preset |
| F · Cloud | Wisps of pale pigment with open areas of color | Ocean blue |
| G · Splatter | Dark drops near the label and narrow streaks toward the edge | Sakura pink |

Compare A and F for softer swirls. Compare B, C and G to see how fine rays, dense bursts and scattered droplets differ. Keep the color fixed while comparing patterns. **Amber gold is a color. Amber is a pattern.** Selecting Amber for the first time can supply Amber gold if you have yet to choose a color. An explicit color selection takes precedence.

## Where the choice applies

| Control | Scope | How to undo |
| --- | --- | --- |
| Default disc | All albums without an individual setting. Choose a preset, Random or Match cover | Select your previous style and click Apply. The factory choice is Cover CD |
| Disc for this album | The playing album only. This editor also lets you pick a color or enter a hex value | Use default clears the album override and restores inheritance |
| Pattern → Solid (no pattern) | Removes the motif while keeping the color and grooves | Select a pattern and click Apply |

The screenshot shows the **Pattern** tab under **Default disc**. For manual sampling, open the [album’s Color tab](#where-is-pick-color). The blue outline marks the selection. The bottom line shows Amber gold paired with Random. To reproduce D, click the first choice in the second row, **Amber**.

![Pattern editor with six motifs, Random and Solid above the selection summary and Apply button](images/vinyl-settings-en.png)

## Combine color and pattern independently

- **One pattern in different colors.** Select **Match cover** and **Marble**. The plugin samples the dominant colored area of the cover. If a valid grayscale cover has no reliable color, it picks a preset for that album.
- **One color in different patterns.** Pair **Amber gold** with **Pattern → Random**. The choice stays consistent across tracks on the same album. The pool contains all six motifs. Select Solid separately to remove the pattern.
- **A random color and pattern.** Choose **Random** on each tab. The color comes from six presets. **Random** and **Match cover** are mutually exclusive on the Color tab. Either can accompany a random pattern.
- **A specific detail on the cover.** Go to **Disc for this album → Colored vinyl → Color → Pick color**. Click or drag over the artwork, then fine-tune with the arrow keys. The preview updates on the right. Alternatively, enter a six-digit value such as `#F81449`. Click **Use this color** or press Enter. Choose a pattern, then click **Apply** in the style editor to save. Esc cancels sampling. Cancel in the editor discards the entire edit.

### Pick a color from artwork

![The picker samples a plum sky on the left. The disc on the right previews Marble with that color.](images/vinyl-picker-en.png)

The fictional sunset cover uses `#603247` for the sky. Select Marble and enter `603247` in the picker to try the same color. Click the pale sun for a lighter version. Click **Use this color**, then **Apply**.

With playback rotation enabled, the pattern and center label turn together after ejection or opening. Two opposing highlights bring out the circular grooves, including on solid records. Reflections, the tray and translucency can change perceived brightness. The swatch shows the base color.

## If the disc looks different

1. **Check exposure.** Zero shows only the cover. Try 100 in Slide or Roll, or remove the disc in the 360° viewer for a full view.
2. **Check the source in the custom artwork lookup dialog.** A numbered scan, a generic disc image or an embedded FLAC type 6 picture takes priority over generated styles. Try an album without a custom disc image. You can leave the original files in place.
3. **Check the album override.** If only one album ignores the default, change its style under **Disc for this album**, or choose **Use default** to follow the global selection.
4. **Save both steps.** **Use this color** returns to the editor. **Apply** saves the result. A preview marked Sample is temporary.
5. **Reframe only the center label** using [Cover cropping and disc framing](README_EN.md#cover-cropping-and-disc-framing). This leaves the outer pattern intact.

[Color picker details](README_EN.md#pick-a-color-for-the-current-album) · [Custom disc filenames](README_EN.md#where-to-put-custom-disc-images) · [Cases and the viewer](TRANSITION_STYLES.md#english) · [Booklets](BOOKLET_EN.md)
