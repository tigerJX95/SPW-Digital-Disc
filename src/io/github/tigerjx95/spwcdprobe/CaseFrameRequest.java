package io.github.tigerjx95.spwcdprobe;

import java.awt.Component;
import java.awt.Container;
import java.awt.Frame;
import javax.swing.SwingUtilities;
import org.jetbrains.skiko.SkiaLayer;

/** One optional, asynchronous render request when an invalidated case has not
 * reached Canvas. Never paint synchronously, retain the player or probe other windows. */
final class CaseFrameRequest {
 // Each transition owns its own ticket. Do not resubmit a pose until
 // Canvas actually acknowledges it, even if both clocks are still ticking.
 private long attemptedAt,previousAttempt,gapDelayUs=-1;
 private boolean posted,gapPosted;
 private int count;
 private long cost=-1,dispatch=-1,gapCost=-1,gapDispatch=-1,gapTail=-1;
 private String api="NA",gapApi="NA";
 private CaseRenderSample probe,tailProbe;
 private CaseRenderSample.Observation early,late;
 private long sampledAt;
 boolean awaitingPaint(){return posted&&attemptedAt!=0;}
 CaseRenderSample.Observation firstObservation(){return early;}
 CaseRenderSample.Observation lastObservation(){return late;}
 private CaseRenderSample.Observation gapSample;
 private long gapStart;
 private boolean sampled;
 boolean due(long now,long lastPaint,long pendingSince,long bridgeDelay){
  // A confirmed late Compose clock has already missed a callback. In
  // that branch send the one-shot request with the timer's first eligible
  // pose instead of waiting for the following 16 ms timer. A normal 30 Hz
  // clock gets its full interval, even before cadence has been measured.
  // Reuse a later timer tick. A submission is never postponed to sample it.
  if(shouldSample(now,lastPaint)){
   sampled=true;sampledAt=now;
   probe=CaseRenderSample.submit(now);
  }else if(shouldSampleTail(now,lastPaint)){
   // At most one additional observation in a long stall, on an existing
   // timer tick only. Never schedule a render or wake up to collect it.
   sampledAt=0;
   tailProbe=CaseRenderSample.submit(now);
  }
  long threshold=bridgeDelay<=0?42_000_000L:Math.clamp(bridgeDelay+1_000_000L,30_000_000L,35_000_000L);
  if(lastPaint==0||pendingSince==0||attemptedAt!=0||now-lastPaint<threshold
      ||now-pendingSince<(bridgeDelay>0?0:16_000_000L)||previousAttempt!=0&&now-previousAttempt<120_000_000L)return false;
  attemptedAt=previousAttempt=now;
  return true;
 }
 boolean shouldSample(long now,long lastPaint){
  return posted&&!sampled&&attemptedAt!=0&&lastPaint!=0&&"DIRECT3D".equals(api)
      &&now-lastPaint>=50_000_000L&&now-attemptedAt>=10_000_000L;
 }
 boolean shouldSampleTail(long now,long lastPaint){
  return sampledAt!=0&&awaitingPaint()&&"DIRECT3D".equals(api)&&lastPaint!=0
      &&now-lastPaint>=128_000_000L&&now-sampledAt>=64_000_000L;
 }
 void result(boolean sent){
  posted=sent;
  if(sent)count++;
 }
 // EDT only. The marker holds no player or plugin instance. A late marker
 // cannot contaminate the next pose or alter any rendering state.
 void request(Frame player){
  long start=System.nanoTime();
  result(post(player,this));
  long returned=System.nanoTime();
  cost=(returned-start)/1000;
  if(posted){
   long ticket=attemptedAt;
   try{SwingUtilities.invokeLater(()->dispatched(ticket,returned,System.nanoTime()));}
   catch(RuntimeException ignored){/* best-effort diagnostic */}
  }
 }
 void dispatched(long ticket,long returned,long now){
  if(ticket!=0&&ticket==attemptedAt)dispatch=Math.max(0,now-returned)/1000;
 }
 void painted(long lastPaint,long now,boolean longest){
  var observation=probe==null?null:probe.stop(now);
  early=observation;late=tailProbe==null?null:tailProbe.stop(now);
  sampled=false;sampledAt=0;probe=tailProbe=null;
  if(longest){
   gapSample=observation;gapStart=lastPaint;
   gapDelayUs=attemptedAt!=0?(attemptedAt-lastPaint)/1000:-1;
   gapPosted=posted;gapCost=cost;gapDispatch=dispatch;gapApi=api;
   gapTail=posted&&now>=attemptedAt?(now-attemptedAt)/1000:-1;
  }
  attemptedAt=0;posted=false;cost=dispatch=-1;api="NA";
 }
 String summary(){
  return " gapWakeUs="+gapDelayUs+" gapWakePosted="+gapPosted+" wakePosts="+count
       +(gapDelayUs<0?"":" gapWakeCostUs="+gapCost+" gapEdtUs="+gapDispatch
          +" gapWakeToDrawUs="+gapTail+" gapApi="+gapApi)
       +(gapSample==null?"":" gapRenderPhase="+gapSample.phase()+" gapRenderAtUs="+(gapSample.start()-gapStart)/1000
          +" gapProbeUs="+(gapSample.finish()-gapSample.start())/1000);
 }

