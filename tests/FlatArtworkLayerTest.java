package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;

/** Paired pixel checks for the two flat motions, with the actual return mirror. */
public final class FlatArtworkLayerTest {
 private static final int BG=0xff431548;
 private static final float SIDE=678.5f;
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 private static DiscImage cover(int side){
  byte[] bgra=new byte[side*side*4];
  for(int i=0;i<bgra.length;i+=4){
   bgra[i]=(byte)173;bgra[i+1]=(byte)192;
   bgra[i+2]=(byte)(i/4%side<side/2?237:64);bgra[i+3]=(byte)255;
  }
  return DiscImage.fromPixels(bgra,side,side);
 }
 private enum Kind { CACHED_CD, LIVE_CD, CUSTOM_CD, AMBER }
 private final FlatArtworkLayer main=new FlatArtworkLayer();
 private final ReflectionRenderer mirror=new ReflectionRenderer();
 private final FrontDiscLayer frontLayer=new FrontDiscLayer();
 private final RootRenderer.CoverLayer sleeve=new RootRenderer.CoverLayer();
 private final CanvasDrawScope scope=new CanvasDrawScope();
 private final Surface target;
 private static final SelfDrawLayout PLAN=new SelfDrawLayout(142,132,678.48f,1356.96f,763.48f,true);
 private int checked;
 FlatArtworkLayerTest(Surface surface)throws Exception{
  target=surface;
  var params=scope.getDrawParams();
  params.setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(target.getCanvas()));
  params.getClass().getMethod("setSize-uvyYCjk",long.class).invoke(params,RootRenderer.pack(1357,763));
 }
 private void routing(){
  var c=scope.getDrawContext().getCanvas();
  check(main.needsProbe(false),"new presentation");
  for(String api:new String[]{"NO_LAYER","NO_WINDOW","NOT_EDT","HIDDEN","UNAVAILABLE","UNKNOWN","DIRECT3D","SOFTWARE_FAST","ANGLE"}){
   main.select(api);
   check(!main.begin(c,DiscMotionStyle.CLASSIC,100,PLAN,false),"incorrect isolation "+api);
   check(!main.needsProbe(false),"no continuous probes");
  }
  main.select("NO_LAYER");check(main.needsProbe(true),"retry at reveal");
  main.select("OPENGL");
  check(!main.needsProbe(true),"already identified");
  check(!main.begin(c,DiscMotionStyle.JEWEL_CASE,100,PLAN,false),"case");
  check(!main.begin(c,DiscMotionStyle.ROLLING,0,PLAN,false),"cover only");
  main.reset();
  check(main.needsProbe(false)&&!main.begin(c,DiscMotionStyle.ROLLING,100,PLAN,false),"no stale backend");
 }
 private void frame(Bitmap out,Kind kind,DiscImage image,RootRenderer.Disc disc,DiscMotionStyle motion,
     float p,float spin,boolean front,boolean tilted,boolean gl)throws Exception{
  main.select(gl?"OPENGL":"DIRECT3D");
  var cv=target.getCanvas();int depth=cv.getSaveCount();
  var canvas=scope.getDrawContext().getCanvas();
  var style=kind==Kind.AMBER?Style.COLORED_VINYL:Style.CD;
  float angle=motion.roll(p,100)+spin;
  sleeve.tilt=tilted?new CoverHover.Tilt(.96f,-.92f):CoverHover.Tilt.FLAT;
  var color=kind==Kind.AMBER?VinylColor.AMBER:VinylColor.BLUE;
  ReflectionRenderer.Content draw=()->RootRenderer.paint(scope,1,image::drawCover,disc,ComposeHostBindings::path,
    p,100,front,frontLayer,angle,style,color,false,ReelColor.DEFAULT,sleeve,12);
  cv.clear(BG);
  canvas.save();
  try{
   canvas.translate(142+SIDE*.5f*(1-p),132);
   boolean layer=main.begin(canvas,motion,100,PLAN,tilted);
   check(layer==gl,"wrong backend");
   try{draw.draw();}finally{if(layer)canvas.restore();}
   check(cv.getSaveCount()==depth+1,"main leaked into mirror");
   mirror.draw(scope,SIDE,2*SIDE,81,4,draw);
  }finally{canvas.restore();}
  check(cv.getSaveCount()==depth,"canvas unbalanced");
  check(target.readPixels(out,0,0),"readback");
  int x=Math.round(142+SIDE*(1-p*.5f));
  check(out.getColor(x-123,429)!=BG,"missing primary sleeve");
  check(out.getColor(x,831)!=BG,"missing sleeve reflection");
  if(p==1){
   check(out.getColor(x+530,430)!=BG,"missing print "+kind);
   check(out.getColor(x+678,832)!=BG,"missing disc reflection "+kind);
   if(kind==Kind.CACHED_CD)check(out.getColor(x+679,471)!=out.getColor(x+530,430),"center filled");
  }
 }
 private void runKind(Kind kind)throws Exception{
  try(var art=cover(kind==Kind.AMBER?500:1024);
      var custom=kind==Kind.CUSTOM_CD?DiscClipTest.disc(600,600,true):null;
      var cd=new GeneratedCdRaster(System.out::println);
      var texture=DiscSurfaceRaster.patterns(System.out::println,r->{});
      var direct=new Bitmap();var isolated=new Bitmap()){
   var key=GeneratedCdRaster.Key.of(art,null,1,SIDE*.98f,null);
   var amber=new VinylPattern.Key(VinylPattern.Shape.AMBER,VinylColor.AMBER.rgb());
   if(kind==Kind.CACHED_CD)cd.prepare(key);
   if(kind==Kind.AMBER)texture.prepare(amber);
   for(int i=0;i<1000&&(kind==Kind.CACHED_CD&&!cd.ready(key)||kind==Kind.AMBER&&!texture.ready(amber,SIDE));i++)Thread.sleep(10);
   var disc=new RootRenderer.Disc(){
    public boolean draw(DrawScope dest,float x,float y,float d)throws Exception{
     if(custom==null)return false;
     custom.draw(dest,x,y,d);return true;
    }
    public boolean drawCoverCd(DrawScope dest,float x,float y,float d){
     if(kind!=Kind.CACHED_CD)return false;
     check(cd.draw(key,dest,x,y,d),"cached print");return true;
    }
    public VinylPattern.Key drawVinylPattern(DrawScope dest,float r,float a){
     check(texture.drawVinyl(amber,dest,r,a,false),"missing amber pattern");return amber;
    }
   };
   for(Bitmap out:new Bitmap[]{direct,isolated})check(out.allocN32Pixels(target.getWidth(),target.getHeight(),false),"allocate");
   for(var motion:new DiscMotionStyle[]{DiscMotionStyle.CLASSIC,DiscMotionStyle.ROLLING}){
    float[] phases={0,.105f,.72f,.988f,1,1,1,.55f,0};
    for(int i=0;i<phases.length;i++){
     float p=phases[i],spin=i==5?.25f:i==6?41.75f:0;
     for(boolean gl:new boolean[]{false,true})frame(gl?isolated:direct,kind,art,disc,motion,p,spin,i==1,i==6,gl);
     // An extra premultiplied blend may change rounding. Compare the full
     // artwork interior, highlights, corners, background and reflected band.
     byte[] before=direct.readPixels(direct.getImageInfo(),direct.getRowBytes(),0,0);
     byte[] after=isolated.readPixels(isolated.getImageInfo(),isolated.getRowBytes(),0,0);
     check(before!=null&&after!=null&&before.length==after.length,"pixel buffers");
     for(int j=0;j<before.length;j++){
      if(Math.abs((before[j]&255)-(after[j]&255))>3){
       int pixel=j/4;
       throw new AssertionError(kind+" "+motion+" phase "+i+" at "+pixel%target.getWidth()+","+pixel/target.getWidth()
           +" channel "+j%4+" "+(before[j]&255)+" vs "+(after[j]&255));
      }
     }
     checked++;
    }
   }
  }
 }
 static void run(Surface target)throws Exception{
  var test=new FlatArtworkLayerTest(target);
  test.routing();
  for(var kind:Kind.values())test.runKind(kind);
  System.out.println("PASS "+test.checked+" paired flat artwork frames, sleeve, CD, amber, return mirrors and backend routing");
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var target=Surface.Companion.makeRasterN32Premul(1642,1024)){run(target);}
 }
}
