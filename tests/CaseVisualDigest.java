package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Run once per unpacked plugin, using the same JVM, test classes and
 * native Skiko on each run. Compare the two outputs in frame order. */
public final class CaseVisualDigest {
 private static void draw(CasePackagingTest scene,JewelCaseRenderer r,int step,float at)throws Exception{
  int[] pixels=scene.frame(r,step,at);
  var buf=ByteBuffer.allocate(pixels.length*Integer.BYTES);
  buf.asIntBuffer().put(pixels);
  var hash=MessageDigest.getInstance("SHA-256").digest(buf.array());
  System.out.println(r.packaging+" "+scene.side+" "+step+" "+at+" "+HexFormat.of().formatHex(hash));
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var sc=new CasePackagingTest(630.96f);var stock=new JewelCaseMaterial(DiscSettings.Packaging.JEWEL,true);
      var r=new JewelCaseRenderer(stock,true,true)){
   sc.prepare(r);
   int[] points={189,368,607,786,1971,2149,2800,2990,3137,3143,3316,3322,3838,3839,4495,4674,
        4795,4806,4807,4898,5050,5071,5072,5077,5081,5082,5327,5402,5688,5867};
   for(int bp:points)draw(sc,r,7,bp/10000f);
   for(int i=points.length-1;i>=0;i--)draw(sc,r,7,points[i]/10000f);
  }
  for(var kind:DiscSettings.Packaging.values())for(float side:new float[]{218f,263.5f}){
   try(var sc=new CasePackagingTest(side);var stock=new JewelCaseMaterial(kind,true);
       var r=new JewelCaseRenderer(stock,true,true)){
    sc.prepare(r);
    for(int step:new int[]{0,1,2,3,4,6}){
     int count=step==6?1:32;
     for(int i=0;i<=count;i++)draw(sc,r,step,(float)i/count);
    }
    for(int i=32;i>=0;i--)draw(sc,r,4,i/32f);
    for(int bp:new int[]{0,2800,4600})
     for(int i=0;i<=40;i++)draw(sc,r,4,(bp+25*i)/10000f);
    for(int bp:new int[]{193,371,2990,3168,5050,5327})draw(sc,r,4,bp/10000f);
   }
  }
 }
}
