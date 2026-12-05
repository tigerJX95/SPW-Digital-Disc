# v1.19.0 历史回归核查

以仓库的[历史版本](CHANGELOG_HISTORY.md)和 [GitHub 已关闭议题](https://github.com/tigerJX95/SPW-Digital-Disc/issues?q=is%3Aissue%20is%3Aclosed)为基线，核查 v1.0.0 至 v1.12.0（含）记录过的缺陷和回归。相同现象按初次出现和后续修复合并记录。v1.18.0 的两项保存修复也纳入本次核查。

## 早期缺陷复查

| 历史版本 | 缺陷或行为 | 本版核查 |
| --- | --- | --- |
| v1.0.0–v1.0.1 [#1](https://github.com/tigerJX95/SPW-Digital-Disc/issues/1) | CD 弹出后偶尔退回原生单封面，重开详情页无法再次出碟。快速返回、隐藏或停用后，旧动画或上一首封面可能残留。 | `RevealCycleTest`、`ProductionResumeTest`、`ProductionLayoutRecoveryTest`、`ContinuousCoverTest` 和 `HostLifecycleTest` 通过。覆盖反复收起、布局脱离和恢复、过期回调取消、停用清理。 |
| v1.1.0、v1.3.0 [#4](https://github.com/tigerJX95/SPW-Digital-Disc/issues/4) | 同专辑切歌时封面闪动或位移，连续切歌出现空白帧、旧封面或旧盘面，收碟交接跳变。 | `CoverSelectionTest`、`CoverRecoveryTest`、`TrackEntryGateTest`、`ObservableHandoffTest`、`SourceSwitchTest`、`ContinuousCoverTest` 通过。覆盖最新曲目胜出、旧布局节点剔除、先后到达的封面和播放状态，以及回位接管。 |
| v1.1.0、v1.2.0 | 本地 JPG/PNG 圆边、透明区及中心孔，盘面前置时整盘淡入淡出和倒影匹配。不同出碟量下点击范围、零出碟直接返回、提前返回时缓动收盘。 | `DiscArtworkTest`、`LocalDiscRasterTest`、`DiscExposureTest`、`FrontRendererTest`、`FrontDiscMotionTest`、`DiscMotionContinuityTest`、`TimedDiscMotionRasterTest` 通过。 |
| v1.1.0、v1.2.0、v1.5.0 | 读取播放状态失败后停止旋转。暂停、隐藏和收碟冻结相位，恢复后柔和起转，切歌重置方向；运动和旋转速度独立且换档不跳转。 | `HostDiagnosticsTest`、`DiscRotationTest`、`RotationSettingsTest`、`RotationHandoffTest`、`ProductionRotationHandoffTest` 通过。SPW 1.20.0 的公开播放状态入口及旧版入口另行绑定验证。 |
| v1.1.1、v1.4.0 [#2](https://github.com/tigerJX95/SPW-Digital-Disc/issues/2) | 宿主接口变化导致加载失败，动态入口和指纹检查不能误接异常接口。 | `HostCompatibilityTest`、`DynamicHostBindingsTest`、`HostBindingsTest`、`HostDiagnosticsTest` 通过。验证已知宿主的真实类、入口改名、重复或错误调用及指纹变更。接口未知时关闭出碟，设置可保存。 |
| v1.2.1 [#3](https://github.com/tigerJX95/SPW-Digital-Disc/issues/3) | 无封面时出碟不正确；封面加载等待期间过早切空白盘，或继续留用上一首封面。坏图重试、恢复和文件大小约束。 | `BlankDiscTest`、`CoverAvailabilityTest`、`CoverRecoveryTest`、`LocalDiscRetryTest` 通过。覆盖读完才确认缺失、新封面恢复、自定义图优先、损坏或超限候选回退。 |
| v1.1.0、v1.3.0、v1.4.0 | 同目录盘面复用与替换，超大图抽样和缓存预算，停用时资源清理与符号链接限制。 | `HighResolutionArtworkTest`、`DiscArtworkTest`、`CrossAlbumCacheTest`、`LocalDiscReuseTest`、`LocalDiscFixTest`、`HostLifecycleTest` 通过。盘面读取只使用同目录候选，覆盖 4096→2048、四张／32 MiB 上限、释放异常后继续清理。 |
| v1.5.0、v1.7.0 [#5](https://github.com/tigerJX95/SPW-Digital-Disc/issues/5) | 放大途中或封面刚到位、碟片尚未滑出就返回，封面跳回或跳过缩回动画。 | `DiscTransitionTest`、`CoverHandoffTest`、`ReturnHandoffTest` 通过。覆盖六个中途返回节点、等待布局及一次性返回。 |
| v1.6.0、v1.7.0 [#7](https://github.com/tigerJX95/SPW-Digital-Disc/issues/7) | 过期请求覆盖当前曲目；播放中新增、替换、删除盘面后显示未更新，或替换期间短暂回退。 | `LocalDiscServiceTest`、`LocalDiscFixTest`、`LocalDiscReuseTest`、`LocalDiscRetryTest` 通过。覆盖按当前优先级查找，保留旧图直至新图就绪，删除后回退，过期结果丢弃。 |
| v1.8.0 [#8](https://github.com/tigerJX95/SPW-Digital-Disc/issues/8) [#9](https://github.com/tigerJX95/SPW-Digital-Disc/issues/9) | 分配到错误目录的盘面，或共享目录阻塞后长期等不到盘面。 | `LocalDiscFixTest`、`LocalDiscReuseTest` 通过。用目录并发替换和阻塞读取复现，校验失败时丢弃盘面，等待超时可先显示默认盘面。 |
| v1.9.0 [#10](https://github.com/tigerJX95/SPW-Digital-Disc/issues/10) [#11](https://github.com/tigerJX95/SPW-Digital-Disc/issues/11) [#12](https://github.com/tigerJX95/SPW-Digital-Disc/issues/12) | 前置收碟末段硬截断，图像绘制失败当帧回退。白边误裁、右侧残线以及同专辑随机色变化。 | `FrontDiscMotionTest`、`TimedDiscMotionRasterTest`、`LocalDiscRetryTest`、`CoverFramingDialogTest`、`RotationSettingsTest` 通过。覆盖整盘透明度、替换后重试、贴边文字保留及同专辑固定配色。 |
| v1.10.0 [#13](https://github.com/tigerJX95/SPW-Digital-Disc/issues/13) | 调整出碟量后，默认盘面样式恢复默认。 | `DiscSettingsTest`、`RotationSettingsTest` 通过。覆盖旧配置迁移、宿主滑杆写入旧值以及重启恢复。 |
| v1.10.1 [#14](https://github.com/tigerJX95/SPW-Digital-Disc/issues/14) [#15](https://github.com/tigerJX95/SPW-Digital-Disc/issues/15) | 首次出碟偶发卡顿，开盘磁带字标缩小时有断笔。 | `FirstRevealPreparationTest`、`EntryTimingTest`、`ReelEntryRasterTest` 和 `RootRasterTest` 通过，覆盖预热、固定反光与旋转层复用、字标绘制路径及回退。覆盖范围包括字标调用和回退逻辑。原生纹理缩小时的笔画观感与播放器首开帧率未纳入这组用例。 |
| v1.11.0 [#16](https://github.com/tigerJX95/SPW-Digital-Disc/issues/16) | CUE 只在第一段出碟，暂停、继续和段内拖动容易被当成切轨。专辑设置、来源优先级和名称特殊字符。 | `TrackEntryGateTest`、`DiscSettingsTest` 通过。覆盖同文件更换分轨、跨文件切轨、段内事件、专辑覆盖和普通文本。 |
| v1.12.0 [#17](https://github.com/tigerJX95/SPW-Digital-Disc/issues/17) [#18](https://github.com/tigerJX95/SPW-Digital-Disc/issues/18) [#19](https://github.com/tigerJX95/SPW-Digital-Disc/issues/19) | 放大、缩回时圆角丢失或倒影脱节；切到不同封面比例后缩回终点闪动；滑杆改动覆盖已保存的自定义查找顺序；换样式后首次出碟或起转卡顿。 | `CoverHandoffTest`、`ReturnHandoffTest`、`ReflectionTest`、`ContinuousCoverTest`、`DiscSettingsTest`、`FirstRevealPreparationTest`、`ReelEntryRasterTest` 通过。覆盖交接位置、倒影随动、查找顺序的升级与保存，以及缓存图层在不同阶段的复用。 |

## 本版相关的新旧路径

| 检查 | 结果 |
| --- | --- |
| 核心行为 | 15 项无需宿主的核心用例通过。 |
| 宿主兼容性 | 使用 SPW 1.19.3 和 SPW 1.20.0 Windows Steam 的实际宿主文件，各跑通 62 项离线用例。把关键类指纹改为未知后的用例也通过。出碟 Hook 保持关闭，设置可保存和停用。SPW 1.19.0 保留原有配置，本次没有对应宿主文件。 |
| 圆边、唱片与设置尺寸 | 离屏渲染检查 CD 圆边和透明区、黑胶与彩胶的固定反光和独立中央标签，覆盖亮暗背景。以 100%、125%、150%、200% 的逻辑工作区检查设置窗口位置与尺寸，验证空间不足时双向滚动。另在独立图形会话的 100% 与 200% 实际 Swing 缩放下打开设置，切换高低不同的样式面板，确认与取消按钮始终可见。 |
| v1.18.0 保存修复 [#33](https://github.com/tigerJX95/SPW-Digital-Disc/issues/33) [#34](https://github.com/tigerJX95/SPW-Digital-Disc/issues/34) | 样式保存异常后，旧文件和显示保持一致，重试后可重启恢复。取景保存期间锁定选择，保存失败后显示期间返回的封面，重试写入原来的裁切选项。独立图形窗口的开窗、封面和列表，以及注入保存失败后恢复的三项交互用例通过。 |

## v1.19.0 修复归因

| 现象 | 历史依据与本次定位 |
| --- | --- |
| SPW 1.20.0 Windows Steam 无法启用旧版插件 | 宿主兼容性问题。启用日志标明 `PlaybackController` 类指纹与旧配置不符。此次更新了宿主适配，并允许设置独立运行。 |
| 切歌后打开二级页时闪回上一首封面 | 切歌闪帧的另一条触发路径。v1.1.0 和 v1.3.0 已处理过期封面或盘面。v1.18.0 在一级页记录放大起点时仍按可见图像的面积选取，正在淡出的旧图也可能入选。本版在点击时核对当前封面。 |
| 收碟时先缩小，再跳回左侧 | v1.12.0 已修过收碟终点位移。本次对 v1.18.0 和 v1.19.0 的位置判定使用相同的两个矩形。前者排除了录屏中的最终封面，后者可识别它。 |
| 出碟突然向外跳出 | 本次定位到插件按经过时间补走动画的缺陷。以标准速度开始切歌出碟，将两帧间隔设为 400 ms，v1.18.0 的下一帧进度约为全程的 63.2%，v1.19.0 约为 0.04%。这是动画状态的离线对照，两个版本使用同一份 SPW 1.19.3 宿主文件。v1.10.1 和 v1.12.0 的首开卡顿记录涉及绘制准备。 |
| 「恢复默认」左侧描边缺口 | 本次定位的缩放绘制缺陷。v1.18.0 在按钮边界上绘制描边，本版将线条收进边界。历史日志未找到同一描边缺口的修复记录。 |
| 磁带小字断笔 | v1.10.1 为盘面书法字标增加了不同尺寸的图片。本次调整中心环铭文 `hub-arc.png` 的纹理采样及小数像素定位，属于另一处文字的显示优化。 |

旧版本代码已包含上述动画问题的触发条件。能直接归因于 SPW 1.20.0 接口变化的是旧插件启用失败。现有记录无法判断新版宿主是否改变动画问题的出现频率。

## 切歌后的出碟与收碟

| 场景 | 检查结果 |
| --- | --- |
| 切歌后立即打开展示页，上一首与当前封面正在交替显示 | `ContinuousCoverTest` 同时提供两张封面，确认放大动画选中当前曲目的封面并采用它的位置。 |
| 首次出碟、切歌重新出碟，中途有一帧没有绘出 | `DiscMotionContinuityTest` 在两条路径中分别插入 400 ms 的绘制间隔，再延迟 250 ms 恢复绘制。未绘出的姿态不会推进；恢复后碟片逐帧滑出，两条路径均能完整展开。 |
| 收碟时椒盐左侧封面仍在过渡，临时尺寸只有最终尺寸的 75% | `ContinuousCoverTest` 复现边长从 348 px 变为 464 px、中心下移 116 px 的场景。插件在收碟结束前对齐原生封面，随后完成交接，无需等到超时。 |

以上场景已随 SPW 1.19.3 和 SPW 1.20.0 Windows Steam 的离线回归分别通过。尺寸与时间用于复现特定场景。

## 核查范围

离线用例使用真实宿主类验证接口和插件逻辑，绘制像素和媒体状态由用例模拟。本次核查范围为上表所列宿主文件、离屏渲染和独立设置窗口。

复跑方式见[构建说明](README.md)与[首开测试步骤](../tests/FIRST_REVEAL.md)。测试从已构建的插件类运行，不需要分发任何宿主文件。