 // Resolve once for a new case renderer, never in a frame loop.
 static boolean direct3D(Frame player){return "DIRECT3D".equals(backend(player));}
 // Report a concrete API name only when the current window's layer is identifiable.
 // A missing host layer is not evidence of any particular software or GPU backend.
 static String backend(Frame player){return probeBackend(player,true);}
 // A pending cover can watch visibility without walking the component tree
 // again after a failed layer lookup. Null means visible, lookup skipped.
 static String probeBackend(Frame player,boolean inspectLayer){
  if(player==null)return "NO_WINDOW";
  if(!SwingUtilities.isEventDispatchThread())return "NOT_EDT";
  try{
   if(!player.isShowing())return "HIDDEN";
   if(!inspectLayer)return null;
   var layer=find(player,SkiaLayer.class);
   if(layer==null||!layer.isShowing())return "NO_LAYER";
   return layer.getRenderApi().name();
  }catch(RuntimeException|LinkageError unavailable){return "UNAVAILABLE";}
 }
 static boolean post(Frame player){return post(player,null);}
 private static boolean post(Frame player,CaseFrameRequest trace){
  if(player==null||!SwingUtilities.isEventDispatchThread()||!player.isShowing()
      ||(player.getExtendedState()&Frame.ICONIFIED)!=0)return false;
  try{
   var layer=find(player,SkiaLayer.class);
   if(layer==null||!layer.isShowing()||layer.getRenderDelegate()==null)return false;
   // A request only schedules work. On the pinned Direct3D backend the
   // scheduler has no early-record dispatcher. Never force a synchronous
   // paint, call the delegate or change the host's renderer or buffering.
   layer.needRender(false);
   if(trace!=null)try{trace.api=layer.getRenderApi().name();}
   catch(RuntimeException|LinkageError unavailable){/* A successful request stays successful. */}
   return true;
  }catch(RuntimeException|LinkageError unavailable){return false;}
 }

 // A popup or a second full-size surface makes guessing unsafe. Bound the
 // walk even if a host replaces its normal Compose window with a Swing tree.
 static <T extends Component> T find(Container root,Class<T> type){
  var search=new Search<>(type,root.getWidth()/2,root.getHeight()/2);
  return search.visit(root,0)?search.match:null;
 }
 private static final class Search<T extends Component> {
  final Class<T> type;
  final int minWidth,minHeight;
  int budget=96;
  T match;
  Search(Class<T> type,int w,int h){this.type=type;minWidth=w;minHeight=h;}
  boolean visit(Component node,int depth){
   if(--budget<0||depth>16)return false;
   if(!node.isVisible())return true;
   if(type.isInstance(node)){
    if(node.getWidth()<=minWidth||node.getHeight()<=minHeight)return true;
    if(match!=null)return false;
    match=type.cast(node);
   }else if(node instanceof Container container){
    for(int i=0;i<container.getComponentCount();i++)
     if(!visit(container.getComponent(i),depth+1))return false;
   }
   return true;
  }
 }
}
