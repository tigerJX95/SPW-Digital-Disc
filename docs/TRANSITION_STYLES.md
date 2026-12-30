# 动画样式、唱片盒与 360° 欣赏

SPW Digital Disc v1.22.0 · [使用说明](README.md) · [内页与封底图解](BOOKLET.md) · [彩胶花纹](VINYL.md) · [English](#english)

在 `manual/` 的[中文图文手册](../manual/SPW_Digital_Disc_v1.22.0_Guide.pdf)中，第 1 页演示如何选择包装，第 6 页介绍 360° 的五个按钮，第 7 页说明收碟与返回曲库的区别。

## 出碟动画与包装

打开 **SPW Digital Disc → 出碟动画与包装 → 出碟动画样式**。选定后点「确认」，从一级歌词页重新点封面即可查看。取消会放弃本次修改。

| 选择 | 打开时 | 收回时 |
| --- | --- | --- |
| 经典平移（默认） | 封面放大，盘面从封面实际右边缘滑出。竖幅和横幅封面均保留比例 | 点封面或碟片，收碟尾段封面缩回歌词页 |
| 滚动出碟 | 碟片边滑边滚。出碟量为 50 时约滚动半圈，到位时盘面方向与原图一致 | 点封面或盘面，反向滚回 |
| 唱片盒 | 选择透明盒或双折纸盒。左侧是曲目与图册，右侧为完整盘托 | 点盘面或盒内空白处合盖。开盖中途返回会从当前角度收回 |

- **包装选项变灰**　只有「唱片盒」启用包装选择。第一次选择时预选透明盒。切回平移或滚动会记住上次选的包装。
- **出碟量与前置**　出碟量默认 50，设为 0 只显示封面。平移和滚动的数值控制盘面移出距离，设为 100 时整张露出。想让唱片盖在封面上，开启「碟片前置展示」。这两项在唱片盒模式下不会改变盘托上的摆放位置。
- **速度与转动**　标准档平移和滚动先用约 260 毫秒放大封面，再用约 700 毫秒出碟。收回约 650 毫秒，最后约 230 毫秒包括封面归位。实际用时受帧间隔影响。「出收碟速度」和「碟片旋转速度」分别控制过渡与持续转动。
- **签名和倒影**　平移与滚动时的倒影随组合画面变化。首次展开或切换专辑时，签名随画面稳定后渐显。同专辑共用签名时保持显示。唱片盒在封面可见时显示签名。[设置签名图片](COVER_SIGNATURE.md)

## 从曲库返回二级页

想保留开盒状态，等开盒完全结束后，直接收起播放页去看曲库。保持同一首歌，再点底部播控条，打开的盒子会跟随播放页背景上移并放大。平移、滚动也适用。盘面保持展开，暂停时保留转角。鼠标点击区域随画面移动。

想重新看一次动画，先点盘面收回到一级歌词页，再点封面。主动收碟、切歌、换 CUE 分轨、改变包装或出碟量后不沿用原先的展开状态。动画途中、360° 欣赏中和重启播放器后也不恢复展开状态。

## 唱片盒

| 位置 | 透明盒 | 双折纸盒 |
| --- | --- | --- |
| 盒盖 | 透明塑料、斜向反光和压住纸边的弧形卡扣 | 哑光纸面、折痕和分层纸边 |
| 盘托 | 深灰塑料托盘 | 墨绿色底，带两处取碟缺口 |
| 中缝 | 槽内的纸条 | 印在折脊上的专辑名 |
| 没有封底图时 | 可看到盘托轮廓 | 纸面唱片压纹 |

### 看盒脊配色

平铺时看盘托左侧的中缝，点击上方「360°」合盖，按住左键左右转动即可看外侧盒脊。两处从专辑正面封面取色。纯黑、近白和缺图时分别处理明暗与纸张底色。盒脊文字居中，过长的标题会滚动。中英文混排保留完整的数字和英文，纯中文可逐字直立。更改彩胶颜色只改变盘面。

![同一组七种封面条件下的透明盒和双折纸盒配色。每组左侧是中缝，右侧是外侧盒脊。](images/cases-spines.png)

### 曲目和图册

- **点歌**　左右箭头翻曲目页，点一行从歌曲或对应分轨的起点播放。当前曲目高亮。长歌名短暂停留后横向滚动，鼠标移到另一行长标题上时优先滚动那一行。移开后回到播放行。
- **多碟与 CUE**　同专辑按碟号分组，每碟沿用原始轨号。配合能提供分轨信息的 CUE for Salt Player，可显示外置 CUE 和 FLAC 内嵌 CUE 的分轨。没有对应分轨接口时按播放器可用的曲库条目展示。整轨的文件名决定同目录盘面图的碟号，详见[示例](README.md#自定义盘面图片怎么放)。
- **播放范围**　专辑队列接管成功后，上一首、下一首、续播与随机播放在当前专辑内进行。回到一级页后从当前曲目按「歌曲」页全曲库顺序继续，保留进度、暂停状态和播放模式。
- **翻图**　左页底部中央的书本打开扫描内页。右上角的叠图打开封底，单图打开封面。只在普通二级页点歌、阅读和翻页。要把某一页带入 360°，先翻到那一页，进入 360° 后再开盖。[内页图解与文件命名](BOOKLET.md)

## 360° 欣赏与取放碟

开盒后点正上方的「360°」，盒盖会合上，盒子缩小并上移。把鼠标放在工具栏上方的展示区，按住左键拖动可看正面、侧边、盒脊和封底，松手停止。短距离拖动和再次起拖也能调整角度。向上滚轮放大，向下缩小。

| 从左数 | 碟片在盒内时的操作 |
| --- | --- |
| 1　复位 | 恢复默认角度和大小，保留当前开合状态 |
| 2　开盖／合盖 | 在当前视角和倍率下开合，动作中再点可反向。开盖后能看到先前选择的曲目页、封面、封底或整张内页 |
| 3　取碟／放回 | 闭盒也能直接点取碟。会先开盖、回正，盘面离开卡扣后居中展示。取放途中再点可反向 |
| 4　完整显示／恢复缩放 | 放大镜先把整盒缩到默认尺寸的 50%，方便旋转查看四角。再点恢复先前倍率，保留新角度。滚轮随时可接管缩放 |
| 5　返回盒内 | 回到二级页，可继续查看内页、点歌或收碟 |

**取出后只看盘面正面。** 盘面尺寸随窗口适配，拖动、滚轮不再调整单独的碟片。底部只保留「合盖」「放回」「返回盒内」三个按钮。点「放回」会回到取碟前的视角与倍率，盒盖保持打开。点「合盖」或「返回盒内」会先自动放回。取放过程不切歌，也不改变音频进度。

**播放旋转**　「播放时旋转碟片」默认关闭。开启并处于播放状态时，开合盖期间盘面保持角度，绘出完全开盖画面后至少等待 80 毫秒，再用约 240 毫秒平滑起转。同专辑换曲、换分轨或跨碟保留转角。换专辑从正位开始。暂停会停在当前角度。这项设置与手动旋转整盒各自独立。

## 封面签名

将透明背景的 PNG 放在曲目旁，命名为 `signature.png` 或 `签名.png`。同一目录中同时有这两个文件时优先使用 `signature.png`。横向签名从左向右渐显，竖向签名从上向下渐显。同一专辑共用的签名在切歌时保持显示。

查看[封面签名设置](COVER_SIGNATURE.md)，或下载样图 [横向](../examples/signature.png) · [竖向](../examples/signature-vertical.png) · [斜向](../examples/signature-diagonal.png)。

## English

[User guide](README_EN.md) · [Read a booklet](BOOKLET_EN.md) · [Colored vinyl](VINYL_EN.md)

In the [English illustrated guide](../manual/SPW_Digital_Disc_v1.22.0_Guide_EN.pdf) under `manual/`, see page 1 for case selection, page 6 for the five 360° controls and page 7 for the two ways to return to your album.

### Choose the transition

Open **出碟动画与包装** (Ejection and packaging), select the transition and confirm. Return to the lyrics page and click the cover. Slide is the initial choice. Selecting Record case enables the packaging row and initially selects the clear jewel case. Switching back to slide or roll preserves the last package.

| Style | Opening and return |
| --- | --- |
| Slide | The cover enlarges and the disc slides out from the visible edge. Click the disc or cover to retract |
| Roll | The disc rolls as it slides, roughly half a turn at 50% exposure. It finishes upright and rolls back in reverse |
| Record case | The clear lid swings on its hinge. A gatefold opens at the spine. Click the disc or an empty area inside to close, including partway through opening |

Exposure defaults to 50. Zero leaves only the cover. In slide and roll modes, 100 reveals the whole disc. Front-disc display places the disc above the cover. Cases show the full tray at any positive exposure. At Standard speed, slide and roll use about 260 ms to enlarge the cover, then 700 ms to eject. Retraction takes about 650 ms, with the last 230 ms including the cover's return. Timing varies with frame delivery. Shared [signatures](COVER_SIGNATURE.md#english) stay visible across tracks on an album.

### Restore the open view

Collapse the player directly to the library after the disc or case fully opens. Reopen the same track from the playback bar. The open view rises and scales with the background, preserving the angle while paused. The controls move with it. To replay the transition, retract the disc first, then click the cover again. The previous view is discarded on track or CUE segment change, a change of package or exposure, a partial transition, leaving the 360° viewer for the library or restarting the player.

### Case details

The jewel case has a clear reflective lid, clips, an inset spine and a dark tray. The gatefold uses layered paper, a printed fold and a green tray with two cutouts. Both sample the front cover for the spine and adjust the text for contrast. In the [seven palette examples](images/cases-spines-en.png), each pair shows the open inner strip on the left and the closed spine on the right. The top row is the jewel case. The bottom row is the gatefold.

On the track page, click a track or CUE segment to start it. Hover over a long title to scroll it. Disc numbers group the original track numbers. A compatible CUE provider can supply separate tracks. With album playback active, previous, next, automatic advance and shuffle stay within the album. Returning to the lyrics page restores the Songs library at the current position, retaining pause state and mode. The book at the bottom opens scans. The upper-right buttons lead to the back and front covers.

### Inspect the case and disc

Select 360° above the open case. It closes, shrinks and moves up. Drag with the left mouse button above the toolbar to turn the whole case. Release to stop. Scroll up to enlarge or down to shrink.

| Button from the left | With the disc in the case |
| --- | --- |
| 1 · Reset | Restore angle and zoom, retaining the current lid position |
| 2 · Open or Close | Open at the current angle and zoom. Click again to reverse. The inner panel shows your selected view, including a whole booklet page |
| 3 · Take out or Put back | A closed case opens and turns forward first. Click again to reverse the transfer |
| 4 · Fit or Restore zoom | Fit the corners at half the default size, then restore the earlier zoom while retaining the new angle. Scrolling takes over |
| 5 · Return | Go back to the open album to read, change pages or select tracks |

The removed disc stays front-facing and fits the window. Dragging and scrolling have no effect on the detached disc. Three buttons remain — Close, Put back and Return. Put back restores the earlier case view and zoom with the lid open. Close and Return put the disc back first. Inspection leaves playback and the track position intact.

Playback rotation starts off. With it enabled during playback, opening or closing the lid holds the disc angle. After a fully open frame is drawn, the disc waits at least 80 ms and accelerates over about 240 ms. Changing tracks or discs within an album preserves the angle. A new album starts upright. Pausing holds the current angle.
