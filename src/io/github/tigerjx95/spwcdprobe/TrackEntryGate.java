package io.github.tigerjx95.spwcdprobe;
import java.util.Objects;
/** Latest-song-only trailing debounce. Readiness cannot accumulate across songs. */
final class TrackEntryGate {
 static final long QUIET_NS=280_000_000L,READY_NS=120_000_000L;
 static final long PATTERN_QUIET_NS=96_000_000L,PATTERN_READY_NS=32_000_000L;
 static final long ROLLING_QUIET_NS=176_000_000L,ROLLING_READY_NS=64_000_000L;
 private boolean bound,pending,readySeen,burst,fast,rollingBurst;
 private String song;
 private Object readySource;
 private long changedAt,readyAt;
 boolean observe(String current,long now){
  if(!bound){bound=true;song=current;return false;}
  if(Objects.equals(song,current))return false;
  request(current,now);return true;
 }
 void request(String current,long now){
  burst=pending&&now-changedAt<QUIET_NS;
  bound=true;song=current;pending=true;changedAt=now;readySeen=false;readySource=null;
 }
 boolean ready(String current,Object source,boolean coverReady,boolean discReady,long now){
  return ready(current,source,coverReady,discReady,now,false);
 }
 boolean ready(String current,Object source,boolean coverReady,boolean discReady,long now,boolean patternReady){
  return ready(current,source,coverReady,discReady,now,patternReady,false);
 }
 boolean ready(String current,Object source,boolean coverReady,boolean discReady,long now,boolean patternReady,boolean rolling){
  if(!pending||!Objects.equals(song,current))return false;
  if(current==null||current.isBlank()||source==null||!coverReady||!discReady){readySeen=false;readySource=null;return false;}
  if(!readySeen||readySource!=source){readySource=source;readyAt=now;readySeen=true;}
  // Accelerate only the current, verified pressing. Continue to coalesce
  // repeated input and restart the stable-source clock on a replacement.
  rollingBurst=patternReady&&rolling&&burst;
  fast=patternReady&&(!burst||rollingBurst);
  long quiet=rollingBurst?ROLLING_QUIET_NS:fast?PATTERN_QUIET_NS:QUIET_NS;
  long stable=rollingBurst?ROLLING_READY_NS:fast?PATTERN_READY_NS:READY_NS;
  if(now-changedAt<quiet||now-readyAt<stable)return false;
  pending=false;readySeen=false;readySource=null;return true;
 }
 String timing(long now){
  return " fastPattern="+fast+" burst="+burst+" rollingBurst="+rollingBurst+" sourceWaitUs="+Math.max(0,readyAt-changedAt)/1000
      +" settleUs="+Math.max(0,now-readyAt)/1000+" totalUs="+Math.max(0,now-changedAt)/1000;
 }
 void reset(){bound=false;pending=false;fast=false;rollingBurst=false;burst=false;readySeen=false;song=null;readySource=null;}
}
