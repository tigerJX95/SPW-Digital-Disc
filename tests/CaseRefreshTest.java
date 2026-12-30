package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import com.xuncorp.spw.workshop.api.*;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.swing.SwingUtilities;

public final class CaseRefreshTest {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static Field field(Class<?> t,String n)throws Exception{
  var f=t.getDeclaredField(n);f.setAccessible(true);return f;
 }
 private static MediaItem item(String path,String id,String album,String title,boolean favorite,boolean readable){
  return new MediaItem(title,"Artist",album,"Artist",path,id,2026,"",1,180000,favorite,readable);
 }
 private static void queues(){
  var a=item("/music/one.flac","a","A","first",false,true);
  var b=item("/music/two.flac","b","A","second",false,true);
  var c=item("/music/three.flac","c","B","third",false,true);
  var original=BookletQueue.Playlist.of(List.of(a,b));
  var pool=Arrays.asList(a,b,c,null,item(" ","a","A","x",false,true),
      item("/music/four.flac"," ","B","x",false,true),item("/music/five.flac","b","A","x",false,false));
  var random=new Random(3117);
  int same=0,changed=0;
  for(int i=0;i<2000;i++){
   var sequence=new ArrayList<MediaItem>();
   for(int j=random.nextInt(13);j>0;j--)sequence.add(pool.get(random.nextInt(pool.size())));
   var expected=BookletQueue.Playlist.of(sequence);
   var result=BookletQueue.Playlist.refresh(original,sequence,true);
   boolean identical=expected.index().equals(original.index());
   if(identical)same++;else changed++;
   check(identical?result==null:result!=null&&result.index().equals(expected.index()),"order, membership or eligibility");
  }
  check(same>0&&changed>0,"both comparison outcomes");
  var retry=BookletQueue.Playlist.refresh(original,List.of(a,b),false);
  check(retry!=null&&retry.index().equals(original.index()),"failed restore must retry");
  check(BookletQueue.Playlist.refresh(original,List.of(a,b,a,b),true)==null,"deduplication");
  check(BookletQueue.Playlist.refresh(original,List.of(b,a),true).index().get("a")==1,"changed order");
 }
 private static CompletableFuture<?> exercise(Path folder)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","test",folder.toString(),"1.20.0",Channel.Steam));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructor(CdPageProbePlugin.class);ctor.setAccessible(true);
  var frame=ctor.newInstance(plugin);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);motion.enter();
  var refresh=type.getDeclaredMethod("refreshCase",MediaItem.class,String.class,long.class);refresh.setAccessible(true);
  var key=field(type,"caseKey");
  var state=(MutableState<?>)field(type,"caseCurrent").get(frame);
  var file=folder.resolve("track.flac").toString();
  refresh.invoke(frame,item(file,"same","A","song",false,true),null,System.nanoTime());
  Object first=key.get(frame);
  refresh.invoke(frame,item(file,"same","A","song",true,true),null,System.nanoTime());
  check(first==key.get(frame),"unrelated flag must not trigger a library scan");
  refresh.invoke(frame,item(file,"same","B","song",true,true),null,System.nanoTime());
  check(((MediaItem)state.getValue()).getAlbum().equals("B")&&
      ((JewelCaseBooklet.Key)key.get(frame)).title().equals("b"),"same path and ID, new album");
  Object previous=key.get(frame);
  refresh.invoke(frame,item(file,"same","B","updated",true,true),null,System.nanoTime());
  check(((MediaItem)state.getValue()).getTitle().equals("updated")&&previous!=key.get(frame),"title update within album");

  // Hold the EDT until the burst ends. Worker completions cannot publish during the burst.
  var rear=type.getDeclaredMethod("refreshRear",MediaItem.class,boolean.class);rear.setAccessible(true);
  var request=field(type,"caseRearRequest");
  var pending=field(type,"pendingRear");
  var busy=field(type,"rearBusy");
  for(int i=0;i<256;i++){
   var track=item(folder.resolve(i+".flac").toString(),"id"+i,"B","t",false,true);
   rear.invoke(frame,track,false);
   check(busy.getBoolean(frame)&&pending.get(frame)!=null&&!((CompletableFuture<?>)request.get(frame)).isDone(),
       "only the latest read waits behind the current one");
  }
  var clear=type.getDeclaredMethod("clearCase");clear.setAccessible(true);clear.invoke(frame);
  check(request.get(frame)==null&&pending.get(frame)==null,"close invalidates both requests");
  rear.invoke(frame,item(file,"last","C","song",false,true),false);
  return (CompletableFuture<?>)request.get(frame);
 }
 public static void main(String[] args)throws Exception{
  queues();
  Path folder=Files.createTempDirectory("spw-case-tags");
  try{
   var call=new FutureTask<CompletableFuture<?>>(() -> exercise(folder));
   SwingUtilities.invokeAndWait(call);
   check(call.get().get(10,TimeUnit.SECONDS)!=null,"new read runs after close and immediate reopen");
   SwingUtilities.invokeAndWait(()->{});
  }finally{Files.deleteIfExists(folder);}
  System.out.println("PASS: order comparison against 2000 sequences, tag refresh, 256 rear changes and reopen");
 }
}
