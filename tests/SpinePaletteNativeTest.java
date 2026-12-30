package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import org.jetbrains.skia.Bitmap;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging;

/** Real CPU canvas, cover replacement without changing the playback title.
 * Compare colours on the tray and the projected exterior independently. */
public final class SpinePaletteNativeTest extends CasePackagingTest {
 private static final int N=520;
 private SpinePaletteNativeTest()throws Exception{super(N);}
 private static DiscImage cover(int argb){
  byte[] raw=new byte[76*85*4];
  for(int i=0;i<raw.length;i++)raw[i]=(byte)(argb>>>(8*(i%4)));
  return DiscImage.fromPixels(raw,76,85);
 }
 private Bitmap snap(){
  try(var image=surface.makeImageSnapshot()){return Bitmap.Companion.makeFromImage(image);}
 }
 private Bitmap inner(JewelCaseRenderer r,float t)throws Exception{
  surface.getCanvas().clear(background);paint(r,0,t);
  return snap();
 }
 private Bitmap outer(JewelCaseRenderer r,String title,boolean split)throws Exception{
  surface.getCanvas().clear(background);
  var pose=LATCHED.rotate(0,Math.PI*.5);
  if(!split)r.drawOrbit(scope,cover,2*side,side,1,pose,box,side*.5f,title,false);
  else{
   var album=new JewelCaseBooklet.Album(title,"",0,List.of(),true,null,null,null);
   r.drawSpread(scope,cover,disc,layer,layout,1,0,JewelCaseHinge.assemble(pose,0,0),box,
       area,null,true,0,DiscSettings.Style.CD,DiscSettings.VinylColor.RED,DiscSettings.ReelColor.SILVER,
       album,item,-1,false,false,false,0,11,null);
  }
  return snap();
 }
 private static byte[] bytes(Bitmap b){return b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0);}
 private static int intensity(int c){return ((c>>16&255)*3+(c>>8&255)*6+(c&255))/10;}
 private static void checkHue(int rgb,boolean dark){
  int red=rgb>>16&255,blue=rgb&255;
  check(dark?blue>red+60:red>blue+60,"wrong stock "+Integer.toHexString(rgb));
 }
 private static void checkInside(Bitmap b,boolean dark,float t){
  int x=Math.round(N*(JewelCaseRenderer.hinge(t)+JewelCaseRenderer.SPINE_CENTER));
  checkHue(b.getColor(x,140),dark);
  int shade=intensity(b.getColor(x,140)),best=0;
  for(int y=205;y<315;y++)for(int dx=-6;dx<=6;dx++){
   int d=intensity(b.getColor(x+dx,y))-shade;
   best=Math.max(best,dark?d:-d);
  }
  check(best>85,"tray ink "+best+" at "+t);
 }
 private void checkExterior(JewelCaseRenderer r,boolean dark,boolean split,String title)throws Exception{
  try(var b=outer(r,"",split);var p=outer(r,title,split)){
   checkHue(b.getColor(N,N/2),dark);
   int min=100,max=-100,count=0;
   for(int y=N/2-142;y<N/2+142;y++)for(int x=N-15;x<N+15;x++){
    int d=intensity(p.getColor(x,y))-intensity(b.getColor(x,y));
    if((dark?d:-d)>55){min=Math.min(min,x-N);max=Math.max(max,x-N);count++;}
   }
   check(count>15,"title ink "+title+" "+count);
   check(Math.abs((min+max+1)*.5)<=1.6,"shifted print "+title+" "+min+".."+max);
  }
 }
 private void checkPackage(Packaging kind,boolean direct,DiscImage blue,DiscImage gold)throws Exception{
  try(var stock=new JewelCaseMaterial(kind,direct);var r=new JewelCaseRenderer(stock,true,direct)){
   r.prepareTray(side,Runnable::run);r.prepareTray(side,Runnable::run);
   byte[] initial;
   try(var baseline=new JewelCaseRenderer(stock,true,direct)){
    prepare(baseline);
    try(var b=inner(baseline,1)){initial=bytes(b);}
   }
   check(r.needsOpening(),"fresh renderer");
   r.setSpineCover(blue);
   r.prepareOpening(side,box,album,item,-1,0,11,Runnable::run);
   for(float t:new float[]{.67f,1,.67f})try(var b=inner(r,t)){checkInside(b,true,t);}
   check("READY".equals(r.openingStatus()),"first page "+r.openingStatus());
   if(direct)check(value(r,"swingSpine")!=null&&(r.swingPath()&CasePhaseTrace.SPINE_PRINT)!=0,"lost prepared ink");
   for(var cover:List.of(blue,gold,blue)){
    boolean dark=cover==blue;
    r.setSpineCover(cover);
    for(float t:new float[]{1,.67f})try(var b=inner(r,t)){
     checkInside(b,dark,t);
     if(t==1){
      byte[] pixels=bytes(b);
      for(int i=0;i<pixels.length;i++)if(pixels[i]!=initial[i]){
       int x=i/4%b.getWidth()-N;
       if(x<4||x>36)throw new AssertionError("colour escaped the binding at "+x);
      }
     }
    }
    for(boolean split:new boolean[]{false,true}){
     checkExterior(r,dark,split,"编号89757");
     checkExterior(r,dark,split,"Sea / 2026");
    }
   }
   paint(r,5,.30f);
   check(value(r,"transfer")!=null,"pickup not prepared");
   r.setSpineCover(gold);
   check(value(r,"transfer")==null,"old tray retained");
   r.setSpineCover(null);
   try(var b=inner(r,1)){check(Arrays.equals(initial,bytes(b)),"fallback changed the original stock");}
  }
  // A prepared dark-cover title can arrive after a bright new cover.
  var jobs=new ArrayList<Runnable>();
  try(var stock=new JewelCaseMaterial(kind,direct);var r=new JewelCaseRenderer(stock,true,direct)){
   r.setSpineCover(blue);
   r.prepareOpening(side,box,album,item,-1,0,11,jobs::add);
   r.setSpineCover(gold);
   jobs.getFirst().run();
   try(var b=inner(r,.67f)){checkInside(b,false,.67f);}
   check("READY".equals(r.openingStatus())&&value(r,"swingSpine")==null,"late ink replaced live palette");
  }
  System.out.println("PASS "+kind+" D3D materials="+direct+" paper, projected ink, split, reversal, replacement, late page, stock");
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var f=new SpinePaletteNativeTest();var blue=cover(0xff13459e);var gold=cover(0xfffcd455);var clear=cover(0)){
   try(var clone=blue.shareCover()){
    check(clone.spinePalette()==blue.spinePalette()&&clear.spinePalette()==SpinePalette.STOCK,"immutable sample");
   }
   check(blue.solidColor(DiscSettings.VinylColor.RED,false,123)==DiscSettings.VinylColor.RED,"premature vinyl selection");
   check(blue.coverTint()==VinylPattern.inspect(76,85,(x,y)->0xff13459e),"vinyl colour changed");
   for(var kind:Packaging.values())for(boolean direct:new boolean[]{false,true})f.checkPackage(kind,direct,blue,gold);
  }
 }
}
