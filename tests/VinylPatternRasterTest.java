package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import org.jetbrains.skia.Bitmap;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/** Native Skia, two matched renderers. Optional CSV profile has no hardware-specific timing gate. */
public final class VinylPatternRasterTest extends CasePackagingTest {
 private static final VinylColor COLOR=VinylColor.AMBER;
 private static final Style STYLE=Style.COLORED_VINYL;
 private static final int ORANGE=0xf57825;
 private final BlockingQueue<String> logs=new LinkedBlockingQueue<>();
 private final AtomicInteger publications=new AtomicInteger();
 private final DiscSurfaceRaster<Key> pattern=DiscSurfaceRaster.patterns(logs::add,r->publications.incrementAndGet());
 private final DiscSurfaceRaster<DiscSettings.VinylDye> solid=DiscSurfaceRaster.vinyl(logs::add);
 private Key key;
 private DiscSurfaceRaster.Raster dyeOnly,stationary;
 private boolean patterned,planar,unclipped;
 private int patternedDraws,solidDraws;
 final RootRenderer.Disc generated=new RootRenderer.Disc(){
  public boolean draw(DrawScope scope,float x,float y,float size){return false;}
  public Key drawVinylPattern(DrawScope scope,float radius,float rotation){
   if(!patterned)return null;
   if(dyeOnly!=null){
    try{
     if(polished(key.shape())){
      try(var opacity=new org.jetbrains.skia.Paint()){
       opacity.setAlpha(209);
       ((DiscSurfaceRaster.ImageRaster)dyeOnly).drawRotated(scope,0,0,radius*2,rotation,opacity);
      }
     }else dyeOnly.draw(scope,0,0,radius*2,rotation);
     if(stationary!=null){
      if(key.shape()==Shape.AMBER||key.shape()==Shape.CLOUD){
       try(var shading=new org.jetbrains.skia.Paint().setAlphaf(.49f)){
        ((DiscSurfaceRaster.ImageRaster)stationary).drawWithPaint(scope,0,0,radius*2,shading);
       }
      }else stationary.draw(scope,0,0,radius*2,0);
     }
    }catch(Exception e){throw new AssertionError(e);}
    return key;
   }
   check(unclipped?pattern.draw(key,scope,0,0,radius*2,rotation):
       pattern.drawVinyl(key,scope,radius,rotation,planar),"pattern draw failed");
   patternedDraws++;
   return key;
  }
  public boolean drawVinylSurface(DrawScope scope,float radius){
   check(!patterned&&solid.drawVinyl(COLOR,scope,radius,0,planar),"solid draw failed");
   solidDraws++;
   return true;
  }
 };
 VinylPatternRasterTest(float side)throws Exception{super(side);}
 void slider(int percent){pattern.setTransparency(percent);}
 int surfaceDraws(boolean textured){return textured?patternedDraws:solidDraws;}
 void load(Shape shape,int pigment)throws Exception{
  key=new Key(shape,pigment);
  if(pattern.ready(key,side))return;
  int before=publications.get();
  pattern.prepare(key);
  String message=logs.poll(10,TimeUnit.SECONDS);
  check(message!=null&&message.contains("VINYL_PATTERN_READY")&&pattern.ready(key,side),"bake "+message);
  check(publications.get()==before+1,"one ready callback");
  check(!pattern.ready(new Key(shape,pigment^1),side),"reject stale color");
  for(int i=0;i<80;i++)pattern.prepare(new Key(shape,pigment));
  System.err.println(message);
 }
 void loadSolid()throws Exception{
  solid.prepare(COLOR);
  String message=logs.poll(10,TimeUnit.SECONDS);
  check(message!=null&&message.contains("SURFACE_RASTER_READY")&&solid.ready(COLOR,side),"original surface");
  System.err.println(message);
 }
 int[] pixels(){
  try(var snap=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   int[] out=new int[bmp.getWidth()*bmp.getHeight()];
   for(int i=0;i<out.length;i++)out[i]=bmp.getColor(i%bmp.getWidth(),i/bmp.getWidth());
   return out;
  }
 }
 private int[] renderFace(float spin,boolean clip,boolean custom)throws Exception{
  return renderFace(spin,clip,custom,0);
 }
 private int[] renderFace(float spin,boolean clip,boolean custom,int background)throws Exception{
  var canvas=surface.getCanvas();canvas.clear(background);
  int depth=canvas.getSaveCount();
  patterned=true;planar=clip;unclipped=!clip;
  var kind=RootRenderer.paintDiscFace(scope,cover,custom?disc:generated,ComposeHostBindings::path,
      1,side/2,side/2,side*.46f,spin,STYLE,COLOR,ReelColor.DEFAULT,new RootRenderer.Finishes(),layer);
  check(kind==(custom?Style.CD:STYLE)&&depth==canvas.getSaveCount(),"face / canvas balance");
  return pixels();
 }
 // Sample a 7x7 patch at a position on the normalized record. Keep the
 // three asymmetric folds in place even when the tint or lighting changes.
 private static int patch(byte[] field,double x,double y){
  int side=DiscSurfaceRaster.SIZE,ox=(int)(side*(1+x)/2),oy=(int)(side*(1+y)/2),sum=0;
  for(int j=-3;j<=3;j++)for(int i=-3;i<=3;i++)sum+=field[(oy+j)*side+ox+i]&255;
  return sum/49;
 }
 // Compare pigment coverage independently of the label and highlight pass.
 private static int[] annulus(byte[] field,double lo,double hi){
  int side=DiscSurfaceRaster.SIZE,n=0,sum=0,pale=0,deep=0;
  long variance=0;
  for(int step=0;step<720;step++){
   double a=step*Math.PI/360;
   for(int j=0;j<=10;j++){
    double r=lo+(hi-lo)*j/10;
    int x=(int)((1+Math.cos(a)*r)*side*.5),y=(int)((1+Math.sin(a)*r)*side*.5);
    int c=field[y*side+x]&255;
    sum+=c;variance+=c*c;n++;
    if(c>212)pale++;
    if(c<74)deep++;
   }
  }
  return new int[]{sum/n,(int)Math.sqrt(variance/(double)n-Math.pow(sum/(double)n,2)),100*pale/n,100*deep/n};
 }
 // Use the real composited disc, including the independent groove layer.
 private double bandLuma(int width,int[] pixels,double low,double high){
  double sum=0;
  int count=0;
  for(int i=0;i<720;i++){
   double a=i*Math.PI/360;
   for(int j=0;j<=10;j++){
    double r=side*.46*(low+(high-low)*j/10);
    int x=(int)(side*.5+r*Math.cos(a)),y=(int)(side*.5+r*Math.sin(a));
    int c=pixels[y*width+x];
    sum+=.2126*(c>>16&255)+.7152*(c>>8&255)+.0722*(c&255);
    count++;
   }
  }
  return sum/count;
 }
 private void verifyTransmission(Shape shape,int[] clear)throws Exception{
  int[] dark=renderFace(0,false,false,0xff000000);
  int[] light=renderFace(0,false,false,0xffffffff);
  int width=surface.getWidth(),center=Math.round(side/2)*(width+1);
  int paper=center+Math.round(side*.1f);
  check(dark[paper]==light[paper]&&dark[center]==0xff000000&&light[center]==0xffffffff,
      "opaque label and open spindle "+shape);
  double alpha=0,response=0;
  int count=0;
  for(int y=0;y<side;y+=2)for(int x=0;x<side;x+=2){
   double r=Math.hypot(x+.5-side/2,y+.5-side/2)/(.46*side);
   if(r<.50||r>.95)continue;
   int index=y*width+x;
   alpha+=clear[index]>>>24;
   response+=(light[index]>>8&255)-(dark[index]>>8&255);
   count++;
  }
  double pass=response/(255*count);
  check(pass>.10&&pass<.25&&Math.abs(pass+alpha/(255*count)-1)<.01,
      "pattern transmits background while retaining pigment "+shape+" "+pass);
 }
 private void checkTransparency(Shape shape,int[] original)throws Exception{
  int before=publications.get(),width=surface.getWidth(),center=Math.round(side/2)*(width+1);
  double previous=-1;
  for(int t:new int[]{0,PATTERN_TRANSPARENCY,50,100}){
   slider(t);
   var dark=renderFace(19,true,false,0xff000000);
   var light=renderFace(19,true,false,0xffffffff);
   check(light[center]==0xffffffff&&dark[center]==0xff000000,"spindle at "+t);
   check(light[center+24]==dark[center+24],"label at "+t);
   long sum=0;int count=0;
   for(int y=0;y<side;y+=3)for(int x=0;x<side;x+=3){
    double r=Math.hypot(x+.5-side/2,y+.5-side/2)/(.46*side);
    if(r<.5||r>.95)continue;
    int i=y*width+x;
    sum+=(light[i]>>8&255)-(dark[i]>>8&255);count++;
   }
   double pass=sum/(255d*count);
   if(t==PATTERN_TRANSPARENCY){
    check(pass-previous>.10&&pass-previous<.20,"default lets light through "+shape);
    System.out.printf(java.util.Locale.ROOT,"PASS %s transmission at 0 and %d: %.3f %.3f%n",shape,t,previous,pass);
   }
   if(polished(shape)&&t==PATTERN_TRANSPARENCY)
    check(pass>.155&&pass<.185,"single-layer transmission "+shape+" "+pass);
   check(pass>previous,"monotone dye transparency "+shape+" "+t);
   previous=pass;
   if(t==100){
    var turned=renderFace(71,true,false,0xff000000);
    int cuts=0;
    for(int x=Math.round(side*.23f);x<side*.4f;x++){
     int index=center+x;
     check(dark[index]==turned[index],"fixed grooves survive clear dye");
     if(dark[index]!=0xff000000)cuts++;
    }
    check(cuts>=3,"lighting not erased "+shape);
   }
  }
  slider(0);
  check(Arrays.equals(original,renderFace(0,false,false))&&publications.get()==before,"reset without new texture "+shape);
 }
 // Quantitative checks on actual rendered pixels at default transparency.
 private void verifyAmberGold()throws Exception{
  load(Shape.AMBER,VinylColor.AMBER.rgb());
  slider(PATTERN_TRANSPARENCY);
  int width=surface.getWidth(),n=0;
  var gray=renderFace(0,false,false,0xff898380);
  var dark=renderFace(0,true,false,0xff1b2331);
  var white=renderFace(0,true,false,0xfffafafa);
  var turned=renderFace(90,true,false,0xff898380);
  int highlights=0,shadows=0,match=0;
  long red=0,green=0,blue=0,leak=0;
  for(int y=0;y<side;y++)for(int x=0;x<side;x++){
   double r=Math.hypot(x+.5-side*.5,y+.5-side*.5)/(.46*side);
   if(r<.39||r>.975)continue;
   int k=y*width+x,j=x*width+(int)side-1-y,c=gray[k],g=c>>8&255;
   red+=c>>16&255;green+=g;blue+=c&255;
   leak+=(white[k]&255)-(dark[k]&255);
   if(g>184)highlights++;
   if(g<65)shadows++;
   if(Math.abs(g-(turned[j]>>8&255))<=11)match++;
   n++;
  }
  check(red/n>=213&&red/n<=222&&green/n>=116&&green/n<=124&&blue/n<10,"amber gold on neutral backing");
  // RC23 honey-gold reference, sampled outside the label. Require both
  // the thin transmitted glints and the original deep folds.
  check(highlights>n*.038&&highlights<n*.046&&shadows>n*.009&&shadows<n*.016&&match>n*.96,"amber folds, glints and rotation "+shadows+" shadows, "+highlights+" light, "+match+" rotated of "+n);
  check(leak>n*3&&leak<n*11,"low but nonzero transmission");
  check(gray[0]==0xff898380&&gray[Math.round(side*.5f)*(width+1)]==0xff898380,"open spindle and corners");
  check(Arrays.equals(gray,renderFace(0,true,false,0xff898380)),"gold survives backing changes");
  System.out.println("PASS amber gold on gray, dark and white, highlights "+highlights+", dark seams "+shadows+", n="+n);
  slider(0);
 }
 // Measure the finished stock on a dark player background. Include
 // transparency and fixed grooves, and exclude the rim and the label.
 private void verifyOceanCloud()throws Exception{
  load(Shape.CLOUD,VinylColor.BLUE.rgb());
  slider(PATTERN_TRANSPARENCY);
  int width=surface.getWidth();
  int[] navy=renderFace(0,true,false,0xff211934),rotated=renderFace(90,true,false,0xff211934);
  int[] dark=renderFace(0,true,false,0xff000000),light=renderFace(0,true,false,0xffffffff);
  double inner=bandLuma(width,navy,.385,.48),outer=bandLuma(width,navy,.75,.94);
  int n=0,aligned=0,curls=0,blue=0;
  long leak=0;
  for(int y=0;y<side;y++)for(int x=0;x<side;x++){
   double radius=Math.hypot(x+.5-side*.5,y+.5-side*.5)/(side*.46);
   if(radius<.38||radius>.965)continue;
   int i=y*width+x,j=x*width+(int)side-1-y;
   int rgb=navy[i],r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
   if(r>131&&g>194&&b>202)curls++;
   if(b-r>125&&b>162&&g>103)blue++;
   if(Math.abs(g-(rotated[j]>>8&255))<=12)aligned++;
   leak+=(light[i]>>8&255)-(dark[i]>>8&255);n++;
  }
  System.out.printf(java.util.Locale.ROOT,"Cloud inner %.1f outer %.1f, curls %d cyan %d aligned %d n=%d leak=%.4f%n",
       inner,outer,curls,blue,aligned,n,leak/(255d*n));
  check(inner>117&&inner<130&&outer>166&&outer<181,"cloud center and outer tone");
  check(curls>n*.055&&blue>n*.39&&aligned>n*.955,"ocean cloud color and rotation");
  check(leak>n*42&&leak<n*48,"ocean cloud single layer transmittance");
  check(Arrays.equals(navy,renderFace(0,true,false,0xff211934)),"cloud repeated frame");
  slider(0);
 }
 private void verifyInkBloom()throws Exception{
  for(int color:new int[]{VinylColor.GREEN.rgb(),0x31d0a8,0xae799c,0x273342,0xa7b2af}){
   load(Shape.INK,color);
   for(float angle:new float[]{0,73}){
    int[] p=renderFace(angle,false,false);
    // CasePackagingTest allocates a two-panel canvas.
    int w=surface.getWidth();
    double core=bandLuma(w,p,.389,.415),fade=bandLuma(w,p,.455,.49),base=bandLuma(w,p,.62,.68);
    check(base-core>42&&fade>core+10&&base>fade+7,"ink falloff "+color+" "+core+" "+fade+" "+base);
   }
  }
 }
 private void verifyMask(Shape shape)throws Exception{
  int size=DiscSurfaceRaster.SIZE;
  try(var in=getClass().getResourceAsStream(shape.resource+".dat")){
   check(in!=null,"missing mask "+shape);
   byte[] bytes=in.readAllBytes();
   check(bytes.length==size*size&&getClass().getResource(shape.resource+".png")!=null,"complete "+shape);
   if(shape==Shape.FIREWORKS){
    int[] core=annulus(bytes,.38,.47),mid=annulus(bytes,.55,.72),outer=annulus(bytes,.78,.96);
    check(outer[0]>core[0]+24&&outer[1]>21&&mid[1]>23,"lost contrast in "+shape);
    check(outer[1]>43,"no outer plumes");
   }
   if(shape==Shape.AMBER){
    int[] core=annulus(bytes,.38,.47),mid=annulus(bytes,.55,.72),outer=annulus(bytes,.78,.96);
    check(core[1]>13&&mid[1]>18&&outer[1]>22,"amber lost its folds");
    check(getClass().getResource("/cd-material/vinyl-sunburst.dat")==null,"retired map packaged");
    check(bytes[0]==0&&bytes[size*size/2+size/2]==0,"amber mask edge and spindle");
   }
   if(shape==Shape.RAYS){
    // A short, dense fringe leaves a nearly uniform pale field outside r=.7.
    // The long plumes should soften gradually and still vary at the rim.
    int[] base=annulus(bytes,.38,.43),mid=annulus(bytes,.58,.65);
    int[] outer=annulus(bytes,.77,.84),rim=annulus(bytes,.88,.95);
    check(base[0]+28<mid[0]&&mid[0]+18<outer[0]&&outer[0]<rim[0],"rays radial falloff");
    check(mid[1]>=30&&outer[1]>=23&&rim[1]>=17&&rim[0]<185,"rays faded too early");
   }
   {
    // Verify the exact same pigment pattern backs the small settings preview.
    var thumb=javax.imageio.ImageIO.read(getClass().getResource(shape.resource+".png")).getRaster();
    check(thumb.getWidth()==128&&thumb.getHeight()==128&&size==128*8,shape+" preview dimensions");
    for(int y=0;y<128;y++)for(int x=0;x<128;x++){
     int sum=0;
     for(int j=0;j<8;j++)for(int i=0;i<8;i++)sum+=bytes[(8*y+j)*size+8*x+i]&255;
     check(thumb.getSample(x,y,0)==(sum+32)/64,shape+" settings preview differs from pressing");
    }
   }
   if(shape==Shape.CLOUD){
    int[] rim=annulus(bytes,.84,.96),core=annulus(bytes,.384,.422);
    check(core[0]<70&&rim[0]>core[0]+75,"cloud core and soft outer transition");
    check(patch(bytes,-.50,-.60)>patch(bytes,-.20,-.60)+92,"upper-left cloud curl");
    check(patch(bytes,.80,0)>patch(bytes,.60,0)+74,"right-hand filaments");
    check(patch(bytes,.50,.60)>patch(bytes,.50,.40)+106,"lower return of cloud");
    check(rim[0]<185&&rim[1]>=23&&rim[2]<14,"cloud density lost near rim");
   }
   if(shape==Shape.INK){
    int[] near=annulus(bytes,.384,.422),bloom=annulus(bytes,.43,.52),outer=annulus(bytes,.72,.93);
    check(near[3]>35&&bloom[0]>near[0]+19,"ink bloom must reach label");
    check(outer[1]>=36&&outer[3]>7&&outer[3]<22,"missing trails or pooled splashes");
   }
   if(shape==Shape.MARBLE){
    check(patch(bytes,.15,-.64)>patch(bytes,-.13,-.64)+85
       &&patch(bytes,.15,-.64)>patch(bytes,.29,-.64)+100,"marble upper fold");
    check(patch(bytes,.62,-.11)>patch(bytes,.46,-.11)+80
       &&patch(bytes,.52,.14)>patch(bytes,.82,.14)+80,"marble right-hand ribbon");
    check(patch(bytes,-.47,.45)>patch(bytes,-.24,.45)+90
       &&patch(bytes,-.38,.60)>patch(bytes,.03,.60)+95,"marble lower return");
   }
   // Averaged jump across atan2's branch cut should be no larger than
   // neighboring gradients. A mismatched negative index gave a radial seam.
   if(shape==Shape.FIREWORKS||shape==Shape.RAYS||shape==Shape.CLOUD){
    int seam=0,neighbors=0;
    for(int x=18;x<size/2-212;x++){
     int k=size/2*size+x;
     seam+=Math.abs((bytes[k]&255)-(bytes[k-size]&255));
     for(int offset=-6;offset<=6;offset++)if(offset!=0){
      int q=k+offset*size;
      neighbors+=Math.abs((bytes[q]&255)-(bytes[q-size]&255));
     }
    }
    check(seam*12<=2*neighbors+256,"visible polar seam "+shape+" "+seam+"/"+neighbors);
   }
  }
 }
 private static DiscSurfaceRaster.Raster map(String name,int[] lut)throws Exception{
  var bake=DiscSurfaceRaster.class.getDeclaredMethod("bakeMap",String.class,int[].class,boolean.class);
  bake.setAccessible(true);
  return (DiscSurfaceRaster.Raster)bake.invoke(null,name,lut,name.contains("/record-"));
 }
 private int[] dyePixels(VinylDye color,boolean baked)throws Exception{
  surface.getCanvas().clear(0);
  RootRenderer.Disc draw=new RootRenderer.Disc(){
   public boolean draw(DrawScope target,float cx,float cy,float diameter){return false;}
   public boolean drawVinylSurface(DrawScope target,float radius){
    if(!baked)return false;
    check(solid.drawMountedVinyl(color,target,radius),"RGB raster draw");
    return true;
   }
  };
  RootRenderer.paintDiscFace(scope,cover,draw,ComposeHostBindings::path,1,side/2,side/2,side*.46f,
      0,STYLE,color,ReelColor.DEFAULT,new RootRenderer.Finishes(),layer);
  return pixels();
 }
 private void verifyCoverDye()throws Exception{
  int orange=dominant(4000,4000,(x,y)->x<2600?0xffffffff:x<3400?0xfff47720:0xff0044ee);
  var tint=VinylDye.fromCover(orange,42);
  check(tint.rgb()==0xf47720,"orange on a predominantly white cover");
  solid.prepare(tint);
  String message=logs.poll(10,TimeUnit.SECONDS);
  check(message!=null&&message.contains("SURFACE_RASTER_READY")&&solid.ready(new CoverDye(orange),side)
      &&!solid.ready(VinylColor.AMBER,side),"RGB cache does not alias a swatch");
  int[] actual=dyePixels(tint,false),cached=dyePixels(new CoverDye(orange),true);
  for(var preset:VinylColor.values()){
   var sample=dyePixels(preset,false);
   check(!Arrays.equals(actual,sample)&&!Arrays.equals(cached,sample),"quantized to "+preset);
  }
  for(var samples:new int[][]{actual,cached}){
   long red=0,green=0,blue=0;
   for(int i=0;i<samples.length;i++){
    double radius=Math.hypot(i%surface.getWidth()+.5-side*.5,i/surface.getWidth()+.5-side*.5)/side;
    if(radius<.25||radius>.42)continue;
    int rgb=samples[i];red+=rgb>>16&255;green+=rgb>>8&255;blue+=rgb&255;
   }
   check(red>green*1.4&&green>blue*1.6,"unexpected cover hue in grooves");
  }
  System.out.println("PASS cover #f47720 beyond six swatches in direct and cached vinyl");
 }
 @SuppressWarnings("unchecked")
 private void entryCache()throws Exception{
  var plugin=new CdPageProbePlugin(new com.xuncorp.spw.workshop.api.PluginContext("test","RC22",".","1.20.0",
      com.xuncorp.spw.workshop.api.Channel.Steam));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var frame=ctor.newInstance(plugin);
  var eligible=type.getDeclaredMethod("patternedEntry",String.class,AlbumKey.class,Object.class,boolean.class);
  eligible.setAccessible(true);
  var preheat=CdPageProbePlugin.class.getDeclaredMethod("preparePattern",String.class,AlbumKey.class,
      VinylDye.class,Shape.class,boolean.class);
  preheat.setAccessible(true);
  var source=new Object();
  var selection=AlbumKey.of("Sea","Band","Band",2026,"track.flac");
  var appearance=new Appearance(STYLE,COLOR,ReelColor.DEFAULT,VinylLabelFraming.DEFAULT,true,Shape.RAYS,false);
  var state=(androidx.compose.runtime.MutableState<Values>)field(plugin,"displaySettings").get(plugin);
  var old=state.getValue();
  state.setValue(new Values(100,false,true,old.appearance(),old.motionSpeed(),old.rotationSpeed(),old.lookupOrder(),
      old.trimCover(),Map.of(selection,appearance),old.albumFramings(),DiscMotionStyle.CLASSIC,Packaging.JEWEL));
  var song="https://example.invalid/test.flac";
  var ready=new LinkedBlockingQueue<String>();
  var publishes=new AtomicInteger();
  try(var local=new LocalDiscService<DiscImage>(()->song,(pixels,w,h)->{throw new AssertionError();},()->{},s->{});
      var cache=DiscSurfaceRaster.patterns(ready::add,c->publishes.incrementAndGet())){
   field(plugin,"localDiscs").set(plugin,local);
   field(plugin,"patternRaster").set(plugin,cache);
   field(frame,"observedSong").set(frame,song);
   ((androidx.compose.runtime.MutableState<AlbumKey>)field(frame,"observedAlbum").get(frame)).setValue(selection);
   field(frame,"ownedSource").set(frame,source);field(frame,"ownedCover").set(frame,art);
   field(frame,"widgetWidth").set(frame,side*2);
   local.request(song);
   check(!(boolean)eligible.invoke(frame,song,selection,source,false),"no speculative entry during lookup");
   local.poll();
   check((boolean)eligible.invoke(frame,song,selection,source,false),"album override selects pattern");
   check(!(boolean)eligible.invoke(frame,song,selection,source,true),"cold cache cannot shorten track settle");
   for(int i=0;i<10;i++)cache.warmPatternSurface(Shape.RAYS,COLOR.rgb());
   preheat.invoke(plugin,song,selection,COLOR,Shape.RAYS,false);
   String notice=ready.poll(10,TimeUnit.SECONDS);
   check(notice!=null&&notice.contains("VINYL_PATTERN_READY")&&publishes.get()==1,"one preset before bitmap publication");
   check(!(boolean)eligible.invoke(frame,song,selection,source,true),"never infer a current draw from preheat alone");
   var k=art.pattern(selection.colorHash(),COLOR.shade(85),Shape.RAYS,false);
   check(cache.ready(k,side)&&(boolean)eligible.invoke(frame,song,selection,source,true),"exact current dye and pattern");
   String preset=art.colorTrace(appearance,true,COLOR,k);
   check(preset.contains("scope=ALBUM followCover=false choice=AMBER source=PRESET rgb=#ffaa16 pattern=RAYS"),
       "manual palette trace "+preset);
   var automatic=new Appearance(STYLE,VinylColor.RANDOM,ReelColor.DEFAULT,VinylLabelFraming.DEFAULT,true,Shape.RAYS,true);
   byte[] blank=new byte[64*64*4];
   try(var missing=DiscImage.fromPixels(blank,64,64)){
    var wait=missing.pattern(1,VinylColor.PURPLE.shade(85),Shape.RAYS,true);
    check(wait.pigment()==VinylDye.PENDING.rgb()&&missing.colorTrace(automatic,false,COLOR,wait).contains("source=UNAVAILABLE"),"no random until image");
   }
   java.util.Arrays.fill(blank,(byte)-1);
   try(var neutral=DiscImage.fromPixels(blank,64,64)){
    var fallback=neutral.pattern(1,VinylColor.PURPLE.shade(85),Shape.RAYS,true);
    var roll=VinylColor.randomFor(1,VINYL_COLOR_SALT);
    check(neutral.solidColor(VinylColor.PURPLE,true,1)==roll&&fallback.pigment()==roll.rgb()&&
        neutral.pattern(1,VinylColor.RED.shade(85),Shape.INK,true).pigment()==roll.rgb(),"prior fixed color ignored");
    check(neutral.colorTrace(automatic,false,VinylColor.PURPLE,fallback).contains("source=FALLBACK_NEUTRAL rgb=#"+Integer.toHexString(roll.rgb())),
        "a genuine fallback is distinct from a manual swatch");
   }
   check(!(boolean)eligible.invoke(frame,song,selection,new Object(),true),"another source");
   check(!(boolean)eligible.invoke(frame,song+"2",selection,source,true),"different song");
   field(frame,"pendingCover").set(frame,art);
   check(!(boolean)eligible.invoke(frame,song,selection,source,true),"pending placeholder");
   field(frame,"pendingCover").set(frame,null);
   state.setValue(old);
   check(!(boolean)eligible.invoke(frame,song,selection,source,true),"default disc does not opt in");
  }
  System.out.println("PASS verified pressing, preset warm-up before cover publication, cold fallback, placeholders and album settings");
 }
 private static java.lang.reflect.Field field(Object object,String name)throws Exception{
  var f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f;
 }
 void verifyPixels()throws Exception{
  verifyCoverDye();
  int center=Math.round(side/2)*(surface.getWidth()+1);
  int[] custom=null;var samples=new HashSet<Integer>();
  var sampled=DiscImage.class.getDeclaredField("patternTint");
  sampled.setAccessible(true);
  var preset=art.pattern(442,COLOR.shade(85),null,false);
  check(art.solidColor(COLOR,false,442)==COLOR&&sampled.getInt(art)==-1,"never sample a retained cover");
  check(sampled.getInt(art)==-1&&preset.pigment()==(COLOR.shade(85)&0xffffff),"skip sampling in preset mode");
  check(preset==art.retainedPattern(442,COLOR.shade(85),null,false)
      &&art.retainedPattern(442,COLOR.shade(85),null,true)==null,"cache includes color source");
  var owner=art.pattern(442,COLOR.shade(85),null);
  var auto=art.solidColor(COLOR,true,442);
  check(auto.rgb()==sampled.getInt(art)&&auto.rgb()==owner.pigment()&&art.solidColor(COLOR,false,442)==auto,"solid uses cached pigment");
  var automatic=new Appearance(STYLE,VinylColor.RANDOM,ReelColor.DEFAULT,VinylLabelFraming.DEFAULT,true,null,true);
  check(art.colorTrace(automatic,false,auto,owner).contains("scope=DEFAULT followCover=true choice=COVER source=COVER"),
      "a sampled pigment is distinct from the stored palette");
  check(owner.shape()==preset.shape()&&owner.pigment()!=preset.pigment()&&sampled.getInt(art)!=-1,"source switch respects random style");
  check(art.pattern(442,COLOR.shade(85),null,false).equals(preset),"restore manual pigment");
  owner=art.pattern(442,COLOR.shade(85),null,true);
  check(owner==art.pattern(442,COLOR.shade(85),null),"same immutable cover reused");
  check(owner==art.retainedPattern(442,COLOR.shade(85),null)&&art.retainedPattern(443,COLOR.shade(85),null)==null,
      "reuse only for the same album");
  check(owner.pigment()==0xdb7545||owner.pigment()==0x37578a,"native cover sampled");
  for(var shape:Shape.values()){
   verifyMask(shape);
   var fixed=art.pattern(442,COLOR.shade(85),shape);
   check(fixed.shape()==shape&&fixed.pigment()==owner.pigment()
       &&fixed==art.retainedPattern(442,COLOR.shade(85),shape)
       &&art.retainedPattern(442,COLOR.shade(85),null)==null,"invalidate choice on the same cover");
   check(art.pattern(442,COLOR.shade(85),null).equals(owner),"resume session random");
   load(shape,ORANGE);
   check(pattern.ready(key,1440)&&!pattern.ready(key,0),"large view keeps material");
   // Test the unattenuated layer and the actual display setting separately.
   slider(0);
   var raw=renderFace(0,false,false);
   checkTransparency(shape,raw);
   boolean enhanced=polished(shape);
   if(enhanced)slider(PATTERN_TRANSPARENCY);
   var base=renderFace(0,false,false);
   check(base[center]==0&&base[0]==0,"transparent spindle and corners");
   verifyTransmission(shape,base);
   var rotation=renderFace(90,true,false);
   // Recompose the checked-in maps independently. Pin the lighting at zero
   // and require exact agreement with both complete player renderings.
   int[] pigment0,pigment90;
   try(var dye=map(shape.resource,VinylPattern.palette(key));var finish=map(enhanced?"/cd-material/record-polished":"/cd-material/record-soft",VinylPattern.reflections(enhanced))){
    dyeOnly=dye;stationary=finish;
    check(Arrays.equals(base,renderFace(0,false,false))&&Arrays.equals(rotation,renderFace(90,false,false)),
        "cuts stay above the rotating pigment "+shape);
    stationary=null;
    pigment0=renderFace(0,false,false);pigment90=renderFace(90,false,false);
   }finally{stationary=null;dyeOnly=null;}
   int count=0,changed=0,match=0,relief=0,fixedLighting=0;
   for(int y=0;y<side;y++)for(int x=0;x<side;x++){
    double r=Math.hypot(x+.5-side*.5,y+.5-side*.5)/side;
    if(r<.22||r>.428)continue;
    int k=y*surface.getWidth()+x,j=x*surface.getWidth()+(int)side-1-y;
    int a=pigment0[k],b=pigment90[k],turned=pigment90[j];
    if(Math.abs((base[k]>>8&255)-(a>>8&255))>3)relief++;
    if(Math.abs((base[k]>>8&255)-(rotation[j]>>8&255))>6)fixedLighting++;
    check((base[k]>>>24)>150&&(base[k]>>>24)<255,"composite transparency");
    if(Math.abs((a&255)-(b&255))>5)changed++;
    if(Math.abs((a&255)-(turned&255))<=3)match++;
    check((a>>>24)>150&&(a>>>24)<255,"missing translucent body");
    count++;
   }
   check(changed>count*.25&&match>count*.96,"pattern follows spin "+shape+" "+changed+"/"+match+"/"+count);
   check(relief>count*.20&&fixedLighting>count*.20,"stationary reflection visible across pigment "+shape);
   samples.add(Arrays.hashCode(base));
   slider(0);
   check(Arrays.equals(renderFace(37,false,false),renderFace(37,true,false)),"tray clip did not cut pattern");
   // At display opacity, Skia can round filtered edge samples differently
   // on clipped spans. The complete silhouette must survive at 37 degrees.
   slider(PATTERN_TRANSPARENCY);
   int[] free=renderFace(37,false,false),tray=renderFace(37,true,false);
   for(int i=0;i<free.length;i++)if(free[i]!=tray[i]){
    int a=free[i]>>>24,b=tray[i]>>>24;
    check(a>0&&b>0&&Math.abs(a-b)<=10,"tray opacity or silhouette "+shape+" "+i);
   }
   slider(enhanced?PATTERN_TRANSPARENCY:0);
   int old=patternedDraws;
   var own=renderFace(0,true,true);
   check(old==patternedDraws&&(custom==null||Arrays.equals(custom,own)),"custom face bypasses pattern");
   custom=own;
   load(shape,0x2384cf);
   var cool=renderFace(0,false,false);
   int warm=base[center+(int)(side*.31)],blue=cool[center+(int)(side*.31)];
   check((warm>>16&255)>(warm&255)&&(blue>>16&255)<(blue&255),"pigment channel order");
  }
  check(samples.size()==6&&publications.get()==12,"six different textures, one publication per pigment");
  slider(0);
  verifyInkBloom();
 }
 enum Scene{OPEN,EDGE,ORBIT,PICKUP,SPIN,PRIMARY,HINGE}
 // Use the production orbit state for a whole trip, including the click from a shut case.
 long timedSpread(JewelCaseRenderer r,JewelCaseHinge.View view,JewelCaseDisc.Flight flight,float spin,boolean usePattern)throws Exception{
  var canvas=surface.getCanvas();
  canvas.clear(background);
  int saves=canvas.getSaveCount();
  patterned=usePattern;unclipped=false;planar=false;
  long start=System.nanoTime();
  if(patterned)pattern.prepare(key);
  r.drawSpread(scope,cover,generated,layer,layout,1,0,view,box,area,flight,false,spin,
      STYLE,COLOR,ReelColor.DEFAULT,album,item,-1,false,false,false,0,11,null);
  long elapsed=System.nanoTime()-start;
  check(saves==canvas.getSaveCount(),"unbalanced pickup");
  return elapsed;
 }
 long timed(JewelCaseRenderer r,Scene scene,float t,float spin,boolean usePattern)throws Exception{
  var canvas=surface.getCanvas();
  canvas.clear(background);
  int saves=canvas.getSaveCount();
  patterned=usePattern;unclipped=false;
  planar=scene!=Scene.PICKUP&&scene!=Scene.HINGE&&scene!=Scene.PRIMARY;
  long start=System.nanoTime();
  if(patterned)pattern.prepare(key);
  if(scene==Scene.PRIMARY){
   RootRenderer.paint(scope,1f,cover,generated,ComposeHostBindings::path,t,100,false,null,spin,
       STYLE,COLOR,false,ReelColor.DEFAULT,layer,side*.02f);
  }else if(scene==Scene.HINGE){
   var view=JewelCaseHinge.assemble(HOME,t,0);
   r.drawSpread(scope,cover,generated,layer,layout,1,0,view,box,area,null,false,spin,
       STYLE,COLOR,ReelColor.DEFAULT,album,item,-1,false,false,false,0,11,null);
  }else if(scene==Scene.PICKUP){
   var view=JewelCaseDisc.tray(HOME.rotate(.19,-.38),t);
   var flight=JewelCaseDisc.flight(t);
   r.drawSpread(scope,cover,generated,layer,layout,1,0,view,box,area,flight,false,spin,
       STYLE,COLOR,ReelColor.DEFAULT,album,item,-1,false,false,false,0,11,null);
  }else if(scene==Scene.ORBIT&&t>LATCH_POINT){
   r.drawOrbit(scope,cover,side*2,side,1,viewAt(t,HOME,1),box,side*.5f,album.title(),false);
  }else{
   var closing=scene==Scene.ORBIT?Closing.at(t,side,box,side*.5f):null;
   float p=switch(scene){
    case EDGE->.15f+t*.12f;
    case SPIN->1f;
    default->closing==null?t:closing.progress();
   };
   r.draw(scope,cover,generated,layer,side,1,0,p,spin,STYLE,COLOR,ReelColor.DEFAULT,
       album,item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,closing,null,null);
  }
  long elapsed=System.nanoTime()-start;
  check(saves==canvas.getSaveCount(),"unbalanced "+scene);
  return elapsed;
 }
 void profile(Packaging packaging,int n)throws Exception{
  try(var material=new JewelCaseMaterial(packaging);var plain=new JewelCaseRenderer(material);
      var textured=new JewelCaseRenderer(material)){
   prepare(plain);prepare(textured);
   for(int round=n==0?0:-1;round<Shape.values().length;round++){
    load(Shape.values()[Math.max(0,round)],COLOR.shade(85)&0xffffff);
    for(var scene:Scene.values()){
     int steps=round<0?7:n;
     if(n==0){
      for(float t:new float[]{.19f,.21f,.32f,.55f,.89f,1,.55f,.19f}){
       timed(plain,scene,t,111,false);
       timed(textured,scene,t,111,true);
      }
      continue;
     }
     int solidAt=solidDraws,patternAt=patternedDraws;
     for(int i=0;i<steps;i++){
      float t=(i+.5f)/steps;
      float spin=(round*40.7f+i*5.908f+18.52f)%360;
      boolean swapped=((i+round+scene.ordinal())&1)==0;
      long first=timed(swapped?textured:plain,scene,t,spin,swapped);
      long second=timed(swapped?plain:textured,scene,t,spin,!swapped);
      if(round>=0)System.out.println(packaging+","+side+","+scene+","+key.shape()+","+i+","
          +(swapped?second:first)+","+(swapped?first:second));
     }
     check(solidDraws-solidAt==patternedDraws-patternAt,"surface count mismatch "+scene);
    }
   }
   check(solidDraws>0&&patternedDraws>0,"both faces rendered");
  }
 }
 @Override public void close(){pattern.close();solid.close();super.close();}
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var test=new VinylPatternRasterTest(args.length==0?320:Float.parseFloat(args[0]))){
   if(args.length==0){test.slider(0);test.entryCache();test.verifyPixels();test.verifyAmberGold();test.verifyOceanCloud();}
   test.loadSolid();
   if(args.length==0)test.slider(PATTERN_TRANSPARENCY);
   for(var packaging:Packaging.values())test.profile(packaging,args.length==0?0:Integer.parseInt(args[1]));
   if(args.length==0)System.out.println("PASS six distinct vinyl surfaces, pigment, rotation, clips, custom precedence, cases, orbit and pickup");
  }
 }
}
