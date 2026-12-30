package io.github.tigerjx95.spwcdprobe;

import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.SamplingMode;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/** Turned-in photo paper on two rigid boards. Draw in the existing panel UVs.
 * No album data, fonts or geometry are stored in these material textures.
 * See scripts/BuildPaperTray.java for their layout and material profiles.
 */
final class PaperBinding implements AutoCloseable {
 private static final int N=1024, RIM=52, FACE=768, SLICE=96;
 private static final float MARGIN=(float)RIM/N;
 private static final float JOINT=JewelCaseHinge.LID_SHARE;
 private static final double SETBACK=.0115;
 private static final Point KEY=new Point(-.44,-.65,.62);
 private final Image wrap,lining,relief;

 PaperBinding(boolean draft){
  // The private raster worker needs only the four narrow strips. It never
  // borrows a live renderer's image or waits for a renderer to release it.
  wrap=draft?null:JewelCaseMaterial.load("paper-wrap.png");
  relief=draft?null:JewelCaseMaterial.load("paper-print.png");
  lining=JewelCaseMaterial.load("paper-lining.png");
 }
 void print(Canvas c,Paint paint){
  if(relief!=null)c.drawImageRect(relief,0,0,relief.getWidth(),relief.getHeight(),
      0,0,1,1,SamplingMode.Companion.getLINEAR(),paint,true);
 }
 boolean pageEdges(Canvas c,Paint paint){
  if(lining==null)return false;
  strip(c,paint,0,0);
  strip(c,paint,1,1-MARGIN);
  c.save();
  try{
   c.translate(1,0);
   c.rotate(90);
   strip(c,paint,2,0);
   strip(c,paint,3,1-MARGIN);
  }finally{c.restore();}
  return true;
 }
 private void strip(Canvas c,Paint p,int index,float at){
  c.drawImageRect(lining,0,index*RIM,N,(index+1)*RIM,0,at,1,at+MARGIN,
      SamplingMode.Companion.getLINEAR(),p,true);
 }
 boolean board(Canvas c,Paint paint,boolean right){
  return board(c,paint,right,1f);
 }
 boolean board(Canvas c,Paint paint,boolean right,float visibleMargin){
  if(wrap==null)return false;
  c.save();
  try{
   if(!right){c.translate(1,0);c.scale(-1,1);}
   // The stock in the middle has only soft fibres, filtered when the material
   // is built. Keep bilinear sampling across all creases and cut edges.
   final int lip=12,score=52;
   final float pad=(float)lip/FACE,hinge=1-(float)score/FACE;
   c.drawImageRect(wrap,0,0,FACE,FACE,0,0,1,1,SamplingMode.Companion.getDEFAULT(),paint,true);
   if(paint.getAlpha()==255){
    var linear=SamplingMode.Companion.getLINEAR();
    // The paint may round to opaque just before the corners disappear.
    // When the visible rim fits inside the narrowest filtered strip, use
    // the existing border clip for all four sides in a single pass.
    if(visibleMargin<=pad){
     c.drawImageRect(wrap,0,0,FACE,FACE,0,0,1,1,linear,paint,true);
     return true;
    }
    c.drawImageRect(wrap,0,0,FACE,lip,0,0,1,pad,linear,paint,true);
    c.drawImageRect(wrap,0,FACE-lip,FACE,FACE,0,1-pad,1,1,linear,paint,true);
    c.drawImageRect(wrap,0,lip,lip,FACE-lip,0,pad,pad,1-pad,linear,paint,true);
    c.drawImageRect(wrap,FACE-score,lip,FACE,FACE-lip,hinge,pad,1,1-pad,linear,paint,true);
   }
  }finally{c.restore();}
  return true;
 }
 // A broad light on matte stock. The spine can be in shade while the top
 // edge still faces the light. No moving acrylic highlights on the print.
 static int shade(Point normal,float strength){
  float occlusion=(float)Math.clamp((.86-KEY.dot(normal))*.245,0,.32);
  return Math.round(255*strength*occlusion)<<24|0x1f1a16;
 }
 private void slice(Canvas c,Paint p,int index,float l,float t,float r,float b){
  int x=FACE+index*SLICE;
  c.drawImageRect(wrap,x,0,x+SLICE,FACE,l,t,r,b,SamplingMode.Companion.getLINEAR(),p,true);
 }
 boolean spine(Canvas c,Paint p,Point normal){
  if(wrap==null)return false;
  slice(c,p,0,0,0,1,1);
  p.setColor(shade(normal,1));
  c.drawRect(0,0,1,1,p);
  return true;
 }
 boolean lip(Canvas c,Paint p,float l,float t,float r,float b){
  if(wrap==null)return false;
  c.drawImageRect(wrap,FACE+SLICE,0,FACE+SLICE*(1+JOINT),FACE,l,t,r,b,
      SamplingMode.Companion.getLINEAR(),p,true);
  return true;
 }
 // Project a parallel inset plane through the eye onto the outer edge, then
 // let the original panel perspective perform the screen transform. At the
 // hinge split convert the local camera coordinate back to full-depth UV.
 static double eye(Point center,Point axis){
  return (CAMERA*axis.z()-center.dot(axis))/axis.dot(axis);
 }
 static float recession(Panel edge,Point normal){
  double distance=CAMERA*normal.z()-edge.center().dot(normal);
  return (float)(SETBACK/(SETBACK+Math.max(0,distance)));
 }
 boolean edge(Canvas c,Paint p,Panel panel,Point normal,boolean split,boolean lid){
  if(wrap==null)return false;
  slice(c,p,1,0,0,1,1);
  if(!lid){
   var edge=panel.edgeFromFront();
   float step=recession(edge,normal);
   float fraction=split?1-JOINT:1;
   float eyeX=1-fraction+fraction*(float)(.5+eye(edge.center(),edge.u()));
   float eyeY=(float)(.5+eye(edge.center(),edge.v()));
   float dx=step*eyeX,dy=step*eyeY,scale=1-step;
   // The folded ends of the carrier extend past the visible top of the
   // tray. A narrow return at each end covers the cut edge of the board.
   float lo=.015f;
   float l=(JOINT+.070f)*scale+dx,r=(1-JOINT)*scale+dx;
   float far=1-lo;
   float t=lo*scale+dy,b=far*scale+dy;
   if(r>JOINT&&l<1-JOINT&&b>0&&t<1&&scale>0){
    c.save();
    try{
     c.clipRect(JOINT,.010f,1-JOINT,.990f,true);
     // Soft contact at each end of the tray and the top of the spine.
     p.setColor(0x620e110f);
     c.drawRect(l-.016f,t-.002f,r,b+.002f,p);
     p.setColor(0xffffffff);
     slice(c,p,2,l,t,r,b);
    }finally{c.restore();}
   }
  }
  p.setColor(shade(normal,1));
  c.drawRect(0,0,1,1,p);
  return true;
 }
 @Override public void close(){
  if(relief!=null)relief.close();
  if(lining!=null)lining.close();
  if(wrap!=null)wrap.close();
 }
}
