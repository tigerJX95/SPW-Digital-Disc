package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.lang.reflect.Method;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl.*;

/** Exercise the geometry and the real Frame without native rendering or a desktop window. */
public class JewelCaseHingeTest {
 static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
 static void close(double x,double expected,String label){check(Math.abs(x-expected)<1.e-5,label);}
 static void point(Point a,Point b){
  close(a.x(),b.x(),"hinge x");close(a.y(),b.y(),"hinge y");close(a.z(),b.z(),"hinge z");
 }
 static void checkHinge(){
  for(float progress:new float[]{.05f,.12f,.22f,.37f,.5f,.73f,.9f,1f}){
   double angle=Math.PI*ease(progress);
   var pose=LATCHED.rotate(0,angle*.5-Math.PI*.5);
   var view=JewelCaseHinge.assemble(pose,progress,0);
   Panel tray=null,inside=null;
   for(int i=0;i<view.panels().size();i++){
    Panel panel=view.panels().get(i);
    if(panel.face()==Face.FRONT&&!view.lid(i))tray=panel;
    if(panel.face()==Face.BACK&&view.lid(i))inside=panel;
   }
   check(tray!=null&&inside!=null,"both cards are visible from the open side");
   for(int i=0;i<2;i++)point(tray.corner(0,i),inside.corner(1,i));
   close(tray.normal().dot(inside.normal()),-Math.cos(angle),"dihedral angle");
  }
  var flat=JewelCaseHinge.returning(HOME,.43f,0);
  check(flat.panels().size()==2&&flat.trayVisible(),"two inside faces at return");
  for(int i=0;i<2;i++){
   Panel panel=flat.panels().get(i);
   var p=panel.project(0,0,flat.size(271,600));var q=panel.project(1,1,flat.size(271,600));
   float dx=flat.panX()*flat.size(271,600),dy=flat.panY()*flat.size(271,600);
   check(Math.abs(p.x()+dx-(flat.lid(i)?-600:0))<.001&&Math.abs(q.x()+dx-(flat.lid(i)?0:600))<.001,"no jump to booklet");
   check(Math.abs((p.y()+dy)*flat.stretch()+300)<.001&&Math.abs((q.y()+dy)*flat.stretch()-300)<.001,"booklet height");
  }
  var closed=JewelCaseHinge.assemble(LATCHED,0,0);
  close(closed.size(427,600),427,"original closed size");
  close(closed.panX(),0,"closed x");close(closed.panY(),0,"closed y");
  Panel face=closed.panels().get(closed.lidStart());
  point(face.corner(1,0),latchedPanels().getFirst().corner(1,0));
  close(JewelCaseHinge.advance(.3f,true,999_000_000L),JewelCaseHinge.advance(.3f,true,MAX_FRAME_STEP_NS),"bounded recovery");
  check(JewelCaseRenderer.PagePass.INSPECT.canBuild(false,true),"allow one cache refresh on a new track");
  check(!JewelCaseRenderer.PagePass.TRANSITION.canBuild(true,true),"defer new page cache during entry");
  check(!JewelCaseRenderer.PagePass.TURN.canBuild(false,true),"do not rebuild a page during return");
  for(float density:new float[]{1,1.25f,1.5f,2}){
   float width=(240+2*SIDE_ROOM)*density;
   check(!HINGE.visible(false)&&HINGE.visible(true),"only in viewer");
   check(!FIT.visible(false)&&FIT.visible(true),"fit belongs to the viewer only");
   float x=RESET.centerX(width,density);
   for(var control:new JewelCaseRenderer.OrbitControl[]{HINGE,DISC,FIT,RETURN}){
    float next=control.centerX(width,density);
    check(next-x>HIT_WIDTH*density,"hit targets separate");
    x=next;
   }
   var hint=FIT.hint(width,JewelCaseRenderer.OrbitControl.HEIGHT*density,density);
   check(hint.y()+hint.height()<0&&Math.abs(hint.x()+hint.width()/2-FIT.centerX(width,density))<.001f,
       "fit hint is above the magnifier");
   for(boolean state:new boolean[]{false,true}){
    check(HINGE.caption(state,!state,!state).equals(state?"合盖":"开盖"),"next lid action");
    check(DISC.caption(!state,state,!state).equals(state?"放回":"取碟"),"next disc action");
    String zoom=FIT.caption(!state,!state,state);
    check(hint.label(FIT,zoom,density).equals((state?"恢复缩放":"完整显示")+" · 滚轮缩放"),"zoom and reminder");
    var narrow=FIT.hint(160*density,42*density,density);
    check(narrow.label(FIT,zoom,density).equals(zoom)&&narrow.x()>=0&&narrow.x()+narrow.width()<=160*density,
        "keep the full action in tight spaces");
   }
  }
 }
 static void checkOverlay()throws Exception{
  // The geometry can fit even when a stale native clip hides it. Check
  // the actual draw path as well as the projected corner positions.
  var calls=new java.util.HashSet<String>();
  try(var code=JewelCaseRenderer.class.getResourceAsStream("JewelCaseRenderer.class")){
   new ClassReader(code).accept(new ClassVisitor(Opcodes.ASM9){
    @Override public MethodVisitor visitMethod(int a,String name,String desc,String sig,String[] errors){
     if(!name.equals("drawSpread"))return null;
     return new MethodVisitor(Opcodes.ASM9){
      @Override public void visitMethodInsn(int opcode,String owner,String method,String type,boolean itf){
       if(owner.endsWith("/SelfDrawLayout$OrbitArea"))calls.add(method);
      }
     };
    }
   },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }
  check(calls.contains("paintBottom")&&calls.contains("top")&&!calls.contains("bottom"),"paint and gesture clips are distinct");
  // Face the tray toward the bottom of the window, putting the disc
  // behind all five controls and the top of the playback overlay.
  double quarter=Math.PI/4;
  var vertical=new Pose(Math.cos(quarter),0,0,Math.sin(quarter),1);
  var spread=JewelCaseHinge.assemble(vertical,1,0);
  for(float d:new float[]{1f,1.25f,1.5f,2f}){
   float width=1244*d,height=996*d;
   var plan=SelfDrawLayout.fitJewelCase(width,height,d);
   var area=SelfDrawLayout.orbitArea(height,d);
   var scale=ViewScale.fit(plan.side(),plan.width(),area.verticalRadius());
   var tray=spread.panels().stream().filter(p->p.face()==Face.FRONT).findFirst().orElseThrow();
   var artwork=new java.awt.geom.Path2D.Float();
   for(int i:new int[]{0,1,3,2}){
    var pt=tray.project(i%2,i/2,scale.home());
    float x=width/2+pt.x()+scale.home()*spread.panX(),y=area.centerY()+pt.y()+scale.home()*spread.panY();
    if(i==0)artwork.moveTo(x,y);else artwork.lineTo(x,y);
   }
   artwork.closePath();
   var visible=new java.awt.geom.Area(artwork);
   visible.intersect(new java.awt.geom.Area(new java.awt.geom.Rectangle2D.Float(0,area.top(),width,area.paintBottom()-area.top())));
   check(area.top()==22*d&&area.paintBottom()==height,"preserve top inset and paint through lower controls");
   check(area.bottom()==area.controlsTop()-8*d,"wheel and drag stop above toolbar");
   for(var control:new JewelCaseRenderer.OrbitControl[]{RESET,HINGE,DISC,FIT,RETURN}){
    float x=control.centerX(width,d);
    check(visible.contains(x,area.controlsTop()+JewelCaseRenderer.OrbitControl.HEIGHT*d/2),"paint behind "+control);
   }
   check(visible.contains(width/2,area.bottom()-d)&&visible.contains(width/2,area.bottom()+d)
       &&visible.contains(width/2,height-80*d),"no hard cut above toolbar or playback bar");
  }
  System.out.println("PASS projection behind five controls and playback region, independent upper inset and gesture bounds");
 }
 private static java.awt.geom.Point2D project(Panel face,float side,double x,double y){
  var p=face.corner(0,0).add(face.u().scale(x)).add(face.v().scale(y));
  return new java.awt.geom.Point2D.Double(side*p.x()/p.perspective(),side*p.y()/p.perspective());
 }
 static void checkTrayOcclusion(){
  var cut=new JewelCaseHinge.TrayOcclusion();
  var rng=new java.util.Random(12208);
  int clipped=0,covered=0,homeCovered=0,homeClip=0,spines=0,homeSpines=0;
  for(int k=0;k<30000;k++){
   boolean front=k<34;
   Pose pose=front?HOME:HOME.rotate(rng.nextDouble()*6,rng.nextDouble()*6).rotate(.4,.08);
   float side=front?670:120+rng.nextFloat()*1500;
   float size=front?520:side*(.24f+1.15f*rng.nextFloat());
   float lift=front?(k+1)/34f:rng.nextFloat();
   var view=JewelCaseHinge.assemble(pose,lift,0);
   for(int index=0;index<view.panels().size();index++){
    if(!cut.project(view,index,side,size))continue;
    clipped++;if(front)homeClip++;
    check(!view.lid(index)&&index<view.lidStart(),"paint order keeps the lid in front");
    var tray=view.panels().get(index);
    var lid=view.panels().subList(view.lidStart(),view.lidEnd()).stream().filter(p->p.face()==Face.FRONT).findFirst().orElseThrow();
    var insert=new java.awt.geom.Path2D.Double();
    for(int j:new int[]{0,1,3,2}){
     var q=project(lid,side,(j&1)==0?INSERT.left()+.004:INSERT.right()-.004,
         j<2?INSERT.top()+.004:INSERT.bottom()-.004);
     if(j==0)insert.moveTo(q.getX(),q.getY());else insert.lineTo(q.getX(),q.getY());
    }
    insert.closePath();
    var area=new java.awt.geom.Rectangle2D.Double(cut.left,cut.top,cut.right-cut.left,cut.bottom-cut.top);
    check(insert.contains(area),"entire cut inside printed lid, clear of rounded corners");
    if(cut.coversSpine(tray,side,size)){
     spines++;if(front)homeSpines++;
     for(float x:new float[]{JewelCaseRenderer.SPINE_LEFT,JewelCaseRenderer.SPINE_RIGHT})
      for(float y:new float[]{JewelCaseRenderer.SPINE_TOP,JewelCaseRenderer.SPINE_BOTTOM})
       check(area.contains(project(tray,side,(1-JewelCaseOrbit.HEIGHT)*JewelCaseDisc.RAIL+JewelCaseOrbit.HEIGHT*x,y)),
           "no exposed spine omitted");
    }
    if(!cut.coversDisc(tray,side,size))continue;
    covered++;if(front)homeCovered++;
    for(int j=0;j<128;j++){
     double angle=j*Math.PI/64;
     double x=JewelCaseDisc.X+JewelCaseDisc.RADIUS*Math.cos(angle);
     double y=JewelCaseDisc.Y+JewelCaseDisc.RADIUS*Math.sin(angle);
     check(area.contains(project(tray,side,(1-JewelCaseOrbit.HEIGHT)*JewelCaseDisc.RAIL+JewelCaseOrbit.HEIGHT*x,y)),"no exposed CD edge omitted");
    }
   }
  }
  check(homeCovered>0&&homeClip>homeCovered&&clipped>100&&covered>30,"partial and complete cover");
  check(homeSpines>0&&spines>homeSpines&&spines<clipped,"fully hidden and visible spines both exercised");
  System.out.println("PASS spine savings: "+spines+" fully covered, "+homeSpines+"/34 at home");
  System.out.println("PASS conservative lid occlusion: "+clipped+" cuts, "+covered+" covered discs, home swing "+homeClip+"/34 cuts, "+homeCovered+"/34 covered discs");
 }
 // Verify projected corners against a separate path with a pixel of clearance.
 // Sample oblique and rolled cameras, different window sizes and zoom levels.
 static void checkPrintedLid(){
  var rng=new java.util.Random(12203);
  var box=new JewelCaseHinge.TrayOcclusion();
  var print=new JewelCaseHinge.TrayOcclusion();
  int previous=0,hidden=0,spines=0,comparisons=0,labels=0;
  for(int k=0;k<50000;k++){
   Pose pose=k<100?HOME:LATCHED.rotate(rng.nextDouble()*3-1.5,rng.nextDouble()*3-1.5)
       .rotate(rng.nextDouble()*2-1,rng.nextDouble()*2-1);
   float side=k<100?678.48f:120+rng.nextFloat()*1500;
   float size=k<100?535.99f:side*(.25f+1.1f*rng.nextFloat());
   float lift=k<100?(k+1)*.01f:rng.nextFloat();
   var view=JewelCaseHinge.assemble(pose,lift,k%47==10?.25f:0);
   for(int index=0;index<view.panels().size();index++){
    var tray=view.panels().get(index);
    boolean before=box.project(view,index,side,size)&&box.coversDisc(tray,side,size);
    if(before)previous++;
    if(!print.project(view,index,side,size,true)){check(!before,"lost a safe cut");continue;}
    check(view.flatten()==0&&size>=160&&side>=160&&index<view.lidStart()&&tray.face()==Face.FRONT,"wrong tray or camera");
    var lid=view.panels().subList(view.lidStart(),view.lidEnd()).stream().filter(p->p.face()==Face.FRONT).findFirst().orElseThrow();
    var shape=new java.awt.geom.Path2D.Double();
    for(int j:new int[]{0,1,3,2}){
     var point=project(lid,size,j%2,j/2);
     if(j==0)shape.moveTo(point.getX(),point.getY());else shape.lineTo(point.getX(),point.getY());
    }
    shape.closePath();
    boolean disc=print.coversDisc(tray,side,size);
    boolean spine=print.coversSpine(tray,side,size);
    check(!before||disc,"lost a covered disc");if(disc)hidden++;
    if(spine)spines++;
    boolean label=print.coversLabel(tray,side,size);
    if(label&&!disc)labels++;
    if(!disc&&!spine&&!label)continue;
    for(int n=0;n<3;n++){
     if(n==0?!disc:n==1?!spine:!label)continue;
     float r=n==2?JewelCaseDisc.RADIUS*.40f:JewelCaseDisc.RADIUS;
     double x0=n!=1?JewelCaseDisc.X-r:JewelCaseRenderer.SPINE_LEFT;
     double x1=n!=1?JewelCaseDisc.X+r:JewelCaseRenderer.SPINE_RIGHT;
     double y0=n!=1?JewelCaseDisc.Y-r:JewelCaseRenderer.SPINE_TOP;
     double y1=n!=1?JewelCaseDisc.Y+r:JewelCaseRenderer.SPINE_BOTTOM;
     for(int j=0;j<4;j++){
      double x=(1-JewelCaseOrbit.HEIGHT)*JewelCaseDisc.RAIL+JewelCaseOrbit.HEIGHT*(j%2==0?x0:x1);
      var corner=project(tray,size,x,j<2?y0:y1);
      check(shape.contains(corner.getX()-1,corner.getY()-1,2,2),"covered feature crossed a printed edge");
      comparisons++;
     }
    }
   }
  }
  check(hidden>previous&&previous>200&&spines>500,"insufficient fully covered samples");
  check(labels>500,"partly exposed records were not exercised");
  System.out.println("PASS additional hidden labels with visible record: "+labels);
  System.out.println("PASS printed board, 50000 views: old "+previous+" vs new "+hidden+" hidden discs, "+spines+" spines, "+comparisons+" guarded corners");
 }
 static void checkStationaryTray(){
  int frames=0;
  for(float[] window:new float[][]{{1642,1024,1.25f},{1271,933,1.25f},{800,450,1},{1400,2200,2},{340,280,1}}){
   var plan=SelfDrawLayout.fitJewelCase(window[0],window[1],window[2]);
   var area=SelfDrawLayout.orbitArea(window[1],window[2]);
   var scale=ViewScale.fit(plan.side(),plan.width(),area.verticalRadius());
   for(var pose:new Pose[]{LATCHED,HOME,HOME.wheel(3),HOME.wheel(-4),HOME.rotate(.46,-.8)}){
    var start=JewelCaseHinge.assemble(pose,0,0);
    float size=scale.at(pose.zoom()),previous=0;
    for(int step=0;step<=120;step++){
     var view=JewelCaseHinge.assemble(pose,step/120f,0);
     frames++;
     close(view.size(size,plan.side()),size,"the lid cannot change the selected magnification");
     close(view.stretch(),1,"no height correction inside the viewer");
     if(pose.x()==0){
      close(view.panY(),0,"opening must not lower a horizontal case");
      check(view.panX()>=previous,"continuous pan toward the hinge");
      if(step<=40)check(view.panX()==0,"no advance shift");
      previous=view.panX();
     }
     for(int i=0;i<view.panels().size();i++){
      Panel panel=view.panels().get(i);
      if(!view.lid(i)){
       boolean matched=false;
       for(int j=0;j<start.panels().size();j++)if(!start.lid(j)&&start.panels().get(j).equals(panel))matched=true;
       check(matched,"stationary tray corners and camera depth throughout swing");
      }
      for(int k=0;k<4;k++){
       var pt=panel.project(k%2,k/2,size);
       float x=pt.x()+size*view.panX(),y=pt.y()+size*view.panY();
       if(pose==HOME||pose==LATCHED){
        check(Math.abs(y)<area.height()*.5f,"front swing clears controls");
        check(Math.abs(x)<window[0]*.5f,"front swing fits the window: "+window[0]+" x="+x+" step "+step);
       }
       if(step==120&&pose==LATCHED&&(panel.face()==Face.FRONT||panel.face()==Face.BACK)){
        check(Math.abs(x)<.001||Math.abs(Math.abs(x)-size/(1-(DEPTH*.5-JewelCaseHinge.LID_DEPTH)/CAMERA))<.001,
           "two full-width pages aligned at center");
       }
      }
     }
    }
   }
  }
  System.out.println("PASS "+frames+" opening frames: stationary camera depth, level home view, unchanged user zoom");
 }
 static final Point CAMERA_POS=new Point(0,0,CAMERA);
 // Independently intersect a grid of screen rays with the geometry. Two leaves
 // can overlap in screen space but every pixel must paint the nearer leaf last.
 static int checkRays(JewelCaseHinge.View view){
  int hits=0;
  for(int x=-5;x<=5;x++)for(int y=-5;y<=5;y++){
   Point ray=new Point(.137*x+.021,.129*y+.009,-CAMERA);
   double last=Double.POSITIVE_INFINITY;
   for(Panel panel:view.panels()){
    Point normal=panel.normal();
    double t=(panel.center().dot(normal)-CAMERA_POS.dot(normal))/ray.dot(normal);
    if(t<=0)continue;
    Point local=CAMERA_POS.add(ray.scale(t)).add(panel.center().scale(-1));
    if(Math.abs(local.dot(panel.u()))>=.499999*panel.u().dot(panel.u())||
       Math.abs(local.dot(panel.v()))>=.499999*panel.v().dot(panel.v()))continue;
    if(Double.isFinite(last))hits++;
    check(t<=last+1.e-8,"a farther surface painted over a nearer one");
    last=t;
   }
  }
  return hits;
 }
 // Check the proposed spine margin independently against the rendered lid.
 // No part of the title band may intersect an overlying panel in screen space.
 private static int checkSpine(JewelCaseHinge.View view,int index){
  double end=view.spineEnd(),base=1-JewelCaseHinge.LID_SHARE;
  check(end>=0&&end<=base+1e-6,"invalid printable depth");
  if(end<.001||index>=view.lidStart())return 0;
  Panel spine=view.panels().get(index);
  int probes=0;
  for(int i=view.lidStart();i<view.lidEnd();i++){
   Panel panel=view.panels().get(i);
   var edge=new java.awt.geom.Path2D.Double();
   for(int j=0;j<4;j++){
    var p=project(panel,1,(j==1||j==2)?1:0,j<2?0:1);
    if(j==0)edge.moveTo(p.getX(),p.getY());else edge.lineTo(p.getX(),p.getY());
   }
   edge.closePath();
   for(int x=1;x<=3;x++)for(int y=1;y<=5;y++){
    check(!edge.contains(project(spine,1,(end-.0001)/base*x/3,y/6d)),"text behind the folded lid");
    probes++;
   }
  }
  return probes;
 }
 static void sweep(){
  var rear=LATCHED.rotate(0,1.78);
  close(JewelCaseHinge.assemble(rear,0,0).spineEnd(),1-JewelCaseHinge.LID_SHARE,"closed spine");
  close(JewelCaseHinge.assemble(rear,1,0).spineEnd(),1-2*JewelCaseHinge.LID_SHARE,"back-to-back boards");
  int overlap=0,views=0,spineProbes=0;
  for(int step=1;step<=24;step++){
   float progress=step/24f;
   for(int yaw=-11;yaw<=11;yaw++)for(int pitch=-5;pitch<=5;pitch++){
    var pose=LATCHED.rotate(0,.297*yaw).rotate(.43*pitch,.11);
    var view=JewelCaseHinge.assemble(pose,progress,0);
    views++;
    close(view.size(1,2),1,"rotation must not pump zoom");
    check(view.panels().size()>=2&&view.panels().size()<=6,"two solid leaves");
    for(int index=0;index<view.panels().size();index++){
     var p=view.panels().get(index);
     if(!view.lid(index)&&p.face()==Face.SPINE)spineProbes+=checkSpine(view,index);
     Point n=p.normal();
     check(n.z()*CAMERA>n.dot(p.center()),"hidden face");
     for(int i=0;i<4;i++){
      var pt=p.project(i%2,i/2,1);
      if(!view.lid(index))check(Math.hypot(pt.x(),pt.y())<=PROJECTED_RADIUS+1.e-5,"tray left the closed volume");
      // Screen-space radius covers every roll, including a corner pointing up or down.
      double reach=Math.hypot(pt.x()+view.panX(),pt.y()+view.panY());
      check(reach*NEAR_ZOOM*.92<=PROJECTED_RADIUS,"full spread must fit at minimum zoom: "+reach);
     }
    }
    if(yaw%3==0&&pitch%2==0)overlap+=checkRays(view);
   }
  }
  check(spineProbes>10000,"insufficient joint coverage");
  System.out.println("PASS visible outer spine: "+spineProbes+" projected point tests");
  check(overlap>500,"oblique overlaps exercised");
  System.out.println("PASS hinged geometry: "+views+" views and "+overlap+" overlapping rays");
 }
 static Object value(Object frame,String name)throws Exception{
  var field=frame.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(frame);
 }
 static Method method(Class<?> type,String name,Class<?>...args)throws Exception{
  var m=type.getDeclaredMethod(name,args);m.setAccessible(true);return m;
 }
 @SuppressWarnings("unchecked") static void interaction()throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
  Object frame=ctor.newInstance(plugin);
  var show=method(type,"showOrbit",boolean.class);
  var toggle=method(type,"toggleHinge");
  var fit=method(type,"toggleOrbitFit");
  var input=method(type,"applyOrbitInput",Pose.class);
  var reset=method(type,"resetOrbitPose");
  var tick=method(type,"advanceOrbit",long.class);
  var clear=method(type,"clearOrbit");
  var publish=method(type,"publishRotation",float.class,long.class,boolean.class);
  var read=method(type,"discAngleForDraw",float.class);
  var pose=(MutableState<Pose>)value(frame,"orbitPose");
  var fitted=(MutableState<Boolean>)value(frame,"orbitFitted");
  var lift=(MutableState<Float>)value(frame,"orbitLift");
  var travel=(MutableState<Float>)value(frame,"orbitTravel");
  var spread=(androidx.compose.runtime.State<JewelCaseHinge.View>)value(frame,"spread");
  var motion=(DiscTransition)value(frame,"motion");
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
  show.invoke(frame,true);toggle.invoke(frame);
  long now=(Long)value(frame,"orbitFrameTime");
  tick.invoke(frame,now+=20_000_000);
  check(travel.getValue()>0&&lift.getValue()==0,"early toggle waits for viewer");
  for(int i=0;i<32;i++)tick.invoke(frame,now+=20_000_000);
  float halfway=lift.getValue();
  check(halfway>0&&halfway<1,"entered swing");
  Pose turned=HOME.rotate(.55,.37).wheel(-2);
  pose.setValue(turned);
  toggle.invoke(frame);now=(Long)value(frame,"orbitFrameTime");
  check(halfway==lift.getValue(),"reversal cannot jump");
  tick.invoke(frame,now+=20_000_000);
  check(lift.getValue()<halfway,"reverse motion");
  for(int i=0;i<30;i++)tick.invoke(frame,now+=20_000_000);
  check(lift.getValue()==0&&spread.getValue()==null&&pose.getValue()==turned,"reclosure retains zoom and rotation");
  toggle.invoke(frame);now=(Long)value(frame,"orbitFrameTime");
  for(int i=0;i<31;i++)tick.invoke(frame,now+=20_000_000);
  check(lift.getValue()==1&&(Long)value(frame,"orbitFrameTime")==0,"open lid releases clock");
  fit.invoke(frame);now=(Long)value(frame,"orbitFrameTime");
  check(fitted.getValue()&&pose.getValue()==turned,"fit starts without a jump");
  tick.invoke(frame,now+=20_000_000);
  check(pose.getValue().zoom()<turned.zoom()&&pose.getValue().zoom()>NEAR_ZOOM,"smooth zoom");
  for(int i=0;i<12;i++)tick.invoke(frame,now+=20_000_000);
  check(pose.getValue().zoom()==NEAR_ZOOM&&lift.getValue()==1&&(Long)value(frame,"orbitFrameTime")==0,"full view settles");
  var dragged=pose.getValue().drag(87,55,450);
  input.invoke(frame,dragged);
  check(fitted.getValue()&&pose.getValue()==dragged,"drag keeps full view");
  fit.invoke(frame);now=(Long)value(frame,"orbitFrameTime");
  for(int i=0;i<12;i++)tick.invoke(frame,now+=20_000_000);
  check(!fitted.getValue()&&pose.getValue().equals(dragged.withZoom(turned.zoom())),"restore original zoom at new angle");
  fit.invoke(frame);now=(Long)value(frame,"orbitFrameTime");
  tick.invoke(frame,now+=32_000_000);
  var midway=pose.getValue();
  fit.invoke(frame);
  check(pose.getValue()==midway,"continuous zoom reversal");
  var manual=midway.wheel(2);
  input.invoke(frame,manual);
  for(int i=0;i<12;i++)tick.invoke(frame,now+=20_000_000);
  check(!fitted.getValue()&&pose.getValue()==manual&&(Long)value(frame,"orbitFrameTime")==0,"wheel takes over");
  input.invoke(frame,manual.wheel(4).wheel(4).wheel(4));
  check(fitted.getValue(),"manual minimum offers zoom restore");
  reset.invoke(frame);
  check(pose.getValue()==HOME&&!fitted.getValue()&&lift.getValue()==1,"reset keeps the lid open");
  pose.setValue(turned);
  var geometry=spread.getValue();
  publish.invoke(frame,123f,now,true);
  check((float)read.invoke(frame,1f)==123f&&geometry==spread.getValue(),"spin uses the same rigid panels");
  pose.setValue(LATCHED.rotate(0,Math.PI));
  publish.invoke(frame,144f,now+100_000_000,true);
  check(!spread.getValue().trayVisible()&&(float)read.invoke(frame,1f)==0,"hidden disc does not redraw the back");
  pose.setValue(turned);
  toggle.invoke(frame);now=(Long)value(frame,"orbitFrameTime");
  for(int i=0;i<11;i++)tick.invoke(frame,now+=20_000_000);
  var before=spread.getValue();
  show.invoke(frame,false);now=(Long)value(frame,"orbitFrameTime");
  close(before.size(530,670),spread.getValue().size(530,670),"direct return begins at visible scale");
  close(before.panX(),spread.getValue().panX(),"return starts at the same x");
  close(before.panY(),spread.getValue().panY(),"return starts at the same y");
  for(int i=0;i<26;i++){
   tick.invoke(frame,now+=20_000_000);
   if(travel.getValue()>0)check(spread.getValue()!=null,"no close/reopen bounce");
  }
  check(travel.getValue()==0&&lift.getValue()==0&&spread.getValue()==null,"returned to booklet");
  show.invoke(frame,true);toggle.invoke(frame);fit.invoke(frame);
  now=(Long)value(frame,"orbitFrameTime");
  for(int i=0;i<58;i++)tick.invoke(frame,now+=20_000_000);
  check(fitted.getValue()&&pose.getValue().zoom()==NEAR_ZOOM&&lift.getValue()==1
      &&(Long)value(frame,"orbitFrameTime")==0,"queued hinge and fit finish on one clock");
  fit.invoke(frame);now=(Long)value(frame,"orbitFrameTime");
  tick.invoke(frame,now+=30_000_000);
  float zoomAtExit=pose.getValue().zoom();
  show.invoke(frame,false);now=(Long)value(frame,"orbitFrameTime");
  for(int i=0;i<26;i++)tick.invoke(frame,now+=20_000_000);
  check(travel.getValue()==0&&pose.getValue().zoom()==zoomAtExit&&(Long)value(frame,"orbitFrameTime")==0,
      "return takes over a running zoom without a jump");
  show.invoke(frame,true);toggle.invoke(frame);
  fit.invoke(frame);clear.invoke(frame);
  check(!fitted.getValue()&&pose.getValue()==HOME&&(Long)value(frame,"orbitFrameTime")==0,"teardown cancels fit");
  check(!(Boolean)((MutableState<?>)value(frame,"orbitOpen")).getValue()&&spread.getValue()==null,"teardown clears queued action");
  System.out.println("PASS viewer entry queue, reversal, zoom, visible spin, direct return and cleanup");
 }
 public static void main(String[] args)throws Exception{checkHinge();checkOverlay();checkTrayOcclusion();checkPrintedLid();checkStationaryTray();sweep();interaction();}
}
