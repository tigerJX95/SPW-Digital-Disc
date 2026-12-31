# SPW Digital Disc v1.23.0

[User guide](README_EN.md) · [中文更新说明](CHANGELOG.md) · [Previous releases](CHANGELOG_HISTORY_EN.md)

**Jump to any booklet page and choose which CD artwork to use.** External disc images still take priority by default. You can now prefer the image embedded in a FLAC file without moving or renaming anything.

### Go from page 9 to page 40

Open a clear jewel case or a gatefold. Click the book at the bottom of the left panel, then click `9 / 40` in the lower left. Click the right arrow at the top of the panel twice. In the `33 – 40` group, select **40**. Page 9 stays visible until the new image is ready.

- Each group shows up to 16 numbers. A booklet can contain up to 128 images. A single image opens without a page picker.
- Selecting the current page keeps your zoom and position. If you select several pages quickly, the last choice wins. If a page fails to load, the current image stays visible and you can try again.
- A two-page spread counts as one image. Double-click to zoom in or out, use the wheel to adjust the zoom and drag to pan. The bottom arrows still turn one page at a time.

### Assign FLAC picture types in Mp3tag

| Artwork | Mp3tag picture type | Where it appears |
| --- | --- | --- |
| Front cover | Cover (front) · 3 | Available for cover framing |
| Back cover | Cover (back) · 4 | Open from the top right of the track list |
| Lyrics and scanned spreads | Leaflet page · 5 | In the booklet, in embedded order |
| CD artwork | **Media · 6** | On the right as a custom disc. PNG transparency is preserved and the image stays out of the booklet. |
| Photos, illustrations and label logos | 0, 7–18, 20 | After type 5 pages, with the same page picker |

The reader uses the first readable set of external pages. If there is none, it shows embedded booklet pages first, then extra pictures. Both groups keep their original order. Extra pictures can form a booklet on their own. Use **Publisher / studio logo (20)** for a record label. File icons (1 and 2) and band or artist logos (19) are skipped.

### Choose the CD artwork source

Open **Plugin settings → Custom disc artwork lookup order** (自定义盘面查找顺序), choose a source and click **Confirm**. The plugin checks the current track again and shows the active source in the footer.

| Option | Lookup order |
| --- | --- |
| External files first (default) | Matching disc number → generic file → Media (6) in the current FLAC |
| FLAC embedded first | Media (6) in the current FLAC → matching disc number → generic file |

For example, if `cd.png` sits next to a FLAC file with a readable Media picture, the plugin shows `cd.png` by default. Choose **FLAC embedded first** (FLAC 内嵌优先) to see the embedded disc. External back covers and booklets keep their priority.

Missing or unreadable images fall through to the next source. If a FLAC contains multiple type 6 pictures, the first readable one wins. If neither source works, the plugin uses the album style, then the default style. Other audio formats still use external files. Upgrading preserves your existing filename order.

### Installation and guides

The Microsoft Store, Windows Steam and Linux Steam editions share `SPW_Digital_Disc_v1.23.0.spmod`. Import it, enable just one copy of Digital Disc, fully quit the player and restart it. Check for `1.23.0` in the mod manager.

Open `manual/` in the extracted bundle or source archive. Page 8 of the illustrated guide covers page jumps and disc priority. The Mp3tag guide explains picture types 0–20. Both guides are available in English and Chinese.

[Page picker](BOOKLET_EN.md#jump) · [Picture types and priority](FLAC_EN.md#priority) · [User guide](../manual/SPW_Digital_Disc_v1.23.0_Guide_EN.pdf) · [Mp3tag guide](../manual/SPW_Digital_Disc_Mp3tag_FLAC_EN.pdf)
