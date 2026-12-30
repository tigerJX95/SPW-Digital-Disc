package io.github.tigerjx95.spwcdprobe;

import androidx.compose.animation.core.TweenSpec;
import androidx.compose.ui.unit.DensityKt;
import com.moriafly.salt.ui.*;
import kotlin.Unit;

/** A real Salt UI sheet whose offset can be driven without a player window. */
public final class SheetFixture {
 public static BottomSheetState create(){
  return new BottomSheetState(BottomSheetValue.Collapsed, DensityKt.Density(1,1),new TweenSpec<>(),value->true);
 }
 public static BottomSheetState set(BottomSheetState panel,float collapsed,float expanded){
  var anchors=AnchoredDraggableKt.<BottomSheetValue>DraggableAnchors(a->{
   a.at(BottomSheetValue.Collapsed,collapsed);a.at(BottomSheetValue.Expanded,expanded);return Unit.INSTANCE;
  });
  panel.getAnchoredDraggableState().updateAnchors$io_github_moriafly_ui2(anchors,BottomSheetValue.Collapsed);
  return panel;
 }
 static void at(BottomSheetState panel,float p){
  var drag=panel.getAnchoredDraggableState();
  var a=drag.getAnchors();
  float to=a.positionOf(BottomSheetValue.Expanded),from=a.positionOf(BottomSheetValue.Collapsed);
  drag.dispatchRawDelta(from+(to-from)*p-drag.getOffset());
  if(Math.abs(panel.progress()-p)>.0001f)throw new AssertionError("fixture offset "+panel.progress()+" expected "+p);
 }
}
