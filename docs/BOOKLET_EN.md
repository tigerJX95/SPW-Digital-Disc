# Reading the album booklet and viewing the back cover

SPW Digital Disc v1.23.0 · [中文图解](BOOKLET.md) · [User guide](README_EN.md)

Open the [English illustrated guide](../manual/SPW_Digital_Disc_v1.23.0_Guide_EN.pdf) in `manual/`. Page 2 shows the booklet, zoom and back-cover controls. Page 3 illustrates how to organize a multi-disc album. Page 8 shows how to navigate a 40-page booklet and choose the disc source.

The booklet consists of images you supply with the album, such as lyric sheets, photographs and credits. Both the clear jewel case and the gatefold support it. The player does not fetch scans or convert timed lyrics into pages. The illustrations show a fictional album, Tidal Notes (潮声手记).

## 1. Prepare a page

If you already have images in `Booklet`, `内页` or `Artwork`, keep their names and go to step 2. Otherwise create a `Booklet` folder next to your audio files. Add `01.jpg` and optionally `02.jpg`, `03.png` and more. A single readable image is sufficient. Keep unrelated files such as the front cover, back cover and disc artwork outside this folder.

| Example path relative to the album | Purpose |
| --- | --- |
| `07 Shore.flac` | Playing track |
| `Booklet/01.jpg` | First booklet page |
| `Booklet/02.png` | Second page |
| `back.jpg` or `封底.jpg` | Optional back cover |
| `cd.png` | Optional custom disc |

## 2. Open the case

1. In the player’s plugin manager, open **SPW Digital Disc → Ejection and packaging** (出碟动画与包装).
2. Switch from Slide to **Record case** (唱片盒). Choose a clear jewel case or gatefold and confirm. Set disc exposure above zero. The default of 50 works.
3. Play an album track. Open the player from the playback bar, then click the large album cover on the lyrics page. Wait for the case to finish opening.
4. Click **the book at the bottom center of the left track panel**. Hovering shows 专辑内页. It appears once the first page has been decoded. Arrows may be absent if the track list fits on one page.

![Ejection and packaging before and after selecting Record case](images/case-options-en.png)

On the left the package row is disabled. On the right Record case is active and the gatefold is selected. Both packages can display a booklet.

![The book is at the bottom center of the left panel. The picture icons in the top right switch between artwork and tracks.](images/booklet-tracks.png)

The counter here refers to the track list. Once you open the booklet, the arrows turn the image pages instead. The booklet can have a different number of pages.

## 3. Read and navigate

**Jump to a page** in either a jewel case or a gatefold carton. Open the booklet, click the counter at the lower left, then choose a number. For example, click `1 / 13` and choose `10` to open page 10. Gold marks the page on display. Click the counter again or the paper outside the panel to dismiss it. The picker appears only for booklets with multiple scans.

<a id="jump"></a>

**Find a page in a long booklet.** Each group shows up to 16 numbers in four columns. A booklet can contain up to 128 scans in eight groups. To jump from scan 9 to scan 40 in the example below, click `9 / 40`, click the right arrow above the numbers twice, then choose `40` in the `33 – 40` group. Scan 9 stays visible until you choose another number. Reopening the picker takes you to the group containing the current page.

| First group with scan 9 selected | Third group with scan 40 available |
| --- | --- |
| ![Numbers 1 through 16 with 9 highlighted in gold](images/booklet-picker-01.png) | ![Only numbers 33 through 40 appear in the last group. The counter still reads 9 / 40.](images/booklet-picker-33.png) |

**Two printed pages in one scan?** Double-click the text you want to read, hold the left mouse button and drag to the other side, then double-click again to fit the full image. Both sides share one page number. The arrows above the numbers browse groups. The arrows next to the list icon at the bottom turn to another scan.

The current page stays visible until the selected image loads. If you change your selection, the last choice wins. Selecting the current page keeps its zoom and position. If a page cannot be read, click the notice to dismiss it and select the page again after checking the file.

