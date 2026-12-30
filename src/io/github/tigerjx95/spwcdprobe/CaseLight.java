package io.github.tigerjx95.spwcdprobe;

/** Specular pass of the transparent case only. No clock, delay or change
 * to the disc: reverse a hinge at any point and its strength is identical. */
final class CaseLight {
 static final float SWING=.35f;
 private CaseLight(){}
 static float hinge(float progress){
  if(!(progress>0 && progress<1))return 0;
  float t=Math.min(1,Math.min(progress,1-progress)/.12f);
  return SWING*t*t*(3-2*t);
 }
 static float viewer(boolean paper,boolean drag,boolean transferring,float lift){
  if(paper||transferring)return 0;
  if(lift>0&&lift<1)return hinge(lift);
  return drag&&(lift==0||lift==1)?1f:0f;
 }
}
