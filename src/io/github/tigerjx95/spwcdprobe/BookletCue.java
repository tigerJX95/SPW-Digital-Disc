package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.*;
import java.util.function.BiFunction;
import javax.swing.UIManager;

/** Optional, process-local contract. All exchanged values belong to the JDK or Workshop. */
final class BookletCue {
 static final String KEY="spw.cue.support.booklet.v1";
 record Plan(Object service,BiFunction<?,?,?> control){}
 // Keep the v1 wire format. These bounds apply to extra work caused by
 // expansion, never to the native player's library size or on-disk media.
 static final int SOURCE_LIMIT=1024, ROW_LIMIT=8192, TITLE_LIMIT=4096, TEXT_LIMIT=1<<20;
 static Object service(){
  try{return UIManager.get(KEY);}
  catch(RuntimeException|LinkageError unavailable){return null;}
 }
 @SuppressWarnings("unchecked")
 static Object call(Object fn,String verb,Object arg){
  return fn instanceof BiFunction<?,?,?> f?((BiFunction<String,Object,Object>)f).apply(verb,arg):null;
 }
 static JewelCaseBooklet.Album expand(JewelCaseBooklet.Album album,Object service){
  if(service==null||album.rows().size()>ROW_LIMIT)return album;
  try{
   Object response=call(service,"album",album.rows().stream().map(row->List.of(row.item(),row.disc(),row.track())).toList());
   if(!(response instanceof Map<?,?> map)||!(map.get("tracks") instanceof Map<?,?> cues)
       ||!(map.get("control") instanceof BiFunction<?,?,?> control))return album;
   var rows=new ArrayList<JewelCaseBooklet.Row>();
   long total=0;
   int text=0;
   for(var row:album.rows()){
    Object split=cues.get(row.item().getId());
    if(split==null){
     if(rows.size()>=ROW_LIMIT)return album;
     total=Math.addExact(total,row.duration());
     rows.add(row);continue;
    }
    // An empty list means all segments of this source were removed.
    // The same frame or track number on a different physical disc is valid.
    if(!(split instanceof List<?> entries)||entries.size()>SOURCE_LIMIT||entries.size()>ROW_LIMIT-rows.size())return album;
    var frames=new HashSet<Long>();
    for(Object entry:entries){
     if(frames.size()>=SOURCE_LIMIT||rows.size()>=ROW_LIMIT)return album;
     if(!(entry instanceof List<?> v)||v.size()!=4||!(v.get(0) instanceof Long frame)||frame<0
         ||!(v.get(1) instanceof Integer number)||number<=0||!(v.get(2) instanceof String title)
         ||!(v.get(3) instanceof Long duration)||duration<0)return album;
     if(!frames.add(frame)||title.length()>TITLE_LIMIT||title.length()>TEXT_LIMIT-text)return album;
     text+=title.length();
     total=Math.addExact(total,duration);
     rows.add(new JewelCaseBooklet.Row(row.item(),row.disc(),number,frame,title,duration));
    }
   }
   rows.sort(Comparator.comparingInt(JewelCaseBooklet.Row::disc).thenComparingInt(JewelCaseBooklet.Row::track));
   var visible=rows.stream().map(JewelCaseBooklet.Row::item).distinct().toList();
   return new JewelCaseBooklet.Album(album.title(),album.artist(),album.year(),List.copyOf(rows),album.complete(),
       BookletQueue.Playlist.of(visible),album.globalQueue(),new Plan(service,control));
  }catch(RuntimeException|LinkageError unavailable){return album;}
 }
 static boolean control(Plan plan,String verb,String owner,MediaItem item,long frame){
  if(plan==null||plan.service()==null||service()!=plan.service()||item==null||item.getId()==null)return false;
  try{return Boolean.TRUE.equals(call(plan.control(),verb,Map.of("owner",owner,"id",item.getId(),"frame",frame)));}
  catch(RuntimeException|LinkageError unavailable){return false;}
 }
 private BookletCue(){}
}