| Page 2 of 3 | A detail at 2× |
| --- | --- |
| ![Page with navigation, list and magnifier buttons](images/booklet-page.png) | ![Enlarged text with the restore icon](images/booklet-zoom.png) |

| Action | What to do |
| --- | --- |
| Turn pages | Click the arrows on either side of the center list button. The first and last pages dim the unavailable direction. A single page has no arrows. |
| Read small print | Double-click a point to enlarge it to 2×. Double-click again at any zoom level to fit the page. |
| Adjust zoom | Scroll up over the page to enlarge it, or down to zoom out. The range is 1× to 8× relative to fit. |
| Pan | While enlarged, hold the left mouse button and drag the image. The controls stay in place. |
| Fit or enlarge | The lower-right magnifier alternates between a centered 2× view and the whole page. |
| Go back to tracks | Click the list button where the book used to be. The case stays open. |

Turning a page or going back to the track list resets the zoom. Reopening the same set within the current session can retain the page number. A higher-resolution copy loads on demand while you pan the preview.

## 4. View the back cover

![The back cover has an upper-right list button to return to tracks.](images/booklet-back.png)

First use the **bottom** list button to leave the booklet. On the track list, the stacked pictures in the upper right show the back cover. The single picture shows the front. While viewing either image, the rightmost list button returns to tracks and the adjacent button switches to the other image when available. The back-cover button is hidden if no suitable file is present.

Place `back.jpg` or `封底.jpg` next to the audio. The plugin checks `back` before `封底`, in PNG, JPG and JPEG order. Legacy names remain supported. Numbered disc folders prefer shared back covers in the album directory, then local files, then the current FLAC’s back-cover picture.

## 5. Take a page into the 360° viewer

Open the desired page first, enter the 360° viewer, then open the lid with the second button from the left above the playback bar. The inside of the lid shows the entire page without reading controls. Dragging and scrolling now act on the case. Use the far-right return button to resume reading. If the page is unchanged, your magnified position is retained.

## 6. Two discs, one booklet

In one album directory, keep `Live CD1.wav` and `Live CD1.cue` alongside `disc1.jpg`. Add `Live CD2.wav` and `Live CD2.cue` alongside `cd02.png`. The number in each audio filename identifies the disc image. Changing only the CUE filename cannot supply that number. With a compatible CUE provider, each disc can have a track 01. Both discs share `Booklet/01.jpg`, `Booklet/02.jpg` and `back.jpg`.

## 7. Search order and troubleshooting

The first group with a readable page wins. Groups are not merged. File extensions can be JPG, JPEG or PNG in any letter case.

| Order | Location | Examples |
| --- | --- | --- |
| 1 | `Booklet` | Any image names. Numbered names such as `01.jpg` are easiest to order. |
| 2 | `内页` | Same rules as `Booklet` |
| 3 | `Artwork` | Any names, including `彩页1.jpg`, `内册封面.jpg` and `Liner notes.png`. |
| 4 | Audio directory | `booklet.jpg`, `booklet-01.jpg`, `内页02.png`. Plain `01.jpg` is not a booklet page here. |
| 5 | Current FLAC | Type 5 pages first, then additional pictures. Each group follows the order in the file. |

**File names and order.** The first three folders follow the same rules. Uppercase and lowercase Latin letters in folder names and extensions are equivalent. Use any name for a regular JPG, JPEG or PNG directly inside the folder, including spaces and non-Latin text. No prefix or number is required. The reader skips nested folders, dot-prefixed files and symbolic links. It checks up to the first 128 sorted images in each folder. The book appears once a page decodes successfully.

Files with digits just before the extension come first, in numeric order. For example, `彩页2.jpg` comes before `彩页10.jpg`. Ties use natural filename order. The remaining files follow in natural filename order. Use `Cover00.jpg` to put a cover before page 1. A single unnumbered file also works.

