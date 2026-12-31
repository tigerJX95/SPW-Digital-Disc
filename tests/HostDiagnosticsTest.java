package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public class HostDiagnosticsTest {
 public static HostDiagnosticsTest service;
 private boolean broken,playing;
 public HostDiagnosticsTest getPlayer(){return this;}
 public boolean isPlaying(){
  if(broken)throw new IllegalStateException("private track path");
  return playing;
 }
 private static Field field(Class<?> type,String name)throws Exception{
  Field result=type.getDeclaredField(name);result.setAccessible(true);return result;
 }
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 private static <T> T proxy(Class<T> type,InvocationHandler handler){
  return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},handler));
 }
 private static void rotation()throws Exception{
  var reader=new PlaybackStateReader();
  var messages=new ArrayList<String>();
  field(PlaybackStateReader.class,"service").set(reader,HostDiagnosticsTest.class.getField("service"));
  field(PlaybackStateReader.class,"player").set(reader,HostDiagnosticsTest.class.getMethod("getPlayer"));
  field(PlaybackStateReader.class,"isPlaying").set(reader,HostDiagnosticsTest.class.getMethod("isPlaying"));
  var fixture=new HostDiagnosticsTest();service=fixture;fixture.broken=true;
  for(int i=0;i<8;i++)check(!reader.playing(messages::add),"failure should freeze rotation");
  service=null;check(!reader.playing(messages::add),"missing service should freeze rotation");
  check(messages.equals(List.of("ROTATION_STATE_UNAVAILABLE stage=read cause=IllegalStateException")),"single diagnostic, no track path or premature recovery");
  service=fixture;fixture.broken=false;
  check(!reader.playing(messages::add),"paused recovery should stay paused");
  fixture.playing=true;check(reader.playing(messages::add),"rotation resumes on play");
  check(messages.size()==2&&messages.get(1).equals("ROTATION_STATE_RECOVERED stage=read"),"single recovery");
  fixture.broken=true;check(!reader.playing(messages::add)&&messages.size()==3,"new outage recorded");
 }
 private static void startup(Path dir,Set<PluginPermission> missing,String diagnostic,boolean rejectHost)throws Exception{
  Path config=dir.resolve("config.json");
  var settingsManager=new DiscSettingsTest.Manager(config,DiscSettingsTest.helper(config));
  var updates=new ArrayList<String>();
  var ui=proxy(WorkshopApi.Ui.class,(p,m,a)->{
   if(m.getName().equals("toast")){updates.add((String)a[0]);return null;}
   throw new AssertionError(m);
  });
  var manager=proxy(WorkshopApi.Manager.class,(p,m,a)->switch(m.getName()){
   case "isPermissionGranted" -> !missing.contains(a[0]);
   case "createConfigManager" -> {updates.add("settings");yield settingsManager;}
   default -> throw new AssertionError(m);
  });
  WorkshopApi.Companion.setInstance(proxy(WorkshopApi.class,(p,m,a)->switch(m.getName()){
   case "getManager" -> manager;
   case "getUi" -> ui;
   case "getHookRegistrar" -> {
    if(rejectHost||!missing.isEmpty())throw new AssertionError("must check host and permissions before requesting hooks");
    throw new IllegalStateException("private hook message");
   }
   default -> throw new AssertionError(m);
  }));
  Path log=dir.resolve("cd-sample.log");Files.deleteIfExists(log);
  var plugin=new CdPageProbePlugin(new PluginContext("test","candidate",dir.resolve("plugin.spmod").toString(),"test",Channel.Steam));
  plugin.start();plugin.start();
  try{
   var settings=(DiscSettings)field(CdPageProbePlugin.class,"discSettings").get(plugin);
   check(settings!=null&&settingsManager.listeners.size()==1,"settings remain installed");
   check(((List<?>)field(CdPageProbePlugin.class,"handles").get(plugin)).isEmpty()
       &&field(CdPageProbePlugin.class,"animationClock").get(plugin)==null,"display hooks and timer stay off");
   check(updates.size()==2&&updates.getFirst().equals("settings")&&updates.getLast().contains("仍可打开插件设置"),
       "one setup and one useful warning across repeated start");
   var order=List.of("disc.jpg","disc.png","cd.jpg","cd.png");
   check(settings.saveOrder(new LocalDiscService.LookupOrder(order,false)),"usable local settings during degraded startup");
   check(DiscSettingsTest.helper(config.resolveSibling(DiscSettings.APPEARANCE_CONFIG))
       .get(DiscSettings.LOCAL_NAMES_KEY,"").equals(String.join(",",order)),"saved order persists");
   if(missing.contains(PluginPermission.LIBRARY_READ))check(!FramingAlbumLibrary.canReadLibrary(),"library unavailable without permission");
  }finally{plugin.stop();}
  check(settingsManager.listeners.isEmpty()&&settingsManager.closes==1,"degraded stop frees settings");
  var send=CdPageProbePlugin.class.getDeclaredMethod("report",String.class);
  send.setAccessible(true);
  String sample=new EntryTiming(0,26,true).summary(1);
  check(sample.length()>512&&sample.length()<1024,"long timing fixture");
  send.invoke(plugin,sample);
  send.invoke(plugin,"ORDINARY "+"x".repeat(503)+"UNEXPECTED");
  String suffix=" gapEdtUs=130 gapWakeToDrawUs=26000 gapTrayFrom=EDGE gapTrayTo=EDGE packaging=GATEFOLD pattern=MARBLE";
  for(String prefix:new String[]{"ORBIT_SLOW ","ORBIT_OK ","ORBIT_INTERRUPTED ","ORBIT_FIRST_ENTER ",
       "COVER_RETURN_HANDOFF ","ENTRY_TIMING ","ENTRY_FRAME ","ENTRY_TRACE "}){
   String full=prefix+"z".repeat(1536-prefix.length()-suffix.length())+suffix;
   send.invoke(plugin,full+"UNEXPECTED");
  }
  send.invoke(plugin,"CHECK\r\nA\u2028B\u2029C\u202eD");
  var writer=(ExecutorService)field(CdPageProbePlugin.class,"logWriter").get(plugin);
  writer.submit(()->{}).get(5,TimeUnit.SECONDS);
  String text=Files.readString(log);
  check(text.contains(sample)&&text.contains("gapPendingUs=")&&text.contains("hostResumes="),"truncated entry summary");
  check(text.lines().filter(line->line.endsWith(suffix)).count()>=8,"keep final diagnostic fields past 1024");
  check(!text.contains("UNEXPECTED")&&text.contains("CHECK  A B C D"),"diagnostics are still bounded and single-line");
  check(text.contains("HOST_DETECTED plugin=candidate")&&text.contains(diagnostic),text);
  var run=(String)field(CdPageProbePlugin.class,"pluginRun").get(plugin);
  check(!run.equals("none")&&run.matches("[0-9a-z]{1,13}"),"bounded startup label");
  check(text.lines().filter(line->line.contains("HOST_DETECTED ")&&line.endsWith(" pluginRun="+run)).count()==1,
      "one start label across duplicate start calls");
  check(!text.contains("private hook message"),"host exception text should stay out of diagnostics");
 }
 public static void main(String[] args)throws Exception{
  rotation();
  var relative=new CdPageProbePlugin(new PluginContext("test","candidate","plugin.spmod","1.19.3",Channel.MS));
  check(field(CdPageProbePlugin.class,"log").get(relative).equals(Path.of("cd-sample.log").toAbsolutePath()),"relative installed package path");
  Path dir=Files.createTempDirectory("spw-host-diagnostic");
  var previous=WorkshopApi.Companion.instance;
  try{
   if(Arrays.asList(args).contains("--unverified-host")){
    startup(dir,Set.of(),"HOST_REJECTED stage=host-profile",true);
   }else{
    startup(dir,Set.of(PluginPermission.CLASS_TRANSFORM),"DISPLAY_UNAVAILABLE stage=permissions missing=class-transform",false);
    startup(dir,Set.of(PluginPermission.LIBRARY_READ),"DISPLAY_UNAVAILABLE stage=permissions missing=library-read",false);
    startup(dir,Set.of(PluginPermission.CLASS_TRANSFORM,PluginPermission.LIBRARY_READ),"DISPLAY_UNAVAILABLE stage=permissions missing=class-transform, library-read",false);
    startup(dir,Set.of(),"DISPLAY_UNAVAILABLE stage=cover-hook cause=IllegalStateException",false);
   }
  }finally{
   WorkshopApi.Companion.instance=previous;
   try(var paths=Files.walk(dir)){for(Path path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);}
  }
  System.out.println("PASS startup diagnostics, exact permissions, partial startup cleanup and rotation outage/recovery");
 }
}
