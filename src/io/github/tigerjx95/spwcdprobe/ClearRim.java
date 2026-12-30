package io.github.tigerjx95.spwcdprobe;

import org.jetbrains.skia.BlendMode;
import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.FilterTileMode;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.PaintMode;
import org.jetbrains.skia.RRect;
import org.jetbrains.skia.SamplingMode;
import org.jetbrains.skia.Shader;
import org.jetbrains.skia.Surface;
import org.jetbrains.skia.VertexMode;

/** Static molded lines only. Never store cover artwork or the moving highlights.
 * Each level folds the four corners together, keeping four sample columns
 * of the straight sections between them. The center is absent from the mesh. */
final class ClearRim implements AutoCloseable {
 private static final int[] SIZES={320,480,672,896,1152,1536};
 private static final short[] TRIANGLES={
     0,1,4, 1,5,4, 1,2,5, 2,6,5, 2,3,6, 3,7,6,
     4,5,8, 5,9,8,               6,7,10, 7,11,10,
     8,9,12, 9,13,12, 9,10,13, 10,14,13, 10,11,14, 11,15,14};
 private record Band(float[] xy,float[] uv){}
 private final Band[] levels=new Band[SIZES.length];
 private Shader shader;
 private ClearRim(){}
 static ClearRim make(boolean page){
  if(ClearLid.IMAGE_SHADER==null)return null;
  var rim=new ClearRim();
  int width=0,height=0;
  for(int n:SIZES){
   width=2*edge(n)+4;
   height+=width+2;
  }
  try(var pageMap=Surface.Companion.makeRasterN32Premul(width+2,height);var pen=new Paint()){
   pen.setAntiAlias(true);
   var c=pageMap.getCanvas();c.clear(0);
   int top=1;
   for(int i=0;i<SIZES.length;i++){
    int n=SIZES[i],edge=edge(n),half=edge+2;
    // Only whole-pixel translations. The straight sections have constant
    // coverage at the fold, even when a filtered sample straddles it.
    for(int y=0;y<2;y++)for(int x=0;x<2;x++){
     c.save();
     try{
      c.clipRect(1+x*half,top+y*half,1+(x+1)*half,top+(y+1)*half,false);
      c.translate(1+x*(2*half-n),top+y*(2*half-n));c.scale(n,n);
      if(page)page(c,pen,1);else front(c,pen,JewelCaseOrbit.INSERT,0x57283136);
     }finally{c.restore();}
    }
    float d=(float)edge/n;
    rim.levels[i]=new Band(grid(0,0,0,d,1-d,1),grid(1,top,0,edge,edge+4,2*half));
    top+=2*half+2;
   }
   try(var image=pageMap.makeImageSnapshot()){
    rim.shader=(Shader)ClearLid.IMAGE_SHADER.invoke(image,FilterTileMode.CLAMP,FilterTileMode.CLAMP,
        SamplingMode.Companion.getLINEAR(),null);
   }
   return rim.shader==null?null:rim;
  }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){
   rim.close();return null;
  }
 }
 private static int edge(int size){return (int)Math.ceil(.034*size)+2;}
 private static float[] grid(float x,float y,float... p){
  float[] out=new float[32];int j=0;
  for(float v:p)for(float u:p){out[j++]=x+u;out[j++]=y+v;}
  return out;
 }
 boolean ready(){return shader!=null;}
 boolean draw(Canvas c,Paint pen,float side,float alpha){
  if(shader==null||!(side>=256&&side<=1700))return false;
  int i=0;
  while(i+1<SIZES.length&&side>(SIZES[i]+SIZES[i+1])*.5f)i++;
  var band=levels[i];
  pen.setMode(PaintMode.FILL);pen.setStrokeWidth(0);
  pen.setColor(Math.round(255*alpha)<<24|0xffffff);
  try{
   pen.setShader(shader);
   c.drawVertices(VertexMode.TRIANGLES,band.xy,null,band.uv,TRIANGLES,BlendMode.MODULATE,pen);
   return true;
  }catch(RuntimeException|LinkageError unavailable){
   // A backend without vertex support must not throw on every redraw.
   close();return false;
  }
  finally{pen.setShader(null);}
 }
 @Override public void close(){if(shader!=null){shader.close();shader=null;}}

 // Atlas and vector fallback share dimensions, widths, colors and draw order.
 private static void stroke(Paint p,float width,int color,float opacity){
  p.setColor((Math.round((color>>>24)*opacity)<<24)|(color&0xffffff));
  p.setMode(PaintMode.STROKE);p.setStrokeWidth(width);
 }
 private static void box(Canvas c,Paint p,float alpha,float x,float y,float r,float b,float corner,float width,int color){
  stroke(p,width,color,alpha);c.drawRRect(RRect.Companion.makeXYWH(x,y,r-x,b-y,corner),p);
 }
 private static void line(Canvas c,Paint p,float alpha,float x,float y,float r,float b,float width,int color){
  stroke(p,width,color,alpha);c.drawLine(x,y,r,b,p);
 }
 static void page(Canvas c,Paint p,float a){
  bevel(c,p,a,.004f,.003f,.996f,.995f);
  box(c,p,a,.017f,.018f,.983f,.980f,.008f,.0027f,0x5b1d2830);
  box(c,p,a,.019f,.020f,.981f,.978f,.007f,.0016f,0x8ac9d2d6);
 }
 static void bevel(Canvas c,Paint p,float a,float x,float y,float right,float bottom){
  box(c,p,a,x,y,right,bottom,.014f,.0054f,0x9b0c131b);
  box(c,p,a,x+.006f,y+.006f,right-.006f,bottom-.006f,.009f,.0018f,0x91aebbc7);
  line(c,p,a,x+.017f,y+.003f,right-.020f,y+.003f,.0019f,0xb3e3ebef);
  line(c,p,a,x+.004f,y+.016f,x+.004f,bottom-.015f,.0018f,0x8cbdc9d2);
  line(c,p,a,x+.019f,bottom-.007f,right-.017f,bottom-.007f,.0015f,0x6e9eacb9);
  line(c,p,a,x+.016f,bottom-.002f,right-.016f,bottom-.002f,.0029f,0xa5091016);
  line(c,p,a,right-.003f,y+.016f,right-.003f,bottom-.013f,.0023f,0x72535761);
 }
 static void front(Canvas c,Paint p,JewelCaseOrbit.Insert insert,int insertEdge){
  box(c,p,1,.0025f,.003f,.9975f,.997f,.010f,.0025f,0x7a2d3c46);
  box(c,p,1,.008f,.009f,.992f,.991f,.009f,.0054f,0x46dfebee);
  float grooveX=.0118f,grooveY=grooveX/JewelCaseOrbit.HEIGHT;
  box(c,p,1,grooveX,grooveY,1-grooveX,1-grooveY,.005f,.0015f,0x5c536973);
  box(c,p,1,insert.left(),insert.top(),insert.right(),insert.bottom(),.003f,.0016f,insertEdge);
 }
}
