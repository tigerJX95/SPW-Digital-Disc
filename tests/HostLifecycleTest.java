package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.drawscope.DrawScope;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import com.xuncorp.spw.workshop.api.config.ConfigHelper;
import com.xuncorp.spw.workshop.api.WorkshopApi;
import com.xuncorp.spw.workshop.api.hook.*;
import java.lang.reflect.Proxy;
import javax.swing.SwingUtilities;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class HostLifecycleTest {
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 private static Field field(Object target,String name)throws NoSuchFieldException{
  Field result=target.getClass().getDeclaredField(name);result.setAccessible(true);return result;
 }
 private static void settings(Path dir)throws Exception{
  Path config=dir.resolve("config.json");
  var failure=new NoSuchMethodError("simulated host ABI mismatch");
  var manager=new DiscSettingsTest.Manager(config,DiscSettingsTest.helper(config)){
   @Override public void addConfigChangeListener(String name,Consumer<ConfigHelper> listener){
    super.addConfigChangeListener(name,listener);throw failure;
   }
   @Override public void removeConfigChangeListener(Consumer<ConfigHelper> listener){
    super.removeConfigChangeListener(listener);throw new IllegalStateException("cleanup");
   }
  };
  try{new DiscSettings(manager,value->{});throw new AssertionError("expected registration failure");}
  catch(NoSuchMethodError error){check(error==failure,"retain original startup error");}
  check(manager.listeners.isEmpty()&&manager.closes==1,"partially registered listener and manager must be released");
  check(failure.getSuppressed().length==1,"retain secondary cleanup error");
  var next=new DiscSettingsTest.Manager(config,DiscSettingsTest.helper(config));
  try(var settings=new DiscSettings(next,value->{})){check(next.listeners.size()==1,"one listener on fresh enable");}
  check(next.listeners.isEmpty()&&next.closes==1,"normal disable");
 }
 @SuppressWarnings("unchecked")
 private static void stop(Path dir)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","test",dir.toString(),"1.19.3",Channel.Steam));
  var hooks=(List<HookHandle>)field(plugin,"handles").get(plugin);
  var calls=new ArrayList<String>();
  hooks.add(()->calls.add("cover"));
  hooks.add(()->calls.add("painter"));
  var reel=DiscSurfaceRaster.reel(s->{});
  field(reel,"ready").set(reel,new DiscSurfaceRaster.Raster(){
   public void draw(DrawScope scope,float x,float y,float diameter){}
   public void close(){calls.add("reel");throw new UnsatisfiedLinkError("simulated native release failure");}
  });
  var vinyl=DiscSurfaceRaster.vinyl(s->{});
  field(plugin,"reelRasters").set(plugin,reel);field(plugin,"vinylSurfaceRaster").set(plugin,vinyl);
  plugin.stop();plugin.stop();
  check(calls.equals(List.of("reel","painter","cover")),"continue cleanup in reverse hook order, exactly once");
  check(hooks.isEmpty()&&field(vinyl,"closed").getBoolean(vinyl),"remaining resources closed");
  ((ExecutorService)field(plugin,"logWriter").get(plugin)).submit(()->{}).get(5,TimeUnit.SECONDS);
  String log=Files.readString(dir.resolve("cd-sample.log"));
  check(log.contains("STOP_WARNING stage=reel-raster cause=UnsatisfiedLinkError"),"stage and cause recorded");
 }
 private static void restart(Path dir,Channel channel,int cycles)throws Exception{
  var events=new ArrayList<String>();
  var registrar=new HookRegistrar(){
   boolean rejectPainter=true, rejectArtwork;
   HookHandle install(String name){events.add("+"+name);return ()->events.add("-"+name);}
   public HookHandle hookMethod(String owner,String name,List<String> args,MethodHook hook){
    if(name.equals("invokeSuspend")){
     check(owner.equals(HostCompatibility.current().artwork().task().name()),"installed artwork observer must use the verified task");
     if(rejectArtwork){events.add("!artwork");throw new UnsupportedOperationException("suspend hooks unavailable");}
     return install("artwork");
    }
    if(rejectPainter)throw new IllegalStateException("painter unavailable");
    return install("painter");
   }
   public HookHandle replaceComposable(String o,String n,String c,List<String> a,int priority,ComposableHook h){return install("cover");}
   public HookHandle afterComposable(String o,String n,String c,List<String> a,int p,ComposableHook h){throw new AssertionError(n);}
   public <S> HookHandle appendContent(String o,String n,String c,String slot,Class<S> t,List<String> a,int p,ContentHook<S> h){throw new AssertionError(n);}
  };
  Path file=dir.resolve("config.json");
  var managers=new ArrayList<DiscSettingsTest.Manager>();
  var loader=HostLifecycleTest.class.getClassLoader();
  var manager=Proxy.newProxyInstance(loader,new Class[]{WorkshopApi.Manager.class},(p,m,a)->{
   if(m.getName().equals("isPermissionGranted"))return true;
   if(m.getName().equals("createConfigManager")){
    var config=new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file));managers.add(config);return config;
   }
   throw new AssertionError(m);
  });
  var playback=Proxy.newProxyInstance(loader,new Class[]{WorkshopApi.Playback.class},(p,m,a)->null);
  var warnings=new ArrayList<String>();
  var ui=Proxy.newProxyInstance(loader,new Class[]{WorkshopApi.Ui.class},(p,m,a)->{
   if(m.getName().equals("toast")){warnings.add((String)a[0]);return null;}
   throw new AssertionError(m);
  });
  var previous=WorkshopApi.Companion.instance;
  var plugin=new CdPageProbePlugin(new PluginContext("test","test",dir.toString(),"unlisted-host",channel));
  try{
   WorkshopApi.Companion.setInstance((WorkshopApi)Proxy.newProxyInstance(loader,new Class[]{WorkshopApi.class},(p,m,a)->switch(m.getName()){
    case "getManager" -> manager;case "getHookRegistrar" -> registrar;case "getPlayback" -> playback;case "getUi" -> ui;default -> throw new AssertionError(m);
   }));
   var optional=CdPageProbePlugin.class.getDeclaredMethod("installCoverStatus");
   optional.setAccessible(true);
   Runnable installArtwork=()->{
    try{optional.invoke(plugin);}
    catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
   };
   SwingUtilities.invokeAndWait(()->{
    plugin.start();plugin.start();
    check(events.equals(List.of("+cover","-cover")),"mandatory hooks roll back without registering optional artwork");
    check(managers.size()==1&&managers.getFirst().listeners.size()==1&&warnings.size()==1,
       "failed display leaves one live settings manager and one warning");
    plugin.stop();
    check(managers.getFirst().listeners.isEmpty(),"degraded stop removes the settings listener");
    events.clear();registrar.rejectPainter=false;registrar.rejectArtwork=true;
    try{
     plugin.start();
     installArtwork.run();installArtwork.run();
     check(events.equals(List.of("+cover","+painter","!artwork")),"optional hook installs after startup and rejection is attempted once");
     check(warnings.size()==1,"optional hook rejection must leave the main presentation enabled without a warning");
     try{check(field(plugin,"running").getBoolean(plugin),"presentation remains running after suspend hook rejection");}
     catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
    }finally{plugin.stop();}
    check(events.equals(List.of("+cover","+painter","!artwork","-painter","-cover")),"mandatory hooks stay live until stop");
    events.clear();registrar.rejectArtwork=false;
    try{plugin.start();plugin.start();installArtwork.run();}finally{plugin.stop();plugin.stop();}
    var lifecycle=List.of("+cover","+painter","+artwork","-artwork","-painter","-cover");
    check(events.equals(lifecycle),"one registration per hook on retry");
    for(int i=0;i<cycles;i++){
     events.clear();
     plugin.start();installArtwork.run();
     try{
      check(field(plugin,"signatures").get(plugin)!=null&&field(plugin,"sourceObserver").get(plugin)!=null,
          "fresh artwork services and source observer");
     }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
     finally{plugin.stop();}
     try{
      check(field(plugin,"signatures").get(plugin)==null&&field(plugin,"sourceObserver").get(plugin)==null,
          "release signature service and source observer at each stop");
     }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
     check(events.equals(lifecycle),"balanced hook handles on every cycle");
    }
   });
   check(managers.size()==cycles+3&&managers.stream().allMatch(m->m.listeners.isEmpty()&&m.closes==1),"all settings lifetimes released");
  }finally{
   WorkshopApi.Companion.instance=previous;
   ((ExecutorService)field(plugin,"logWriter").get(plugin)).submit(()->{}).get(5,TimeUnit.SECONDS);
  }
  var log=Files.readAllLines(dir.resolve("cd-sample.log"));
  String mode=HostCompatibility.current().structural()?"STRUCTURAL":"KNOWN";
  check(log.stream().anyMatch(s->s.contains(" HOST_PROFILE ")&&s.contains(" mode="+mode)),
        "profile diagnostic "+mode);
  check(log.stream().anyMatch(s->s.contains("version=unlisted-host channel="+channel)), "channel diagnostic "+channel);
  check(log.stream().anyMatch(line->line.contains(" HOST_DETECTED ")&&line.contains(" defaults=CLASSIC/JEWEL")),
      "startup should identify the built-in defaults independently of the user's settings");
  check(log.stream()
      .anyMatch(line->line.contains(" START ")&&line.contains("entryTrace=on")),
      "successful startup must advertise default case logging");
 }
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("disc-lifecycle");
  try{
   var failures=new ArrayList<String>();
   try{settings(dir);}catch(AssertionError failure){failures.add(failure.toString());}
   try{stop(dir);}catch(AssertionError|LinkageError failure){failures.add(failure.toString());}
   check(failures.isEmpty(),failures.toString());
   restart(dir,Channel.MS,50);
   restart(dir,Channel.Steam,1);
  }finally{
   try(var paths=Files.walk(dir)){for(Path path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);}
  }
  System.out.println("PASS partial listener registration rollback, cleanup error preservation, isolated optional suspend-hook rejection, normal re-registration, isolated native disposal and repeated MS/Steam enable/disable cycles");
 }
}
