package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.VinylPattern.*;
import static java.lang.Math.*;
import java.util.Locale;

/** Measure signed light on the stored plates, independent of the rotating ink. */
public final class VinylGrooveTest {
 private static final int N=DiscSurfaceRaster.SIZE;
 private static final double[] TRACKS={.462,.595,.723,.823,.915};
 private static void require(boolean ok,String why){
  if(!ok)throw new AssertionError(why);
 }
 // The original RC25 polished finish is derived from the unchanged classic plate.
 private static double bell(double v){return exp(-v*v);}
 private static double original(int value,double dot,double y,double r){
  if(r<.374||r>=1)return 0;
  double light=value*(value>0?.48:.52)+pow(dot,49)*(21-8*y)+3*pow(dot,5)
      +pow(dot,235)*(6-3*y)-25*bell((r-.977)/.004)+62*bell((r-.989)/.003);
  return copySign(round(abs(light)),light);
 }
 private static void check(String path,byte[] classic)throws Exception{
  byte[] plate=DiscSurfaceRaster.readMask(path);
  boolean polished=path.equals(POLISHED_SURFACE),special=path.equals(BACKLIT_SURFACE);
  int neutral=polished?POLISHED_NEUTRAL:128;
  double scale=polished?1:SOFT_RELIEF;
  int[] count=new int[2];
  double[] dc=new double[2],power=new double[2],correlation=new double[2];
  for(int i=0;i<N*N;i++){
   double x=(i%N+.5)*2/N-1,y=(i/N+.5)*2/N-1,r=sqrt(x*x+y*y);
   double axis=(.79*x+.613*y)/r;
   int v=(classic[i]&255)-128;
   double expected=polished?original(v,abs(axis),y,r):v*(special?LIGHT_RELIEF:SOFT_RELIEF);
   double delta=((plate[i]&255)-neutral)*scale-expected;
   boolean gap=false;
   for(double track:TRACKS)gap|=abs(r-track)<.00275;
   if(gap||r<=.41||r>=.969||abs(axis)<.83){
    if(abs(delta)>.251)throw new AssertionError(path+" changed outside cuts at "+i+" light="+delta);
   }else if(r>.49&&r<.91&&abs(axis)>.974){
    int sector=axis<0?0:1;
    dc[sector]+=delta;
    power[sector]+=delta*delta;
    double theta=2*PI*(r*87+.165*sin(41*r)+.091*cos(93*r));
    correlation[sector]+=delta*sin(theta);
    count[sector]++;
   }
  }
  for(int k=0;k<2;k++){
   dc[k]/=count[k];
   power[k]=sqrt(power[k]/count[k]);
   correlation[k]/=count[k]*power[k]/sqrt(2);
   require(count[k]>10000&&abs(dc[k])<1.0&&correlation[k]>.89,path+" changed light bias or groove phase "+k);
  }
  double ratio=power[1]/power[0];
  require(power[0]>10&&power[1]>6&&ratio>.54&&ratio<.80,path+" expected two unequal highlights");
  System.out.printf(Locale.ROOT,"PASS %s added cut RMS %.2f / %.2f, mean %+.3f / %+.3f, original label, track gaps, rim and side lighting%n",
      path,power[0],power[1],dc[0],dc[1]);
 }
 private static void halfSize(String resource)throws Exception{
  byte[] full=DiscSurfaceRaster.readMask(resource);
  byte[] half=new byte[VinylPreview.SIZE*VinylPreview.SIZE];
  for(int rows:new int[]{2,16}){
   java.util.Arrays.fill(half,(byte)77);
   VinylPreview.readHalf(resource,new byte[N*rows],half);
   for(int y=0,k=0;y<N;y+=2)for(int x=0;x<N;x+=2,k++){
    int i=y*N+x;
    int sum=(full[i]&255)+(full[i+1]&255)+(full[i+N]&255)+(full[i+N+1]&255);
    if((half[k]&255)!=(sum+2)/4)throw new AssertionError("downsample "+resource+" at "+x+","+y);
   }
  }
 }
 public static void main(String... args)throws Exception{
  for(String name:new String[]{CLASSIC_SURFACE,POLISHED_SURFACE,SOFT_SURFACE,BACKLIT_SURFACE})halfSize(name);
  for(var shape:Shape.values())halfSize(shape.resource);
  try{
   DiscSurfaceRaster.readMask("/cd-material/absent",new byte[DiscSurfaceRaster.BAND_BYTES],n->{throw new AssertionError();});
   throw new AssertionError("missing material");
  }catch(java.io.IOException expected){}
  System.out.println("PASS 10 plates downsampled pixel-for-pixel with 2 and 16 row bands, missing material rejected");
  var classic=DiscSurfaceRaster.readMask(CLASSIC_SURFACE);
  for(String s:new String[]{POLISHED_SURFACE,SOFT_SURFACE,BACKLIT_SURFACE})check(s,classic);
  for(var shape:Shape.values()){
   var key=new Key(shape,0xeb3489);
   var target=softRelief(shape)?SOFT_SURFACE:POLISHED_SURFACE;
   require(surface(polished(shape),key.lightRelief()).equals(target),"wrong plate "+shape);
  }
  require(DiscSettings.PATTERN_TRANSPARENCY==18,"pattern transparency");
 }
}
