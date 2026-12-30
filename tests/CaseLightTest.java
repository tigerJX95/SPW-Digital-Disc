package io.github.tigerjx95.spwcdprobe;

/** No player or desktop runtime required. */
public final class CaseLightTest {
 private static void require(boolean ok,String note){if(!ok)throw new AssertionError(note);}
 public static void main(String...args){
  float last=0;
  for(int i=0;i<=1000;i++){
   float p=i/1000f,a=CaseLight.hinge(p);
   require(a>=0&&a<=.350001f&&Math.abs(a-last)<.0045f,"swing envelope");
   require(Math.abs(a-CaseLight.hinge(1-p))<.000001f,"reverse");
   require(CaseLight.viewer(false,false,false,p)==a,"idle or automatic");
   require(CaseLight.viewer(false,true,false,p)==(i==0||i==1000?1:a),"full light only on a free drag");
   require(CaseLight.viewer(true,true,false,p)==0&&CaseLight.viewer(false,true,true,p)==0,"paper and pickup");
   if(i>0&&i<1000)require(a>0,"turn must retain a reflection");
   last=a;
  }
  require(CaseLight.hinge(0)==0&&CaseLight.hinge(1)==0&&CaseLight.hinge(.5f)==.35f,"endpoints and peak");
  System.out.println("PASS 1001 lid positions, reverse, rest, drag and pickup light policy");
 }
}
