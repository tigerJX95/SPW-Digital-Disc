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
import androidx.compose.material.icons.outlined.CollectionsKt;
import androidx.compose.material.icons.outlined.ImageKt;
import androidx.compose.material.icons.outlined.ListKt;
import androidx.compose.material.icons.outlined.BookKt;
import androidx.compose.material.icons.outlined.AlbumKt;
import androidx.compose.material.icons.outlined.MoveToInboxKt;
import androidx.compose.material.icons.outlined.MenuBookKt;
import androidx.compose.material.icons.outlined.ZoomInKt;
import androidx.compose.material.icons.outlined.ZoomOutKt;
import androidx.compose.material.icons.rounded.RefreshKt;
import androidx.compose.ui.graphics.vector.ImageVector;
import com.xuncorp.spw.workshop.api.*;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.spw.workshop.api.hook.*;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.Footer;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.Sheet;
import com.xuncorp.voxzen.ui.component.PlayerSheetState;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function2;
import java.lang.ref.WeakReference;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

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
 private final CoverSnapshots coverSnapshots=new CoverSnapshots();
 private final RearArtworkCache rearCache=new RearArtworkCache();
 private final BookletQueue bookletQueue=new BookletQueue(this::report,()->this.running,this::currentPlaybackSample);
 private final MutableState<Boolean> enabled=state(false);
 private final PrimaryWindowWatch primaryWindows=new PrimaryWindowWatch(this::report);
 private final ThreadLocal<Boolean> rawSource=ThreadLocal.withInitial(()->false);
 private final Path log;
 // Short diagnostic label for one plugin start. Survives log rotation
 // without a file, process identifier or hardware identifier.
 private String pluginRun="none";
 private CaseFlowLight flowLight=CaseFlowLight.NONE;
 private final ThreadPoolExecutor logWriter=new ThreadPoolExecutor(0,1,2,TimeUnit.SECONDS,
   new ArrayBlockingQueue<>(256),task->{
    Thread thread=new Thread(task,"SPW Digital Disc diagnostics");
    thread.setDaemon(true);
    return thread;
   },new ThreadPoolExecutor.DiscardPolicy());
 private static final long LOG_MAX_BYTES=1024L*1024;
 private static final long NATIVE_RETURN_TIMEOUT_NS=400_000_000L;
 private static final long NATIVE_RETURN_ALIGNMENT_LIMIT_NS=500_000_000L;
 private static final long ENTRY_FRAME_TIMEOUT_NS=500_000_000L;
 // The RC24 switch reproduces RC34 scheduling. Keep the broader RC25
 // experiment available separately for existing development setups.
 private final String caseClockPolicy=Boolean.getBoolean("spw.digitaldisc.rc24Timing")?"RC24"
     :Boolean.getBoolean("spw.digitaldisc.rc25Timing")?"HOST_FIRST":"LID_HOST";
 private static final long HOVER_FRAME_TIMEOUT_NS=64_000_000L;
 // Count from the completed Canvas draw / stop, with no extra timer.
 private static final long OPEN_SETTLE_NS=80_000_000L, STOP_SETTLE_NS=33_000_000L;
 private long nextLidId;
 private static final long OPEN_CASE_SPIN_FRAME_NS=32_000_000L;
 private static final int ACTIVE_FRAME_MS=16, IDLE_FRAME_MS=100;
 private volatile boolean running;
 // Always use the full renderer. Persisted RC choices cannot select a renderer.
 private final CaseTrial caseTrial=CaseTrial.A;
 private volatile CaseGpuMeter gpuMeter;
 private volatile boolean gpuAttempted;
 private final TransitionWarmup firstUse=new TransitionWarmup(message->report(message+" pluginRun="+pluginRun),Boolean.getBoolean("spw.digitaldisc.rc37Replay"));
 private final boolean shareCaseLight=Boolean.getBoolean("spw.digitaldisc.shareCaseLight");
 private long nextCaseRendererId;
 private static final java.util.concurrent.Executor FIRST_USE_WORKER=task->java.util.concurrent.ForkJoinPool.commonPool().execute(task);
 private WeakReference<java.awt.Frame> firstWindow=new WeakReference<>(null);
 private boolean renderWarmupPending, renderWarmupDone, firstOrbitReported;
 // Keep both materials alive if two windows still display different packages.
 private final java.util.EnumMap<DiscSettings.Packaging,JewelCaseMaterial> caseMaterials=
     new java.util.EnumMap<>(DiscSettings.Packaging.class);
 private JewelCaseRenderer preparedJewelCase;
 private boolean caseRendererWarmupFailed;
 // Keys are the finite set of plugin actions, layouts and packages.
 private final java.util.Map<String,Integer> pacingOccurrences=new java.util.HashMap<>();
 private final EntryTiming.Series entryTimings=new EntryTiming.Series();
 private volatile GeneratedCdRaster generatedCdRaster;
 private volatile DiscSurfaceRaster<DiscSettings.ReelColor> reelRasters;
 private volatile DiscSurfaceRaster<DiscSettings.ReelColor> reelTapeRaster;
 private volatile DiscSurfaceRaster<DiscSettings.VinylDye> vinylSurfaceRaster;
 private volatile DiscSurfaceRaster<VinylPattern.Key> patternRaster;
 private final MutableState<Long> patternRevision=state(0L);
 private String patternSong;
 private long patternPublication;
 private int patternAlbum,patternFallback;
 private VinylPattern.Key preheatedPattern;
 private VinylPattern.Shape preheatedChoice;
 private boolean preheatedFromCover;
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
 private record RearScope(Path directory,JewelCaseBooklet.Key album,Path flac){
  boolean sameFolder(RearScope other){
   return other!=null&&directory.equals(other.directory)&&album.equals(other.album);
  }
  static RearScope of(MediaItem item){
   Path audio=item==null?null:AlbumArtworkDirectory.audioPath(item.getPath());
   Path directory=audio==null?null:audio.getParent();
   return directory==null?null:new RearScope(directory,JewelCaseBooklet.key(item),FlacPictures.supports(audio)?audio:null);
  }
 }
 // References only the already-owned picture, never another bitmap or a native painter.
 record OpeningFace(DiscImage cover,DiscSettings.AlbumKey album,DiscSettings.VinylDye dye,VinylPattern.Key pattern){}
 // The sleeve can be replaced twice between draws. Keep the identity of
 // the last visible pressing independently of the lifetime of either bitmap.
 record CasePressing(JewelCaseBooklet.Key album,DiscSettings.Appearance look,
     DiscSettings.VinylDye dye,VinylPattern.Key pattern){}
 record DrawCover(Object painter, DiscImage cover, float exposed, boolean outgoing) {}
 private final class Frame implements PrimaryCoverEvents {
  final MutableState<Viewport> viewport=state(new Viewport(0,0));
  // Read this state only in the draw phase. Neither preparing nor clearing
  // a sample can trigger a page recomposition, relayout or cover refresh.
  final MutableState<Long> firstTicket=state(0L);
  TransitionWarmup.Key firstKey;
  DiscSettings.Values firstSettings;
  long firstBlockedUntil,firstTail,firstStamp;
  private CaseWaitProbe warmProbe;
  private long warmReturned,warmReleased;
  private String warmStep;
  private void endWarmObservation(long end,String reason){
   firstTail=0;
   var probe=warmProbe;warmProbe=null;
   if(probe==null)return;
   String details=probe.finishWarm(end,warmReturned,warmReleased,reason);
   if(details!=null)report("CASE_WARM_WAIT pluginRun="+pluginRun+" ticket="+firstStamp+" route=JEWEL page="+firstPage
       +" step="+warmStep+details);
  }
  private void interruptWarm(String reason){
   if(warmProbe!=null)endWarmObservation(System.nanoTime(),reason);
  }
  JewelCaseOrbit.Pose idlePose;
  TransitionWarmup.Page firstPage;
  TransitionWarmup.Key warmRoute;
  int bookletSubmits;
  // Per visit, not per closing. Once the user moves the case or requests
  // an action, do not resume playback between consecutive gestures.
  boolean viewerWarmPaused;
  void stopViewerWarmup(){
   if(casePackaging!=DiscSettings.Packaging.JEWEL||viewerWarmPaused)return;
   viewerWarmPaused=true;
   interruptWarm("INPUT");
   firstUse.withdraw(firstTicket.getValue());
  }
  private String warmState(){
   if(!caseTrial.simulateCases())return " warm=OFF warmScope=WINDOW recording=DISABLED secondary=DISABLED pageSubmits=0";
   var route=firstWindow.get()==desktopWindow?warmRoute:null;
   return firstUse.progress(route)+" warmScope=WINDOW recording="+firstUse.recording(route)
       +" secondary="+firstUse.secondaryMode()+" pageSubmits="+bookletSubmits;
  }
  // No dependency on button hover, cursor position or an earlier viewer visit.
  // Only the background recorder runs while the cover is moving.
  TransitionWarmup.Page warmPage(long now){
   if(!caseTrial.simulateCases()&&(secondary?motion.style():displaySettings.getValue().motionStyle())==DiscMotionStyle.JEWEL_CASE)return null;
   if(windowHeld||failed||motion.closing()||orbitFrameTime!=0)return null;
   if(secondary&&motion.style()==DiscMotionStyle.JEWEL_CASE
       &&casePackaging==DiscSettings.Packaging.JEWEL&&!orbitShown.getValue()){
    if(motion.phase()==DiscTransition.Phase.WAITING||motion.pageEntryAnimating())
     return TransitionWarmup.Page.ENTERING;
    var scan=scanView.getValue();
    if(motion.phase()==DiscTransition.Phase.OPEN&&suppressionApplied&&ready.getValue()
        &&orbitTravel.getValue()==0f&&!fixedDisc()&&(scan==null||!scan.reading()&&!scan.busy()))
     return TransitionWarmup.Page.SECONDARY;
    return null;
   }
   if(viewerHeld||pendingMotionNs!=0)return null;
   if(secondary&&casePackaging==DiscSettings.Packaging.JEWEL&&viewerWarmPaused)return null;
   if(firstBlockedUntil!=0&&now<firstBlockedUntil)return null;
   if(!secondary)return nativeLyrics?TransitionWarmup.Page.PRIMARY:null;
   return motion.style()==DiscMotionStyle.JEWEL_CASE&&motion.phase()==DiscTransition.Phase.OPEN
       &&orbitShown.getValue()&&!orbitOpen.getValue()&&orbitLift.getValue()==0f&&orbitTravel.getValue()==1f
       &&!fixedDisc()&&!rotation.spinning()&&!zooming()&&orbitPose.getValue()==idlePose
       ?TransitionWarmup.Page.VIEWER:null;
  }
  TransitionWarmup.Page samplePage(long now){
   try{
    if(!running||desktopWindow==null||!desktopWindow.isActive()||sheet==null||viewportRoot==null
        ||!viewportRoot.isAttached()||!SheetStateBinding.current().visible(sheet))return null;
    return warmPage(now);
   }catch(RuntimeException|LinkageError unavailable){return null;}
  }
  void startBookletWarmup(){
   interruptWarm("PAGE");
   warmRoute=null;bookletSubmits=0;
   if(!caseTrial.simulateCases())return;
   if(!running||!secondary||windowHeld||failed||motion.style()!=DiscMotionStyle.JEWEL_CASE
       ||casePackaging!=DiscSettings.Packaging.JEWEL||desktopWindow==null||!desktopWindow.isActive())return;
   try{
    // Read the published playback snapshot only. No disk, Workshop call,
    // live artwork or Canvas is needed to start recording this route.
    var sample=currentPlaybackSample();
    var item=sample.item();
    scheduleSample(this,TransitionWarmup.Page.ENTERING,System.nanoTime(),
        item==null?null:item.getPath(),sample.album());
    report("FIRST_USE state=SECONDARY_ENTRY lidId="+entryId+warmState());
   }catch(RuntimeException|LinkageError unavailable){
    report("FIRST_USE state=SKIP page=ENTERING reason="+unavailable.getClass().getSimpleName());
   }
  }
  void observeIdlePose(long now){
   var value=orbitPose.getValue();
   if(secondary&&value!=idlePose)firstBlockedUntil=now+300_000_000L;
   idlePose=value;
  }
  void armSample(TransitionWarmup.Key key,DiscSettings.Values settings,long ticket,TransitionWarmup.Page page){
   interruptWarm("REPLACED");
   firstPage=page;firstKey=key;firstSettings=settings;firstTicket.setValue(ticket);
  }
  void warmSample(androidx.compose.ui.graphics.drawscope.DrawScope scope){
   long ticket=firstTicket.getValue();
   if(ticket==0){
    if(firstTail!=0){
     long now=System.nanoTime(),gap=now-firstTail;
     boolean follow=gap>0&&gap<2_000_000_000L&&samplePage(now)==firstPage&&firstWindow.get()==desktopWindow;
     endWarmObservation(now,follow?"FOLLOW":gap>=2_000_000_000L?"TIMEOUT":"PAGE");
     if(follow){
      firstUse.coolDown(now,gap);
      report("FIRST_USE state=FOLLOW ticket="+firstStamp+" nextDrawUs="+gap/1000+" pluginRun="+pluginRun);
     }
    }
    return;
   }
   CaseWaitProbe probe=null;
   try{
    long now=System.nanoTime();
    if(!firstUse.requested(ticket))return;
    if(firstPage==null||samplePage(now)!=firstPage||firstWindow.get()!=desktopWindow
        ||firstSettings!=displaySettings.getValue()){
     firstUse.withdraw(ticket);return;
    }
    var c=androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt.getNativeCanvas(scope.getDrawContext().getCanvas());
    // Tickets only exist after the idle Direct3D guard. A bypass
    // creates neither a draw ticket nor a synthetic observation.
    if(firstKey.packaging()==DiscSettings.Packaging.JEWEL)probe=CaseWaitProbe.warm(now,true);
    if(firstUse.submit(ticket,firstKey,now,c)){
     if(firstPage==TransitionWarmup.Page.SECONDARY)bookletSubmits++;
     firstTail=now;firstStamp=ticket;
     if(probe!=null){
      warmReturned=System.nanoTime();warmReleased=0;warmStep=firstUse.lastStep();
      warmProbe=probe;probe=null;
     }
    }
   }catch(RuntimeException|LinkageError unavailable){
    report("FIRST_USE state=SKIP reason="+unavailable.getClass().getSimpleName());
   }finally{
    if(probe!=null)probe.cancel();
    // Remove this one recorded layer on the next UI turn, including on
    // players which otherwise cache the primary content indefinitely.
    javax.swing.SwingUtilities.invokeLater(()->{
     if(firstTicket.getValue()==ticket){
      if(warmProbe!=null&&firstStamp==ticket)warmReleased=System.nanoTime();
      firstTicket.setValue(0L);firstSettings=null;
     }
    });
   }
  }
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
  // The native sleeve and the secondary Canvas must route through the same
  // frame. Only the current host callback is retained, never a queued lambda.
  final Function0<Unit> coverClick=this::onCoverClick;
  final Function0<Unit> barCoverClick=this::onBarCoverClick;
  final Function0<Unit> nativeCoverClick=this::onNativeCoverClick;
  Function0<Unit> hostToggle;
  boolean reopenAfterReturn;
  Object lastPainted;
  DiscSettings.Appearance loggedVinyl;
  boolean revealMeasured, slowEntryDrawLogged;
  boolean spinMeasured;
  long previousSpinDraw;
  EntryTiming entryTiming;
  EntryTiming.CaseReturn returnTiming;
  EntryTiming.PrimaryReturn primaryReturn;
  final MutableState<Object> entryFrameRequest=state(null);
  Object entryClockOwner;
  final FramePacing.Display displayMode=new FramePacing.Display();
  final FramePacing.Axis viewerPosition=new FramePacing.Axis(JewelCaseOrbit.TRANSITION_NS);
  final FramePacing.Axis hingePosition=new FramePacing.Axis(JewelCaseHinge.SWING_NS);
  private FrameTrace pacing;
  private boolean spinSampled;
  void checkDisplay(long now){
   if(!displayMode.poll(desktopWindow,now))return;
   int hz=displayMode.hz();
   motion.displayHz(hz);
   if(orbitTiming!=null)orbitTiming.displayHz(hz);
   if(pacing!=null)pacing.display(hz);
   spinSampled=false;
  }
  void beginPacing(String action,long id,long origin){
   endPacing("INTERRUPTED");
   String style=motion.style().name();
   String pack=motion.style()==DiscMotionStyle.JEWEL_CASE?casePackaging.name():"NONE";
   int occurrence=pacingOccurrences.merge(style+"/"+pack+"/"+action,1,Integer::sum);
   pacing=new FrameTrace(action,style,pack,id,occurrence,origin,displayMode.hz());
   if(motion.style()==DiscMotionStyle.JEWEL_CASE){
    pacing.trial(caseTrial.name());
    // Retry a late worker result only at an action boundary. Do not change
    // the raster choice partway through a swing or force another draw.
    if(!useCdRaster&&("ENTER".equals(action)||"OPEN".equals(action)||"CLOSE".equals(action)||"EXIT".equals(action)))
     cdRasterChoice=null;
    if(!pacing.rotation())pacing.policy(activeCasePolicy());
   }
   spinSampled=pacing.rotation();
  }
  void endPacing(String end){
   FrameTrace sample=pacing;
   pacing=null;
   if(sample!=null&&sample.sampled())reportPacing(sample,end);
  }
  // A measured draw is a successful Canvas pass, not a display present.
  void paintedPacing(long start,DiscTransition.Phase phase,boolean orbit){
   if(pacing==null||start==0)return;
   pacing.paint(start);
   if(pacing.rotation()){
    if(pacing.expired(start))endPacing("WINDOW");
    return;
   }
   boolean done=orbit?orbitFrameTime==0:(phase==DiscTransition.Phase.OPEN||phase==DiscTransition.Phase.FINISHED);
   if(done)endPacing("DONE");
  }
  private Object pendingCaseFrame;
  private long pendingCaseSince;
  // Diagnostics have no redraw authority. Keep tracking through the return
  // handoff, including the final interval after the booklet has closed.
  private CaseWaitProbe caseProbe;
  private long observedId,announcedId;
  private void discardProbe(){
   if(caseProbe!=null){caseProbe.cancel();caseProbe=null;}
  }
  private void finishProbe(long id,String action){
   if(caseProbe==null||observedId!=id)return;
   String message=caseProbe.finish(id,action);
   caseProbe=null;
   if(message!=null)report(message+" trial="+caseTrial);
  }
  private void observePaint(long id,String action,long start,boolean done){
   if(id==0||start==0||jewelCase==null||!jewelCase.direct3D)return;
   if(observedId!=id){discardProbe();observedId=id;}
   var timeline=orbitTiming==null||id!=orbitId?null:orbitTiming.waits;
   float pose=timeline==null?Float.NaN:orbitTiming.entering()?orbitTravel.getValue():orbitLift.getValue();
   if(caseProbe!=null)caseProbe.painted(start,timeline,pose);
   else if(!done){caseProbe=new CaseWaitProbe(start,true);caseProbe.pose(pose);}
   if(done)finishProbe(id,action);
  }
  private long clockId(){return orbitTiming!=null?orbitId:caseClosing()?returnId:entryId;}
  private String clockAction(){return orbitTiming!=null?orbitTiming.action():caseClosing()?"RETURN":"ENTRY";}
  private void traceCaseClock(){
   if(motion.style()!=DiscMotionStyle.JEWEL_CASE)return;
   long id=clockId();
   if(id==0||announcedId==id)return;
   announcedId=id;
   report("CASE_CLOCK lidId="+id+" action="+clockAction()+" owner=host policy="+activeCasePolicy());
  }
  long lastEntryFrame;
  boolean entryClockTimedOut;
  CoverHandoff coverHandoff;
  CoverOrigin coverOrigin;
  boolean enteringFromPrimary;
  // A measured click and a witnessed open page are the two independent
  // ways to follow the expanding player before its final settled callback.
  final MutableState<Boolean> clickedExpansion=state(false);
  MediaItem paintedItem;
  long paintedSegment;
  int paintedAmount;
  OpenDiscPage savedOpen,restoring;
  boolean restoredOpen;
  boolean expandingSheet;
  long entranceClick;
  SheetStateBinding.ArtworkStage lastSheetStage=SheetStateBinding.ArtworkStage.HIDDEN;
  boolean openingFromBar;
  final MutableState<CoverOrigin> barSlot=state(null);
  final MutableState<Boolean> keepPrimaryCover=state(false);
  DiscSettings.ReelColor reelRasterChoice;
  GeneratedCdRaster.Key cdRasterChoice;
  boolean useCdRaster,cdRasterDrawn,cdRasterAttempted;
  boolean tapeRasterSelected,useTapeRaster,tapeRasterDrawn;
  DiscSettings.VinylDye vinylRasterChoice;
  boolean useVinylRaster,vinylRasterDrawn;
  VinylPattern.Key deferredPattern,drawnPattern;
  CasePressing casePressing;
  boolean useReelRaster, rasterDrawn;
  final MutableState<Object> passPainter=state(null);
  // FullScreenCover has separate hover and click inputs. A covered native
  // image need not see Exit when the Canvas takes the pointer hit path.
  // Its own hover tween must return to zero while it is still behind us.
  final MutableState<Boolean> nativeHoverPaused=state(false);
  CoverOrigin hoverResumeSlot;
  void setNativeOwnerHidden(boolean hidden){
   suppressionApplied=hidden;
   hoverResumeSlot=null;
   nativeHoverPaused.setValue(hidden);
   HostCoverBridge.invalidate(nativeRoot);
  }
  void resetNativeHover(){
   hoverResumeSlot=null;
   nativeHoverPaused.setValue(false);
  }
  boolean nativeHoverAllowed(boolean requested){
   return requested&&!nativeHoverPaused.getValue();
  }
  @Override public void primaryPointer(float x,float y){
   var slot=hoverResumeSlot;
   if(slot==null||secondary||!nativeLyrics||windowHeld||!renderAllowed||!enabled.getValue())return;
   var r=slot.bounds();
   if(x>=r.getLeft()&&x<r.getRight()&&y>=r.getTop()&&y<r.getBottom())resetNativeHover();
  }
  Object observedSource;
  long observedCoverRevision,nextCoverScan;
  boolean observedReady,observedMissing,fallbackActive;
  String observedSong;
  final MutableState<DiscSettings.AlbumKey> observedAlbum=state(null);
  ReflectionRenderer reflection;
  final FlatArtworkLayer flatArtwork=new FlatArtworkLayer();
  final ClosedCoverPass closedCover=new ClosedCoverPass(CdPageProbePlugin.this::report);
  final PrimaryArtworkLayer primaryArtwork=new PrimaryArtworkLayer();
  PrimaryWindowWatch.Session primaryWindow;
  void detachPrimaryWindow(){
   if(primaryWindow!=null){primaryWindow.close();primaryWindow=null;}
  }
  final RootRenderer.CoverLayer coverLayer=new RootRenderer.CoverLayer();
  final CoverSignatureOverlay signatureOverlay=new CoverSignatureOverlay();
  final CoverSignatureFade signatureFade=new CoverSignatureFade();
  final CoverHover coverHover=new CoverHover();
  final MutableState<CoverHover.Tilt> coverTilt=state(CoverHover.Tilt.FLAT);
  final MutableState<Object> hoverFrameRequest=state(null);
  long lastHoverFrame;
  boolean hoverTimerFallback;
  boolean hoverReady(){
   // Both printed sides stay fixed in the case. Reject stale events from a loose sleeve.
   if(motion.style()==DiscMotionStyle.JEWEL_CASE)return false;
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
  boolean mountCovered;
  long entryId,orbitId,returnId;
  final CaseDwell dwell=new CaseDwell();
  long openEnd,spinOpenDraw,spinId;
  long rampStart,rampPrevious,rampGap;
  float spinOpenAngle;
  String spinAction;
  // Owned by this presentation. The existing frame clock consumes the
  // hold once, so a reversal cannot leave a delayed command in the queue.
  final class Fold {
   final String action;
   final long id,stop,hold;
   boolean started;
   Fold(String action,long now,boolean spinning){
    this.action=action;
    id=++nextLidId;
    stop=now;
    hold=spinning?STOP_SETTLE_NS:0;
    event(spinning?"SPIN_STOP":"STILL",now);
   }
   void event(String phase,long now){
    reportLid(action,casePackaging,id,phase,(now-stop)/1000,hold/1000);
   }
   void begin(long now){
    if(!started){started=true;event("CLOSE_START",now);}
   }
  }
  Fold fold;
  void finishFold(long now){
   if(fold!=null){
    fold.event("CLOSE_END",now);
    fold=null;
   }
  }
  void cancelOpen(){
   faceTail.clear();
   openEnd=spinOpenDraw=rampStart=0;
  }
  boolean fullViewer(){
   return orbitShown.getValue()&&orbitOpen.getValue()&&orbitLift.getValue()==1f;
  }
  // A front-facing tray can still be completely behind the lid. Reuse
  // the renderer's existing coverage result instead of projecting twice.
  boolean recordDiscPose(boolean visible,float angle){
   if(!visible||mountCovered)return false;
   paintedSpinAngle=angle;
   return true;
  }
  // The playback timer can have published a pose that never reached
  // Canvas. Close on the user's last visible pose, without an extra tick.
  void stopForLid(long now){
   float stop=paintedSpinAngle!=null?paintedSpinAngle:rotationAngle.getValue();
   rotation.parkOnHinge(stop,now);
   rotationAngle.setValue(rotation.angleAt(now));
   nextCaseSpinPaint=0;
   cancelOpen();
  }
  void foldViewer(String action,long now){
   boolean spinning=rotation.spinning();
   stopForLid(now);
   fold=new Fold(action,now,spinning);
  }
  // A successful draw starts the interval. Repaints, including the lift
  // after a direct pickup, must not push the deadline into the future.
  void caseDrawn(float travel,boolean visible,float angle,long start,long end){
   // The easing curve can round to the final pose before the next clock
   // callback confirms OPEN. Keep the first successful full draw as the
   // origin even if Compose coalesces a later identical frame.
   if(travel==0f&&motion.phase()==DiscTransition.Phase.OPENING){
    var page=pose.getValue();
    if(page.exposed()!=1f||page.centered()!=0f||orbitShown.getValue())return;
    rotation.parkOnHinge(angle,end);
   }
   if(rotation.parked()){
    if(openEnd!=0||fold!=null||motion.closing()||motion.finished())return;
    boolean open=travel==1f&&fullViewer();
    boolean booklet=travel==0f&&!orbitShown.getValue();
    if(!open&&!booklet)return;
    openEnd=end;
    spinId=orbitId!=0?orbitId:entryId;
    spinAction=open?(discOut.getValue()?"TAKE":"OPEN"):orbitId!=0?"EXIT":"ENTRY";
    if(booklet)dwell.painted(spinAction,end);
    spinOpenDraw=visible?start:0;
    spinOpenAngle=angle;
    reportLid(spinAction,casePackaging,spinId,"OPEN_DRAW",0,OPEN_SETTLE_NS/1000);
    return;
   }
   // Observe the existing 240 ms ramp without requesting extra draws.
   // Deliberate open-settle time is not a frame gap in this sample.
   if(rampStart!=0){
    if(!visible||!rotation.spinning()||start<rampPrevious||start-rampStart>2_000_000_000L)rampStart=0;
    else{
     rampGap=Math.max(rampGap,start-rampPrevious);
     rampPrevious=start;
     if(start-rampStart>=DiscRotation.STARTUP){
      reportLid(spinAction,casePackaging,spinId,"RAMP_END",(start-rampStart)/1000,
          DiscRotation.STARTUP/1000,rampGap/1000);
      rampStart=0;
     }
    }
   }
   if(spinOpenDraw==0)return;
   long gap=start-spinOpenDraw;
   if(!visible||!rotation.spinning()||gap<0||gap>2_000_000_000L){spinOpenDraw=0;return;}
   float delta=Math.abs(angle-spinOpenAngle)%360f;
   int step=Math.round(Math.min(delta,360f-delta)*1000);
   if(step==0)return;
   spinOpenDraw=0;
   reportSpinStart(spinAction,casePackaging,spinId,gap/1000,step);
  }
  // Called only after this tick sampled the current track, settings,
  // playback, visibility and source readiness. No catch-up on a late tick.
  void releaseOpen(long now){
   if(openEnd==0||now-openEnd<OPEN_SETTLE_NS||motion.entryAnimating())return;
   float travel=orbitTravel.getValue();
   if(!(travel==1f&&fullViewer()||travel==0f&&!orbitShown.getValue())
      ||windowHeld||motion.closing()||motion.finished()||fold!=null)return;
   rotation.leaveHinge(now);
   nextCaseSpinPaint=0;
   if(!rotation.spinning())spinOpenDraw=0;
   if(spinOpenDraw!=0){rampStart=rampPrevious=now;rampGap=0;}
   reportLid(spinAction,casePackaging,spinId,rotation.spinning()?"SPIN_RELEASE":"STILL_OPEN",
       (now-openEnd)/1000,OPEN_SETTLE_NS/1000);
   openEnd=0;
  }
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
  boolean returnSlotSeen,returnSizeRejected,returnLocationRejected,returnLayoutMatched;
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
  final MutableState<Sheet> caseSheet=state(Sheet.TRACKS);
  final MutableState<Footer> footerHovered=state(null);
  final MutableState<Boolean> caseToggleHovered=state(false);
  final MutableState<JewelCaseRenderer.SheetControls> caseRearControls=state(null);
  final MutableState<Boolean> caseRearHovered=state(false);
  final MutableState<Boolean> caseControlsReady=state(false);
  final MutableState<Integer> casePage=state(0);
  final MutableState<Integer> hoveredTrack=state(-1);
  final MutableState<Boolean> orbitShown=state(false);
  final MutableState<OrbitControl> orbitHovered=state(null);
  final OrbitButton[] orbitButtons=new OrbitButton[ORBIT_CONTROLS.length];
  final MutableState<Float> orbitTravel=state(0f);
  final State<Boolean> orbitAwayFromCase=SnapshotStateKt.derivedStateOf(
      SnapshotStateKt.structuralEqualityPolicy(),()->orbitTravel.getValue()>0);
  final MutableState<JewelCaseOrbit.Pose> orbitPose=state(JewelCaseOrbit.HOME);
  final MutableState<Boolean> orbitFitted=state(false);
  float zoomRestore=1,zoomFrom;
  JewelCaseOrbit.Reset viewReset;
  long resetElapsed;
  long zoomElapsed=JewelCaseOrbit.ZOOM_NS;
  final MutableState<Boolean> orbitOpen=state(false);
  final MutableState<Float> orbitLift=state(0f);
  final MutableState<Float> returnLift=state(0f);
  record ParkedCase(JewelCaseOrbit.Pose pose,boolean fitted,float restoreZoom){}
  final MutableState<ParkedCase> parkedCase=state(null);
  // From a closed, near-front view the camera can square up under the
  // opaque lid. Keep the original pose for reseating. This is motion state,
  // never a second render target or a second copy of the record.
  ParkedCase pickupOrigin;
  final MutableState<Boolean> discOut=state(false);
  final MutableState<Float> discTravel=state(0f);
  // Disc placement and playback spin have separate owners. Keep the case
  // camera untouched until the last reseating frame, including reversals.
  boolean fixedDisc(){return discOut.getValue()||parkedCase.getValue()!=null;}
  final State<JewelCaseDisc.Flight> discFlight=SnapshotStateKt.derivedStateOf(()->{
   float progress=discTravel.getValue();
   return JewelCaseDisc.flight(progress);
  });
  final JewelCaseHinge.Projection hingeProjection=new JewelCaseHinge.Projection();
  // Retain the projected geometry across spin, title and track updates.
  final State<JewelCaseHinge.View> spread=SnapshotStateKt.derivedStateOf(()->{
   float lift=orbitLift.getValue();
   if(lift==0)return null;
   var parked=parkedCase.getValue();
   if(parked!=null)return JewelCaseDisc.tray(parked.pose(),discTravel.getValue());
   float returning=returnLift.getValue();
   return returning>0?JewelCaseHinge.returning(orbitPose.getValue(),returning,orbitTravel.getValue())
       :hingeProjection.at(orbitPose.getValue(),lift);
  });
  long orbitFrameTime;
  final MutableState<Float> latchZoom=state(1f);
  // Only the draw scope observes this flag. A release invalidates the same
  // Canvas even if the last orientation was already painted before release.
  final MutableState<Boolean> dragLight=state(false);
  int dragSteps,releaseSteps,litDragDraws;
  int dragPresses,dragStarts,dragRecovered,dragCancelled,dragPaints;
  int viewportPresses,excludedPresses,preUsedPresses,viewerDowns,usedPresses,invalidPresses,resyncPresses;
  int usedSteps,unownedDrags,rejectedSteps,motionDraws;
  long pendingMotionNs,slowestMotionNs;
  boolean awaitingMotion,observingViewer,viewerHeld;
  void gestureStage(OrbitGestures.Stage stage){
   switch(stage){
    case VIEWPORT -> viewportPresses++;
    case EXCLUDED -> excludedPresses++;
    case PREUSED -> preUsedPresses++;
    case SEEN -> viewerDowns++;
    case USED_PRESS -> usedPresses++;
    case INVALID -> invalidPresses++;
    case PRESS -> {
     interruptWarm("INPUT");
     dragPresses++;awaitingMotion=viewerHeld=true;
     long ticket=firstTicket.getValue();
     if(ticket!=0)firstUse.withdraw(ticket);
    }
    case RELEASE -> awaitingMotion=viewerHeld=false;
    case RESYNC -> resyncPresses++;
    case RECOVERED -> dragRecovered++;
    case USED_STEP -> usedSteps++;
    case UNOWNED -> unownedDrags++;
    case REJECTED -> rejectedSteps++;
    case CANCEL -> {dragCancelled++;awaitingMotion=viewerHeld=false;}
   }
  }
  Modifier observeViewer(Modifier base,SelfDrawLayout.OrbitArea area,float side){
   if(gestureModifier(side)==Modifier.Companion)return base;
   observingViewer=true;
   return OrbitGestures.observe(base,Math.round(area.top()),Math.round(area.height()),this::gestureStage);
  }
  long firstMotionNs,slowestDragDrawNs;
  void dragPainted(){
   if(pendingMotionNs==0)return;
   long now=System.nanoTime();
   slowestMotionNs=Math.max(slowestMotionNs,now-pendingMotionNs);
   motionDraws++;
   pendingMotionNs=0;
   if(firstMotionNs==0)return;
   slowestDragDrawNs=Math.max(slowestDragDrawNs,now-firstMotionNs);
   firstMotionNs=0;
   dragPaints++;
  }
  void endDrag(boolean releaseMoved){
   if(releaseMoved)releaseSteps++;
   dragLight.setValue(false);
  }
  void finishViewerInput(){
   endDrag(false);
   if(observingViewer||dragPresses>0||dragSteps>0||viewportPresses>0||viewerDowns>0||unownedDrags>0)report("ORBIT_INPUT packaging="+casePackaging+" trial="+caseTrial+" steps="+dragSteps+
       " releaseSteps="+releaseSteps+" litDraws="+litDragDraws+
       " presses="+dragPresses+" starts="+dragStarts+" recovered="+dragRecovered+" cancels="+dragCancelled+
       " firstDraws="+dragPaints+" maxFirstDrawUs="+slowestDragDrawNs/1000+
       " viewport="+viewportPresses+" excluded="+excludedPresses+" preUsed="+preUsedPresses+
       " seen="+viewerDowns+" used="+usedPresses+" invalid="+invalidPresses+" resync="+resyncPresses+
       " usedSteps="+usedSteps+" unowned="+unownedDrags+" rejected="+rejectedSteps+
       " motionDraws="+motionDraws+" maxMotionUs="+slowestMotionNs/1000+" pending="+(pendingMotionNs!=0?1:0));
   viewportPresses=excludedPresses=preUsedPresses=viewerDowns=usedPresses=invalidPresses=resyncPresses=0;
   usedSteps=unownedDrags=rejectedSteps=motionDraws=0;
   pendingMotionNs=slowestMotionNs=0;
   dragPresses=dragStarts=dragRecovered=dragCancelled=dragPaints=0;
   firstMotionNs=slowestDragDrawNs=0;
   observingViewer=viewerHeld=awaitingMotion=false;
   dragSteps=releaseSteps=litDragDraws=0;
  }
  Modifier orbitGestures;
  float gestureSide;
  // Keep the same pointer listeners across toolbar/fit state recompositions.
  Modifier gestureModifier(float side){
   if(orbitGestures==Modifier.Companion)return orbitGestures;
   if(orbitGestures==null||side!=gestureSide){
    try{
     orbitGestures=OrbitGestures.attach(Modifier.Companion,(dx,dy)->{
      if(!orbitShown.getValue()||orbitTravel.getValue()!=1f||fixedDisc()||windowHeld)return false;
      var previous=orbitPose.getValue();
      var next=previous.drag(dx,dy,side);
      if(next==previous)return false;
      if(pendingMotionNs==0)pendingMotionNs=System.nanoTime();
      if(awaitingMotion){
       awaitingMotion=false;
       dragStarts++;
       if(firstMotionNs==0)firstMotionNs=pendingMotionNs;
      }
      applyOrbitInput(next);
      dragSteps++;
      if(casePackaging==DiscSettings.Packaging.JEWEL&&orbitFrameTime==0)
       dragLight.setValue(true);
      return true;
     },this::wheelOrbit,this::endDrag,this::gestureStage);
     gestureSide=side;
    }catch(LinkageError unavailable){
     // A missing optional viewer binding must not disable the booklet.
     orbitGestures=Modifier.Companion;
     report("ORBIT_INPUT_UNAVAILABLE cause="+unavailable.getClass().getSimpleName());
    }
   }
   return orbitGestures;
  }
  boolean wheelOrbit(float delta){
   if(!orbitShown.getValue()||fixedDisc()||windowHeld||!Float.isFinite(delta)||delta==0)return false;
   var next=orbitPose.getValue().wheel(delta);
   // A wheel detent also cancels an in-flight fit at its exact endpoint.
   applyOrbitInput(next,true);
   if(orbitTravel.getValue()<1)latchZoom.setValue(next.zoom());
   CanvasWidget.requestDraw(widgetRoot);
   return true;
  }
  JewelCaseOrbit.Timing orbitTiming;
  private CaseGpuMeter.Capture gpuAction;
  void finishGpu(boolean interrupted){
   if(gpuAction!=null){gpuAction.finish(System.nanoTime(),interrupted);gpuAction=null;}
  }
  final JewelCaseOrbit.FaceTail faceTail=new JewelCaseOrbit.FaceTail();
  // Keep one policy for a whole command. In particular, taking a disc
  // from a closed case must not switch drivers halfway through the swing.
  private boolean orbitIncludesLid;
  void requestOrbitFrames(String action){
   if("ENTER".equals(action))viewerWarmPaused=false;
   else stopViewerWarmup();
   faceTail.clear();
   endDrag(false);
   if(openEnd==0)spinOpenDraw=rampStart=0;
   long now=System.nanoTime();
   resumeAnimationClock();
   finishGpu(true);
   if(orbitTiming!=null){
    discardProbe();
    reportOrbit(orbitTiming,casePackaging,orbitId,false,true);
   }
   orbitId=fold!=null&&fold.action.equals(action)?fold.id:++nextLidId;
   orbitIncludesLid=switch(action){
    case "ENTER","OPEN","CLOSE" -> true;
    case "EXIT" -> returnLift.getValue()<1f;
    // A zoom or pickup may interrupt a live fold. Preserve that movement.
    default -> fold!=null||orbitTravel.getValue()!=1f||orbitLift.getValue()!=(orbitOpen.getValue()?1f:0f);
   };
   orbitTiming=new JewelCaseOrbit.Timing(action,now,orbitTravel.getValue(),orbitLift.getValue(),discTravel.getValue());
   if(fold!=null&&fold.id==orbitId&&fold.hold>0)orbitTiming.afterHold(fold.stop+fold.hold);
   orbitTiming.displayHz(displayMode.hz());
   beginPacing(action,orbitId,fold!=null&&fold.id==orbitId?Math.max(now,fold.stop+fold.hold):now);
   orbitTiming.flow(flowLight.setting());
   if(casePackaging==DiscSettings.Packaging.JEWEL){
    boolean opening="OPEN".equals(action);
    if(opening)orbitTiming.early=new CaseEarlySwing(now);
    if(jewelCase!=null&&jewelCase.direct3D&&(opening||orbitTiming.entering())){
     orbitTiming.waits=new CaseWaitProbe.Timeline(now);
     if(opening&&caseTrial.full())orbitTiming.hingeTrace=new CaseHingeTrace(now,caseTrial);
     if(orbitTiming.entering())orbitTiming.enterLid=new CaseEarlySwing(now,true);
    }
    var meter=gpuMeter;
    if(jewelCase!=null&&jewelCase.direct3D&&("ENTER".equals(action)||opening&&orbitLift.getValue()==0f)){
     if(meter!=null)gpuAction=meter.start(action,orbitId,pluginRun,caseTrial.name(),now);
     else if(!gpuAttempted)report("CASE_GPU action="+action+" lidId="+orbitId+" trial="+caseTrial+" pluginRun="+pluginRun
        +" scope=PLAYER_3D_MAX source=PDH gpuFrameUs=NA window=ACTION status=NOT_PRIMED gpuBusyUs=NA");
    }
   }
   // Snapshot preparation state at the command. No polling loop, waiting or
   // force-draw while the host is busy. A reversal has no idle interval.
   if("ENTER".equals(action)||"OPEN".equals(action)){
    String interval=dwell.take(action,now);
    if(jewelCase!=null)report("CASE_DWELL action="+action+" packaging="+casePackaging+" lidId="+orbitId+
        interval+" trial="+caseTrial+" pluginRun="+pluginRun+jewelCase.preparationState(widgetWidth*.5f)+" rearPending="+rearBusy
        +(casePackaging==DiscSettings.Packaging.JEWEL?warmState()+jewelCase.liveState()
            +" viewerWarmPaused="+viewerWarmPaused
            +firstUse.recent(firstWindow.get()==desktopWindow&&caseTrial.simulateCases()?warmRoute:null,now):""));
   }else if("CLOSE".equals(action)||"EXIT".equals(action)||"TAKE".equals(action))dwell.reset();
   entryClockTimedOut=false;
   // Enrol immediately. A reversal may keep using a live frame subscription.
   if(entryClockOwner==null&&canUseAnimationClock())requestCaseFrame(now);
   CanvasWidget.requestDraw(widgetRoot);
  }
  RearScope caseRearScope;
  RearScope scanScope;
  // Draw-only changes (pan and late detail) never recompose the controls.
  final MutableState<BookletScans.View<org.jetbrains.skia.Image>> scanView=state(null),scanMenu=state(null);
  final MutableState<Boolean> scanEnlarged=state(false),lensHovered=state(false);
  final BookletScans<org.jetbrains.skia.Image> scans=new BookletScans<>(
      java.util.concurrent.ForkJoinPool.commonPool(),javax.swing.SwingUtilities::invokeLater,
      JewelCaseRenderer.SCAN_FACTORY,view->{
       if(view==null)footerHovered.setValue(null);
       if(view==null||!view.reading())lensHovered.setValue(false);
       boolean request=true;
       if(this.jewelCase!=null){
        this.jewelCase.clearReading();
        var before=scanView.getValue();
        if(view!=null&&view.reading()&&view.sameControls(before)&&!view.busy()
            &&view.detail()==before.detail()&&view.focus().enlarged()
            &&view.focus().zoom()==before.focus().zoom()&&!view.focus().equals(before.focus()))
         request=this.jewelCase.drawTiming.pan(System.nanoTime());
        else this.jewelCase.drawTiming.reset();
       }
       scanView.setValue(view);
       if(view==null||!view.sameControls(scanMenu.getValue()))
        scanMenu.setValue(view==null?null:view.controls());
       boolean enlarged=view!=null&&view.focus().enlarged();
       if(scanEnlarged.getValue()!=enlarged)scanEnlarged.setValue(enlarged);
       if(request&&running&&!motion.closing()&&!motion.finished())CanvasWidget.requestDraw(widgetRoot);
      });
  final BookletActions bookletActions=new BookletActions(){
   @Override public void wheel(Object page,float x,float y,float delta){
    if(canBrowse(scanScope))scans.wheel(page,x,y,delta);
   }
   @Override public void drag(Object page,float dx,float dy){
    if(canBrowse(scanScope))scans.drag(page,dx,dy);
   }
   @Override public void magnify(Object page,float x,float y){
    if(canBrowse(scanScope))scans.magnify(page,x,y);
   }
  };
  boolean sameScans(RearScope scope){
   return scope!=null&&scanScope!=null&&(scans.usesSharedRoot(scope.album().folder())
       ||scanScope.equals(scope)||scans.external()&&scope.sameFolder(scanScope));
  }
  void refreshScans(){
   var scope=caseRearScope;
   if(scope==scanScope)return;
   if(sameScans(scope)){
    scanScope=scope;return;
   }
   if(scanScope!=null){scanScope=null;scans.clear();}
   // Discover on the worker while the cover is getting ready. Publish only
   // a decoded first page. Input still requires a fully open, stationary lid.
   var phase=motion.phase();
   if(scope!=null&&(phase==DiscTransition.Phase.WAITING||phase==DiscTransition.Phase.OPENING
       ||phase==DiscTransition.Phase.OPEN)&&orbitFrameTime==0&&!orbitShown.getValue()){
    scanScope=scope;scans.discover(scope.directory(),scope.flac());
   }
  }
  boolean canBrowse(RearScope expected){
   return expected!=null&&expected==scanScope&&expected==caseRearScope
       &&motion.phase()==DiscTransition.Phase.OPEN&&!orbitShown.getValue()&&orbitTravel.getValue()==0
       &&caseSheet.getValue()==Sheet.TRACKS;
  }
  MediaItem caseRearSample;
  AlbumArtworkDirectory.Stamp rearStamp;
  // The UI thread owns one in-flight job and at most one waiting request.
  // A slow folder must never retain a chain of intermediate track changes.
  boolean rearBusy;
  Runnable pendingRear;
  volatile CompletableFuture<RearArtworkCache.Update> caseRearRequest;
  RearArtworkCache.Update deferredRear;
  JewelCaseBooklet.Key caseKey;
  String caseAnchorId;
  java.util.concurrent.CompletableFuture<JewelCaseBooklet.Album> caseLoad;
  JewelCaseRenderer jewelCase;
  DiscSettings.Packaging casePackaging=DiscSettings.Packaging.JEWEL;
  AlbumArtworkDirectory.Stamp lastCaseDisc;
  JewelCaseBooklet.Key lastCaseDiscAlbum;
  String lastCaseDiscId;
  int casePageSize=3;
  float caseViewerSize;
  final String caseOwner=java.util.UUID.randomUUID().toString();
  final MutableState<Long> caseFrame=state(-1L);
  Object caseService;
  long nextServiceCheck,lastCaseMarker;
  void activateCase(){
   var booklet=caseAlbum.getValue();
   if(restoring!=null&&paintedItem==null)return;
   if(booklet==null||motion.style()!=DiscMotionStyle.JEWEL_CASE||motion.phase()!=DiscTransition.Phase.OPEN||!presentationVisible())return;
   bookletQueue.enter(caseOwner,booklet,caseCurrent.getValue(),caseFrame.getValue());
  }
  void prepareViewer(){
   if(jewelCase==null||orbitShown.getValue()||orbitFrameTime!=0||windowHeld
       ||motion.style()!=DiscMotionStyle.JEWEL_CASE||motion.phase()!=DiscTransition.Phase.OPEN
       ||!suppressionApplied||!ready.getValue())return;
   try{
    // Use the existing idle poll, never an opening or a drag callback.
    var worker=java.util.concurrent.ForkJoinPool.commonPool();
    jewelCase.prepareTray(widgetWidth*.5f,worker);
    jewelCase.prepareReading(widgetWidth*.5f,scanView.getValue(),worker);
    // Build listeners while the booklet is idle. Only the viewer attaches
    // them to its input area, so a scroll over the tracks still belongs to SPW.
    if(widgetWidth>0)gestureModifier(widgetWidth*.5f);
    jewelCase.prepareOrbitSpine(widgetWidth*.5f,JewelCaseBooklet.spineTitle(caseAlbum.getValue(),caseCurrent.getValue()));
    dwell.prepared();
    // Prepare contrast and uploadable signature pixels without starting
    // the reveal or marking the signature as shown on the hidden cover.
    var cover=ownedCover;
    var ink=signatures==null||cover==null||caseSheet.getValue()==Sheet.COVER?null:signatures.artwork(observedSong);
    if(ink!=null&&cover!=null&&passPainter.getValue()==ownedSource){
     var trim=displaySettings.getValue().trimCover();
     var bounds=trim==CoverWhiteBorders.Mode.OFF?null:cover.coverBounds(trim);
     signatureOverlay.prepare(ink,cover,bounds,bounds==null?cover.aspect():bounds.displayAspect());
    }
   }catch(Exception|LinkageError unavailable){/* Normal drawing remains the fallback. */}
  }
  void refreshCase(MediaItem item,String marker,long now){
   if(motion.style()!=DiscMotionStyle.JEWEL_CASE||motion.closing()||motion.finished())return;
   // Start alongside the booklet, before the first painted lid or the OPEN phase.
   refreshRear(item,false);
   refreshScans();
   if(deferredRear!=null&&orbitFrameTime==0)publishRear(deferredRear);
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
   boolean revised=!changed&&!JewelCaseBooklet.samePrintedTrack(old,item);
   if(!changed&&!revised&&!logical&&!providerChanged&&caseKey!=null){activateCase();return;}
   caseCurrent.setValue(item);caseFrame.setValue(frame);
   var key=JewelCaseBooklet.key(item);
   var booklet=caseAlbum.getValue();
   if(!providerChanged&&!revised&&(key.equals(caseKey)
       ||JewelCaseBooklet.sameOpenAlbum(caseKey,key,caseAnchorId,item.getId(),booklet))){
    if(booklet!=null&&(changed||logical)){
     if(caseSheet.getValue()!=Sheet.REAR)casePage.setValue(booklet.pageFor(item,frame,casePageSize));
     if(changed||frame>=0)bookletQueue.sync(caseOwner,item,frame);
    }
    activateCase();return;
   }
   cancelCaseLoad();caseKey=key;caseAnchorId=item.getId();
   hoveredTrack.setValue(-1);
   if(restoring==null)casePage.setValue(0);
   caseAlbum.setValue(null);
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
    int last=Math.max(0,(result.rows().size()-1)/casePageSize);
    boolean samePage=restoring!=null&&restoring.preview()!=null
        &&restoring.sameTrack(caseCurrent.getValue(),cueTrack,CuePlaybackTrack.snapshot());
    casePage.setValue(samePage?Math.min(restoring.page(),last)
        :result.pageFor(caseCurrent.getValue(),caseFrame.getValue(),casePageSize));
    if(paintedItem!=null)restoring=null;
    prepareCasePage();
    activateCase();
   }));
  }
  // Submit from the album publication, outside the paint callback. If the
  // first draw created the renderer later, the entry timer gives it a chance.
  void prepareCasePage(){
   if(caseViewerSize<=0||motion.style()!=DiscMotionStyle.JEWEL_CASE||
       !(motion.phase()==DiscTransition.Phase.WAITING||motion.pageEntryAnimating()&&pose.getValue().exposed()<.25f))return;
   var album=caseAlbum.getValue();
   if(album==null)return;
   if(jewelCase==null&&preparedJewelCase!=null)jewelCase=takeCaseRenderer(casePackaging,desktopWindow);
   if(jewelCase!=null&&jewelCase.needsOpening()){
    jewelCase.setSpineCover(fallbackActive?null:visualCover());
    jewelCase.prepareOpening(widgetWidth*.5f,caseViewerSize,album,caseCurrent.getValue(),
        caseFrame.getValue(),casePage.getValue(),casePageSize,java.util.concurrent.ForkJoinPool.commonPool());
   }
  }
  void cancelCaseLoad(){
   if(caseLoad!=null){caseLoad.cancel(false);caseLoad=null;}
  }
  void showOrbit(boolean show){showOrbit(show,System.nanoTime());}
  void showOrbit(boolean show,long now){
   if(motion.closing()||motion.finished()||orbitShown.getValue()==show)return;
   if(jewelCase!=null)jewelCase.drawTiming.reset();
   if(show&&scans.stopTurning())scanScope=null;
   orbitFrameTime=now;
   if(show&&orbitTravel.getValue()==0)resetHingeGeometry();
   // Entry folds the playing booklet shut. An already open return
   // goes straight to the booklet and has no lid to stop for.
   if(show){
    interruptWarm("PAGE");
    // A ticket posted by the preceding idle poll cannot follow the click.
    firstUse.withdraw(firstTicket.getValue());
    foldViewer("ENTER",now);
   }
   else{
    fold=null;
    cancelOpen();
    viewReset=null;
    pickupOrigin=null;
    zoomElapsed=JewelCaseOrbit.ZOOM_NS;
    discOut.setValue(false);
    // Return an already open case directly to the booklet, without closing and reopening it.
    returnLift.setValue(orbitLift.getValue());
    orbitOpen.setValue(false);
   }
   if(!show)finishViewerInput();
   orbitShown.setValue(show);
   lensHovered.setValue(false);
   orbitHovered.setValue(null);
   resetCoverHover();
   caseToggleHovered.setValue(false);
   footerHovered.setValue(null);
   caseRearHovered.setValue(false);
   if(show&&orbitTravel.getValue()==0)resetOrbitPose();
   requestOrbitFrames(show?"ENTER":"EXIT");
  }
  // Only a toolbar click animates. Entry, teardown and parking the
  // case for disc inspection still need the initial pose immediately.
  void animateOrbitReset(){
   if(!orbitShown.getValue()||fixedDisc()||viewReset!=null)return;
   pickupOrigin=null;
   var target=JewelCaseOrbit.HOME;
   var current=orbitPose.getValue();
   zoomElapsed=JewelCaseOrbit.ZOOM_NS;
   zoomRestore=1;
   orbitFitted.setValue(false);
   viewReset=JewelCaseOrbit.Reset.between(current,target);
   if(viewReset==null){resetOrbitPose();return;}
   resetElapsed=0;
   if(orbitFrameTime==0)orbitFrameTime=System.nanoTime();
   requestOrbitFrames("RESET");
  }
  void resetOrbitPose(){
   endDrag(false);
   pickupOrigin=null;
   viewReset=null;
   latchZoom.setValue(1f);
   zoomElapsed=JewelCaseOrbit.ZOOM_NS;
   zoomRestore=1;
   orbitFitted.setValue(false);
   if(orbitLift.getValue()>0)rotationAngle.setValue(rotation.angleAt(System.nanoTime()));
   orbitPose.setValue(parkedCase.getValue()==null?JewelCaseOrbit.HOME:JewelCaseOrbit.LATCHED);
  }
  void toggleOrbitFit(){
   if(!orbitShown.getValue()||fixedDisc())return;
   pickupOrigin=null;
   viewReset=null;
   boolean fit=!orbitFitted.getValue();
   zoomFrom=orbitPose.getValue().zoom();
   // Reversing a running restore still remembers the original wheel setting.
   if(fit&&zoomElapsed==JewelCaseOrbit.ZOOM_NS)zoomRestore=zoomFrom;
   orbitFitted.setValue(fit);
   zoomElapsed=0;
   if(orbitFrameTime==0)orbitFrameTime=System.nanoTime();
   requestOrbitFrames(fit?"FIT":"RESTORE");
  }
  void applyOrbitInput(JewelCaseOrbit.Pose next){
   applyOrbitInput(next,next.zoom()!=orbitPose.getValue().zoom());
  }
  void applyOrbitInput(JewelCaseOrbit.Pose next,boolean wheel){
   if(fixedDisc())return;
   if(orbitShown.getValue())stopViewerWarmup();
   pickupOrigin=null;
   // Pointer deltas already start at the displayed pose.
   viewReset=null;
   if(wheel){
    endDrag(false);
    // A wheel gesture owns the zoom immediately. Drag alone preserves fit.
    zoomElapsed=JewelCaseOrbit.ZOOM_NS;
    zoomRestore=1;
    orbitFitted.setValue(next.zoom()==JewelCaseOrbit.NEAR_ZOOM);
   }
   if(orbitLift.getValue()>0)rotationAngle.setValue(rotation.angleAt(System.nanoTime()));
   orbitPose.setValue(next);
  }
  boolean zooming(){return viewReset!=null||zoomElapsed<JewelCaseOrbit.ZOOM_NS;}
  void advanceOrbitZoom(long elapsed){
   if(viewReset!=null){
    resetElapsed+=Math.min(elapsed,JewelCaseOrbit.MAX_FRAME_STEP_NS);
    var next=viewReset.at(resetElapsed);
    orbitPose.setValue(next);
    if(orbitTravel.getValue()<1)latchZoom.setValue(next.zoom());
    if(resetElapsed>=viewReset.duration())viewReset=null;
    return;
   }
   if(!zooming())return;
   zoomElapsed=Math.min(JewelCaseOrbit.ZOOM_NS,zoomElapsed+Math.min(elapsed,JewelCaseOrbit.MAX_FRAME_STEP_NS));
   float target=orbitFitted.getValue()?JewelCaseOrbit.NEAR_ZOOM:zoomRestore;
   float t=JewelCaseOrbit.ease(zoomElapsed/(float)JewelCaseOrbit.ZOOM_NS);
   orbitPose.setValue(orbitPose.getValue().withZoom(zooming()?zoomFrom+(target-zoomFrom)*t:target));
  }
  void clearHinge(){
   fold=null;
   orbitId=returnId=0;
   cancelOpen();
   rotation.leaveHinge(System.nanoTime());
   resetHingeGeometry();
  }
  void resetHingeGeometry(){
   pickupOrigin=null;
   if(jewelCase!=null)jewelCase.clearTransfer();
   latchZoom.setValue(1f);
   discOut.setValue(false);discTravel.setValue(0f);parkedCase.setValue(null);
   orbitOpen.setValue(false);orbitLift.setValue(0f);returnLift.setValue(0f);
  }
  void toggleDisc(){
   if(!orbitShown.getValue())return;
   viewReset=null;
   boolean out=!discOut.getValue();
   if(fold!=null&&fold.action.equals("CLOSE"))fold=null;
   // Taking or reseating an already exposed disc is not another opening.
   // Keep the first full draw, the pending settle deadline and the spin phase.
   if(out&&(orbitHovered.getValue()==OrbitControl.RESET||orbitHovered.getValue()==OrbitControl.FIT))
    orbitHovered.setValue(null);
   discOut.setValue(out);
   if(out){
    var pose=orbitPose.getValue();
    // Avoid a fast turn for a user-rotated back, a fitted case, or a
    // zoom in progress. Their ordinary open/align route remains intact.
    if(orbitTravel.getValue()==1f&&orbitLift.getValue()==0&&parkedCase.getValue()==null
        &&!zooming()&&pose.zoom()==1f&&Math.abs(pose.w())>=.99)
     pickupOrigin=new ParkedCase(pose,orbitFitted.getValue(),zoomRestore);
    orbitOpen.setValue(true);
   }
   if(orbitFrameTime==0)orbitFrameTime=System.nanoTime();
   requestOrbitFrames(out?"TAKE":"RESEAT");
  }
  void advanceDisc(long now,long elapsed){
   float progress=discTravel.getValue();
   if(parkedCase.getValue()==null){
    if(pickupOrigin!=null){
     // The last swing frame already has the same physical tray and hub
     // as ALIGN. A cancellation retraces the alignment to the initial pose.
     parkedCase.setValue(pickupOrigin);
     progress=JewelCaseDisc.ALIGN;
     if(orbitTiming!=null)orbitTiming.mergedAlignment();
    }else parkedCase.setValue(new ParkedCase(orbitPose.getValue(),orbitFitted.getValue(),zoomRestore));
    resetOrbitPose();
   }
   boolean out=discOut.getValue();
   float travel=JewelCaseDisc.advance(progress,out,elapsed);
   discTravel.setValue(travel);
   rotationAngle.setValue(rotation.angleAt(now));
   if(travel==0){
    viewReset=null;
    var parked=parkedCase.getValue();
    orbitPose.setValue(parked.pose());
    orbitFitted.setValue(parked.fitted());
    zoomRestore=parked.restoreZoom();
    zoomElapsed=JewelCaseOrbit.ZOOM_NS;
    parkedCase.setValue(null);
   }
   // A requested close or return waits for the physical disc to be seated.
   boolean done=travel==(out?1f:0f)&&orbitOpen.getValue()&&orbitShown.getValue()&&!zooming();
   orbitFrameTime=done?0:now;
  }
  void toggleHinge(){toggleHinge(System.nanoTime());}
  void toggleHinge(long now){
   if(!orbitShown.getValue())return;
   // A queued toggle during entry does not cancel the automatic fold.
   if(orbitTravel.getValue()==1f){
    if(orbitOpen.getValue())foldViewer("CLOSE",now);
    else fold=null;
   }
   orbitOpen.setValue(!orbitOpen.getValue());
   if(!orbitOpen.getValue()){
    if(discOut.getValue())viewReset=null;
    discOut.setValue(false);
   }
   // During entry the request is queued until the original orbit handoff finishes.
   if(orbitTravel.getValue()==1f)orbitFrameTime=now;
   requestOrbitFrames(orbitOpen.getValue()?"OPEN":"CLOSE");
  }
  void advanceOrbit(long now){advanceOrbit(now,0);}
  void advanceOrbit(long now,long frameNanos){
   if(orbitFrameTime==0||now<=orbitFrameTime)return;
   long elapsed=now-orbitFrameTime;
   if(fold!=null&&fold.hold>0&&!fold.started){
    long available=now-fold.stop-fold.hold;
    if(available<=0)return;
    // The first movement consumes only time AFTER the quiet interval.
    elapsed=Math.min(elapsed,available);
   }
   // Only wait for paint when the plugin actually owns an attached canvas.
   // Direct input stays on wall time. The lid never waits for a spin tick.
   if(orbitTiming!=null&&suppressionApplied&&ready.getValue()&&widgetRoot!=null&&widgetRoot.isAttached()){
    if(frameNanos!=0)orbitTiming.hostCallback(now);
    elapsed=orbitTiming.step(elapsed,frameNanos);
    if(elapsed==0){
     orbitFrameTime=now;
     if(orbitTiming.needsRedraw(now)&&!CanvasWidget.requestDraw(widgetRoot))orbitTiming.nodeUnavailable();
     return;
    }
   }
   float target=orbitShown.getValue()?1f:0f;
   float previous=orbitTravel.getValue();
   if(previous==1f&&(parkedCase.getValue()!=null
       ||((discOut.getValue()||pickupOrigin!=null&&orbitOpen.getValue())&&orbitLift.getValue()==1f&&!zooming()))){
    advanceDisc(now,elapsed);
    if(orbitTiming!=null){
     orbitTiming.discUpdated(now);
     // At rest there may be no more observable state changes (paused or
     // face down). Invalidate the terminal frame even in that case.
     if(orbitFrameTime==0&&orbitTiming.discAction()&&suppressionApplied&&ready.getValue()
         &&widgetRoot!=null&&widgetRoot.isAttached()){
      orbitTiming.finalPose(now,frameNanos==0);
      CanvasWidget.requestDraw(widgetRoot);
     }
    }
    return;
   }
   if(target==1f&&previous==1f){
    advanceOrbitZoom(elapsed);
    boolean open=orbitOpen.getValue();
    float previousLift=orbitLift.getValue();
    if(!open&&fold!=null)fold.begin(now);
    float lift=hingePosition.advance(previousLift,open,elapsed);
    if(!open&&lift==0)finishFold(now);
    if(pickupOrigin!=null){
     // Advance the camera and hinge on the same paint-limited clock.
     // Retracing the hinge before release retraces the camera exactly.
     orbitPose.setValue(JewelCaseDisc.casePose(pickupOrigin.pose(),lift));
     if(lift==0)pickupOrigin=null;
    }
    orbitLift.setValue(lift);
    if(orbitTiming!=null)orbitTiming.updated(now);
    // This includes a pickup from a closed case. The disc can lift on
    // schedule even when the full-open pose has not yet been painted.
    if(lift!=previousLift&&!rotation.parked())stopForLid(now);
    if(lift>0)rotationAngle.setValue(rotation.angleAt(now));
    orbitFrameTime=lift==(open?1f:0f)&&!zooming()&&!discOut.getValue()&&pickupOrigin==null?0:now;
    return;
   }
   if(viewReset!=null)advanceOrbitZoom(elapsed);
   if(target==1f&&fold!=null)fold.begin(now);
   float travel=viewerPosition.advance(previous,target==1f,elapsed);
   if(target==1f&&travel>=JewelCaseOrbit.LATCH_POINT)finishFold(now);
   // An opening return stays parked through the final booklet draw.
   if(travel<JewelCaseOrbit.LATCH_POINT||returnLift.getValue()>0)rotationAngle.setValue(rotation.angleAt(now));
   if(travel==0)resetHingeGeometry();
   orbitTravel.setValue(travel);
   if(travel!=previous&&orbitTiming!=null)orbitTiming.updated(now);
   orbitFrameTime=travel==target&&!orbitOpen.getValue()&&!zooming()?0:now;
   if(travel==0&&target==0&&canBrowse(scanScope))scans.resumeDetail();
   if(travel==1f&&target==1f){
    if(orbitLift.getValue()==0f&&!rotation.parked())stopForLid(now);
    latchZoom.setValue(1f);
    // Keep the cached back through the animation. Recheck on the UI queue
    // after settling so lookup and image conversion don't compete with it.
    javax.swing.SwingUtilities.invokeLater(()->{
     if(running&&orbitShown.getValue()&&orbitTravel.getValue()==1f)
      refreshRear(caseCurrent.getValue(),true);
    });
   }
  }
  void clearOrbit(){
   faceTail.clear();
   dwell.reset();
   finishViewerInput();
   finishGpu(true);
   if(orbitTiming!=null){
    discardProbe();
    endPacing("INTERRUPTED");
    if(orbitTiming.waits!=null)reportOrbit(orbitTiming,casePackaging,orbitId,false,true);
   }
   Arrays.fill(orbitButtons,null);
   orbitTiming=null;
   clearHinge();
   resetOrbitPose();
   orbitFrameTime=0;orbitShown.setValue(false);orbitHovered.setValue(null);orbitTravel.setValue(0f);clearRear();
  }
  boolean hasRearArtwork(MediaItem item){
   return item!=null&&caseRearControls.getValue()!=null&&caseRearScope!=null
       &&(item==caseRearSample||matchesRear(RearScope.of(item)));
  }
  boolean matchesRear(RearScope scope){
   return caseRearScope!=null&&(caseRearScope.equals(scope)||
       rearStamp!=null&&!FlacPictures.supports(rearStamp.path())&&caseRearScope.sameFolder(scope));
  }
  JewelCaseRenderer.SheetControls sheetControls(boolean hasRear,CoverWhiteBorders.Mode trim){
   if(hasRear&&caseSheet.getValue()==Sheet.REAR){
    var scan=caseRearControls.getValue();
    return scan==null?JewelCaseRenderer.SheetControls.UNKNOWN:scan;
   }
   if(caseSheet.getValue()!=Sheet.COVER)return JewelCaseRenderer.SheetControls.BOOKLET;
   DiscImage front=visualCover();
   if(front==null)return JewelCaseRenderer.SheetControls.UNKNOWN;
   return front.sheetControls(trim==CoverWhiteBorders.Mode.OFF?null:front.coverBounds(trim),hasRear);
  }
  Sheet visibleSheet(boolean hasRear){
   var sheet=caseSheet.getValue();
   return sheet==Sheet.REAR&&!hasRear?Sheet.TRACKS:sheet;
  }
  String sheetHint(boolean hasRear){
   var sheet=visibleSheet(hasRear);
   if(hasRear&&caseRearHovered.getValue())return sheet.left().label;
   return caseToggleHovered.getValue()?sheet.right().label:null;
  }
  void selectSheet(Sheet from,Sheet to){
   if(motion.phase()!=DiscTransition.Phase.OPEN||orbitShown.getValue()||orbitTravel.getValue()!=0)return;
   boolean hasRear=hasRearArtwork(caseCurrent.getValue());
   var scan=scanView.getValue();
   if(from!=visibleSheet(hasRear)||scan!=null&&scan.reading()
       ||to!=from.right()&&(!hasRear||to!=from.left()))return;
   resetCoverHover();
   footerHovered.setValue(null);
   hoveredTrack.setValue(-1);
   caseSheet.setValue(to);
   CanvasWidget.requestDraw(widgetRoot);
  }
  void leaveRear(){
   if(caseSheet.getValue()==Sheet.REAR)caseSheet.setValue(Sheet.TRACKS);
   caseRearHovered.setValue(false);
  }
  void refreshRear(MediaItem item,boolean recheck){
   if(!recheck&&item==caseRearSample)return;
   var scope=RearScope.of(item);
   boolean same=Objects.equals(caseRearScope,scope);
   if(!same){
    if(matchesRear(scope)){
     // External back covers remain valid across files. Never reuse an
     // embedded scan or a pending read from the previous FLAC.
     caseRearRequest=null;pendingRear=null;deferredRear=null;same=true;
    }else clearRear();
    caseRearScope=scope;
   }
   caseRearSample=item;
   if(scope==null||same&&(!recheck||caseRearRequest!=null))return;
   // A second visit can supersede a pending replacement before an idle
   // tick. Compare the new scan with the texture still on screen.
   deferredRear=null;
   var current=rearStamp;
   var request=new CompletableFuture<RearArtworkCache.Update>();
   caseRearRequest=request;
   if(rearBusy)pendingRear=()->readRear(scope,current,recheck,request);
   else readRear(scope,current,recheck,request);
  }
  void readRear(RearScope scope,AlbumArtworkDirectory.Stamp current,boolean recheck,
                CompletableFuture<RearArtworkCache.Update> request){
   rearBusy=true;
   request.whenComplete((update,error)->javax.swing.SwingUtilities.invokeLater(()->{
    rearBusy=false;
    if(pendingRear!=null){
     var next=pendingRear;pendingRear=null;
     next.run();
     return;
    }
    if(!running||request!=caseRearRequest||!scope.equals(caseRearScope))return;
    caseRearRequest=null;
    if(error!=null){report("CASE_REAR_ART_ERROR "+error.getClass().getSimpleName());return;}
    if(update==null)return;
    if(update.pixels()==null&&Objects.equals(update.stamp(),rearStamp)){
     if(update.stamp()==null)rearCache.clear();
     report("CASE_REAR source="+update.source()+" lookupUs="+update.micros()+" publishUs=0");
     return;
    }
    // Never stall a swing to replace the texture. First discovery still
    // publishes immediately so the booklet buttons don't appear late.
    if(recheck&&orbitFrameTime!=0){deferredRear=update;return;}
    publishRear(update);
   }));
   try{
    request.completeAsync(()->{
     if(caseRearRequest!=request)return null;
     return rearCache.read(scope.directory(),scope.flac(),current,()->caseRearRequest!=request);
    });
   }catch(RuntimeException rejected){request.completeExceptionally(rejected);}
  }
  void publishRear(RearArtworkCache.Update update){
   long started=System.nanoTime();
   deferredRear=null;
   JewelCaseRenderer.SheetControls controls=null;
   try{
    if(update.pixels()!=null&&jewelCase==null)jewelCase=takeCaseRenderer(casePackaging,desktopWindow);
    if(jewelCase!=null)controls=jewelCase.setRearArtwork(update.pixels());
   }catch(RuntimeException|LinkageError unavailable){report("CASE_REAR_ART_ERROR "+unavailable.getClass().getSimpleName());}
   rearStamp=controls==null?null:update.stamp();
   if(controls!=null)rearCache.installed(update);else rearCache.clear();
   report("CASE_REAR source="+update.source()+" lookupUs="+update.micros()+" publishUs="+elapsedMicros(started));
   caseRearControls.setValue(controls);
   if(controls==null)leaveRear();
   CanvasWidget.requestDraw(widgetRoot);
  }
  void clearRear(){
   caseRearRequest=null;pendingRear=null;caseRearScope=null;caseRearSample=null;deferredRear=null;rearStamp=null;
   caseRearControls.setValue(null);leaveRear();
   if(jewelCase!=null)jewelCase.setRearArtwork(null);
  }
  void clearCase(){
   pendingCaseFrame=null;
   discardProbe();
   scanScope=null;scans.clear();
   bookletQueue.leave(caseOwner,caseCurrent.getValue(),caseFrame.getValue());
   caseFrame.setValue(-1L);caseService=null;nextServiceCheck=0;lastCaseMarker=0;
   cancelCaseLoad();caseControlsReady.setValue(false);
   hoveredTrack.setValue(-1);
   caseToggleHovered.setValue(false);
   footerHovered.setValue(null);
   caseKey=null;caseAnchorId=null;caseAlbum.setValue(null);caseCurrent.setValue(null);casePage.setValue(0);caseSheet.setValue(Sheet.TRACKS);
   clearOrbit();
   openingFace=null;casePressing=null;lastCaseDisc=null;lastCaseDiscAlbum=null;lastCaseDiscId=null;
   if(jewelCase!=null){jewelCase.close();jewelCase=null;}
  }
  // A settled ordinary view may adopt a new layout. Never discard a
  // moving lid, a lifted record, a viewer pose or a page being read.
  void applySettledLayout(DiscSettings.Values next){
   if(!secondary||windowHeld||motion.phase()!=DiscTransition.Phase.OPEN||returnTiming!=null||
       orbitShown.getValue()||orbitFrameTime!=0||orbitTravel.getValue()!=0||discOut.getValue()||
       caseSheet.getValue()!=Sheet.TRACKS||scanView.getValue()!=null&&scanView.getValue().reading())return;
   var style=next.amount()==0?DiscMotionStyle.CLASSIC:next.motionStyle();
   boolean before=motion.style()==DiscMotionStyle.JEWEL_CASE,after=style==DiscMotionStyle.JEWEL_CASE;
   if(before==after&&(!after||casePackaging==next.packaging()))return;
   paintedItem=null;restoring=null;
   if(before)clearCase();
   casePackaging=next.packaging();
   motion.setStyle(style);
   closedCover.reset(entryId,casePackaging);
   flatArtwork.reset();
   resetCoverHover();
   report("DISC_LAYOUT_APPLIED motion="+style+" packaging="+casePackaging);
  }
  DiscSettings.Values entrySettings(){
   var source=discSettings;
   return source==null?displaySettings.getValue():source.entrySettings();
  }
  void enterMotion(boolean fromPrimary){
   openingFace=null;casePressing=null;
   // A host list event and the click may land in one EDT turn. Read the
   // newest immutable choice even if Compose has not consumed it yet.
   var settings=entrySettings();
   // Only a new presentation can release a stale renderer. The current lid
   // and any open booklet must stay pinned while motion is in progress.
   if(jewelCase!=null&&(settings.packaging()!=casePackaging
       ||settings.motionStyle()!=DiscMotionStyle.JEWEL_CASE||settings.amount()==0))clearCase();
   casePackaging=settings.packaging();
   motion.setStyle(settings.amount()==0?DiscMotionStyle.CLASSIC:settings.motionStyle());
   if(motion.style()==DiscMotionStyle.JEWEL_CASE)resetCoverHover();
   entryId=motion.style()==DiscMotionStyle.JEWEL_CASE?++nextLidId:0;
   closedCover.reset(entryId,casePackaging);
   if(fromPrimary)motion.enter();
   else if(restoredOpen)motion.restoreOpen();
   else motion.enterFromPlaybackBar();
  }
  boolean holdWindowPresentation(long now){
   return holdWindowPresentation(desktopWindow!=null
       &&(desktopWindow.getExtendedState()&java.awt.Frame.ICONIFIED)!=0,now);
  }
  boolean holdWindowPresentation(boolean minimized,long now){
   if(minimized){primaryReturn=null;windowRestoreStarted=0;cancelReopen("minimized");clearExpansion();}
   if(minimized&&!windowHeld&&secondary){
    faceTail.clear();
    dwell.reset();
    endDrag(false);
    endPacing("HIDDEN");
    spinSampled=false;
    float painted=paintedSpinAngle==null?rotationAngle.getValue():paintedSpinAngle;
    spinOpenDraw=rampStart=0;
    rotation.hold(painted,now);
    rotationAngle.setValue(painted);
    nextCaseSpinPaint=0;
    if(hostOwnsCaseSteps()){
     pendingCaseFrame=null;
     entryClockOwner=null;
     entryFrameRequest.setValue(null);
    }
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
   spinOpenDraw=rampStart=0;
   publishRotation(rotation.freeze(now),now,false);
  }
  boolean trayVisible(float travel){return trayVisible(travel,spread.getValue());}
  boolean trayVisible(float travel,JewelCaseHinge.View view){
   return view==null?travel<JewelCaseOrbit.LATCH_POINT:view.trayVisible();
  }
  float discAngleForDraw(float travel){return trayVisible(travel)?rotationAngle.getValue():0f;}
  // Always observe the published state so Compose retains its invalidation
  // dependency. Use the residual since the media sample on a real draw only.
  // This neither schedules another frame nor mutates the playback clock.
  float playbackAtDraw(long now){
   float published=rotationAngle.getValue();
   if(windowHeld||orbitFrameTime!=0||motion.phase()!=DiscTransition.Phase.OPEN
       ||!rotation.spinning()||fold!=null)return published;
   return rotation.drawAngle(now);
  }
  void publishRotation(float angle,long now,boolean spinning){
   if(!spinning&&pacing!=null&&pacing.rotation())endPacing("STOP");
   if(!spinning)spinSampled=false;
   if(rotation.parked()){
    releaseOpen(now);
    // A held handoff has no spin repaint budget. Still publish identity
    // resets (album change / rotation disabled) for a stationary tray.
    if(orbitFrameTime==0&&trayVisible(orbitTravel.getValue())&&angle!=rotationAngle.getValue())
     rotationAngle.setValue(angle);
    return;
   }
   if(!spinning)spinOpenDraw=rampStart=0;
   float travel=orbitTravel.getValue();
   if(orbitFrameTime!=0||!trayVisible(travel)){
    if(pacing!=null&&pacing.rotation())endPacing("OCCLUDED");
    nextCaseSpinPaint=0;return;
   }
   if(spinning&&rotation.spinning()&&motion.phase()==DiscTransition.Phase.OPEN&&!spinSampled
       &&pacing==null&&!windowHeld&&suppressionApplied&&ready.getValue())
    beginPacing("SPIN",orbitId!=0?orbitId:entryId,now);
   if(!spinning||motion.style()!=DiscMotionStyle.JEWEL_CASE||(travel>0&&travel<1f)){
    nextCaseSpinPaint=0;
   }else{
    // Pace only steady open-case spin. Keep the time-based angle and let
    // transitions and unrelated user or artwork redraws follow their own clocks.
    // Two nearly on-time media ticks must not wait for a third one.
    // This is an invalidation budget, never the angular time step.
    long slack=FramePacing.spinSlack(displayMode.hz());
    if(angle!=0f&&nextCaseSpinPaint!=0&&now+slack<nextCaseSpinPaint)return;
    nextCaseSpinPaint=now+OPEN_CASE_SPIN_FRAME_NS;
    if(travel==0&&jewelCase!=null&&angle!=rotationAngle.getValue())jewelCase.drawTiming.spin(System.nanoTime());
   }
   rotationAngle.setValue(angle);
  }
  void closeMotion(long now,Runnable done,boolean visibleDisc){
   if(motion.closing()||motion.finished())return;
   savedOpen=null;restoring=null;paintedItem=null;
   if(restoredOpen)measureBarSlot(true);
   endPacing("INTERRUPTED");
   scans.stopTurning();
   boolean lid=motion.style()==DiscMotionStyle.JEWEL_CASE&&visibleDisc&&motion.pose().exposed()>0;
   boolean rotating=lid&&motion.phase()==DiscTransition.Phase.OPEN&&rotation.spinning();
   clearOrbit();
   caseControlsReady.setValue(false);
   caseToggleHovered.setValue(false);
   footerHovered.setValue(null);
   long closeAt=now;
   if(lid){
    float shown=paintedSpinAngle!=null?paintedSpinAngle:rotationAngle.getValue();
    rotation.hold(shown,now);
    rotationAngle.setValue(shown);
    nextCaseSpinPaint=0;
    fold=new Fold("RETURN",now,rotating);
    returnId=fold.id;
    closeAt+=fold.hold;
   }else freezeRotation(now);
   if(motion.style()!=DiscMotionStyle.JEWEL_CASE){
    hoverFrameRequest.setValue(null);
    coverHover.beginReturn(coverLayer.tilt,now);
    coverTilt.setValue(coverLayer.tilt);
   }
   motion.setSpeed(displaySettings.getValue().motionSpeed());
   boolean originReady=capturedOrigin(viewport.getValue())!=null&&(coverHandoff!=null||restoredOpen)&&suppressionApplied;
   boolean caseReturn=motion.style()==DiscMotionStyle.JEWEL_CASE&&suppressionApplied
       &&(visualCover()!=null||passPainter.getValue()!=null);
   report("DISC_RETURN motion="+motion.style()+" packaging="+casePackaging+" lid="+caseReturn);
   boolean fadingSignature=signatureOverlay.beginReturn(visualCover(),closeAt);
   signatureFade.reset();
   clearEntryTiming(EntryTiming.End.RETURN);
   motion.tickEntryFrame(now,false);
   // Reserve the return synchronously (one navigation callback), but
   // base both the return curve and signature fade on the delayed origin.
   motion.close(closeAt,()->{
    bookletQueue.leave(caseOwner,caseCurrent.getValue(),caseFrame.getValue());
    resetCoverHover();
    pose.setValue(motion.pose());
    if(!preparingNativeReturn.getValue()){retainingReturn.setValue(false);done.run();}
   },visibleDisc,originReady||caseReturn,fadingSignature?CoverSignatureFade.RETURN_DURATION_NS:0);
   // Keep the Canvas visible while the native layout and its shadow settle.
   if(motion.closing()&&(caseReturn||originReady&&visualCover()!=null)){
    returnSlotSeen=returnSizeRejected=returnLocationRejected=returnLayoutMatched=false;
    if(caseReturn){
     prepareCaseReturnAnchor(viewport.getValue());
     casePlaceholderReturn=fallbackActive;
     returnTiming=new EntryTiming.CaseReturn(now,closeAt);
     beginPacing("RETURN",returnId,closeAt);
     entryClockTimedOut=false;
     if(entryClockOwner==null&&canUseAnimationClock())requestCaseFrame(now);
    }
    nativeReturnAction=done;
    drawnReturn=null;
    preparingNativeReturn.setValue(true);
    retainingReturn.setValue(true);
   }
   pose.setValue(motion.pose());
   if(fadingSignature&&suppressionApplied)CanvasWidget.requestDraw(widgetRoot);
  }
  void advanceMotion(long now){advanceMotion(now,0);}
  void advanceMotion(long now,long frameNanos){
   if(caseClosing()&&fold!=null){
    if(now-fold.stop<fold.hold)return;
    fold.begin(now);
   }
   boolean redrawEntry=motion.entryAnimating();
   boolean redrawMotion=redrawEntry||motion.closing();
   boolean previousPoseDrawn=suppressionApplied&&pose.getValue().equals(drawnEntryPose);
   boolean rollingReturn=motion.closing()&&motion.style()!=DiscMotionStyle.CLASSIC;
   boolean visibleRollingReturn=rollingReturn&&displaySettings.getValue().amount()>0&&suppressionApplied
       &&widgetRoot!=null&&widgetRoot.isAttached()&&passPainter.getValue()!=null;
   boolean waitForPlaceholder=casePlaceholderReturn
       &&!returnPosition.caseReady(returnAdjustment.getValue(),now);
   boolean changed=rollingReturn?motion.tickRollingReturnFrame(now,visibleRollingReturn,previousPoseDrawn,waitForPlaceholder,frameNanos)
       :motion.tickEntryFrame(now,previousPoseDrawn,frameNanos);
   // Widget width conservatively bounds both cover centering and disc travel,
   // including full exposure. Never advance navigation during the brake.
   changed=motion.finishSubpixelReturn(now,widgetWidth)||changed;
   if(rollingReturn&&fold!=null&&motion.pose().exposed()==0)finishFold(now);
   if(redrawEntry&&motion.style()==DiscMotionStyle.JEWEL_CASE&&motion.phase()==DiscTransition.Phase.OPEN){
    if(openEnd!=0&&rotation.parked()){
     // Confirmation consumes the part of the settle time already spent
     // on the fully drawn page. The live playback sample still starts it.
     reportLid(spinAction,casePackaging,spinId,"OPEN_CONFIRM",(now-openEnd)/1000,OPEN_SETTLE_NS/1000);
    }else{
     stopForLid(now);
     // No endpoint timestamp is available for an unobserved draw.
     // Only the current track's acknowledged final pose may qualify.
     if(motion.pose().equals(drawnEntryPose))
      caseDrawn(0,false,rotationAngle.getValue(),0,now);
    }
   }
   if(motion.style()!=DiscMotionStyle.JEWEL_CASE)advanceCoverHover(now);
   if(changed){
    pose.setValue(motion.pose());
    if(redrawEntry&&entryTiming!=null)entryTiming.updated(now,motion.entryStep());
    if(rollingReturn&&returnTiming!=null)returnTiming.updated(now);
    if(redrawEntry&&!motion.pageEntryAnimating())openingFace=null;
    caseControlsReady.setValue(motion.style()==DiscMotionStyle.JEWEL_CASE&&motion.phase()==DiscTransition.Phase.OPEN);
   }
   // Retry a coalesced opening pose only once while the host clock is
   // absent. No second pose, new timer or additional frame subscription.
   boolean retry=redrawEntry&&!changed&&!previousPoseDrawn&&entryTiming!=null
       &&bridgeableEntry()
       &&frameNanos==0&&entryClockOwner!=null&&entryTiming.needsRetry(now);
   boolean redraw=redrawMotion&&(changed||retry||(visibleRollingReturn&&!previousPoseDrawn));
   if(suppressionApplied&&(redraw||signatureFade.active()||signatureOverlay.returning(now))
       &&CanvasWidget.requestDraw(widgetRoot)&&redrawEntry&&entryTiming!=null){
    entryTiming.drawRequested();
    if(retry)entryTiming.retryRequested();
   }
   if(preparingNativeReturn.getValue()&&retainingReturn.getValue())observeNativeReturn(now);
  }
  boolean bridgeableEntry(){
   return motion.pageEntryAnimating()&&(motion.style()==DiscMotionStyle.JEWEL_CASE||motion.style()==DiscMotionStyle.ROLLING);
  }
  boolean caseClosing(){return motion.closing()&&motion.style()==DiscMotionStyle.JEWEL_CASE;}
  boolean awaitingDiscPaint(){
   return orbitFrameTime==0&&orbitTiming!=null&&orbitTiming.awaitingDiscPaint();
  }
  boolean wantsAnimationClock(){return motion.pageEntryAnimating()||caseClosing()||orbitFrameTime!=0||awaitingDiscPaint();}
  boolean canUseAnimationClock(){
   return running&&!windowHeld&&!entryClockTimedOut&&wantsAnimationClock()&&suppressionApplied&&ready.getValue()
       &&widgetRoot!=null&&widgetRoot.isAttached();
  }
  String animationFrameName(){
   return orbitFrameTime!=0?"ORBIT":caseClosing()?"CASE_RETURN":"ENTRY";
  }
  private String activeCasePolicy(){
   // ENTRY and RETURN open/close the booklet. Pure camera movements and
   // disc flights starting fully open keep the previous bridge policy.
   return "LID_HOST".equals(caseClockPolicy)&&orbitTiming!=null&&!orbitIncludesLid?"RC24":caseClockPolicy;
  }
  private boolean hostOwnsCaseSteps(){
   return motion.style()==DiscMotionStyle.JEWEL_CASE&&!"RC24".equals(activeCasePolicy());
  }
  private void requestCaseFrame(long now){
   Object token=new Object();
   if(hostOwnsCaseSteps()){pendingCaseFrame=token;pendingCaseSince=now;}
   entryFrameRequest.setValue(token);
  }
  private void caseClockLost(Object request,String reason,long silent){
   if(!hostOwnsCaseSteps()||request==null||entryFrameRequest.getValue()!=request)return;
   // Revoke the old ticket before the timer is permitted to advance.
   entryClockTimedOut=true;
   pendingCaseFrame=null;
   entryClockOwner=null;
   entryFrameRequest.setValue(null);
   if(pacing!=null)pacing.clockLoss(reason);
   report("CASE_CLOCK_FALLBACK lidId="+clockId()+" action="+clockAction()
       +" reason="+reason+" silentUs="+Math.max(0,silent/1000)+" policy="+activeCasePolicy());
  }
  // Applies from the request through the last live frame. The timer still
  // observes visibility/playback and can prepare the native cover handoff.
  private boolean caseClockOwnsMotion(long now){
   if(!hostOwnsCaseSteps()||!canUseAnimationClock()||awaitingDiscPaint()){
    pendingCaseFrame=null;
    return false;
   }
   Object ticket=entryFrameRequest.getValue();
   if(ticket==null){
    requestCaseFrame(now);
    ticket=entryFrameRequest.getValue();
   }
   boolean live=entryClockOwner==ticket;
   if(!live&&pendingCaseFrame!=ticket){pendingCaseFrame=ticket;pendingCaseSince=now;}
   long silent=now-(live?lastEntryFrame:pendingCaseSince);
   if(silent>=ENTRY_FRAME_TIMEOUT_NS){
    caseClockLost(ticket,live?"timeout":"startup",silent);
    return false;
   }
   // Preparing the original cover is separate from advancing the lid.
   if(caseClosing()&&nativeReturnAction!=null&&preparingNativeReturn.getValue()
       &&retainingReturn.getValue()&&(fold==null||now-fold.stop>=fold.hold))observeNativeReturn(now);
   return true;
  }
  void advanceFromTimer(long now){
   if(caseClockOwnsMotion(now)){
    if(pacing!=null)pacing.timerHeld();
    return;
   }
   if(awaitingDiscPaint()&&orbitTiming.retryFinal(now)&&canUseAnimationClock()){
    CanvasWidget.requestDraw(widgetRoot);
    if(orbitTiming.tryWake(now,JewelCaseOrbit.MAX_FRAME_STEP_NS))orbitTiming.wake.request(desktopWindow);
   }
   if(orbitFrameTime!=0&&orbitTiming!=null)orbitTiming.timer(now);
   boolean returning=caseClosing();
   if(returning&&returnTiming!=null)returnTiming.timer(now);
   // Keep the frame subscription during short stalls. Rolling shares
   // the one-painted-pose rule with lid travel, including its cover lead.
   boolean opening=bridgeableEntry()&&now-lastEntryFrame<ENTRY_FRAME_TIMEOUT_NS;
   long bridgeAfter=opening?motion.openingBridgeDelay():motion.returnBridgeDelay();
   if(orbitFrameTime!=0)bridgeAfter=orbitTiming!=null?orbitTiming.bridgeDelay():JewelCaseOrbit.MAX_FRAME_STEP_NS;
   if((orbitFrameTime!=0||returning||opening)&&entryClockOwner!=null&&now-lastEntryFrame>=bridgeAfter
       &&canUseAnimationClock()){
    if(pacing!=null)pacing.bridge();
    if(opening&&entryTiming!=null)entryTiming.bridge();
    if(returning&&returnTiming!=null)returnTiming.bridge();
    if(orbitFrameTime!=0&&orbitTiming!=null)orbitTiming.bridge();
    advanceTransitionFrame(now);
    if(orbitFrameTime!=0&&orbitTiming!=null){
     if(orbitTiming.needsRedraw(now)&&!CanvasWidget.requestDraw(widgetRoot))orbitTiming.nodeUnavailable();
     if(orbitTiming.tryWake(now,bridgeAfter))orbitTiming.wake.request(desktopWindow);
    }else if(opening&&motion.pageEntryAnimating()&&entryTiming!=null&&entryTiming.tryWake(now,bridgeAfter)){
     entryTiming.wake.request(desktopWindow);
    }else if(returning&&caseClosing()&&returnTiming!=null&&returnTiming.tryWake(now,bridgeAfter)){
     returnTiming.wake.request(desktopWindow);
    }
    if(!wantsAnimationClock()){
     entryFrameRequest.setValue(null);
     entryClockOwner=null;
    }
    return;
   }
   if(entryClockOwner!=null&&motion.pageEntryAnimating()&&now-lastEntryFrame>=ENTRY_FRAME_TIMEOUT_NS){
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
   if(pacing!=null&&wantsAnimationClock())pacing.timerCall();
   advanceOrbit(now);
   advanceMotion(now);
  }
  Object driveEntryFrames(Object request,Continuation<? super Unit> completion){
   if(hostOwnsCaseSteps()&&completion.getContext().get(androidx.compose.runtime.MonotonicFrameClock.Key)==null){
    caseClockLost(request,"unavailable",0);
    return Unit.INSTANCE;
   }
   LongPredicate step=frameNanos->{
    if(!javax.swing.SwingUtilities.isEventDispatchThread()||entryFrameRequest.getValue()!=request||!canUseAnimationClock())return false;
    pendingCaseFrame=null;
    entryClockOwner=request;
    long now=System.nanoTime();
    if(pacing!=null)pacing.callback(now,frameNanos);
    traceCaseClock();
    lastEntryFrame=now;
    if(awaitingDiscPaint()){
     orbitTiming.finalCallback(now);
     CanvasWidget.requestDraw(widgetRoot);
    }
    if(entryTiming!=null)entryTiming.hostFrame(now,frameNanos);
    if(returnTiming!=null)returnTiming.host(now,frameNanos);
    advanceOrbit(now,frameNanos);
    advanceMotion(now,frameNanos);
    return canUseAnimationClock();
   };
   Runnable finished=()->{
    if(entryClockOwner==request)entryClockOwner=null;
    if(hostOwnsCaseSteps()&&entryFrameRequest.getValue()==request&&!wantsAnimationClock())
     entryFrameRequest.setValue(null);
   };
   Consumer<Throwable> failed=error->{
    if(entryFrameRequest.getValue()!=request)return;
    if(hostOwnsCaseSteps())caseClockLost(request,"error",0);
    else report(animationFrameName()+"_FRAME_CLOCK_FALLBACK "+error.getClass().getSimpleName());
   };
   // Reuse exactly one LaunchedEffect and its cancellation boundary.
   if(hostOwnsCaseSteps()&&"LID_HOST".equals(caseClockPolicy)){
    try{return LidFrameClock.runLidFrames(step,finished,failed,completion);}
    catch(LinkageError unavailable){
     caseClockLost(request,"unavailable",0);
     return Unit.INSTANCE;
    }
   }
   return ComposeEntryFrames.runTimed(completion,step,finished,failed);
  }
  void observeNativeReturn(long now){
   // Prepare the primary page behind the moving lid, while the overlay still owns the pixels.
   boolean caseReturn=motion.style()==DiscMotionStyle.JEWEL_CASE;
   if(nativeReturnAction!=null&&(caseReturn||motion.pose().exposed()<=.15f)){
    Runnable action=nativeReturnAction;
    nativeReturnAction=null;
    action.run();
   }
   // Start native layout immediately, but avoid walking and sorting its
   // image nodes while the full-size lid still hides any slot correction.
   if(caseReturn&&!casePlaceholderReturn&&motion.untilCaseShrink(now)>CoverHandoff.ReturnPosition.CASE_PROBE_LEAD_NS)return;
   var view=viewport.getValue();
   var slot=drawOrigin(view);
   Rect origin=slot==null?null:slot.bounds();
   var captured=capturedOrigin(view);
   Rect searchOrigin=caseReturn?(captured==null?null:captured.bounds()):origin;
   CoverOrigin destination=null;
   // The hidden primary image can already confirm the clicked slot before the host toggles pages.
   if(caseReturn?(nativeLyrics||captured!=null):(nativeLyrics&&origin!=null)){
    if(caseReturn&&!casePlaceholderReturn&&!returnPosition.caseProbeDue(origin,nativeLyrics,motion.finished(),now)){
     returnAdjustment.setValue(returnPosition.adjustment(now));
     return;
    }
    long scanStart=returnTiming==null?0:System.nanoTime();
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
    if(returnTiming!=null)returnTiming.scan(System.nanoTime()-scanStart);
   }
   Rect nativeBounds=destination==null?null:destination.bounds();
   returnSlotSeen|=nativeBounds!=null;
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
    // Keep the host tween at rest through the first native paint. Only a
    // real pointer over the cover may revive the host's remembered Enter.
    if(nativeLyrics&&nativeHoverPaused.getValue())
     hoverResumeSlot=destination!=null?destination:captured;
    String reason=aligned?"MATCH":!nativeLyrics?"PAGE":origin==null?"ORIGIN":
        nativeBounds==null?"NO_SLOT":!returnPosition.stable()?"UNSTABLE":
        drawnReturn==null?"PAINT":!drawnReturn.offset().closeTo(appliedCoverTranslation)?"LAYER":"GEOMETRY";
    if(pacing!=null&&"RETURN".equals(pacing.action))endPacing(aligned?"HANDOFF":"TIMEOUT");
    if(caseReturn)finishProbe(returnId,"RETURN");
    report("COVER_RETURN_HANDOFF aligned="+aligned+" holdMs="+hold/1_000_000L
        +" dx="+adjustment.x()+" dy="+adjustment.y()+" sideDelta="+adjustment.sideDelta()
        +" flow="+flowLight.setting()+" lidId="+returnId+" trial="+caseTrial
        +" reason="+reason+" hoverPaused="+nativeHoverPaused.getValue()+" slotSeen="+returnSlotSeen
        +" sizeRejected="+returnSizeRejected+" locationRejected="+returnLocationRejected+" layoutMatched="+returnLayoutMatched
        +(returnTiming==null?"":returnTiming.summary()));
    primaryReturn=caseReturn&&nativeLyrics&&returnTiming!=null
        ?new EntryTiming.PrimaryReturn(returnId,System.nanoTime()):null;
    returnTiming=null;
    // Keep the final transform and reflection until the native composition
    // actually replaces the Canvas.
    if(nativeLyrics)retainingReturn.setValue(false);
    else clearReturnHandoff();
   }else if(suppressionApplied)CanvasWidget.requestDraw(widgetRoot);
  }
  void clearReturnHandoff(){
   returnTiming=null;
   nativeReturnAction=null;nativeReturnStarted=0;drawnReturn=null;
   returnPosition.reset();returnAdjustment.setValue(CoverHandoff.ReturnAdjustment.ZERO);
   caseReturnAnchor.setValue(null);
   casePlaceholderReturn=false;
   preparingNativeReturn.setValue(false);retainingReturn.setValue(false);
  }
  String lastBoundsError="";
  DiscImage ownedCover,pendingCover;
  OpeningFace openingFace;
  void rememberOpeningFace(RootRenderer.LocalFace face,DiscImage cover,DiscSettings.AlbumKey album,
      DiscSettings.VinylDye dye,VinylPattern.Key pattern){
   if(!motion.pageEntryAnimating()||motion.style()!=DiscMotionStyle.JEWEL_CASE||cover==null||cover!=ownedCover)return;
   if(face!=RootRenderer.LocalFace.GENERATED){openingFace=null;return;}
   if(openingFace==null||openingFace.cover()!=cover||openingFace.dye()!=dye||openingFace.pattern()!=pattern
       ||!Objects.equals(openingFace.album(),album))openingFace=new OpeningFace(cover,album,dye,pattern);
  }
  OpeningFace outgoingOpeningFace(DiscImage cover,boolean outgoing){
   return openingFace!=null&&cover==openingFace.cover()&&(outgoing||cover==pendingCover)
       &&motion.pageEntryAnimating()&&motion.style()==DiscMotionStyle.JEWEL_CASE?openingFace:null;
  }
  boolean holdOpeningCover(Object live){
   var face=outgoingOpeningFace(pendingCover,false);
   if(face==null||observedSong==null||coverAvailability.missing(observedSong))return false;
   // Subscribe the parent draw to the end of the hinge, even with playback paused.
   // An unrelated album can take over earlier as soon as BOTH assets are ready.
   caseControlsReady.getValue();
   if(live==null||!discResolved(observedSong))return true;
   return face.album()!=null&&face.album().equals(observedAlbum.getValue())&&lastCaseDiscAlbum!=null
       &&lastCaseDiscAlbum.equals(currentPlaybackSample().caseAlbum());
  }
  Object ownedSource,lastCaptureFailure;
  String handoffDiagnostic="";
  void releaseCover(DiscImage cover){
   if(cover==null)return;
   var cache=generatedCdRaster;
   if(cdRasterChoice!=null&&cdRasterChoice.cover()==cover){cdRasterChoice=null;useCdRaster=false;}
   if(cache!=null)try{cache.release(cover);}
   catch(RuntimeException|LinkageError error){report("COVER_CACHE_RELEASE_ERROR "+error.getClass().getSimpleName());}
   try{cover.close();}
   catch(RuntimeException|LinkageError error){report("COVER_RELEASE_ERROR "+error.getClass().getSimpleName());}
  }
  void clearCover(){
   openingFace=null;casePressing=null;
   paintedItem=null;
   drawnReturn=null;drawnEntryPose=null;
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
   drawnEntryPose=null;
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
  boolean sameCaseDisc(MediaItem item,JewelCaseBooklet.Key key){
   return key!=null&&lastCaseDiscAlbum!=null&&item!=null&&(key.equals(lastCaseDiscAlbum)
       ||JewelCaseBooklet.sameOpenAlbum(lastCaseDiscAlbum,key,lastCaseDiscId,item.getId(),caseAlbum.getValue()));
  }
  JewelCaseBooklet.Key rotationAlbum(MediaItem item,JewelCaseBooklet.Key key){
   if(item==null||key==null||caseKey==null||caseKey.equals(key))return key;
   return JewelCaseBooklet.sameOpenAlbum(caseKey,key,caseAnchorId,item.getId(),caseAlbum.getValue())?caseKey:key;
  }
  RootRenderer.LocalFace drawCaseDisc(LocalDiscService<DiscImage> service,String coverSong,MediaItem playback,
      LocalDiscService.Draw<DiscImage> draw){
   if(service==null||playback==null)return RootRenderer.LocalFace.PENDING;
   var sample=currentPlaybackSample();
   var key=sample.caseAlbumFor(playback);
   boolean sameAlbum=sameCaseDisc(playback,key);
   // An explicit album change cannot borrow pixels, even under the same directory.
   var previous=sameAlbum||key==null&&lastCaseDiscAlbum==null?lastCaseDisc:null;
   var result=service.drawCaseSource(coverSong,sample.discFor(playback),previous,sameAlbum,draw);
   // With no file stamp, the last face in a known album was generated.
   // Keep painting it from the visible cover until the next lookup settles.
   if(result.pending())return sameAlbum&&lastCaseDisc==null
       ?RootRenderer.LocalFace.GENERATED:RootRenderer.LocalFace.PENDING;
   lastCaseDisc=result.painted();
   if(lastCaseDisc!=null||casePressing!=null&&!casePressing.album().equals(key))casePressing=null;
   if(!result.retained()){lastCaseDiscAlbum=key;lastCaseDiscId=playback.getId();}
   return lastCaseDisc==null?RootRenderer.LocalFace.GENERATED:RootRenderer.LocalFace.CUSTOM;
  }
  Object rotationTrack(String song,JewelCaseBooklet.Key album){
   return motion.style()==DiscMotionStyle.JEWEL_CASE&&album!=null?album:song;
  }
  void prepareHiddenDisc(androidx.compose.ui.graphics.drawscope.DrawScope scope, float exposed, int amount,
      float aspect, boolean trimmed, DiscSettings.Style style, DiscSettings.VinylDye vinylColor,
      DiscSettings.ReelColor reelColor, boolean patterned, java.util.function.Supplier<androidx.compose.ui.graphics.Path> paths,
      java.util.function.Supplier<LocalDiscService.ArtworkStatus> artworkStatus){
   if(exposed!=0||amount<=0||motion.closing()||motion.finished())return;
   var status=artworkStatus.get();
   if(!status.resolved()||status.fileName()!=null)return;
   var tape=reelTapeRaster;
   if(style.reel()&&tape!=null)tape.prepare(DiscSettings.ReelColor.DEFAULT);
   var vinyl=vinylSurfaceRaster;
   // A pressed texture already carries the base dye. A second, fully
   // grooved solid raster is never sampled on a pattern hit.
   if(style.vinyl()&&!patterned&&vinyl!=null)vinyl.prepare(vinylColor);
   if(style==DiscSettings.Style.REEL&&reelRasters!=null)reelRasters.prepare(reelColor);
   // A lookup can finish after the first cover draw. Every hidden pass
   // can prepare the current style and size; the renderer reuses hot caches.
   try{
    if(jewelCase!=null&&motion.style()==DiscMotionStyle.JEWEL_CASE)
     jewelCase.prepareDisc(widgetWidth*.5f,style,vinylColor,reelColor,patterned);
    else RootRenderer.prepareDefaultDisc(scope,amount,aspect,trimmed,style,vinylColor,reelColor,paths,patterned);
   }
   catch(Exception|LinkageError error){report("DISC_PREPARE_ERROR "+error.getClass().getSimpleName());}
  }
  // The primary painter may be replaced just after ENTRY, while the CD
  // remains exposed. Rebuild from the current owned pixels, even if sizes
  // match. Never retain a retired image, switch mid-swing, or wait for IO.
  void maintainCaseCd(GeneratedCdRaster cache,GeneratedCdRaster.Key key,LocalDiscService<DiscImage> service,
      String song,boolean flatIdle){
   if(cache==null||key==null||key.cover()!=ownedCover||fallbackActive||pendingCover!=null
       ||(!caseTrial.full()&&!caseTrial.realDisc())||service==null||song==null
       ||!Objects.equals(song,observedSong))return;
   boolean selected=key.equals(cdRasterChoice);
   if(selected&&useCdRaster)return;
   if(cache.needsPreparation(key,flatIdle)){
    var status=service.artworkStatus(song);
    if(!status.resolved()||status.fileName()!=null)return;
    cache.prepare(key,true,flatIdle);
   }
   // The next normal stationary page draw may consume a late result.
   // During travel the first eligible draw locks the choice until the next action.
   if(flatIdle&&selected&&cache.ready(key))cdRasterChoice=null;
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
  boolean patternedEntry(String song,DiscSettings.AlbumKey album,Object source,boolean requireRaster){
   var cache=patternRaster;
   if(cache==null||source==null||source!=ownedSource||ownedCover==null||pendingCover!=null||fallbackActive
       ||song==null||!song.equals(observedSong)||!Objects.equals(album,observedAlbum.getValue()))return false;
   var settings=displaySettings.getValue();
   var look=settings.appearanceFor(album);
   if(settings.amount()<=0||!look.usePattern()||!generatedFace(localDiscs,song))return false;
   if(!requireRaster)return true;
   // Read only what the draw pass has already selected. This clock callback
   // must not resample the cover, allocate a surface, or wait for a worker.
   int hash=album==null?song.hashCode():album.colorHash();
   var color=resolveVinylColor(look.renderBase(),album,song);
   var key=ownedCover.retainedPattern(hash,color.shade(85),look.fixedPattern(),look.followCover());
   return key!=null&&cache.ready(key,widgetWidth);
  }
  CasePressing continuingPressing(MediaItem item,DiscSettings.Appearance look){
   var last=casePressing;
   if(last==null||item==null||fallbackActive||lastCaseDisc!=null||!last.look().equals(look)
       ||!last.album().equals(lastCaseDiscAlbum))return null;
   // Includes the album directory. Identical tags in unrelated folders must
   // never authorize either a cover or a pattern transfer.
   return sameCaseDisc(item,currentPlaybackSample().caseAlbumFor(item))?last:null;
  }
  boolean currentVinyl(DiscImage cover,LocalDiscService<DiscImage> service,String song,boolean outgoing){
   return !outgoing&&song!=null&&cover!=null&&cover==ownedCover&&generatedFace(service,song);
  }
  VinylPattern.Key patternFor(DiscImage cover,boolean current,String song,
      DiscSettings.AlbumKey album,DiscSettings.VinylDye color,DiscSettings.Appearance look,
      boolean inCase,MediaItem item,boolean outgoing,CasePressing previous){
   // Playback can advance before observe(). The old DiscImage cannot certify
   // the new song or be sampled, even when both tracks have the same sleeve.
   if(song==null||outgoing)return previous==null?null:previous.pattern();
   int hash=album==null?song.hashCode():album.colorHash(),fallback=color.shade(85);
   if(current)
    return cover.pattern(hash,fallback,look.fixedPattern(),look.followCover());
   // A replacement captured just before a second click may never have been
   // drawn. Its own retainedPattern() is empty, even though the LP is visible.
   if(previous!=null)return previous.pattern();
   if(inCase&&lastCaseDisc==null&&lastCaseDiscAlbum!=null&&item!=null
       &&sameCaseDisc(item,currentPlaybackSample().caseAlbumFor(item)))
    return cover.retainedPattern(hash,fallback,look.fixedPattern(),look.followCover());
   return null;
  }
  VinylPattern.Key drawCasePattern(DiscSurfaceRaster<VinylPattern.Key> cache,VinylPattern.Key key,
      androidx.compose.ui.graphics.drawscope.DrawScope target,float radius,float angle,DiscSurfaceRaster.PatternPass pass,
      boolean moving,CasePressing previous,DiscSettings.Appearance look,DiscSettings.VinylDye dye){
   // An incoming cover can change a cover-derived pigment. Keep the old
   // raster eligible until the single cache publishes the new one. A swap
   // between ready() and draw() falls through to the new raster.
   if(previous!=null&&!previous.pattern().equals(key)&&!cache.ready(key,radius*2)
       &&pass.draw(cache,previous.pattern(),target,radius,angle)){
    deferredPattern=null;vinylRasterDrawn=true;
    return drawnPattern=previous.pattern();
   }
   var painted=drawPattern(cache,key,target,radius,angle,pass,moving);
   // Only a successful patterned draw can update this snapshot. No images,
   // host painters or extra textures are retained. Never mark a track ready.
   if(painted!=null&&lastCaseDisc==null&&lastCaseDiscAlbum!=null
       &&(previous==null||!previous.pattern().equals(painted)))
    casePressing=new CasePressing(lastCaseDiscAlbum,look,dye,painted);
   return painted;
  }
  VinylPattern.Key drawPattern(DiscSurfaceRaster<VinylPattern.Key> cache,VinylPattern.Key key,
      androidx.compose.ui.graphics.drawscope.DrawScope target,float radius,float angle,DiscSurfaceRaster.PatternPass pass,
      boolean moving){
   if(key==null||cache==null)return null;
   // A late worker must not swap the face half way through a visible motion.
   if(moving&&key.equals(deferredPattern))return null;
   if(!pass.draw(cache,key,target,radius,angle)){
    deferredPattern=key;
    return null;
   }
   deferredPattern=null;
   vinylRasterDrawn=true;
   return drawnPattern=key;
  }
  boolean drawPreparedVinyl(DiscSurfaceRaster<DiscSettings.VinylDye> cache,DiscSettings.VinylDye color,
      androidx.compose.ui.graphics.drawscope.DrawScope target,float radius,boolean planarTray){
   if(cache==null)return false;
   if(!color.equals(vinylRasterChoice)){
    vinylRasterChoice=color;
    // Use the same surface path when the label first starts to rotate.
    useVinylRaster=cache.ready(color,radius*2);
   }
   if(!useVinylRaster)return false;
   useVinylRaster=planarTray?cache.drawMountedVinyl(color,target,radius):cache.draw(color,target,0,0,radius*2);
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
   if(!validateRestore())return null;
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
   var painted=passPainter.getValue();
   if(!returning&&!motion.pageEntryAnimating()){
    // The independent source observer still checks every 100 ms. Avoid a
    // second hierarchy walk every 16 ms for an unchanged, owned image.
    if((orbitFrameTime==0&&!orbitShown.getValue())||observedSource!=painted)return null;
   }
   // Reuse the stable artwork through the animation; the primary slot still
   // measures live bounds independently before it takes over.
   return (ownedCover!=null&&painted==ownedSource)||(returning&&fallbackActive)?painted:null;
  }
  Object resolvePresentation(Object live){
   // Hold the artwork that carries the fading ink until both have finished their pass.
   if(motion.closing()&&signatureOverlay.returning(System.nanoTime())&&visualCover()!=null)
    return ownedCover!=null?ownedSource:pendingCover;
   // A source change must not dismantle a painted generated record in flight.
   // The previous cover stays a placeholder, never current-track readiness.
   if(holdOpeningCover(live))return pendingCover;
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
    var capture=HostCoverBridge.capture(live,running?coverSnapshots:null,observedSong);
    DiscImage copy=capture.image();
    var previous=ownedCover;var waiting=pendingCover;
    // An equal pose does not mean that this image was already painted.
    // Retire acknowledgements before releasing the preceding image.
    drawnReturn=null;drawnEntryPose=null;
    openingFace=null;loggedVinyl=null;ownedCover=copy;ownedSource=live;pendingCover=null;
    releaseCover(previous);releaseCover(waiting);
    report("COVER_OWNED source="+System.identityHashCode(live)+" elapsedUs="+elapsedMicros(started)
        +" reuse="+capture.reused()+" bytes="+copy.coverBytes()+" hostW="+capture.hostWidth()+" hostH="+capture.hostHeight());
   }catch(Exception|LinkageError error){lastCaptureFailure=live;report("COVER_CAPTURE_ERROR "+error.getClass().getSimpleName());}
   // The host may dispose every outgoing image node when its own transition
   // finishes. Our already displayed pixels belong to this song, not that node.
   // DiscImage is deliberately NOT a host painter: imageReady() stays false
   // for the retained placeholder until capture of a fresh source succeeds.
   return ownedCover!=null?ownedSource:pendingCover!=null?pendingCover:live;
  }
  // Record the identity which actually reached Canvas, never a later media poll.
  // The last OPENING paint can equal OPEN and be coalesced by Compose.
  void paintedOpen(MediaItem item,int amount){
   paintedItem=item;paintedAmount=amount;
   paintedSegment=motion.style()==DiscMotionStyle.JEWEL_CASE?caseFrame.getValue():cueTrack.observedFrame(item.getPath());
   if(restoring!=null){
    if(keepPrimaryCover.getValue()){
     keepPrimaryCover.setValue(false);
     caseControlsReady.setValue(motion.style()==DiscMotionStyle.JEWEL_CASE);
     report("DISC_RESUME state=drawn phase=OPEN stage="+lastSheetStage+" motion="+motion.style());
    }
    if(motion.style()!=DiscMotionStyle.JEWEL_CASE||caseAlbum.getValue()!=null)restoring=null;
   }
  }
  OpenDiscPage rememberOpen(){
   if(!secondary||nativeLyrics||failed||!enabled.getValue()||sheet==null||windowHeld
       ||SheetStateBinding.current().artworkStage(sheet)==SheetStateBinding.ArtworkStage.SETTLED
       ||retainingReturn.getValue()||preparingNativeReturn.getValue()||trackPending.getValue()
       ||motion.phase()!=DiscTransition.Phase.OPEN||pendingCover!=null
       ||orbitShown.getValue()||orbitFrameTime!=0||orbitTravel.getValue()!=0||discOut.getValue())return null;
   // A second collapse before the first redraw may reuse the original
   // confirmation. It cannot manufacture one for an interrupted new entry.
   if(paintedItem==null)return restoring;
   if(paintedAmount<=0||!Objects.equals(paintedItem.getPath(),observedSong))return null;
   boolean boxed=motion.style()==DiscMotionStyle.JEWEL_CASE;
   var album=boxed?caseAlbum.getValue():null;
   var page=boxed?casePage.getValue():0;
   if(boxed&&album==null&&restoring!=null){album=restoring.preview();page=restoring.page();}
   return new OpenDiscPage(paintedItem,paintedSegment,motion.style(),casePackaging,paintedAmount,
       boxed&&caseSheet.getValue()==Sheet.COVER?Sheet.COVER:Sheet.TRACKS,page,album);
  }
  boolean canRestoreOpen(){
   return savedOpen!=null&&!enteringFromPrimary&&coverOrigin==null&&!nativeLyrics&&!failed
       &&savedOpen.matches(currentPlaybackSample(),cueTrack,CuePlaybackTrack.snapshot(),entrySettings());
  }
  // The song may switch between the expansion edge and the first usable
  // Canvas. Until it paints, the open pose is provisional. Never use that
  // pose or the previous booklet to acknowledge the new track.
  boolean validateRestore(){
   if(restoring==null||restoring.matches(currentPlaybackSample(),cueTrack,CuePlaybackTrack.snapshot(),entrySettings()))return true;
   restoring=null;
   if(paintedItem!=null)return true;
   report("DISC_RESUME state=discarded reason=before-draw");
   syncVisibility(false);
   openingFromBar=true;keepPrimaryCover.setValue(true);
   if(presentationVisible())syncVisibility(true);
   return false;
  }
  RestoredPageTravel restoreTravel(SheetStateBinding.ArtworkStage stage){
   if(stage!=SheetStateBinding.ArtworkStage.MOVING||(!restoredOpen&&savedOpen==null)
       ||(!expandingSheet&&lastSheetStage!=SheetStateBinding.ArtworkStage.HIDDEN))return null;
   return SheetStateBinding.current().travel(sheet);
  }
  boolean presentationVisible(){
   if(!secondary||!renderAllowed||!enabled.getValue()||sheet==null)return false;
   var binding=SheetStateBinding.current();
   if(!clickedExpansion.getValue()&&savedOpen==null&&!restoredOpen)return binding.visible(sheet);
   var stage=binding.artworkStage(sheet);
   return presentationVisible(stage,restoreTravel(stage));
  }
  boolean presentationVisible(SheetStateBinding.ArtworkStage stage,RestoredPageTravel travel){
   if(!secondary||!renderAllowed||!enabled.getValue()||sheet==null)return false;
   if(stage==SheetStateBinding.ArtworkStage.SETTLED)return true;
   if(stage!=SheetStateBinding.ArtworkStage.MOVING)return false;
   // If anchors are missing, keep the native transition and the saved pose
   // until the host can place our page. Do not expose the final layout early.
   if(travel!=null&&(restoredOpen||canRestoreOpen()))return true;
   return clickedExpansion.getValue()&&expandingSheet&&coverOrigin!=null&&coverOrigin.viewport().equals(viewport.getValue());
  }
  void clearExpansion(){
   clickedExpansion.setValue(false);entranceClick=0;
  }
  // Do not ask the host shared element to travel to the center behind an
  // already anchored Canvas. Its hidden slot is also our return target.
  boolean useLeadingLayout(boolean primaryCover,boolean show){
   return primaryCover||show&&secondary&&!failed&&(coverOrigin!=null||restoredOpen);
  }
  boolean barCoverVisible(){
   return expandingSheet&&openingFromBar&&secondary&&!nativeLyrics&&!suppressionApplied&&!windowHeld
       &&!failed&&renderAllowed&&keepPrimaryCover.getValue()&&!motion.closing()&&!motion.finished();
  }
  Unit onNativeCoverClick(){
   // An updated host clickable may deliver a release after the Canvas
   // appeared. Only the visible Canvas can close a running presentation.
   if(secondary&&suppressionApplied&&!motion.closing()&&!motion.finished()){
    report("COVER_CLICK action=merged phase=OWNED");
    return Unit.INSTANCE;
   }
   return onCoverClick();
  }
  Unit onBarCoverClick(){
   // A press may begin on the native left slot and end after the sibling
   // Canvas took over. That release cannot be a request to close the Canvas.
   if(enabled.getValue()&&hostToggle!=null&&barCoverVisible())openPrimaryCover("bar-cover");
   return Unit.INSTANCE;
  }
  boolean widgetFits(){
   // A reused Canvas need not receive another position callback after collapse,
   // while content() clears ready during the hidden interval. Re-read the live
   // coordinates so readiness cannot remain false for the entire presentation.
   boolean fits=false;
   if(!failed&&widgetRoot!=null&&widgetRoot.isAttached())try{
    long measured=size(widgetRoot);
    fits=Math.abs((int)(measured>>>32)-widgetWidth)<=3&&Math.abs((int)measured-widgetHeight)<=3;
   }catch(Exception ignored){}
   return fits;
  }
  void refreshReady(){ready.setValue(widgetFits());}
  boolean takeCoverPass(boolean canvasPresent,Object selected){
   // A remembered ready bit can outlive the widget it describes. At each
   // takeover require an attached Canvas at this presentation's size.
   return canvasPresent&&selected!=null&&suppress()
       &&(suppressionApplied?widgetRoot!=null&&widgetRoot.isAttached():widgetFits());
  }
  boolean entryPainted(Object source){
   // A source selected by the parent is not a draw acknowledgement.
   // Wait for the matching Canvas pass, including the initial position.
   return source!=null&&source==lastPainted&&suppressionApplied&&ready.getValue()
       &&pendingCover==null&&pose.getValue().equals(drawnEntryPose);
  }
  void paintedReturn(DrawCover selected,CoverHandoff.ReturnFrame painted){
   // A retained sleeve is useful for continuity but cannot acknowledge
   // the new song's return. An explicit missing-art placeholder is valid.
   boolean current=selected.cover()!=null
       ?selected.cover()==ownedCover&&selected.painter()==ownedSource
       :casePlaceholderReturn&&fallbackActive;
   drawnReturn=current&&!selected.outgoing()&&selected.painter()==passPainter.getValue()?painted:null;
  }
  boolean suppress(){
   discRevision.getValue(); // Resolve completion must redraw even while Canvas is waiting.
   sourceRevision.getValue(); // Native subtree/cached image completion is not always a parent recomposition.
   boolean caseUsesImmediateDisc=motion.style()==DiscMotionStyle.JEWEL_CASE&&displaySettings.getValue().amount()>0;
   return presentationVisible()&&Boolean.TRUE.equals(ready.getValue())&&!failed
       &&(restoring==null||paintedItem!=null||localDiscs==null||discResolved())
       &&(fallbackActive||visualCover()!=null||HostCoverBridge.imageReady(source()))
       &&(caseUsesImmediateDisc||pendingCover!=null||Boolean.TRUE.equals(trackPending.getValue())||discResolved());
  }
  // A case keeps the same physical opening when the active song changes.
  // Retain its bounded timing through a source replacement as well. Neither
  // the trace nor these counters retain song data or old artwork.
  void changeDuringEntry(EntryTiming.End reason){
   if(entryTiming!=null&&motion.style()==DiscMotionStyle.JEWEL_CASE&&motion.pageEntryAnimating()){
    if(reason==EntryTiming.End.SOURCE)entryTiming.sourceChanges++;
    else entryTiming.trackChanges++;
   }else clearEntryTiming(reason);
  }
  void clearEntryTiming(){clearEntryTiming(EntryTiming.End.RESET);}
  void clearEntryTiming(EntryTiming.End reason){
   var previous=entryTiming;
   entryTiming=null;
   if(previous!=null&&previous.trace()!=null)reportTrace(previous,reason);
  }
  void restoreNative(){
   if(hoverResumeSlot==null||!nativeLyrics||!enabled.getValue())resetNativeHover();
   savedOpen=restoring=null;paintedItem=null;restoredOpen=false;
   clearExpansion();
   endPacing("HIDDEN");
   openingFromBar=false;barSlot.setValue(null);
   interruptWarm("RESET");
   firstTicket.setValue(0L);firstSettings=null;firstTail=0;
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
   if(edge==RevealCycle.Edge.HIDDEN&&wasVisible){
    savedOpen=rememberOpen();
    if(savedOpen!=null){
     float angle=paintedSpinAngle!=null?paintedSpinAngle:rotationAngle.getValue();
     rotation.hold(angle,System.nanoTime());rotationAngle.setValue(angle);
     report("DISC_RESUME state=saved motion="+savedOpen.style()+" cue="+(savedOpen.segment()>=0));
    }
   }
   restoring=null;restoredOpen=false;
   endPacing("HIDDEN");
   spinSampled=false;
   interruptWarm("RESET");
   firstTicket.setValue(0L);firstSettings=null;firstTail=0;
   entryFrameRequest.setValue(null);entryClockOwner=null;
   entryClockTimedOut=false;drawnEntryPose=null;
   if(edge==RevealCycle.Edge.HIDDEN){
    // restoreNative resets the secondary cycle before the first primary
    // composition. That initial false sample is not a sheet collapse.
    if(wasVisible){cancelReopen("hidden");clearExpansion();}
    barSlot.setValue(null);
    paintedSpinAngle=null;
    freezeRotation(System.nanoTime());clearCover();clearCase();
    // Keep the click's origin while the host is still settling the initial page.
    if(wasVisible){enteringFromPrimary=false;coverOrigin=null;keepPrimaryCover.setValue(false);}
   }
   // No old pass, pending return or track request may leak into the next presentation.
   motion.reset();trackGate.reset();cueTrack.reset();trackPending.setValue(false);clearReturnHandoff();
   passPainter.setValue(null);suppressionApplied=false;lastPainted=null;
   clearEntryTiming(edge==RevealCycle.Edge.HIDDEN?EntryTiming.End.HIDDEN:EntryTiming.End.RESET);
   coverHandoff=null;
   flatArtwork.reset();
   if(edge==RevealCycle.Edge.SHOWN){
    var signatureService=signatures;
    if(signatureService!=null)signatureService.beginDisplay();
    revealMeasured=slowEntryDrawLogged=spinMeasured=false;previousSpinDraw=0;
    boolean fromPrimary=enteringFromPrimary||coverOrigin!=null;
    restoredOpen=canRestoreOpen();
    if(restoredOpen)restoring=savedOpen;
    else if(savedOpen!=null)report("DISC_RESUME state=discarded reason=changed");
    savedOpen=null;
    enterMotion(fromPrimary);
    if(!restoredOpen)startBookletWarmup();
    if(motion.style()!=DiscMotionStyle.JEWEL_CASE&&displaySettings.getValue().amount()>0)
     flatArtwork.select(CaseFrameRequest.backend(desktopWindow));
    enteringFromPrimary=false;
    if(restoredOpen){
     openingFromBar=false;keepPrimaryCover.setValue(true);
     report("DISC_RESUME state=present follow="+
         (SheetStateBinding.current().artworkStage(sheet)==SheetStateBinding.ArtworkStage.MOVING?"host":"settled"));
     cueTrack.changed(restoring.item().getPath(),CuePlaybackTrack.snapshot());
     if(motion.style()==DiscMotionStyle.JEWEL_CASE){
      caseSheet.setValue(restoring.sheet());casePage.setValue(restoring.page());
      caseCurrent.setValue(restoring.item());caseFrame.setValue(restoring.segment());
     }
    }else{
     long start=System.nanoTime();
     entryTiming=fromPrimary&&motion.style()==DiscMotionStyle.JEWEL_CASE
         ?entryTimings.beginCase(start,casePackaging):entryTimings.begin(start,fromPrimary);
    }
    report("PRESENTATION_READY "+(restoredOpen?"restore-open":"restart cover-first entry")+" from="+(fromPrimary?"primary":"playbackBar")
        +" motion="+motion.style()+" packaging="+casePackaging+" amount="+displaySettings.getValue().amount()
        +" flow="+flowLight.setting()+" lidId="+entryId);
   }
   pose.setValue(motion.pose());HostCoverBridge.invalidate(nativeRoot);
  }
  List<HostCoverBridge.Image> images(){
   var root=nativeRoot;return root!=null&&root.isAttached()?HostCoverBridge.images(root):List.of();
  }
  // A collapsed secondary page can be reopened without a lyrics-page click.
  // Ask the host for its normal leading slot throughout that expansion. Keep
  // its actual geometry, never pixels or a guess based on the window width.
  void sheetCover(SheetStateBinding.ArtworkStage stage){
   var previous=lastSheetStage;lastSheetStage=stage;
   if(stage==SheetStateBinding.ArtworkStage.HIDDEN)resetNativeHover();
   if(stage!=SheetStateBinding.ArtworkStage.MOVING){
    expandingSheet=false;
    clickedExpansion.setValue(false);
    if(stage==SheetStateBinding.ArtworkStage.HIDDEN)entranceClick=0;
   }else if(previous==SheetStateBinding.ArtworkStage.HIDDEN)expandingSheet=true;
   if(!secondary||stage==SheetStateBinding.ArtworkStage.HIDDEN||retainingReturn.getValue()){
    if(openingFromBar)keepPrimaryCover.setValue(false);
    openingFromBar=false;
    if(!secondary||stage==SheetStateBinding.ArtworkStage.HIDDEN)barSlot.setValue(null);
   }else if(!restoredOpen&&stage==SheetStateBinding.ArtworkStage.MOVING&&previous==SheetStateBinding.ArtworkStage.HIDDEN
       &&!enteringFromPrimary&&coverOrigin==null&&!suppressionApplied){
    openingFromBar=true;
    keepPrimaryCover.setValue(true);
   }
  }
  void measureBarSlot(){measureBarSlot(false);}
  void measureBarSlot(boolean returning){
   if(restoredOpen){
    if((!returning&&lastSheetStage!=SheetStateBinding.ArtworkStage.SETTLED)||motion.closing()||motion.finished()
        ||capturedOrigin(viewport.getValue())!=null)return;
   }else if(!openingFromBar||lastSheetStage!=SheetStateBinding.ArtworkStage.SETTLED||suppressionApplied
       ||coverHandoff!=null||capturedOrigin(viewport.getValue())!=null)return;
   var nodes=images();
   var origin=observedSource==null?null:nativeCoverSlot(nodes,null,observedSource,false,true);
   if(origin==null)origin=nativeCoverSlot(nodes,null,null,false,true);
   if(origin!=null)barSlot.setValue(origin);
  }
  // Lyrics can already be visible while the plugin still owns the last
  // return image. Do not equate painting that image with closing the disc.
  boolean bindCoverPage(boolean lyrics,boolean visibleDisc,SheetStateBinding.ArtworkStage stage,
      Function0<Unit> toggle,Composer composer){
   hostToggle=toggle;
   nativeLyrics=lyrics;
   if(stage==SheetStateBinding.ArtworkStage.HIDDEN||!renderAllowed||!enabled.getValue()){
    if(clickedExpansion.getValue()&&!revealCycle.visible()){
     enteringFromPrimary=false;coverOrigin=null;keepPrimaryCover.setValue(false);
    }
    clearExpansion();
   }
   if(reopenAfterReturn&&(!lyrics||stage!=SheetStateBinding.ArtworkStage.SETTLED||!renderAllowed||windowHeld))
    cancelReopen("page-changed");
   if(!lyrics&&!secondary){
    report("COVER_PAGE host=secondary stage="+stage);
    // Re-read the leading slot once before the first Canvas. The artwork
    // can still move between mouse release and the next composition.
    if(enteringFromPrimary&&(coverOrigin==null||clickedExpansion.getValue())){
     var origin=tryCoverOrigin();
     if(origin!=null)coverOrigin=origin;
    }
    keepPrimaryCover.setValue(coverOrigin!=null);
    trackGate.reset();enterMotion(true);pose.setValue(motion.pose());
   }
   // The host can also navigate back before invoking our cover callback.
   if(lyrics&&secondary&&!motion.finished()){
    retainingReturn.setValue(true);
    closeMotion(System.nanoTime(),()->{},visibleDisc);
   }
   boolean visualLyrics=lyrics&&!retainingReturn.getValue();
   if(!lyrics||stage!=SheetStateBinding.ArtworkStage.SETTLED||!renderAllowed)primaryReturn=null;
   if(visualLyrics){
    if(secondary){
     var sample=primaryReturn;
     long start=sample==null?0:System.nanoTime();
     closedCover.release(returnId);
     restoreNative();
     if(sample!=null)sample.restored(start,System.nanoTime());
    }
    enteringFromPrimary=stage==SheetStateBinding.ArtworkStage.SETTLED||clickedExpansion.getValue();
    // Apply the native composition before toggling its state again. A
    // discarded composition cannot navigate, and a second commit is a no-op.
    if(reopenAfterReturn)composer.recordSideEffect(this::commitReopen);
   }
   secondary=!visualLyrics;
   return visualLyrics;
  }
  long coverClickSerial;
  boolean primaryHit(float x,float y){
   boolean primary=nativeLyrics&&!secondary;
   if(!enabled.getValue()||(!primary&&!barCoverVisible())||windowHeld||!renderAllowed||hostToggle==null
       ||sheet==null||lastSheetStage==SheetStateBinding.ArtworkStage.HIDDEN)return false;
   try{
    var stage=SheetStateBinding.current().artworkStage(sheet);
    if(stage==SheetStateBinding.ArtworkStage.HIDDEN)return false;
    // Only a decoded image in the actual leading slot is eligible. Never
    // guess the rectangle from screen size, or include the reflection.
    var slot=nativeCoverSlot(images(),null,observedSource,false,true);
    if(slot==null)return false;
    Rect r=slot.bounds();
    return x>=r.getLeft()&&x<r.getRight()&&y>=r.getTop()&&y<r.getBottom();
   }catch(RuntimeException|LinkageError unavailable){return false;}
  }
  @Override public long primaryPress(float x,float y){
   if(!primaryHit(x,y))return -1;
   report("COVER_CLICK action=press stage="+lastSheetStage);
   return coverClickSerial;
  }
  @Override public void unhandledRelease(long ticket,float x,float y){
   if(ticket<0||ticket!=coverClickSerial||!primaryHit(x,y))return;
   openPrimaryCover("unhandled-release");
  }
  Unit onCoverClick(){
   if(!enabled.getValue()||hostToggle==null)return Unit.INSTANCE;
   if(secondary&&(motion.closing()||motion.finished())){
    if(nativeLyrics&&motion.finished()&&!windowHeld&&presentationVisible()){
     report("COVER_CLICK action="+(reopenAfterReturn?"merged":"queued")+" phase=FINISHED");
     reopenAfterReturn=true;
    }else report("COVER_CLICK action=guard phase="+motion.phase()+" lyrics="+nativeLyrics);
    return Unit.INSTANCE;
   }
   if(barCoverVisible())return onBarCoverClick();
   if(!secondary){
    openPrimaryCover("primary");
   }else if(!suppressionApplied&&(clickedExpansion.getValue()||restoring!=null&&expandingSheet)){
    report("COVER_CLICK action=merged phase=ENTERING");
   }else if(orbitShown.getValue()||orbitTravel.getValue()>0){
    report("COVER_CLICK action=exit-orbit");
    showOrbit(false);
   }else if(!suppressionApplied){
    report("COVER_CLICK action=native-return");
    hostToggle.invoke();
   }else{
    report("COVER_CLICK action=return");
    closeMotion(System.nanoTime(),()->{
     if(!nativeLyrics&&hostToggle!=null)hostToggle.invoke();
    },displaySettings.getValue().amount()>0);
   }
   return Unit.INSTANCE;
  }
  void cancelReopen(String reason){
   if(!reopenAfterReturn)return;
   reopenAfterReturn=false;
   report("COVER_CLICK action=cancel reason="+reason);
  }
  Unit commitReopen(){
   if(!reopenAfterReturn)return Unit.INSTANCE;
   if(!enabled.getValue()||hostToggle==null||secondary||!nativeLyrics||windowHeld||!renderAllowed
       ||sheet==null||!SheetStateBinding.current().visible(sheet)||viewportRoot==null||!viewportRoot.isAttached()){
    cancelReopen("inactive");
   }else openPrimaryCover("handoff");
   return Unit.INSTANCE;
  }
  void openPrimaryCover(String source){
   coverClickSerial++;
   reopenAfterReturn=false;
   boolean resume=barCoverVisible();
   if(secondary&&!resume)return;
   var stage=SheetStateBinding.current().artworkStage(sheet);
   if(stage==SheetStateBinding.ArtworkStage.HIDDEN||windowHeld||!renderAllowed||!enabled.getValue()
       ||hostToggle==null)return;
   if(clickedExpansion.getValue()){
    report("COVER_CLICK action=merged phase=ENTERING");
    return;
   }
   // The restored page already belongs to the disc. Toggling would route
   // this first click BACK to the lyrics despite a visible left cover.
   boolean moving=stage==SheetStateBinding.ArtworkStage.MOVING&&expandingSheet;
   long started=System.nanoTime();
   CoverOrigin origin=tryCoverOrigin();
   boolean immediate=moving&&origin!=null&&!failed;
   if(!resume||immediate){
    enteringFromPrimary=true;
    firstBlockedUntil=started+500_000_000L;
    coverOrigin=origin;
    entranceClick=started;
    if(resume){
     openingFromBar=false;
     barSlot.setValue(null);
     keepPrimaryCover.setValue(true);
    }
    clickedExpansion.setValue(immediate);
   }
   report("COVER_CLICK action="+(resume?"resume":"forward")+" source="+source+" origin="+(origin!=null)
       +" stage="+stage+" early="+immediate);
   if(!resume)hostToggle.invoke();
  }
  CoverOrigin tryCoverOrigin(){
   // A layout node can detach while the host swaps covers. Its position is
   // optional. A failed measurement must never consume the navigation.
   try{return captureCoverOrigin();}
   catch(RuntimeException|LinkageError error){
    report("COVER_ORIGIN unavailable="+error.getClass().getSimpleName());
    return null;
   }
  }
  CoverOrigin captureCoverOrigin(){
   var item=currentPlaybackSample().item();
   String song=item==null?null:item.getPath();
   if(song==null||song.isBlank())return null;
   observe(song,albumKey(item));
   Object current=observedSource;
   if(current!=null)return nativeCoverSlot(images(),null,current,false,true);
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
   if(changed&&hoverResumeSlot!=null)resetNativeHover();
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
   if(coverOrigin!=null&&coverOrigin.viewport().equals(view))return coverOrigin;
   var bar=barSlot.getValue();
   return bar!=null&&bar.viewport().equals(view)?bar:null;
  }
  CoverOrigin nativeCoverSlot(List<HostCoverBridge.Image> images,Rect returnOrigin,Object preferredPainter,boolean caseReturn){
   return nativeCoverSlot(images,returnOrigin,preferredPainter,caseReturn,false);
  }
  CoverOrigin nativeCoverSlot(List<HostCoverBridge.Image> images,Rect returnOrigin,Object preferredPainter,boolean caseReturn,boolean leading){
   var root=viewportRoot;
   if(root==null||!root.isAttached())return null;
   Viewport measured=viewport.getValue();
   boolean returning=!leading&&preparingNativeReturn.getValue();
   var click=returning&&returnOrigin!=null?capturedOrigin(measured):null;
   Rect cover=null;
   long area=0;
   for(var image:images){
    if(preferredPainter!=null&&image.painter()!=preferredPainter
        ||!HostCoverBridge.imageReady(image.painter())||!image.coordinates().isAttached())continue;
    if(image.area()<area)break;
    try{
     Rect bounds=root.localBoundingBoxOf(image.coordinates(),false);
     // A centered image can round half a pixel to the left. Filter before
     // ranking so an outgoing center image cannot hide the leading slot.
     if(leading&&bounds.getLeft()+bounds.getRight()>=measured.width()*.75f)continue;
     if(!CoverHandoff.visibleOrigin(bounds,measured.width(),measured.height()))continue;
     if(caseReturn&&returnOrigin==null&&bounds.getLeft()+bounds.getRight()>=measured.width())continue;
     boolean sameLayout=click!=null&&click.layoutArea()==image.area()&&click.bounds().equals(returnOrigin)
         &&nativeHoverPaused.getValue()&&image.painter()==ownedSource;
     if((caseReturn||sameLayout)&&!CoverHandoff.atLayoutSize(bounds,image.area())){
      if(returning)returnSizeRejected=true;
      continue;
     }
     boolean recovered=false;
     if(returnOrigin!=null&&!CoverHandoff.matchesReturnSlot(returnOrigin,bounds)){
      recovered=sameLayout&&bounds.getLeft()+bounds.getRight()<measured.width()*.75f
          &&CoverHandoff.matchesRestoredLayout(returnOrigin,click.layoutArea(),bounds,image.area());
      if(!recovered){
       if(returning)returnLocationRejected=true;
       continue;
      }
     }
     if(cover==null||image.area()>area||bounds.getTop()<cover.getTop()){
      // At equal sizes the lower node can be the cover reflection.
      cover=bounds;area=image.area();
      if(returning)returnLayoutMatched|=recovered;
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

  boolean deferCaseScan(String song,DiscSettings.AlbumKey album,long now){
   // Only the periodic observer may defer. New tracks and host cover
   // publications must still pass through normal selection immediately.
   // Native slot probes run independently while returning. Do not also
   // enumerate the same hierarchy to rediscover an unchanged owned cover.
   // Keep the original probe schedule, placeholder path and final handoff.
   boolean returning=motion.closing()&&preparingNativeReturn.getValue()&&!casePlaceholderReturn;
   boolean viewing=orbitFrameTime!=0&&motion.phase()==DiscTransition.Phase.OPEN;
   // Entry already holds this exact image until the lid is open. Skip
   // duplicate hierarchy walks under the same bounded guard as the return.
   boolean opening=motion.pageEntryAnimating();
   if(!(returning||viewing||opening)||!secondary||!suppressionApplied||failed||!ready.getValue()
       ||!observedReady||pendingCover!=null||ownedCover==null||observedSource!=ownedSource
       ||ownedSource==null||fallbackActive||motion.style()!=DiscMotionStyle.JEWEL_CASE
       ||song==null||!song.equals(observedSong)||!Objects.equals(album,observedAlbum.getValue())
       ||passPainter.getValue()!=ownedSource||coverAvailability.missing(song)
       ||coverAvailability.availableRevision(song)!=observedCoverRevision)return false;
   Object captured=artwork.getValue();
   if(captured!=null&&captured!=ownedSource)return false;
   if(nextCoverScan==0)nextCoverScan=now+650_000_000L;
   if(now>=nextCoverScan)return false;
   if(returning&&returnTiming!=null)returnTiming.deferred();
   if(opening&&entryTiming!=null)entryTiming.deferred();
   return true;
  }
  boolean observe(String song,DiscSettings.AlbumKey album){
   coverAvailability.observe(song,System.nanoTime());
   observedCoverRevision=coverAvailability.availableRevision(song);
   nextCoverScan=0;
   coverSelection.song(song);
   boolean changed=!Objects.equals(song,observedSong);
   boolean albumChanged=!Objects.equals(album,observedAlbum.getValue());
   if(changed||albumChanged){
    if(!secondary&&hoverResumeSlot!=null)resetNativeHover();
    // Do not release on an old cover's paint acknowledgment. Request
    // another paint even when two tracks share exactly the same cover.
    boolean pending=openEnd!=0;
    cancelOpen();
    if(pending){
     if(motion.entryAnimating())drawnEntryPose=null;
     CanvasWidget.requestDraw(widgetRoot);
    }
   }
   if(albumChanged){
    paintedSpinAngle=null;
    observedAlbum.setValue(album);
   }
   if(changed){
    fallbackActive=false;
    if(motion.style()!=DiscMotionStyle.JEWEL_CASE||song==null||song.isBlank()){
     boolean held=rotation.parked()&&motion.style()==DiscMotionStyle.JEWEL_CASE;
     rotation.reset();rotationAngle.setValue(0f);
     if(held)rotation.parkOnHinge(0,System.nanoTime());
    }
    boolean previouslyObserved=observedSong!=null;
    if(song!=null&&!song.isBlank())awaitCover();else clearCover();
    observedSong=song;failed=false;rejectedSource.setValue(null);artwork.setValue(null);
    // Keep native suppression continuous even when the observer runs before
    // the parent's next draw pass. Clearing this state causes a native-layout flash.
    passPainter.setValue(suppressionApplied&&presentationVisible()?pendingCover:null);lastPainted=null;
    if(previouslyObserved&&presentationVisible()&&motion.phase()!=DiscTransition.Phase.WAITING&&!motion.closing()&&!motion.finished()){
     if(motion.style()==DiscMotionStyle.JEWEL_CASE&&motion.pageEntryAnimating())
      report("CASE_OPEN_SOURCE bp="+Math.round(motion.pose().exposed()*10000)
          +" sameAlbum="+!albumChanged+" retainedFace="+(outgoingOpeningFace(pendingCover,false)!=null));
     changeDuringEntry(EntryTiming.End.SOURCE);
     trackGate.request(song,System.nanoTime());
     motion.trackChanged();trackPending.setValue(motion.phase()==DiscTransition.Phase.TRACK_WAIT);pose.setValue(motion.pose());
    }
    if(secondary)HostCoverBridge.invalidate(nativeRoot);
   }
   Object current=source();boolean available=HostCoverBridge.imageReady(current);
   boolean missing=coverAvailability.missing(song);
   if(changed||current!=observedSource||available!=observedReady||missing!=observedMissing){
    String primaryDiagnostic=primaryWindow==null?"":" windowId="+primaryWindow.id+
        " songChanged="+changed+" albumChanged="+albumChanged+" selectedChanged="+(current!=observedSource);
    observedMissing=missing;
    observedSource=current;observedReady=available;
    report("SOURCE_STATE painter="+(current==null?"none":current.getClass().getName())+" decoded="+available+" failed="+failed
        +" page="+(secondary?"secondary":"primary")+(available?" intrinsicPx="+intrinsicPixels(current):"")+primaryDiagnostic);
    if(secondary)HostCoverBridge.invalidate(nativeRoot);
    return true;
   }
   return albumChanged;
  }
 }
 private static String intrinsicPixels(Object painter){
  try{
   long size=(Long)PainterDrawBinding.INTRINSIC_SIZE.invoke(painter);
   float w=RootRenderer.x(size),h=RootRenderer.y(size);
   if(w>0&&h>0&&Float.isFinite(w)&&Float.isFinite(h))return Math.round(w)+"x"+Math.round(h);
  }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){ /* Optional diagnostic only. */ }
  return "unknown";
 }
 private static <T> MutableState<T> state(T value){return SnapshotStateKt.mutableStateOf(value,SnapshotStateKt.structuralEqualityPolicy());}
 public CdPageProbePlugin(PluginContext context){
  super(context);Path p=Paths.get(context.getPluginPath()).toAbsolutePath().normalize();if(p.getFileName()!=null&&p.getFileName().toString().endsWith(".spmod"))p=p.getParent();
  log=p.resolve("cd-sample.log");
 }
 @Override public synchronized void start(){
  if(discSettings!=null)return;
  pluginRun=Long.toString(System.currentTimeMillis(),36);
  report("HOST_DETECTED plugin="+getPluginContext().getPluginVersion()+" version="+getPluginContext().getSpwVersion()+" channel="+getPluginContext().getSpwChannel()+" os="+System.getProperty("os.name")+" java="+System.getProperty("java.version")
      +" defaults="+DiscSettings.DEFAULT.motionStyle()+"/"+DiscSettings.DEFAULT.packaging()+" pluginRun="+pluginRun);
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
   discSettings.previewTint=this::previewTint;
  }catch(RuntimeException|LinkageError error){
   closeResource("playing-preview",playingPreview);playingPreview=null;
   closeResource("current-playback",currentPlayback);currentPlayback=null;
   report("START_FAILED stage=settings cause="+error.getClass().getSimpleName());
   throw new IllegalStateException("插件设置初始化失败",error);
  }
  report("PREFERENCE_WATCH enabled="+discSettings.watchPreferences());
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
   flowLight=CaseFlowLight.bind(loader);
   stage="cover-binding";
   host=new HostBindings(profile,loader);
   ComposeHostBindings.verify();
   report("HOST_PROFILE "+profile.version()+" coverSource="+(profile.layerPainter()==null?"SHADER":"LAYER_OR_SHADER")
       +" build="+profile.build()+" mode="+(profile.structural()?"STRUCTURAL":"KNOWN")
       +" controller="+profile.critical().getFirst().sha256().substring(0,12)
       +" sheet="+profile.critical().get(1).sha256().substring(0,12));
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
      boolean raw=Boolean.TRUE.equals(rawSource.get());
      if(raw&&!primaryWindows.inPrimary()||!Boolean.TRUE.equals(enabled.getValue()))return;
      Object receiver=call.getThisObject();
      if(profile.coverPainter(receiver)
          &&call.getArgs()[0] instanceof androidx.compose.ui.graphics.drawscope.DrawScope imageScope
          &&primaryWindows.observe(receiver,imageScope,raw))return;
      if(raw)return;
      Frame owner=find(call.getThisObject(),(Long)call.getArgs()[1]);if(owner==null)return;
      // Capture the new native source even when only its cached layer redraws.
      owner.artwork.setValue(call.getThisObject());
      if(owner.passPainter.getValue()==call.getThisObject())call.setResult(null); // Exact observable source for this draw pass.
     }
    }));
   stage="services";
   localDiscs=LocalDiscService.forPlayback(this::currentDiscSource,DiscImage.decoder(),()->discRevision.setValue(discRevision.getValue()+1),this::report);
   localDiscs.setOrder(displaySettings.getValue().lookupOrder());
   localDiscs.start();
   signatures=new CoverSignature(owner->javax.swing.SwingUtilities.invokeLater(()->{
    if(running&&signatures==owner)signatureRevision.setValue(signatureRevision.getValue()+1);
   }));
   renderWarmupPending=true;renderWarmupDone=false;firstOrbitReported=false;entryTimings.restart();pacingOccurrences.clear();
   generatedCdRaster=new GeneratedCdRaster(this::report);
   reelRasters=DiscSurfaceRaster.reel(this::report);
   reelTapeRaster=DiscSurfaceRaster.tape(this::report);
   vinylSurfaceRaster=DiscSurfaceRaster.vinyl(this::report);
   patternRaster=DiscSurfaceRaster.patterns(this::report,owner->javax.swing.SwingUtilities.invokeLater(()->{
    if(running&&patternRaster==owner)patternRevision.setValue(patternRevision.getValue()+1);
   }));
   if(displaySettings.getValue().rotate())prepareRotationBinding();
   enabled.setValue(true);running=true;
   report("CASE_TRIAL mode="+caseTrial+" simulation="+caseTrial.simulateCases()
       +" painter="+caseTrial.painter()+" pluginRun="+pluginRun+" trayClipBypass="+caseTrial.skipTrayClip());
   preloadCaseMaterial();
   // Swing Timer actions execute on Compose Desktop's UI event thread; native
   // layout nodes must not be traversed by the local-image decode worker.
   sourceObserver=new javax.swing.Timer(100,event->observeSources());sourceObserver.start();
   animationClock=new javax.swing.Timer(ACTIVE_FRAME_MS,event->animateFrames());animationClock.setCoalesce(true);animationClock.start();
   report("START "+getPluginContext().getPluginVersion()+" Host Binding; trial="+caseTrial+"; settings=standard; closedCoverTrial="+ClosedCoverPass.BUILD+"; caseClock="+caseClockPolicy+"; shellLight=DRAG_SWING35; shortDrag=3; pacing=1; caseWait=3; coverFix=2; entryTrace=on; casePhases=on; spinAfterOpen=on; openSettleMs="+OPEN_SETTLE_NS/1_000_000+"; stopSettleMs="+STOP_SETTLE_NS/1_000_000+"; pageOpenDraw=on; spineFadeTrial=on; rimTrial=on; casePatternHold=on; caseRestore=on; amberPattern=on; amberGold=3; cloudMist=2; vinylFinish=3; cutDetail=1; edgeStrip=1; faceSwing=1; caseSwing=2; rollingWake=on; firstUse=10; hingeTrace=1; gpuBands=4; jewelWarm="+(caseTrial.simulateCases()?firstUse.secondaryMode():"DISABLED")+"; shareCaseLight="+shareCaseLight+"; rollingBurstMs="+TrackEntryGate.ROLLING_QUIET_NS/1_000_000+"; vinylDepth=1; patternTransparency="+DiscSettings.PATTERN_TRANSPARENCY+"; looseView=fixedFront; dispatchTrace=on; artworkReuse=on; pickupTrace=on; retained pixels are not readiness; entryStart=sourceReady; coverCdRaster=true; vinylSurfaceRaster=true; layeredReel=true; hooks="+handles.size());
  }catch(Exception|LinkageError error){
   boolean incompatible=stage.equals("host-profile")||stage.equals("cover-binding")||stage.equals("painter-binding");
   String reason=stage.equals("host-profile")&&error instanceof IllegalStateException?error.getMessage()
       :incompatible?HostCompatibility.detail(error):error.getClass().getSimpleName();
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
   report("COVER_STATUS_UNAVAILABLE cause="+unavailable.getClass().getSimpleName()+" optional=true");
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
  var window=composer.consume(LocalAwtWindowKt.getLocalAwtWindow()) instanceof java.awt.Frame desktop?desktop:null;
  if(window!=frame.desktopWindow){frame.detachPrimaryWindow();frame.primaryArtwork.reset();}
  frame.desktopWindow=window;
  final DiscSettings.Values display=displaySettings.getValue();
  final int amount=display.amount();final boolean front=display.front();
  var args=call.getArguments();frame.renderAllowed=(Boolean)args.get(3);
  boolean lyrics=(Boolean)args.get(1);
  var sheetStage=SheetStateBinding.current().artworkStage(frame.sheet);
  boolean visualLyrics=frame.bindCoverPage(lyrics,amount>0,sheetStage,(Function0<Unit>)args.get(0),composer);
  Function0<Unit> animatedToggle=frame.coverClick;
  boolean windowHeld=frame.holdWindowPresentation(System.nanoTime());
  var travelWithSheet=frame.restoreTravel(sheetStage);
  boolean active=windowHeld?frame.revealCycle.visible():frame.presentationVisible(sheetStage,travelWithSheet);
  if(!windowHeld){
   frame.syncVisibility(active);
   if(active)resumeAnimationClock();
  }
  Viewport viewport=frame.viewport.getValue();
  if(frame.coverOrigin!=null&&!frame.coverOrigin.viewport().equals(viewport)){
   frame.coverOrigin=null;frame.keepPrimaryCover.setValue(false);
  }
  if(!windowHeld)frame.sheetCover(sheetStage);
  if(active)frame.measureBarSlot();
  boolean primaryCover=visualLyrics||frame.keepPrimaryCover.getValue()||frame.preparingNativeReturn.getValue();
  var primaryStage=primaryCover?sheetStage:SheetStateBinding.ArtworkStage.HIDDEN;
  if(frame.primaryArtwork.prepare(primaryStage,frame.desktopWindow)&&!frame.primaryArtwork.needsModifier())
   report("PRIMARY_ARTWORK api="+frame.primaryArtwork.backend()+" isolated=false stage="+primaryStage);
  boolean watchPrimary=PrimaryWindowWatch.eligible(visualLyrics&&!frame.secondary,primaryStage,frame.primaryArtwork.backend());
  var windowInfo=visualLyrics&&!frame.secondary&&primaryStage==SheetStateBinding.ArtworkStage.SETTLED
      &&frame.primaryArtwork.needsModifier()?composer.consume(CompositionLocalsKt.getLocalWindowInfo()):null;
  frame.primaryWindow=primaryWindows.bind(frame.primaryWindow,watchPrimary?windowInfo:null,
      watchPrimary&&PrimaryWindowWatch.showing(frame.desktopWindow));
  boolean caseLayout=!visualLyrics&&frame.motion.style()==DiscMotionStyle.JEWEL_CASE&&amount>0;
  SelfDrawLayout plan=caseLayout?SelfDrawLayout.fitJewelCase(viewport.width(),viewport.height(),density.getDensity())
      :SelfDrawLayout.fit(viewport.width(),viewport.height(),density.getDensity(),!visualLyrics,
          visualLyrics?DiscExposure.DEFAULT:amount);
  if(caseLayout)frame.casePageSize=JewelCaseRenderer.pageSize(plan.side(),density.getDensity());
  frame.widgetWidth=plan.width();frame.widgetHeight=plan.height();
  final boolean show=active&&plan.usable(density.getDensity());
  if(!show)frame.ready.setValue(false);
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
  boolean barInput=frame.barCoverVisible();
  if((visualLyrics||barInput)&&frame.renderAllowed&&!windowHeld&&sheetStage!=SheetStateBinding.ArtworkStage.HIDDEN)
   box=PrimaryCoverInput.observePrimaryCover(box,frame);
  if(show&&caseLayout&&!windowHeld&&frame.orbitShown.getValue()&&!frame.fixedDisc())
   box=frame.observeViewer(box,SelfDrawLayout.orbitArea(viewport.height(),density.getDensity()),plan.side());
  if(!visualLyrics)box=DrawModifierKt.drawWithContent(box,scope->{
   // Observes both enabled and ready. Turning the new widget on/off refreshes
   // cached native image layers so the fallback never stays blank/duplicated.
   if(frame.windowHeld){scope.drawContent();return Unit.INSTANCE;}
   var timing=frame.entryTiming;
   long handoffStarted=timing==null?0:System.nanoTime();
   Object selected=frame.paintSource();
   frame.passPainter.setValue(frame.takeCoverPass(show,selected)?selected:null);
   boolean suppression=frame.passPainter.getValue()!=null;
   if(caseLayout){
    if(suppression!=frame.suppressionApplied)frame.closedCover.probe(frame.desktopWindow);
    frame.closedCover.owner(suppression,selected);
   }
   if(suppression&&!frame.restoredOpen&&frame.keepPrimaryCover.getValue()&&(frame.openingFromBar||frame.motion.phase()!=DiscTransition.Phase.WAITING)){
    frame.openingFromBar=false;frame.keepPrimaryCover.setValue(false);
   }
   String diagnostic="secondary="+frame.secondary+" allowed="+frame.renderAllowed+" ready="+frame.ready.getValue()+" failed="+frame.failed+" owned="+(frame.ownedCover!=null)+" placeholder="+(frame.pendingCover!=null)+" selected="+(selected!=null)+" phase="+frame.motion.phase()+" custom="+suppression;
   if(!diagnostic.equals(frame.handoffDiagnostic)){frame.handoffDiagnostic=diagnostic;report("DRAW_HANDOFF "+diagnostic);}
   if(suppression!=frame.suppressionApplied)frame.setNativeOwnerHidden(suppression);
   if(timing!=null)timing.handoff(System.nanoTime()-handoffStarted);
   scope.drawContent();frame.warmSample(scope);return Unit.INSTANCE;
  });
  else box=DrawModifierKt.drawWithContent(box,scope->{
   var sample=frame.primaryReturn;
   long start=sample==null?0:System.nanoTime();
   scope.drawContent();
   if(sample!=null&&frame.primaryReturn==sample){
    String line=sample.firstDraw(start,System.nanoTime());
    frame.primaryReturn=null;
    if(line!=null)report(line+" trial="+caseTrial);
   }
   frame.warmSample(scope);return Unit.INSTANCE;
  });
  BoxKt.Box(box,Alignment.Companion.getTopStart(),false,(boxScope,outer,flags)->{
   outer.startReplaceGroup(0x43444e41);
   Modifier nativeModifier=OnGloballyPositionedModifierKt.onGloballyPositioned(Modifier.Companion,coords->{
    frame.nativeRoot=coords;
    frame.primaryArtwork.rearm();
    if(show)frame.measureBarSlot();
    return Unit.INSTANCE;
   });
   // The sibling Canvas owns ALL secondary pixels, including its reflection.
   // Suppress native root content as a whole so cached native reflection layers
   // cannot survive the Painter hook and appear at the old cover position.
   if(!visualLyrics||frame.primaryArtwork.needsModifier())nativeModifier=DrawModifierKt.drawWithContent(nativeModifier,nativeScope->{
    if(!visualLyrics&&frame.passPainter.getValue()!=null){
     if(caseLayout)frame.closedCover.nativeSkipped();
     return Unit.INSTANCE;
    }
    var primary=frame.primaryArtwork;
    if(!enabled.getValue()||!primary.needsModifier()){nativeScope.drawContent();return Unit.INSTANCE;}
    String previousApi=primary.resolveForDraw(frame.desktopWindow);
    boolean first=primary.firstDraw();
    var watch=frame.primaryWindow;
    if(watch==null&&windowInfo!=null&&visualLyrics&&!frame.secondary&&primary.bypassPainter())
     watch=frame.primaryWindow=primaryWindows.bind(null,windowInfo,true);
    if(watch!=null&&!PrimaryWindowWatch.eligible(visualLyrics&&!frame.secondary,primaryStage,primary.backend())){
     frame.detachPrimaryWindow();watch=null;
    }
    boolean isolated=watch==null?primary.draw(nativeScope,rawSource):watch.draw(primary,nativeScope,rawSource);
    if(visualLyrics)frame.closedCover.nativeDrawn();
    if(first)report("PRIMARY_ARTWORK api="+primary.backend()+" isolated="+isolated+" painterBypass="+primary.bypassPainter()+" stage="+primaryStage
        +(previousApi==null?"":" probeFrom="+previousApi));
    return Unit.INSTANCE;
   });
   host.drawOriginal(barInput?frame.barCoverClick:frame.nativeCoverClick,frame.useLeadingLayout(primaryCover,show),
       frame.nativeHoverAllowed((Boolean)args.get(2)),(Boolean)args.get(3),nativeModifier,outer);
   outer.endReplaceGroup();
   outer.startReplaceGroup(0x43444f57);
   if(show){
    RestoredPageTravel.content(frame.restoredOpen,travelWithSheet,boxScope,outer,(pageScope,c,pageFlags)->{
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
     frame.caseViewerSize=caseLayout?orbitScale.home():0;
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
     if(!caseLayout)widget=CanvasWidget.hover(widget,frame::moveCoverPointer,frame::leaveCoverPointer);
     c.startReplaceGroup(0x43445349);
     var sheetIcons=caseLayout?SaltControls.sheetIcons(ImageKt.getImage(Icons.Outlined.INSTANCE),
         ListKt.getList(Icons.Outlined.INSTANCE),CollectionsKt.getCollections(Icons.Outlined.INSTANCE),c,0):null;
     c.endReplaceGroup();
     var print=CoverComposition.rememberHandoffPrint(frame,this::report,c,0);
     CanvasKt.Canvas(widget,scope->{
      // Read before the early return: even an empty cached draw must remain
      // subscribed to the next source publication and recover without layout.
      var viewerTiming=caseLayout?frame.orbitTiming:null;
      long viewerStart=viewerTiming!=null||frame.faceTail.pending()||frame.spinOpenDraw!=0||frame.rampStart!=0||caseLayout&&frame.rotation.parked()?System.nanoTime():0;
      DiscTransition.Pose motion=frame.pose.getValue();
      float orbitTravel=caseLayout?frame.orbitTravel.getValue():0f;
      var spread=caseLayout?frame.spread.getValue():null;
      boolean discVisible=frame.trayVisible(orbitTravel,spread);
      long drawSample=viewerStart!=0?viewerStart:System.nanoTime();
      float playbackAngle=discVisible?frame.playbackAtDraw(drawSample):0f;
      final String drawSong=frame.observedSong;
      MediaItem playback;
      try{playback=discPlayback();}catch(Exception unavailable){playback=cueMedia.visible(null,System.nanoTime());}
      String playbackSong=playback==null?null:playback.getPath();
      DrawCover selected=frame.drawCover(drawSong,playbackSong,motion.exposed());
      if(selected==null){
       if(caseLayout)frame.closedCover.noSelection(frame.suppressionApplied);
       return Unit.INSTANCE;
      }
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
      var returning=frame.returnTiming;
      long started=viewerTiming!=null?viewerStart:firstPaint||firstReveal||measureEntry||measureSpin||timing!=null||returning!=null?System.nanoTime():0;
      long reflectionNanos=0;
      try{
       if(discVisible)discRevision.getValue(); // Includes same-song disc image replacement.
       signatureRevision.getValue();
       LocalDiscService<DiscImage> service=localDiscs;
       var retained=caseLayout?frame.outgoingOpeningFace(selected.cover(),selected.outgoing()):null;
       var album=retained!=null?retained.album():frame.observedAlbum.getValue();
       var appearance=display.appearanceFor(album);
       var style=appearance.style().forMissingCover(frame.fallbackActive);
       var baseColor=resolveVinylColor(appearance.renderBase(),album,drawSong);
       var selectedReelColor=appearance.reelColor();
       var reelColor=style==DiscSettings.Style.REEL&&selectedReelColor==DiscSettings.ReelColor.RANDOM
         ?reelRandom.resolve(album!=null?album:DiscSettings.AlbumKey.of(null,null,null,0,drawSong)):selectedReelColor;
       DiscImage cover=selected.cover();
       var pressing=caseLayout&&discVisible&&cover!=null&&retained==null&&appearance.usePattern()
           ?frame.continuingPressing(playback,appearance):null;
       // Share one lookup snapshot between tint and texture. A worker can
       // otherwise publish a result between two queries in this very draw.
       boolean currentVinyl=retained==null&&discVisible&&amount>0&&style==DiscSettings.Style.COLORED_VINYL
           &&(appearance.usePattern()||appearance.followCover())
           &&frame.currentVinyl(cover,service,drawSong,selected.outgoing());
       var vinylColor=retained!=null?retained.dye()
           :pressing!=null&&!currentVinyl?pressing.dye()
           :discVisible&&amount>0&&style==DiscSettings.Style.COLORED_VINYL
           &&appearance.followCover()&&cover!=null&&drawSong!=null&&drawSong.equals(playbackSong)
           ?cover.solidColor(baseColor,currentVinyl,album==null?drawSong.hashCode():album.colorHash()):baseColor;
       var bounds=cover==null||display.trimCover()==CoverWhiteBorders.Mode.OFF?null:cover.coverBounds(display.trimCover());
       boolean trim=bounds!=null;
       float aspect=cover==null?(caseLayout?RootRenderer.painterAspect(painter):1f):trim?bounds.displayAspect():cover.aspect();
       var framing=!discVisible||cover==null?null:display.framingFor(album,style);
       var framedBounds=framing==null?null:cover.labelBounds(framing.crop());
       float framedAspect=framedBounds==null?aspect:(float)framedBounds.width()/framedBounds.height();
       boolean discHidden=(caseLayout?motion.exposed():selected.exposed())==0;
       // Record only the flat sleeve during transfer. Once the record
       // appears, all moving parts continue through their existing paths.
       boolean printSleeve=amount>0&&discHidden&&discVisible&&spread==null&&orbitTravel==0
           &&cover!=null&&retained==null&&!frame.fallbackActive;
       if(!printSleeve)print.retire();
       var cdCache=generatedCdRaster;
       var cdKey=discVisible&&style==DiscSettings.Style.CD&&cover==frame.ownedCover
           ?GeneratedCdRaster.Key.of(cover,framedBounds==null?bounds:framedBounds,framedAspect,
               caseLayout?JewelCaseRenderer.discDiameter(plan.side()):RootRenderer.discRadius(plan.side(),aspect,trim)*2,framing,
               caseLayout&&caseTrial==CaseTrial.L):null;
       frame.cdRasterDrawn=false;frame.cdRasterAttempted=false;
       if(discVisible&&(discHidden||cdKey==null))frame.cdRasterChoice=null;
       var reelCache=reelRasters;
       var tapeCache=reelTapeRaster;
       var vinylCache=vinylSurfaceRaster;
       var patterns=patternRaster;
       var patternKey=retained!=null?retained.pattern():discVisible&&amount>0&&appearance.usePattern()&&style==DiscSettings.Style.COLORED_VINYL
           &&patterns!=null&&cover!=null
           ?frame.patternFor(cover,currentVinyl,drawSong,album,baseColor,appearance,caseLayout,playback,selected.outgoing(),pressing):null;
       frame.mountCovered=false;
       frame.drawnPattern=null;
       if(patternKey==null||discHidden)frame.deferredPattern=null;
       if(patternKey!=null){
        patternRevision.getValue(); // A late publication must also repaint when rotation is off.
        patterns.prepare(patternKey);
       }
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
        @Override public void coveredMount(){
         frame.mountCovered=true;
         mounted(image->{});
        }
        private RootRenderer.LocalFace mounted(LocalDiscService.Draw<DiscImage> draw){
         if(retained!=null)return RootRenderer.LocalFace.GENERATED;
         var face=frame.drawCaseDisc(service,readyCoverSong,activeItem,draw);
         if(phase==DiscTransition.Phase.OPENING)frame.rememberOpeningFace(face,cover,album,vinylColor,patternKey);
         return face;
        }
        @Override public RootRenderer.LocalFace localFace(androidx.compose.ui.graphics.drawscope.DrawScope target,
            float cx,float cy,float diameter)throws Exception{
         if(!caseLayout)return RootRenderer.Disc.super.localFace(target,cx,cy,diameter);
         boolean flat=phase==DiscTransition.Phase.OPEN&&motion.exposed()==1f&&orbitTravel==0f&&spread==null;
         return mounted(image->image.drawMounted(target,cx,cy,diameter,angle,flat));
        }
        @Override public boolean drawReelFace(androidx.compose.ui.graphics.drawscope.DrawScope target,float cx,float cy,float diameter){
         return frame.drawPreparedReel(reelCache,reelColor,angle,target,cx,cy,diameter);
        }
        @Override public boolean roundedCd(){return cdKey!=null&&cdKey.round();}
        @Override public boolean drawCoverCd(androidx.compose.ui.graphics.drawscope.DrawScope target,float cx,float cy,float diameter){
         frame.cdRasterAttempted=true;
         return cdKey!=null&&frame.drawPreparedCd(cdCache,cdKey,target,cx,cy,diameter);
        }
        @Override public VinylPattern.Key drawVinylPattern(androidx.compose.ui.graphics.drawscope.DrawScope target,float radius,float rotation){
         return paintPattern(target,radius,rotation,false);
        }
        @Override public VinylPattern.Key drawVinylStrip(androidx.compose.ui.graphics.drawscope.DrawScope target,float radius,float rotation){
         return paintPattern(target,radius,rotation,true);
        }
        private VinylPattern.Key paintPattern(androidx.compose.ui.graphics.drawscope.DrawScope target,float radius,float rotation,boolean stripClipped){
         if(patternKey==null)return null;
         boolean moving=(phase==DiscTransition.Phase.OPENING&&motion.exposed()<1)||phase==DiscTransition.Phase.CLOSING
             ||(viewerTiming!=null&&frame.orbitFrameTime!=0);
         if(caseLayout&&retained==null){
          String hinge=viewerTiming!=null&&!frame.fixedDisc()?viewerTiming.action():null;
          var pass=JewelCaseRenderer.patternPass(frame.jewelCase,spread,stripClipped,radius,hinge);
          var result=frame.drawCasePattern(patterns,patternKey,target,radius,rotation,pass,moving,pressing,appearance,vinylColor);
          if(result!=null&&viewerTiming!=null&&spread!=null){
           if(stripClipped)viewerTiming.paintedEdge(result.shape().name(),pass==DiscSurfaceRaster.PatternPass.STRIP);
           else if("OPEN".equals(hinge)||"CLOSE".equals(hinge))
            viewerTiming.paintedFace(result.shape().name(),pass);
          }
          return result;
         }
         var pass=caseLayout&&spread==null?DiscSurfaceRaster.PatternPass.PLANAR:DiscSurfaceRaster.PatternPass.FULL;
         return frame.drawPattern(patterns,patternKey,target,radius,rotation,pass,moving);
        }
        @Override public boolean drawVinylSurface(androidx.compose.ui.graphics.drawscope.DrawScope target,float radius){
         // The hinged lid moves independently of the flat tray. A projected
         // spread or a disc in flight still needs the unrestricted draw.
         return frame.drawPreparedVinyl(vinylCache,vinylColor,target,radius,caseLayout&&spread==null);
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
          report("COVER_HANDOFF moving=true dx="+translation.x()+" dy="+translation.y()+" startScale="+handoff.scale()
              +" origin="+(origin==frame.barSlot.getValue()?"barSlot":"primary")
              +" layerAligned="+translation.closeTo(frame.appliedCoverTranslation)
              +" stage="+frame.lastSheetStage+" leading="+frame.useLeadingLayout(primaryCover,show));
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
        boolean hoverReady=!caseLayout&&frame.hoverReady();
        boolean hasRear=caseLayout&&frame.hasRearArtwork(playback);
        var sheet=caseLayout?frame.visibleSheet(hasRear):Sheet.COVER;
        boolean showCover=sheet==Sheet.COVER;
        boolean showRear=(discVisible||spread!=null)&&sheet==Sheet.REAR;
        frame.coverLayer.nativeScale=handoff==null?DiscTransition.COVER_START_SCALE:handoff.scale();
        frame.coverLayer.tilt=!caseLayout&&(hoverReady||phase==DiscTransition.Phase.CLOSING)
            ?frame.coverTilt.getValue():CoverHover.Tilt.FLAT;
        if(hoverReady){
         float width=RootRenderer.fittedWidth(plan.side(),aspect),height=RootRenderer.fittedHeight(plan.side(),aspect);
         frame.coverHover.bounds(offset+(plan.side()-width)*.5f,(plan.side()-height)*.5f,width,height);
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
        boolean showingSignature=(showCover||orbitTravel>0)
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
        // Only a fully closed sleeve outside the viewer participates. The
        // moving lid and viewer keep the RC38 source and compositing path.
        boolean closedPage=ClosedCoverPass.eligible(caseLayout,inspect,spread!=null,discVisible,orbitTravel,motion.exposed());
        if(closedPage)frame.closedCover.probe(frame.desktopWindow);
        final ClosedCoverPass pass=closedPage&&frame.closedCover.active()?frame.closedCover:null;
        if(pass!=null){
         pass.owner(frame.suppressionApplied,painter);
         pass.begin(cover==null);
        }
        RootRenderer.Source source=cover==null?null:new RootRenderer.Source(){
         @Override public boolean opaqueCover(){return cover.opaqueCover();}
         public void draw(androidx.compose.ui.graphics.drawscope.DrawScope target,float w,float h)throws Exception{
          if(printSleeve){
           if(pass!=null){pass.paint(print,target,cover,bounds,w,h,dest->drawInk(dest,w,h));return;}
           if(print.paint(target,cover,bounds,Math.round(w),Math.round(h),dest->drawInk(dest,w,h)))return;
          }
          drawInk(target,w,h);
         }
         private void drawInk(androidx.compose.ui.graphics.drawscope.DrawScope target,float w,float h)throws Exception{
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
        if(caseLayout&&frame.jewelCase==null)frame.jewelCase=takeCaseRenderer(frame.casePackaging,frame.desktopWindow);
        if(discVisible&&service!=null&&drawSong!=null&&Objects.equals(drawSong,playbackSong)){
         if(exposed==0&&amount>0&&!frame.motion.closing()&&!frame.motion.finished()){
          var status=service.artworkStatus(drawSong);
          if(cdCache!=null&&cdKey!=null&&status.resolved()&&status.fileName()==null)
           cdCache.prepare(cdKey,false,!frame.motion.entryAnimating()&&spread==null&&orbitTravel==0f&&viewerTiming==null);
          frame.prepareHiddenDisc(scope,exposed,amount,aspect,trim,style,vinylColor,reelColor,appearance.usePattern(),
              ComposeHostBindings::path,()->status);
         }else if(phase==DiscTransition.Phase.OPEN&&exposed>0&&amount>0&&retained==null&&!selected.outgoing()
             &&(caseLayout||cdKey!=null&&cdCache!=null&&!frame.useCdRaster&&cdCache.recovering(cdKey))){
          // Ordinary and rolling CDs normally choose once at reveal. Only
          // revisit a failed request after their travel has finished.
          frame.maintainCaseCd(cdCache,cdKey,service,drawSong,
              exposed==1f&&spread==null&&orbitTravel==0f&&viewerTiming==null&&!frame.orbitShown.getValue());
         }
        }
        if(caseLayout){
         // Follow the exact cover used in this pass, including a retained
         // handoff. Never use the custom disc, rear scan or playback queue.
         frame.jewelCase.setSpineCover(frame.fallbackActive?null:cover);
         frame.jewelCase.hoveredTrack=frame.hoveredTrack.getValue();
         var booklet=frame.caseAlbum.getValue();
         var current=frame.caseCurrent.getValue();
         // A read-only preview fills the first open paint, never the queue,
         // input handlers or track selection. Only the fresh load enables those.
         if(booklet==null&&frame.restoring!=null&&!selected.outgoing()
             &&frame.restoring.sameTrack(playback,frame.cueTrack,CuePlaybackTrack.snapshot()))
          booklet=frame.restoring.preview();
         var scan=frame.scanView.getValue();
         if(scan!=null&&!frame.motion.closing()&&!frame.motion.finished()&&playback!=frame.caseRearSample
             &&!frame.sameScans(RearScope.of(playback)))scan=null;
         var artwork=source==null?RootRenderer.painterSource(painter,()->rawSource.set(true),()->rawSource.remove(),frame.fallbackActive):source;
         float viewerCenterY=orbitArea.centerY()-plan.top();
         boolean dragging=inspect&&frame.dragLight.getValue()&&orbitTravel==1f&&frame.orbitFrameTime==0
             &&!frame.fixedDisc()&&!frame.windowHeld;
         if(dragging)frame.litDragDraws++;
         if(spread!=null){
          var parked=frame.parkedCase.getValue();
          float size=orbitScale.at((parked==null?frame.orbitPose.getValue():parked.pose()).zoom());
          var flight=frame.discFlight.getValue();
          // When the trajectory is committed, use the end of the open
          // swing or regular alignment to prepare the empty stationary case.
          boolean preflight=flight==null&&frame.discOut.getValue()&&frame.orbitShown.getValue()
              &&frame.orbitOpen.getValue()&&!frame.zooming()&&frame.orbitFrameTime!=0
              &&(parked!=null&&frame.discTravel.getValue()>=.06f
                  ||frame.pickupOrigin!=null&&frame.orbitLift.getValue()>=.78f);
          var stamp=(flight!=null||preflight)&&style!=DiscSettings.Style.CD&&service!=null&&drawSong!=null
              ?service.artworkStatus(drawSong):null;
          boolean custom=stamp!=null&&stamp.resolved()?stamp.fileName()!=null:frame.lastCaseDisc!=null;
          frame.jewelCase.drawSpread(scope,artwork,disc,frame.coverLayer,plan,aspect,
              coverRadius,spread,size,orbitArea,flight,custom,angle,style,vinylColor,reelColor,booklet,current,
              frame.caseFrame.getValue(),showCover,hasRear,showRear,
              casePage(frame,booklet),frame.casePageSize,scan,preflight,dragging);
         }else if(discVisible){
          var closingForOrbit=orbitTravel>0
              ?JewelCaseOrbit.Closing.at(orbitTravel,plan.side(),orbitScale.at(frame.latchZoom.getValue()),viewerCenterY):null;
          float lid=closingForOrbit==null?exposed:exposed*closingForOrbit.progress();
          frame.jewelCase.draw(scope,artwork,disc,frame.coverLayer,plan.side(),aspect,coverRadius,lid,angle,
              style,vinylColor,reelColor,booklet,current,frame.caseFrame.getValue(),showCover,
              lid>.5f?frame.sheetControls(hasRear,display.trimCover()):JewelCaseRenderer.SheetControls.BOOKLET,
              hasRear,showRear,
              casePage(frame,booklet),frame.casePageSize,closingForOrbit,sheetIcons,scan,
              timing==null||closingForOrbit!=null?null:timing.trace(),
              viewerTiming!=null&&viewerTiming.entering()?viewerTiming.phases:null,pass);
          if(!inspect&&orbitTravel==0f&&lid>0f&&lid<.14f)frame.closedCover.hinge(closing,frame.returnId);
          String slow=frame.jewelCase.drawTiming.take();
          if(slow!=null)report(slow);
         }else{
          var view=JewelCaseOrbit.viewAt(orbitTravel,frame.orbitPose.getValue(),frame.latchZoom.getValue());
          frame.jewelCase.drawOrbit(scope,artwork,plan.width(),plan.side(),aspect,view,orbitScale.at(view.zoom()),
              viewerCenterY,JewelCaseBooklet.spineTitle(booklet,current),hasRear,dragging);
         }
         if(inspect&&frame.pendingMotionNs!=0&&!frame.fixedDisc())frame.dragPainted();
        }else{
         var main=frame.flatArtwork;
         boolean probe=amount>0&&main.needsProbe(firstReveal);
         if(probe)main.select(CaseFrameRequest.backend(frame.desktopWindow));
         boolean isolated=main.begin(canvas,motionStyle,amount,plan,frame.coverLayer.tilt!=CoverHover.Tilt.FLAT);
         try{
          if(cover!=null)RootRenderer.paint(scope,aspect,source,disc,ComposeHostBindings::path,exposed,amount,front,frame.frontDiscLayer,angle,style,vinylColor,trim,reelColor,frame.coverLayer,coverRadius);
          else RootRenderer.draw(scope,painter,()->rawSource.set(true),()->rawSource.remove(),disc,exposed,amount,front,frame.frontDiscLayer,angle,frame.fallbackActive,style,vinylColor,reelColor,frame.coverLayer,coverRadius);
         }finally{if(isolated)canvas.restore();}
         if(amount>0&&(firstPaint||probe))
          report("FLAT_ARTWORK api="+main.backend()+" isolated="+isolated+" motion="+motionStyle+" phase="+phase+" style="+style);
        }
        float gap=4*density.getDensity();
        float reflectedHeight=Math.max(0,plan.height()-plan.side()-gap);
        // Keep the original flat endpoint (including the host reflection) for handoff.
        boolean mirrorClosedCover=caseLayout&&discVisible&&exposed<.14f&&(caseTrial.full()||exposed==0f);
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
          // Only the centered cover is reflected here. Bound the temporary
          // layer to that cover plus an AA guard, keeping tilted views intact.
          float inset=mirrorClosedCover&&frame.coverLayer.tilt==CoverHover.Tilt.FLAT?Math.max(0,plan.side()*.5f-3):0;
          frame.reflection.draw(scope,caseLayout||reflected!=0?plan.width():plan.side(),band,clipBottom,inset,()->{
           if(mirrorClosedCover){
            var artwork=source==null?RootRenderer.painterSource(painter,()->rawSource.set(true),()->rawSource.remove(),frame.fallbackActive):source;
            canvas.save();
            try{
             canvas.translate(plan.side()*.5f,0);
             RootRenderer.paintCaseCover(scope,artwork,ComposeHostBindings::path,plan.side(),aspect,frame.coverLayer,coverRadius);
             if(pass!=null)pass.mirrored();
            }finally{canvas.restore();}
           }else if(cover!=null)RootRenderer.paint(scope,aspect,source,disc,ComposeHostBindings::path,reflected,amount,front,frame.frontDiscLayer,angle,style,vinylColor,trim,reelColor,frame.coverLayer,coverRadius);
           else RootRenderer.draw(scope,painter,()->rawSource.set(true),()->rawSource.remove(),disc,reflected,amount,front,frame.frontDiscLayer,angle,frame.fallbackActive,style,vinylColor,reelColor,frame.coverLayer,coverRadius);
          });
         }catch(Exception error){report("REFLECTION_ERROR "+error.getClass().getSimpleName());}
         finally{if(reflectionStarted!=0)reflectionNanos=System.nanoTime()-reflectionStarted;}
        }
        if(pass!=null)pass.finish(phase,frame.returnId,painter,cover,
            cover==null?(frame.fallbackActive?"PLACEHOLDER":"PAINTER"):cover==frame.ownedCover?"OWNED":"PENDING",
            selected.outgoing(),frame.suppressionApplied,frame.nativeLyrics,returningCover&&shrink==1f);
        if(returningCover&&shrink==1f&&exposed==0f)
         frame.paintedReturn(selected,CoverHandoff.ReturnFrame.painted(plan,scale,alignment,CoverHandoff.translationAt(translation,alignment,shrink)));
       }finally{canvas.restore();}
       boolean discDrawn=frame.recordDiscPose(discVisible&&selected.exposed()>0,playbackAngle);
       if(discDrawn&&motion.exposed()==1f&&motion.centered()==0f&&amount>0&&playback!=null
           &&(phase==DiscTransition.Phase.OPEN||phase==DiscTransition.Phase.OPENING)
           &&orbitTravel==0f&&!inspect&&spread==null&&!selected.outgoing()&&frame.pendingCover==null)
        frame.paintedOpen(playback,amount);
       if(caseLayout&&frame.pacing!=null&&frame.jewelCase!=null){
        frame.pacing.casePass(frame.jewelCase.blockDrawn(),spread==null&&discVisible&&orbitTravel==0f&&motion.exposed()==0f,frame.jewelCase.trialFlags());
        frame.pacing.cdRaster(frame.cdRasterAttempted,frame.cdRasterDrawn);
       }
       frame.paintedPacing(drawSample,phase,viewerTiming!=null);
       if(frame.faceTail.pending()){
        long gap=frame.faceTail.take(frame.orbitId,viewerStart,caseLayout&&inspect&&frame.fullViewer()
            &&!frame.windowHeld&&!frame.fixedDisc()&&patternKey!=null);
        if(gap>=0)reportFaceFollow(frame.orbitId,gap);
       }
       if(caseLayout&&motion.exposed()==1f&&motion.centered()==0f
           &&(phase==DiscTransition.Phase.OPENING||frame.rotation.parked()||frame.spinOpenDraw!=0||frame.rampStart!=0))
        frame.caseDrawn(orbitTravel,display.rotate()&&discDrawn&&amount>0,playbackAngle,
            viewerStart!=0?viewerStart:started,System.nanoTime());
       if(caseLayout&&frame.jewelCase!=null){
        if(viewerTiming!=null)frame.observePaint(frame.orbitId,viewerTiming.action(),started,frame.orbitFrameTime==0);
        else if(returning!=null)frame.observePaint(frame.returnId,"RETURN",started,false);
        else if(timing!=null)frame.observePaint(frame.entryId,"ENTRY",started,phase==DiscTransition.Phase.OPEN);
        if(timing!=null)timing.swing.record(frame.jewelCase.swingPath());
        if(returning!=null)returning.swing.record(frame.jewelCase.swingPath());
       }
       if(caseLayout&&frame.jewelCase!=null&&frame.jewelCase.rimDrawn()){
        if(viewerTiming!=null)viewerTiming.rimDraws++;
        if(returning!=null)returning.rimDraws++;
        if(timing!=null)timing.rimDraws++;
       }
       if(viewerTiming!=null){
        String stage=spread!=null?(frame.parkedCase.getValue()!=null?"DISC":"HINGE")
            :orbitTravel<JewelCaseOrbit.LATCH_POINT?"LID":"TURN";
        if(patternKey!=null)viewerTiming.visiblePattern(patternKey.shape().name());
        if(frame.jewelCase!=null){
         if(spread!=null)viewerTiming.tray(frame.jewelCase.trayPass());
         frame.jewelCase.tracePath(viewerTiming.phases);
        }
        viewerTiming.spin(started,playbackAngle,display.rotate()&&discDrawn&&amount>0);
        if(viewerTiming.enterLid!=null)
         viewerTiming.enterLid.travel(started,System.nanoTime()-started,viewerTiming.callbackGap(),orbitTravel);
        if(viewerTiming.early!=null&&spread!=null&&frame.jewelCase!=null&&"HINGE".equals(stage)){
         var r=frame.jewelCase;
         long paintNanos=System.nanoTime()-started;
         viewerTiming.early.paint(started,paintNanos,viewerTiming.callbackGap(),spread,
             r.rimDrawn(),(r.swingPath()&CasePhaseTrace.SHADOW_CUT)!=0,r.stripPixels(),
             frame.cdRasterAttempted,frame.cdRasterDrawn);
         if(viewerTiming.hingeTrace!=null)
          viewerTiming.hingeTrace.paint(started,paintNanos,viewerTiming.callbackGap(),spread,r.hingeSize(),
              r.hingePath(),r.rimDrawn(),r.swingPath(),r.trayPass(),frame.cdRasterAttempted,frame.cdRasterDrawn);
        }
        if(viewerTiming.discAction()){
         float position=frame.discTravel.getValue();
         boolean parked=frame.parkedCase.getValue()!=null;
         if(parked){
          var flight=frame.discFlight.getValue();
          stage=flight==null?"ALIGN":flight.move()==0?"LIFT":flight.caseAlpha()==0?"FREE":"MOVE";
         }else if(!frame.discOut.getValue())stage="SEATED";
         boolean cached=parked&&spread!=null&&frame.jewelCase!=null&&frame.jewelCase.transferDrawn();
         if(parked&&spread!=null&&frame.jewelCase!=null&&("LIFT".equals(stage)||"MOVE".equals(stage)))
          viewerTiming.backdrop(frame.jewelCase.transferState(),frame.jewelCase.preparedEarly());
         viewerTiming.paint(started,System.nanoTime()-started,stage,orbitTravel,frame.orbitLift.getValue(),position,cached);
        }else viewerTiming.paint(started,System.nanoTime()-started,stage,orbitTravel,frame.orbitLift.getValue());
        // Keep the worker hand-off outside the timed Canvas operation.
        if(frame.gpuAction!=null){
         if(viewerTiming.entering())frame.gpuAction.travel(orbitTravel,started);
         else if(spread!=null&&"HINGE".equals(stage))frame.gpuAction.hinge(spread.lift(),started);
        }
        if(viewerTiming.restoredFace())frame.faceTail.arm(frame.orbitId,started);
        if(frame.orbitFrameTime==0){
         if((viewerTiming.entering()||"CLOSE".equals(viewerTiming.action()))&&orbitTravel==1f&&spread==null)
          frame.dwell.painted(viewerTiming.action(),System.nanoTime());
         frame.finishGpu(false);
         frame.orbitTiming=null;
         reportOrbit(viewerTiming,frame.casePackaging,frame.orbitId,!firstOrbitReported,false);
         if(viewerTiming.entering())firstOrbitReported=true;
        }
       }
       if(caseLayout||selected.exposed()==motion.exposed())frame.drawnEntryPose=motion;
       if(returning!=null)returning.paint(started,System.nanoTime()-started,motion);
       if(timing!=null&&timing==frame.entryTiming){
        // A pending loose cover may still mask the record while the
        // logical pose has started moving. Time the exposed draw itself.
        float paintedExposure=caseLayout?motion.exposed():(discVisible&&amount>0?selected.exposed():0);
        timing.paint(phase,started,System.nanoTime()-started,reflectionNanos,paintedExposure,frame.vinylRasterDrawn,
            caseLayout&&phase==DiscTransition.Phase.OPENING&&frame.jewelCase!=null?frame.jewelCase.paperFace():null);
        if(phase==DiscTransition.Phase.OPEN){
         // Detach the sample before handing it to the diagnostics thread.
         frame.entryTiming=null;
         if(timing.trace()!=null){
          if(entryTimings.finish(timing))reportTrace(timing,EntryTiming.End.OPEN);
         }else{
          String summary=entryTimings.complete(timing);
          if(summary!=null)report(caseLayout&&frame.jewelCase!=null?
              summary+" casePagePrep="+frame.jewelCase.openingStatus():summary);
         }
        }
       }
       if(measureSpin){
        if(phase==DiscTransition.Phase.OPEN&&playbackAngle!=0&&selected.exposed()>0){
         frame.spinMeasured=true;
         long gap=frame.previousSpinDraw==0?0:(started-frame.previousSpinDraw)/1_000;
         report("ROTATION_FIRST_DRAW style="+style+" gapUs="+gap+" elapsedUs="+elapsedMicros(started)
             +" reflectionUs="+reflectionNanos/1_000+" reelRaster="+frame.rasterDrawn+" tapeRaster="+frame.tapeRasterDrawn+" cdRaster="+frame.cdRasterDrawn+" vinylRaster="+frame.vinylRasterDrawn
             +" pattern="+(frame.drawnPattern!=null?frame.drawnPattern:patternKey!=null?"PENDING":"OFF"));
        }
        frame.previousSpinDraw=started;
       }
       if(firstPaint){
        frame.lastPainted=painter;
        long drawMicros=elapsedMicros(started);
        report("SELF_DRAW prepared="+renderWarmupDone+" source="+painter.getClass().getName()
            +" widgetPx="+plan.width()+"x"+plan.height()+" coverSidePx="+plan.side()+" secondary="+plan.secondary()
            +" elapsedUs="+drawMicros+" canvasLayer="+CanvasWidget.hasDrawingLayer(frame.widgetRoot)
            +(frame.entranceClick==0?"":" clickToDrawUs="+elapsedMicros(frame.entranceClick)));
        frame.entranceClick=0;
       }
       // Do not switch the native artwork to its centered layout merely
       // because the parent selected a source. Require the first matching draw.
       if(phase==DiscTransition.Phase.WAITING&&frame.keepPrimaryCover.getValue()&&frame.entryPainted(painter))
        frame.keepPrimaryCover.setValue(false);
       // Once for the current capture/selection, never for retained art
       // or a custom face. A swatch preheat does not prove a fallback.
       if(style!=DiscSettings.Style.COLORED_VINYL)frame.loggedVinyl=null;
       else if(discVisible&&amount>0&&frame.loggedVinyl!=appearance&&retained==null&&cover!=null
           &&cover==frame.ownedCover&&drawSong!=null&&drawSong.equals(playbackSong)
           &&(appearance.usePattern()?currentVinyl&&patternKey!=null:generatedFace(service,drawSong))){
        frame.loggedVinyl=appearance;
        report(cover.colorTrace(appearance,album!=null&&display.albumStyles().containsKey(album),vinylColor,patternKey));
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
            +" style="+style+" artwork="+artworkKind+" reelRaster="+frame.rasterDrawn+" tapeRaster="+frame.tapeRasterDrawn+" cdRaster="+frame.cdRasterDrawn+" vinylRaster="+frame.vinylRasterDrawn
             +" pattern="+(frame.drawnPattern!=null?frame.drawnPattern:patternKey!=null?"PENDING":"OFF"));
       }
      }catch(Throwable error){frame.clearEntryTiming(EntryTiming.End.ERROR);frame.clearCover();frame.passPainter.setValue(null);frame.rejectedSource.setValue(painter);HostCoverBridge.invalidate(frame.nativeRoot);report("SELF_DRAW_SOURCE_ERROR native fallback until a fresh source: "+error.getClass().getSimpleName()
          +" motion="+motionStyle+" packaging="+frame.casePackaging+" phase="+phase+" caseLayout="+caseLayout);}
      return Unit.INSTANCE;
     },c,0);
     c.startReplaceGroup(0x43444f49);
     if(inspect&&!frame.fixedDisc()){
      // Only the picture extends behind the controls. Stop drag and wheel
      // input above the toolbar, even when a corner is visible below it.
      var input=CanvasWidget.position(0,orbitArea.top(),viewport.width(),orbitArea.height(),density.getDensity());
      SpacerKt.Spacer(input.then(frame.gestureModifier(plan.side())),c,0);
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
     var hoverRequest=caseLayout?null:frame.hoverFrameRequest.getValue();
     if(hoverRequest!=null)
      EffectsKt.LaunchedEffect(hoverRequest,(scope,completion)->frame.driveHoverFrames(hoverRequest,completion),c,0);
     c.endReplaceGroup();
    }catch(Exception error){frame.failed=true;frame.ready.setValue(false);report("WIDGET_ERROR "+error.getClass().getSimpleName());}
    return Unit.INSTANCE;
    });
   }
   outer.endReplaceGroup();return Unit.INSTANCE;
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
  if(frame.gestureModifier(plan.side())!=Modifier.Companion)orbitControls(c,frame,plan,orbitArea,density,inspect);
  // The C preview has no visible booklet rows. Never activate a hidden track.
  if(caseTrial.blocks()||caseTrial==CaseTrial.D||inspect||frame.orbitAwayFromCase.getValue())return;
  var album=frame.caseAlbum.getValue();
  var current=frame.caseCurrent.getValue();
  int page=casePage(frame,album);
  boolean hasRear=frame.hasRearArtwork(current);
  var sheet=frame.visibleSheet(hasRear);
  var scan=frame.scanMenu.getValue();
  boolean reading=scan!=null&&scan.reading();
  int count=frame.casePageSize;
  boolean paged=Footer.paged(album,count,scan);
  c.startReplaceGroup(0x4344534e);
  if(sheet==Sheet.TRACKS&&(scan!=null||paged)){
   var scope=frame.scanScope;
   if(Footer.BOOKLET.visible(scan!=null,paged)){
    footerButton(c,frame,plan,density,Footer.BOOKLET,scan.action(),true,()->{
     if(!frame.canBrowse(scope))return;
     frame.resetCoverHover();frame.caseToggleHovered.setValue(false);frame.caseRearHovered.setValue(false);
     // A mouse release can immediately dispatch another move over the same
     // slot. Keep its hover identity so "back to tracks" cannot warm it again.
     if(frame.jewelCase!=null){
      if(reading)frame.jewelCase.clearScanPaper();
      else frame.jewelCase.prepareScanPaper(plan.side(),java.util.concurrent.ForkJoinPool.commonPool());
     }
     frame.scans.toggle();
    });
   }
   if(paged){
    footerButton(c,frame,plan,density,Footer.PREVIOUS,reading?"上一张内页":"上一页",
        Footer.PREVIOUS.enabled(album,page,count,scan),()->{
     if(reading){if(frame.canBrowse(scope))frame.scans.turn(-1);}
     else if(album==frame.caseAlbum.getValue())frame.casePage.setValue(page-1);
    });
    footerButton(c,frame,plan,density,Footer.NEXT,reading?"下一张内页":"下一页",
        Footer.NEXT.enabled(album,page,count,scan),()->{
     if(reading){if(frame.canBrowse(scope))frame.scans.turn(1);}
     else if(album==frame.caseAlbum.getValue())frame.casePage.setValue(page+1);
    });
   }
  }
  c.endReplaceGroup();
  if(reading&&sheet==Sheet.TRACKS){
   c.startReplaceGroup(0x43444c4e);
   bookletReader(c,frame,plan,density,scan);
   c.endReplaceGroup();
   return;
  }
  c.startReplaceGroup(0x43444849);
  String hint=frame.sheetHint(hasRear);
  if(hint!=null){
   boolean back=hasRear&&frame.caseRearHovered.getValue();
   caseHint(c,plan,density,JewelCaseRenderer.hintCenterX(back),JewelCaseRenderer.HINT_CENTER,
       hint,frame.sheetControls(hasRear,trim).forHint(back));
  }
  c.endReplaceGroup();
  sheetToggle(c,plan,density,JewelCaseRenderer.TOGGLE_X,sheet.right().label,
      frame.caseToggleHovered,()->frame.selectSheet(sheet,sheet.right()));
  c.startReplaceGroup(0x43444241);
  if(hasRear)sheetToggle(c,plan,density,JewelCaseRenderer.REAR_TOGGLE_X,sheet.left().label,
      frame.caseRearHovered,()->frame.selectSheet(sheet,sheet.left()));
  c.endReplaceGroup();
  if(sheet!=Sheet.TRACKS||album==null)return;
  float height=JewelCaseRenderer.rowHeight(count);
  for(int i=0;i<count&&i+page*count<album.rows().size();i++){
   var row=album.rows().get(i+page*count);
   c.startReplaceGroup(0x43445000+i);
   if(JewelCaseBooklet.playable(row,current)){
    // The Compose pointer node follows the visible slot across page turns.
    int slot=i;
    var button=caseControl(plan,density,JewelCaseRenderer.ROW_X,JewelCaseRenderer.ROW_TOP+i*height,
        JewelCaseRenderer.ROW_RIGHT-JewelCaseRenderer.ROW_X,height,row.title());
    // Only observe hover. The SaltUI button still owns the full row and its click.
    var hover=frame.hoveredTrack;
    button=CanvasWidget.hover(button,point->hover.setValue(slot),()->hover.setValue(slot),()->{
     if(hover.getValue()==slot)hover.setValue(-1);
    });
    SaltControls.button(button,controlAction(()->{
     if(frame.caseAlbum.getValue()!=album||frame.motion.closing())return;
     try{bookletQueue.play(frame.caseOwner,album,row);}
     catch(RuntimeException|LinkageError error){report("CASE_BOOKLET_PLAY_ERROR "+error.getClass().getSimpleName());}
    }),true,(composer,flag)->Unit.INSTANCE,c,0);
   }
   c.endReplaceGroup();
  }
 }
 private static void bookletReader(Composer c,Frame frame,SelfDrawLayout plan,float density,
     BookletScans.View<org.jetbrains.skia.Image> scan)throws Exception{
  float side=plan.side(),inset=JewelCaseRenderer.PAPER_INSET*side;
  // A sibling over just the paper owns the full pointer sequence. The surrounding
  // case still closes on click and the footer retains its independent targets.
  var surface=CanvasWidget.position(plan.left()+inset,plan.top()+inset,
      JewelCaseRenderer.SCAN_WIDTH*side,JewelCaseRenderer.scanRoom(1)*side,density);
  boolean enlarged=frame.scanEnlarged.getValue();
  BookletInput.readingSurface(surface,scan.image(),enlarged,frame.bookletActions,c,0);
  float center=JewelCaseRenderer.LENS_CENTER;
  String label=enlarged?"还原整页":"放大内页";
  var button=caseControl(plan,density,center-JewelCaseRenderer.PAGE_W*.5f,JewelCaseRenderer.PAGE_TOP,
      JewelCaseRenderer.PAGE_W,JewelCaseRenderer.PAGE_H,label);
  var hover=frame.lensHovered;
  button=CanvasWidget.hover(button,point->hover.setValue(true),()->hover.setValue(true),()->hover.setValue(false));
  SaltControls.button(button,controlAction(()->frame.bookletActions.magnify(scan.image(),.5f,.5f)),
      !scan.busy(),(composer,flag)->Unit.INSTANCE,c,0);
  c.startReplaceGroup(0x43444c48);
  if(hover.getValue()&&!scan.busy())
   caseHint(c,plan,density,center,JewelCaseRenderer.PAGE_TOP-.021f,label,SheetInk.LIGHT_GUARDED);
  c.endReplaceGroup();
  c.startReplaceGroup(0x43444a50);
  if(scan.count()>1){
   var scope=frame.scanScope;
   var number=caseControl(plan,density,.052f,JewelCaseRenderer.PAGE_TOP,.254f,
       JewelCaseRenderer.PAGE_H,"跳转内页 "+(scan.page()+1)+" / "+scan.count());
   BookletPagePicker.pagePicker(surface,number,scan.image(),scan.page(),scan.target(),scan.count(),
       scan.unavailable(),side/density,index->{
        if(frame.canBrowse(scope))frame.scans.jump(scan.image(),index);
       },c,0);
  }
  c.endReplaceGroup();
 }
 // The hint is a paint-only sibling. It neither takes a click nor participates
 // in title layout. Only visible buttons own a hit area in the footer.
 private static void caseHint(Composer c,SelfDrawLayout plan,float density,float x,float y,
     String label,SheetInk ink)throws Exception{
  float side=plan.side(),height=JewelCaseRenderer.HINT_HEIGHT;
  var bounds=CanvasWidget.position(plan.left()+(x-.12f)*side,plan.top()+(y-height*.5f)*side,
      .24f*side,height*side,density);
  BoxKt.Box(bounds,Alignment.Companion.getCenter(),false,(box,composer,flags)->{
   SaltControls.hint(Modifier.Companion,label,JewelCaseRenderer.HINT_SIZE*side/density,false,ink,composer,0);
   return Unit.INSTANCE;
  },c,0,0);
 }
 private static void footerButton(Composer c,Frame frame,SelfDrawLayout plan,float density,Footer control,
     String label,boolean enabled,Runnable action)throws Exception{
  c.startReplaceGroup(0x43445047+control.ordinal());
  var hover=frame.footerHovered;
  var button=caseControl(plan,density,control.left(),JewelCaseRenderer.PAGE_TOP,
      JewelCaseRenderer.PAGE_W,JewelCaseRenderer.PAGE_H,label);
  Runnable enter=()->{
   if(hover.getValue()==control)return;
   hover.setValue(control);
   if(control==Footer.BOOKLET&&frame.jewelCase!=null){
    var scan=frame.scanMenu.getValue();
    if(scan!=null&&!scan.reading())frame.jewelCase.prepareScanPaper(plan.side(),java.util.concurrent.ForkJoinPool.commonPool());
   }
  };
  button=CanvasWidget.hover(button,point->enter.run(),enter,()->{
   if(hover.getValue()==control)hover.setValue(null);
  });
  // The projected lid owns the glyph at every angle, including fully open.
  SaltControls.button(button,controlAction(action),enabled,(composer,flag)->Unit.INSTANCE,c,0);
  c.startReplaceGroup(0x43444846);
  if(hover.getValue()==control&&enabled)
   caseHint(c,plan,density,control.center,JewelCaseRenderer.PAGE_TOP-.021f,label,SheetInk.LIGHT_GUARDED);
  c.endReplaceGroup();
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
  float room=Math.min(plan.left(),OrbitControl.SIDE_ROOM*density),left=plan.left()-room;
  float width=plan.width()+2*room,height=OrbitControl.HEIGHT*density;
  float top=inspect?orbitArea.controlsTop():OrbitControl.rowTop(plan.top(),density);
  float hit=OrbitControl.HIT_WIDTH*density;
  var hovered=frame.orbitHovered.getValue();
  boolean fixed=inspect&&frame.fixedDisc();
  boolean fitted=inspect&&frame.orbitFitted.getValue();
  boolean open=inspect&&frame.orbitOpen.getValue(),out=inspect&&frame.discOut.getValue();
  c.startReplaceGroup(0x43444f48);
  if(hovered!=null&&hovered.visible(inspect,fixed)){
   var hint=hovered.hint(width,height,density,fixed);
   var bounds=CanvasWidget.position(left+hint.x(),top+hint.y(),hint.width(),hint.height(),density);
   String label=hint.label(hovered,hovered.caption(open,out,fitted),density);
   if(inspect){
    // Let Salt measure the actual text, including the variable-width separator.
    // This sibling only paints the tooltip and never changes the toolbar layout.
    BoxKt.Box(bounds,Alignment.Companion.getCenter(),false,(box,composer,flags)->{
     SaltControls.hint(Modifier.Companion,label,14,false,SheetInk.LIGHT_GUARDED,composer,0);
     return Unit.INSTANCE;
    },c,0,0);
   }else if(hint.width()>=64*density){
    SaltControls.hint(bounds,label,14,true,SheetInk.DEFAULT,c,0);
   }
  }
  c.endReplaceGroup();
  for(var control:ORBIT_CONTROLS){
   if(!control.visible(inspect,fixed))continue;
   float x=left+control.centerX(width,density,fixed)-hit*.5f;
   var button=orbitButton(frame,control,x,top,density,open,out,fitted);
   c.startReplaceGroup(0x43444f41+control.ordinal());
   SaltControls.button(button.modifier(),button.action(),true,button.content(),c,0);
   c.endReplaceGroup();
  }
 }
 private static final OrbitControl[] ORBIT_CONTROLS=OrbitControl.values();
 // Retain just the inputs to SaltUI. Never retain a Composer, painter or
 // album. SaltUI still owns focus, pointer interactions and the theme.
 private record OrbitButton(float x,float top,float density,String caption,Modifier modifier,
     Function0<Unit> action,Function2<Composer,Integer,Unit> content){}
 private OrbitButton orbitButton(Frame frame,OrbitControl control,float x,float top,float density,
     boolean open,boolean out,boolean fitted)throws Exception{
  String caption=control.caption(open,out,fitted);
  var cached=frame.orbitButtons[control.ordinal()];
  if(cached!=null&&cached.x()==x&&cached.top()==top&&cached.density()==density
      &&caption.equals(cached.caption()))return cached;
  Runnable action=switch(control){
   case ENTER->()->frame.showOrbit(true);
   case RESET->frame::animateOrbitReset;
   case HINGE->frame::toggleHinge;
   case DISC->frame::toggleDisc;
   case FIT->frame::toggleOrbitFit;
   case RETURN->()->frame.showOrbit(false);
  };
  float hit=OrbitControl.HIT_WIDTH*density,height=OrbitControl.HEIGHT*density;
  var modifier=describeControl(CanvasWidget.position(x,top,hit,height,density),caption);
  Runnable enter=()->frame.orbitHovered.setValue(control);
  modifier=CanvasWidget.hover(modifier,point->enter.run(),enter,()->{
   if(frame.orbitHovered.getValue()==control)frame.orbitHovered.setValue(null);
  });
  var created=new OrbitButton(x,top,density,caption,modifier,controlAction(action),(composer,flag)->{
   if(control==OrbitControl.ENTER){
    CanvasKt.Canvas(SaltControls.glyphSize(OrbitControl.ENTRY_SIZE),scope->{
     var renderer=frame.jewelCase;
     if(renderer!=null)try{renderer.orbitEntryMark(scope,density);}
     catch(Exception unavailable){report("CASE_CONTROL_DRAW_ERROR "+unavailable.getClass().getSimpleName());}
     return Unit.INSTANCE;
    },composer,0);
   }else{
    var hingeIcon=control==OrbitControl.HINGE?JewelCaseIcons.action(open):null;
    ImageVector icon=switch(control){
     case HINGE->hingeIcon!=null?hingeIcon:open?BookKt.getBook(Icons.Outlined.INSTANCE):MenuBookKt.getMenuBook(Icons.Outlined.INSTANCE);
     case DISC->out?MoveToInboxKt.getMoveToInbox(Icons.Outlined.INSTANCE):AlbumKt.getAlbum(Icons.Outlined.INSTANCE);
     case FIT->fitted?ZoomInKt.getZoomIn(Icons.Outlined.INSTANCE):ZoomOutKt.getZoomOut(Icons.Outlined.INSTANCE);
     case RESET->RefreshKt.getRefresh(Icons.Rounded.INSTANCE);
     default->null; // SaltUI back arrow.
    };
    float iconSize=hingeIcon!=null?JewelCaseIcons.SIZE:control==OrbitControl.HINGE?28:OrbitControl.ICON_SIZE;
    SaltControls.icon(icon,iconSize,true,composer,0);
   }
   return Unit.INSTANCE;
  });
  frame.orbitButtons[control.ordinal()]=created;
  return created;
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
 // Settings on the EDT borrow only a verified, already decoded cover.
 // A missing publication is distinct from an available monochrome image.
 private DiscSettings.VinylDye previewTint(DiscSettings.AlbumKey album){
  var sample=currentPlaybackSample();
  var item=sample.item();
  if(item==null||!sample.available()||album!=null&&!album.equals(sample.album()))return null;
  String song=item.getPath();
  if(song==null||song.isBlank())return null;
  try{
   int hash=sample.album()==null?song.hashCode():sample.album().colorHash();
   synchronized(frames){
    for(var reference:frames){
     var f=reference.get();
     if(f!=null&&f.secondary&&song.equals(f.observedSong)&&!f.fallbackActive&&f.ownedCover!=null
         &&f.pendingCover==null&&f.passPainter.getValue()==f.ownedSource){
      int tint=f.ownedCover.coverTint();
      return tint<0?null:DiscSettings.VinylDye.fromCover(tint,hash);
     }
    }
   }
   var status=coverStatus;
   Integer tint=status==null?null:status.dominant(song);
   return tint==null||tint<0?null:DiscSettings.VinylDye.fromCover(tint,hash);
  }catch(Exception|LinkageError unavailable){return null;}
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
   if(artwork.embedded())return new DiscSettings.ArtworkSource("使用 FLAC 内嵌盘面",DiscSettings.ArtworkKind.CUSTOM);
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
   if(vinyl!=null&&value.amount()>0&&appearance.style().vinyl()&&!appearance.usePattern()&&appearance.finish()!=DiscSettings.VinylColor.RANDOM
       &&!(appearance.style()==DiscSettings.Style.COLORED_VINYL&&appearance.followCover()))
    vinyl.prepare(appearance.finish());
   if(raster!=null&&value.amount()>0&&appearance.style()==DiscSettings.Style.REEL
       &&appearance.reelColor()!=DiscSettings.ReelColor.RANDOM)raster.prepare(appearance.reelColor());
  }
  if(localDiscs!=null)localDiscs.setOrder(value.lookupOrder());
  if(running&&(previous.motionStyle()!=value.motionStyle()||previous.packaging()!=value.packaging()
          ||(previous.amount()==0)!=(value.amount()==0))){
   synchronized(frames){for(var ref:frames){
    var frame=ref.get();
    if(frame!=null)frame.applySettledLayout(value);
   }}
  }
  displaySettings.setValue(value);
  if(value.amount()==0||value.motionStyle()!=DiscMotionStyle.JEWEL_CASE||previous.packaging()!=value.packaging())
   discardPreparedCase();
  preloadCaseMaterial();
  report("DISC_SETTINGS amount="+value.amount()+" front="+value.front()+" rotate="+value.rotate()+" vinyl="+value.vinyl()
      +" motion="+value.motionStyle()+" packaging="+value.packaging()
      +" patternTransparency="+DiscSettings.PATTERN_TRANSPARENCY+" defaultFollowCover="+value.appearance().followCover()+" defaultColor="+value.appearance().colorChoice());
 }
 private static boolean generatedFace(LocalDiscService<DiscImage> service,String song){
  if(service==null)return false;
  var status=service.artworkStatus(song);
  return status.resolved()&&status.fileName()==null;
 }
 // On the primary page, borrow only the host's current published bitmap and
 // release it immediately. A late, unavailable or replaced image is rechecked
 // against the actual owned cover before any texture is displayed.
 private boolean preheatedSolid;
 private DiscSettings.VinylDye preheatedColor;
 private void preparePattern(String song,DiscSettings.AlbumKey album,DiscSettings.VinylDye color,VinylPattern.Shape choice,boolean followCover){
  preparePattern(song,album,color,choice,followCover,false);
 }
 private void preparePattern(String song,DiscSettings.AlbumKey album,DiscSettings.VinylDye color,VinylPattern.Shape choice,boolean followCover,boolean solid){
  var cache=patternRaster;
  var status=coverStatus;
  if((!solid&&cache==null)||(followCover&&status==null)||song==null||!generatedFace(localDiscs,song))return;
  // Fixed/random palette selections need no host bitmap. Only a real
  // cover sample needs a completed publication for the current track.
  long publication=followCover?coverAvailability.availableRevision(song):0;
  if(followCover&&publication==0)return;
  int hash=album==null?song.hashCode():album.colorHash(),fallback=color.shade(85);
  if(publication!=patternPublication||!song.equals(patternSong)||patternAlbum!=hash||patternFallback!=fallback||preheatedChoice!=choice
      ||preheatedFromCover!=followCover||preheatedSolid!=solid){
   preheatedSolid=solid;preheatedColor=null;
   preheatedFromCover=followCover;
   patternSong=song;patternPublication=publication;patternAlbum=hash;patternFallback=fallback;preheatedChoice=choice;
   preheatedPattern=null;
   try{
    Integer tint=followCover?status.dominant(song):Integer.valueOf(0);
    if(tint!=null&&tint>=0){
     var dye=followCover?DiscSettings.VinylDye.fromCover(tint,hash):color;
     if(solid)preheatedColor=dye;
     else preheatedPattern=VinylPattern.select(hash,DiscSettings.VINYL_COLOR_SALT,dye.rgb(),fallback,choice);
    }
   }catch(Exception|LinkageError e){report("VINYL_PATTERN_SAMPLE_FALLBACK "+e.getClass().getSimpleName());}
  }
  if(preheatedPattern!=null)cache.prepare(preheatedPattern);
  if(solid&&preheatedColor!=null&&vinylSurfaceRaster!=null)vinylSurfaceRaster.prepare(preheatedColor);
 }
 // Shared by the secondary-page edge and the existing idle observer.
 // One in-flight recording per window. A local disc has its own route.
 private void scheduleSample(Frame frame,TransitionWarmup.Page page,long now,String song,DiscSettings.AlbumKey album){
  var window=frame.desktopWindow;
  if(firstWindow.get()!=window){firstUse.close();firstWindow=new WeakReference<>(window);}
  var selection=displaySettings.getValue();
  var sampleStyle=selection.appearanceFor(album).style();
  boolean vinyl=sampleStyle.vinyl();
  var candidate=page==TransitionWarmup.Page.ENTERING||page==TransitionWarmup.Page.SECONDARY
      ?new TransitionWarmup.Key(frame.casePackaging,vinyl)
      :TransitionWarmup.Key.forStyle(selection.motionStyle(),selection.packaging(),vinyl,selection.amount());
  if(candidate!=null&&candidate.packaging()==DiscSettings.Packaging.JEWEL&&sampleStyle.reel())candidate=candidate.forReel();
  // Independent second guard for the direct ENTERING path and stale page snapshots.
  // The ordinary rolling-disc route has packaging == null and remains unchanged.
  if(!caseTrial.simulateCases()&&candidate!=null&&candidate.packaging()!=null)return;
  if(candidate!=null&&localDiscs!=null&&song!=null){
   var stamp=localDiscs.artworkStatus(song);
   if(stamp.resolved()&&stamp.fileName()!=null)candidate=candidate.withLocalDisc();
  }
  frame.warmRoute=candidate;
  long ticket=firstUse.idle(candidate,now,()->CaseFrameRequest.direct3D(window),FIRST_USE_WORKER,page);
  if(ticket!=0)frame.armSample(candidate,selection,ticket,page);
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
   var album=sample.albumFor(item);
   coverSnapshots.observe(song);
   if(song==null||song.isBlank())rearCache.clear();
   var preview=playingPreview;
   if(preview!=null){
    var entry=FramingAlbumLibrary.entry(item);
    long publication=coverAvailability.availableRevision(song);
    if(publication!=0&&publication!=previewPublication)preview.refresh(entry);
    previewPublication=publication;
    preview.request(entry);
   }
   if(localDiscs!=null)localDiscs.requestSource(sample.discFor(item));
   requestSignature(item,song,cueSnapshot);
   boolean changed=false;
   boolean entryVisible=false;
   Frame idleFrame=null;
   TransitionWarmup.Page idlePage=null;
   long idleNow=System.nanoTime();
   java.awt.Frame playerWindow=null;
   synchronized(frames){for(var it=frames.iterator();it.hasNext();){
    Frame frame=it.next().get();if(frame==null){it.remove();continue;}
    if(playerWindow==null)playerWindow=frame.desktopWindow;
    if(frame.primaryWindow!=null)frame.primaryWindow.visibility(PrimaryWindowWatch.showing(frame.desktopWindow));
    if(frame.desktopWindow!=null&&!frame.windowHeld&&frame.desktopWindow.isShowing())
     frame.checkDisplay(idleNow);
    if(frame.presentationVisible())entryVisible=true;
    frame.observeIdlePose(idleNow);
    if(idleFrame==null){
     idlePage=frame.samplePage(idleNow);
     if(idlePage!=null)idleFrame=frame;
    }
    boolean primaryVisible=frame.nativeLyrics&&frame.sheet!=null&&SheetStateBinding.current().visible(frame.sheet);
    if((frame.secondary||primaryVisible)&&frame.nativeRoot!=null&&frame.nativeRoot.isAttached()){
     // Remember native painter identities while the lyrics page is visible.
     // A click during a track crossfade can then quarantine the old painter.
     if(!frame.deferCaseScan(song,album,System.nanoTime()))
      changed|=frame.observe(song,album)&&frame.secondary;
     if(frame.secondary)frame.prepareViewer();
     // Bootstrap only when enabled after the host's last completed read.
     // One host refresh per unknown track; never repeat or infer absence by timeout.
     if(frame.secondary&&coverStatus!=null&&frame.observedSource==null&&frame.ownedCover==null){
      var selection=displaySettings.getValue();
      boolean patternTrack=frame.motion.phase()==DiscTransition.Phase.TRACK_WAIT&&selection.amount()>0
          &&selection.appearanceFor(album).usePattern()&&generatedFace(localDiscs,song);
      if(coverAvailability.refreshNeeded(song,System.nanoTime(),patternTrack)){
       report("COVER_REFRESH_REQUEST patternTrack="+patternTrack);
       coverStatus.refreshCurrent();
      }
     }
    }
   }}
   // This is the existing 100 ms source observer, never the first paint.
   // A session enabled mid-song may have missed the pre-entry idle slot.
   if(!gpuAttempted&&entryVisible&&idleFrame!=null&&idleFrame.secondary
       &&(idlePage==TransitionWarmup.Page.SECONDARY||idlePage==TransitionWarmup.Page.VIEWER))
    prepareGpuDiagnostics(idleFrame.jewelCase,idlePage.name());
   if(renderWarmupPending&&!entryVisible)warmRenderPath();
   if(idleFrame==null)firstUse.idle(null,idleNow,()->false,FIRST_USE_WORKER);
   else scheduleSample(idleFrame,idlePage,idleNow,song,album);
   if(!entryVisible){
    var wholeReel=reelRasters;
    var tape=reelTapeRaster;
    var settings=displaySettings.getValue();
    if(settings.amount()>0&&settings.motionStyle()==DiscMotionStyle.JEWEL_CASE){
     idleCaseRenderer(playerWindow);
     if(!gpuAttempted&&settings.packaging()==DiscSettings.Packaging.JEWEL)
      prepareGpuDiagnostics(preparedJewelCase,"IDLE");
    }
    var appearance=settings.appearanceFor(album);
    var vinyl=vinylSurfaceRaster;
    if(vinyl!=null&&settings.amount()>0&&appearance.style().vinyl()){
     var color=resolveVinylColor(appearance.renderBase(),album,song);
     if(appearance.usePattern()){
      var patterns=patternRaster;
      if(patterns!=null&&song!=null){
       int hash=album==null?song.hashCode():album.colorHash();
       patterns.warmPatternSurface(VinylPattern.selectShape(hash,DiscSettings.VINYL_COLOR_SALT,appearance.fixedPattern()),color.rgb());
      }
      preparePattern(song,album,color,appearance.fixedPattern(),appearance.followCover());
     }else if(appearance.style()==DiscSettings.Style.COLORED_VINYL&&appearance.followCover())
      preparePattern(song,album,color,null,true,true);
     else vinyl.prepare(color);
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
 // Never decode package PNGs while holding the UI lock on a normal idle
 // pass. A single cancellation token owns a single, private material. The
 // worker never sees an active renderer, a live canvas or a playback object.
 static final class MaterialLoad implements Runnable,AutoCloseable {
  final DiscSettings.Packaging kind;
  final CompletableFuture<JewelCaseMaterial> ready=new CompletableFuture<>();
  volatile long micros;
  MaterialLoad(DiscSettings.Packaging kind){this.kind=kind;}
  @Override public void run(){
   if(ready.isDone())return;
   long start=System.nanoTime();
   JewelCaseMaterial prepared=null;
   try{
    prepared=new JewelCaseMaterial(kind);
    micros=(System.nanoTime()-start)/1000;
    if(ready.complete(prepared))prepared=null;
   }catch(RuntimeException|LinkageError unavailable){ready.complete(null);}
   finally{if(prepared!=null)prepared.close();}
  }
  // Called once by the owner. Never wait on a late decode.
  JewelCaseMaterial take(){ready.complete(null);return ready.getNow(null);}
  @Override public void close(){
   var result=take();
   if(result!=null)result.close();
  }
 }
 private MaterialLoad pendingMaterial;
 private synchronized void preloadCaseMaterial(){
  if(!running||caseRendererWarmupFailed)return;
  var settings=displaySettings.getValue();
  var kind=settings.packaging();
  if(settings.amount()<=0||settings.motionStyle()!=DiscMotionStyle.JEWEL_CASE
      ||caseMaterials.containsKey(kind)||pendingMaterial!=null)return;
  var job=new MaterialLoad(kind);
  pendingMaterial=job;
  try{java.util.concurrent.ForkJoinPool.commonPool().execute(job);}
  catch(RuntimeException unavailable){job.ready.complete(null);}
 }
 private synchronized void idleCaseRenderer(java.awt.Frame window){
  if(!running||preparedJewelCase!=null||caseRendererWarmupFailed)return;
  preloadCaseMaterial();
  if(pendingMaterial==null||pendingMaterial.ready.isDone())prepareCaseRenderer(window);
 }
 private synchronized void prepareCaseRenderer(java.awt.Frame window){
  if(!running||preparedJewelCase!=null||caseRendererWarmupFailed)return;
  long started=System.nanoTime();
  try{
   var packaging=displaySettings.getValue().packaging();
   preparedJewelCase=newCaseRenderer(packaging,CaseFrameRequest.direct3D(window));
   JewelCaseIcons.action(false); // Warm both states before the first toolbar composition.
   // Resolve the first-view vectors once while no transition is active.
   ImageKt.getImage(Icons.Outlined.INSTANCE);
   CollectionsKt.getCollections(Icons.Outlined.INSTANCE);
   RefreshKt.getRefresh(Icons.Rounded.INSTANCE);
   AlbumKt.getAlbum(Icons.Outlined.INSTANCE);
   ZoomOutKt.getZoomOut(Icons.Outlined.INSTANCE);
   report("CASE_RENDER_WARMUP elapsedUs="+elapsedMicros(started));
  }catch(RuntimeException|LinkageError unavailable){
   caseRendererWarmupFailed=true;
   report("CASE_RENDER_WARMUP_SKIPPED "+unavailable.getClass().getSimpleName());
  }
 }
 // Call only from the idle observer. Use the known renderer backend;
 // never resolve graphics surfaces or initialize PDH in the Canvas path.
 private synchronized void prepareGpuDiagnostics(JewelCaseRenderer renderer,String page){
  if(!running||gpuAttempted||renderer==null||!renderer.direct3D
      ||renderer.packaging!=DiscSettings.Packaging.JEWEL)return;
  gpuAttempted=true;
  String prefix="CASE_GPU_INIT pluginRun="+pluginRun+" page="+page+" source=PDH status=";
  try{
   gpuMeter=CaseGpuMeter.create(this::report,pluginRun,page);
   if(gpuMeter==null)report(prefix+"DISABLED");
  }catch(RuntimeException|LinkageError ignored){
   report(prefix+"API_UNAVAILABLE");
  }
 }
 private synchronized JewelCaseRenderer takeCaseRenderer(DiscSettings.Packaging packaging,java.awt.Frame window){
  String api=CaseFrameRequest.backend(window);
  boolean direct="DIRECT3D".equals(api);
  report("CASE_BACKEND packaging="+packaging+" api="+api+" policy="+caseClockPolicy);
  if(preparedJewelCase!=null&&(preparedJewelCase.packaging!=packaging||preparedJewelCase.direct3D!=direct))discardPreparedCase();
  if(preparedJewelCase==null){
   var renderer=newCaseRenderer(packaging,direct);
   caseRendererWarmupFailed=false;
   return renderer;
  }
  var renderer=preparedJewelCase;
  preparedJewelCase=null;
  return renderer;
 }
 private JewelCaseRenderer newCaseRenderer(DiscSettings.Packaging packaging,boolean direct){
  if(pendingMaterial!=null&&pendingMaterial.kind==packaging){
   var job=pendingMaterial;
   pendingMaterial=null;
   var material=job.take();
   if(material!=null)caseMaterials.put(packaging,material);
   report("CASE_MATERIAL packaging="+packaging+" preloaded="+(material!=null)+" decodeUs="+job.micros
       +" glassRows="+(material!=null&&material.lid!=null?material.lid.ready():0));
  }
  var renderer=new JewelCaseRenderer(caseMaterials.computeIfAbsent(packaging,JewelCaseMaterial::new),
      true,direct,++nextCaseRendererId,shareCaseLight);
  renderer.useTrial(caseTrial);
  report("CASE_SWING packaging="+packaging+" direct3D="+direct+" enabled="+(caseTrial.full()&&renderer.fastSwing())+" trial="+caseTrial);
  if(packaging==DiscSettings.Packaging.JEWEL)report("CASE_GLASS profiles="+renderer.profiled+" direct3D="+direct+" rimReady="+renderer.rimReady());
  return renderer;
 }
 private synchronized void discardPreparedCase(){
  if(pendingMaterial!=null){pendingMaterial.close();pendingMaterial=null;}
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
 private void resumeAnimationClock(){setAnimationCadence(animationClock,true);}
 static void setAnimationCadence(javax.swing.Timer clock,boolean active){
  if(clock==null)return;
  int period=active?ACTIVE_FRAME_MS:IDLE_FRAME_MS;
  if(clock.getDelay()==period)return;
  clock.setDelay(period);
  // TimerQueue can already have enqueued another idle tick before the
  // EDT notices the sheet. Re-arm once, whichever callback noticed first.
  if(active){
   clock.setInitialDelay(period);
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
  var album=sample.albumFor(item);
  var caseAlbum=sample.caseAlbumFor(item);
  if(playbackAvailable&&localDiscs!=null){localDiscs.requestSource(sample.discFor(item));localDiscs.resolveSlowLookup(song);}
  if(playbackAvailable)requestSignature(item,song,cueSnapshot);
  boolean sourceChanged=false,activeFrame=false;
  var display=displaySettings.getValue();
  boolean rotate=display.rotate();
  Boolean playing=null;
  synchronized(frames){for(var it=frames.iterator();it.hasNext();){
   Frame frame=it.next().get();if(frame==null){it.remove();continue;}
   // A measured click or an already drawn disc can join the upward
   // expansion. A fresh passive entry still waits for a settled player.
   // Composition and timer must sample the same visibility predicate. A short
   // native-node detach during AnimatedContent is not a sheet close/reopen.
   if(frame.holdWindowPresentation(now))continue;
   if(frame.savedOpen!=null&&playbackAvailable&&item!=null&&!frame.savedOpen.sameTrack(item,frame.cueTrack,cueSnapshot)){
    frame.savedOpen=null;
    report("DISC_RESUME state=discarded reason=track");
   }
   boolean visible=frame.presentationVisible();
   activeFrame|=visible;
   frame.syncVisibility(visible);
   if(visible&&!frame.validateRestore())continue;
   if(visible&&frame.suppressionApplied&&frame.orbitFrameTime==0&&frame.motion.phase()==DiscTransition.Phase.OPEN
       &&frame.jewelCase!=null&&(frame.jewelCase.titleFrameDue(now)
           ||frame.jewelCase.drawTiming.needsRefine(now)))CanvasWidget.requestDraw(frame.widgetRoot);
   if(!playbackAvailable){
    // Keep the current track until the host answers. Page return has its own clock.
    frame.freezeRotation(now);
    if(visible&&(frame.orbitFrameTime!=0||frame.motion.closing()||frame.preparingNativeReturn.getValue()))frame.advanceFromTimer(now);
    continue;
   }
   Object rotationTrack=frame.rotationTrack(song,frame.rotationAlbum(item,caseAlbum));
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
    if(frame.motion.pageEntryAnimating()&&frame.jewelCase!=null&&frame.jewelCase.needsOpening())
     frame.prepareCasePage();
    boolean switched=frame.trackGate.observe(song,now);
    boolean cueChanged=frame.cueTrack.changed(song,cueSnapshot);
    boolean cueEject=cueChanged&&frame.motion.style()!=DiscMotionStyle.JEWEL_CASE;
    if((switched||cueEject)&&!frame.motion.closing()&&!frame.motion.finished()){
     if(cueEject){
      frame.trackGate.request(song,now);
      frame.rotation.reset();frame.rotationAngle.setValue(0f);
     }
     frame.changeDuringEntry(EntryTiming.End.TRACK);
     frame.spinMeasured=false;frame.previousSpinDraw=0;
     if(frame.motion.style()!=DiscMotionStyle.JEWEL_CASE)frame.endPacing("TRACK");
     frame.motion.trackChanged();frame.trackPending.setValue(frame.motion.phase()==DiscTransition.Phase.TRACK_WAIT);frame.pose.setValue(frame.motion.pose());
     if(frame.trackPending.getValue())report(cueEject?"TRACK_ENTRY_PENDING cue=true":"TRACK_ENTRY_PENDING");
    }
    Object source=frame.passPainter.getValue();
    if(frame.motion.phase()==DiscTransition.Phase.TRACK_WAIT){
     boolean resolved=discResolved(song);
     boolean pressed=resolved&&frame.patternedEntry(song,album,source,true);
     if(frame.trackGate.ready(song,source,frame.fallbackActive||frame.ownedCover!=null||HostCoverBridge.imageReady(source),resolved,now,pressed,frame.motion.style()==DiscMotionStyle.ROLLING)){
      frame.motion.trackReady(now);frame.trackPending.setValue(false);report("TRACK_ENTRY_START"+frame.trackGate.timing(now));
     }
    }else if(frame.motion.phase()==DiscTransition.Phase.WAITING&&frame.entryPainted(source)){
     // A drawn native placeholder also qualifies. No extra timer or worker.
     boolean pressed=frame.motion.style()!=DiscMotionStyle.JEWEL_CASE&&frame.patternedEntry(song,album,source,false);
     // Catch a presentation that was created between source observations.
     if(frame.displayMode.hz()==0&&frame.desktopWindow!=null)frame.checkDisplay(now);
     frame.motion.ready(now,pressed);
     frame.beginPacing("ENTRY",frame.entryId,now);
    }
    frame.advanceFromTimer(now);
    // Only a live sample authorizes playback. A case also waits for the
    // acknowledged full-open endpoint and the minimum settle interval.
    boolean continuingCase=frame.motion.style()==DiscMotionStyle.JEWEL_CASE
      &&frame.sameCaseDisc(item,caseAlbum);
    boolean canRotate=rotate&&display.amount()>0&&song!=null&&frame.motion.phase()==DiscTransition.Phase.OPEN
      &&(frame.restoring==null||frame.paintedItem!=null)
      &&frame.ready.getValue()&&source!=null&&(continuingCase||(frame.pendingCover==null
      &&(frame.ownedCover!=null||frame.fallbackActive||HostCoverBridge.imageReady(source))&&discResolved(song)));
    if(canRotate&&playing==null)playing=playbackState.playing(this::report);
    boolean spinning=canRotate&&playing;
    frame.publishRotation(frame.rotation.sample(rotationTrack,rotate,spinning,canRotate,now,display.rotationSpeed().rotationPeriod),now,spinning);
   }catch(Exception error){frame.rotation.sample(rotationTrack,rotate,false,false,now);frame.motion.reset();frame.resetCoverHover();frame.cancelReopen("reset");frame.clearReturnHandoff();frame.pose.setValue(frame.motion.pose());report("ANIMATION_ERROR "+error.getClass().getSimpleName());}
  }}
  setAnimationCadence(animationClock,activeFrame);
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
 private DiscSettings.AlbumKey albumKey(MediaItem item){
  return currentPlaybackSample().albumFor(item);
 }
 private DiscSettings.VinylDye resolveVinylColor(DiscSettings.VinylDye color,DiscSettings.AlbumKey album,String song){
  if(color!=DiscSettings.VinylColor.RANDOM)return color;
  return DiscSettings.VinylColor.randomFor(album==null?Objects.hashCode(song):album.colorHash(),DiscSettings.VINYL_COLOR_SALT);
 }
 private CurrentPlayback.Sample currentPlaybackSample(){
  var playback=currentPlayback;
  return playback==null?CurrentPlayback.Sample.INITIAL:playback.latest();
 }
 private String currentSong(){var item=currentPlaybackSample().item();return item==null?null:item.getPath();}
 private MediaItem discPlayback(){
  return cueMedia.visible(currentPlaybackSample().item(),System.nanoTime());
 }
 private NumberedDiscArtwork.Source currentDiscSource(){
  var sample=currentPlaybackSample();
  return sample.discFor(cueMedia.visible(sample.item(),System.nanoTime()));
 }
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
  warmupViewport=null;preparedAppearance=null;flowLight=CaseFlowLight.NONE;
  closeResource("gpu-diagnostics",gpuMeter);gpuMeter=null;gpuAttempted=false;
  firstUse.close();firstWindow.clear();
  if(animationClock!=null){animationClock.stop();animationClock=null;}
  if(sourceObserver!=null){sourceObserver.stop();sourceObserver=null;}
  synchronized(frames){for(var ref:frames){
   Frame frame=ref.get();
   if(frame!=null)try{frame.detachPrimaryWindow();frame.cancelReopen("disabled");frame.primaryReturn=null;frame.hostToggle=null;frame.restoreNative();}
   catch(RuntimeException|LinkageError error){report("STOP_WARNING stage=restore-cover cause="+error.getClass().getSimpleName());}
  }}
  discardPreparedCase();
  for(var material:caseMaterials.values())closeResource("case-material",material);
  caseMaterials.clear();
  coverSnapshots.clear();rearCache.clear();
  closeResource("cover-cd-raster",generatedCdRaster);generatedCdRaster=null;
  closeResource("reel-raster",reelRasters);reelRasters=null;
  closeResource("tape-raster",reelTapeRaster);reelTapeRaster=null;
  closeResource("vinyl-raster",vinylSurfaceRaster);vinylSurfaceRaster=null;
  closeResource("pattern-raster",patternRaster);patternRaster=null;
  patternSong=null;preheatedPattern=null;patternPublication=0;
  closeResource("local-images",localDiscs);localDiscs=null;
  closeResource("signatures",signatures);signatures=null;signatureCue.reset();
  for(int i=handles.size()-1;i>=0;i--)try{handles.get(i).close();}catch(Throwable e){report("UNHOOK_WARNING "+e.getClass().getSimpleName());}
  handles.clear();primaryWindows.clear();rawSource.remove();report("STOP SelfDraw disabled; native fallback");
 }
 private void closeResource(String stage,AutoCloseable resource){
  if(resource==null)return;
  try{resource.close();}
  catch(Exception|LinkageError error){report("STOP_WARNING stage="+stage+" cause="+error.getClass().getSimpleName());}
 }
 @Override public void update(){stop();}@Override public void delete(){stop();}
 private static long elapsedMicros(long started){return (System.nanoTime()-started)/1_000;}
 private static StringBuilder safeMessage(String message){
  StringBuilder safe=new StringBuilder();
  // Keep the paired host/timer and pending-update fields at the end of a timing sample.
  int limit=message.startsWith("CASE_HINGE ")||message.startsWith("CASE_RANGE ")||message.startsWith("CASE_EARLY ")||message.startsWith("CASE_DWELL ")||message.startsWith("FRAME_PACING ")||message.startsWith("ENTRY_TIMING ")||message.startsWith("ENTRY_FRAME ")||
      message.startsWith("ENTRY_TRACE ")?1536:message.startsWith("COVER_RETURN_HANDOFF ")||
      message.startsWith("ORBIT_SLOW ")||message.startsWith("ORBIT_INTERRUPTED ")||
      message.startsWith("ORBIT_FIRST_ENTER ")||message.startsWith("ORBIT_OK ")?1536:512;
  message.codePoints().limit(limit).forEach(cp->safe.appendCodePoint(
   Character.isISOControl(cp)||Character.getType(cp)==Character.FORMAT||cp==0x2028||cp==0x2029?' ':cp));
  return safe;
 }
 // Timing is detached at hand-off. Format and append the whole event on
 // the existing bounded diagnostics queue, never on the last animation frame.
 private void reportPacing(FrameTrace sample,String end){
  Instant at=Instant.now();
  logWriter.execute(()->appendLog((at+" "+safeMessage(sample.summary(end))+System.lineSeparator())
       .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
 }
 private void reportOrbit(JewelCaseOrbit.Timing timing,DiscSettings.Packaging packaging,long id,boolean first,boolean interrupted){
  Instant at=Instant.now();
  String run=pluginRun;
  logWriter.execute(()->{
   String line=interrupted?timing.interrupted():timing.completed(first);
   String edge=packaging==DiscSettings.Packaging.JEWEL?timing.edgeSummary(interrupted):null;
   String face=packaging==DiscSettings.Packaging.JEWEL?timing.faceSummary(interrupted):null;
   if(line==null&&edge==null&&face==null&&timing.early==null&&timing.enterLid==null)return;
   String context=" packaging="+packaging+" pattern="+timing.pattern()+" lidId="+id;
   var batch=new StringBuilder(2048);
   java.util.function.Consumer<String> add=s->batch.append(at).append(' ').append(safeMessage(s)).append(System.lineSeparator());
   if(line!=null){
    add.accept(line+timing.context()+context+(timing.entering()?timing.phases.spineSummary():"")+timing.phases.swing.summary());
    timing.emitPhases(context,add);
   }
   String tail=context+" pluginRun="+run;
   if(timing.waits!=null)timing.waits.emit(timing.action(),interrupted,tail,add);
   if(timing.hingeTrace!=null)timing.hingeTrace.emit(interrupted,tail,add);
   if(timing.enterLid!=null)add.accept(timing.enterLid.enterSummary(interrupted)+tail);
   if(timing.early!=null){
    add.accept(timing.early.summary(interrupted)+tail);
    add.accept(timing.early.earlySummary(interrupted)+tail);
    add.accept(timing.early.midSummary(interrupted)+tail);
    add.accept(timing.early.halfSummary(interrupted)+tail);
   }
   if(edge!=null)add.accept(edge+context+" pluginRun="+run);
   if(face!=null)add.accept(face+context+" pluginRun="+run);
   appendLog(batch.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  });
 }
 // One optional observation after the full-open draw, with no timer,
 // forced redraw or per-frame logging. The interval is in Canvas time.
 private void reportFaceFollow(long id,long gapUs){
  Instant at=Instant.now();
  String run=pluginRun;
  logWriter.execute(()->{
   String record="CASE_FACE_NEXT action=OPEN packaging=JEWEL lidId="+id+" nextUs="+gapUs+" pluginRun="+run;
   appendLog((at+" "+safeMessage(record)+System.lineSeparator()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  });
 }
 private void reportSpinStart(String action,DiscSettings.Packaging packaging,long id,long gapUs,int step){
  Instant at=Instant.now();
  logWriter.execute(()->{
   String record="CASE_SPIN_START action="+action+" packaging="+packaging
       +" gapUs="+gapUs+" stepMilliDeg="+step+" lidId="+id;
   appendLog((at+" "+safeMessage(record)+System.lineSeparator()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  });
 }
 private void reportLid(String action,DiscSettings.Packaging packaging,long id,String phase,long age,long target){
  reportLid(action,packaging,id,phase,age,target,-1);
 }
 private void reportLid(String action,DiscSettings.Packaging packaging,long id,String phase,long age,long target,long maxGap){
  Instant at=Instant.now();
  logWriter.execute(()->{
   String line="CASE_LID action="+action+" packaging="+packaging+" lidId="+id+" phase="+phase
       +" ageUs="+age+" targetUs="+target+(maxGap<0?"":" maxGapUs="+maxGap);
   appendLog((at+" "+safeMessage(line)+System.lineSeparator()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  });
 }
 private void report(String message){
  var safe=safeMessage(message);
  byte[] line=(Instant.now()+" "+safe+System.lineSeparator()).getBytes(java.nio.charset.StandardCharsets.UTF_8);
  logWriter.execute(()->appendLog(line));
 }
 // One queue item and one size check for the whole opening. No string
 // formatting or log writes in the per-frame probes. All lines share the
 // completion timestamp. Use atUs to recover the relative draw times.
 private void reportTrace(EntryTiming finished,EntryTiming.End end){
  Instant at=Instant.now();
  logWriter.execute(()->{
   var batch=new StringBuilder(6144);
   finished.emitTrace(end,line->batch.append(at).append(' ').append(safeMessage(line)).append(System.lineSeparator()));
   if(!batch.isEmpty())appendLog(batch.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  });
 }
 private void appendLog(byte[] line){
   try{
   // One queue item is a complete record or trace. Never split it between files.
   if(line.length>LOG_MAX_BYTES)throw new java.io.IOException("Diagnostic batch too large");
    Files.createDirectories(log.toAbsolutePath().getParent());
    try(var channel=Files.newByteChannel(log,StandardOpenOption.CREATE,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)){
     long size=channel.size();
    if(size<=LOG_MAX_BYTES-line.length){
     channel.position(size);
     var buffer=java.nio.ByteBuffer.wrap(line);
     while(buffer.hasRemaining())channel.write(buffer);
     return;
    }
    }
   // Close the writer before renaming on Windows. Never truncate on a failed move.
   Path previous=log.resolveSibling("cd-sample.previous.log");
   if(Files.exists(previous,LinkOption.NOFOLLOW_LINKS)&&!Files.isRegularFile(previous,LinkOption.NOFOLLOW_LINKS))
    throw new java.io.IOException("Invalid diagnostic backup");
   try{
    Files.move(log,previous,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   }catch(AtomicMoveNotSupportedException|FileAlreadyExistsException unsupported){
    Files.move(log,previous,StandardCopyOption.REPLACE_EXISTING);
   }
   Files.write(log,line,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
   }catch(Exception ignored){System.err.print(new String(line,java.nio.charset.StandardCharsets.UTF_8));}
 }
}
