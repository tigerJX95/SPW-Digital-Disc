package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.VinylPattern.*;

import java.util.Arrays;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Headless native stress test. A log entry after publication is the memory barrier. */
public final class PressingCacheProbe {
 private static Object field(Object owner,String name)throws Exception{
  var f=owner.getClass().getDeclaredField(name);
  f.setAccessible(true);
  return f.get(owner);
 }
 private static void require(boolean value,String message){
  if(!value)throw new AssertionError(message);
 }
 public static void main(String[] args)throws Exception{
  var reports=new LinkedBlockingQueue<String>();
  var caller=Thread.currentThread();
  var onCaller=new AtomicBoolean();
  var cache=DiscSurfaceRaster.patterns(reports::add,ready->{
   if(Thread.currentThread()==caller)onCaller.set(true);
  });
  var worker=field(cache,"factory");
  int[] colors={0x54c694,0x1c242c,0x749187,0xad191b,0xf9d678,0xf0bbc8};
  long[] same=new long[30*5];
  long[] changed=new long[30];
  Shape[] shapes={Shape.INK,Shape.AMBER,Shape.FIREWORKS,Shape.CLOUD,Shape.MARBLE,Shape.RAYS};
  Object common=null,second=null,last=null;
  try(cache){
   cache.warmPatternSurface(Shape.INK,colors[0]);
   for(int i=0;i<changed.length;i++){
    var shape=shapes[i%shapes.length];
    for(int j=0;j<colors.length;j++){
     var key=new Key(shape,colors[j]);
     cache.prepare(key);
     var message=reports.poll(10,TimeUnit.SECONDS);
     require(message!=null&&message.startsWith("VINYL_PATTERN_READY ")&&cache.ready(key,612),"missing or stale "+message);
     long us=Long.parseLong(message.split("elapsedUs=")[1]);
     var map=(byte[])field(worker,"density");
     require(map.length==1024*1024&&field(worker,"densityShape")==shape,"one active mask");
     if(j==0){
      require(last!=map,"another shape requires another template");
      changed[i]=us;
     }else{
      require(last==map,"recolor should retain the mask");
      same[i*5+j-1]=us;
     }
     last=map;
     if(common==null)common=field(worker,"polishedFinish");
     require(common!=null&&common==field(worker,"polishedFinish"),"replaced the polished surface");
     if(i==0)require(field(worker,"finish")==null,"unneeded original surface allocated");
     if(i==1&&j==0)second=field(worker,"finish");
     if(i>0)require(second!=null&&second!=common&&second==field(worker,"finish"),"replaced the original surface");
     for(int n=0;n<100;n++)cache.prepare(new Key(shape,colors[j]));
     require(reports.isEmpty(),"duplicate publication");
    }
   }
   require(field(worker,"backlitFinish")==null,"unused calibrated surface allocated");
   Object backlit=null;
   for(var key:new Key[]{new Key(Shape.AMBER,DiscSettings.VinylColor.AMBER.rgb()),
       new Key(Shape.CLOUD,DiscSettings.VinylColor.BLUE.rgb()),new Key(Shape.CLOUD,0x257df4)}){
    cache.prepare(key);
    String message=reports.poll(10,TimeUnit.SECONDS);
    require(message!=null&&message.startsWith("VINYL_PATTERN_READY ")&&cache.ready(key,612),"backlit surface not ready");
    if(backlit==null)backlit=field(worker,"backlitFinish");
    require(backlit!=null&&backlit!=common&&backlit!=second&&backlit==field(worker,"backlitFinish"),"calibrated cache reuse");
    require(field(field(cache,"ready"),"relief")== (key.lightRelief()?backlit:second),"stale light on recolor");
   }
   // Flood the serial worker, then force one final, unique color.
   for(int i=0;i<2000;i++)cache.prepare(new Key(shapes[i%6],i+100));
   Key target=new Key(Shape.INK,0x4cd598);
   cache.prepare(target);
   long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
   while(!cache.ready(target,800)&&System.nanoTime()<limit)Thread.sleep(3);
   require(cache.ready(target,800)&&!cache.ready(new Key(Shape.INK,100),800),"latest color must win");
   require(!onCaller.get(),"worker published on requester");
  }
  require(field(worker,"density")==null&&field(worker,"finish")==null&&field(worker,"polishedFinish")==null&&field(cache,"ready")==null&&field(worker,"backlitFinish")==null,"resources retained on close");
  Arrays.sort(same);Arrays.sort(changed);
  System.out.println("PASS 180 recolor publications, 3 calibrated switches, 18000 cache hits, 2000 overlapping requests and teardown");
  System.out.println("recolor medianUs="+same[75]+" p95Us="+same[142]+" changed medianUs="+changed[15]+" p95Us="+changed[28]);
 }
}
