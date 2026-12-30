package io.github.tigerjx95.spwcdprobe;

/** UI thread only. Time pending work, never the idle interval between user gestures. */
final class CaseDrawTiming {
 private static final long MS=1_000_000L;
 private long requested,panAt,started,lastStart,lastCost,lastLog,retryAt;
 private float side,x,y,zoom;
 private int moves,burst;
 private boolean recovering,fast;
 private String sample;
 long disc,scan;
 private long wait;
 private int inputs;
 private boolean moving;

 // Keep the newest position for every event. At most one explicit layer
 // invalidation is needed before the next draw (retry if a frame was lost).
 boolean pan(long now){
  if(requested==0)requested=now;
  panAt=now;
  if(moves++!=0&&now<retryAt)return false;
  retryAt=now+32*MS;
  return true;
 }
 void spin(long now){if(requested==0)requested=now;}
 void reset(){
  requested=panAt=lastStart=lastCost=retryAt=started=0;
  burst=moves=0;
  recovering=fast=false;
  sample=null;
 }
 void begin(long now,float width,BookletScans.View<?> page){
  started=now;
  disc=scan=0;
  wait=requested==0?0:Math.max(0,now-requested);
  requested=0;
  inputs=moves;moves=0;
  var focus=page==null?BookletViewport.FIT:page.focus();
  moving=inputs!=0&&focus.enlarged()&&width==side&&focus.zoom()==zoom&&(x!=focus.x()||y!=focus.y());
  float dx=(x-focus.x())*width*JewelCaseRenderer.SCAN_WIDTH;
  float dy=(y-focus.y())*width*JewelCaseRenderer.scanRoom(1);
  // Never trade quality for an idle redraw, a single move, a precise drag,
  // a late input, a wheel step, a page change, or a resized viewport.
  boolean rapid=moving&&dx*dx+dy*dy>=100&&now-panAt<=80*MS&&now-lastStart<=160*MS;
  burst=rapid?burst+1:0;
  fast=burst>=2&&(lastCost>=24*MS||wait>=32*MS||recovering);
  side=width;x=focus.x();y=focus.y();zoom=focus.zoom();lastStart=now;
  recovering=false;
 }
 // Only use a single source tap during a fast, overloaded drag when
 // there is close to one high-resolution source pixel per display pixel.
 boolean quick(boolean opaque,float scaleX,float scaleY){
  if(!fast||!opaque||!(scaleX>=1&&scaleY>=1&&scaleX<=1.75f&&scaleY<=1.75f))return false;
  recovering=true;
  retryAt=panAt+48*MS;
  return true;
 }
 boolean needsRefine(long now){
  if(!recovering||now<retryAt)return false;
  retryAt=now+100*MS;
  return true;
 }
 void end(long now,boolean reading){
  if(started==0)return;
  lastCost=now-started;
  if(lastCost<34*MS&&wait<64*MS)return;
  if(lastLog!=0&&now-lastLog<2_000*MS)return;
  lastLog=now;
  String stage=moving?"PAN":!reading?"SHEET":zoom>1?"ZOOM":"FIT";
  sample="CASE_SLOW stage="+stage+" side="+Math.round(side)+" zoom="+zoom+" inputs="+inputs+
      " waitUs="+wait/1000+" drawUs="+lastCost/1000+" discUs="+disc/1000+" scanUs="+scan/1000+
      " quick="+recovering;
 }
 String take(){String out=sample;sample=null;return out;}
}
