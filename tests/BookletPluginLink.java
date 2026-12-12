package io.github.tigerjx95.spwcdprobe.qa;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.spw.workshop.api.WorkshopApi;
import java.lang.reflect.*;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import javax.swing.UIManager;
import kotlin.Unit;
import kotlin.jvm.functions.*;

/** Optional integration check. Pass a built Digital Disc and CUE .spmod on the host classpath. */
public final class BookletPluginLink {
 private static final String KEY="spw.cue.support.booklet.v1";
 private static URLClassLoader plugin(Path file)throws Exception{
  return new URLClassLoader(new URL[]{java.net.URI.create("jar:"+file.toUri()+"!/classes/").toURL()},BookletPluginLink.class.getClassLoader());
 }
 private static Object method(Object obj,String name,Object...args)throws Exception{
  var m=Arrays.stream(obj.getClass().getDeclaredMethods()).filter(x->x.getName().equals(name)&&x.getParameterCount()==args.length).findFirst().orElseThrow();
  m.setAccessible(true);return m.invoke(obj,args);
 }
 private static Method statik(Class<?> type,String name,int count){
  var m=Arrays.stream(type.getDeclaredMethods()).filter(x->x.getName().equals(name)&&x.getParameterCount()==count).findFirst().orElseThrow();
  m.setAccessible(true);return m;
 }
 private static MediaItem media(Path file,String id,int no){
  return new MediaItem("Whole "+id,"Artist","Test album","Artist",file.toString(),id,2026,"",no,120000,false,true);
 }
 private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("spw-booklet-exchange-");
  var api=Class.forName(WorkshopApi.class.getName()+"$Companion").getField("instance");
  Object previous=api.get(null);
  try(var disc=plugin(Path.of(args[0]).toAbsolutePath());var cue=plugin(Path.of(args[1]).toAbsolutePath())){
   var image=media(Files.createFile(dir.resolve("image.wav")),"image",1001);
   var song=media(Files.createFile(dir.resolve("song.wav")),"song",2001);
   Files.writeString(dir.resolve("image.cue"),"FILE \"image.wav\" WAVE\n  TRACK 01 AUDIO\n    TITLE \"Opening\"\n    INDEX 01 00:00:00\n  TRACK 06 AUDIO\n    TITLE \"Finale\"\n    INDEX 01 01:00:00\n");
   Map<String,MediaItem> songs=Map.of("image",image,"song",song);
   var library=Proxy.newProxyInstance(WorkshopApi.class.getClassLoader(),new Class<?>[]{WorkshopApi.Library.class},(o,m,a)->{
    if(m.getName().equals("getTrackById"))return CompletableFuture.completedFuture(songs.get(a[0]));
    throw new UnsupportedOperationException(m.getName());
   });
   api.set(null,Proxy.newProxyInstance(WorkshopApi.class.getClassLoader(),new Class<?>[]{WorkshopApi.class},
       (o,m,a)->m.getReturnType()==WorkshopApi.Library.class?library:null));
   var probe=cue.loadClass("spw.cue.LibraryProbe");var raw=probe.getField("INSTANCE").get(null);
   var find=statik(probe,"findAlbumCueSources",2);
   Function2<Object,Object,Object> resolve=(ids,active)->{try{return find.invoke(raw,ids,active);}catch(Exception e){throw new IllegalStateException(e);}};
   var requests=new ArrayList<String>();
   Function5<MediaItem,Long,Boolean,Boolean,Object,Unit> play=(item,ms,change,replace,context)->{
    requests.add(item.getId()+"/"+ms+"/"+change);return Unit.INSTANCE;
   };
   var type=cue.loadClass("spw.cue.CueBookletLink");
   var ctor=Arrays.stream(type.getConstructors()).filter(c->c.getParameterCount()==7).findFirst().orElseThrow();
   var link=(AutoCloseable)ctor.newInstance((Function0<Boolean>)()->true,(Function0<Object>)()->null,
       (Function0<Object>)()->null,(Function1<String,Long>)id->67000L,play,(Function0<MediaItem>)()->image,resolve);
   try(link){
    type.getMethod("install").invoke(link);
    String prefix="io.github.tigerjx95.spwcdprobe.";
    var book=disc.loadClass(prefix+"JewelCaseBooklet");
    var port=disc.loadClass(prefix+"BookletCue");
    Object album=statik(book,"group",3).invoke(null,image,List.of(song,image),true);
    album=statik(port,"expand",2).invoke(null,album,UIManager.get(KEY));
    var rows=(List<?>)method(album,"rows");
    check(rows.size()==3&&method(rows.get(1),"number").equals("06"),"original cue number in the installed .spmods");
    check(method(rows.get(1),"title").equals("Finale")&&method(rows.get(1),"duration").equals(60000L),"individual title and duration");
    check(method(album,"duration").equals(240000L)&&method(album,"title").equals("Test album"),"album total and spine title");
    Object plan=method(album,"cue");var control=statik(port,"control",5);
    check(Boolean.TRUE.equals(control.invoke(null,plan,"enter","first",image,-1L))&&requests.isEmpty(),"silent open");
    check(Boolean.TRUE.equals(control.invoke(null,plan,"play","first",image,4500L))&&requests.equals(List.of("image/60000/false")),"same WAV seek to track 06");
    check(Boolean.FALSE.equals(control.invoke(null,plan,"leave","expired",image,4500L)),"stale close cannot cancel the active scope");
    check(Boolean.TRUE.equals(control.invoke(null,plan,"leave","first",image,4500L))&&requests.size()==1,"silent return");
   }
   check(UIManager.get(KEY)==null,"optional link removed on stop");
   System.out.println("PASS: packaged plugins in sibling loaders, real external CUE discovery, track 06 at 60000 ms, silent scope changes and cleanup");
  }finally{
   api.set(null,previous);
   try(var files=Files.walk(dir)){for(var file:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(file);}
  }
 }
}
