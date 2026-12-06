package io.github.tigerjx95.spwcdprobe;

/** Writes the projection of a rotated flat plane into a zeroed Compose matrix. */
final class PlanarPerspective {
 private PlanarPerspective(){}
 static void write(float[] matrix,double pitch,double yaw,float inverseDistance){
  float sx=(float)Math.sin(pitch),cx=(float)Math.cos(pitch);
  float sy=(float)Math.sin(yaw),cy=(float)Math.cos(yaw);
  matrix[0]=cy;
  matrix[1]=sx*sy;
  matrix[5]=cx;
  matrix[3]=cx*sy*inverseDistance;
  matrix[7]=-sx*inverseDistance;
  matrix[10]=matrix[15]=1f;
 }
}
