package io.github.tigerjx95.spwcdprobe;
import java.awt.image.BufferedImage;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import javax.swing.SwingUtilities;

/** Optional headless diagnostic. Compare two plugin classpaths using the same probe.
 * Counts are observations after GC requests, so this is not a pass/fail release test. */
public class FramingPanelRetentionProbe {
 static long alive(List<WeakReference<Object>> refs) throws Exception {
  for(int i=0;i<12;i++){
   SwingUtilities.invokeAndWait(()->{});
   System.gc();
   Thread.sleep(40);
  }
  return refs.stream().filter(r->r.get()!=null).count();
 }
 public static void main(String[] args) throws Exception {
  var config=Files.createTempDirectory("spw-gc").resolve("test.json");
  var manager=new DiscSettingsTest.Manager(config,DiscSettingsTest.helper(config));
  var image=new CompletableFuture<BufferedImage>();
  var catalog=new CompletableFuture<List<FramingAlbumLibrary.Entry>>();
  var entry=new FramingAlbumLibrary.Entry(new DiscSettings.AlbumKey("Fixture",null,0,null),List.of("one"));
  var refs=new ArrayList<WeakReference<Object>>();
  try(var preview=new PlayingCoverPreview(e->image);
      var settings=new DiscSettings(manager,v->{});
      var handler=new CoverFramingDialog(settings,()->entry,(key,col)->null,preview)){
   for(int i=0;i<6;i++)SwingUtilities.invokeAndWait(()->{
    var w=handler.new AlbumWorkspace(null,e->image);
    w.openPlayingAlbum();
    var p=w.albumPicker();
    p.open(()->catalog);
    refs.add(new WeakReference<>(w));refs.add(new WeakReference<>(p));
    w.close();
   });
   var pendingCount=alive(refs);
   var shared=preview.request(entry);
   image.complete(new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB));
   catalog.complete(List.of(entry));
   shared.get(3,TimeUnit.SECONDS);
   System.out.println("pending="+pendingCount+"/"+refs.size()+" completed="+alive(refs)+"/"+refs.size());
  }
 }
}
