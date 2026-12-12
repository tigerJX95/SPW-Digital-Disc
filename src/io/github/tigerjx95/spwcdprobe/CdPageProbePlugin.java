package io.github.tigerjx95.spwcdprobe;
import androidx.compose.runtime.*;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.Alignment;
import androidx.compose.ui.awt.LocalAwtWindowKt;
import androidx.compose.ui.draw.DrawModifierKt;
import androidx.compose.ui.geometry.Rect;
import androidx.compose.ui.layout.*;
import androidx.compose.ui.platform.CompositionLocalsKt;
import androidx.compose.ui.semantics.SemanticsModifierKt;
import androidx.compose.ui.semantics.SemanticsPropertiesKt;
import androidx.compose.ui.unit.Density;
import androidx.compose.foundation.CanvasKt;
import androidx.compose.foundation.layout.*;
import androidx.compose.material.icons.Icons;
import androidx.compose.material.icons.outlined.ChevronLeftKt;
import androidx.compose.material.icons.outlined.ChevronRightKt;
import androidx.compose.material.icons.outlined.CollectionsKt;
import androidx.compose.material.icons.outlined.ImageKt;
import androidx.compose.material.icons.outlined.ListKt;
import androidx.compose.material.icons.rounded.RefreshKt;
import androidx.compose.ui.graphics.vector.ImageVector;
import com.xuncorp.spw.workshop.api.*;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.spw.workshop.api.hook.*;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl;
import com.xuncorp.voxzen.ui.component.PlayerSheetState;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.jvm.functions.Function0;
import java.lang.ref.WeakReference;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Replaces the cover DISPLAY layer with a separately measured sibling Canvas. */
public final class CdPageProbePlugin extends SpwPlugin {
 private HostBindings host;
 private final CoverAvailability coverAvailability=new CoverAvailability();
 private volatile HostCoverStatus coverStatus;
 private boolean coverStatusAttempted;
 private volatile CurrentPlayback currentPlayback;
 private volatile PlayingCoverPreview playingPreview;

