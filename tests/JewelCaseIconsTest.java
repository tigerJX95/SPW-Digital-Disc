package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.vector.ImageVector;
import androidx.compose.ui.graphics.vector.PathNode;
import androidx.compose.ui.graphics.vector.VectorPath;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl;

/** Inspect the actual SaltUI vector data on the supported host, without a window. */
public class JewelCaseIconsTest {
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 static Path2D.Float shape(ImageVector image)throws Exception{
  check(image!=null,"verified host must use the custom glyphs");
  check(!image.getAutoMirror()&&image.getRoot().getSize()==1,"fixed sleeve orientation, one path");
  check(image.getViewportWidth()==JewelCaseIcons.SIZE&&image.getViewportHeight()==JewelCaseIcons.SIZE,
      "both states occupy one viewport");
  var path=(VectorPath)image.getRoot().get(0);
  int rule=(int)VectorPath.class.getMethod("getPathFillType-Rg-k1Os").invoke(path);
  check(rule==1&&path.getFill()!=null&&path.getFillAlpha()==1,"tintable solid silhouette with holes");
  var p=new Path2D.Float(Path2D.WIND_EVEN_ODD);
  for(var node:path.getPathData()){
   if(node instanceof PathNode.MoveTo v)p.moveTo(v.getX(),v.getY());
   else if(node instanceof PathNode.LineTo v)p.lineTo(v.getX(),v.getY());
   else if(node instanceof PathNode.HorizontalTo v)p.lineTo(v.getX(),p.getCurrentPoint().getY());
   else if(node instanceof PathNode.VerticalTo v)p.lineTo(p.getCurrentPoint().getX(),v.getY());
   else if(node instanceof PathNode.QuadTo v)p.quadTo(v.getX1(),v.getY1(),v.getX2(),v.getY2());
   else if(node instanceof PathNode.CurveTo v)p.curveTo(v.getX1(),v.getY1(),v.getX2(),v.getY2(),v.getX3(),v.getY3());
   else if(node instanceof PathNode.Close)p.closePath();
   else throw new AssertionError(node);
  }
  return p;
 }
 static void pixel(BufferedImage b,float x,float y,boolean filled){
  float s=b.getWidth()/JewelCaseIcons.SIZE;
  int alpha=b.getRGB((int)(s*x),(int)(s*y))>>>24;
  check(filled?alpha>140:alpha<115,"expected ink="+filled+" at "+x+","+y+" / "+b.getWidth()+" alpha="+alpha);
 }
 static void verify(boolean close)throws Exception{
  var icon=JewelCaseIcons.action(close);
  var p=shape(icon);
  check(p.getBounds2D().getCenterX()==19&&p.getBounds2D().getCenterY()==19,"shared center");
  check(p.getBounds2D().getWidth()<=OrbitControl.HIT_WIDTH&&p.getBounds2D().getHeight()<=OrbitControl.HEIGHT,
      "icon stays inside existing hit box");
  for(float d:new float[]{1,1.25f,1.5f,1.75f,2,2.5f,3}){
   int w=Math.round(JewelCaseIcons.SIZE*d);
   var b=new BufferedImage(w,w,BufferedImage.TYPE_INT_ARGB);
   var g=b.createGraphics();
   try{
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(Color.WHITE);g.scale(w/JewelCaseIcons.SIZE,w/JewelCaseIcons.SIZE);g.fill(p);
   }finally{g.dispose();}
   if(close){
    pixel(b,7.5f,19,true);pixel(b,10,19,false);pixel(b,13,19,true);
    pixel(b,19,23,false);pixel(b,21,18,false);pixel(b,29,22,true);
   }else{
    pixel(b,3,19,true);pixel(b,7,22,false);pixel(b,9,18,false);
    pixel(b,19,19,false);pixel(b,26,19,true);pixel(b,29,19,false);pixel(b,33,19,true);
   }
  }
  for(int i=0;i<100000;i++)check(icon==JewelCaseIcons.action(close),"no re-parsing");
 }
 public static void main(String[] args)throws Exception{
  verify(false);verify(true);
  check(JewelCaseIcons.action(true)!=JewelCaseIcons.action(false),"two distinct actions");
  System.out.println("PASS both cached SaltUI case vectors, 7 display scales, note, hinge, spindle and shared center");
 }
}
