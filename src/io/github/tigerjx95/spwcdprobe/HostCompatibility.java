package io.github.tigerjx95.spwcdprobe;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.*;
/** Pin the state ABI, then discover cover entries and the verified shader painter. */
final class HostCompatibility {
 record Entry(String name,String sha256){}
 record Profile(String version,String owner,String caller,String painter,String local,List<Entry> critical,List<Entry> playback,List<Entry> artwork){
  void verifyPlayback(ClassLoader loader){String error=mismatch(playback,loader);if(error!=null)throw new IllegalStateException("Playback "+version+": "+error);}
  void verifyArtwork(ClassLoader loader){
   String error=mismatch(artwork,loader);
   if(error!=null)throw new IllegalStateException("Artwork "+version+": "+error);
   verifyPlayback(loader);
  }
 }
 // PlaybackController was already required by HostCoverStatus. Use its stable
 // class identity to select the remaining ABI profile without pinning painter names.
 private static final List<Profile> PROFILES=List.of(
  new Profile("1.20.0",null,null,null,null,
   List.of(new Entry("com.xuncorp.voxzen.service.PlaybackController","8a994c65dbe6af4f2a1a862280274bf6b9009730fd0a8b43607b7a5716371a5a"),
    new Entry("com.xuncorp.voxzen.ui.component.PlayerSheetState","bb3a327f6c65648d74324e35784fbeff112ab632ee534f289891befc0251a38b")),
   List.of(),
   artwork("f4fa557856773a3f5e7c4c1f474875b5c111fb4f61c07d131731c25cd55c61bc",
    "56a367b9bd3eca43623834e6d3f1361f51668106631a1c2416e55ea253216464","ddd895d5c2ae91fc98a5af575d0abd53270fd7169118253a16b19a4d06fb6b73"))
 );
 private static List<Entry> artwork(String task,String service,String refresh){
  return List.of(new Entry(HostCoverStatus.TASK,task),
   new Entry("com.xuncorp.voxzen.service.PlaybackService",service),
   new Entry("com.xuncorp.voxzen.service.PlaybackService$refreshCurrentCover$1",refresh));
 }
 static Profile verify(PluginContext context,ClassLoader loader){return resolve("SPW "+context.getSpwVersion()+" / "+context.getSpwChannel(),context.getSpwVersion(),loader);}
 private static Profile resolve(String actual,String hint,ClassLoader loader){
  String failure="";
  for(Profile profile:PROFILES){
   var protectedEntries=profile.critical();
   String error=mismatch(protectedEntries,loader);
   if(error==null){
    try{
     var targets=HostClassDiscovery.current(loader);
     return new Profile(profile.version(),targets.owner(),targets.caller(),targets.painter(),targets.local(),protectedEntries,profile.playback(),profile.artwork());
    }catch(RuntimeException discovery){
     throw new IllegalStateException("不兼容的宿主接口："+actual+"；动态定位失败。请附上日志中的 HOST_DETECTED 和 HOST_REJECTED 记录。",discovery);
    }
   }
   if(failure.isEmpty()||(hint!=null&&hint.startsWith(profile.version())))failure=profile.version()+": "+error;
  }
  throw new IllegalStateException("不兼容的宿主接口："+actual+"；"+failure+"。请附上日志中的 HOST_DETECTED 和 HOST_REJECTED 记录。");
 }
 private static String mismatch(List<Entry> entries,ClassLoader loader){
  for(Entry entry:entries)try(InputStream in=loader.getResourceAsStream(entry.name().replace('.','/')+".class")){
   if(in==null)return entry.name()+" (missing class)";
   String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(in.readAllBytes()));
   if(!entry.sha256().equals(hash))return entry.name()+" (class fingerprint differs)";
  }catch(Exception e){return entry.name()+" ("+e.getClass().getSimpleName()+")";}
  return null;
 }
 private static final class Detected {static final Profile VALUE=resolve("当前宿主","",HostCompatibility.class.getClassLoader());}
 static Profile current(){return Detected.VALUE;}
}