 private final List<HookHandle> handles=new ArrayList<>();
 private final List<WeakReference<Frame>> frames=new ArrayList<>();
 private final BookletQueue bookletQueue=new BookletQueue(this::report,()->this.running,this::currentPlaybackSample);
 private final MutableState<Boolean> enabled=state(false);
 private final ThreadLocal<Boolean> rawSource=ThreadLocal.withInitial(()->false);
 private final Path log;
 private final ThreadPoolExecutor logWriter=new ThreadPoolExecutor(0,1,2,TimeUnit.SECONDS,
   new ArrayBlockingQueue<>(256),task->{
    Thread thread=new Thread(task,"SPW Digital Disc diagnostics");
    thread.setDaemon(true);
    return thread;
   },new ThreadPoolExecutor.DiscardPolicy());
 private static final long LOG_MAX_BYTES=256L*1024;
 private static final long NATIVE_RETURN_TIMEOUT_NS=400_000_000L;
 private static final long NATIVE_RETURN_ALIGNMENT_LIMIT_NS=500_000_000L;
 private static final long ENTRY_FRAME_TIMEOUT_NS=500_000_000L;
 private static final long CASE_FRAME_TIMEOUT_NS=90_000_000L;
 private static final long HOVER_FRAME_TIMEOUT_NS=64_000_000L;
 private static final long OPEN_CASE_SPIN_FRAME_NS=32_000_000L;
 private static final int ACTIVE_FRAME_MS=16, IDLE_FRAME_MS=100;
 private volatile boolean running;
 private boolean renderWarmupPending, renderWarmupDone;
 private JewelCaseMaterial jewelCaseMaterial;
 private JewelCaseRenderer preparedJewelCase;
 private boolean caseRendererWarmupFailed;
 private final EntryTiming.Series entryTimings=new EntryTiming.Series();
 private volatile GeneratedCdRaster generatedCdRaster;
 private volatile DiscSurfaceRaster<DiscSettings.ReelColor> reelRasters;
 private volatile DiscSurfaceRaster<DiscSettings.ReelColor> reelTapeRaster;
 private volatile DiscSurfaceRaster<DiscSettings.VinylColor> vinylSurfaceRaster;
 private volatile WarmupViewport warmupViewport;
 private volatile PreparedAppearance preparedAppearance;
 private javax.swing.Timer sourceObserver,animationClock;
 private final MutableState<Long> sourceRevision=state(0L);
 private final DiscSettings.ReelRandom reelRandom=new DiscSettings.ReelRandom();
 private long previewPublication;
 private final MutableState<Long> discRevision=state(0L);
 private LocalDiscService<DiscImage> localDiscs;
 private CoverSignature signatures;
 private final CuePlaybackTrack signatureCue=new CuePlaybackTrack();
 private final CuePlaybackTrack.MediaHandoff<MediaItem> cueMedia=new CuePlaybackTrack.MediaHandoff<>(MediaItem::getPath);
 private final MutableState<Long> signatureRevision=state(0L);
 private final MutableState<DiscSettings.Values> displaySettings=state(DiscSettings.DEFAULT);
 private DiscSettings discSettings;
 private final PlaybackStateReader playbackState=new PlaybackStateReader();
 private record Viewport(int width,int height){}
 private record WarmupViewport(Viewport size,float density){
  RenderWarmup.Target target(int amount){
   var plan=SelfDrawLayout.fit(size.width(),size.height(),density,true,amount);
   return RenderWarmup.Target.fromLayout(plan,density,amount);
  }
 }
 private record PreparedAppearance(DiscSettings.Appearance appearance,RootRenderer.Finishes finishes){}
 private record CoverOrigin(Viewport viewport,Rect bounds,long layoutArea){}
 private record RearScope(Path directory,JewelCaseBooklet.Key album){
  static RearScope of(MediaItem item){
   Path audio=item==null?null:AlbumArtworkDirectory.audioPath(item.getPath());
   Path directory=audio==null?null:audio.getParent();
   return directory==null?null:new RearScope(directory,JewelCaseBooklet.key(item));
  }
 }
 record DrawCover(Object painter, DiscImage cover, float exposed, boolean outgoing) {}
 private final class Frame {
  final MutableState<Viewport> viewport=state(new Viewport(0,0));
  final MutableState<Object> artwork=state(null);
  final MutableState<Object> rejectedSource=state(null);
  final MutableState<Boolean> ready=state(false);
  volatile LayoutCoordinates nativeRoot;
  LayoutCoordinates viewportRoot;
  float viewportDensity=1f;
  LayoutCoordinates widgetRoot;
  float widgetWidth,widgetHeight;
  PlayerSheetState sheet;
  boolean renderAllowed=true,failed,suppressionApplied,secondary,nativeLyrics;
  Object lastPainted;
  boolean revealMeasured, slowEntryDrawLogged;
  boolean spinMeasured;
  long previousSpinDraw;
  EntryTiming entryTiming;
  final MutableState<Object> entryFrameRequest=state(null);
  Object entryClockOwner;
  long lastEntryFrame;
  boolean entryClockTimedOut;
  CoverHandoff coverHandoff;
  CoverOrigin coverOrigin;
  boolean enteringFromPrimary;
  final MutableState<Boolean> keepPrimaryCover=state(false);
  DiscSettings.ReelColor reelRasterChoice;
  GeneratedCdRaster.Key cdRasterChoice;
  boolean useCdRaster,cdRasterDrawn;
  boolean tapeRasterSelected,useTapeRaster,tapeRasterDrawn;
  DiscSettings.VinylColor vinylRasterChoice;
  boolean useVinylRaster,vinylRasterDrawn;
  boolean useReelRaster, rasterDrawn;
  final MutableState<Object> passPainter=state(null);
  Object observedSource;
  boolean observedReady,observedMissing,fallbackActive;
  String observedSong;
  final MutableState<DiscSettings.AlbumKey> observedAlbum=state(null);
  ReflectionRenderer reflection;
  final RootRenderer.CoverLayer coverLayer=new RootRenderer.CoverLayer();
  final CoverSignatureOverlay signatureOverlay=new CoverSignatureOverlay();
  final CoverSignatureFade signatureFade=new CoverSignatureFade();
  final CoverHover coverHover=new CoverHover();
  final MutableState<CoverHover.Tilt> coverTilt=state(CoverHover.Tilt.FLAT);
  final MutableState<Object> hoverFrameRequest=state(null);
  long lastHoverFrame;
  boolean hoverTimerFallback;
  boolean hoverReady(){
   if(motion.style()==DiscMotionStyle.JEWEL_CASE&&(!caseCover.getValue()||caseRearShown.getValue()||orbitShown.getValue()))return false;
   var phase=motion.phase();
   boolean coverInPlace=phase==DiscTransition.Phase.OPEN||phase==DiscTransition.Phase.TRACK_WAIT
       ||(phase==DiscTransition.Phase.OPENING&&!motion.pageEntryAnimating());
   return coverInPlace&&Boolean.TRUE.equals(ready.getValue())&&passPainter.getValue()!=null&&!fallbackActive;
  }
  void moveCoverPointer(long location){
   if(!hoverReady())return;
   coverHover.move(RootRenderer.x(location),RootRenderer.y(location));
   publishHoverInput(System.nanoTime());
  }
  void leaveCoverPointer(){
   if(!hoverReady())return;
   coverHover.leave();
   publishHoverInput(System.nanoTime());
  }
  void publishHoverInput(long now){
   coverTilt.setValue(coverHover.sample(now));
   if(coverHover.moving())requestCoverHover(now);
   else if(hoverFrameRequest.getValue()!=null)hoverFrameRequest.setValue(null);
  }
  void requestCoverHover(long now){
   if(hoverFrameRequest.getValue()!=null||!coverHover.moving())return;
   lastHoverFrame=now;
   hoverTimerFallback=false;
   hoverFrameRequest.setValue(new Object());
  }
  void resetCoverHover(){
   hoverFrameRequest.setValue(null);
   coverHover.reset();
   coverLayer.tilt=CoverHover.Tilt.FLAT;
   coverTilt.setValue(CoverHover.Tilt.FLAT);
  }
  void advanceCoverHover(long now){
   if(motion.closing()){
    coverTilt.setValue(coverHover.sampleReturn(now));
    return;
   }
   if(!hoverReady()){
    if(hoverFrameRequest.getValue()!=null||coverTilt.getValue()!=CoverHover.Tilt.FLAT)resetCoverHover();
    return;
   }
   // Resize can change the target under a stationary pointer.
   requestCoverHover(now);
   if(hoverFrameRequest.getValue()!=null&&(hoverTimerFallback||now-lastHoverFrame>=HOVER_FRAME_TIMEOUT_NS)){
    hoverTimerFallback=true;
    sampleCoverHover(now);
   }
  }
  boolean sampleCoverHover(long now){
   coverTilt.setValue(coverHover.sample(now));
   if(coverHover.moving())return true;
   hoverFrameRequest.setValue(null);
   return false;
  }
  Object driveHoverFrames(Object request,Continuation<? super Unit> completion){
   return ComposeEntryFrames.run(completion,()->{
    if(!javax.swing.SwingUtilities.isEventDispatchThread()||!running||hoverFrameRequest.getValue()!=request
        ||hoverTimerFallback||!hoverReady())return false;
    long now=System.nanoTime();
    lastHoverFrame=now;
    return sampleCoverHover(now);
   },()->{
    if(hoverFrameRequest.getValue()==request)hoverTimerFallback=true;
   },error->report("HOVER_FRAME_CLOCK_FALLBACK "+error.getClass().getSimpleName()));
  }
  final FrontDiscLayer frontDiscLayer=new FrontDiscLayer();
  final DiscRotation rotation=new DiscRotation();
  final MutableState<Float> rotationAngle=state(0f);
  long nextCaseSpinPaint;
  java.awt.Frame desktopWindow;
  boolean windowHeld;
  long windowRestoreStarted;
  Float paintedSpinAngle;
  final MutableState<Boolean> retainingReturn=state(false);
  final MutableState<Boolean> preparingNativeReturn=state(false);
  final CoverHandoff.ReturnPosition returnPosition=new CoverHandoff.ReturnPosition();
  final MutableState<CoverHandoff.ReturnAdjustment> returnAdjustment=state(CoverHandoff.ReturnAdjustment.ZERO);
  final MutableState<CoverOrigin> caseReturnAnchor=state(null);
  boolean casePlaceholderReturn;
  Runnable nativeReturnAction;
  long nativeReturnStarted;
  CoverHandoff.Translation appliedCoverTranslation;
  CoverHandoff.ReturnFrame drawnReturn;
  final RevealCycle revealCycle=new RevealCycle();
  final CoverSelection coverSelection=new CoverSelection();
  final TrackEntryGate trackGate=new TrackEntryGate();
  final CuePlaybackTrack cueTrack=new CuePlaybackTrack();
  final MutableState<Boolean> trackPending=state(false);
  final DiscTransition motion=new DiscTransition();
  final MutableState<DiscTransition.Pose> pose=state(motion.pose());
  DiscTransition.Pose drawnEntryPose;
  final MutableState<JewelCaseBooklet.Album> caseAlbum=state(null);
  final MutableState<MediaItem> caseCurrent=state(null);
  final MutableState<Boolean> caseCover=state(false);
  final MutableState<Boolean> caseToggleHovered=state(false);
  final MutableState<JewelCaseRenderer.SheetControls> caseRearControls=state(null);
  final MutableState<Boolean> caseRearShown=state(false);
  final MutableState<Boolean> caseRearHovered=state(false);
  final MutableState<Boolean> caseControlsReady=state(false);
  final MutableState<Integer> casePage=state(0);
  final MutableState<Boolean> orbitShown=state(false);
  final MutableState<OrbitControl> orbitHovered=state(null);
  final MutableState<Float> orbitTravel=state(0f);
  final State<Boolean> orbitAwayFromCase=SnapshotStateKt.derivedStateOf(
      SnapshotStateKt.structuralEqualityPolicy(),()->orbitTravel.getValue()>0);
  final MutableState<JewelCaseOrbit.Pose> orbitPose=state(JewelCaseOrbit.HOME);
  long orbitFrameTime;
  final PlayingCoverPreview caseRearPreview=new PlayingCoverPreview(entry->{
   var path=AlbumArtworkDirectory.audioPath(entry.trackPaths().getFirst());
   return CompletableFuture.completedFuture(path==null?null:FramingAlbumLibrary.rearCover(path.getParent()));
  });
  RearScope caseRearScope;
  MediaItem caseRearSample;
  CompletableFuture<JewelCaseRenderer.RearPixels> caseRearRequest;
  JewelCaseBooklet.Key caseKey;
  java.util.concurrent.CompletableFuture<JewelCaseBooklet.Album> caseLoad;
  JewelCaseRenderer jewelCase;
  AlbumArtworkDirectory.Stamp lastCaseDisc;
  JewelCaseBooklet.Key lastCaseDiscAlbum;
  int casePageSize=3;
  final String caseOwner=java.util.UUID.randomUUID().toString();
  final MutableState<Long> caseFrame=state(-1L);
  Object caseService;
  long nextServiceCheck,lastCaseMarker;
  void activateCase(){
   var booklet=caseAlbum.getValue();
   if(booklet==null||motion.style()!=DiscMotionStyle.JEWEL_CASE||motion.phase()!=DiscTransition.Phase.OPEN||!presentationVisible())return;
   bookletQueue.enter(caseOwner,booklet,caseCurrent.getValue(),caseFrame.getValue());
  }
  void refreshCase(MediaItem item,String marker,long now){
   if(motion.style()!=DiscMotionStyle.JEWEL_CASE||motion.closing()||motion.finished())return;
   // Start alongside the booklet, before the first painted lid or the OPEN phase.
   refreshRear(item,false);
   if(item==null||item.getPath()==null||item.getPath().isBlank())return;
   Object service=caseService;
   if(now>=nextServiceCheck||caseKey==null){
    service=BookletCue.service();nextServiceCheck=now+300_000_000L;
   }
   boolean providerChanged=service!=caseService;
   caseService=service;
   var old=caseCurrent.getValue();
   boolean changed=old==null||!Objects.equals(old.getPath(),item.getPath());
   var segment=cueTrack.segment(item.getPath(),marker,null);
   long frame=segment==null?-1L:segment.startFrame();
   if(frame>=0)lastCaseMarker=now;
   else if(!changed&&!providerChanged&&service!=null&&now-lastCaseMarker<350_000_000L)frame=caseFrame.getValue();
   boolean logical=frame!=caseFrame.getValue();
   if(!changed&&!logical&&!providerChanged&&caseKey!=null){activateCase();return;}
   caseCurrent.setValue(item);caseFrame.setValue(frame);
   var key=JewelCaseBooklet.key(item);
   var booklet=caseAlbum.getValue();
   if(!providerChanged&&(key.equals(caseKey)||booklet!=null&&booklet.albumQueue().index().containsKey(item.getId()))){
    if(booklet!=null&&(changed||logical)){
     if(!caseRearShown.getValue())casePage.setValue(booklet.pageFor(item,frame,casePageSize));
     if(changed||frame>=0)bookletQueue.sync(caseOwner,item,frame);
    }
    activateCase();return;
   }
   cancelCaseLoad();caseKey=key;
   casePage.setValue(0);caseAlbum.setValue(null);
   caseLoad=JewelCaseBooklet.load(item,service).toCompletableFuture();
   caseLoad.whenComplete((loaded,error)->javax.swing.SwingUtilities.invokeLater(()->{
    if(!running||caseKey!=key||motion.closing()||motion.finished()||!presentationVisible())return;
    caseLoad=null;
    var result=loaded;
    if(error!=null){
     report("CASE_BOOKLET_READ_ERROR "+error.getClass().getSimpleName());
     result=JewelCaseBooklet.group(item,List.of(),false);
    }
    caseAlbum.setValue(result);
    casePage.setValue(result.pageFor(caseCurrent.getValue(),caseFrame.getValue(),casePageSize));
    activateCase();
   }));
  }
  void cancelCaseLoad(){
   if(caseLoad!=null){caseLoad.cancel(false);caseLoad=null;}
  }
  void showOrbit(boolean show){
   if(orbitShown.getValue()==show)return;
   orbitFrameTime=System.nanoTime();
   entryClockTimedOut=false;
   orbitShown.setValue(show);
   orbitHovered.setValue(null);
   resetCoverHover();
   caseToggleHovered.setValue(false);
   caseRearHovered.setValue(false);
   if(show&&orbitTravel.getValue()==0)orbitPose.setValue(JewelCaseOrbit.HOME);
   CanvasWidget.requestDraw(widgetRoot);
  }
  void advanceOrbit(long now){
   if(orbitFrameTime==0||now<=orbitFrameTime)return;
   float target=orbitShown.getValue()?1f:0f;
   float travel=JewelCaseOrbit.advance(now-orbitFrameTime,orbitTravel.getValue(),target);
   // Share the lid's frame with the visible disc, including the final return
   // pose. The timer still integrates elapsed playback time while hidden.
   if(travel<JewelCaseOrbit.LATCH_POINT)rotationAngle.setValue(rotation.currentAngle());
   orbitTravel.setValue(travel);
   orbitFrameTime=travel==target?0:now;
   if(travel==1f&&target==1f){
    // Keep the cached back through the animation. Recheck on the UI queue
    // after settling so lookup and image conversion don't compete with it.
    javax.swing.SwingUtilities.invokeLater(()->{
     if(running&&orbitShown.getValue()&&orbitFrameTime==0&&orbitTravel.getValue()==1f)
      refreshRear(caseCurrent.getValue(),true);
    });
   }
  }
  void clearOrbit(){
   orbitFrameTime=0;orbitShown.setValue(false);orbitHovered.setValue(null);orbitTravel.setValue(0f);clearRear();
  }
  boolean hasRearArtwork(MediaItem item){
   return item!=null&&caseRearControls.getValue()!=null&&caseRearScope!=null
       &&(item==caseRearSample||caseRearScope.equals(RearScope.of(item)));
  }
  JewelCaseRenderer.SheetControls sheetControls(boolean hasRear,CoverWhiteBorders.Mode trim){
   if(hasRear&&caseRearShown.getValue()){
    var scan=caseRearControls.getValue();
    return scan==null?JewelCaseRenderer.SheetControls.UNKNOWN:scan;
   }
   if(!caseCover.getValue())return JewelCaseRenderer.SheetControls.BOOKLET;
   DiscImage front=visualCover();
   if(front==null)return JewelCaseRenderer.SheetControls.UNKNOWN;
   return front.sheetControls(trim==CoverWhiteBorders.Mode.OFF?null:front.coverBounds(trim),hasRear);
  }
  String sheetHint(boolean hasRear){
   if(hasRear&&caseRearHovered.getValue())
    return JewelCaseRenderer.rearLabel(caseRearShown.getValue(),caseCover.getValue());
   return caseToggleHovered.getValue()?JewelCaseRenderer.toggleLabel(caseCover.getValue()):null;
  }
  void toggleRear(){
   if(!hasRearArtwork(caseCurrent.getValue())||motion.phase()!=DiscTransition.Phase.OPEN||orbitTravel.getValue()>0)return;
   resetCoverHover();
   caseRearShown.setValue(!caseRearShown.getValue());
   CanvasWidget.requestDraw(widgetRoot);
  }
  void refreshRear(MediaItem item,boolean recheck){
   if(!recheck&&item==caseRearSample)return;
   var scope=RearScope.of(item);
   boolean same=Objects.equals(caseRearScope,scope);
   if(!same){
    clearRear();
    caseRearScope=scope;
   }
   caseRearSample=item;
   if(scope==null||same&&(!recheck||caseRearRequest!=null))return;
   var entry=new FramingAlbumLibrary.Entry(albumKey(item),List.of(),List.of(item.getPath()));
   var request=caseRearPreview.request(entry).thenApplyAsync(JewelCaseRenderer.RearPixels::prepare);
   caseRearRequest=request;
   request.whenComplete((image,error)->javax.swing.SwingUtilities.invokeLater(()->{
    if(!running||request!=caseRearRequest||!scope.equals(caseRearScope))return;
    caseRearRequest=null;
    caseRearPreview.clear();
    JewelCaseRenderer.SheetControls controls=null;
    try{
     if(image!=null&&jewelCase==null)jewelCase=takeCaseRenderer();
     if(jewelCase!=null)controls=jewelCase.setRearArtwork(error==null?image:null);
    }catch(RuntimeException|LinkageError unavailable){report("CASE_REAR_ART_ERROR "+unavailable.getClass().getSimpleName());}
    caseRearControls.setValue(controls);
    if(controls==null){
     caseRearShown.setValue(false);
     caseRearHovered.setValue(false);
    }
    CanvasWidget.requestDraw(widgetRoot);
   }));
  }
  void clearRear(){
   caseRearRequest=null;caseRearScope=null;caseRearSample=null;
   caseRearControls.setValue(null);caseRearShown.setValue(false);caseRearHovered.setValue(false);
   caseRearPreview.clear();
   if(jewelCase!=null)jewelCase.setRearArtwork(null);
  }
  void clearCase(){
   bookletQueue.leave(caseOwner,caseCurrent.getValue(),caseFrame.getValue());
   caseFrame.setValue(-1L);caseService=null;nextServiceCheck=0;lastCaseMarker=0;
   cancelCaseLoad();caseControlsReady.setValue(false);
   caseToggleHovered.setValue(false);
   caseKey=null;caseAlbum.setValue(null);caseCurrent.setValue(null);casePage.setValue(0);caseCover.setValue(false);
   clearOrbit();
   lastCaseDisc=null;lastCaseDiscAlbum=null;
   if(jewelCase!=null){jewelCase.close();jewelCase=null;}
  }
  void enterMotion(boolean fromPrimary){
   var settings=displaySettings.getValue();
   motion.setStyle(settings.amount()==0?DiscMotionStyle.CLASSIC:settings.motionStyle());
   if(fromPrimary)motion.enter();else motion.enterFromPlaybackBar();
  }
  boolean holdWindowPresentation(long now){
   return holdWindowPresentation(desktopWindow!=null
       &&(desktopWindow.getExtendedState()&java.awt.Frame.ICONIFIED)!=0,now);
  }
  boolean holdWindowPresentation(boolean minimized,long now){
   if(minimized)windowRestoreStarted=0;
   if(minimized&&!windowHeld&&secondary){
    float painted=paintedSpinAngle==null?rotationAngle.getValue():paintedSpinAngle;
    rotation.hold(painted,now);
    rotationAngle.setValue(painted);
    nextCaseSpinPaint=0;
    windowHeld=true;
   }
   // A window can become normal a frame before its player surface is usable.
   // Keep the settled scene through that temporary compositor/layout gap.
   if(windowHeld&&!minimized){
    if(windowRestoreStarted==0)windowRestoreStarted=now;
    if(!secondary||nativeRoot==null||nativeRoot.isAttached()||now-windowRestoreStarted>=100_000_000L){
     windowHeld=false;
     windowRestoreStarted=0;
    }
   }
   return windowHeld;
  }
  void freezeRotation(long now){
   publishRotation(rotation.freeze(now),now,false);
  }
  float discAngleForDraw(float orbitTravel){return orbitTravel<JewelCaseOrbit.LATCH_POINT?rotationAngle.getValue():0f;}
  void publishRotation(float angle,long now,boolean spinning){
   float travel=orbitTravel.getValue();
   if(orbitFrameTime!=0||travel>=JewelCaseOrbit.LATCH_POINT){nextCaseSpinPaint=0;return;}
   if(!spinning||motion.style()!=DiscMotionStyle.JEWEL_CASE||travel>0){
    nextCaseSpinPaint=0;
   }else{
    // Pace only steady open-case spin. Keep the time-based angle and let
    // transitions and unrelated user or artwork redraws follow their own clocks.
    if(angle!=0f&&nextCaseSpinPaint!=0&&now<nextCaseSpinPaint)return;
    nextCaseSpinPaint=now+OPEN_CASE_SPIN_FRAME_NS;
   }
   rotationAngle.setValue(angle);
  }
  void closeMotion(long now,Runnable done,boolean visibleDisc){
   if(motion.closing()||motion.finished())return;
   clearOrbit();
   caseControlsReady.setValue(false);
   caseToggleHovered.setValue(false);
   freezeRotation(now);
   hoverFrameRequest.setValue(null);
   coverHover.beginReturn(coverLayer.tilt,now);
   coverTilt.setValue(coverLayer.tilt);
   motion.setSpeed(displaySettings.getValue().motionSpeed());
   boolean originReady=coverOrigin!=null&&coverHandoff!=null&&suppressionApplied
       &&coverOrigin.viewport().equals(viewport.getValue());
   boolean caseReturn=motion.style()==DiscMotionStyle.JEWEL_CASE&&suppressionApplied
       &&(visualCover()!=null||passPainter.getValue()!=null);
   boolean fadingSignature=signatureOverlay.beginReturn(visualCover(),now);
   signatureFade.reset();
   clearEntryTiming();
   motion.tickEntryFrame(now,false);
   motion.close(now,()->{
    bookletQueue.leave(caseOwner,caseCurrent.getValue(),caseFrame.getValue());
    resetCoverHover();
    pose.setValue(motion.pose());
    if(!preparingNativeReturn.getValue()){retainingReturn.setValue(false);done.run();}
   },visibleDisc,originReady||caseReturn,fadingSignature?CoverSignatureFade.RETURN_DURATION_NS:0);
   // Keep the Canvas visible while the native layout and its shadow settle.
   if(motion.closing()&&(caseReturn||originReady&&visualCover()!=null)){
    if(caseReturn){
     prepareCaseReturnAnchor(viewport.getValue());
     casePlaceholderReturn=fallbackActive;
     entryClockTimedOut=false;
    }
    nativeReturnAction=done;
    drawnReturn=null;
    preparingNativeReturn.setValue(true);
    retainingReturn.setValue(true);
   }
   pose.setValue(motion.pose());
   if(fadingSignature&&suppressionApplied)CanvasWidget.requestDraw(widgetRoot);
  }
  void advanceMotion(long now){
   boolean redrawEntry=motion.entryAnimating();
   boolean redrawMotion=redrawEntry||motion.closing();
   boolean previousPoseDrawn=suppressionApplied&&pose.getValue().equals(drawnEntryPose);
   boolean rollingReturn=motion.closing()&&motion.style()!=DiscMotionStyle.CLASSIC;
   boolean visibleRollingReturn=rollingReturn&&displaySettings.getValue().amount()>0&&suppressionApplied
       &&widgetRoot!=null&&widgetRoot.isAttached()&&passPainter.getValue()!=null;
   boolean waitForPlaceholder=casePlaceholderReturn
       &&!returnPosition.caseReady(returnAdjustment.getValue(),now);
   boolean changed=rollingReturn?motion.tickRollingReturnFrame(now,visibleRollingReturn,previousPoseDrawn,waitForPlaceholder)
       :motion.tickEntryFrame(now,previousPoseDrawn);
   // Widget width conservatively bounds both cover centering and disc travel,
   // including full exposure. Never advance navigation during the brake.
   changed=motion.finishSubpixelReturn(now,widgetWidth)||changed;
   advanceCoverHover(now);
   if(changed){
    pose.setValue(motion.pose());
    caseControlsReady.setValue(motion.style()==DiscMotionStyle.JEWEL_CASE&&motion.phase()==DiscTransition.Phase.OPEN);
   }
   // Ask again if Compose coalesced the previous rolling pose.
   boolean redraw=redrawMotion&&(changed||(visibleRollingReturn&&!previousPoseDrawn));
   if(suppressionApplied&&(redraw||signatureFade.active()||signatureOverlay.returning(now))
       &&CanvasWidget.requestDraw(widgetRoot)&&redrawEntry&&entryTiming!=null)
    entryTiming.drawRequested();
   if(preparingNativeReturn.getValue()&&retainingReturn.getValue())observeNativeReturn(now);
  }
  boolean caseClosing(){return motion.closing()&&motion.style()==DiscMotionStyle.JEWEL_CASE;}
  boolean wantsAnimationClock(){return motion.pageEntryAnimating()||caseClosing()||orbitFrameTime!=0;}
  boolean canUseAnimationClock(){
   return running&&!windowHeld&&!entryClockTimedOut&&wantsAnimationClock()&&suppressionApplied&&ready.getValue()
       &&widgetRoot!=null&&widgetRoot.isAttached();
  }
  String animationFrameName(){
   return orbitFrameTime!=0?"ORBIT":caseClosing()?"CASE_RETURN":"ENTRY";
  }
  void advanceFromTimer(long now){
   long timeout=caseClosing()||orbitFrameTime!=0?CASE_FRAME_TIMEOUT_NS:ENTRY_FRAME_TIMEOUT_NS;
   if(entryClockOwner!=null&&wantsAnimationClock()&&now-lastEntryFrame>=timeout){
    entryClockTimedOut=true;entryClockOwner=null;
    report(animationFrameName()+"_FRAME_CLOCK_FALLBACK timedOut=true");
   }
   boolean useAnimationClock=canUseAnimationClock();
   if(useAnimationClock){
    if(entryFrameRequest.getValue()==null)entryFrameRequest.setValue(new Object());
   }else{
    entryFrameRequest.setValue(null);
    entryClockOwner=null;
   }
   // Before Compose delivers its first frame, or on hosts without a frame clock,
   // the timer keeps the original source-ready start and motion behavior.
   if(!useAnimationClock||entryClockOwner==null)advanceTransitionFrame(now);
  }
  void advanceTransitionFrame(long now){
   advanceOrbit(now);
   advanceMotion(now);
  }
  Object driveEntryFrames(Object request,Continuation<? super Unit> completion){
   return ComposeEntryFrames.run(completion,()->{
    if(!javax.swing.SwingUtilities.isEventDispatchThread()||entryFrameRequest.getValue()!=request||!canUseAnimationClock())return false;
    entryClockOwner=request;
    long now=System.nanoTime();
    lastEntryFrame=now;
    if(entryTiming!=null)entryTiming.hostFrame(now);
    advanceTransitionFrame(now);
    return canUseAnimationClock();
   },()->{if(entryClockOwner==request)entryClockOwner=null;},
       error->report(animationFrameName()+"_FRAME_CLOCK_FALLBACK "+error.getClass().getSimpleName()));
  }
  void observeNativeReturn(long now){
   // Prepare the primary page behind the moving lid, while the overlay still owns the pixels.
   boolean caseReturn=motion.style()==DiscMotionStyle.JEWEL_CASE;
   if(nativeReturnAction!=null&&(caseReturn||motion.pose().exposed()<=.15f)){
    Runnable action=nativeReturnAction;
    nativeReturnAction=null;
    action.run();
   }
   var view=viewport.getValue();
   var slot=drawOrigin(view);
   Rect origin=slot==null?null:slot.bounds();
   var captured=capturedOrigin(view);
   Rect searchOrigin=caseReturn?(captured==null?null:captured.bounds()):origin;
   CoverOrigin destination=null;
   // The hidden primary image can already confirm the clicked slot before the host toggles pages.
   if(caseReturn?(nativeLyrics||captured!=null):(nativeLyrics&&origin!=null)){
    var images=images();
    // During a crossfade prefer the artwork whose pixels are on the Canvas.
    if(ownedSource!=null)destination=nativeCoverSlot(images,searchOrigin,ownedSource,caseReturn);
    if(destination==null&&casePlaceholderReturn&&origin!=null){
     Object painter=passPainter.getValue();
     if(isPlaceholderPainter(painter))destination=nativePlaceholderSlot(images,origin,painter);
     if(destination==null)destination=nativePlaceholderSlot(images,origin,null);
    }
    // The primary page may load the same artwork through a new painter.
    if(destination==null)destination=nativeCoverSlot(images,searchOrigin,null,caseReturn);
    if(destination==null&&caseReturn&&nativeLyrics&&searchOrigin!=null){
     // The real left-hand slot may differ after an aspect or viewport change.
     if(ownedSource!=null)destination=nativeCoverSlot(images,null,ownedSource,true);
     if(destination==null)destination=nativeCoverSlot(images,null,null,true);
    }
   }
   Rect nativeBounds=destination==null?null:destination.bounds();
   var adjustment=returnPosition.observe(origin,nativeBounds,now);
   returnAdjustment.setValue(adjustment);
   if(!motion.finished())return;
   if(nativeReturnStarted==0)nativeReturnStarted=now;
   // Timer ticks and Compose paints are not paired. Wait for both the
   // corrected sleeve draw and its matching layer translation.
   boolean aligned=nativeLyrics&&drawnReturn!=null&&returnPosition.aligned(adjustment)
       &&(!caseReturn||returnPosition.caseReady(adjustment,now)&&drawnReturn.matches(nativeBounds))
       &&returnPosition.aligned(drawnReturn.adjustment())
       &&drawnReturn.offset().closeTo(appliedCoverTranslation);
   long hold=now-nativeReturnStarted;
   long limit=returnPosition.stable()?NATIVE_RETURN_ALIGNMENT_LIMIT_NS:NATIVE_RETURN_TIMEOUT_NS;
   if(aligned||hold>=limit){
    report("COVER_RETURN_HANDOFF aligned="+aligned+" holdMs="+hold/1_000_000L
        +" dx="+adjustment.x()+" dy="+adjustment.y()+" sideDelta="+adjustment.sideDelta());
    // Keep the final transform and reflection until the native composition
    // actually replaces the Canvas.
    if(nativeLyrics)retainingReturn.setValue(false);
    else clearReturnHandoff();
   }else if(suppressionApplied)CanvasWidget.requestDraw(widgetRoot);
  }
  void clearReturnHandoff(){
   nativeReturnAction=null;nativeReturnStarted=0;drawnReturn=null;
   returnPosition.reset();returnAdjustment.setValue(CoverHandoff.ReturnAdjustment.ZERO);
   caseReturnAnchor.setValue(null);
   casePlaceholderReturn=false;
   preparingNativeReturn.setValue(false);retainingReturn.setValue(false);
  }
  String lastBoundsError="";
  DiscImage ownedCover,pendingCover;
  Object ownedSource,lastCaptureFailure;
  String handoffDiagnostic="";
  void releaseCover(DiscImage cover){
   if(cover==null)return;
   var cache=generatedCdRaster;
   if(cache!=null)try{cache.release(cover);}
   catch(RuntimeException|LinkageError error){report("COVER_CACHE_RELEASE_ERROR "+error.getClass().getSimpleName());}
   try{cover.close();}
   catch(RuntimeException|LinkageError error){report("COVER_RELEASE_ERROR "+error.getClass().getSimpleName());}
  }
  void clearCover(){
   drawnReturn=null;
   resetCoverHover();
   signatureOverlay.clear();
   signatureFade.reset();
   fallbackActive=false;
   var previous=ownedCover;var waiting=pendingCover;
   ownedCover=null;pendingCover=null;ownedSource=null;lastCaptureFailure=null;
   cdRasterChoice=null;
   releaseCover(previous);releaseCover(waiting);
  }
  void awaitCover(){
   drawnReturn=null;
   // Retain only the pixels already on screen, in the same Canvas geometry.
   // This is a visual placeholder, never proof of current-track readiness.
   if(ownedCover!=null){
    var waiting=pendingCover;
    pendingCover=ownedCover;ownedCover=null;
    releaseCover(waiting);
   }
   ownedSource=null;lastCaptureFailure=null;
  }
  DiscImage visualCover(){return ownedCover!=null?ownedCover:pendingCover;}
  DrawCover drawCover(String drawSong,String playbackSong,float exposed){
   Object painter=passPainter.getValue();
   if(!secondary||painter==null)return null;
   // The native layer already ceded this pass. Retain its selected cover
   // even if playback advanced, but never expose a CD for the outgoing song.
   boolean outgoing=!Objects.equals(drawSong,playbackSong);
   boolean showDisc=drawSong!=null&&!outgoing&&(ownedCover!=null||pendingCover==null);
   return new DrawCover(painter,visualCover(),showDisc?exposed:0f,outgoing);
  }
  RootRenderer.LocalFace drawCaseDisc(LocalDiscService<DiscImage> service,String coverSong,MediaItem playback,
      LocalDiscService.Draw<DiscImage> draw){
   if(service==null||playback==null)return RootRenderer.LocalFace.PENDING;
   var key=confirmedCaseAlbum(playback);
   boolean sameAlbum=key!=null&&key.equals(lastCaseDiscAlbum);
   var result=service.drawCaseArtwork(coverSong,playback.getPath(),lastCaseDisc,sameAlbum,draw);
   // With no file stamp, the last face in a known album was generated.
   // Keep painting it from the visible cover until the next lookup settles.
   if(result.pending())return sameAlbum&&lastCaseDisc==null
       ?RootRenderer.LocalFace.GENERATED:RootRenderer.LocalFace.PENDING;
   lastCaseDisc=result.painted();
   if(!result.retained())lastCaseDiscAlbum=key;
   return lastCaseDisc==null?RootRenderer.LocalFace.GENERATED:RootRenderer.LocalFace.CUSTOM;
  }
  Object rotationTrack(String song,JewelCaseBooklet.Key album){
   return motion.style()==DiscMotionStyle.JEWEL_CASE&&album!=null?album:song;
  }
  void prepareHiddenDisc(androidx.compose.ui.graphics.drawscope.DrawScope scope, float exposed, int amount,
      float aspect, boolean trimmed, DiscSettings.Style style, DiscSettings.VinylColor vinylColor,
      DiscSettings.ReelColor reelColor, java.util.function.Supplier<androidx.compose.ui.graphics.Path> paths,
      java.util.function.Supplier<LocalDiscService.ArtworkStatus> artworkStatus){
   if(exposed!=0||amount<=0||motion.closing()||motion.finished())return;
   var status=artworkStatus.get();
   if(!status.resolved()||status.fileName()!=null)return;
   var tape=reelTapeRaster;
   if(style.reel()&&tape!=null)tape.prepare(DiscSettings.ReelColor.DEFAULT);
   var vinyl=vinylSurfaceRaster;
   if(style.vinyl()&&vinyl!=null)vinyl.prepare(vinylColor);
   if(style==DiscSettings.Style.REEL&&reelRasters!=null)reelRasters.prepare(reelColor);
   // A lookup can finish after the first cover draw. Every hidden pass
   // can prepare the current style and size; the renderer reuses hot caches.
   try{
    if(jewelCase!=null&&motion.style()==DiscMotionStyle.JEWEL_CASE)
     jewelCase.prepareDisc(widgetWidth*.5f,style,vinylColor,reelColor);
    else RootRenderer.prepareDefaultDisc(scope,amount,aspect,trimmed,style,vinylColor,reelColor,paths);
   }
   catch(Exception|LinkageError error){report("DISC_PREPARE_ERROR "+error.getClass().getSimpleName());}
  }
  boolean drawPreparedCd(GeneratedCdRaster cache,GeneratedCdRaster.Key key,
      androidx.compose.ui.graphics.drawscope.DrawScope target,float cx,float cy,float diameter){
   if(cache==null||key==null)return false;
   if(!key.equals(cdRasterChoice)){
    cdRasterChoice=key;
    // Choose once before any movement. A raster that finishes late must not
    // cause the renderer to switch mid-eject or on the first rotation frame.
    useCdRaster=cache.ready(key);
   }
   if(!useCdRaster)return false;
   useCdRaster=cache.draw(key,target,cx,cy,diameter);
   cdRasterDrawn|=useCdRaster;
   return useCdRaster;
  }
  boolean drawPreparedVinyl(DiscSurfaceRaster<DiscSettings.VinylColor> cache,DiscSettings.VinylColor color,
      androidx.compose.ui.graphics.drawscope.DrawScope target,float radius){
   if(cache==null)return false;
   if(vinylRasterChoice!=color){
    vinylRasterChoice=color;
    // Use the same surface path when the label first starts to rotate.
    useVinylRaster=cache.ready(color,radius*2);
   }
   if(!useVinylRaster)return false;
   useVinylRaster=cache.draw(color,target,0,0,radius*2);
   vinylRasterDrawn|=useVinylRaster;
   return useVinylRaster;
  }
  boolean drawPreparedReel(DiscSurfaceRaster<DiscSettings.ReelColor> cache,DiscSettings.ReelColor color,float angle,
      androidx.compose.ui.graphics.drawscope.DrawScope target,float cx,float cy,float diameter){
   if(cache==null)return false;
   if(reelRasterChoice!=color){
    reelRasterChoice=color;
    useReelRaster=cache.ready(color,diameter);
   }
   if(!useReelRaster)return false;
   useReelRaster=cache.draw(color,target,cx,cy,diameter,angle);
   rasterDrawn|=useReelRaster;
   return useReelRaster;
  }
  boolean drawPreparedReelTape(DiscSurfaceRaster<DiscSettings.ReelColor> cache,
      androidx.compose.ui.graphics.drawscope.DrawScope target,float radius){
   if(cache==null)return false;
   var color=DiscSettings.ReelColor.DEFAULT;
   if(!tapeRasterSelected){
    tapeRasterSelected=true;
    // Freeze the sampling path from the first visible frame, including its reflection.
    useTapeRaster=cache.ready(color,radius*2);
   }
   if(!useTapeRaster)return false;
   useTapeRaster=cache.draw(color,target,0,0,radius*2);
   tapeRasterDrawn|=useTapeRaster;
   return useTapeRaster;
  }
  Object paintSource(){
   if(!presentationVisible())return null;
   var item=currentPlaybackSample().item();
   String song=item==null?null:item.getPath();
   if(!Objects.equals(song,observedSong)){
    requestSignature(item,song,CuePlaybackTrack.snapshot());
    observe(song,albumKey(item));
    return resolvePresentation(observedSource);
   }
   Object retained=transitionCover(song);
   if(retained!=null)return retained;
   return resolvePresentation(source());
  }
  Object transitionCover(String song){
   if(motion.style()!=DiscMotionStyle.JEWEL_CASE||song==null||!Objects.equals(song,observedSong))return null;
   boolean returning=motion.closing()||preparingNativeReturn.getValue();
   if(!returning&&!motion.pageEntryAnimating())return null;
   var painted=passPainter.getValue();
   // Reuse the stable artwork through the animation; the primary slot still
   // measures live bounds independently before it takes over.
   return (ownedCover!=null&&painted==ownedSource)||(returning&&fallbackActive)?painted:null;
  }
  Object resolvePresentation(Object live){
   // Hold the artwork that carries the fading ink until both have finished their pass.
   if(motion.closing()&&signatureOverlay.returning(System.nanoTime())&&visualCover()!=null)
    return ownedCover!=null?ownedSource:pendingCover;
   if(live==null&&coverAvailability.missing(observedSong)){
    Object placeholder=placeholder();
    if(placeholder!=null){
     if(visualCover()!=null)clearCover();
     fallbackActive=true;return placeholder;
    }
   }
   fallbackActive=false;
   return resolveCover(live);
  }
  Object resolveCover(Object live){
   if(live!=null&&live!=ownedSource&&live!=lastCaptureFailure)try{
    long started=System.nanoTime();
    DiscImage copy=HostCoverBridge.capture(live);
    var previous=ownedCover;var waiting=pendingCover;
    ownedCover=copy;ownedSource=live;pendingCover=null;
    releaseCover(previous);releaseCover(waiting);
    report("COVER_OWNED source="+System.identityHashCode(live)+" elapsedUs="+elapsedMicros(started));
   }catch(Exception|LinkageError error){lastCaptureFailure=live;report("COVER_CAPTURE_ERROR "+error.getClass().getSimpleName());}
   // The host may dispose every outgoing image node when its own transition
   // finishes. Our already displayed pixels belong to this song, not that node.
   // DiscImage is deliberately NOT a host painter: imageReady() stays false
   // for the retained placeholder until capture of a fresh source succeeds.
   return ownedCover!=null?ownedSource:pendingCover!=null?pendingCover:live;
  }
  boolean presentationVisible(){
   return secondary&&renderAllowed&&Boolean.TRUE.equals(enabled.getValue())&&sheet!=null&&SheetStateBinding.current().visible(sheet);
  }
  void refreshReady(){
   // A reused Canvas need not receive another position callback after collapse,
   // while content() clears ready during the hidden interval. Re-read the live
   // coordinates so readiness cannot remain false for the entire presentation.
   boolean fits=false;
   if(!failed&&widgetRoot!=null&&widgetRoot.isAttached())try{
    long measured=size(widgetRoot);
    fits=Math.abs((int)(measured>>>32)-widgetWidth)<=3&&Math.abs((int)measured-widgetHeight)<=3;
   }catch(Exception ignored){}
   ready.setValue(fits);
  }
  boolean suppress(){
   discRevision.getValue(); // Resolve completion must redraw even while Canvas is waiting.
   sourceRevision.getValue(); // Native subtree/cached image completion is not always a parent recomposition.
   boolean caseUsesImmediateDisc=motion.style()==DiscMotionStyle.JEWEL_CASE&&displaySettings.getValue().amount()>0;
   return presentationVisible()&&Boolean.TRUE.equals(ready.getValue())&&!failed
       &&(fallbackActive||visualCover()!=null||HostCoverBridge.imageReady(source()))
       &&(caseUsesImmediateDisc||pendingCover!=null||Boolean.TRUE.equals(trackPending.getValue())||discResolved());
  }
  void clearEntryTiming(){
   entryTiming=null;
  }
  void restoreNative(){
   entryFrameRequest.setValue(null);entryClockOwner=null;
   entryClockTimedOut=false;drawnEntryPose=null;
   clearCover();clearCase();lastPainted=null;rotation.reset();nextCaseSpinPaint=0;rotationAngle.setValue(0f);
   paintedSpinAngle=null;windowHeld=false;windowRestoreStarted=0;
   clearReturnHandoff();
   clearEntryTiming();coverHandoff=null;coverOrigin=null;keepPrimaryCover.setValue(false);
   secondary=false;ready.setValue(false);widgetRoot=null;revealCycle.reset();motion.reset();trackGate.reset();cueTrack.reset();trackPending.setValue(false);pose.setValue(motion.pose());
   if(suppressionApplied)HostCoverBridge.invalidate(nativeRoot);
   passPainter.setValue(null);suppressionApplied=false;
  }
  void syncVisibility(boolean visible){
   boolean wasVisible=revealCycle.visible();
   RevealCycle.Edge edge=revealCycle.sample(visible);
   if(edge==RevealCycle.Edge.NONE)return;
   entryFrameRequest.setValue(null);entryClockOwner=null;
   entryClockTimedOut=false;drawnEntryPose=null;
   if(edge==RevealCycle.Edge.HIDDEN){
    paintedSpinAngle=null;
    freezeRotation(System.nanoTime());clearCover();clearCase();
    // Keep the click's origin while the host is still settling the initial page.
    if(wasVisible){enteringFromPrimary=false;coverOrigin=null;keepPrimaryCover.setValue(false);}
   }
   // No old pass, pending return or track request may leak into the next presentation.
   motion.reset();trackGate.reset();cueTrack.reset();trackPending.setValue(false);clearReturnHandoff();
   passPainter.setValue(null);suppressionApplied=false;lastPainted=null;
   clearEntryTiming();coverHandoff=null;
   if(edge==RevealCycle.Edge.SHOWN){
    var signatureService=signatures;
    if(signatureService!=null)signatureService.beginDisplay();
    revealMeasured=slowEntryDrawLogged=spinMeasured=false;previousSpinDraw=0;
    boolean fromPrimary=enteringFromPrimary||coverOrigin!=null;
    enterMotion(fromPrimary);
    enteringFromPrimary=false;
    entryTiming=entryTimings.begin(System.nanoTime());
    report("PRESENTATION_READY restart cover-first entry from="+(fromPrimary?"primary":"playbackBar"));
   }
   pose.setValue(motion.pose());HostCoverBridge.invalidate(nativeRoot);
  }
  List<HostCoverBridge.Image> images(){
   var root=nativeRoot;return root!=null&&root.isAttached()?HostCoverBridge.images(root):List.of();
  }
  CoverOrigin captureCoverOrigin(){
   var item=currentPlaybackSample().item();
   String song=item==null?null:item.getPath();
   if(song==null||song.isBlank())return null;
   observe(song,albumKey(item));
   Object current=observedSource;
   if(current!=null)return nativeCoverSlot(images(),null,current,false);
   var settings=displaySettings.getValue();
   if(settings.motionStyle()!=DiscMotionStyle.JEWEL_CASE||settings.amount()==0||!coverAvailability.missing(song))return null;
   var view=viewport.getValue();
   var reference=CoverHandoff.caseReturnOrigin(null,0,view.width(),view.height(),viewportDensity);
   return reference==null?null:nativePlaceholderSlot(images(),reference,null);
  }
  void prepareCaseReturnAnchor(Viewport view){
   var captured=capturedOrigin(view);
   Rect bounds=CoverHandoff.caseReturnOrigin(captured==null?null:captured.bounds(),captured==null?0:captured.layoutArea(),
       view.width(),view.height(),viewportDensity);
   caseReturnAnchor.setValue(bounds==null?null:new CoverOrigin(view,bounds,0));
  }
  void updateViewport(Viewport view,float density){
   if(windowHeld&&(view.width()<=0||view.height()<=0))return;
   boolean changed=!viewport.getValue().equals(view)||viewportDensity!=density;
   viewportDensity=density;
   viewport.setValue(view);
   if(changed&&preparingNativeReturn.getValue()&&motion.style()==DiscMotionStyle.JEWEL_CASE){
    returnPosition.reset();
    returnAdjustment.setValue(CoverHandoff.ReturnAdjustment.ZERO);
    drawnReturn=null;
    prepareCaseReturnAnchor(view);
   }
  }
  CoverOrigin drawOrigin(Viewport view){
   var anchor=caseReturnAnchor.getValue();
   return anchor!=null&&anchor.viewport().equals(view)?anchor:capturedOrigin(view);
  }
  CoverOrigin capturedOrigin(Viewport view){
   return coverOrigin!=null&&coverOrigin.viewport().equals(view)?coverOrigin:null;
  }
  CoverOrigin nativeCoverSlot(List<HostCoverBridge.Image> images,Rect returnOrigin,Object preferredPainter,boolean caseReturn){
   var root=viewportRoot;
   if(root==null||!root.isAttached())return null;
   Viewport measured=viewport.getValue();
   Rect cover=null;
   long area=0;
   for(var image:images){
    if(preferredPainter!=null&&image.painter()!=preferredPainter
        ||!HostCoverBridge.imageReady(image.painter())||!image.coordinates().isAttached())continue;
    if(image.area()<area)break;
    try{
     Rect bounds=root.localBoundingBoxOf(image.coordinates(),false);
     if(caseReturn&&(!CoverHandoff.atLayoutSize(bounds,image.area())
         ||returnOrigin==null&&bounds.getLeft()+bounds.getRight()>=measured.width()))continue;
     if(CoverHandoff.visibleOrigin(bounds,measured.width(),measured.height())
         &&(returnOrigin==null||CoverHandoff.matchesReturnSlot(returnOrigin,bounds))
         &&(cover==null||image.area()>area||bounds.getTop()<cover.getTop())){
      // At equal sizes the lower node can be the cover reflection.
      cover=bounds;area=image.area();
     }
    }catch(RuntimeException ignored){ /* The outgoing node may already be detached. */ }
   }
   return cover==null?null:new CoverOrigin(measured,cover,area);
  }
  CoverOrigin nativePlaceholderSlot(List<HostCoverBridge.Image> images,Rect reference,Object preferredPainter){
   var root=viewportRoot;
   if(root==null||!root.isAttached())return null;
   var view=viewport.getValue();
   for(var image:images){
    Object painter=image.painter();
    if((preferredPainter!=null&&painter!=preferredPainter)||painter==rejectedSource.getValue()
        ||!isPlaceholderPainter(painter))continue;
    // Some host versions attach the painter to the note icon, inside a larger square.
    try{
     var node=image.coordinates();
     long area=image.area();
     for(int level=0;level<4&&node!=null&&node!=root&&node.isAttached();level++){
      Rect bounds=root.localBoundingBoxOf(node,false);
      if(CoverHandoff.atLayoutSize(bounds,area)&&CoverHandoff.visibleOrigin(bounds,view.width(),view.height())
          &&CoverHandoff.matchesPlaceholderSlot(reference,bounds))return new CoverOrigin(view,bounds,area);
      node=node.getParentLayoutCoordinates();
      if(node!=null){
       long dimensions=size(node);
       area=(dimensions>>>32)*(long)(int)dimensions;
      }
     }
    }catch(Exception ignored){ /* The host may detach an outgoing placeholder between samples. */ }
   }
   return null;
  }
  CoverHandoff measureCoverHandoff(Object painter,float side,float aspect){
   if(widgetRoot==null||!widgetRoot.isAttached())return CoverHandoff.FALLBACK;
   for(var image:images()){
    if(image.painter()!=painter||!image.coordinates().isAttached())continue;
    try{
     var bounds=widgetRoot.localBoundingBoxOf(image.coordinates(),false);
     var handoff=CoverHandoff.from(bounds,side,aspect);
     if(handoff!=CoverHandoff.FALLBACK){
      report("COVER_HANDOFF nativePx="+bounds.getWidth()+"x"+bounds.getHeight()
          +" overlaySidePx="+side+" startScale="+handoff.scale()+" centered=true");
      return handoff;
     }
    }catch(RuntimeException ignored){ /* A native layout node can detach during handoff. */ }
   }
   report("COVER_HANDOFF native geometry unavailable");
   return CoverHandoff.FALLBACK;
  }
  boolean owns(Object painter,long drawSize){
   if(!presentationVisible())return false;
   var root=nativeRoot;
   if(root==null||!root.isAttached())return false;
   float w=RootRenderer.x(drawSize),h=RootRenderer.y(drawSize);
   return HostCoverBridge.anyPainter(root,painter,coordinates->{
    try{
     long measured=size(coordinates);
     return Math.abs((int)(measured>>>32)-w)<=Math.max(6,w*.05f)
         &&Math.abs((int)measured-h)<=Math.max(6,h*.05f);
    }catch(Exception ignored){return false;}
   });
  }
  Object placeholder(){
   for(var image:images()){
    Object painter=image.painter();
    if(isPlaceholderPainter(painter)&&painter!=rejectedSource.getValue())return painter;
   }
   return null;
  }
  static boolean isPlaceholderPainter(Object painter){
   if(painter==null)return false;
   return switch(painter.getClass().getName()){
    case "androidx.compose.ui.graphics.painter.BitmapPainter","androidx.compose.ui.graphics.painter.ColorPainter",
        "androidx.compose.ui.graphics.vector.VectorPainter" -> true;
    default -> false;
   };
  }
  Object source(){
   Object captured=artwork.getValue(),rejected=rejectedSource.getValue();
   var current=images();
   List<Object> decoded=new ArrayList<>();
   for(var image:current)if(image.painter()!=rejected&&HostCoverBridge.imageReady(image.painter()))decoded.add(image.painter());
   return coverSelection.select(decoded,captured,System.nanoTime());
  }

