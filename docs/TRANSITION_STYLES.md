# 动画样式

[English](#english)

在 SPW 的插件管理中打开 SPW Digital Disc 的设置，选择「动画样式」，然后重新进入二级展示页。两种样式共用出收碟速度、出碟量、盘面样式和前置设置。默认采用经典平移，从早期测试版升级时，原透视出碟、电影式展开、翻盖展开与空间分离选项也会使用经典平移。

| 样式 | 出碟与收回 |
| --- | --- |
| 经典平移 | 封面放大并移向展示位置，碟片向右滑出。收碟尾段封面回到一级页。 |
| 滚动出碟 | 碟片一边移动一边滚动，出碟量 50 时约半圈，停靠时盘面回到原图方向。启用播放旋转时从停靠角度接续。收碟时反向滚回。 |

每次打开二级页或在该页切换专辑，签名会在画面稳定后渐显。同专辑切歌时，共用的签名随封面保持显示。若换用另一张签名，且本次已显示过签名，画面稳定后直接显示完整图片。详见 [封面签名](COVER_SIGNATURE.md)。

## 对照方法

1. 将 [签名样图](SIGNATURE_DIRECTION_TEST.md) 放到曲目旁，命名为 `签名.png` 或 `signature.png`。关闭播放旋转，出碟量设为 50，用有文字的盘面验证滚动结束时的方向。
2. 切到同专辑共用签名的另一首歌，确认收碟和出碟期间签名保持显示。切换专辑后，用横签和竖签分别检查从左到右、从上到下的首次渐显。
3. 用滚动出碟在滑出中途返回，观察盘面收回和签名淡出。出碟量设为 0 时，可验证封面到位后的签名。

## English

Open the plugin settings and select **动画样式** (Transition style). The change applies the next time the secondary display opens. Both styles share the speed, disc exposure, artwork, and layering settings. The default is Classic Slide. Earlier Perspective Ejection, Cinematic Reveal, Hinged Cover, and Spatial Separation settings use Classic Slide.

| Style | Motion |
| --- | --- |
| Classic Slide | The cover enlarges and moves into position, then the disc slides out. The cover returns to the primary page as the disc retracts. |
| Rolling Ejection | The disc rolls as it slides out, roughly half a turn at 50% exposure. It reaches the orientation of the original artwork. Playback rotation continues from that angle when enabled. Retraction rolls in reverse. |

Shared signatures stay on the cover during track changes within an album. A different signature appears in full after the display settles if the album has already shown its signature. Opening the secondary view or switching albums enables the reveal again. See the [cover signature guide](COVER_SIGNATURE.md#english).
