package io.github.tigerjx95.spwcdprobe;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl;

/** Actual independently measured Canvas bounds. The native cover size is not an input. */
record SelfDrawLayout(float left,float top,float side,float width,float height,boolean secondary) {
 private static final float PLAYBACK_SPACE_DP=100;
 static SelfDrawLayout fit(float viewportWidth,float viewportHeight,float density,boolean secondary){
  return fit(viewportWidth,viewportHeight,density,secondary,DiscExposure.DEFAULT);
 }
 static SelfDrawLayout fit(float viewportWidth,float viewportHeight,float density,boolean secondary,int amount){
  return fit(viewportWidth,viewportHeight,density,secondary,amount,32);
 }
 static SelfDrawLayout fitJewelCase(float viewportWidth,float viewportHeight,float density){
  return fit(viewportWidth,viewportHeight,density,true,100,jewelCaseTopDp());
 }
 private static float jewelCaseTopDp(){return OrbitControl.HEIGHT+OrbitControl.BOX_GAP+OrbitControl.TOP_INSET;}
 // bottom limits orbit input and framing. Painting continues to the host's
 // lower edge, beneath the buttons and the translucent playback controls.
 record OrbitArea(float top,float bottom,float controlsTop,float paintBottom){
  float height(){return bottom-top;}
  float centerY(){return (top+bottom)*.5f;}
  float verticalRadius(){return height()*.49f;}
 }
 static OrbitArea orbitArea(float viewportHeight,float density){
  float controlsTop=viewportHeight-(PLAYBACK_SPACE_DP+OrbitControl.HEIGHT)*density;
  // Leave room for the playback controls and separate the orbit gestures
  // from the tool row. The viewer can use the space vacated at the top.
  return new OrbitArea(22*density,controlsTop-8*density,controlsTop,viewportHeight);
 }
 private static SelfDrawLayout fit(float viewportWidth,float viewportHeight,float density,boolean secondary,int amount,float topPaddingDp){
  float padding=24*density,bottom=PLAYBACK_SPACE_DP*density,topPadding=topPaddingDp*density;
  float paneWidth=secondary?viewportWidth:viewportWidth*.5f;
  float usableHeight=Math.max(0,viewportHeight-bottom-topPadding);
  float wanted=viewportHeight*(secondary?.66f:.45f);
  float factor=DiscExposure.widthFactor(amount);
  float side=Math.max(0,Math.min(wanted,Math.min(usableHeight,(paneWidth-2*padding)/factor)));
  float width=side*factor;
  float centerX=secondary?viewportWidth*.5f:viewportWidth*.25f;
  float top=topPadding+(usableHeight-side)*.5f;
  float gap=4*density;
  float reflection=secondary?Math.max(0,Math.min(64*density,Math.min(side*.12f,viewportHeight-bottom-top-side-gap))):0;
  return new SelfDrawLayout(centerX-width*.5f,top,side,width,side+(reflection>0?gap+reflection:0),secondary);
 }
 boolean usable(float density){return side>=120*density;}
}
