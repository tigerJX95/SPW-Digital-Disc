# SPW Digital Disc

[中文](README.md) · [English](README_EN.md) · [v1.23.0 changes](CHANGELOG_EN.md)

> **Offline guides**　Open `manual/` in the extracted bundle or source archive. The [illustrated guide](../manual/SPW_Digital_Disc_v1.23.0_Guide_EN.pdf) covers booklets and back covers on pages 2–3, vinyl patterns and color picking on pages 4–5, and page jumps and disc priority on page 8. The [Mp3tag and FLAC guide](../manual/SPW_Digital_Disc_Mp3tag_FLAC_EN.pdf) explains picture types 0–20 and how the plugin chooses artwork. Both guides are also available in Chinese.

Click an album cover in Salt Player to reveal a CD, black or colored vinyl, or an open reel. Choose a record case to browse the track list and read scanned pages alongside the disc.

## v1.23.0

| Task | Start here |
| --- | --- |
| [Open your first case](#installation-and-use) | Ejection and packaging → Record case. Choose a jewel case or a gatefold |
| [Jump to a booklet page](BOOKLET_EN.md#jump) | Click the page counter at the lower left, then choose a number. Use the top arrows for groups of 16. |
| [Read a booklet or view the back cover](BOOKLET_EN.md) | Put an image in `Booklet/01.jpg`. The book is at the bottom of the track panel. The back cover is at the top right |
| [Add pictures to FLAC in Mp3tag](FLAC_EN.md) | Use 3 for the front, 4 for the back, 5 for each booklet scan and **Media (6)** for the CD. [Check lookup order](FLAC_EN.md#priority) |
| [Prefer a disc embedded in FLAC](FLAC_EN.md#priority) | Settings → Custom disc artwork lookup order → FLAC embedded first → Confirm. External files come first by default |
| [Compare six colored vinyl patterns](VINYL_EN.md) | Disc style → Colored vinyl → Color and Pattern. Choose a fixed motif, Random or Solid |
| [Pick a color or enter a hex code](VINYL_EN.md#where-is-pick-color) | Only in **Disc for this album → Colored vinyl → Color → Pick color** |
| [Take out a disc](TRANSITION_STYLES.md#english) | Click 360° above the case, then the center disc button. Click again to put it back |
| [Keep multiple discs in one folder](#where-to-put-custom-disc-images) | Pair audio filenames containing `CD1` and `CD2` with `disc1.jpg` and `cd2.png`. The prefixes can differ |
| [Adjust just the center label](#cover-cropping-and-disc-framing) | Disc framing → Vinyl → Adjust separately |
| [Check defaults and artwork sources](#settings) | Review the ten settings. See [Troubleshooting](#troubleshooting) if the native view remains |

## Installation and use

Import `SPW_Digital_Disc_v1.23.0.spmod` into Salt Player. If you downloaded the ZIP bundle, extract it first. Only the plugin file is required.

The Microsoft Store, Windows Steam and Linux Steam editions use the same `SPW_Digital_Disc_v1.23.0.spmod`. Compatibility depends on the interfaces the player provides. Installing the package requires no separate Java or build tools.

1. In the player's mod or plugin manager, import the local `.spmod`. Enable a single copy of **SPW Digital Disc**. Existing settings carry over.
2. Grant `class-transform` and `library-read`. Enable the plugin, fully quit the player, restart it and verify that the manager shows `1.23.0`. Quit from the tray if closing the window merely hides it.
3. Play a track from a local drive or accessible network share. Click the playback bar to open the primary lyrics page. Click the album cover to open the secondary display. The initial settings are Slide and 50% exposure.
4. For a case, open **出碟动画与包装** (Ejection and packaging), choose Record case, select a package and confirm. Go back to the lyrics page and click the cover again. Exposure at zero shows only the cover.

### Collapse the player or retract the disc

| Action | What you see next |
| --- | --- |
| Collapse a fully open disc or case directly to the library | Reopen the same track or CUE segment from the playback bar. The open display rises and scales with the background. It keeps its angle while paused and skips a second ejection |
| Retract the disc first by clicking it, or click an empty area inside the case to close it | The cover settles at its original size and position on the lyrics page. Move the pointer back over it to resume hover effects. Click it to play the full opening animation |
| Change tracks, CUE segments, packaging or exposure, or leave during the transition | The previous open view no longer applies. The 360° viewer and player restarts also do not restore it |

### Choose a disc and motion

- **Cover CD** uses a copy of the artwork with a glass rim, a center hole and narrow silver rings. When neither a cover nor disc artwork is available, the native placeholder accompanies a blank silver disc.
- **Black and colored vinyl** share fine grooves. For colored vinyl, choose the base color and motif separately. With playback rotation on, the label and pattern turn together. [Compare patterns](VINYL_EN.md)
- **Open reel** accepts a cover or a solid finish. Pick silver, champagne gold, orange, ivory, graphite, wine red or Random. Silver is the default.
- **Custom artwork** uses external files first by default. You can give the current FLAC’s Media picture (type 6) priority. If neither source works, the plugin uses the album style, then the default style. Transparent PNGs keep their holes and transparency. The original files stay untouched.
- **Slide and Roll** let you return by clicking the cover or disc, including mid-animation. Non-square covers keep their proportions. The disc emerges from the visible edge. The reflection follows both images. Rapid track changes settle on the final selection. [Motion and viewer controls](TRANSITION_STYLES.md#english)
- **Record case** shows the full tray at any positive exposure. Use the track panel to select tracks and the booklet to read scans. The open case and 360° viewer share the packaging, disc and back cover.

## Cases and booklets

Slide is the default. Open **Ejection and packaging**, select **Record case**, then choose the clear jewel case or the gatefold. The clear case is selected the first time. Confirm, set exposure above zero and open the cover again from the lyrics page. Selecting Slide or Roll keeps the last case choice for later.

The inner and outer spines pick up colors from the cover. Monochrome covers use shades of gray. The original paper color is used when no cover is available. Click the disc or an empty area inside the case to close it.

### Read your first booklet

1. Place a JPG, JPEG or PNG in the album’s `Booklet` folder. If you already have images in `内页` or `Artwork`, keep the existing names. Set exposure above zero and select Record case.
2. Play a track, open the lyrics page and click the album cover. When the lid is fully open, click the book at the bottom center of the left panel.
3. Use the arrows to turn pages, or click the page counter at the lower left and choose a number. For example, click `1 / 13` and select `10` to open page 10. Scroll over the image to zoom or double-click a detail. Drag with the left button when enlarged. Click the bottom list button to return to tracks.
4. The upper-right picture buttons show the back cover and front cover. Their list button is separate from the one below the booklet.

**Folder order.** The reader checks `Booklet`, `内页` and `Artwork` in order and uses the first group with a readable page. All three accept arbitrary names. Numbered scans come first, with `彩页2.jpg` before `彩页10.jpg`. Unnumbered images, including spine art and spectrograms, follow. Loose images next to music still need a name such as `booklet-01.jpg` or `内页02.png`. See [folder selection and sorting](BOOKLET_EN.md).

![Look for the book at the bottom center of the left track panel](images/booklet-tracks.png)

[Booklet placement, navigation, zoom, 360° viewing and troubleshooting](BOOKLET_EN.md)

The track list, scans and cover pictures have different controls. A `back.jpg` file next to the audio adds the back-cover button. The book appears when a readable booklet page is available.

| View | How to navigate | Return |
| --- | --- | --- |
| Tracks | Use the bottom arrows for track pages. Hover over a long title to scroll it | Click the disc to close |
| Booklet | For multiple scans, use the bottom arrows or click the page counter to choose a page in groups of up to 16. Double-click for 2× or fit, use the wheel for 1–8× and drag to pan | Click the list icon at the bottom center |
| Front or back cover | Use the picture button at the top right to switch sides when a back cover exists | Click the rightmost list icon at the top |
| 360° viewer | Open the case to see the selected page in full. Drag and scroll to control the case. A removed disc stays front-facing | Use Return at the far right to read or select tracks again |

### Tracks, disc numbers and playback scope

- **Browse and play.** Use the arrows at the bottom center to turn pages. Tracks follow the original numbering on each disc. The current track is highlighted. With a compatible version of CUE for Salt Player, select a cue track to jump to its start.
- **Long track names.** On the open track page, the playing title starts scrolling after a short pause if it exceeds the column width. Hovering another overflowing title gives it priority. Move away to return to the playing row.
- **Shared folders.** Within an album, disc tags above 1 take priority. Otherwise the booklet checks a numbered subfolder and then a `CD`, `Disc` or `Disk` number in the audio filename. Cue entries inherit the physical disc number. Years, plain track numbers and repeated titles do not identify a disc.
- **Playback scope.** Once the album queue is active, previous, next, automatic advance and shuffle stay within the album. Returning to the primary page restores the full library in Songs order, preserving the current position, pause state and playback mode.
- **Rotation.** When playback rotation is on, changing tracks, cue tracks or discs within one album preserves the current angle. A different album starts upright. The disc holds its angle as the case closes on entry to the 360° viewer. It also stays still while you open, close or reverse the lid. After the first fully open frame has been drawn, the disc waits at least 80 ms and then accelerates to the selected speed over about 240 ms. The disc stays still when playback is paused. The angle has no effect on the audio start position.

### Spines, back cover and disc removal

Open the case to see the inner strip. Turn the closed case sideways in the 360° viewer for the outer spine. Both use the cover palette independently of the vinyl color. [Compare seven examples for both packages](images/cases-spines-en.png).

- **360° view.** With the disc in the case, the toolbar shows Reset, Open or Close, Take Out or Put Back, Fit or Restore Zoom, and Return. Drag to turn the case and scroll to zoom the case. The lid keeps the selected zoom as it opens. The upper inset stays clear and the case shows through transparent areas of the controls below. Select the magnifying glass to fit the case at 50% of its default size.
- **Disc view.** The viewer shows the front of the disc and three buttons for Close, Put Back and Return. Reverse the motion at any time with the middle button. Close or Return puts the disc back first. Inspecting the disc leaves the track and playback position unchanged.

External back covers use the basenames `back` and `封底`, in that order. Each accepts PNG, JPG and JPEG, case-insensitively. Legacy Chinese filenames remain valid. Numbered disc folders share artwork from the parent directory, followed by the current disc folder and the embedded FLAC back cover.

### Add pictures to FLAC in Mp3tag

In Mp3tag for Windows, select the actual `.flac` file. Right-click the picture area in the Tag Panel and choose **Add cover…**. Check which picture is displayed, then right-click it and choose **Set cover type**. Set each picture separately and press **Ctrl+S** to save.

| Picture | Mp3tag type | How the plugin uses it |
| --- | --- | --- |
| Front cover | Cover (front) · 3 | Framing preview. Salt Player supplies the main playback cover |
| Back cover | Cover (back) · 4 | Stacked pictures at the top right of the track panel |
| Lyrics or liner notes | Leaflet page · 5 | One page per scan in the order stored |
| **CD face** | **Media · 6** | **Custom CD on the right, with PNG transparency preserved. No booklet page is added** |
| Record label or studio logo | Publisher / studio logo · 20 | An extra after the booklet scans, accessible from the page picker |

**The disc, back cover and booklet have independent lookups.** The custom disc order setting applies only to the CD. By default the plugin tries a matching numbered file, a generic file, then type 6. Choose FLAC embedded first to move type 6 ahead of both files. External back covers take priority over type 4. A readable external booklet supplies the whole book, even if it contains just one scan. Otherwise, type 5 pages come first, followed by artist photos, live shots, illustrations, record label logos and other extras in file order. File icons (1 and 2) and band or artist logos (19) are skipped.

For example, `cd.png` beside the audio still allows an embedded back cover and booklet. A disc saved as Other (0) can appear among the extras. Change its picture type to **Media**. Editing the description alone has no effect.

[Mp3tag instructions and all 21 types](FLAC_EN.md) · [Mixed sources and multi-disc examples](FLAC_EN.md#examples) · [Offline PDF](../manual/SPW_Digital_Disc_Mp3tag_FLAC_EN.pdf)

[Illustrated booklet guide](BOOKLET_EN.md) · [Motion, 360° controls and package details](TRANSITION_STYLES.md#english)

## Vinyl colors and the cover picker

> **Only Disc for this album lets you pick a color by hand or enter a hex code.**
>
> If the window title is **Default disc**, the bottom row of the Color tab shows only **Random** and **Match cover**. Play a track with album information, return to the plugin settings and open **Disc for this album → Colored vinyl → Color → Pick color**.
>
> Click **Use this color**, then **Apply**. Only this album changes. [Compare the two windows](VINYL_EN.md#where-is-pick-color)

Both editors let you choose a color and pattern in either order for **Colored vinyl**. Check the pairing and click **Apply**. For an easy first pairing, choose **Amber gold** under Color and **Amber** under Pattern.

[![Six colored vinyl motifs with one solid reference, all in Amber gold](images/vinyl-patterns-en.png)](VINYL_EN.md)

| Sample | Texture | Sample | Texture |
| --- | --- | --- | --- |
| A · Marble | Broad winding ribbons | B · Feathered | Soft rays radiating outwards |
| C · Fireworks | Dense bursts of color | D · Amber | Dark veins in a luminous base |
| F · Cloud | Wisps with clear spaces | G · Splatter | Droplets and long streaks |

**E is Solid (no pattern).** It keeps the color, grooves and reflections. When rotation is on, the label and pattern turn together. Opposing highlights bring out the grooves. [Compare patterns, controls and suggested pairings](VINYL_EN.md)

**Random and Match cover are mutually exclusive.** Selecting either one on the Color tab clears the other. To follow album art, open **Default disc (默认盘面样式) → Colored vinyl → Color** in plugin settings. Select **Match cover** and click **Apply**. If the album already has its own disc style, make the change in **Disc for this album**.

| What you want | Choose on the Color tab | How the color is chosen |
| --- | --- | --- |
| A consistent color | One of six presets | Ocean blue, Jade green, Amber gold, Iris purple, Sakura pink or Rose red |
| A random choice for each album | Random | Picks from the six presets without sampling the cover. Tracks on the same album keep that color until you restart the player |
| A color that matches the cover | Match cover | Skips black, white and gray areas and samples the largest group of similar colors. The result can fall outside the six presets |
| A specific detail on the cover or a hex code | Pick color (this album only) | Saves the sampled color for this album only, including after a restart |

**When does Match cover use a random color?** Only when the plugin reads a valid cover, identifies it as grayscale and finds no reliable color. It picks one of the six presets for that album for the session. **Match cover** stays selected. Loading, unreadable and fully transparent images do not trigger this fallback. Upgrading preserves an existing Random selection. Select Match cover explicitly to switch.

**Pattern selection is independent.** Choose **Color → Match cover** with **Pattern → Random** to pair the cover color with one of the six patterns. Choosing **Solid (no pattern)** keeps the current color.

### When to pick a color by hand
![Picking the sky color for Marble. Click Use this color and then Apply.](images/vinyl-picker-en.png)

Choose **Match cover** for the dominant color of the artwork. Choose **Pick color** to sample a specific detail.

- **Red lettering on a dark cover.** Move the pointer to the middle of a thick stroke. Use the magnifier to check that the center square is entirely red.
- **A pale yellow sleeve against a white background.** Click an evenly lit area of the fabric, away from bright highlights and deep folds.
- **A gray record for a black-and-white photo.** Click the shade of gray you want. The picker keeps that gray and skips the random fallback.

### Pick a color for the current album

1. Play a track with album information and cover art. In the plugin settings, open **Disc for this album (当前专辑盘面样式) → Colored vinyl → Color → Pick color**. The **Default disc** editor offers the six presets, Random and Match cover.
2. Click the full cover on the left or hold the left mouse button and drag. The center square of the magnifier marks the sample. Use the arrow keys to fine-tune the position. The swatch and hex value appear at the bottom left, and the disc on the right updates as you move. You can also type a six-digit hex color such as `#F81449` or `f81449` in that field. Pressing Enter there has the same effect as **Use this color**.
3. Click **Use this color** to return to the editor. Choose **Pick color** again to resample or switch to **Pattern** to compare finishes. Your selection is still a draft.
4. Click **Apply** in the editor to save both the color and pattern for this album. Your defaults and other albums stay unchanged.

Press Esc or click **Cancel** in the picker to keep the previous selection. **Cancel** in the editor discards all unsaved edits.

- **Keep the pattern and return to automatic color.** In the album editor, select **Color → Match cover** and click **Apply**.
- **Restore the entire default style.** In **Disc for this album**, click **Use default**. This clears the album’s disc style override, including its color and pattern.

### If playback looks different

- **One album ignores the default color.** Check Disc for this album. The player uses available external or embedded custom disc artwork first, then the album style, then the default style.
- **The picker is unavailable.** Wait for the cover to load and try a visible part of the artwork. With Match cover, a thumbnail marked **Sample** shows a temporary color that the plugin never saves.
- **The same hex value looks lighter or darker.** The picker samples a cover preview up to 480 pixels on its longest side. The 512-pixel disc preview uses the album’s label framing. Grooves, reflections, pattern transparency and the background affect the appearance during playback.

All six fixed patterns can match the cover. You can choose **Color → Match cover** before or after selecting Amber. Both appearance editors support English, Simplified Chinese and Traditional Chinese.

**Each pigment layer uses 18% transparency.** Amber with Amber gold combines two matching resin layers in one calculation. About 3.2% of the background shows through the body, keeping the gold highlights and honey-colored folds consistent on light backgrounds and dark trays. The player still draws one pigment layer. Other dyes use a single layer. Old slider values are ignored.

## Results Showcase

https://github.com/user-attachments/assets/8a289172-d79b-4e2e-9ba2-c7dc9ee5d86c

### Rotating Disc Animation, Album Logo, Artist Signature

https://github.com/user-attachments/assets/e3941598-958a-4aa5-a392-ae91a96079f2

### Record case animation

https://github.com/user-attachments/assets/0a2ee3b3-1307-43c8-88de-8587d2932951

### Gatefold carton and lyric insert display
https://github.com/user-attachments/assets/530c2996-f9c8-428e-955b-a6bf395c8d31


## Cover cropping and disc framing

Open **封面裁切与盘面取景** (Cover Cropping and Disc Framing) in the plugin settings. Both tabs change how artwork appears on the secondary display. The original artwork file stays intact.

The editor opens centered in the visible part of the player. Drag the empty space between the tabs and **Go to Playing Album** to move it. The album picker opens beside the editor. Opening or closing the list keeps the preview and footer buttons in place. The list prefers the right side and uses the left side or the screen edge when space is limited. Click the same button, now labeled **收起列表** (Hide List), or press Esc in the list to hide it.

The window opens with a preview of the album currently playing. After playback moves to another album, click **定位正在播放的专辑** (Go to Playing Album) at the upper right of either tab to switch the preview and edit that album. If the next track is on the same album, the button reloads that track's cover. Each album keeps its own draft until you click **Confirm** to save them together.

The preview can reuse the current cover loaded by the player. For a new lookup, the editor tries external artwork first, then embedded FLAC front covers (type 3), then the library cover. It checks the track folder for JPG, JPEG, PNG, or WebP files with the same name as the audio file or album, or named `cover`, `folder`, `front`, or `album`. For example, with untagged FLAC files and a `Folder.PNG` in the same folder, the album thumbnail and editor preview can both read that image. Tracks in numbered disc folders such as `CD1` or `Disc 1` can also use artwork one level up if the sampled track folders have no usable cover. For example, `THE BEST OF 2008/CD1/01.flac` can use `THE BEST OF 2008/folder.jpg` even when the album tag differs from the folder name. If the root contains `Intro.flac` and `Single.png` and the disc folder contains `CD1/Single.flac`, the preview can use the shared `Single.png`. An available `CD1/folder.png` takes priority over that shared image. Ordinary track folders are searched locally. After adding or replacing an image, click **重新读取封面** (Reload Cover).

For thumbnails and framing previews decoded from embedded artwork or external files, the editor checks the source image. It accepts up to 32 MiB per file, 8192 pixels per side, and 16,777,216 pixels in total. A 4000 × 4000 cover fits the dimensions limit. A 5000 × 4000 cover is skipped and the search continues with the next available cover for that album.

| What to adjust | Where to set it | Scope |
| --- | --- | --- |
| Large cover on the left | White-border trimming in **大封面** (Large Cover) | Global setting for large covers on the secondary display |
| Disc artwork using the same crop | **盘面取景 → 取景方式 → 跟随大封面** (Disc Framing → Framing Method → Follow Large Cover) | The current disc inherits the large-cover crop and follows future changes to it |
| Disc artwork with its own composition | **盘面取景 → 取景方式 → 单独调整** (Disc Framing → Framing Method → Adjust Separately) | Saved per album and disc artwork type. Uses the original artwork with its own crop |

### Trim white borders or frame a disc separately

- **Large Cover** has white-border trimming off by default. **自动裁切对边** (Auto-trim Opposite Edges) detects pairs of left and right or top and bottom borders. **仅裁右侧白边** (Trim Right White Border Only) first checks for continuous near-white borders on both sides, then trims the right side. Edges with strong color casts, text, or artwork may be kept. When the trimmed image is substantially wider or taller than a square, the large cover keeps the cropped aspect ratio.
- The Large Cover preview displays the image whenever the cover is available. When the selected rule finds nothing to trim, the preview shows the original with an explanation. If artwork is unavailable, click **重新读取封面** (Reload Cover).
- **Adjust Separately** lets you crop four edges, zoom, and position the image. The first time you select it, the current large-cover crop is used as a starting point. Further adjustments are saved independently for CD artwork, the vinyl center label, or album-cover open-reel tape. The center label can apply to black vinyl, colored vinyl, or both.
- **去成对白边** (Trim Paired White Borders) detects paired white edges on the original image and replaces the four crop values for the current disc. The large-cover setting stays intact, and the two crops never accumulate. Use the four crop sliders to remove colored borders. To make the disc follow future large-cover changes again, select **Follow Large Cover**.

For example, to keep the white border on the large cover and show only the artwork on the colored vinyl label, set **Large Cover** trimming to **Off**. Under **Disc Framing**, choose vinyl, **Adjust Separately**, and colored vinyl as the target. Click **Trim Paired White Borders**, then use the preview to adjust zoom and position. Any available custom disc image takes priority for the disc on the right.

### Edit one album at a time in the same window

1. Click **选择专辑** (Select Album) and search by album or artist. The field accepts Chinese text from your input method. Click an album to open its disc framing while playback continues.
2. Choose a disc type and **Adjust Separately**. You can start with **Trim Paired White Borders**, then use the circular preview to adjust the crop, zoom, and position for that album. For a tall cover, use **保留构图** (Preserve Composition) to check how much of the subject and title fits.
3. Select the next album to keep editing. The editor keeps the current preview while the next cover loads, then updates the album name and preview together. If you select several albums quickly, the last selection takes effect.
4. Click **Confirm** to save the framing for each album you edited, or **Cancel** to discard the drafts.

## Where to put custom disc images

> [!IMPORTANT]
> **External disc images and audio must be regular files in the same folder.** The folder can be on a local drive, a mapped network drive, or an accessible UNC share. Artwork lookup skips symbolic links to either file.
>
> Slide and Roll can show the default disc after about two seconds on a slow share. In case mode, the previous image may stay visible on the same disc. A change of disc number waits for the new result.

For example, use `D:\Music\Album\cd.png` alongside `D:\Music\Album\01.flac`, or `\\NAS\Music\Album\cd.png` alongside `\\NAS\Music\Album\01.flac`.

| Default order for generic images | Filename |
| --- | --- |
| 1 | `cd.png` |
| 2 | `cd.jpg` |
| 3 | `disc.png` |
| 4 | `disc.jpg` |

**Multiple discs in one folder.** Keep the WAV files, their CUE sheets and the images together. The plugin checks for an explicit disc number of 2 or higher from Salt Player, then a numbered disc folder, then a disc marker in the physical audio filename. Tracks on the same WAV share the same disc face.

| Audio file | Example matching images (choose one) |
| --- | --- |
| `[Album CD1](2003)[WAV].wav` | `disc1.jpg`, `CD1.jpg` or `cd01.png` |
| `[Album CD2](2003)[WAV].wav` | `disc2.jpg`, `CD2.png` or `Disc 02.jpg` |
| `Concert Disc 10.flac` | `disc10.png` or `CD10.jpg` |

Use CD, Disc or Disk in any letter case and a number from 1 to 999 with up to three digits. Spaces, periods, hyphens and underscores can separate the marker and number. Numbered images use PNG, JPG or JPEG. Disk follows the Disc preference and JPEG follows JPG.

For external artwork, the plugin checks matching numbered files first, then generic files. Both passes use the filename order you choose. Missing or conflicting markers skip the numbered step. Track numbers and years alone have no effect. Existing arrangements such as `CD1/cd.png` and `CD2/cd.png` still work.

Use lowercase filenames for shared images. Lookups use the access rights of the account running the player. HTTP and HTTPS streaming URLs are excluded from artwork lookup.

### Choose which disc image to use

Open **Custom disc artwork lookup order** (自定义盘面查找顺序) in plugin settings. Choose a source and click **Confirm** (确认). This applies to all tracks. The current track is checked again in the background without a restart.

| Option | Lookup order |
| --- | --- |
| External files first (外置图片优先, default) | Matching numbered file → generic file → Media (type 6) in the current FLAC |
| FLAC embedded first (FLAC 内嵌优先) | Media (type 6) in the current FLAC → matching numbered file → generic file |

A missing or unreadable image falls through to the next candidate. If the file contains several type 6 pictures, the first one that decodes wins. Other audio formats use external images. If neither source works, the plugin uses the album style, then the default style.

Drag the four filenames or select a row and press **Alt + ↑ / ↓**. Switching sources keeps those ranks. **Reset** (恢复默认) restores both external priority and the default filenames shown above. Click **Confirm** to save, or **Cancel** (取消) to discard the changes.

The footer identifies the active source, such as “使用自定义图片 cd.png” for an external file or “使用 FLAC 内嵌盘面” for an embedded disc. [See the example and Mp3tag instructions](FLAC_EN.md#priority).

For a transparent background or center hole, use a PNG with those transparent areas already prepared.

The recommended size range is **1000 × 1000 to 4000 × 4000 pixels**, including 3000 × 3000 custom PNG artwork. Display copies are capped at **2048 × 2048 pixels**. Smaller images are not upscaled and originals are unchanged. Generated discs use an independent host-cover snapshot. Custom artwork is normalized in the background and reused across same-directory track changes or returns to another album after file validation. The budget covers retained custom-artwork pixels only, excluding temporary decoding allocations, host covers and other player memory. High-memory artwork is subsampled during decoding based on its pixel format and the JVM heap limit. Images over 32 MiB, 8192 pixels on either side, or 16 Mi pixels in total are rejected.

Custom artwork counts toward the cache at its actual display size. For example, a 1000 × 4000 opaque JPEG produces a centered 1000 × 1000 disc that uses 4,000,000 bytes. Four such discs fit in the cache together. A PNG with a transparent cutout or border keeps its full composition and counts at its final display size. Discs prepared at the same size reuse the circular edge mask.

## Prepare custom CD artwork (optional)

> [!NOTE]
> **Create disc artwork with the PSD template**
>
> [Download cdArt_Template.psd](../templates/cdArt_Template.psd). This Photoshop template uses a **1000 × 1000 pixel** canvas with a circular outer edge, center hole, hub rings and optional shading. It helps turn disc scans, photographs or custom designs into transparent PNG artwork for the player.
>
> 1. **Open the template and save a copy.** Keep the original PSD for future use.
> 2. **Choose a disc style.** Enable one style group containing a `YOUR IMAGE HERE` placeholder and disable the other equivalent style groups.
> 3. **Insert your image.** Place it inside the selected group in place of the placeholder, retaining the group mask. Scale proportionally and reposition it to cover the disc without stretching.
> 4. **Adjust the appearance.** Toggle or adjust the opacity of the `Shading` group and `Optional` effects to blend the hub rings and outer edge with the artwork.
> 5. **Check transparency.** Inspect the edge and center hole against light and dark backgrounds. Hide the background group and helper layers before exporting so the area outside the disc and the center hole stay transparent.
> 6. **Export a PNG.** Keep **1000 × 1000 pixels**, enable transparency, name the image `cd.png` and place it in the same directory as the audio files.
>
> Edit the PSD. The player reads the exported PNG. Keep an editable PSD copy for later changes.

## Settings

Open SPW Digital Disc settings in the plugin manager. Settings are restored after a restart. The plugin stores the custom disc artwork lookup order in its disc appearance settings and keeps your previous filename order on upgrade. Older profiles start with external files first.

| Setting | Default | Behavior |
| --- | --- | --- |
| Ejection and packaging (出碟动画与包装) | Slide | Choosing Record case enables the case selector. The initial case is a clear jewel case. |
| Disc exposure | 50 | Zero shows the cover alone. Set 100 for full travel in Slide or Roll. Any positive value reveals the full case tray |
| Disc in front | Off | Controls which image appears on top in Slide or Roll |
| Rotate while playing | Off | Soft start after ejection, then clockwise at about 20 seconds per turn at Standard speed. The disc freezes on pause and continues on resume |
| Default disc (默认盘面样式) | Cover CD | Choose Cover CD, black vinyl, colored vinyl or open reel. Colored vinyl offers six presets, Random and Match cover |
| Disc for this album (当前专辑盘面样式) | Inherits the default | **Only this editor offers Pick color and hex input.** [Pick, save or reset a color](#pick-a-color-for-the-current-album) |
| Eject/retract speed | Standard | Slow, Standard or Fast for the cover transition and disc travel |
| Disc rotation speed | Standard | Applies when rotation is enabled. Slow, Standard and Fast take about 30, 20 and 12 seconds per turn |
| Custom disc artwork lookup order | External files first | Choose which source to try first and rank the four filenames for both numbered and generic files |
| Cover cropping and disc framing | Original framing | Set the secondary cover crop and disc framing separately. Source files stay unchanged. |

Front mode moves the complete disc with a short uniform fade at entry and exit. Front and back modes share the same travel. At exposure 100, the cover and disc barely overlap, so layer order has little visible effect. The native slider can display decimals. Rendering rounds to an integer percentage, so `50.062717` is treated as 50.

The disc and its reflection rotate together on the secondary page. The disc stays still during ejection and retraction between the primary and secondary pages, and when exposure is zero. Pausing or collapsing the page to the mini player holds the current angle. Playback resumes from that angle with a gentle 240 ms acceleration. Reopening the same track from the mini player resumes rotation after the disc is drawn. Returning to the primary page and starting a new presentation restores the initial angle. Disabling rotation also restores the upright orientation.

## Compatibility and limitations

- Two builds with the same release label may use different internal APIs. Enabling the plugin loads it. Attaching the display requires compatible drawing interfaces. When the optional artwork observer cannot be verified, the main display can still use decoded covers.
- Disc images are searched only in the audio file's directory using allowed filenames, without recursion, custom paths or automatic downloads.
- JPG preparation masks the outer circle but does not detect the disc, remove backgrounds inside the circle or create a center hole.
- If playback state cannot be read, rotation stops and logs `ROTATION_STATE_UNAVAILABLE`. Artwork display retains its existing behavior.
- Window sizes, display scaling and rapid page changes depend on host behavior. Report problems using the repository's Issue templates.

### Troubleshooting

See [Permissions and local files](SECURITY_AUDIT.md#permissions-and-local-files) for access requirements, image limits and log files.

Open `cd-sample.log` in the plugin directory. The log rotates at about 1 MiB and retains one previous file. If the incident spans a rotation, read the end of `cd-sample.previous.log` first. The backup appears after the first rotation. Check for personal information before sharing relevant entries.

| Symptom | Log entry | Action |
| --- | --- | --- |
| Confirm the selected path | `HOST_PROFILE` with `mode=KNOWN` or `mode=STRUCTURAL` | A verified profile or interface checks matched. Confirm a subsequent `START` in the same run. |
| Host compatibility check fails | `HOST_REJECTED` | Include this entry and the preceding `HOST_DETECTED` for the same run. |
| A permission is missing | `DISPLAY_UNAVAILABLE stage=permissions missing=library-read` | Grant the listed permission in the host and enable the plugin again. Both permissions appear when both are missing. |
| Optional artwork observer unavailable | `COVER_STATUS_UNAVAILABLE` | The primary display can still draw a decoded cover. Include this entry if cover changes appear delayed. |
| Rotation freezes during playback | `ROTATION_STATE_UNAVAILABLE stage=read` | One entry covers a continuous outage. A successful read produces `ROTATION_STATE_RECOVERED`. If playback is paused at recovery, the disc waits until playback resumes. |
| Releasing a resource fails during shutdown | `STOP_WARNING stage=reel-raster cause=…` | This example identifies the reel texture. Cleanup continues with the remaining surfaces and draw hooks. Include this entry and the nearby shutdown lines when reporting the problem. |

A rotation error with `stage=bind` identifies a failure to bind the playback state interface. Include the host information when reporting it.

### Images and animation timing

At Standard speed, Slide and Roll enlarge the cover over about 260 ms and move the disc out over the next 700 ms. Delayed frames extend that time because the disc resumes from its last visible position. Returning from a fully open disc takes about 650 ms, with the cover shrinking and sliding back over the last 230 ms. In cover-only mode, the return takes about 180 ms. If changing the window or another event makes the original position unavailable, the display returns after disc retraction. Returning during ejection preserves the current pose and brakes for up to about 80 ms before retracting.

For an isolated track change with the current cover, generated disc and selected pattern ready, ejection can start after 96 ms of stable selection and 32 ms of stable artwork. The intervals overlap. For a rapid sequence in rolling mode with the final cover and its matching pattern ready, the two overlapping intervals are 176 ms and 64 ms. Other cases retain the 280 ms selection and 120 ms source checks. During a rapid burst, only the last selection ejects. Once a cover source takes over, old nodes from that transition cannot overwrite it.

- **Custom disc cache**　The plugin retains up to four normalized disc images within a combined 32 MiB budget, including the current disc. It rechecks the source on return and releases the cache on plugin shutdown or when the active media is cleared.
- **Front and back covers**　The plugin can reuse up to two valid cover copies within 16 MiB and one back cover within 4 MiB. It rechecks the back image for replacement or deletion before reusing it.

## Implementation

The plugin uses **Java and Kotlin** and connects through the SPW `FullScreenCover` entry point. The player supplies the Compose and SaltUI runtimes. Kotlin Compose manages the cover handoff layer, controls and pointer input. The player invokes the Java drawing code on a separate Canvas, where the plugin draws the sleeve, disc and packaging with Compose and Skia. Disc images are read asynchronously. Observable Compose state coordinates the handoff from the native cover.

## Build an installation package from source

Set `Plugin-Version` in `plugin/MANIFEST.MF` when changing versions. Building the plugin uses this version for the package filename and updates the plugin version example in the GitHub bug report form.

These steps generate a `.spmod` plugin. You do not need these development tools to install and use a prebuilt plugin.

### 1. Prepare the build environment

| Component | Requirement and purpose |
| --- | --- |
| JDK | Use the project's existing JDK 25 setup, including both `java` and `javac` |
| Gradle | Install Gradle 9.8 |
| Python | Python 3. On Windows, it must be available as the `python` command |
| SPW host file | `app\ffmpeg-x64.dll` from a supported SPW installation, either Windows Steam 1.20.0 or either verified 1.21.0 Alpha build |

Provide the host file from the matching SPW installation. A generic FFmpeg DLL with the same filename cannot be used instead. The host and development tools are not included in the source package.

### 2. Extract the source and configure Windows

Extract the entire source ZIP and open the directory containing `build.gradle`, `plugin/`, and `src/`. Do not run scripts from inside the ZIP archive.

Open **Command Prompt (CMD)** and set the environment variables for your installation. These paths are examples:

```bat
set "JAVA_HOME=C:\Tools\jdk-25"
set "PATH=%JAVA_HOME%\bin;C:\Tools\gradle-9.8.0\bin;%PATH%"
```

`JAVA_HOME` must point to the JDK root directory, not its `bin` subdirectory. These settings apply only to the current CMD window. The Python installation must also be on `PATH`.

Check that the tools are available:

```bat
java -version
javac -version
gradle --version
python --version
```

Confirm that Java and javac are version 25, Gradle is version 9.8, and Gradle reports the intended JDK as its runtime JVM. If a command is not found, check the installation path and `PATH`. If Windows can run `py` but not `python`, fix Python's command path first: the existing build script invokes `python`.

### 3. Compile the plugin

In the same CMD window, switch to the extracted source directory, for example:

```bat
cd /d "D:\Projects\SPW-Digital-Disc"
scripts\build.cmd "C:\Path\To\SPW\app\ffmpeg-x64.dll"
```

Replace the host path on the second line with the real path. Keep the double quotes if it contains spaces. The script invokes Gradle's `plugin` task to check host components, compile the Java and Kotlin sources, and package the plugin. Gradle resolves Kotlin 2.4.20, the Compose compiler, and SaltUI 3.1.0 from Maven Central. Bytecode targets Java 21. The plugin uses the host-provided Compose and SaltUI runtime.

The target versions are [SaltUI 3.1.0](https://github.com/Moriafly/SaltUI/tree/3.1.0), Compose Multiplatform 1.13.0 and [Workshop API 0.1.0-dev25](https://github.com/Moriafly/spw-workshop-api/blob/0.1.0-dev25/gradle/libs.versions.toml). The build uses the verified player archive for the Workshop API. Before packaging, `verifyPublicApi` checks the compiled references to SaltUI and Workshop members against the player. To cross-check an official dev25 API JAR, pass `-PworkshopApiArchive=PATH_TO_JAR` to Gradle. The SDK is a compile-only dependency. The separate player version and cover checks still apply.

**Offline builds**. Extract the SDK and point `saltUiDependencyDir` at the directory containing all 18 JARs. Replace both example paths and run the command below from the source root. Plugin users do not need the SDK.

```bat
gradle --offline --no-daemon "-PsaltPlayerArchive=C:\SPW\app\ffmpeg-x64.dll" "-PsaltUiDependencyDir=D:\SPW-SDK" clean plugin
```

The offline build checks the selected files against `scripts/offline-sdk.sha256` and ignores other JARs in the directory. The lock records the inputs used to reproduce this build. If a check fails, confirm the source and version of each dependency before updating the lock.

If using PowerShell, configure the same environment variables and run this in the source directory:

```powershell
.\scripts\build.cmd "C:\Path\To\SPW\app\ffmpeg-x64.dll"
```

`build.cmd` requires the host path argument and does not install development tools automatically. Double-clicking it does not complete a build. To rebuild after changing the source, run the same command again.

### 4. Find and install the generated plugin

After the build reports `BUILD SUCCESSFUL`, look in the source directory's `dist` folder for:

```text
SPW_Digital_Disc_v1.23.0.spmod
```

This is the installation package that SPW can import. You do not need to ZIP the entire source directory or rename its extension. The `build` directory contains intermediate build output, not the installation package.

Import the `.spmod` through SPW's plugin manager, grant `class-transform` and `library-read`, enable it, and restart SPW. For page navigation and disc image placement, see “Installation and use” and “Where to put custom disc images” above.

### Build on Linux

Set `JAVA_HOME`, add the JDK and Gradle `bin` directories to `PATH`, and make sure `python3` is available. Run this in the source directory:

```sh
bash scripts/build.sh "/path/to/SPW/app/ffmpeg-x64.dll"
```

You still need the matching SPW Windows host file. Output is also placed in `dist/`. The build platform and host compatibility are separate: runtime compatibility still depends on matching host interfaces.

### Common build problems

| Message or symptom | What to do |
| --- | --- |
| `Set JAVA_HOME` | Point `JAVA_HOME` to the root directory of your JDK 25 installation |
| `gradle` or `python` is not recognized | Install the tool, configure `PATH`, and retry in the same terminal |
| `Usage: build.cmd ...` | The host path argument is missing. Use the complete command shown above |
| Host file is missing or cannot be read as a ZIP | Check that the file is the matching SPW installation's `app\ffmpeg-x64.dll`, not a different file with the same name |
| `fingerprint mismatch`, missing host classes, or interface-related compilation errors | The host may not match the supported version. Use the matching version instead of bypassing the checks |
| The build failed, but an older file is still in `dist` | An existing file does not mean this build succeeded. Check the current Gradle result |

The pre-build check verifies SHA-256 fingerprints for the host archive and key classes, then resolves the cover entry and target by signature and verifies the unique static call site.

## Third-party components and license

The project uses the [MIT License](../LICENSE).

See [Third-party notices](THIRD_PARTY_NOTICES.md) (Chinese) for details. The project does not distribute sample commercial album covers, disc artwork, or the SPW host and its dependencies. User-provided music and images are outside the scope of this project's MIT license.

## Background

This plugin was inspired by [**Georgia-ReBORN**](https://github.com/TT-ReBORN/Georgia-ReBORN), a foobar2000 theme I use regularly.

I love the way it presents an album cover together with a disc. I used to collect physical records, and I enjoyed holding an album and looking at its cover and disc artwork. But preserving physical CDs is not easy. Even with careful storage, they can age and deteriorate over the years. For me, digital music is a better fit for long-term collecting and everyday listening.

I wanted to bring this digital record experience to Salt Player: enjoying the convenience of digital music while keeping some of the pleasure of collecting and appreciating physical albums, and sharing it with others who feel the same way.

## Roadmap

Work on disc handling, booklets and packaging comes before the turntable and moving tonearm. A cassette deck, a reel-to-reel deck and SPW Music Wallpaper integration remain possible future additions.

[v1.23.0 release notes](CHANGELOG_EN.md) · [Transition styles](TRANSITION_STYLES.md#english) · [Cover signature settings](COVER_SIGNATURE.md#english) · [Previous versions](CHANGELOG_HISTORY_EN.md)
