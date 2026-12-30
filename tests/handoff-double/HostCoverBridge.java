package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.layout.LayoutCoordinates;
import java.util.*;
/** Supplies live host-source events without a native Skiko backend. */
final class HostCoverBridge {
 record Decoded(DiscImage pixels){}
 record Image(Object painter,LayoutCoordinates coordinates,long area){}
 static int invalidations,painterScans,imageScans;
 static List<Image> nodes=List.of();
 static boolean anyPainter(LayoutCoordinates root,Object painter,java.util.function.Predicate<LayoutCoordinates> matches){
  painterScans++;
  return images(root).stream().anyMatch(image->image.painter()==painter&&matches.test(image.coordinates()));
 }
 static List<Image> images(LayoutCoordinates root){imageScans++;return nodes;}
 static boolean imageReady(Object painter){return painter instanceof Decoded;}
 static DiscImage capture(Object painter){return ((Decoded)painter).pixels();}
 static CoverSnapshots.Capture capture(Object painter,CoverSnapshots unused,String song){
  return new CoverSnapshots.Capture(capture(painter),false,0,0);
 }
 static void invalidate(LayoutCoordinates root){invalidations++;}
}
