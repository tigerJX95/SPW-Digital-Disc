package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.geometry.Rect;
import androidx.compose.ui.graphics.Canvas;
import androidx.compose.ui.graphics.Paint;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import java.util.function.Consumer;

/**
 * One per presentation owner, reused on the UI thread. Only the flat, non-viewer
 * handoff is eligible. Never retain a Painter, bitmap, GraphicsLayer or a Canvas.
 * Each package changes one policy against the same RC38 rendering path.
 */
final class ClosedCoverPass {
 enum Policy { CONTROL, ISOLATE, BYPASS }
 static final Policy BUILD=Policy.ISOLATE;
 private final Policy trial;
 private final Consumer<String> log;
 private String api;
 private long entry,takeNs;
 private DiscSettings.Packaging box;
 private int seq,remaining;
 private boolean took,returned,blocked,firstSwing,returnSwing;
 private Paint ink;
 private Rect bounds;
 private float side;
 private boolean front,recorded,isolated,frontDone,mirrorDone;
 private String main,mirror;
 private long start,mainUs;

 ClosedCoverPass(Consumer<String> log){this(BUILD,log);}
 ClosedCoverPass(Policy trial,Consumer<String> log){this.trial=trial;this.log=log;}
 static boolean eligible(boolean caseLayout,boolean viewer,boolean spread,boolean discVisible,float travel,float lid){
  return caseLayout&&!viewer&&!spread&&discVisible&&travel==0f&&lid<=0f;
 }
 void reset(long id,DiscSettings.Packaging packaging){
  entry=id;box=packaging;api=null;seq=0;remaining=96;
  takeNs=0;blocked=took=returned=firstSwing=returnSwing=false;
 }
 void probe(java.awt.Frame window){
  if(api==null||switch(api){
   case "NO_WINDOW","NOT_EDT","HIDDEN","NO_LAYER","UNAVAILABLE","UNKNOWN" -> true;
   default -> false;
  })select(CaseFrameRequest.backend(window));
 }
 void select(String backend){api=backend;}
 Policy policy(){return "OPENGL".equals(api)?trial:Policy.CONTROL;}
 boolean active(){return "OPENGL".equals(api);}
 private String context(){
  return " entry="+entry+" atUs="+(takeNs==0?-1:(System.nanoTime()-takeNs)/1000)+" box="+box+" api="+api+" trial="+policy();
 }
 private void edge(String label,String details){
  if(remaining>0){remaining--;log.accept("CASE_EDGE event="+label+context()+" n="+seq+details);}
 }
 // Only events at the ownership boundary. Not a screen presentation timestamp.
 void owner(boolean suppressed,Object source){
  if(active()&&suppressed!=took){
   took=suppressed;blocked=false;
   if(suppressed&&takeNs==0)takeNs=System.nanoTime();
   edge(suppressed?"TAKE":"YIELD"," nativeSuppressed="+suppressed+" painter="+System.identityHashCode(source));
  }
 }
 void nativeSkipped(){
  if(active()&&took&&!blocked){blocked=true;edge("NATIVE_SKIPPED"," nativeSuppressed=true");}
 }
 void noSelection(boolean suppressed){
  if(active()&&suppressed&&remaining>0)edge("NO_SELECTION"," nativeSuppressed=true");
 }
 void hinge(boolean closing,long returnId){
  if(!active()||(closing?returnSwing:firstSwing))return;
  if(closing)returnSwing=true;else firstSwing=true;
  edge(closing?"HINGE_RETURN":"HINGE_OPEN"," return="+returnId);
 }
 void release(long returnId){
  if(active()&&takeNs!=0){
   took=false;returned=true;
   edge("RELEASE"," return="+returnId);
  }
 }
 void nativeDrawn(){
  if(returned){returned=false;edge("NATIVE_DRAWN"," nativeSuppressed=false");}
 }
 void begin(boolean painterOnly){
  seq++;start=System.nanoTime();mainUs=-1;
  front=isolated=frontDone=mirrorDone=false;
  main=mirror=painterOnly?"PAINTER":"DIRECT";
 }
 // Caller has already translated the closed sleeve into local coordinates.
 // No clip, scale, new draw request or manipulation of the reflection mask.
 void startMain(Canvas canvas,float size){
  if(policy()==Policy.ISOLATE&&Float.isFinite(size)&&size>0){
   if(ink==null)ink=ComposeHostBindings.paint();
   if(bounds==null||side!=size){side=size;bounds=new Rect(-2f,-2f,size+2f,size+2f);}
   canvas.saveLayer(bounds,ink);
   isolated=true;
  }
  front=true;
 }
 void endMain(Canvas canvas,boolean drawn){
  front=false;
  if(isolated)canvas.restore();
  frontDone=drawn;
  mainUs=(System.nanoTime()-start)/1000;
 }
 void mirrored(){mirrorDone=true;}
 // Called only from the existing printSleeve branch. The reflection still
 // owns its normal cache lookup, including the first record after a bypass.
 void paint(HandoffPrint print,DrawScope target,Object image,Object crop,float w,float h,PrintCommands commands)throws Exception{
  if(front&&policy()==Policy.BYPASS){main="BYPASS";commands.draw(target);return;}
  recorded=false;
  boolean ok=print.paint(target,image,crop,Math.round(w),Math.round(h),dest->{recorded=true;commands.draw(dest);});
  String path=ok?(recorded?"RECORD":"HIT"):"FALLBACK";
  if(front)main=path;else mirror=path;
  if(!ok)commands.draw(target);
 }
 void finish(DiscTransition.Phase phase,long returnId,Object painter,Object image,String source,
             boolean outgoing,boolean suppressed,boolean lyrics,boolean shrinkEnd){
  if(remaining<=0)return;
  remaining--;
  log.accept("CASE_COVER"+context()+" n="+seq+" phase="+phase+" return="+returnId+
    " nativeLyrics="+lyrics+" nativeSuppressed="+suppressed+" src="+source+
    " painter="+System.identityHashCode(painter)+" image="+System.identityHashCode(image)+
    " outgoing="+outgoing+" main="+(frontDone?main:"NONE")+" layer="+isolated+
    " mirror="+(mirrorDone?mirror:"NONE")+" shrinkEnd="+shrinkEnd+
    " mainEndUs="+mainUs+" passUs="+(System.nanoTime()-start)/1000);
 }
}
