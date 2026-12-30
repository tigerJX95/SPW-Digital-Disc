package io.github.tigerjx95.spwcdprobe;

/** Magnification relative to fit. Offsets and mouse positions are fractions of
 * the reading area, so resizing the window preserves the part being read. */
record BookletViewport(float zoom,float x,float y) {
 static final float MAX=8;
 static final BookletViewport FIT=new BookletViewport(1,0,0);
 boolean enlarged(){return zoom>1;}

 BookletViewport wheel(int w,int h,float u,float v,float delta){
  if(!Float.isFinite(delta)||delta==0)return this;
  // Three wheel detents double the scale. Preserve fractional trackpad input.
  float next=zoom*(float)Math.pow(2,Math.clamp(-delta/3f,-3f,3f));
  return at(w,h,u,v,Math.clamp(next,1f,MAX));
 }
 BookletViewport toggle(int w,int h,float u,float v){
  return enlarged()?FIT:at(w,h,u,v,2);
 }
 private BookletViewport at(int w,int h,float u,float v,float next){
  if(next==zoom||!Float.isFinite(u)||!Float.isFinite(v))return this;
  if(next<=1.000001f)return FIT;
  float ratio=next/zoom;
  return bounded(w,h,next,x*ratio+(.5f-u)*(ratio-1),y*ratio+(.5f-v)*(ratio-1));
 }
 BookletViewport drag(int w,int h,float dx,float dy){
  if(!enlarged()||!Float.isFinite(dx)||!Float.isFinite(dy))return this;
  return bounded(w,h,zoom,x+dx,y+dy);
 }
 private BookletViewport bounded(int w,int h,float z,float left,float top){
  float scale=JewelCaseRenderer.scanScale(w,h,1)*z;
  float limitX=Math.max(0,(w*scale/JewelCaseRenderer.SCAN_WIDTH-1)*.5f);
  float limitY=Math.max(0,(h*scale/JewelCaseRenderer.scanRoom(1)-1)*.5f);
  float dx=Math.clamp(left,-limitX,limitX),dy=Math.clamp(top,-limitY,limitY);
  return z==zoom&&dx==x&&dy==y?this:new BookletViewport(z,dx,dy);
 }
}
