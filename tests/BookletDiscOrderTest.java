package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BiFunction;

import static io.github.tigerjx95.spwcdprobe.LocalDiscServiceTest.check;

/** Physical disc identity is settled before CUE expansion, including a one-track bonus disc. */
public final class BookletDiscOrderTest {
 private static MediaItem media(String id,String name,int number){
  return new MediaItem("Untitled","Artist","Collection","Artist",name,id,2003,"",number,60000,false,true);
 }
 private static void disc(String path,int tag,int expected){
  var row=JewelCaseBooklet.Row.from(media("id",path,tag));
  check(row.disc()==expected&&row.track()==tag%1000,"unexpected disc "+row.disc()+" for "+path+" tag "+tag);
 }
 static void verify(MediaItem one,MediaItem two,List<List<Object>> a,List<List<Object>> b){
  var album=JewelCaseBooklet.group(two,List.of(two,one),true);
  var tracks=Map.of(one.getId(),a,two.getId(),b);
  var request=new ArrayList<Object>();
  BiFunction<String,Object,Object> service=(verb,arg)->{
   check(verb.equals("album"),"unexpected operation");
   request.add(arg);
   return Map.of("tracks",tracks,"control",(BiFunction<String,Object,Object>)(op,input)->true);
  };
  var expanded=BookletCue.expand(album,service);
  var rows=expanded.rows();
  check(rows.size()==11,"preserve 10 + 1 entries");
  for(int i=0;i<10;i++){
   var row=rows.get(i);
   check(row.disc()==1&&row.track()==i+1&&row.item()==one,"CD1 track "+(i+1)+" misplaced");
   check(row.title().equals(a.get(i).get(2)),"title");
  }
  var bonus=rows.getLast();
  check(bonus.disc()==2&&bonus.number().equals("01")&&bonus.item()==two,"bonus disc");
  check(bonus.title().equals(b.getFirst().get(2))&&Long.valueOf(bonus.duration()).equals(b.getFirst().get(3)),"bonus duration");
  check(!rows.getFirst().matches(two,bonus.frame())&&bonus.matches(two,bonus.frame()),"same track and frame must not collide");
  check(expanded.pageFor(two,bonus.frame(),10)==1&&expanded.pageFor(one,rows.getFirst().frame(),10)==0,"follow across pages");
  check(expanded.albumQueue().index().equals(Map.of(one.getId(),0,two.getId(),1)),"album queue");
  check(expanded.duration()==rows.stream().mapToLong(JewelCaseBooklet.Row::duration).sum(),"duration");
  check(JewelCaseRenderer.TrackLayout.of(expanded,11).discWidth()>0,"disc column");
  check(request.equals(List.of(List.of(List.of(one,1,1),List.of(two,2,1)))),"ordered CUE request");
 }
 public static void main(String[] args){
  var a=new ArrayList<List<Object>>();
  for(int i=1;i<=10;i++)a.add(List.of((i-1)*4500L,i,i==4?"Bonus":"Song "+i,60000L));
  for(int tag:new int[]{0,1,1000,1001}){
   var one=media("one","/music/[Album CD1](2003)[WAV].wav",tag);
   var two=media("two","/music/[Album CD2](2003)[WAV].wav",tag);
   verify(one,two,a,List.of(List.of(0L,1,"Bonus",59000L)));
   check(JewelCaseRenderer.TrackLayout.of(JewelCaseBooklet.group(one,List.of(one),true),11).discWidth()==0,
       "one disc keeps the old title width");
  }
  disc("/music/Disc-003.flac",0,3);
  disc(Path.of("/music/[Album Disk 02].wav").toUri().toString(),1007,2);
  disc("/music/CD2/01.flac",1,2);
  disc("/music/CD2/01.flac",1001,2);
  disc("/music/10 Song (2003).wav",2001,2);
  disc("/music/11 Song (2003).wav",11,1);
  disc("/music/01 - CD2x.flac",1,1);
  disc("/music/CD1 Disk2.flac",1,1);
  disc("https://example.invalid/CD3.flac",1,1);
  System.out.println("PASS 10+1 CUE rows, duplicate titles and track 01, album queue, highlight, pages, tags, paths and URI");
 }
}
