package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.geometry.Rect;

/** Match the on-screen cover before the overlay enlarges and centers it. */
record CoverHandoff(float scale) {
 private static final float NATIVE_SMALL_COVER_CORNER_DP=12f;
 static final CoverHandoff FALLBACK=new CoverHandoff(DiscTransition.COVER_START_SCALE);
 record Translation(float x,float y) {
  private static final Translation ZERO=new Translation(0,0);
  boolean closeTo(Translation other){
   return other!=null&&Math.abs(x-other.x)<=.75f&&Math.abs(y-other.y)<=.75f;
  }
 }
 record ReturnFrame(ReturnAdjustment adjustment,Translation offset,float centerX,float centerY,float side) {
  static ReturnFrame painted(SelfDrawLayout plan,float scale,ReturnAdjustment adjustment,Translation offset){
   return new ReturnFrame(adjustment,offset,Math.round(plan.left())+plan.width()*.5f+offset.x(),
       Math.round(plan.top())+plan.side()*.5f+offset.y(),plan.side()*scale);
  }
  boolean matches(Rect bounds){
   return bounds!=null&&Math.abs(centerX-CoverHandoff.centerX(bounds))<=.75f
       &&Math.abs(centerY-CoverHandoff.centerY(bounds))<=.75f&&Math.abs(side-longestSide(bounds))<=.75f;
  }
 }
 record ReturnAdjustment(float x,float y,float sideDelta) {
  static final ReturnAdjustment ZERO=new ReturnAdjustment(0,0,0);
  boolean closeTo(ReturnAdjustment other){
   return Math.abs(x-other.x)<=.75f&&Math.abs(y-other.y)<=.75f
       &&Math.abs(sideDelta-other.sideDelta)<=.75f;
  }
 }

 /** Follow a settled native cover's position and small changes in its long side. */
 static final class ReturnPosition {
  private static final long ADJUST_NS=80_000_000L;
  private static final long CASE_QUIET_NS=64_000_000L;
  // Leave time for two matching samples, the full adjustment and one
  // additional sample even at the largest visible case step.
  static final long CASE_PROBE_LEAD_NS=Math.max(ADJUST_NS,CASE_QUIET_NS)+3*DiscTransition.MAX_CASE_DRAW_STEP_NS;
  private Rect previousNative,quietBounds;
  private ReturnAdjustment measured,from=ReturnAdjustment.ZERO,target=ReturnAdjustment.ZERO;
  private long started,quietSince,lastProbe;
  private Rect probeOrigin;
  private boolean probePrimary;
  // After two actual matching measurements, continue animating every
  // frame but avoid another full native image walk until the next probe.
  // A page swap, resized slot or final handoff always requires fresh data.
  boolean caseProbeDue(Rect origin,boolean primary,boolean finished,long now){
   if(!finished&&stable()&&origin!=null&&origin.equals(probeOrigin)&&primary==probePrimary
       &&now>=lastProbe&&now-lastProbe<48_000_000L)return false;
   lastProbe=now;probeOrigin=origin;probePrimary=primary;
   return true;
  }

  ReturnAdjustment observe(Rect origin,Rect nativeBounds,long now){
   ReturnAdjustment current=adjustment(now);
   if(origin==null||nativeBounds==null||!within(quietBounds,nativeBounds,.75f)){
    quietBounds=origin==null?null:nativeBounds;quietSince=now;
   }
   measured=origin!=null&&within(previousNative,nativeBounds,.75f)?new ReturnAdjustment(
       centerX(nativeBounds)-centerX(origin),centerY(nativeBounds)-centerY(origin),
       longestSide(nativeBounds)-longestSide(origin)):null;
   previousNative=nativeBounds;
   if(measured!=null&&!target.closeTo(measured)){
    from=current;target=measured;started=now;
   }
   return current;
  }

  boolean stable(){return measured!=null;}
  boolean aligned(ReturnAdjustment published){return measured!=null&&published.closeTo(measured);}
  boolean caseReady(ReturnAdjustment published,long now){
   return quietBounds!=null&&now-quietSince>=CASE_QUIET_NS&&aligned(published);
  }
  void reset(){
   lastProbe=0;probeOrigin=null;
   previousNative=quietBounds=null;measured=null;from=target=ReturnAdjustment.ZERO;started=quietSince=0;
  }

  ReturnAdjustment adjustment(long now){
   if(from.equals(target)||now-started>=ADJUST_NS)return target;
   float t=Math.max(0,(float)((double)(now-started)/ADJUST_NS));
   float eased=t*t*(3-2*t);
   return new ReturnAdjustment(from.x()+(target.x()-from.x())*eased,
       from.y()+(target.y()-from.y())*eased,from.sideDelta()+(target.sideDelta()-from.sideDelta())*eased);
  }
 }

 static boolean visibleOrigin(Rect bounds,float viewportWidth,float viewportHeight){
  return bounds!=null&&bounds.getWidth()>0&&bounds.getHeight()>0
      &&bounds.getLeft()>=-1&&bounds.getTop()>=-1
      &&bounds.getRight()<=viewportWidth+1&&bounds.getBottom()<=viewportHeight+1;
 }

 // localBoundingBoxOf includes the host's animated graphics-layer scale.
 // LayoutNode width × height is the unscaled image slot, in the same physical pixels.
 static boolean atLayoutSize(Rect bounds,long layoutArea){
  if(bounds==null||layoutArea<=0)return false;
  double width=bounds.getWidth(),height=bounds.getHeight();
  return Math.abs(width*height-layoutArea)<=width+height+1;
 }

