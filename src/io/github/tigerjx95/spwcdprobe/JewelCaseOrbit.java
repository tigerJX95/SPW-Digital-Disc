package io.github.tigerjx95.spwcdprobe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Perspective projection of the six outside faces of a closed jewel case. */
final class JewelCaseOrbit {
 static final float HEIGHT=.89f, DEPTH=.086f;
 // Allow a two-panel spread to fit vertically by scrolling out.
 static final float NEAR_ZOOM=.50f, FAR_ZOOM=1.45f;
 static final long ZOOM_NS=200_000_000L;
 static final float LATCH_POINT=.64f;
 static final long TRANSITION_NS=500_000_000L, MAX_FRAME_STEP_NS=34_000_000L;
 // The face is shorter than it is wide. Use a single physical margin on all four sides.
 private static final float INSERT_MARGIN=.0145f, INSERT_Y_MARGIN=INSERT_MARGIN/HEIGHT;
 static final Insert INSERT=new Insert(INSERT_MARGIN,INSERT_Y_MARGIN,1-INSERT_MARGIN,1-INSERT_Y_MARGIN);
 static final double CAMERA=3.8;
 private static final float DEFAULT_SIZE=.94f, HOME_SHARE=.92f;
 private static final double BOX_RADIUS=.5*Math.sqrt(1+HEIGHT*HEIGHT+DEPTH*DEPTH);
 // Maximum projected radius of the box's enclosing sphere as seen by this camera.
 static final double PROJECTED_RADIUS=BOX_RADIUS/Math.sqrt(1-Math.pow(BOX_RADIUS/CAMERA,2));
 private static final double RADIANS_PER_SIDE=2.9;
 private static final Point LIGHT=new Point(-.27,-.34,.90);
 // A nearly front-on view keeps a sliver of the spine without pitching the cover.
 static final Pose LATCHED=new Pose(1,0,0,0,1);
 static final Pose HOME=LATCHED.rotate(0,.17);
 private static final Face[] FACES=Face.values();
 private static final List<Panel> LATCHED_PANELS=List.copyOf(panels(LATCHED));
 private static final float LATCHED_WIDTH_PER_UNIT=2*LATCHED_PANELS.getFirst().project(1,1,1).x();

