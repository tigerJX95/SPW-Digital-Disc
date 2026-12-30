package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import androidx.compose.ui.geometry.Rect;
import androidx.compose.ui.layout.LayoutCoordinates;
import java.lang.reflect.*;
import java.util.List;
import java.util.concurrent.atomic.*;
import static io.github.tigerjx95.spwcdprobe.ContinuousCoverTest.*;

/** Drive production return/restore state. Only the host's transformed bounds and paint are simulated. */
final class ReturnHoverTest {
 private enum Scene { SETTLED, LATE, MISSING, STUCK, OTHER, NO_PAINT }
 private static final Rect FLAT=new Rect(178,232,608,662);
 private static final Rect PROJECTED=new Rect(170,224,616,670);
 private static Method method(Class<?> type,String name,Class<?>... args)throws Exception{
  var m=type.getDeclaredMethod(name,args);m.setAccessible(true);return m;
 }
 static void run(CdPageProbePlugin plugin)throws Exception{
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructor(CdPageProbePlugin.class);ctor.setAccessible(true);
  var previous=HostCoverBridge.nodes;
  try{
   for(var style:DiscMotionStyle.values())
    for(int hz:new int[]{60,100,144})
     for(var scene:Scene.values())run(ctor.newInstance(plugin),style,hz,scene);
  }finally{HostCoverBridge.nodes=previous;}
  System.out.println("PASS: native hover, stable handback, late projection and bounded failure at 60/100/144 Hz");
 }
 @SuppressWarnings("unchecked")
 private static void run(Object frame,DiscMotionStyle style,int hz,Scene scene)throws Exception{
  var type=frame.getClass();
  String context=style+" "+hz+" "+scene;
  var bounds=new AtomicReference<>(PROJECTED);
  var root=(LayoutCoordinates)Proxy.newProxyInstance(LayoutCoordinates.class.getClassLoader(),
      new Class<?>[]{LayoutCoordinates.class},(p,m,a)->switch(m.getName()){
       case "isAttached" -> true;
       case "localBoundingBoxOf" -> bounds.get();
       default -> throw new AssertionError(m);
      });
  field(type,"nativeRoot").set(frame,root);field(type,"viewportRoot").set(frame,root);
  var viewport=(MutableState<Object>)field(type,"viewport").get(frame);
  var viewCtor=viewport.getValue().getClass().getDeclaredConstructors()[0];viewCtor.setAccessible(true);
  var view=viewCtor.newInstance(1572,956);viewport.setValue(view);
  var origin=field(type,"coverOrigin");
  var slotCtor=origin.getType().getDeclaredConstructors()[0];slotCtor.setAccessible(true);
  origin.set(frame,slotCtor.newInstance(view,PROJECTED,430L*430));
  field(type,"coverHandoff").set(frame,CoverHandoff.from(PROJECTED,630.96f,1));
  var image=new DiscImage();field(type,"ownedCover").set(frame,image);
  var painter=new HostCoverBridge.Decoded(image);field(type,"ownedSource").set(frame,painter);
  var live=scene==Scene.OTHER?new HostCoverBridge.Decoded(new DiscImage()):painter;
  HostCoverBridge.nodes=scene==Scene.MISSING?List.of():List.of(new HostCoverBridge.Image(live,root,430*430));
  var mask=method(type,"setNativeOwnerHidden",boolean.class);
  var allowed=method(type,"nativeHoverAllowed",boolean.class);
  check((boolean)allowed.invoke(frame,true)&&!(boolean)allowed.invoke(frame,false),"initial hover");
  mask.invoke(frame,true);
  field(type,"secondary").setBoolean(frame,true);
  field(type,"nativeLyrics").setBoolean(frame,true);
  check(!(boolean)allowed.invoke(frame,true),"host hover suppressed during ownership");
  var retain=(MutableState<Boolean>)field(type,"retainingReturn").get(frame);
  var adj=(MutableState<CoverHandoff.ReturnAdjustment>)field(type,"returnAdjustment").get(frame);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  var advance=method(type,"advanceMotion",long.class);
  var toggles=new AtomicInteger();
  long t=1_000_000_000L,start=t+1_500_000_000L,step=1_000_000_000L/hz;
  motion.setStyle(style);motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  method(type,"closeMotion",long.class,Runnable.class,boolean.class).invoke(frame,start,(Runnable)toggles::incrementAndGet,true);
  boolean box=style==DiscMotionStyle.JEWEL_CASE;
  var plan=box?SelfDrawLayout.fitJewelCase(1572,956,1):SelfDrawLayout.fit(1572,956,1,true,100);
  long end=-1,hold=-1;
  boolean success=scene==Scene.SETTLED||scene==Scene.LATE||scene==Scene.OTHER&&box;
  for(long ms=0;ms<1_800_000_000L&&retain.getValue();ms+=step){
   if(scene!=Scene.STUCK&&(scene!=Scene.LATE||end>=0&&ms-end>45_000_000L))bounds.set(FLAT);
   advance.invoke(frame,start+ms);
   if(!motion.finished())continue;
   if(end<0)end=ms;
   if(!retain.getValue()){hold=ms-end;break;}
   if(scene==Scene.NO_PAINT)continue;
   Object anchor=method(type,"drawOrigin",view.getClass()).invoke(frame,view);
   Rect r=(Rect)method(anchor.getClass(),"bounds").invoke(anchor);
   var delta=adj.getValue();
   var offset=CoverHandoff.translationAt(CoverHandoff.translationFrom(r,plan),delta,1f);
   float scale=CoverHandoff.fromSlot(r,plan.side(),delta.sideDelta()).scale();
   field(type,"drawnReturn").set(frame,CoverHandoff.ReturnFrame.painted(plan,scale,delta,offset));
   field(type,"appliedCoverTranslation").set(frame,offset);
  }
  check(hold>=0&&toggles.get()==1,context+" must complete and toggle once");
  if(success){
   var painted=(CoverHandoff.ReturnFrame)field(type,"drawnReturn").get(frame);
   check(hold<240_000_000L&&painted.matches(FLAT),context+" live handoff hold="+hold);
   check(field(type,"returnLayoutMatched").getBoolean(frame)==(scene!=Scene.OTHER),context+" painter identity");
  }else{
   long limit=scene==Scene.NO_PAINT?500_000_000L:400_000_000L;
   check(hold>=limit&&hold<limit+step,context+" safety timeout "+hold);
  }
  if(scene==Scene.STUCK||scene==Scene.LATE)check(field(type,"returnSizeRejected").getBoolean(frame),context+" scaled image ignored");
  method(type,"restoreNative").invoke(frame);
  var input=(PrimaryCoverEvents)frame;
  input.primaryPointer(950,720);
  check(!(boolean)allowed.invoke(frame,true),context+" stale hover after restore");
  input.primaryPointer(403,476);
  check((boolean)allowed.invoke(frame,true)&&!(boolean)allowed.invoke(frame,false),context+" real re-entry respects host");
  mask.invoke(frame,true);
  mask.invoke(frame,false);
  check((boolean)allowed.invoke(frame,true),context+" native fallback must stay interactive");
 }
}
