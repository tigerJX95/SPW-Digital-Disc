package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.pisces.PiscesMediaItem;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.spw.workshop.api.WorkshopApi;
import com.xuncorp.voxzen.service.PlaybackController;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import kotlin.ResultKt;
import kotlin.coroutines.*;
import kotlin.coroutines.intrinsics.IntrinsicsKt;
import kotlinx.coroutines.*;

/** Only point-play loads a source. Opening and closing edit the native queue model in place. */
final class BookletQueue {
 record Playlist(List<PiscesMediaItem> items,Map<String,Integer> index){
  static Playlist of(List<MediaItem> media){
   var entries=new ArrayList<PiscesMediaItem>();var positions=new HashMap<String,Integer>();
   for(var item:media){
    if(item==null||!item.getReadable()||item.getId()==null||item.getId().isBlank()
        ||item.getPath()==null||item.getPath().isBlank()||positions.containsKey(item.getId()))continue;
    var path=AlbumArtworkDirectory.audioPath(item.getPath());
    positions.put(item.getId(),entries.size());
    entries.add(new PiscesMediaItem(item.getId(),text(item.getTitle()),text(item.getArtist()),text(item.getAlbum()),
        text(item.getAlbumArtist()),path==null?item.getPath():path.toString()));
   }
   return new Playlist(List.copyOf(entries),Map.copyOf(positions));
  }
  private static String text(String s){return s==null?"":s;}
 }
 static List<MediaItem> libraryOrder(List<MediaItem> tracks,Object service){
  Object order=null;
  try{
   if(service!=null)order=BookletCue.call(service,"library",List.of());
   if(!(order instanceof List<?> ids)||ids.isEmpty()){
    order=HostSongsOrder.current();
   }
  }catch(RuntimeException|LinkageError unavailable){}
  if(!(order instanceof List<?> ids)||ids.isEmpty())return tracks;
  var byId=new LinkedHashMap<String,MediaItem>();
  for(var item:tracks)if(item!=null&&item.getId()!=null)byId.putIfAbsent(item.getId(),item);
  var sorted=new ArrayList<MediaItem>(byId.size());
  for(Object id:ids){var item=byId.remove(id);if(item!=null)sorted.add(item);}
  sorted.addAll(byId.values());
  return sorted;
 }
 static final class Binding {
  final Field service;final Method queue,replace;
  Binding(Class<?> controller)throws ReflectiveOperationException{
   service=controller.getDeclaredField("service");
   if(!Modifier.isStatic(service.getModifiers())||!service.trySetAccessible())throw new NoSuchFieldException("service");
   Class<?> type=service.getType();
   queue=type.getMethod("access$getPlaybackQueue$p",type);
   var methods=Arrays.stream(queue.getReturnType().getMethods()).filter(m->m.getReturnType()==Object.class&&
       !Modifier.isStatic(m.getModifiers())&&Arrays.equals(m.getParameterTypes(),new Class<?>[]{List.class,int.class,Continuation.class})).toList();
   if(!Modifier.isStatic(queue.getModifiers())||methods.size()!=1)throw new NoSuchMethodException("queue replacement");
   replace=methods.getFirst();
  }
  Object model()throws ReflectiveOperationException{return queue.invoke(null,service.get(null));}
 }
 private record Scope(String token,JewelCaseBooklet.Album album){}
 private record RowRequest(Scope scope,JewelCaseBooklet.Row row){}
 private static final long RETRY_DELAY_NS=250_000_000L;
 private Binding binding;
 private Scope active,entering,failedScope;
 private boolean updating,leaveAfterEnter;
 private RowRequest requestedRow;
 private long revision,nextEnterAttempt;
 private final Consumer<String> report;
 private final BooleanSupplier running;
 private final Supplier<CurrentPlayback.Sample> playback;

 BookletQueue(Consumer<String> report,BooleanSupplier running,Supplier<CurrentPlayback.Sample> playback){
  this.report=report;this.running=running;this.playback=playback;
 }

