package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.State;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl.*;

/** Check the physical pickup and the production viewer, including reversed commands. */
public class JewelCaseDiscTest {
 static void geometry(){
  for(float density:new float[]{1,1.25f,1.5f,2}){
   for(float width:new float[]{288,310,370,860,1440}){
    float x=-1;
    for(var button:new JewelCaseRenderer.OrbitControl[]{RESET,HINGE,DISC,FIT,RETURN}){
     float next=button.centerX(width*density,density)/density;
     check(next>=25&&next<=width-25&&(x==-1||next-x>50),"five separate control targets");
     x=next;
    }
    x=-1;
    int count=0;
    for(var button:JewelCaseRenderer.OrbitControl.values()){
     if(!button.visible(true,true))continue;
     check(button==HINGE||button==DISC||button==RETURN,"only the three relevant controls");
     float next=button.centerX(width*density,density,true)/density;
     var hint=button.hint(width*density,42*density,density,true);
     close((hint.x()+hint.width()/2)/density,next,"fixed toolbar hint tracks target");
     check(next>=25&&next<=width-25&&(x==-1||next-x>50),"separate targets after pickup");
     if(button==DISC)close(next,width/2,"stable take and put-back target");
     x=next;count++;
    }
    check(count==3,"three controls");
   }
  }
  check(!DISC.visible(false)&&DISC.visible(true),"only 360 viewer has pickup");
  var face=JewelCaseHinge.assemble(LATCHED,1,0);
  var tray=face.panels().stream().filter(p->p.face()==Face.FRONT).findFirst().orElseThrow();
  for(float scale:new float[]{126f,324f,572f,1024f}){
   var p=tray.project(0,0,scale);var q=tray.project(1,1,scale);
   var start=JewelCaseDisc.flight(Math.nextUp(JewelCaseDisc.ALIGN)).placement(scale,1920,580);
   float side=q.y()-p.y(),rail=(q.x()-p.x()-side)*.64f;
   check(Math.abs(p.x()+face.panX()*scale+rail+side*.535f-start.x())<.001,"disc detaches at projected hub x");
   check(Math.abs(p.y()+face.panY()*scale+side*.502f-start.y())<.001,"disc detaches at projected hub y");
   check(Math.abs(side*.436f-start.radius())<.001,"pickup keeps diameter");
  }
  var initial=HOME.rotate(1,2).wheel(3);
  check(JewelCaseDisc.casePose(initial,0)==initial,"preserve original rotation");
  check(JewelCaseDisc.casePose(initial,JewelCaseDisc.ALIGN)==LATCHED,"align before lift");
  check(JewelCaseDisc.tray(initial,.42f)==JewelCaseDisc.tray(initial,1),"reuse the open tray during removal");
  check(JewelCaseDisc.flight(JewelCaseDisc.ALIGN)==null,"mounted through alignment");
  var up=JewelCaseDisc.flight(.35f);
  check(up.lift()>0&&up.move()==0&&up.caseAlpha()==1,"clear the spindle before sliding");
  var done=JewelCaseDisc.flight(1);
  check(done.pose()==LATCHED&&done.caseAlpha()==0,"solo disc is front-on without a case");
  for(float width:new float[]{280,580,1000,2560})for(float height:new float[]{180,360,830}){
   var fit=done.placement(400,width,height);
   close(fit.radius(),.83f*Math.min(width*.47f,height),"fixed front fit");
   check(fit.equals(done.placement(1100,width,height)),"size independent of parked case zoom");
  }
  for(int i=251;i<=1000;i++){
   var view=JewelCaseDisc.flight(i/1000f);
   for(double depth:new double[]{.008,.010,.045}){
    var mesh=JewelCaseDisc.mesh(view.pose(),depth*view.lift());
    check(!mesh.edgeOnly()&&!mesh.back(),"front visible over the entire transfer");
   }
  }
  var end=done.placement(400,1000,360);
  close(end.x(),0,"center x");close(end.y(),0,"center y");
  close(JewelCaseDisc.advance(.4f,true,990_000_000L),JewelCaseDisc.advance(.4f,true,MAX_FRAME_STEP_NS),"bounded stalls");
  int sides=0,edges=0,backs=0;
  for(double thickness:new double[]{.008,.010,.045})for(int i=0;i<1440;i++){
   double a=i*Math.PI/720;
   var pose=LATCHED.rotate(0,a).rotate(.7*Math.sin(2*a),0).withZoom(FAR_ZOOM);
   var mesh=JewelCaseDisc.mesh(pose,thickness);
   var at=JewelCaseDisc.flight(1).placement(600,830,380);
   if(mesh.edgeOnly())check(mesh.arcLength()>0,"edge is never a paper-thin face");
   else{
    var panel=mesh.face();
    check(panel.normal().z()*CAMERA>panel.normal().dot(panel.center()),"only draw visible face");
    if(mesh.back())backs++;
   }
   if(mesh.arcLength()>0){
    sides++;
    for(int k=0;k<=10;k++){
     var front=mesh.rim(k*.1,true);var back=mesh.rim(k*.1,false);
     var d=front.add(back.scale(-1));
     close(d.dot(d),thickness*thickness,"solid edge depth");
     for(var pt:new Point[]{front,back}){
      double radius=2*at.radius()*Math.hypot(pt.x(),pt.y())/pt.perspective();
      check(radius<=380,"projected rim fits within fixed disc bounds");
     }
    }
    if(mesh.edgeOnly())edges++;
   }
  }
  check(backs>2000&&edges>=6&&sides>3700,"front, back and side coverage");
  System.out.println("PASS case removal: aligned hub, five/three controls, fixed front, 4320 physical views including "+edges+" edge-on");
 }
 static class Player {
  final Object frame;
  final Class<?> type;
  Player()throws Exception{
   var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam));
   type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
   var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);frame=ctor.newInstance(plugin);
   ((DiscTransition)value(frame,"motion")).setStyle(DiscMotionStyle.JEWEL_CASE);
  }
  Object get(String field)throws Exception{return ((State<?>)value(frame,field)).getValue();}
  void action(String name)throws Exception{method(type,name).invoke(frame);}
  void show(boolean show)throws Exception{method(type,"showOrbit",boolean.class).invoke(frame,show);}
  Pose pose()throws Exception{return (Pose)get("orbitPose");}
  void input(Pose pose)throws Exception{method(type,"applyOrbitInput",Pose.class).invoke(frame,pose);}
  long time()throws Exception{return (long)value(frame,"orbitFrameTime");}
  float travel()throws Exception{return (float)get("discTravel");}
  void ticks(int n)throws Exception{
   var tick=method(type,"advanceOrbit",long.class);
   for(int i=0;i<n&&time()!=0;i++){
    tick.invoke(frame,time()+20_000_000L);
    if(travel()>0)check((float)get("orbitLift")==1&&(float)get("orbitTravel")==1,"never close over a loose disc");
    if(get("discFlight")!=null)check(((JewelCaseHinge.View)get("spread")).trayVisible(),"disc source remains available");
   }
  }
  void settle()throws Exception{ticks(140);check(time()==0,"no idle animation clock");}
 }
 static void workflow()throws Exception{
  var p=new Player();
  p.action("toggleDisc");check(p.time()==0,"no action outside viewer");
  p.show(true);p.action("toggleDisc");p.ticks(15);
  check(p.travel()==0,"opening from a closed viewer queues safely");
  p.settle();check(p.travel()==1&&p.get("discFlight")!=null,"complete extraction");
  p.input(p.pose().rotate(.25,Math.PI).wheel(-3));
  var fixed=p.get("discFlight");
  p.action("toggleOrbitFit");p.action("animateOrbitReset");
  check(p.time()==0&&p.pose()==LATCHED&&p.travel()==1&&p.get("discFlight")==fixed,"no manual loose controls");
  p.action("toggleDisc");p.settle();
  check(p.travel()==0&&p.pose()==HOME&&(float)p.get("orbitLift")==1,"reseat to original open view");
  var turned=HOME.rotate(.8,2.7).wheel(-2);
  p.input(turned);p.action("toggleOrbitFit");p.settle();
  var fitted=p.pose();
  p.action("toggleDisc");p.ticks(24);
  var before=p.get("discFlight");float distance=p.travel();
  p.action("toggleDisc");check(p.get("discFlight")==before,"no reversal jump");
  p.ticks(2);check(p.travel()<distance,"reverse while taking out");
  p.action("toggleDisc");p.settle();
  check(p.pose()==LATCHED,"disc has independent orientation");
  p.input(p.pose().drag(900,173,500).wheel(3));
  p.action("toggleDisc");p.settle();check(p.pose()==fitted&&(boolean)p.get("orbitFitted"),"parked orientation and zoom");
  p.action("toggleOrbitFit");p.settle();check(p.pose().equals(turned),"restore original wheel setting");
  p.action("toggleDisc");p.settle();p.action("toggleHinge");p.ticks(20);
  check(p.travel()>0&&(float)p.get("orbitLift")==1,"reseat before close");
  p.settle();check(p.travel()==0&&p.get("spread")==null&&p.pose().equals(turned),"close after placement");
  p.action("toggleDisc");p.settle();p.show(false);p.ticks(10);
  check(p.travel()>0&&(float)p.get("orbitTravel")==1,"reseat before viewer exit");
  p.settle();check((float)p.get("orbitTravel")==0&&p.get("parkedCase")==null,"returns to booklet");
  p.show(true);p.action("toggleDisc");p.settle();p.action("clearOrbit");
  check(p.get("parkedCase")==null&&p.get("discFlight")==null&&p.travel()==0&&p.time()==0,"cleanup");
  var random=new java.util.Random(12204);
  for(int j=0;j<100;j++){
   p.show(true);
   for(int i=0;i<20;i++){
    p.action(switch(random.nextInt(5)){
     case 0->"toggleHinge";case 1->"toggleOrbitFit";case 2->"resetOrbitPose";default->"toggleDisc";
    });
    p.ticks(1+random.nextInt(30));
   }
   p.show(false);p.settle();
   check((float)p.get("orbitTravel")==0&&p.travel()==0&&p.get("discFlight")==null,"rapid input exits cleanly");
  }
  System.out.println("PASS real Frame: independent pose, reversal, automatic seating, 2000 mixed inputs, 100 exits");
 }
 static double distance(Pose a,Pose b){
  return 2*Math.acos(Math.min(1,Math.abs(a.w()*b.w()+a.x()*b.x()+a.y()*b.y()+a.z()*b.z())));
 }
 static void resetMotion()throws Exception{
  for(Pose target:new Pose[]{HOME,LATCHED}){
   check(Reset.between(target,target)==null,"already home");
   check(Reset.between(target.rotate(0,2*Math.PI),target)==null,"opposite sign, identical orientation");
   for(double a:new double[]{0,.001,.7,Math.PI,3.3,5.7,6.27}){
    var start=target.rotate(0,a).wheel(3);
    var reset=Reset.between(start,target);
    check(reset.duration()>=200_000_000L&&reset.duration()<=340_000_000L,"bounded reset");
    check(reset.at(0)==start&&reset.at(reset.duration())==target,"exact endpoints");
    double arc=0;var last=start;
    for(int i=1;i<=100;i++){
     var next=reset.at(i*reset.duration()/100);
     double step=distance(last,next);
     check(step<.048&&next.zoom()>=last.zoom()&&next.zoom()<=1,"small steps and monotone zoom");
     check(Math.abs(next.w()*next.w()+next.x()*next.x()+next.y()*next.y()+next.z()*next.z()-1)<1e-9,"unit quaternion");
     arc+=step;last=next;
    }
    check(Math.abs(arc-distance(start,target))<.00002,"short arc through +/-180 degrees");
   }
  }
  var p=new Player();
  p.action("animateOrbitReset");check(p.time()==0,"no idle clock outside viewer");
  p.show(true);p.settle();p.action("animateOrbitReset");check(p.time()==0,"no idle clock at home");
  var turned=HOME.rotate(.31,3.18).wheel(-2);
  p.input(turned);p.action("animateOrbitReset");check(p.pose()==turned,"no snap on click");
  p.ticks(6);var mid=p.pose();
  check(mid.zoom()>1&&mid.zoom()<turned.zoom()&&distance(mid,HOME)>0&&distance(mid,HOME)<distance(turned,HOME),"turn and zoom together");
  p.action("animateOrbitReset");check(p.pose()==mid,"ignore repeat click");
  p.ticks(11);check(p.pose()==HOME&&p.time()==0&&p.get("spread")==null,"finish without restarting");
  p.action("toggleHinge");p.settle();p.input(turned);p.action("animateOrbitReset");p.settle();
  check((float)p.get("orbitLift")==1&&p.pose()==HOME,"open case stays open");
  for(boolean wheel:new boolean[]{false,true}){
   p.input(turned);p.action("animateOrbitReset");p.ticks(5);
   var input=wheel?p.pose().wheel(1):p.pose().drag(-20,40,550);
   p.input(input);p.settle();check(p.pose()==input,"direct manipulation wins");
  }
  p.input(turned);p.action("animateOrbitReset");p.ticks(3);float before=p.pose().zoom();
  p.action("toggleOrbitFit");p.settle();check(p.pose().zoom()==NEAR_ZOOM,"fit takes over");
  p.action("toggleOrbitFit");p.settle();check(p.pose().zoom()==before,"restore interrupted zoom");
  p.input(turned);p.action("toggleDisc");p.settle();
  p.input(LATCHED.rotate(1,2.89).wheel(4));p.action("animateOrbitReset");p.ticks(4);
  check(p.travel()==1&&p.pose()==LATCHED&&p.time()==0,"stale input cannot arm a loose reset");
  p.settle();check(p.pose()==LATCHED&&p.travel()==1,"loose disc upright");
  p.action("toggleDisc");p.settle();check(p.pose()==turned,"parked view untouched");
  p.action("animateOrbitReset");p.ticks(3);p.show(false);p.settle();
  check(p.get("spread")==null&&(float)p.get("orbitTravel")==0,"return interrupts reset");
  p.show(true);p.settle();check(p.pose()==HOME,"clean reentry");
  System.out.println("PASS reset: 1400 shortest-arc samples, interruption, fit, open lid, loose disc and exit");
 }
 static void closedPickup()throws Exception{
  var p=new Player();
  p.show(true);p.settle();
  p.action("toggleDisc");
  int frames=0;
  while(p.get("discFlight")==null){
   p.ticks(1);frames++;
   float lift=(float)p.get("orbitLift");
   if(lift<1)check(p.travel()==0&&p.get("discFlight")==null,"attached until fully open");
   if(lift>=JewelCaseDisc.ALIGN&&lift<1)check(p.pose()==LATCHED,"tray already square under lid");
   if(lift==1&&p.travel()==0)check(p.get("spread").equals(JewelCaseDisc.tray(HOME,JewelCaseDisc.ALIGN)),"no pose jump at lift");
   check(frames<=30,"extra alignment after opening");
  }
  check(p.travel()<=JewelCaseDisc.ALIGN+.027f,"first flight moves by one 20ms step");
  p.settle();p.action("toggleDisc");p.settle();
  check(p.pose()==HOME&&p.travel()==0,"restore original view");
  p.action("toggleDisc");p.ticks(5);
  check(p.get("discFlight")==null&&p.travel()>0&&p.travel()<JewelCaseDisc.ALIGN,"already open uses ordinary path");
  p.action("toggleDisc");p.settle();p.action("toggleHinge");p.settle();
  for(int n:new int[]{1,4,7,16,28}){
   p.action("toggleDisc");p.ticks(n);
   var displayed=p.get("spread");
   p.action("toggleHinge");check(displayed==p.get("spread"),"no click-frame jump");
   p.settle();check(p.pose()==HOME&&p.get("spread")==null,"shut mid-swing");
   p.action("toggleDisc");p.ticks(n);p.action("toggleDisc");p.settle();
   check(p.pose()==HOME&&p.travel()==0&&p.get("discFlight")==null,"reverse before lift");
   p.action("toggleHinge");p.settle();
   p.action("toggleDisc");p.ticks(n);p.show(false);p.settle();p.show(true);p.settle();
   check(p.pose()==HOME&&p.get("spread")==null,"exit during swing");
  }
  p.action("toggleDisc");p.ticks(4);
  var drag=p.pose().drag(54,83,610).wheel(2);
  p.input(drag);p.settle();p.action("toggleDisc");p.settle();
  check(p.pose()==HOME,"ignore stale gesture during automatic pickup");
  p.input(drag);
  p.action("toggleHinge");p.settle();p.action("toggleDisc");p.ticks(9);
  check(p.pose()==drag,"retain manual angle and scale");
  p.settle();p.show(false);p.settle();
  var trace=new Timing("TAKE",1L,1,0,0);
  trace.paint(30_000_001L,400_000L,"HINGE",1,.04f,0,false);
  trace.mergedAlignment();
  trace.paint(580_000_001L,400_000L,"LIFT",1,1,.27f,false);
  String report=trace.completed(false);
  check(report.contains("hingeGapUs=30000")&&report.contains("detachUs=580000")
      &&report.contains("startLid=CLOSED mergedAlign=true"),"closed pickup diagnostics");
  System.out.println("PASS closed pickup, first flight after "+frames+" x 20ms, interrupted swing, zoom, exit, open control");
 }
 public static void main(String[] args)throws Exception{geometry();workflow();resetMotion();closedPickup();}
}
