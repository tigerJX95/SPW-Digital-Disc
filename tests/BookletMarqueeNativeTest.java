package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.*;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;

/** Compare complete native frames, including the fixed columns on either side of the title. */
public final class BookletMarqueeNativeTest {
 private static final int COUNT=11;
 private static MediaItem item(int n,String name){
  return new MediaItem(name,"Artist","Album","Artist","/test/"+n+".flac",""+n,2025,"",n,179000,false,true);
 }
 private static final MediaItem FIRST=item(1001,"这是一首很长的中文歌名 · Live in a very large concert hall (2026 edition)");
 private static final MediaItem SECOND=item(1002,"Second song with a very long title — 第一乐章 / Second movement / Finale");
 private static final MediaItem SHORT=item(2001,"Short");
 private static final JewelCaseBooklet.Album ALBUM=JewelCaseBooklet.group(FIRST,List.of(SHORT,SECOND,FIRST),true);

 private static byte[] frame(JewelCaseRenderer r,Surface surface,int side,MediaItem song,boolean cover)throws Exception{
  var scope=new CanvasDrawScope();
  surface.getCanvas().clear(0xff25252a);
  scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(surface.getCanvas()));
  r.draw(scope,(s,w,h)->{},(s,x,y,d)->true,null,side,1,0,1,0,
     DiscSettings.Style.CD,DiscSettings.VinylColor.BLACK,DiscSettings.ReelColor.SILVER,ALBUM,song,-1,
     cover,JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,COUNT,null,null,null);
  try(var img=surface.makeImageSnapshot();var b=Bitmap.Companion.makeFromImage(img)){
   check(b.getRowBytes()==side*8,"row stride");
   return b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0);
  }
 }
 private static void advance(JewelCaseRenderer r)throws Exception{
  var clock=value(r,"trackMarquee");
  var started=clock.getClass().getDeclaredField("started");started.setAccessible(true);
  started.setLong(clock,System.nanoTime()-3_300_000_000L);
 }
 private static void moving(byte[] first,byte[] next,int side,int index){
  var columns=JewelCaseRenderer.TrackLayout.of(ALBUM,COUNT);
  int left=(int)(side*columns.titleX())-1,right=left+Math.round(side*columns.titleWidth())+2;
  int top=(int)((JewelCaseRenderer.ROW_TOP+index*columns.height())*side)-1;
  int bottom=top+(int)Math.ceil(columns.height()*side)+2;
  int changes=0;
  for(int p=0;p<first.length;p++)if(first[p]!=next[p]){
   int x=p/4%(2*side),y=p/4/(2*side);
   if(x<left||x>=right||y<top||y>=bottom)throw new AssertionError("moved outside title "+x+","+y);
   changes++;
  }
  check(changes>250,"title not moving");
 }
 static void exercise(DiscSettings.Packaging stock,int side,boolean prepare)throws Exception{
  try(var mat=new JewelCaseMaterial(stock,true);var r=new JewelCaseRenderer(mat,true,true);
      var s=Surface.Companion.makeRasterN32Premul(2*side,side)){
   if(prepare)r.prepareOpening(side,side*.7f,ALBUM,FIRST,-1,0,COUNT,Runnable::run);
   byte[] first=frame(r,s,side,FIRST,false);
   var paper=value(r,"bookletLayer");
   if(prepare)check("READY".equals(r.openingStatus()),"worker paper not used");
   check((paper!=null)==(side<=1200),"unexpected cache route");
   check(value(r,"scrollingTrack")==ALBUM.rows().get(0),"current title must scroll");
   check(r.titleFrameDue(System.nanoTime()+1_500_000_000L),"wake after initial hold");
   advance(r);moving(first,frame(r,s,side,FIRST,false),side,0);
   r.hoveredTrack=1;
   var pointed=frame(r,s,side,FIRST,false);
   check(value(r,"scrollingTrack")==ALBUM.rows().get(1),"hover priority");
   advance(r);moving(pointed,frame(r,s,side,FIRST,false),side,1);
   check(value(r,"bookletLayer")==paper,"hover rebuilt the paper");
   r.hoveredTrack=-1;
   check(Arrays.equals(first,frame(r,s,side,FIRST,false)),"leaving should restart current title");
   frame(r,s,side,FIRST,true);
   check(value(r,"scrollingTrack")==null,"hidden track still running");
   var still=frame(r,s,side,SHORT,false);
   check(value(r,"scrollingTrack")==null,"short title must not scroll");
   check(!r.titleFrameDue(System.nanoTime()+4_000_000_000L),"unexpected animation request");
   advance(r);
   check(Arrays.equals(still,frame(r,s,side,SHORT,false)),"short title changed");
   r.hoveredTrack=0;
   var hover=frame(r,s,side,SHORT,false);
   advance(r);moving(hover,frame(r,s,side,SHORT,false),side,0);
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(var stock:DiscSettings.Packaging.values()){
   exercise(stock,528,true);exercise(stock,608,false);exercise(stock,1201,false);
  }
  System.out.println("PASS native track marquee: both packages, worker/direct/live pages, focus, hover, short titles and fixed columns");
 }
}