 void enter(String token,JewelCaseBooklet.Album album,MediaItem displayed,long frame){
  var scope=new Scope(token,album);
  if(same(active,scope)||updating||!album.complete()||album.globalQueue()==null)return;
  if(same(failedScope,scope)&&System.nanoTime()<nextEnterAttempt)return;
  var sample=playback.get();
  var current=sample.item();
  if(!sample.available()||!contains(album.albumQueue(),current)||!contains(album.globalQueue(),current))return;
  long selectedFrame=displayed!=null&&Objects.equals(displayed.getId(),current.getId())?frame:-1;
  entering=scope;
  leaveAfterEnter=false;
  replace(album.albumQueue(),current,success->finishEnter(scope,current,selectedFrame,success));
 }

 private void finishEnter(Scope scope,MediaItem started,long frame,boolean success){
  entering=null;
  var sample=playback.get();
  var current=sample.item();
  var anchor=current!=null?current:started;
  boolean sameTrack=Objects.equals(anchor.getId(),started.getId());
  long selectedFrame=sameTrack?frame:-1;
  boolean closing=leaveAfterEnter||!running.getAsBoolean();
  boolean trackLeft=sample.available()&&current!=null&&!contains(scope.album().albumQueue(),current);
  if(!success){
   failedScope=scope;nextEnterAttempt=System.nanoTime()+RETRY_DELAY_NS;
   if(closing&&active!=null&&scope.token().equals(active.token()))leave(scope.token(),anchor,selectedFrame);
   return;
  }

  if(active!=null)BookletCue.control(active.album().cue(),"leave",active.token(),anchor,selectedFrame);
  active=null;
  failedScope=null;
  if(closing||trackLeft){
   if(requestedRow!=null&&same(requestedRow.scope(),scope))requestedRow=null;
   // The pending native write may have landed during close. Restore after it settles.
   restore(scope.album(),anchor,revision,0);
   return;
  }
  active=scope;
  BookletCue.control(scope.album().cue(),"enter",scope.token(),anchor,selectedFrame);
  if(requestedRow!=null&&same(requestedRow.scope(),scope)){
   var row=requestedRow.row();
   requestedRow=null;
   try{playRow(scope,row,anchor);}
   catch(RuntimeException|LinkageError unavailable){report.accept("CASE_BOOKLET_PLAY_ERROR "+unavailable.getClass().getSimpleName());}
  }
 }

 void sync(String token,MediaItem current,long frame){
  if(active!=null&&token.equals(active.token()))BookletCue.control(active.album().cue(),"sync",token,current,frame);
 }

 void play(String token,JewelCaseBooklet.Album shown,JewelCaseBooklet.Row row){
  var scope=new Scope(token,shown);
  var current=playback.get().item();
  if(shown.complete()&&!same(active,scope)){
   requestedRow=new RowRequest(scope,row);
   enter(token,shown,current,-1);
   return;
  }
  if(!updating)playRow(scope,row,current);
 }

 private void playRow(Scope scope,JewelCaseBooklet.Row row,MediaItem current){
  if(row.frame()<0&&row.matches(current)){WorkshopApi.playback().play();return;}
  var shown=scope.album();
  if(shown.cue()!=null&&BookletCue.control(shown.cue(),"play",scope.token(),row.item(),row.frame()))return;
  if(row.frame()>=0)return;
  Playlist list=shown.albumQueue();
  var index=list.index().get(row.item().getId());if(index==null)return;
  var controller=PlaybackController.INSTANCE;
  controller.setPlaybackQueue(list.items(),index);controller.prepare();controller.play();
 }

 void leave(String token,MediaItem last,long frame){
  if(!SwingUtilities.isEventDispatchThread()){
   SwingUtilities.invokeLater(()->leave(token,last,frame));
   return;
  }
  if(requestedRow!=null&&token.equals(requestedRow.scope().token()))requestedRow=null;
  if(failedScope!=null&&token.equals(failedScope.token()))failedScope=null;
  if(entering!=null&&token.equals(entering.token())){
   leaveAfterEnter=true;
   return;
  }
  if(active==null||!token.equals(active.token()))return;
  var previous=active;active=null;
  var current=playback.get().item();
  var anchor=current!=null?current:last;
  BookletCue.control(previous.album().cue(),"leave",token,anchor,
      last!=null&&anchor!=null&&Objects.equals(last.getId(),anchor.getId())?frame:-1);
  // An incoming frame already owns the in-flight update and will settle the scope.
  if(!updating)restore(previous.album(),anchor,++revision,0);
 }

