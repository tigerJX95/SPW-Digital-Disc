package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.VinylPatternRasterTest.Scene;
/** Paired cold and repeated CPU paths. Each process owns a fresh renderer.
 * Texture construction, PNG decoding, album I/O and CSV output are outside the timed sections. */
public final class CaseRouteProbe {
 public static void main(String[] args)throws Exception{
  var pack=Packaging.valueOf(args[0]);
  var shape="SOLID".equals(args[1])?null:VinylPattern.Shape.valueOf(args[1]);
  float side=Float.parseFloat(args[2]);
  int steps=Integer.parseInt(args[3]);
  if(!Float.isFinite(side)||side<240||side>1400||steps<8||steps>120)throw new IllegalArgumentException();
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var scenes=new Scene[]{Scene.PRIMARY,Scene.OPEN,Scene.ORBIT,Scene.HINGE,Scene.HINGE,
      Scene.HINGE,Scene.PICKUP,Scene.PICKUP,Scene.HINGE,Scene.ORBIT,Scene.OPEN};
  String[] actions={"SLIDE","ENTRY","ENTER","OPEN","CLOSE","REOPEN","TAKE","RESEAT","SHUT","EXIT","RETURN"};
  boolean[] back={false,false,false,false,true,false,false,true,true,true,true};
  var samples=new long[2][scenes.length][steps];
  try(var test=new VinylPatternRasterTest(side);var mat=new JewelCaseMaterial(pack);var r=new JewelCaseRenderer(mat)){
   test.prepare(r);
   if(shape==null)test.loadSolid();else test.load(shape,VinylColor.GREEN.rgb());
   for(int run=0;run<samples.length;run++){
    for(int s=0;s<scenes.length;s++){
     int before=test.surfaceDraws(shape!=null);
     for(int i=0;i<steps;i++){
      float t=(i+.5f)/steps;
      samples[run][s][i]=test.timed(r,scenes[s],back[s]?1-t:t,(s*steps+i)*2.13f,shape!=null);
     }
     if(test.surfaceDraws(shape!=null)==before)throw new AssertionError("no visible disc in "+actions[s]);
    }
   }
  }
  for(int run=0;run<samples.length;run++)for(int s=0;s<scenes.length;s++)for(int i=0;i<steps;i++)
    System.out.println(pack+","+side+","+args[1]+","+run+","+actions[s]+","+i+","+samples[run][s][i]);
 }
}
