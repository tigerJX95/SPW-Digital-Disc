package io.github.tigerjx95.spwcdprobe;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.method;

/** No GPU required. Split the disk and UI queues to force late results and rapid reversals. */
public class BookletScansTest {
 private static void check(boolean pass,String message){if(!pass)throw new AssertionError(message);}
 private final ArrayDeque<Runnable> disk=new ArrayDeque<>(),ui=new ArrayDeque<>();
 private int created,closed;
 private boolean worker;
 private BookletScans.View<Raster> view;
 private final class Raster implements AutoCloseable {
  boolean disposed;
  @Override public void close(){
   check(!worker&&!disposed,"incorrect disposal");disposed=true;closed++;
  }
 }
 private final BookletScans<Raster> scans=new BookletScans<>(disk::add,ui::add,(w,h,bytes)->{
  check(worker&&w*h*4==bytes.length&&Math.max(w,h)<=BookletScans.EDGE,"off-thread bounded image");
  created++;return new Raster();
 },v->{check(!worker,"published before UI callback");view=v;});
 private void decode(){
  check(disk.size()==1&&ui.isEmpty(),"overlapping readers");
  worker=true;
  try{disk.remove().run();}finally{worker=false;}
 }
 private void drain(){
  while(!disk.isEmpty()||!ui.isEmpty()){
   if(ui.isEmpty())decode();
   ui.remove().run();
  }
 }
 private static Path picture(Path dir,String name,int w,int h)throws Exception{
  var file=dir.resolve(name);
  var img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
  String type=name.toLowerCase(Locale.ROOT).endsWith(".png")?"png":"jpg";
  try{check(ImageIO.write(img,type,file.toFile()),"test image encoding");}finally{img.flush();}
  return file;
 }
 private void run(Path tmp)throws Exception{
  var a=Files.createDirectory(tmp.resolve("A"));
  var cd=Files.createDirectory(a.resolve("CD 1"));
  var b=Files.createDirectory(tmp.resolve("B"));
  for(String name:List.of("cover.jpg","back.jpeg","CD1.png","signature.png","bookletCover.jpg",".booklet.png"))
   picture(a,name,8,8);
  Files.writeString(a.resolve("Booklet-01.jpg"),"not an image");
  scans.discover(cd);drain();check(view==null&&created==0,"do not show empty booklet");
  picture(cd,"内页01.png",23,5);
  scans.discover(cd);drain();
  check(!scans.shared()&&view.width()==23&&view.count()==1,"disc-specific fallback");
  scans.toggle();check(!view.canTurn(-1)&&!view.canTurn(1),"single page");
  picture(a,"BOOKLET 02.JPEG",21,8);
  scans.discover(cd);drain();
  check(scans.shared()&&view.width()==21&&view.count()==1,"flat album artwork "+view+" shared "+scans.shared());
  var folder=Files.createDirectory(a.resolve("bOoKLeT"));
  Files.writeString(folder.resolve("0.jpg"),"invalid");
  picture(folder,"10.jpg",90,45);picture(folder,"02.png",10,40);
  picture(folder,"1.png",2400,1200);
  var other=Files.createDirectory(b.resolve("内页"));
  picture(other,"歌词.jpg",44,22);
  scans.discover(cd);
  check(view==null&&created==closed,"previous album released immediately");
  decode();check(view==null,"no publication on background thread");drain();
  check(scans.shared()&&!view.reading()&&view.count()==3&&view.width()==1280&&view.height()==640,"natural order and fit");
  scans.toggle();var first=view.image();
  check(view.reading()&&!view.canTurn(-1)&&view.canTurn(1),"first page visible");
  scans.turn(1);check(view.busy()&&view.image()==first,"retain until decoded");
  scans.turn(1);scans.turn(-1);drain();
  check(view.page()==1&&view.width()==10&&!view.busy(),"last intent wins");
  var second=view.image();
  int at=created;
  for(int i=0;i<10000;i++){
   scans.turn(-1);check(view.image()==first,"cache previous");
   scans.turn(1);check(view.image()==second,"cache next");
  }
  check(created==at&&disk.isEmpty()&&ui.isEmpty(),"cached turns must not queue work");
  scans.toggle();check(!view.reading(),"return to track list");
  scans.toggle();check(view.image()==second,"preserve page on reopen");
  scans.turn(1);decode();scans.stopTurning();drain();
  check(!view.busy()&&view.image()==second&&created-closed==2,"late result during orbit");
  scans.turn(1);drain();
  check(view.width()==90&&view.page()==2&&!view.canTurn(1)&&first.disposed,"last page, old raster evicted");
  scans.turn(-1);scans.turn(-1);decode();scans.discover(b);drain();
  check(view.width()==44&&!view.reading()&&created-closed==1,"album change during decode");
  scans.discover(a);scans.discover(b);scans.discover(cd);drain();
  check(view.width()==1280&&created==closed+1,"replace stale queued requests");
  scans.toggle();Files.delete(folder.resolve("02.png"));
  scans.turn(1);drain();
  check(view.page()==1&&view.width()==90&&view.count()==2,"skip deleted page");
  scans.clear();scans.discover(a);decode();scans.clear();drain();
  check(view==null&&created==closed,"close during discovery");
  scans.discover(b);decode();check(scans.stopTurning(),"pause discovery on viewer entry");drain();
  check(view==null&&created==closed&&!scans.stopTurning(),"no first image published during animation");
  scans.discover(b);drain();check(view.width()==44,"restart discovery after return");scans.clear();
  var capped=Files.createDirectory(tmp.resolve("C"));
  var pages=Files.createDirectory(capped.resolve("Booklet"));
  for(int i=130;i>=1;i--)picture(pages,i+".png",i,4);
  scans.discover(capped);drain();scans.toggle();
  check(view.count()==128&&view.width()==1,"page limit after numeric sort");
  int before=created;
  for(int i=0;i<250;i++)scans.turn(1);
  check(view.target()==127&&disk.size()==1&&view.page()==0,"bounded queue");
  drain();check(view.width()==128&&created==before+1,"skip intermediate decoding");
  Files.delete(pages.resolve("127.png"));scans.turn(-1);drain();
  check(view.width()==126&&view.count()==127&&view.page()==125,"skip backwards");
  scans.clear();
  var link=Files.createDirectory(tmp.resolve("link"));
  try{
   Files.createSymbolicLink(link.resolve("内页"),folder);
   Files.createSymbolicLink(link.resolve("booklet.png"),folder.resolve("1.png"));
   scans.discover(link);drain();check(view==null,"no linked file or folder");
  }catch(UnsupportedOperationException|java.io.IOException unavailable){/* Symlinks may require privileges. */}
  check(created==closed,"all resources released");
 }
 private void directPages(Path tmp)throws Exception{
  var root=Files.createDirectory(tmp.resolve("jump"));
  var art=Files.createDirectory(root.resolve("Artwork"));
  for(int i=1;i<=48;i++)picture(art,"彩页"+i+".png",i+40,40);
  scans.discover(root);drain();scans.toggle();
  var first=view.image();
  scans.jump(first,-1);scans.jump(first,48);scans.jump(new Object(),5);
  check(!view.busy()&&disk.isEmpty(),"invalid page and stale menu ignored");
  scans.jump(first,9);
  check(view.page()==0&&view.image()==first&&view.target()==9,"old page remains visible");
  drain();
  check(view.width()==50&&view.label().equals("10 / 48")&&created==2,"direct decode only");
  var tenth=view.image();
  scans.jump(first,0);check(view.image()==tenth,"old input ignored");
  scans.jump(tenth,34);decode();scans.jump(tenth,6);scans.jump(tenth,22);
  drain();
  check(view.page()==22&&view.width()==63&&created==4&&closed==2,"late 35 dropped, 7 skipped, 23 wins");
  scans.jump(view.image(),9);
  check(view.image()==tenth&&disk.isEmpty(),"instant cached return");
  scans.magnify(tenth,.3f,.4f);var crop=view.focus();
  scans.jump(tenth,9);
  check(crop.enlarged()&&view.focus()==crop&&disk.isEmpty(),"same page keeps zoom");
  Files.delete(art.resolve("彩页20.png"));
  scans.jump(tenth,19);drain();
  check(view.image()==tenth&&view.focus()==crop&&view.unavailable()==19&&view.controls().unavailable()==19
     &&!view.busy()&&view.label().equals("10 / 48"),"missing file keeps original page and crop");
  Files.writeString(art.resolve("彩页20.png"),"broken");
  scans.jump(tenth,19);drain();
  check(view.image()==tenth&&view.unavailable()==19&&view.count()==48,"no fallback to adjacent image");
  picture(art,"彩页20.png",60,40);
  scans.jump(tenth,19);drain();
  check(view.page()==19&&view.width()==60&&view.unavailable()<0&&!view.focus().enlarged(),"retry restored page");
  var here=view.image();
  scans.jump(here,47);decode();scans.jump(here,19);drain();
  check(view.image()==here&&!view.busy(),"current page cancels a pending jump");
  scans.jump(here,47);decode();scans.stopTurning();drain();
  check(view.image()==here&&!view.busy(),"close or viewer entry rejects late page");
  scans.jump(here,3);decode();scans.toggle();drain();
  check(!view.reading()&&!view.busy(),"return to tracks during a jump");
  scans.toggle();scans.jump(here,5);decode();scans.discover(tmp.resolve("jump-other"));drain();
  check(view==null&&created==closed,"album change releases late page");
  scans.discover(root);drain();scans.toggle();scans.jump(view.image(),47);decode();scans.clear();drain();
  check(view==null&&created==closed,"dispose during load");
 }
 private static Path wavRoot(Path folder,String album){
  var wav=new MediaItem("One","Artist",album,"Artist",folder.resolve("Disc.wav").toString(),
      "disc",2008,"",1,4000,false,true);
  return JewelCaseBooklet.key(wav).folder();
 }
 private void arbitraryPages(Path tmp)throws Exception{
  for(String name:List.of("Artwork","bOoKlEt","内页")){
   var album=Files.createDirectories(tmp.resolve(name).resolve("许茹芸[如果云知道][WAV+CUE]"));
   var art=Files.createDirectory(album.resolve(name));
   for(int i=9;i>=1;i--)picture(art,"彩页"+i+".jpg",100+i,60);
   int w=120;
   for(String other:List.of("第一首声谱图.jpg","内册背面.jpg","内册封面.jpg","专辑侧标.jpg"))
    picture(art,other,w++,60);
   scans.discover(album);drain();
   check(view!=null&&view.count()==13&&view.action().equals("专辑内页")
       &&JewelCaseRenderer.Footer.BOOKLET.visible(view!=null,false),name+" 13 named images must enable the single-track-page book button");
   scans.toggle();
   var unnumbered=new HashSet<>(List.of(120,121,122,123));
   scans.jump(view.image(),9);drain();
   check(view.page()==9&&unnumbered.contains(view.width()),name+" direct jump through mixed filenames");
   scans.jump(view.image(),0);drain();
   for(int i=1;i<=13;i++){
    if(i>1){scans.turn(1);drain();}
    check(view.page()==i-1&&(i<=9?view.width()==100+i:unnumbered.remove(view.width())),name+" page "+i);
   }
   check(unnumbered.isEmpty()&&!view.canTurn(1),name+" all auxiliary pictures present exactly once");
   picture(art,"彩页10.JpEg",110,60);
   picture(art,".hidden.png",200,60);
   Files.copy(art.resolve("彩页1.jpg"),art.resolve("not-a-page.gif"));
   picture(Files.createDirectory(art.resolve("Nested")),"01.png",199,60);
   scans.discover(album);drain();scans.toggle();
   check(view.count()==14,name+" skip dot files, unsupported extensions and nested folders");
   for(int i=1;i<=10;i++){
    if(i>1){scans.turn(1);drain();}
    check(view.width()==100+i,name+" numeric suffix "+i);
   }
   var plain=Files.createDirectory(album.resolve("another"));
   var folder=Files.createDirectory(plain.resolve(name));
   Files.writeString(folder.resolve("0.jpg"),"not a JPEG");
   picture(folder,"光与海 (全景).PnG",75,45);
   scans.discover(plain);drain();
   check(view!=null&&view.width()==75&&view.count()==1,name+" a single unnumbered page after a bad image");
   scans.clear();check(created==closed,name+" no leaked pages");
  }
 }
 private void artworkChecks(Path tmp)throws Exception{
  var album=Files.createDirectories(tmp.resolve("歌手/THE BEST OF 2008"));
  var one=Files.createDirectory(album.resolve("CD1"));
  var two=Files.createDirectory(album.resolve("CD2"));
  var art=Files.createDirectory(album.resolve("Artwork"));
  var mixed=Files.createDirectory(tmp.resolve("mixed"));
  var inserts=Files.createDirectory(mixed.resolve("Artwork"));
  for(String n:List.of("back.jpg","oringalcover.jpg","cd1.png","cd2.jpg","artist.jpg","内景01.png",
      "内.jpg","内页说明.jpg",".内1.jpg","内3-copy.jpg","signature.png"))
   {picture(inserts,n,9,7);picture(album,n,9,7);}
  scans.discover(mixed);drain();
  check(view!=null&&view.count()==10,"explicit Artwork folder accepts arbitrary names except dot files");
  scans.discover(one);drain();check(view==null,"loose album images do not enable booklet");
  for(int i=21;i>=1;i--)picture(art,"内"+i+".jpg",30+i,19);
  picture(Files.createDirectory(two.resolve("Booklet")),"01.jpg",85,7);
  scans.discover(one);drain();scans.toggle();
  check(view.count()==21&&view.width()==31,"Artwork first page");
  scans.jump(view.image(),20);drain();
  check(view.width()==51&&scans.usesSharedRoot(wavRoot(two,"")),"jump within a shared two-disc booklet");
  scans.jump(view.image(),0);drain();
  for(int page=1;page<=21;page++){
   if(page>1){scans.turn(1);drain();}
   check(view.page()==page-1&&view.width()==30+page,"numeric order "+page);
   check(scans.usesSharedRoot(page%2==0?wavRoot(one,"Disc 1"):wavRoot(two,"")),"CD1 and CD2 share album root");
   check(!scans.usesSharedRoot(wavRoot(tmp.resolve("other/CD1"),"Disc 1"))
       &&!scans.usesSharedRoot(wavRoot(album.resolve("Unrelated"),"Disc 1")),
       "unrelated roots and non-disc siblings excluded");
  }
  scans.discover(two);drain();
  check(scans.shared()&&view.count()==21&&view.width()==31,"album root wins over local folder");
  var zh=picture(Files.createDirectory(album.resolve("内页")),"scan.jpg",92,7);
  var en=picture(Files.createDirectory(album.resolve("Booklet")),"scan.jpg",93,7);
  scans.discover(one);drain();check(view.width()==93,"Booklet priority");
  Files.delete(en);scans.discover(one);drain();check(view.width()==92,"内页 priority");
  Files.delete(zh);
  var single=Files.createDirectory(tmp.resolve("single"));
  var misc=Files.createDirectory(single.resolve("aRtWoRk"));
  picture(misc,"内-10.JPEG",10,7);picture(misc,"内02.PNG",2,7);
  picture(misc,"内页_3.jpg",3,7);picture(misc,"Booklet 04.jpeg",4,7);
  picture(misc,"01.jpg",1,7);picture(misc,"内 5.JPG",5,7);
  scans.discover(single);drain();scans.toggle();
  check(!scans.shared()&&view.count()==6&&view.width()==1,"flat album and mixed extensions");
  for(int width:new int[]{2,3,4,5,10}){
   scans.turn(1);drain();check(view.width()==width,"mixed names "+width);
  }
  var fallback=Files.createDirectory(tmp.resolve("fallback"));
  Files.writeString(Files.createDirectory(fallback.resolve("Artwork")).resolve("内1.jpg"),"bad");
  var cd=Files.createDirectory(fallback.resolve("Disc 1"));
  var local=Files.createDirectory(cd.resolve("Artwork"));
  picture(local,"内1.jpeg",46,7);
  scans.discover(cd);drain();check(!scans.shared()&&view.width()==46,"per-disc fallback");
  check(!scans.usesSharedRoot(wavRoot(fallback.resolve("Disc 2"),"Album")),"local artwork must not leak across discs");
  picture(fallback,"booklet.jpg",47,7);scans.discover(cd);drain();
  check(view.width()==47&&scans.shared(),"unreadable folder falls back to named files");
  scans.clear();check(created==closed,"Artwork resources released");
 }
 private static void frameChecks(Path tmp)throws Exception{
  var player=new JewelCaseDiscTest.Player();
  var frame=player.frame;
  var dir=Files.createDirectory(tmp.resolve("no-scans"));
  var item=new MediaItem("One","Artist","Album","Artist",dir.resolve("One.flac").toString(),
      "one",1993,"",1,110000,false,true);
  var scopeType=Class.forName(CdPageProbePlugin.class.getName()+"$RearScope");
  var scope=method(scopeType,"of",MediaItem.class).invoke(null,item);
  var field=player.type.getDeclaredField("caseRearScope");field.setAccessible(true);field.set(frame,scope);
  var canBrowse=method(player.type,"canBrowse",scopeType);
  var motion=(DiscTransition)value(frame,"motion");
  motion.enter();
  player.action("refreshScans");
  check(value(frame,"scanScope")==scope&&!(boolean)canBrowse.invoke(frame,scope),
      "queue discovery while the cover is loading, without an early click target");
  long revision=(long)value(value(frame,"scans"),"revision");
  motion.ready(1);
  for(int i=1;i<=40;i++){
   motion.tick(i*15_000_000L);
   player.action("refreshScans");
   check(value(frame,"scanScope")==scope&&!(boolean)canBrowse.invoke(frame,scope),
       "prefetch survives the turn without enabling navigation");
  }
  check((long)value(value(frame,"scans"),"revision")==revision,"entry never resubmits the same request");
  // Sometimes the first playback sample arrives only after the motion starts.
  field.set(frame,null);player.action("refreshScans");
  field.set(frame,scope);player.action("refreshScans");
  check(value(frame,"scanScope")==scope&&!(boolean)canBrowse.invoke(frame,scope),
      "a late playback sample still starts work during opening");
  motion.tick(1_000_000_001L);
  player.action("refreshScans");
  check((boolean)canBrowse.invoke(frame,scope),"active booklet scope");
  player.show(true);
  check(!(boolean)canBrowse.invoke(frame,scope),"no click through on entry");
  player.settle();player.action("toggleHinge");player.settle();player.show(false);
  check(!(boolean)canBrowse.invoke(frame,scope),"no click through during open return");
  player.settle();player.action("refreshScans");
  check((boolean)canBrowse.invoke(frame,scope),"controls restored");
  field.set(frame,null);player.action("refreshScans");
  check(!(boolean)canBrowse.invoke(frame,scope)&&value(frame,"scanScope")==null,"stale action blocked");
 }
 private static void geometry(){
  for(int[] wh:new int[][]{{1,1},{19,55},{51,7},{1280,910},{8,1},{1,8}}){
   for(int i=0;i<=1000;i++){
    float t=i/1000f,scale=JewelCaseRenderer.scanScale(wh[0],wh[1],t);
    float w=wh[0]*scale,h=wh[1]*scale/JewelCaseRenderer.scanHeight(t);
    check(w>0&&w<=.93401f&&h<=JewelCaseRenderer.scanRoom(t)+.00001f,"image fits");
    check(Math.abs(w/(h*(.89f+.11f*t))-(float)wh[0]/wh[1])<.00001f,"no squeeze");
   }
  }
  var left=JewelCaseRenderer.Footer.PREVIOUS;
  var center=JewelCaseRenderer.Footer.BOOKLET;
  var right=JewelCaseRenderer.Footer.NEXT;
  check(center.center==.5f&&Math.abs(left.center+right.center-1)<.000001f,"symmetric controls");
  for(float density:new float[]{1,1.25f,1.5f,2,2.5f,3}){
   for(int side=240;side<=1800;side++){
    float d=side*density,w=JewelCaseRenderer.PAGE_W*d;
    check(Math.round(left.left()*d)+Math.round(w)<Math.round(center.left()*d)
       &&Math.round(center.left()*d)+Math.round(w)<Math.round(right.left()*d)
       &&Math.round(right.left()*d)+Math.round(w)<Math.round(.68f*d)
       &&left.left()>.32f&&.033f+JewelCaseRenderer.scanRoom(1)<JewelCaseRenderer.PAGE_TOP,
       "footer targets clear of label, each other, right return area and insert");
   }
  }
  for(boolean has:new boolean[]{false,true})for(boolean paged:new boolean[]{false,true}){
   check(center.visible(has,paged)==has&&left.visible(has,paged)==paged&&right.visible(has,paged)==paged,
       "missing insert leaves no invisible target, single page hides both arrows");
  }
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("spw-booklet");
  try{
   new BookletScansTest().arbitraryPages(root);
   new BookletScansTest().directPages(root);
   new BookletScansTest().run(root);new BookletScansTest().artworkChecks(root);geometry();
   javax.swing.SwingUtilities.invokeAndWait(()->{
    try{frameChecks(root);}catch(Exception error){throw new AssertionError(error);}
   });
   System.out.println("BookletScansTest PASS (13 arbitrary names across three folders, 21 shared Artwork pages, 20000 cached turns, 6006 fit checks)");
  }finally{
   try(var paths=Files.walk(root)){for(var file:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(file);}
  }
 }
}
