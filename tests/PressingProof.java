package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.Shape;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import org.jetbrains.skia.Bitmap;

/** Contact sheet made with the plugin's native player pass, using a synthetic album. */
public final class PressingProof {
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  int bg=0xff101c28;
  BufferedImage sheet=new BufferedImage(1592,664,BufferedImage.TYPE_INT_RGB);
  var g=sheet.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
  g.setColor(new Color(bg));g.fillRect(0,0,sheet.getWidth(),sheet.getHeight());
  g.setFont(new Font("Noto Sans CJK SC",Font.BOLD,25));g.setColor(new Color(0xdef6f0));
  g.drawString("SPW   /   彩胶唱片",34,42);
  g.setFont(new Font("Noto Sans CJK SC",Font.PLAIN,19));g.setColor(new Color(0x9cbab8));
  String info="1.22.0   ·   "+(args.length>1?"自定义配色":"翡翠绿")+"   /   Skia 离屏渲染";
  g.drawString(info,sheet.getWidth()-34-g.getFontMetrics().stringWidth(info),42);
  g.setColor(new Color(0x2c414c));g.drawLine(34,61,1558,61);
  int color=args.length>1?Integer.decode(args[1]):VinylColor.GREEN.rgb();
  try(var t=new VinylPatternPreview(color)){
   int index=0;
   for(var shape:new Shape[]{Shape.INK,Shape.AMBER,Shape.FIREWORKS}){
    t.active=new VinylPattern.Key(shape,color);
    t.cache.prepare(t.active);
    String log=t.q.poll(10,java.util.concurrent.TimeUnit.SECONDS);
    if(log==null||!log.contains("_READY"))throw new AssertionError(log);
    var c=t.surface.getCanvas();c.clear(bg);
    float center=t.side*.5f;
    RootRenderer.paintDiscFace(t.scope,t.label,t.media,ComposeHostBindings::path,1,center,center,
        VinylPatternPreview.N*.5f,0,Style.COLORED_VINYL,new CoverDye(color),ReelColor.DEFAULT,new RootRenderer.Finishes(),t.layer);
    int x0=276+index*520;
    try(var snap=t.surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
     for(int y=0;y<t.side;y++)for(int x=0;x<t.side;x++)sheet.setRGB(x0+x-(int)center,y+78,bmp.getColor(x,y));
    }
    String text=new String[]{"07","10","12"}[index]+"   "+shape.title+"    "+shape.english;
    g.setFont(new Font("Noto Sans CJK SC",Font.BOLD,25));
    g.setColor(new Color(0xd9faf1));
    g.drawString(text,x0-g.getFontMetrics().stringWidth(text)/2,618);
    index++;
   }
  }
  g.dispose();ImageIO.write(sheet,"png",new File(args[0]));
 }
}
