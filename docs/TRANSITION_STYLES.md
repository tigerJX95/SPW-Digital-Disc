# 动画样式

[English](#english)

在 SPW 的插件管理中打开 SPW Digital Disc 的设置，选择「动画样式」，然后重新进入二级展示页。经典平移和滚动出碟共用出碟量、盘面样式和前置设置。唱片盒沿用动画速度、盘面样式、自定义盘面与播放旋转。默认采用经典平移，从早期测试版升级时，原透视出碟、电影式展开、翻盖展开与空间分离选项也会使用经典平移。

| 样式 | 出碟与收回 |
| --- | --- |
| 经典平移 | 封面放大并移向展示位置，碟片向右滑出。收碟尾段封面回到一级页。 |
| 滚动出碟 | 碟片一边移动一边滚动，出碟量 50 时约半圈，停靠时盘面回到原图方向。启用播放旋转时从停靠角度接续。收碟时反向滚回。 |
| 唱片盒 | 封面边放大边绕左侧铰链打开，展开后左侧显示曲目、右侧是盘面托盘。点击盘面或盒内空白可合盒返回。 |

每次打开二级页或在该页切换专辑，签名会在画面稳定后渐显。同专辑切歌时，共用的签名随封面保持显示。若换用另一张签名，且本次已显示过签名，画面稳定后直接显示完整图片。详见 [封面签名](COVER_SIGNATURE.md)。

## 唱片盒

- 唱片盒打开后，点盒体上方带环形箭头的「360°」图标。按住鼠标左键拖动可横竖旋转，查看封面、盒脊、上下边缘、侧面和背面。滚轮缩放，点复位图标恢复初始角度和倍率，点返回图标回到之前的封面或内页。三个图标的操作名称会在悬停时沿同一水平线显示。欣赏期间沿用当前专辑播放范围。
- 背封优先读取专辑目录内的 `back.png`、`back.jpg`、`back.jpeg`，也支持对应的「背封」文件名，忽略大小写。编号分盘先查专辑根目录，再查当前分盘。扫描图完整拉伸铺满盒背内框。盒体转动或缩放时，底部的柔影随投影变化。没有可用扫描图时，显示默认的盒背材质。编辑扫描图后重新进入「360° 欣赏」即可重新读取。
- 打开后，封面和内页贴在透明盒盖内侧，纸边高出盒底，四个弧形卡扣搭在纸边上。点右上角的图片图标查看专辑图和签名。有本地背封时也可切换至背封。点列表图标回到内页。正背封上的图标和提示文字在亮底用黑色，暗底用白色。图标无底框，悬停时在图标左侧同一水平中线显示「显示封面」或「显示曲目列表」。封面签名在盒盖展开、封面可见后渐显，合盖时已显示的签名淡出。
- 有曲库读取权限时，内页显示同一专辑目录及编号分盘目录中的曲目。展开到位后即采用专辑队列。点播另一首从选中的曲目开始。多碟专辑在轨号前显示 CD1、CD2 等碟号。碟号、轨号、曲名和时长共用字号、字重和文字基线，同一专辑翻页时各列保持对齐。当前曲目整行高亮，左侧提示线与文字之间留有间距。轨号至少两位，保留原曲序。例如宿主编号 1001、1002、1006、1011 显示为 01、02、06、11，2001 显示为第二碟的 01。已有的三位轨号会完整显示。缺少轨号的曲目排在本碟有轨号的曲目之后，依次续号。长专辑用右下角的无框箭头翻页，页首和页末不可用的箭头变暗。
- 在 SPW 1.20.0 上启用提供分轨接口的 CUE for Salt Player 后，外置 CUE 和 FLAC 内嵌 CUE 的每条可见分轨各占一行，使用 CUE 的原始轨号、曲名和时长。识别出分轨后，内页以分轨替换整轨条目，总时长按显示的分轨累加。普通歌曲可与分轨混排。多碟专辑标出 CD 号，每碟保留自己的曲序。仅在歌曲页隐藏的分轨仍可在盒内显示，从曲库移除的分轨会跳过。
- 在盒内点分轨即跳到其起点。自然播完或使用上一首、下一首会更新高亮与页码。同一专辑内切歌时，盒盖保持展开，中缝始终显示专辑名。中缝槽内嵌暖米色纸纹长条，两端各有两道细线，两侧保留塑料槽壁。英文专辑名用深色粗斜衬线体沿盒脊居中，按可见字形放大。中缝和 360° 盒脊共用排版规则。中英文混排时，英文、短横和中文沿盒脊横排成一行。纯中文逐字直立，单独附加的 WAV、FLAC 等格式标签保留整组。按纸条宽度放大字形，标题过长时循环滚动。
- 封面 CD 和自定义 CD 沿用原有中心弹齿。黑胶、彩胶用四齿小轴，磁带盘用三齿小轴，各自贴合中孔。旋转时卡齿固定在盘托上。修复唱片盒合上返回一级页时封面尺寸偶发回弹。盒盖和封面跟随播放器的绘制帧更新。合盒途中封面已经向左缩回。无封面曲目的空白碟和盘托随盒盖淡出。若一级页的音符占位图尚未稳定，可等最多 100 毫秒再缩回。
- 二级页按当前专辑选择下一曲。返回一级页后，播放范围恢复为「歌曲」页的完整曲库，沿当前播放的歌曲或分轨继续。歌曲页有搜索词时，返回队列仍覆盖全库。顺序播放沿歌曲页排序，随机播放从当前范围选择，单曲循环依旧循环当前曲目。开合页面沿用当前进度、暂停状态和播放模式。
- 单独启用数字化碟片或搭配旧版 CUE 时，盒内使用椒盐已有的曲库条目。旧版 CUE 提供的当前分轨署名仍可供封面签名使用。缺少曲库读取权限时，内页仅显示当前条目，播放器沿用已有队列。若歌曲页排序暂时不可读，使用宿主返回的完整曲库顺序。
- 出碟量大于 0 时显示完整盘面，设为 0 时仍只显示封面。右侧依次采用自定义盘面图片、专辑单独设置和全局默认盘面，支持 CD、黑胶、彩胶与开盘磁带。启用播放旋转后，唱片盒按专辑保留转角。同专辑切歌、切换 CUE 分轨或跨碟时延续当前转角，换专辑时从正位起转。同目录及同专辑跨分盘等待时可暂留上一张自定义盘面。切到其他专辑时，托盘等待新盘面的结果。

## 对照方法

1. 将 [签名样图](SIGNATURE_DIRECTION_TEST.md) 放到曲目旁，命名为 `签名.png` 或 `signature.png`。关闭播放旋转，出碟量设为 50，用有文字的盘面验证滚动结束时的方向。
2. 切到同专辑共用签名的另一首歌，确认收碟和出碟期间签名保持显示。切换专辑后，用横签和竖签分别检查从左到右、从上到下的首次渐显。
3. 用滚动出碟在滑出中途返回，观察盘面收回和签名淡出。出碟量设为 0 时，可验证封面到位后的签名。

## English

Open the plugin settings and select **动画样式** (Transition style). The change applies the next time the secondary display opens. Classic Slide and Rolling Ejection share the speed, exposure, artwork, and layering settings. Jewel Case uses the same speed, disc appearance, custom artwork, and playback rotation settings. The default is Classic Slide. Earlier Perspective Ejection, Cinematic Reveal, Hinged Cover, and Spatial Separation settings use Classic Slide.

| Style | Motion |
| --- | --- |
| Classic Slide | The cover enlarges and moves into position, then the disc slides out. The cover returns to the primary page as the disc retracts. |
| Rolling Ejection | The disc rolls as it slides out, roughly half a turn at 50% exposure. It reaches the orientation of the original artwork. Playback rotation continues from that angle when enabled. Retraction rolls in reverse. |
| Jewel Case | The cover enlarges and opens on its left hinge. The open case shows the track booklet on the left and a full disc tray on the right. |

Shared signatures stay on the cover during track changes within an album. A different signature appears in full after the display settles if the album has already shown its signature. Opening the secondary view or switching albums enables the reveal again. See the [cover signature guide](COVER_SIGNATURE.md#english).

In Jewel Case mode, use the icon in the top-right corner to switch between the track booklet, signed cover and available back cover. Icons and hints on the artwork turn black over light areas and white over dark areas. Hover over the unframed icon for a text hint aligned to its left. Use the unframed arrows at the bottom right to turn pages. Disc labels, track numbers, titles and durations share the same font size, weight and baseline. The columns stay aligned across pages, and the active-row marker leaves a gap before the first label. Track numbers have at least two digits and keep their original gaps. For example, 1001 and 1006 appear as 01 and 06 on disc one, and 2001 appears as 01 on disc two. Three-digit tracks retain all digits. Untagged tracks follow the numbered tracks on their disc. The active row is highlighted. Select a song to start the displayed album queue at that track. On SPW 1.20.0, enable a version of CUE for Salt Player with the cue track API to see external or embedded FLAC cue tracks with their individual numbers, titles and durations. Selecting a cue track seeks to its start. The highlight follows it across pages. With an older or absent CUE plugin the booklet uses native library entries. Existing CUE artist credits remain available for signatures. Exposure above zero shows the full tray. Zero keeps the cover-only view. The tray follows custom artwork, then the album-specific or global CD, vinyl, or reel-to-reel appearance. In Jewel Case mode, changing tracks, cue tracks or discs within the same album preserves the angle. A new album starts upright. The last custom disc can stay visible during a same-folder or same-album disc lookup. On an album change, the new disc waits for the lookup result. The printed insert casts a short shadow on the transparent lid beneath four curved tabs. The spine keeps the album title throughout track changes. A warm ivory paper strip with paired end rules sits inside the spine channel. English titles are centered along the spine in dark bold italic serif type and sized to fit the visible glyphs. Both spines display mixed Chinese and English titles on one line, keeping the original dash and the Chinese text aligned with the English. Chinese titles remain upright, including those with a format tag such as WAV or FLAC. Type fits the width of the paper strip and long titles scroll. Year digits in upright Chinese titles are stacked individually, and the range dash becomes a vertical line.

Cover CDs and custom CD artwork keep the original retaining hub. Vinyl uses a small four-finger spindle and reels use a three-finger spindle. Both stay fixed to the tray as the face rotates. The lid and cover follow the player’s frame clock. The cover starts moving left before the lid closes fully. For tracks without artwork, the blank disc and tray fade beneath the lid. If the primary placeholder is still settling, the shrink can wait up to 100 ms.

Select the circular arrow marked **360°** above the open case. Drag with the primary mouse button to inspect its six sides, and scroll to zoom. The reset icon restores the starting angle and zoom. The return icon restores the previous inside view. Hover over an icon to see its label beside it, at the same height. Playback stays within the album. The plugin looks for `back.png`, `back.jpg`, or `back.jpeg`, with `背封` as an alternate basename. Filename matching is case-insensitive. For numbered disc folders, the shared album folder is searched before the current disc folder. Scans stretch to fill the back insert. The soft shadow follows the projected case as it turns and scales. The default back material appears when a scan is unavailable. Reopen the 360° view to reload an edited scan.

With library access, the secondary view uses the current album once open. Going back restores the full, unfiltered Songs library at the current track, including its cue position. Sequential and shuffle playback follow the active scope. The player keeps its position and pause state. When the Songs sort is unavailable, the native library order is used. Without library access, the view shows the current item and the player keeps its existing queue.
