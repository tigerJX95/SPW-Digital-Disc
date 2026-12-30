package io.github.tigerjx95.spwcdprobe;

import androidx.compose.foundation.CanvasKt;
import androidx.compose.foundation.layout.BoxKt;
import androidx.compose.runtime.SnapshotStateKt;
import androidx.compose.ui.Alignment;
import androidx.compose.ui.ImageComposeScene;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.draw.DrawModifierKt;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.drawscope.ContentDrawScope;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.unit.DensityKt;
import io.github.tigerjx95.spwcdprobe.SheetStateBinding.ArtworkStage;
import java.lang.reflect.Proxy;
import kotlin.Unit;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;

/** Host mipmap painter with synthetic inputs, plus an interactive Compose cover subtree. */
@SuppressWarnings("deprecation")
public final class PrimaryArtworkLayerTest extends BookletInputTest {
 private final PrimaryArtworkLayer layer=new PrimaryArtworkLayer();
 private final ThreadLocal<Boolean> rawSource=new ThreadLocal<>();
 private boolean primary(ContentDrawScope node){
  Boolean before=rawSource.get();
  try{return layer.draw(node,rawSource);}
  finally{check(rawSource.get()==before,"painter hook left in bypass");}
 }
 private final ReflectionRenderer mirror=new ReflectionRenderer();
 private final RootRenderer.CoverLayer sleeve=new RootRenderer.CoverLayer();
 private static final int BG=0xff2f1a46;
 private static HostImage sample(int n,boolean red,boolean translucent)throws Exception{
  byte[] bgra=new byte[n*n*4];
  for(int i=0;i<bgra.length;i+=4){
   int x=i/4%n,y=i/4/n;
   int a=translucent?135+120*x/n:255;
   bgra[i]=(byte)((red?18:221)*a/255);
   bgra[i+1]=(byte)((x<n/2?54:105)*a/255+((x+y)/8%2)*10);
   bgra[i+2]=(byte)((red?226:32)*a/255);
   bgra[i+3]=(byte)a;
  }
  var bmp=new Bitmap();
  try{
   var info=new org.jetbrains.skia.ImageInfo(n,n,org.jetbrains.skia.ColorType.BGRA_8888,org.jetbrains.skia.ColorAlphaType.PREMUL);
   check(bmp.installPixels(info,bgra,n*4),"install");
   bmp.setImmutable();
   var constructor=Class.forName(HostCompatibility.current().painter()).getDeclaredConstructor(Bitmap.class);
   constructor.setAccessible(true);
   var painter=(AutoCloseable)constructor.newInstance(bmp);
   try{
    check(HostCoverBridge.imageReady(painter),"missing host shader");
    var diagnostic=CdPageProbePlugin.class.getDeclaredMethod("intrinsicPixels",Object.class);
    diagnostic.setAccessible(true);
    check(diagnostic.invoke(null,painter).equals(n+"x"+n),"intrinsic size");
    return new HostImage(bmp,painter);
   }catch(Throwable t){painter.close();throw t;}
  }catch(Throwable t){bmp.close();throw t;}
 }
 private record HostImage(Bitmap pixels,AutoCloseable painter) implements AutoCloseable {
  void drawCover(DrawScope scope,int width,int height)throws Exception{
   PainterDrawBinding.METHOD.invoke(painter,scope,RootRenderer.pack(width,height),1f,null);
  }
  public void close()throws Exception{try{painter.close();}finally{pixels.close();}}
 }
 private void host(DrawScope scope,HostImage art,int side,boolean tilt){
  var c=scope.getDrawContext().getCanvas();
  sleeve.tilt=tilt?new CoverHover.Tilt(.9f,-.88f):CoverHover.Tilt.FLAT;
  ReflectionRenderer.Content paint=()->{
   c.save();
   try{sleeve.applyTilt(c,side,side);art.drawCover(scope,side,side);}
   finally{c.restore();}
  };
  try{
   paint.draw();
   mirror.draw(scope,side,new ReflectionRenderer.Band(side,0,side*.5f,.15f),side*1.5f,paint);
  }catch(Exception e){throw new AssertionError(e);}
 }
 private static ContentDrawScope content(CanvasDrawScope scope,Runnable draw){
  return (ContentDrawScope)Proxy.newProxyInstance(ContentDrawScope.class.getClassLoader(),
      new Class<?>[]{ContentDrawScope.class},(p,m,a)->{
       if(m.getName().equals("drawContent")){draw.run();return null;}
       return m.invoke(scope,a);
      });
 }
 private void pairs(Surface target)throws Exception{
  var scope=new CanvasDrawScope();
  var params=scope.getDrawParams();
  var cv=target.getCanvas();
  params.setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(cv));
  var size=params.getClass().getMethod("setSize-uvyYCjk",long.class);
  int depth=cv.getSaveCount();
  int[] calls={0};
  var plain=content(scope,()->{
   check(Boolean.TRUE.equals(rawSource.get())==layer.bypassPainter(),"painter routing");
   calls[0]++;
  });
  for(String api:new String[]{"DIRECT3D","ANGLE","SOFTWARE_FAST","VULKAN","METAL"}){
   layer.select(api);int n=calls[0];
   check(!layer.needsModifier()&&!primary(plain)&&calls[0]==n+1,"direct "+api);
  }
  for(String api:new String[]{"HIDDEN","NO_WINDOW","NOT_EDT","NO_LAYER","UNKNOWN","UNAVAILABLE"}){
   layer.select(api);
   check(layer.firstDraw()&&!primary(plain)&&!layer.firstDraw()&&layer.needsModifier(),"pending callback "+api);
  }
  layer.select("OPENGL");check(layer.needsModifier()&&layer.resolveForDraw(null)==null&&layer.bypassPainter(),"GL route");
  for(float side:new float[]{0,-1,Float.NaN,Float.POSITIVE_INFINITY}){
   size.invoke(params,RootRenderer.pack(side,350));
   int n=calls[0];check(!primary(plain)&&calls[0]==n+1,"invalid bounds fallback");
  }
  size.invoke(params,RootRenderer.pack(350,350));
  rawSource.set(true);check(primary(plain),"nested painter bypass");
  rawSource.set(false);
  var error=new IllegalStateException("host draw");
  int start=calls[0];
  try{
   primary(content(scope,()->{calls[0]++;throw error;}));
   throw new AssertionError("swallowed host failure");
  }catch(IllegalStateException ex){check(ex==error,"wrong failure");}
  check(cv.getSaveCount()==depth&&calls[0]==start+1,"failed draw must restore exactly once");
  int pairs=0;
  try(var bmp=new Bitmap()){
   check(bmp.allocN32Pixels(target.getWidth(),target.getHeight(),false),"allocate");
   for(int n:new int[]{418,560,800})for(boolean red:new boolean[]{false,true}){
    for(boolean alpha:new boolean[]{false,true})try(var art=sample(n,red,alpha)){
     for(int side:new int[]{350,477})for(boolean tilt:new boolean[]{false,true}){
      size.invoke(params,RootRenderer.pack(side,side));
      byte[] reference=null;
      for(boolean gl:new boolean[]{false,true}){
       cv.clear(BG);
       cv.save();
       try{
        cv.translate(125,99);
        int before=calls[0];
        var node=content(scope,()->{
         check(Boolean.TRUE.equals(rawSource.get())==gl,"wrong hook state");
         calls[0]++;host(scope,art,side,tilt);
        });
        if(gl)check(primary(node),"missing isolated path");else node.drawContent();
        check(calls[0]==before+1&&cv.getSaveCount()==depth+1,"one host draw, balanced layer");
       }finally{cv.restore();}
       check(target.readPixels(bmp,0,0),"readback");
       int color=bmp.getColor(125+side/2,99+side/2);
       check(color!=BG&&((color>>16&255)>(color&255))==red,"stale sleeve");
       check(bmp.getColor(125+side/2,99+side+22)!=BG,"missing mirror");
       byte[] pixels=bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0);
       check(pixels!=null,"pixels");
       if(!gl)reference=pixels;
       else for(int i=0;i<pixels.length;i++){
        if(Math.abs((reference[i]&255)-(pixels[i]&255))>3)
         throw new AssertionError("changed pixel "+i/4+" source "+n+" slot "+side+" hover "+tilt);
       }
      }
      pairs++;
     }
    }
   }
  }
  layer.reset();
  check(layer.backend()==null&&!layer.needsModifier()&&!primary(plain),"stale backend");
  System.out.println("PASS "+pairs+" paired primary frames, content, size, tilt, reflection, routing and restore");
 }

 private void resume(Surface target)throws Exception{
  var scope=new CanvasDrawScope();
  var params=scope.getDrawParams();
  var cv=target.getCanvas();
  params.setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(cv));
  var size=params.getClass().getMethod("setSize-uvyYCjk",long.class);
  int depth=cv.getSaveCount(),frames=0;
  var window=new PrimaryResumeTest.Window();
  var primary=new PrimaryArtworkLayer(window);
  try(var red=sample(500,true,false);var blue=sample(627,false,false);var pixels=new Bitmap()){
   check(pixels.allocN32Pixels(target.getWidth(),target.getHeight(),false),"allocate resume pixels");
   for(boolean change:new boolean[]{false,true})for(int hidden:new int[]{1,5,20})
    for(boolean recompose:new boolean[]{false,true})for(boolean late:new boolean[]{false,true}){
     // The hook may already have a Boolean from an outer native painter.
     if(hidden==1)rawSource.remove();else rawSource.set(hidden==5);
     Boolean before=rawSource.get();
     primary.reset();window.api="HIDDEN";primary.prepare(ArtworkStage.SETTLED,null);
     for(int i=0;i<hidden+(late?1:0);i++){
      if(i==hidden)window.api="NO_LAYER";
      if(recompose)primary.prepare(ArtworkStage.SETTLED,null);
      check(primary.needsModifier(),"no pending callback");
      primary.resolveForDraw(null);
      size.invoke(params,RootRenderer.pack(350,350));
      check(!primary.draw(content(scope,()->host(scope,red,350,false)),rawSource),"unresolved GL isolation");
     }
     window.api="OPENGL";
     if(recompose)primary.prepare(ArtworkStage.SETTLED,null);
     size.invoke(params,RootRenderer.pack(402,402));
     cv.clear(BG);
     check(primary.needsModifier()&&primary.resolveForDraw(null)!=null,"first visible lookup");
     int[] draws={0};
     check(primary.draw(content(scope,()->{
      check(Boolean.TRUE.equals(rawSource.get()),"primary hook during resume");
      draws[0]++;host(scope,change?blue:red,402,false);
     }),rawSource),"first visible isolation");
     check(draws[0]==1&&cv.getSaveCount()==depth&&rawSource.get()==before,"state leak on restore");
     check(target.readPixels(pixels,0,0),"resume readback");
     int front=pixels.getColor(201,201);
     check(front!=BG&&((front&255)>(front>>16&255))==change,"lost or stale artwork after restore");
     check(pixels.getColor(201,449)!=BG,"missing mirror after restore");
     frames++;
    }
  }
  rawSource.remove();
  System.out.println("PASS "+frames+" first visible frames with simulated visibility, current artwork and reflection");
 }

 private void expand(Surface target)throws Exception{
  var scope=new CanvasDrawScope();
  var params=scope.getDrawParams();
  var cv=target.getCanvas();
  params.setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(cv));
  var size=params.getClass().getMethod("setSize-uvyYCjk",long.class);
  var sheet=new HostBindingsTest.RenamedSheet();
  var binding=SheetStateBinding.resolve(sheet.getClass());
  int depth=cv.getSaveCount(),frames=0;
  for(int n:new int[]{627,800}){
   boolean red=n==627;
   try(var art=sample(n,red,false);var pixels=new Bitmap()){
    check(pixels.allocN32Pixels(target.getWidth(),target.getHeight(),false),"allocate expansion readback");
    sheet.expanded=true;sheet.settled=false;
    check(layer.prepare(binding.artworkStage(sheet),null)&&layer.needsModifier()&&layer.firstDraw(),"first moving frame, unresolved window");
    layer.select("OPENGL"); // Simulate the existing window lookup succeeding at first draw.
    for(int i=0;i<=16;i++){
     sheet.settled=i>=15;
     check(layer.prepare(binding.artworkStage(sheet),null)==(i==15),"one boundary at rest");
     check(layer.needsModifier()&&layer.firstDraw()==(i==0||i==15),"continuous cover during travel");
     check(binding.visible(sheet)==sheet.settled,"entry eligibility unchanged");
     int side=64+Math.round(400*Math.min(i,15)/15f);
     size.invoke(params,RootRenderer.pack(side,side));cv.clear(BG);
     int[] calls={0};
     check(primary(content(scope,()->{
      check(Boolean.TRUE.equals(rawSource.get()),"protect native image during expansion");
      calls[0]++;host(scope,art,side,false);
     })),"missing expansion layer");
     check(calls[0]==1&&cv.getSaveCount()==depth,"single host pass with balanced layers");
     check(target.readPixels(pixels,0,0),"readback");
     int color=pixels.getColor(side/2,side/2);
     check(color!=BG&&((color>>16&255)>(color&255))==red,"missing or stale front at "+i);
     check(pixels.getColor(side/2,side+side/8)!=BG,"missing reflection at "+i);
     frames++;
    }
   }
   sheet.expanded=sheet.settled=false;
   layer.prepare(binding.artworkStage(sheet),null);
   check(layer.backend()==null&&!layer.needsModifier(),"no retained layer on collapsed bar");
  }
  layer.prepare(ArtworkStage.MOVING,null);layer.select("OPENGL");
  layer.prepare(ArtworkStage.HIDDEN,null);
  check(!layer.needsModifier()&&!layer.firstDraw(),"cancel before first frame");
  layer.prepare(ArtworkStage.MOVING,null);layer.select("DIRECT3D");
  check(!layer.needsModifier()&&layer.prepare(ArtworkStage.SETTLED,null)&&!layer.needsModifier(),"direct path remains direct");
  layer.reset();
  System.out.println("PASS "+frames+" expansion frames across two songs, sleeve and mirror, cancellation and collapse");
 }
 private void reuseSettledSheet()throws Exception{
  var current=SnapshotStateKt.mutableStateOf(false,SnapshotStateKt.structuralEqualityPolicy());
  var window=new PrimaryResumeTest.Window();
  var primary=new PrimaryArtworkLayer(window);
  int[] compositions={0},protectedDraws={0};
  try(var blue=sample(500,false,false);var red=sample(500,true,false)){
   scene=new ImageComposeScene(700,680,DensityKt.Density(1,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
    BoxKt.Box(Modifier.Companion,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
     try{
      compositions[0]++;
      primary.prepare(ArtworkStage.SETTLED,null);
      var modifier=CanvasWidget.modifier(new SelfDrawLayout(65,50,350,350,350,true),1,()->Unit.INSTANCE);
      if(primary.needsModifier())modifier=DrawModifierKt.drawWithContent(modifier,s->{
       if(!primary.needsModifier())s.drawContent();
       else{
        primary.resolveForDraw(null);
        boolean isolated=primary.draw(s,rawSource);
        check(isolated=="OPENGL".equals(window.api),"visible draw missed isolation");
        if(isolated)protectedDraws[0]++;
       }
       return Unit.INSTANCE;
      });
      CanvasKt.Canvas(modifier,s->{
       check(Boolean.TRUE.equals(rawSource.get())=="OPENGL".equals(window.api),"shared painter on restore");
       host(s,current.getValue()?red:blue,350,false);
       return Unit.INSTANCE;
      },cc,0);
     }catch(Exception e){throw new AssertionError(e);}
     return Unit.INSTANCE;
    },c,0,0);
    return Unit.INSTANCE;
   });
   try{
    paint();paint();
    int before=compositions[0];
    check(before>0&&!primary.firstDraw()&&window.scans==0,"missing initial hidden draw");
    window.api="OPENGL";
    current.setValue(true);verify(true);
    check(protectedDraws[0]==1&&compositions[0]==before,"restore required another composition");
    current.setValue(false);verify(false);
    check(window.scans==1&&rawSource.get()==null,"stable route after restore");
   }finally{scene.close();}
  }
  System.out.println("PASS Compose retained settled sheet, updated artwork and mirror on first resumed draw");
 }
 // A nested Image layer may be replayed without calling its painter, even if
 // the parent draws again. Fault injection: only the inner picture is empty
 // while the simulated native surface is unavailable. The mirror stays valid.
 private void windowReplay(boolean watchChild,boolean focus)throws Exception{
  var info=new androidx.compose.ui.platform.WindowInfoImpl();
  info.setWindowFocused(false);
  var messages=new java.util.ArrayList<String>();
  var router=new PrimaryWindowWatch(messages::add);
  var watch=router.bind(null,info,false);
  var backend=new PrimaryResumeTest.Window();
  var primary=new PrimaryArtworkLayer(backend);
  primary.prepare(ArtworkStage.SETTLED,null);
  var rootObservation=SnapshotStateKt.mutableStateOf(false,SnapshotStateKt.structuralEqualityPolicy());
  var imagePulse=SnapshotStateKt.mutableStateOf(false,SnapshotStateKt.structuralEqualityPolicy());
  boolean[] hasSurface={false};
  int[] root={0},child={0},sibling={0};
  try(var art=sample(500,true,false)){
   scene=new ImageComposeScene(700,680,DensityKt.Density(1,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
    BoxKt.Box(Modifier.Companion,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
     Modifier m=CanvasWidget.position(65,50,350,350,1);
     m=DrawModifierKt.drawWithContent(m,s->{
      root[0]++;rootObservation.getValue();
      primary.resolveForDraw(null);
      if(watchChild)watch.draw(primary,s,rawSource);else primary.draw(s,rawSource);
      try{mirror.draw(s,350,new ReflectionRenderer.Band(350,0,175,.15f),525,()->art.drawCover(s,350,350));}
      catch(Exception ex){throw new AssertionError(ex);}
      return Unit.INSTANCE;
     });
     m=androidx.compose.ui.graphics.GraphicsLayerModifierKt.graphicsLayer(m,l->{l.setClip(true);return Unit.INSTANCE;});
     CanvasKt.Canvas(m,s->{
      child[0]++;imagePulse.getValue();
      if(watchChild)router.observe(art.painter(),s,Boolean.TRUE.equals(rawSource.get()));
      if(hasSurface[0])try{art.drawCover(s,350,350);}catch(Exception ex){throw new AssertionError(ex);}
      return Unit.INSTANCE;
     },cc,0);
     // Same native painter on a separate layer outside the primary subtree.
     CanvasKt.Canvas(CanvasWidget.surface(new SelfDrawLayout(530,60,50,50,50,true),1,l->Unit.INSTANCE),s->{
      sibling[0]++;check(!router.observe(art.painter(),s,false),"sibling matched");
      return Unit.INSTANCE;
     },cc,0);
     return Unit.INSTANCE;
    },c,0,0);
    return Unit.INSTANCE;
   });
   try{
    paint();paint();
    int firstSibling=sibling[0];
    for(int cycle=0;cycle<12;cycle++){
     for(boolean up:new boolean[]{true,false}){
      int last=child[0],parent=root[0];
      hasSurface[0]=up;backend.api=up?"OPENGL":"HIDDEN";
      // Alternate the notification order. A child can update before its parent.
      if(cycle%2==0)rootObservation.setValue(up);
      if(focus)info.setWindowFocused(up);else watch.visibility(up);
      if(cycle%2!=0)rootObservation.setValue(up);
      time+=17;
      try(var image=scene.render(time*1_000_000L);var bitmap=Bitmap.Companion.makeFromImage(image)){
       check(root[0]>parent,"outer layer must run in both groups");
       check(child[0]==last+(watchChild?1:0),"unexpected child recordings "+child[0]+" at "+cycle+" "+messages);
       check((bitmap.getColor(240,225)>>>24)>0==(up&&watchChild),"wrong restored picture "+cycle);
       check((bitmap.getColor(240,415)>>>24)>0,"lost mirror");
       check(rawSource.get()==null,"bypass leaked after nested draw");
      }
      int stable=child[0];paint();check(child[0]==stable,"extra stable draw");
      check(sibling[0]==firstSibling,"thumbnail sharing painter invalidated");
     }
    }
    if(watchChild){
     // Force the host test image alone to change while the parent is stable.
     // The actual plugin does not schedule this update.
     int rootBefore=root[0],imageBefore=child[0];imagePulse.setValue(true);paint();
     check(root[0]==rootBefore&&child[0]==imageBefore+1,"expected independent image update");
     check(messages.stream().anyMatch(x->x.contains("independent=false")),"no nested image draw");
     check(messages.stream().anyMatch(x->x.contains("independent=true")),"no independent painter draw");
     hasSurface[0]=true;
     if(focus)info.setWindowFocused(true);else watch.visibility(true);
     verify(true);
     check(child[0]==imageBefore+2,"child lost subscription on independent recording");
    }
    // Leave the test node mounted after the page closes. Its last snapshot
    // read can deliver one final notification on a real focus change. Verify
    // that this cannot subscribe it again or report a primary painter.
    boolean hadFocus=info.isWindowFocused();
    int last=child[0],logged=messages.size();
    watch.close();info.setWindowFocused(!hadFocus);watch.visibility(false);paint();
    int detached=child[0];
    for(int i=0;i<6;i++){info.setWindowFocused(i%2==0?hadFocus:!hadFocus);paint();}
    check(child[0]==detached&&detached<=last+1&&messages.size()==logged,"obsolete observer retained");
   }finally{scene.close();router.clear();}
  }
  System.out.println("PASS nested Compose 12 restores, synthetic hidden picture, child="+watchChild+" focus="+focus+" rootDraws="+root[0]+" imageDraws="+child[0]+" sibling="+sibling[0]);
 }
 private void compose()throws Exception{
  var red=SnapshotStateKt.mutableStateOf(false,SnapshotStateKt.structuralEqualityPolicy());
  var hover=SnapshotStateKt.mutableStateOf(false,SnapshotStateKt.structuralEqualityPolicy());
  var shown=SnapshotStateKt.mutableStateOf(true,SnapshotStateKt.structuralEqualityPolicy());
  layer.select("OPENGL");
  try(var blueArt=sample(560,false,false);var redArt=sample(418,true,false)){
   scene=new ImageComposeScene(700,680,DensityKt.Density(1,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
    BoxKt.Box(Modifier.Companion,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
     if(shown.getValue())try{
      var plan=new SelfDrawLayout(65,50,350,350,350,true);
      var modifier=CanvasWidget.modifier(plan,1,()->{taps++;return Unit.INSTANCE;});
      modifier=CanvasWidget.hover(modifier,p->hover.setValue(true),()->hover.setValue(true),()->hover.setValue(false));
      modifier=DrawModifierKt.drawWithContent(modifier,s->{check(primary(s),"Compose isolation");return Unit.INSTANCE;});
      CanvasKt.Canvas(modifier,s->{host(s,red.getValue()?redArt:blueArt,350,hover.getValue());return Unit.INSTANCE;},cc,0);
     }catch(Exception e){throw new AssertionError(e);}
     return Unit.INSTANCE;
    },c,0,0);
    return Unit.INSTANCE;
   });
   try{
    paint();paint();
    for(boolean next:new boolean[]{false,true,false,true}){
     red.setValue(next);
     for(boolean inside:new boolean[]{true,false}){
      send("Move",inside?210:560,180,false,0);
      check(hover.getValue()==inside,"mouse transition expected="+inside+" red="+next+" taps="+taps);
      verify(next);
     }
     click(240,190);
     shown.setValue(false);paint();paint();
     layer.reset();layer.select("OPENGL");
     shown.setValue(true);paint();verify(next);
    }
    check(taps==4,"click routing "+taps);
   }finally{scene.close();}
  }
  System.out.println("PASS desktop Compose primary cover changes, hover, clicks and return");
 }
 private void verify(boolean red){
  time+=17;
  try(var image=scene.render(time*1_000_000L);var b=Bitmap.Companion.makeFromImage(image)){
   int pixel=b.getColor(240,225);
   check((pixel>>>24)==255&&((pixel>>16&255)>(pixel&255))==red,"wrong active cover");
   check((b.getColor(240,415)>>>24)>0,"Compose reflection");
  }
 }
 static void run(Surface target)throws Exception{
  var test=new PrimaryArtworkLayerTest();
  test.pairs(target);test.expand(target);test.resume(target);
 }
 public static void main(String...args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var surface=Surface.Companion.makeRasterN32Premul(900,900)){run(surface);}
  new PrimaryArtworkLayerTest().reuseSettledSheet();
  for(boolean child:new boolean[]{false,true})for(boolean focus:new boolean[]{false,true})
   new PrimaryArtworkLayerTest().windowReplay(child,focus);
  new PrimaryArtworkLayerTest().compose();
 }
}
