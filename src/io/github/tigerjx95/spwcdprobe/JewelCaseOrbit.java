package io.github.tigerjx95.spwcdprobe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Perspective projection of the six outside faces of a closed jewel case. */
final class JewelCaseOrbit {
 static final float HEIGHT=.89f, DEPTH=.086f;
 static final float NEAR_ZOOM=.60f, FAR_ZOOM=1.45f;
 static final float LATCH_POINT=.64f;
 static final long TRANSITION_NS=500_000_000L, MAX_FRAME_STEP_NS=34_000_000L;
 // The face is shorter than it is wide. Use a single physical margin on all four sides.
 private static final float INSERT_MARGIN=.0145f, INSERT_Y_MARGIN=INSERT_MARGIN/HEIGHT;
 static final Insert INSERT=new Insert(INSERT_MARGIN,INSERT_Y_MARGIN,1-INSERT_MARGIN,1-INSERT_Y_MARGIN);
 private static final double CAMERA=3.8;
 private static final float DEFAULT_SIZE=.94f, HOME_SHARE=.92f;
 private static final double BOX_RADIUS=.5*Math.sqrt(1+HEIGHT*HEIGHT+DEPTH*DEPTH);
 // Maximum projected radius of the box's enclosing sphere as seen by this camera.
 private static final double PROJECTED_RADIUS=BOX_RADIUS/Math.sqrt(1-Math.pow(BOX_RADIUS/CAMERA,2));
 private static final double RADIANS_PER_SIDE=2.9;
 private static final Point LIGHT=new Point(-.27,-.34,.90);
 // A nearly front-on view keeps a sliver of the spine without pitching the cover.
 static final Pose LATCHED=new Pose(1,0,0,0,1);
 static final Pose HOME=LATCHED.rotate(0,.17);
 private static final List<Panel> LATCHED_PANELS=List.copyOf(panels(LATCHED));
 private static final float LATCHED_WIDTH_PER_UNIT=2*LATCHED_PANELS.getFirst().project(1,1,1).x();

