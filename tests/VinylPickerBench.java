package io.github.tigerjx95.spwcdprobe;

import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import javax.swing.SwingUtilities;
import static io.github.tigerjx95.spwcdprobe.DiscSettingsTest.check;
import static io.github.tigerjx95.spwcdprobe.VinylPickerTest.*;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.Shape;

/** Optional headless diagnostic. Do not use these timings as a Windows frame-rate assertion. */
public class VinylPickerBench {
 private static void print(String name,long[] ns){
  Arrays.sort(ns);
  System.out.printf(Locale.ROOT,"%s n=%d p50=%.3f p95=%.3f max=%.3f ms%n",name,ns.length,
    ns[(ns.length-1)/2]/1e6,ns[(int)Math.ceil(.95*ns.length)-1]/1e6,ns[ns.length-1]/1e6);
 }
 private static void surfaces()throws Exception{
  var cover=fixture();
  long[] all=new long[840];
  int next=0;
  for(Shape shape:new Shape[]{null,Shape.MARBLE,Shape.RAYS,Shape.FIREWORKS,Shape.AMBER,Shape.CLOUD,Shape.INK}){
   long before=System.nanoTime();
   var renderer=new VinylPreview(cover,shape,DiscSettings.PATTERN_TRANSPARENCY);
   double load=(System.nanoTime()-before)/1e6;
   try{
    var buffers=Collections.newSetFromMap(new IdentityHashMap<BufferedImage,Boolean>());
    long[] ns=new long[120];
    for(int i=-12;i<ns.length;i++){
     int rgb=0x51f002+i*271;
     var done=new CompletableFuture<Long>();
     SwingUtilities.invokeLater(()->{
      long t=System.nanoTime();
      renderer.request(rgb,img->{
       long elapsed=System.nanoTime()-t;
       if(img==null){done.completeExceptionally(new AssertionError("render"));return;}
       buffers.add(img);
       done.complete(elapsed);
      });
     });
     long cost=done.get(5,TimeUnit.SECONDS);
     if(i>=0){ns[i]=cost;all[next++]=cost;}
    }
    check(buffers.size()==2,"reused front/back");
    System.out.printf(Locale.ROOT,"prepare=%.2f ms buffers=%d ",load,buffers.size());
    print(shape==null?"SOLID":shape.name(),ns);
   }finally{SwingUtilities.invokeAndWait(renderer::close);}
  }
  print("EDT request to EDT publication (warm)",all);
 }
 private static void drag()throws Exception{
  var holder=new AtomicReference<VinylPicker>();
  SwingUtilities.invokeAndWait(()->holder.set(open(CompletableFuture.completedFuture(fixture()),Shape.RAYS)));
  var p=holder.get();
  var canvas=new BufferedImage(p.getWidth(),p.getHeight(),BufferedImage.TYPE_INT_RGB);
  var g=canvas.createGraphics();
  try{
   await(()->presented(p)==0xababab);
   SwingUtilities.invokeAndWait(()->{
    send(p,MouseEvent.MOUSE_PRESSED,15,115);
    p.printAll(g);
   });
   int n=960;
   int[] last={-1},count={0},expect={0};
   long[] events=new long[n],paint=new long[n],release=new long[1];
   long start=System.nanoTime();
   for(int i=0;i<n;i++){
    int k=i;
    long due=start+k*1_000_000_000L/240;
    long wait=due-System.nanoTime();
    if(wait>0)LockSupport.parkNanos(wait);
    SwingUtilities.invokeAndWait(()->{
     long t=System.nanoTime();
     send(p,MouseEvent.MOUSE_DRAGGED,20+k%240,100+k/240*50);
     events[k]=System.nanoTime()-t;
     int shown=presented(p);
     if(shown!=last[0]){
      last[0]=shown;
      long before=System.nanoTime();
      p.printAll(g);
      paint[count[0]++]=System.nanoTime()-before;
     }
    });
   }
   SwingUtilities.invokeAndWait(()->{
    release[0]=System.nanoTime();
    send(p,MouseEvent.MOUSE_RELEASED,376,273);
    expect[0]=(int)field(p,"selected");
    check(expect[0]!=last[0],"distinct final color");
   });
   long[] displayed={0};
   do{
    SwingUtilities.invokeAndWait(()->{if(presented(p)==expect[0])displayed[0]=System.nanoTime();});
    if(displayed[0]==0)LockSupport.parkNanos(200_000);
    check(System.nanoTime()-release[0]<5_000_000_000L,"last color timeout");
   }while(displayed[0]==0);
   check(count[0]>1&&count[0]<n,"coalesced motion");
   print("EDT drag handler",events);
   print("observed whole-panel offscreen paints",Arrays.copyOf(paint,count[0]));
   System.out.printf(Locale.ROOT,"drag %.3f s final #%06X release to observed publication %.3f ms%n",
        (release[0]-start)/1e9,expect[0],(displayed[0]-release[0])/1e6);
  }finally{SwingUtilities.invokeAndWait(p::close);g.dispose();}
 }
 public static void main(String[] args)throws Exception{
  Locale.setDefault(Locale.Category.DISPLAY,Locale.SIMPLIFIED_CHINESE);
  SwingUtilities.invokeAndWait(()->{});
  surfaces();
  drag();
 }
}
