package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.Alignment;
import androidx.compose.ui.ImageComposeScene;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.unit.DensityKt;
import androidx.compose.foundation.layout.BoxKt;
import androidx.compose.foundation.layout.SpacerKt;
import androidx.compose.runtime.Composer;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import javax.swing.UIManager;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.SwingUtilities;
import kotlin.Unit;
import org.jetbrains.skia.Image;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.method;

/** Use the plugin's real frame, page loader, SaltUI buttons and Compose pointer
 * nodes. Deliver a higher-resolution page between mouse down and mouse up. */
@SuppressWarnings("deprecation")
public class BookletReaderTest extends BookletInputTest {
 private JewelCaseDiscTest.Player player;
 private Object key;
 private BookletViewport held;
 private static <T> T ui(Callable<T> task)throws Exception{
  FutureTask<T> result=new FutureTask<>(task);
  SwingUtilities.invokeAndWait(result);
  return result.get();
 }
 private static void await(Callable<Boolean> ready)throws Exception{
  for(int i=0;i<1000;i++){
   if(ui(ready))return;
   Thread.sleep(10);
  }
  throw new AssertionError("page load timed out");
 }
 @SuppressWarnings("unchecked")
 private BookletScans.View<Image> view()throws Exception{
  return (BookletScans.View<Image>)player.get("scanView");
 }
 private void start(MediaItem item)throws Exception{
  start(item,DiscSettings.Packaging.JEWEL);
 }
 private void start(MediaItem item,DiscSettings.Packaging kind)throws Exception{
  player=new JewelCaseDiscTest.Player();
  var f=player.type.getDeclaredField("caseRearScope");f.setAccessible(true);
  f.set(player.frame,method(f.getType(),"of",MediaItem.class).invoke(null,item));
  var renderer=player.type.getDeclaredField("jewelCase");renderer.setAccessible(true);
  var stock=player.type.getDeclaredField("casePackaging");stock.setAccessible(true);stock.set(player.frame,kind);
  var make=JewelCaseRenderer.class.getDeclaredConstructor(JewelCaseMaterial.class,boolean.class,
      DiscSettings.Packaging.class,boolean.class,boolean.class);
  make.setAccessible(true);renderer.set(player.frame,make.newInstance(null,false,kind,false,false));
  var motion=(DiscTransition)value(player.frame,"motion");
  motion.enter();player.action("refreshScans");motion.ready(1);motion.tick(1_000_000_001L);
  var reader=method(CdPageProbePlugin.class,"caseControls",Composer.class,player.type,SelfDrawLayout.class,
      SelfDrawLayout.OrbitArea.class,float.class,CoverWhiteBorders.Mode.class);
  var plugin=value(player.frame,"this$0");
  var plan=new SelfDrawLayout(0,0,400,800,600,true);
  float density=kind==DiscSettings.Packaging.GATEFOLD?1.5f:1f;
  scene=new ImageComposeScene(800,600,DensityKt.Density(density,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
   BoxKt.Box(Modifier.Companion,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
    try{
     SpacerKt.Spacer(CanvasWidget.modifier(plan,density,()->{under++;return Unit.INSTANCE;}),cc,0);
     reader.invoke(plugin,cc,player.frame,plan,SelfDrawLayout.orbitArea(600,density),density,CoverWhiteBorders.Mode.OFF);
    }catch(Exception e){throw new IllegalStateException(e);}
    return Unit.INSTANCE;
   },c,0,0);
   return Unit.INSTANCE;
  });
 }
 @SuppressWarnings("unchecked")
 private void tracks(Path dir)throws Exception{
  var a=new MediaItem("First","Artist","Album","Artist",dir.resolve("CD1.wav").toString(),"a",2013,"",1001,120000,false,true);
  var b=new MediaItem("Bonus","Artist","Album","Artist",dir.resolve("CD2.wav").toString(),"b",2013,"",1001,60000,false,true);
  var played=new java.util.ArrayList<String>();
  BiFunction<String,Object,Object> control=(op,arg)->{
   if(op.equals("play")&&arg instanceof Map<?,?> data)played.add(data.get("id")+":"+data.get("frame"));
   return true;
  };
  var entries=Map.of("a",List.of(List.of(0L,1,"Intro",60000L),List.of(4500L,2,"Long song name ".repeat(6),60000L)),
                     "b",List.of(List.of(0L,1,"Long song name ".repeat(6),60000L)));
  BiFunction<String,Object,Object> service=(op,arg)->Map.of("tracks",entries,"control",control);
  var old=UIManager.put(BookletCue.KEY,service);
  try{
   start(a);
   // Suppress native queue changes. The actual SaltUI button still dispatches
   // through BookletQueue.playRow and the process-local CUE interface.
   var album=BookletCue.expand(JewelCaseBooklet.group(a,List.of(b,a),false),service);
   ((androidx.compose.runtime.MutableState<MediaItem>)value(player.frame,"caseCurrent")).setValue(a);
   ((androidx.compose.runtime.MutableState<JewelCaseBooklet.Album>)value(player.frame,"caseAlbum")).setValue(album);
   paint();paint();
   int y=(int)(400*(JewelCaseRenderer.ROW_TOP+2.45f*JewelCaseRenderer.rowHeight(3)));
   send("Move",150,y,false,0);
   check(player.get("hoveredTrack").equals(2)&&played.isEmpty(),"hover without playback");
   click(150,y);
   check(played.equals(List.of("b:0"))&&under==0,"CD2 track 01 single click");
   y=(int)(400*(JewelCaseRenderer.ROW_TOP+1.45f*JewelCaseRenderer.rowHeight(3)));
   send("Move",150,y,false,0);
   check(player.get("hoveredTrack").equals(1),"hover switches rows");
   click(150,y);
   check(played.equals(List.of("b:0","a:4500"))&&under==0,"same title, different source and frame");
   send("Move",500,y,false,0);
   check(player.get("hoveredTrack").equals(-1),"hover cleared");
  }finally{
   UIManager.put(BookletCue.KEY,old);
   if(scene!=null)scene.close();
   if(player!=null)player.action("clearCase");
  }
 }
 private void picker(Path root,DiscSettings.Packaging kind,int count)throws Exception{
  var dir=Files.createDirectory(root.resolve(kind.name()+count));
  var art=Files.createDirectory(dir.resolve("Booklet"));
  for(int i=1;i<=count;i++)Files.write(art.resolve(i+".png"),FlacPicturesTest.pngWidth(100+i));
  var item=new MediaItem("Track","Artist","Album","Artist",dir.resolve("01.wav").toString(),"1",2013,"",1,280000,false,true);
  ui(()->{start(item,kind);return null;});
  try{
   await(()->view()!=null);
   ui(()->{
    paint();paint();click(58,370);
    check(under==1,"track counter unchanged");
    click(200,370);check(view().reading(),"read scans");
    click(58,370);
    if(count==1){
     check(under==2&&!view().busy(),"single scan has no hidden picker");return null;
    }
    click(307,170);check(under==1,"outside dismiss stays on paper");
    click(58,370);
    if(count>16){
     click(195,184);click(195,184);click(147,219);
     check(view().target()==34&&view().page()==0,"group 3 page 35");
     click(58,370);click(49,184);click(49,184);click(147,254);
     check(view().target()==6,"can request 7 while 35 pending");
     click(58,370);click(195,184);click(147,254);
     check(view().target()==22,"last requested page 23");
    }else{
     click(98,289);
     check(view().target()==9&&view().page()==0,"13 scans, 1 to 10");
    }
    check(under==1,"no unintended close");
    return null;
   });
   if(count==1)return;
   int goal=count>16?22:9;
   await(()->view().page()==goal&&!view().busy());
   ui(()->{
    paint();check(view().width()==101+goal,"selected raster");
    send("Scroll",220,172,false,-3);
    check(view().focus().enlarged(),"wheel after jump");
    var before=view().focus();
    send("Press",210,165,true,0);send("Move",170,160,true,0);send("Release",170,160,false,0);
    var after=view().focus();check(!before.equals(after),"drag after jump");
    click(58,370);if(count>16)click(147,254);else click(98,289);
    check(view().focus().equals(after)&&!view().busy(),"same page keeps position");
    click(152,370);check(view().target()==goal-1&&under==1,"previous arrow after jump");
    return null;
   });
   await(()->view().page()==goal-1&&!view().busy());
   ui(()->{
    paint();click(248,370);
    check(view().page()==goal&&!view().focus().enlarged(),"next arrow after jump");
    return null;
   });
   if(count==13){
    Files.delete(art.resolve("13.png"));
    ui(()->{click(58,370);click(49,324);return null;});
    await(()->view().unavailable()==12);
    Files.write(art.resolve("13.png"),FlacPicturesTest.pngWidth(113));
    ui(()->{
     paint();check(view().page()==9&&view().width()==110&&view().count()==13,"no replacement on unreadable page");
     click(58,370);click(49,324);return null;
    });
    await(()->view().page()==12&&view().unavailable()<0);
   }
   if(count==128){
    ui(()->{
     click(58,370);
     for(int group=1;group<7;group++)click(195,184);
     click(195,324);
     check(view().target()==127,"last button reaches page 128");
     return null;
    });
    await(()->view().page()==127);
   }
   ui(()->{
    paint();
    click(58,370);click(200,370);
    check(!view().reading()&&under==1,"return to tracks with picker open");
    return null;
   });
  }finally{ui(()->{scene.close();player.action("clearCase");return null;});}
 }
 // Count images, including double-width scans, and keep all navigation on
 // the original page counter, arrows, magnifier and image gestures.
 private void landscape(Path root,DiscSettings.Packaging kind,int count)throws Exception{
  var dir=Files.createDirectory(root.resolve(kind.name()+"Wide"+count));
  var art=Files.createDirectory(dir.resolve("Artwork"));
  var wide=DiscArtwork.encode(new BufferedImage(801,400,BufferedImage.TYPE_INT_RGB));
  for(int i=1;i<=count;i++)Files.write(art.resolve("彩页"+i+".png"),i==1||i==count?wide:FlacPicturesTest.pngWidth(100+i));
  var item=new MediaItem("Track","Artist","Album","Artist",dir.resolve("01.wav").toString(),"1",2013,"",1,280000,false,true);
  ui(()->{start(item,kind);return null;});
  try{
   await(()->view()!=null);
   ui(()->{
    paint();paint();click(200,370);
    var image=view().image();
    check(view().reading()&&view().width()==801&&view().count()==count,"one scan per page");
    click(294,370);
    check(under==1&&view().focus()==BookletViewport.FIT,"no extra action between next and magnifier");
    for(int x:new int[]{110,290}){
     time+=600;click(x,170);click(x,170);
     var crop=view().focus();
     check(crop.zoom()==2&&(x<200?crop.x()>0:crop.x()<0),"double click anchors on either side");
     send("Press",200,175,true,0);send("Move",x,175,true,0);send("Release",x,175,false,0);
     check(view().image()==image&&view().focus().x()!=crop.x(),"pan without changing scan");
     click(340,370);
     check(view().focus()==BookletViewport.FIT,"magnifier restores full image");
    }
    click(58,370);
    int last=count-1;
    for(int group=0;group<last/16;group++)click(195,184);
    check(view().image()==image&&!view().busy(),"browsing groups does not turn pages");
    click(49+49*(last%4),219+35*((last%16)/4));
    check(view().target()==last&&under==1,"last numbered cell targets the last scan");
    return null;
   });
   await(()->!view().busy()&&view().page()==count-1);
   ui(()->{
    paint();check(view().label().equals(count+" / "+count)&&view().focus()==BookletViewport.FIT,"last image fits");
    click(58,370);click(49,219);
    check(view().target()==(count-1)/16*16&&under==1,"picker reopens on current group");
    return null;
   });
   await(()->!view().busy());
   ui(()->{
    paint();
    if(count>16){
     click(152,370);
     check(view().target()==(count-1)/16*16-1&&under==1,"previous arrow crosses group boundary");
    }
    return null;
   });
   await(()->!view().busy());
  }finally{ui(()->{scene.close();player.action("clearCase");return null;});}
 }
 private void test(Path dir)throws Exception{
  var big=new BufferedImage(2000,1500,BufferedImage.TYPE_INT_RGB);
  big.setRGB(700,1010,0xff3377ff);
  var art=Files.createDirectory(dir.resolve("Artwork"));
  Files.write(art.resolve("彩页1.png"),DiscArtwork.encode(big));
  Files.write(art.resolve("内册背面.png"),FlacPicturesTest.pngWidth(480));
  var item=new MediaItem("Track","Artist","Album","Artist",dir.resolve("01.wav").toString(),"1",2013,"",1,280000,false,true);
  ui(()->{start(item);return null;});
  try{
   await(()->view()!=null);
   ui(()->{
    paint();paint();
    var renderer=value(player.frame,"jewelCase");
    check(value(renderer,"scanPaper")==null,"no work before intent");
    send("Move",200,370,false,0);paint();
    var pending=value(renderer,"scanPaper");
    check(pending!=null,"hover starts background preparation");
    click(200,370);
    check(view().reading()&&value(renderer,"scanPaper")==pending,"book opens without a duplicate job");
    key=view().image();
    send("Move",280,135,false,0);
    send("Scroll",280,135,false,-3);
    check(view().focus().zoom()==2&&view().detail()==null,"preview reacts immediately");
    send("Press",280,135,true,0);send("Move",250,155,true,0);
    held=view().focus();
    return null;
   });
   await(()->view().detail()!=null);
   ui(()->{
    paint();
    var hd=view().detail();
    check(view().image()==key&&view().focus().equals(held)&&hd.getWidth()==2000,"no jump on upgrade");
    try(var pixels=org.jetbrains.skia.Bitmap.Companion.makeFromImage(hd)){
     check(pixels.getColor(700,1010)==0xff3377ff,"source detail present");
    }
    send("Move",300,135,true,0);
    check(view().focus().x()>held.x(),"drag continues after upgrade");
    send("Move",500,400,true,0);send("Release",500,400,false,0);
    check(under==0&&view().focus().x()>0,"held drag through boundary");
    var saved=view().focus();
    player.show(true);player.settle();player.action("toggleHinge");player.settle();
    var actions=(BookletActions)value(player.frame,"bookletActions");
    actions.magnify(key,.5f,.5f);actions.wheel(key,.2f,.2f,1);actions.drag(key,.2f,.2f);
    check(saved.equals(view().focus()),"viewer owns gestures");
    player.show(false);player.settle();paint();
    check(saved.equals(view().focus())&&hd==view().detail(),"same crop after 360 return");
    send("Move",340,370,false,0);
    click(340,370);
    check(view().focus()==BookletViewport.FIT&&hd.isClosed(),"restore and release");
    click(340,370);
    check(view().focus().zoom()==2,"magnifier button");
    // The UI queue cannot publish the page turn until this block returns.
    click(248,370);
    check(view().busy(),"next page requested");
    player.show(true);player.settle();
    check(!view().busy()&&view().detail()==null,"viewer stopped pending turn");
    player.show(false);player.settle();paint();
    return null;
   });
   await(()->view().detail()!=null);
   ui(()->{
    paint();
    check(view().image()==key&&view().focus().zoom()==2,"return restores detail without a gesture");
    click(248,370);
    return null;
   });
   await(()->view().page()==1&&!view().busy());
   ui(()->{
    paint();
    check(view().detail()==null&&!view().focus().enlarged()&&under==0,"next page starts fitted");
    click(152,370);
    check(view().page()==0&&key==view().image(),"previous page");
    click(200,370);
    check(!view().reading()&&under==0,"return tracks");
    check(value(value(player.frame,"jewelCase"),"scanPaper")==null,"return frees blank layer");
    click(340,370);
    check(under==1,"no invisible magnifier over track page");
    return null;
   });
  }finally{ui(()->{scene.close();player.action("clearCase");return null;});}
 }
 public static void main(String...args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var dir=Files.createTempDirectory("booklet-reader");
  try{
   ui(()->{new BookletReaderTest().tracks(dir);return null;});
   new BookletReaderTest().test(dir);
   new BookletReaderTest().picker(dir,DiscSettings.Packaging.JEWEL,1);
   new BookletReaderTest().picker(dir,DiscSettings.Packaging.GATEFOLD,128);
   for(var kind:DiscSettings.Packaging.values()){
    for(int count:new int[]{16,17,40})new BookletReaderTest().landscape(dir,kind,count);
    new BookletReaderTest().picker(dir,kind,13);
    new BookletReaderTest().picker(dir,kind,48);
   }
  }
  finally{try(var files=Files.walk(dir)){for(var path:files.sorted(Comparator.reverseOrder()).toList())Files.delete(path);}}
  System.out.println("PASS Compose row hover, CUE routing, HD drag, both case pickers, 100/150% DPI, 1/13/16/17/40/48/128 scans, 35->7->23, retry, wide scan zoom and footer isolation");
 }
}
