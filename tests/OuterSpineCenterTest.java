package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import org.jetbrains.skia.Bitmap;
import java.util.List;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;

/** Measure the actual projected ink against the physical case, independent of the insert constants. */
public final class OuterSpineCenterTest {
 private static final String TITLE="编号89757";
 private static final class Bounds {
  double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
  void add(double x){min=Math.min(min,x);max=Math.max(max,x);}
  double error(String what){
   if(!(min<max))throw new AssertionError("missing "+what);
   return Math.abs((min+max)*.5);
  }
 }
 private static Bitmap paint(CasePackagingTest f,JewelCaseRenderer r,Pose pose,float size,
     String title,boolean split)throws Exception{
  var c=f.surface.getCanvas();
  c.clear(f.background);
  int saved=c.getSaveCount();
  if(split){
   var album=new JewelCaseBooklet.Album(title,"",0,List.of(),true,null,null,null);
   r.drawSpread(f.scope,f.cover,f.disc,f.layer,f.layout,1,0,JewelCaseHinge.assemble(pose,0,0),size,
       f.area,null,true,0,DiscSettings.Style.CD,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.SILVER,
       album,f.item,-1,false,false,false,0,11,null);
  }else r.drawOrbit(f.scope,f.cover,2*f.side,f.side,1,pose,size,f.side*.5f,title,false);
  if(saved!=c.getSaveCount())throw new AssertionError("unbalanced canvas");
  try(var snap=f.surface.makeImageSnapshot()){return Bitmap.Companion.makeFromImage(snap);}
 }
 private static double measure(CasePackagingTest f,JewelCaseRenderer r,boolean clear,float size,
     double yaw,double roll,boolean split)throws Exception{
  var p=LATCHED.rotate(0,yaw);
  double a=Math.cos(roll*.5),b=Math.sin(roll*.5);
  var pose=new Pose(p.w()*a,-p.y()*b,p.y()*a,p.w()*b,1);
  // With yaw followed by roll, the projected physical centreline is straight.
  // Work in its rotated axes, including at the same tilt as the reported case.
  var mid=pose.turn(Face.SPINE.center);
  double scale=size/mid.perspective(),h=scale*HEIGHT,w=scale*DEPTH;
  double cx=f.side+mid.x()*scale,cy=f.side*.5+mid.y()*scale;
  double cos=Math.cos(roll),sin=Math.sin(roll);
  var ink=new Bounds();var top=new Bounds();var bottom=new Bounds();var insert=new Bounds();
  try(var blank=paint(f,r,pose,size,"",split);var printed=paint(f,r,pose,size,TITLE,split)){
   int radius=(int)Math.ceil(w*.6+h*.5*Math.abs(sin));
   for(int y=0;y<blank.getHeight();y++)for(int x=(int)cx-radius;x<=(int)cx+radius;x++){
    double du=x+.5-cx,dv=y+.5-cy;
    double across=du*cos+dv*sin,along=(-du*sin+dv*cos)/h;
    if(Math.abs(across)>.46*w||Math.abs(along)>.47)continue;
    int rgb=blank.getColor(x,y),red=rgb>>>16&255;
    if(Math.abs(along)<.3&&red-(printed.getColor(x,y)>>>16&255)>40)ink.add(across);
    if(Math.abs(along)>.45&&red>110&&red-(rgb&255)>=35)(along<0?top:bottom).add(across);
    if(clear&&Math.abs(along)<.05&&red>165)insert.add(across);
   }
  }
  double error=Math.max(ink.error("title"),Math.max(top.error("top rules"),bottom.error("bottom rules")));
  return clear?Math.max(error,insert.error("insert")):error;
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  double worst=0;
  try(var f=new CasePackagingTest(720)){
   for(var box:List.of(GATEFOLD,JEWEL))for(boolean direct:new boolean[]{false,true}){
    try(var stock=new JewelCaseMaterial(box,direct);var r=new JewelCaseRenderer(stock,true,direct)){
     double max=0;int n=0;
     for(float size:new float[]{340,501,625})for(boolean split:new boolean[]{false,true}){
      for(double[] angles:new double[][]{{Math.PI*.5,0},{1.382,.116},{1.86,-.09}}){
       max=Math.max(max,measure(f,r,box==JEWEL,size,angles[0],angles[1],split));
       n++;
      }
     }
     System.out.println("Outer spine "+box+" D3D material="+direct+" views="+n+" max center error px="+max);
     worst=Math.max(worst,max);
    }
   }
  }
  if(worst>1.25)throw new AssertionError("outer spine not centered: "+worst);
  System.out.println("PASS 72 closed spine projections, title, rules, clear insert and first split frame");
 }
}
