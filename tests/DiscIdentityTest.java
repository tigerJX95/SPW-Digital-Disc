package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static io.github.tigerjx95.spwcdprobe.LocalDiscServiceTest.*;

/** The same physical source must drive the booklet, decoded art and pending handoff. */
public final class DiscIdentityTest {
 private static MediaItem track(String song,String id,int packed,int year,String artist){
  return new MediaItem("Track","Singer","Collection",artist,song,id,year,"",packed,60000,false,true);
 }
 private static void choose(Path root)throws Exception{
  String named=Files.createFile(root.resolve("Album CD1.wav")).toString();
  String plain=Files.createFile(root.resolve("track.wav")).toString();
  var folder=Files.createDirectory(root.resolve("Disc_02"));
  String sub=Files.createFile(folder.resolve("01.flac")).toString();
  String mixed=Files.createFile(folder.resolve("Album CD1.flac")).toString();
  Files.write(root.resolve("disc1.png"),png(0xff3311aa));
  Files.write(root.resolve("cd2.png"),png(0xff118811));
  Files.write(folder.resolve("disc2.png"),png(0xff118811));
  var selected=new AtomicReference<>(track(named,"A",1001,2003,"Artist"));
  var log=new ArrayList<String>();
  try(var clock=new CurrentPlayback(selected::get);
      var service=LocalDiscService.<Asset>forPlayback(()->clock.latest().disc(),(bytes,w,h)->new Asset(bytes),()->{},log::add)){
   clock.sample();
   var first=clock.latest();
   check(first.discFor(first.item())==first.disc(),"reuse current metadata on the drawing path");
   fresh(service);
   check("disc1.png".equals(service.artworkStatus(named).fileName()),"implicit first disc");
   var stamp=service.drawCaseSource(named,first.disc(),null,true,im->{}).painted();
   selected.set(track(named,"A",2001,2003,"Artist"));
   clock.sample();
   var conflict=clock.latest();
   check(conflict.discFor(first.item()).equals(first.disc()),"CUE hold retains the old source even at the same path");
   check(JewelCaseBooklet.Row.from(conflict.item()).disc()==2&&conflict.disc().conflict(),"tag and filename disagree");
   check(get(service,named)==null,"tag-only correction invalidates old publication before next poll");
   service.requestSource(conflict.disc());
   check(!service.artworkStatus(named).resolved(),"matching path does not authorize stale art");
   var gap=service.drawCaseSource(named,conflict.disc(),stamp,true,im->{throw new AssertionError("conflicting disc");});
   check(!gap.pending()&&gap.painted()==null,"conflict falls through to generated art");
   fresh(service);
   check(service.isResolved(named)&&get(service,named)==null,"no candidate from either inconsistent number");
   Files.write(root.resolve("cd.png"),png(0xff090909));fresh(service);
   check("cd.png".equals(service.artworkStatus(named).fileName()),"generic fallback on conflict");
   for(String path:List.of(plain,sub,mixed)){
    selected.set(track(path,"B",path.equals(plain)?2001:1001,2003,"Artist"));
    clock.sample();fresh(service);
    check(JewelCaseBooklet.Row.from(selected.get()).disc()==2,"tag or explicit directory");
    String expected=path.equals(plain)?"cd2.png":path.equals(sub)?"disc2.png":null;
    check(Objects.equals(service.artworkStatus(path).fileName(),expected),"tag / folder / conflict artwork");
   }
   check(log.stream().anyMatch(s->s.startsWith("LOCAL_CD_NUMBER_CONFLICT"))
       &&log.stream().noneMatch(s->s.contains(root.toString())||s.contains("Album CD1")),"private conflict diagnostics");
  }
 }
 @SuppressWarnings("unchecked")
 private static void bridge(Path root)throws Exception{
  String first=root.resolve("Album CD1.wav").toString(),second=Files.createFile(root.resolve("Album CD2.wav")).toString();
  var a=track(first,"A",1001,2003,"Artist");
  var from=JewelCaseBooklet.key(a);
  var target=new AtomicReference<NumberedDiscArtwork.Source>();
  var source=new CurrentPlayback.Sample(a,true).disc();
  try(var service=LocalDiscService.<Asset>forPlayback(target::get,(bytes,w,h)->new Asset(bytes),()->{},line->{})){
   for(var b:List.of(track(second,"B",1001,0,"Artist"),track(second,"B",1001,2003,""))){
    var book=JewelCaseBooklet.group(a,List.of(a,b),true);
    var incoming=new CurrentPlayback.Sample(b,true);
    boolean same=JewelCaseBooklet.sameOpenAlbum(from,incoming.caseAlbum(),"A","B",book);
    check(same&&JewelCaseBooklet.sameOpenAlbum(incoming.caseAlbum(),from,"B","A",book),"partial tags can bridge in either direction");
    check(!JewelCaseBooklet.sameOpenAlbum(from,incoming.caseAlbum(),"A","B",null)
        &&!JewelCaseBooklet.sameOpenAlbum(from,incoming.caseAlbum(),"Z","B",book)
        &&!JewelCaseBooklet.sameOpenAlbum(from,incoming.caseAlbum(),"A","Z",book),"must have both members");
    for(var outsider:List.of(track(second,"B",1001,2004,"Artist"),track(second,"B",1001,0,"Guest"),
        track(root.resolve("Other/Album CD2.wav").toString(),"B",1001,0,"Artist"))){
     check(!JewelCaseBooklet.sameOpenAlbum(from,JewelCaseBooklet.key(outsider),"A","B",book),"conflicting metadata cannot inherit a stamp");
    }
    target.set(source);fresh(service);
    var prev=service.drawCaseSource(first,source,null,true,v->{});
    var player=new JewelCaseDiscTest.Player();
    ((androidx.compose.runtime.MutableState<JewelCaseBooklet.Album>)JewelCaseHingeTest.value(player.frame,"caseAlbum")).setValue(book);
    var draw=JewelCaseHingeTest.method(player.type,"drawCaseDisc",LocalDiscService.class,String.class,MediaItem.class,LocalDiscService.Draw.class);
    var shown=new AtomicReference<Asset>();
    LocalDiscService.Draw<Asset> paint=shown::set;
    check(draw.invoke(player.frame,service,first,a,paint)==RootRenderer.LocalFace.CUSTOM,"first face painted");
    var initial=shown.getAndSet(null);
    target.set(incoming.disc());service.requestSource(incoming.disc());
    check(draw.invoke(player.frame,service,null,b,paint)==RootRenderer.LocalFace.CUSTOM&&shown.get()==initial,
        "real frame must not blank while awaiting album member");
    var other=track(second,"B",1001,2004,"Artist");
    check(draw.invoke(player.frame,service,null,other,paint)==RootRenderer.LocalFace.PENDING,"no unrelated transfer");
    var pending=service.drawCaseSource(first,incoming.disc(),prev.painted(),same,v->{});
    check(pending.retained()&&!pending.pending()&&pending.painted().equals(prev.painted()),"keep the last painted disc");
    check(!service.isResolved(second)&&get(service,second)==null,"do not republish old art");
    fresh(service);
    check(draw.invoke(player.frame,service,null,b,paint)==RootRenderer.LocalFace.CUSTOM&&shown.get()!=initial,
        "replacement appears with a pending sleeve");
    var replacement=service.drawCaseSource(first,incoming.disc(),prev.painted(),same,v->{});
    check(!replacement.pending()&&!replacement.retained()&&replacement.painted().path().endsWith("cd2.png"),"newly resolved face wins");
   }
  }
 }
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("spw-disc-identity-");
  try{choose(dir);bridge(dir);}
  finally{try(var files=Files.walk(dir)){for(var f:files.sorted(Comparator.reverseOrder()).toList())Files.delete(f);}}
  System.out.println("PASS disc metadata, conflicts, path changes, sparse tags, pending transfer and isolation");
 }
}
