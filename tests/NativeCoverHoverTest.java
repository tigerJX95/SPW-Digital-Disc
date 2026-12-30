package io.github.tigerjx95.spwcdprobe;

import androidx.compose.foundation.layout.BoxKt;
import androidx.compose.foundation.layout.SizeKt;
import androidx.compose.runtime.*;
import androidx.compose.ui.Alignment;
import androidx.compose.ui.ImageComposeScene;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.draw.DrawModifierKt;
import androidx.compose.ui.geometry.Rect;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.layout.*;
import androidx.compose.ui.unit.*;
import com.xuncorp.spw.workshop.api.*;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import org.jetbrains.skia.Bitmap;

/**
 * Exercise the supplied host's Cover composable, hover tween, projection,
 * tint and mipmap painter with synthetic pixels. No player process or music
 * library is needed. Private implementation lookup is confined to this test.
 */
@SuppressWarnings("deprecation")
public final class NativeCoverHoverTest extends BookletInputTest {
 private static final int COLOR=0xffe4a084;
 private final MutableState<Boolean> covered=SnapshotStateKt.mutableStateOf(false,SnapshotStateKt.structuralEqualityPolicy());
 private LayoutCoordinates root;
 private record Sample(Rect bounds,int center,int corner){}

 private Sample sample(boolean settle){
  if(settle)for(int i=0;i<36;i++){time+=20;paint();}
  time+=17;
  try(var image=scene.render(time*1_000_000L);var b=Bitmap.Companion.makeFromImage(image)){
   var images=HostCoverBridge.images(root);
   check(images.size()==1&&images.get(0).area()==430L*430,"expected one unchanged layout slot");
   var bounds=root.localBoundingBoxOf(images.get(0).coordinates(),false);
   return new Sample(bounds,b.getColor(395,447),b.getColor(600,648));
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var host=HostClassDiscovery.current();
  var candidates=Arrays.stream(Class.forName(host.owner()).getDeclaredMethods()).filter(m->{
   var p=m.getParameterTypes();
   return java.lang.reflect.Modifier.isStatic(m.getModifiers())&&m.getReturnType()==void.class
       &&p.length==9&&p[0]==Object.class&&p[1].isInterface()&&p[2]==Function0.class&&p[3]==Function0.class
       &&p[4]==Modifier.class&&p[5]==boolean.class&&p[6]==Composer.class&&p[7]==int.class&&p[8]==int.class;
  }).toList();
  check(candidates.size()==1,"recheck the native Cover signature in this host");
  var cover=candidates.getFirst();cover.setAccessible(true);
  var ctor=Class.forName(host.painter()).getDeclaredConstructor(Bitmap.class);ctor.setAccessible(true);
  try(var bitmap=new Bitmap()){
   check(bitmap.allocN32Pixels(430,430,false),"test bitmap");
   bitmap.erase(COLOR);
   try(var painter=(AutoCloseable)ctor.newInstance(bitmap)){
    new NativeCoverHoverTest().exercise(cover,painter);
   }
  }
 }
 private void exercise(Method cover,Object painter)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.MS));
  var fc=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=fc.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var frame=ctor.newInstance(plugin);
  var hidden=fc.getDeclaredMethod("setNativeOwnerHidden",boolean.class);hidden.setAccessible(true);
  var hover=fc.getDeclaredMethod("nativeHoverAllowed",boolean.class);hover.setAccessible(true);
  var provider=cover.getParameterTypes()[1];
  var src=Proxy.newProxyInstance(provider.getClassLoader(),new Class<?>[]{provider},(p,m,a)->switch(m.getName()){
   case "equals" -> p==a[0];
   case "hashCode" -> System.identityHashCode(p);
   case "toString" -> "synthetic cover";
   default -> painter;
  });
  Function0<Float> alpha=()->1f;
  Object px=call(Dp.class,"box",12f);
  Function0<Object> radius=()->px;
  scene=new ImageComposeScene(820,760,DensityKt.Density(1,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
   var parent=OnGloballyPositionedModifierKt.onGloballyPositioned(SizeKt.fillMaxSize(Modifier.Companion,1f),
       r->{root=r;return Unit.INSTANCE;});
   parent=DrawModifierKt.drawWithContent(parent,d->{if(!covered.getValue())d.drawContent();return Unit.INSTANCE;});
   BoxKt.Box(parent,Alignment.Companion.getTopStart(),false,(box,composer,fl)->{
    try{
     cover.invoke(null,"test",src,alpha,radius,CanvasWidget.position(178,232,430,430,1),
         hover.invoke(frame,true),composer,0,0);
    }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    return Unit.INSTANCE;
   },c,0,0);
   return Unit.INSTANCE;
  });
  try{
   var initial=sample(true);
   check(initial.center()==COLOR&&initial.corner()==COLOR,"visible original artwork");
   send("Move",5,5,false,0);send("Move",530,602,false,0);send("Move",576,627,false,0);
   var tilted=sample(true);
   check(!CoverHandoff.atLayoutSize(tilted.bounds(),430L*430)&&tilted.center()!=initial.center(),
       "control must reproduce native projection and tint");
   // The overlay took the hit path before Exit. Merely skipping the draw
   // must reproduce a stale projection, even after the host animation ends.
   covered.setValue(true);
   var stale=sample(true);
   check(stale.center()==0&&stale.bounds().equals(tilted.bounds()),"masked host retained hover");
   hidden.invoke(frame,true);
   var corrected=sample(true);
   check(corrected.center()==0&&corrected.bounds().equals(initial.bounds()),"corrected before reveal");
   covered.setValue(false);
   var first=sample(false);
   check(initial.equals(first),"first visible position, center and lower-right pixel must match: "+first);
   System.out.println("PASS real native cover on the first restored draw, hover="+tilted.bounds()+" restored="+first.bounds());
  }finally{scene.close();}
 }
}