 record Point(double x,double y,double z){
  Point add(Point b){return new Point(x+b.x,y+b.y,z+b.z);}
  Point scale(double s){return new Point(x*s,y*s,z*s);}
  double dot(Point b){return x*b.x+y*b.y+z*b.z;}
  Point cross(Point b){return new Point(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
  double perspective(){return 1-z/CAMERA;}
 }
 record Insert(float left,float top,float right,float bottom){
  float width(){return right-left;}
  float height(){return bottom-top;}
 }
 static float gloss(Point normal){
  double reflection=Math.max(0,normal.dot(LIGHT));
  double grazing=1-Math.abs(normal.z());
  return (float)(.16+.57*Math.pow(reflection,7)+.27*grazing*grazing);
 }
 enum Face {
  FRONT(0,0,1, 1,0,0, 0,HEIGHT,0),
  BACK(0,0,-1, -1,0,0, 0,HEIGHT,0),
  SPINE(-1,0,0, 0,0,DEPTH, 0,HEIGHT,0),
  EDGE(1,0,0, 0,0,-DEPTH, 0,HEIGHT,0),
  TOP(0,-1,0, 1,0,0, 0,0,DEPTH),
  BOTTOM(0,1,0, 1,0,0, 0,0,-DEPTH);

  final Point normal,center,u,v;
  Face(int nx,int ny,int nz,double ux,double uy,double uz,double vx,double vy,double vz){
   normal=new Point(nx,ny,nz);
   center=new Point(nx*.5,ny*HEIGHT*.5,nz*DEPTH*.5);
   u=new Point(ux,uy,uz);
   v=new Point(vx,vy,vz);
  }
 }
 record Pose(double w,double x,double y,double z,float zoom){
  Pose fromLatch(float amount){
   if(amount<=0)return LATCHED;
   if(amount>=1)return this;
   // q and -q represent the same rotation. Use the shorter path from identity.
   double weight=Math.copySign(amount,w);
   double rw=1-amount+weight*w,rx=weight*x,ry=weight*y,rz=weight*z;
   double length=Math.sqrt(rw*rw+rx*rx+ry*ry+rz*rz);
   return new Pose(rw/length,rx/length,ry/length,rz/length,1+amount*(zoom-1));
  }
  Pose drag(float dx,float dy,float side){
   if(side<=0||!Float.isFinite(side)||!Float.isFinite(dx)||!Float.isFinite(dy)||(dx==0&&dy==0))return this;
   return rotate(-dy/side*RADIANS_PER_SIDE,dx/side*RADIANS_PER_SIDE);
  }
  Pose wheel(float scroll){
   if(!Float.isFinite(scroll)||scroll==0)return this;
   // Five detents from home to Fit and three across the smaller range
   // above home. Always start at the visible zoom, never a clamped overshoot.
   double steps=Math.copySign(Math.clamp(Math.abs(scroll),.08,4),scroll);
   double units=zoom<=1?(zoom-1)*5d/(1-NEAR_ZOOM):(zoom-1)*3d/(FAR_ZOOM-1);
   double next=Math.clamp(units-steps,-5d,3d);
   if(Math.abs(next)<1e-6)next=0;
   return withZoom((float)(1+next*(next<=0?(1-NEAR_ZOOM)/5d:(FAR_ZOOM-1)/3d)));
  }
  boolean sameRotation(Pose other){
   return other!=null&&w==other.w&&x==other.x&&y==other.y&&z==other.z;
  }
  Pose withZoom(float next){
   return next==zoom?this:new Pose(w,x,y,z,next);
  }
  Pose rotate(double pitch,double yaw){
   double angle=Math.hypot(pitch,yaw);
   if(angle==0)return this;
   double s=Math.sin(angle*.5)/angle, t=Math.cos(angle*.5), a=pitch*s,b=yaw*s;
   double rw=t*w-a*x-b*y,rx=t*x+a*w+b*z,ry=t*y-a*z+b*w,rz=t*z+a*y-b*x;
   double length=Math.sqrt(rw*rw+rx*rx+ry*ry+rz*rz);
   return new Pose(rw/length,rx/length,ry/length,rz/length,zoom);
  }
  Point turn(Point point){
   var axis=new Point(x,y,z);
   var t=axis.cross(point).scale(2);
   return point.add(t.scale(w)).add(axis.cross(t));
  }
 }
 // Interpolate from the actual view. Negating one quaternion selects
 // the short arc even when a drag has crossed the back of the case.
 record Reset(Pose start,Pose target,double angle,double sign,long duration){
  static Reset between(Pose a,Pose b){
   double dot=a.w*b.w+a.x*b.x+a.y*b.y+a.z*b.z;
   double angle=Math.acos(Math.min(1,Math.abs(dot)));
   if(angle<1e-7&&a.zoom==b.zoom)return null;
   double distance=Math.max(2*angle/Math.PI,Math.abs(a.zoom-b.zoom));
   return new Reset(a,b,angle,dot<0?-1:1,200_000_000L+Math.round(140_000_000L*distance));
  }
  Pose at(long elapsed){
   if(elapsed<=0)return start;
   if(elapsed>=duration)return target;
   float t=ease(elapsed/(float)duration);
   float zoom=start.zoom+t*(target.zoom-start.zoom);
   if(angle<1e-7)return start.withZoom(zoom);
   double inv=1/Math.sin(angle);
   double a=Math.sin((1d-t)*angle)*inv,b=sign*Math.sin(t*angle)*inv;
   return new Pose(a*start.w+b*target.w,a*start.x+b*target.x,
       a*start.y+b*target.y,a*start.z+b*target.z,zoom);
  }
 }
 record Closing(float progress,float scaleX,float scaleY,float centerY,float shadow,float latchedSize,float printRound){
  // Hold the round record in a square spread while the lid crosses it.
  // The existing fade under the closing board blends into the rectangular
  // orbit silhouette. The center, width, projection, clock and latch stay put.
  float paperHeight(){return paperHeight(false);}
  float paperHeight(boolean fullPrint){
   // With a large wheel zoom the destination can grow wider but shorter.
   // Ease back to the original height there to avoid overshooting the latch.
   float keepRound=fullPrint?printRound:1-shadow;
   if(keepRound==0||scaleX>=1)return scaleY;
   float difference=scaleX-scaleY;
   if(difference<=0)return scaleY;
   float round=ease(2*(1-scaleX)/difference);
   if(round==1&&keepRound==1)return scaleX;
   return scaleY+difference*round*keepRound;
  }
  static Closing at(float travel,float side,float latchedSize,float viewerCenterY){
   float progress=ease(1-travel/LATCH_POINT);
   float reshape=ease((.55f-progress)/.55f);
   // Move and resize together so the flattened lid reaches the viewer at the latch.
   float width=LATCHED_WIDTH_PER_UNIT*latchedSize/side;
   float centerY=(1-reshape)*side*.5f+reshape*viewerCenterY;
   // A full-bleed gatefold hides the disc later than the first hint
   // of a drop shadow. Blend in travel time, not the already eased
   // hinge angle, so the final change of aspect has two smooth ends.
   // The last .105 of travel begins at lid progress .072, inside
   // the .075 carrier fade. A visible record keeps its round profile.
   float printRound=ease((LATCH_POINT-travel)/.105f);
   return new Closing(progress,1+reshape*(width-1),1+reshape*(width*HEIGHT-1),
       centerY,ease((.18f-progress)/.18f),latchedSize,printRound);
  }
 }
 static float travel(long elapsed,float from,float target){
  if(from==target)return target;
  float t=Math.clamp(elapsed/(TRANSITION_NS*Math.abs(target-from)),0f,1f);
  return t==1f?target:from+(target-from)*t;
 }
 static float advance(long elapsed,float from,float target){
  return travel(Math.min(elapsed,MAX_FRAME_STEP_NS),from,target);
 }
 static Pose viewAt(float travel,Pose pose){
  return pose.fromLatch(ease((travel-LATCH_POINT)/(1-LATCH_POINT)));
 }
 // Wheel input received before latching changes the closing target as
 // well as the final pose. Do not undo that zoom as the yaw eases in.
 static Pose viewAt(float travel,Pose pose,float latchZoom){
  Pose view=viewAt(travel,pose);
  if(latchZoom==1||travel>=1)return view;
  float t=ease((travel-LATCH_POINT)/(1-LATCH_POINT));
  return view.withZoom(latchZoom+(pose.zoom()-latchZoom)*t);
 }
 static float ease(float amount){
  float t=Math.clamp(amount,0f,1f);
  return t*t*(3-2*t);
 }
 record ScreenPoint(float x,float y){}
 record Panel(Face face,Point center,Point u,Point v){
  /** On the opening edge, roof and base, start at the front lip and run along the closure. */
  Panel edgeFromFront(){
   return switch(face){
    case TOP->new Panel(face,center,v.scale(-1),u);
    case BOTTOM->new Panel(face,center,v,u);
    default->this;
   };
  }
  Point normal(){
   Point n=u.cross(v);
   return n.scale(1/Math.sqrt(n.dot(n)));
  }
  Point corner(int x,int y){return center.add(u.scale(x-.5)).add(v.scale(y-.5));}
  ScreenPoint project(int x,int y,float size){
   var point=corner(x,y);
   return new ScreenPoint((float)(size*point.x()/point.perspective()),(float)(size*point.y()/point.perspective()));
  }
  void write(float[] matrix,float side){
   Point origin=corner(0,0);
   matrix[0]=(float)u.x();matrix[1]=(float)u.y();matrix[3]=(float)(-u.z()/(side*CAMERA));
   matrix[4]=(float)v.x();matrix[5]=(float)v.y();matrix[7]=(float)(-v.z()/(side*CAMERA));
   matrix[10]=1;
   matrix[12]=(float)(origin.x()*side);matrix[13]=(float)(origin.y()*side);
   matrix[15]=(float)origin.perspective();
  }
 }
 static List<Panel> panels(Pose pose){
  var panels=new ArrayList<Panel>(3);
  for(Face face:FACES){
   Point normal=pose.turn(face.normal),center=pose.turn(face.center);
   if(normal.z()*CAMERA-normal.dot(center)>1e-8)
    panels.add(new Panel(face,center,pose.turn(face.u),pose.turn(face.v)));
  }
  panels.sort(Comparator.comparingDouble(p->p.center().z()));
  return panels;
 }
 record ViewScale(float home,float max){
  static ViewScale fit(float side,float width,float verticalRadius){
   // Reserve the same margin for every orientation, including diagonal corners.
   float limit=(float)(Math.min(width*.465,verticalRadius)/PROJECTED_RADIUS);
   float preferred=side*DEFAULT_SIZE;
   float max=Math.min(preferred*FAR_ZOOM,limit);
   return new ViewScale(Math.min(preferred,max*HOME_SHARE),max);
  }
  float at(float zoom){
   if(zoom<=1)return home*zoom;
   // Use the whole wheel range even in a short window with limited headroom.
   return home+(max-home)*(zoom-1)/(FAR_ZOOM-1);
  }
 }
 static List<Panel> latchedPanels(){return LATCHED_PANELS;}
 // At most three visible quads per rigid half. Keep the winding and
 // the exact same perspective as Panel.project, with no per-corner objects.
 static final class ShadowProjection {
  final float[][] outline=new float[6][8],drop=new float[6][8];
  void project(List<Panel> panels,float size,float side){
   float bottom=-Float.MAX_VALUE;
   for(int i=0;i<panels.size();i++){
    var panel=panels.get(i);
    float[] xy=outline[i];
    var mid=panel.center();var u=panel.u();var v=panel.v();
    for(int j=0;j<4;j++){
     double a=j==1||j==2?.5:-.5,b=j>=2?.5:-.5;
     double w=1-(mid.z()+a*u.z()+b*v.z())/CAMERA;
     xy[2*j]=(float)(size*(mid.x()+a*u.x()+b*v.x())/w);
     xy[2*j+1]=(float)(size*(mid.y()+a*u.y()+b*v.y())/w);
     bottom=Math.max(bottom,xy[2*j+1]);
    }
   }
   for(int i=0;i<panels.size();i++){
    float[] xy=outline[i],out=drop[i];
    for(int j=0;j<8;j+=2){
     float dy=xy[j+1]-bottom;
     out[j]=xy[j]+side*.020f+dy*.027f;
     out[j+1]=bottom+side*.010f+dy*.14f;
    }
   }
  }
 }
 // Observe one natural Canvas after restoring the full-open guard. Never
 // schedule a repaint. A paused viewer may have no sample for this opening.
 static final class FaceTail {
  private long start,id;
  void arm(long lid,long when){start=when;id=lid;}
  boolean pending(){return start!=0;}
  void clear(){start=id=0;}
  long take(long lid,long now,boolean sameView){
   long dt=now-start;
   boolean valid=pending()&&sameView&&lid==id&&dt>0&&dt<=2_000_000_000L;
   clear();
   return valid?dt/1000:-1;
  }
 }
 // Canvas and host intervals are independent of GPU presentation time.
 static final class Timing {
  private final String action;
  String action(){return action;}
  private long last,first,firstCanvas,gap,canvas;
  // Preserve all raw gaps. Also take a separate maximum after the intentional
  // hold. The largest raw gap may not be the largest moving-frame gap.
  private long activeFrom,activeGap;
  void afterHold(long origin){activeFrom=origin;}
  private int draws,limited;
  private final boolean discAction;
  private boolean discPending;
  private float previousDisc,discFrom,discTo;
  private int cachedFrames,gaps20ms,liftFrames,liftCachedFrames;
  private long hingeGap,alignGap,liftGap,moveGap,freeGap;
  private final String startLid;
  private final long clicked;
  private long detachUs=-1;
  // A timer can reach the final pose while the last Compose frame is still
  // outstanding. Hold only that subscription (never advance the pose twice).
  private long endAt,endDrawUs=-1;
  private boolean endFromTimer,endRetry,endStopped;
  void finalPose(long now,boolean fromTimer){
   if(discAction&&endAt==0){endAt=now;endFromTimer=fromTimer;}
  }
  boolean awaitingDiscPaint(){return endAt!=0&&endFromTimer&&endDrawUs<0&&!endStopped;}
  boolean retryFinal(long now){
   if(!awaitingDiscPaint())return false;
   timer(now);
   long delay=now-endAt;
   if(delay>=96_000_000L){endStopped=true;return false;}
   if(endRetry||delay<MAX_FRAME_STEP_NS)return false;
   endRetry=true;
   return true;
  }
  void finalCallback(long now){
   if(!awaitingDiscPaint())return;
   hostCallback(now);hostFrames++;
   endStopped=true;
  }
  private boolean merged;
  private String pattern="OFF";
  private long spinFirstUs=-1,spinVisibleUs=-1,spinMaxIntervalUs=-1;
  private String backdrop="NONE";
  private boolean earlyBacking;
  private String firstBacking="NONE";
  void backdrop(String state,boolean early){
   if("NONE".equals(firstBacking))firstBacking=state;
   earlyBacking|=early;
   if(!"HIT".equals(backdrop))backdrop=state;
  }
  private int spinPairs,spinMax,spinGap=-1;
  private float previousAngle;
  private boolean previousSpin;
  // Compare successive Canvas poses only. Never bridge an occluded tray.
  void spin(long now,float angle,boolean visible){
   int step=-1;
   if(visible&&spinVisibleUs<0)spinVisibleUs=(now-clicked)/1000;
   if(visible&&previousSpin){
    float delta=Math.abs(angle-previousAngle)%360f;
    step=Math.round(Math.min(delta,360f-delta)*1000);
    spinPairs++;
    if(step>0&&spinFirstUs<0)spinFirstUs=(now-clicked)/1000;
    if(step>spinMax){spinMax=step;spinMaxIntervalUs=(now-last)/1000;}
   }
   if(now-last>gap)spinGap=step;
   previousAngle=angle;
   previousSpin=visible;
  }
  void mergedAlignment(){merged=true;}
  void visiblePattern(String value){pattern=value;}
  String pattern(){return pattern;}
  private boolean cachedAtGap;
  private long unpainted,lastRetry,lastHostFrame,maxHostGap,maxTickGap,lastTimer,maxTimerGap;
  private int bridgedTicks,hostResumes;
  private int timerTicks,hostFrames,gapTimerTicks,gapHostFrames;
  private long previousPaint,gapPreviousPaint,gapCurrentPaint;
  // Attribute each interval to the paint that follows its last callback.
  // The host frame clock and the timer use different time origins.
  private long hostInterval,timerInterval,gapHostInterval,gapTimerInterval;
  private long lastCallback,callbackInterval,gapCallbackInterval,pendingSince,gapPendingUs=-1;
  CaseEarlySwing early,enterLid;
  CaseHingeTrace hingeTrace;
  CaseWaitProbe.Timeline waits;
  long callbackGap(){return callbackInterval;}
  private boolean timerStep,bridging;
  final CaseFrameRequest wake=new CaseFrameRequest();
  final CasePhaseTrace phases=new CasePhaseTrace();
  private long lastSent;
  private int accepted,coalesced,poseId,requestedPose;
  int rimDraws;
  private String flow="UNKNOWN";
  void flow(String setting){flow=setting;}
  String context(){return " flow="+flow+" drawRequests="+accepted+" drawMerged="+coalesced+" rimDraws="+rimDraws
      +(activeFrom==clicked?"":" activeGapUs="+activeGap/1000);}
  void emitPhases(String details,java.util.function.Consumer<String> write){
   phases.emit(action," flow="+flow+details,write);
  }
  boolean tryWake(long now){return tryWake(now,0);}
  boolean tryWake(long now,long delay){return wake.due(now,last,pendingSince,delay);}
  private String previousTray="NONE",tray="NONE",gapTrayFrom="NONE",gapTrayTo="NONE";
  private int edgeDraws;
  private long firstEdgeUs=-1;
  void tray(String state){tray=state;}
  // Keep a local peak even if a larger gap elsewhere wins the phase log.
  // These intervals run between Canvas starts. They are not GPU timings.
  private String edgePattern="NONE",paintedPattern;
  private boolean paintedStrip,afterEdge;
  private int edgePatterns,strips,firstEdgePm,edgeFromPm,edgeToPm;
  private long enterEdgeUs=-1,insideEdgeUs=-1,leaveEdgeUs=-1,afterEdgeUs=-1,insideHostUs=-1;
  void paintedEdge(String pattern,boolean strip){paintedPattern=pattern;paintedStrip=strip;}
  private void edgeInterval(long now,long interval,float lift){
   boolean edge="EDGE".equals(tray),wasEdge="EDGE".equals(previousTray);
   long us=interval/1000;
   if(afterEdge)afterEdgeUs=Math.max(afterEdgeUs,us);
   afterEdge=wasEdge&&!edge;
   if(afterEdge)leaveEdgeUs=Math.max(leaveEdgeUs,us);
   if(edge){
    if(edgeDraws++==0){firstEdgeUs=(now-clicked)/1000;firstEdgePm=Math.round(1000*lift);}
    if(paintedPattern!=null){
     edgePattern=paintedPattern;edgePatterns++;
     if(paintedStrip)strips++;
    }
    if(!wasEdge){
     if(draws>1)enterEdgeUs=Math.max(enterEdgeUs,us);
    }else if(us>insideEdgeUs){
     insideEdgeUs=us;
     insideHostUs=callbackInterval>0?callbackInterval/1000:-1;
     edgeFromPm=Math.round(1000*previousLift);edgeToPm=Math.round(1000*lift);
    }
   }
   paintedPattern=null;paintedStrip=false;
  }
  // Record only successful mounted pattern draws. Keep this independent
  // of the largest gap elsewhere, even if the tray was briefly hidden.
  private DiscSurfaceRaster.PatternPass facePass;
  private String paintedFace,facePattern="NONE";
  private boolean previousFace,previousSwing,firstFull;
  private int faceDraws,swingDraws,faceFirstPm,faceFromPm,faceToPm;
  private long faceEnterUs=-1,faceNextUs=-1,facePeakUs=-1,faceHostUs=-1,restoreUs=-1;
  void paintedFace(String pattern,DiscSurfaceRaster.PatternPass pass){
   paintedFace=pattern;facePass=pass;
  }
  private void faceInterval(long interval,float lift){
   firstFull=false;
   boolean face=facePass!=null&&"FACE".equals(tray);
   boolean swing=face&&facePass==DiscSurfaceRaster.PatternPass.SWING;
   if(face){
    facePattern=paintedFace;
    long us=interval/1000;
    if(faceDraws++==0){
     faceFirstPm=Math.round(lift*1000);
     if(draws>1)faceEnterUs=us;
    }
    if(swing)swingDraws++;
    if(previousFace){
     if(faceDraws==2)faceNextUs=us;
     if(us>facePeakUs){
      facePeakUs=us;
      faceHostUs=callbackInterval>0?callbackInterval/1000:-1;
      faceFromPm=Math.round(previousLift*1000);faceToPm=Math.round(lift*1000);
     }
    }
    if(previousSwing&&facePass==DiscSurfaceRaster.PatternPass.FULL&&lift==1f
        &&"OPEN".equals(action)&&restoreUs<0){
     restoreUs=us;firstFull=true;
    }
   }
   previousFace=face;previousSwing=swing;
   paintedFace=null;facePass=null;
  }
  boolean restoredFace(){return firstFull;}
  String faceSummary(boolean interrupted){
   if(faceDraws==0||!("OPEN".equals(action)||"CLOSE".equals(action)))return null;
   return "CASE_FACE action="+action+" end="+(interrupted?"INTERRUPTED":"DONE")+
       " faceDraws="+faceDraws+" painted="+facePattern+" swingDraws="+swingDraws+
       " firstPm="+faceFirstPm+" enterUs="+faceEnterUs+" nextUs="+faceNextUs+
       " peakUs="+facePeakUs+" hostUs="+faceHostUs+(facePeakUs<0?"":" fromPm="+faceFromPm+" toPm="+faceToPm)+
       " restoreUs="+restoreUs;
  }
  String edgeSummary(boolean interrupted){
   if(edgeDraws==0||!("OPEN".equals(action)||"CLOSE".equals(action)))return null;
   return "CASE_EDGE action="+action+" end="+(interrupted?"INTERRUPTED":"DONE")+
       " edgeDraws="+edgeDraws+" painted="+edgePattern+" patternDraws="+edgePatterns+" stripDraws="+strips+
       " firstPm="+firstEdgePm+" enterUs="+enterEdgeUs+" insideUs="+insideEdgeUs+
       " hostUs="+insideHostUs+(insideEdgeUs<0?"":" fromPm="+edgeFromPm+" toPm="+edgeToPm)+
       " leaveUs="+leaveEdgeUs+" nextUs="+afterEdgeUs;
  }
  private float previousTravel,gapFrom,gapTo,previousLift,liftFrom,liftTo;
  private final FramePacing.Cadence cadence=new FramePacing.Cadence();
  void displayHz(int hz){cadence.displayHz(hz);}
  private long paintBudget=MAX_FRAME_STEP_NS;
  void timer(long now){
   timerTicks++;
   if(lastTimer!=0){
    long interval=now-lastTimer;
    maxTimerGap=Math.max(maxTimerGap,interval);
    timerInterval=Math.max(timerInterval,interval);
   }
   lastTimer=now;
  }
  long bridgeDelay(){
   return lastHostFrame!=0&&!timerStep?cadence.bridgeDelay():MAX_FRAME_STEP_NS;
  }
  void bridge(){bridging=true;bridgedTicks++;}
  void hostCallback(long now){
   if(lastCallback!=0)callbackInterval=Math.max(callbackInterval,now-lastCallback);
   lastCallback=now;
  }
  // Keep the first travel update, even if several ticks feed one Canvas draw.
  void updated(long now){poseId++;if(pendingSince==0)pendingSince=now;}
  void discUpdated(long now){updated(now);discPending=true;}
  // A timer can fire several times before a single Canvas draw. Apply the
  // same motion limit to their total, even across a switch of frame clocks.
  long step(long elapsed,long frameNanos){
   // The host labels a frame before it calls individual listeners. Delays
   // in preceding UI work can otherwise produce a long step and a short
   // step even when the display cadence is regular. Only compare deltas:
   // Compose and System.nanoTime need not share a time origin.
   maxTickGap=Math.max(maxTickGap,elapsed);
   long consecutive=0;
   if(frameNanos!=0&&lastHostFrame!=0&&frameNanos>lastHostFrame){
    long interval=frameNanos-lastHostFrame;
    maxHostGap=Math.max(maxHostGap,interval);
    hostInterval=Math.max(hostInterval,interval);
    if(!timerStep)consecutive=interval;
    if(!timerStep&&interval>0&&interval<=MAX_FRAME_STEP_NS&&elapsed<=MAX_FRAME_STEP_NS)elapsed=interval;
   }
   // Include the entire host gap in diagnostics. Never replay an interval
   // that was already advanced by the timer.
   boolean firstBridge=frameNanos==0&&lastHostFrame!=0&&!timerStep;
   timerStep=frameNanos==0;
   if(!timerStep){
    hostFrames++;
    lastHostFrame=frameNanos;
    if(bridging){hostResumes++;bridging=false;}
   }

   // Hold the same allowance until a draw acknowledges it. In particular
   // a timer bridge and the resumed host callback cannot both consume it.
   if(unpainted==0){
    paintBudget=firstBridge?cadence.bridgeBudget(elapsed,MAX_FRAME_STEP_NS):MAX_FRAME_STEP_NS;
    if(consecutive>0)paintBudget=cadence.hostBudget(consecutive,paintBudget);
    else cadence.reset();
   }else if(firstBridge){
    // A bridge can arrive after an unacknowledged host update.
    // Never rewind it, and never add another complete recovery step.
    paintBudget=Math.max(unpainted,cadence.bridgeBudget(elapsed,paintBudget));
    cadence.reset();
   }else if(cadence.reference()!=0&&consecutive>2*cadence.reference()){
    // A late second callback without a timer must obey the same total.
    paintBudget=Math.max(unpainted,cadence.single(paintBudget));
    cadence.reset();
   }
   // During pickup and reseating the timer may have queued a disc
   // position that has not reached the Canvas when Compose resumes.
   // Bound the combined step, without slowing a single regular 30 Hz tick.
   if(discPending&&unpainted>0){
    long period=cadence.single(MAX_FRAME_STEP_NS);
    if(elapsed>period+period/2-unpainted)
     paintBudget=Math.min(paintBudget,Math.max(unpainted,period));
   }
   long step=Math.min(elapsed,paintBudget-unpainted);
   if(step<elapsed)limited++;
   unpainted+=step;
   return step;
  }
  boolean needsRedraw(long now){
   if(lastRetry!=0&&now-lastRetry<MAX_FRAME_STEP_NS)return false;
   lastRetry=now;
   // A posted Skia wake and a node invalidation are different requests.
   // Never skip the first invalidation or one for a newer pose. Collapse
   // only duplicate retries for a still-unpainted pose, with a watchdog.
   if(lastSent!=0&&requestedPose==poseId&&wake.awaitingPaint()&&now-lastSent<96_000_000L){
    coalesced++;return false;
   }
   lastSent=now;requestedPose=poseId;accepted++;
   return true;
  }
  void nodeUnavailable(){lastSent=0;}
  private String phase;
  Timing(String action,long now){this(action,now,0);}
  Timing(String action,long now,float travel){this(action,now,travel,0);}
  Timing(String action,long now,float travel,float lift){this(action,now,travel,lift,0);}
  Timing(String action,long now,float travel,float lift,float disc){
   startLid=lift==0?"CLOSED":lift==1?"OPEN":"PARTIAL";
   activeFrom=clicked=now;
   this.action=action;last=lastTimer=now;previousTravel=travel;previousLift=lift;
   discAction="TAKE".equals(action)||"RESEAT".equals(action);
   previousDisc=disc;
  }
  boolean discAction(){return discAction;}
  void paint(long now,long duration,String stage){
   paint(now,duration,stage,previousTravel);
  }
  void paint(long now,long duration,String stage,float travel){
   paint(now,duration,stage,travel,previousLift);
  }
  void paint(long now,long duration,String stage,float travel,float lift){
   paint(now,duration,stage,travel,lift,previousDisc,false);
  }
  void paint(long now,long duration,String stage,float travel,float lift,float disc,boolean cached){
   if(endAt!=0&&endDrawUs<0&&now>=endAt)endDrawUs=(now-endAt)/1000;
   unpainted=lastRetry=lastSent=0;discPending=false;
   long interval=now-last;
   activeGap=Math.max(activeGap,now-Math.max(last,activeFrom));
   if(cached)cachedFrames++;
   // Attribute each interval to its arriving pose, just like gapStage.
   if(detachUs<0&&"TAKE".equals(action)&&disc>JewelCaseDisc.ALIGN)detachUs=(now-clicked)/1000;
   if(discAction)switch(stage){
    case "HINGE" -> hingeGap=Math.max(hingeGap,interval);
    case "ALIGN" -> alignGap=Math.max(alignGap,interval);
    case "LIFT" -> {
     liftGap=Math.max(liftGap,interval);
     liftFrames++;
     if(cached)liftCachedFrames++;
    }
    case "MOVE" -> moveGap=Math.max(moveGap,interval);
    case "FREE" -> freeGap=Math.max(freeGap,interval);
   }
   if(interval>=20_000_000L)gaps20ms++;
   if(draws++==0){first=interval;firstCanvas=duration;}
   edgeInterval(now,interval,lift);
   faceInterval(interval,lift);
   if(interval>gap){gapTrayFrom=previousTray;gapTrayTo=tray;}
   wake.painted(last,now,interval>gap);
   phases.record(stage,last,interval,previousPaint,duration,callbackInterval,
       previousLift,lift,previousDisc,disc,previousTravel,travel,previousTray,tray,cached,wake);
   previousTray=tray;tray="NONE";
   if(interval>gap){
    gap=interval;phase=stage;gapFrom=previousTravel;gapTo=travel;liftFrom=previousLift;liftTo=lift;
    discFrom=previousDisc;discTo=disc;cachedAtGap=cached;
    gapTimerTicks=timerTicks;gapHostFrames=hostFrames;
    gapHostInterval=hostInterval;gapTimerInterval=timerInterval;
    gapCallbackInterval=callbackInterval;
    gapPendingUs=pendingSince!=0&&now>=pendingSince?(now-pendingSince)/1000:-1;
    gapPreviousPaint=previousPaint;gapCurrentPaint=duration;
   }
   previousPaint=duration;
   timerTicks=hostFrames=0;
   hostInterval=timerInterval=callbackInterval=pendingSince=0;
   previousTravel=travel;previousLift=lift;previousDisc=disc;
   canvas=Math.max(canvas,duration);
   last=now;
  }
  boolean entering(){return "ENTER".equals(action);}
  // Include completed fast round trips as the denominator in paired host
  // tests. Keep the existing thresholds and the first-entry sample.
  String completed(boolean firstEntry){
   String line=summary(firstEntry);
   boolean inspected=draws>0&&(discAction||"OPEN".equals(action)||"CLOSE".equals(action)||"RESET".equals(action));
   if(line!=null||!(entering()||"EXIT".equals(action)||inspected))return line;
   return "ORBIT_OK action="+action+" draws="+draws+" firstUs="+first/1000+
       " maxGapUs="+gap/1000+" gapStage="+phase+" maxCanvasUs="+canvas/1000+
       " maxHostGapUs="+maxHostGap/1000+" maxTimerGapUs="+maxTimerGap/1000
       +(discAction?" limitedTicks="+limited+" bridgedTicks="+bridgedTicks:"")+gapPaints();
  }
  String interrupted(){
   if(!discAction||draws==0)return null;
   return "ORBIT_INTERRUPTED action="+action+" draws="+draws+" maxGapUs="+gap/1000+" gapStage="+phase+gapPaints();
  }
  private String gapPaints(){
   return " beforeGapUs="+gapPreviousPaint/1000+" afterGapUs="+gapCurrentPaint/1000
       +" gapHostIntervalUs="+(gapHostInterval==0?-1:gapHostInterval/1000)
       +" gapTimerIntervalUs="+(gapTimerInterval==0?-1:gapTimerInterval/1000)
       +" gapHostCallbackUs="+(gapCallbackInterval==0?-1:gapCallbackInterval/1000)
       +" gapPendingUs="+gapPendingUs
       +("OPEN".equals(action)||"CLOSE".equals(action)||"HINGE".equals(phase)
         ?" liftFrom="+Math.round(1000*liftFrom)+" liftTo="+Math.round(1000*liftTo):"")
       +(discAction?" discFrom="+Math.round(1000*discFrom)+" discTo="+Math.round(1000*discTo)
          +" gaps20ms="+gaps20ms+" cachedFrames="+cachedFrames+" cachedAtGap="+cachedAtGap
          +" liftFrames="+liftFrames+" liftCachedFrames="+liftCachedFrames
          +" alignGapUs="+alignGap/1000+" liftGapUs="+liftGap/1000
          +" moveGapUs="+moveGap/1000+" freeGapUs="+freeGap/1000
          +" startLid="+startLid+" mergedAlign="+merged+" hingeGapUs="+hingeGap/1000
          +" detachUs="+detachUs+" endDrawUs="+endDrawUs+" endTimer="+endFromTimer+" endRetry="+endRetry
          +" backdrop="+backdrop+" earlyBacking="+earlyBacking+" firstBacking="+firstBacking:"")
       +wake.summary()
       +" gapTrayFrom="+gapTrayFrom+" gapTrayTo="+gapTrayTo
       +(edgeDraws==0?"":" edgeDraws="+edgeDraws+" firstEdgeUs="+firstEdgeUs)
       +(spinPairs==0?"":" spinPairs="+spinPairs+" spinFirstUs="+spinFirstUs
          +" spinMaxMilliDeg="+spinMax+" spinGapMilliDeg="+spinGap)
       +(spinVisibleUs<0?"":" spinVisibleUs="+spinVisibleUs+" spinMaxIntervalUs="+spinMaxIntervalUs);
  }
  String slow(){return summary(false);}
  String summary(boolean firstEntry){
   boolean slow=gap>=34_000_000L||canvas>=17_000_000L;
   if(!slow&&!(firstEntry&&entering()))return null;
   return (slow?"ORBIT_SLOW":"ORBIT_FIRST_ENTER")+" action="+action+" draws="+draws+" firstUs="+first/1000
       +" firstCanvasUs="+firstCanvas/1000+(firstEntry&&entering()?" firstEntry=true":"")
       +" maxGapUs="+gap/1000+" gapStage="+phase+" maxCanvasUs="+canvas/1000+" limitedTicks="+limited
       +" maxTickGapUs="+maxTickGap/1000+" maxHostGapUs="+maxHostGap/1000+" maxTimerGapUs="+maxTimerGap/1000
       +" bridgedTicks="+bridgedTicks+" hostResumes="+hostResumes
       +" gapTimerTicks="+gapTimerTicks+" gapHostFrames="+gapHostFrames
       +" travelFrom="+Math.round(1000*gapFrom)+" travelTo="+Math.round(1000*gapTo)+gapPaints();
  }
 }
 private JewelCaseOrbit(){}
}
