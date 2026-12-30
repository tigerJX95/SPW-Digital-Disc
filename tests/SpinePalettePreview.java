package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import javax.imageio.ImageIO;
import org.jetbrains.skia.Bitmap;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging;

/** Comparison sheet of unscaled crops from the two live render paths.
 * Solid inputs make sampling, text contrast and the stock fallback reproducible. */
public final class SpinePalettePreview extends CasePackagingTest {
 private static final int N=500;
 private static final int[] SWATCHES={0xff103d88,0xffe23654,0xffeec050,0xff9acde2,0xff000000,0xfff8f8f9,0};
 private static final String[] LABELS={"深蓝","红色","金黄","浅蓝","纯黑","近白","无封面"};
 private static final String TITLE="编号89757";
 private static final int BG=0x14171c,FG=0xf5f5f5,MUTED=0xb9c1cc;
 private SpinePalettePreview()throws Exception{super(N);}
 private static DiscImage sample(int rgb){
  if(rgb==0)return null;
  byte[] raw=new byte[64*64*4];
  for(int i=0;i<raw.length;i++)raw[i]=(byte)(rgb>>>(8*(i%4)));
  return DiscImage.fromPixels(raw,64,64);
 }
 private static void label(Graphics2D g,String s,int x,int y,int size,int color,boolean bold){
  g.setFont(new Font("Noto Sans CJK SC",bold?Font.BOLD:Font.PLAIN,size));
  if(!g.getFont().canDisplay('盒'))g.setFont(new Font("SansSerif",bold?Font.BOLD:Font.PLAIN,size));
  g.setColor(new Color(color));g.drawString(s,x,y);
 }
 private void views(BufferedImage out,JewelCaseRenderer r,int x,int y)throws Exception{
  var book=new JewelCaseBooklet.Album(TITLE,"",0,List.of(),true,null,null,null);
  for(boolean outer:new boolean[]{false,true}){
   surface.getCanvas().clear(0xff242930);
   if(outer)r.drawOrbit(scope,cover,2*side,side,1,LATCHED.rotate(0,Math.PI/2),475,side/2,TITLE,false);
   else r.draw(scope,cover,disc,layer,side,1,0,1,0,DiscSettings.Style.CD,DiscSettings.VinylColor.BLUE,
       DiscSettings.ReelColor.SILVER,book,item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,null,null,null);
   try(var s=surface.makeImageSnapshot();var b=Bitmap.Companion.makeFromImage(s)){
    int w=outer?64:50;
    for(int i=0;i<w;i++)for(int j=0;j<N;j++)
     out.setRGB(x+i+(outer?62:0),y+j,b.getColor((outer?N-32:N-6)+i,j));
   }
  }
 }
 private BufferedImage sheet()throws Exception{
  var page=new BufferedImage(1176,1456,BufferedImage.TYPE_INT_RGB);
  var g=page.createGraphics();
  try{
   g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
   g.setColor(new Color(BG));g.fillRect(0,0,page.getWidth(),page.getHeight());
   label(g,"盒脊自动配色",48,68,39,FG,true);
   label(g,"SPW Digital Disc   /   1.22.0",799,65,21,MUTED,false);
   label(g,"每组左侧为展开后的内侧中缝，右侧为 360° 欣赏中合盖后的外盒脊。",50,111,23,MUTED,false);
   g.setColor(new Color(0x363c45));g.drawLine(48,139,1127,139);
   int row=0;
   for(var box:List.of(Packaging.JEWEL,Packaging.GATEFOLD)){
    int y=196+row*629;
    label(g,box==Packaging.JEWEL?"透明盒":"双折纸盒",49,y-9,27,FG,true);
    try(var mat=new JewelCaseMaterial(box,true);var r=new JewelCaseRenderer(mat,true,true)){
     for(int col=0;col<SWATCHES.length;col++)try(var source=sample(SWATCHES[col])){
      r.setSpineCover(source);
      int x=56+col*156;
      views(page,r,x,y+10);
      g.setColor(new Color(col==6?0x555b61:SWATCHES[col]));
      g.fillRoundRect(x+15,y+526,24,19,6,6);
      g.setColor(new Color(0x92a0b0));g.drawRoundRect(x+15,y+526,24,19,6,6);
      if(col==6)g.drawLine(x+18,y+543,x+36,y+528);
      label(g,LABELS[col],x+50,y+544,21,FG,false);
     }
    }
    if(row==0){g.setColor(new Color(0x363c45));g.drawLine(48,770,1127,770);}
    row++;
   }
   label(g,"色块为测试封面的输入颜色。样张取自插件离屏绘制，保留原始像素。",49,1429,19,MUTED,false);
   return page;
  }finally{g.dispose();}
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var p=new SpinePalettePreview()){ImageIO.write(p.sheet(),"png",new File(args[0]));}
 }
}
