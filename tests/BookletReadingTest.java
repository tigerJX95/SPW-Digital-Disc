package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Picture;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.scanRaster;

/** The disc can redraw an unchanged scan. Only the exact stationary view may be reused. */
public class BookletReadingTest {
 private static final float SIDE=356.25f;
 private final BookletPaperTest painter=new BookletPaperTest();
 private final ArrayDeque<Runnable> queue=new ArrayDeque<>();
 private static Image pattern(int w,int h,boolean transparent){
  byte[] pixels=new byte[w*h*4];
  for(int i=0;i<w*h;i++){
   int a=transparent?i%256:255;
   pixels[4*i]=(byte)(i%w*13&a);
   pixels[4*i+1]=(byte)(i/w*17&a);
   pixels[4*i+2]=(byte)a;
   pixels[4*i+3]=(byte)a;
  }
  return scanRaster(w,h,pixels);
 }
 private static BookletScans.View<Image> view(Image image,BookletViewport focus,Image detail){
  return new BookletScans.View<>(image,image.getWidth(),image.getHeight(),0,0,2,"1 / 2",focus,detail);
 }
 @SuppressWarnings("unchecked")
 private static CompletableFuture<Image> result(Object job)throws Exception{
  return (CompletableFuture<Image>)value(job,"result");
 }
 private static void compare(Bitmap a,Bitmap b,boolean flat){
  for(int y=0;y<a.getHeight();y++)for(int x=0;x<a.getWidth();x++){
   int p=a.getColor(x,y),q=b.getColor(x,y);
   if(p==q)continue;
   check(flat&&x<SIDE&&y<SIDE*.89f&&(y<SIDE*.042f||x<SIDE*.042f||x>SIDE*.958f),"changed print, controls or rotating lid");
   for(int n=0;n<32;n+=8)check(Math.abs((p>>>n&255)-(q>>>n&255))<=1,"edge changed");
  }
 }
 private void redraw(JewelCaseRenderer r,Surface s,BookletScans.View<Image> v,float turn)throws Exception{
  try(var image=painter.draw(r,s,SIDE,turn,v)){check(image!=null,"missing page");}
 }
 private void test(JewelCaseMaterial m,Surface s,Image page,Image hd)throws Exception{
  var fit=view(page,BookletViewport.FIT,null);
  var zoom=BookletViewport.FIT.wheel(430,300,.60f,.23f,-6);
  var crop=view(page,zoom,hd);
  try(var r=new JewelCaseRenderer(m)){
   r.prepareScanPaper(SIDE,Runnable::run);
   for(int i=0;i<4;i++)r.prepareReading(SIDE,fit,queue::add);
   redraw(r,s,fit,.83f);
   r.prepareReading(SIDE,fit,queue::add);
   check(queue.isEmpty(),"pause and hinge must not start jobs");
   for(int i=0;i<12;i++){
    var moving=view(page,zoom.drag(430,300,.01f*i,-.01f*i),hd);
    r.prepareReading(SIDE,moving,queue::add);
    redraw(r,s,moving,1);
   }
   check(queue.isEmpty(),"continuous drag queued work");
   Image last=null;
   for(var v:java.util.List.of(fit,view(page,zoom,null),crop)){
    r.prepareReading(SIDE,v,queue::add);
    if(last!=null)check(last.isClosed(),"stale preview survived position or detail change");
    try(var flat=painter.draw(r,s,SIDE,1,v);var turn=painter.draw(r,s,SIDE,.79f,v)){
     for(int i=0;i<4;i++)r.prepareReading(SIDE,v,queue::add);
     var job=value(r,"readingJob");
     check(queue.size()==1&&queue.peek()==job,"expected one job");
     var commands=(Picture)value(job,"commands");
     queue.remove().run();
     last=result(job).getNow(null);
     check(last!=null&&last.getWidth()<360&&commands.isClosed(),"viewport size and ownership");
     try(var a=painter.draw(r,s,SIDE,1,v);var b=painter.draw(r,s,SIDE,.79f,v)){
      compare(flat,a,true);compare(turn,b,false);
     }
     r.prepareReading(SIDE,v,queue::add);
     check(queue.isEmpty()&&result(job).getNow(null)==last,"warmed twice");
    }
   }
   var busy=new BookletScans.View<>(page,430,300,0,1,2,"1 / 2 …",zoom,hd);
   r.prepareReading(SIDE,busy,queue::add);
   redraw(r,s,busy,1);
   r.prepareReading(SIDE,busy,queue::add);
   check(last.isClosed()&&queue.isEmpty(),"pending page reused old print");
   r.prepareReading(SIDE,fit,queue::add);
   redraw(r,s,fit,1);
   r.prepareReading(SIDE,fit,task->{throw new RejectedExecutionException();});
   redraw(r,s,fit,1);
   r.prepareReading(SIDE,fit,queue::add);
   check(queue.isEmpty()&&result(value(r,"readingJob")).isDone(),"rejection loop");
   r.prepareReading(SIDE,crop,queue::add);
   redraw(r,s,crop,1);
   r.prepareReading(SIDE,crop,queue::add);
   var stale=queue.remove();var cmd=(Picture)value(stale,"commands");
   r.prepareReading(SIDE+1,crop,queue::add);
   check(cmd.isClosed(),"queued image held after resize");
   stale.run();check(result(stale).getNow(null)==null,"late result resurrected");
   r.prepareReading(SIDE,fit,queue::add);
   redraw(r,s,fit,1);r.prepareReading(SIDE,fit,queue::add);
  }
  var task=queue.remove();task.run();
  check(value(task,"commands")==null&&result(task).getNow(null)==null,"shutdown leaked queued job");
 }
 private static void set(Object frame,String name,Object v)throws Exception{
  var f=frame.getClass().getDeclaredField(name);f.setAccessible(true);f.set(frame,v);
 }
 @SuppressWarnings("unchecked")
 private void integrated(JewelCaseMaterial m,Surface s,Image page)throws Exception{
  var player=new JewelCaseDiscTest.Player();var f=player.frame;
  var state=(MutableState<BookletScans.View<Image>>)value(f,"scanView");
  var scan=view(page,BookletViewport.FIT,null);
  try(var r=new JewelCaseRenderer(m)){
   set(f,"widgetWidth",2*SIDE);set(f,"jewelCase",r);set(f,"suppressionApplied",true);
   ((MutableState<Boolean>)value(f,"ready")).setValue(true);
   state.setValue(scan);
   var motion=(DiscTransition)value(f,"motion");motion.enter();motion.ready(1);
   r.prepareScanPaper(SIDE,Runnable::run);
   player.action("prepareViewer");
   check(value(r,"readingView")==null,"opening prepared a flat scan");
   motion.tick(5_000_000_000L);
   player.action("prepareViewer");redraw(r,s,scan,1);player.action("prepareViewer");
   var printed=result(value(r,"readingJob")).get(15,TimeUnit.SECONDS);
   check(printed!=null,"idle preparation never ran");
   r.clearScanPaper();
   check(printed.isClosed()&&value(r,"readingView")==null,"return retained previous page");
  }
 }
 public static void main(String...args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(var stock:DiscSettings.Packaging.values())try(var m=new JewelCaseMaterial(stock);var s=Surface.Companion.makeRasterN32Premul(730,365);
      var page=pattern(430,300,true);var detail=pattern(860,600,false)){
   var test=new BookletReadingTest();
   test.test(m,s,page,detail);test.integrated(m,s,page);
  }
  System.out.println("PASS stationary page, real idle callback, preview replacement, moving lid, cancellation and disposal");
 }
}
