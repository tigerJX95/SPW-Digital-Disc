package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.*;

public final class OuterSpineLayoutTest {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 public static void main(String[] args){
  float joint=1-JewelCaseHinge.LID_SHARE,folded=joint-JewelCaseHinge.LID_SHARE;
  float[] centers=new float[1001];
  for(int i=0;i<=1000;i++){
   float offset=orbitSpineOffset(i/1000f);
   float l=ORBIT_SPINE_PAPER_LEFT+offset,r=ORBIT_SPINE_PAPER_RIGHT+offset;
   centers[i]=(l+r)*.5f;
   check(l>=.035f&&r<=joint-.01f,"label crosses lip or hinge");
   check(Math.abs((r-l)-.56f)<1e-6f,"printed width changed");
   if(i>0)check(centers[i]<=centers[i-1]+1e-6f&&centers[i-1]-centers[i]<.0003f,"position jump");
  }
  check(Math.abs(centers[0]-.5f)<1e-6f,"closed centre");
  check(orbitSpineOffset(1)==0&&ORBIT_SPINE_PAPER_RIGHT<=folded+1e-6f,"open lid covers ink");
  for(int i=1000;i>=0;i--){
   float center=orbitSpineOffset(i/1000f)+(ORBIT_SPINE_PAPER_LEFT+ORBIT_SPINE_PAPER_RIGHT)*.5f;
   check(Math.abs(centers[i]-center)<1e-6f,"different return path");
  }
  System.out.println("PASS 1001 hinge positions, centered closure, continuous reversal, constant width and open clearance");
 }
}