 static Rect caseReturnOrigin(Rect captured,long layoutArea,float width,float height,float density){
  if(atLayoutSize(captured,layoutArea)&&visibleOrigin(captured,width,height))return captured;
  var primary=SelfDrawLayout.fit(width,height,density,false,0);
  if(primary.side()<=0)return null;
  float centerY=Math.round(primary.top())+primary.side()*.5f;
  if(captured!=null&&layoutArea>0&&captured.getWidth()>0&&captured.getHeight()>0){
   // An outgoing crossfade can shrink and raise the visible cover independently
   // of its slot. Restore its measured area and use the primary pane's centerline.
   float factor=(float)Math.sqrt(layoutArea/((double)captured.getWidth()*captured.getHeight()));
   var restored=centeredRect(centerX(captured),centerY,captured.getWidth()*factor,captured.getHeight()*factor);
   if(visibleOrigin(restored,width,height))return restored;
  }
  // Leave room for the short final correction to the measured cover.
  float side=primary.side()+16*density;
  return centeredRect(width*.25f+8*density,centerY,side,side);
 }

 private static Rect centeredRect(float x,float y,float width,float height){
  return new Rect(x-width*.5f,y-height*.5f,x+width*.5f,y+height*.5f);
 }

 // A track transition can leave the clicked cover temporarily scaled down
 // and raised. Allow the settled primary slot to grow around that origin,
 // while excluding the outgoing centered cover and the native reflection.
 static boolean matchesReturnSlot(Rect origin,Rect bounds){
  float originalSide=longestSide(origin);
  float growth=longestSide(bounds)-originalSide;
  float maxDrift=Math.max(8,Math.min(24,originalSide*.04f));
  float maxShrink=Math.max(8,Math.min(16,originalSide*.025f));
  float extra=Math.max(0,growth);
  return growth>=-maxShrink&&growth<=originalSide*.5f
      &&Math.abs(centerX(origin)-centerX(bounds))<=maxDrift+extra*.25f
      &&Math.abs(centerY(origin)-centerY(bounds))<=maxDrift+extra;
 }

 // A tilted image's projected rectangle can be wider than its slot. Only
 // use the actual, unchanged layout to correct that specific shrink. The
 // caller also requires the same decoded painter on the leading side.
 static boolean matchesRestoredLayout(Rect click,long clickedArea,Rect live,long liveArea){
  if(click==null||clickedArea<=0||clickedArea!=liveArea||atLayoutSize(click,clickedArea)
      ||!atLayoutSize(live,liveArea))return false;
  float dw=click.getWidth()-live.getWidth(),dh=click.getHeight()-live.getHeight();
  if(dw< -1||dh< -1||dw>live.getWidth()*.06f||dh>live.getHeight()*.06f)return false;
  return matchesReturnSlot(centeredRect(centerX(click),centerY(click),live.getWidth(),live.getHeight()),live);
 }

 static boolean matchesPlaceholderSlot(Rect origin,Rect bounds){
  float side=longestSide(bounds),expected=longestSide(origin);
  return Math.min(bounds.getWidth(),bounds.getHeight())>=side*.90f
      &&side>=expected*.80f&&side<=expected*1.22f
      &&Math.abs(centerX(origin)-centerX(bounds))<=expected*.18f
      &&Math.abs(centerY(origin)-centerY(bounds))<=expected*.30f;
 }

 private static boolean within(Rect original,Rect current,float tolerance){
  return original!=null&&current!=null&&Math.abs(original.getLeft()-current.getLeft())<=tolerance
      &&Math.abs(original.getTop()-current.getTop())<=tolerance
      &&Math.abs(original.getRight()-current.getRight())<=tolerance
      &&Math.abs(original.getBottom()-current.getBottom())<=tolerance;
 }

 private static float centerX(Rect bounds){return (bounds.getLeft()+bounds.getRight())*.5f;}
 private static float centerY(Rect bounds){return (bounds.getTop()+bounds.getBottom())*.5f;}

 private static float longestSide(Rect bounds){return Math.max(bounds.getWidth(),bounds.getHeight());}

 static CoverHandoff fromSlot(Rect bounds,float side,float sideDelta){
  return new CoverHandoff((longestSide(bounds)+sideDelta)/side);
 }

 static Translation translationFrom(Rect bounds,SelfDrawLayout plan){
  float x=centerX(bounds)-Math.round(plan.left())-plan.width()*.5f;
  float y=centerY(bounds)-Math.round(plan.top())-plan.side()*.5f;
  return new Translation(x,y);
 }

 static Translation translationAt(Translation origin,ReturnAdjustment adjustment,float remaining){
  return origin==null||remaining<=0?Translation.ZERO:
      new Translation((origin.x()+adjustment.x())*remaining,(origin.y()+adjustment.y())*remaining);
 }

 static CoverHandoff from(Rect nativeBounds,float side,float aspect){
  if(nativeBounds==null)return FALLBACK;
  float scale=Math.min(nativeBounds.getWidth()/RootRenderer.fittedWidth(side,aspect),
      nativeBounds.getHeight()/RootRenderer.fittedHeight(side,aspect));
  if(!Float.isFinite(scale)||scale<=0)return FALLBACK;
  return new CoverHandoff(scale);
 }

 // The Canvas transform scales the clip with the cover. Convert the target
 // on-screen radius back to local pixels so the handoff matches at any scale.
 static float coverCornerRadius(float scale,float density){
  return NATIVE_SMALL_COVER_CORNER_DP*density/scale;
 }

 float animatedScale(float remaining){return 1+(scale-1)*remaining;}
}
