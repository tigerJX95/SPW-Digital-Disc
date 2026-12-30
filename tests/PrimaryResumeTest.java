package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.drawscope.ContentDrawScope;
import java.lang.reflect.Proxy;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.SheetStateBinding.ArtworkStage.*;

/** Exercise the production resume path before packaging without loading Skia. */
public final class PrimaryResumeTest {
 static final class Window implements PrimaryArtworkLayer.Probe {
  String api="HIDDEN";
  int calls,scans;
  public String read(java.awt.Frame unused,boolean inspectLayer){
   calls++;
   if(api.equals("HIDDEN")||api.equals("NO_WINDOW")||api.equals("NOT_EDT"))return api;
   if(!inspectLayer)return null;
   scans++;
   return api;
  }
 }
 private static final ThreadLocal<Boolean> raw=new ThreadLocal<>();
 private static int draws;
 private static final ContentDrawScope node=(ContentDrawScope)Proxy.newProxyInstance(
     ContentDrawScope.class.getClassLoader(),new Class<?>[]{ContentDrawScope.class},(self,method,args)->{
      check(method.getName().equals("drawContent")&&raw.get()==null,"unexpected painter bypass");
      draws++;return null;
     });
 private static void direct(PrimaryArtworkLayer layer){
  int before=draws;
  check(!layer.draw(node,raw)&&draws==before+1&&!layer.firstDraw(),"one direct native pass");
 }
 private static void restore(String initial,String actual,boolean compose){
  Window w=new Window();w.api=initial;
  var layer=new PrimaryArtworkLayer(w);
  check(layer.prepare(SETTLED,null),"new primary page");
  for(int i=0;i<12;i++){
   if(compose)check(!layer.prepare(SETTLED,null),"same settled page");
   check(layer.needsModifier()&&layer.resolveForDraw(null)==null,"pending callback "+initial);
   check(layer.firstDraw()==(i==0),"repeated hidden log");
   direct(layer);
  }
  check(w.scans==0,"invisible window scanned");
  w.api=actual;
  check(layer.needsModifier()&&initial.equals(layer.resolveForDraw(null)),"first visible probe");
  boolean gl=actual.equals("OPENGL");
  check(layer.firstDraw()&&layer.bypassPainter()==gl&&layer.needsModifier()==gl,"first visible route");
  if(!gl)direct(layer);
  int calls=w.calls;
  for(int i=0;i<100;i++){
   layer.rearm();layer.prepare(SETTLED,null);
   check(layer.resolveForDraw(null)==null&&w.calls==calls,"known renderer probed");
  }
  check(w.scans==1,"unexpected layer searches");
  layer.prepare(HIDDEN,null);
  check(layer.backend()==null&&!layer.needsModifier()&&layer.resolveForDraw(null)==null,"collapsed page retained state");
 }
 private static void lateLayer(String miss,int wake){
  Window w=new Window();
  var layer=new PrimaryArtworkLayer(w);
  layer.prepare(SETTLED,null);layer.resolveForDraw(null);direct(layer);
  w.api=miss;
  check("HIDDEN".equals(layer.resolveForDraw(null))&&layer.needsModifier(),"late attach");
  direct(layer);
  if(wake!=0){
   for(int i=0;i<100;i++){layer.resolveForDraw(null);direct(layer);}
   check(w.scans==2,"component tree scanned on every draw");
   if(wake==1)layer.rearm();
   if(wake==2)layer.prepare(SETTLED,null);
   if(wake==3){
    w.api="HIDDEN";check(miss.equals(layer.resolveForDraw(null)),"visibility edge ignored");
    direct(layer);
   }
  }
  w.api="OPENGL";
  check(layer.resolveForDraw(null)!=null&&layer.bypassPainter(),"late OpenGL "+miss);
  layer.reset();
  check(!layer.needsModifier()&&layer.backend()==null,"window replacement");
  w.api="DIRECT3D";
  check(layer.prepare(MOVING,null)&&!layer.needsModifier(),"stale GL on new window");
 }
 public static void main(String...args){
  for(String initial:new String[]{"HIDDEN","NO_WINDOW","NOT_EDT"})
   for(String actual:new String[]{"OPENGL","DIRECT3D","SOFTWARE_FAST","ANGLE"})
    for(boolean compose:new boolean[]{true,false})restore(initial,actual,compose);
  for(String miss:new String[]{"NO_LAYER","UNKNOWN","UNAVAILABLE"})
   for(int wake=0;wake<4;wake++)lateLayer(miss,wake);
  System.out.println("PASS primary resume: 24 visibility paths and 12 delayed layer paths, stable probes bounded");
 }
}
