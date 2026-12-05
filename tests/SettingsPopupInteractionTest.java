package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.config.ConfigHelper;
import java.awt.*;
import java.awt.event.AWTEventListener;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;

/** Standalone Swing check. Pass --compare to also measure an older package with the same callbacks. */
public class SettingsPopupInteractionTest {
 private record Action(String title,Runnable open){}
 private static final List<Action> ACTIONS=List.of(
     new Action("默认盘面样式",DiscAppearanceDialog::open),
     new Action("当前专辑盘面样式",DiscAppearanceDialog::openAlbum),
     new Action("自定义盘面查找顺序",DiscOrderDialog::open),
     new Action("封面裁切与盘面取景",CoverFramingDialog::open));
 private static final class Counter{
  final AtomicInteger calls=new AtomicInteger(),onEdt=new AtomicInteger();
  volatile int delay;
  void read(){
   calls.incrementAndGet();
   if(EventQueue.isDispatchThread())onEdt.incrementAndGet();
   if(delay>0)try{Thread.sleep(delay);}catch(InterruptedException e){Thread.currentThread().interrupt();}
  }
  void reset(){calls.set(0);onEdt.set(0);}
 }
 private record Times(long dispatch,long paint){}
 private static Times open(Action action,Robot robot)throws Exception{
  var opened=new CompletableFuture<JDialog>();
  var marker=new CompletableFuture<Long>();
  AWTEventListener listener=event->{
   if(event.getID()==WindowEvent.WINDOW_OPENED&&event.getSource() instanceof JDialog d&&action.title.equals(d.getTitle()))opened.complete(d);
  };
  Toolkit.getDefaultToolkit().addAWTEventListener(listener,AWTEvent.WINDOW_EVENT_MASK);
  try{
   var start=new CompletableFuture<Long>();
   EventQueue.invokeLater(()->{
    start.complete(System.nanoTime());
    action.open.run();
    EventQueue.invokeLater(()->marker.complete(System.nanoTime()));
   });
   long begin=start.get(5,TimeUnit.SECONDS);
   var dialog=opened.get(5,TimeUnit.SECONDS);
   var corner=new Point();
   EventQueue.invokeAndWait(()->corner.setLocation(dialog.getX()+5,dialog.getY()+5));
   long deadline=begin+TimeUnit.SECONDS.toNanos(5);
   for(;;){
    var pixel=robot.getPixelColor(corner.x,corner.y);
    // The dialogs have a blue-grey margin at this point. The owner is orange.
    if(pixel.getRed()>=30&&pixel.getRed()<48&&pixel.getGreen()>pixel.getRed()&&pixel.getBlue()>pixel.getGreen())break;
    if(System.nanoTime()>deadline)throw new AssertionError("first paint missing for "+action.title+": "+pixel);
    Thread.sleep(1);
   }
   long painted=System.nanoTime();
   EventQueue.invokeAndWait(dialog::dispose);
   robot.waitForIdle();
   return new Times(marker.get(5,TimeUnit.SECONDS)-begin,painted-begin);
  }finally{Toolkit.getDefaultToolkit().removeAWTEventListener(listener);}
 }
 private static JDialog shown(String title)throws Exception{
  var result=new AtomicReference<JDialog>();
  EventQueue.invokeAndWait(()->{
   for(Window window:Window.getWindows())
    if(window instanceof JDialog dialog&&dialog.isShowing()&&title.equals(dialog.getTitle()))result.set(dialog);
  });
  return result.get();
 }
 private static <T extends Component> T find(Container parent,Class<T> type,java.util.function.Predicate<T> matches){
  for(var child:parent.getComponents()){
   if(type.isInstance(child)&&matches.test(type.cast(child)))return type.cast(child);
   if(child instanceof Container container){
    var match=find(container,type,matches);
    if(match!=null)return match;
   }
  }
  return null;
 }
 private static void checkOutstandingReads(DiscSettingsTest.Manager manager,Robot robot)throws Exception{
  var started=new CountDownLatch(1);
  var release=new CountDownLatch(1);
  var finished=new CountDownLatch(1);
  var reads=new AtomicInteger();
  var album=new DiscSettings.AlbumKey("A","Artist",2000,null);
  try(var settings=new DiscSettings(manager,values->{},()->{
   reads.incrementAndGet();
   started.countDown();
   try{
    if(!release.await(5,TimeUnit.SECONDS))throw new AssertionError("blocked status read timed out");
   }catch(InterruptedException error){Thread.currentThread().interrupt();}
   finally{finished.countDown();}
   return new DiscSettings.ArtworkSource("自定义图片 cd.png",DiscSettings.ArtworkKind.CUSTOM);
  },()->album)){
   String title="当前专辑盘面样式";
   DiscAppearanceDialog.openAlbum();
   DiscAppearanceDialog.openAlbum();
   if(!started.await(5,TimeUnit.SECONDS))throw new AssertionError("album lookup did not start");
   // A later default-style request supersedes a pending album request.
   open(ACTIONS.get(0),robot);
   release.countDown();
   if(!finished.await(5,TimeUnit.SECONDS))throw new AssertionError("album lookup did not finish");
   DiscSettingsTest.flush();
   // FIFO on the EDT plus a subsequent successful album open verifies reusable state.
   DiscAppearanceDialog.openAlbum();
   robot.waitForIdle();
   JDialog dialog=null;
   for(int i=0;i<100&&dialog==null;i++){dialog=shown(title);if(dialog==null)Thread.sleep(10);}
   if(dialog==null||reads.get()!=2)throw new AssertionError("duplicate album open or lost subsequent request: reads="+reads.get()+", visible="+(dialog!=null)+", focus="+KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
   var visible=dialog;
   EventQueue.invokeAndWait(()->{
    if(find(visible,JLabel.class,label->label.getText().equals("打开时的盘面：自定义图片 cd.png"))==null)
     throw new AssertionError("album source missing");
    visible.dispose();
   });
   robot.waitForIdle();
   if(!settings.saveAppearance(new DiscSettings.Appearance(DiscSettings.Style.COLORED_VINYL,DiscSettings.VinylColor.RED)))
    throw new AssertionError("could not change default");
   DiscSettingsTest.flush();
   DiscAppearanceDialog.open();
   robot.waitForIdle();
   var defaults=shown("默认盘面样式");
   EventQueue.invokeAndWait(()->{
    if(find(defaults,JToggleButton.class,b->b.getText().equals("玫瑰红")&&b.isSelected())==null)
     throw new AssertionError("newly saved default missing on reopen");
    defaults.dispose();
   });
  }finally{release.countDown();}
  robot.waitForIdle();
  var statusStarted=new CountDownLatch(1);
  var releaseStatus=new CountDownLatch(1);
  var count=new AtomicInteger();
  try(var settings=new DiscSettings(manager,values->{},()->{
   count.incrementAndGet();
   statusStarted.countDown();
   try{if(!releaseStatus.await(5,TimeUnit.SECONDS))throw new AssertionError("status read timed out");}
   catch(InterruptedException error){Thread.currentThread().interrupt();}
   return new DiscSettings.ArtworkSource("使用自定义图片 cd.png",DiscSettings.ArtworkKind.CUSTOM);
  },()->album)){
   DiscOrderDialog.open();
   if(!statusStarted.await(5,TimeUnit.SECONDS))throw new AssertionError("order status missing");
   robot.waitForIdle();
   var order=shown("自定义盘面查找顺序");
   if(order==null)throw new AssertionError("slow status held back the order editor");
   Thread.sleep(650); // Cross one refresh tick while the original read is pending.
   EventQueue.invokeAndWait(order::dispose);
   releaseStatus.countDown();
   robot.waitForIdle();
   Thread.sleep(550);
   if(count.get()!=1||shown("自定义盘面查找顺序")!=null)throw new AssertionError("lookup repeated or closed editor reopened");
  }finally{releaseStatus.countDown();}
  System.out.println("PASS pending album selection, newest dialog, saved style on reopen, single in-flight order status and close");
 }
 private static JDialog openAlbumTitle()throws Exception{
  DiscAppearanceDialog.openAlbum();
  for(int i=0;i<100;i++){
   var dialog=shown("当前专辑盘面样式");
   if(dialog!=null)return dialog;
   Thread.sleep(10);
  }
  throw new AssertionError("album style dialog did not open");
 }
 private static void waitForTitleOffset(JViewport viewport,java.util.function.IntPredicate reached)throws Exception{
  long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(9);
  var position=new Point();
  do{
   EventQueue.invokeAndWait(()->position.setLocation(viewport.getViewPosition()));
   if(reached.test(position.x))return;
   Thread.sleep(30);
  }while(System.nanoTime()<deadline);
  throw new AssertionError("unexpected horizontal title offset "+position.x);
 }
 private static void checkScrollingAlbumTitle(DiscSettingsTest.Manager manager)throws Exception{
  String name="<html>Strong Heart & Mai Kuraki Premium Live One for all, All for one　中文专辑特别版 2026 ～ Encore";
  String artist="倉木麻衣";
  var album=new AtomicReference<>(new DiscSettings.AlbumKey(name,artist,2026,null));
  try(var settings=new DiscSettings(manager,values->{},()->new DiscSettings.ArtworkSource("默认盘面"),album::get)){
   var dialog=openAlbumTitle();
   var title=new AtomicReference<JViewport>();
   var overflow=new AtomicInteger();
   EventQueue.invokeAndWait(()->{
    var viewport=find(dialog,JViewport.class,v->v.getView() instanceof JLabel);
    if(viewport==null)throw new AssertionError("scrolling album title missing");
    title.set(viewport);
    var label=(JLabel)viewport.getView();
    if(!label.getText().equals(name+" · "+artist)||label.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey)!=null
      ||!label.getToolTipText().contains("&lt;html&gt;Strong Heart &amp;")){
     throw new AssertionError("title lost text or parsed album metadata as HTML");
    }
    overflow.set(label.getPreferredSize().width-viewport.getExtentSize().width);
    if(overflow.get()<=0)throw new AssertionError("sample title must overflow its viewport");
   });
   waitForTitleOffset(title.get(),x->x>0);
   waitForTitleOffset(title.get(),x->x==overflow.get());
   waitForTitleOffset(title.get(),x->x==0);
   waitForTitleOffset(title.get(),x->x>0);
   EventQueue.invokeAndWait(dialog::dispose);
   waitForTitleOffset(title.get(),x->x==0);
   album.set(new DiscSettings.AlbumKey("短专辑",artist,2026,null));
   var shortDialog=openAlbumTitle();
   EventQueue.invokeAndWait(()->{
    var viewport=find(shortDialog,JViewport.class,v->v.getView() instanceof JLabel);
    if(viewport==null||viewport.getView().getPreferredSize().width>viewport.getExtentSize().width)
     throw new AssertionError("short title unexpectedly overflows");
    title.set(viewport);
   });
   Thread.sleep(1300);
   EventQueue.invokeAndWait(()->{
    if(title.get().getViewPosition().x!=0)throw new AssertionError("short title scrolls unnecessarily");
    shortDialog.dispose();
   });
  }
  System.out.println("PASS album title scrolls to its full end, restarts, stops on close and keeps a fitting title static");
 }
 public static void main(String[] args)throws Exception{
  boolean compare=Arrays.asList(args).contains("--compare");
  var configReads=new Counter();
  var artworkReads=new Counter();
  var albumReads=new Counter();
  var file=Files.createTempDirectory("popup-settings").resolve("config.json");
  var manager=new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file)){
   @Override public ConfigHelper getConfig(String name){
    if("config.json".equals(name))configReads.read();
    return super.getConfig(name);
   }
  };
  var album=new DiscSettings.AlbumKey("Test Album","Artist",2024,null);
  var entry=new FramingAlbumLibrary.Entry(album,List.of("track"));
  Supplier<DiscSettings.ArtworkSource> source=()->{
   artworkReads.read();
   return new DiscSettings.ArtworkSource("全局默认 · 专辑封面 CD",DiscSettings.ArtworkKind.GENERATED);
  };
  var cover=new BufferedImage(480,480,BufferedImage.TYPE_INT_RGB);
  var player=new JFrame("Settings owner");
  var robot=new Robot();
  try(var previews=new PlayingCoverPreview(item->CompletableFuture.completedFuture(cover));
      var settings=new DiscSettings(manager,values->{},source,()->{albumReads.read();return album;});
      var framing=new CoverFramingDialog(settings,()->entry,(key,color)->null,previews)){
   EventQueue.invokeAndWait(()->{
    player.setUndecorated(true);
    player.getContentPane().setBackground(Color.ORANGE);
    player.setBounds(40,40,1250,860);
    player.setVisible(true);
   });
   previews.request(entry).get(5,TimeUnit.SECONDS);
   if(Arrays.asList(args).contains("--lifecycle")){
    checkOutstandingReads(manager,robot);
    return;
   }
   if(Arrays.asList(args).contains("--album-title")){
    checkScrollingAlbumTitle(manager);
    return;
   }
   for(var action:ACTIONS)open(action,robot);
   for(int delay:List.of(0,20)){
    configReads.delay=artworkReads.delay=delay;
    for(var action:ACTIONS){
     configReads.reset();artworkReads.reset();albumReads.reset();
     long[] dispatch=new long[5],paint=new long[5];
     for(int i=0;i<5;i++){
      var times=open(action,robot);
      dispatch[i]=times.dispatch;paint[i]=times.paint;
     }
     Arrays.sort(dispatch);Arrays.sort(paint);
     System.out.printf("%s delay=%d calls per 5 opens configEDT=%d artworkEDT=%d albumEDT=%d markerMedianMs=%.1f paintMedianMs=%.1f%n",
         action.title,delay,configReads.onEdt.get(),artworkReads.onEdt.get(),albumReads.onEdt.get(),dispatch[2]/1e6,paint[2]/1e6);
     if(!compare&&(configReads.onEdt.get()!=0||artworkReads.onEdt.get()!=0||albumReads.onEdt.get()!=0))
      throw new AssertionError("blocking settings lookup on EDT: "+action.title);
    }
   }
   if(!compare){
    checkOutstandingReads(manager,robot);
    checkScrollingAlbumTitle(manager);
   }
  }finally{EventQueue.invokeAndWait(()->{for(Window window:Window.getWindows())window.dispose();});}
 }
}
