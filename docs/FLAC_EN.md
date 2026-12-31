# Set up FLAC disc artwork, back covers and booklets in Mp3tag

SPW Digital Disc v1.23.0 · [中文](FLAC.md) · [Offline PDF](../manual/SPW_Digital_Disc_Mp3tag_FLAC_EN.pdf) · [Illustrated booklet guide](BOOKLET_EN.md) · [Home](README_EN.md)

**Want the scan of your CD on the right?** In Mp3tag, display that picture, right-click it, choose **Set cover type → Media (type 6)** and save. The plugin uses the scan as a custom CD face, preserving a PNG’s transparent rim and center hole. The disc never takes up a booklet page. Choose **FLAC embedded first** to use it while keeping the external images in place.

[Instructions](#steps) · [Types 0–20](#types) · [Lookup order](#priority) · [Mixed and multi-disc examples](#examples) · [Check the result](#check)

<a id="steps"></a>

## 1. Assign a purpose to each picture

These instructions cover **Mp3tag for Windows**. Try one copy first. Mp3tag writes tags when you save. SPW Digital Disc only reads the artwork.

1. **Select the actual audio file.** Select one `.flac` in the file list. For a CUE sheet with a single album file, edit the FLAC it points to. All virtual tracks share those pictures. For separate track files, verify one file first, then apply the same artwork only to the files that should share it.
2. **Keep the existing cover.** Right-click the picture area at the bottom of the Tag Panel and choose **Add cover…** to add a JPEG or PNG. Use **Replace cover…** only to swap out the picture on display. It keeps that picture’s type, position and description.
3. **Check which picture is on display.** Right-click it and choose **Set cover type**. Choose **Cover (front)** for the front, **Cover (back)** for the back, **Leaflet page** for each booklet scan and **Media** for the disc face. Repeat for each picture. You can change an existing picture’s type in place.
4. **Arrange the pages.** Open **Manage covers…** from the same menu. Drag the pictures or use the move buttons. Put the booklet scans in reading order, then arrange the extras. Descriptions can help you identify pictures. The plugin uses the picture type and the order stored in the file.
5. **Save and check.** Confirm the dialog and press **Ctrl+S** in the main window. Reopen the file to verify each picture’s type and position. If the Tag Panel is hidden, **Alt+T** opens **Extended Tags**. Add pictures with the controls beside the artwork, right-click to set each type and confirm the dialog to save.

> **The picture type controls where the image appears.** A file named `cd.png` embedded as **Other (0)** appears as a booklet extra. Changing its description to “CD” or editing the track’s `MEDIA` text field leaves the picture type unchanged. Select the disc picture and choose **Set cover type → Media**.

<a id="types"></a>

## 2. Choose the right type

The numbers below are **decimal FLAC picture IDs**. Wording varies by version and language. Choose the menu entry by meaning. There is no need to type a number or count menu rows.

| Type ID | Mp3tag menu cue | Use for | Where it appears |
| ---: | --- | --- | --- |
| 0 | Other | Unclassified artwork | Extra after pages |
| 1 | File icon | 32 × 32 PNG file icon | Skipped |
| 2 | Other file icon | Other file icon | Skipped |
| **3** | **Cover (front)** | Front of the album | **Framing preview** |
| **4** | **Cover (back)** | Back of the album | **Back cover button** |
| **5** | **Leaflet page** | Lyrics, credits or liner notes, one scan per page | **Booklet pages first** |
| **6** | **Media** | Printed side of the CD | **Custom CD on the right** |
| 7 | Lead artist / soloist | Lead performer or soloist | Extra after pages |
| 8 | Artist / performer | Artist or performer | Extra after pages |
| 9 | Conductor | Conductor portrait | Extra after pages |
| 10 | Band / orchestra | Band or orchestra photo | Extra after pages |
| 11 | Composer | Composer portrait | Extra after pages |
| 12 | Lyricist / text writer | Lyricist or author portrait | Extra after pages |
| 13 | Recording location | Recording venue or studio | Extra after pages |
| 14 | During recording | Recording session | Extra after pages |
| 15 | During performance | Live performance | Extra after pages |
| 16 | Movie / video capture | Film or music video still | Extra after pages |
| 17 | Bright coloured fish | Special fish image, rarely used | Extra after pages |
| 18 | Illustration | Illustration or drawing | Extra after pages |
| 19 | Band / artist logo | Artist or band logo | Skipped |
| **20** | **Publisher / studio logo** | Record label or studio logo | **Extra after pages** |

**Record label or artist logo?** In Mp3tag, right-click the label logo, choose **Set cover type → Publisher / studio logo (20)** and save. Type 20 keeps its position among photos, illustrations and other extras. The plugin skips type 19, which identifies a band or artist logo.

Extras can form a booklet on their own. The plugin indexes up to 128 embedded pages and extras combined, reserving space for type 5 first. Each group keeps its order in the file. Descriptions, filenames and the numeric values of the extra types do not reorder it. A front cover, back cover and disc alone do not create a book button.

**Example.** Embed an artist photo (8), lyrics A (5), back cover (4), record label logo (20), lyrics B (5), disc (6) and illustration (18), in that order. With no external artwork, the book has **five pages** in this order — lyrics A, lyrics B, artist photo, label logo, illustration. Click the page counter at the lower left and choose **4** to jump to the label logo. The track panel has a separate back cover button. The disc appears on the right. To place the illustration between the lyric sheets, give it type 5 and move it between the two scans in Mp3tag.

<a id="priority"></a>

## 3. Which image wins?

**Disc, back cover and booklet lookups are independent.** Open **Custom disc artwork lookup order** (自定义盘面查找顺序) in plugin settings. Select the preferred disc source at the top and click **Confirm** (确认). The footer identifies the image currently in use.

![Disc artwork order with FLAC embedded first selected](images/disc-priority.png)

External files come first by default. Upgrading keeps your filename order. With **FLAC embedded first**, the plugin checks type 6 pictures in the current FLAC in file order. It skips unreadable images and tries external files when none of the embedded disc images work. Other formats still use external files. The back cover and booklet keep their own rules.

Read each row from left to right. The first readable picture or booklet group wins.

| Use | First choice | Second choice | If neither is available |
| --- | --- | --- | --- |
| CD · External files first (default) | Matching numbered file → generic file | First usable **6** in the current FLAC | Album disc style → default style |
| CD · FLAC embedded first | First usable **6** in the current FLAC | Matching numbered file → generic file | Album disc style → default style |
| Back cover | `back` → `封底`, each in PNG, JPG, JPEG order | First usable **4** | No back cover button. The case keeps its usual back |
| Whole booklet | `Booklet/` → `内页/` → `Artwork/` → named loose scans | All **5** pages → **0, 7–18, 20** extras | Track list without a book button |

**The framing preview has a separate lookup.** It can reuse a cover already loaded by Salt Player. When searching, it checks external covers named after the track or album and names such as `cover`, `folder`, `front` and `album`, then embedded front artwork **3**, then the player’s library. Salt Player supplies the main playback cover. To use a full scan of the CD on the right, embed the disc picture separately as **6**.

### External disc images belong beside the audio file

- With a reliable disc number, the plugin checks corresponding images such as `cd2.png` and `Disc 02.jpg` for disc two. Generic files follow in this default order — `cd.png` → `cd.jpg` → `disc.png` → `disc.jpg`. Drag the four filenames to rank files within both passes. Switching the preferred source keeps the ranks. Click Reset and Confirm to restore both the external priority and the default filename order.
- The plugin checks an explicit disc number of 2 or higher supplied by Salt Player, then a numbered folder such as `CD2`, then a `CD`, `Disc` or `Disk` marker in the physical audio filename. Missing or conflicting numbers skip the numbered pass. A year or track number alone cannot identify a disc.
- Several type 6 images in one FLAC do not map to CD1 and CD2. Give each physical FLAC its own type 6 picture or use numbered external files. See [filenames and ordering](README_EN.md#where-to-put-custom-disc-images).

### Discs can share a back cover and a booklet

- For numbered folders such as `Album/CD2/` or `Album/Disc 2/`, the plugin searches the **parent album folder first, then the disc folder**. It completes the external search for that role at each level. Ordinary folders only use their own level. The disc image lookup stays beside the audio.
- JPG, JPEG and PNG files directly inside any of the three booklet folders can have any name. Subfolders are skipped. Loose scans alongside the audio use names such as `booklet01.jpg` or `内页-02.png`. Once a group has a readable image, **that group supplies the entire book**. Later folders, embedded pages and extras are left out.
- A file named `cd.png` or `back.jpg` inside `Artwork/` can become a page. For a separate disc or back cover, use the locations above. See the [illustrated guide to booklets and back covers](BOOKLET_EN.md).

<a id="examples"></a>

## 4. Examples with mixed sources

Each example uses the default **External files first** setting. The current FLAC contains a back cover (4), two booklet pages (5), a disc (6) and an artist photo (8).

| External files | Disc on the right | Back cover | Booklet |
| --- | --- | --- | --- |
| None | Embedded 6 | Embedded 4 | Two pages and the photo, 3 in all |
| Only `cd.png` beside the audio | `cd.png` | Embedded 4 | Same 3 pages |
| Only `back.jpg` beside the audio | Embedded 6 | `back.jpg` | Same 3 pages |
| Only `Booklet/01.jpg` | Embedded 6 | Embedded 4 | Just the one external scan |
| Only `Artwork/cd.png` | Embedded 6 | Embedded 4 | Just that external scan named cd.png |
| Disc two with `disc2.jpg` and `cd.png` beside it | `disc2.jpg` | Embedded 4 | Two pages and the photo, 3 in all |

With **FLAC embedded first**, all these examples show the embedded disc (6). The back cover and booklet stay the same. If the type 6 picture for disc two is damaged and no other type 6 is usable, the plugin tries `disc2.jpg`, then `cd.png`.

**Multi-disc example.** Play `Album/CD2/01.flac`. The parent has `Album/back.jpg` and `Album/Booklet/01.jpg`. The disc folder has `Album/CD2/back.png` and `Album/CD2/cd.png`. You see the shared back cover and booklet from the parent and the disc from CD2. If you move only the disc image to `Album/cd.png`, the embedded type 6 takes over.

<a id="check"></a>

## 5. Check the result in Salt Player

1. **Check the source.** Play the saved file and open the plugin’s custom disc lookup order setting (自定义盘面查找顺序). The footer says “使用 FLAC 内嵌盘面” for an embedded type 6 or “使用自定义图片 cd.png” for that external file. If you chose FLAC embedded first but see an external file, check whether the current FLAC has a readable Media picture. When a custom disc is available, changing the vinyl color will not replace it.
2. **Check the back cover and page count.** Choose a jewel case or gatefold, click the cover on the lyrics page and wait for the case to open. On the track panel, the stacked pictures at the top right show the back and the single picture shows the front. Click the book at the bottom to read. For multiple pages, click the lower-left counter to jump in groups of 16. A single page has no picker. Use the list icon at the bottom to return to tracks.
3. **Check the embedded disc.** Leave external files in place, select FLAC embedded first, click Confirm and reopen the dialog to check the active source. To check the embedded back and booklet as well, play a copy of the FLAC in a folder with no external artwork.
4. **Still missing a picture?** Reopen the file you actually played and check that the types were saved. Use native FLAC with real JPEG or PNG data. External links, file icons, band or artist logos, reserved types and undecodable images are skipped. Files can be local or on a readable share. After a change, try switching to another album and back, then reopening the case.

[Mp3tag cover menu](https://docs.mp3tag.de/menus/cover/) · [Manage covers](https://docs.mp3tag.de/manage-covers/) · [Extended Tags](https://docs.mp3tag.de/extended-tags/) · [Save tags](https://docs.mp3tag.de/menus/file/) · [FLAC picture types](https://www.rfc-editor.org/rfc/rfc9639.html#section-8.8)
