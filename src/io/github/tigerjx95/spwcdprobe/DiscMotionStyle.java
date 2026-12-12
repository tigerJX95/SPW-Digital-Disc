package io.github.tigerjx95.spwcdprobe;

/** Local, reversible disc effects for sleeve transitions. */
enum DiscMotionStyle {
 CLASSIC,
 ROLLING,
 JEWEL_CASE;

 float roll(float progress,int amount){
  if(this!=ROLLING||amount<=0||progress>=1)return 0f;
  // Spend the throw angle while moving, arriving at the artwork's upright angle.
  return -360f*DiscExposure.fraction(amount)*(1f-progress);
 }

}
