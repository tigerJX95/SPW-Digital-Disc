# SPW Digital Disc

[中文](README.md) | [English](README_EN.md)

Adds a digital CD presentation to Salt Player (SPW), with a complete album cover and a CD extending from its right side.

## v1.21.0 · Jewel Case and 360° view

Release date 2026-12-12

In SPW 1.20.0, select **唱片盒** (Jewel Case) under **动画样式** (Transition style), set disc exposure above zero and reopen the secondary display. The lid opens on its hinge to reveal the track list on the left and the disc tray on the right. Click the disc or an empty area of the case to close it. Zero exposure keeps the cover-only view.

- **Browse and play.** Use the lower-right arrows to turn pages. Tracks follow the original numbering on each disc. The current track is highlighted. With a compatible version of CUE for Salt Player, select a cue track to jump to its start.
- **Playback scope.** Once the album queue is active, previous, next, automatic advance and shuffle stay within the album. Returning to the primary page restores the full library in Songs order, preserving the current position, pause state and playback mode. Without library read access the player keeps its existing queue.
- **Rotation.** When playback rotation is on, changing tracks, cue tracks or discs within one album preserves the current angle. A different album starts upright. The angle has no effect on the audio start position.
- **Artwork.** Use the upper-right icons to switch between the track list, front cover and available back cover. Icons and hints turn black over light areas and white over dark areas. Long titles scroll. Both spines keep mixed Chinese and English on one line and show Chinese-only titles upright.
- **360° view.** Select **360°** above the case. The case closes and moves into position. Drag to inspect all six sides and scroll to zoom. Rotation preserves your selected zoom. Reset or return with the controls above the playback bar.

Place back artwork next to the audio files. The case-insensitive search order is `back.png`, `back.jpg`, `back.jpeg`, `背封.png`, `背封.jpg`, `背封.jpeg`. For numbered folders such as `CD1` and `Disc 2`, the plugin checks the parent album folder first. The 360° view uses a default back when no image is available.

