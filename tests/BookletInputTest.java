package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.*;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.input.pointer.*;
import androidx.compose.ui.unit.DensityKt;
import androidx.compose.foundation.layout.*;
import androidx.compose.runtime.*;
import java.lang.reflect.Method;
import kotlin.Unit;


/** Real desktop Compose pointer routing over a clickable case. */
@SuppressWarnings("deprecation")
public class BookletInputTest implements BookletActions {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 MutableState<Boolean> enlarged=SnapshotStateKt.mutableStateOf(false,SnapshotStateKt.structuralEqualityPolicy());
 MutableState<Object> identity=SnapshotStateKt.mutableStateOf(new Object(),SnapshotStateKt.referentialEqualityPolicy());
 int layouts;
 int wheels,drags,taps,under;
 float u,v;
 public void wheel(Object pg,float x,float y,float d){check(pg==identity.getValue(),"stale");wheels++;enlarged.setValue(d<0);u=x;v=y;}
 public void drag(Object pg,float dx,float dy){check(pg==identity.getValue(),"stale drag");drags++;u+=dx;v+=dy;}
 public void magnify(Object pg,float x,float y){check(pg==identity.getValue(),"stale click");taps++;enlarged.setValue(!enlarged.getValue());u=x;v=y;}
 long time=1000;
 ImageComposeScene scene;
 static Object call(Object obj,String name,Object...args)throws Exception{
  Class<?> type=obj instanceof Class<?> c?c:obj.getClass();
  for(Method m:type.getMethods())if(m.getName().startsWith(name+"-")&&m.getParameterCount()==args.length)
   return m.invoke(obj instanceof Class?null:obj,args);
  throw new AssertionError(name);
 }
 void paint(){
  try(var image=scene.render(time*1000000)){check(image!=null,"frame");}
 }
 void send(String type,float x,float y,boolean held,float wheel)throws Exception{
  time+=20;
  Object button=type.equals("Press")||type.equals("Release")?call(PointerButton.class,"box",0):null;
  call(scene,"sendPointerEvent",call(PointerEventType.Companion,"get"+type),RootRenderer.pack(x,y),
   RootRenderer.pack(0,wheel),time,call(PointerType.Companion,"getMouse"),call(PointerButtons.class,"box",held?1:0),null,null,button);
  paint();
 }
 void click(int x,int y)throws Exception{send("Press",x,y,true,0);send("Release",x,y,false,0);}
 void run()throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  scene=new ImageComposeScene(800,600,DensityKt.Density(1,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
   BoxKt.Box(Modifier.Companion,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
    try{
     SpacerKt.Spacer(CanvasWidget.modifier(new SelfDrawLayout(0,0,400,800,600,true),1,()->{under++;return Unit.INSTANCE;}),cc,0);
     layouts++;
     BookletInput.readingSurface(CanvasWidget.position(40,40,400,300,1),identity.getValue(),enlarged.getValue(),this,cc,0);
    }catch(Exception e){throw new IllegalStateException(e);}
    return Unit.INSTANCE;
   },c,0,0);
   return Unit.INSTANCE;
  });
  try{
   paint();paint();
   send("Move",340,115,false,0);
   send("Scroll",340,115,false,-1);
   check(wheels==1&&u==.75f&&v==.25f,"wheel anchor");
   send("Press",340,115,true,0);
   send("Move",300,175,true,0);
   send("Move",220,205,true,0);
   send("Move",500,400,true,0);
   send("Release",500,400,false,0);
   check(drags==3&&Math.abs(u-1.15f)<.0001f&&Math.abs(v-1.2f)<.0001f&&under==0,"drag capture");
   click(140,190);
   check(taps==0,"drag never counts as first tap");
   identity.setValue(new Object());
   paint();
   click(140,190);
   check(taps==0,"double click cannot span two pages");
   time+=1000;
   click(140,190);click(140,190);
   check(taps==1&&!enlarged.getValue()&&u==.25f&&v==.5f&&under==0,"double click");
   send("Scroll",140,150,false,-.05f);
   send("Scroll",140,150,false,.05f);
   check(!enlarged.getValue()&&wheels==3,"immediate reverse");
   send("Scroll",500,400,false,-1);
   click(500,400);
   check(wheels==3&&under==1,"underlay clickable outside only");
   check(layouts>=3,"recomposed cursor and changed page");
   System.out.println("PASS native desktop wheel anchor, fractional reversal, held drag through boundary, double click, page replacement and case return");
  }finally{scene.close();}
 }
 public static void main(String...args)throws Exception{new BookletInputTest().run();}
}
