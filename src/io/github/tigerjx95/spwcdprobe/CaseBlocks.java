package io.github.tigerjx95.spwcdprobe;

import java.util.List;
import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.Rect;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/**
 * Shared opaque paint for C–F. Mode C uses screen rectangles. The regular
 * controller supplies every position. No local clock, image, font, perspective
 * matrix, custom clipping, alpha group or extra render target is used here.
 */
final class CaseBlocks implements AutoCloseable {
 static final int FRONT=0xff407e92,INNER=0xff81c6cd,BACK=0xff3f596c,
     TRAY=0xff23394e,EDGE=0xff547d91,RECORD=0xffe3ab65,MARK=0xff643b2c;
 private final Paint paint=new Paint();
 CaseBlocks(){paint.setAntiAlias(false);}
 private void rect(Canvas c,int color,float x,float y,float w,float h){
  if(w<=0f||h<=0f)return;
  paint.setColor(color);
  c.drawRect(new Rect(x,y,x+w,y+h),paint);
 }
 void plane(Canvas c,int color,float side){rect(c,color,0,0,side,side);}
 void record(Canvas c,float x,float y,float w,float h,float angle){
  rect(c,RECORD,x-w*.5f,y-h*.5f,w,h);
  double a=Math.toRadians(angle);
  rect(c,MARK,x+w*((float)Math.cos(a)*.33f-.05f),y+h*((float)Math.sin(a)*.33f-.05f),.1f*w,.1f*h);
 }
 // The center, latch travel and hinge progress are the production values.
 void page(Canvas c,float side,float progress,float angle,Closing closing){
  float width=side*(closing==null?1:closing.scaleX());
  float height=side*(closing==null?1:closing.scaleY());
  float cy=closing==null?side*.5f:closing.centerY();
  float x=side+width*(JewelCaseRenderer.hinge(progress)-1),y=cy-height*.5f;
  rect(c,TRAY,x,y,width,height);
  record(c,x+.53f*width,cy,.65f*width,.65f*height,angle);
  float reach=(float)Math.cos(progress*Math.PI)*width;
  rect(c,reach<0?INNER:FRONT,x+Math.min(0,reach),y,Math.abs(reach),height);
  rect(c,EDGE,x-.009f*width,y,.018f*width,height);
 }
 // Use the existing panel order and screen-space bounds. The small corner
 // marker makes rotation visible even if the bounding box barely changes.
 private void panels(Canvas c,List<Panel> panels,JewelCaseHinge.View view,float cx,float cy,
      float size,float stretch,float angle,boolean mounted){
  for(int i=0;i<panels.size();i++){
   Panel p=panels.get(i);
   boolean broad=p.face()==Face.FRONT||p.face()==Face.BACK;
   boolean lid=view==null||view.lid(i);
   boolean tray=mounted&&!lid&&p.face()==Face.FRONT;
   var a=p.project(0,0,size);var b=p.project(1,0,size);
   var d=p.project(0,1,size);var e=p.project(1,1,size);
   float l=Math.min(Math.min(a.x(),b.x()),Math.min(d.x(),e.x()));
   float t=Math.min(Math.min(a.y(),b.y()),Math.min(d.y(),e.y()));
   float w=Math.max(Math.max(a.x(),b.x()),Math.max(d.x(),e.x()))-l;
   float h=(Math.max(Math.max(a.y(),b.y()),Math.max(d.y(),e.y()))-t)*stretch;
   float x=cx+l,y=cy+t*stretch;
   if(!broad){
    // A diagonal edge has large axis-aligned bounds. Keep it a thin strip.
    float max=size*DEPTH;
    if(w<h){x+=Math.max(0,w-max)*.5f;w=Math.min(w,max);}
    else{y+=Math.max(0,h-max)*.5f;h=Math.min(h,max);}
    rect(c,EDGE,x,y,w,h);
    continue;
   }
   int fill=lid?(p.face()==Face.FRONT?FRONT:view==null?BACK:INNER):p.face()==Face.FRONT?TRAY:BACK;
   rect(c,fill,x,y,w,h);
   if(tray)record(c,x+.53f*w,y+.5f*h,.65f*w,.65f*h,angle);
   else{
    float m=Math.min(w,h)*.075f;
    rect(c,RECORD,x+(a.x()-l)*.8f+.055f*w,y+(a.y()-t)*stretch*.8f+.055f*h,m,m);
   }
  }
 }
 void closed(Canvas c,List<Panel> faces,float width,float cy,float size){
  panels(c,faces,null,width*.5f,cy,size,1,0,false);
 }
 void spread(Canvas c,SelfDrawLayout plan,JewelCaseHinge.View view,float viewerSize,
      SelfDrawLayout.OrbitArea area,JewelCaseDisc.Flight flight,float angle){
  float size=view.size(viewerSize,plan.side()),blend=view.flatten();
  float cx=plan.width()*.5f,cy=(area.centerY()-plan.top())*(1-blend)+plan.side()*.5f*blend;
  if(flight==null||flight.caseAlpha()>0){
   panels(c,view.panels(),view,cx+size*view.panX(),cy+size*view.panY()*view.stretch(),
       size,view.stretch(),angle,flight==null);
  }
  if(flight!=null){
   var pos=flight.placement(viewerSize,plan.width(),area.verticalRadius());
   record(c,cx+pos.x(),cy+pos.y(),1.5f*pos.radius(),1.5f*pos.radius(),angle);
  }
 }
 @Override public void close(){paint.close();}
}
