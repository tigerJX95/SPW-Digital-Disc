package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.Brush;
import androidx.compose.ui.graphics.ColorKt;
import androidx.compose.ui.graphics.PathFillType;
import androidx.compose.ui.graphics.SolidColor;
import androidx.compose.ui.graphics.vector.ImageVector;
import androidx.compose.ui.graphics.vector.PathParser;
import java.util.List;
import kotlin.jvm.internal.DefaultConstructorMarker;

/** The hinge control shows the result of the next action. Both paths
 * share a square viewport so the button never changes its footprint. */
final class JewelCaseIcons {
 static final float SIZE=38;
 // Even-odd holes show the real background through the note, hinge and spindle.
 static final String OPEN=
     "M1.6 10 H17.4 Q18 10 18 10.6 V27.4 Q18 28 17.4 28 H1.6 Q0 28 0 26.4 V11.6 Q0 10 1.6 10 Z "+
     "M8 20.4 V15.9 Q8 15.1 8.8 14.9 L14 13.5 V16.4 L10 17.4 V22 "+
     "C10 25.6 4 26.1 4 22.9 C4 21 6.1 19.9 8 20.4 Z "+
     "M20.6 10 H36.4 Q38 10 38 11.6 V26.4 Q38 28 36.4 28 H20.6 Q20 28 20 27.4 V10.6 Q20 10 20.6 10 Z "+
     "M21.6 11.6 H36.4 V26.4 H21.6 Z "+
     "M35.1 19 C35.1 22.37 32.37 25.1 29 25.1 C25.63 25.1 22.9 22.37 22.9 19 "+
     "C22.9 15.63 25.63 12.9 29 12.9 C32.37 12.9 35.1 15.63 35.1 19 Z "+
     "M30.75 19 C30.75 19.97 29.97 20.75 29 20.75 C28.03 20.75 27.25 19.97 27.25 19 "+
     "C27.25 18.03 28.03 17.25 29 17.25 C29.97 17.25 30.75 18.03 30.75 19 Z";
 static final String CLOSE=
     "M7.6 8 H9 V30 H7.6 Q6 30 6 28.4 V9.6 Q6 8 7.6 8 Z "+
     "M11 8 H30.4 Q32 8 32 9.6 V28.4 Q32 30 30.4 30 H11 Z "+
     "M20 20.8 V15 Q20 14.1 21 13.8 L27 12.2 V15.6 L22.3 16.8 V22.5 "+
     "C22.3 26.6 15 27.3 15 23.9 C15 21.5 17.7 20.2 20 20.8 Z";

 private static final ImageVector[] PAIR=build();
 static ImageVector action(boolean lidOpen){return PAIR[lidOpen?1:0];}

 private static ImageVector[] build(){
  try{
   // Compose's Dp, Brush and PathFillType APIs include Kotlin inline classes.
   // Resolve those JVM signatures once, outside the rotation and drawing loops.
   var marker=DefaultConstructorMarker.class;
   var create=ImageVector.Builder.class.getConstructor(String.class,float.class,float.class,
       float.class,float.class,long.class,int.class,boolean.class,int.class,marker);
   var add=ImageVector.Builder.class.getMethod("addPath-oIyEayM",List.class,int.class,String.class,
       Brush.class,float.class,Brush.class,float.class,float.class,int.class,int.class,
       float.class,float.class,float.class,float.class);
   var fill=SolidColor.class.getConstructor(long.class,marker).newInstance(ColorKt.Color(0xff000000),null);
   var rule=PathFillType.Companion;
   int evenOdd=(int)rule.getClass().getMethod("getEvenOdd-Rg-k1Os").invoke(rule);
   ImageVector[] pair=new ImageVector[2];
   for(int i=0;i<2;i++){
    var shape=new PathParser().parsePathString(i==0?OPEN:CLOSE).toNodes();
    var builder=create.newInstance(i==0?"OpenJewelCase":"CloseJewelCase",SIZE,SIZE,SIZE,SIZE,0L,0,false,96,null);
    add.invoke(builder,shape,evenOdd,"",fill,1f,null,1f,0f,0,0,4f,0f,1f,0f);
    pair[i]=builder.build();
   }
   return pair;
  }catch(ReflectiveOperationException|RuntimeException|LinkageError unsupported){
   // Keep both actions available on a host with a different vector ABI.
   return new ImageVector[2];
  }
 }
 private JewelCaseIcons(){}
}
