package io.github.tigerjx95.spwcdprobe;

import io.github.tigerjx95.spwcdprobe.LocalDiscService.LookupOrder;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.swing.*;
import static io.github.tigerjx95.spwcdprobe.LocalDiscServiceTest.*;
import static io.github.tigerjx95.spwcdprobe.FlacPicturesTest.flac;
import static io.github.tigerjx95.spwcdprobe.FlacPicturesTest.picture;

/** Exercise both the persisted preference and the actual worker, with two distinct disc images. */
public class DiscPriorityTest {
 static final int RED=0xffff0000,BLUE=0xff0000ff,GREEN=0xff00ff00;
 static final LookupOrder FIRST=new LookupOrder(LocalDiscService.DEFAULT_NAMES,true);
 static final LookupOrder CUSTOM=new LookupOrder(List.of("disc.png","cd.jpg","cd.png","disc.jpg"),true);
 static void expect(LocalDiscService<Asset> service,String song,String source,int color)throws Exception{
  service.poll();
  var info=service.artworkStatus(song);
  var image=get(service,song);
  check(info.resolved()&&Objects.equals(info.fileName(),source),"source "+source+" but got "+info);
  check(source==null?image==null:image!=null&&image.png.getRGB(32,12)==color,"painted pixels "+source);
 }
 static void lookup(Path dir)throws Exception{
  var audio=dir.resolve("Album CD2.FLAC");
  var next=dir.resolve("Album CD1.flac");
  var third=dir.resolve("Track.wav");
  var red=png(RED);var blue=png(BLUE);var green=png(GREEN);
  var numbered=Files.write(dir.resolve("cd2.png"),red);
  var alias=Files.write(dir.resolve("disc2.png"),green);
  var generic=Files.write(dir.resolve("cd.png"),green);
  flac(audio,picture(3,red),picture(6,new byte[25]),picture(6,blue),picture(6,green));
  flac(next,picture(3,red),picture(4,red),picture(5,red),picture(20,red));
  Files.copy(audio,third);
  var song=new AtomicReference<>(audio.toUri().toString());
  var clock=new AtomicLong(10_000_000_000L);
  var made=new ArrayList<Asset>();
  try(var service=new LocalDiscService<Asset>(song::get,(b,w,h)->{
    var a=new Asset(b);made.add(a);return a;
   },()->{},msg->{},clock::get)){
   expect(service,song.get(),"cd2.png",RED);
   for(int i=0;i<10;i++){
    service.setOrder(FIRST);
    check(get(service,song.get()).png.getRGB(32,12)==RED,"keep published image until the next result");
    expect(service,song.get(),"FLAC 内嵌盘面",BLUE);
    service.setOrder(LookupOrder.DEFAULT);
    expect(service,song.get(),"cd2.png",RED);
   }
   check(made.size()==2,"preference change reuses the file cache");
   service.setOrder(CUSTOM);
   expect(service,song.get(),"FLAC 内嵌盘面",BLUE);
   // An inactive cached image still has to pass the next file check.
   Files.write(numbered,new byte[25]);service.setOrder(LookupOrder.DEFAULT);
   expect(service,song.get(),"disc2.png",GREEN);
   Files.write(numbered,red);service.setOrder(FIRST);
   expect(service,song.get(),"FLAC 内嵌盘面",BLUE);
   service.setOrder(LookupOrder.DEFAULT);
   expect(service,song.get(),"cd2.png",RED);
   service.setOrder(CUSTOM);
   song.set(next.toString());expect(service,song.get(),"cd.png",GREEN);
   song.set(third.toString());expect(service,song.get(),"cd.png",GREEN);
   flac(audio,picture(6,new byte[31]),picture(20,blue));
   song.set(audio.toString());expect(service,song.get(),"disc2.png",GREEN);
   Files.delete(alias);clock.addAndGet(2_000_000_000L);
   expect(service,song.get(),"cd2.png",RED);
   Files.delete(numbered);clock.addAndGet(2_000_000_000L);
   expect(service,song.get(),"cd.png",GREEN);
   Files.delete(generic);clock.addAndGet(2_000_000_000L);
   expect(service,song.get(),null,0);
   flac(audio,picture(6,blue));clock.addAndGet(2_000_000_000L);
   expect(service,song.get(),"FLAC 内嵌盘面",BLUE);
  }
  for(var a:made)check(a.closed==1,"asset released exactly once");
 }
 static void superseded(Path dir)throws Exception{
  Path file=dir.resolve("song.flac");
  flac(file,picture(6,png(BLUE)));Files.write(dir.resolve("cd.png"),png(RED));
  var stale=new AtomicReference<Asset>();var started=new CountDownLatch(1);var release=new CountDownLatch(1);
  try(var service=new LocalDiscService<Asset>(file::toString,(b,w,h)->{
    var a=new Asset(b);
    if(stale.compareAndSet(null,a)){started.countDown();check(release.await(5,TimeUnit.SECONDS),"release old decode");}
    return a;
   },()->{},msg->{})){
   service.setOrder(FIRST);
   var decoding=CompletableFuture.runAsync(service::poll);
   try{
    check(started.await(5,TimeUnit.SECONDS),"started embedded decode");
    service.setOrder(LookupOrder.DEFAULT);
   }finally{release.countDown();}
   decoding.get(5,TimeUnit.SECONDS);
   check(stale.get().closed==1&&get(service,file.toString())==null,"discard outstanding embedded decode");
   expect(service,file.toString(),"cd.png",RED);
  }
 }
 static void persistence(Path dir)throws Exception{
  check(LookupOrder.parse(null).equals(LookupOrder.DEFAULT),"fresh defaults");
  check(LookupOrder.parse("x".repeat(2049)).equals(LookupOrder.DEFAULT),"overlong value");
  check(LookupOrder.parse("../bad,cd.png,../other").equals(LookupOrder.DEFAULT),"whitelist");
  check(LocalDiscService.candidateNames(CUSTOM.encode()).equals(CUSTOM.files()),"older versions retain the file order");
  var file=dir.resolve("config.json");
  var manager=new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file));
  manager.appearance.set(DiscSettings.LOCAL_NAMES_KEY,String.join(",",CUSTOM.files()));
  check(manager.appearance.save(),"seed old plugin setting");
  var current=new AtomicReference<LookupOrder>();
  try(var settings=new DiscSettings(manager,v->current.set(v.lookupOrder()))){
   check(settings.order().equals(new LookupOrder(CUSTOM.files(),false)),"old files retained, external first");
   check(settings.saveOrder(CUSTOM),"save both choices");
   DiscSettingsTest.flush();check(current.get().equals(CUSTOM),"live update");
   manager.fire();DiscSettingsTest.flush();
   check(settings.entrySettings().lookupOrder().equals(CUSTOM),"host config refresh");
  }
  try(var settings=new DiscSettings(new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file)),v->{})){
   check(settings.order().equals(CUSTOM),"restart retains both choices");
   check(settings.saveOrder(LookupOrder.DEFAULT),"save reset");
  }
  try(var settings=new DiscSettings(new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file)),v->{})){
   check(settings.order().equals(LookupOrder.DEFAULT),"restart after reset");
  }
 }
 static <T> T find(Component c,Class<T> type,String text){
  if(type.isInstance(c)&&(text==null||c instanceof AbstractButton b&&text.equals(b.getText())
     ||c instanceof JLabel l&&l.getText().startsWith(text)))return type.cast(c);
  if(c instanceof Container p)for(Component child:p.getComponents()){
   T found=find(child,type,text);if(found!=null)return found;
  }
  return null;
 }
 static void editor()throws Exception{
  var saved=new CompletableFuture<LookupOrder>();var closed=new AtomicBoolean();
  SwingUtilities.invokeAndWait(()->{
   var p=DiscOrderDialog.content(CUSTOM,saved::complete,()->closed.set(true),()->CompletableFuture.completedFuture(null));
   var list=find(p,JList.class,null);var embedded=find(p,JToggleButton.class,"FLAC 内嵌优先");
   var external=find(p,JToggleButton.class,"外置图片优先");
   check(embedded.isSelected()&&list.getModel().getSize()==4&&list.getModel().getElementAt(0).equals("disc.png"),"load editor");
   check(list.getScrollableTracksViewportWidth(),"short displays need only vertical scrolling");
   list.setSelectedIndex(0);
   var down=KeyStroke.getKeyStroke("alt DOWN");
   list.getActionForKeyStroke(down).actionPerformed(new java.awt.event.ActionEvent(list,0,"down"));
   check(list.getModel().getElementAt(1).equals("disc.png"),"reorder external images");
   external.doClick(0);
   check(list.getModel().getElementAt(1).equals("disc.png"),"source switch keeps external ranks");
   check(find(p,JLabel.class,"同碟号图片")!=null,"external order preview");
   find(p,JButton.class,"取消").doClick(0);check(closed.get()&&!saved.isDone(),"cancel without saving");
   var panel=DiscOrderDialog.content(CUSTOM,saved::complete,()->{},()->CompletableFuture.completedFuture(null));
   find(panel,JButton.class,"恢复默认").doClick(0);
   check(find(panel,JToggleButton.class,"外置图片优先").isSelected()&&
      find(panel,JList.class,null).getModel().getElementAt(0).equals("cd.png"),"reset both choices");
   find(panel,JToggleButton.class,"FLAC 内嵌优先").doClick(0);
   check(find(panel,JLabel.class,"FLAC 内嵌盘面")!=null,"embedded order preview");
   find(panel,JButton.class,"确认").doClick(0);
  });
  check(saved.get(5,TimeUnit.SECONDS).equals(FIRST),"editor submits one snapshot");
 }
 public static void main(String[] args)throws Exception{
  var root=Files.createTempDirectory("spw-source-order");
  try{
   lookup(Files.createDirectory(root.resolve("album")));
   superseded(Files.createDirectory(root.resolve("inflight")));
   persistence(Files.createDirectory(root.resolve("config")));
   editor();
  }finally{
   try(var paths=Files.walk(root)){
    for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);
   }
  }
  System.out.println("PASS FLAC disc priority, fallback, live changes, stale decode, config migration, restart and editor actions");
 }
}
