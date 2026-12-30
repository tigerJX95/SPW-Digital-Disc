package io.github.tigerjx95.spwcdprobe;

import java.util.ArrayList;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** Gate the scope of the two experiments without initializing the graphics runtime. */
public final class ClosedCoverPolicyTest {
 public static void main(String...args){
  int enabled=0;
  for(int mask=0;mask<64;mask++){
   boolean ok=ClosedCoverPass.eligible((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,
       (mask&8)!=0,(mask&16)!=0?.0001f:0f,(mask&32)!=0?Float.MIN_VALUE:0f);
   check(ok==(mask==9),"viewer or positive hinge pose leaked "+mask);
   if(ok)enabled++;
  }
  check(enabled==1,"closed main only");
  var out=new ArrayList<String>();
  var p=new ClosedCoverPass(out::add);
  for(var box:DiscSettings.Packaging.values()){
   p.reset(1,box);
   for(String api:new String[]{"NO_WINDOW","NO_LAYER","NOT_EDT","UNKNOWN","SOFTWARE","DIRECT3D","ANGLE","HIDDEN","UNAVAILABLE"}){
    p.select(api);
    check(p.policy()==ClosedCoverPass.Policy.CONTROL&&!p.active(),"backend "+api);
    p.owner(true,p);p.release(1);p.nativeDrawn();
   }
   check(out.isEmpty(),"non GL trace");
   p.select("OPENGL");
   check(p.policy()==ClosedCoverPass.BUILD&&p.policy()!=ClosedCoverPass.Policy.CONTROL,"missing trial");
   p.owner(true,p);p.owner(true,p);p.nativeSkipped();p.nativeSkipped();
   p.hinge(false,0);p.hinge(false,0);p.hinge(true,2);p.hinge(true,2);
   p.release(2);p.nativeDrawn();p.nativeDrawn();
   var expected=new String[]{"TAKE","NATIVE_SKIPPED","HINGE_OPEN","HINGE_RETURN","RELEASE","NATIVE_DRAWN"};
   check(out.size()==expected.length,"unexpected edges "+out);
   for(int n=0;n<out.size();n++)check(out.get(n).contains("event="+expected[n]+" ")&&out.get(n).contains("box="+box),"bad edge");
   out.clear();p.reset(2,box);p.nativeDrawn();
   check(!p.active()&&out.isEmpty(),"new page must not inherit old backend or return");
  }
  System.out.println("PASS "+ClosedCoverPass.BUILD+" 64 routing combinations, both packages, 9 excluded backend states and handoff edge ordering");
 }
}
