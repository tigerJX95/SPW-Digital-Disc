package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import io.github.tigerjx95.spwcdprobe.SheetStateBinding.ArtworkStage;
import androidx.compose.ui.platform.WindowInfo;
import java.util.ArrayList;

public final class PrimaryWindowPolicyTest {
 public static void main(String...args){
  int tested=0;
  for(boolean lyrics:new boolean[]{false,true})for(var stage:ArtworkStage.values())
   for(String api:new String[]{null,"OPENGL","HIDDEN","DIRECT3D","ANGLE","METAL","NO_WINDOW","NO_LAYER","UNKNOWN","NOT_EDT","SOFTWARE_FAST"}){
    boolean expected=lyrics&&stage==ArtworkStage.SETTLED&&("OPENGL".equals(api)||"HIDDEN".equals(api));
    check(PrimaryWindowWatch.eligible(lyrics,stage,api)==expected,"unexpected scope "+api);
    tested++;
   }
  var messages=new ArrayList<String>();
  var watch=new PrimaryWindowWatch(messages::add);
  WindowInfo a=()->false,b=()->true;
  var old=watch.bind(null,a,false);
  check(watch.bind(old,a,false)==old,"unnecessary replacement");
  old.visibility(true);old.visibility(true);
  check(messages.size()==1,"duplicate visible notification");
  var next=watch.bind(old,b,true);
  old.visibility(false);
  check(next!=old&&next.id!=old.id&&messages.size()==1,"old window still notified");
  check(watch.bind(next,null,false)==null,"primary session leaked");
  next.visibility(false);
  check(messages.size()==1,"detached window received updates");
  watch.clear();
  System.out.println("PASS primary window policy: "+tested+" stage/backend combinations, stable window and detach");
 }
}
