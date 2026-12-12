package io.github.tigerjx95.spwcdprobe;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.concurrent.atomic.*;
/** Counts actual decode calls and checks identity, isolation and exact disposal. */
public class LocalDiscReuseTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("disc-reuse"),a=Files.createDirectory(root.resolve("A")),b=Files.createDirectory(root.resolve("B"));
  String a1=Files.write(a.resolve("1.flac"),new byte[]{1}).toString(),a2=Files.write(a.resolve("2.flac"),new byte[]{1}).toString();
  String b1=Files.write(b.resolve("1.flac"),new byte[]{1}).toString();
  Path lower=a.resolve("disc.png"),higher=a.resolve("cd.png");
  byte[] red=LocalDiscServiceTest.png(0xffff0000),green=LocalDiscServiceTest.png(0xff00ff00);
  Files.write(lower,red);var song=new AtomicReference<>(a1);var decodes=new AtomicInteger();
  var assets=new ArrayList<LocalDiscServiceTest.Asset>();
  var service=new LocalDiscService<LocalDiscServiceTest.Asset>(song::get,(bytes,w,h)->{
   decodes.incrementAndGet();var result=new LocalDiscServiceTest.Asset(bytes);assets.add(result);return result;
  },()->{},s->{});
  service.poll();var first=LocalDiscServiceTest.get(service,a1);
  check(first!=null&&decodes.get()==1,"initial decode");
  for(int i=0;i<20;i++){
   song.set(i%2==0?a2:a1);service.request(song.get());
   check(!service.isResolved(song.get())&&LocalDiscServiceTest.get(service,song.get())==null,"retained image is unpublished before ordered revalidation");
   AtomicInteger draws=new AtomicInteger();check(service.drawResolved(song.get(),v->draws.incrementAndGet())&&draws.get()==0,"pending cannot expose retained image");
   service.poll();check(LocalDiscServiceTest.get(service,song.get())==first&&first.closed==0,"same album reuses exact decoded asset");
  }
  check(decodes.get()==1,"20 same-directory switches require only the first decode");
  // A new corrupt primary must be tried, then the unchanged lower candidate reused.
  Files.write(higher,new byte[]{1});song.set(a2);service.request(a2);service.poll();
  check(LocalDiscServiceTest.get(service,a2)==first&&decodes.get()==1,"corrupt higher-priority file does not invalidate usable lower cache");
  Files.write(higher,green);song.set(a1);service.request(a1);service.poll();
  var primary=LocalDiscServiceTest.get(service,a1);
  check(primary!=first&&primary.png.getRGB(32,12)==0xff00ff00&&first.closed==1&&decodes.get()==2,"new valid higher priority outranks cached lower image");
  Files.write(higher,red);Files.setLastModifiedTime(higher,FileTime.fromMillis(Files.getLastModifiedTime(higher).toMillis()+2000));
  song.set(a2);service.request(a2);service.poll();var replaced=LocalDiscServiceTest.get(service,a2);
  check(replaced!=primary&&primary.closed==1&&replaced.png.getRGB(32,12)==0xffff0000,"changed file reloads and closes old cache");
  // Same bytes/size/time in another directory still must not match the key.
  Path other=b.resolve("cd.png");Files.write(other,Files.readAllBytes(higher));Files.setLastModifiedTime(other,Files.getLastModifiedTime(higher));
  int before=decodes.get();song.set(b1);service.request(b1);service.poll();var cross=LocalDiscServiceTest.get(service,b1);
  check(cross!=replaced&&replaced.closed==0&&decodes.get()==before+1,"different path decodes independently while valid prior album remains cached");
  song.set(a1);service.request(a1);service.poll();
  check(LocalDiscServiceTest.get(service,a1)==replaced&&decodes.get()==before+1,"A-B-A reuses the independently revalidated A image");
  song.set(b1);service.request(b1);service.poll();
  check(LocalDiscServiceTest.get(service,b1)==cross&&decodes.get()==before+1,"returning to B reuses its own cached image");
  // Rapid B -> A -> B may reuse a published B only after latest B revalidation.
  song.set(a1);service.request(a1);song.set(b1);service.request(b1);
  check(!service.isResolved(b1)&&LocalDiscServiceTest.get(service,b1)==null,"ABA does not immediately publish retained pixels");
  service.poll();check(LocalDiscServiceTest.get(service,b1)==cross&&decodes.get()==before+1,"latest verified B can reuse previously published B");
  Files.delete(other);song.set(a1);service.request(a1);song.set(b1);service.request(b1);service.poll();
  check(LocalDiscServiceTest.get(service,b1)==null&&cross.closed==1,"deleted cached file uses default and releases pixels");
  service.close();for(var asset:assets)check(asset.closed==1,"every published/retained asset closed exactly once");
  // A file changed by the decoder must not publish pixels under its old stamp.
  song.set(a1);var raced=new AtomicReference<LocalDiscServiceTest.Asset>();var attempts=new AtomicInteger();
  var race=new LocalDiscService<LocalDiscServiceTest.Asset>(song::get,(bytes,w,h)->{
   var asset=new LocalDiscServiceTest.Asset(bytes);
   if(attempts.incrementAndGet()==1){raced.set(asset);Files.write(higher,green);Files.setLastModifiedTime(higher,FileTime.fromMillis(Files.getLastModifiedTime(higher).toMillis()+3000));}
   return asset;
  },()->{},s->{});
  Files.delete(lower);race.poll();check(raced.get().closed==1&&LocalDiscServiceTest.get(race,a1)==null,"replacement during decode disposes unpublishable pixels");
  LocalDiscServiceTest.fresh(race);check(LocalDiscServiceTest.get(race,a1).png.getRGB(32,12)==0xff00ff00,"next lookup loads stable replacement");
  song.set(a2);race.request(a2);var retained=LocalDiscServiceTest.get(race,a2);check(retained==null,"pending ownership is private");
  race.close();
  // Null media releases a retained candidate immediately, without needing worker I/O.
  song.set(a1);var stoppedAsset=new AtomicReference<LocalDiscServiceTest.Asset>();
  var stopped=new LocalDiscService<LocalDiscServiceTest.Asset>(song::get,(bytes,w,h)->{var v=new LocalDiscServiceTest.Asset(bytes);stoppedAsset.set(v);return v;},()->{},s->{});
  stopped.poll();song.set(a2);stopped.request(a2);song.set(null);stopped.request(null);
  check(stoppedAsset.get().closed==1,"no-media request releases unpublished candidate");stopped.close();
  checkCaseSwitches(a1,a2,b1,higher,other,red,green);
  System.out.println("PASS 20 same-album switches with one decode, unpublished pending cache, priority insertion/corruption, replacement invalidation, cross-directory isolation, verified cached ABA, deletion, decode-time replacement and exact cleanup");
 }
 private static void checkCaseSwitches(String a1,String a2,String b1,Path first,Path second,byte[] red,byte[] green)throws Exception{
  Files.write(first,red);Files.write(second,green);
  var playing=new AtomicReference<>(a1);
  var now=new AtomicLong();
  try(var service=new LocalDiscService<LocalDiscServiceTest.Asset>(playing::get,
      (bytes,w,h)->new LocalDiscServiceTest.Asset(bytes),()->{},s->{},now::get)){
   service.poll();
   var original=LocalDiscServiceTest.get(service,a1);
   var seen=service.drawCaseArtwork(a1,a1,null,false,image->check(image==original,"active track paints its custom disc"));
   check(!seen.pending()&&seen.painted()!=null,"only a painted custom image can be carried into the next frame");
   playing.set(null);
   check(seen.equals(service.drawCaseArtwork(a1,a1,seen.painted(),true,image->check(image==original,"same CUE image"))),
       "a host read between paint calls cannot invalidate the frame's captured media");

   playing.set(a2);
   var outgoing=service.drawCaseArtwork(a1,a2,seen.painted(),false,image->check(image==original,"keep the disc even before the track observer runs"));
   check(outgoing.retained()&&seen.painted().equals(outgoing.painted()),"the mismatched cover and playback sample keeps the same album disc");
   service.request(a2);
   var pending=service.drawCaseArtwork(a2,a2,seen.painted(),false,image->check(image==original,"keep that disc while the lookup is pending"));
   check(pending.retained()&&seen.painted().equals(pending.painted())&&!service.isResolved(a2),"the retained face never counts as a publication");
   now.addAndGet(LocalDiscService.LOOKUP_WAIT_NANOS);
   service.resolveSlowLookup(a2);
   check(service.drawCaseArtwork(a2,a2,seen.painted(),false,image->check(image==original,"timer fallback keeps the actual visible disc")).retained(),
       "a slow lookup cannot issue the generated face while the artwork is being checked");
   service.poll();
   check(seen.equals(service.drawCaseArtwork(a2,a2,seen.painted(),false,image->check(image==original,"revalidation reuses the same pixels"))),
       "there is no generated frame after the current publication arrives");

   playing.set(b1);service.request(b1);
   check(service.drawCaseArtwork(a2,b1,seen.painted(),false,image->{throw new AssertionError("foreign disc");}).pending(),
       "a different folder cannot borrow the previously visible custom disc");
   var crossing=service.drawCaseArtwork(a2,b1,seen.painted(),true,image->check(image==original,"previous disc waits for the next CD"));
   check(crossing.retained()&&crossing.painted().equals(seen.painted())&&!service.isResolved(b1),
       "the renderer can bridge a cross-disc lookup inside the verified same album without publishing the old disc");
   now.addAndGet(LocalDiscService.LOOKUP_WAIT_NANOS);
   service.resolveSlowLookup(b1);
   check(service.drawCaseArtwork(a2,b1,seen.painted(),true,image->{throw new AssertionError("expired disc");}).pending(),
       "a long cross-disc lookup does not keep the previous disc indefinitely");
   service.poll();
   check(service.drawCaseArtwork(null,b1,seen.painted(),false,image->{throw new AssertionError("fresh disc beside stale cover");}).pending(),
       "new local artwork waits for the corresponding cover");
   var readyAcross=service.drawCaseArtwork(null,b1,seen.painted(),true,
       image->check(image.png.getRGB(32,12)==0xff00ff00,"same-album custom disc uses the verified replacement"));
   check(!readyAcross.pending()&&!readyAcross.retained()&&!seen.painted().equals(readyAcross.painted()),
       "a verified same-album custom disc can replace the previous disc before the cover callback");
   var secondFace=service.drawCaseArtwork(b1,b1,seen.painted(),false,image->check(image.png.getRGB(32,12)==0xff00ff00,"the verified new disc draws"));
   check(!secondFace.pending()&&secondFace.painted()!=null&&!seen.painted().equals(secondFace.painted()),"publish the new directory's art");

   Files.delete(first);
   playing.set(a1);service.request(a1);
   now.addAndGet(LocalDiscService.LOOKUP_WAIT_NANOS);
   service.resolveSlowLookup(a1);
   check(service.drawCaseArtwork(a1,a1,secondFace.painted(),false,image->{throw new AssertionError("foreign timeout disc");}).pending(),
       "an unresolved different album stays empty even after a lookup timeout");
   service.poll();
   var absent=service.drawCaseArtwork(a1,a1,secondFace.painted(),false,image->{throw new AssertionError("deleted disc");});
   check(!absent.pending()&&absent.painted()==null,"a completed lookup with no custom image can show the user's default");
  }
  System.out.println("PASS case disc continuity: one playback sample, same folder, bounded multi-disc handoff, foreign-album isolation and confirmed fallback");
 }
}
