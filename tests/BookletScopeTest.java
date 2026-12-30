package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import com.xuncorp.pisces.PiscesMediaItem;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import kotlin.ResultKt;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.intrinsics.IntrinsicsKt;
import kotlinx.coroutines.flow.StateFlow;
import kotlinx.coroutines.flow.StateFlowKt;

public class BookletScopeTest {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static Field field(Class<?> type,String name)throws Exception{
  var field=type.getDeclaredField(name);field.setAccessible(true);return field;
 }

 public enum Mode { NORMAL }
 public record Wrapped(int id,Object item){}
 public record Snapshot(Mode mode,List<Wrapped> ordered,int current,List<Wrapped> shuffled,int index,boolean ready){}
 public static class QueueModel {
  List<PiscesMediaItem> items;
  int writes;
  boolean suspend;
  List<PiscesMediaItem> applying;
  Continuation<Object> suspended;
  public StateFlow<Snapshot> snapshot(){
   var entries=new ArrayList<Wrapped>();
   for(var item:items)entries.add(new Wrapped(entries.size(),item));
   return StateFlowKt.MutableStateFlow(new Snapshot(Mode.NORMAL,entries,0,List.of(),-1,true));
  }

  public Object replace(List<PiscesMediaItem> list,int anchor,Continuation<Object> continuation){
   check(anchor>=0&&anchor<list.size(),"native write receives a valid current-track anchor");
   writes++;
   if(suspend){
    suspend=false;
    applying=list;
    suspended=continuation;
    return IntrinsicsKt.getCOROUTINE_SUSPENDED();
   }
   items=list;
   return Unit.INSTANCE;
  }

  void finish(boolean success){
   if(success)items=applying;
   var continuation=suspended;
   suspended=null;
   continuation.resumeWith(success?Unit.INSTANCE:ResultKt.createFailure(new IllegalStateException("injected failure")));
  }
 }

 public static class FakeService {
  final QueueModel model=new QueueModel();
  public static QueueModel access$getPlaybackQueue$p(FakeService service){return service.model;}
 }

 public static class FakeController {
  static final FakeService service=new FakeService();
 }

 private static void onEdt(java.util.concurrent.Callable<Void> task)throws Exception{
  var call=new FutureTask<>(task);
  SwingUtilities.invokeLater(call);
  call.get(4,TimeUnit.SECONDS);
 }

