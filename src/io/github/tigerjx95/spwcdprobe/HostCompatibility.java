package io.github.tigerjx95.spwcdprobe;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
/** Known fingerprints are a fast path. Unknown hosts must prove their bindings before any hook. */
final class HostCompatibility {
 record Entry(String name,String sha256){}
 record Artwork(Entry task,Entry service,Entry refresh,boolean tiered){
  List<Entry> entries(){return List.of(task,service,refresh);}
 }
 record Layer(Entry painter,Entry recorder){}
 record Profile(String version,String build,String owner,String caller,String painter,String local,Layer layer,List<Entry> critical,List<Entry> playback,Artwork artwork,boolean structural){
  String layerPainter(){return layer==null?null:layer.painter().name();}
  boolean coverPainter(Object value){
   if(value==null)return false;
   String type=value.getClass().getName();
   return type.equals(painter)||type.equals(layerPainter());
  }
  void verifyPlayback(ClassLoader loader){String error=mismatch(playback,loader);if(error!=null)throw new IllegalStateException("Playback "+version+": "+error);}
  void verifyArtwork(ClassLoader loader){
   if(artwork==null)throw new IllegalStateException("Unverified optional cover observer");
   String error=mismatch(artwork.entries(),loader);
   if(error!=null)throw new IllegalStateException("Artwork "+version+": "+error);
   verifyPlayback(loader);
  }
 }
 private static final String CONTROLLER="com.xuncorp.voxzen.service.PlaybackController";
 private static final String SERVICE="com.xuncorp.voxzen.service.PlaybackService";
 private static final Entry SHEET=new Entry("com.xuncorp.voxzen.ui.component.PlayerSheetState","bb3a327f6c65648d74324e35784fbeff112ab632ee534f289891befc0251a38b");
 // Each Alpha pairs exactly one controller with its own verified cover layer.
 private static Profile alpha(String build,String controllerHash,Entry painter,Entry recorder,Entry reader,Entry factory,Entry shader,Artwork artwork){
  return new Profile("1.21.0",build,null,null,null,null,new Layer(painter,recorder),
   List.of(new Entry(CONTROLLER,controllerHash),SHEET,painter,recorder,reader,factory,shader),List.of(),artwork,false);
 }
 private static final List<Profile> PROFILES=List.of(
  new Profile("1.20.0","spw120",null,null,null,null,null,
   List.of(new Entry(CONTROLLER,"8a994c65dbe6af4f2a1a862280274bf6b9009730fd0a8b43607b7a5716371a5a"),SHEET,
   new Entry("androidx.compose.ui.\u0e99","e791ca2311f2569a499a0cc3337d770866bfd3a706831093e6f2563397bbf632"),
   new Entry("androidx.compose.ui.\u0c15","43ee3bd8201047de055b006b7990cbe58180bdccc7b43536a4106cd093214f5c"),
   new Entry("androidx.compose.ui.\u043e","27c0689defcea8a1de657faa200ff89c6ac73e37c726af3d83761fae8a60f139")),
   List.of(),
   new Artwork(new Entry(SERVICE+"$updateImageBitmap$2","f4fa557856773a3f5e7c4c1f474875b5c111fb4f61c07d131731c25cd55c61bc"),
    new Entry(SERVICE,"56a367b9bd3eca43623834e6d3f1361f51668106631a1c2416e55ea253216464"),
    new Entry(SERVICE+"$refreshCurrentCover$1","ddd895d5c2ae91fc98a5af575d0abd53270fd7169118253a16b19a4d06fb6b73"),false),false),
  alpha("alpha-20261226","71af9a0419a1fe884dd6c76fbabef55fb6a3baac10c837f6e4ac127ae9735b78",
   new Entry("androidx.compose.ui.\u0f52","f6c5533a5cc6403fb423e5f64ef849a3fd40cec943fd2b28ce826c5a0357a2fc"),
   new Entry("androidx.compose.ui.\u080b","f272132b19b86a099e6d47c18a83f514ed4c65c4ff99f9954205f5b35edd39c6"),
   new Entry("androidx.compose.ui.\u040e","b76f78a7af42e7ca031a3654f59f1043b6437569064cf0d3e78363b9b31d041c"),
   new Entry("androidx.compose.ui.\u03d3","445581299f3b5dfef0b357ae6800750af1578e0e4ddaf34515d9e41430b492ec"),
   new Entry("androidx.compose.ui.\u04f2","f53025caba01ef88007cd5fd2bbca971ae4d59f1ba7680be62246d76233f9fdb"),
   new Artwork(new Entry(SERVICE+"$updateImageBitmap$2$1","1a30433e602b02da50ac8c59774d9537e6d076627670db6797b59892d026e55e"),
    new Entry(SERVICE,"6de4935e5331b19900e19c01ebb555d46f529ca2e63ee25aa6ed9f1c95895bea"),
    new Entry(SERVICE+"$refreshCurrentCover$1","cf4e2dbea0734bb3072026f0ef6d2908773fe11179ae3451a3af9ac7a06114d0"),true)),
  alpha("alpha-20261229","3d6c348425c54cf3a3e34d61f97fbce33206f0fb906345640ab5473152d11e6a",
   new Entry("androidx.compose.ui.\u017b","9a74bc11aa449989933e2f919ac167f1dccf623916601246cc3b6aa6c82f729a"),
   new Entry("androidx.compose.ui.\u03b7","3db8eef0a6e5d9548f0ffb792a32696628a8485fab4e47c0e1cdae3c15ad1bf1"),
   new Entry("androidx.compose.ui.\u0e18","cc74127b1b63d8a1843de393de8947af45b001e6ca57a73e8ca9cba7149e6866"),
   new Entry("androidx.compose.ui.\u0415","ef24f0f0815ea9cfda2a06d86689565d4afa40c66adb99727efa2985b145d282"),
   new Entry("androidx.compose.ui.\u0395","d0c072dcd36838bc95e895be3884b615420aa16e31d6ffb7457ca6a46d133dec"),
   new Artwork(new Entry(SERVICE+"$updateImageBitmap$2$1","f94798ee5b54c0d6170bba8e417ee008832964d7a0589e5731a47a78231e1018"),
    new Entry(SERVICE,"8b6a7de03fbafc39d2a2694d7984dfc2afc0a2808c74d4315e75e889b3c9e64e"),
    new Entry(SERVICE+"$refreshCurrentCover$1","7818a69ad8bd3780f495288d70f37debf2fab42ccbb832843df1aab0a9b7afcc"),true))
 );
 private static volatile Profile bound;
 static Profile verify(PluginContext context,ClassLoader loader){
  // The same implementation is used on MS, Steam and Linux. Labels are diagnostic data only.
  var result=resolve("SPW "+context.getSpwVersion()+" / "+context.getSpwChannel(),loader);
  // Source lookup during a draw must never have to repeat discovery or ABI checks.
  if(loader==HostCompatibility.class.getClassLoader())bound=result;
  return result;
 }
 private static Profile resolve(String actual,ClassLoader loader){
  String step=CONTROLLER;
  try{
   Entry controller=entry(CONTROLLER,loader);
   step="cover discovery";
   var targets=HostClassDiscovery.current(loader);
   if(targets.playbackReader()==null)throw new IllegalStateException("missing playback bitmap reader");
   Profile selected=null;
   for(var candidate:PROFILES){
    if(!candidate.critical().contains(controller))continue;
    if(selected!=null)throw new IllegalStateException("ambiguous controller profile");
    selected=candidate;
   }
   if(selected!=null && targets.knownShader()
       && selected.critical().stream().anyMatch(e->e.name().equals(targets.playbackReader()))
       && selected.critical().stream().anyMatch(e->e.name().equals(targets.painter()))
       && mismatch(selected.critical().subList(1,selected.critical().size()),loader)==null){
    return new Profile(selected.version(),selected.build(),targets.owner(),targets.caller(),targets.painter(),
      targets.local(),selected.layer(),selected.critical(),selected.playback(),selected.artwork(),false);
   }
   step="structural";
   var layer=HostContract.verify(loader,targets);
   // The optional observer reads private coroutine fields. Only reuse it if its
   // entire publication chain matches. The main cover hooks do not require it.
   Artwork observer=null;
   for(var candidate:PROFILES)if(mismatch(candidate.artwork().entries(),loader)==null){
    if(observer!=null)throw new IllegalStateException("ambiguous artwork observer");
    observer=candidate.artwork();
   }
   var critical=new ArrayList<>(List.of(controller,entry(SHEET.name(),loader),
       entry(targets.playbackReader(),loader),entry(targets.painter(),loader)));
   if(layer!=null){critical.add(layer.painter());critical.add(layer.recorder());}
   return new Profile("detected",layer==null?"structural-shader":"structural-layer",targets.owner(),
       targets.caller(),targets.painter(),targets.local(),layer,List.copyOf(critical),List.of(),observer,true);
  }catch(Exception|LinkageError error){
   throw incompatible(actual,step+" / "+detail(error),error);
  }
 }
 static String detail(Throwable problem){
  StringBuilder message=new StringBuilder();
  for(int i=0;problem!=null && i<4;i++,problem=problem.getCause()){
   if(i!=0)message.append(" / ");
   String value=problem.getMessage();
   if(value==null || problem instanceof java.nio.file.FileSystemException)value=problem.getClass().getSimpleName();
   message.append(value.replace('\n',' ').replace('\r',' '));
  }
  return message.substring(0,Math.min(420,message.length()));
 }
 private static IllegalStateException incompatible(String actual,String detail,Throwable cause){
  return new IllegalStateException("不兼容的宿主接口："+actual+"；"+detail+"。请附上日志中的 HOST_DETECTED 和 HOST_REJECTED 记录。",cause);
 }
 static byte[] bytes(String name,ClassLoader loader)throws IOException{
  try(InputStream in=loader.getResourceAsStream(name.replace('.','/')+".class")){
   if(in==null)throw new FileNotFoundException(name);
   byte[] bytes=in.readNBytes(1024*1024+1);
   if(bytes.length>1024*1024)throw new IOException("oversized class "+name);
   return bytes;
  }
 }
 static Entry entry(String name,ClassLoader loader)throws IOException{
  String binary=name.replace('/','.');
  try{
   return new Entry(binary,HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes(binary,loader))));
  }catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
 }
 private static String mismatch(List<Entry> entries,ClassLoader loader){
  for(Entry entry:entries)try{
   if(!entry.equals(entry(entry.name(),loader)))return entry.name()+" (class fingerprint differs)";
  }catch(Exception e){return entry.name()+" ("+e.getClass().getSimpleName()+")";}
  return null;
 }
 private static final class Detected {static final Profile VALUE=resolve("当前宿主",HostCompatibility.class.getClassLoader());}
 static Profile current(){
  var verified=bound;
  return verified!=null?verified:Detected.VALUE;
 }
}
