package io.github.tigerjx95.spwcdprobe;

import java.util.ArrayList;
import java.util.List;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/** Two rigid solids sharing a hinge line. All local lengths use the width of a closed case. */
final class JewelCaseHinge {
 static final float LID_SHARE=.20f;
 static final double LID_DEPTH=DEPTH*LID_SHARE, BASE_DEPTH=DEPTH-LID_DEPTH;
 // World coordinates of the joint in the closed mesh. Moving the camera target
 // in depth during the swing would resize even the stationary tray.
 static final Point JOINT=new Point(-.5,0,DEPTH*.5-LID_DEPTH);
 static final long SWING_NS=560_000_000L;
 private static final float FLATTEN_AT=.40f;
 private static final Face[] FACES=Face.values();

 /** A steady open view is reused while the record turns. Only a gesture or lid motion changes it. */
 record View(List<Panel> panels,int lidStart,int lidEnd,boolean trayVisible,float panX,float panY,float flatten,float spineEnd,float lift){
  boolean swinging(){return lift>0&&lift<1&&flatten==0;}
  View(List<Panel> panels,int lidStart,int lidEnd,boolean trayVisible,float panX,float panY,float flatten,float spineEnd){
   this(panels,lidStart,lidEnd,trayVisible,panX,panY,flatten,spineEnd,0f);
  }
  boolean lid(int index){return index>=lidStart&&index<lidEnd;}
  float size(float viewerSize,float pageSize){
   // Only returning to the flat booklet changes magnification. Its inner
   // faces share the joint depth, so cancel their perspective at handoff.
   return viewerSize*(1-flatten)+pageSize*(float)JOINT.perspective()*flatten;
  }
  float stretch(){return 1+flatten*(1/HEIGHT-1);}
 }
 // Magnification acts after projection. Keep one immutable set of
 // panels per viewer while the wheel changes only scale.
 static final class Projection {
  private Pose orientation;
  private float progress;
  private View view;
  View at(Pose pose,float lift){
   boolean same=pose.sameRotation(orientation);
   if(lift!=progress||!same){
    view=assemble(pose,lift,0,same?view:null);
    orientation=pose;
    progress=lift;
   }
   return view;
  }
 }
 // Test a projected board or a rectangle inset into the clear sleeve. The two
 // panels already share the camera transform and pan, so evaluate this
 // before applying either panel's perspective.
 static final class TrayOcclusion {
  float left,top,right,bottom;
  private final double[] outline=new double[8];
  private boolean fullPrint;
  boolean hasCut;
  boolean project(View view,int tray,float side,float size){
   return project(view,tray,side,size,false);
  }
  boolean project(View view,int tray,float side,float size,boolean fullPrint){
   hasCut=false;
   this.fullPrint=fullPrint;
   if(tray>=view.lidStart()||view.flatten()!=0||size<160||side<160
       ||view.panels().get(tray).face()!=Face.FRONT)return false;
   for(int i=view.lidStart();i<view.lidEnd();i++){
    var lid=view.panels().get(i);
    if(lid.face()!=Face.FRONT)continue;
    // The opaque printed board reaches the fold. Its inset quadrilateral
    // remains valid after roll, even if the inner axis-aligned box disappears.
    // The clear case still uses the conservative rectangle for its clip.
    double dx=fullPrint?.494:.5-INSERT.left()-.006;
    double dy=fullPrint?.494:.5-INSERT.top()-.006;
    left=top=-Float.MAX_VALUE;right=bottom=Float.MAX_VALUE;
    var m=lid.center();var u=lid.u();var v=lid.v();
    for(int j=0;j<4;j++){
     double a=(j&1)==0?-dx:dx,b=j<2?-dy:dy;
     double scale=side/(1-(m.z()+a*u.z()+b*v.z())/CAMERA);
     float x=(float)((m.x()+a*u.x()+b*v.x())*scale);
     float y=(float)((m.y()+a*u.y()+b*v.y())*scale);
     if(fullPrint){
      int k=j<2?2*j:2*(5-j); // TL, TR, BR, BL
      outline[k]=x;outline[k+1]=y;
     }
     if(a<0)left=Math.max(left,x);else right=Math.min(right,x);
     if(b<0)top=Math.max(top,y);else bottom=Math.min(bottom,y);
    }
    float pad=2*side/size;
    left+=pad;right-=pad;top+=pad;bottom-=pad;
    // Use the enclosed screen-space rectangle for large hidden areas.
    // Keep the four-corner test for paper at steep angles where the
    // rectangle disappears but the entire label may still be covered.
    hasCut=right-left>side*.16f&&bottom-top>side*.16f;
    if(fullPrint&&hasCut){
     double guard=1.5*side/size;
     hasCut=insidePrint(left,top,guard)&&insidePrint(left,bottom,guard)
         &&insidePrint(right,top,guard)&&insidePrint(right,bottom,guard);
    }
    return fullPrint||hasCut;
   }
   return false;
  }
  // Positive signed distance from each projected edge. The extra guard
  // is in screen pixels, independently of the current viewer zoom.
  private boolean insidePrint(double x,double y,double guard){
   for(int i=0;i<8;i+=2){
    int j=(i+2)&7;
    double dx=outline[j]-outline[i],dy=outline[j+1]-outline[i+1];
    double cross=dx*(y-outline[i+1])-dy*(x-outline[i]);
    if(!(cross>0&&cross*cross>guard*guard*(dx*dx+dy*dy)))return false;
   }
   return true;
  }
  boolean coversDisc(Panel tray,float side,float size){
   float x=JewelCaseDisc.X,y=JewelCaseDisc.Y,r=JewelCaseDisc.RADIUS;
   return covers(tray,side,size,x-r,y-r,x+r,y+r);
  }
  // Test the entire printed label (including its ring) independently
  // from the larger outer rim. covers() adds the same AA guard as the disc.
  static final float LABEL_BOUND=JewelCaseDisc.RADIUS*.40f;
  boolean coversLabel(Panel tray,float side,float size){
   float x=JewelCaseDisc.X,y=JewelCaseDisc.Y,r=LABEL_BOUND;
   return covers(tray,side,size,x-r,y-r,x+r,y+r);
  }
  // Only an opaque paper board can guarantee a full-height band. Project
  // the padded corners into the inset convex print, including the left
  // rim; an axis-aligned screen bound alone is unsafe on a tilted tray.
  // A few conservative candidates avoid solving an inverse projection.
  float coveredVinylX(Panel tray,float side,float size){
   float x=JewelCaseDisc.X,y=JewelCaseDisc.Y,r=JewelCaseDisc.RADIUS;
   if(fullPrint&&hasCut&&side>=256&&size>=192){
    float edge=r+4/side;
    for(int tenth=9;tenth>=5;tenth--){
     float end=x+r*tenth*.1f;
     if(covers(tray,side,size,x-edge,y-edge,end,y+edge))return side*end;
    }
   }
   return side*(x+LABEL_BOUND);
  }
  boolean coversSpine(Panel tray,float side,float size){
   return covers(tray,side,size,JewelCaseRenderer.SPINE_LEFT,JewelCaseRenderer.SPINE_TOP,
       JewelCaseRenderer.SPINE_RIGHT,JewelCaseRenderer.SPINE_BOTTOM);
  }
  // The printed spine and the seated disc both use the same square tray
  // transform. All four padded corners must lie inside the screen-space cut.
  private boolean covers(Panel tray,float side,float size,double x0,double y0,double x1,double y1){
   var m=tray.center();var u=tray.u();var v=tray.v();
   double rail=(1-HEIGHT)*JewelCaseDisc.RAIL-.5;
   double pad=2/side+2/size;
   for(int j=0;j<4;j++){
    double a=rail+((j&1)==0?x0-pad:x1+pad)*HEIGHT;
    double b=(j<2?y0-pad:y1+pad)-.5;
    double scale=side/(1-(m.z()+a*u.z()+b*v.z())/CAMERA);
    double px=(m.x()+a*u.x()+b*v.x())*scale,py=(m.y()+a*u.y()+b*v.y())*scale;
    if(fullPrint){
     if(!insidePrint(px,py,2*side/size))return false;
    }else if(px<=left||px>=right||py<=top||py>=bottom)return false;
   }
   return true;
  }
 }
 static float advance(float progress,boolean open,long elapsed){
  float delta=Math.clamp(elapsed,0L,MAX_FRAME_STEP_NS)/(float)SWING_NS;
  return Math.clamp(progress+(open?delta:-delta),0f,1f);
 }
 static View returning(Pose pose,float from,float travel){
  float turn=ease((travel-FLATTEN_AT)/(1-FLATTEN_AT));
  return assemble(pose.fromLatch(turn),1-(1-from)*turn,ease(1-travel/FLATTEN_AT));
 }
 static View assemble(Pose pose,float progress,float flatten){
  return assemble(pose,progress,flatten,null);
 }
 private static View assemble(Pose pose,float progress,float flatten,View previous){
  double angle=Math.PI*ease(progress);
  Point along=new Point(Math.cos(angle),0,Math.sin(angle));
  Point out=new Point(-along.z(),0,along.x());
  Point pivot=pose.turn(JOINT),down=pose.turn(new Point(0,1,0));
  // The angle bisector separates both convex halves. The half on the camera
  // side must paint last, even if a distant corner is behind the other half.
  Point separator=pose.turn(new Point(-Math.sin(angle*.5),0,Math.cos(angle*.5)));
  boolean lidNear=CAMERA*separator.z()>separator.dot(pivot);
  var panels=new ArrayList<Panel>(6);
  int start=0,end=0;
  boolean tray=false;
  for(int pass=0;pass<2;pass++){
   boolean lid=(pass==1)==lidNear;
   // The tray is rigid in camera space during a swing. Keep its visible
   // faces but re-evaluate painter order as the lid crosses the camera.
   if(!lid&&previous!=null){
    tray=previous.trayVisible();
    for(int i=0;i<previous.panels().size();i++)
     if(!previous.lid(i))panels.add(previous.panels().get(i));
    continue;
   }
   if(lid)start=panels.size();
   Point u=lid?along:new Point(1,0,0), n=lid?out:new Point(0,0,1);
   double depth=lid?LID_DEPTH:BASE_DEPTH;
   Point offset=JOINT.add(u.scale(.5)).add(n.scale(lid?depth*.5:-depth*.5));
   Point origin=pose.turn(offset),right=pose.turn(u),front=pose.turn(n);
   for(Face face:FACES){
    // At 180 degrees the thin hinge edge lies entirely against the thicker tray.
    if(progress>=1&&lid&&face==Face.SPINE)continue;
    // Reject back faces in the local orthogonal basis before creating
    // their centers and tangents. Thickness differs for the two halves.
    Point axis=face.normal.x()!=0?right:face.normal.y()!=0?down:front;
    double sign=face.normal.x()+face.normal.y()+face.normal.z();
    double span=face.normal.x()!=0?1:face.normal.y()!=0?HEIGHT:depth;
    if(sign*(axis.z()*CAMERA-axis.dot(origin))-span*.5<=1e-8)continue;
    Point mid=origin.add(axis(face.center,right,down,front,depth/DEPTH));
    panels.add(new Panel(face,mid,axis(face.u,right,down,front,depth/DEPTH),
        axis(face.v,right,down,front,depth/DEPTH)));
    if(!lid&&face==Face.FRONT)tray=true;
   }
   if(lid)end=panels.size();
  }
  // Hold the tray in place until the lid projects less than a third of
  // its width over it. Ease the projected joint toward the viewer center
  // as the lid swings out. A horizontal case stays on its original level.
  double opening=ease((float)((1-3*along.x())/4));
  double pan=-opening/pivot.perspective();
  return new View(List.copyOf(panels),start,end,tray,
      (float)(pivot.x()*pan),(float)(pivot.y()*pan),flatten,
      lidNear?visibleSpine(pose,along):1-LID_SHARE,progress);
 }
 // Project the lid silhouette back onto the fixed spine. Both panels have
 // parallel vertical edges, so the hinge cross-section suffices even at roll.
 // Use full-depth coordinates (0 = back, 1 = front) like the material UVs.
 private static float visibleSpine(Pose pose,Point along){
  double eye=CAMERA*pose.turn(Face.SPINE.normal).z()-.5;
  if(eye<=0)return 1-LID_SHARE;
  double z=CAMERA*pose.turn(Face.FRONT.normal).z()-JOINT.z();
  double lip=LID_DEPTH*along.z(),front=LID_DEPTH*along.x();
  // From the hinge the lower silhouette follows the short lip first,
  // then (past 90 degrees) the long outer face. Only consider the portion
  // between the spine and the eye. An edge crossing the eye plane below
  // the eye covers the entire strip, even when its far endpoint is above it.
  if(eye<=lip)return eye*front<z*lip?0:1-LID_SHARE;
  double cut=Math.min(0,(eye*front-z*lip)/(eye-lip));
  if(along.x()<0){
   double tip=lip-along.x();
   if(eye<=tip){
    if(eye*along.z()+z*along.x()<LID_DEPTH)return 0;
   }else cut=Math.min(cut,(eye*(front+along.z())-z*tip)/(eye-tip));
  }
  return (float)Math.max(0,(BASE_DEPTH+cut)/DEPTH);
 }
 private static Point axis(Point v,Point right,Point down,Point front,double depthRatio){
  // Face centers, tangents and normals are all axis-aligned before articulation.
  if(v.x()!=0)return v.x()==1?right:right.scale(v.x());
  if(v.y()!=0)return down.scale(v.y());
  return front.scale(v.z()*depthRatio);
 }
 private JewelCaseHinge(){}
}
