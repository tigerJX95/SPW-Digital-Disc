package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.lang.management.ManagementFactory;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.VinylPatternRasterTest.Scene;
import org.jetbrains.skia.impl.Stats;

/** Count native entries and JVM thread allocation, separately from animation timing.
 * The same probe can be compiled against revision 10. Exclude initialization,
 * snapshots, readback, scheduler waits and disk writes from the sample. */
public final class CaseResourceProbe {
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
  try(var t=new VinylPatternRasterTest(678.48f)){
   for(int i=0;i<1000;i++)t.art.drawCover(t.scope,64,64);
   for(int pass=0;pass<4;pass++){
    long bytes=bean.getCurrentThreadAllocatedBytes();
    for(int i=0;i<1000;i++)t.art.drawCover(t.scope,64,64);
    System.out.println("bytes per 1000 cover draws "+(bean.getCurrentThreadAllocatedBytes()-bytes));
   }
   var stats=Stats.INSTANCE;
   stats.setEnabled(true);
   try{
    long calls=stats.getNativeCalls();
    for(int i=0;i<1000;i++)t.art.drawCover(t.scope,64,64);
    System.out.println("native calls per 1000 cover draws "+(stats.getNativeCalls()-calls));
   }finally{stats.setEnabled(false);}
   t.load(VinylPattern.Shape.RAYS,0x12aa66);t.slider(20);
   for(var kind:Packaging.values()){
    try(var mat=new JewelCaseMaterial(kind);var r=new JewelCaseRenderer(mat)){
     t.prepare(r);
     t.timed(r,Scene.OPEN,1,0,true);
     t.timed(r,Scene.ORBIT,1,0,true);
     var strip=value(r,"movingShade");
     int swaps=0;
     for(int i=1;i<=28;i++){
      t.timed(r,Scene.HINGE,i/28f,i*2f,true);
      var next=value(r,"movingShade");
      if(next!=strip){swaps++;strip=next;}
     }
     System.out.println(kind+" live mask allocations during hinge "+swaps);
    }
   }
  }
 }
}
