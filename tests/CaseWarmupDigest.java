package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;
import io.github.tigerjx95.spwcdprobe.TransitionWarmup.Key;

/** Offline only. Run separately against the extracted RC59 and RC60 classes
 * using the same Skiko runtime. Each shared Picture is counted only once.
 * These estimates are neither GPU times nor total process memory. */
public final class CaseWarmupDigest {
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(Key key:List.of(new Key(JEWEL,false),new Key(JEWEL,true),new Key(JEWEL,false,true),
      new Key(JEWEL,false).forReel(),new Key(GATEFOLD,false),new Key(null,false))){
   int ops=0,bytes=0,seen=0;
   try(var samples=TransitionSamples.record(key,()->false)){
    var unique=Collections.newSetFromMap(new IdentityHashMap<TransitionSamples.Part,Boolean>());
    for(var step:TransitionSamples.Step.values()){
     TransitionSamples.Part part;
     try{part=samples.get(step.ordinal());}catch(IndexOutOfBoundsException missing){continue;}
     seen++;
     if(!unique.add(part))continue;
     var pic=part.picture();
     int count=pic.getApproximateOpCount(),size=pic.getApproximateBytesUsed();
     System.out.println(key+" item "+part.name()+" "+part.tray()+" "+count+" "+size);
     ops+=count;bytes+=size;
    }
    if(seen!=samples.count())throw new AssertionError("Wrong count for "+key);
    System.out.println(key+" TOTAL "+seen+" pictures="+unique.size()+" ops="+ops+" bytes="+bytes);
   }
  }
 }
}
