package io.github.tigerjx95.spwcdprobe;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/** A dialog-local pair of RGB frames. No player cache, native surfaces or host reads during drag. */
final class VinylPreview implements AutoCloseable {
 static final int SIZE=DiscSurfaceRaster.SIZE/2;
 private final VinylPattern.Shape shape;
 private final int transparency;
 private final short[] variableRelief;
 private final int[] lights;
 private boolean lightRelief;
 private final byte[] tones=new byte[SIZE*SIZE];
 private final BufferedImage fixed=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_ARGB_PRE);
 private BufferedImage front=frame(),back=frame();
 private static BufferedImage frame(){return new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_ARGB_PRE);}
 private static int[] pixels(BufferedImage image){return ((DataBufferInt)image.getRaster().getDataBuffer()).getData();}
 private final ExecutorService worker=Executors.newSingleThreadExecutor(task->{
  var t=new Thread(task,"SPW Digital Disc color preview");
  t.setDaemon(true);return t;
 });

 // Load immutable masks off the EDT, once per picker.
 VinylPreview(BufferedImage cover,VinylPattern.Shape shape,int transparency)throws IOException{
  this(cover,shape,transparency,null,CoverWhiteBorders.Mode.OFF);
 }
 VinylPreview(BufferedImage cover,VinylPattern.Shape shape,int transparency,
        VinylLabelFraming framing,CoverWhiteBorders.Mode trim)throws IOException{
  this.shape=shape;
  this.transparency=transparency;
  variableRelief=VinylPattern.softRelief(shape)?new short[SIZE*SIZE]:null;
  boolean polished=VinylPattern.polished(shape);
  // Reuse the not-yet-published dye buffer for the two lighting passes.
  byte[] band=new byte[DiscSurfaceRaster.BAND_BYTES];
  readHalf(shape==null?VinylPattern.CLASSIC_SURFACE:VinylPattern.surface(polished,false),band,tones);
  lights=VinylPattern.reflections(polished);
  for(int i=0;i<lights.length;i++){
   int a=lights[i]>>>24;
   if(variableRelief!=null)a=Math.round(a*VinylPattern.SOFT_RELIEF);
   lights[i]=premul(lights[i],a);
  }
  int[] out=pixels(fixed);
  for(int k=0;k<tones.length;k++){
   int v=tones[k]&255;
   if(variableRelief!=null)variableRelief[k]=(short)v;
   out[k]=lights[v];
  }
  // Use the same crop and pan geometry as the album label. The sampler sees the full cover.
  int w=cover.getWidth(),h=cover.getHeight();
  var bounds=framing==null?CoverWhiteBorders.find(w,h,cover::getRGB,trim):framing.crop().pixels(w,h);
  float aspect=framing==null&&bounds.trimmedFrom(w,h)?bounds.displayAspect():(float)bounds.width()/bounds.height();
  var g=fixed.createGraphics();
  try{
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
   int d=SIZE*3/8,offset=(SIZE-d)/2;
   var box=(framing==null?VinylLabelFraming.DEFAULT:framing).place(aspect,d);
   int x=SIZE/2+Math.round(box.x()),y=SIZE/2+Math.round(box.y());
   int right=SIZE/2+Math.round(box.x()+box.width()),bottom=SIZE/2+Math.round(box.y()+box.height());
   g.setColor(new Color(0x66301a12,true));g.fillOval(offset-2,offset-2,d+4,d+4);
   g.setClip(new Ellipse2D.Float(offset,offset,d,d));
   g.drawImage(cover,x,y,right,bottom,bounds.x(),bounds.y(),bounds.x()+bounds.width(),bounds.y()+bounds.height(),null);
   g.setColor(new Color(0xebe5df));g.fillOval(SIZE/2-10,SIZE/2-10,20,20);
   g.setColor(VinylPicker.BACK);g.fillOval(SIZE/2-7,SIZE/2-7,14,14);
  }finally{g.dispose();}
  if(variableRelief!=null){
   readHalf(VinylPattern.BACKLIT_SURFACE,band,tones);
   int guard=SIZE*3/8+5;
   for(int k=0;k<tones.length;k++){
    int v=variableRelief[k];
    // Antialiasing can reach past the nominal label radius. Never overwrite
    // a pixel the paper edge has already blended with the normal lighting.
    boolean exposed=distanceSquared(k)>guard*guard && out[k]==lights[v];
    variableRelief[k]=exposed?(short)(v|tones[k]<<8):0;
   }
  }
  if(shape!=null)readHalf(shape.resource,band,tones);
  for(int k=0;k<tones.length;k++){
   if(distanceSquared(k)>=SIZE*SIZE)tones[k]=0;
   else if(shape==null)tones[k]=(byte)255;
  }
 }
 private static int distanceSquared(int k){
  int x=2*(k%SIZE)+1-SIZE,y=2*(k/SIZE)+1-SIZE;
  return x*x+y*y;
 }
 // Each band contains whole row pairs. Round the sum once, as for a full plate.
 static void readHalf(String resource,byte[] band,byte[] result)throws IOException{
  int stride=DiscSurfaceRaster.SIZE;
  if(band.length%(2*stride)!=0||result.length!=SIZE*SIZE)throw new IllegalArgumentException("Invalid preview buffer");
  DiscSurfaceRaster.readMask(resource,band,offset->{
   int k=offset/4;
   for(int row=0;row<band.length;row+=2*stride){
    for(int i=row,j=row+stride;i<row+stride;i+=2,j+=2){
     result[k++]=(byte)(((band[i]&255)+(band[i+1]&255)+(band[j]&255)+(band[j+1]&255)+2)/4);
    }
   }
  });
 }
 private static int premul(int rgb,int a){
  return a<<24|((rgb>>16&255)*a+127)/255<<16|((rgb>>8&255)*a+127)/255<<8|((rgb&255)*a+127)/255;
 }
 private void render(int rgb,BufferedImage target){
  int[] table;
  if(shape==null){table=new int[256];table[255]=0xff000000|rgb;}
  else{
   var key=new VinylPattern.Key(shape,rgb);
   table=VinylPattern.palette(key);
   int strength=VinylPattern.strength(key.amberGold(),transparency);
   // Only change the outer lighting for the two calibrated artwork colors.
   // The fixed label, cropping, and open spindle are never recolored.
   if(variableRelief!=null&&key.lightRelief()!=lightRelief){
    lightRelief=key.lightRelief();
    int shift=lightRelief?8:0;
    int[] layer=pixels(fixed);
    for(int i=0;i<layer.length;i++)if(variableRelief[i]!=0)layer[i]=lights[(variableRelief[i]>>>shift)&255];
   }
   for(int i=1;i<table.length;i++)table[i]=premul(table[i],((table[i]>>>24)*strength+127)/255);
  }
  int[] out=pixels(target);
  for(int i=0;i<out.length;i++)out[i]=table[tones[i]&255];
  var g=target.createGraphics();
  try{
   int d=SIZE*3/8,offset=(SIZE-d)/2;
   g.setColor(new Color(rgb));g.fillOval(offset,offset,d,d);
   g.drawImage(fixed,0,0,null);
  }finally{g.dispose();}
 }

 // All fields below belong to the EDT. While the worker owns back, the EDT
 // can only paint front. Drag events replace one pending RGB instead of queuing jobs.
 private boolean closed,busy;
 private int wanted=-1,displayed=-1;
 private Consumer<BufferedImage> sink;
 void request(int rgb,Consumer<BufferedImage> next){
  if(closed)return;
  wanted=rgb;sink=next;
  if(!busy&&displayed!=wanted)dispatch();
 }
 private void dispatch(){
  int rgb=wanted;
  var target=back;
  busy=true;
  worker.execute(()->{
   try{
    render(rgb,target);
    SwingUtilities.invokeLater(()->publish(rgb,target));
   }catch(RuntimeException|LinkageError failed){
    SwingUtilities.invokeLater(()->{if(!closed){busy=false;sink.accept(null);}});
   }
  });
 }
 private void publish(int rgb,BufferedImage target){
  if(closed)return;
  busy=false;
  if(rgb==wanted){
   back=front;front=target;displayed=rgb;sink.accept(front);
  }else if(displayed!=wanted)dispatch();
 }
 @Override public void close(){
  closed=true;sink=null;worker.shutdownNow();
 }
}
