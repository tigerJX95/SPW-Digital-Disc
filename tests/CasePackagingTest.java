package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/** Compare the two live packages, including intermediate and reversed poses. */
public class CasePackagingTest implements AutoCloseable {
 final CanvasDrawScope scope=new CanvasDrawScope();
 final MediaItem item=new MediaItem("Harbour","Band","Sea","Band","/album/1.flac","1",2026,"",1,192000,false,true);
 final JewelCaseBooklet.Album album=JewelCaseBooklet.group(item,List.of(item),true);
 final RootRenderer.CoverLayer layer=new RootRenderer.CoverLayer();
 final DiscImage face=LongFrameProbe.makeDisc();
 final DiscImage art;
 final RootRenderer.Source cover=new RootRenderer.Source(){
  public boolean opaqueCover(){return true;}
  public void draw(DrawScope target,float w,float h)throws Exception{art.drawCover(target,w,h);}
 };
 float angle;
 boolean flat;
 final RootRenderer.Disc disc=(s,x,y,d)->{face.drawMounted(s,x,y,d,angle,flat);return true;};
 final Surface surface;
 final SelfDrawLayout layout;
 final SelfDrawLayout.OrbitArea area;
 final float side;
 final float box;
 final int background=0xff596576;
 CasePackagingTest(float side)throws Exception{
  this.side=side;
  box=side*.77f;
  layout=new SelfDrawLayout(0,0,side,2*side,side,true);
  area=new SelfDrawLayout.OrbitArea(0,side,side,side);
  surface=Surface.Companion.makeRasterN32Premul((int)Math.ceil(side*2)+2,(int)Math.ceil(side)+2);
  var params=scope.getDrawParams();
  params.setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(surface.getCanvas()));
  params.getClass().getMethod("setSize-uvyYCjk",long.class).invoke(params,RootRenderer.pack(2*side,side));
  var print=new BufferedImage(320,320,BufferedImage.TYPE_INT_ARGB_PRE);
  for(int y=0;y<320;y++)for(int x=0;x<320;x++)print.setRGB(x,y,x<160?0xffdb7545:0xff37578a);
  art=DiscImage.fromPixels(DiscArtwork.pixels(print),320,320);
 }
 void prepare(JewelCaseRenderer r){
  r.prepareTray(side,Runnable::run);r.prepareTray(side,Runnable::run);
  r.prepareOpening(side,box,album,item,-1,0,11,Runnable::run);
 }
 void paint(JewelCaseRenderer r,int scene,float t)throws Exception{
  angle=t*211;
  flat=scene==2;
  var style=DiscSettings.Style.CD;
  var color=DiscSettings.VinylColor.BLUE;
  var reel=DiscSettings.ReelColor.SILVER;
  if(scene<=2){
   var closing=scene==1?Closing.at(t*LATCH_POINT,side,box,side*.5f):null;
   r.draw(scope,cover,disc,layer,side,1,0,flat?1:closing==null?t:closing.progress(),angle,
       style,color,reel,album,item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,
       false,false,0,11,closing,null,null);
  }else if(scene==3||scene==6){
   Pose pose=scene==6?LATCHED.rotate(0,Math.PI):LATCHED.rotate(.4*Math.sin(2*Math.PI*t),Math.PI*2*t);
   r.drawOrbit(scope,cover,side*2,side,1,pose,box,side*.5f,album.title(),scene==6);
  }else{
   boolean loose=scene==5;
   var pose=scene==7?HOME:HOME.rotate(.19,-.38);
   var view=loose?JewelCaseDisc.tray(pose,t):JewelCaseHinge.assemble(pose,t,0);
   var flight=loose?JewelCaseDisc.flight(t):null;
   r.drawSpread(scope,cover,disc,layer,layout,1,0,view,box,area,flight,scene!=7,angle,
       style,color,reel,album,item,-1,false,false,false,0,11,null);
  }
 }
 int[] frame(JewelCaseRenderer r,int scene,float t)throws Exception{
  var c=surface.getCanvas();
  c.clear(background);
  int depth=c.getSaveCount();
  paint(r,scene,t);
  check(depth==c.getSaveCount(),"unbalanced canvas "+scene);
  try(var image=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(image)){
   var pixels=new int[bmp.getWidth()*bmp.getHeight()];
   int changed=0;
   for(int y=0,i=0;y<bmp.getHeight();y++)for(int x=0;x<bmp.getWidth();x++,i++)
    if((pixels[i]=bmp.getColor(x,y))!=background)changed++;
   check(changed>side*side*.035,"empty scene "+scene+" at "+t);
   return pixels;
  }
 }
 private org.jetbrains.skia.Image readyBackground(JewelCaseRenderer renderer)throws Exception{
  paint(renderer,5,.30f);
  var layer=value(renderer,"transfer");
  check(layer!=null,"no stationary background");
  var future=(java.util.concurrent.CompletableFuture<?>)value(value(layer,"job"),"result");
  var image=(org.jetbrains.skia.Image)future.get(10,java.util.concurrent.TimeUnit.SECONDS);
  check(image!=null&&!image.isClosed()&&(long)image.getWidth()*image.getHeight()<=2_097_152L,"background budget");
  return image;
 }
 private void primingDraw(JewelCaseRenderer r,boolean closed,boolean early,boolean sleeve)throws Exception{
  var view=closed?JewelCaseHinge.assemble(LATCHED,.81f,0):JewelCaseDisc.tray(HOME,.12f);
  surface.getCanvas().clear(background);
  r.drawSpread(scope,cover,disc,layer,layout,1,0,view,box,area,null,true,0,
      DiscSettings.Style.CD,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.SILVER,
      album,item,-1,sleeve,false,false,0,11,null,early);
 }
 private byte[] copyCanvas(){
  try(var snap=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   return bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0);
  }
 }
 private void verifyEarly(JewelCaseMaterial material,boolean closed)throws Exception{
  try(var r=new JewelCaseRenderer(material);var reference=new JewelCaseRenderer(material)){
   prepare(reference);prepare(r);
   primingDraw(reference,closed,false,false);var expected=copyCanvas();
   primingDraw(r,closed,true,false);
   check(Arrays.equals(expected,copyCanvas())&&!r.transferDrawn(),"preparing changed mounted pixels");
   Object transfer=value(r,"transfer");check(transfer!=null&&r.preparedEarly(),"missing preflight");
   var f=(java.util.concurrent.CompletableFuture<?>)value(value(transfer,"job"),"result");
   var image=(org.jetbrains.skia.Image)f.get(10,java.util.concurrent.TimeUnit.SECONDS);
   check(image!=null&&!image.isClosed(),"missing preflight pixels");
   primingDraw(r,closed,true,false);
   check(transfer==value(r,"transfer")&&!r.transferDrawn()&&Arrays.equals(expected,copyCanvas()),"no premature swap or repeat");
   var ref=frame(reference,5,.26f);var hit=frame(r,5,.26f);
   check(!reference.transferDrawn()&&r.transferDrawn()&&r.preparedEarly(),"first lift should use ready layer");
   for(int i=0;i<hit.length;i++)if(ref[i]!=hit[i])for(int shift=0;shift<32;shift+=8)
    check(Math.abs((ref[i]>>>shift&255)-(hit[i]>>>shift&255))<=2,"preflight changed lift at "+i);
   primingDraw(r,closed,false,false);
   check(image.isClosed()&&value(r,"transfer")==null,"aborted preflight release");
   primingDraw(r,closed,true,true);
   check(value(r,"transfer")==null,"sleeve cannot use booklet snapshot");
   primingDraw(r,closed,true,false);
   primingDraw(r,closed,false,false);
   check(value(r,"transfer")==null&&!r.preparedEarly(),"cancel racing worker");
  }
 }
 private void verifyPickup(JewelCaseMaterial material)throws Exception{
  try(var reference=new JewelCaseRenderer(material);var cached=new JewelCaseRenderer(material)){
   // The reference enters mid-fade, with no time to prepare a layer.
   paint(reference,5,.18f);paint(cached,5,.18f);
   paint(reference,5,.50f);
   var initial=frame(cached,5,.30f);
   var image=readyBackground(cached);
   check(!cached.transferDrawn(),"same lift pose must stay direct after the worker finishes");
   float[] lift={.35f,.375f,.39f,.42f};
   int[][] up=new int[lift.length][];
   for(int k=0;k<lift.length;k++){
    float t=lift[k];
    var x=frame(reference,5,t);var y=up[k]=frame(cached,5,t);
    check(!reference.transferDrawn()&&cached.transferDrawn()&&"HIT".equals(cached.transferState()),"reuse before fading");
    // Opaque direct drawing blends antialiased edges onto the live surface.
    // Precomposing those edges introduces up to two 8-bit rounding steps.
    for(int i=0;i<x.length;i++)if(x[i]!=y[i])for(int shift=0;shift<32;shift+=8)
     check(Math.abs((x[i]>>>shift&255)-(y[i]>>>shift&255))<=2,"lift image changed at "+i+" "+t);
   }
   for(float t:new float[]{.50f,.625f,.75f,.82f,1,.82f,.75f,.625f,.50f}){
    var x=frame(reference,5,t);var y=frame(cached,5,t);
    check(!reference.transferDrawn()&&cached.transferDrawn()==(t!=1),"direct and reused paths");
    for(int i=0;i<x.length;i++)if(x[i]!=y[i])for(int shift=0;shift<32;shift+=8)
     check(Math.abs((x[i]>>>shift&255)-(y[i]>>>shift&255))<=1,"transfer image changed at "+i+" "+t);
   }
   for(int k=lift.length-1;k>=0;k--)
    check(Arrays.equals(up[k],frame(cached,5,lift[k]))&&cached.transferDrawn(),"lift reversal at "+lift[k]);
   check(Arrays.equals(initial,frame(cached,5,.30f))&&!cached.transferDrawn(),"first lift pose on return");
   var canvas=surface.getCanvas();
   canvas.save();
   try{
    canvas.translate(.33f,0);
    paint(cached,5,.58f);
    check(!cached.transferDrawn()&&"TRANSFORM".equals(cached.transferState()),"reject different pixel alignment");
   }finally{canvas.restore();}
   paint(cached,5,.20f);
   check(image.isClosed()&&value(cached,"transfer")==null,"release on docking");
   image=readyBackground(cached);
   var view=JewelCaseDisc.tray(HOME,.62f);
   var flight=JewelCaseDisc.flight(.62f);
   cached.drawSpread(scope,cover,disc,layer,layout,1,0,view,box,area,flight,true,0,
        DiscSettings.Style.CD,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.SILVER,
        album,item,44100,false,false,false,0,11,null);
   check(image.isClosed()&&!cached.transferDrawn(),"CUE frame invalidates the printed sheet");
   paint(cached,5,.20f);
   image=readyBackground(cached);
   cached.drawSpread(scope,cover,disc,layer,layout,1,0,view,box,area,flight,true,0,
        DiscSettings.Style.CD,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.SILVER,
        album,item,-1,true,false,false,0,11,null);
   check(image.isClosed()&&!cached.transferDrawn(),"no old tracks under a cover");
   paint(cached,5,.20f);
   image=readyBackground(cached);
   cached.clearTransfer();
   check(image.isClosed(),"release on interrupted viewer exit");
   paint(cached,5,.30f);
   var job=value(value(cached,"transfer"),"job");
   cached.clearTransfer();
   var result=(java.util.concurrent.CompletableFuture<?>)value(job,"result");
   var late=(org.jetbrains.skia.Image)result.getNow(null);
   check(result.isDone()&&(late==null||late.isClosed()),"discard queued or completed work");
  }
 }
 private int[] openingPixels(JewelCaseRenderer r,RootRenderer.Source sleeve,float ratio,float t)throws Exception{
  surface.getCanvas().clear(background);
  r.draw(scope,sleeve,(s,x,y,d)->false,layer,side,ratio,18,t,0,DiscSettings.Style.COLORED_VINYL,
      new DiscSettings.CoverDye(0xf47720),DiscSettings.ReelColor.SILVER,album,item,-1,false,
      JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,null,null,null);
  try(var snap=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   int[] pixels=new int[bmp.getWidth()*bmp.getHeight()];
   for(int i=0;i<pixels.length;i++)pixels[i]=bmp.getColor(i%bmp.getWidth(),i/bmp.getWidth());
   return pixels;
  }
 }
 private void openingContinuity(JewelCaseRenderer r)throws Exception{
  var translucent=new BufferedImage(48,48,BufferedImage.TYPE_INT_ARGB_PRE);
  for(int y=0;y<48;y++)for(int x=0;x<48;x++)translucent.setRGB(x,y,0x88952051);
  try(var picture=DiscImage.fromPixels(DiscArtwork.pixels(translucent),48,48)){
   RootRenderer.Source semi=(s,w,h)->picture.drawCover(s,w,h);
   for(var sleeve:List.of(cover,semi))for(float ratio:new float[]{.74f,.987f,1f,1.44f}){
    int[] start=openingPixels(r,sleeve,ratio,0);
    int[] first=openingPixels(r,sleeve,ratio,.00002f);
    int jumps=0;
    for(int i=0;i<first.length;i++){
     int diff=0;
     for(int shift=0;shift<24;shift+=8)diff+=Math.abs((start[i]>>shift&255)-(first[i]>>shift&255));
     if(diff>=81)jumps++;
    }
    check(jumps<side*.3,"tray leaked through the first pose "+r.packaging+" "+ratio+" "+jumps);
    check(Arrays.equals(start,openingPixels(r,sleeve,ratio,0)),"reversing into the native pose");
   }
  }
  System.out.println("PASS first hinge frame "+r.packaging+" / square, near-square, portrait and landscape, opaque and translucent");
 }
 @SuppressWarnings("unchecked")
 private void sourceDuringOpening()throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var f=ctor.newInstance(plugin);
  var m=(DiscTransition)value(f,"motion");
  var keep=method(type,"rememberOpeningFace",RootRenderer.LocalFace.class,DiscImage.class,DiscSettings.AlbumKey.class,
      DiscSettings.VinylDye.class,VinylPattern.Key.class);
  var old=method(type,"outgoingOpeningFace",DiscImage.class,boolean.class);
  var hold=method(type,"holdOpeningCover",Object.class);
  var key=DiscSettings.AlbumKey.of("Sea","Band","Band",2026,item.getPath());
  var dye=art.solidColor(DiscSettings.VinylColor.RED,true,key.colorHash());
  var cloud=art.pattern(key.colorHash(),0x123456,VinylPattern.Shape.CLOUD,true);
  try{
   for(var pattern:new VinylPattern.Key[]{null,cloud}){
    m.setStyle(DiscMotionStyle.JEWEL_CASE);m.enter();m.ready(1);m.tick(351_000_001L);
    check(m.pose().exposed()>.36&&m.pose().exposed()<.38,"expected source change around 37 percent");
    set(f,"observedSong",item.getPath());set(f,"ownedCover",art);
    ((androidx.compose.runtime.MutableState<Object>)value(f,"observedAlbum")).setValue(key);
    keep.invoke(f,RootRenderer.LocalFace.CUSTOM,art,key,dye,pattern);
    check(old.invoke(f,art,true)==null,"custom disc cannot turn into default vinyl");
    keep.invoke(f,RootRenderer.LocalFace.GENERATED,art,key,dye,pattern);
    check(old.invoke(f,art,false)==null&&old.invoke(f,art,true)!=null,"before the observer");
    method(type,"awaitCover").invoke(f);
    set(f,"observedSong","/album/2.flac");
    var previous=(CdPageProbePlugin.OpeningFace)old.invoke(f,art,false);
    check(previous!=null&&previous.dye()==dye&&previous.pattern()==pattern&&previous.cover()==art,
        "cover, dye and texture must survive together");
    check(old.invoke(f,face,false)==null&&value(f,"ownedCover")==null,"never claim an incoming image is ready");
    check((boolean)hold.invoke(f,(Object)null),"retain while native painter is unavailable");
    m.tick(371_703_201L);
    check(m.pose().exposed()>.40f&&(boolean)hold.invoke(f,new Object()),"lid advances through the 20.7 ms gap");
    m.tick(821_000_001L);
    check(old.invoke(f,art,false)==null&&!(boolean)hold.invoke(f,new Object()),"release on OPEN even if paused");
    set(f,"pendingCover",null);
   }
  }finally{set(f,"pendingCover",null);set(f,"ownedCover",null);plugin.stop();}
  System.out.println("PASS generated solid and patterned face retained through source change without treating stale pixels as ready");
 }
 private void verify(JewelCaseRenderer a,JewelCaseRenderer b)throws Exception{
  prepare(a);prepare(b);
  check(a.packaging==JEWEL&&b.packaging==GATEFOLD,"wrong packaging");
  check(value(b,"lidBand")==null&&value(b,"caseBand")==null,"allocated glass paths");
  check(value(b,"glare")==null&&value(b,"orbitFrontReflection")==null&&value(b,"orbitRearShell")==null,
      "allocated acrylic shaders");
  var left=frame(a,2,.33f);var right=frame(b,2,.33f);
  check(!Arrays.equals(left,right),"open packaging did not change");
  int width=surface.getWidth();
  for(int y=(int)(side*.09);y<side*.91;y++)for(int x=(int)(side*.09);x<side*.91;x++)
   check(left[y*width+x]==right[y*width+x],"track page changed");
  int samples=0;
  for(int y=0;y<side;y++)for(int x=0;x<side;x++){
   float dx=x-side*JewelCaseDisc.X,dy=y-side*JewelCaseDisc.Y;
   double d=Math.hypot(dx,dy)/side;
   if(d>.09&&d<.41){
    int i=y*width+x+(int)side;
    check(left[i]==right[i],"mounted artwork changed");samples++;
   }
  }
  check(samples>side*side*.45,"disc area");
  for(int scene=0;scene<=5;scene++){
   int different=0;
   for(int i=0;i<=12;i++){
    float t=i/12f;
    var original=frame(a,scene,t);var paper=frame(b,scene,t);
    if(!Arrays.equals(original,paper))different++;
    if((scene==0&&i==0)||(scene==5&&i==12))
     check(Arrays.equals(original,paper),"package leaked onto native cover or loose disc");
   }
   check(different>=6,"packaging missing from scene "+scene);
  }
  var back=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB_PRE);
  for(int y=0;y<64;y++)for(int x=0;x<64;x++)back.setRGB(x,y,x<32?0xffee3344:0xff145baa);
  var fallback=frame(b,6,0);
  b.setRearArtwork(JewelCaseRenderer.RearPixels.prepare(back));
  int[] rear=frame(b,6,0);
  int y=(int)(side*.5f)*width;
  check((rear[y+(int)(side*.85f)]>>16&255)>180&&(rear[y+(int)(side*1.15f)]&255)>130,"mirrored or missing rear");
  b.setRearArtwork(null);
  check(Arrays.equals(fallback,frame(b,6,0)),"stale cover after removal");
  for(int scene=0;scene<6;scene++){
   int[][] forward=new int[9][];
   for(int n=0;n<=8;n++)forward[n]=frame(b,scene,n/8f);
   for(int n=8;n>=0;n--)check(Arrays.equals(forward[n],frame(b,scene,n/8f)),"reversal changed scene "+scene+" at "+n);
  }
 }
 private void variants(JewelCaseRenderer r)throws Exception{
  var plain=new RootRenderer.Source(){
   public boolean blankDisc(){return true;}
   public void draw(DrawScope target,float w,float h){}
  };
  var translucent=new RootRenderer.Source(){
   public void draw(DrawScope target,float w,float h)throws Exception{
    var c=SkiaBackedCanvas_skikoKt.getNativeCanvas(target.getDrawContext().getCanvas());
    c.save();
    try{c.clipRect(w*.25f,0,w*.85f,h,false);art.drawCover(target,w,h);}
    finally{c.restore();}
   }
  };
  RootRenderer.Disc generated=(s,x,y,d)->false;
  var c=surface.getCanvas();
  for(var source:List.of(cover,plain,translucent))for(var style:DiscSettings.Style.values()){
   int depth=c.getSaveCount();
   for(float t:new float[]{.18f,.56f,1}){
    c.clear(background);
    r.draw(scope,source,generated,layer,side,source==translucent?.72f:1,0,t,116,style,
        style==DiscSettings.Style.BLACK_VINYL?DiscSettings.VinylColor.BLACK:DiscSettings.VinylColor.RED,
        DiscSettings.ReelColor.SILVER,album,item,-1,true,JewelCaseRenderer.SheetControls.BOOKLET,
        false,false,0,11,null,null,null);
    check(c.getSaveCount()==depth,"cover variant leaked state");
   }
   try(var image=surface.makeImageSnapshot();var pixels=Bitmap.Companion.makeFromImage(image)){
    int y=(int)(side*.5f);
    check(pixels.getColor((int)(side*1.535f),y)!=background,"missing mount "+style);
    check(pixels.getColor((int)(side*.018f),y)!=background,"missing paper border");
   }
  }
 }
 private static void set(Object obj,String name,Object v)throws Exception{
  var field=obj.getClass().getDeclaredField(name);field.setAccessible(true);field.set(obj,v);
 }
 private static DiscSettings.Values settings(DiscSettings.Packaging kind){
  var old=DiscSettings.DEFAULT;
  return new DiscSettings.Values(50,false,false,old.appearance(),old.motionSpeed(),old.rotationSpeed(),old.lookupOrder(),
      old.trimCover(),old.albumStyles(),old.albumFramings(),DiscMotionStyle.JEWEL_CASE,kind);
 }
 @SuppressWarnings("unchecked")
 private static void returnObserver()throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var frame=ctor.newInstance(plugin);
  var method=method(type,"deferCaseScan",String.class,DiscSettings.AlbumKey.class,long.class);
  var m=(DiscTransition)value(frame,"motion");
  var source=new Object();
  var key=new DiscSettings.AlbumKey("album","artist",2026,null);
  String path="one.flac";
  long now=4_000_000_000L;
  try(var fixture=new CasePackagingTest(240)){
   var log=new EntryTiming.CaseReturn(now);
   set(frame,"returnTiming",log);set(frame,"suppressionApplied",true);set(frame,"secondary",true);
   set(frame,"observedReady",true);set(frame,"observedSource",source);set(frame,"ownedSource",source);
   set(frame,"observedSong",path);set(frame,"ownedCover",fixture.art);
   for(String field:new String[]{"ready","preparingNativeReturn","passPainter","observedAlbum"}){
    Object v=switch(field){case "passPainter"->source;case "observedAlbum"->key;default->Boolean.TRUE;};
    ((androidx.compose.runtime.MutableState<Object>)value(frame,field)).setValue(v);
   }
   var entry=new EntryTiming(now,2,true);
   set(frame,"entryTiming",entry);
   m.setStyle(DiscMotionStyle.JEWEL_CASE);m.enter();m.ready(now);
   for(int i=0;i<6;i++)check((boolean)method.invoke(frame,path,key,now+i*100_000_000L),"opening repeated scan");
   check(entry.summary(1).contains("sourceProbesSkipped=6"),"count opening skips separately");
   check(!(boolean)method.invoke(frame,"new.flac",key,now),"opening track change");
   check(!(boolean)method.invoke(frame,path,null,now),"opening album change");
   set(frame,"pendingCover",fixture.face);
   check(!(boolean)method.invoke(frame,path,key,now),"opening with a pending cover");
   set(frame,"pendingCover",null);set(frame,"fallbackActive",true);
   check(!(boolean)method.invoke(frame,path,key,now),"opening with a placeholder");
   set(frame,"fallbackActive",false);
   var captured=(androidx.compose.runtime.MutableState<Object>)value(frame,"artwork");
   captured.setValue(new Object());
   check(!(boolean)method.invoke(frame,path,key,now),"opening with a new host painter");
   captured.setValue(source);
   var publications=(CoverAvailability)value(plugin,"coverAvailability");
   var publication=publications.begin(path,path,now);publications.complete(publication,path,false);
   check(!(boolean)method.invoke(frame,path,key,now),"new publication during opening");
   publications.reset();
   check(!(boolean)method.invoke(frame,path,key,now+650_000_000L),"opening scan deadline");
   m.tick(now+1_000_000_000L);
   check(!(boolean)method.invoke(frame,path,key,now+600_000_000L),"opened case checks live image again");
   set(frame,"nextCoverScan",0L);set(frame,"entryTiming",null);
   System.out.println("PASS opening observer: skipped six stable scans, rechecked changed inputs and the open case");
   m.setStyle(DiscMotionStyle.JEWEL_CASE);m.enter();m.ready(now-1_000_000_000L);m.tick(now);
   check(!(boolean)method.invoke(frame,path,key,now),"idle observer must run");
   m.close(now,()->{},true,true);
   for(int k=0;k<6;k++)check((boolean)method.invoke(frame,path,key,now+100_000_000L*k),"duplicate cover scan");
   check(log.summary().contains("sourceProbesSkipped=6 "),"missing observer counts");
   check(!(boolean)method.invoke(frame,path,key,now+650_000_000L),"bounded defer");
   check(!(boolean)method.invoke(frame,"two.flac",key,now),"new song");
   check(!(boolean)method.invoke(frame,path,null,now),"changed album");
   set(frame,"casePlaceholderReturn",true);
   check(!(boolean)method.invoke(frame,path,key,now),"placeholder must refresh");
   set(frame,"casePlaceholderReturn",false);
   set(frame,"pendingCover",fixture.face);
   check(!(boolean)method.invoke(frame,path,key,now),"pending cover");
   set(frame,"pendingCover",null);
   var live=(androidx.compose.runtime.MutableState<Object>)value(frame,"artwork");
   live.setValue(new Object());
   check(!(boolean)method.invoke(frame,path,key,now),"fresh native painter");
   live.setValue(source);
   var availability=(CoverAvailability)value(plugin,"coverAvailability");
   var t=availability.begin(path,path,now);availability.complete(t,path,false);
   check(!(boolean)method.invoke(frame,path,key,now),"fresh cover publication");
   availability.reset();
   m.tick(now+1_000_000_000L);
   check(m.finished()&&!(boolean)method.invoke(frame,path,key,now+600_000_000L),"final handoff must recheck");
   set(frame,"ownedCover",null);
  }
  System.out.println("PASS return observer: six duplicate probes deferred, changes, placeholder, timeout and final handoff rechecked");
 }
 @SuppressWarnings("unchecked")
 private static void nativeSelectionToPixels()throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var frame=ctor.newInstance(plugin);
  var frames=(List<java.lang.ref.WeakReference<Object>>)value(plugin,"frames");
  frames.add(new java.lang.ref.WeakReference<>(frame));
  var enter=method(type,"enterMotion",boolean.class);
  var clear=method(type,"clearCase");
  var apply=method(plugin.getClass(),"applyDisplaySettings",DiscSettings.Values.class);
  var take=method(plugin.getClass(),"takeCaseRenderer",DiscSettings.Packaging.class,java.awt.Frame.class);
  var file=java.nio.file.Files.createTempDirectory("case-choice").resolve("config.json");
  var manager=new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file));
  var prefs=DiscSettingsTest.helper(file);
  var m=(DiscTransition)value(frame,"motion");
  try(var test=new CasePackagingTest(262);
      var settings=new DiscSettings(manager,v->{
       try{apply.invoke(plugin,v);}catch(Exception failure){throw new AssertionError(failure);}
      })){
   set(plugin,"running",true);set(plugin,"discSettings",settings);set(frame,"secondary",true);
   enter.invoke(frame,true);
   m.ready(1);m.tick(3_000_000_001L);m.tick(6_000_000_001L);
   check(m.phase()==DiscTransition.Phase.OPEN&&m.style()==DiscMotionStyle.CLASSIC
       &&value(frame,"jewelCase")==null,"fresh entry slides without a case renderer");
   prefs.set(DiscSettings.MOTION_STYLE_KEY,"JEWEL_CASE");
   manager.fire(prefs);DiscSettingsTest.flush();
   check(m.phase()==DiscTransition.Phase.OPEN&&m.style()==DiscMotionStyle.JEWEL_CASE
       &&value(frame,"casePackaging")==JEWEL,"case selection without a package must open a transparent case");
   var initial=(JewelCaseRenderer)take.invoke(plugin,value(frame,"casePackaging"),null);
   set(frame,"jewelCase",initial);
   test.prepare(initial);
   int[] defaultPixels=test.frame(initial,2,1f);
   prefs.set(DiscSettings.MOTION_STYLE_KEY,"CLASSIC");
   manager.fire(prefs);DiscSettingsTest.flush();
   check(m.phase()==DiscTransition.Phase.OPEN&&m.style()==DiscMotionStyle.CLASSIC,"need settled plain view");
   int[] jewel=null,paper=null;
   for(var kind:List.of(GATEFOLD,JEWEL,GATEFOLD)){
    prefs.set(DiscSettings.MOTION_STYLE_KEY,kind==JEWEL?"CLEAR_CASE":"GATEFOLD_CASE");
    prefs.set(DiscSettings.PACKAGING_KEY,kind==JEWEL?"GATEFOLD":"JEWEL");
    check(prefs.save(),"host list");
    manager.fire(prefs);
    check(settings.saveAppearance(new DiscSettings.Appearance(DiscSettings.Style.COLORED_VINYL,
        DiscSettings.VinylColor.GREEN,DiscSettings.ReelColor.GOLD,VinylLabelFraming.DEFAULT,true,VinylPattern.Shape.CLOUD)),
        "appearance after list change");
    DiscSettingsTest.flush();
    check(m.style()==DiscMotionStyle.JEWEL_CASE&&value(frame,"casePackaging")==kind,"settled layout "+kind);
    var selected=(JewelCaseRenderer)take.invoke(plugin,value(frame,"casePackaging"),null);
    set(frame,"jewelCase",selected);
    test.prepare(selected);
    int[] pixels=test.frame(selected,2,1f);
    check(selected.packaging==kind,"renderer follows saved choice");
    if(kind==JEWEL)jewel=pixels;
    else if(paper==null)paper=pixels;
    else check(Arrays.equals(paper,pixels),"gatefold material did not return");
   }
   check(!Arrays.equals(paper,jewel),"box selection has no visible effect");
   check(Arrays.equals(defaultPixels,jewel),"default case must match the manually selected transparent case");
   System.out.println("PASS slide on first entry, then default and explicit transparent cases render identical pixels");
   clear.invoke(frame);
   enter.invoke(frame,false);
   check(m.style()==DiscMotionStyle.JEWEL_CASE&&value(frame,"casePackaging")==GATEFOLD,"playback bar entry");
   prefs.set(DiscSettings.MOTION_STYLE_KEY,"CLEAR_CASE");manager.fire(prefs);DiscSettingsTest.flush();
   check(value(frame,"casePackaging")==GATEFOLD,"moving view must stay pinned");
   enter.invoke(frame,true);
   check(value(frame,"casePackaging")==JEWEL,"primary re-entry");
   var show=method(type,"syncVisibility",boolean.class);
   var close=method(type,"closeMotion",long.class,Runnable.class,boolean.class);
   for(var kind:List.of(JEWEL,GATEFOLD)){
    show.invoke(frame,false);
    prefs.set(DiscSettings.MOTION_STYLE_KEY,"JEWEL_CASE");prefs.set(DiscSettings.PACKAGING_KEY,kind.name());
    check(prefs.save(),"host choice "+kind);
    javax.swing.SwingUtilities.invokeAndWait(()->{
     manager.fire(prefs);
     try{
      set(frame,"enteringFromPrimary",true);
      show.invoke(frame,true);
     }catch(Exception e){throw new AssertionError(e);}
    });
    DiscSettingsTest.flush();
    long clock=9_000_000_000L;
    m.ready(clock);m.tick(clock+410_000_000L);
    check(m.style()==DiscMotionStyle.JEWEL_CASE&&m.phase()==DiscTransition.Phase.OPENING
        &&value(frame,"casePackaging")==kind&&Math.abs(m.pose().exposed()-.5f)<.01f,
        "primary cover must open the selected lid "+kind);
    var rendered=(JewelCaseRenderer)take.invoke(plugin,value(frame,"casePackaging"),null);
    set(frame,"jewelCase",rendered);test.prepare(rendered);
    test.frame(rendered,0,m.pose().exposed());
    m.tick(clock+900_000_000L);
    check(m.phase()==DiscTransition.Phase.OPEN&&Arrays.equals(kind==JEWEL?jewel:paper,test.frame(rendered,2,1f)),
        "wrong box on primary entry");
    set(frame,"suppressionApplied",true);
    var painted=(androidx.compose.runtime.MutableState<Object>)value(frame,"passPainter");
    painted.setValue(new Object());
    close.invoke(frame,clock+1_000_000_000L,(Runnable)()->{},true);
    check(m.closing()&&m.style()==DiscMotionStyle.JEWEL_CASE&&value(frame,"returnTiming")!=null,
        "return must use the lid, not slide back");
    m.tick(clock+1_320_000_000L);
    check(m.pose().exposed()>0&&m.pose().exposed()<1,"closing progress "+kind);
    test.frame(rendered,1,1f-m.pose().exposed());
    m.tick(clock+3_000_000_000L);
    check(m.finished(),"closure complete");
    show.invoke(frame,false);
   }
   prefs.set(DiscExposure.KEY,0f);manager.fire(prefs);DiscSettingsTest.flush();
   enter.invoke(frame,true);check(m.style()==DiscMotionStyle.CLASSIC,"zero exposure still hides case");
  }finally{clear.invoke(frame);frames.clear();plugin.stop();}
  System.out.println("PASS native lists -> appearance save -> live plain view -> paper/glass/paper pixels -> playback bar + primary open and return");
 }
 private static void lifecycle()throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var frame=ctor.newInstance(plugin);
  var enter=method(type,"enterMotion",boolean.class);
  var clear=method(type,"clearCase");
  var apply=method(plugin.getClass(),"applyDisplaySettings",DiscSettings.Values.class);
  var warm=method(plugin.getClass(),"prepareCaseRenderer",java.awt.Frame.class);
  var take=method(plugin.getClass(),"takeCaseRenderer",DiscSettings.Packaging.class,java.awt.Frame.class);
  try{
   set(plugin,"running",true);
   apply.invoke(plugin,settings(JEWEL));warm.invoke(plugin,(Object)null);
   var old=(JewelCaseRenderer)value(plugin,"preparedJewelCase");
   check(old!=null&&!old.profiled,"missing window must retain native gradients");
   apply.invoke(plugin,settings(GATEFOLD));
   check(value(plugin,"preparedJewelCase")==null&&((org.jetbrains.skia.Paint)value(old,"paint")).isClosed(),
       "old material still pending");
   warm.invoke(plugin,(Object)null);
   var prepared=(JewelCaseRenderer)value(plugin,"preparedJewelCase");
   enter.invoke(frame,true);
   check(value(frame,"casePackaging")==GATEFOLD&&prepared.packaging==GATEFOLD,"gatefold not captured");
   apply.invoke(plugin,settings(JEWEL));warm.invoke(plugin,(Object)null);
   var current=(JewelCaseRenderer)take.invoke(plugin,value(frame,"casePackaging"),null);
   set(frame,"jewelCase",current);
   check(current.packaging==GATEFOLD,"selection changed before the first draw");
   apply.invoke(plugin,settings(GATEFOLD));apply.invoke(plugin,settings(JEWEL));
   check(current==value(frame,"jewelCase")&&current.packaging==GATEFOLD,"replaced an open case");
   clear.invoke(frame);enter.invoke(frame,false);
   check(value(frame,"casePackaging")==JEWEL,"reopen did not apply choice");
   warm.invoke(plugin,(Object)null);
   var ready=value(plugin,"preparedJewelCase");
   var next=(JewelCaseRenderer)take.invoke(plugin,JEWEL,null);
   set(frame,"jewelCase",next);
   check(next==ready&&next.packaging==JEWEL,"matching warm-up not reused");
   clear.invoke(frame);
   var materials=(Map<?,?>)value(plugin,"caseMaterials");
   check(materials.size()==2,"expected bounded material pool");
   var stock=materials.values().toArray();
   plugin.stop();
   check(materials.isEmpty(),"retained material pool");
   for(var m:stock)check(((org.jetbrains.skia.Image)value(m,"tray")).isClosed(),"retained tray");
  }finally{
   clear.invoke(frame);plugin.stop();
  }
 }
 private void profile(JewelCaseRenderer a,JewelCaseRenderer b,int rounds)throws Exception{
  prepare(a);prepare(b);
  var clock=ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean?bean:null;
  boolean measure=clock!=null&&clock.isThreadAllocatedMemorySupported()&&clock.isThreadAllocatedMemoryEnabled();
  for(int rep=-1;rep<rounds;rep++)for(int scene=0;scene<=5;scene++)for(int i=0;i<21;i++){
   float t=(rep%2==1?20-i:i)/20f;
   for(int order=0;order<2;order++){
    var r=((rep+i+scene+order)&1)==0?a:b;
    surface.getCanvas().clear(background);
    long alloc=measure?clock.getCurrentThreadAllocatedBytes():0;
    long start=System.nanoTime();
    paint(r,scene,t);
    long elapsed=System.nanoTime()-start;
    long bytes=measure?clock.getCurrentThreadAllocatedBytes()-alloc:-1;
    if(rep>=0)System.out.println(r.packaging+","+scene+","+rep+","+i+","+elapsed+","+bytes);
   }
  }
 }
 private static void resourceLifetime()throws Exception{
  // Closing before a scheduled job starts must not recreate stale material.
  for(var kind:List.of(JEWEL,GATEFOLD)){
   var early=new CdPageProbePlugin.MaterialLoad(kind);early.close();early.run();
   check(early.ready.getNow(null)==null,"cancel before decode");
   var late=new CdPageProbePlugin.MaterialLoad(kind);
   java.util.concurrent.CompletableFuture.runAsync(late).get(15,java.util.concurrent.TimeUnit.SECONDS);
   var stale=late.ready.getNow(null);
   var discarded=(org.jetbrains.skia.Image)value(stale,"tray");
   late.close();check(discarded.isClosed(),"release superseded tray");
   var live=new CdPageProbePlugin.MaterialLoad(kind);
   java.util.concurrent.CompletableFuture.runAsync(live).get(15,java.util.concurrent.TimeUnit.SECONDS);
   org.jetbrains.skia.Surface strip;
   org.jetbrains.skia.Image shared,subset=null;
   try(var stock=live.take();var test=new VinylPatternRasterTest(320);var r=new JewelCaseRenderer(stock)){
    check(stock!=null&&stock.packaging==kind,"material owner");
    test.prepare(r);
    test.load(VinylPattern.Shape.RAYS,0x235dcc);
    test.timed(r,VinylPatternRasterTest.Scene.OPEN,1,30,true);
    strip=(org.jetbrains.skia.Surface)value(r,"movingShade");
    check(strip!=null&&!strip.isClosed(),"reserve before first 360 frame");
    test.art.drawCover(test.scope,240,240);
    shared=(org.jetbrains.skia.Image)value(test.art,"drawingImage");
    check(shared!=null&&!shared.isClosed(),"retained immutable cover");
    test.art.drawTrimmedCover(test.scope,80,80,new CoverWhiteBorders.Bounds(0,0,144,144));
    test.art.draw(test.scope,130,130,128);
    for(int i=1;i<=12;i++){
     test.timed(r,VinylPatternRasterTest.Scene.HINGE,i/12f,i*12,true);
     var crop=(org.jetbrains.skia.Image)value(r,"movingSlice");
     if(subset!=null&&subset!=crop)check(subset.isClosed(),"old slice released");
     if(crop!=null){
      check(!crop.isClosed()&&r.stripPixels()==crop.getWidth()*crop.getHeight(),"live shadow slice");
      check(4*r.stripPixels()<=3*r.stripCapacity(),"minimum subset saving");
      subset=crop;
     }
    }
    check(subset!=null,"active strip used in the swing");
    check(shared==value(test.art,"drawingImage"),"cover identity across sleeve, label and crop");
    check(strip==value(r,"movingShade"),"no strip growth in a regular swing");
   }
   check(strip.isClosed()&&shared.isClosed()&&subset.isClosed(),"release strip, subset and artwork at teardown");
  }
  System.out.println("PASS two material preloads, stale/cancelled tasks, cached covers and warm shadow lifetime");
 }
 private static void deferredShadows()throws Exception{
  for(var kind:List.of(JEWEL,GATEFOLD))try(var stock=new JewelCaseMaterial(kind);
      var t=new VinylPatternRasterTest(320);var r=new JewelCaseRenderer(stock)){
   t.prepare(r);t.load(VinylPattern.Shape.MARBLE,0x357fe2);
   var original=t.scope.getDrawContext().getCanvas();
   var view=JewelCaseHinge.assemble(JewelCaseDisc.casePose(HOME,.078f),.078f,0);
   var flag=JewelCaseRenderer.class.getDeclaredField("sliceUnavailable");flag.setAccessible(true);
   flag.setBoolean(r,true);
   t.timedSpread(r,view,null,24,true);
   check(r.stripPixels()==r.stripCapacity()&&r.stripPixels()>0,"full-strip fallback");
   var expected=t.pixels();
   flag.setBoolean(r,false);
   t.timed(r,VinylPatternRasterTest.Scene.HINGE,.3f,12,true);
   try(var recorder=new org.jetbrains.skia.PictureRecorder()){
    try{
     t.scope.getDrawParams().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(
         recorder.beginRecording(0,0,t.surface.getWidth(),t.surface.getHeight(),null)));
     t.timedSpread(r,view,null,24,true);
    }finally{t.scope.getDrawParams().setCanvas(original);}
    try(var pic=recorder.finishRecordingAsPicture()){
     var first=(org.jetbrains.skia.Image)value(r,"movingSlice");
     check(first!=null&&r.stripPixels()<r.stripCapacity(),"no hidden padding on the recorded draw");
     t.timedSpread(r,view,null,52,true);
     check(first==value(r,"movingSlice"),"spin keeps one shadow slice");
     t.timed(r,VinylPatternRasterTest.Scene.HINGE,.48f,74,true);
     check(first.isClosed(),"old Java image closed before deferred replay");
     var canvas=t.surface.getCanvas();
     canvas.clear(t.background);pic.playback(canvas,null);
     check(Arrays.equals(expected,t.pixels()),"deferred shadow matches the original full strip");
    }
   }
  }
  System.out.println("PASS recorded swing after cache replacement, exact fallback pixels, both packages");
 }
 private static void actualHinge()throws Exception{
  try(var test=new CasePackagingTest(630.96f);var stock=new JewelCaseMaterial(JEWEL,true);
      var r=new JewelCaseRenderer(stock,true,true)){
   test.prepare(r);
   for(int bp:new int[]{189,607,786,1971,2149,2800,2990,3137,3316,3838,3839,4495,4674,4795,4898,5050,5071,5072,5077,5081,5082,5327,5402,5688,5867,5077,4898,3137}){
    test.paint(r,7,bp/10000f);
    int flags=r.hingePath();
    check(r.hingeSize()==test.box,"live size");
    check(((flags&CaseHingeTrace.FRONT)!=0)==(bp<5072),"front "+bp);
    check(((flags&CaseHingeTrace.INSIDE)!=0)==(bp>=5082),"inside "+bp);
    check(((flags&CaseHingeTrace.GLASS_CUT)!=0)==(bp<3839),"glass "+bp);
    check(((flags&CaseHingeTrace.TRAY_CUT)!=0)==(bp<4807),"tray "+bp);
    check(((flags&CaseHingeTrace.LIGHT)!=0)==(bp<5072),"reflection "+bp);
    check(r.rimDrawn()==(bp<5072),"mesh "+bp);
    check(r.trayPass().equals(bp<2937?"HIDDEN":"FACE"),"disc "+bp);
   }
  }
  System.out.println("PASS RC59 Skia home pose, full fronts, real tray/undercoat cuts, rim, light, edge, inside and reverse");
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  if(args.length==0){actualHinge();deferredShadows();}
  try(var jewel=new JewelCaseMaterial();var paper=new JewelCaseMaterial(GATEFOLD);
      var a=new JewelCaseRenderer(jewel);var b=new JewelCaseRenderer(paper);
      var test=new CasePackagingTest(args.length==0?263.5f:Float.parseFloat(args[0]))){
   if(args.length==2){test.profile(a,b,Integer.parseInt(args[1]));return;}
   test.verify(a,b);test.variants(b);
   test.openingContinuity(a);test.openingContinuity(b);test.sourceDuringOpening();
  }
  for(var kind:List.of(JEWEL,GATEFOLD))try(var stock=new JewelCaseMaterial(kind)){
   for(float width:new float[]{263.5f,300f})try(var fixture=new CasePackagingTest(width)){
    fixture.verifyPickup(stock);
    fixture.verifyEarly(stock,true);fixture.verifyEarly(stock,false);
   }
  }
  System.out.println("PASS 36 fade comparisons, 16 opaque lift comparisons, 20 exact returns, fractional positioning, CUE, cover, reversal, cancellation and release");
  System.out.println("PASS both packages x two sizes x direct/align, exact preflight, first lift reuse, release and cancellation");
  nativeSelectionToPixels();
  resourceLifetime();
  lifecycle();
  returnObserver();
  System.out.println("PASS clear/gatefold packaging, 78 paired poses, 54 reversals, 45 generated poses, cover, rear, loose disc, setting snapshot and cleanup");
 }
 @Override public void close(){surface.close();face.close();art.close();}
}
