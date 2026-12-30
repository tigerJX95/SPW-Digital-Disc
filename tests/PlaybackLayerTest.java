package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.Composer;
import androidx.compose.runtime.MutableState;
import androidx.compose.foundation.ImageKt;
import androidx.compose.ui.layout.LayoutCoordinates;
import androidx.compose.ui.layout.OnGloballyPositionedModifierKt;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import org.jetbrains.skia.Surface;
import androidx.compose.runtime.SnapshotStateKt;
import androidx.compose.ui.ImageComposeScene;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.painter.Painter;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.unit.DensityKt;
import java.lang.reflect.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;
import kotlin.Unit;
import org.jetbrains.skia.Bitmap;

/** Exercise the actual desktop playback factory, including its Compose layer and disposal. */
@SuppressWarnings("deprecation")
public final class PlaybackLayerTest {
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 static Bitmap bitmap(int w,int h,int color){
  var b=new Bitmap();
  check(b.allocN32Pixels(w,h,false),"allocate");b.erase(color);b.setImmutable();return b;
 }
 static void pixels(DiscImage copy,int color,int w,int h)throws Exception{
  try(var image=copy.snapshot();var b=Bitmap.Companion.makeFromImage(image)){
   check(b.getWidth()==w&&b.getHeight()==h,"wrong capture dimensions "+b.getWidth()+"x"+b.getHeight());
   check(b.getColor(w/2,h/2)==color,"wrong artwork "+Integer.toHexString(b.getColor(w/2,h/2)));
  }
 }
 static void render(ImageComposeScene scene,long t){
  try(var image=scene.render(t*1_000_000L)){check(image!=null,"scene output");}
 }
 static Field field(Object frame,String name)throws Exception{
  var f=frame.getClass().getDeclaredField(name);f.setAccessible(true);return f;
 }
 static Method method(Object frame,String name,Class<?>... params)throws Exception{
  var m=frame.getClass().getDeclaredMethod(name,params);m.setAccessible(true);return m;
 }
 @SuppressWarnings("unchecked")
 static void entry(LayoutCoordinates root,Painter painter,DiscMotionStyle style,int expected)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.21.0",Channel.Steam));
  var ctor=Class.forName(CdPageProbePlugin.class.getName()+"$Frame").getDeclaredConstructors()[0];
  ctor.setAccessible(true);Object frame=ctor.newInstance(plugin);
  field(frame,"nativeRoot").set(frame,root);
  field(frame,"observedSong").set(frame,"A");
  field(frame,"secondary").setBoolean(frame,true);
  var motion=(DiscTransition)field(frame,"motion").get(frame);
  motion.setStyle(style);motion.enter();
  check(motion.phase()==DiscTransition.Phase.WAITING,"entry must wait for paint");
  var source=method(frame,"source").invoke(frame);
  check(source==painter,"live selection must find the Alpha outer painter");
  var selected=method(frame,"resolvePresentation",Object.class).invoke(frame,source);
  check(selected==painter,"the live node must remain the draw-hook key");
  var ready=method(frame,"entryPainted",Object.class);
  check(!(Boolean)ready.invoke(frame,selected),"premature acknowledgement");
  ((MutableState<Boolean>)field(frame,"ready").get(frame)).setValue(true);
  ((MutableState<Object>)field(frame,"passPainter").get(frame)).setValue(selected);
  field(frame,"suppressionApplied").setBoolean(frame,true);
  var draw=(CdPageProbePlugin.DrawCover)method(frame,"drawCover",String.class,String.class,float.class).invoke(frame,"A","A",0f);
  check(draw!=null&&draw.cover()!=null&&!draw.outgoing(),"missing live sleeve");
  try(var target=Surface.Companion.makeRasterN32Premul(360,240)){
   var scope=new CanvasDrawScope();
   var p=scope.getDrawParams();p.setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(target.getCanvas()));
   p.getClass().getMethod("setSize-uvyYCjk",long.class).invoke(p,RootRenderer.pack(360,240));
   draw.cover().drawCover(scope,360,240);
   try(var image=target.makeImageSnapshot();var copy=Bitmap.Companion.makeFromImage(image)){
    check(copy.getColor(180,120)==expected,"first sleeve paint lacks cover");
   }
   // Simulate only the plugin Canvas callback's acknowledgement after a real draw.
   field(frame,"lastPainted").set(frame,selected);
   field(frame,"drawnEntryPose").set(frame,((MutableState<?>)field(frame,"pose").get(frame)).getValue());
   check((Boolean)ready.invoke(frame,selected),"paint did not release the wait");
   motion.ready(1_000_000_000L);motion.tick(1_500_000_000L);
   check(motion.pose().exposed()>0,"disc never started");
   System.out.println("PASS "+style+" real node, snapshot, first paint, simulated acknowledgement -> "+motion.phase());
  }finally{method(frame,"clearCover").invoke(frame);}
 }
 public static void main(String[] args)throws Exception{
  if(HostCompatibility.current().layer()==null){
   System.out.println("SKIP layered playback factory unavailable in 1.20.0");return;
  }
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var layer=HostCompatibility.current().layer();
  var factory=Class.forName(layer.recorder().name());
  var bind=HostBindings.uniqueStatic(factory,Painter.class,Bitmap.class,Composer.class);
  var current=new AtomicReference<Painter>();
  var root=new AtomicReference<LayoutCoordinates>();
  var cache=new CoverSnapshots();
  int a=0xffc4381f,b=0xff2a6bd8;
  try(var red=bitmap(360,240,a);var blue=bitmap(360,240,b);
      var clear=bitmap(1,1,0);var large=bitmap(4096,1024,0x80ff0000)){
   var state=SnapshotStateKt.mutableStateOf(red,SnapshotStateKt.referentialEqualityPolicy());
   var scene=new ImageComposeScene(520,360,DensityKt.Density(1,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
    try{current.set((Painter)bind.invoke(null,state.getValue(),c));}
    catch(ReflectiveOperationException error){throw new AssertionError(error);}
    var modifier=OnGloballyPositionedModifierKt.onGloballyPositioned(androidx.compose.ui.Modifier.Companion,coords->{
     root.set(coords);return Unit.INSTANCE;
    });
    ImageKt.Image(current.get(),null,modifier,null,null,0f,null,c,48|Painter.$stable,120);
    return Unit.INSTANCE;
   });
   try{
    render(scene,10);
    var first=current.get();
    check(first!=null&&first.getClass().getName().equals(layer.painter().name()),"unexpected playback factory");
    System.out.println("real playback painter="+first.getClass().getName()+" decoded="+HostCoverBridge.imageReady(first));
    check(HostCoverBridge.imageReady(first),"real recorded cover ineligible, source would remain WAITING");
    check(HostCoverBridge.images(root.get()).stream().anyMatch(x->x.painter()==first),"outer painter missing from real image node");
    check(HostCoverBridge.anyPainter(root.get(),first,LayoutCoordinates::isAttached),"draw hook identity");
    for(var style:DiscMotionStyle.values())entry(root.get(),first,style,a);
    var one=HostCoverBridge.capture(first,cache,"A");
    try(var owned=one.image()){
     check(!one.reused(),"no stale cache entry"); pixels(owned,a,360,240);
     var again=HostCoverBridge.capture(first,cache,"A");
     try(var copy=again.image()){check(again.reused(),"live layer reuse");pixels(copy,a,360,240);}
     state.setValue(blue);render(scene,110);render(scene,160);
     var second=current.get();
     check(second!=first&&HostCoverBridge.imageReady(second),"same-size replacement must publish a new live source");
     var two=HostCoverBridge.capture(second,cache,"A");
     try(var copy=two.image()){check(!two.reused(),"same-size replacement reused old layer pixels");pixels(copy,b,360,240);}
     try(var copy=HostCoverBridge.capture(second,cache,"B").image()){pixels(copy,b,360,240);}
     state.setValue(clear);render(scene,210);render(scene,260);
     check(!HostCoverBridge.imageReady(current.get()),"1x1 clear recording mistaken for a cover");
     state.setValue(large);render(scene,310);render(scene,360);
     try(var copy=HostCoverBridge.capture(current.get(),cache,"C").image()){
      pixels(copy,0x80ff0000,2048,512);
      check(!copy.opaqueCover(),"translucent layer lost alpha");
     }
     pixels(owned,a,360,240);
    }
   }finally{scene.close();cache.clear();}
   check(!HostCoverBridge.imageReady(current.get()),"disposed layer accepted");
  }
  System.out.println("PASS actual Alpha playback factory, pixels, same-size replacement, 1x1 clear, 4096px alpha, cache, independent ownership and disposal");
 }
}
