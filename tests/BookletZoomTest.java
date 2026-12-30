package io.github.tigerjx95.spwcdprobe;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Random;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.*;

/** Exercise the same zoom and publication functions as the desktop input layer. */
public class BookletZoomTest {
 private static void near(float a,float b){
  check(Math.abs(a-b)<.00001f,a+" differs from "+b);
 }
 private static void geometry(){
  var fit=BookletViewport.FIT;
  check(fit.wheel(100,100,.5f,.5f,0)==fit&&fit.wheel(100,100,.5f,.5f,Float.NaN)==fit
      &&fit.wheel(100,100,.5f,.5f,1)==fit&&fit.drag(100,100,99,99)==fit,"whole page remains still");
  var anchor=fit.wheel(1400,1000,.75f,.35f,-3);
  near(anchor.zoom(),2);near(anchor.x(),-.25f);near(anchor.y(),.15f);
  check(anchor.toggle(1400,1000,0,0)==fit,"double click restores fit");
  var v=fit.wheel(1400,1000,.5f,.5f,-.05f);
  check(v.enlarged()&&v.wheel(1400,1000,.5f,.5f,.05f)==fit,"fractional wheel with immediate reverse");
  v=fit.wheel(100,100,.5f,.5f,-100);
  check(v.zoom()==8&&v.wheel(100,100,.5f,.5f,-1)==v&&v.wheel(100,100,.5f,.5f,1).zoom()<8,"limits do not accumulate");
  var random=new Random(26);
  for(int[] dim:new int[][]{{1400,1000},{900,1200},{1,1},{800,167},{1,500},{500,1}}){
   int w=dim[0],h=dim[1];
   v=fit;
   for(int i=0;i<10000;i++){
    float x=random.nextFloat(),y=random.nextFloat(),dx=random.nextFloat()-.5f,dy=random.nextFloat()-.5f;
    var before=v;
    v=(i&1)==0?v.wheel(w,h,x,y,dx*5):v.drag(w,h,dx,dy);
    check(v.zoom()>=1&&v.zoom()<=8,"bounded zoom");
    float scale=Math.min(SCAN_WIDTH/w,scanRoom(1)/h)*v.zoom();
    float rx=Math.max(0,(w*scale/SCAN_WIDTH-1)*.5f),ry=Math.max(0,(h*scale/scanRoom(1)-1)*.5f);
    check(Math.abs(v.x())<=rx+.00001f&&Math.abs(v.y())<=ry+.00001f,"no overscroll");
    if((i&1)==0){
     if(Math.abs(v.x())<rx)near((x-.5f-v.x())/v.zoom(),(x-.5f-before.x())/before.zoom());
     if(Math.abs(v.y())<ry)near((y-.5f-v.y())/v.zoom(),(y-.5f-before.y())/before.zoom());
    }
    for(float sign:new float[]{-1,1}){
     var extreme=v.drag(w,h,sign*10,sign*10);
     near(extreme.x(),rx*sign);near(extreme.y(),ry*sign);
    }
   }
  }
  for(int side=120;side<=2400;side++){
   check(Math.round((Footer.NEXT.center+.5f*PAGE_W)*side)<Math.round((LENS_CENTER-.5f*PAGE_W)*side)
      &&LENS_CENTER+.5f*PAGE_W<1-PAPER_INSET&&PAPER_INSET+scanRoom(1)<PAGE_TOP,"no footer overlap");
  }
 }
 private final ArrayDeque<Runnable> work=new ArrayDeque<>(),ui=new ArrayDeque<>();
 private int live,created;
 private boolean worker;
 private BookletScans.View<Page> view;
 private class Page implements AutoCloseable {
  final int w,h;
  boolean closed;
  Page(int w,int h){this.w=w;this.h=h;live++;created++;}
  public void close(){check(!closed&&!worker,"release once on UI");closed=true;live--;}
 }
 private final BookletScans<Page> scans=new BookletScans<>(work::add,ui::add,(w,h,bytes)->{
  check(worker&&bytes.length==4*w*h,"bounded worker raster");
  if(w==2048){
   check(h==1030,"aspect");
   for(int y:new int[]{0,511,512,513,1023,1024,1029}){
    int i=4*w*y;
    check((bytes[i]&255)==(y&255)&&(bytes[i+3]&255)==255,"strip seam "+y);
   }
  }
  return new Page(w,h);
 },v->{check(!worker,"UI publication");view=v;});
 private void decode(){
  check(work.size()==1,"one queued job");
  worker=true;try{work.remove().run();}finally{worker=false;}
 }
 private void drain(){
  while(!work.isEmpty()||!ui.isEmpty()){
   if(!work.isEmpty())decode();
   ui.remove().run();
  }
 }
 private void pages(Path root)throws Exception{
  var album=Files.createDirectory(root.resolve("album"));
  var art=Files.createDirectory(album.resolve("Artwork"));
  var disc=Files.createDirectory(album.resolve("CD1"));
  var big=new BufferedImage(2048,1030,BufferedImage.TYPE_INT_RGB);
  for(int y=0;y<big.getHeight();y++)big.setRGB(0,y,y&255);
  var bytes=DiscArtwork.encode(big);
  var first=Files.write(art.resolve("内1.png"),bytes);
  Files.write(art.resolve("内2.png"),FlacPicturesTest.pngWidth(980));
  scans.discover(disc);drain();scans.toggle();
  Page a=view.image();
  check(a.w==1280&&view.detail()==null&&work.isEmpty()&&created==1,"only the fast preview at fit");
  scans.wheel(a,.75f,.5f,-3);
  check(view.focus().zoom()==2&&view.detail()==null,"zoom before IO");
  var menu=view.controls();
  check(view.sameControls(menu),"zoom keeps footer");
  check(!view.sameControls(null)&&!view.sameControls(new BookletScans.View<>(a,1280,644,0,1,2,"1 / 2 …")),"queued page updates controls");
  for(int n=0;n<1000;n++)scans.drag(a,(n%2==0?1:-1)*.006f,.002f);
  var at=view.focus();
  decode();check(view.detail()==null,"no publication inside worker");
  drain();
  check(view.image()==a&&view.detail().w==2048&&view.focus()==at&&menu.equals(view.controls()),"detail preserves crop and hit targets");
  var detail=view.detail();
  scans.wheel(a,0,0,-3);scans.wheel(a,0,0,3);
  check(created==2&&live==2&&work.isEmpty(),"repeated gestures reuse one detail");
  scans.magnify(a,0,0);
  check(detail.closed&&live==1&&!view.focus().enlarged(),"fit releases detail");
  for(int step=0;step<5;step++){
   scans.wheel(a,.74f,.39f,-6);
   var crop=view.focus();
   if(step==1)decode(); // HD pixels are waiting in the UI queue.
   if(step!=4)scans.turn(1);
   if(step==2||step==4){
    scans.stopTurning();drain();
    check(view.detail()==null&&work.isEmpty(),"no restart on entry to viewer");
    scans.resumeDetail();
   }else{
    if(step==3){decode();ui.remove().run();decode();} // next page waiting in the UI queue
    scans.turn(-1);
   }
   drain();
   check(view.image()==a&&view.focus()==crop&&view.detail()!=null&&view.detail().w==2048
       &&!view.busy()&&live==2,"reversed turn restores original detail "+step);
   scans.resumeDetail();
   check(work.isEmpty(),"no duplicate detail");
   scans.magnify(a,0,0);
   check(live==1,"release restored detail");
  }
  scans.magnify(a,.5f,.5f);decode();scans.turn(1);drain();
  check(view.page()==1&&view.detail()==null&&live==2&&!view.focus().enlarged(),"late result discarded on turn");
  scans.wheel(a,0,0,-1);
  check(!view.focus().enlarged(),"stale pointer");
  scans.wheel(view.image(),.5f,.5f,-1);
  check(view.focus().enlarged()&&work.isEmpty(),"small image needs no new read");
  scans.turn(-1);check(view.image()==a&&!view.focus().enlarged(),"cached page returns to fit");
  scans.magnify(a,.5f,.5f);scans.toggle();drain();
  check(!view.reading()&&live==2,"exit during queued decode");
  scans.toggle();Files.write(first,FlacPicturesTest.pngWidth(1800));
  scans.magnify(a,.5f,.5f);drain();
  check(view.image()==a&&view.detail()==null&&view.focus().enlarged()&&view.count()==2,"replaced file keeps existing preview");
  var embedded=Files.createDirectory(root.resolve("embedded"));
  var track=embedded.resolve("audio.flac");
  FlacPicturesTest.flac(track,FlacPicturesTest.picture(5,bytes));
  scans.discover(embedded,track);drain();scans.toggle();
  scans.wheel(view.image(),.7f,.5f,-1);drain();
  check(!scans.external()&&view.detail().w==2048&&live==2,"FLAC detail");
  scans.toggle();check(live==1,"tracks release high resolution");
  scans.toggle();scans.magnify(view.image(),0,0);decode();scans.discover(album);drain();
  check(live==1&&!view.reading()&&view.detail()==null,"album switch discards completed stale detail");
  scans.clear();check(live==0&&view==null,"resources released");
 }
 public static void main(String...args)throws Exception{
  geometry();
  var dir=Files.createTempDirectory("booklet-zoom");
  try{new BookletZoomTest().pages(dir);}
  finally{try(var paths=Files.walk(dir)){for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.delete(path);}}
  System.out.println("PASS 60000 pan/zoom checks, external and FLAC detail, cancellation, stale source and disposal");
 }
}