 private static void styleIsolation(MediaItem first,JewelCaseBooklet.Album album)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","test",Files.createTempDirectory("spw-scope").toString(),"1.20.0",Channel.Steam));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructor(CdPageProbePlugin.class);ctor.setAccessible(true);
  var frame=ctor.newInstance(plugin);
  var refresh=type.getDeclaredMethod("refreshCase",MediaItem.class,String.class,long.class);refresh.setAccessible(true);
  var motion=(DiscTransition)field(type,"motion").get(frame);
  var caseAlbum=(MutableState<?>)field(type,"caseAlbum").get(frame);
  var caseCurrent=(MutableState<?>)field(type,"caseCurrent").get(frame);
  for(var style:List.of(DiscMotionStyle.CLASSIC,DiscMotionStyle.ROLLING)){
   motion.setStyle(style);
   motion.enterFromPlaybackBar();
   refresh.invoke(frame,first,null,System.nanoTime());
   check(caseAlbum.getValue()==null&&caseCurrent.getValue()==null&&field(type,"caseLoad").get(frame)==null
       &&field(type,"caseRearRequest").get(frame)==null,
       style+" must leave the full-library queue alone even while building artwork");
  }
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
  motion.enter();
  refresh.invoke(frame,first,null,System.nanoTime());
  var request=field(type,"caseRearRequest");
  Object initial=request.get(frame);
  check(motion.phase()!=DiscTransition.Phase.OPEN&&initial!=null&&field(type,"jewelCase").get(frame)==null,
      "back scan starts before the lid is drawn or fully open");
  refresh.invoke(frame,first,null,System.nanoTime());
  check(initial==request.get(frame),"opening frames share a single back scan");
  var clear=type.getDeclaredMethod("clearCase");
  clear.setAccessible(true);
  clear.invoke(frame);
  check(request.get(frame)==null&&field(type,"caseRearScope").get(frame)==null,
      "an interrupted entry invalidates the scan before its completion can publish");
  check(album.albumQueue().items().size()==2,"test has a two-track album");
 }

 public static void main(String[] args)throws Exception{
  var first=BookletQueueTest.item("a",1);
  var second=BookletQueueTest.item("b",2);
  var outside=BookletQueueTest.item("c",3);
  var base=JewelCaseBooklet.group(first,List.of(first,second),true);
  var global=BookletQueue.Playlist.of(List.of(outside,first,second));
  var cues=new ArrayList<String>();
  Object service=(BiFunction<String,Object,Object>)(verb,payload)->null;
  Object previous=UIManager.get(BookletCue.KEY);
  UIManager.put(BookletCue.KEY,service);
  var book=new JewelCaseBooklet.Album(base.title(),base.artist(),base.year(),base.rows(),true,base.albumQueue(),global,
      new BookletCue.Plan(service,(BiFunction<String,Object,Object>)(verb,payload)->{cues.add(verb);return true;}));
  var sample=new AtomicReference<>(new CurrentPlayback.Sample(null,true));
  var reports=new ArrayList<String>();
  var queue=new BookletQueue(reports::add,()->true,sample::get);
  field(BookletQueue.class,"binding").set(queue,new BookletQueue.Binding(FakeController.class));
  var model=FakeController.service.model;
  model.items=global.items();
  try{
   onEdt(()->{
    styleIsolation(first,book);
    queue.enter("box",book,first,0);
    check(model.writes==0,"first empty query leaves album eligible for retry");
    sample.set(new CurrentPlayback.Sample(first,true));
    model.suspend=true;
    queue.enter("box",book,first,0);
    queue.enter("box",book,first,0);
    check(model.writes==1&&cues.isEmpty(),"only one pending write and no CUE ownership before completion");
    model.finish(false);
    return null;
   });
   onEdt(()->{
    check(cues.isEmpty()&&model.items.equals(global.items()),"late failure leaves global queue and no owner");
    check(reports.stream().anyMatch(s->s.contains("CASE_QUEUE_UPDATE_FAILED")),"async failure is reported");
    queue.enter("box",book,first,0);
    check(model.writes==1,"failed retry is throttled");
    return null;
   });
   Thread.sleep(300);
   onEdt(()->{
    model.suspend=true;
    queue.enter("box",book,first,0);
    check(model.writes==2&&cues.isEmpty(),"same album retries after the failed coroutine");
    model.finish(true);
    return null;
   });
   onEdt(()->{
    check(model.items.equals(book.albumQueue().items())&&cues.equals(List.of("enter")),"successful completion enters album scope exactly once");
    model.suspend=true;
    queue.leave("box",first,0);
    check(model.writes==3&&model.items.equals(book.albumQueue().items()),"global restore waits for completion");
    model.finish(true);
    return null;
   });
   onEdt(()->{
    check(model.items.equals(global.items())&&cues.equals(List.of("enter","leave")),"normal close restores all songs");
    model.suspend=true;
    queue.enter("box",book,first,0);
    queue.leave("box",first,0);
    check(model.writes==4,"close does not race another native write with pending activation");
    model.finish(true);
    return null;
   });
   onEdt(()->{
    check(model.items.equals(global.items())&&model.writes==5,"late activation after close is restored");
    check(cues.equals(List.of("enter","leave")),"abandoned activation never acquires CUE ownership");
    // Same anchor, different queue. A page close must not undo a newer choice.
    var selection=BookletQueue.Playlist.of(List.of(first,outside)).items();
    queue.enter("box",book,first,0);
    model.items=selection;
    queue.sync("box",first,0);
    queue.leave("box",first,0);
    check(model.items==selection&&model.writes==6,"new playlist survives close with same current song");
    queue.enter("box",book,first,0);
    sample.set(new CurrentPlayback.Sample(second,true));
    queue.leave("box",second,0);
    check(model.items==global.items()&&model.writes==8,"skip within the owned queue still restores the library");
    sample.set(new CurrentPlayback.Sample(first,true));
    model.suspend=true;
    queue.enter("box",book,first,0);
    model.finish(true);
    // Selection made after the queue settles but before the queued callback.
    model.items=selection;
    return null;
   });
   onEdt(()->{
    queue.enter("box",book,first,0);
    queue.leave("box",first,0);
    check(model.writes==9&&model.items.size()==2&&model.items!=book.albumQueue().items(),
        "a late callback and passive refresh do not re-enter after another selection");
    check(cues.equals(List.of("enter","leave","enter","leave","enter","leave")),"no late CUE ownership");
    UIManager.put(BookletCue.KEY,null);
    queue.enter("box",book,first,0);
    check(model.writes==9,"an old CUE result cannot edit the queue after the provider was disabled");
    return null;
   });
  }finally{UIManager.put(BookletCue.KEY,previous);}
  System.out.println("PASS: classic and rolling scope, transient empty sample, delayed failure and retry, late activation and restore");
 }
}
