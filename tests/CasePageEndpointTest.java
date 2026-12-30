package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;

/** A rounded full-open page can be drawn before the host confirms the final phase. */
public final class CasePageEndpointTest {
 private static final long MS=1_000_000L;
 private static long reach(CaseLidBoundaryTest x,boolean bar)throws Exception{
  var h=x.h;
  var motion=x.motion;
  h.playing=false;h.timer();
  if(bar)motion.enterFromPlaybackBar();else motion.enter();
  motion.ready(h.now);
  x.set("suppressionApplied",true);
  long start=h.now;
  motion.tick(h.now=start+100*MS);x.painted();h.draw(true);
  check(!h.rotation.parked()&&(long)value(h.frame,"openEnd")==0,"partial page is not an endpoint");
  motion.tick(h.now=start+x.speed.duration(820*MS)-100_000);
  check(motion.phase()==DiscTransition.Phase.OPENING&&motion.pose().exposed()==1f
        &&motion.pose().centered()==0,"rounded full page before phase change");
  x.painted();h.draw(true);
  long drawn=h.now+100_000;
  check((long)value(h.frame,"openEnd")==drawn&&h.rotation.parked(),"hold from first full Canvas completion");
  return drawn;
 }
 private static void confirm(CaseLidBoundaryTest x,long lag,boolean bar)throws Exception{
  long drawn=reach(x,bar);
  var h=x.h;
  h.now=drawn+lag/2;h.draw(true);
  check((long)value(h.frame,"openEnd")==drawn,"duplicate paint cannot move the origin");
  h.now=drawn+lag-1;h.timer();
  check(h.rotation.parked(),"clock cannot release before phase confirmation");
  x.pageFrame(++h.now);
  check(x.motion.phase()==DiscTransition.Phase.OPEN,"phase confirmed");
  float angle=h.angle();h.playing=true;
  if(lag<80*MS){
   h.now=drawn+80*MS-1;h.timer();
   check(h.rotation.parked(),"one nanosecond before 80 ms");
   h.now++;
  }
  h.timer();
  check(h.rotation.spinning()&&h.angle()==angle,"release on first eligible tick, no catch-up");
  h.now+=20*MS;h.timer();h.draw(true);
  check(h.angle()>angle&&h.angle()-angle<.01f,"start from rest");
 }
 private static void switchSong(CaseLidBoundaryTest x)throws Exception{
  long drawn=reach(x,false);
  var h=x.h;
  method(h.type,"observe",String.class,DiscSettings.AlbumKey.class).invoke(h.frame,"track B",null);
  check((long)value(h.frame,"openEnd")==0&&value(h.frame,"drawnEntryPose")==null,"old song cannot authorize release");
  h.now=drawn+170*MS;h.timer();
  check(h.rotation.parked(),"no paint for current track");
  x.painted();h.draw(true);
  long fresh=h.now+100_000;
  x.pageFrame(h.now=fresh+20*MS);h.playing=true;
  h.now=fresh+80*MS-1;h.timer();check(h.rotation.parked(),"wait for new cover");
  h.now++;h.timer();check(h.rotation.spinning(),"fresh cover permits playback");
 }
 public static void main(String[] args)throws Exception{
  var dir=Files.createTempDirectory("spw-page-endpoint-");
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",dir.resolve("test.spmod").toString(),"1.20.0",Channel.Steam));
  var writer=(ExecutorService)value(plugin,"logWriter");
  try{
   for(var pack:DiscSettings.Packaging.values())for(var speed:DiscSpeed.values()){
    for(int lag:new int[]{8,16,34,79,80,125,431})for(boolean bar:new boolean[]{true,false})
     confirm(new CaseLidBoundaryTest(plugin,pack,speed),lag*MS,bar);
    switchSong(new CaseLidBoundaryTest(plugin,pack,speed));
    writer.submit(()->{}).get(10,TimeUnit.SECONDS);
   }
   var lines=Files.readAllLines(dir.resolve("cd-sample.log"));
   check(lines.stream().filter(s->s.contains("phase=OPEN_CONFIRM ")).count()==90,"one confirmation per opening");
   check(lines.stream().filter(s->s.contains("phase=OPEN_CONFIRM ageUs=431000 ")).count()==12,"late confirmation");
   check(lines.stream().filter(s->s.contains("phase=SPIN_RELEASE ageUs=80000 ")).count()==66,"short confirmations");
   check(lines.stream().filter(s->s.contains("phase=SPIN_RELEASE ageUs=431000 ")).count()==12,"no extra wait on a late callback");
   System.out.println("PASS 84 coalesced full-page sequences and 6 track changes, both entry routes, packages and three rates");
  }finally{
   writer.shutdown();writer.awaitTermination(10,TimeUnit.SECONDS);
   Files.deleteIfExists(dir.resolve("cd-sample.log"));Files.deleteIfExists(dir);
  }
 }
}
