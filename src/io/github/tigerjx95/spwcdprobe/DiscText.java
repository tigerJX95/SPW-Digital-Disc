package io.github.tigerjx95.spwcdprobe;

import java.util.Locale;

/** Localize the two Swing appearance editors. The native host list uses its own static schema. */
final class DiscText {
 private DiscText(){}
 static Locale locale(){return Locale.getDefault(Locale.Category.DISPLAY);}
 static boolean traditional(Locale locale){
  return "zh".equals(locale.getLanguage())&&("Hant".equals(locale.getScript())
     ||switch(locale.getCountry()){case "TW","HK","MO" -> true;default -> false;});
 }
 static String text(String simplified){
  boolean en="en".equals(locale().getLanguage());
  if(!en&&!traditional(locale()))return simplified;
  return switch(simplified){
   case "请先播放带有专辑信息的曲目。" -> en?"Play a track with album information first.":"請先播放帶有專輯資訊的曲目。";
   case "当前专辑盘面样式" -> en?"Disc for this album":"目前專輯盤面樣式";
   case "默认盘面样式" -> en?"Default disc":"預設盤面樣式";
   case "无法保存盘面样式。" -> en?"Could not save the disc style.":"無法儲存盤面樣式。";
   case "恢复默认" -> en?"Use default":"恢復預設";
   case "无法清除专辑设置。" -> en?"Could not reset this album.":"無法清除專輯設定。";
   case "保存失败" -> en?"Could not save":"儲存失敗";
   case "打开时的盘面：" -> en?"Current disc · ":"開啟時的盤面：";
   case "自定义图片优先。没有可用的自定义图片时，才会显示所设样式。" -> en?"The selected style appears when no custom disc image is available.":"自訂圖片優先。沒有可用的自訂圖片時，才會顯示所選樣式。";
   case "彩胶设置" -> en?"Colored vinyl":"彩膠設定";
   case "颜色" -> en?"Color":"顏色";
   case "花纹" -> en?"Pattern":"花紋";
   case "琥珀纹默认搭配琥珀金，可在「颜色」中改色。" -> en?"Amber defaults to Amber gold. Change it under Color.":"琥珀紋預設搭配琥珀金，可在「顏色」中改色。";
   case "琥珀纹沿用当前颜色。原色可选「琥珀金」。" -> en?"Amber keeps your color. Select Amber gold for the original tone.":"琥珀紋沿用目前顏色。原色可選「琥珀金」。";
   case "随机花纹" -> en?"Random":"隨機花紋";
   case "从六种花纹中随机选择，同一专辑切歌时保持不变。" -> en?"Pick one of six patterns for the entire album.":"從六種花紋中隨機選擇，同一專輯切歌時保持不變。";
   case "无花纹（纯色）" -> en?"Solid (no pattern)":"無花紋（純色）";
   case "去掉花纹，保留唱片沟槽和当前颜色设置。" -> en?"Keep the grooves and color without a pattern.":"移除花紋，保留唱片溝槽和目前的顏色設定。";
   case "随封面配色" -> en?"Match cover":"隨封面配色";
   case "用于未单独设置盘面样式的专辑" -> en?"For albums without a custom style":"用於未單獨設定盤面樣式的專輯";
   case "使用封面中占比最高的有彩色。仅在封面只有黑白灰时，从六色中随机选取。" -> en?"Use the dominant cover color. Only grayscale covers get a random preset.":"使用封面中占比最高的有彩色。僅在封面只有黑白灰時，從六色中隨機選取。";
   case "手动取色" -> en?"Pick color":"手動取色";
   case "仅用于当前专辑。再次点击「手动取色」可重选。" -> en?"This album only. Choose Pick color to change it.":"僅用於目前專輯。再次點選「手動取色」可重選。";
   case "点击或拖动选取颜色" -> en?"Click or drag to sample":"點選或拖曳選取顏色";
   case "盘面预览" -> en?"Disc preview":"盤面預覽";
   case "使用此颜色" -> en?"Use this color":"使用此顏色";
   case "已选颜色" -> en?"Selected color":"已選顏色";
   case "可输入六位色号，如 #F81449" -> en?"Type a hex color such as #F81449":"可輸入六位色碼，如 #F81449";
   case "请输入六位色号，如 #F81449" -> en?"Enter six hex digits, e.g. #F81449":"請輸入六位色碼，如 #F81449";
   case "正在加载封面…" -> en?"Loading cover…":"正在載入封面…";
   case "无法读取当前专辑封面，请稍后重试。" -> en?"Cover unavailable for this album. Try again later.":"無法讀取目前專輯封面，請稍後再試。";
   case "关闭" -> en?"Close":"關閉";
   case "出碟动画与包装" -> en?"Ejection and packaging":"出碟動畫與包裝";
   case "出碟动画样式" -> en?"Ejection animation":"出碟動畫樣式";
   case "唱片盒包装样式" -> en?"Record case style":"唱片盒包裝樣式";
   case "经典平移" -> en?"Slide":"經典平移";
   case "滚动出碟" -> en?"Roll":"滾動出碟";
   case "唱片盒" -> en?"Record case":"唱片盒";
   case "透明盒" -> en?"Jewel case":"透明盒";
   case "双折纸盒" -> en?"Gatefold":"雙折紙盒";
   case "选择「唱片盒」动画后可更改包装。" -> en?"Select Record case to change the packaging.":"選擇「唱片盒」動畫後可變更包裝。";
   case "开合盖动画与 360° 展示使用同一款包装。" -> en?"The lid animation and 360° view use the same case.":"開合蓋動畫與 360° 展示使用同一款包裝。";
   case "出碟量为 0 时仅显示封面。" -> en?"At zero exposure, only the cover is shown.":"出碟量為 0 時僅顯示封面。";
   case "重新进入二级页生效。" -> en?"Reopen the detail page to apply changes.":"重新進入二級頁生效。";
   case "无法保存出碟动画与包装。" -> en?"Could not save the animation and packaging.":"無法儲存出碟動畫與包裝。";
   case "盘面颜色" -> en?"Vinyl color":"盤面顏色";
   case "盘面花纹" -> en?"Vinyl pattern":"盤面花紋";
   case "开盘磁带颜色" -> en?"Reel color":"開盤磁帶顏色";
   case "开盘磁带外观" -> en?"Reel finish":"開盤磁帶外觀";
   case "纯色" -> en?"Solid":"純色";
   case "专辑封面" -> en?"Album cover":"專輯封面";
   case "缩略图为示例色，播放时按实际封面取色。" -> en?"Sample color. Playback uses the album cover.":"縮圖為範例色，播放時依實際封面取色。";
   case "  ·  示例色" -> en?"  ·  Sample":"  ·  範例色";
   case "从六色中随机选取，同一专辑切歌时保持不变。" -> en?"One of six colors per album until restart.":"從六色中隨機選取，同一專輯切歌時保持不變。";
   case "封面只有黑白灰，已随机选用" -> en?"Grayscale cover. Random pick · ":"封面只有黑白灰，已隨機選用";
   case "仅当封面只有黑、白、灰时，才从六色中随机选取。" -> en?"Only grayscale covers get a random preset.":"僅當封面只有黑、白、灰時，才從六色中隨機選取。";
   case "同一专辑切歌时保持不变。" -> en?"The selection stays the same for this album.":"同一專輯切歌時保持不變。";
   case "更换花纹时保留当前颜色。" -> en?"Changing the pattern keeps your color.":"更換花紋時保留目前顏色。";
   case "更换颜色时保留当前花纹。" -> en?"Changing the color keeps your pattern.":"更換顏色時保留目前的花紋。";
   case "本次启动中，同一专辑沿用同一颜色。" -> en?"Use the same color for this album until restart.":"本次啟動中，同一專輯沿用同一顏色。";
   case "取消" -> en?"Cancel":"取消";
   case "确认" -> en?"Apply":"確認";
   case "专辑封面 CD" -> en?"Cover CD":"專輯封面 CD";
   case "经典黑胶唱片" -> en?"Black vinyl":"經典黑膠唱片";
   case "彩胶唱片" -> en?"Colored vinyl":"彩膠唱片";
   case "开盘磁带" -> en?"Reel tape":"開盤磁帶";
   case "专辑封面开盘磁带" -> en?"Cover reel":"專輯封面開盤磁帶";
   case "海洋蓝" -> en?"Ocean blue":"海洋藍";
   case "翡翠绿" -> en?"Jade green":"翡翠綠";
   case "琥珀金" -> en?"Amber gold":"琥珀金";
   case "鸢尾紫" -> en?"Iris purple":"鳶尾紫";
   case "樱花粉" -> en?"Sakura pink":"櫻花粉";
   case "玫瑰红" -> en?"Rose red":"玫瑰紅";
   case "随机色" -> en?"Random":"隨機色";
   case "拉丝银" -> en?"Silver":"拉絲銀";
   case "香槟金" -> en?"Champagne":"香檳金";
   case "活力橙" -> en?"Orange":"活力橙";
   case "象牙白" -> en?"Ivory":"象牙白";
   case "石墨灰" -> en?"Graphite":"石墨灰";
   case "深酒红" -> en?"Burgundy":"深酒紅";
   default -> simplified;
  };
 }
}
