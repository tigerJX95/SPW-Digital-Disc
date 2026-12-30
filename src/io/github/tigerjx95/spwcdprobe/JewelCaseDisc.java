package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/** Motion of one removable disc. Coordinates are in closed-case widths until
 * the disc clears the spindle, then in screen pixels relative to the viewer. */
final class JewelCaseDisc {
 static final float X=.535f,Y=.502f,RADIUS=.436f;
 static final float RAIL=.64f;
 static final float ALIGN=.25f;
 static final int SEGMENTS=96,RIM_FLOATS=4*(SEGMENTS+1);
 private static final long TRAVEL_NS=760_000_000L;
 private static final Point RIGHT=new Point(1,0,0),DOWN=new Point(0,1,0),NORMAL=new Point(0,0,1);
 private static final JewelCaseHinge.View OPEN_TRAY=JewelCaseHinge.assemble(LATCHED,1,0);
 static float advance(float progress,boolean out,long elapsed){
  float step=Math.clamp(elapsed,0L,MAX_FRAME_STEP_NS)/(float)TRAVEL_NS;
  return Math.clamp(progress+(out?step:-step),0f,1f);
 }
 static Pose casePose(Pose original,float progress){
  return original.fromLatch(1-ease(progress/ALIGN));
 }
 static JewelCaseHinge.View tray(Pose original,float progress){
  return progress>=ALIGN?OPEN_TRAY:JewelCaseHinge.assemble(casePose(original,progress),1,0);
 }
 static boolean parked(JewelCaseHinge.View view){return view==OPEN_TRAY;}
 record Placement(float x,float y,float radius){}
 record Flight(float lift,float move,float caseAlpha,Pose pose){
  Placement placement(float caseSize,float width,float space){
   // Match the projected tray center including the molded rail and the
   // depth of the open joint. No approximated screen-space pickup point.
   float span=caseSize/(float)JewelCaseHinge.JOINT.perspective();
   float seatX=span*((1-HEIGHT)*RAIL+HEIGHT*X);
   float seatY=span*HEIGHT*(Y-.5f);
   float seatRadius=span*HEIGHT*RADIUS;
   float limit=Math.min(width*.47f,space);
   float inspection=limit*.83f; // Fixed home size, responsive to the available viewport.
   float arc=4*move*(1-move);
   return new Placement(seatX*(1-move),seatY*(1-move)-.12f*seatRadius*arc,
       seatRadius*(1+.085f*lift)*(1-move)+inspection*move);
  }
 }
 static Flight flight(float progress){
  if(progress<=ALIGN)return null;
  float t=(progress-ALIGN)/(1-ALIGN);
  float lift=ease(t/.26f),move=ease((t-.20f)/.80f);
  float alpha=1-ease((t-.26f)/.57f);
  // The record first lifts free of the hub. A slight bank during transfer
  // reveals the rim. Reverse travel uses exactly the same path.
  double bank=4*move*(1-move);
  return new Flight(lift,move,alpha,bank==0?LATCHED:LATCHED.rotate(-.22*bank,.13*bank));
 }
 record Mesh(Panel face,Point normal,Point u,Point v,double halfDepth,double arcStart,double arcLength){
  // Both rims share their angular samples. Walk the arc once and
  // write opposite winding directly into one reusable Skia polygon.
  void projectRim(float[] xy){
   double cos=.5*Math.cos(arcStart),sin=.5*Math.sin(arcStart);
   double dc=Math.cos(arcLength/SEGMENTS),ds=Math.sin(arcLength/SEGMENTS);
   double dx=normal.x()*halfDepth,dy=normal.y()*halfDepth,dz=normal.z()*halfDepth;
   for(int k=0;k<=SEGMENTS;k++){
    double x=u.x()*cos+v.x()*sin,y=u.y()*cos+v.y()*sin,z=u.z()*cos+v.z()*sin;
    double front=1-(z+dz)/CAMERA,back=1-(z-dz)/CAMERA;
    int j=k*2;
    xy[j]=(float)((x+dx)/front);xy[j+1]=(float)((y+dy)/front);
    xy[RIM_FLOATS-2-j]=(float)((x-dx)/back);xy[RIM_FLOATS-1-j]=(float)((y-dy)/back);
    double next=cos*dc-sin*ds;
    sin=sin*dc+cos*ds;cos=next;
   }
  }
  boolean back(){return normal.z()<0;}
  boolean edgeOnly(){return face==null;}
  // Only the half of the cylindrical rim facing the eye can be seen.
  Point rim(double progress,boolean front){
   double a=arcStart+arcLength*progress;
   return u.scale(.5*Math.cos(a)).add(v.scale(.5*Math.sin(a))).add(normal.scale(front?halfDepth:-halfDepth));
  }
 }
 static Mesh mesh(Pose pose,double thickness){
  Point n=pose.turn(NORMAL),u=pose.turn(RIGHT),v=pose.turn(DOWN);
  double half=thickness*.5;
  boolean back=n.z()<0;
  Panel face=Math.abs(n.z())*CAMERA<=half?null:new Panel(back?Face.BACK:Face.FRONT,
      n.scale(back?-half:half),back?u.scale(-1):u,v);
  double tilt=Math.hypot(u.z(),v.z());
  double arc=tilt*CAMERA<=.5?0:Math.acos(.5/(CAMERA*tilt));
  return new Mesh(face,n,u,v,half,Math.atan2(v.z(),u.z())-arc,2*arc);
 }
 private JewelCaseDisc(){}
}
