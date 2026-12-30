package io.github.tigerjx95.spwcdprobe;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;
import static java.lang.Math.*;

/**
 * Authoring tool for six fixed pigment maps. Only the resulting maps and
 * thumbnails go into the plugin. No seeded noise or drawing tools run in SPW.
 */
public final class BuildVinylPattern {
 private static final int N=1024;
 private static final double TAU=2*PI;
 private final double[] cells=new Random(142203).doubles(65536,-1,1).toArray();
 private double sample(int x,int y){return cells[((x&255)<<8)|(y&255)];}
 private static double curve(double f){return f*f*(3-2*f);}
 private static double clamp(double f){return min(1,max(0,f));}
 private static double smooth(double start,double end,double x){return curve(clamp((x-start)/(end-start)));}
 private static double sq(double x){return x*x;}
 private static double bell(double x){return exp(-x*x);}
 private double noise(double x,double y){
  int a=(int)floor(x),b=(int)floor(y);
  double u=curve(x-a),v=curve(y-b);
  return (1-v)*((1-u)*sample(a,b)+u*sample(a+1,b))
         +v*((1-u)*sample(a,b+1)+u*sample(a+1,b+1));
 }
 private double mist(double u,double v){
  double s=0;
  for(double a=.58;a>.009;a*=.55){
   s+=a*noise(u,v);
   double next=u*1.75-v*1.07;v=u*1.07+v*1.75;u=next;
  }
  return s;
 }
 // Cyclic interpolation. The same two cells meet at -pi and pi.
 private double strand(double angle,int count,int row){
  double a=(angle/TAU+.5)*count;
  int k=(int)floor(a);
  double f=curve(a-k);
  return (1-f)*sample(Math.floorMod(k,count),row)+f*sample(Math.floorMod(k+1,count),row);
 }
 // A. The fixed shape comes from an annular, uncolored density field.
 // The palette, spindle, album label and stationary grooves are separate.
 // This file is an authoring input. The player only loads the compiled map.
 private static final int FIELD_SIDE=560;
 private static double fieldTone(byte[] field,int x,int y,double scale){
  double u=(x+.5)*FIELD_SIDE/N-.5,v=(y+.5)*FIELD_SIDE/N-.5;
  int a=(int)floor(u),b=(int)floor(v);
  double fx=u-a,fy=v-b;
  a=max(0,min(FIELD_SIDE-2,a));b=max(0,min(FIELD_SIDE-2,b));
  int i=b*FIELD_SIDE+a;
  double upper=(field[i]&255)*(1-fx)+(field[i+1]&255)*fx;
  double lower=(field[i+FIELD_SIDE]&255)*(1-fx)+(field[i+FIELD_SIDE+1]&255)*fx;
  return ((1-fy)*upper+fy*lower)/scale;
 }
 // B. A cyclic set of radial profiles stores dye density only. Wide
 // blooms thin out at different rates, leaving a soft veil near the rim.
 // Sample centers extend from r=.365 to 1.0 in rows, with angle starting
 // at the right-hand edge and increasing clockwise. No label or light map.
 private static final int RAY_BINS=1536,RAY_ROWS=96;
 private static double rayProfile(byte[] field,double a,double r){
  double u=(a<0?a+TAU:a)*(RAY_BINS/TAU);
  int left=(int)floor(u)%RAY_BINS,right=(left+1)%RAY_BINS;
  double v=clamp((r-.365)/.635)*(RAY_ROWS-1);
  int row=min((int)v,RAY_ROWS-2),k=row*RAY_BINS;
  double f=u-floor(u),g=v-row;
  double inner=(1-f)*(field[k+left]&255)+f*(field[k+right]&255);
  k+=RAY_BINS;
  double outer=(1-f)*(field[k+left]&255)+f*(field[k+right]&255);
  return ((1-g)*inner+g*outer)/255.;
 }
 private double rays(byte[] field,double a,double r,double x,double y){
  // Gentle feathering within each plume. Keep the dense base continuous
  // and the finer strands aligned as the main bands reach the outer third.
  double t=rayProfile(field,a,r);
  double u=a+.0019*mist(11*x,11*y)+.0015*(r-.64);
  double silk=.022*strand(u,387,35)+.014*strand(u,769,95)+.007*strand(u,1047,90);
  double wisp=.011*mist(27*x,27*y)+.006*mist(61*x,61*y);
  return t+(.52+.48*bell((r-.68)/.26))*silk+wisp;
 }
 // These fixed fields come from three different annuli of the approved
 // material study. Store density only, omitting the original paper label,
 // cut edge, lettering and background. Interpolate across the angular seam.
 private static final int PRESS_BINS=2048,PRESS_ROWS=216;
 private static double pressing(byte[] field,double a,double r){
  double u=(a<0?a+TAU:a)*(PRESS_BINS/TAU);
  int left=((int)u)%PRESS_BINS,right=(left+1)%PRESS_BINS;
  double v=clamp((r-.365)/.635)*(PRESS_ROWS-1);
  int row=min((int)v,PRESS_ROWS-2),k=row*PRESS_BINS;
  double f=u-floor(u),g=v-row;
  double inner=(1-f)*(field[k+left]&255)+f*(field[k+right]&255);
  k+=PRESS_BINS;
  double outer=(1-f)*(field[k+left]&255)+f*(field[k+right]&255);
  return ((1-g)*inner+g*outer)/255.;
 }
 private void build(VinylPattern.Shape shape)throws Exception{
  var map=new byte[N*N];
  byte[] field=null;
  if(shape==VinylPattern.Shape.AMBER||shape==VinylPattern.Shape.CLOUD){
   // Keep the label-free folds and narrow curls at full resolution. Do
   // not resample through a smaller polar map or add procedural noise.
   String name=shape.name().toLowerCase(java.util.Locale.ROOT);
   field=Files.readAllBytes(Path.of("scripts/materials",name+"-density.raw"));
   if(field.length!=N*N)throw new java.io.IOException("Invalid "+name+" density field");
  }else if(shape==VinylPattern.Shape.RAYS){
   field=Files.readAllBytes(Path.of("scripts/materials/rays-density.raw"));
   if(field.length!=RAY_BINS*RAY_ROWS)throw new java.io.IOException("Invalid radial field length");
  }else if(shape==VinylPattern.Shape.MARBLE){
   field=Files.readAllBytes(Path.of("scripts/materials/marble-density.raw"));
   if(field.length!=FIELD_SIDE*FIELD_SIDE)throw new java.io.IOException("Invalid pigment field length");
  }else{
   String stem=shape.name().toLowerCase(java.util.Locale.ROOT);
   field=Files.readAllBytes(Path.of("scripts/materials",stem+"-density.raw"));
   if(field.length!=PRESS_BINS*PRESS_ROWS)throw new java.io.IOException("Invalid pressing field length");
  }
  for(int j=0,k=0;j<N;j++)for(int i=0;i<N;i++,k++){
   double x=(2*i+1.)/N-1,y=(2*j+1.)/N-1,r=hypot(x,y);
   if(r>=1||r<.032)continue;
   double a=atan2(y,x);
   double m=r<.365?.37:switch(shape){
    case MARBLE->fieldTone(field,i,j,207.);
    case RAYS->rays(field,a,r,x,y);
    case FIREWORKS,INK->pressing(field,a,r);
    case AMBER->(field[k]&255)/255.;
    case CLOUD->{
     // Denser dye near the label. The continuous falloff avoids an
     // artificial ring. Light threads and the outer swirls are preserved.
     double value=(field[k]&255)/255.;
     yield value-.073*(1-smooth(.44,.65,r))*(1-smooth(.27,.7,value));
    }
   };
   // Optical density only. No highlights, shading or cuts rotate with the pigment.
   double d=(1-r)*N;
   int tone=d<2?max(1,(int)ceil(d*7.5)):(int)round(16+239*clamp(m));
   map[k]=(byte)tone;
  }
  if(VinylPattern.polished(shape))enhance(map,shape);
  save(shape.resource,map);
 }
 // Local contrast at the existing texel coordinates. Always sample the
 // original field, never a neighbor that has already been processed.
 private static void enhance(byte[] out,VinylPattern.Shape shape){
  byte[] source=out.clone();
  int d=shape==VinylPattern.Shape.MARBLE?5:3;
  double amount=shape==VinylPattern.Shape.MARBLE?.78:shape==VinylPattern.Shape.RAYS?.43:.24;
  for(int i=0;i<out.length;i++){
   double x=(i%N+.5)*2/N-1,y=(i/N+.5)*2/N-1,r=sqrt(x*x+y*y);
   if(r<=.386||r>=.985)continue;
   int tone=source[i]&255;
   double around=((source[i+d]&255)+(source[i-d]&255)+(source[i+N*d]&255)+(source[i-N*d]&255))*.25;
   double delta=Math.clamp((tone-around)*amount,-11.,11.);
   out[i]=(byte)Math.clamp(round(tone+delta),16,255);
  }
 }
 // Independent stationary relief. Pairs of unlit and lit walls form each cut.
 // Short, quiet intervals separate tracks. A diffuse upper light and a
 // weaker, opposing band remain in place as the dye and label turn.
 private static double relief(double x,double y,double r){
  if(r<.374||r>=1)return 0;
  double axis=(.79*x+.613*y)/r;
  double glint=pow(abs(axis),11)*(.69-.53*y);
  double lowLight=smooth(-.08,1.06,y);
  double reflection=38*glint+19*max(0,-y)+5*bell((axis-.06)/.41);
  double shade=91*lowLight+6*sq(x);
  double light=reflection-shade;
  double scatter=1+.14*sin(r*173)+.13*cos(r*62);
  if(r>.390&&r<.979){
   double skip=1;
   for(double t:BREAKS)skip*=smooth(.003,.008,abs(r-t));
   double cut=phase(r);
   double wave=(.80*sin(cut)+.135*sin(2*cut-.44)+.043*cos(3*cut))*scatter;
   double grain=sin(r*148.3)+.56*sin(r*373.1)+.5*sin(r*67.4);
   light+=skip*(wave*(10+21*glint)+grain*(3.6+3*glint));
   for(double t:BREAKS){
    light+=(15+24*glint)*bell((r-t+.0025)/.0021)-(13+9*glint)*bell((r-t-.002)/.0022);
   }
  }
  light-=42*bell((r-.378)/.006)+22*bell((r-.402)/.0024);
  light+=35*bell((r-.386)/.0028)+23*bell((r-.407)/.0021);
  light+=31*bell((r-.975)/.0026)-35*bell((r-.981)/.0024);
  light+=(55-25*y)*bell((r-.99)/.0036)-45*bell((r-.997)/.0029);
  return light;
 }
 private static final double[] BREAKS={.462,.595,.723,.823,.915};
 private static double phase(double r){return TAU*(r*87+.165*sin(41*r)+.091*cos(93*r));}
 // Raking light resolves both walls of the existing cuts. Keep their phase,
 // gaps and broad lighting intact. The opposing, softer reflection is on
 // the same axis as the diffuse highlight. No added light on paper or rim.
 private static double cutDetail(double x,double y,double r){
  if(r<=.41||r>=.969)return 0;
  double axis=(.79*x+.613*y)/r;
  double lobe=smooth(.831,.995,abs(axis));
  if(lobe==0)return 0;
  double strength=(axis<0?1:.66)*lobe*smooth(.41,.485,r)*(1-smooth(.918,.969,r));
  for(double t:BREAKS)strength*=smooth(.0028,.008,abs(r-t));
  double a=phase(r);
  double cut=.82*sin(a)+.14*sin(2*a-.44)+.04*cos(3*a);
  return strength*cut*(.90+.12*sin(173*r)+.08*cos(62*r));
 }
 private void press()throws Exception{
  byte[] mask=new byte[N*N];
  byte[] soft=new byte[N*N],backlit=new byte[N*N];
  for(int j=0,k=0;j<N;j++)for(int i=0;i<N;i++,k++){
   double x=(2*i+1.)/N-1,y=(2*j+1.)/N-1;
   double r=hypot(x,y);
   long base=min(255,max(1,128+round(relief(x,y,r))));
   mask[k]=(byte)base;
   double cut=cutDetail(x,y,r);
   soft[k]=(byte)Math.clamp(base+round(90*cut),1,255);
   // Preserve the low broad reflection of amber gold and ocean blue.
   // Encode at the common soft opacity so only their cut detail gains
   // contrast, with no additional blend or image pass when spinning.
   double diffuse=(base-128)*VinylPattern.LIGHT_RELIEF/VinylPattern.SOFT_RELIEF;
   backlit[k]=(byte)Math.clamp(128+round(diffuse+56*cut),1,255);
  }
  save(VinylPattern.CLASSIC_SURFACE,mask);
  save(VinylPattern.SOFT_SURFACE,soft);
  save(VinylPattern.BACKLIT_SURFACE,backlit);
  // Bake the directional glint and the narrow rim into one fixed, shared
  // surface. No per-frame trigonometry or extra reflection pass in SPW.
  for(int i=0;i<mask.length;i++){
   double x=(i%N+.5)*2/N-1,y=(i/N+.5)*2/N-1,r=sqrt(x*x+y*y);
   if(r<.374||r>=1){mask[i]=(byte)VinylPattern.POLISHED_NEUTRAL;continue;}
   double axis=abs((.79*x+.613*y)/r);
   int t=mask[i]&255;
   double light=(t-128)*(t>128?.48:.52)+pow(axis,49)*(21-8*y)+3*pow(axis,5)
       +pow(axis,235)*(6-3*y)-25*bell((r-.977)/.004)+62*bell((r-.989)/.003);
   light+=52*cutDetail(x,y,r);
   long a=round(abs(light));
   long encoded=VinylPattern.POLISHED_NEUTRAL+(light>0?a:-a);
   if(encoded<0||encoded>255)throw new IllegalStateException("Polished relief out of range");
   mask[i]=(byte)encoded;
  }
  save(VinylPattern.POLISHED_SURFACE,mask);
 }
 // Average the small previews in linear mask space. Tint selection in the
 // dialog only needs these tiny images, never a full player texture.
 private static void save(String resource,byte[] map)throws Exception{
  String base="plugin"+resource;
  Files.write(Path.of(base+".dat"),map);
  int size=128;
  var small=new BufferedImage(size,size,BufferedImage.TYPE_BYTE_GRAY);
  for(int y=0;y<size;y++)for(int x=0;x<size;x++){
   int sum=0;
   for(int k=0;k<8;k++)for(int l=0;l<8;l++)sum+=map[(y*8+k)*N+x*8+l]&255;
   small.getRaster().setSample(x,y,0,(sum+32)/64);
  }
  ImageIO.write(small,"png",Path.of(base+".png").toFile());
 }
 public static void main(String[] args)throws Exception{
  var material=new BuildVinylPattern();
  material.press();
  if(args.length==1&&args[0].equals("--surface-only"))return;
  for(var shape:VinylPattern.Shape.values())material.build(shape);
 }
}
