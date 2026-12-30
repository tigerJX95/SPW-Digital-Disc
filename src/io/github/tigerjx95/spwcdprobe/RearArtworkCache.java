package io.github.tigerjx95.spwcdprobe;

import io.github.tigerjx95.spwcdprobe.AlbumArtworkDirectory.Stamp;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.RearPixels;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

/** One immutable CPU-side back cover shared across presentations. No
 * renderer, native texture, view or pending request lives in this slot. */
final class RearArtworkCache {
 static final int MAX_BYTES=4*1024*1024;
 enum Source { ABSENT, CURRENT, REUSE, DECODE }
 record Update(Stamp stamp,RearPixels pixels,Source source,long micros){}
 private volatile Update saved;

 // Called on the existing artwork worker. Even a hit must pass the normal
 // sidecar priority, directory identity and embedded track checks again.
 Update read(Path folder,Path audio,Stamp current,BooleanSupplier stale){
  long start=System.nanoTime();
  var prior=current==null?saved:null;
  var check=prior!=null?prior.stamp():current;
  var scan=FramingAlbumLibrary.rearCover(folder,audio,check,stale);
  if(stale.getAsBoolean()){
   if(scan!=null&&scan.image()!=null)scan.image().flush();
   return null;
  }
  if(scan==null)return result(null,null,Source.ABSENT,start);
  if(scan.image()==null){
   if(!scan.stamp().equals(check))throw new IllegalStateException("Unexpected back cover identity");
   return prior==null?result(current,null,Source.CURRENT,start)
                     :result(prior.stamp(),prior.pixels(),Source.REUSE,start);
  }
  try{
   var pixels=RearPixels.prepare(scan.image());
   return stale.getAsBoolean()?null:result(scan.stamp(),pixels,Source.DECODE,start);
  }finally{scan.image().flush();}
 }
 private static Update result(Stamp stamp,RearPixels pixels,Source source,long start){
  return new Update(stamp,pixels,source,(System.nanoTime()-start)/1000);
 }
 // Only the live frame may commit a successfully installed image. Never
 // let a late worker evict or overwrite a newer selection.
 void installed(Update update){
  if(update.source()==Source.CURRENT)return;
  saved=update.stamp()!=null&&update.pixels()!=null&&update.pixels().pixels().length<=MAX_BYTES?update:null;
 }
 void clear(){saved=null;}
}
