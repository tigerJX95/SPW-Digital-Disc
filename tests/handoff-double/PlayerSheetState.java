package com.xuncorp.voxzen.ui.component;
import com.moriafly.salt.ui.BottomSheetState;
import io.github.tigerjx95.spwcdprobe.SheetFixture;
/** Visibility boundary double; avoids launching a native host window. */
public final class PlayerSheetState {
 public boolean expanded=true,target=true;
 public BottomSheetState panel=SheetFixture.set(SheetFixture.create(),200,0);
 public BottomSheetState renamedPanel(){return panel;}
 public boolean Ԩ(){return expanded;}
 public boolean ԩ(){return target;}
}
