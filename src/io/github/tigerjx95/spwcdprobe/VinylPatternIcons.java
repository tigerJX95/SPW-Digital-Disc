package io.github.tigerjx95.spwcdprobe;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.VinylColor;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.Shape;

/** Tiny masks used by the editor only. Never opens an album or prepares a player surface. */
final class VinylPatternIcons {
 private static final int SIDE=128;
 // A single illustrative dye outside the six swatches. No album I/O on the EDT.
 static final DiscSettings.VinylDye COVER_EXAMPLE=new DiscSettings.CoverDye(0xf47720);
 private static final VinylColor[] EXAMPLES={VinylColor.BLUE,VinylColor.PINK,VinylColor.PURPLE,
     VinylColor.AMBER,VinylColor.GREEN,VinylColor.RED};
 private final byte[] surface=read(VinylPattern.SOFT_SURFACE);
 private final byte[] backlitSurface=read(VinylPattern.BACKLIT_SURFACE);
 private final byte[] polishedSurface=read(VinylPattern.POLISHED_SURFACE);
 private final byte[][] dye=new byte[EXAMPLES.length][];
 private final int[] finish=VinylPattern.reflections(false);
 private final int[] polishedFinish=VinylPattern.reflections(true);
 private final BufferedImage shuffle;
 private final int transparency;
 VinylPatternIcons(int transparency){
  this.transparency=transparency;
  for(Shape shape:Shape.values())dye[shape.ordinal()]=read(shape.resource);
  shuffle=shuffleDisc();
 }
 private static byte[] read(String resource){
  try(var in=VinylPatternIcons.class.getResourceAsStream(resource+".png")){
   if(in!=null){
    var image=ImageIO.read(in);
    if(image!=null&&image.getWidth()==SIDE&&image.getHeight()==SIDE&&image.getRaster().getNumBands()==1)
     return (byte[])image.getRaster().getDataElements(0,0,SIDE,SIDE,null);
   }
  }catch(IOException|RuntimeException unavailable){ /* Keep an operable text choice. */ }
  return null;
 }
 BufferedImage randomIcon(){return shuffle;}
 BufferedImage solid(DiscSettings.VinylDye color){
  var image=new BufferedImage(SIDE,SIDE,BufferedImage.TYPE_INT_ARGB);
  var g=image.createGraphics();
  try{
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   if(color==VinylColor.RANDOM){
    int angle=60;
    for(var example:EXAMPLES){
     g.setColor(new Color(example.shade(85)));
     g.fillArc(0,0,SIDE,SIDE,angle,61);angle+=60;
    }
   }else{
    g.setColor(new Color(color.shade(85)));g.fillOval(0,0,SIDE,SIDE);
   }
   for(int i=3;i<39;i+=4){
    g.setColor(new Color(0x32092231,true));g.drawOval(i,i,SIDE-2*i,SIDE-2*i);
    g.setColor(new Color(0x30ffffff,true));g.drawOval(i+1,i+1,SIDE-2*i-2,SIDE-2*i-2);
   }
   g.setColor(new Color(0x20323d));g.fillOval(40,40,48,48);
   g.setColor(Color.WHITE);g.fillOval(61,61,6,6);
  }finally{g.dispose();}
  return image;
 }
 BufferedImage thumbnail(Shape shape,DiscSettings.VinylDye color){
  if(color==VinylColor.RANDOM)color=EXAMPLES[shape.ordinal()];
  byte[] pigment=dye[shape.ordinal()];
  if(pigment==null)return null;
  var key=new VinylPattern.Key(shape,color.rgb());
  int[] tones=VinylPattern.palette(key);
  boolean polished=VinylPattern.polished(shape);
  byte[] lightMap=polished?polishedSurface:key.lightRelief()?backlitSurface:surface;
  int[] lightColors=polished?polishedFinish:finish;
  int strength=VinylPattern.strength(key.amberGold(),transparency);
  var image=new BufferedImage(SIDE,SIDE,BufferedImage.TYPE_INT_ARGB);
  for(int y=0,k=0;y<SIDE;y++)for(int x=0;x<SIDE;x++,k++){
   int tone=pigment[k]&255,c=tones[tone];
   if(c==0)continue;
   int h=lightMap==null?0:lightColors[lightMap[k]&255],a=h>>>24;
   if(VinylPattern.softRelief(shape))a=Math.round(a*VinylPattern.SOFT_RELIEF);
   // Source-over in the same order as the two player layers. The
   // stationary grooves keep their alpha when the pigment fades out.
   int under=(((c>>>24)*strength+127)/255*(255-a)+127)/255;
   int opacity=under+a;
   if(opacity==0)continue;
   int rgb=opacity<<24;
   for(int shift=0;shift<=16;shift+=8)
    rgb|=(((c>>shift&255)*under+(h>>shift&255)*a+opacity/2)/opacity)<<shift;
   image.setRGB(x,y,rgb);
  }
  var g=image.createGraphics();
  try{
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   g.setColor(new Color(0x20323d));g.fillOval(40,40,48,48);
   g.setColor(Color.WHITE);g.fillOval(61,61,6,6);
  }finally{g.dispose();}
  return image;
 }
 // Use pieces of the six previews and the standard shuffle symbol. The
 // palette's smaller segmented color swatch remains a separate control.
 private BufferedImage shuffleDisc(){
  var image=new BufferedImage(SIDE,SIDE,BufferedImage.TYPE_INT_ARGB);
  var g=image.createGraphics();
  try{
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   int start=60;
   for(Shape shape:new Shape[]{Shape.MARBLE,Shape.CLOUD,Shape.AMBER,Shape.INK,Shape.RAYS,Shape.FIREWORKS}){
    var part=thumbnail(shape,VinylColor.RANDOM);
    g.setClip(new Arc2D.Double(-3,-3,SIDE+6,SIDE+6,start,61,Arc2D.PIE));
    if(part!=null)g.drawImage(part,0,0,null);
    else {g.setColor(new Color(EXAMPLES[shape.ordinal()].shade(85)));g.fillOval(0,0,SIDE,SIDE);}
    start+=60;
   }
   g.setClip(null);
   g.setColor(new Color(0x182b38));g.fillOval(31,31,66,66);
   g.setColor(Color.WHITE);
   g.setStroke(new BasicStroke(5.2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
   var mark=new Path2D.Float();
   mark.moveTo(45,76);mark.curveTo(62,76,62,52,81,52);
   mark.moveTo(76,46);mark.lineTo(83,52);mark.lineTo(76,58);
   mark.moveTo(45,52);mark.curveTo(51,52,54,54,57,57);
   mark.moveTo(69,71);mark.curveTo(72,74,75,76,81,76);
   mark.moveTo(76,70);mark.lineTo(83,76);mark.lineTo(76,82);
   g.draw(mark);
  }finally{g.dispose();}
  return image;
 }
}
