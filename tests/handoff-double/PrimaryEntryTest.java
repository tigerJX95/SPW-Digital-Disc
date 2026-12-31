package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.Composer;
import androidx.compose.runtime.MutableState;
import androidx.compose.ui.geometry.Rect;
import androidx.compose.ui.layout.LayoutCoordinates;
import com.xuncorp.spw.workshop.api.*;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.voxzen.ui.component.PlayerSheetState;
import io.github.tigerjx95.spwcdprobe.SheetStateBinding.ArtworkStage;
import java.lang.reflect.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import static io.github.tigerjx95.spwcdprobe.ContinuousCoverTest.*;

/** Use the plugin's real page and selection code, with controlled native bounds. */
@SuppressWarnings("unchecked")
public final class PrimaryEntryTest {
 private final Object frame;
 private final Class<?> type;
 private final PlayerSheetState sheet=new PlayerSheetState();
 private final Rect left=new Rect(180,235,642,697);
 private final Rect center=new Rect(568,212,1072,716);
 private final AtomicReference<Rect> live=new AtomicReference<>(left);
 private final HostCoverBridge.Decoded painter=new HostCoverBridge.Decoded(new DiscImage());
 private final HostCoverBridge.Image leading,centered;
 private int clicks;
 private final Function0<Unit> toggle=()->{clicks++;return Unit.INSTANCE;};

 private Method method(String name,Class<?>... args)throws Exception{
  var m=type.getDeclaredMethod(name,args);m.setAccessible(true);return m;
 }
 private Object get(String name)throws Exception{return field(type,name).get(frame);}
 private MutableState<Object> state(String name)throws Exception{return (MutableState<Object>)get(name);}
 private LayoutCoordinates node(InvocationHandler handler){
  return (LayoutCoordinates)Proxy.newProxyInstance(type.getClassLoader(),new Class[]{LayoutCoordinates.class},handler);
 }
 PrimaryEntryTest(CdPageProbePlugin plugin)throws Exception{
  type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var constructor=type.getDeclaredConstructors()[0];constructor.setAccessible(true);
  frame=constructor.newInstance(plugin);
  field(type,"sheet").set(frame,sheet);
  var c=state("viewport").getValue().getClass().getDeclaredConstructors()[0];c.setAccessible(true);
  state("viewport").setValue(c.newInstance(1640,1024));
  var outgoing=node((p,m,a)->true);
  var root=node((p,m,a)->switch(m.getName()){
   case "isAttached" -> true;
   case "localBoundingBoxOf" -> a[0]==outgoing?center:live.get();
   default -> throw new AssertionError(m);
  });
  for(String name:List.of("nativeRoot","viewportRoot"))field(type,name).set(frame,root);
  leading=new HostCoverBridge.Image(painter,root,462L*462);
  centered=new HostCoverBridge.Image(painter,outgoing,504L*504);
  HostCoverBridge.nodes=List.of(leading);
 }
 private void page(boolean lyrics,boolean settled)throws Exception{
  sheet.expanded=settled;
  var stage=SheetStateBinding.current().artworkStage(sheet);
  var sideEffect=new AtomicReference<Function0<Unit>>();
  var composer=(Composer)Proxy.newProxyInstance(type.getClassLoader(),new Class[]{Composer.class},(p,m,a)->{
   if(!m.getName().equals("recordSideEffect"))throw new AssertionError(m);
   sideEffect.set((Function0<Unit>)a[0]);return null;
  });
  method("bindCoverPage",boolean.class,boolean.class,ArtworkStage.class,Function0.class,Composer.class)
      .invoke(frame,lyrics,true,stage,toggle,composer);
  method("syncVisibility",boolean.class).invoke(frame,method("presentationVisible").invoke(frame));
  method("sheetCover",ArtworkStage.class).invoke(frame,stage);
  if(sideEffect.get()!=null){
   check(clicks==0,"a composition must not navigate before commit");
   sideEffect.get().invoke();
   sideEffect.get().invoke();
  }
 }
 private Rect origin()throws Exception{
  Object o=get("coverOrigin");
  return o==null?null:(Rect)field(o.getClass(),"bounds").get(o);
 }
 private void click()throws Exception{
  method("onCoverClick").invoke(frame);
  check(clicks==1,"a click must forward exactly once");
 }
 private void duplicate()throws Exception{
  page(true,true);
  HostCoverBridge.nodes=List.of(centered,leading);
  click();page(false,true);
  check(left.equals(origin()),"larger outgoing centered node chosen as primary origin: "+origin());
 }
 private void settling(boolean fallback)throws Exception{
  page(true,false);
  if(fallback){
   long ticket=(long)method("primaryPress",float.class,float.class).invoke(frame,240f,290f);
   check(ticket>=0,"cover hit during expansion");
   method("unhandledRelease",long.class,float.class,float.class).invoke(frame,ticket,240f,290f);
  }else method("onCoverClick").invoke(frame);
  check(clicks==1&&left.equals(origin()),"forward the primary click in the release event");
  Rect corrected=new Rect(195,235,657,697);
  live.set(corrected);page(false,false);
  check(corrected.equals(origin()),"handoff kept the pre-layout position: "+origin());
  check((boolean)method("presentationVisible").invoke(frame),"click must admit the Canvas before settling");
  check(Boolean.TRUE.equals(state("keepPrimaryCover").getValue()),"the native slot stays left during handoff");
  var motion=(DiscTransition)get("motion");
  var now=1_000_000_000L;
  motion.ready(now);motion.tick(now+90_000_000L);
  var pose=motion.pose();
  check(pose.scale()>DiscTransition.COVER_START_SCALE,"enlarging before the sheet settles");
  state("keepPrimaryCover").setValue(false);
  var layout=method("useLeadingLayout",boolean.class,boolean.class);
  check((boolean)layout.invoke(frame,false,true),"no competing centered slot after the first draw");
  page(false,true);
  check(motion.pose().equals(pose)&&motion.entryAnimating(),"settling must not restart the active animation");
  check(clicks==1&&corrected.equals(origin()),"no replay or drift when the sheet settles");
  check(!(boolean)layout.invoke(frame,false,false),"hidden Canvas must not override the host");
  sheet.target=false;page(false,false);
  check(!(boolean)method("presentationVisible").invoke(frame)&&origin()==null,"collapse clears early ownership");
 }
 private void restored(boolean fallback)throws Exception{
  field(type,"secondary").setBoolean(frame,true);
  page(false,false);
  check(!(boolean)method("presentationVisible").invoke(frame),"passive expansion waits");
  if(fallback){
   long ticket=(long)method("primaryPress",float.class,float.class).invoke(frame,240f,290f);
   check(ticket>=0,"hit restored sleeve");
   method("unhandledRelease",long.class,float.class,float.class).invoke(frame,ticket,240f,290f);
  }else method("onBarCoverClick").invoke(frame);
  page(false,false);
  check(clicks==0&&left.equals(origin())&&(boolean)method("presentationVisible").invoke(frame),"resume without switching back");
  var motion=(DiscTransition)get("motion");
  motion.ready(1_000_000_000L);motion.tick(1_110_000_000L);
  check(motion.phase()==DiscTransition.Phase.COVER,"manual restored click uses the primary animation lead");
  page(false,true);
  check(clicks==0&&motion.phase()==DiscTransition.Phase.COVER,"settling keeps one running entry");
 }

