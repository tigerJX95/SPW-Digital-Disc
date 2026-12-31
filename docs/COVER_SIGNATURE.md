# 封面签名

SPW Digital Disc v1.23.0 · [使用说明](README.md) · [User guide](README_EN.md)

[English](#english)

**制作建议：签名和 Logo 最好使用透明背景的 PNG 图片。** 导出时保留透明区域，叠在封面上只显示笔迹或图案。插件需要图片含有透明区域。源码包的 [示例签名](../examples/signature.png) 可直接复制使用。

签名默认位于左下角，宽为可见封面的 30%。

唱片盒样式默认展开曲目内页。点右上角的封面图标后，签名在盒盖到位且封面可见时渐显。同专辑切歌保留共用签名，合盒时已显示的签名渐隐。

## 图片查找顺序

| 顺序 | 文件名 | 查找依据 |
| --- | --- | --- |
| 1 | `album-logo.png` 或 `专辑标志.png` | 整张专辑统一显示。编号分盘优先查专辑根目录，再查当前碟目录。 |
| 2 | `艺术家名.png` | 普通歌曲用曲目艺术家，CUE 整轨用当前分轨单独标注的演唱者。 |
| 3 | `专辑艺术家名.png` | CUE 优先查专辑级署名，再查播放器的专辑艺术家。「群星」等合辑标签会跳过。 |
| 4 | `signature.png` 或 `签名.png` | 通用签名。 |

每一级内，同一目录中的英文固定文件名优先于中文别名。除专辑统一图外，先查音频所在目录，再查 `CD1`、`Disc 2` 等分盘的上一级。无法读取的图片会跳过，继续查找。艺术家文件名请与标签中的完整署名一致，例如 `孙燕姿.png` 或 `孙燕姿 & 梁靜茹.png`。

要让电影原声带的所有曲目和分轨共用一个透明 Logo，把图片命名为 `专辑标志.png`，放在专辑根目录即可。合辑可以分别放每位演唱者的签名，随当前曲目换图。

可使用 CUE for Salt Player v1.1.0 获取当前分轨的演唱者和 CUE 专辑署名。没有分轨署名时，会继续查专辑艺术家和通用图片。专辑统一 Logo 只需放在对应目录。替换图片或修改设置后，可以切到另一目录的曲目再切回来，重新读取图片。

## 签名动画随专辑播放

经典平移、滚动出碟和唱片盒共用以下规则。封面移动时，签名随封面的变换和倒影。首次渐显在当前样式稳定且封面可见后开始。在 360° 欣赏里，签名或 Logo 随正面封面旋转。

- **进入二级页。** 每次打开二级展示页，等封面放大、出碟完成且图片可用后，横向签名或 Logo 从左到右渐显，纵向图片从上到下渐显，时长约 480 毫秒。接近方形的图片有明确斜向时沿斜向渐显，方向不明显时在约 240 毫秒内整体淡入。出碟量为 0 时，封面放大到位后即可开始。
- **同一专辑内切歌。** 在二级页内切换共用同一张图的曲目时，签名或 Logo 随封面保持显示，尚在渐显时接着播放。若下一首歌或分盘匹配到另一张签名，且当前专辑已显示过签名，等封面和盘面稳定后直接显示完整图片。
- **切换专辑。** 新专辑首次显示签名时重新播放渐显。播放顺序为 A 专辑第 1 首 → A 专辑第 2 首 → B 专辑 → A 专辑时，A 的第 2 首直接显示，切到 B 和返回 A 时分别触发各自的首次渐显。即使 B 没有签名，返回 A 时也会重新渐显。
- **提前切歌或收回。** 如果当前专辑的签名尚未绘制，后续同专辑曲目仍可触发首次渐显。返回一级页时，已经显示的部分用约 180 毫秒渐隐。出碟量为 0 或切歌途中返回时也会渐隐。签名随封面摆动，倒影与签名使用相同的动画进度。

同一专辑根目录下，专辑名相同的曲目共享签名动画状态，即使专辑艺术家标签不同。编号分盘目录共用上一级专辑目录。个别曲目缺少专辑名时，可按目录和专辑艺术家延续上次的记录。分散在不同目录的专辑可通过一致的专辑名和专辑艺术家合并识别。

已显示状态随本次二级页展示保留。收回后重新打开二级页，会在画面稳定后再次播放渐显。

## 调整落款

在签名图片所在目录添加 `signature.properties`。省略的选项采用默认值。

```properties
corner=bottom-left
width=30
autoContrast=true
```

| 选项 | 可用值 |
| --- | --- |
| `corner` | `bottom-left`、`bottom-right`、`top-left`、`top-right` |
| `width` | 签名宽度占可见封面宽度的百分比，范围 10–45。保留长宽比，高度最多占封面的 33%。 |
| `autoContrast` | `true` 根据落款区像素在需要时添加描边，`false` 使用 PNG 原色。 |

PNG 文件上限为 32 MiB，单边最多 8192 像素，总像素最多 16,777,216。插件会先裁去透明留白，再生成最长边不超过 512 像素的绘制纹理。签名缺失或读取失败时，页面正常显示封面和盘面。

## English

**Use PNGs with transparent backgrounds for signatures and logos.** The image must contain a transparent area. The [example signature](../examples/signature.png) in the source archive is ready to copy.

The signature defaults to the bottom-left corner at 30% of the visible cover width.

The lookup order is the album-wide logo (`album-logo.png` or `专辑标志.png`), the current song or CUE track artist's exact name with `.png`, the album artist's exact name with `.png`, then `signature.png` or `签名.png`. English fixed filenames take priority over their aliases in the same folder. For numbered disc folders, the root album logo takes priority. Other images are looked up beside the audio first and then in the parent album folder. Unreadable files are skipped. Compilation album credits such as “Various Artists” are skipped in album-artist matching.

CUE for Salt Player v1.1.0 provides the active track's artist and the CUE album credit. When the track's artist credit is unavailable, album-artist and generic images are still usable. To reload an edited image or setting, play a track in another folder and then switch back.

Each time the secondary view opens, the first signature or album logo reveals after the image loads and the selected [transition style](TRANSITION_STYLES.md#english) settles. In cover-only mode, it starts after the cover expands. Horizontal images reveal from left to right and vertical images from top to bottom. Near-square artwork with a clear diagonal axis reveals along that axis. The directional reveal takes about 480 ms. Images without a clear direction fade in over about 240 ms.

When tracks in an album share a signature or logo, the image stays on the cover during the track change, and an in-progress reveal continues. If the next track or numbered disc supplies its own image after an image has already appeared for the album, the complete replacement appears after the display settles. Switching albums enables the reveal again, including after an album without a signature. If you change tracks before the first signature is drawn, the next track in the same album can still trigger the reveal. The visible strokes fade out over about 180 ms when returning to the primary view, including in cover-only mode or during a track change. The signature and its reflection share the same progress.

Tracks with the same album title and album folder share the reveal state even if their album artist tags differ. Numbered disc folders use their common parent folder. When an individual track has no album title, the folder and album artist can retain the last known album. Use consistent album titles and album artists when an album spans separate folders.

Reveal state lasts for the current secondary view. Closing and reopening the view starts a new reveal after the cover settles.

Use the `signature.properties` example above to customize the corner and width. Width ranges from 10% to 45% of the visible cover width, with aspect ratio preserved and height capped at 33% of the cover. Set `autoContrast=false` to keep the PNG's original appearance.

The PNG may be up to 32 MiB, with at most 8192 pixels on either side and 16,777,216 pixels in total. The rendered texture is cropped to its visible contents and limited to 512 pixels on its longest side.
