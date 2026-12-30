package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.Shape;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import org.jetbrains.skia.Bitmap;

/** Exact Skia framebuffer samples. Same synthetic label and backdrop throughout. */
public final class TransparencyProof {
 private static final int BACK=0xff283744,FG=0xfff4f6fb,SOFT=0xffbbcad6,ACCENT=0xff91e1dc;
 private static final int W=1620;
 static void caption(Graphics2D g,String text,int size,int color,int x,int y,boolean center){
  g.setFont(new Font("Noto Sans CJK SC",color==SOFT?Font.PLAIN:Font.BOLD,size));
  g.setColor(new Color(color));
  g.drawString(text,center?x-g.getFontMetrics().stringWidth(text)/2:x,y);
 }
 static void sample(VinylPatternPreview t,BufferedImage out,int x0,int y0,
     int n,Shape shape,VinylColor color,int transparency)throws Exception{
  var key=new VinylPattern.Key(shape,color.rgb());
  if(!key.equals(t.active)){
   t.active=key;
   t.cache.prepare(key);
   var line=t.q.poll(10,TimeUnit.SECONDS);
   if(line==null||!line.contains("_READY"))throw new AssertionError(line);
  }
  t.cache.setTransparency(transparency);
  var c=t.surface.getCanvas();
  c.clear(BACK);
  float center=t.side*.5f;
  RootRenderer.paintDiscFace(t.scope,t.label,t.media,ComposeHostBindings::path,1,center,center,n*.5f,0,
      Style.COLORED_VINYL,color,ReelColor.DEFAULT,new RootRenderer.Finishes(),t.layer);
  try(var snap=t.surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   for(int y=-n/2-4;y<n/2+4;y++)for(int x=-n/2-4;x<n/2+4;x++)
    out.setRGB(x0+x,y0+y,bmp.getColor((int)center+x,(int)center+y));
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  BufferedImage sheet=new BufferedImage(W,1132,BufferedImage.TYPE_INT_RGB);
  var g=sheet.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
  g.setColor(new Color(BACK));g.fillRect(0,0,W,sheet.getHeight());
  caption(g,"色料透光对照",38,FG,42,64,false);
  caption(g,"琥珀纹   /   樱花粉",25,SOFT,356,62,false);
  caption(g,"SPW   DIGITAL DISC      /      RC24",20,ACCENT,1328,59,true);
  g.setColor(new Color(0x4d606f));g.drawLine(42,94,W-42,94);
  int[] values={0,PATTERN_TRANSPARENCY,50};
  try(var t=new VinylPatternPreview(0xd95f85)){
   for(int i=0;i<3;i++){
    int x=284+i*526;
    sample(t,sheet,x,371,480,Shape.AMBER,VinylColor.PINK,values[i]);
    caption(g,values[i]+"%"+(i==0?"   原浓度":i==1?"   固定值":""),30,i==1?ACCENT:FG,x,666,true);
   }
   g.setColor(new Color(0x4d606f));g.drawLine(42,710,W-42,710);
   caption(g,"六款花纹共用设置",29,FG,42,766,false);
   caption(g,"透明度 "+PATTERN_TRANSPARENCY+"%     /     同一光照与碟心",23,SOFT,334,764,false);
   caption(g,"Skia 离屏渲染    ·    模拟封面",20,SOFT,1420,762,true);
   int i=0;
   for(var shape:Shape.values()){
    int x=160+260*i;
    var tint=new VinylColor[]{VinylColor.BLUE,VinylColor.PURPLE,VinylColor.RED,VinylColor.AMBER,
        VinylColor.PINK,VinylColor.GREEN}[i++];
    sample(t,sheet,x,925,232,shape,tint,PATTERN_TRANSPARENCY);
    caption(g,shape.title,23,FG,x,1088,true);
   }
   if(!t.q.isEmpty())throw new AssertionError("slider republished a texture");
  }
  g.dispose();ImageIO.write(sheet,"png",new File(args[0]));
 }
}
