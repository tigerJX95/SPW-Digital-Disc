package io.github.tigerjx95.spwcdprobe;

import java.util.*;
import java.util.function.BiFunction;
import javax.swing.UIManager;
import static io.github.tigerjx95.spwcdprobe.BookletQueueTest.item;

/** v1 remains optional. Never publish a partial expansion or dispatch to a replaced service. */
public final class BookletCueBoundaryTest {
 private static final BiFunction<String,Object,Object> OK=(op,input)->true;
 private static void check(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}
 private static BiFunction<String,Object,Object> service(Map<String,?> tracks){
  return (op,input)->Map.of("tracks",tracks,"control",OK);
 }
 private static List<Object> row(long frame,String name,long duration){return List.of(frame,1,name,duration);}
 public static void main(String[] args){
  var one=item("1",1001);var two=item("2",2001);
  var tracks=List.of(one,two);
  var album=JewelCaseBooklet.group(one,tracks,true);
  var start=row(0,"Song",100);
  var both=BookletCue.expand(album,service(Map.of("1",List.of(start),"2",List.of(start))));
  check(both.cue()!=null&&both.rows().size()==2&&both.duration()==200,
      "two discs can both start at frame zero with track 01");
  var filtered=BookletCue.expand(album,service(Map.of("1",List.of(),"2",List.of(start))));
  check(filtered.cue()!=null&&filtered.rows().size()==1&&filtered.rows().getFirst().item()==two&&
      !filtered.albumQueue().index().containsKey("1"),"removed segments stay absent");
  String title="A".repeat(BookletCue.TITLE_LIMIT);
  var aggregate=new ArrayList<List<Object>>();
  for(int i=0;i<=BookletCue.TEXT_LIMIT/BookletCue.TITLE_LIMIT;i++)aggregate.add(row(i,title,1));
  for(Object invalid:List.of("not a track list",List.of(start,row(0,"duplicate",20)),
      Collections.nCopies(BookletCue.SOURCE_LIMIT+1,start),List.of(row(0,title+"X",20)),aggregate,
      List.of(row(0,"too long",Long.MAX_VALUE)))){
   check(BookletCue.expand(album,service(Map.of("1",List.of(start),"2",invalid)))==album,
       "whole album falls back on invalid response");
  }
  var segments=new ArrayList<List<Object>>();
  for(int i=0;i<BookletCue.SOURCE_LIMIT;i++)segments.add(row(i,"ok",1));
  var catalog=new ArrayList<>(tracks);
  var replies=new HashMap<String,List<List<Object>>>();
  int count=BookletCue.ROW_LIMIT/BookletCue.SOURCE_LIMIT;
  for(int i=1;i<=count;i++){
   if(i>2)catalog.add(item(""+i,i*1000+1));
   replies.put(""+i,segments);
  }
  var full=JewelCaseBooklet.group(one,catalog,true);
  check(BookletCue.expand(full,service(replies)).rows().size()==BookletCue.ROW_LIMIT,"inclusive album budget");
  catalog.add(item("extra",1));
  var overflow=JewelCaseBooklet.group(one,catalog,true);
  check(BookletCue.expand(overflow,service(replies))==overflow,"plain rows count towards the album limit");
  BiFunction<String,Object,Object> failed=(op,input)->{throw new IllegalStateException();};
  check(BookletCue.expand(album,failed)==album&&BookletQueue.libraryOrder(tracks,failed)==tracks,
      "provider failures preserve native tracks");
  BiFunction<String,Object,Object> longOrder=(op,input)->Collections.nCopies(300,"1");
  check(BookletQueue.libraryOrder(tracks,longOrder)==tracks,"out-of-budget library reply ignored");
  Object original=UIManager.get(BookletCue.KEY);
  try{
   UIManager.put(BookletCue.KEY,OK);
   var plan=new BookletCue.Plan(OK,OK);
   check(BookletCue.control(plan,"sync","box",one,0),"current service");
   check(!BookletCue.control(new BookletCue.Plan(OK,failed),"sync","box",one,0),"failed callback");
   UIManager.put(BookletCue.KEY,failed);
   check(!BookletCue.control(plan,"play","box",one,0),"detached service");
  }finally{UIManager.put(BookletCue.KEY,original);}
  System.out.println("PASS CUE v1 bounds, filtered sources, duplicate physical start frames, provider replacement");
 }
}