 private void restore(JewelCaseBooklet.Album previous,MediaItem last,long request,int attempt){
  if(revision!=request||active!=null||updating)return;
  var sample=playback.get();
  var current=sample.item();
  if((!sample.available()||current==null)&&running.getAsBoolean()&&attempt<20){
   var retry=new javax.swing.Timer(50,e->restore(previous,last,request,attempt+1));
   retry.setRepeats(false);retry.start();return;
  }
  var anchor=current!=null?current:last;
  if(!contains(previous.globalQueue(),anchor)){
   refreshLibrary(previous,false,request);
   return;
  }
  replace(previous.globalQueue(),anchor,restored->{
   long version=revision;
   if(!restored&&attempt<20){
    var retry=new javax.swing.Timer(100,e->restore(previous,last,version,attempt+1));
    retry.setRepeats(false);retry.start();
   }else refreshLibrary(previous,restored,version);
  });
 }

 private void refreshLibrary(JewelCaseBooklet.Album previous,boolean restored,long request){
  if(!running.getAsBoolean()||!FramingAlbumLibrary.canReadLibrary())return;
  // Preserve a newly selected queue while re-reading the Songs sort and library membership.
  try{
   Object restoredState=PlaybackController.INSTANCE.getPlaybackQueueState().getValue();
   Object service=BookletCue.service();
   WorkshopApi.library().getAllTracks().thenApplyAsync(items->
       Playlist.of(libraryOrder(items,service))).thenAccept(fresh->SwingUtilities.invokeLater(()->{
    if(!running.getAsBoolean()||active!=null||updating||revision!=request||
       restored&&fresh.index().equals(previous.globalQueue().index()))return;
    try{
     if(PlaybackController.INSTANCE.getPlaybackQueueState().getValue()!=restoredState)return;
     var sample=playback.get();
     if(sample.available()&&contains(fresh,sample.item()))replace(fresh,sample.item(),success->{});
    }catch(RuntimeException|LinkageError unavailable){report.accept("CASE_LIBRARY_QUEUE_REFRESH_UNAVAILABLE");}
   }));
  }catch(RuntimeException|LinkageError unavailable){report.accept("CASE_LIBRARY_QUEUE_REFRESH_UNAVAILABLE");}
 }

 private static boolean same(Scope first,Scope second){
  return first!=null&&first.token().equals(second.token())&&first.album()==second.album();
 }
 private static boolean contains(Playlist list,MediaItem item){
  return item!=null&&item.getId()!=null&&list.index().containsKey(item.getId());
 }

 private void replace(Playlist list,MediaItem current,Consumer<Boolean> done){
  int index=list.index().get(current.getId());
  updating=true;
  long version=++revision;
  var job=JobKt.Job((Job)null);
  var continuation=new Continuation<Object>(){
   public CoroutineContext getContext(){return job;}
   public void resumeWith(Object result){
    SwingUtilities.invokeLater(()->finishReplace(version,job,result,done));
   }
  };
  Object result;
  try{
   if(binding==null)binding=new Binding(PlaybackController.class);
   result=binding.replace.invoke(binding.model(),list.items(),index,continuation);
  }catch(ReflectiveOperationException|RuntimeException|LinkageError error){
   var cause=error instanceof InvocationTargetException invocation?invocation.getCause():error;
   result=ResultKt.createFailure(cause);
  }
  if(result!=IntrinsicsKt.getCOROUTINE_SUSPENDED())finishReplace(version,job,result,done);
 }

 private void finishReplace(long version,CompletableJob job,Object result,Consumer<Boolean> done){
  if(!updating||version!=revision)return;
  updating=false;
  boolean success=true;
  try{
   ResultKt.throwOnFailure(result);
   job.complete();
  }catch(Throwable error){
   success=false;
   job.completeExceptionally(error);
   report.accept("CASE_QUEUE_UPDATE_FAILED "+error.getClass().getSimpleName());
  }
  done.accept(success);
 }
}
