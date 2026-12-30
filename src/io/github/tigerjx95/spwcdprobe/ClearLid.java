package io.github.tigerjx95.spwcdprobe;

import java.lang.reflect.Method;
import org.jetbrains.skia.FilterTileMode;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.SamplingMode;
import org.jetbrains.skia.Shader;
import org.jetbrains.skia.Surface;

/** One-dimensional light profiles for clear plastic. The projected outline,
 * cover art, screen-space antialiasing and moving specular beam stay live.
 * A material owns seven 2048 x 1 rows. Renderers own their shader handles. */
final class ClearLid implements AutoCloseable {
 private static final int SAMPLES=2048;
 static final Method IMAGE_SHADER=resolve();
 private static Method resolve(){
  try{return Image.class.getMethod("makeShader-lLMeGNU",FilterTileMode.class,
          FilterTileMode.class,SamplingMode.class,float[].class);}
  catch(ReflectiveOperationException|RuntimeException|LinkageError older){return null;}
 }
 enum Profile {
  ACRYLIC(.02f,.01f,.98f,.85f,new float[]{0,.12f,.35f,.68f,.91f,1},
     0x49dce5ef,0x1ca4b3c5,0x01788896,0x068994a6,0x19bac7d0,0x3ad7e0e6),
  FRONT(.02f,.015f,.94f,1,new float[]{0,.20f,.56f,.86f,1},
     0x739eafb7,0x52c1d1d7,0x4259676c,0x5464777e,0x56414c54),
  SPINE(0,0,1,0,new float[]{0,.09f,.23f,.43f,.72f,.91f,1},
     0xce9eaeba,0xe137414b,0xda52606c,0xe92a3038,0xec20262c,0xf11e252d,0xb9556572),
  TRAY(0,.10f,1,.34f,new float[]{0,.14f,.42f,.68f,.95f,1},
     0xe0434f59,0xf02d3740,0xf1232d35,0xf5172028,0xf239454f,0xe064737c),
  EDGE(0,0,.67f,.025f,new float[]{0,.07f,.15f,.25f,.65f,.9f,1},
     0x5a718999,0xc3d8eaf3,0x909bafbc,0x31476a7d,0x30728c9c,0x517e96a6,0x9c455867),
  GLINT(.03f,0,.04f,1,new float[]{0,.10f,.31f,.58f,.82f,1},
     0x28a5bdcc,0x6fc8dde8,0xade5f1f9,0x79c1d9e8,0x4d9fbbc9,0x26a7bac7),
  LATCH(.21f,0,.54f,0,new float[]{0,.32f,.73f,1},
     0x8dc9dce9,0x6294a9b8,0x2d718998,0x48526370);

  final float x,y,endX,endY;
  final float[] stops;
  final int[] colors;
  Profile(float x,float y,float endX,float endY,float[] stops,int... colors){
   this.x=x;this.y=y;this.endX=endX;this.endY=endY;this.stops=stops;this.colors=colors;
  }
  Image bake(){
   if(IMAGE_SHADER==null)return null;
   try(Shader original=JewelCaseRenderer.gradient(0,0,SAMPLES,0,stops,colors)){
    if(original==null)return null;
    try(var strip=Surface.Companion.makeRasterN32Premul(SAMPLES,1);var ink=new Paint()){
     var c=strip.getCanvas();c.clear(0);ink.setShader(original);c.drawPaint(ink);
     return strip.makeImageSnapshot();
    }
   }catch(RuntimeException|LinkageError unavailable){return null;}
  }
  Shader shader(JewelCaseMaterial material,boolean profiled){
   if(!profiled)return sample(null);
   ClearLid lid=material==null?null:material.lid;
   // Detached booklet jobs paint the same glass rim as an immediate page.
   // Their private shader retains the image, never the live material.
   if(material==null&&this==ACRYLIC){
    try(var privateRow=bake()){return sample(privateRow);}
   }
   return sample(lid==null?null:lid.rows[ordinal()]);
  }
  private Shader sample(Image row){
   if(row!=null&&IMAGE_SHADER!=null){
    // The image X axis spans the gradient. Its perpendicular is clamped
    // to a single row, so perspective and arbitrary rotations still work.
    float dx=endX-x,dy=endY-y;
    float[] local={dx/SAMPLES,-dy,x,dy/SAMPLES,dx,y,0,0,1};
    try{
     var shader=(Shader)IMAGE_SHADER.invoke(row,FilterTileMode.CLAMP,FilterTileMode.CLAMP,
           SamplingMode.Companion.getLINEAR(),local);
     if(shader!=null)return shader;
    }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){/* original below */}
   }
   return JewelCaseRenderer.gradient(x,y,endX,endY,stops,colors);
  }
 }
 final ClearRim pageRim=ClearRim.make(true),frontRim=ClearRim.make(false);
 private final Image[] rows=new Image[Profile.values().length];
 ClearLid(){for(var p:Profile.values())rows[p.ordinal()]=p.bake();}
 int ready(){
  int count=0;
  for(var row:rows)if(row!=null)count++;
  return count;
 }
 @Override public void close(){
  if(pageRim!=null)pageRim.close();
  if(frontRim!=null)frontRim.close();
  for(int i=0;i<rows.length;i++){
   var row=rows[i];rows[i]=null;
   if(row!=null)row.close();
  }
 }
}
