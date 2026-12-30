package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;

/** Check the complete flat tray and the direct path used for moving and resized cases. */
public class JewelCaseTrayTest {
 private final CanvasDrawScope scope=new CanvasDrawScope();
 private final MediaItem item=new MediaItem("Track","Band","Album","Band","/music/1.wav","1",2013,"",1,150000,false,true);
 private final JewelCaseBooklet.Album album=JewelCaseBooklet.group(item,List.of(item),true);

 @SuppressWarnings("unchecked")
 private static CompletableFuture<Image> job(JewelCaseRenderer r)throws Exception{
  return (CompletableFuture<Image>)value(r,"flatTray");
 }
 private Bitmap draw(JewelCaseRenderer r,Surface s,float side,float progress,int background)throws Exception{
  s.getCanvas().clear(background);
  scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(s.getCanvas()));
  // A transparent disc substitute exposes even the area normally behind the CD.
  r.draw(scope,(g,w,h)->{},(g,x,y,d)->true,null,side,1,0,progress,137,DiscSettings.Style.CD,
      DiscSettings.VinylColor.BLACK,DiscSettings.ReelColor.SILVER,album,item,-1,false,
      JewelCaseRenderer.SheetControls.BOOKLET,true,false,0,11,null,null,null);
  try(var image=s.makeImageSnapshot()){return Bitmap.Companion.makeFromImage(image);}
 }
 private void compare(JewelCaseRenderer direct,JewelCaseRenderer warmed,Surface s,float side,float progress,
     boolean cached)throws Exception{
  for(int bg:new int[]{0xff1c2331,0xffe7d8cb}){
   try(var a=draw(direct,s,side,progress,bg);var b=draw(warmed,s,side,progress,bg)){
    for(int y=0;y<a.getHeight();y++)for(int x=0;x<a.getWidth();x++){
     int before=a.getColor(x,y),after=b.getColor(x,y);
     if(before==after)continue;
     check(cached&&x>=(int)side&&x<Math.ceil(2*side)&&y<Math.ceil(side),"outside stationary tray");
     // Sampling into transparent pixels before compositing can round a channel.
     for(int bit=0;bit<32;bit+=8)
      check(Math.abs((before>>>bit&255)-(after>>>bit&255))<=3,"tray shifted at "+side+" "+x+","+y);
    }
   }
  }
 }
 private void sizes(JewelCaseMaterial m)throws Exception{
  try(var reference=new JewelCaseRenderer(m);var r=new JewelCaseRenderer(m);
      var s=Surface.Companion.makeRasterN32Premul(965,484)){
   var q=new ArrayDeque<Runnable>();
   for(float side:new float[]{240,356.25f,480.5f,417.86f}){
    r.prepareTray(side,q::add);
    check(q.isEmpty()&&job(r)==null,"size has not settled yet");
    for(int i=0;i<30;i++)r.prepareTray(side,q::add);
    check(q.size()==1&&!job(r).isDone(),"more than one job");
    compare(reference,r,s,side,1,false);
    q.remove().run();
    var image=job(r).getNow(null);
    check(image!=null&&image.getHeight()==Math.ceil(side),"wrong height");
    check(image.getWidth()==Math.ceil(side*2)-(int)side,"lost fractional hinge");
    compare(reference,r,s,side,1,true);
    compare(reference,r,s,side,.83f,false);
    compare(reference,r,s,side+1,1,false);
    r.prepareTray(side,q::add);
    check(job(r).getNow(null)==image&&q.isEmpty(),"changed during presentation");
    for(int i=1;i<14;i++)r.prepareTray(side+i,q::add);
    check(q.isEmpty()&&job(r)==null&&image.isClosed(),"retained while resizing");
   }
   for(int i=0;i<3;i++)r.prepareTray(1201,q::add);
   check(q.isEmpty(),"oversized tray");
   r.prepareTray(470,q::add);
   r.prepareTray(470,t->{throw new RejectedExecutionException();});
   r.prepareTray(470,q::add);
   check(job(r).isDone()&&job(r).getNow(null)==null&&q.isEmpty(),"rejected task loop");
   compare(reference,r,s,470,1,false);
   r.prepareTray(350,q::add);r.prepareTray(350,q::add);
   var old=job(r);
   r.prepareTray(360,q::add);
   q.remove().run();
   check(old.isDone()&&old.getNow(null)==null&&job(r)==null,"stale work published");
  }
 }
 private static void set(Object f,String name,Object v)throws Exception{
  var field=f.getClass().getDeclaredField(name);field.setAccessible(true);field.set(f,v);
 }
 @SuppressWarnings("unchecked")
 private static void idle(JewelCaseMaterial m)throws Exception{
  var player=new JewelCaseDiscTest.Player();
  var frame=player.frame;
  Image image;
  try(var r=new JewelCaseRenderer(m)){
   set(frame,"widgetWidth",940f);set(frame,"jewelCase",r);set(frame,"suppressionApplied",true);
   ((MutableState<Boolean>)value(frame,"ready")).setValue(true);
   var motion=(DiscTransition)value(frame,"motion");motion.enter();motion.ready(1);
   for(int i=0;i<4;i++)player.action("prepareViewer");
   check(job(r)==null,"scheduled while opening");
   motion.tick(5_000_000_000L);
   for(int i=0;i<2;i++)player.action("prepareViewer");
   check(job(r)!=null,"idle did not schedule");
   image=job(r).get(15,TimeUnit.SECONDS);
   check(image!=null&&image.getWidth()==470,"real worker failed");
   player.show(true);set(frame,"widgetWidth",880f);
   for(int i=0;i<4;i++)player.action("prepareViewer");
   check(job(r).getNow(null)==image,"orbit disturbed tray");
  }
  check(image.isClosed(),"exit leaked tray");
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(var stock:DiscSettings.Packaging.values())try(var m=new JewelCaseMaterial(stock)){
   new JewelCaseTrayTest().sizes(m);
   idle(m);
   var q=new ArrayDeque<Runnable>();
   var r=new JewelCaseRenderer(m);
   r.prepareTray(240,q::add);r.prepareTray(240,q::add);
   var waiting=job(r);
   r.close();q.remove().run();
   check(waiting.isDone()&&waiting.getNow(null)==null,"cancelled on close");
  }
  System.out.println("PASS tray sampling, fractional hinge, idle scheduling, direct fallback, resize and release");
 }
}
