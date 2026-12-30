package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.Modifier;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl.ENTER;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl.RESET;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl.RETURN;

public class JewelCaseOrbitTest {
 public static void main(String[] args)throws Exception{
  var front=new Pose(1,0,0,0,1f);
  expect(front,Face.FRONT);
  expect(front.rotate(0,Math.PI/2),Face.SPINE);
  expect(front.rotate(0,-Math.PI/2),Face.EDGE);
  expect(front.rotate(-Math.PI/2,0),Face.TOP);
  expect(front.rotate(Math.PI/2,0),Face.BOTTOM);
  expect(front.rotate(0,Math.PI),Face.BACK);
  expect(front.rotate(Math.PI,0),Face.BACK);
  Point dragged=front.drag(10,12,500).turn(new Point(0,0,1));
  check(dragged.x()>0&&dragged.y()>0,"the grabbed surface follows the pointer in both axes");
  checkHome();
  checkTransition();
  checkPaperTransition();
  checkFramePacing();
  checkFadingRim();
  checkRotationScale();
  checkPlaybackGap();
  var rear=panels(front.rotate(0,Math.PI)).getFirst();
  check(rear.u().x()>.99&&rear.v().y()>.88,"the back scan reads upright and unmirrored after a horizontal turn");
  checkSeams(panels(HOME));
  checkClosure(front);
  checkShadow(front);
  checkToolbar();
  checkBookletLayer();
  checkInsert(front);
  var seen=EnumSet.noneOf(Face.class);
  var changing=HOME;
  for(int i=0;i<720;i++){
   changing=changing.drag(8f,(i%95<50?1:-1)*13f,440).wheel(i%2==0?-8:8);
   double length=changing.w()*changing.w()+changing.x()*changing.x()+changing.y()*changing.y()+changing.z()*changing.z();
   check(Math.abs(length-1)<1e-10,"incremental drag maintains a unit orientation");
   var render=panels(changing);
   check(render.size()>=1&&render.size()<=3,"closed convex box visible face count");
   for(var panel:render){seen.add(panel.face());checkProjection(panel,127);}
  }
  check(seen.equals(EnumSet.allOf(Face.class)),"diagonal desktop drags can reach all six faces");
  var zoom=HOME;
  for(int i=0;i<40;i++)zoom=zoom.wheel(1);
  check(zoom.zoom()==NEAR_ZOOM,"zoom-out clamp");
  for(int i=0;i<80;i++)zoom=zoom.wheel(-1);
  check(zoom.zoom()==FAR_ZOOM&&zoom.drag(0,0,500)==zoom&&zoom.wheel(Float.NaN)==zoom,"zoom-in clamp and no invalid input");
  var hostInput=OrbitGestures.attach(Modifier.Companion,(dx,dy)->true,delta->true);
  check(hostInput instanceof androidx.compose.ui.node.ModifierNodeElement<?> element
      &&element.create() instanceof androidx.compose.ui.node.PointerInputModifierNode,
      "the verified Compose host creates the viewer pointer node");
  check(hostInput!=Modifier.Companion,"drag and wheel listeners attach to the Compose surface");
  System.out.println("PASS six jewel-case faces, unmirrored scan, shared seams, bounded projection, drag and scroll host ABI");
 }
 private static void checkBookletLayer(){
  var steady=new JewelCaseRenderer.BookletLayerKey(600,null,"same.flac",0,0,11);
  check(steady.equals(new JewelCaseRenderer.BookletLayerKey(600,null,"same.flac",0,0,11)),
      "steady rotation reuses the rows and case materials independently of the title");
  check(!steady.equals(new JewelCaseRenderer.BookletLayerKey(600,null,"same.flac",4500,0,11)),
      "CUE segment changes rebuild the current-track highlight");
  check(!steady.equals(new JewelCaseRenderer.BookletLayerKey(600,null,"same.flac",0,1,11)),
      "page changes invalidate the cached left panel");
  check(JewelCaseRenderer.BookletLayerKey.fits(1200)&&!JewelCaseRenderer.BookletLayerKey.fits(1201),
      "extra-large windows retain the direct draw path");
  System.out.println("PASS steady booklet layer, CUE cursor, page and raster size limit");
 }
 private static void checkHome(){
  var visible=panels(HOME);
  check(visible.size()==2&&visible.stream().anyMatch(p->p.face()==Face.SPINE),"initial angle shows the front and a sliver of the spine");
  var front=visible.stream().filter(p->p.face()==Face.FRONT).findFirst().orElseThrow();
  float side=500;
  var topLeft=front.project(0,0,side);var topRight=front.project(1,0,side);
  var bottomLeft=front.project(0,1,side);var bottomRight=front.project(1,1,side);
  check(topLeft.x()==bottomLeft.x()&&topRight.x()==bottomRight.x(),"home view has vertical sides");
  check(Math.abs(topLeft.y()-topRight.y())<side*.021f,"home view keeps edge convergence subtle");
  float width=JewelCaseRenderer.orbitSpineWidth(side);
  float paper=side*(JewelCaseRenderer.ORBIT_SPINE_PAPER_RIGHT-JewelCaseRenderer.ORBIT_SPINE_PAPER_LEFT)*DEPTH/HEIGHT;
  check(width>side*.050f&&width<paper,"larger type fits inside the side insert");
  check(JewelCaseRenderer.ORBIT_SPINE_PAPER_RIGHT<=1-2*JewelCaseHinge.LID_SHARE
      &&JewelCaseRenderer.ORBIT_SPINE_PAPER_LEFT>=.035f,"keep the printed insert between the rear lip and folded lid");
  var mixed=JewelCaseRenderer.verticalSpineCells("精选[1993-1998]");
  check(mixed.containsAll(List.of("1","9","3","│","8"))&&!mixed.contains("19"),
      "both inserts share upright years and the vertical range rule");
 }
 private static void checkPaperTransition(){
  float side=678.48004f;
  for(float scale:new float[]{.5f,.79f,.93f,.997f,1.04f,1.25f,1.45f}){
   float size=scale*side;
   var end=Closing.at(LATCH_POINT,side,size,.452f*side);
   float previous=1;
   for(int i=0;i<=640;i++){
    var closing=Closing.at(i*.001f,side,size,.452f*side);
    float h=closing.paperHeight();
    check(h>=closing.scaleY()-.00001f&&h<=closing.scaleX()+.00001f,"paper aspect outside the two endpoints");
    check(Math.abs(h-previous)<.009f,"abrupt change in height at "+i);
    if(scale<=.93f&&closing.shadow()==0)check(Math.abs(h-closing.scaleX())<.00001f,"vinyl stretched at "+i);
    check(end.scaleY()<1?h<=previous+.00001f:h>=previous-.00001f,"height overshoot during a zoom");
    previous=h;
   }
   check(end.paperHeight()==end.scaleY(),"paper latch must meet the first 3D frame");
   // Full print uses travel time instead of easing the hinge angle twice.
   // Exercise the entire approach, including zoom levels straddling 1:1.
   previous=1;
   for(int i=0;i<=640;i++){
    var closing=Closing.at(i*.001f,side,size,.452f*side);
    float h=closing.paperHeight(true);
    check(h>=closing.scaleY()-.00001f&&h<=closing.scaleX()+.00001f,"print aspect out of range");
    check(Math.abs(h-previous)<.009f,"abrupt print resize at "+i);
    if(scale<=.93f&&closing.progress()>=.075f)
     check(Math.abs(h-closing.scaleX())<.00001f,"visible disc distorted at "+i);
    check(end.scaleY()<1?h<=previous+.00001f:h>=previous-.00001f,"print overshoot during zoom");
    previous=h;
   }
   check(end.paperHeight(true)==end.scaleY(),"print must meet the first closed frame");
   if(scale==.79f){
    for(int step:new int[]{8,16,25,33,50,68}){
     float oldPeak=0,newPeak=0;
     for(int i=0;i<=640-step;i++){
      var a=Closing.at(i*.001f,side,size,.452f*side);
      var b=Closing.at((i+step)*.001f,side,size,.452f*side);
      oldPeak=Math.max(oldPeak,a.paperHeight()-b.paperHeight());
      newPeak=Math.max(newPeak,a.paperHeight(true)-b.paperHeight(true));
     }
     check(newPeak<oldPeak,"larger height jump at step "+step);
    }
   }
  }
 }
 private static void checkTransition(){
  for(float side:new float[]{120,480,900}){
   var scale=ViewScale.fit(side,2*side,.5952f*side);
   float viewerCenter=.36f*side;
   var open=Closing.at(0,side,scale.home(),viewerCenter);
   var latched=Closing.at(LATCH_POINT,side,scale.home(),viewerCenter);
   check(open.progress()==1&&open.scaleX()==1&&open.scaleY()==1&&open.shadow()==0&&open.centerY()==side*.5f,
       "the first frame matches the open case");
   var previous=open;
   for(int i=1;i<=100;i++){
    var closing=Closing.at(LATCH_POINT*i/100,side,scale.home(),viewerCenter);
    check(closing.progress()<=previous.progress()&&closing.centerY()<=previous.centerY()+.001f,
        "the lid closes as the case moves toward the viewer");
    float reshape=(closing.scaleY()-1)/(latched.scaleY()-1);
    check(Math.abs(closing.centerY()-open.centerY()-reshape*(viewerCenter-open.centerY()))<.001f,
        "the case moves by the same fraction as it shrinks");
    previous=closing;
   }
   check(latched.progress()==0&&latched.shadow()==1&&latched.centerY()==viewerCenter,
       "the closed lid and its shadow reach the viewer before any rotation");
   float interrupted=travel(Math.round(TRANSITION_NS*.45),0,1);
   var moving=Closing.at(interrupted,side,scale.home(),viewerCenter);
   var reverseStart=Closing.at(travel(0,interrupted,0),side,scale.home(),viewerCenter);
   var reopening=Closing.at(travel(20_000_000,interrupted,0),side,scale.home(),viewerCenter);
   check(moving.equals(reverseStart)&&reopening.centerY()>moving.centerY()&&reopening.scaleY()>moving.scaleY(),
       "an interrupted close reopens, moves down and grows from the same frame");
   var corner=latchedPanels().getFirst().project(1,1,scale.at(LATCHED.zoom()));
   check(Math.abs(corner.x()*2-side*latched.scaleX())<.001f
       &&Math.abs(corner.y()*2-side*latched.scaleY())<.001f
       &&latched.latchedSize()==scale.at(LATCHED.zoom()),
       "the hinged lid, shadow and 360 view share their projected bounds at the latch");
  }
  var dragged=HOME.rotate(.53,Math.PI*1.3).wheel(-3);
  check(dragged.w()<0,"exercise the shortest rotation across the quaternion sign boundary");
  check(viewAt(LATCH_POINT,dragged)==LATCHED&&viewAt(1,dragged)==dragged,
      "return begins from the exact user orientation and zoom, and reaches the flat case before opening");
  var halfway=viewAt((1+LATCH_POINT)*.5f,dragged);
  check(halfway.w()>0&&halfway.zoom()>1&&halfway.zoom()<dragged.zoom(),
      "pose and zoom return along the short path");
  float interrupted=travel(TRANSITION_NS*3/4,0,1);
  check(travel(0,interrupted,0)==interrupted&&travel(100_000_000,interrupted,0)<interrupted
      &&travel(TRANSITION_NS,interrupted,0)==0,
      "a mid-transition return starts from the currently displayed progress");
  check(travel(TRANSITION_NS,1,0)==0&&travel(TRANSITION_NS,0,1)==1,"both animations land exactly");
  System.out.println("PASS continuous hinge and orbit handoff, preserved case size, rotation and zoom return, and mid-animation reversal");
 }
 private static void checkFadingRim(){
  float[] m=new float[16];
  int tested=0,hidden=0,standard=0,total=0,strips=0,spines=0;
  for(float side:new float[]{128,215,365,520,678.48f,768,1450}){
   for(float zoom:new float[]{.5f,.65f,.80f,1f,1.45f}){
    for(int i=1;i<=1000;i++){
     tested++;
     var closing=Closing.at(LATCH_POINT*i/1000,side,side*.76f*zoom,side*.48f);
     double angle=Math.PI*closing.progress();
     PlanarPerspective.write(m,0,-angle,.1f/side);
     float split=JewelCaseRenderer.coveredTrayWidth(closing,side,m);
     if(split==0)continue;
     check(side>=160&&closing.progress()<.46f&&split>0&&split<=side,"covered region lies on the tray");
     if(split==side){
      check(closing.progress()<.18f,"only fade the covered tray at the latch");
      hidden++;
     }else if(closing.shadow()>0){
      strips++;
      check(split>.80f*side,"discard only the covered part of a partial fade");
     }
     if(closing.progress()>.25f)spines++;
     // Independently map the expanded bounds of the printed spine and
     // full disc back to the rounded insert, undoing the lid perspective.
     for(float[] rect:new float[][]{
         {JewelCaseRenderer.SPINE_LEFT+JewelCaseRenderer.SPINE_PAPER_INSET,JewelCaseRenderer.SPINE_TOP,
             JewelCaseRenderer.SPINE_RIGHT-JewelCaseRenderer.SPINE_PAPER_INSET,JewelCaseRenderer.SPINE_BOTTOM},
         {JewelCaseDisc.X-JewelCaseDisc.RADIUS,JewelCaseDisc.Y-JewelCaseDisc.RADIUS,
             JewelCaseDisc.X+JewelCaseDisc.RADIUS,JewelCaseDisc.Y+JewelCaseDisc.RADIUS}}){
      // For partial occlusion the right section still gets the full
      // compositing pass. Retain the original full-width corner check.
      if(split<side&&rect[0]>.09f){
       if(split/side<=rect[0])continue;
       rect[2]=Math.min(rect[2],split/side);
      }
      for(int k=0;k<4;k++){
       double x=rect[(k&1)*2]+((k&1)==0?-2:2)/(closing.scaleX()*side);
       double y=rect[k<2?1:3]+(k<2?-2:2)/(closing.scaleY()*side);
       double u=x/(Math.cos(angle)+.1*x*Math.sin(angle));
       double v=.5+(y-.5)*(1-.1*u*Math.sin(angle));
       check(u>INSERT.left()&&u<INSERT.right()&&v>INSERT.top()+.003&&v<INSERT.bottom()-.003,
           "every padded corner must be behind the print");
      }
     }
    }
   }
  }
  check(strips>0&&spines>0,"covered spine and partly covered disc both exercised");
  double fullArea=0,stripArea=0;
  for(int i=1;i<60;i++){
   var closing=Closing.at(i/60f,678.48f,515.65f,330);
   if(closing.shadow()<=0||closing.shadow()>=1)continue;
   total++;
   PlanarPerspective.write(m,0,-Math.PI*closing.progress(),.1f/678.48f);
   float split=JewelCaseRenderer.coveredTrayWidth(closing,678.48f,m);
   if(split==678.48f)standard++;
   else{
    double area=closing.scaleX()*closing.scaleY()*678.48*678.48;
    fullArea+=area;stripArea+=area*(1-split/678.48f);
   }
  }
  check(standard>0&&standard<total&&hidden>0,"fast path and partial reveal both exercised");
  check(standard==7&&total==10&&stripArea>0&&stripArea<fullArea*.15,"smaller layer with the same fully hidden frames");
  System.out.println("PASS fading strip: "+strips+" partial positions, "+spines+" hidden spine labels, projected layer area "+Math.round(fullArea)+" -> "+Math.round(stripArea));
  System.out.println("PASS latch coverage: "+hidden+"/"+tested+" positions, "+standard+"/"+total+" group fades avoided at 120 Hz");
 }
 private static void checkFramePacing(){
  long regular=10_000_000L;
  float position=0;
  for(int i=0;i<50;i++)position=advance(regular,position,1);
  check(Math.abs(position-1)<.00001f,"regular frames retain the baseline animation duration");
  float before=.61f;
  float after=advance(140_000_000L,before,1);
  check(after>LATCH_POINT&&after-before<=MAX_FRAME_STEP_NS/(float)TRANSITION_NS+.00001f,
      "a long frame crosses the latch without skipping a large portion of the motion");
  float back=advance(140_000_000L,after,0);
  check(Math.abs(back-before)<.00001f,"the same limit applies when reversing after latching");
  check(advance(regular,.99f,1)==1&&advance(regular,.01f,0)==0,"endpoints settle exactly");
  System.out.println("PASS orbit clocks preserve normal duration and bound delayed frame jumps in both directions");
 }
 private static void checkRotationScale(){
  for(float[] window:new float[][]{{340,280,1},{800,450,1},{1271,933,1.25f},{1642,1024,1},{1400,2200,2}}){
   float density=window[2];
   var lid=SelfDrawLayout.fitJewelCase(window[0],window[1],density);
   check(lid.usable(density),"the test window has a usable case");
   var area=SelfDrawLayout.orbitArea(window[1],density);
   float hingeCenter=lid.top()+lid.side()*.5f,center=area.centerY();
   float controlsBottom=area.controlsTop()+OrbitControl.HEIGHT*density;
   check(area.bottom()<=area.controlsTop()-8*density+.001f
       &&controlsBottom<=window[1]-100*density+.001f,
       "the tool row has its own hit boxes above playback and below the drag surface");
   var scale=ViewScale.fit(lid.side(),lid.width(),area.verticalRadius());
   float latchedSize=scale.home();
   float viewerCenterY=center-lid.top();
   var beforeLatch=Closing.at(Math.nextDown(LATCH_POINT),lid.side(),latchedSize,viewerCenterY);
   var latch=Closing.at(LATCH_POINT,lid.side(),latchedSize,viewerCenterY);
   check(center<hingeCenter&&viewerCenterY==latch.centerY()&&Math.abs(beforeLatch.centerY()-viewerCenterY)<.001f,
       "the moving lid reaches the fixed viewer center at the rendering handoff");
   check(center-area.verticalRadius()>=area.top()-.001f
       &&center+area.verticalRadius()<=area.bottom()+.001f,
       "the projected case fits within the pointer surface");
   float originalOrbitTop=(OrbitControl.HEIGHT+OrbitControl.BOX_GAP+OrbitControl.TOP_INSET)*density;
   float rc21Radius=(hingeCenter-originalOrbitTop)*.93f;
   var rc21Scale=ViewScale.fit(lid.side(),lid.width(),rc21Radius);
   if(window[0]>window[1]&&window[1]>=450*density)
    check(scale.home()>rc21Scale.home(),"landscape windows with room above playback retain a larger case than RC21");
   check(scale.at(NEAR_ZOOM)<scale.at(1)&&scale.at(1)<scale.at(FAR_ZOOM),
       "both halves of the wheel range remain usable");
   check(scale.at(1.2f)<scale.at(1.3f)&&scale.at(1.3f)<scale.at(FAR_ZOOM),
       "enlargement never plateaus before maximum zoom, even in short windows");
   float horizontalLimit=lid.width()*.465f+.001f;
   // A diagonal pose used to trigger the strongest vertical auto-fit.
   var diagonal=new Pose(Math.cos(Math.PI/8),0,0,Math.sin(Math.PI/8),1);
   for(var initial:List.of(HOME,diagonal,diagonal.rotate(0,Math.PI))){
    var pose=initial.wheel(-4).wheel(-4);
    float size=scale.at(pose.zoom());
    for(int step=0;step<720;step++){
     check(scale.at(pose.zoom())==size,"rotating through steep and diagonal angles keeps the zoom scale");
     for(var panel:panels(pose))for(int x=0;x<2;x++)for(int y=0;y<2;y++){
      var corner=panel.project(x,y,size);
      check(Math.abs(corner.x())<=horizontalLimit&&Math.abs(corner.y())<=area.verticalRadius()+.001f,
          "every projected corner fits in the available area at maximum zoom");
     }
     pose=pose.drag(7,(step%100<50?1:-1)*13,440);
    }
   }
  }
  System.out.println("PASS stable scale at diagonal angles, continuous wheel zoom, centered viewer and bounded corners");
 }
 private static void checkPlaybackGap(){
  float density=1.25f,viewportHeight=933,progressLineY=822;
  var area=SelfDrawLayout.orbitArea(viewportHeight,density);
  float buttonBottom=area.controlsTop()+OrbitControl.HEIGHT*density;
  check(progressLineY-buttonBottom>=10*density,
      "the full hover and click rectangle clears the progress line in the reported 125% layout");
  System.out.println("PASS bottom toolbar clears the reported playback progress line");
 }
 private static void expect(Pose pose,Face face){
  var visible=panels(pose);
  check(visible.size()==1&&visible.getFirst().face()==face,"expected single view of "+face);
 }
 private static void checkProjection(Panel panel,float side){
  float[] m=new float[16];panel.write(m,side);
  for(int x=0;x<2;x++)for(int y=0;y<2;y++){
   Point p=panel.corner(x,y);
   float px=x*side,py=y*side,w=m[3]*px+m[7]*py+m[15];
   check(Math.abs((m[0]*px+m[4]*py+m[12])/w-p.x()*side/p.perspective())<.0001
       &&Math.abs((m[1]*px+m[5]*py+m[13])/w-p.y()*side/p.perspective())<.0001,"matrix and geometry must project the same corner");
  }
 }
 private static void checkSeams(List<Panel> panels){
  for(int i=0;i<panels.size();i++)for(int j=i+1;j<panels.size();j++){
   int shared=0;
   for(int a=0;a<4;a++)for(int b=0;b<4;b++){
    Point p=panels.get(i).corner(a%2,a/2),q=panels.get(j).corner(b%2,b/2);
    Point d=p.add(q.scale(-1));
    if(d.dot(d)<1e-16)shared++;
   }
   check(shared==2,"every exposed adjoining pair shares exactly one edge");
  }
 }
 private static void checkClosure(Pose front){
  for(var adjacent:List.of(Face.TOP,Face.BOTTOM)){
   var pose=front.rotate(adjacent==Face.TOP?-.72:.72,-1.08);
   var faces=panels(pose);
   var edge=faces.stream().filter(p->p.face()==Face.EDGE).findFirst().orElseThrow();
   var cap=faces.stream().filter(p->p.face()==adjacent).findFirst().orElseThrow().edgeFromFront();
   var direction=cap.u().add(pose.turn(new Point(0,0,DEPTH)));
   check(direction.dot(direction)<1e-16,
       "the side, top and bottom share the same front-to-back material direction");
   int edgeEnd=adjacent==Face.TOP?0:1;
   for(float depth:new float[]{0,.69f,1}){
    var edgePoint=edge.corner(0,edgeEnd).add(edge.u().scale(depth));
    var capPoint=cap.corner(0,1).add(cap.u().scale(depth));
    var difference=edgePoint.add(capPoint.scale(-1));
    check(difference.dot(difference)<1e-16,"the closing seam meets across both outer corners");
   }
   checkProjection(cap,127);
  }
  System.out.println("PASS continuous lid and tray orientation from the opening edge across both caps");
 }
 private static List<List<ScreenPoint>> points(float[][] quads,int count){
  var list=new java.util.ArrayList<List<ScreenPoint>>();
  for(int n=0;n<count;n++){
   float[] q=quads[n];
   list.add(List.of(new ScreenPoint(q[0],q[1]),new ScreenPoint(q[2],q[3]),
       new ScreenPoint(q[4],q[5]),new ScreenPoint(q[6],q[7])));
  }
  return list;
 }
 private static void checkShadow(Pose front){
  float side=500,size=350;
  var plan=panels(front);
  var edge=panels(front.rotate(0,Math.PI/2));
  var tilted=panels(front.rotate(-.54,.31));
  var projected=new ShadowProjection();
  projected.project(plan,size,side);
  float full=shadowWidth(points(projected.drop,plan.size()));
  projected.project(edge,size,side);
  float narrow=shadowWidth(points(projected.drop,edge.size()));
  check(narrow<full*.18f,"the shadow narrows when the case turns edge-on");
  projected.project(tilted,size,side);
  var silhouette=points(projected.outline,tilted.size());
  var contour=points(projected.drop,tilted.size());
  float lowest=Float.NEGATIVE_INFINITY;
  for(var panel:tilted)for(int x=0;x<2;x++)for(int y=0;y<2;y++)lowest=Math.max(lowest,panel.project(x,y,size).y());
  float shadowBottom=(float)contour.stream().flatMap(List::stream).mapToDouble(ScreenPoint::y).max().orElseThrow();
  check(Math.abs(shadowBottom-lowest-side*.010f)<.001f,"the shadow follows the lowest projected corner");
  check(contour.size()==tilted.size()&&contour.stream().allMatch(q->q.size()==4),
      "all exposed projected faces contribute to one soft silhouette");
  for(int i=0;i<tilted.size();i++){
   var panel=tilted.get(i);
   var face=silhouette.get(i);
   check(face.equals(List.of(panel.project(0,0,size),panel.project(1,0,size),panel.project(1,1,size),panel.project(0,1,size))),
       "the shadow clip uses the actual screen-space corners without a drop offset");
  }
  var caseArea=projectedArea(silhouette);
  var shadowArea=projectedArea(contour);
  var intersection=(java.awt.geom.Area)shadowArea.clone();
  intersection.intersect(caseArea);
  check(!intersection.isEmpty(),"the tilted test case exposes shadow leaking through the translucent lower face without clipping");
  shadowArea.subtract(caseArea);
  check(!shadowArea.isEmpty(),"the projected ground shadow stays visible outside the case");
 }
 private static java.awt.geom.Area projectedArea(List<List<ScreenPoint>> faces){
  var path=new java.awt.geom.Path2D.Float();
  for(var face:faces){
   path.moveTo(face.getFirst().x(),face.getFirst().y());
   for(int i=1;i<face.size();i++)path.lineTo(face.get(i).x(),face.get(i).y());
   path.closePath();
  }
  return new java.awt.geom.Area(path);
 }
 private static float shadowWidth(List<List<ScreenPoint>> contour){
  var range=contour.stream().flatMap(List::stream).mapToDouble(ScreenPoint::x).summaryStatistics();
  return (float)(range.getMax()-range.getMin());
 }
 private static void checkToolbar()throws Exception{
  var calls=new HashSet<String>();
  ClassLoader loader=SaltControls.class.getClassLoader();
  try(var code=loader.getResourceAsStream("io/github/tigerjx95/spwcdprobe/SaltControls.class")){
   check(code!=null,"the packaged Kotlin adapter is present");
   new ClassReader(code).accept(new ClassVisitor(Opcodes.ASM9){
    @Override public MethodVisitor visitMethod(int access,String name,String descriptor,String signature,String[] exceptions){
     return new MethodVisitor(Opcodes.ASM9){
      @Override public void visitMethodInsn(int opcode,String owner,String method,String type,boolean itf){
       if(!owner.startsWith("com/moriafly/salt/ui/"))return;
       try{
        var target=Class.forName(owner.replace('/','.'),false,loader);
        check(Arrays.stream(target.getMethods()).anyMatch(m->m.getName().equals(method)&&Type.getMethodDescriptor(m).equals(type)),
            "SPW runtime provides SaltUI API "+owner+"."+method+type);
        calls.add(method.split("-")[0]);
       }catch(ClassNotFoundException missing){throw new AssertionError(missing);}
      }
     };
    }
   },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }
  check(calls.containsAll(List.of("BasicButton","Icon","Text","getArrowBack")),"typed adapter calls all required SaltUI components");
  check(OrbitControl.ENTRY_SIZE>OrbitControl.ICON_SIZE&&OrbitControl.ICON_SIZE>=32,
      "all three glyphs are larger than the host icon defaults");
  check(ENTER.visible(false)&&!ENTER.visible(true)&&!RESET.visible(false)&&!RETURN.visible(false)
      &&RESET.visible(true)&&RETURN.visible(true),"viewer and bookshelf use their own controls");
  for(float density:new float[]{1f,1.25f,1.5f,2f}){
   float height=OrbitControl.HEIGHT*density,halfHit=OrbitControl.HIT_WIDTH*density*.5f;
   for(float viewportHeight:new float[]{280,540,1024}){
    var plan=SelfDrawLayout.fitJewelCase(1440*density,viewportHeight*density,density);
    check(plan.usable(density),"even the shortest test window has a usable case");
    float top=OrbitControl.rowTop(plan.top(),density);
    check(top>=4*density-.001f&&plan.top()-top-height>=14*density-.001f,
        "toolbar stays inside the viewport with a visible gap above the case");
   }
   for(float textWidth:new float[]{20,27,34}){
    float textHeight=11;
    float corner=(float)Math.hypot(textWidth*.5f,textHeight*.5f)
        *OrbitControl.entryTextScale(textWidth,textHeight);
    float innerRadius=OrbitControl.ENTRY_RING_RADIUS-OrbitControl.ENTRY_RING_STROKE*.5f;
    check((innerRadius-corner)*density>=1.4f*density,"360° label, including both outer characters, clears the ring");
   }
   float mark=OrbitControl.ENTRY_SIZE*density;
   check(Math.abs(OrbitControl.entryScale(mark,mark,density)-density)<.001f,"full-size mark at each display scale");
   check(Math.abs(OrbitControl.entryScale(mark,16*density,density)*OrbitControl.ENTRY_SIZE-16*density)<.001f,
       "the complete mark fits even when its actual canvas is smaller than the button");
   for(float rowWidth:new float[]{240,298,310,325,450}){
    float w=rowWidth*density;
    for(var control:OrbitControl.values())if(control.visible(true)){
     var hint=control.hint(w,height,density);
     check(Math.abs(hint.x()+hint.width()*.5f-control.centerX(w,density))<.001f,"narrow view centers "+control);
     check(hint.x()>=0&&hint.x()+hint.width()<=w&&hint.y()+hint.height()<0,"narrow view bounds");
     var label=hint.label(control,control.caption(true,true,true),density);
     check(hint.width()>=label.length()*14*density,"visible action in narrow view");
    }
   }
   for(float stageWidth:new float[]{240,512,1440}){
    float width=(stageWidth+2*OrbitControl.SIDE_ROOM)*density;
    float resetX=RESET.centerX(width,density),returnX=RETURN.centerX(width,density);
    check(ENTER.centerX(width,density)==width*.5f&&Math.abs((resetX+returnX)*.5f-width*.5f)<.001f
        &&returnX-resetX>=2*halfHit+20*density-.001f,"the paired buttons stay centered with room between their hit boxes");
    var entry=ENTER.hint(width,height,density);
    check(entry.y()==0&&entry.height()==height&&entry.x()>=0&&entry.x()+entry.width()<width*.5f-halfHit,
        "the separate 360 entry retains its left hint");
    for(var control:OrbitControl.values()){
     if(!control.visible(true))continue;
     var hint=control.hint(width,height,density);
     check(hint.y()+hint.height()<=-4*density,"tooltip clears the entire button");
     check(Math.abs(hint.x()+hint.width()*.5f-control.centerX(width,density))<.001f,"centered over "+control);
     check(hint.x()>=0&&hint.x()+hint.width()<=width&&hint.width()>=60*density,
         "the full hover label fits at the smallest stage width");
    }
   }
  }
  System.out.println("PASS larger host toolbar icons, fitted 360 mark, separate hit boxes and five centered overhead tooltips across densities");
 }
 private static void checkInsert(Pose front){
  var insert=JewelCaseOrbit.INSERT;
  float[] margins={insert.left(),1-insert.right(),insert.top()*HEIGHT,(1-insert.bottom())*HEIGHT};
  for(float margin:margins)
   check(Math.abs(margin-.0145f)<.0001f,"artwork leaves the same narrow physical margin on all four sides");
  float frontGloss=gloss(front.turn(Face.FRONT.normal));
  float tiltedGloss=gloss(front.rotate(.35,-.27).turn(Face.FRONT.normal));
  float backGloss=gloss(front.rotate(0,Math.PI).turn(Face.FRONT.normal));
  check(tiltedGloss>frontGloss&&frontGloss>backGloss&&backGloss>0,"reflections follow the box angle");
  float frontStrength=JewelCaseRenderer.frontReflectionStrength(frontGloss);
  check(JewelCaseRenderer.frontReflectionStrength(tiltedGloss)>frontStrength,
      "enhanced front reflection still responds to the light angle");
  int highlight=JewelCaseRenderer.ORBIT_FRONT_GLINT;
  int darkGlint=channelBlend(24,highlight,frontStrength)-24;
  int whiteGlint=255-channelBlend(255,highlight,frontStrength);
  int previousWhiteGlint=255-channelBlend(255,JewelCaseRenderer.ORBIT_REAR_GLINT,frontStrength);
  check(darkGlint>=29&&darkGlint<=43,"the broad highlight remains subdued on a dark cover");
  check(whiteGlint>=6&&whiteGlint<=8&&whiteGlint>previousWhiteGlint,
      "the reflection separates from pure-white artwork without a pronounced dark band");
 }
 private static int channelBlend(int background,int color,float strength){
  float alpha=(color>>>24)/255f*strength;
  int green=color>>>8&255;
  return Math.round(background+(green-background)*alpha);
 }
 private static void check(boolean condition,String message){
  if(!condition)throw new AssertionError(message);
 }
}
