package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;

/** Optional, deterministic interaction and refresh cadence sweeps. No sleeping. */
public final class CaseLidStressTest {
 enum Action { LEAVE_ENTRY, CLOSE, TAKE, EXIT, SWITCH_TRACK, REOPEN, TAKE_DURING_CLOSE, EXIT_DURING_CLOSE }
 private static final long M = 1_000_000;
 private static void settle(LidSpinSequenceTest h)throws Exception{
  for(int i=0;i<180&&h.moving();i++){h.tick();h.draw(true);}
  check(!h.moving(),"animation timeout");
  for(int i=0;i<20;i++){h.tick();h.draw(true);}
  check(value(h.frame,"fold")==null&&(long)value(h.frame,"openEnd")==0,"stray wait");
 }
 private static void delay(LidSpinSequenceTest h,long ms)throws Exception{
  if(ms==0)return;
  h.now+=ms*M;
  method(h.type,"advanceOrbit",long.class).invoke(h.frame,h.now);
  h.timer(); h.draw(true);
 }
 private static void interruptions(CdPageProbePlugin plugin,ExecutorService writer)throws Exception{
  int n=0;
  for(var pack:DiscSettings.Packaging.values()) for(var speed:DiscSpeed.values()){
   for(int ms:new int[]{0,1,16,32,33,34,48,79,80,81,120,431}){
    for(var action:Action.values()){
     try{
      var h=new LidSpinSequenceTest(plugin,pack,speed);
      h.draw(true);
      h.command("showOrbit",true);
      if(action==Action.LEAVE_ENTRY){
       delay(h,ms);h.command("showOrbit",false);settle(h);
       check(h.read("orbitTravel")==0&&h.rotation.spinning(),"automatic fold canceled");
      }else{
       h.advanceHeld(h.angle(),false); h.command("toggleHinge",true);
       h.advanceHeld(h.angle(),false);
       if(action==Action.CLOSE||action==Action.TAKE||action==Action.EXIT||action==Action.SWITCH_TRACK){
        delay(h,ms);
        if(action==Action.CLOSE){
         h.command("toggleHinge",false);settle(h);
         check(h.read("orbitLift")==0&&h.rotation.parked()&&!h.rotation.spinning(),"late spin after close");
        }else if(action==Action.TAKE){
         h.command("toggleDisc",true);settle(h);
         check(h.read("discTravel")==1&&h.rotation.spinning(),"take from wait");
        }else if(action==Action.EXIT){
         h.command("showOrbit",false);settle(h);
         check(h.read("orbitTravel")==0&&h.rotation.spinning(),"exit from wait");
        }else{
         method(h.type,"observe",String.class,DiscSettings.AlbumKey.class).invoke(h.frame,"next track",null);
         if(ms<=80){
          h.now+=500*M;h.timer();check(h.rotation.parked(),"spin authorized by stale track");
          h.draw(true);h.now+=80*M;h.timer();check(h.rotation.parked(),"new track drawn 79.9ms");
         }
         settle(h);check(h.rotation.spinning(),"new track recovery");
        }
       }else{
        settle(h);check(h.rotation.spinning(),"playing");float anchor=h.angle();
        h.command("toggleHinge",false);delay(h,ms);
        if(ms<=33)check(h.read("orbitLift")==1&&h.angle()==anchor,"premature close");
        if(action==Action.REOPEN)h.command("toggleHinge",true);
        if(action==Action.TAKE_DURING_CLOSE)h.command("toggleDisc",true);
        if(action==Action.EXIT_DURING_CLOSE)h.command("showOrbit",false);
        settle(h);
        check(h.rotation.spinning(),"spin recovery");
        check(action==Action.EXIT_DURING_CLOSE?h.read("orbitTravel")==0:h.read("orbitLift")==1,"canceled close");
        check(h.read("discTravel")==((action==Action.TAKE_DURING_CLOSE)?1:0),"pickup destination");
       }
      }
      n++;
     }catch(AssertionError|Exception ex){throw new AssertionError(pack+" "+speed+" action "+action+" at "+ms+"ms",ex);}
    }
    writer.submit(()->{}).get(10,TimeUnit.SECONDS);
   }
  }
  System.out.println("PASS "+n+" interrupted sequences with 2 cases, 3 rates, 8 actions, 12 offsets");
 }
 private static void cadence(CdPageProbePlugin plugin,ExecutorService writer)throws Exception{
  int runs=0;
  for(int hz:new int[]{30,60,75,90,100,120,144,165,240}){
   long interval=Math.round(1e9/hz),min=Long.MAX_VALUE,max=0,minSpin=Long.MAX_VALUE,maxSpin=0,minClose=Long.MAX_VALUE,maxClose=0;
   for(var pack:DiscSettings.Packaging.values())for(var speed:DiscSpeed.values())for(int phase=0;phase<16;phase++){
    var h=new LidSpinSequenceTest(plugin,pack,speed);
    var advance=method(h.type,"advanceOrbit",long.class,long.class);
    h.draw(true);h.command("showOrbit",true);h.advanceHeld(h.angle(),false);
    h.command("toggleHinge",true);long origin=h.now;
    float a=h.angle();
    long refresh=h.now+interval,timer=h.now+phase*M,paint=0,release=0,first=0,close=0;
    for(int i=0;i<2000;i++){
     if(timer<=refresh){
      h.now=timer;timer+=16*M;h.timer();
      if(release==0&&h.rotation.spinning()){
       check(paint!=0&&h.now-paint>=80*M&&h.now-paint<96*M,"release window");
       release=h.now;
      }
     }else{
      h.now=refresh;refresh+=interval;
      advance.invoke(h.frame,h.now,h.now-origin);
      if(close!=0&&h.read("orbitLift")<1){
       long lead=h.now-close;
       check(lead>=33*M&&lead<=33*M+interval,"close window");
       minClose=Math.min(minClose,lead);maxClose=Math.max(maxClose,lead);
       break;
      }
      h.draw(true);
      if(h.read("orbitLift")==1f&&paint==0)paint=h.now+100000;
      if(release==0)check(h.angle()==a,"pending spin");
      if(first==0&&h.angle()!=a){
       first=h.now;
       check(first>release&&first>paint+80*M,"no premature frame");
      }
      if(close==0&&first!=0&&h.now-first>=300*M){
       h.command("toggleHinge",false);close=h.now;
      }
     }
     check(i<1999,"finite motion");
    }
    check(paint!=0&&first!=0&&close!=0,"complete");
    min=Math.min(min,release-paint);max=Math.max(max,release-paint);
    minSpin=Math.min(minSpin,first-paint);maxSpin=Math.max(maxSpin,first-paint);
    runs++;
   }
   System.out.printf("%d Hz: timer release %.3f..%.3f first drawn step %.3f..%.3f first moving fold %.3f..%.3f ms%n",hz,min/1e6,max/1e6,minSpin/1e6,maxSpin/1e6,minClose/1e6,maxClose/1e6);
   writer.submit(()->{}).get(10,TimeUnit.SECONDS);
  }
  System.out.println("PASS "+runs+" sequences: synthetic 16 ms playback clock, 16 offsets, two materials, three speeds");
 }
 public static void main(String[] args)throws Exception{
  var dir=Files.createTempDirectory("spw-lid-stress-");
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",dir.resolve("test.spmod").toString(),"1.20.0",Channel.Steam));
  var writer=(ExecutorService)value(plugin,"logWriter");
  try{
   interruptions(plugin,writer);
   cadence(plugin,writer);
  }finally{
   writer.shutdown();writer.awaitTermination(10,TimeUnit.SECONDS);
   Files.deleteIfExists(dir.resolve("cd-sample.log"));
   Files.deleteIfExists(dir.resolve("cd-sample.previous.log"));
   Files.deleteIfExists(dir);
  }
 }
}
