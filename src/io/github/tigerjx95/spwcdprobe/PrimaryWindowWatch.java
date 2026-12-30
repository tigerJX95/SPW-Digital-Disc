package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import androidx.compose.runtime.SnapshotStateKt;
import androidx.compose.ui.graphics.drawscope.ContentDrawScope;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.layer.GraphicsLayer;
import androidx.compose.ui.platform.WindowInfo;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * A native Image can be recorded into its own Compose layer, independently
 * of the outer cover. Read the actual window state in the Image draw as well
 * as the parent. Compose then owns re-recording and frame scheduling.
 */
final class PrimaryWindowWatch {
 private final Consumer<String> log;
 private final ThreadLocal<Session> current=new ThreadLocal<>();
 private final WeakHashMap<GraphicsLayer,Link> children=new WeakHashMap<>();
 private int serial;
 PrimaryWindowWatch(Consumer<String> log){this.log=log;}

 static boolean eligible(boolean lyrics,SheetStateBinding.ArtworkStage stage,String api){
  // An initial draw in a hidden window may precede backend identification.
  // Subscribe to visibility there, but never choose a renderer for the host.
  return lyrics&&stage==SheetStateBinding.ArtworkStage.SETTLED
      &&("OPENGL".equals(api)||"HIDDEN".equals(api));
 }
 static boolean showing(java.awt.Frame window){
  return window!=null&&window.isShowing()&&(window.getExtendedState()&java.awt.Frame.ICONIFIED)==0;
 }
 private record Link(WeakReference<Session> owner,WeakReference<Object> painter){}
 final class Session {
  final WindowInfo info;
  final int id=++serial;
  private final MutableState<Boolean> visible;
  private boolean showing,active=true,independentSeen;
  private int focusState=-1,paintState=-1,paints;
  private GraphicsLayer outer;
  Session(WindowInfo info,boolean initiallyVisible){
   this.info=info;showing=initiallyVisible;
   visible=SnapshotStateKt.mutableStateOf(showing,SnapshotStateKt.structuralEqualityPolicy());
  }
  void visibility(boolean value){
   if(!active||showing==value)return;
   showing=value;
   visible.setValue(value);
   log.accept("PRIMARY_WINDOW id="+id+" showing="+value+" imageCalls="+paints);
  }
  void close(){
   active=false;
   synchronized(children){children.values().removeIf(link->link.owner().get()==this);}
  }
  private int state(){
   // Both snapshot reads must happen in the owning draw, even when unfocused.
   return (info.isWindowFocused()?1:0)|(visible.getValue()?2:0);
  }
  private String fields(int state){
   return " id="+id+" focused="+((state&1)!=0)+" showing="+((state&2)!=0)+" imageCalls="+paints;
  }
  boolean draw(PrimaryArtworkLayer primary,ContentDrawScope scope,ThreadLocal<Boolean> raw){
   if(!active)return primary.draw(scope,raw);
   int state=state(),before=paints;
   Session previous=current.get();
   GraphicsLayer saved=outer;
   outer=scope.getDrawContext().getGraphicsLayer();
   current.set(this);
   boolean isolated;
   try{isolated=primary.draw(scope,raw);}
   finally{
    outer=saved;
    if(previous==null)current.remove();else current.set(previous);
   }
   if(focusState!=state){
    focusState=state;
    log.accept("PRIMARY_ROOT"+fields(state)+" api="+primary.backend()+" isolated="+isolated+" nestedCalls="+(paints-before));
   }
   return isolated;
  }
  private void image(boolean independent,boolean layered){
   int state=state();paints++;
   if(state!=paintState||independent&&!independentSeen){
    if(independent)independentSeen=true;
    paintState=state;
    log.accept("PRIMARY_IMAGE"+fields(state)+" independent="+independent+" childLayer="+layered);
   }
  }
 }
 Session bind(Session old,WindowInfo info,boolean showing){
  if(old!=null&&old.info!=info){old.close();old=null;}
  if(info==null)return null;
  if(old==null)return new Session(info,showing);
  old.visibility(showing);
  return old;
 }

 // Called by the existing Painter hook, before the raw-source early return.
 // No capture, replacement, cancellation, or additional canvas operation.
 boolean inPrimary(){return current.get()!=null;}
 boolean observe(Object painter,DrawScope scope,boolean raw){
  Session owner=current.get();
  if(owner==null&&raw)return false;
  GraphicsLayer layer=scope.getDrawContext().getGraphicsLayer();
  boolean independent=owner==null;
  if(independent){
   if(layer==null||layer.isReleased())return false;
   synchronized(children){
    Link link=children.get(layer);
    if(link==null||link.painter().get()!=painter)return false;
    owner=link.owner().get();
   }
   if(owner==null||!owner.active)return false;
  }else if(layer!=null&&layer!=owner.outer&&!layer.isReleased()){
   // A layer may redraw outside the parent callback. Match the exact layer
   // and painter. A thumbnail sharing the same painter must not subscribe.
   synchronized(children){
    Link prior=children.get(layer);
    if(prior==null||prior.owner().get()!=owner||prior.painter().get()!=painter)
     children.put(layer,new Link(new WeakReference<>(owner),new WeakReference<>(painter)));
   }
  }
  owner.image(independent,independent||layer!=null&&layer!=owner.outer);
  return true;
 }
 void clear(){current.remove();synchronized(children){children.clear();}}
}