 private static MediaItem song(String path,int number){
  return new MediaItem("a","b","c","d",path,"1",2020,"",number,120000,false,true);
 }
 static String cue(long start)throws Exception{
  var hash=java.security.MessageDigest.getInstance("SHA-256").digest("sample.flac".getBytes(java.nio.charset.StandardCharsets.UTF_8));
  return java.util.HexFormat.of().formatHex(hash)+":"+start+":1";
 }
 static DiscSettings.Values layout(DiscMotionStyle style,DiscSettings.Packaging pack){
  var d=DiscSettings.DEFAULT;
  return new DiscSettings.Values(100,false,true,d.appearance(),d.motionSpeed(),d.rotationSpeed(),
      d.lookupOrder(),d.trimCover(),d.albumStyles(),d.albumFramings(),style,pack);
 }
 private void resume(CdPageProbePlugin plugin,DiscMotionStyle style,DiscSettings.Packaging pack,String mode)throws Exception{
  var values=(MutableState<DiscSettings.Values>)field(plugin.getClass(),"displaySettings").get(plugin);
  values.setValue(layout(style,pack));
  var current=new AtomicReference<>(song("sample.flac",1001));
  var sample=new CurrentPlayback(current::get);
  sample.sample();field(plugin.getClass(),"currentPlayback").set(plugin,sample);
  boolean boxed=style==DiscMotionStyle.JEWEL_CASE;
  boolean cue=mode.startsWith("cue");
  if(cue)System.setProperty(CuePlaybackTrack.PROPERTY,cue(0));else System.clearProperty(CuePlaybackTrack.PROPERTY);
  page(true,true);click();page(false,true);
  var motion=(DiscTransition)get("motion");
  long t=1_000_000_000L;
  motion.ready(t);motion.tick(t+(mode.equals("partial")?390_000_000L:2_000_000_000L));
  var end=motion.pose();
  state("pose").setValue(end);
  if(cue)((CuePlaybackTrack)get("cueTrack")).changed("sample.flac",cue(0));
  if(boxed){
   state("caseFrame").setValue(cue?0L:-1L);
   state("caseCurrent").setValue(current.get());
   state("caseAlbum").setValue(JewelCaseBooklet.group(current.get(),List.of(),true));
  }
  field(type,"paintedSpinAngle").set(frame,57.5f);
  var acknowledge=method("paintedOpen",MediaItem.class,int.class);
  if(!mode.equals("unpainted")&&!mode.equals("partial"))acknowledge.invoke(frame,current.get(),100);
  if(mode.equals("closing"))motion.close(3_000_000_000L,()->{},true,true);
  if(mode.equals("orbit"))state("orbitShown").setValue(true);
  var saved=method("canRestoreOpen");
  sheet.target=false;page(false,true);
  check(!(boolean)method("presentationVisible").invoke(frame),"never open on the way down");
  page(false,false);
  check(motion.phase()==DiscTransition.Phase.IDLE&&state("passPainter").getValue()==null
      &&get("ownedCover")==null&&state("caseAlbum").getValue()==null,"release native resources and live booklet");
  switch(mode){
   case "change" -> current.set(song("b.flac",1002));
   case "disc" -> current.set(song("sample.flac",2001));
   case "cueChange" -> System.setProperty(CuePlaybackTrack.PROPERTY,cue(1234));
   case "cueGone" -> System.clearProperty(CuePlaybackTrack.PROPERTY);
   case "layout" -> values.setValue(layout(boxed?style:DiscMotionStyle.JEWEL_CASE,
       pack==DiscSettings.Packaging.JEWEL?DiscSettings.Packaging.GATEFOLD:DiscSettings.Packaging.JEWEL));
   case "missing" -> current.set(null);
   case "native" -> method("restoreNative").invoke(frame);
  }
  sample.sample();
  boolean direct=List.of("same","cueSame","skipMoving","beforePaint","resize","quickReturn",
      "noTravel","lateAnchors","reverse").contains(mode);
  check((boolean)saved.invoke(frame)==direct,"eligibility "+style+" "+mode);
  if(mode.equals("native"))return;
  var originalPanel=sheet.panel;
  if(mode.equals("noTravel")||mode.equals("lateAnchors"))sheet.panel=null;
  sheet.target=true;page(false,mode.equals("skipMoving"));
  if(sheet.panel==null){
   check(!(boolean)method("presentationVisible").invoke(frame)&&get("savedOpen")!=null
       &&motion.phase()==DiscTransition.Phase.IDLE,"no early page or lost pose without panel travel");
   if(mode.equals("lateAnchors"))sheet.panel=originalPanel;
   page(false,mode.equals("noTravel"));
  }
  if(mode.equals("reverse")){
   check(motion.phase()==DiscTransition.Phase.OPEN,"resume before reverse");
   sheet.target=false;page(false,false);
   check(get("savedOpen")!=null&&motion.phase()==DiscTransition.Phase.IDLE,"cancel before first paint");
   sheet.target=true;page(false,false);
  }
  if(!direct){
   check(!(boolean)method("presentationVisible").invoke(frame),"ineligible restore waits "+mode);
   page(false,true);
   check(motion.phase()==DiscTransition.Phase.WAITING&&motion.pose().exposed()==0,"normal entry required "+mode);
   motion.ready(7_000_000_000L);
   check(motion.style()==values.getValue().motionStyle(),"new selection "+mode);
   check(motion.phase()==(motion.style()==DiscMotionStyle.JEWEL_CASE?DiscTransition.Phase.OPENING:DiscTransition.Phase.COVER),"fresh choreography "+mode);
   return;
  }
  check(motion.phase()==DiscTransition.Phase.OPEN&&end.equals(state("pose").getValue())
      &&get("entryTiming")==null&&get("entryClockOwner")==null,"first pose fully open, no entry clock "+mode);
  check((float)state("rotationAngle").getValue()==57.5f,"keep last displayed spin");
  check(!Boolean.TRUE.equals(state("caseControlsReady").getValue()),"no controls before the first paint");
  if(mode.equals("beforePaint")){
   current.set(song("new.flac",1003));sample.sample();
   check(!(boolean)method("validateRestore").invoke(frame),"no stale first paint");
   page(false,true);
   check(motion.phase()==DiscTransition.Phase.WAITING&&get("restoring")==null,"fall back to the normal entry");
   return;
  }
  if(boxed){
   var preview=((OpenDiscPage)get("restoring")).preview();
   check(preview.rows().size()==1&&preview.albumQueue()==null&&preview.globalQueue()==null&&preview.cue()==null,
       "resume preview is print-only");
  }
  var newSlot=new Rect(164,223,626,685);live.set(newSlot);
  field(type,"suppressionApplied").setBoolean(frame,true);
  state("passPainter").setValue(painter);
  field(type,"ownedCover").set(frame,painter.pixels());
  acknowledge.invoke(frame,current.get(),100);
  check(state("caseControlsReady").getValue().equals(boxed),"case controls enabled after open paint");
  method("onNativeCoverClick").invoke(frame);
  check(clicks==1&&motion.phase()==DiscTransition.Phase.OPEN,"old release cannot close the new Canvas");
  if(!mode.equals("quickReturn")){
   page(false,true);method("measureBarSlot").invoke(frame);
   if(mode.equals("resize")){
    var c=state("viewport").getValue().getClass().getDeclaredConstructors()[0];c.setAccessible(true);
    state("viewport").setValue(c.newInstance(1760,1100));newSlot=new Rect(208,275,670,737);live.set(newSlot);
    method("measureBarSlot").invoke(frame);
   }
   var origin=state("barSlot").getValue();
   check(origin!=null&&newSlot.equals(field(origin.getClass(),"bounds").get(origin)),"re-measure return slot");
   check(motion.phase()==DiscTransition.Phase.OPEN&&motion.pose().equals(end)&&clicks==1,"no replay at SETTLED");
  }
  method("onCoverClick").invoke(frame);
  check(motion.closing()&&state("barSlot").getValue()!=null&&get("savedOpen")==null,"real click returns to native cover");
 }
 static void resumeMatrix(CdPageProbePlugin plugin)throws Exception{
  String original=CuePlaybackTrack.snapshot();
  var field=field(plugin.getClass(),"currentPlayback");var old=field.get(plugin);
  var settings=(MutableState<DiscSettings.Values>)field(plugin.getClass(),"displaySettings").get(plugin);
  var oldSettings=settings.getValue();int tests=0;
  try{
   for(var style:DiscMotionStyle.values())for(var pack:DiscSettings.Packaging.values()){
    if(style!=DiscMotionStyle.JEWEL_CASE&&pack!=DiscSettings.Packaging.JEWEL)continue;
    for(String mode:List.of("same","cueSame","skipMoving","beforePaint","resize","quickReturn","noTravel","lateAnchors","reverse",
        "change","disc","cueChange","cueGone","layout","missing","native","partial","closing","orbit","unpainted")){
     new PrimaryEntryTest(plugin).resume(plugin,style,pack,mode);tests++;
    }
   }
   System.out.println("PASS "+tests+" open disc page, playback identity, restored layout and cancellation checks");
  }finally{
   field.set(plugin,old);settings.setValue(oldSettings);
   if(original==null)System.clearProperty(CuePlaybackTrack.PROPERTY);else System.setProperty(CuePlaybackTrack.PROPERTY,original);
  }
 }
 public static void main(String[] args)throws Exception{
  var p=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.21.0",Channel.Steam));
  ((MutableState<Boolean>)field(p.getClass(),"enabled").get(p)).setValue(true);
  var sample=new CurrentPlayback(()->new PlaybackExtensionPoint.MediaItem("a","b","c","d","sample.flac","1",2020,"",0,0,false,true));
  sample.sample();field(p.getClass(),"currentPlayback").set(p,sample);
  var saved=HostCoverBridge.nodes;
  try{
   if(args.length==0||args[0].equals("duplicate"))new PrimaryEntryTest(p).duplicate();
   if(args.length==0||args[0].equals("resume"))resumeMatrix(p);
   if(args.length==0||args[0].equals("return-hover"))ReturnHoverTest.run(p);
   if(args.length==0||args[0].equals("settling")){
    new PrimaryEntryTest(p).settling(false);
    new PrimaryEntryTest(p).settling(true);
    new PrimaryEntryTest(p).restored(false);
    new PrimaryEntryTest(p).restored(true);
   }
   System.out.println("PASS primary cover slot selection, immediate release, measured origin, restored click and continuous entry");
  }finally{
   HostCoverBridge.nodes=saved;sample.close();
   ((java.util.concurrent.ExecutorService)field(p.getClass(),"logWriter").get(p)).shutdown();
  }
 }
}
