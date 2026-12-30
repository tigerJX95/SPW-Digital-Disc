package io.github.tigerjx95.spwcdprobe;

import androidx.compose.foundation.CanvasKt;
import androidx.compose.foundation.layout.*;
import androidx.compose.runtime.*;
import androidx.compose.ui.*;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.layout.OnGloballyPositionedModifierKt;
import androidx.compose.ui.unit.DensityKt;
import com.xuncorp.spw.workshop.api.*;
import com.xuncorp.voxzen.ui.component.PlayerSheetState;
import io.github.tigerjx95.spwcdprobe.SheetStateBinding.ArtworkStage;
import java.lang.reflect.Method;
import java.util.Arrays;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import static io.github.tigerjx95.spwcdprobe.ContinuousCoverTest.field;

/** Exercise production page routing in a desktop scene with a synthetic sheet and host toggle. */
@SuppressWarnings({"deprecation","unchecked"})
public final class CoverClickSceneTest extends BookletInputTest {
 final CdPageProbePlugin plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.MS));
 final Class<?> type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
 final Object frame;
 final MutableState<Boolean> enabled,retain;
 final MutableState<Boolean> lyrics=SnapshotStateKt.mutableStateOf(true,SnapshotStateKt.structuralEqualityPolicy());
 final MutableState<Integer> revision=SnapshotStateKt.mutableStateOf(0,SnapshotStateKt.structuralEqualityPolicy());
 final DiscTransition motion;
 final HostCoverBridge.Decoded artwork=new HostCoverBridge.Decoded(new DiscImage());
 boolean replace,observe=true,otherControl;
 int underlying,otherClicks;
 boolean inspectResume;
 final java.util.List<DiscTransition.Pose> visiblePoses=new java.util.ArrayList<>();
 final PlayerSheetState sheet=new PlayerSheetState();
 final Method bind,visibility,sync,clickable;
 final Function0<Unit> click;
 int forwarded,callbackRevision=-1;
 CoverClickSceneTest()throws Exception{
  enabled=(MutableState<Boolean>)field(plugin.getClass(),"enabled").get(plugin);
  enabled.setValue(true);
  var sample=new CurrentPlayback(()->new PlaybackExtensionPoint.MediaItem("title","artist","album","artist","sample.flac","1",2020,"",0,0,false,true));
  sample.sample(); // No polling worker is started in this fixture.
  field(plugin.getClass(),"currentPlayback").set(plugin,sample);
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);frame=ctor.newInstance(plugin);
  field(type,"sheet").set(frame,sheet);
  var view=(MutableState<Object>)field(type,"viewport").get(frame);
  var viewCtor=view.getValue().getClass().getDeclaredConstructors()[0];viewCtor.setAccessible(true);
  view.setValue(viewCtor.newInstance(320,260));
  retain=(MutableState<Boolean>)field(type,"retainingReturn").get(frame);
  motion=(DiscTransition)field(type,"motion").get(frame);
  bind=method("bindCoverPage",boolean.class,boolean.class,ArtworkStage.class,Function0.class,Composer.class);
  visibility=method("presentationVisible");sync=method("syncVisibility",boolean.class);
  click=(Function0<Unit>)field(type,"coverClick").get(frame);
  clickable=Arrays.stream(Class.forName("com.moriafly.salt.ui.ClickableKt").getMethods())
      .filter(m->m.getName().startsWith("noRippleClickable-")&&m.getParameterCount()==5).findFirst().orElseThrow();
 }
 Method method(String name,Class<?>...args)throws Exception{
  var m=type.getDeclaredMethod(name,args);m.setAccessible(true);return m;
 }
 void returning(DiscMotionStyle style,boolean finished)throws Exception{
  field(type,"secondary").setBoolean(frame,true);retain.setValue(true);
  ((MutableState<Boolean>)field(type,"preparingNativeReturn").get(frame)).setValue(true);
  ((RevealCycle)field(type,"revealCycle").get(frame)).sample(true);
  motion.setStyle(style);motion.enter();motion.ready(1_000_000_000L);motion.tick(2_000_000_000L);
  motion.close(2_000_000_000L,()->{},true,true);
  motion.tick(finished?2_660_000_000L:2_100_000_000L);
  check(motion.finished()==finished,"invalid return fixture");
 }
 void start(){
  scene=new ImageComposeScene(320,260,DensityKt.Density(1,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(composer,flags)->{
   try{
    int version=revision.getValue();
    Function0<Unit> toggle=()->{
     forwarded++;callbackRevision=version;lyrics.setValue(!lyrics.getValue());return Unit.INSTANCE;
    };
    var stage=SheetStateBinding.current().artworkStage(sheet);
    boolean primary=(boolean)bind.invoke(frame,lyrics.getValue(),true,stage,toggle,composer);
    sync.invoke(frame,visibility.invoke(frame));
    method("sheetCover",ArtworkStage.class).invoke(frame,stage);
    var root=OnGloballyPositionedModifierKt.onGloballyPositioned(SizeKt.fillMaxSize(Modifier.Companion,1f),coords->{
     try{field(type,"viewportRoot").set(frame,coords);field(type,"nativeRoot").set(frame,coords);}catch(Exception e){throw new AssertionError(e);}
     return Unit.INSTANCE;
    });
    boolean bar=(boolean)method("barCoverVisible").invoke(frame);
    if((primary||bar)&&observe&&stage!=ArtworkStage.HIDDEN)
     root=PrimaryCoverInput.observePrimaryCover(root,(PrimaryCoverEvents)frame);
    var button=CanvasWidget.modifier(new SelfDrawLayout(210,190,60,60,60,true),1,()->{underlying++;return Unit.INSTANCE;});
    CanvasKt.Canvas(button,scope->Unit.INSTANCE,composer,0);
    BoxKt.Box(root,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
     try{
      var plan=new SelfDrawLayout(20,20,160,160,160,true);
      Function0<Unit> action=otherControl?()->{otherClicks++;return Unit.INSTANCE;}:primary||bar?
          (Function0<Unit>)field(type,bar?"barCoverClick":"nativeCoverClick").get(frame):click;
      Modifier target=primary||bar
        ?(Modifier)clickable.invoke(null,CanvasWidget.surface(plan,1,layer->Unit.INSTANCE),true,null,null,action)
        :CanvasWidget.modifier(plan,1,click);
      target=OnGloballyPositionedModifierKt.onGloballyPositioned(target,coords->{
       HostCoverBridge.nodes=java.util.List.of(new HostCoverBridge.Image(artwork,coords,160L*160));
       return Unit.INSTANCE;
      });
      cc.startReplaceGroup(0x4531+(replace?version:0));
      CanvasKt.Canvas(target,scope->{
       if(inspectResume&&!primary&&!bar)visiblePoses.add(motion.pose());
       return Unit.INSTANCE;
      },cc,0);
      cc.endReplaceGroup();
     }catch(Exception e){throw new AssertionError(e);}
     return Unit.INSTANCE;
    },composer,0,0);
   }catch(Exception e){throw new AssertionError(e);}
   return Unit.INSTANCE;
  });
  paint();paint();
 }
 void returnedPointer()throws Exception{
  start();
  try{
   var hover=method("nativeHoverAllowed",boolean.class);
   var hide=method("setNativeOwnerHidden",boolean.class);
   var slot=method("tryCoverOrigin").invoke(frame);
   check(slot!=null,"native leading slot");
   hide.invoke(frame,true);
   field(type,"hoverResumeSlot").set(frame,slot);
   method("restoreNative").invoke(frame);
   paint();
   send("Move",244,224,false,0);paint();
   check(!(boolean)hover.invoke(frame,true),"moving outside must not wake a stale native hover");
   send("Move",84,80,false,0);send("Move",83,80,false,0);paint();
   check((boolean)hover.invoke(frame,true)&&!(boolean)hover.invoke(frame,false),"real cover move respects host setting");
   check(forwarded==0&&underlying==0,"hover must not navigate");
   click(80,80);paint();
   check(forwarded==1&&!lyrics.getValue(),"primary click must still work on first try after the return");
  }finally{scene.close();}
 }
 void settled(boolean replace,boolean observe)throws Exception{
  this.replace=replace;this.observe=observe;
  start();
  try{
   click(240,220);check(forwarded==0&&underlying==1,"allow clickable siblings outside the artwork");
   send("Press",80,80,true,0);revision.setValue(1);paint();send("Release",80,80,false,0);paint();
   if(!observe&&replace){
    check(forwarded==0&&lyrics.getValue(),"control with detached native button loses its release");
    return;
   }
   check(forwarded==1&&callbackRevision==1&&!lyrics.getValue(),"primary release once, replaced="+replace+" count="+forwarded);
   check(motion.phase()==DiscTransition.Phase.WAITING,"new page armed for artwork");
  }finally{scene.close();}
 }
 void opening(boolean settleBeforeRelease)throws Exception{
  replace=true;sheet.expanded=false;start();
  try{
   send("Press",80,80,true,0);
   sheet.expanded=settleBeforeRelease;revision.setValue(1);paint();
   send("Release",80,80,false,0);paint();
   if(!settleBeforeRelease){
    check(forwarded==1&&!lyrics.getValue()&&(boolean)visibility.invoke(frame),"release must trigger entry while expanding");
    sheet.expanded=true;revision.setValue(2);paint();paint();
   }
   check(forwarded==1&&!lyrics.getValue(),"one click during sheet expansion");
   check((boolean)visibility.invoke(frame)&&motion.phase()==DiscTransition.Phase.WAITING,"one fresh entry after expansion");
  }finally{scene.close();}
 }
 void early(boolean restored,String mode)throws Exception{
  sheet.expanded=false;
  if(restored){
   lyrics.setValue(false);
   field(type,"secondary").setBoolean(frame,true);
  }
  start();
  int expected=restored?0:1;
  try{
   check(!(boolean)visibility.invoke(frame),"a passive opening should wait");
   if(mode.equals("passive")){
    sheet.expanded=true;revision.setValue(1);paint();paint();
    check(forwarded==0&&(boolean)visibility.invoke(frame)==restored,"passive expansion follows the host");
    return;
   }
   if(mode.equals("replace")){
    replace=true;send("Press",80,80,true,0);revision.setValue(1);paint();send("Release",80,80,false,0);
   }else click(80,80);
   paint();
   check(forwarded==expected&&!lyrics.getValue()&&(boolean)visibility.invoke(frame),"early "+mode+" restored="+restored);
   check(motion.phase()==DiscTransition.Phase.WAITING,"one presentation armed immediately");
   if(mode.equals("repeat"))click(80,80);
   if(mode.equals("stale"))((Function0<Unit>)field(type,"barCoverClick").get(frame)).invoke();
   check(forwarded==expected&&!lyrics.getValue(),"no return before first paint");
   for(int i=2;i<=4;i++){revision.setValue(i);paint();}
   switch(mode){
    case "collapse" -> sheet.target=false;
    case "minimize" -> method("holdWindowPresentation",boolean.class,long.class).invoke(frame,true,1L);
    case "disabled" -> enabled.setValue(false);
    case "host" -> lyrics.setValue(true);
    case "disallowed" -> field(type,"renderAllowed").setBoolean(frame,false);
    default -> sheet.expanded=true;
   }
   revision.setValue(6);paint();paint();paint();
   boolean active=mode.equals("once")||mode.equals("repeat")||mode.equals("stale")||mode.equals("replace");
   check(forwarded==expected,"no deferred host toggle "+mode);
   check((boolean)visibility.invoke(frame)==active,"visibility "+mode);
   check(!((MutableState<Boolean>)field(type,"clickedExpansion").get(frame)).getValue(),"clear override "+mode);
   if(active)check(motion.phase()==DiscTransition.Phase.WAITING,"no premature animation without a drawn frame");
  }finally{scene.close();}
 }
 void barAcrossSettle()throws Exception{
  sheet.expanded=false;lyrics.setValue(false);field(type,"secondary").setBoolean(frame,true);
  start();
  try{
   send("Press",80,80,true,0);
   sheet.expanded=true;revision.setValue(1);paint();
   field(type,"suppressionApplied").setBoolean(frame,true);
   ((MutableState<Boolean>)field(type,"keepPrimaryCover").get(frame)).setValue(false);
   field(type,"openingFromBar").setBoolean(frame,false);
   send("Release",80,80,false,0);paint();
   ((Function0<Unit>)field(type,"nativeCoverClick").get(frame)).invoke();
   check(forwarded==0&&!lyrics.getValue()&&!motion.closing()&&!motion.finished(),"stale native release closed a new Canvas");
   click.invoke();
   check(forwarded==1||motion.closing()||motion.finished(),"a fresh Canvas click must still return");
  }finally{scene.close();}
 }
 void reject(String mode)throws Exception{
  otherControl=mode.equals("consumed");replace=!otherControl;start();
  try{
   send("Press",80,80,true,0);
   if(mode.equals("hidden"))sheet.expanded=sheet.target=false;
   revision.setValue(1);paint();
   switch(mode){
    case "drag" -> {send("Move",130,105,true,0);send("Move",80,80,true,0);}
    case "wheel" -> send("Scroll",80,80,true,1);
    case "held" -> time+=2000;
    case "image-gone" -> HostCoverBridge.nodes=java.util.List.of();
    case "disabled" -> enabled.setValue(false);
    case "superseded" -> field(type,"coverClickSerial").setLong(frame,1);
   }
   send("Release",80,80,false,0);paint();
   check(forwarded==0&&lyrics.getValue(),"ignore "+mode+" instead of opening");
   if(otherControl)check(otherClicks==1,"respect a different consumed action on the same area");
  }finally{scene.close();}
 }
 void exercise(DiscMotionStyle style,String mode)throws Exception{
  boolean moving=mode.equals("moving");
  returning(style,!moving);start();
  try{
   click(80,80);
   if(mode.equals("repeat"))click(80,80);
   check(forwarded==0,"do not reverse a return before commit");
   check(field(type,"reopenAfterReturn").getBoolean(frame)!=moving,"guard actual motion only");
   if(moving)motion.tick(2_660_000_000L);
   if(mode.equals("minimize"))method("holdWindowPresentation",boolean.class,long.class).invoke(frame,true,3_000_000_000L);
   if(mode.equals("hidden"))sync.invoke(frame,false);
   if(mode.equals("disabled"))enabled.setValue(false);
   if(mode.equals("detached"))field(type,"viewportRoot").set(frame,null);
   revision.setValue(2);retain.setValue(false);paint();paint();paint();
   boolean reopen=mode.equals("once")||mode.equals("repeat");
   check(forwarded==(reopen?1:0)&&lyrics.getValue()!=reopen,style+" "+mode+" forwarded="+forwarded);
   check(!field(type,"reopenAfterReturn").getBoolean(frame),"no queued click after commit or cancellation");
   if(reopen)check(callbackRevision==2&&motion.phase()==DiscTransition.Phase.WAITING,"committed callback and fresh entry");
  }finally{scene.close();}
 }
 // The sheet and draw acknowledgements are controlled, the frame routing,
 // Compose scheduling, pointer target and click handler are the production ones.
 void reopen(DiscMotionStyle style,DiscSettings.Packaging pack)throws Exception{
  ((MutableState<DiscSettings.Values>)field(plugin.getClass(),"displaySettings").get(plugin))
      .setValue(PrimaryEntryTest.layout(style,pack));
  var playback=(CurrentPlayback)field(plugin.getClass(),"currentPlayback").get(plugin);
  var item=playback.latest().item();
  var painted=method("paintedOpen",PlaybackExtensionPoint.MediaItem.class,int.class);
  var pose=(MutableState<DiscTransition.Pose>)field(type,"pose").get(frame);
  var suppressed=field(type,"suppressionApplied");
  var pass=(MutableState<Object>)field(type,"passPainter").get(frame);
  lyrics.setValue(false);field(type,"secondary").setBoolean(frame,true);
  field(type,"observedSong").set(frame,item.getPath());
  start();
  try{
   motion.ready(1_000_000_000L);motion.tick(3_000_000_000L);
   check(motion.phase()==DiscTransition.Phase.OPEN,"initial disc opened");
   var end=motion.pose();pose.setValue(end);
   suppressed.setBoolean(frame,true);pass.setValue(artwork);painted.invoke(frame,item,100);
   for(int i=0;i<10;i++){
    sheet.target=false;revision.setValue(4*i+1);paint();
    check(!(boolean)visibility.invoke(frame),"no takeover on the way down");
    sheet.expanded=false;revision.setValue(4*i+2);paint();
    check(motion.phase()==DiscTransition.Phase.IDLE&&pass.getValue()==null,"hidden page released");
    visiblePoses.clear();inspectResume=true;
    sheet.target=true;revision.setValue(4*i+3);paint();paint();
    check((boolean)visibility.invoke(frame)&&motion.phase()==DiscTransition.Phase.OPEN,"open while expanding");
    check(!visiblePoses.isEmpty()&&visiblePoses.stream().allMatch(end::equals),"first visible pose "+visiblePoses);
    suppressed.setBoolean(frame,true);pass.setValue(artwork);painted.invoke(frame,item,100);
    ((Function0<Unit>)field(type,"nativeCoverClick").get(frame)).invoke();
    sheet.expanded=true;revision.setValue(4*i+4);paint();paint();
    check(visiblePoses.stream().allMatch(end::equals)&&forwarded==0&&motion.phase()==DiscTransition.Phase.OPEN,
        "stale release or settled frame restarted entry");
    inspectResume=false;
   }
   click(80,80);paint();
   check(motion.closing()||forwarded==1,"fresh click after ten restores must retract");
  }finally{scene.close();}
 }
 public static void main(String...args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  new CoverClickSceneTest().returnedPointer();
  new CoverClickSceneTest().settled(true,false);
  new CoverClickSceneTest().settled(false,true);
  new CoverClickSceneTest().settled(true,true);
  new CoverClickSceneTest().opening(true);
  new CoverClickSceneTest().opening(false);
  for(boolean restored:new boolean[]{false,true})
   for(String mode:new String[]{"once","repeat","collapse","minimize","disabled","host","disallowed","replace","stale","passive"})
    new CoverClickSceneTest().early(restored,mode);
  new CoverClickSceneTest().barAcrossSettle();
  for(var style:DiscMotionStyle.values()){
   new CoverClickSceneTest().reopen(style,DiscSettings.Packaging.JEWEL);
   if(style==DiscMotionStyle.JEWEL_CASE)new CoverClickSceneTest().reopen(style,DiscSettings.Packaging.GATEFOLD);
  }
  System.out.println("PASS 40 consecutive desktop Compose reopen cycles across slide, roll and both cases");
  for(String mode:new String[]{"consumed","drag","wheel","held","hidden","image-gone","disabled","superseded"})
   new CoverClickSceneTest().reject(mode);
  for(var style:DiscMotionStyle.values())
   for(String mode:new String[]{"once","repeat","moving","hidden","minimize","disabled","detached"})
    new CoverClickSceneTest().exercise(style,mode);
  System.out.println("PASS 55 desktop Compose cover click scenarios including restored sheet, instant entry, passive opening, release across recomposition, one-shot return and cancellation");
 }
}
