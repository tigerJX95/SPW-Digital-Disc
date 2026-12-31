package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;
import static io.github.tigerjx95.spwcdprobe.DiscTransition.Phase.*;
import static io.github.tigerjx95.spwcdprobe.EntryTiming.PaperFace.*;

final class EntryTraceTest {
 private static long us(long n){return n*1000;}
 private static void check(boolean condition,String why){if(!condition)throw new AssertionError(why);}
 private static List<String> emit(EntryTiming t,EntryTiming.End end){
  var rows=new ArrayList<String>();t.emitTrace(end,rows::add);
  for(var s:rows)check(s.length()<1280&&!s.contains("\n"),"line cap");
  return rows;
 }
 private static EntryTiming replay(EntryTiming.Series series,boolean rc7){
  var t=series.beginCase(us(1000),GATEFOLD);
  long start=us(100_000);
  t.hostFrame(start,us(900_000));t.clock(start);
  t.trace().page="QUEUED";
  t.paint(OPENING,start,us(rc7?214:137),0,rc7?.204f:.194f,true,ROUND);
  long gap=us(rc7?86_897:61_255);
  for(int n=1;n<=(rc7?5:3);n++)t.clock(start+us(16_000*n));
  t.bridge();t.updated(start+us(29_655),us(10_000));t.drawRequested();t.retryRequested();t.drawRequested();
  t.hostFrame(start+us(rc7?86_253:61_241),us(900_000+(rc7?86_222:61_218)));
  var trace=t.trace();
  trace.page="READY";trace.prep=us(12);trace.tray=us(21);trace.disc=us(27);trace.lid=us(18);
  t.paint(OPENING,start+gap,us(rc7?184:104),0,rc7?.251f:.225f,true,PRINT);
  t.paint(OPENING,start+gap+us(9_000),us(111),0,.28f,true,PRINT);
  t.paint(OPENING,start+gap+us(109_000),us(101),0,.42f,true,PRINT);
  t.paint(OPEN,start+gap+us(119_000),us(100),0,1,true,null);
  check(series.finish(t)&&!series.finish(t),"sample must be completed only once");
  var lines=emit(t,EntryTiming.End.OPEN);
  check(lines.size()==7&&lines.get(0).contains("maxPaintGapUs=100000"),"larger later stall retained");
  String header=lines.get(1),cross=lines.get(3);
  check(header.contains("centerDraw=2 windowDraws=5 nearDraw=2"),header);
  check(header.contains("nearGe25ms=1 nearGe50ms=1 slowDraw=4 pageDraw=2"),header);
  check(header.contains(rc7?"nearFromBp=2040 nearToBp=2510 nearGapUs=86897 nearHostUs=86253":
      "nearFromBp=1940 nearToBp=2250 nearGapUs=61255 nearHostUs=61241"),header);
  check(cross.contains("bridges=1 requests=2 retry=true")&&cross.contains("page=READY prepUs=12 trayUs=21 discUs=27 lidUs=18"),cross);
  if(!rc7)check(cross.contains("stampUs=61218 hostAgeUs=14 ticks=3 timerUs=16000")&&
      cross.contains("pendingUs=31600 stepUs=10000 beforeUs=137 canvasUs=104"),cross);
  check(lines.get(4).contains("hostUs=-1 stampUs=-1")&&lines.get(4).contains("prepUs=-1 trayUs=-1 discUs=-1 lidUs=-1"),"stale counters");
  return t;
 }
 private static void repeatedAndInterrupted(){
  var s=new EntryTiming.Series();
  replay(s,true);replay(s,false);
  var fast=s.beginCase(us(1),JEWEL);
  fast.paint(OPENING,us(9000),us(90),0,.14f);
  fast.paint(OPENING,us(18000),us(120),0,.28f);
  fast.paint(OPEN,us(27000),us(110),0,1);
  check(s.complete(fast).contains("routeEntry=3"),"fast control suppressed");
  check(emit(fast,EntryTiming.End.OPEN).get(1).contains("nearGapUs=9000"),"whole interval skipped");
  var partial=s.beginCase(us(1),GATEFOLD);
  partial.paint(OPENING,us(5000),us(111),0,.194f,true,ROUND);
  partial.paint(OPENING,us(25000),us(142),0,.206f,true,RIM);
  var interrupted=emit(partial,EntryTiming.End.RETURN);
  check(interrupted.size()==3&&interrupted.get(0).contains("attempt=4 entry=0 from=primary result=RETURN")
      &&interrupted.get(0).contains("nearGe16_7ms=1 nearGe25ms=0")
      &&interrupted.get(2).contains("face=RIM"),"partial sample");
  var next=s.beginCase(us(1),GATEFOLD);
  next.paint(OPEN,us(10000),us(95),0,1);
  check(s.complete(next).contains("routeEntry=4"),"interruption consumed completed route");
  check(s.begin(us(1),false).trace()==null&&s.begin(us(1),true).trace()==null,"trace outside case");
  s.restart();check(!s.finish(partial),"stale generation");
 }
 private static void bounded(){
  var s=new EntryTiming.Series();
  var t=s.beginCase(us(9),GATEFOLD);
  long now=us(10);
  for(int n=1;n<=1000;n++){
   now+=us(n==155?58_000:n==650?90_000:4_000);
   t.trace().page=n<44?"QUEUED":"READY";
   t.paint(n==1000?OPEN:OPENING,now,us(111),0,n/1000f,true,n<205?ROUND:n<210?RIM:PRINT);
  }
  s.finish(t);
  var lines=emit(t,EntryTiming.End.OPEN);
  check(lines.size()==17&&lines.get(1).contains("centerDraw=210 windowDraws=12 nearDraw=155"),lines.get(1));
  for(int i=0;i<12;i++)check(lines.get(i+2).contains("sample=window draw="+(204+i)+" "),"ring order");
  check(lines.get(14).contains("sample=near draw=155")&&lines.get(15).contains("sample=slow draw=650")
     &&lines.get(16).contains("sample=page draw=44"),"lost outlier");
 }
 // Exercise the real presentation edge, without a trace flag or a separate package.
 @SuppressWarnings("unchecked")
 private static void defaultCapture(CdPageProbePlugin plugin)throws ReflectiveOperationException{
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var constructor=type.getDeclaredConstructor(CdPageProbePlugin.class);
  constructor.setAccessible(true);
  var visible=type.getDeclaredMethod("syncVisibility",boolean.class);visible.setAccessible(true);
  var primary=type.getDeclaredField("enteringFromPrimary");primary.setAccessible(true);
  var timing=type.getDeclaredField("entryTiming");timing.setAccessible(true);
  var settings=CdPageProbePlugin.class.getDeclaredField("displaySettings");settings.setAccessible(true);
  var state=(androidx.compose.runtime.MutableState<DiscSettings.Values>)settings.get(plugin);
  var d=state.getValue();
  for(var packaging:List.of(GATEFOLD,JEWEL)){
   var frame=constructor.newInstance(plugin);
   state.setValue(new DiscSettings.Values(50,d.front(),d.rotate(),d.appearance(),d.motionSpeed(),
       d.rotationSpeed(),d.lookupOrder(),d.trimCover(),d.albumStyles(),d.albumFramings(),
       DiscMotionStyle.JEWEL_CASE,packaging));
   primary.setBoolean(frame,true);
   visible.invoke(frame,true);
   var current=(EntryTiming)timing.get(frame);
   check(current.trace()!=null,"missing default primary case capture "+packaging);
   var changed=type.getDeclaredMethod("changeDuringEntry",EntryTiming.End.class);
   changed.setAccessible(true);
   var fieldMotion=type.getDeclaredField("motion");fieldMotion.setAccessible(true);
   var opening=(DiscTransition)fieldMotion.get(frame);
   opening.ready(1);
   changed.invoke(frame,EntryTiming.End.SOURCE);
   changed.invoke(frame,EntryTiming.End.TRACK);
   check(timing.get(frame)==current&&current.sourceChanges==1&&current.trackChanges==1,"case trace survived source and track");
   current.paint(OPENING,us(100)+System.nanoTime(),us(110),0,.20f);
   visible.invoke(frame,true);
   check(timing.get(frame)==current,"duplicate shown edge");
   visible.invoke(frame,false);
   visible.invoke(frame,true);
   check(((EntryTiming)timing.get(frame)).trace()==null,"playback bar must retain summary-only logging");
   var bar=(EntryTiming)timing.get(frame);opening.ready(1);
   long start=System.nanoTime();
   bar.paint(OPENING,start,100_000L,0,0);
   changed.invoke(frame,EntryTiming.End.SOURCE);changed.invoke(frame,EntryTiming.End.TRACK);
   check(timing.get(frame)==bar,"bar case timing survived replacement");
   bar.paint(OPENING,start+191_769_000L,210_000L,0,.21f);
   String summary=bar.summary(2);
   check(summary.contains("maxPaintGapUs=191769")&&summary.contains("sourceChanges=1 trackChanges=1"),"cross-source gap "+summary);
   opening.tick(5_000_000_000L);
   changed.invoke(frame,EntryTiming.End.SOURCE);
   check(timing.get(frame)==null,"no extension after opening");
   visible.invoke(frame,false);
  }
  state.setValue(d);
  check(d.motionStyle()==DiscMotionStyle.CLASSIC&&d.packaging()==JEWEL,"slide by default, jewel for case mode");
  var plain=constructor.newInstance(plugin);
  primary.setBoolean(plain,true);
  visible.invoke(plain,true);
  check(((EntryTiming)timing.get(plain)).trace()==null,"non-case entry must retain summary-only logging");
  visible.invoke(plain,false);
 }
 private static void file()throws Exception{
  var dir=Files.createTempDirectory("entry-trace");
  var log=dir.resolve("cd-sample.log");
  var previous=dir.resolve("cd-sample.previous.log");
  try{
   var plugin=new CdPageProbePlugin(new PluginContext("trace","candidate",dir.resolve("plugin.spmod").toString(),"test",Channel.Steam));
   var field=CdPageProbePlugin.class.getDeclaredField("logWriter");field.setAccessible(true);
   var writer=(ExecutorService)field.get(plugin);
   var send=CdPageProbePlugin.class.getDeclaredMethod("reportTrace",EntryTiming.class,EntryTiming.End.class);
   send.setAccessible(true);
   var t=replay(new EntryTiming.Series(),false);
   byte[] history=new byte[1024*1024-1500];
   java.util.Arrays.fill(history,(byte)'a');
   Files.write(log,history);
   send.invoke(plugin,t,EntryTiming.End.OPEN);
   writer.submit(()->{}).get(5,TimeUnit.SECONDS);
   var actual=Files.readAllLines(log);var expected=emit(t,EntryTiming.End.OPEN);
   check(java.util.Arrays.equals(history,Files.readAllBytes(previous)),"previous trace history lost");
   check(actual.size()==expected.size()&&Files.size(log)>1500&&Files.size(log)<256*1024,"batch split at rollover");
   for(int i=0;i<actual.size();i++)check(actual.get(i).endsWith(" "+expected.get(i)),"missing or cut diagnostic");
   check(actual.get(0).contains("casePagePrep=READY attempt=1"),"tail of summary");
   javax.swing.SwingUtilities.invokeAndWait(()->{
    try{defaultCapture(plugin);}
    catch(ReflectiveOperationException error){throw new AssertionError(error);}
   });
   writer.submit(()->{}).get(5,TimeUnit.SECONDS);
   var logs=Files.readAllLines(log);
   var hidden=logs.stream().filter(x->x.contains(" ENTRY_TRACE ")&&x.contains("result=HIDDEN")).toList();
   check(hidden.size()==2&&hidden.get(0).contains("packaging=GATEFOLD")
       &&hidden.get(1).contains("packaging=JEWEL"),"one trace per interrupted primary case");
   check(logs.stream().filter(x->x.contains(" ENTRY_FRAME ")&&x.contains("toBp=2000 ")).count()==2,
       "ordinary entry must deliver both cases to cd-sample.log");
  }finally{Files.deleteIfExists(log);Files.deleteIfExists(previous);Files.deleteIfExists(dir);}
 }
 public static void main(String[] args)throws Exception{
  repeatedAndInterrupted();bounded();file();
  System.out.println("PASS default case tracing, route selection, RC7/RC10 timings, interruption, 1000 draws and grouped rotation");
 }
}
