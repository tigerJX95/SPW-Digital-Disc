package io.github.tigerjx95.spwcdprobe;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import static io.github.tigerjx95.spwcdprobe.LocalDiscServiceTest.*;
import static io.github.tigerjx95.spwcdprobe.LocalDiscFixTest.image;

/** Exercise the actual local image service, including the in-case handoff and the two physical CUE media. */
public final class NumberedDiscArtworkTest {
 private static final int RED=0xffff0000,GREEN=0xff00ff00,BLUE=0xff0000ff;
 private static String audio(Path folder,String marker)throws Exception{
  var base="许慧欣.-.[美丽的爱情 "+marker+"](2003)[WAV]";
  var wav=Files.createFile(folder.resolve(base+".wav"));
  Files.writeString(folder.resolve(base+".cue"),"FILE \""+wav.getFileName()+"\" WAVE\n  TRACK 01 AUDIO\n    INDEX 01 00:00:00\n");
  return wav.toString();
 }
 private static Asset expect(LocalDiscService<Asset> service,String song,String name,int color)throws Exception{
  fresh(service);
  var status=service.artworkStatus(song);
  var asset=get(service,song);
  check(status.resolved()&&Objects.equals(name,status.fileName()),"expected "+name+", got "+status.fileName());
  if(name==null)check(asset==null,"unmatched disc must not borrow pixels");
  else{
   check(asset!=null&&asset.closed==0,"published asset is live");
   int rgb=asset.png.getRGB(20,20);
   for(int shift:new int[]{0,8,16})check(Math.abs(((rgb>>shift)&255)-((color>>shift)&255))<8,"wrong disc color "+name);
  }
  return asset;
 }
 public static void main(String[] args)throws Exception{
  var dir=Files.createTempDirectory("同目录多碟 # ");
  try{exercise(dir);}finally{
   try(var files=Files.walk(dir)){for(var f:files.sorted(Comparator.reverseOrder()).toList())Files.delete(f);}
  }
  System.out.println("PASS numbered WAV/CUE pairs, same-directory CD and DISC, priority, missing disc, cache, case handoff and old subfolders");
 }
 private static void exercise(Path dir)throws Exception{
  var a=audio(dir,"CD1");var b=audio(dir,"CD2");
  var red=image("jpg",RED);var green=image("jpg",GREEN);var blue=image("png",BLUE);
  var one=Files.write(dir.resolve("disc1.jpg"),red);
  var two=Files.write(dir.resolve("disc2.jpg"),green);
  Files.write(dir.resolve("disc10.jpg"),green);
  Files.write(dir.resolve("cover.jpg"),green);Files.write(dir.resolve("back.jpg"),green);
  Files.write(Files.createDirectory(dir.resolve("Artwork")).resolve("cd1.png"),blue);
  var song=new AtomicReference<>(a);
  var now=new AtomicLong(1);
  var assets=new ArrayList<Asset>();var logs=new ArrayList<String>();
  try(var s=new LocalDiscService<Asset>(song::get,(bytes,w,h)->{
   var asset=new Asset(bytes);assets.add(asset);return asset;
  },()->{},logs::add,now::get)){
   var first=expect(s,a,"disc1.jpg",RED);
   var prior=s.drawCaseArtwork(a,a,null,true,v->check(v==first,"first case disc"));
   song.set(b);
   var before=s.drawCaseArtwork(a,b,prior.painted(),true,v->check(v==first,"pre-request face"));
   check(before.retained()&&prior.painted().equals(before.painted()),"bridge the sample before the lookup");
   s.request(b);
   check(s.drawCaseArtwork(a,b,prior.painted(),false,v->{throw new AssertionError("foreign album");}).pending(),
       "same directory alone cannot authorize a numbered mismatch");
   var during=s.drawCaseArtwork(b,b,prior.painted(),true,v->check(v==first,"keep the last drawn disc"));
   check(during.retained()&&!during.pending()&&!s.isResolved(b)&&get(s,b)==null,"a visual bridge is not a publication");
   check(s.drawCaseArtwork(a,b,null,true,v->{throw new AssertionError("unseen disc");}).pending(),"no invented stamp");
   now.addAndGet(LocalDiscService.LOOKUP_WAIT_NANOS);s.resolveSlowLookup(b);
   var expired=s.drawCaseArtwork(b,b,prior.painted(),true,v->{throw new AssertionError("expired");});
   check(!expired.pending()&&expired.painted()==null&&!expired.retained(),
       "slow lookup uses a generated disc instead of an empty tray or an expired numbered image");
   song.set(a);s.request(a);check(expect(s,a,"disc1.jpg",RED)==first,"interrupted change");
   song.set(b);s.request(b);
   var second=expect(s,b,"disc2.jpg",GREEN);
   var next=s.drawCaseArtwork(a,b,prior.painted(),true,v->check(v==second,"switch the case within the same album"));
   check(!next.pending()&&!next.retained(),"numbered art replaced");
   for(int i=0;i<20;i++){
    boolean isA=i%2==0;song.set(isA?a:b);s.request(song.get());
    check(!s.isResolved(song.get())&&get(s,song.get())==null,"no unverified image");
    var previous=next;
    var bridge=s.drawCaseArtwork(null,song.get(),previous.painted(),true,
        v->check(v==(isA?second:first),"pending must show the last painted disc"));
    check(bridge.retained()&&bridge.painted().equals(previous.painted()),"continuous pending frame");
    check(expect(s,song.get(),isA?"disc1.jpg":"disc2.jpg",isA?RED:GREEN)==(isA?first:second),"independent cached images");
    next=s.drawCaseArtwork(null,song.get(),previous.painted(),true,
        v->check(v==(isA?first:second),"new publication wins"));
    check(!next.retained()&&!next.pending()&&next.painted()!=null,"continuous ready frame");
   }
   check(assets.size()==2,"two decodes across twenty switches");
   Files.delete(two);expect(s,b,null,0);
   var empty=s.drawCaseArtwork(b,b,next.painted(),true,v->{throw new AssertionError("deleted image");});
   check(!empty.pending()&&!empty.retained()&&empty.painted()==null,"confirmed missing -> generated");
   Files.write(dir.resolve("cd.png"),blue);expect(s,b,"cd.png",BLUE);
   song.set(a);expect(s,a,"disc1.jpg",RED);
   Files.write(dir.resolve("CD1.JPG"),green);expect(s,a,"CD1.JPG",GREEN);
   s.setOrder(new LocalDiscService.LookupOrder(LocalDiscService.candidateNames("disc.jpg,cd.png"),false));expect(s,a,"disc1.jpg",RED);
   Files.write(one,new byte[]{1});expect(s,a,"CD1.JPG",GREEN);
   Files.delete(dir.resolve("CD1.JPG"));expect(s,a,"cd.png",BLUE);
   Files.delete(dir.resolve("cd.png"));expect(s,a,null,0);
   Files.delete(one);expect(s,a,null,0);
   Files.write(dir.resolve("Cd02.PnG"),blue);
   song.set(Path.of(b).toUri().toString());expect(s,song.get(),"Cd02.PnG",BLUE);
   var three=audio(dir,"Disc 003");
   Files.write(dir.resolve("DISC-3.jpeg"),green);song.set(three);expect(s,three,"DISC-3.jpeg",GREEN);
   for(var text:List.of("01. Track 02 (2003)","VCD2","CD20","CD2x","CD0","CD1 [DISC2]","CD2026")){
    song.set(Files.createFile(dir.resolve(text+".wav")).toString());expect(s,song.get(),null,0);
   }
   var old=Files.createDirectory(dir.resolve("CD1"));
   Files.write(old.resolve("cd.png"),blue);
   song.set(Files.createFile(old.resolve("01.flac")).toString());expect(s,song.get(),"cd.png",BLUE);
   var other=Files.createDirectory(dir.resolve("CD2"));
   Files.write(other.resolve("disc.jpg"),green);
   song.set(Files.createFile(other.resolve("01.flac")).toString());expect(s,song.get(),"disc.jpg",GREEN);
   check(logs.stream().noneMatch(l->l.contains("美丽的爱情")||l.contains(dir.toString())),"diagnostic privacy");
  }
  for(var asset:assets)check(asset.closed==1,"release each decoded allocation once");
 }
}
