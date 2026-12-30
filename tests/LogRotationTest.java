package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Exercise the real writer against private temporary files, without changing log settings. */
final class LogRotationTest {
 private static final int LIMIT=1024*1024;
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static CdPageProbePlugin plugin(Path dir,Channel channel){
  return new CdPageProbePlugin(new PluginContext("log","test",dir.resolve("plugin.spmod").toString(),"test",channel));
 }
 private static void append(CdPageProbePlugin plugin,byte[] record)throws Exception{
  var write=CdPageProbePlugin.class.getDeclaredMethod("appendLog",byte[].class);
  write.setAccessible(true);
  write.invoke(plugin,(Object)record);
 }
 private static void report(CdPageProbePlugin plugin,String... messages)throws Exception{
  var send=CdPageProbePlugin.class.getDeclaredMethod("report",String.class);
  send.setAccessible(true);
  for(String message:messages)send.invoke(plugin,message);
  var field=CdPageProbePlugin.class.getDeclaredField("logWriter");
  field.setAccessible(true);
  ((ExecutorService)field.get(plugin)).submit(()->{}).get(5,TimeUnit.SECONDS);
 }
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("spw-log-");
  Path log=dir.resolve("cd-sample.log"),previous=dir.resolve("cd-sample.previous.log");
  try{
   var first=plugin(dir,Channel.Steam);
   byte[] old=new byte[256*1024];
   Arrays.fill(old,(byte)'a');
   Files.write(log,old);
   report(first,"TEST after upgrade");
   check(!Files.exists(previous)&&Files.readString(log).startsWith("a".repeat(old.length)),"RC42 history lost");

   byte[] tail="恰好写满\r\n".getBytes(UTF_8);
   byte[] filler=new byte[LIMIT-(int)Files.size(log)-tail.length];
   Arrays.fill(filler,(byte)'b');
   append(first,filler);
   append(first,tail);
   check(Files.size(log)==LIMIT&&!Files.exists(previous)&&Files.readString(log).endsWith(new String(tail,UTF_8)),"exact fit");
   byte[] full=Files.readAllBytes(log);
   var second=plugin(dir,Channel.MS);
   report(second,"TEST 甲","TEST 乙");
   var current=Files.readAllLines(log);
   check(Arrays.equals(full,Files.readAllBytes(previous)),"first backup");
   check(current.size()==2&&current.get(0).endsWith(" TEST 甲")&&current.get(1).endsWith(" TEST 乙"),"async order");

   byte[] next="新记录\n".getBytes(UTF_8);
   append(second,new byte[LIMIT-(int)Files.size(log)-next.length+1]);
   byte[] middle=Files.readAllBytes(log);
   append(second,next);
   check(Arrays.equals(middle,Files.readAllBytes(previous))&&Arrays.equals(next,Files.readAllBytes(log)),"one byte over");
   try(var paths=Files.list(dir)){check(paths.count()==2,"only one backup");}

   // Rotation may separate HOST_DETECTED from a short opening. Check that
   // a real queued summary still carries the run seen by the caller.
   var t=new JewelCaseOrbit.Timing("OPEN",1);
   t.tray("EDGE");t.paintedEdge("INK",true);t.paint(10_000_001L,100_000,"HINGE",1,.300f);
   t.tray("EDGE");t.paintedEdge("INK",true);t.paint(22_000_001L,140_000,"HINGE",1,.317f);
   t.tray("FACE");t.paintedFace("INK",DiscSurfaceRaster.PatternPass.SWING);
   t.paint(32_000_001L,100_000,"HINGE",1,.390f);
   t.tray("FACE");t.paintedFace("INK",DiscSurfaceRaster.PatternPass.FULL);
   t.paint(47_000_001L,140_000,"HINGE",1,1);
   var run=CdPageProbePlugin.class.getDeclaredField("pluginRun");run.setAccessible(true);run.set(second,"test46");
   var orbit=CdPageProbePlugin.class.getDeclaredMethod("reportOrbit",JewelCaseOrbit.Timing.class,
       DiscSettings.Packaging.class,long.class,boolean.class,boolean.class);
   orbit.setAccessible(true);
   orbit.invoke(second,t,DiscSettings.Packaging.JEWEL,7L,false,false);
   orbit.invoke(second,t,DiscSettings.Packaging.GATEFOLD,8L,false,false);
   orbit.invoke(second,t,DiscSettings.Packaging.JEWEL,9L,false,true);
   var follow=CdPageProbePlugin.class.getDeclaredMethod("reportFaceFollow",long.class,long.class);
   follow.setAccessible(true);
   follow.invoke(second,7L,86500L);
   report(second);
   var faces=Files.readAllLines(log).stream().filter(line->line.contains(" CASE_FACE ")).toList();
   check(faces.size()==2&&faces.getFirst().endsWith("lidId=7 pluginRun=test46")&&faces.getFirst().contains("swingDraws=1")
       &&faces.getFirst().contains("restoreUs=15000")&&faces.getLast().contains("end=INTERRUPTED")
       &&faces.getLast().endsWith("lidId=9 pluginRun=test46"),"independent pattern face logging "+faces);
   check(Files.readAllLines(log).getLast().endsWith("CASE_FACE_NEXT action=OPEN packaging=JEWEL lidId=7 nextUs=86500 pluginRun=test46"),
       "one independent tail sample");
   var edges=Files.readAllLines(log).stream().filter(line->line.contains(" CASE_EDGE ")).toList();
   check(edges.size()==2&&edges.getFirst().endsWith("lidId=7 pluginRun=test46")
       &&edges.getFirst().contains("stripDraws=2")&&edges.getFirst().contains("insideUs=12000")
       &&edges.getLast().contains("end=INTERRUPTED")&&edges.getLast().endsWith("lidId=9 pluginRun=test46"),
       "bounded clear case edge log including fast and interrupted views "+edges);

   // The same command-relative boundaries must survive the real async
   // writer, with the run that owned them even if the plugin restarts.
   final long base=1_000_000_000L;
   var entry=new JewelCaseOrbit.Timing("ENTER",base);
   entry.enterLid=new CaseEarlySwing(base,true);
   entry.waits=new CaseWaitProbe.Timeline(base);
   long gapStart=base+175_000_000L;
   var observation=new CaseWaitProbe(gapStart,false);observation.pose(.337f);
   observation.observe(gapStart,gapStart+40_402_000,gapStart+40_510_000,"WAITING","FLUSH");
   for(int[] row:new int[][]{{175000,3370},{318449,3770},{332000,4060},{351000,4530}}){
    long time=base+row[0]*1000L;
    float position=row[1]/10000f;
    observation.painted(time,entry.waits,position);
    entry.enterLid.travel(time,330000,143181000,position);
    entry.paint(time,330000,"LID",position);
   }
   observation.cancel();
   run.set(second,"test57");
   orbit.invoke(second,entry,DiscSettings.Packaging.JEWEL,11L,true,false);
   run.set(second,"anotherRun");
   report(second);
   var pair=Files.readAllLines(log).stream().filter(line->line.contains(" CASE_WAIT_GAP ")||line.contains(" CASE_RANGE ")).toList();
   check(pair.size()==2&&pair.stream().allMatch(line->line.contains("window=ENTER_LID")
     &&line.contains("peakStartUs=175000 peakEndUs=318449")&&line.endsWith("lidId=11 pluginRun=test57"))
     &&pair.stream().anyMatch(line->line.contains("earlyRender=FLUSH")),"queued viewer wait and GPU key "+pair);
   System.out.println("PASS RC57 matching viewer wait and range in the real log writer across a run change");

   var opened=new JewelCaseOrbit.Timing("OPEN",base);
   opened.early=new CaseEarlySwing(base);
   opened.waits=new CaseWaitProbe.Timeline(base);
   opened.hingeTrace=new CaseHingeTrace(base,CaseTrial.A);
   gapStart=base+449_471_000L;
   observation=new CaseWaitProbe(gapStart,false);observation.pose(.505f);
   observation.observe(gapStart,gapStart+40_402_000,gapStart+40_510_000,"WAITING","FLUSH");
   for(int[] row:new int[][]{{449471,5050},{517432,5327},{529800,5610}}){
    long time=base+row[0]*1000L;float pos=row[1]/10000f;
    observation.painted(time,opened.waits,pos);
    opened.early.paint(time,260000,67000000,JewelCaseHinge.assemble(JewelCaseOrbit.HOME,pos,0),true,true,2048,true,true);
    opened.hingeTrace.paint(time,260000,67000000,JewelCaseHinge.assemble(JewelCaseOrbit.HOME,pos,0),414,
        pos<.52f?CaseHingeTrace.FRONT:CaseHingeTrace.INSIDE,pos<.52f,CasePhaseTrace.SHADOW_CUT,"FACE",true,true);
    opened.paint(time,260000,"HINGE",1,pos);
   }
   observation.cancel();
   run.set(second,"test58");
   orbit.invoke(second,opened,DiscSettings.Packaging.JEWEL,12L,true,false);
   run.set(second,"nextRun");
   report(second);
   var half=Files.readAllLines(log).stream().filter(line->line.contains("window=HALF ")).toList();
   check(half.size()==2&&half.stream().allMatch(line->line.contains("maxGapUs=67961")
       &&line.contains("peakStartUs=449471 peakEndUs=517432")&&line.endsWith("lidId=12 pluginRun=test58"))
       &&half.stream().anyMatch(line->line.contains("cdFrom=HIT cdTo=HIT"))
       &&half.stream().anyMatch(line->line.contains("earlyRender=FLUSH")),"HALF writer correlation "+half);
   var hinge=Files.readAllLines(log).stream().filter(line->line.contains(" CASE_HINGE ")).toList();
   check(hinge.size()==1&&hinge.getFirst().contains("peakStartUs=449471 peakEndUs=517432")
      &&hinge.getFirst().contains("faceFrom=FRONT")&&hinge.getFirst().contains("faceTo=INSIDE")
      &&hinge.getFirst().endsWith("lidId=12 pluginRun=test58"),"complete hinge tail after restart");
   System.out.println("PASS RC59 correlated HALF gap, range, hinge and both endpoints through the async writer");

   // An occupied backup path must not turn a failed rotation into a truncation.
   Files.delete(previous);
   Files.createDirectory(previous);
   Files.write(log,full);
   var fallback=new ByteArrayOutputStream();
   var original=System.err;
   try(var capture=new PrintStream(fallback,true,UTF_8)){
    System.setErr(capture);
    report(second,"TEST blocked");
   }finally{System.setErr(original);}
   check(Files.isDirectory(previous)&&Arrays.equals(full,Files.readAllBytes(log)),"failed rotation erased data");
   check(fallback.toString(UTF_8).contains("TEST blocked"),"diagnostic fallback");
   Files.delete(previous);
   report(second,"TEST recovered");
   check(Arrays.equals(full,Files.readAllBytes(previous))&&Files.readString(log).contains(" TEST recovered"),"retry");
  }finally{
   try(var paths=Files.walk(dir)){
    for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);
   }
  }
  System.out.println("PASS 1 MiB logging, upgrade, exact fit, UTF-8, restart, ordered rotation, one backup and failure recovery");
 }
}
