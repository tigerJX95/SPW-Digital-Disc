package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.voxzen.service.PlaybackController;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.BiFunction;
import kotlin.Unit;
import kotlin.coroutines.*;
import kotlin.coroutines.intrinsics.IntrinsicsKt;
import kotlin.jvm.functions.*;
import kotlinx.coroutines.flow.StateFlow;

public class BookletQueueTest {
 private static final Continuation<Object> DONE=new Continuation<>(){
  public CoroutineContext getContext(){return EmptyCoroutineContext.INSTANCE;}
  public void resumeWith(Object r){kotlin.ResultKt.throwOnFailure(r);}
 };
 static MediaItem item(String id,int track){return new MediaItem(id,"artist","album","artist","/music/"+id+".wav",
     id,2024,"",track,120000,false,true);}
 private static void check(boolean result,String message){if(!result)throw new AssertionError(message);}
 static void projection(){
  var first=item("image",1001);var second=item("other",2001);
  var book=JewelCaseBooklet.group(first,List.of(first,second),true);
  BiFunction<String,Object,Object> provider=(verb,payload)->{
   check(((List<?>)payload).size()==2,"physical requests are unique");
   return Map.of("tracks",Map.of("image",List.of(List.of(0L,1,"One",60000L),List.of(4500L,6,"Six",60000L))),
       "control",(BiFunction<String,Object,Object>)(command,arg)->true);
  };
  var expanded=BookletCue.expand(book,provider);
  check(expanded.rows().size()==3&&expanded.duration()==240000,"CUE duration and totals exclude duplicate source");
  var row=expanded.rows().get(1);
  check(row.number().equals("06")&&row.title().equals("Six")&&row.matches(first,4500)
      &&!row.matches(first,0)&&!row.matches(second,4500),"same file and track number can be distinguished across discs");
  check(expanded.pageFor(first,4500,1)==1&&expanded.rows().get(2).disc()==2,"CUE page follows the segment");
  check(BookletCue.expand(book,null)==book,"independent install uses the host entry");
  check(BookletQueue.libraryOrder(List.of(first,second),(BiFunction<String,Object,Object>)(v,p)->List.of("other","image"))
      .getFirst()==second,"song-page order crosses album/disc");
 }
 static Object nativeTrack(Class<?> type,String id,String title,int n)throws Exception{
  var ctor=Arrays.stream(type.getConstructors()).filter(c->c.getParameterCount()==23).findFirst().orElseThrow();
  var args=new Object[23];
  for(int i=0;i<args.length;i++){
   var t=ctor.getParameterTypes()[i];
   if(t==String.class)args[i]="";
   if(t==int.class)args[i]=0;
   if(t==boolean.class)args[i]=true;
   if(t==long.class)args[i]=0L;
   if(t==float.class)args[i]=0f;
  }
  args[0]=id;args[1]=title;args[3]="Album";args[7]=n;args[10]=n;args[11]="/music/"+title+".wav";args[17]=120000L;
  args[21]=ctor.getParameterTypes()[21].getConstructor().newInstance();
  return ctor.newInstance(args);
 }
 @SuppressWarnings({"unchecked","rawtypes"})
 static void host()throws Exception{
  var loader=BookletQueueTest.class.getClassLoader();
  String model=HostClassDiscovery.current(loader).songs();check(model!=null,"native Songs model");
  var order=new HostSongsOrder(loader,model);
  var settings=order.getClass().getDeclaredField("defaultSort");settings.setAccessible(true);
  var sortClass=((Field)settings.get(order)).getType();
  Enum<?> title=Enum.valueOf((Class)sortClass,"Title");
  var track=Class.forName("com.xuncorp.voxzen.data.entity.Track",false,loader);
  var all=List.of(nativeTrack(track,"b","Bravo",1),nativeTrack(track,"a","Alpha",2),nativeTrack(track,"c","Charlie",3));
  check(order.project(all,title,false).equals(List.of("a","b","c")),"native ascending song order");
  check(order.project(all,title,true).equals(List.of("c","b","a")),"native descending song order");

  var api=new BookletQueue.Binding(PlaybackController.class);
  var type=api.queue.getReturnType();
  Object queue=type.getConstructor(Function2.class,Function1.class).newInstance(
      (Function2<Object,Object,Boolean>)Objects::equals,(Function1<Object,Object>)a->a);
  Method state=Arrays.stream(type.getMethods()).filter(m->m.getParameterCount()==0&&m.getReturnType()==StateFlow.class).findFirst().orElseThrow();
  var flow=(StateFlow<?>)state.invoke(queue);
  var stateType=flow.getValue().getClass();
  var view=new BookletQueue.QueueView(stateType);
  var requested=BookletQueue.Playlist.of(List.of(item("a",1),item("b",2),item("c",3)));
  var other=BookletQueue.Playlist.of(List.of(item("a",1),item("b",2),item("c",3)));
  api.replace.invoke(queue,requested.items(),0,DONE);
  check(view.matches(api.snapshot(queue),requested),"active queue recognized");
  check(!view.matches(api.snapshot(queue),other),"equal IDs do not prove ownership");
  Method mode=Arrays.stream(stateType.getMethods()).filter(m->m.getParameterCount()==0&&m.getReturnType().isEnum()).findFirst().orElseThrow();
  var setMode=Arrays.stream(type.getMethods()).filter(m->Arrays.equals(m.getParameterTypes(),new Class<?>[]{mode.getReturnType(),Continuation.class})).findFirst().orElseThrow();
  var selected=Arrays.stream(stateType.getDeclaredFields()).filter(f->!Modifier.isStatic(f.getModifiers())).toList();
  for(var f:selected)f.setAccessible(true);
  for(String value:List.of("Circle","CircleEnd","Random","RepeatOne")){
   api.replace.invoke(queue,requested.items(),1,DONE);
   setMode.invoke(queue,Enum.valueOf((Class)mode.getReturnType(),value),DONE);
   check(view.matches(api.snapshot(queue),requested),"ownership survives index and mode change "+value);
   for(List<String> scope:List.of(List.of("A","B"),List.of("D","B","C","A"))){
    Object result=api.replace.invoke(queue,scope,scope.indexOf("B"),DONE);check(result!=IntrinsicsKt.getCOROUTINE_SUSPENDED(),"idle native model updates synchronously");
    Object actual=flow.getValue();check(((Enum<?>)mode.invoke(actual)).name().equals(value),"preserves "+value);
    List<?> entries=(List<?>)selected.get(1).get(actual);int index=selected.get(2).getInt(actual);
    var media=Arrays.stream(entries.get(index).getClass().getDeclaredFields()).filter(f->!Modifier.isStatic(f.getModifiers())&&f.getType()==Object.class).findFirst().orElseThrow();
    media.setAccessible(true);check(entries.size()==scope.size()&&"B".equals(media.get(entries.get(index))),"current source is anchored after replacing "+value);
    var values=new HashSet<>();for(Object e:entries)values.add(media.get(e));
    check(values.equals(new HashSet<>(scope)),"native pool exactly matches "+scope);
   }
  }
 }
 public static void main(String[] args)throws Exception{projection();host();System.out.println("PASS: booklet rows, native songs sorting and four playback modes");}
}
