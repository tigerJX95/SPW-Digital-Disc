package io.github.tigerjx95.spwcdprobe;

import androidx.compose.material.icons.Icons;
import androidx.compose.material.icons.outlined.*;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.graphics.vector.*;
import androidx.compose.ui.unit.DensityKt;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.*;

/** Exercise actual projected pixels. No overlaid Compose buttons or playback session. */
public class JewelCaseFooterTest {
 private static final int SIDE=670;
 private final CanvasDrawScope scope=new CanvasDrawScope();
 private final ArrayList<MediaItem> tracks=new ArrayList<>();
 private final SheetIcons icons;
 private final JewelCaseBooklet.Album album,single;
 private final BookletScans.View<Image> available=new BookletScans.View<>(null,40,40,0,0,2,"1 / 2");

 static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
 private static VectorPainter painter(ImageVector v){
  var group=VectorPainterKt.createGroupComponent(new GroupComponent(),v.getRoot());
  return VectorPainterKt.createVectorPainterFromImageVector(DensityKt.Density(1,1),v,group,null);
 }
 JewelCaseFooterTest(){
  var set=Icons.Outlined.INSTANCE;
  // The last painter is deliberately different. A return arrow must no longer be used.
  icons=new SheetIcons(painter(ImageKt.getImage(set)),painter(ListKt.getList(set)),
      painter(CollectionsKt.getCollections(set)),painter(ChevronLeftKt.getChevronLeft(set)));
  for(int i=1;i<=26;i++)tracks.add(new MediaItem("Track "+i,"Singer","Album","Singer",
      "/music/"+i+".wav","t"+i,2013,"",i,285000,false,true));
  album=JewelCaseBooklet.group(tracks.getFirst(),tracks,true);
  single=JewelCaseBooklet.group(tracks.getFirst(),tracks.subList(0,11),true);
 }
 private Bitmap render(JewelCaseRenderer r,Surface surface,float turn,JewelCaseBooklet.Album a,
     int page,BookletScans.View<Image> scan,boolean cover,boolean rear)throws Exception{
  surface.getCanvas().clear(0xff444444);
  r.draw(scope,(s,w,h)->{
   try(var paint=new org.jetbrains.skia.Paint()){
    paint.setColor(0xff000000);
    surface.getCanvas().drawRect(org.jetbrains.skia.Rect.Companion.makeWH(w,h),paint);
   }
  },(s,x,y,d)->true,null,SIDE,1,0,turn,0,
      DiscSettings.Style.CD,DiscSettings.VinylColor.BLACK,DiscSettings.ReelColor.SILVER,
      a,tracks.getFirst(),-1,cover,SheetControls.BOOKLET,true,rear,page,11,null,icons,scan);
  try(var result=surface.makeImageSnapshot()){return Bitmap.Companion.makeFromImage(result);}
 }
 // Independent projection from the lid's local coordinates to the raster.
 private static int brightest(Bitmap b,float turn,float x,float y){
  double theta=Math.PI*turn, w=1-.1*Math.sin(theta)*(1-x);
  int cx=(int)Math.round(SIDE*(.5+.5*turn+Math.cos(theta)*(1-x)/w));
  int cy=(int)Math.round(SIDE*(.5+(y-.5)/w));
  int radius=(int)Math.ceil(16*Math.abs(Math.cos(theta)))+1;
  int max=0;
  for(int j=cy-16;j<=cy+16;j++)for(int i=cx-radius;i<=cx+radius;i++)
   max=Math.max(max,(b.getColor(i,j)>>>16)&255);
  return max;
 }
 private static void verify(Bitmap b,float turn,int left,int center,int right){
  int index=0;
  for(var slot:Footer.values()){
   int level=new int[]{left,center,right}[index++];
   int brightest=brightest(b,turn,slot.center,PAGE_TOP+PAGE_H*.5f);
   check(switch(level){case 0->brightest<75;case 1->brightest>=75&&brightest<155;default->brightest>155;},
       "turn="+turn+" "+slot+" brightness="+brightest+" expected="+level);
  }
 }
 private static int maskDiff(Bitmap a,Bitmap b,float center){
  int cx=Math.round(center*SIDE),cy=Math.round(TOGGLE_CENTER_Y*SIDE),count=0;
  for(int y=cy-14;y<=cy+14;y++)for(int x=cx-14;x<=cx+14;x++)
   if(((a.getColor(x,y)&255)>170)!=((b.getColor(x,y)&255)>170))count++;
  return count;
 }
 private void zoomChecks(JewelCaseRenderer renderer,Surface surface)throws Exception{
  var color=new BufferedImage(1400,1000,BufferedImage.TYPE_INT_RGB);
  int[] corners={0xffdf3b44,0xff20cd58,0xff2233fa,0xffffdd11};
  for(int y=0;y<1000;y++)for(int x=0;x<1400;x++){
   boolean corner=(x<70||x>=1330)&&(y<50||y>=950);
   color.setRGB(x,y,corner?corners[(y<500?0:2)+(x<700?0:1)]:0xff333333);
  }
  // A different solid preview makes a skipped detail draw immediately visible.
  var small=new BufferedImage(140,100,BufferedImage.TYPE_INT_ARGB_PRE);
  try(var detail=SCAN_FACTORY.decodeDetail(1400,1000,DiscArtwork.encode(color));
      var preview=scanRaster(140,100,DiscArtwork.pixels(small));
      var base=render(renderer,surface,1,album,0,new BookletScans.View<>(preview,140,100,1,1,3,"2 / 3"),false,false)){
   check(detail!=null&&detail.isOpaque(),"opaque detail path");
   check(brightest(base,1,LENS_CENTER,PAGE_TOP+PAGE_H*.5f)>155,"missing magnifier");
   var zoom=BookletViewport.FIT.wheel(140,100,.5f,.5f,-100);
   for(int i=0;i<4;i++){
    boolean left=(i&1)==0,top=i<2;
    var focus=zoom.drag(140,100,left?10:-10,top?10:-10);
    var scan=new BookletScans.View<>(preview,140,100,1,1,3,"2 / 3",focus,detail);
    try(var sample=render(renderer,surface,1,album,0,scan,false,false)){
     int x=left?60:SIDE-60,y=top?60:Math.round((PAPER_INSET+scanRoom(1))*SIDE)-40;
     check(sample.getColor(x,y)==corners[i],"full-resolution corner "+i);
     verify(sample,1,2,2,2);
     int changed=0;
     for(int row=0;row<SIDE;row++)for(int col=0;col<2*SIDE;col++){
      if(col>=PAPER_INSET*SIDE-1&&col<=(1-PAPER_INSET)*SIDE+1
          &&row>=PAPER_INSET*SIDE-1&&row<=(PAPER_INSET+scanRoom(1))*SIDE+1)continue;
      if(base.getColor(col,row)!=sample.getColor(col,row)){
       check(Math.abs(col-LENS_CENTER*SIDE)<20&&Math.abs(row-(PAGE_TOP+.5f*PAGE_H)*SIDE)<20,
           "zoom leaked into footer, rim, spine or disc "+col+","+row);
       changed++;
      }
     }
     check(changed>0,"zoom icon did not switch to fit");
    }
   }
  }
 }
 private void run()throws Exception{
  try(var material=new JewelCaseMaterial();var r=new JewelCaseRenderer(material);
      var surface=Surface.Companion.makeRasterN32Premul(2*SIDE,SIDE)){
   scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(surface.getCanvas()));
   var cache=JewelCaseRenderer.class.getDeclaredField("bookletLayer");cache.setAccessible(true);
   Object first=null;
   for(float t:new float[]{.56f,.64f,.75f,.88f,.99f,1f,.92f,.7f,.56f}){
    try(var frame=render(r,surface,t,album,0,available,false,false)){
     check(brightest(frame,t,hintCenterX(false),TOGGLE_CENTER_Y)>155,"top icon missing at "+t);
     verify(frame,t,1,2,2);
     if(first==null)first=cache.get(r);
     check(first!=null&&first==cache.get(r),"turn rebuilt cached track page");
    }
   }
   try(var loading=render(r,surface,1,album,0,null,false,false);
       var ready=render(r,surface,1,album,0,available,false,false)){
    verify(loading,1,1,0,2);verify(ready,1,1,2,2);
    check(cache.get(r)==first,"prefetched page rebuilt the track cache");
    int changed=0;
    for(int y=0;y<SIDE;y++)for(int x=0;x<SIDE;x++)if(loading.getColor(x,y)!=ready.getColor(x,y)){
     check(Math.abs(x-SIDE/2)<=16&&Math.abs(y-621)<=16,"late insert moved other pixels");changed++;
    }
    check(changed>100,"book icon missing");
   }
   try(var middle=render(r,surface,1,album,1,null,false,false);
       var end=render(r,surface,1,album,2,available,false,false);
       var empty=render(r,surface,1,single,0,null,false,false);
       var one=render(r,surface,1,single,0,available,false,false)){
    verify(middle,1,2,0,2);verify(end,1,2,2,1);verify(empty,1,0,0,0);verify(one,1,0,2,0);
   }
   var black=new BufferedImage(40,40,BufferedImage.TYPE_INT_ARGB_PRE);
   var g=black.createGraphics();
   try{g.setColor(java.awt.Color.BLACK);g.fillRect(0,0,40,40);}finally{g.dispose();}
   r.setRearArtwork(RearPixels.prepare(black));
   try(var print=scanRaster(40,40,DiscArtwork.pixels(black));
       var reading=render(r,surface,1,album,0,new BookletScans.View<>(print,40,40,1,1,2,"2 / 2"),false,false);
       var singleScan=render(r,surface,1,album,0,new BookletScans.View<>(print,40,40,0,0,1,"1 / 1"),false,false)){
    verify(reading,1,2,2,1);verify(singleScan,1,0,2,0);
   }
   // Compare within each rendering mode. Do not let completion timing
   // switch a translucent rim in the middle of a pixel comparison.
   r.clearScanPaper();
   var queued=new java.util.ArrayDeque<Runnable>();
   r.prepareScanPaper(SIDE,queued::add);
   zoomChecks(r,surface);
   check(queued.size()==1,"single paper preparation");
   queued.remove().run();
   zoomChecks(r,surface);
   try(var front=render(r,surface,1,album,0,available,true,false);
       var back=render(r,surface,1,album,0,available,false,true);
       var list=render(r,surface,1,album,0,available,false,false)){
    verify(front,1,0,0,0);verify(back,1,0,0,0);
    check(maskDiff(front,back,hintCenterX(false))<8,"different return icons");
    check(maskDiff(front,back,hintCenterX(true))>30,"missing opposite face shortcut");
    check(maskDiff(front,list,hintCenterX(false))>30,"missing list action");
   }
  }
  System.out.println("PASS native lid and footer in 9 moving/flat frames, fixed arrows, late artwork, single pages, both covers one return, four detail corners and zoom bounds");
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  new JewelCaseFooterTest().run();
 }
}
