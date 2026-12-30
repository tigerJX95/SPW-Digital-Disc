package io.github.tigerjx95.spwcdprobe;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import org.jetbrains.skia.Bitmap;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.*;
import io.github.tigerjx95.spwcdprobe.VinylPattern.Shape;

/** Render the actual appearance controls and disc faces with a synthetic cover. */
public final class VinylPatternPreview extends CasePackagingTest {
 final static int N=480, width=2144,height=1296;
 private static final int bg=0xff101c28;
 final BlockingQueue<String> q=new LinkedBlockingQueue<>();
 final DiscSurfaceRaster<Key> cache=DiscSurfaceRaster.patterns(q::add,o->{});
 final DiscSurfaceRaster<DiscSettings.VinylDye> solid=DiscSurfaceRaster.vinyl(q::add);
 private final DiscImage sun;
 Key active;
 boolean gold;
 final RootRenderer.Source label=new RootRenderer.Source(){
  public boolean opaqueCover(){return true;}
  public void draw(DrawScope scope,float width,float height)throws Exception{sun.drawCover(scope,width,height);}
 };
 final RootRenderer.Disc media=new RootRenderer.Disc(){
  public boolean draw(DrawScope s,float x,float y,float size){return false;}
  public Key drawVinylPattern(DrawScope s,float r,float angle){
   if(active==null)return null;
   if(!cache.drawVinyl(active,s,r,angle,true))throw new AssertionError("cache miss");
   return active;
  }
  public boolean drawVinylSurface(DrawScope s,float r){
   if(active!=null||!solid.drawVinyl(VinylColor.AMBER,s,r,0,true))throw new AssertionError("solid");
   return true;
  }
 };
 VinylPatternPreview(int color)throws Exception{
  super(N+16);
  var pic=new BufferedImage(600,600,BufferedImage.TYPE_INT_ARGB_PRE);
  var g=pic.createGraphics();quality(g);
  g.setColor(new Color(color));g.fillRect(0,0,600,600);
  g.setColor(new Color(0xffedbe));g.fillOval(171,92,258,258);
  int[] colors={0xBD4229,0x852431,0x461A30,0x201928};
  if((color>>16&255)<100)colors=new int[]{0x187d9d,0x155276,0x19304c,0x12182d};
  for(int i=0;i<4;i++){
   var line=new java.awt.geom.Path2D.Double();
   line.moveTo(-2,602);
   for(int x=-2;x<=602;x++){
    double y=325+51*i+Math.sin(x*.016+i*4)*35+Math.sin(x*.035+i)*12
        +Math.sin(x*.11+i)*3+Math.sin(x*.57)*2+(x-300)*((i%2==0)?-.27:.26);
    line.lineTo(x,y);
   }
   line.lineTo(602,602);line.closePath();g.setColor(new Color(colors[i]));g.fill(line);
  }
  g.dispose();sun=DiscImage.fromPixels(DiscArtwork.pixels(pic),600,600);
 }
 private static void quality(Graphics2D g){
  g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
  g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
  g.setRenderingHint(RenderingHints.KEY_RENDERING,RenderingHints.VALUE_RENDER_QUALITY);
 }
 void load(Shape s)throws Exception{
  active=s==null?null:gold?new Key(s,VinylColor.AMBER.rgb()):sun.pattern(514,VinylColor.AMBER.shade(85),s);
  if(s!=null)cache.prepare(active);else solid.prepare(VinylColor.AMBER);
  String line=q.poll(10,TimeUnit.SECONDS);
  if(line==null||!line.contains("_READY"))throw new AssertionError(line);
  if(active!=null)System.out.println(s+" "+Integer.toHexString(active.pigment()));
 }
 void face(Graphics2D g,int index,Shape s)throws Exception{
  load(s);
  var c=surface.getCanvas();
  c.clear(bg);
  float center=side/2;
  RootRenderer.paintDiscFace(scope,label,media,ComposeHostBindings::path,1,center,center,N*.5f,0,
      Style.COLORED_VINYL,VinylColor.AMBER,ReelColor.DEFAULT,new RootRenderer.Finishes(),layer);
  int cx=index<4?292+520*index:552+(index-4)*520,cy=index<4?366:952;
  var disc=new BufferedImage((int)side,(int)side,BufferedImage.TYPE_INT_RGB);
  try(var snap=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   for(int y=0;y<side;y++)for(int x=0;x<side;x++)disc.setRGB(x,y,bmp.getColor(x,y));
  }
  g.drawImage(disc,cx-(int)center,cy-(int)center,null);
  String name=s==null?"纯色彩胶 · 琥珀金":s.title;
  g.setFont(new Font("Noto Sans CJK SC",Font.BOLD,32));
  int w=g.getFontMetrics().stringWidth(name);
  g.setColor(new Color(0xffab68));
  g.drawString(""+(char)('A'+index),cx-w/2-23,cy+291);
  g.setColor(new Color(0xf7f0e8));g.drawString(name,cx-w/2+19,cy+291);
 }
 void draw(String file)throws Exception{
  BufferedImage result=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
  var g=result.createGraphics();quality(g);
  g.setColor(new Color(bg));g.fillRect(0,0,width,height);
  g.setColor(new Color(0xf6ede4));
  g.setFont(new Font("Noto Sans CJK SC",Font.BOLD,40));g.drawString("彩胶唱片",52,72);
  g.setFont(new Font("Noto Sans CJK SC",0,26));g.setColor(new Color(0xacbfcc));
  try(var stream=java.nio.file.Files.newInputStream(java.nio.file.Path.of("plugin/MANIFEST.MF"))){
   var version=new java.util.jar.Manifest(stream).getMainAttributes().getValue("Plugin-Version");
   g.drawString("SPW  Digital Disc    /    v"+version,250,70);
  }
  g.setFont(new Font("Noto Sans CJK SC",0,25));
  String subtitle=gold?"琥珀金    ·    #FFAA16    /    Skia 离屏渲染":"Skia 离屏渲染    ·    六款花纹随同一张测试封面配色";
  g.drawString(subtitle,width-52-g.getFontMetrics().stringWidth(subtitle),70);
  g.setColor(new Color(0x324151));g.drawLine(52,100,width-52,100);
  int i=0;for(Shape shape:new Shape[]{Shape.MARBLE,Shape.RAYS,Shape.FIREWORKS,Shape.AMBER,null,Shape.CLOUD,Shape.INK})
   face(g,i++,shape);
  g.dispose();ImageIO.write(result,"png",new File(file));
 }
 @Override public void close(){cache.close();solid.close();sun.close();super.close();}
 static void layout(Container p){p.doLayout();for(var c:p.getComponents())if(c instanceof Container cc)layout(cc);}
 static void ui(String dest)throws Exception{
  var selection=new Appearance(Style.COLORED_VINYL,VinylColor.AMBER,ReelColor.DEFAULT,VinylLabelFraming.DEFAULT,true);
  var panel=DiscAppearanceDialog.content(selection,a->true,()->{});
  var d=panel.getPreferredSize();
  for(var shape:Shape.values()){
   var button=VinylPatternTest.visible(panel,shape.title);
   if(button==null||button.getIcon()==null)throw new AssertionError("missing thumbnail "+shape);
  }
  System.out.println(d);
  panel.setSize(d);layout(panel);
  for(var shape:Shape.values()){
   var b=VinylPatternTest.visible(panel,shape.title);
   if(b.getWidth()<b.getPreferredSize().width||b.getHeight()<b.getPreferredSize().height)
    throw new AssertionError("truncated "+shape);
  }
  var result=new BufferedImage(d.width*2,d.height*2,BufferedImage.TYPE_INT_RGB);
  var g=result.createGraphics();quality(g);g.scale(2,2);panel.printAll(g);
  g.dispose();ImageIO.write(result,"png",new File(dest));
 }
 public static void main(String[] args)throws Exception{
  java.util.Locale.setDefault(java.util.Locale.Category.DISPLAY,java.util.Locale.SIMPLIFIED_CHINESE);
  if(args.length==0)throw new IllegalArgumentException("output file prefix and optional RGB tint");
  SwingUtilities.invokeAndWait(()->{try{ui(args[0]+"_Settings.png");}catch(Exception e){throw new RuntimeException(e);}});
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  boolean amber=args.length>1&&"--amber".equals(args[1]);
  try(var board=new VinylPatternPreview(amber?0x603247:args.length==1?0xfb7920:Integer.decode(args[1]))){
   board.gold=amber;
   board.draw(args[0]+"_Preview.png");
  }
 }
}
