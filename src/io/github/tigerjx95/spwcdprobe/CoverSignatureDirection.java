package io.github.tigerjx95.spwcdprobe;

import java.io.IOException;
import java.util.function.BooleanSupplier;

/** Projects the visible ink onto a stable reveal axis in texture coordinates. */
record CoverSignatureDirection(float x,float y,float first,float last) {
 private static final double MIN_AXIS_CONFIDENCE=.25;
 private static final double SNAP_DEGREES=22.5;
 private static final double AXIAL_ASPECT=1.6;
 private static final double LINE_CONFIDENCE=.95;
 private static final double TOP_START_DEGREES=50;
 private static final float FEATHER_FRACTION=.20f;
 private static final int MIN_ALPHA=32;

 static CoverSignatureDirection detect(byte[] premul,int width,int height,BooleanSupplier cancelled)throws IOException{
  double mass=0,sumX=0,sumY=0,sumXX=0,sumYY=0,sumXY=0;
  int left=width,right=-1,top=height,bottom=-1;
  int index=3;
  for(int y=0;y<height;y++){
   DiscArtwork.checkCancelled(cancelled);
   for(int x=0;x<width;x++,index+=4){
    int alpha=premul[index]&255;
    if(alpha<MIN_ALPHA)continue;
    left=Math.min(left,x);right=Math.max(right,x);
    top=Math.min(top,y);bottom=Math.max(bottom,y);
    mass+=alpha;
    sumX+=alpha*x;
    sumY+=alpha*y;
    sumXX+=(double)alpha*x*x;
    sumYY+=(double)alpha*y*y;
    sumXY+=(double)alpha*x*y;
   }
  }
  if(mass==0)return null;
  double meanX=sumX/mass,meanY=sumY/mass;
  double xx=sumXX/mass-meanX*meanX,yy=sumYY/mass-meanY*meanY,xy=sumXY/mass-meanX*meanY;
  double spread=xx+yy,difference=Math.hypot(xx-yy,2*xy);
  if(spread<=0)return null;

  // atan2 gives a left-to-right axis. Steep signatures start at the top;
  // the 50-degree cutoff puts near-45-degree axes on the same side.
  double angle=.5*Math.atan2(2*xy,xx-yy);
  double degrees=Math.abs(Math.toDegrees(angle));
  float dx,dy;
  double aspect=(double)(right-left+1)/(bottom-top+1);
  // A wide or tall signature can still contain strong slanted strokes.
  // Use the full ink's proportions to anchor those layouts to a screen axis.
  double confidence=difference/spread;
  if(aspect>=AXIAL_ASPECT&&confidence<LINE_CONFIDENCE){dx=1;dy=0;}
  else if(aspect<=1/AXIAL_ASPECT&&confidence<LINE_CONFIDENCE){dx=0;dy=1;}
  else if(confidence<MIN_AXIS_CONFIDENCE)return null;
  else if(degrees<=SNAP_DEGREES){dx=1;dy=0;}
  else if(degrees>=90-SNAP_DEGREES){dx=0;dy=1;}
  else{
   float sign=degrees>TOP_START_DEGREES&&angle<0?-1:1;
   dx=(float)Math.cos(angle)*sign;
   dy=(float)Math.sin(angle)*sign;
  }

  if(dy==0)return new CoverSignatureDirection(1,0,left-3.5f,right+4.5f);
  if(dx==0)return new CoverSignatureDirection(0,1,top-3.5f,bottom+4.5f);
  float first=Float.POSITIVE_INFINITY,last=Float.NEGATIVE_INFINITY;
  index=3;
  for(int y=0;y<height;y++){
   DiscArtwork.checkCancelled(cancelled);
   for(int x=0;x<width;x++,index+=4){
    if((premul[index]&255)<MIN_ALPHA)continue;
    float offset=dx*(x+.5f)+dy*(y+.5f);
    first=Math.min(first,offset);
    last=Math.max(last,offset);
   }
  }
  // Include the contrast outline and antialiased stroke edges.
  return new CoverSignatureDirection(dx,dy,first-4,last+4);
 }

 float feather(){return (last-first)*FEATHER_FRACTION;}

 float opaqueUntil(float progress){
  return first-feather()+((last-first)+feather())*progress;
 }
}
