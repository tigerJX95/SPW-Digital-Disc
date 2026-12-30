package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.pisces.PiscesMediaItem;
import com.xuncorp.spw.workshop.api.WorkshopApi;
import com.xuncorp.spw.workshop.api.hook.*;
import java.lang.reflect.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import kotlin.Unit;
import kotlin.coroutines.intrinsics.IntrinsicsKt;

/** Real host task objects. The test substitutes the registrar and never starts a player. */
public final class HostArtworkTaskTest {
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 private static final class Call extends MethodHookParam {
  final Object task;
  Object result=Unit.INSTANCE;
  Throwable failure;
  Call(Object task){this.task=task;}
  public Object getThisObject(){return task;}
  public Object getResult(){return result;}
  public Throwable getThrowable(){return failure;}
  public boolean isOriginalSkipped(){return false;}
  public Object[] getArgs(){return new Object[]{Unit.INSTANCE};}
  public Method getMethod(){throw new AssertionError();}
  public Object invokeOriginal(){throw new AssertionError();}
  public void setResult(Object v){throw new AssertionError("observer changed host result");}
  public void setThrowable(Throwable t){throw new AssertionError("observer changed host exception");}
 }
 public static void main(String[] args)throws Exception{
  var profile=HostCompatibility.current();
  boolean tiered=TestHost.v121();
  String expected="com.xuncorp.voxzen.service.PlaybackService$updateImageBitmap$2"+(tiered?"$1":"");
  check(profile.artwork().tiered()==tiered&&profile.artwork().task().name().equals(expected),"wrong observer for host");
  var task=Class.forName(expected);
  var ctor=task.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var loader=HostArtworkTaskTest.class.getClassLoader();
  var captured=new AtomicReference<MethodHook>();
  var registrar=new HookRegistrar(){
   public HookHandle hookMethod(String owner,String name,List<String> args,MethodHook hook){
    check(owner.equals(expected)&&name.equals("invokeSuspend")&&args.equals(List.of("java.lang.Object")),"wrong callback");
    check(captured.compareAndSet(null,hook),"double registration");
    return ()->captured.set(null);
   }
   public HookHandle replaceComposable(String o,String n,String c,List<String> a,int p,ComposableHook h){throw new AssertionError(n);}
   public HookHandle afterComposable(String o,String n,String c,List<String> a,int p,ComposableHook h){throw new AssertionError(n);}
   public <S> HookHandle appendContent(String o,String n,String c,String slot,Class<S> t,List<String> a,int p,ContentHook<S> h){throw new AssertionError(n);}
  };
  var previous=WorkshopApi.Companion.instance;
  var state=new CoverAvailability();
  String song="local-file";
  var media=new PiscesMediaItem("id","title","artist","album","album-artist",song);
  state.complete(state.begin(song,song,0),song,false);
  long revision=state.availableRevision(song);
  try{
   WorkshopApi.Companion.setInstance((WorkshopApi)Proxy.newProxyInstance(loader,new Class[]{WorkshopApi.class},(p,m,a)->{
    if(m.getName().equals("getHookRegistrar"))return registrar;
    throw new AssertionError(m);
   }));
   var handle=new HostCoverStatus(state,()->song).install();
   try{
    var observer=captured.get();
    if(tiered){
     var resize=new Call(ctor.newInstance(true,null,media,null));
     observer.before(resize);
     check(state.availableRevision(song)==revision,"non-publishing size change cleared a valid cover");
     observer.after(resize);
     check(state.availableRevision(song)==revision,"size change was treated as a track switch");
    }
    var read=new Call(tiered?ctor.newInstance(false,null,media,null):ctor.newInstance(null,media,null));
    observer.before(read);
    check(!state.available(song)&&!state.missing(song),"track read did not start");
    read.result=IntrinsicsKt.getCOROUTINE_SUSPENDED();
    observer.after(read);
    check(!state.available(song)&&!state.missing(song),"suspension resolved artwork");
    read.failure=new java.util.concurrent.CancellationException();
    observer.after(read);
    check(!state.available(song)&&!state.missing(song),"cancelled task published a cover");
   }finally{handle.close();}
   check(captured.get()==null,"observer must be released");
  }finally{WorkshopApi.Companion.instance=previous;}
  System.out.println("PASS "+profile.version()+" real artwork task, tiered="+tiered+", path, suspension, cancellation, unhook");
 }
}
