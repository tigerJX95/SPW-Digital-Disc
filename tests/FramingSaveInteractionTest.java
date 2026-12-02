package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.config.ConfigHelper;
import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.*;

/** Graphical regression with one delayed cover and one controlled configuration write failure. */
public class FramingSaveInteractionTest {
 private static final String TITLE="封面裁切与盘面取景";

 private static JDialog dialog(String title){
  for(var window:Window.getWindows())
   if(window instanceof JDialog d&&d.isShowing()&&title.equals(d.getTitle()))return d;
  return null;
 }

 private static AbstractButton button(Container parent,String label){
  for(var child:parent.getComponents()){
   if(!child.isShowing())continue;
   if(child instanceof AbstractButton b&&label.equals(b.getText()))return b;
   if(child instanceof Container nested){
    var result=button(nested,label);
    if(result!=null)return result;
   }
  }
  return null;
 }

 private static void awaitOnEdt(BooleanSupplier condition,String failure)throws Exception{
  long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
  while(System.nanoTime()<deadline){
   var reached=new AtomicBoolean();
   SwingUtilities.invokeAndWait(()->reached.set(condition.getAsBoolean()));
   if(reached.get())return;
   Thread.sleep(20);
  }
  throw new AssertionError(failure);
 }

 public static void main(String[] args)throws Exception{
  var file=Files.createTempDirectory("framing-save").resolve("config.json");
  var original=new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file));
  var started=new CountDownLatch(1);
  var release=new CountDownLatch(1);
  var failOnce=new AtomicBoolean(true);
  var failingStore=(ConfigHelper)Proxy.newProxyInstance(ConfigHelper.class.getClassLoader(),new Class<?>[]{ConfigHelper.class},
      (proxy,method,arguments)->{
       if(method.getName().equals("save")&&failOnce.compareAndSet(true,false)){
        started.countDown();
        if(!release.await(10,TimeUnit.SECONDS))throw new AssertionError("write was not released");
        return false;
       }
       return method.invoke(original.appearance,arguments);
      });
  var manager=new DiscSettingsTest.Manager(file,original.helper){
   @Override public ConfigHelper getConfig(String name){return DiscSettings.APPEARANCE_CONFIG.equals(name)?failingStore:super.getConfig(name);}
  };
  var album=new FramingAlbumLibrary.Entry(new DiscSettings.AlbumKey("Test",null,0,null),List.of("track"));
  var slow=new CompletableFuture<BufferedImage>();
  var player=new JFrame("Test player");
  var robot=new Robot();
  try(var previews=new PlayingCoverPreview(entry->slow);
      var settings=new DiscSettings(manager,values->{});
      var framing=new CoverFramingDialog(settings,()->album,(key,color)->null,previews)){
   SwingUtilities.invokeAndWait(()->{
    player.setUndecorated(true);
    player.setBounds(25,25,1200,860);
    player.setVisible(true);
   });
   var waiting=previews.request(album);
   CoverFramingDialog.open();
   awaitOnEdt(()->dialog(TITLE)!=null,"editor failed to open");
   var otherMode=new AtomicReference<Point>();
   SwingUtilities.invokeAndWait(()->{
    var editor=dialog(TITLE);
    button(editor,"自动裁切对边").doClick(0);
    var other=button(editor,"仅裁右侧白边");
    var center=new Point(other.getWidth()/2,other.getHeight()/2);
    SwingUtilities.convertPointToScreen(center,other);
    otherMode.set(center);
    button(editor,"确认").doClick(0);
   });
   if(!started.await(5,TimeUnit.SECONDS))throw new AssertionError("save never started");
   robot.mouseMove(otherMode.get().x,otherMode.get().y);
   robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
   robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
   robot.waitForIdle();
   var frozen=new AtomicBoolean();
   SwingUtilities.invokeAndWait(()->frozen.set(button(dialog(TITLE),"自动裁切对边").isSelected()));
   var cover=new BufferedImage(160,160,BufferedImage.TYPE_INT_RGB);
   var brush=cover.createGraphics();
   brush.setColor(Color.BLUE);brush.fillRect(0,0,160,160);brush.dispose();
   slow.complete(cover);
   waiting.get(3,TimeUnit.SECONDS);
   robot.waitForIdle();
   release.countDown();
   awaitOnEdt(()->dialog("保存失败")!=null,"save failure was not reported");
   SwingUtilities.invokeAndWait(()->dialog("保存失败").dispose());
   robot.waitForIdle();
   var preview=new AtomicBoolean();
   SwingUtilities.invokeAndWait(()->{
    var editor=dialog(TITLE);
    var box=editor.getBounds();
    preview.set(robot.getPixelColor(box.x+box.width/2,box.y+box.height/2).equals(Color.BLUE));
    if(!editor.isEnabled())throw new AssertionError("failed save left editor disabled");
    button(editor,"确认").doClick(0);
   });
   awaitOnEdt(()->dialog(TITLE)==null,"successful retry did not close the editor");
   var saved=settings.coverFraming().mode();
   System.out.println("input protected="+frozen.get()+", incoming cover displayed="+preview.get()+", saved on retry="+saved);
   if(!preview.get()||!frozen.get()||saved!=CoverWhiteBorders.Mode.PAIRED)
    throw new AssertionError("pending cover, selected crop, or retry was lost");
  }finally{
   release.countDown();
   SwingUtilities.invokeAndWait(()->{for(Window w:Window.getWindows())w.dispose();});
  }
 }
}