[Release notes](CHANGELOG.md) (Chinese) · [Transition styles](TRANSITION_STYLES.md#english) · [Cover signature settings](COVER_SIGNATURE.md#english) · [Previous versions](CHANGELOG_HISTORY.md) (Chinese)

## Roadmap

Later work includes interactive opening, disc removal, booklet pages, and more packaging styles. A turntable with a tonearm, a cassette deck, and a reel-to-reel deck follow. Integration with SPW Music Wallpaper remains optional.

## Background

This plugin was inspired by [**Georgia-ReBORN**](https://github.com/TT-ReBORN/Georgia-ReBORN), a foobar2000 theme I use regularly.

I love the way it presents an album cover together with a disc. I used to collect physical records, and I enjoyed holding an album and looking at its cover and disc artwork. But preserving physical CDs is not easy. Even with careful storage, they can age and deteriorate over the years. For me, digital music is a better fit for long-term collecting and everyday listening.

I wanted to bring this digital record experience to Salt Player: enjoying the convenience of digital music while keeping some of the pleasure of collecting and appreciating physical albums, and sharing it with others who feel the same way.

## Features

- **Missing album cover**: after the host finishes loading without a usable cover, show the native placeholder beside a silver-white blank CD. Custom disc artwork still takes priority. Uses SPW's valid cover and completed read result; no album-cover filename whitelist or timeout-based absence detection.

- **Primary detail page**: keeps SPW's native album cover, lyrics, and playback controls.
- **Secondary display page**: clicking the album cover opens a larger, centered presentation of the complete cover and a CD on its right. The cover is not squeezed into half an image.
- **Custom disc artwork**: searches the current song's directory in the default order below or the order set in plugin preferences. If a higher-priority file cannot be decoded, the next file is tried.
- **Generated disc artwork**: when custom artwork is unavailable, a copy of the album cover fills a circular CD with a narrow glass rim that picks up the player background, translucent annular hub, translucent center hole and tiny white spindle. Two narrow silver bevels use adjacent highlights and grooves around a translucent hub field, preserving the artwork underneath; the main cover remains complete.
- **Classic black vinyl** uses an opaque surface with fine, unevenly spaced grooves. Soft highlights along the grooves near the top and bottom fade into the dark sides. The center label rotates under fixed lighting.
- **Open-reel tape**: choose Open-Reel Tape under Default Disc Style, then select Solid Color or Album Cover. Solid Color offers Brushed Silver, Champagne Gold, Vibrant Orange, Ivory White, Graphite Gray, Deep Wine Red, and Random, with Brushed Silver selected by default. For example, the current album dialog shows “全局默认 · 随机色开盘磁带” when the global default is open-reel tape with Random selected. The random color stays the same within an album and changes when switching albums. Available custom disc artwork takes priority.
- **Album disc style**: Select **当前专辑盘面样式** (Current Album Disc Style) in the plugin settings to set a style for the currently playing album. Reset restores the global default for that album. Custom disc artwork takes priority.
- **Cover cropping and disc framing**: Trim white borders on the large cover or frame the disc artwork separately on the secondary display. [See how to crop and frame artwork](#cover-cropping-and-disc-framing).
- **Transparent images**: custom PNG files retain their existing transparent backgrounds and center holes. An antialiased circular outer mask is applied. No extra center hole or hub ring is added.
- **Front-disc display**: enable the native plugin switch to draw the disc over the cover. Off by default. Front mode uses whole-disc motion with a short uniform fade. Compare at exposure 50; in front mode exposure controls horizontal travel, while 0 still shows only the cover.
- **Disc exposure setting**: open SPW Digital Disc settings in the plugin manager and adjust 0–100. Default 50 preserves the existing view; 100 shows the full disc. The host saves the value. The group fits the window, and cover-only mode returns without a retract delay.
- **Cross-album disc cache**: keeps up to 4 custom images under a combined 32 MiB normalized-pixel budget, including the active image. Least recently used entries are evicted. Candidate priority, file size, modification time and available file identity are checked before reuse; changed or deleted files are invalidated. Disabling the plugin or clearing current media releases the cache. Generated cover discs continue to use the host’s valid cover result.
- **Playback-linked rotation**: enable “Rotate while playing” to start gently over about 240 ms after ejection, then rotate once every 20 seconds at Standard speed. Pause and retraction freeze the angle; resume starts gently from that angle. Off by default; the cover stays still.
- **Page animations.** The transition style controls how the cover and disc enter and exit the secondary display. In Classic and Rolling modes, after rapid track changes, ejection plays for the final selection once it settles. In those two modes, CUE for Salt Player v0.6.0 can also trigger ejection between tracks in the same audio file.
- **Combined reflection**: the cover and CD have a short reflection that fades downward.
- Artwork on local disks and accessible network shares is read only. Generated artwork is kept in memory for display.

## Results Showcase

https://github.com/user-attachments/assets/8a289172-d79b-4e2e-9ba2-c7dc9ee5d86c


## Rotating Disc Animation, Album Logo, Artist Signature
https://github.com/user-attachments/assets/e3941598-958a-4aa5-a392-ae91a96079f2

## Record Sleeve Animation Style
https://github.com/user-attachments/assets/0a2ee3b3-1307-43c8-88de-8587d2932951

## Installation and use

This release requires SPW 1.20.0 or later. The Windows Steam 1.20.0 host archive was verified. Earlier compatibility records by platform are available in the [version history](CHANGELOG_HISTORY.md).

If the Microsoft Store edition is still on SPW 1.19.3, avoid opening a shared music library that SPW 1.20.0 on Steam has already upgraded. The older player may report a missing `36 → 35` database migration at startup.

1. Have `SPW_Digital_Disc_v1.21.0.spmod` ready to import.
2. In SPW's plugin manager, use the local plugin import option to select the `.spmod` file.
3. Grant `class-transform` and `library-read` when prompted, enable the plugin, and restart SPW.
4. Play a song from the local machine or an accessible network share. Click the bottom playback bar to open the primary detail page, then click the album cover to open the secondary display page.
5. On the secondary page, click the cover or CD to return. The cover starts shrinking back to its original position as the disc finishes retracting. You can also return during enlargement or ejection. Repeated clicks are handled once.

At Standard speed with regular frame updates, Classic Slide ejection takes about 700 ms. Delayed frames extend that time because the disc resumes from its last visible position. Returning from a fully open disc takes about 650 ms, with the cover shrinking and sliding back over the last 230 ms. In cover-only mode, the return takes about 180 ms. If changing the window or another event makes the original position unavailable, the display returns after disc retraction. Returning during ejection preserves the current pose and brakes for up to about 80 ms before retracting.

After a track change, the plugin waits for a selection-stability interval of about 280 ms and for the cover and disc lookup to be ready before ejecting the disc. Further track changes during this interval replace the pending request; intermediate songs are not replayed in sequence. Once a cover source takes over, old nodes from that transition cannot overwrite it. When the page is collapsed to the playback bar and reopened, the plugin waits until the host has fully expanded before replaying the cover-first entry and disc eject animations. The expansion process does not consume the disc animation's time.

Collapsing the entire playback detail page or disabling the plugin cancels unfinished animations and delayed return actions, preventing remnants from appearing over the mini player.

## Cover cropping and disc framing

Open **封面裁切与盘面取景** (Cover Cropping and Disc Framing) in the plugin settings. Both tabs change how artwork appears on the secondary display. The original artwork file stays intact.

The editor opens centered in the visible part of the player. Drag the empty space between the tabs and **Go to Playing Album** to move it. The album picker opens beside the editor. Opening or closing the list keeps the preview and footer buttons in place. The list prefers the right side and uses the left side or the screen edge when space is limited. Click the same button, now labeled **收起列表** (Hide List), or press Esc in the list to hide it.

The window opens with a preview of the album currently playing. After playback moves to another album, click **定位正在播放的专辑** (Go to Playing Album) at the upper right of either tab to switch the preview and edit that album. If the next track is on the same album, the button reloads that track's cover. Each album keeps its own draft until you click **Confirm** to save them together.

The preview can reuse the current cover that the player has already loaded or read embedded art from tracks on the selected album. If embedded art is unavailable, the editor checks the track folder for JPG, JPEG, PNG, or WebP files with the same name as the audio file or album, or named `cover`, `folder`, `front`, or `album`. For example, with untagged FLAC files and a `Folder.PNG` in the same folder, the album thumbnail and editor preview can both read that image. Tracks in numbered disc folders such as `CD1` or `Disc 1` can also use artwork one level up if the sampled track folders have no usable cover. For example, `THE BEST OF 2008/CD1/01.flac` can use `THE BEST OF 2008/folder.jpg` even when the album tag differs from the folder name. If the root contains `Intro.flac` and `Single.png` and the disc folder contains `CD1/Single.flac`, the preview can use the shared `Single.png`. An available `CD1/folder.png` takes priority over that shared image. Ordinary track folders are searched locally. After adding or replacing an image, click **重新读取封面** (Reload Cover).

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
> **The audio and custom disc image must be regular files in the same folder.** The folder can be on a local drive, a mapped network drive, or an accessible UNC share. Artwork lookup skips symbolic links to either file.
>
> Classic Slide and Rolling Ejection can show the default disc after about two seconds on a slow share. In Jewel Case mode, a previously shown custom disc stays visible during a same-folder track change. An empty tray awaits a confirmed result when changing folders.

For example, use `D:\Music\Album\cd.png` alongside `D:\Music\Album\01.flac`, or `\\NAS\Music\Album\cd.png` alongside `\\NAS\Music\Album\01.flac`.

| Priority | Filename |
| --- | --- |
| 1 | `cd.png` |
| 2 | `cd.jpg` |
| 3 | `disc.png` |
| 4 | `disc.jpg` |

By default, the first image that can be read and decoded takes priority. Use the lowercase names above. Songs in one directory share the artwork. Lookups use the access rights of the account running the player. HTTP and HTTPS streaming URLs are excluded from artwork lookup.

In plugin settings, click “自定义盘面查找顺序” (Custom disc artwork lookup order), drag the four rows into the desired order, and click Confirm. The top row is checked first. Reset restores the order shown above. The footer identifies the source for the current track, such as a custom image named `cd.png` or a CD-style disc generated from the album cover. The saved lookup order applies to all tracks.

For a transparent background or center hole, use a PNG with those transparent areas already prepared.

The main supported and tested range is **1000 × 1000 to 4000 × 4000 pixels**, including 3000 × 3000 custom PNG artwork. Display copies are capped at **2048 × 2048 pixels**; smaller images are not upscaled and originals are unchanged. Generated discs use an independent host-cover snapshot. Custom artwork is normalized in the background and reused across same-directory track changes or returns to another album after file validation. The budget covers retained custom-artwork pixels only, excluding temporary decoding allocations, host covers and other player memory. High-memory artwork is subsampled during decoding based on its pixel format and the JVM heap limit. Images over 32 MiB, 8192 pixels on either side, or 16 Mi pixels in total are rejected. Images above 4000 × 4000 pixels fall outside the main supported and tested range.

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
> 5. **Check transparency.** Temporarily enable `Test Colours` to inspect the edges and center hole against different backgrounds. Before exporting, disable that group and the `test sizes and basic rules` helper layer, leaving the area outside the disc and the center hole transparent.
> 6. **Export a PNG.** Keep **1000 × 1000 pixels**, enable transparency, name the image `cd.png` and place it in the same directory as the audio files.
>
> The PSD is for editing; the player reads the exported PNG. Keep an editable PSD copy for later changes.

## Settings

Open SPW Digital Disc settings in the plugin manager. Settings are restored after a restart. The plugin stores the custom disc artwork lookup order in its disc appearance settings and carries over the previous order when upgrading.

| Setting | Default | Behavior |
| --- | --- | --- |
| Custom disc artwork lookup order | Order shown above | Open the editor and drag the four filenames to set their priority |
| Disc exposure | 50 | Range 0–100; 0 shows only the cover, 100 moves the entire disc out; controls horizontal travel |
| Disc in front | Off | Controls overlap order independently of exposure |
| Rotate while playing | Off | Soft start after ejection, then clockwise at about 20 seconds per turn at Standard speed; freezes on pause and continues on resume |
| Eject/retract speed | Standard | Slow, Standard or Fast for the cover transition and disc travel |
| Disc rotation speed | Standard | Applies when rotation is enabled. Slow, Standard and Fast take about 30, 20 and 12 seconds per turn |

Front mode moves the complete disc with a short uniform fade at entry and exit. Front and back modes share the same travel. At exposure 100, the cover and disc barely overlap, so layer order has little visible effect. The native slider can display decimals; rendering rounds to an integer percentage, so `50.062717` is treated as 50.

The disc and its reflection rotate together. With playback active, acceleration begins as soon as ejection completes. Each start accelerates smoothly from rest over about 240 ms, then follows the selected speed (20 seconds per turn at Standard). Pausing or starting retraction freezes the current angle immediately. Playback resumes gently from that angle without replaying paused time. A new track starts upright. Ejection, retraction and exposure 0 do not rotate. Collapsing the secondary page to the mini player freezes the angle; reopening resumes after ejection completes. Returning to the primary page ends that presentation, so entering the secondary page again starts upright. Disabling rotation restores the upright orientation.

## Compatibility and limitations

- The rendering and state verification profile covers SPW 1.20.0 on Windows Steam. The cover entry and painter are discovered dynamically. The painter keeps its normalized implementation fingerprint, and critical sheet-state, playback and artwork-loading classes keep their fingerprint checks. Settings can still open when rendering cannot attach.
- Disc images are searched only in the audio file's directory using allowed filenames, without recursion, custom paths or automatic downloads.
- JPG preparation masks the outer circle but does not detect the disc, remove backgrounds inside the circle or create a center hole.
- If playback state cannot be read, rotation stops and logs `ROTATION_STATE_UNAVAILABLE`; artwork display retains its existing behavior.
- Window sizes, display scaling and rapid page changes depend on host behavior. Report problems using the repository's Issue templates.

### Troubleshooting

Open `cd-sample.log` in the plugin directory and copy the entries from the affected startup or playback interval.

| Symptom | Log entry | Action |
| --- | --- | --- |
| Host compatibility check fails | `HOST_REJECTED stage=host-profile` | Include this entry and the preceding `HOST_DETECTED` entry for the plugin version, host version, channel and OS. |
| A permission is missing | `START_FAILED stage=permissions missing=library-read` | Grant the listed permission in the host and enable the plugin again. Both permissions appear when both are missing. |
| Startup fails after granting permissions | `START_FAILED stage=cover-status-hook cause=…` | Include the entry and the host information. This example identifies cover status hook initialization. |
| Rotation freezes during playback | `ROTATION_STATE_UNAVAILABLE stage=read` | One entry covers a continuous outage. A successful read produces `ROTATION_STATE_RECOVERED`. If playback is paused at recovery, the disc waits until playback resumes. |
| Releasing a resource fails during shutdown | `STOP_WARNING stage=reel-raster cause=…` | This example identifies the reel texture. Cleanup continues with the remaining surfaces and draw hooks. Include this entry and the nearby shutdown lines when reporting the problem. |

A rotation error with `stage=bind` identifies a failure to bind the playback state interface. Include the host information when reporting it.

## Implementation

The plugin is written in **Java** and uses the SPW plugin API, Compose drawing, and Skia image decoding. It connects through the identified `FullScreenCover` entry point and renders the complete cover and CD in an independent Canvas. Disc images are read asynchronously. Compose observable state coordinates the transition from the native cover to the custom display.

## Build an installation package from source

Set `Plugin-Version` in `plugin/MANIFEST.MF` when changing versions. Building the plugin uses this version for the package filename and updates the plugin version example in the GitHub bug report form.

These steps generate a `.spmod` plugin. You do not need these development tools to install and use a prebuilt plugin.

### 1. Prepare the build environment

| Component | Requirement and purpose |
| --- | --- |
| JDK | Use the project's existing JDK 25 setup, including both `java` and `javac` |
| Gradle | Install Gradle 9.8 |
| Python | Python 3; on Windows, it must be available as the `python` command |
| SPW host file | `app\ffmpeg-x64.dll` from a supported SPW installation, including SPW 1.20.0 on Windows Steam |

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

If using PowerShell, configure the same environment variables and run this in the source directory:

```powershell
.\scripts\build.cmd "C:\Path\To\SPW\app\ffmpeg-x64.dll"
```

`build.cmd` requires the host path argument and does not install development tools automatically. Double-clicking it does not complete a build. To rebuild after changing the source, run the same command again.

### 4. Find and install the generated plugin

After the build reports `BUILD SUCCESSFUL`, look in the source directory's `dist` folder for:

```text
SPW_Digital_Disc_v1.21.0.spmod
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
| `Usage: build.cmd ...` | The host path argument is missing; use the complete command shown above |
| Host file is missing or cannot be read as a ZIP | Check that the file is the matching SPW installation's `app\ffmpeg-x64.dll`, not a different file with the same name |
| `fingerprint mismatch`, missing host classes, or interface-related compilation errors | The host may not match the supported version; use the matching version instead of bypassing the checks |
| The build failed, but an older file is still in `dist` | An existing file does not mean this build succeeded; check the current Gradle result |

The pre-build check verifies SHA-256 fingerprints for the host archive and key classes, then resolves the cover entry and target by signature and verifies the unique static call site.

## Third-party components and license

The project uses the [MIT License](../LICENSE).

See [Third-party notices](THIRD_PARTY_NOTICES.md) (Chinese) for details. The project does not distribute sample commercial album covers, disc artwork, or the SPW host and its dependencies. User-provided music and images are outside the scope of this project's MIT license.

