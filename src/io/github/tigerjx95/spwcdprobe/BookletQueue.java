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
import kotlinx.coroutines.flow.StateFlow;

/** Only point-play loads a source. Opening and closing edit the native queue model in place. */
final class BookletQueue {
 record Playlist(List<PiscesMediaItem> items,Map<String,Integer> index){
  static Playlist of(List<MediaItem> media){
   var entries=new ArrayList<PiscesMediaItem>();var positions=new HashMap<String,Integer>();
   for(var item:media){
    if(!eligible(item)||positions.containsKey(item.getId()))continue;
    var path=AlbumArtworkDirectory.audioPath(item.getPath());
    positions.put(item.getId(),entries.size());
    entries.add(new PiscesMediaItem(item.getId(),text(item.getTitle()),text(item.getArtist()),text(item.getAlbum()),
        text(item.getAlbumArtist()),path==null?item.getPath():path.toString()));
   }
   return new Playlist(List.copyOf(entries),Map.copyOf(positions));
  }
  private static boolean eligible(MediaItem item){
   return item!=null&&item.getReadable()&&item.getId()!=null&&!item.getId().isBlank()
       &&item.getPath()!=null&&!item.getPath().isBlank();
  }
  // Match the first readable occurrence of each ID, just as of() does.
  // An earlier index is a duplicate. A later one means a track moved or disappeared.
  private boolean sameOrder(List<MediaItem> ordered){
   int next=0;
   for(var item:ordered){
    if(!eligible(item))continue;
    var at=index.get(item.getId());
    if(at==null||at>next)return false;
    if(at==next)next++;
   }
   return next==index.size();
  }
  static Playlist refresh(Playlist previous,List<MediaItem> ordered,boolean restored){
   return restored&&previous!=null&&previous.sameOrder(ordered)?null:of(ordered);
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
   // A catalog can change between snapshots. Allow some lag without
   // iterating an unbounded reply from the optional provider.
   long budget=tracks.size()+Math.max(256L,tracks.size()/4);
   if(!(order instanceof List<?> ids)||ids.isEmpty()||ids.size()>budget)return tracks;
   var byId=new LinkedHashMap<String,MediaItem>();
   for(var item:tracks)if(item!=null&&item.getId()!=null)byId.putIfAbsent(item.getId(),item);
   var sorted=new ArrayList<MediaItem>(byId.size());
   for(Object value:ids){
    if(--budget<0||!(value instanceof String id)||id.length()>4096)return tracks;
    var item=byId.remove(id);if(item!=null)sorted.add(item);
   }
   sorted.addAll(byId.values());
   return sorted;
  }catch(RuntimeException|LinkageError unavailable){return tracks;}
 }
 static final class Binding {
  final Field service;final Method queue,replace,state;
  Binding(Class<?> controller)throws ReflectiveOperationException{
   service=controller.getDeclaredField("service");
   if(!Modifier.isStatic(service.getModifiers())||!service.trySetAccessible())throw new NoSuchFieldException("service");
   Class<?> type=service.getType();
   queue=type.getMethod("access$getPlaybackQueue$p",type);
   var methods=Arrays.stream(queue.getReturnType().getMethods()).filter(m->m.getReturnType()==Object.class&&
       !Modifier.isStatic(m.getModifiers())&&Arrays.equals(m.getParameterTypes(),new Class<?>[]{List.class,int.class,Continuation.class})).toList();
   if(!Modifier.isStatic(queue.getModifiers())||methods.size()!=1)throw new NoSuchMethodException("queue replacement");
   replace=methods.getFirst();
   state=getter(queue.getReturnType(),StateFlow.class);
  }
  Object model()throws ReflectiveOperationException{return queue.invoke(null,service.get(null));}
  Object snapshot(Object model)throws ReflectiveOperationException{
   return ((StateFlow<?>)state.invoke(model)).getValue();
  }
  private static Method getter(Class<?> owner,Class<?> result)throws NoSuchMethodException{
   var found=Arrays.stream(owner.getMethods()).filter(m->!Modifier.isStatic(m.getModifiers())
       &&m.getParameterCount()==0&&m.getReturnType()==result).toList();
   if(found.size()!=1)throw new NoSuchMethodException("queue state accessor");
   return found.getFirst();
  }
 }
 // The snapshot itself changes on seek, skip and shuffle. Compare the
 // normal queue's media by identity and order, regardless of current index
 // and the separate random traversal. Probe the immutable state constructor
 // to distinguish its two list getters without relying on obfuscated names.
 static final class QueueView {
  private final Method normal,media;
  QueueView(Class<?> type)throws ReflectiveOperationException{
   var constructors=Arrays.stream(type.getConstructors()).filter(c->{
    var p=c.getParameterTypes();
    return p.length==6&&p[0].isEnum()&&p[1]==List.class&&p[2]==int.class
       &&p[3]==List.class&&p[4]==int.class&&p[5]==boolean.class;
   }).toList();
   if(constructors.size()!=1)throw new NoSuchMethodException("queue state");
   var constructor=constructors.getFirst();
   var marker=new ArrayList<>();
   Object sample=constructor.newInstance(constructor.getParameterTypes()[0].getEnumConstants()[0],
       marker,-1,List.of(),-1,false);
   Method selected=null;
   for(var m:type.getMethods())if(!Modifier.isStatic(m.getModifiers())&&m.getParameterCount()==0&&
       m.getReturnType()==List.class&&m.invoke(sample)==marker){
    if(selected!=null)throw new NoSuchMethodException("ambiguous normal queue");
    selected=m;
   }
   if(selected==null||!(selected.getGenericReturnType() instanceof ParameterizedType list))
    throw new NoSuchMethodException("normal queue");
   normal=selected;
   var entry=list.getActualTypeArguments()[0];
   if(entry instanceof ParameterizedType wrapped)entry=wrapped.getRawType();
   if(!(entry instanceof Class<?> row))throw new NoSuchMethodException("queue entry");
   media=Binding.getter(row,Object.class);
  }
  boolean matches(Object state,Playlist expected)throws ReflectiveOperationException{
   var rows=(List<?>)normal.invoke(state);
   if(rows.size()!=expected.items().size())return false;
   int i=0;
   for(Object row:rows)if(media.invoke(row)!=expected.items().get(i++))return false;
   return i==expected.items().size();
  }
 }
 private record Scope(String token,JewelCaseBooklet.Album album){}
 private record RowRequest(Scope scope,JewelCaseBooklet.Row row){}
 private static final long RETRY_DELAY_NS=250_000_000L;
 private Binding binding;
 private QueueView queueView;
 private String superseded;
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
  if(token.equals(superseded)||same(active,scope)||updating||!album.complete()||album.globalQueue()==null)return;
  if(same(failedScope,scope)&&System.nanoTime()<nextEnterAttempt)return;
  if(album.cue()!=null&&album.cue().service()!=BookletCue.service())return;
  // A later Songs/playlist click can change both the queue and the album.
  // Passive page refreshes must not immediately reacquire that selection.
  if(active!=null&&requestedRow==null&&!ours(active.album().albumQueue())){
   superseded=token;
   return;
  }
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
  // The native write can complete before the EDT processes this callback.
  if(!ours(scope.album().albumQueue())){
   if(!closing)superseded=scope.token();
   if(requestedRow!=null&&same(requestedRow.scope(),scope))requestedRow=null;
   return;
  }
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
  if(active==null||active.album().cue()==null||!token.equals(active.token())||token.equals(superseded))return;
  if(!ours(active.album().albumQueue())){superseded=token;return;}
  BookletCue.control(active.album().cue(),"sync",token,current,frame);
 }

 void play(String token,JewelCaseBooklet.Album shown,JewelCaseBooklet.Row row){
  var scope=new Scope(token,shown);
  var current=playback.get().item();
  superseded=null;
  if(shown.complete()&&(!same(active,scope)||!ours(shown.albumQueue()))){
   if(same(active,scope)){
    active=null;
    BookletCue.control(shown.cue(),"leave",token,current,-1);
   }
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
  if(row.item().getId()==null)return;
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
  if(token.equals(superseded))superseded=null;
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
  if(!ours(previous.albumQueue()))return;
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
   Object restoredState=binding.snapshot(binding.model());
   var expected=restored?previous.globalQueue():previous.albumQueue();
   var view=queueView;
   Object service=BookletCue.service();
   WorkshopApi.library().getAllTracks().thenApplyAsync(items->{
    // This comparison can span the full library. Keep it off the EDT.
    try{if(!view.matches(restoredState,expected))return null;}
    catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){return null;}
    return Playlist.refresh(previous.globalQueue(),libraryOrder(items,service),restored);
   }).thenAccept(fresh->{
    if(fresh==null)return;
    SwingUtilities.invokeLater(()->{
     if(!running.getAsBoolean()||active!=null||updating||revision!=request)return;
     try{
      if(binding.snapshot(binding.model())!=restoredState)return;
      var sample=playback.get();
      if(sample.available()&&contains(fresh,sample.item()))replace(fresh,sample.item(),success->{});
     }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){report.accept("CASE_LIBRARY_QUEUE_REFRESH_UNAVAILABLE");}
    });
   });
  }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){report.accept("CASE_LIBRARY_QUEUE_REFRESH_UNAVAILABLE");}
 }

 private boolean ours(Playlist expected){
  try{
   if(queueView.matches(binding.snapshot(binding.model()),expected))return true;
   report.accept("CASE_QUEUE_RELEASED selection=changed");
  }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){
   report.accept("CASE_QUEUE_RELEASED selection=unavailable");
  }
  return false;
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
   Object model=binding.model();
   if(queueView==null)queueView=new QueueView(binding.snapshot(model).getClass());
   result=binding.replace.invoke(model,list.items(),index,continuation);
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
