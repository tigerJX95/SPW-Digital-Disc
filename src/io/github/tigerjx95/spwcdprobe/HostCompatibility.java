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
  new Profile("1.19.0",null,null,null,null,
   List.of(new Entry("com.xuncorp.voxzen.service.PlaybackController","9d6515f6886ca7fdd74d9dbe3f80294e5e537e5c92ae9457a134cc4d6aba6907"),
    new Entry("com.xuncorp.voxzen.ui.component.PlayerSheetState","37d767f12b2d716856a4ca093e72ffa1e2ef9304566e608b35b4696f37e86d80")),
   List.of(new Entry("com.xuncorp.voxzen.service.PlaybackController","9d6515f6886ca7fdd74d9dbe3f80294e5e537e5c92ae9457a134cc4d6aba6907"),
    new Entry("androidx.compose.ui.ݱ","c5d71ffba956640547e0a63bf9287ef1b491c978df0c0f1e1c5759cadeb11b36"),
    new Entry("com.xuncorp.pisces.PiscesPlayer","66cacfe8b14d395263c8747a6d579af3441b857ca80e396181200c3ae15635f8")),
   artwork("2bbbcb1e1c3a0ac53924a7618e23a9861a3e9de65cd658365026d1049d2ccadd",
    "b2beaca0ace6a8672025bef5b7e335027686d3253f77f999563bf02ffba54b5f","0ff9fd7de23f99d4b38c89cab20b1d7cb2f86535f562b32cca415571e14d462f")),
  new Profile("1.19.3",null,null,null,null,
   List.of(new Entry("com.xuncorp.voxzen.service.PlaybackController","753ff00802ef1bfe5885f33c7fd6b7e3fd59f3d520cb80fc94fde319e862559a"),
    new Entry("com.xuncorp.voxzen.ui.component.PlayerSheetState","37d767f12b2d716856a4ca093e72ffa1e2ef9304566e608b35b4696f37e86d80")),
   List.of(new Entry("com.xuncorp.voxzen.service.PlaybackController","753ff00802ef1bfe5885f33c7fd6b7e3fd59f3d520cb80fc94fde319e862559a"),
    new Entry("androidx.compose.ui.મ","c69a5d5ac155b93e56b7308878ffc692242f6abf55f5ba65b2a0883f0b1cc1a9"),
    new Entry("com.xuncorp.pisces.PiscesPlayer","2ce46088303f535dc32f4f5fdf3a4f970761d26be9d89966d2bc30b89f82dcbc")),
   artwork("2bbbcb1e1c3a0ac53924a7618e23a9861a3e9de65cd658365026d1049d2ccadd",
    "8a3433c8807fc38556143f7949af55736d038516888dea72893fcd0a5c2d1b9e","0ff9fd7de23f99d4b38c89cab20b1d7cb2f86535f562b32cca415571e14d462f")),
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