**Mixed collections.** If `Artwork` contains `彩页1.jpg` through `彩页9.jpg`, `内册封面.jpg`, `内册背面.jpg`, `第一首声谱图.jpg` and `专辑侧标.jpg`, all 13 readable pictures appear. Files such as `cover.jpg`, `back.jpg` and `CD1.jpg` inside these folders can also appear. To read only the nine scans, place them in the higher-priority `Booklet` folder and leave the other material in `Artwork`. Ordinary cover, back cover and disc files next to audio keep their separate roles.

<a id="flac"></a>

### View pictures embedded in FLAC

**In Mp3tag**, right-click each image and choose **Set cover type**. Use **Leaflet page (5)** for each scan, **Media (6)** for the disc and **Cover (back) (4)** for the back cover. Arrange the scans in **Manage covers…** and save. One readable external booklet group supplies the entire book. The disc and back cover are still selected independently.

[Instructions and types 0–20](FLAC_EN.md#steps) · [Lookup order](FLAC_EN.md#priority) · [Offline PDF](../manual/SPW_Digital_Disc_Mp3tag_FLAC_EN.pdf)

Suppose a file contains an artist photo, two liner notes, a back cover, a CD label and an illustration. Open the book to see the notes on pages 1 and 2, the artist on page 3 and the illustration on page 4. Click the page counter to jump to any of them. To see the back cover, return to tracks and use the stacked picture button. The disc appears on the right.

| [FLAC picture type](https://www.rfc-editor.org/rfc/rfc9639.html#section-8.8) | Where it appears |
| --- | --- |
| 3. Front cover | Framing preview. Salt Player supplies the main playback cover. |
| 4. Back cover | Used when no external back cover is readable. |
| 5. Liner notes | First in the booklet, in file order. |
| 6. Media label | Custom CD artwork on the right. External files come first by default. Select **FLAC embedded first** in [Custom disc artwork lookup order](FLAC_EN.md#priority) to reverse that priority. |
| 0, 7–18 and 20. Extras | Other pictures, artists, bands, recording and concert photos, illustrations and record label logos. These follow the notes in file order and can also appear on their own. |
| 1, 2 and 19 | File icons and band or artist logos are skipped. |

**Record label logos.** In Mp3tag, right-click the picture, choose **Set cover type → Publisher / studio logo (20)** and save. With no external booklet, even a single label logo makes the book button appear. Open the book to see the image. For multiple pages, use the page counter to jump to it.

A readable external booklet takes precedence as a complete set. The back cover and disc are resolved independently, so an external `cd.png` can coexist with an embedded back cover and booklet. Notes and extras share the 128-page limit, with notes taking priority. Only embedded PNG and JPEG data in the current native FLAC file are read. The plugin skips links and reserved types and leaves the audio file unchanged. If a disc shows up in the booklet, check whether it was tagged as type 0 instead of type 6.

### Other folder layouts and troubleshooting

- **Several discs.** For `Album/CD1` and `Album/CD2`, put a shared set in `Album/Booklet`. The album directory takes priority over the current disc directory. For individual booklets, use a folder on each disc and leave the parent free of shared booklet files.
- **CUE.** Use the original audio file’s directory. Multiple audio files in one folder share external booklet pages. Numbered disc artwork such as `disc2.jpg` is independent of booklet selection.
- **No book icon.** Check that you are on the track list of a fully open case, outside 360° mode. Try one ordinary `Booklet/01.jpg`. After adding it, close the case by clicking the disc and open it again from the lyrics page. Collapsing to the library can restore the already open view.
- **Wrong number or order.** Check higher-priority locations and use a common filename prefix with numbered pages. Nested folders are not scanned. The reader checks the first 128 sorted images from each source.
- **File limits.** Each image may be up to 32 MiB, 8192 pixels per side and 16,777,216 pixels in total. The preview uses at most 1280 pixels on the longer side. Zoomed images use up to 4096 pixels on that side, subject to source resolution and memory.

[Vinyl patterns and colors](VINYL_EN.md) · [User guide](README_EN.md) · [Cases and controls](TRANSITION_STYLES.md#english)
