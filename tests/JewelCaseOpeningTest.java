package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;

/** Real Skiko CPU surfaces. Hold jobs explicitly so timing never determines test success. */
public class JewelCaseOpeningTest {
 private static final float SIDE=480.25f, SIZE=385;
 private final CanvasDrawScope scope=new CanvasDrawScope();
 private final ArrayList<MediaItem> songs=new ArrayList<>();
 private final JewelCaseBooklet.Album album;
 private final MediaItem selected;
 private JewelCaseOpeningTest(String title){
  for(int n=1;n<=25;n++)songs.add(new MediaItem("Track "+n,"Artist",title,"Artist",
      "/music/"+n+".flac","id"+n,2025,"",n,182000,false,true));
  selected=songs.get(23);
  album=JewelCaseBooklet.group(selected,songs,true);
 }
 private Bitmap draw(JewelCaseRenderer r,Surface surface,float pose,float side,MediaItem current,
     long frame,int page,int count,JewelCaseBooklet.Album book)throws Exception{
  // The two renderers have independent real-time title clocks. Keep the
  // same initial marquee phase for this pixel comparison even if a slow
  // machine passes the 1.15 s hold between draws. No pixels are excluded.
  for(String clock:new String[]{"bookletMarquee","outerMarquee","spineMarquee"})
   set(value(r,clock),"title",null);
  surface.getCanvas().clear(0xff474748);
  scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(surface.getCanvas()));
  var closing=pose<0?JewelCaseOrbit.Closing.at(-pose,side,SIZE,211):null;
  if(pose==-1){
   r.drawOrbit(scope,(s,w,h)->{},side*2,side,1,JewelCaseOrbit.HOME,SIZE,211,book.title(),false);
  }else{
   r.draw(scope,(s,w,h)->{},(s,x,y,d)->true,null,side,1,0,closing==null?pose:closing.progress(),0,
       DiscSettings.Style.CD,DiscSettings.VinylColor.BLACK,DiscSettings.ReelColor.SILVER,book,current,frame,
       false,JewelCaseRenderer.SheetControls.BOOKLET,true,false,page,count,closing,null,null);
  }
  try(var image=surface.makeImageSnapshot()){return Bitmap.Companion.makeFromImage(image);}
 }
 private static void same(Bitmap a,Bitmap b,float pose){
  check(a.getWidth()==b.getWidth()&&a.getHeight()==b.getHeight(),"pose bounds");
  var left=a.readPixels(a.getImageInfo(),a.getRowBytes(),0,0);
  var right=b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0);
  check(left!=null&&right!=null&&left.length>0&&left.length==right.length,"read complete frames");
  int changed=java.util.Arrays.mismatch(left,right);
  if(changed>=0)throw new AssertionError("pose "+pose+" changed pixel at "+
      (changed%a.getRowBytes()/4)+","+(changed/a.getRowBytes()));
 }
 private static void set(Object o,String name,Object v)throws Exception{
  var field=o.getClass().getDeclaredField(name);field.setAccessible(true);field.set(o,v);
 }
 @SuppressWarnings("unchecked")
 private static void state(Object frame,String name,Object v)throws Exception{
  ((MutableState<Object>)value(frame,name)).setValue(v);
 }
 private void compare(JewelCaseMaterial material,Surface s,boolean rows)throws Exception{
  var player=new JewelCaseDiscTest.Player();
  try(var prepared=new JewelCaseRenderer(material,true,rows);var direct=new JewelCaseRenderer(material,true,rows)){
   check(prepared.profiled==rows&&direct.profiled==rows,"incorrect clear lid path");
   var frame=player.frame;
   set(frame,"widgetWidth",SIDE*2);set(frame,"caseViewerSize",SIZE);
   set(frame,"jewelCase",prepared);set(frame,"casePageSize",11);
   state(frame,"caseCurrent",selected);state(frame,"caseAlbum",album);state(frame,"casePage",2);
   var motion=(DiscTransition)value(frame,"motion");
   motion.enter();
   player.action("prepareCasePage");
   var job=(CompletableFuture<?>)value(prepared,"opening");
   check(job!=null,"missing first page in WAITING");
   motion.ready(1);
   for(int i=0;i<20;i++)player.action("prepareCasePage");
   check(value(prepared,"opening")==job,"duplicate submission");
   check(job.get(15,TimeUnit.SECONDS)!=null,"worker failed");
   for(float pose:new float[]{.31f,.54f,.83f,1f,-.52f,-1f}){
    try(var actual=draw(prepared,s,pose,SIDE,selected,-1,2,11,album);
        var expected=draw(direct,s,pose,SIDE,selected,-1,2,11,album)){
     same(actual,expected,pose);
    }
    check("READY".equals(prepared.openingStatus()),"correct page not adopted");
   }
   var layer=value(prepared,"bookletLayer");
   try(var actual=draw(prepared,s,1,SIDE,songs.get(22),-1,2,11,album);
       var expected=draw(direct,s,1,SIDE,songs.get(22),-1,2,11,album)){
    same(actual,expected,1);
   }
   check(layer!=value(prepared,"bookletLayer"),"highlight did not change");
   check(!prepared.needsOpening()&&value(prepared,"opening")==null,"entry request retained");
  }
 }
 private void fallback(JewelCaseMaterial material,Surface s)throws Exception{
  var work=new ArrayDeque<Runnable>();
  try(var r=new JewelCaseRenderer(material)){
   r.prepareOpening(1201,SIZE,album,selected,-1,2,11,work::add);
   r.prepareOpening(SIDE,SIZE,null,selected,-1,2,11,work::add);
   check(work.isEmpty(),"missing album or oversized raster must skip preparation");
   r.prepareOpening(SIDE,SIZE,album,selected,-1,2,11,work::add);
   try(var frame=draw(r,s,.56f,SIDE,selected,-1,2,11,album)){
    check("LATE".equals(r.openingStatus()),"live drawing must not wait");
   }
   var layer=value(r,"bookletLayer");work.remove().run();
   check(layer!=null&&value(r,"bookletLayer")==layer,"late job displaced the visible page");
  }
  try(var r=new JewelCaseRenderer(material)){
   r.prepareOpening(SIDE,SIZE,album,selected,-1,2,11,x->{throw new RejectedExecutionException();});
   try(var image=draw(r,s,.6f,SIDE,selected,-1,2,11,album)){
    check("FALLBACK".equals(r.openingStatus())&&value(r,"bookletLayer")!=null,"worker unavailable");
   }
  }
  for(boolean ready:new boolean[]{false,true}){
   var r=new JewelCaseRenderer(material);
   r.prepareOpening(SIDE,SIZE,album,selected,-1,2,11,work::add);
   var future=(CompletableFuture<?>)value(r,"opening");
   if(ready)work.remove().run();
   var page=ready?(Surface)value(future.getNow(null),"paper"):null;
   r.close();
   if(!ready)work.remove().run();
   check(value(r,"opening")==null&&(ready?page.isClosed():future.getNow(null)==null),"close leaked a pending raster");
  }
  for(int change=0;change<6;change++)try(var r=new JewelCaseRenderer(material)){
   r.prepareOpening(SIDE,SIZE,album,selected,-1,2,11,Runnable::run);
   try(var image=draw(r,s,.35f,change==0?SIDE-1:SIDE,change==1?songs.get(24):selected,change==2?0:-1,
       change==3?1:2,change==4?10:11,change==5?JewelCaseBooklet.group(selected,songs,true):album)){
    check("STALE".equals(r.openingStatus())&&value(r,"bookletLayer")==null,"stale page "+change);
   }
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(var stock:DiscSettings.Packaging.values())try(var material=new JewelCaseMaterial(stock,true);var s=Surface.Companion.makeRasterN32Premul(964,484)){
   var a=new JewelCaseOpeningTest("十万个为什么");
   a.compare(material,s,false);
   new JewelCaseOpeningTest("THE BEST OF 2008-2012 王菲").compare(material,s,false);
   if(stock==DiscSettings.Packaging.JEWEL){
    check(material.lid.ready()==7,"missing clear lid rows");
    a.compare(material,s,true);
    new JewelCaseOpeningTest("THE BEST OF 2008-2012 王菲").compare(material,s,true);
   }else check(material.lid==null,"paper material allocated glass");
   a.fallback(material,s);
  }
  System.out.println("PASS native first page and direct drawing, two titles, six opening/viewer poses, track change, cancellation and stale results");
 }
}
