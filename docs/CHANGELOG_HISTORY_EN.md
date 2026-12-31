# Previous releases

[Current release](CHANGELOG_EN.md) · [Earlier releases in Chinese](CHANGELOG_HISTORY.md)

## v1.22.0

30 December 2026

> **Illustrated guides**　Open `manual/` at the top of the extracted plugin bundle or source archive. Read the [English illustrated guide](../manual/SPW_Digital_Disc_v1.23.0_Guide_EN.pdf) or the [中文图文手册](../manual/SPW_Digital_Disc_v1.23.0_Guide.pdf) offline. Pages 2–3 cover booklets and back covers. Pages 4–5 compare vinyl patterns and explain how to pick a color.

### Booklet images can have any filename

The booklet button could disappear when every scan in `Artwork` had a custom name. The reader now accepts any JPG, JPEG or PNG filename in `Booklet`, `内页` and `Artwork`. It checks those folders in order and uses the first set with a readable page. Keep the files where they are. Numbers at the end of a name sort numerically, so `彩页2.jpg` comes before `彩页10.jpg`.

If `Artwork` contains nine numbered scans, two covers, a spectrogram and a spine, you can see all 13 readable images. To read just the nine scans, put them in `Booklet` and leave the other files in `Artwork`. Loose images next to the audio still need names such as `booklet-01.jpg`.

### Open a booklet or view the back cover

1. In **Ejection and packaging**, select **Record case**, choose **Jewel case** or **Gatefold** and click **Apply**. Leave exposure above zero.
2. Play a track and click the playback bar, then the cover. Once the case has opened and a page has loaded, click the book below the tracks. You can open a single page without arrows.
3. Turn pages with the bottom arrows. Double-click small print for a 2× view. Use the wheel for 1× to 8× zoom and drag to pan. Click the bottom list button to return to tracks.
4. Put `back.jpg` or `封底.jpg` next to the audio. The stacked pictures at the top right show the back cover. The single picture shows the front. Use their list button to return.

The plugin checks external files first and looks for embedded FLAC artwork separately for the back cover (type 4), booklet (type 5) and disc (type 6). See [Booklet examples and troubleshooting](BOOKLET_EN.md).

### Six vinyl patterns and a color picker

> **Only Disc for this album lets you sample the cover or enter a hex code.** Play a track with album information. Go to **Disc for this album → Colored vinyl → Color → Pick color**. Click **Use this color** or press Enter, then click **Apply** to save.

Default disc offers six preset colors, Random and Match cover. Choose Marble, Feathered, Fireworks, Amber, Cloud or Splatter separately. Random keeps the same motif across tracks on one album. Solid keeps the color, grooves and reflections. For a golden record with dark veins, pair Amber gold with Amber. [Compare the samples](VINYL_EN.md).

### Cases and the 360° viewer

Slide remains the default. The first time you select Record case, Jewel case is selected. Both the clear jewel case and the paper gatefold use the front cover to color their spines. In the 360° viewer, drag above the toolbar to turn the case and scroll to change its size. The five controls reset the view, move the lid, take out or replace the disc, fit the case and return to the album. [See the controls](TRANSITION_STYLES.md#english).

### Albums with more than one disc

Keep `Live CD1.wav`, `Live CD2.wav`, their CUE sheets, `disc1.jpg` and `cd02.png` in one folder. The audio filename identifies the disc. The original `CD1/cd.png` and `CD2/cd.png` arrangement also works. A compatible CUE provider supplies the individual tracks. The list groups them by disc and keeps both track 01 entries. When switching discs, the previous artwork remains visible until the new image is ready.

Non-square covers keep their proportions. Adjust the front cover, generated CD, vinyl label or open reel independently under [cover cropping and disc framing](README_EN.md#cover-cropping-and-disc-framing).

### Return to an album

Slide and Roll now enlarge the cover more gradually. This release addresses early clicks after expanding the playback bar, unexpected sideways motion and a final jump or delay when control returns to the player.

Collapse the fully open player to the library, then reopen the same song from the playback bar. The open disc or case moves with the background and keeps its angle while paused. To replay the opening, retract the disc first and click the cover again.

### Compatibility and recovery

The Microsoft Store, Windows Steam and Linux Steam editions use one plugin. It checks the interfaces provided by the player and keeps the native cover if it cannot identify a safe match. The OpenGL cover protection remains in place. The player’s frame callbacks drive the lid movement.

Generated CDs and framing thumbnails can recover from temporary failures. The settings panel has ten options. When `cd-sample.log` reaches about 1 MiB, the plugin keeps the previous log as `cd-sample.previous.log`.

[Installation](README_EN.md#installation-and-use) · [Build from source](README_EN.md#build-an-installation-package-from-source) · [Previous versions in Chinese](CHANGELOG_HISTORY.md)
