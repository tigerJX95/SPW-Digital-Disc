package io.github.tigerjx95.spwcdprobe;

import com.moriafly.salt.ui.BottomSheetState;
import com.xuncorp.voxzen.ui.component.PlayerSheetState;

public final class RestoredPageTravelTest {
 public static class Flags {
  public boolean visible(){return true;}
  public boolean moving(){return false;}
 }
 public static class Renamed extends Flags {
  public boolean first(){return true;}
  public boolean second(){return false;}
  public BottomSheetState anotherName(){return SheetFixture.set(SheetFixture.create(),800,20);}
 }
 public static class Ambiguous {
  public boolean a(){return true;}
  public boolean b(){return false;}
  public BottomSheetState one(){throw new AssertionError("ambiguous getter executed");}
  public BottomSheetState two(){throw new AssertionError("ambiguous getter executed");}
 }
 public static class Broken {
  public boolean a(){return true;}
  public boolean b(){return false;}
  public BottomSheetState changed(){throw new IllegalStateException("not installed");}
 }
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 public static void main(String... args){
  for(Object optional:new Object[]{new Flags(),new Ambiguous(),new Broken()}){
   var b=SheetStateBinding.resolve(optional.getClass());
   check(b.travel(optional)==null&&b.artworkStage(optional)==SheetStateBinding.ArtworkStage.MOVING,
      "optional motion must not disable the standard binding");
  }
  check(SheetStateBinding.resolve(Renamed.class).travel(new Renamed()).distance()==780,"renamed panel getter");
  var binding=SheetStateBinding.current();
  var panel=SheetFixture.create();
  var sheet=new PlayerSheetState(panel);
  check(binding.travel(sheet)==null,"unset anchors");
  SheetFixture.set(panel,720,720);
  check(binding.travel(sheet)==null,"degenerate anchors");
  SheetFixture.set(panel,12,720);
  check(binding.travel(sheet)==null,"inverted anchors");
  for(float span:new float[]{288,608.5f,864,1250}){
   SheetFixture.set(panel,span+12,12);
   var sample=binding.travel(sheet);
   check(sample!=null&&sample.panel()==panel&&sample.distance()==span,"real sheet after resize "+span);
   for(float step:new float[]{0,.04f,.3f,.87f,.4f,.7f,1})SheetFixture.at(panel,step);
  }
  System.out.println("PASS real player sheet, optional binding, invalid anchors, four travel distances, reversals");
 }
}