  boolean observe(String song,DiscSettings.AlbumKey album){
   coverAvailability.observe(song,System.nanoTime());
   coverSelection.song(song);
   boolean changed=!Objects.equals(song,observedSong);
   boolean albumChanged=!Objects.equals(album,observedAlbum.getValue());
   if(albumChanged)observedAlbum.setValue(album);
   if(changed){
    fallbackActive=false;
    if(motion.style()!=DiscMotionStyle.JEWEL_CASE||song==null||song.isBlank()){
     rotation.reset();rotationAngle.setValue(0f);
    }
    boolean previouslyObserved=observedSong!=null;
    if(song!=null&&!song.isBlank())awaitCover();else clearCover();
    observedSong=song;failed=false;rejectedSource.setValue(null);artwork.setValue(null);
    // Keep native suppression continuous even when the observer runs before
    // the parent's next draw pass. Clearing this state causes a native-layout flash.
    passPainter.setValue(suppressionApplied&&presentationVisible()?pendingCover:null);lastPainted=null;
    if(previouslyObserved&&presentationVisible()&&motion.phase()!=DiscTransition.Phase.WAITING&&!motion.closing()&&!motion.finished()){
     clearEntryTiming();
     trackGate.request(song,System.nanoTime());
     motion.trackChanged();trackPending.setValue(motion.phase()==DiscTransition.Phase.TRACK_WAIT);pose.setValue(motion.pose());
    }
    if(secondary)HostCoverBridge.invalidate(nativeRoot);
   }
   Object current=source();boolean available=HostCoverBridge.imageReady(current);
   boolean missing=coverAvailability.missing(song);
   if(changed||current!=observedSource||available!=observedReady||missing!=observedMissing){
    observedMissing=missing;
    observedSource=current;observedReady=available;
    report("SOURCE_STATE painter="+(current==null?"none":current.getClass().getName())+" decoded="+available+" failed="+failed);
    if(secondary)HostCoverBridge.invalidate(nativeRoot);
    return true;
   }
   return albumChanged;
  }
 }
 private static <T> MutableState<T> state(T value){return SnapshotStateKt.mutableStateOf(value,SnapshotStateKt.structuralEqualityPolicy());}
 public CdPageProbePlugin(PluginContext context){
  super(context);Path p=Paths.get(context.getPluginPath()).toAbsolutePath().normalize();if(p.getFileName()!=null&&p.getFileName().toString().endsWith(".spmod"))p=p.getParent();
  log=p.resolve("cd-sample.log");
 }
 @Override public synchronized void start(){
  if(discSettings!=null)return;
  report("HOST_DETECTED plugin="+getPluginContext().getPluginVersion()+" version="+getPluginContext().getSpwVersion()+" channel="+getPluginContext().getSpwChannel()+" os="+System.getProperty("os.name")+" java="+System.getProperty("java.version"));
  WorkshopApi.Manager manager;
  try{
   manager=WorkshopApi.manager();
   playingPreview=new PlayingCoverPreview(entry->{
    if(!FramingAlbumLibrary.canReadLibrary())return java.util.concurrent.CompletableFuture.completedFuture(null);
    // Library and directory artwork are available even when native drawing is disabled.
    var status=coverStatus;
    if(status!=null&&!entry.trackPaths().isEmpty())try{
     var image=status.labelPreview(entry.trackPaths().getFirst());
     if(image!=null)return java.util.concurrent.CompletableFuture.completedFuture(image);
    }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){/* Try the library and track folder. */}
    return FramingAlbumLibrary.cover(entry,480);
   });
   if(manager.isPermissionGranted(PluginPermission.LIBRARY_READ)){
    currentPlayback=new CurrentPlayback(()->WorkshopApi.playback().getCurrentMediaItem());
    currentPlayback.start();
   }
   discSettings=new DiscSettings(manager.createConfigManager(),this::applyDisplaySettings,
       ()->playingArtwork().source(),this::playingArtwork,this::prepareDefaultAppearance,this::labelSample,playingPreview,
       ()->FramingAlbumLibrary.entry(currentPlaybackSample().item()));
  }catch(RuntimeException|LinkageError error){
   closeResource("playing-preview",playingPreview);playingPreview=null;
   closeResource("current-playback",currentPlayback);currentPlayback=null;
   report("START_FAILED stage=settings cause="+error.getClass().getSimpleName());
   throw new IllegalStateException("插件设置初始化失败",error);
  }
  startDisplay(manager);
 }
 private void startDisplay(WorkshopApi.Manager manager){
  String stage="permissions";
  try{
   var missing=new ArrayList<String>(2);
   if(!manager.isPermissionGranted(PluginPermission.CLASS_TRANSFORM))missing.add("class-transform");
   if(!manager.isPermissionGranted(PluginPermission.LIBRARY_READ))missing.add("library-read");
   if(!missing.isEmpty()){
    report("DISPLAY_UNAVAILABLE stage=permissions missing="+String.join(", ",missing));
    String permissions=missing.size()==2?"方法与 UI Hook 权限和曲库读取权限":
        missing.contains("class-transform")?"方法与 UI Hook 权限":"曲库读取权限";
    warnDisplayUnavailable("缺少"+permissions);
    return;
   }
   stage="host-profile";
   ClassLoader loader=getClass().getClassLoader();
   var profile=HostCompatibility.verify(getPluginContext(),loader);
   stage="cover-binding";
   host=new HostBindings(profile,loader);
   ComposeHostBindings.verify();
   report("HOST_PROFILE "+profile.version());
   stage="painter-binding";
   var painterDraw=PainterDrawBinding.METHOD;
   stage="cover-hook";
   handles.add(WorkshopApi.hookRegistrar().replaceComposable(host.cover.getDeclaringClass().getName(),host.cover.getName(),host.caller,
    List.of("kotlin.jvm.functions.Function0","boolean","boolean","boolean","androidx.compose.ui.Modifier"),50,new ComposableHook(){
     @Override public void Content(UiHookCall call,Composer composer,int changed){content(call,composer);}
    }));
   stage="painter-hook";
   handles.add(WorkshopApi.hookRegistrar().hookMethod(painterDraw.getDeclaringClass().getName(),painterDraw.getName(),
    PainterDrawBinding.PARAMETERS,new MethodHook(50){
     @Override public void before(MethodHookParam call){
      if(Boolean.TRUE.equals(rawSource.get())||!Boolean.TRUE.equals(enabled.getValue()))return;
      Frame owner=find(call.getThisObject(),(Long)call.getArgs()[1]);if(owner==null)return;
      // Capture the new native source even when only its cached layer redraws.
      owner.artwork.setValue(call.getThisObject());
      if(owner.passPainter.getValue()==call.getThisObject())call.setResult(null); // Exact observable source for this draw pass.
     }
    }));
   stage="services";
   localDiscs=new LocalDiscService<>(this::currentDiscSong,DiscImage.decoder(),()->discRevision.setValue(discRevision.getValue()+1),this::report);
   localDiscs.setNames(displaySettings.getValue().localNames());
   localDiscs.start();
   signatures=new CoverSignature(owner->javax.swing.SwingUtilities.invokeLater(()->{
    if(running&&signatures==owner)signatureRevision.setValue(signatureRevision.getValue()+1);
   }));
   renderWarmupPending=true;renderWarmupDone=false;entryTimings.restart();
   generatedCdRaster=new GeneratedCdRaster(this::report);
   reelRasters=DiscSurfaceRaster.reel(this::report);
   reelTapeRaster=DiscSurfaceRaster.tape(this::report);
   vinylSurfaceRaster=DiscSurfaceRaster.vinyl(this::report);
   if(displaySettings.getValue().rotate())prepareRotationBinding();
   enabled.setValue(true);running=true;
   // Swing Timer actions execute on Compose Desktop's UI event thread; native
   // layout nodes must not be traversed by the local-image decode worker.
   sourceObserver=new javax.swing.Timer(100,event->observeSources());sourceObserver.start();
   animationClock=new javax.swing.Timer(ACTIVE_FRAME_MS,event->animateFrames());animationClock.setCoalesce(true);animationClock.start();
   report("START "+getPluginContext().getPluginVersion()+" Host Binding; retained pixels are not readiness; entryStart=sourceReady; coverCdRaster=true; vinylSurfaceRaster=true; layeredReel=true; hooks="+handles.size());
  }catch(Exception|LinkageError error){
   boolean incompatible=stage.equals("host-profile")||stage.equals("cover-binding")||stage.equals("painter-binding");
   String reason=stage.equals("host-profile")&&error instanceof IllegalStateException?error.getMessage():error.getClass().getSimpleName();
   report((incompatible?"HOST_REJECTED":"DISPLAY_UNAVAILABLE")+" stage="+stage+" cause="+reason);
   stopDisplay();
   warnDisplayUnavailable(incompatible?"当前椒盐版本的绘制接口尚未适配":"无法接入播放器的封面绘制");
  }
 }
 // Auxiliary artwork observation is registered after the main startup batch.
 // A host that rejects coroutine hooks can still publish its normal cover painter.
 private synchronized void installCoverStatus(){
  if(!running||coverStatusAttempted)return;
  coverStatusAttempted=true;
  try{
   var status=new HostCoverStatus(coverAvailability,this::currentSong);
   handles.add(status.install());
   coverStatus=status;
  }catch(Exception|LinkageError unavailable){
   report("COVER_STATUS_UNAVAILABLE cause="+unavailable.getClass().getSimpleName());
  }
 }
 private void warnDisplayUnavailable(String reason){
  try{
   WorkshopApi.ui().toast("数字化碟片暂时无法出碟："+reason+"。仍可打开插件设置，播放页保留原生封面。",
       WorkshopApi.Ui.ToastType.Warning);
  }catch(RuntimeException|LinkageError error){
   report("DISPLAY_NOTICE_UNAVAILABLE cause="+error.getClass().getSimpleName());
  }
 }
 @SuppressWarnings("unchecked")
 private void content(UiHookCall call,Composer composer){
  if(!enabled.getValue()){
   // A replacement may run before activation or during rollback.
   composer.startReplaceGroup(0x43445253);
   var args=call.getArguments();
   drawOriginal(args,(Modifier)args.get(4),composer,(Function0<Unit>)args.get(0),(Boolean)args.get(1));
   composer.endReplaceGroup();
   return;
  }
  composer.startReplaceGroup(0x43445254);
  Object remembered=composer.rememberedValue();Frame frame;
  if(remembered==Composer.Companion.getEmpty()){
   frame=new Frame();composer.updateRememberedValue(frame);synchronized(frames){frames.add(new WeakReference<>(frame));}
  }else frame=(Frame)remembered;
  Density density=(Density)composer.consume(CompositionLocalsKt.getLocalDensity());
  frame.sheet=(PlayerSheetState)composer.consume(host.sheetLocal());
  var window=composer.consume(LocalAwtWindowKt.getLocalAwtWindow());
  frame.desktopWindow=window instanceof java.awt.Frame desktop?desktop:null;
  final DiscSettings.Values display=displaySettings.getValue();
  final int amount=display.amount();final boolean front=display.front();
  var args=call.getArguments();frame.renderAllowed=(Boolean)args.get(3);
  boolean lyrics=(Boolean)args.get(1);
  frame.nativeLyrics=lyrics;
  if(!lyrics&&!frame.secondary){
   if(frame.enteringFromPrimary&&frame.coverOrigin==null)frame.coverOrigin=frame.captureCoverOrigin();
   frame.keepPrimaryCover.setValue(frame.coverOrigin!=null);
   frame.trackGate.reset();frame.enterMotion(true);frame.pose.setValue(frame.motion.pose());
  }
  // Native return paths may change the page before invoking our cover callback.
  // Retain the secondary visual until its disc is fully retracted.
  if(lyrics&&frame.secondary&&!frame.motion.finished()){
   frame.retainingReturn.setValue(true);
   frame.closeMotion(System.nanoTime(),()->{},amount>0);
  }
  boolean visualLyrics=lyrics&&!frame.retainingReturn.getValue();
  if(visualLyrics){
   if(frame.secondary)frame.restoreNative();
   frame.enteringFromPrimary=frame.sheet!=null&&SheetStateBinding.current().visible(frame.sheet);
  }
  frame.secondary=!visualLyrics;
  Function0<Unit> nativeToggle=(Function0<Unit>)args.get(0);
  Function0<Unit> animatedToggle=()->{
   if(frame.secondary&&(frame.motion.closing()||frame.motion.finished()))return Unit.INSTANCE;
   if(!frame.secondary){
    frame.enteringFromPrimary=true;
    frame.coverOrigin=frame.captureCoverOrigin();
    nativeToggle.invoke();return Unit.INSTANCE;
   }
   if(frame.orbitShown.getValue()||frame.orbitTravel.getValue()>0){
    frame.showOrbit(false);return Unit.INSTANCE;
   }
   if(!frame.suppressionApplied){nativeToggle.invoke();return Unit.INSTANCE;}
   frame.closeMotion(System.nanoTime(),()->{
    if(!frame.nativeLyrics)nativeToggle.invoke();
   },amount>0);
   return Unit.INSTANCE;
  };
  boolean windowHeld=frame.holdWindowPresentation(System.nanoTime());
  boolean active=windowHeld?frame.revealCycle.visible():frame.presentationVisible();
  if(!windowHeld){
   frame.syncVisibility(active);
   if(active)resumeAnimationClock();
  }
  Viewport viewport=frame.viewport.getValue();
  if(frame.coverOrigin!=null&&!frame.coverOrigin.viewport().equals(viewport)){
   frame.coverOrigin=null;frame.keepPrimaryCover.setValue(false);
  }
  boolean caseLayout=!visualLyrics&&frame.motion.style()==DiscMotionStyle.JEWEL_CASE&&amount>0;
  SelfDrawLayout plan=caseLayout?SelfDrawLayout.fitJewelCase(viewport.width(),viewport.height(),density.getDensity())
      :SelfDrawLayout.fit(viewport.width(),viewport.height(),density.getDensity(),!visualLyrics,
          visualLyrics?DiscExposure.DEFAULT:amount);
  if(caseLayout)frame.casePageSize=JewelCaseRenderer.pageSize(plan.side(),density.getDensity());
  frame.widgetWidth=plan.width();frame.widgetHeight=plan.height();
  if(!active||!plan.usable(density.getDensity()))frame.ready.setValue(false);
  Modifier box=SizeKt.fillMaxSize((Modifier)args.get(4),1f);
  box=OnGloballyPositionedModifierKt.onGloballyPositioned(box,c->{
   frame.viewportRoot=c;
   try{
    long size=size(c);
    var viewportSize=new Viewport((int)(size>>>32),(int)size);
    frame.updateViewport(viewportSize,density.getDensity());
    warmupViewport=new WarmupViewport(viewportSize,density.getDensity());
   }catch(Exception e){report("VIEWPORT_ERROR "+e.getClass().getSimpleName());}
   return Unit.INSTANCE;
  });
  if(!visualLyrics)box=DrawModifierKt.drawWithContent(box,scope->{
   // Observes both enabled and ready. Turning the new widget on/off refreshes
   // cached native image layers so the fallback never stays blank/duplicated.
   if(frame.windowHeld){scope.drawContent();return Unit.INSTANCE;}
   var timing=frame.entryTiming;
   long handoffStarted=timing==null?0:System.nanoTime();
   Object selected=frame.paintSource();
   frame.passPainter.setValue(frame.suppress()?selected:null);
   boolean suppression=frame.passPainter.getValue()!=null;
   if(suppression&&frame.keepPrimaryCover.getValue())frame.keepPrimaryCover.setValue(false);
   String diagnostic="secondary="+frame.secondary+" allowed="+frame.renderAllowed+" ready="+frame.ready.getValue()+" failed="+frame.failed+" owned="+(frame.ownedCover!=null)+" placeholder="+(frame.pendingCover!=null)+" selected="+(selected!=null)+" phase="+frame.motion.phase()+" custom="+suppression;
   if(!diagnostic.equals(frame.handoffDiagnostic)){frame.handoffDiagnostic=diagnostic;report("DRAW_HANDOFF "+diagnostic);}
   if(suppression!=frame.suppressionApplied){frame.suppressionApplied=suppression;HostCoverBridge.invalidate(frame.nativeRoot);}
   if(timing!=null)timing.handoff(System.nanoTime()-handoffStarted);
   scope.drawContent();return Unit.INSTANCE;
  });
  final boolean show=active&&plan.usable(density.getDensity());
  BoxKt.Box(box,Alignment.Companion.getTopStart(),false,(boxScope,c,flags)->{
   c.startReplaceGroup(0x43444e41);
   Modifier nativeModifier=OnGloballyPositionedModifierKt.onGloballyPositioned(Modifier.Companion,coords->{frame.nativeRoot=coords;return Unit.INSTANCE;});
   // The sibling Canvas owns ALL secondary pixels, including its reflection.
   // Suppress native root content as a whole so cached native reflection layers
   // cannot survive the Painter hook and appear at the old cover position.
   if(!visualLyrics)nativeModifier=DrawModifierKt.drawWithContent(nativeModifier,nativeScope->{
    if(frame.passPainter.getValue()==null)nativeScope.drawContent();return Unit.INSTANCE;
   });
   boolean primaryCover=visualLyrics||frame.keepPrimaryCover.getValue()||frame.preparingNativeReturn.getValue();
   drawOriginal(args,nativeModifier,c,animatedToggle,primaryCover);
   c.endReplaceGroup();
   c.startReplaceGroup(0x43444f57);
   if(show){
    try{
     kotlin.jvm.functions.Function1<androidx.compose.ui.graphics.GraphicsLayerScope,Unit> layerTransform=layer->{
      // Move the whole layer so the incoming cover and reflection stay within its recording bounds.
      var origin=frame.drawOrigin(viewport);
      var translation=origin==null?null:CoverHandoff.translationFrom(origin.bounds(),plan);
      float remaining=DiscTransition.coverReturnFraction(frame.pose.getValue().scale());
      var alignment=frame.returnAdjustment.getValue();
      var offset=CoverHandoff.translationAt(translation,alignment,remaining);
      layer.setTranslationX(offset.x());
      layer.setTranslationY(offset.y());
      frame.appliedCoverTranslation=offset;
      return Unit.INSTANCE;
     };
     boolean inspect=caseLayout&&frame.orbitShown.getValue();
     var orbitArea=caseLayout?SelfDrawLayout.orbitArea(viewport.height(),density.getDensity()):null;
     var orbitScale=orbitArea==null?null:JewelCaseOrbit.ViewScale.fit(plan.side(),plan.width(),orbitArea.verticalRadius());
     Modifier widget=inspect
         ?CanvasWidget.surface(plan,density.getDensity(),layerTransform)
         :CanvasWidget.modifier(plan,density.getDensity(),animatedToggle,layerTransform);
     widget=OnGloballyPositionedModifierKt.onGloballyPositioned(widget,coords->{
      frame.widgetRoot=coords;
      if(frame.windowHeld&&!coords.isAttached())return Unit.INSTANCE;
      if(!frame.failed)try{
       long measured=size(coords);boolean fits=coords.isAttached()&&Math.abs((int)(measured>>>32)-plan.width())<=3&&Math.abs((int)measured-plan.height())<=3;
       frame.ready.setValue(fits);
       if(!fits){String error="expected="+plan.width()+"x"+plan.height()+" actual="+(int)(measured>>>32)+"x"+(int)measured;
        if(!error.equals(frame.lastBoundsError)){frame.lastBoundsError=error;report("SELF_DRAW_BOUNDS "+error);}
       }
      }catch(Exception e){frame.ready.setValue(false);}
      return Unit.INSTANCE;
     });
     widget=CanvasWidget.hover(widget,frame::moveCoverPointer,frame::leaveCoverPointer);
     c.startReplaceGroup(0x43445349);
     var sheetIcons=caseLayout?SaltControls.sheetIcons(ImageKt.getImage(Icons.Outlined.INSTANCE),
         ListKt.getList(Icons.Outlined.INSTANCE),CollectionsKt.getCollections(Icons.Outlined.INSTANCE),c,0):null;
     c.endReplaceGroup();
     CanvasKt.Canvas(widget,scope->{
      // Read before the early return: even an empty cached draw must remain
      // subscribed to the next source publication and recover without layout.
      DiscTransition.Pose motion=frame.pose.getValue();
      float orbitTravel=caseLayout?frame.orbitTravel.getValue():0f;
      boolean discVisible=orbitTravel<JewelCaseOrbit.LATCH_POINT;
      float playbackAngle=frame.discAngleForDraw(orbitTravel);
      final String drawSong=frame.observedSong;
      MediaItem playback;
      try{playback=discPlayback();}catch(Exception unavailable){playback=cueMedia.visible(null,System.nanoTime());}
      String playbackSong=playback==null?null:playback.getPath();
      DrawCover selected=frame.drawCover(drawSong,playbackSong,motion.exposed());
      if(selected==null)return Unit.INSTANCE;
      var motionStyle=frame.motion.style();
      float angle=(playbackAngle+motionStyle.roll(selected.exposed(),amount))%360f;
      Object painter=selected.painter();
      var timing=frame.entryTiming;
      boolean firstPaint=frame.lastPainted!=painter;
      boolean firstReveal=discVisible&&!frame.revealMeasured&&selected.exposed()>0&&amount>0;
      var phase=frame.motion.phase();
      boolean measureEntry=!frame.slowEntryDrawLogged
          &&(phase==DiscTransition.Phase.COVER||phase==DiscTransition.Phase.OPENING);
      boolean measureSpin=discVisible&&display.rotate()&&amount>0&&!frame.spinMeasured
          &&(phase==DiscTransition.Phase.OPENING||phase==DiscTransition.Phase.OPEN);
      long started=firstPaint||firstReveal||measureEntry||measureSpin||timing!=null?System.nanoTime():0;
      long reflectionNanos=0;
      try{
       if(discVisible)discRevision.getValue(); // Includes same-song disc image replacement.
       signatureRevision.getValue();
       LocalDiscService<DiscImage> service=localDiscs;
       var album=frame.observedAlbum.getValue();
       var appearance=display.appearanceFor(album);
       var style=appearance.style().forMissingCover(frame.fallbackActive);
       var vinylColor=resolveVinylColor(appearance.finish(),album,drawSong);
       var selectedReelColor=appearance.reelColor();
       var reelColor=style==DiscSettings.Style.REEL&&selectedReelColor==DiscSettings.ReelColor.RANDOM
         ?reelRandom.resolve(album!=null?album:DiscSettings.AlbumKey.of(null,null,null,0,drawSong)):selectedReelColor;
       DiscImage cover=selected.cover();
       var bounds=cover==null||display.trimCover()==CoverWhiteBorders.Mode.OFF?null:cover.coverBounds(display.trimCover());
       boolean trim=bounds!=null;
       float aspect=cover==null?(caseLayout?RootRenderer.painterAspect(painter):1f):trim?bounds.displayAspect():cover.aspect();
       var framing=!discVisible||cover==null?null:display.framingFor(album,style);
       var framedBounds=framing==null?null:cover.labelBounds(framing.crop());
       float framedAspect=framedBounds==null?aspect:(float)framedBounds.width()/framedBounds.height();
       boolean discHidden=(caseLayout?motion.exposed():selected.exposed())==0;
       var cdCache=generatedCdRaster;
       var cdKey=discVisible&&style==DiscSettings.Style.CD&&cover==frame.ownedCover
           ?GeneratedCdRaster.Key.of(cover,framedBounds==null?bounds:framedBounds,framedAspect,
               caseLayout?JewelCaseRenderer.discDiameter(plan.side()):RootRenderer.discRadius(plan.side(),aspect,trim)*2,framing):null;
       frame.cdRasterDrawn=false;
       if(discVisible&&(discHidden||cdKey==null))frame.cdRasterChoice=null;
       var reelCache=reelRasters;
       var tapeCache=reelTapeRaster;
       var vinylCache=vinylSurfaceRaster;
       frame.rasterDrawn=false;
       frame.tapeRasterDrawn=false;
       frame.vinylRasterDrawn=false;
       if(discVisible&&(discHidden||!style.vinyl()))frame.vinylRasterChoice=null;
       if(discVisible&&(discHidden||style!=DiscSettings.Style.REEL))frame.reelRasterChoice=null;
       if(discVisible&&(discHidden||!style.reel()))frame.tapeRasterSelected=false;
       final MediaItem activeItem=playback;
       final String readyCoverSong=selected.exposed()>0?drawSong:null;
       RootRenderer.Disc disc=discVisible?new RootRenderer.Disc(){
        @Override public boolean draw(androidx.compose.ui.graphics.drawscope.DrawScope target,float cx,float cy,float diameter){
         try{
          return service==null||service.drawResolved(drawSong,image->image.draw(target,cx,cy,diameter));
         }
         catch(Exception error){report("LOCAL_CD_DRAW_ERROR "+error.getClass().getSimpleName());return true;}
        }
        @Override public RootRenderer.LocalFace localFace(androidx.compose.ui.graphics.drawscope.DrawScope target,
            float cx,float cy,float diameter)throws Exception{
         return caseLayout?frame.drawCaseDisc(service,readyCoverSong,activeItem,image->image.draw(target,cx,cy,diameter))
             :RootRenderer.Disc.super.localFace(target,cx,cy,diameter);
        }
        @Override public boolean drawReelFace(androidx.compose.ui.graphics.drawscope.DrawScope target,float cx,float cy,float diameter){
         return frame.drawPreparedReel(reelCache,reelColor,angle,target,cx,cy,diameter);
        }
        @Override public boolean drawCoverCd(androidx.compose.ui.graphics.drawscope.DrawScope target,float cx,float cy,float diameter){
         return cdKey!=null&&frame.drawPreparedCd(cdCache,cdKey,target,cx,cy,diameter);
        }
        @Override public boolean drawVinylSurface(androidx.compose.ui.graphics.drawscope.DrawScope target,float radius){
         return frame.drawPreparedVinyl(vinylCache,vinylColor,target,radius);
        }
        @Override public boolean drawReelTape(androidx.compose.ui.graphics.drawscope.DrawScope target,float radius){
         return frame.drawPreparedReelTape(tapeCache,target,radius);
        }
       }:null;
       var canvas=scope.getDrawContext().getCanvas();canvas.save();
       try{
        float travel=DiscExposure.fraction(amount)*.5f;
        float offset=caseLayout?0:plan.side()*travel*motion.centered();
        float pivot=caseLayout?plan.width()*.5f:plan.side()*(.5f+travel-travel*motion.centered());
        var origin=frame.drawOrigin(viewport);
        var translation=origin==null?null:CoverHandoff.translationFrom(origin.bounds(),plan);
        var handoff=frame.coverHandoff;
        if(handoff==null&&(phase==DiscTransition.Phase.WAITING||phase==DiscTransition.Phase.COVER
            ||(caseLayout&&phase==DiscTransition.Phase.OPENING))){
         // Use the same outgoing bounds for scaling and translation.
         if(origin==null)handoff=frame.measureCoverHandoff(painter,plan.side(),aspect);
         else{
          handoff=CoverHandoff.from(origin.bounds(),plan.side(),aspect);
          report("COVER_HANDOFF moving=true dx="+translation.x()+" dy="+translation.y()+" startScale="+handoff.scale());
         }
         frame.coverHandoff=handoff;
        }
        float shrink=DiscTransition.coverReturnFraction(motion.scale());
        boolean returningCover=shrink>0&&origin!=null&&(cover!=null||caseLayout)&&frame.preparingNativeReturn.getValue();
        // The native slot survives a song change. Fit the current artwork to
        // that slot even if its aspect ratio or the Canvas size changed.
        var alignment=frame.returnAdjustment.getValue();
        if(returningCover)handoff=CoverHandoff.fromSlot(origin.bounds(),plan.side(),alignment.sideDelta());
        float scale=handoff==null?motion.scale():handoff.animatedScale(shrink);
        float coverRadius=CoverHandoff.coverCornerRadius(scale,density.getDensity());
        boolean hoverReady=frame.hoverReady();
        boolean hasRear=caseLayout&&frame.hasRearArtwork(playback);
        boolean showRear=discVisible&&hasRear&&frame.caseRearShown.getValue();
        frame.coverLayer.nativeScale=handoff==null?DiscTransition.COVER_START_SCALE:handoff.scale();
        frame.coverLayer.tilt=(!caseLayout||frame.caseCover.getValue())&&(hoverReady||phase==DiscTransition.Phase.CLOSING)
            ?frame.coverTilt.getValue():CoverHover.Tilt.FLAT;
        if(hoverReady){
         float width=RootRenderer.fittedWidth(plan.side(),aspect),height=RootRenderer.fittedHeight(plan.side(),aspect);
         frame.coverHover.bounds((caseLayout?0:offset)+(plan.side()-width)*.5f,(plan.side()-height)*.5f,width,height);
        }
        canvas.translate(offset+pivot,plan.side()*.5f);
        canvas.scale(scale,scale);
        canvas.translate(-pivot,-plan.side()*.5f);
        boolean coverOnly=amount==0;
        boolean closing=phase==DiscTransition.Phase.CLOSING;
        long signatureNow=System.nanoTime();
        var signatureService=signatures;
        var signature=signatureService!=null&&!closing&&!selected.outgoing()?signatureService.display(drawSong):null;
        boolean continuingSignature=signature!=null&&signature.continuing();
        if(signature!=null)frame.signatureFade.bind(signature.presentation(),signature.artwork());
        var signaturePhase=CoverSignatureFade.playbackPhase(phase,frame.motion.pageEntryAnimating(),continuingSignature);
        boolean showingSignature=(!caseLayout||orbitTravel>0||frame.caseCover.getValue()&&!showRear)
            &&CoverSignatureFade.settled(signaturePhase,coverOnly);
        // The waiting cover can carry the same signature while the new track's cover loads.
        boolean matchingCover=cover!=null&&(cover==frame.ownedCover||(continuingSignature&&cover==frame.pendingCover));
        var signatureArtwork=showingSignature&&signature!=null&&matchingCover&&!frame.fallbackActive?signature.artwork():null;
        if(!selected.outgoing()&&signature==null&&phase==DiscTransition.Phase.OPEN&&cover!=frame.pendingCover)
         frame.signatureOverlay.clear();
        boolean signatureReady=signatureArtwork!=null&&frame.signatureOverlay.prepare(signatureArtwork,cover,bounds,aspect);
        boolean animateSignature=signatureReady&&signature.animate();
        var revealStyle=frame.signatureOverlay.directional()?CoverSignatureFade.Reveal.SWEEP:CoverSignatureFade.Reveal.FADE;
        var signatureReveal=closing||selected.outgoing()?null:frame.signatureFade.sample(signaturePhase,coverOnly,signatureReady,
            revealStyle,animateSignature,signatureNow);
        RootRenderer.Source source=cover==null?null:new RootRenderer.Source(){
         @Override public boolean opaqueCover(){return cover.opaqueCover();}
         public void draw(androidx.compose.ui.graphics.drawscope.DrawScope target,float w,float h)throws Exception{
          if(trim)cover.drawTrimmedCover(target,w,h,bounds);else cover.drawCover(target,w,h);
         }
         @Override public void drawSleeveOverlay(androidx.compose.ui.graphics.drawscope.DrawScope target,float w,float h){
          if(closing){
           frame.signatureOverlay.drawReturning(target,w,h,cover,signatureNow);
          }else if(selected.outgoing()){
           frame.signatureOverlay.drawRetained(target,w,h,cover);
          }else if(frame.signatureOverlay.draw(target,w,h,signatureReveal)&&signature!=null){
           signatureService.recordPaint(drawSong,signature,signatureReveal.progress()==1f);
          }
         }
         @Override public RootRenderer.FramedArtwork vinylLabel(){return framedArtwork();}
         @Override public RootRenderer.FramedArtwork discArtwork(){return framedArtwork();}
         private RootRenderer.FramedArtwork framedArtwork(){
          return framing==null?null:new RootRenderer.FramedArtwork(
              (target,w,h)->cover.drawTrimmedCover(target,w,h,framedBounds),framedAspect,framing);
         }
        };
        float exposed=caseLayout?motion.exposed():selected.exposed();
        if(caseLayout&&frame.jewelCase==null)frame.jewelCase=takeCaseRenderer();
        if(discVisible&&service!=null&&drawSong!=null&&Objects.equals(drawSong,playbackSong)){
         if(exposed==0&&amount>0&&!frame.motion.closing()&&!frame.motion.finished()){
          var status=service.artworkStatus(drawSong);
          if(cdCache!=null&&cdKey!=null&&status.resolved()&&status.fileName()==null)cdCache.prepare(cdKey);
          frame.prepareHiddenDisc(scope,exposed,amount,aspect,trim,style,vinylColor,reelColor,
              ComposeHostBindings::path,()->status);
         }
        }
        if(caseLayout){
         var booklet=frame.caseAlbum.getValue();
         var current=frame.caseCurrent.getValue();
         var artwork=source==null?RootRenderer.painterSource(painter,()->rawSource.set(true),()->rawSource.remove(),frame.fallbackActive):source;
         float viewerCenterY=orbitArea.centerY()-plan.top();
         if(discVisible){
          var closingForOrbit=orbitTravel>0
              ?JewelCaseOrbit.Closing.at(orbitTravel,plan.side(),orbitScale.home(),viewerCenterY):null;
          float lid=closingForOrbit==null?exposed:exposed*closingForOrbit.progress();
          frame.jewelCase.draw(scope,artwork,disc,frame.coverLayer,plan.side(),aspect,coverRadius,lid,angle,
              style,vinylColor,reelColor,booklet,current,frame.caseFrame.getValue(),frame.caseCover.getValue(),
              lid>.5f?frame.sheetControls(hasRear,display.trimCover()):JewelCaseRenderer.SheetControls.BOOKLET,
              hasRear,showRear,lid==1f?frame.sheetHint(hasRear):null,
              casePage(frame,booklet),frame.casePageSize,closingForOrbit,sheetIcons);
         }else{
          var view=JewelCaseOrbit.viewAt(orbitTravel,frame.orbitPose.getValue());
          frame.jewelCase.drawOrbit(scope,artwork,plan.width(),plan.side(),aspect,view,orbitScale.at(view.zoom()),
              viewerCenterY,JewelCaseBooklet.spineTitle(booklet,current),hasRear);
         }
        }else if(cover!=null)RootRenderer.paint(scope,aspect,source,disc,ComposeHostBindings::path,exposed,amount,front,frame.frontDiscLayer,angle,style,vinylColor,trim,reelColor,frame.coverLayer,coverRadius);
        else RootRenderer.draw(scope,painter,()->rawSource.set(true),()->rawSource.remove(),disc,exposed,amount,front,frame.frontDiscLayer,angle,frame.fallbackActive,style,vinylColor,reelColor,frame.coverLayer,coverRadius);
        float gap=4*density.getDensity();
        float reflectedHeight=Math.max(0,plan.height()-plan.side()-gap);
        boolean mirrorClosedCover=caseLayout&&discVisible&&exposed<.14f;
        if((!caseLayout||mirrorClosedCover)&&(reflectedHeight>0||returningCover)){
         var band=ReflectionRenderer.returning(plan.side(),RootRenderer.fittedHeight(plan.side(),aspect),
             reflectedHeight,gap,returningCover?shrink:0);
         if(mirrorClosedCover)band=new ReflectionRenderer.Band(band.edge(),band.gap(),band.height(),band.opacity()*(1-exposed/.14f));
         // The recording layer allows out-of-bounds paint like the native cover.
         // Limit the longer return reflection in viewport coordinates without relayout.
         float translatedY=returningCover?(translation.y()+alignment.y())*shrink:0f;
         float clipBottom=returningCover
             ?plan.side()*.5f+(viewport.height()-Math.round(plan.top())-translatedY-plan.side()*.5f)/scale
             :plan.height();
         if(frame.reflection==null)frame.reflection=new ReflectionRenderer();
         long reflectionStarted=started==0?0:System.nanoTime();
         try{
          float mirrorExposure=exposed;
          if(!front&&!trim&&exposed>0&&service!=null){
           var artwork=service.artworkStatus(drawSong);
           if(artwork.resolved()&&artwork.fileName()==null){
            mirrorExposure=RootRenderer.reflectedExposure(scope,exposed,amount,band.sourceTop());
           }
          }
          float reflected=mirrorExposure;
          if(timing!=null&&reflected>0)timing.discReflection(started);
          frame.reflection.draw(scope,caseLayout||reflected!=0?plan.width():plan.side(),band,clipBottom,()->{
           if(mirrorClosedCover){
            var artwork=source==null?RootRenderer.painterSource(painter,()->rawSource.set(true),()->rawSource.remove(),frame.fallbackActive):source;
            canvas.save();
            try{
             canvas.translate(plan.side()*.5f,0);
             RootRenderer.paintCaseCover(scope,artwork,ComposeHostBindings::path,plan.side(),aspect,frame.coverLayer,coverRadius);
            }finally{canvas.restore();}
           }else if(cover!=null)RootRenderer.paint(scope,aspect,source,disc,ComposeHostBindings::path,reflected,amount,front,frame.frontDiscLayer,angle,style,vinylColor,trim,reelColor,frame.coverLayer,coverRadius);
           else RootRenderer.draw(scope,painter,()->rawSource.set(true),()->rawSource.remove(),disc,reflected,amount,front,frame.frontDiscLayer,angle,frame.fallbackActive,style,vinylColor,reelColor,frame.coverLayer,coverRadius);
          });
         }catch(Exception error){report("REFLECTION_ERROR "+error.getClass().getSimpleName());}
         finally{if(reflectionStarted!=0)reflectionNanos=System.nanoTime()-reflectionStarted;}
        }
        if(returningCover&&shrink==1f&&exposed==0f)
         frame.drawnReturn=CoverHandoff.ReturnFrame.painted(plan,scale,alignment,CoverHandoff.translationAt(translation,alignment,shrink));
       }finally{canvas.restore();}
       if(discVisible&&selected.exposed()>0)frame.paintedSpinAngle=playbackAngle;
       if(caseLayout||selected.exposed()==motion.exposed())frame.drawnEntryPose=motion;
       if(timing!=null){
        timing.paint(phase,started,System.nanoTime()-started,reflectionNanos);
        if(phase==DiscTransition.Phase.OPEN){
         frame.clearEntryTiming();
         String summary=entryTimings.complete(timing);
         if(summary!=null)report(summary);
        }
       }
       if(measureSpin){
        if(phase==DiscTransition.Phase.OPEN&&playbackAngle!=0&&selected.exposed()>0){
         frame.spinMeasured=true;
         long gap=frame.previousSpinDraw==0?0:(started-frame.previousSpinDraw)/1_000;
         report("ROTATION_FIRST_DRAW style="+style+" gapUs="+gap+" elapsedUs="+elapsedMicros(started)
             +" reflectionUs="+reflectionNanos/1_000+" reelRaster="+frame.rasterDrawn+" tapeRaster="+frame.tapeRasterDrawn+" cdRaster="+frame.cdRasterDrawn+" vinylRaster="+frame.vinylRasterDrawn);
        }
        frame.previousSpinDraw=started;
       }
       if(firstPaint){
        frame.lastPainted=painter;
        long drawMicros=elapsedMicros(started);
        report("SELF_DRAW prepared="+renderWarmupDone+" source="+painter.getClass().getName()
            +" widgetPx="+plan.width()+"x"+plan.height()+" coverSidePx="+plan.side()+" secondary="+plan.secondary()
            +" elapsedUs="+drawMicros+" canvasLayer="+CanvasWidget.hasDrawingLayer(frame.widgetRoot));
       }
       if(measureEntry){
        long drawMicros=elapsedMicros(started);
        if(drawMicros>=24_000){
         frame.slowEntryDrawLogged=true;
         report("ENTRY_SLOW_DRAW phase="+phase+" elapsedUs="+drawMicros+" reflectionUs="+reflectionNanos/1_000);
        }
       }
       if(firstReveal){
        frame.revealMeasured=true;
        long drawMicros=elapsedMicros(started);
        var artwork=service==null?null:service.artworkStatus(drawSong);
        String artworkKind=artwork==null||!artwork.resolved()?"unresolved":artwork.fileName()==null?"generated":"local";
        report("FIRST_REVEAL_DRAW elapsedUs="+drawMicros+" reflectionUs="+reflectionNanos/1_000
            +" style="+style+" artwork="+artworkKind+" reelRaster="+frame.rasterDrawn+" tapeRaster="+frame.tapeRasterDrawn+" cdRaster="+frame.cdRasterDrawn+" vinylRaster="+frame.vinylRasterDrawn);
       }
      }catch(Throwable error){frame.clearEntryTiming();frame.clearCover();frame.passPainter.setValue(null);frame.rejectedSource.setValue(painter);HostCoverBridge.invalidate(frame.nativeRoot);report("SELF_DRAW_SOURCE_ERROR native fallback until a fresh source: "+error.getClass().getSimpleName());}
      return Unit.INSTANCE;
     },c,0);
     c.startReplaceGroup(0x43444f49);
     if(inspect){
      var input=CanvasWidget.position(plan.left(),orbitArea.top(),plan.width(),orbitArea.height(),density.getDensity());
      SpacerKt.Spacer(OrbitGestures.attach(input,plan.side(),change->{
       if(frame.orbitShown.getValue()&&frame.orbitTravel.getValue()==1f)
        frame.orbitPose.setValue(change.apply(frame.orbitPose.getValue()));
      }),c,0);
     }
     c.endReplaceGroup();
     c.startReplaceGroup(0x4344434a);
     if(caseLayout&&(frame.caseControlsReady.getValue()||frame.orbitShown.getValue())&&!frame.retainingReturn.getValue()
         &&frame.ready.getValue()&&!frame.failed&&frame.passPainter.getValue()!=null
         &&!frame.motion.closing())caseControls(c,frame,plan,orbitArea,density.getDensity(),display.trimCover());
     c.endReplaceGroup();
     c.startReplaceGroup(0x43444546);
     var entryRequest=frame.entryFrameRequest.getValue();
     if(entryRequest!=null)
      EffectsKt.LaunchedEffect(entryRequest,(scope,completion)->frame.driveEntryFrames(entryRequest,completion),c,0);
     c.endReplaceGroup();
     c.startReplaceGroup(0x43444548);
     var hoverRequest=frame.hoverFrameRequest.getValue();
     if(hoverRequest!=null)
      EffectsKt.LaunchedEffect(hoverRequest,(scope,completion)->frame.driveHoverFrames(hoverRequest,completion),c,0);
     c.endReplaceGroup();
    }catch(Exception error){frame.failed=true;frame.ready.setValue(false);report("WIDGET_ERROR "+error.getClass().getSimpleName());}
   }
   c.endReplaceGroup();return Unit.INSTANCE;
  },composer,0,0);
  composer.endReplaceGroup();
 }
 private static int casePage(Frame frame,JewelCaseBooklet.Album album){
  int last=album==null?0:Math.max(0,(album.rows().size()-1)/frame.casePageSize);
  return Math.min(frame.casePage.getValue(),last);
 }
 private void caseControls(Composer c,Frame frame,SelfDrawLayout plan,SelfDrawLayout.OrbitArea orbitArea,
     float density,CoverWhiteBorders.Mode trim)throws Exception{
  boolean inspect=frame.orbitShown.getValue();
  if(OrbitGestures.available())orbitControls(c,frame,plan,orbitArea,density,inspect);
  if(inspect||frame.orbitAwayFromCase.getValue())return;
  var album=frame.caseAlbum.getValue();
  var current=frame.caseCurrent.getValue();
  int page=casePage(frame,album);
  boolean cover=frame.caseCover.getValue(),rear=frame.caseRearShown.getValue();
  boolean hasRear=frame.hasRearArtwork(current);
  String coverLabel=JewelCaseRenderer.toggleLabel(cover),rearLabel=JewelCaseRenderer.rearLabel(rear,cover);
  float side=plan.side();
  c.startReplaceGroup(0x43444849);
  String hint=frame.sheetHint(hasRear);
  if(hint!=null){
   float right=JewelCaseRenderer.HINT_RIGHT-(hasRear?JewelCaseRenderer.TOGGLE_W:0);
   float left=right-.19f;
   var bounds=CanvasWidget.position(plan.left()+left*side,plan.top()+JewelCaseRenderer.TOGGLE_TOP*side,
       (right-left)*side,JewelCaseRenderer.TOGGLE_H*side,density);
   SaltControls.hint(bounds,hint,JewelCaseRenderer.HINT_SIZE*side/density,true,
       frame.sheetControls(hasRear,trim).forHint(hint),c,0);
  }
  c.endReplaceGroup();
  sheetToggle(c,plan,density,JewelCaseRenderer.TOGGLE_X,coverLabel,
      frame.caseToggleHovered,()->{
       frame.resetCoverHover();frame.caseRearShown.setValue(false);frame.caseCover.setValue(!cover);
       CanvasWidget.requestDraw(frame.widgetRoot);
      });
  c.startReplaceGroup(0x43444241);
  if(hasRear)sheetToggle(c,plan,density,JewelCaseRenderer.REAR_TOGGLE_X,rearLabel,
      frame.caseRearHovered,frame::toggleRear);
  c.endReplaceGroup();
  if(rear||cover||album==null)return;
  int count=frame.casePageSize;
  float height=JewelCaseRenderer.rowHeight(count);
  for(int i=0;i<count&&i+page*count<album.rows().size();i++){
   var row=album.rows().get(i+page*count);
   c.startReplaceGroup(0x43445000+i);
   if(JewelCaseBooklet.playable(row,current))
    caseButton(c,plan,density,JewelCaseRenderer.ROW_X,JewelCaseRenderer.ROW_TOP+i*height,
        JewelCaseRenderer.ROW_RIGHT-JewelCaseRenderer.ROW_X,height,row.title(),true,null,0,()->{
     if(frame.caseAlbum.getValue()!=album||frame.motion.closing())return;
     try{bookletQueue.play(frame.caseOwner,album,row);}
     catch(RuntimeException|LinkageError error){report("CASE_BOOKLET_PLAY_ERROR "+error.getClass().getSimpleName());}
    });
   c.endReplaceGroup();
  }
  c.startReplaceGroup(0x43445047);
  if(album.rows().size()>count){
   float size=JewelCaseRenderer.PAGE_H*side/density*.66f;
   caseButton(c,plan,density,JewelCaseRenderer.PREV_X,JewelCaseRenderer.PAGE_TOP,
       JewelCaseRenderer.PAGE_W,JewelCaseRenderer.PAGE_H,"上一页",page>0,
       ChevronLeftKt.getChevronLeft(Icons.Outlined.INSTANCE),size,()->frame.casePage.setValue(page-1));
   caseButton(c,plan,density,JewelCaseRenderer.NEXT_X,JewelCaseRenderer.PAGE_TOP,
       JewelCaseRenderer.PAGE_W,JewelCaseRenderer.PAGE_H,"下一页",(page+1)*count<album.rows().size(),
       ChevronRightKt.getChevronRight(Icons.Outlined.INSTANCE),size,()->frame.casePage.setValue(page+1));
  }
  c.endReplaceGroup();
 }
 private static void sheetToggle(Composer c,SelfDrawLayout plan,float density,float x,String label,
     MutableState<Boolean> hover,Runnable action)throws Exception{
  Modifier modifier=caseControl(plan,density,x,JewelCaseRenderer.TOGGLE_TOP,
      JewelCaseRenderer.TOGGLE_W,JewelCaseRenderer.TOGGLE_H,label);
  Runnable enter=()->hover.setValue(true);
  modifier=CanvasWidget.hover(modifier,point->enter.run(),enter,()->hover.setValue(false));
  // The lid already carries the icon. Attach only the stationary SaltUI hit area.
  SaltControls.button(modifier,controlAction(action),true,(composer,flag)->Unit.INSTANCE,c,0);
 }
 private void orbitControls(Composer c,Frame frame,SelfDrawLayout plan,SelfDrawLayout.OrbitArea orbitArea,
     float density,boolean inspect)throws Exception{
  float room=OrbitControl.SIDE_ROOM*density,left=plan.left()-room;
  float width=plan.width()+2*room,height=OrbitControl.HEIGHT*density;
  float top=inspect?orbitArea.controlsTop():OrbitControl.rowTop(plan.top(),density);
  float hit=OrbitControl.HIT_WIDTH*density;
  var hovered=frame.orbitHovered.getValue();
  c.startReplaceGroup(0x43444f48);
  if(hovered!=null&&hovered.visible(inspect)){
   var hint=hovered.hint(width,height,density);
   var bounds=CanvasWidget.position(left+hint.x(),top,hint.width(),height,density);
   SaltControls.hint(bounds,hovered.label,14,hint.alignment()==org.jetbrains.skia.paragraph.Alignment.RIGHT,SheetInk.DEFAULT,c,0);
  }
  c.endReplaceGroup();
  for(var control:OrbitControl.values()){
   if(!control.visible(inspect))continue;
   Runnable action=switch(control){
    case ENTER->()->frame.showOrbit(true);
    case RESET->()->frame.orbitPose.setValue(JewelCaseOrbit.HOME);
    case RETURN->()->frame.showOrbit(false);
   };
   float x=left+control.centerX(width,density)-hit*.5f;
   Modifier button=describeControl(CanvasWidget.position(x,top,hit,height,density),control.label);
   Runnable enter=()->frame.orbitHovered.setValue(control);
   button=CanvasWidget.hover(button,point->enter.run(),enter,()->{
    if(frame.orbitHovered.getValue()==control)frame.orbitHovered.setValue(null);
   });
   c.startReplaceGroup(0x43444f41+control.ordinal());
   SaltControls.button(button,controlAction(action),true,(composer,flag)->{
    if(control==OrbitControl.ENTER){
     CanvasKt.Canvas(SaltControls.glyphSize(OrbitControl.ENTRY_SIZE),scope->{
      var renderer=frame.jewelCase;
      if(renderer!=null)try{renderer.orbitEntryMark(scope,density);}
      catch(Exception unavailable){report("CASE_CONTROL_DRAW_ERROR "+unavailable.getClass().getSimpleName());}
      return Unit.INSTANCE;
     },composer,0);
    }else SaltControls.icon(control==OrbitControl.RESET?RefreshKt.getRefresh(Icons.Rounded.INSTANCE):null,
        OrbitControl.ICON_SIZE,true,composer,0);
    return Unit.INSTANCE;
   },c,0);
   c.endReplaceGroup();
  }
 }
 private static void caseButton(Composer c,SelfDrawLayout plan,float density,float x,float y,float width,float height,
     String label,boolean enabled,ImageVector image,float iconSize,Runnable action)throws Exception{
  var modifier=caseControl(plan,density,x,y,width,height,label);
  SaltControls.button(modifier,controlAction(action),enabled,(composer,flag)->{
   if(image!=null)SaltControls.icon(image,iconSize,enabled,composer,0);
   return Unit.INSTANCE;
  },c,0);
 }
 private static Function0<Unit> controlAction(Runnable action){
  return ()->{action.run();return Unit.INSTANCE;};
 }
 private static Modifier caseControl(SelfDrawLayout plan,float density,float x,float y,float width,float height,String label)throws Exception{
  float side=plan.side();
  return describeControl(CanvasWidget.position(plan.left()+x*side,plan.top()+y*side,width*side,height*side,density),label);
 }
 private static Modifier describeControl(Modifier modifier,String label){
  return SemanticsModifierKt.semantics(modifier,false,properties->{
   SemanticsPropertiesKt.setContentDescription(properties,label);
   return Unit.INSTANCE;
  });
 }
 private Frame find(Object painter,long drawSize){
  List<Frame> current=new ArrayList<>();
  synchronized(frames){for(var it=frames.iterator();it.hasNext();){Frame f=it.next().get();if(f==null)it.remove();else current.add(f);}}
  Frame match=null;
  for(Frame frame:current)if(frame.owns(painter,drawSize)){if(match!=null&&match!=frame)return null;match=frame;}
  return match;
 }
 private VinylLabelEditor.Sample labelSample(DiscSettings.AlbumKey album,DiscSettings.VinylColor color){
  try{
   String song=currentSong();
   if(song==null||!Objects.equals(album,currentAlbumKey(song)))return null;
   var image=visibleCoverPreview(song);
   var status=coverStatus;
   if(image==null&&status!=null)image=status.labelPreview(song);
   if(image!=null&&Objects.equals(song,currentSong())&&Objects.equals(album,currentAlbumKey(song)))
    return new VinylLabelEditor.Sample(image,resolveVinylColor(color,album,song).shade(65));
  }catch(Exception|LinkageError error){report("LABEL_PREVIEW_ERROR "+error.getClass().getSimpleName());}
  return null;
 }
 private java.awt.image.BufferedImage visibleCoverPreview(String song){
  synchronized(frames){
   for(var reference:frames){
    var frame=reference.get();
    if(frame==null||!Objects.equals(song,frame.observedSong)||frame.fallbackActive||frame.pendingCover!=null)continue;
    Object painter=frame.passPainter.getValue();
    if(painter==null)continue;
    try{
     if(!frame.presentationVisible())continue;
     var owned=frame.ownedCover;
     if(owned!=null&&painter==frame.ownedSource){
      var preview=owned.labelPreview();
      if(preview!=null)return preview;
     }
     // An active pass can draw the host painter directly before we own a copy.
     if(HostCoverBridge.imageReady(painter)){
      try(var cover=HostCoverBridge.capture(painter)){
       var preview=cover.labelPreview();
       if(preview!=null)return preview;
      }
     }
    }catch(Exception|LinkageError error){report("VISIBLE_COVER_PREVIEW_ERROR "+error.getClass().getSimpleName());}
   }
  }
  return null;
 }
 private DiscAppearanceDialog.PlayingArtwork playingArtwork(){
  if(!FramingAlbumLibrary.canReadLibrary())return new DiscAppearanceDialog.PlayingArtwork(null,
      new DiscSettings.ArtworkSource("未授予曲库读取权限"));
  var item=currentPlaybackSample().item();
  var album=albumKey(item);
  return new DiscAppearanceDialog.PlayingArtwork(album,artworkSource(item==null?null:item.getPath(),album));
 }
 private DiscSettings.ArtworkSource artworkSource(String song,DiscSettings.AlbumKey album){
  try{
   if(song==null||song.isBlank())return new DiscSettings.ArtworkSource("未播放曲目");
   var service=localDiscs;
   if(service==null)return new DiscSettings.ArtworkSource("播放页出碟暂不可用");
   var artwork=service.artworkStatus(song);
   if(!artwork.resolved())return new DiscSettings.ArtworkSource("正在查找盘面图片…");
   if(artwork.fileName()!=null)return new DiscSettings.ArtworkSource("使用自定义图片 "+artwork.fileName(),DiscSettings.ArtworkKind.CUSTOM);
   if(coverAvailability.missing(song))return new DiscSettings.ArtworkSource("无专辑封面 · 银白色空白 CD",DiscSettings.ArtworkKind.GENERATED);
   var display=displaySettings.getValue();
   var appearance=display.appearanceFor(album);
   String source=album!=null&&display.albumStyles().containsKey(album)?"专辑设置":"全局默认";
   String description=source+" · "+appearance.displayName();
   return new DiscSettings.ArtworkSource(description,DiscSettings.ArtworkKind.GENERATED);
  }catch(RuntimeException unavailable){return new DiscSettings.ArtworkSource("盘面来源暂不可用");}
 }
 private boolean discResolved(){try{return localDiscs!=null&&discResolved(currentSong());}catch(Exception unavailable){return false;}}
 private boolean discResolved(String song){return localDiscs!=null&&localDiscs.isResolved(song);}
 private void prepareDefaultAppearance(DiscSettings.Appearance appearance){
  // The settings dialog already saves on a worker. Finish preparation before
  // publishing the new style so an immediate open can use its warmed shaders.
  var lifecycle=reelRasters;
  if(!running||lifecycle==null)return;
  if(displaySettings.getValue().amount()>0&&appearance.style()==DiscSettings.Style.REEL
      &&appearance.reelColor()!=DiscSettings.ReelColor.RANDOM)lifecycle.prepare(appearance.reelColor());
  var viewport=warmupViewport;
  var target=viewport==null?RenderWarmup.Target.SAMPLE:viewport.target(displaySettings.getValue().amount());
  long started=System.nanoTime();
  try{
   var finishes=RenderWarmup.run(appearance,target);
   if(running&&lifecycle==reelRasters)preparedAppearance=new PreparedAppearance(appearance,finishes);
   report("SETTINGS_RENDER_WARMUP style="+appearance.style()+" width="+target.width()+" height="+target.height()
       +" elapsedUs="+elapsedMicros(started));
  }catch(Exception|LinkageError unavailable){
   report("SETTINGS_RENDER_WARMUP_SKIPPED style="+appearance.style()+" "+unavailable.getClass().getSimpleName());
  }
 }
 private void prepareRotationBinding(){
  long started=System.nanoTime();
  if(playbackState.prepare(this::report))report("ROTATION_BINDING elapsedUs="+elapsedMicros(started));
 }
 private void applyDisplaySettings(DiscSettings.Values value){
  var previous=displaySettings.getValue();
  if(running&&value.rotate()&&!previous.rotate())prepareRotationBinding();
  if(!previous.appearance().equals(value.appearance())){
   var prepared=preparedAppearance;
   boolean warmed=prepared!=null&&prepared.appearance().equals(value.appearance());
   if(warmed){
    preparedAppearance=null;
    RootRenderer.adoptPrepared(prepared.finishes());
   }
   int series=entryTimings.restart();
   report("DEFAULT_APPEARANCE_CHANGED series="+series+" from="+previous.appearance().style()+" to="+value.appearance().style()
       +" warmed="+warmed+" rotate="+value.rotate());
   var raster=reelRasters;
   var tape=reelTapeRaster;
   var appearance=value.appearance();
   if(tape!=null&&value.amount()>0&&appearance.style().reel())tape.prepare(DiscSettings.ReelColor.DEFAULT);
   var vinyl=vinylSurfaceRaster;
   if(vinyl!=null&&value.amount()>0&&appearance.style().vinyl()&&appearance.finish()!=DiscSettings.VinylColor.RANDOM)
    vinyl.prepare(appearance.finish());
   if(raster!=null&&value.amount()>0&&appearance.style()==DiscSettings.Style.REEL
       &&appearance.reelColor()!=DiscSettings.ReelColor.RANDOM)raster.prepare(appearance.reelColor());
  }
  if(localDiscs!=null)localDiscs.setNames(value.localNames());
  displaySettings.setValue(value);
  if(value.amount()==0||value.motionStyle()!=DiscMotionStyle.JEWEL_CASE)discardPreparedCase();
  report("DISC_SETTINGS amount="+value.amount()+" front="+value.front()+" rotate="+value.rotate()+" vinyl="+value.vinyl()
      +" motion="+value.motionStyle());
 }
 private void observeSources(){
  if(!running)return;
  try{
   if(!coverStatusAttempted)installCoverStatus();
   var sample=currentPlaybackSample();
   if(!sample.available())return;
   var raw=sample.item();
   String cueSnapshot=CuePlaybackTrack.snapshot();
   var item=cueMedia.observe(raw,cueSnapshot,System.nanoTime());
   String song=item==null?null:item.getPath();
   var album=albumKey(item);
   var preview=playingPreview;
   if(preview!=null){
    var entry=FramingAlbumLibrary.entry(item);
    long publication=coverAvailability.availableRevision(song);
    if(publication!=0&&publication!=previewPublication)preview.refresh(entry);
    previewPublication=publication;
    preview.request(entry);
   }
   if(localDiscs!=null)localDiscs.request(song);
   requestSignature(item,song,cueSnapshot);
   boolean changed=false;
   boolean entryVisible=false;
   synchronized(frames){for(var it=frames.iterator();it.hasNext();){
    Frame frame=it.next().get();if(frame==null){it.remove();continue;}
    if(frame.presentationVisible())entryVisible=true;
    boolean primaryVisible=frame.nativeLyrics&&frame.sheet!=null&&SheetStateBinding.current().visible(frame.sheet);
    if((frame.secondary||primaryVisible)&&frame.nativeRoot!=null&&frame.nativeRoot.isAttached()){
     // Remember native painter identities while the lyrics page is visible.
     // A click during a track crossfade can then quarantine the old painter.
     changed|=frame.observe(song,album)&&frame.secondary;
     // Bootstrap only when enabled after the host's last completed read.
     // One host refresh per unknown track; never repeat or infer absence by timeout.
     if(frame.secondary&&coverStatus!=null&&frame.observedSource==null&&frame.ownedCover==null&&coverAvailability.refreshNeeded(song,System.nanoTime()))coverStatus.refreshCurrent();
    }
   }}
   if(renderWarmupPending&&!entryVisible)warmRenderPath();
   if(!entryVisible){
    var wholeReel=reelRasters;
    var tape=reelTapeRaster;
    var settings=displaySettings.getValue();
    if(settings.amount()>0&&settings.motionStyle()==DiscMotionStyle.JEWEL_CASE)prepareCaseRenderer();
    var appearance=settings.appearanceFor(album);
    var vinyl=vinylSurfaceRaster;
    if(vinyl!=null&&settings.amount()>0&&appearance.style().vinyl()){
     vinyl.prepare(resolveVinylColor(appearance.finish(),album,song));
    }
    if(tape!=null&&settings.amount()>0&&appearance.style().reel())tape.prepare(DiscSettings.ReelColor.DEFAULT);
    if(wholeReel!=null&&settings.amount()>0&&appearance.style()==DiscSettings.Style.REEL
        &&appearance.reelColor()!=DiscSettings.ReelColor.RANDOM)wholeReel.prepare(appearance.reelColor());
   }
   if(changed){sourceRevision.setValue(sourceRevision.getValue()+1);report("SOURCE_REFRESH");}
  }catch(Exception error){report("SOURCE_OBSERVER_ERROR "+error.getClass().getSimpleName());}
 }
 private void warmRenderPath(){
  renderWarmupPending=false;
  long started=System.nanoTime();
  try{
   RenderWarmup.run(displaySettings.getValue());
   renderWarmupDone=true;
   report("RENDER_WARMUP elapsedUs="+elapsedMicros(started));
  }catch(Exception|LinkageError unavailable){
   report("RENDER_WARMUP_SKIPPED "+unavailable.getClass().getSimpleName());
  }
 }
 private synchronized void prepareCaseRenderer(){
  if(!running||preparedJewelCase!=null||caseRendererWarmupFailed)return;
  long started=System.nanoTime();
  try{
   preparedJewelCase=newCaseRenderer();
   report("CASE_RENDER_WARMUP elapsedUs="+elapsedMicros(started));
  }catch(RuntimeException|LinkageError unavailable){
   caseRendererWarmupFailed=true;
   report("CASE_RENDER_WARMUP_SKIPPED "+unavailable.getClass().getSimpleName());
  }
 }
 private synchronized JewelCaseRenderer takeCaseRenderer(){
  if(preparedJewelCase==null){
   var renderer=newCaseRenderer();
   caseRendererWarmupFailed=false;
   return renderer;
  }
  var renderer=preparedJewelCase;
  preparedJewelCase=null;
  return renderer;
 }
 private JewelCaseRenderer newCaseRenderer(){
  if(jewelCaseMaterial==null)jewelCaseMaterial=new JewelCaseMaterial();
  return new JewelCaseRenderer(jewelCaseMaterial);
 }
 private synchronized void discardPreparedCase(){
  closeResource("prepared-case",preparedJewelCase);
  preparedJewelCase=null;
  caseRendererWarmupFailed=false;
 }
 private void requestSignature(MediaItem item,String song,String cueSnapshot){
  if(signatures==null)return;
  if(item==null||song==null){
   signatureCue.reset();
   signatures.request(null);
   return;
  }
  var segment=signatureCue.segment(song,cueSnapshot,CuePlaybackTrack.artistSnapshot());
  signatures.request(new CoverSignature.Track(song,segment==null?null:segment.startFrame(),item.getAlbum(),
      segment==null?item.getArtist():segment.artist(),item.getAlbumArtist(),segment==null?null:segment.albumArtist()));
 }
 private void resumeAnimationClock(){
  var clock=animationClock;
  if(clock!=null&&clock.getDelay()!=ACTIVE_FRAME_MS){
   clock.setDelay(ACTIVE_FRAME_MS);
   clock.setInitialDelay(ACTIVE_FRAME_MS);
   clock.restart();
  }
 }
 private void animateFrames(){
  if(!running)return;
  long now=System.nanoTime();
  var sample=currentPlaybackSample();
  boolean playbackAvailable=sample.available();
  MediaItem item=sample.item();
  String cueSnapshot=playbackAvailable?CuePlaybackTrack.snapshot():null;
  if(playbackAvailable)item=cueMedia.observe(item,cueSnapshot,now);
  String song=item==null?null:item.getPath();
  var album=albumKey(item);
  var caseAlbum=confirmedCaseAlbum(item);
  if(playbackAvailable&&localDiscs!=null){localDiscs.request(song);localDiscs.resolveSlowLookup(song);}
  if(playbackAvailable)requestSignature(item,song,cueSnapshot);
  boolean sourceChanged=false,activeFrame=false;
  var display=displaySettings.getValue();
  boolean rotate=display.rotate();
  Boolean playing=null;
  synchronized(frames){for(var it=frames.iterator();it.hasNext();){
   Frame frame=it.next().get();if(frame==null){it.remove();continue;}
   // Expanded target alone is insufficient: animation must not run while the
   // host is still moving from/to the mini player (including interrupted gestures).
   // Composition and timer must sample the same visibility predicate. A short
   // native-node detach during AnimatedContent is not a sheet close/reopen.
   if(frame.holdWindowPresentation(now))continue;
   boolean visible=frame.presentationVisible();
   activeFrame|=visible;
   frame.syncVisibility(visible);
   if(visible&&frame.suppressionApplied&&frame.orbitFrameTime==0&&frame.motion.phase()==DiscTransition.Phase.OPEN
       &&frame.jewelCase!=null&&frame.jewelCase.titleFrameDue(now))CanvasWidget.requestDraw(frame.widgetRoot);
   if(!playbackAvailable){
    // Keep the current track until the host answers. Page return has its own clock.
    frame.freezeRotation(now);
    if(visible&&(frame.orbitFrameTime!=0||frame.motion.closing()||frame.preparingNativeReturn.getValue()))frame.advanceFromTimer(now);
    continue;
   }
   Object rotationTrack=frame.rotationTrack(song,caseAlbum);
   if(!visible){frame.rotationAngle.setValue(frame.rotation.sample(rotationTrack,rotate,false,false,now));continue;}
   frame.refreshReady();
   if(frame.nativeRoot==null||!frame.nativeRoot.isAttached()){
    if(frame.orbitFrameTime!=0||frame.motion.closing()||frame.preparingNativeReturn.getValue())frame.advanceFromTimer(now);
    else if(frame.hoverFrameRequest.getValue()!=null||frame.coverTilt.getValue()!=CoverHover.Tilt.FLAT)frame.resetCoverHover();
    frame.rotationAngle.setValue(frame.rotation.sample(rotationTrack,rotate,false,false,now));continue;
   }
   try{
    if(frame.entryTiming!=null)frame.entryTiming.clock(now);
    frame.motion.setSpeed(display.motionSpeed());
    if(frame.motion.phase()==DiscTransition.Phase.IDLE){frame.enterMotion(true);frame.pose.setValue(frame.motion.pose());}
    if(frame.transitionCover(song)==null||!Objects.equals(album,frame.observedAlbum.getValue()))
     sourceChanged|=frame.observe(song,album);
    frame.refreshCase(item,cueSnapshot,now);
    boolean switched=frame.trackGate.observe(song,now);
    boolean cueChanged=frame.cueTrack.changed(song,cueSnapshot);
    boolean cueEject=cueChanged&&frame.motion.style()!=DiscMotionStyle.JEWEL_CASE;
    if((switched||cueEject)&&!frame.motion.closing()&&!frame.motion.finished()){
     if(cueEject){
      frame.trackGate.request(song,now);
      frame.rotation.reset();frame.rotationAngle.setValue(0f);
     }
     frame.clearEntryTiming();
     frame.spinMeasured=false;frame.previousSpinDraw=0;
     frame.motion.trackChanged();frame.trackPending.setValue(frame.motion.phase()==DiscTransition.Phase.TRACK_WAIT);frame.pose.setValue(frame.motion.pose());
     if(frame.trackPending.getValue())report(cueEject?"TRACK_ENTRY_PENDING cue=true":"TRACK_ENTRY_PENDING");
    }
    Object source=frame.passPainter.getValue();
    if(frame.motion.phase()==DiscTransition.Phase.TRACK_WAIT){
     if(frame.trackGate.ready(song,source,frame.fallbackActive||frame.ownedCover!=null||HostCoverBridge.imageReady(source),discResolved(song),now)){
      frame.motion.trackReady(now);frame.trackPending.setValue(false);report("TRACK_ENTRY_START");
     }
    }else if(source!=null&&Boolean.TRUE.equals(frame.ready.getValue())){
     // Start at source and layout readiness, as in v1.9.0.
     frame.motion.ready(now);
    }
    frame.advanceFromTimer(now);
    // The final opening pose can round to the OPEN pose. Compose may coalesce
    // the identical draw; the animation clock must start rotation independently.
    boolean continuingCase=frame.motion.style()==DiscMotionStyle.JEWEL_CASE
      &&caseAlbum!=null&&caseAlbum.equals(frame.lastCaseDiscAlbum);
    boolean canRotate=rotate&&display.amount()>0&&song!=null&&frame.motion.phase()==DiscTransition.Phase.OPEN
      &&frame.ready.getValue()&&source!=null&&(continuingCase||(frame.pendingCover==null
      &&(frame.ownedCover!=null||frame.fallbackActive||HostCoverBridge.imageReady(source))&&discResolved(song)));
    if(canRotate&&playing==null)playing=playbackState.playing(this::report);
    boolean spinning=canRotate&&playing;
    frame.publishRotation(frame.rotation.sample(rotationTrack,rotate,spinning,canRotate,now,display.rotationSpeed().rotationPeriod),now,spinning);
   }catch(Exception error){frame.rotation.sample(rotationTrack,rotate,false,false,now);frame.motion.reset();frame.resetCoverHover();frame.clearReturnHandoff();frame.pose.setValue(frame.motion.pose());report("ANIMATION_ERROR "+error.getClass().getSimpleName());}
  }}
  if(animationClock!=null)animationClock.setDelay(activeFrame?ACTIVE_FRAME_MS:IDLE_FRAME_MS);
  // The faster animation clock may see a new source before sourceObserver.
  // Publish that observation too, so a suppressed cached native layer cannot
  // leave the parent Canvas waiting for a change the observer already missed.
  if(sourceChanged)sourceRevision.setValue(sourceRevision.getValue()+1);
 }
 private DiscSettings.AlbumKey currentAlbumKey(String song){
  if(song==null||song.isBlank())return null;
  var item=currentPlaybackSample().item();
  if(item!=null&&Objects.equals(song,item.getPath()))return albumKey(item);
  return DiscSettings.AlbumKey.of(null,null,null,0,song);
 }
 private static DiscSettings.AlbumKey albumKey(MediaItem item){
  if(item==null||item.getPath()==null||item.getPath().isBlank())return null;
  return DiscSettings.AlbumKey.of(item.getAlbum(),item.getAlbumArtist(),item.getArtist(),item.getYear(),item.getPath());
 }
 private static JewelCaseBooklet.Key confirmedCaseAlbum(MediaItem item){
  if(item==null||item.getPath()==null||item.getPath().isBlank())return null;
  var key=JewelCaseBooklet.key(item);
  return key.folder()!=null&&!key.title().isBlank()?key:null;
 }
 private DiscSettings.VinylColor resolveVinylColor(DiscSettings.VinylColor color,DiscSettings.AlbumKey album,String song){
  if(color!=DiscSettings.VinylColor.RANDOM)return color;
  return album==null?color.resolve(null,null,null,0,song,DiscSettings.VINYL_COLOR_SALT)
      :color.resolve(album.album(),album.artist(),album.artist(),album.year(),album.path(),DiscSettings.VINYL_COLOR_SALT);
 }
 private CurrentPlayback.Sample currentPlaybackSample(){
  var playback=currentPlayback;
  return playback==null?CurrentPlayback.Sample.INITIAL:playback.latest();
 }
 private String currentSong(){var item=currentPlaybackSample().item();return item==null?null:item.getPath();}
 private MediaItem discPlayback(){
  return cueMedia.visible(currentPlaybackSample().item(),System.nanoTime());
 }
 private String currentDiscSong(){var item=discPlayback();return item==null?null:item.getPath();}
 private static long size(LayoutCoordinates c)throws Exception{return (Long)PainterDrawBinding.LAYOUT_SIZE.invoke(c);}
 @SuppressWarnings("unchecked") private void drawOriginal(List<Object> a,Modifier modifier,Composer c,Function0<Unit> toggle,boolean lyrics){
  host.drawOriginal(toggle,lyrics,(Boolean)a.get(2),(Boolean)a.get(3),modifier,c);
 }
 @Override public synchronized void stop(){
  stopDisplay();
  closeResource("settings",discSettings);discSettings=null;
  closeResource("current-playback",currentPlayback);currentPlayback=null;
  closeResource("playing-preview",playingPreview);playingPreview=null;
 }
 private void stopDisplay(){
  enabled.setValue(false);running=false;coverAvailability.reset();coverStatus=null;coverStatusAttempted=false;cueMedia.reset();
  warmupViewport=null;preparedAppearance=null;
  if(animationClock!=null){animationClock.stop();animationClock=null;}
  if(sourceObserver!=null){sourceObserver.stop();sourceObserver=null;}
  synchronized(frames){for(var ref:frames){
   Frame frame=ref.get();
   if(frame!=null)try{frame.restoreNative();}
   catch(RuntimeException|LinkageError error){report("STOP_WARNING stage=restore-cover cause="+error.getClass().getSimpleName());}
  }}
  discardPreparedCase();
  closeResource("case-material",jewelCaseMaterial);jewelCaseMaterial=null;
  closeResource("cover-cd-raster",generatedCdRaster);generatedCdRaster=null;
  closeResource("reel-raster",reelRasters);reelRasters=null;
  closeResource("tape-raster",reelTapeRaster);reelTapeRaster=null;
  closeResource("vinyl-raster",vinylSurfaceRaster);vinylSurfaceRaster=null;
  closeResource("local-images",localDiscs);localDiscs=null;
  closeResource("signatures",signatures);signatures=null;signatureCue.reset();
  for(int i=handles.size()-1;i>=0;i--)try{handles.get(i).close();}catch(Throwable e){report("UNHOOK_WARNING "+e.getClass().getSimpleName());}
  handles.clear();rawSource.remove();report("STOP SelfDraw disabled; native fallback");
 }
 private void closeResource(String stage,AutoCloseable resource){
  if(resource==null)return;
  try{resource.close();}
  catch(Exception|LinkageError error){report("STOP_WARNING stage="+stage+" cause="+error.getClass().getSimpleName());}
 }
 @Override public void update(){stop();}@Override public void delete(){stop();}
 private static long elapsedMicros(long started){return (System.nanoTime()-started)/1_000;}
 private void report(String message){
  StringBuilder safe=new StringBuilder();
  message.codePoints().limit(512).forEach(cp->safe.appendCodePoint(
   Character.isISOControl(cp)||Character.getType(cp)==Character.FORMAT||cp==0x2028||cp==0x2029?' ':cp));
  byte[] line=(Instant.now()+" "+safe+System.lineSeparator()).getBytes(java.nio.charset.StandardCharsets.UTF_8);
  logWriter.execute(()->{
   try{
    Files.createDirectories(log.toAbsolutePath().getParent());
    try(var channel=Files.newByteChannel(log,StandardOpenOption.CREATE,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)){
     long size=channel.size();
     if(size+line.length>LOG_MAX_BYTES){channel.truncate(0);size=0;}
     channel.position(size);
     var buffer=java.nio.ByteBuffer.wrap(line);
     while(buffer.hasRemaining())channel.write(buffer);
    }
   }catch(Exception ignored){System.err.println(safe);}
  });
 }
}