 record Point(double x,double y,double z){
  Point add(Point b){return new Point(x+b.x,y+b.y,z+b.z);}
  Point scale(double s){return new Point(x*s,y*s,z*s);}
  double dot(Point b){return x*b.x+y*b.y+z*b.z;}
  Point cross(Point b){return new Point(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
  double perspective(){return 1-z/CAMERA;}
 }
 record Insert(float left,float top,float right,float bottom){
  float width(){return right-left;}
  float height(){return bottom-top;}
 }
 static float gloss(Point normal){
  double reflection=Math.max(0,normal.dot(LIGHT));
  double grazing=1-Math.abs(normal.z());
  return (float)(.16+.57*Math.pow(reflection,7)+.27*grazing*grazing);
 }
 enum Face {
  FRONT(0,0,1, 1,0,0, 0,HEIGHT,0),
  BACK(0,0,-1, -1,0,0, 0,HEIGHT,0),
  SPINE(-1,0,0, 0,0,DEPTH, 0,HEIGHT,0),
  EDGE(1,0,0, 0,0,-DEPTH, 0,HEIGHT,0),
  TOP(0,-1,0, 1,0,0, 0,0,DEPTH),
  BOTTOM(0,1,0, 1,0,0, 0,0,-DEPTH);

  final Point normal,center,u,v;
  Face(int nx,int ny,int nz,double ux,double uy,double uz,double vx,double vy,double vz){
   normal=new Point(nx,ny,nz);
   center=new Point(nx*.5,ny*HEIGHT*.5,nz*DEPTH*.5);
   u=new Point(ux,uy,uz);
   v=new Point(vx,vy,vz);
  }
 }
 record Pose(double w,double x,double y,double z,float zoom){
  Pose fromLatch(float amount){
   if(amount<=0)return LATCHED;
   if(amount>=1)return this;
   // q and -q represent the same rotation. Use the shorter path from identity.
   double weight=Math.copySign(amount,w);
   double rw=1-amount+weight*w,rx=weight*x,ry=weight*y,rz=weight*z;
   double length=Math.sqrt(rw*rw+rx*rx+ry*ry+rz*rz);
   return new Pose(rw/length,rx/length,ry/length,rz/length,1+amount*(zoom-1));
  }
  Pose drag(float dx,float dy,float side){
   if(side<=0||!Float.isFinite(side)||!Float.isFinite(dx)||!Float.isFinite(dy)||(dx==0&&dy==0))return this;
   return rotate(-dy/side*RADIANS_PER_SIDE,dx/side*RADIANS_PER_SIDE);
  }
  Pose wheel(float scroll){
   if(!Float.isFinite(scroll)||scroll==0)return this;
   // Compose supplies scroll motion, whose magnitude varies by device.
   double steps=Math.copySign(Math.min(4,Math.max(.08,Math.abs(scroll))),scroll);
   float next=(float)Math.clamp(zoom*Math.exp(-.095*steps),NEAR_ZOOM,FAR_ZOOM);
   return next==zoom?this:new Pose(w,x,y,z,next);
  }
  Pose rotate(double pitch,double yaw){
   double angle=Math.hypot(pitch,yaw);
   if(angle==0)return this;
   double s=Math.sin(angle*.5)/angle, t=Math.cos(angle*.5), a=pitch*s,b=yaw*s;
   double rw=t*w-a*x-b*y,rx=t*x+a*w+b*z,ry=t*y-a*z+b*w,rz=t*z+a*y-b*x;
   double length=Math.sqrt(rw*rw+rx*rx+ry*ry+rz*rz);
   return new Pose(rw/length,rx/length,ry/length,rz/length,zoom);
  }
  Point turn(Point point){
   var axis=new Point(x,y,z);
   var t=axis.cross(point).scale(2);
   return point.add(t.scale(w)).add(axis.cross(t));
  }
 }
 record Closing(float progress,float scaleX,float scaleY,float centerY,float shadow,float latchedSize){
  static Closing at(float travel,float side,float latchedSize,float viewerCenterY){
   float progress=ease(1-travel/LATCH_POINT);
   float reshape=ease((.55f-progress)/.55f);
   // Move and resize together so the flattened lid reaches the viewer at the latch.
   float width=LATCHED_WIDTH_PER_UNIT*latchedSize/side;
   float centerY=(1-reshape)*side*.5f+reshape*viewerCenterY;
   return new Closing(progress,1+reshape*(width-1),1+reshape*(width*HEIGHT-1),
       centerY,ease((.18f-progress)/.18f),latchedSize);
  }
 }
 static float travel(long elapsed,float from,float target){
  if(from==target)return target;
  float t=Math.clamp(elapsed/(TRANSITION_NS*Math.abs(target-from)),0f,1f);
  return t==1f?target:from+(target-from)*t;
 }
 static float advance(long elapsed,float from,float target){
  return travel(Math.min(elapsed,MAX_FRAME_STEP_NS),from,target);
 }
 static Pose viewAt(float travel,Pose pose){
  return pose.fromLatch(ease((travel-LATCH_POINT)/(1-LATCH_POINT)));
 }
 private static float ease(float amount){
  float t=Math.clamp(amount,0f,1f);
  return t*t*(3-2*t);
 }
 record ScreenPoint(float x,float y){}
 record Panel(Face face,Point center,Point u,Point v){
  /** On the opening edge, roof and base, start at the front lip and run along the closure. */
  Panel edgeFromFront(){
   return switch(face){
    case TOP->new Panel(face,center,v.scale(-1),u);
    case BOTTOM->new Panel(face,center,v,u);
    default->this;
   };
  }
  Point corner(int x,int y){return center.add(u.scale(x-.5)).add(v.scale(y-.5));}
  ScreenPoint project(int x,int y,float size){
   var point=corner(x,y);
   return new ScreenPoint((float)(size*point.x()/point.perspective()),(float)(size*point.y()/point.perspective()));
  }
  void write(float[] matrix,float side){
   Point origin=corner(0,0);
   matrix[0]=(float)u.x();matrix[1]=(float)u.y();matrix[3]=(float)(-u.z()/(side*CAMERA));
   matrix[4]=(float)v.x();matrix[5]=(float)v.y();matrix[7]=(float)(-v.z()/(side*CAMERA));
   matrix[10]=1;
   matrix[12]=(float)(origin.x()*side);matrix[13]=(float)(origin.y()*side);
   matrix[15]=(float)origin.perspective();
  }
 }
 static List<Panel> panels(Pose pose){
  var panels=new ArrayList<Panel>(3);
  for(Face face:Face.values()){
   Point normal=pose.turn(face.normal),center=pose.turn(face.center);
   if(normal.z()*CAMERA-normal.dot(center)>1e-8)
    panels.add(new Panel(face,center,pose.turn(face.u),pose.turn(face.v)));
  }
  panels.sort(Comparator.comparingDouble(p->p.center().z()));
  return panels;
 }
 record ViewScale(float home,float max){
  static ViewScale fit(float side,float width,float verticalRadius){
   // Reserve the same margin for every orientation, including diagonal corners.
   float limit=(float)(Math.min(width*.465,verticalRadius)/PROJECTED_RADIUS);
   float preferred=side*DEFAULT_SIZE;
   float max=Math.min(preferred*FAR_ZOOM,limit);
   return new ViewScale(Math.min(preferred,max*HOME_SHARE),max);
  }
  float at(float zoom){
   if(zoom<=1)return home*zoom;
   // Use the whole wheel range even in a short window with limited headroom.
   return home+(max-home)*(zoom-1)/(FAR_ZOOM-1);
  }
 }
 static List<Panel> latchedPanels(){return LATCHED_PANELS;}
 static List<List<ScreenPoint>> projectedFaces(List<Panel> panels,float size){
  var faces=new ArrayList<List<ScreenPoint>>(panels.size());
  for(var panel:panels)
   faces.add(List.of(panel.project(0,0,size),panel.project(1,0,size),panel.project(1,1,size),panel.project(0,1,size)));
  return faces;
 }
 static List<List<ScreenPoint>> shadow(List<List<ScreenPoint>> faces,float side){
  float bottom=-Float.MAX_VALUE;
  for(var face:faces)for(var point:face)bottom=Math.max(bottom,point.y());
  // Collapse the projected box towards its lowest edge, then move it off that
  // edge slightly. Both the silhouette and the contact point follow the case.
  float contact=bottom;
  var drop=new ArrayList<List<ScreenPoint>>(faces.size());
  for(var face:faces)drop.add(face.stream().map(p->new ScreenPoint(
      p.x()+side*.020f+(p.y()-contact)*.027f,contact+side*.010f+(p.y()-contact)*.14f)).toList());
  return drop;
 }
 private JewelCaseOrbit(){}
}
