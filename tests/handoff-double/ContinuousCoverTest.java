package io.github.tigerjx95.spwcdprobe;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.Sheet;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import androidx.compose.runtime.MutableState;
import androidx.compose.ui.geometry.Rect;
import androidx.compose.ui.layout.LayoutCoordinates;
import com.xuncorp.spw.workshop.api.*;
import com.xuncorp.voxzen.ui.component.PlayerSheetState;
/** Runs the real production Frame against only native pixels/visibility doubles. */
public class ContinuousCoverTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static Field field(Class<?> c,String name)throws Exception{var f=c.getDeclaredField(name);f.setAccessible(true);return f;}
 @SuppressWarnings("unchecked") public static void main(String[] args)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.1.0-test2",".","1.19.0",Channel.MS));
  // The first sequence checks the full-size, stationary slide before switching to case tests.
  var settings=(MutableState<DiscSettings.Values>)field(CdPageProbePlugin.class,"displaySettings").get(plugin);
  var d=settings.getValue();
  settings.setValue(new DiscSettings.Values(d.amount(),d.front(),d.rotate(),d.appearance(),d.motionSpeed(),
      d.rotationSpeed(),d.lookupOrder(),d.trimCover(),d.albumStyles(),d.albumFramings(),
      DiscMotionStyle.CLASSIC,d.packaging()));
  ((MutableState<Boolean>)field(CdPageProbePlugin.class,"enabled").get(plugin)).setValue(true);
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
  if(args.length>0){
   switch(args[0]){
    case "rotation" -> unavailableRotation(plugin,ctor.newInstance(plugin));
    case "return" -> unavailableReturn(plugin,ctor.newInstance(plugin));
    default -> throw new IllegalArgumentException("Unknown case: "+args[0]);
   }
   return;
  }
  PrimaryEntryTest.main(new String[0]);
  playbackBarAndReturn(ctor.newInstance(plugin));
  Object frame=ctor.newInstance(plugin);
  field(type,"secondary").setBoolean(frame,true);field(type,"sheet").set(frame,new PlayerSheetState());
  ((MutableState<Boolean>)field(type,"ready").get(frame)).setValue(true);
  LayoutCoordinates root=(LayoutCoordinates)Proxy.newProxyInstance(LayoutCoordinates.class.getClassLoader(),new Class[]{LayoutCoordinates.class},(p,m,a)->{
   if(m.getName().equals("isAttached"))return true;throw new AssertionError(m);
  });
  field(type,"nativeRoot").set(frame,root);
  var observe=type.getDeclaredMethod("observe",String.class,DiscSettings.AlbumKey.class);observe.setAccessible(true);
  var resolve=type.getDeclaredMethod("resolveCover",Object.class);resolve.setAccessible(true);
  var drawCover=type.getDeclaredMethod("drawCover",String.class,String.class,float.class);drawCover.setAccessible(true);
  var source=type.getDeclaredMethod("source");source.setAccessible(true);
  var suppress=type.getDeclaredMethod("suppress");suppress.setAccessible(true);
  var restore=type.getDeclaredMethod("restoreNative");restore.setAccessible(true);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  var originField=field(type,"coverOrigin");
  var originConstructor=originField.getType().getDeclaredConstructors()[0];originConstructor.setAccessible(true);
  var viewport=((MutableState<?>)field(type,"viewport").get(frame)).getValue();
  var origin=originConstructor.newInstance(viewport,new androidx.compose.ui.geometry.Rect(10,20,310,320),300L*300);
  var sync=type.getDeclaredMethod("syncVisibility",boolean.class);sync.setAccessible(true);
  var keepPrimary=(MutableState<Boolean>)field(type,"keepPrimaryCover").get(frame);
  originField.set(frame,origin);keepPrimary.setValue(true);
  sync.invoke(frame,false);
  check(originField.get(frame)==origin&&keepPrimary.getValue(),"initial host settling must keep the captured origin");
  sync.invoke(frame,true);
  check(originField.get(frame)==origin&&keepPrimary.getValue(),"the first settled page must inherit the captured origin");
  sync.invoke(frame,false);
  check(originField.get(frame)==null&&!keepPrimary.getValue(),"leaving the settled page clears the origin");
  originField.set(frame,origin);keepPrimary.setValue(true);
  observe.invoke(frame,"another album",null);
  check(originField.get(frame)==origin,"a track change keeps the same page's layout origin");
  sync.invoke(frame,true);sync.invoke(frame,false);
  var gate=(TrackEntryGate)field(type,"trackGate").get(frame);
  var pass=(MutableState<Object>)field(type,"passPainter").get(frame);
  DiscImage pixels=new DiscImage();Object painter=new HostCoverBridge.Decoded(pixels);
  HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(painter,root,420*420));
  observe.invoke(frame,"album/0.flac",null);resolve.invoke(frame,painter);pass.setValue(painter);
  field(type,"suppressionApplied").setBoolean(frame,true);
  long now=1_000_000_000L;motion.enter();motion.ready(now);motion.tick(now+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);gate.observe("album/0.flac",now);
  for(int i=1;i<=100;i++){
   String song="album/"+i+".flac";
   String outgoing="album/"+(i-1)+".flac";
   var settled=(CdPageProbePlugin.DrawCover)drawCover.invoke(frame,outgoing,outgoing,1f);
   check(settled.cover()==pixels&&settled.exposed()==1f&&!settled.outgoing(),"matching playback keeps cover and CD");
   var racing=(CdPageProbePlugin.DrawCover)drawCover.invoke(frame,outgoing,song,1f);
   check(racing!=null&&racing.painter()==painter&&racing.cover()==pixels&&racing.exposed()==0f&&racing.outgoing(),
         "playback advanced after native suppression: reuse the outgoing cover and its decoration, hide its CD");
   if(i==1)verifyDecorationHandoff(racing);
   var unavailable=(CdPageProbePlugin.DrawCover)drawCover.invoke(frame,outgoing,null,1f);
   check(unavailable.cover()==pixels&&unavailable.exposed()==0f,"unavailable playback retains cover with no CD");
   observe.invoke(frame,song,null); // First, the host still exposes the outgoing painter.
   var waiting=(CdPageProbePlugin.DrawCover)drawCover.invoke(frame,song,song,1f);
   check(waiting.cover()==pixels&&waiting.exposed()==0f&&!waiting.outgoing(),
         "after observing playback, the pending cover uses the current track's signature policy");
   check(field(type,"ownedCover").get(frame)==null,"old cover no longer qualifies as current");
   check(field(type,"pendingCover").get(frame)==pixels&&pixels.closes==0,"already displayed pixels stay alive");
   check(pass.getValue()==pixels&&(Boolean)suppress.invoke(frame),"native suppression never drops during observer-before-draw gap");
   check(resolve.invoke(frame,new Object[]{null})==pixels,"empty incoming catalog keeps same Canvas pixels");
   check(source.invoke(frame)==null&&!HostCoverBridge.imageReady(pass.getValue()),"outgoing painter and placeholder cannot prove new-track readiness");
   check(motion.pose().exposed()==0&&motion.pose().scale()==1&&motion.pose().centered()==0,"waiting cover has stationary full-size geometry and zero CD");
   check(!gate.ready(song,pass.getValue(),HostCoverBridge.imageReady(pass.getValue()),true,Long.MAX_VALUE/2),"even a long wait cannot eject a placeholder");
   DiscImage nextPixels=new DiscImage();Object next=new HostCoverBridge.Decoded(nextPixels);
   HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(painter,root,620*620),new HostCoverBridge.Image(next,root,120*120));
   check(resolve.invoke(frame,source.invoke(frame))==next,"fresh incoming source atomically replaces waiting pixels");
   check(pixels.closes==1&&field(type,"pendingCover").get(frame)==null&&field(type,"ownedCover").get(frame)==nextPixels,"old pixels released exactly once after replacement");
   pass.setValue(next);
   now=System.nanoTime()+300_000_000L;
   check(!gate.ready(song,next,true,true,now)&&gate.ready(song,next,true,true,now+120_000_000L),"fresh cover still obeys existing stable-readiness interval");
   motion.trackReady(now+120_000_000L);motion.tick(now+820_000_000L);
   pixels=nextPixels;painter=next;
   HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(painter,root,420*420));
  }
  // Real Frame missing-cover path: old owned pixels must be released, while
  // the host placeholder remains the square cover and a new real source wins.
  var availability=(CoverAvailability)field(CdPageProbePlugin.class,"coverAvailability").get(plugin);
  var presentation=type.getDeclaredMethod("resolvePresentation",Object.class);presentation.setAccessible(true);
  Object empty=androidx.compose.ui.graphics.painter.ColorPainter.class.getConstructor(long.class,kotlin.jvm.internal.DefaultConstructorMarker.class).newInstance(androidx.compose.ui.graphics.ColorKt.Color(0xff514c49),null);
  observe.invoke(frame,"missing",null);
  HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(empty,root,420*420));
  check(presentation.invoke(frame,new Object[]{null})==pixels,"unknown loading retains waiting cover");
  var ticket=availability.begin("missing","missing",System.nanoTime());
  availability.complete(ticket,"missing",true);
  check(presentation.invoke(frame,new Object[]{null})==empty,"confirmed absence uses host placeholder");
  check(pixels.closes==1&&field(type,"pendingCover").get(frame)==null,"missing clears old song pixels exactly once");
  check(field(type,"fallbackActive").getBoolean(frame)&&(Boolean)suppress.invoke(frame),"fallback owns Canvas");
  DiscImage recovered=new DiscImage();Object recoveredPainter=new HostCoverBridge.Decoded(recovered);
  HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(recoveredPainter,root,420*420));
  check(presentation.invoke(frame,recoveredPainter)==recoveredPainter&&!field(type,"fallbackActive").getBoolean(frame),"late real cover takes priority");
  pixels=recovered;
  observe.invoke(frame,"rapid/B",null);observe.invoke(frame,"rapid/C",null);
  check(field(type,"pendingCover").get(frame)==pixels&&pixels.closes==0,"rapid changes retain one bounded waiting image");
  observe.invoke(frame,(String)null,null);check(pixels.closes==1&&pass.getValue()==null,"no current media releases waiting pixels");
  DiscImage last=new DiscImage();field(type,"pendingCover").set(frame,last);
  restore.invoke(frame);check(last.closes==1&&field(type,"pendingCover").get(frame)==null&&pass.getValue()==null,"page exit releases retained image and restores native layer");
  var old=new DiscImage();
  old.failOnClose=true;
  var waiting=new DiscImage();
  var next=new DiscImage();
  var nextPainter=new HostCoverBridge.Decoded(next);
  field(type,"ownedCover").set(frame,old);field(type,"pendingCover").set(frame,waiting);
  check(resolve.invoke(frame,nextPainter)==nextPainter&&old.closes==1&&waiting.closes==1,
      "failed disposal never blocks publication or disposal of the waiting artwork");
  check(field(type,"pendingCover").get(frame)==null&&field(type,"ownedCover").get(frame)==next,
      "replacement commits independently of old cover disposal");
  var retained=new DiscImage();
  field(type,"pendingCover").set(frame,retained);
  next.failOnClose=true;
  pass.setValue(nextPainter);
  restore.invoke(frame);restore.invoke(frame);
  check(next.closes==1&&retained.closes==1&&pass.getValue()==null
      &&field(type,"ownedCover").get(frame)==null&&field(type,"pendingCover").get(frame)==null,
      "page exit restores native cover and releases both images even when one fails to close");
  System.out.println("PASS failed cover disposal cannot strand waiting pixels or interrupt native restoration");
  OpenRotationTest.main(new String[0]);
  caseDiscContinuity(ctor.newInstance(plugin));
  caseTransitionCover(ctor.newInstance(plugin));
  caseRearControl(ctor.newInstance(plugin));
  nativeReturn(ctor.newInstance(plugin));
  captureCurrentPrimaryCover(plugin,ctor.newInstance(plugin));
  unavailableRotation(plugin,ctor.newInstance(plugin));
  unavailableReturn(plugin,ctor.newInstance(plugin));
  System.out.println("PASS real production Frame: 100 playback-before- and playback-after-observer handoffs without native-layout gap, placeholder cannot eject, stationary cover, fresh-source atomic swap, exact disposal, rapid changes, no-media and page-exit cleanup");
  System.out.println("Native pixels and settled visibility are doubles; native Windows playback is outside this offline test.");
 }
 @SuppressWarnings("unchecked")
 private static void playbackBarAndReturn(Object frame)throws Exception{
  var type=frame.getClass();
  var stage=type.getDeclaredMethod("sheetCover",SheetStateBinding.ArtworkStage.class);stage.setAccessible(true);
  var measure=type.getDeclaredMethod("measureBarSlot");measure.setAccessible(true);
  var sync=type.getDeclaredMethod("syncVisibility",boolean.class);sync.setAccessible(true);
  var take=type.getDeclaredMethod("takeCoverPass",boolean.class,Object.class);take.setAccessible(true);
  var ack=type.getDeclaredMethod("paintedReturn",CdPageProbePlugin.DrawCover.class,CoverHandoff.ReturnFrame.class);ack.setAccessible(true);
  var resolve=type.getDeclaredMethod("resolveCover",Object.class);resolve.setAccessible(true);
  var keep=(MutableState<Boolean>)field(type,"keepPrimaryCover").get(frame);
  var slot=(MutableState<?>)field(type,"barSlot").get(frame);
  var view=(MutableState<Object>)field(type,"viewport").get(frame);
  var ctor=view.getValue().getClass().getDeclaredConstructors()[0];ctor.setAccessible(true);
  view.setValue(ctor.newInstance(1640,1024));
  field(type,"secondary").setBoolean(frame,true);field(type,"sheet").set(frame,new PlayerSheetState());
  var actual=new Rect(178,233,641,696);
  var centered=new Rect(588,233,1051,696);
  var bounds=new AtomicReference<>(centered);
  var old=(LayoutCoordinates)Proxy.newProxyInstance(type.getClassLoader(),new Class[]{LayoutCoordinates.class},
      (p,m,a)->true);
  boolean[] attached={true};long[] size={1357L<<32|763L};
  var coords=(LayoutCoordinates)Proxy.newProxyInstance(type.getClassLoader(),new Class[]{LayoutCoordinates.class},
   (p,m,a)->switch(m.getName()){
    case "isAttached"->attached[0];case "localBoundingBoxOf"->a[0]==old?centered:bounds.get();case "getSize-YbymL2g"->size[0];
    default->throw new AssertionError(m);
   });
  for(String f:List.of("nativeRoot","viewportRoot","widgetRoot"))field(type,f).set(frame,coords);
  field(type,"widgetWidth").setFloat(frame,1356.96f);field(type,"widgetHeight").setFloat(frame,763.48f);
  var art=new DiscImage();var source=new HostCoverBridge.Decoded(art);
  HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(source,coords,463*463));
  var hidden=SheetStateBinding.ArtworkStage.HIDDEN;
  var moving=SheetStateBinding.ArtworkStage.MOVING;
  var settled=SheetStateBinding.ArtworkStage.SETTLED;
  sync.invoke(frame,false);stage.invoke(frame,hidden);stage.invoke(frame,moving);
  check(keep.getValue()&&slot.getValue()==null,"native owns the expanding sleeve before layout");
  stage.invoke(frame,hidden);
  check(!keep.getValue()&&slot.getValue()==null,"cancel before settling releases the native request");
  stage.invoke(frame,moving);sync.invoke(frame,true);stage.invoke(frame,settled);measure.invoke(frame);
  check(slot.getValue()==null,"ignore outgoing centered artwork");
  var stale=new HostCoverBridge.Decoded(new DiscImage());
  field(type,"observedSource").set(frame,stale);
  HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(stale,old,500*500),new HostCoverBridge.Image(source,coords,463*463));
  bounds.set(actual);measure.invoke(frame);
  check(slot.getValue()!=null&&field(slot.getValue().getClass(),"bounds").get(slot.getValue()).equals(actual),
      "direct expansion uses the host's measured left slot");
  var motion=(DiscTransition)field(type,"motion").get(frame);
  motion.ready(1_000_000_000L);motion.tick(1_110_000_000L);
  check(motion.phase()==DiscTransition.Phase.OPENING,"bar keeps its original animation lead");
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
  ((MutableState<Boolean>)field(type,"ready").get(frame)).setValue(true);
  resolve.invoke(frame,source);
  check(!(boolean)take.invoke(frame,false,source)&&!(boolean)take.invoke(frame,true,null),"native fallback for absent Canvas or source");
  attached[0]=false;check(!(boolean)take.invoke(frame,true,source),"no transfer to detached Canvas");
  attached[0]=true;size[0]=900L<<32|763L;
  check(!(boolean)take.invoke(frame,true,source),"no transfer using last presentation's size");
  size[0]=1357L<<32|763L;check((boolean)take.invoke(frame,true,source),"transfer to ready attached Canvas");
  var pass=(MutableState<Object>)field(type,"passPainter").get(frame);
  pass.setValue(source);
  var entry=type.getDeclaredMethod("entryPainted",Object.class);entry.setAccessible(true);
  motion.enterFromPlaybackBar();
  ((MutableState<DiscTransition.Pose>)field(type,"pose").get(frame)).setValue(motion.pose());
  field(type,"suppressionApplied").setBoolean(frame,true);
  check(!(boolean)entry.invoke(frame,source),"publishing the painter cannot start entry");
  field(type,"lastPainted").set(frame,source);
  check(!(boolean)entry.invoke(frame,source),"must paint the initial pose");
  field(type,"drawnEntryPose").set(frame,motion.pose());
  check((boolean)entry.invoke(frame,source)&&!(boolean)entry.invoke(frame,stale),"only the drawn source can start");
  var drawn=field(type,"drawnReturn");
  var end=new CoverHandoff.ReturnFrame(CoverHandoff.ReturnAdjustment.ZERO,new CoverHandoff.Translation(-410,0),409.5f,464.5f,463f);
  var previous=new CdPageProbePlugin.DrawCover(source,art,0,false);
  ack.invoke(frame,previous,end);check(drawn.get(frame)==end,"sleeve actually painted");
  var next=new HostCoverBridge.Decoded(new DiscImage());
  resolve.invoke(frame,next);
  check(drawn.get(frame)==null&&art.closes==1,"replaced print cannot authorize return");
  check(!(boolean)entry.invoke(frame,source),"image swap also invalidates entry");
  pass.setValue(next);ack.invoke(frame,previous,end);check(drawn.get(frame)==null,"late old paint");
  ack.invoke(frame,new CdPageProbePlugin.DrawCover(next,next.pixels(),0,true),end);
  check(drawn.get(frame)==null,"outgoing track remains ineligible");
  ack.invoke(frame,new CdPageProbePlugin.DrawCover(next,next.pixels(),0,false),end);
  check(drawn.get(frame)==end,"new track claims the same geometry only after draw");
  sync.invoke(frame,false);stage.invoke(frame,moving);
  check(slot.getValue()==null&&!keep.getValue(),"collapse is not a second entry");
  stage.invoke(frame,hidden);
  HostCoverBridge.nodes=List.of();
  System.out.println("PASS playback bar native slot, aborted expansion, widget eligibility and current print acknowledgement");
 }

 @SuppressWarnings("unchecked")
 private static void caseRearControl(Object frame)throws Exception{
  var type=frame.getClass();
  var select=type.getDeclaredMethod("selectSheet",Sheet.class,Sheet.class);select.setAccessible(true);
  var clear=type.getDeclaredMethod("clearRear");clear.setAccessible(true);
  var has=type.getDeclaredMethod("hasRearArtwork",PlaybackExtensionPoint.MediaItem.class);has.setAccessible(true);
  var scope=field(type,"caseRearScope");
  var fromMedia=scope.getType().getDeclaredMethod("of",PlaybackExtensionPoint.MediaItem.class);fromMedia.setAccessible(true);
  var current=(MutableState<PlaybackExtensionPoint.MediaItem>)field(type,"caseCurrent").get(frame);
  var controls=(MutableState<JewelCaseRenderer.SheetControls>)field(type,"caseRearControls").get(frame);
  var sheet=(MutableState<Sheet>)field(type,"caseSheet").get(frame);
  var page=(MutableState<Integer>)field(type,"casePage").get(frame);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
  motion.enter();motion.ready(1);motion.tick(1_000_000_001L);
  String base=java.nio.file.Path.of("case-fixture").toAbsolutePath().toString();
  var a=new PlaybackExtensionPoint.MediaItem("A","first artist","Album","",base+"/CD1/a.wav","A",2020,"",1,20000,false,true);
  var next=new PlaybackExtensionPoint.MediaItem("B","next artist","Album","",base+"/CD1/b.wav","B",2020,"",2,20000,false,true);
  var discTwo=new PlaybackExtensionPoint.MediaItem("C","artist","Album","",base+"/CD2/c.wav","C",2020,"",1,20000,false,true);
  var other=new PlaybackExtensionPoint.MediaItem("D","artist","Other","",base+"/CD1/d.wav","D",2020,"",1,20000,false,true);
  current.setValue(a);
  scope.set(frame,fromMedia.invoke(null,a));
  page.setValue(2);
  select.invoke(frame,Sheet.TRACKS,Sheet.REAR);
  check(sheet.getValue()==Sheet.TRACKS&&!(boolean)has.invoke(frame,a),"missing artwork cannot expose the button");
  select.invoke(frame,Sheet.TRACKS,Sheet.COVER);
  check(sheet.getValue()==Sheet.COVER,"front still opens without rear");
  select.invoke(frame,Sheet.COVER,Sheet.REAR);
  check(sheet.getValue()==Sheet.COVER,"no invisible left shortcut");
  select.invoke(frame,Sheet.COVER,Sheet.TRACKS);
  check(sheet.getValue()==Sheet.TRACKS,"single button still exits");
  controls.setValue(new JewelCaseRenderer.SheetControls(SheetInk.LIGHT,SheetInk.DARK,SheetInk.DARK,SheetInk.LIGHT));
  check((boolean)has.invoke(frame,next),"reuse the same album and disc across different track artists");
  check(!(boolean)has.invoke(frame,discTwo)&&!(boolean)has.invoke(frame,other),
      "a different album or disc directory cannot borrow the ready scan");
  check(!(boolean)has.invoke(frame,new Object[]{null}),"no current media cannot expose the action");
  for(var first:new Sheet[]{Sheet.COVER,Sheet.REAR}){
   select.invoke(frame,Sheet.TRACKS,first);
   check(sheet.getValue()==first,"direct artwork entry");
   select.invoke(frame,first,first.right());
   check(sheet.getValue()==Sheet.TRACKS&&page.getValue()==2,"one click returns to original page");
   select.invoke(frame,Sheet.TRACKS,first);
   for(int i=0;i<5;i++){
    var from=sheet.getValue();
    select.invoke(frame,from,from.left());
    check(sheet.getValue()==from.left()&&sheet.getValue()!=Sheet.TRACKS,"switch faces directly");
    select.invoke(frame,from,Sheet.TRACKS);
    check(sheet.getValue()==from.left(),"stale click ignored");
   }
   select.invoke(frame,sheet.getValue(),sheet.getValue().right());
   check(sheet.getValue()==Sheet.TRACKS&&page.getValue()==2,"single exit after repeated swaps");
  }
  select.invoke(frame,Sheet.TRACKS,Sheet.REAR);
  clear.invoke(frame);
  check(controls.getValue()==null&&sheet.getValue()==Sheet.TRACKS&&scope.get(frame)==null,
      "invalidation hides the action and restores the track page");
  System.out.println("PASS artwork availability, isolation, one exit with page retention, stale action guard");
 }
 @SuppressWarnings("unchecked")
 private static void caseTransitionCover(Object frame)throws Exception{
  var type=frame.getClass();
  var transition=type.getDeclaredMethod("transitionCover",String.class);
  transition.setAccessible(true);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
  String song="case/one.flac";
  field(type,"observedSong").set(frame,song);
  var pass=(MutableState<Object>)field(type,"passPainter").get(frame);
  var painter=new HostCoverBridge.Decoded(new DiscImage());
  pass.setValue(painter);
  long time=1_000_000_000L;
  motion.enter();motion.ready(time);
  check(transition.invoke(frame,song)==null,"loading artwork must still be discovered during entry");
  field(type,"ownedSource").set(frame,painter);
  field(type,"ownedCover").set(frame,new DiscImage());
  check(transition.invoke(frame,song)==painter,"opening reuses the already painted cover");
  check(transition.invoke(frame,"case/two.flac")==null&&transition.invoke(frame,new Object[]{null})==null,
      "a different song or no media cannot inherit the retained cover");
  motion.tick(time+1_000_000_000L);
  check(transition.invoke(frame,song)==null,"once open the regular source observations resume");
  var orbit=field(type,"orbitFrameTime");
  orbit.setLong(frame,time);
  var observed=field(type,"observedSource");
  observed.set(frame,painter);
  var defer=type.getDeclaredMethod("deferCaseScan",String.class,DiscSettings.AlbumKey.class,long.class);
  defer.setAccessible(true);
  var ready=(MutableState<Boolean>)field(type,"ready").get(frame);
  var album=((MutableState<?>)field(type,"observedAlbum").get(frame)).getValue();
  var captured=(MutableState<Object>)field(type,"artwork").get(frame);
  var oldCapture=captured.getValue();
  var before=ready.getValue();
  var secondary=field(type,"secondary");
  var owner=field(type,"suppressionApplied");
  var decoded=field(type,"observedReady");
  boolean oldSecondary=secondary.getBoolean(frame),oldOwner=owner.getBoolean(frame),oldReady=decoded.getBoolean(frame);
  secondary.setBoolean(frame,true);owner.setBoolean(frame,true);decoded.setBoolean(frame,true);
  ready.setValue(true);captured.setValue(painter);
  try{
   for(int i=0;i<6;i++)check((boolean)defer.invoke(frame,song,album,time+100_000_000L*i),
       "defer stable source walks while swinging");
   check(!(boolean)defer.invoke(frame,song,album,time+650_000_000L),"a long interaction still refreshes");
   check(!(boolean)defer.invoke(frame,"other.flac",album,time),"track changes are immediate");
   captured.setValue(new HostCoverBridge.Decoded(new DiscImage()));
   check(!(boolean)defer.invoke(frame,song,album,time),"fresh host artwork is immediate");
   captured.setValue(painter);
   orbit.setLong(frame,0);
   check(!(boolean)defer.invoke(frame,song,album,time),"observer resumes at rest");
   orbit.setLong(frame,time);
  }finally{
   secondary.setBoolean(frame,oldSecondary);owner.setBoolean(frame,oldOwner);decoded.setBoolean(frame,oldReady);
   ready.setValue(before);captured.setValue(oldCapture);
  }
  check(transition.invoke(frame,song)==painter,"360 reuses the stable cover between independent observations");
  check(transition.invoke(frame,"case/two.flac")==null,"viewer cannot hold back a track change");
  observed.set(frame,new HostCoverBridge.Decoded(new DiscImage()));
  check(transition.invoke(frame,song)==null,"an observed same-track replacement bypasses the viewer cache");
  orbit.setLong(frame,0);
  motion.close(time+1_016_000_000L,()->{},true,true);
  check(transition.invoke(frame,song)==painter,"closing retains the painted artwork");
  field(type,"ownedCover").set(frame,null);
  field(type,"fallbackActive").setBoolean(frame,true);
  check(transition.invoke(frame,song)==painter,"closing retains the visible placeholder while the native slot settles");
  motion.setStyle(DiscMotionStyle.CLASSIC);
  check(transition.invoke(frame,song)==null,"classic mode keeps its existing source selection");
  System.out.println("PASS case opening and return retain matching painted cover, defer source scans, and reject unrelated songs");
 }
 private static void caseDiscContinuity(Object frame)throws Exception{
  var type=frame.getClass();
  var draw=type.getDeclaredMethod("drawCaseDisc",LocalDiscService.class,String.class,
      PlaybackExtensionPoint.MediaItem.class,LocalDiscService.Draw.class);draw.setAccessible(true);
  var track=type.getDeclaredMethod("rotationTrack",String.class,JewelCaseBooklet.Key.class);track.setAccessible(true);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
  String prefix=java.nio.file.Path.of("case-fixture").toAbsolutePath().toString();
  var a=new PlaybackExtensionPoint.MediaItem("A","artist","album","artist",prefix+"/disc/a.wav","A",2020,"",1,20000,false,true);
  var b=new PlaybackExtensionPoint.MediaItem("B","artist","album","artist",prefix+"/disc/b.wav","B",2020,"",2,20000,false,true);
  var other=new PlaybackExtensionPoint.MediaItem("Other","artist","album","artist",prefix+"/other/c.wav","C",2020,"",1,20000,false,true);
  var current=new AtomicReference<>(a.getPath());
  LocalDiscService.Draw<DiscImage> custom=image->{throw new AssertionError("no custom artwork in the fixture");};
  try(var local=new LocalDiscService<DiscImage>(current::get,(bytes,w,h)->new DiscImage(),()->{},msg->{})){
   local.request(a.getPath());
   check(draw.invoke(frame,local,a.getPath(),a,custom)==RootRenderer.LocalFace.PENDING,"first look waits for the disk scan");
   local.poll();
   check(draw.invoke(frame,local,a.getPath(),a,custom)==RootRenderer.LocalFace.GENERATED,"the first resolved default face is drawn");
   current.set(b.getPath());
   check(draw.invoke(frame,local,a.getPath(),b,custom)==RootRenderer.LocalFace.GENERATED,"a new song cannot blank the same album's default face before the observer runs");
   local.request(b.getPath());
   check(draw.invoke(frame,local,null,b,custom)==RootRenderer.LocalFace.GENERATED,"the face stays visible while cover and file lookup are both pending");
   local.poll();
   check(draw.invoke(frame,local,null,b,custom)==RootRenderer.LocalFace.GENERATED,"a settled default remains usable while the same album's cover is pending");
   check(draw.invoke(frame,local,null,other,custom)==RootRenderer.LocalFace.PENDING,"identical album tags in another folder do not inherit the old disc");
   check(draw.invoke(frame,local,null,null,custom)==RootRenderer.LocalFace.PENDING,"no playback never paints an unrelated face");
  }
  var rotation=(DiscRotation)field(type,"rotation").get(frame);
  long now=1_000_000_000L;
  var first=track.invoke(frame,a.getPath(),JewelCaseBooklet.key(a));
  var next=track.invoke(frame,b.getPath(),JewelCaseBooklet.key(b));
  rotation.sample(first,true,true,true,now);
  float before=rotation.sample(first,true,true,true,now+2_000_000_000L);
  check(before>0&&rotation.sample(next,true,true,true,now+2_016_000_000L)>before,
      "same-album track switches carry the clock and angle forward");
  var foreign=track.invoke(frame,other.getPath(),JewelCaseBooklet.key(other));
  check(rotation.sample(foreign,true,true,true,now+2_032_000_000L)==0,"a different album restarts spin");
  motion.setStyle(DiscMotionStyle.CLASSIC);
  check(track.invoke(frame,b.getPath(),JewelCaseBooklet.key(b)).equals(b.getPath()),"standard rotation still follows the individual track");
  System.out.println("PASS same-album generated case face and rotation survive both sides of the playback handoff");
 }

 static void verifyDecorationHandoff(CdPageProbePlugin.DrawCover outgoing)throws Exception{
  var overlay=new CoverSignatureOverlay();
  try{
   var png=java.nio.file.Files.readAllBytes(java.nio.file.Path.of("examples","signature.png"));
   var art=CoverSignature.decode(png,CoverSignature.Options.DEFAULT,()->false);
   check(overlay.prepare(art,outgoing.cover(),null,1f),"prepare a signature for the outgoing cover");
   var sample=new CoverSignatureFade.Sample(.5f,.8f,false);
   check(overlay.draw(null,420,420,sample),"the previous frame already painted the signature");
   float opacity=DiscImage.lastOverlayOpacity;
   check(overlay.drawRetained(null,420,420,outgoing.cover())&&DiscImage.lastOverlayOpacity==opacity,
       "the playback-before-cover frame paints exactly the previous signature progress and opacity");
   var incoming=new DiscImage();
   check(!overlay.drawRetained(null,420,420,incoming),"outgoing signature is never applied to incoming pixels");
   check(overlay.beginReturn(outgoing.cover(),100_000_000L),"return captures the previously painted ink");
   check(overlay.drawReturning(null,420,420,outgoing.cover(),100_000_000L)&&DiscImage.lastOverlayOpacity==opacity,
       "the first return frame retains the same amount of ink");
   check(overlay.drawReturning(null,420,420,outgoing.cover(),190_000_000L)&&DiscImage.lastOverlayOpacity==opacity*.5f,
       "the painted portion fades even when no disc is visible");
   check(!overlay.drawReturning(null,420,420,incoming,190_000_000L),"return ink cannot move onto a new cover");
   check(!overlay.drawReturning(null,420,420,outgoing.cover(),280_000_000L),"the final return frame is transparent");
   check(overlay.prepare(art,incoming,null,1f)&&!overlay.drawRetained(null,420,420,incoming),
       "reusing the texture does not copy the old cover's painted state to the new cover");
  }finally{overlay.clear();}
 }

 @SuppressWarnings("unchecked") static void captureCurrentPrimaryCover(CdPageProbePlugin plugin,Object frame)throws Exception{
  var type=frame.getClass();
  field(type,"nativeLyrics").setBoolean(frame,true);
  field(type,"sheet").set(frame,new PlayerSheetState());
  var oldPainter=new HostCoverBridge.Decoded(new DiscImage());
  var newPainter=new HostCoverBridge.Decoded(new DiscImage());
  var oldRect=new Rect(175,175,521,521);
  var newRect=new Rect(180,240,640,700);
  var oldCoords=(LayoutCoordinates)Proxy.newProxyInstance(LayoutCoordinates.class.getClassLoader(),
      new Class[]{LayoutCoordinates.class},(p,m,a)->true);
  var root=(LayoutCoordinates)Proxy.newProxyInstance(LayoutCoordinates.class.getClassLoader(),
      new Class[]{LayoutCoordinates.class},(p,m,a)->m.getName().equals("isAttached")?(Object)true:a[0]==oldCoords?oldRect:newRect);
  field(type,"nativeRoot").set(frame,root);field(type,"viewportRoot").set(frame,root);
  var viewport=(MutableState<Object>)field(type,"viewport").get(frame);
  var viewportCtor=viewport.getValue().getClass().getDeclaredConstructors()[0];viewportCtor.setAccessible(true);
  viewport.setValue(viewportCtor.newInstance(1644,1024));
  var frames=(List<java.lang.ref.WeakReference<Object>>)field(CdPageProbePlugin.class,"frames").get(plugin);
  frames.add(new java.lang.ref.WeakReference<>(frame));
  field(CdPageProbePlugin.class,"running").setBoolean(plugin,true);
  var entry=new AtomicReference<PlaybackExtensionPoint.MediaItem>();
  var current=new CurrentPlayback(entry::get);
  var playbackField=field(CdPageProbePlugin.class,"currentPlayback");
  var artworkHookField=field(CdPageProbePlugin.class,"coverStatusAttempted");
  var previousSample=playbackField.get(plugin);
  boolean previousArtworkHook=artworkHookField.getBoolean(plugin);
  playbackField.set(plugin,current);
  artworkHookField.setBoolean(plugin,true);
  var playback=Proxy.newProxyInstance(WorkshopApi.class.getClassLoader(),new Class[]{WorkshopApi.Playback.class},(p,m,a)->entry.get());
  var oldApi=WorkshopApi.Companion.instance;
  var observe=CdPageProbePlugin.class.getDeclaredMethod("observeSources");observe.setAccessible(true);
  var capture=type.getDeclaredMethod("captureCoverOrigin");capture.setAccessible(true);
  try{
   WorkshopApi.Companion.setInstance((WorkshopApi)Proxy.newProxyInstance(WorkshopApi.class.getClassLoader(),
       new Class[]{WorkshopApi.class},(p,m,a)->m.getName().equals("getPlayback")?playback:null));
   entry.set(new PlaybackExtensionPoint.MediaItem("old","artist","old","artist","old.flac","1",2020,"",0,0,false,true));
   current.sample();
   HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(oldPainter,oldCoords,600*600));
   int beforePrimaryObservation=HostCoverBridge.invalidations;
   observe.invoke(plugin);
   var owns=type.getDeclaredMethod("owns",Object.class,long.class);owns.setAccessible(true);
   int beforePainterCheck=HostCoverBridge.painterScans;
   check(Boolean.FALSE.equals(owns.invoke(frame,oldPainter,0L))&&HostCoverBridge.painterScans==beforePainterCheck,
       "inactive primary page skips plugin painter ownership and does not scan draw nodes");
   check(HostCoverBridge.invalidations==beforePrimaryObservation,"primary observation never forces native redraw");
   entry.set(new PlaybackExtensionPoint.MediaItem("new","artist","new","artist","new.flac","2",2020,"",0,0,false,true));
   current.sample();
   check(capture.invoke(frame)==null,"opening during a primary track fade cannot anchor to the old cover");
   HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(oldPainter,oldCoords,600*600),
       new HostCoverBridge.Image(newPainter,root,460*460));
   var origin=capture.invoke(frame);
   check(origin!=null&&newRect.equals(field(origin.getClass(),"bounds").get(origin)),
       "the clicked cover uses the latest song even while its larger predecessor remains");
  }finally{
   WorkshopApi.Companion.instance=oldApi;
   playbackField.set(plugin,previousSample);
   artworkHookField.setBoolean(plugin,previousArtworkHook);
   frames.removeIf(ref->ref.get()==frame);
  }
  System.out.println("PASS primary page skips painter ownership and forced redraw while retaining the fresh cover handoff");
 }

 @SuppressWarnings("unchecked") static Method prepareUnavailablePlayback(CdPageProbePlugin plugin,Object frame,long start)throws Exception{
  // This process runs without an initialized host playback service.
  try{
   WorkshopApi.playback().getCurrentMediaItem();
   throw new AssertionError("this test needs an unavailable playback service");
  }catch(RuntimeException expected){}
  var type=frame.getClass();
  field(type,"secondary").setBoolean(frame,true);
  field(type,"sheet").set(frame,new PlayerSheetState());
  var sync=type.getDeclaredMethod("syncVisibility",boolean.class);
  sync.setAccessible(true);
  sync.invoke(frame,true);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  motion.ready(start);
  motion.tick(start+1_000_000_000L);
  var frames=(List<java.lang.ref.WeakReference<Object>>)field(CdPageProbePlugin.class,"frames").get(plugin);
  frames.add(new java.lang.ref.WeakReference<>(frame));
  field(CdPageProbePlugin.class,"running").setBoolean(plugin,true);
  var timer=CdPageProbePlugin.class.getDeclaredMethod("animateFrames");
  timer.setAccessible(true);
  return timer;
 }

 @SuppressWarnings("unchecked") static void unavailableRotation(CdPageProbePlugin plugin,Object frame)throws Exception{
  var type=frame.getClass();
  long start=System.nanoTime()-4_000_000_000L;
  var timer=prepareUnavailablePlayback(plugin,frame,start);
  var song="playing.flac";
  field(type,"observedSong").set(frame,song);
  var cover=new DiscImage();
  field(type,"ownedCover").set(frame,cover);
  var rotation=(DiscRotation)field(type,"rotation").get(frame);
  var angle=(MutableState<Float>)field(type,"rotationAngle").get(frame);
  rotation.sample(song,true,true,true,start);
  timer.invoke(plugin);
  float frozen=angle.getValue();
  check(frozen>0,"unavailable playback must freeze the sampled rotation");
  timer.invoke(plugin);
  check(angle.getValue()==frozen && rotation.sample(song,true,true,true,System.nanoTime()+5_000_000_000L)==frozen,
    "recovery must not replay the unavailable interval");
  check(song.equals(field(type,"observedSong").get(frame)) && field(type,"ownedCover").get(frame)==cover && cover.closes==0,
    "a failed read must preserve the known song and cover");
  System.out.println("PASS playback read failure freezes rotation and preserves the current cover");
 }

 static void unavailableReturn(CdPageProbePlugin plugin,Object frame)throws Exception{
  var type=frame.getClass();
  long start=System.nanoTime()-4_000_000_000L;
  var timer=prepareUnavailablePlayback(plugin,frame,start);
  var sync=type.getDeclaredMethod("syncVisibility",boolean.class);
  sync.setAccessible(true);
  var cover=new DiscImage();
  field(type,"ownedCover").set(frame,cover);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  var close=type.getDeclaredMethod("closeMotion",long.class,Runnable.class,boolean.class);
  close.setAccessible(true);
  var done=new AtomicInteger();
  close.invoke(frame,start+2_000_000_000L,(Runnable)done::incrementAndGet,true);
  timer.invoke(plugin);
  timer.invoke(plugin);
  check(motion.finished() && done.get()==1,
    "return must complete once during failed reads: phase="+motion.phase()+", callbacks="+done.get());
  field(type,"secondary").setBoolean(frame,false);
  timer.invoke(plugin);
  check(cover.closes==1,"hidden page releases its cover even when playback is unavailable");

  field(type,"secondary").setBoolean(frame,true);
  sync.invoke(frame,true);
  motion.ready(start);
  motion.tick(start+1_000_000_000L);
  close.invoke(frame,start+2_000_000_000L,(Runnable)done::incrementAndGet,true);
  field(type,"secondary").setBoolean(frame,false);
  timer.invoke(plugin);
  check(done.get()==1 && !motion.closing(),"collapsing the page cancels pending navigation during an outage");
  System.out.println("PASS return completes once during failed reads; hiding cancels pending navigation");
 }

 @SuppressWarnings("unchecked") static void nativeReturn(Object frame)throws Exception{
  var type=frame.getClass();
  var rect=new Rect(150,230,610,690);
  var centered=new Rect(570,230,1030,690);
  var bounds=new AtomicReference<>(centered);
  var outgoingBounds=new AtomicReference<>(new Rect(500,120,1140,760));
  var outgoing=(LayoutCoordinates)Proxy.newProxyInstance(LayoutCoordinates.class.getClassLoader(),new Class[]{LayoutCoordinates.class},(p,m,a)->{
   if(m.getName().equals("isAttached"))return true;
   throw new AssertionError(m);
  });
  var root=(LayoutCoordinates)Proxy.newProxyInstance(LayoutCoordinates.class.getClassLoader(),new Class[]{LayoutCoordinates.class},(p,m,a)->{
   if(m.getName().equals("isAttached"))return true;
   if(m.getName().equals("localBoundingBoxOf"))return a[0]==outgoing?outgoingBounds.get():bounds.get();
   throw new AssertionError(m);
  });
  field(type,"nativeRoot").set(frame,root);field(type,"viewportRoot").set(frame,root);
  var viewport=(MutableState<Object>)field(type,"viewport").get(frame);
  var viewportCtor=viewport.getValue().getClass().getDeclaredConstructors()[0];viewportCtor.setAccessible(true);
  viewport.setValue(viewportCtor.newInstance(1644,1024));
  var originField=field(type,"coverOrigin");
  var originCtor=originField.getType().getDeclaredConstructors()[0];originCtor.setAccessible(true);
  originField.set(frame,originCtor.newInstance(viewport.getValue(),rect,460L*460));
  field(type,"coverHandoff").set(frame,CoverHandoff.from(rect,650,1));
  field(type,"suppressionApplied").setBoolean(frame,true);
  var cover=new DiscImage();field(type,"ownedCover").set(frame,cover);
  HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(new HostCoverBridge.Decoded(cover),root,460*460));
  var prepare=(MutableState<Boolean>)field(type,"preparingNativeReturn").get(frame);
  var retain=(MutableState<Boolean>)field(type,"retainingReturn").get(frame);
  var adjustment=(MutableState<CoverHandoff.ReturnAdjustment>)field(type,"returnAdjustment").get(frame);
  var clear=type.getDeclaredMethod("clearReturnHandoff");clear.setAccessible(true);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  var close=type.getDeclaredMethod("closeMotion",long.class,Runnable.class,boolean.class);close.setAccessible(true);
  var advance=type.getDeclaredMethod("advanceMotion",long.class);advance.setAccessible(true);
  long t=1_000_000_000L;
  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);

  long start=t+1_000_000_000L,end=start+650_000_000L;
  var toggles=new AtomicInteger();
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,true);
  check(prepare.getValue()&&retain.getValue()&&toggles.get()==0,"the native small cover starts layout during retraction");
  advance.invoke(frame,start+300_000_000L);
  check(toggles.get()==0,"keep the lyrics page layout while most of the disc is visible");
  advance.invoke(frame,start+365_000_000L);
  check(toggles.get()==1&&retain.getValue()&&!motion.finished(),"request native lyrics before the cover reaches its destination");
  bounds.set(rect);
  advance.invoke(frame,start+380_000_000L);advance.invoke(frame,start+396_000_000L);
  check(retain.getValue(),"matching frames cannot release the animation before the host acknowledges navigation");
  field(type,"nativeLyrics").setBoolean(frame,true);
  bounds.set(centered);
  advance.invoke(frame,start+412_000_000L);
  check(retain.getValue(),"a centered native frame cannot replace the moving cover");
  bounds.set(rect);
  advance.invoke(frame,end-32_000_000L);
  check(retain.getValue(),"one matching frame cannot release the overlay");
  bounds.set(centered);
  advance.invoke(frame,end-16_000_000L);
  advance.invoke(frame,end);
  check(retain.getValue()&&motion.pose().scale()==DiscTransition.COVER_START_SCALE,
      "the final small cover stays visible while its native replacement is centered");
  bounds.set(new Rect(154,227,614,687));
  advance.invoke(frame,end+16_000_000L);advance.invoke(frame,end+32_000_000L);
  check(retain.getValue()&&adjustment.getValue().equals(CoverHandoff.ReturnAdjustment.ZERO),
      "a stable four-pixel drift must ease into place before handing off");
  advance.invoke(frame,end+72_000_000L);
  check(adjustment.getValue().equals(new CoverHandoff.ReturnAdjustment(2,-1.5f,0))&&retain.getValue()
       &&motion.pose().scale()==DiscTransition.COVER_START_SCALE,"mid-correction changes only position");
  advance.invoke(frame,end+112_000_000L);
  check(retain.getValue()&&adjustment.getValue().equals(new CoverHandoff.ReturnAdjustment(4,-3,0)),
      "publish the final position before showing native pixels");
  advance.invoke(frame,end+128_000_000L);
  advance.invoke(frame,end+144_000_000L);
  check(retain.getValue(),"coalesced Canvas paints cannot make a published correction visible");
  var targetOffset=markReturnDraw(frame,adjustment.getValue(),false);
  field(type,"appliedCoverTranslation").set(frame,new CoverHandoff.Translation(targetOffset.x()-4,targetOffset.y()));
  advance.invoke(frame,end+160_000_000L);
  check(retain.getValue(),"a redrawn sleeve still waits until the graphics layer uses the corrected position");
  field(type,"appliedCoverTranslation").set(frame,targetOffset);
  advance.invoke(frame,end+176_000_000L);
  check(!retain.getValue()&&prepare.getValue()&&toggles.get()==1,"corrected and painted position releases one native return");
  check(adjustment.getValue().equals(new CoverHandoff.ReturnAdjustment(4,-3,0)),"retain position until the overlay is replaced");
  clear.invoke(frame);
  check(!prepare.getValue()&&adjustment.getValue().equals(CoverHandoff.ReturnAdjustment.ZERO),"native composition clears the adjustment");

  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  field(type,"nativeLyrics").setBoolean(frame,false);
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,false);
  end=start+180_000_000L;
  advance.invoke(frame,start+16_000_000L);
  check(retain.getValue()&&toggles.get()==2,"cover-only return gives the host the entire shrink duration");
  field(type,"nativeLyrics").setBoolean(frame,true);
  bounds.set(rect);
  advance.invoke(frame,end-32_000_000L);advance.invoke(frame,end-16_000_000L);
  check(retain.getValue(),"a ready native cover must still wait for the last animated pose");
  advance.invoke(frame,end);
  check(retain.getValue(),"even a matching native cover waits for the endpoint pose to be drawn");
  markReturnDraw(frame,adjustment.getValue(),true);
  advance.invoke(frame,end+16_000_000L);
  check(!retain.getValue()&&prepare.getValue(),"the native cover takes over immediately after the matching draw");
  clear.invoke(frame);

  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,false);
  bounds.set(new Rect(160,240,600,680));
  advance.invoke(frame,end);
  check(retain.getValue()&&toggles.get()==3,"the cover-only fallback navigates once even after a late clock tick");
  advance.invoke(frame,end+32_000_000L);
  advance.invoke(frame,end+399_000_000L);
  check(retain.getValue()&&adjustment.getValue().equals(CoverHandoff.ReturnAdjustment.ZERO),
      "the same center at the wrong size cannot cause early release");
  advance.invoke(frame,end+400_000_000L);
  check(!retain.getValue()&&prepare.getValue(),"timeout releases an unavailable native cover");
  clear.invoke(frame);

  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,false);
  bounds.set(centered);
  advance.invoke(frame,end);
  bounds.set(new Rect(153,230,613,690));
  advance.invoke(frame,end+384_000_000L);advance.invoke(frame,end+400_000_000L);
  check(retain.getValue()&&adjustment.getValue().equals(CoverHandoff.ReturnAdjustment.ZERO),
      "a late stable target still gets the brief position correction");
  advance.invoke(frame,end+480_000_000L);
  markReturnDraw(frame,adjustment.getValue(),true);
  advance.invoke(frame,end+496_000_000L);
  check(!retain.getValue()&&adjustment.getValue().equals(new CoverHandoff.ReturnAdjustment(3,0,0))&&toggles.get()==4,
      "late correction completes within the extended time limit");
  clear.invoke(frame);

  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  field(type,"observedSong").set(frame,"same-album/one.flac");
  var observe=type.getDeclaredMethod("observe",String.class,DiscSettings.AlbumKey.class);observe.setAccessible(true);
  var resolve=type.getDeclaredMethod("resolveCover",Object.class);resolve.setAccessible(true);
  observe.invoke(frame,"same-album/two.flac",null);
  var newCover=new HostCoverBridge.Decoded(new DiscImage());
  HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(newCover,root,300*460));
  resolve.invoke(frame,newCover);
  check(cover.closes==1&&originField.get(frame)!=null,"changing track releases old pixels and retains page geometry");
  motion.trackChanged();motion.trackReady(t);motion.tick(t+700_000_000L);
  end=start+650_000_000L;
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,true);
  check(prepare.getValue(),"returning after a track change prepares the native small cover");
  bounds.set(new Rect(230,230,530,690));
  advance.invoke(frame,end-32_000_000L);advance.invoke(frame,end-16_000_000L);advance.invoke(frame,end);
  markReturnDraw(frame,adjustment.getValue(),true);
  advance.invoke(frame,end+16_000_000L);
  check(!retain.getValue()&&motion.pose().scale()==DiscTransition.COVER_START_SCALE&&toggles.get()==5,
      "a changed cover aspect settles in the original slot and retains the animated return");
  check(Math.abs(CoverHandoff.fromSlot(bounds.get(),650,0).scale()*650-460)<.001f,
      "the return slot keeps its long side through an aspect change");
  clear.invoke(frame);
  System.out.println("PASS track change retains the native return slot across cover aspect changes");

  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,false);
  end=start+180_000_000L;
  bounds.set(new Rect(234,227,534,687));
  outgoingBounds.set(new Rect(140,220,620,700));
  HostCoverBridge.nodes=List.of(
      new HostCoverBridge.Image(new HostCoverBridge.Decoded(cover),outgoing,480*480),
      new HostCoverBridge.Image(newCover,root,300*460));
  advance.invoke(frame,end);advance.invoke(frame,end+16_000_000L);
  advance.invoke(frame,end+56_000_000L);
  check(retain.getValue()&&adjustment.getValue().equals(new CoverHandoff.ReturnAdjustment(2,-1.5f,0)),
      "a larger outgoing painter in the same left slot cannot override the current cover");
  advance.invoke(frame,end+96_000_000L);
  markReturnDraw(frame,adjustment.getValue(),true);
  advance.invoke(frame,end+112_000_000L);
  check(!retain.getValue()&&adjustment.getValue().equals(new CoverHandoff.ReturnAdjustment(4,-3,0))&&toggles.get()==6,
      "handoff waits for the corrected small cover even when the outgoing node remains attached");
  clear.invoke(frame);
  System.out.println("PASS simultaneous outgoing and returning native nodes");

  var clickedCover=new Rect(173,234,644,705);
  originField.set(frame,originCtor.newInstance(viewport.getValue(),clickedCover,471L*471));
  bounds.set(new Rect(180,242,643,705));
  HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(newCover,root,463*463));
  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,false);
  advance.invoke(frame,end);advance.invoke(frame,end+16_000_000L);
  advance.invoke(frame,end+56_000_000L);
  check(retain.getValue()&&adjustment.getValue().equals(new CoverHandoff.ReturnAdjustment(1.5f,2,-4)),
      "apply the position and size correction together rather than jumping after the native handoff");
  advance.invoke(frame,end+96_000_000L);
  var aligned=adjustment.getValue();
  check(retain.getValue()&&aligned.equals(new CoverHandoff.ReturnAdjustment(3,4,-8)),
      "publish the corrected rectangle before returning to native pixels");
  check(Math.abs(CoverHandoff.fromSlot(clickedCover,650,aligned.sideDelta()).scale()*650-463)<.001f,
      "the final scale uses the visible native cover's long side");
  markReturnDraw(frame,aligned,true);
  advance.invoke(frame,end+112_000_000L);
  check(!retain.getValue()&&toggles.get()==7,"a small size difference no longer forces a timeout");
  clear.invoke(frame);
  System.out.println("PASS recorded 8 px size difference with 3 px horizontal and 4 px vertical center drift");
  var temporaryOrigin=new Rect(236,184,584,532);
  var settledPrimary=new Rect(178,242,642,706);
  originField.set(frame,originCtor.newInstance(viewport.getValue(),temporaryOrigin,464L*464));
  field(type,"coverHandoff").set(frame,CoverHandoff.from(temporaryOrigin,650,1));
  bounds.set(settledPrimary);
  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,true);
  end=start+650_000_000L;
  advance.invoke(frame,start+365_000_000L);
  advance.invoke(frame,start+380_000_000L);advance.invoke(frame,start+396_000_000L);
  advance.invoke(frame,start+476_000_000L);
  check(adjustment.getValue().equals(new CoverHandoff.ReturnAdjustment(0,116,116)),
      "a 75 percent crossfade origin converges to the settled primary slot during retraction");
  advance.invoke(frame,end-16_000_000L);advance.invoke(frame,end);
  markReturnDraw(frame,adjustment.getValue(),true);
  advance.invoke(frame,end+16_000_000L);
  check(!retain.getValue()&&toggles.get()==8,"handoff completes at the restored full size without a timeout");
  clear.invoke(frame);
  System.out.println("PASS return from the recorded 75 percent raised crossfade pose to the settled primary cover");
  // A frozen host scale can produce identical rectangles over many timer ticks.
  // Drive the production Frame with late coordinates, a scaled painter, or no initial origin.
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
  var nativePage=field(type,"nativeLyrics");
  // Compare both ways into the sheet. The playback bar has no measured origin.
  // Delay only the test acknowledgement. Production clocks and handoff
  // conditions stay untouched. A flat phase is a drawing obligation, not a blank.
  for(int ackDelay:new int[]{0,80})for(boolean captured:new boolean[]{false,true})for(int hz:new int[]{30,60,100,120,144,165}){
   nativePage.setBoolean(frame,true);
   field(type,"coverHandoff").set(frame,captured?CoverHandoff.from(settledPrimary,650,1):null);
   originField.set(frame,captured?originCtor.newInstance(viewport.getValue(),settledPrimary,464L*464):null);
   bounds.set(settledPrimary);
   HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(newCover,root,464*464));
   motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
   int before=toggles.get();
   close.invoke(frame,start,(Runnable)toggles::incrementAndGet,true);
   int scans=HostCoverBridge.imageScans,ticks=0;
   var anchor=drawOriginBounds(frame);
   long flatAt=-1,endAt=-1,ackAt=-1,releaseAt=-1;
   for(long elapsed=0;elapsed<900_000_000L&&retain.getValue();elapsed+=Math.round(1_000_000_000d/hz)){
    advance.invoke(frame,start+elapsed);
    ticks++;
    check(toggles.get()==before+1,"native page begins layout immediately, once");
    if(elapsed<140_000_000L)check(HostCoverBridge.imageScans==scans,"no early full-size return scans");
    if(motion.pose().scale()<1){
     var correction=adjustment.getValue();
     check(Math.abs(anchor.getWidth()+correction.sideDelta()-464)<.75f
          &&Math.abs(anchor.getTop()+anchor.getBottom()+2*correction.y()-948)<1.5f
          &&Math.abs(anchor.getLeft()+anchor.getRight()+2*correction.x()-820)<1.5f,
          "correct the measured position and size before the first visible shrink");
    }
    if(flatAt<0&&motion.pose().exposed()==0f)flatAt=elapsed;
    if(endAt<0&&motion.finished())endAt=elapsed;
    if(!retain.getValue()){
     check(ackAt>=0&&elapsed>ackAt,"release before final paint");
     releaseAt=elapsed;
    }else if(motion.finished()&&elapsed-endAt>=ackDelay*1_000_000L){
     if(ackAt<0)ackAt=elapsed;
     markReturnDraw(frame,adjustment.getValue(),true);
    }
   }
   int scansUsed=HostCoverBridge.imageScans-scans;
   check(!retain.getValue()&&motion.finished()&&scansUsed>0&&scansUsed<ticks,
       "measured native handoff at every refresh rate");
   check(flatAt>=0&&flatAt<endAt&&ackAt>=endAt&&releaseAt>ackAt,"invalid return order");
   System.out.println("PASS case return captured="+captured+" hz="+hz+" scans="+scansUsed+" ticks="+ticks+
       " delayedAckMs="+ackDelay+" flatUs="+flatAt/1000+" endUs="+endAt/1000+" ackUs="+ackAt/1000+
       " releaseUs="+releaseAt/1000+" flatToReleaseUs="+(releaseAt-flatAt)/1000);
   clear.invoke(frame);
  }
  // The entering click measured a settled primary slot. The new native painter
  // may be unavailable until after the shrink starts.
  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  originField.set(frame,originCtor.newInstance(viewport.getValue(),settledPrimary,464L*464));
  field(type,"coverHandoff").set(frame,CoverHandoff.from(settledPrimary,650,1));
  nativePage.setBoolean(frame,false);
  HostCoverBridge.nodes=List.of();
  bounds.set(settledPrimary);
  int earlyToggles=toggles.get();
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,true);
  boolean overlapped=false;
  for(int ms=0;ms<=800;ms+=16){
   if(ms==704){
    nativePage.setBoolean(frame,true);
    HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(newCover,root,464*464));
   }
   long stamp=start+ms*1_000_000L;
   advance.invoke(frame,stamp);
   var p=motion.pose();
   if(!nativePage.getBoolean(frame)&&p.exposed()>0&&DiscTransition.coverReturnFraction(p.scale())*(650-464)>=1)overlapped=true;
   if(!nativePage.getBoolean(frame))check(retain.getValue(),"preparation cannot release the painted cover before the host changes pages");
   if(motion.finished()&&retain.getValue())markReturnDraw(frame,adjustment.getValue(),true);
   if(!retain.getValue())break;
  }
  check(overlapped&&toggles.get()==earlyToggles+1&&!retain.getValue(),
      "the measured primary slot starts shrinking behind the last lid frames and hands off once");
  clear.invoke(frame);
  var casePlan=SelfDrawLayout.fitJewelCase(1644,1024,1);
  for(int scenario=0;scenario<4;scenario++){
   boolean knownOrigin=scenario<2;
   int settledAt=scenario%2==1?944:608;
   motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
   originField.set(frame,knownOrigin?originCtor.newInstance(viewport.getValue(),temporaryOrigin,464L*464):null);
   field(type,"coverHandoff").set(frame,knownOrigin?CoverHandoff.from(temporaryOrigin,650,1):null);
   nativePage.setBoolean(frame,false);
   HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(newCover,root,464*464));
   bounds.set(temporaryOrigin);
   int before=toggles.get();
   close.invoke(frame,start,(Runnable)toggles::incrementAndGet,true);
   float smallest=casePlan.side();
   float previousExposure=1;
   boolean crossedHinge=false;
   boolean checkedStaleDraw=false;
   for(int ms=0;ms<=1200;ms+=16){
    if(toggles.get()>before)nativePage.setBoolean(frame,true);
    // One apparently aligned frame, then a scaled plateau, then the actual final native cover.
    bounds.set(ms==544||ms>=settledAt?settledPrimary:temporaryOrigin);
    long stamp=start+ms*1_000_000L;
    advance.invoke(frame,stamp);
    var p=motion.pose();
    var origin=drawOriginBounds(frame);
    var correction=adjustment.getValue();
    float returnProgress=DiscTransition.coverReturnFraction(p.scale());
    float target=origin.getWidth()+correction.sideDelta();
    float width=casePlan.side()+(target-casePlan.side())*returnProgress;
    check(width<=smallest+.75f&&width>=settledPrimary.getWidth()-.75f,
        "no undershoot or reverse scaling while the primary layout catches up");
    smallest=Math.min(smallest,width);
    if(p.exposed()==0&&previousExposure>0){
     var offset=CoverHandoff.translationAt(CoverHandoff.translationFrom(origin,casePlan),correction,returnProgress);
     check(returnProgress>.48f&&offset.x()<-160f&&retain.getValue(),
         "the first flat frame is already visibly smaller and leftward with a late or missing live slot");
     crossedHinge=true;
    }
    previousExposure=p.exposed();
    if(ms<settledAt)check(retain.getValue(),"a transient native rectangle cannot take over");
    if(motion.finished()&&retain.getValue()&&ms>=settledAt+112){
     if(!checkedStaleDraw){
      markReturnDraw(frame,adjustment.getValue(),true);
      var lastDraw=field(type,"drawnReturn");
      var drawn=(CoverHandoff.ReturnFrame)lastDraw.get(frame);
      lastDraw.set(frame,new CoverHandoff.ReturnFrame(drawn.adjustment(),drawn.offset(),drawn.centerX(),drawn.centerY(),348));
      advance.invoke(frame,stamp+1_000_000L);
      check(retain.getValue(),"an old painted size cannot hand off even when the layer position matches");
      checkedStaleDraw=true;
     }
     markReturnDraw(frame,adjustment.getValue(),true);
    }
    if(!retain.getValue())break;
   }
   check(crossedHinge&&checkedStaleDraw&&toggles.get()==before+1&&!retain.getValue()&&Math.abs(smallest-464)<.75f,
       "one native handoff at the drawn size with or without a cached origin");
   clear.invoke(frame);
  }
  System.out.println("PASS uninterrupted closing and leftward shrink with delayed or missing origin, no undershoot, no stale native handoff");

  var empty=androidx.compose.ui.graphics.painter.ColorPainter.class.getConstructor(long.class,
      kotlin.jvm.internal.DefaultConstructorMarker.class).newInstance(androidx.compose.ui.graphics.ColorKt.Color(0xff514c49),null);
  var placeholderSlot=layoutNode(464,null);
  var note=layoutNode(148,placeholderSlot);
  var toolbarIcon=layoutNode(70,null);
  var placeholderBoundsRoot=(LayoutCoordinates)Proxy.newProxyInstance(LayoutCoordinates.class.getClassLoader(),
      new Class[]{LayoutCoordinates.class},(p,m,a)->{
   if(m.getName().equals("isAttached"))return true;
   if(m.getName().equals("localBoundingBoxOf")){
    if(a[0]==placeholderSlot)return settledPrimary;
    if(a[0]==note)return new Rect(336,400,484,548);
    if(a[0]==toolbarIcon)return new Rect(375,820,445,890);
   }
   throw new AssertionError(m);
  });
  field(type,"nativeRoot").set(frame,placeholderBoundsRoot);
  field(type,"viewportRoot").set(frame,placeholderBoundsRoot);
  field(type,"fallbackActive").setBoolean(frame,true);
  field(type,"ownedSource").set(frame,null);
  field(type,"ownedCover").set(frame,null);
  ((MutableState<Object>)field(type,"passPainter").get(frame)).setValue(empty);
  originField.set(frame,null);
  field(type,"coverHandoff").set(frame,null);
  for(boolean painterOnIcon:new boolean[]{false,true}){
   nativePage.setBoolean(frame,true);
   motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
   HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(empty,toolbarIcon,70*70));
   int before=toggles.get();
   close.invoke(frame,start,(Runnable)toggles::incrementAndGet,true);
   boolean startedAtFullSize=false;
   for(int ms=0;ms<=850;ms+=8){
    if(ms==504)HostCoverBridge.nodes=List.of(new HostCoverBridge.Image(empty,toolbarIcon,70*70),
        new HostCoverBridge.Image(empty,painterOnIcon?note:placeholderSlot,painterOnIcon?148*148:464*464));
    advance.invoke(frame,start+ms*1_000_000L);
    var p=motion.pose();
    if(ms==496)startedAtFullSize=p.exposed()==0&&p.scale()==1&&retain.getValue();
    if(motion.finished()&&retain.getValue()){
     var correctedBounds=drawOriginBounds(frame);
     var correction=adjustment.getValue();
     check(Math.abs(correctedBounds.getWidth()+correction.sideDelta()-464)<.75f,
         "align the full 464 px placeholder square, icon="+painterOnIcon+", t="+ms+
             ", anchor="+correctedBounds+", correction="+correction);
     markReturnDraw(frame,correction,true);
    }
    if(!retain.getValue())break;
   }
   check(startedAtFullSize&&!retain.getValue()&&toggles.get()==before+1,
       "late native placeholder geometry is measured and handed off exactly once");
   clear.invoke(frame);
  }
  field(type,"fallbackActive").setBoolean(frame,false);
  field(type,"nativeRoot").set(frame,root);field(type,"viewportRoot").set(frame,root);
  System.out.println("PASS missing-cover return aligns both direct and nested native placeholder sizes and rejects toolbar icons");

  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);
  HostCoverBridge.nodes=List.of();
  nativePage.setBoolean(frame,false);
  int before=toggles.get();
  close.invoke(frame,start,(Runnable)toggles::incrementAndGet,true);
  for(int ms=0;ms<=1500;ms+=16){
   if(toggles.get()>before)nativePage.setBoolean(frame,true);
   advance.invoke(frame,start+ms*1_000_000L);
  }
  check(motion.finished()&&!retain.getValue()&&toggles.get()==before+1,"missing native geometry has a bounded case exit");
  clear.invoke(frame);
  System.out.println("PASS native return uses the painted endpoint and layer position even when draw and timer frames are coalesced");
 }

 private static LayoutCoordinates layoutNode(int side,LayoutCoordinates parent){
  return (LayoutCoordinates)Proxy.newProxyInstance(LayoutCoordinates.class.getClassLoader(),
      new Class[]{LayoutCoordinates.class},(p,m,a)->{
   if(m.getName().equals("isAttached"))return true;
   if(m.getName().equals("getParentLayoutCoordinates"))return parent;
   if(m.getName().startsWith("getSize-"))return ((long)side<<32)|side;
   throw new AssertionError(m);
  });
 }

 private static CoverHandoff.Translation markReturnDraw(Object frame,CoverHandoff.ReturnAdjustment correction,
     boolean layerApplied)throws Exception{
  var type=frame.getClass();
  Rect bounds=drawOriginBounds(frame);
  var plan=SelfDrawLayout.fitJewelCase(1644,1024,1);
  var offset=CoverHandoff.translationAt(CoverHandoff.translationFrom(bounds,plan),correction,1f);
  float scale=CoverHandoff.fromSlot(bounds,plan.side(),correction.sideDelta()).scale();
  field(type,"drawnReturn").set(frame,CoverHandoff.ReturnFrame.painted(plan,scale,correction,offset));
  if(layerApplied)field(type,"appliedCoverTranslation").set(frame,offset);
  return offset;
 }
 private static Rect drawOriginBounds(Object frame)throws Exception{
  var type=frame.getClass();
  var view=((MutableState<?>)field(type,"viewport").get(frame)).getValue();
  var drawOrigin=type.getDeclaredMethod("drawOrigin",view.getClass());drawOrigin.setAccessible(true);
  var slot=drawOrigin.invoke(frame,view);
  var getter=slot.getClass().getDeclaredMethod("bounds");getter.setAccessible(true);
  return (Rect)getter.invoke(slot);
 }
}
