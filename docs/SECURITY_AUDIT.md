# SPW 数字化碟片 v1.22.0 · 权限与本地文件

[使用说明](README.md) · [English](#permissions-and-local-files)

## 插件为什么需要这两项权限

- `class-transform` 让插件接入播放器的封面绘制流程，显示碟片、唱片盒和切换动画。找不到匹配的绘制入口时，播放器保留原生封面。
- `library-read` 用于读取曲库信息，按专辑、碟号与音轨组织盒内曲目。

## 本地图片与日志

插件从本地文件和音频内嵌图片中查找封底、内页和盘面。原图保持不变。`Booklet`、`内页` 和 `Artwork` 中的 JPG、JPEG、PNG 可以自由命名。插件只读取目录下的普通文件，跳过子目录和符号链接。每组最多检查排序后的前 128 张候选图片，详见[内页与封底](BOOKLET.md)。

内页图片的单文件上限为 32 MiB，长边上限为 8192 像素，总像素不得超过 16,777,216。图像解码还会临时占用内存。遇到超限的扫描页，建议保留原件，另存一份较小的副本放进内页目录。

`cd-sample.log` 达到约 1 MiB 后，上一份日志保存在 `cd-sample.previous.log`。反馈问题时仅摘录相关时段，并移除个人路径等隐私信息。

## Permissions and local files

- `class-transform` connects the disc and case views to the player's cover rendering. If the plugin cannot identify the required entry point, the player keeps its own cover.
- `library-read` lets the plugin organize tracks by album, disc number and track number.

The plugin reads artwork from local files and embedded images. It leaves the originals unchanged. The booklet reader checks ordinary JPG, JPEG and PNG files directly inside `Booklet`, `内页` and `Artwork`. It skips subfolders and symbolic links and considers up to 128 sorted files in each group. See [Booklets and back covers](BOOKLET_EN.md).

Each booklet image can be up to 32 MiB, 8192 pixels on its longest side and 16,777,216 pixels in total. Decoding uses additional temporary memory. For a larger scan, keep the original and put a smaller copy in the booklet folder.

When `cd-sample.log` reaches about 1 MiB, the previous log is kept as `cd-sample.previous.log`. When reporting an issue, share only the relevant entries and remove private details such as personal folder paths.
