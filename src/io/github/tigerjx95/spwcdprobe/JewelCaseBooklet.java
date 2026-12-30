package io.github.tigerjx95.spwcdprobe;


import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.spw.workshop.api.WorkshopApi;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

final class JewelCaseBooklet {
 record Key(String title,String artist,int year,Path folder,String unknownPath){}
 static Key key(MediaItem item){
  return new Key(clean(item.getAlbum()),clean(item.getAlbumArtist()),item.getYear(),albumRoot(item.getPath()),
      blank(item.getAlbum())?item.getPath():null);
 }
 // The host can replace an item in place after a tag edit. Ignore unrelated
 // library flags, which do not change booklet content or playback identity.
 static boolean samePrintedTrack(MediaItem a,MediaItem b){
  return a==b||a!=null&&b!=null&&a.getYear()==b.getYear()&&a.getNumber()==b.getNumber()
      &&a.getDuration()==b.getDuration()&&a.getReadable()==b.getReadable()
      &&Objects.equals(a.getId(),b.getId())&&Objects.equals(a.getTitle(),b.getTitle())
      &&Objects.equals(a.getAlbum(),b.getAlbum())&&Objects.equals(a.getArtist(),b.getArtist())
      &&Objects.equals(a.getAlbumArtist(),b.getAlbumArtist());
 }
 record Row(MediaItem item,int disc,int track,long frame,String segmentTitle,long duration){
  Row(MediaItem item,int disc,int track){this(item,disc,track,-1,null,Math.max(0,item.getDuration()));}
  static Row from(MediaItem item){
   // SPW packs disc and track as disc * 1000 + track. Older entries can hold a plain track.
   int number=Math.max(0,item.getNumber());
   int disc=NumberedDiscArtwork.resolve(item.getPath(),number).disc();
   return new Row(item,disc,number%1000);
  }
  String number(){return track<10?"0"+track:Integer.toString(track);}
  String title(){String name=frame<0?item.getTitle():segmentTitle;return blank(name)?"曲目 "+number():name;}
  boolean matches(MediaItem current,long start){return matches(current)&&(frame<0||frame==start);}
  boolean matches(MediaItem current){
   return current!=null&&Objects.equals(item.getPath(),current.getPath());
  }
 }
 record Album(String title,String artist,int year,List<Row> rows,boolean complete,BookletQueue.Playlist albumQueue,
     BookletQueue.Playlist globalQueue,BookletCue.Plan cue,long duration,int maxTrack){
  Album(String title,String artist,int year,List<Row> rows,boolean complete,BookletQueue.Playlist albumQueue,
      BookletQueue.Playlist globalQueue,BookletCue.Plan cue){
   this(title,artist,year,rows,complete,albumQueue,globalQueue,cue,rows.stream().mapToLong(Row::duration).sum(),
       rows.stream().mapToInt(Row::track).max().orElse(0));
  }
  int pageFor(MediaItem current,int pageSize){return pageFor(current,-1,pageSize);}
  int pageFor(MediaItem current,long frame,int pageSize){
   for(int i=0;i<rows.size();i++)if(rows.get(i).matches(current,frame))return i/pageSize;
   return 0;
  }
 }
 static CompletionStage<Album> load(MediaItem current,Object service){
  if(FramingAlbumLibrary.canReadLibrary()){
   try{
    return WorkshopApi.library().getAllTracks().handleAsync((tracks,error)->{
     if(error!=null||tracks==null)return group(current,List.of(),false);
     var album=group(current,tracks,true);
     var sorted=BookletQueue.libraryOrder(tracks,service);
     album=new Album(album.title(),album.artist(),album.year(),album.rows(),true,album.albumQueue(),
         BookletQueue.Playlist.of(sorted),null);
     return BookletCue.expand(album,service);
    });
   }catch(RuntimeException|LinkageError ignored){}
  }
  return CompletableFuture.completedFuture(group(current,List.of(),false));
 }
 static Album group(MediaItem current,List<MediaItem> library,boolean complete){
  Key target=key(current);
  String sourceArtist=clean(artist(current));
  var unique=new LinkedHashMap<String,Row>();
  // One normalized key for the selected album, even in a large library.
  if(!target.title().isEmpty())for(MediaItem track:library){
   if(track==null||blank(track.getPath())||!track.getReadable()
       ||!sameAlbum(target,sourceArtist,track))continue;
   unique.putIfAbsent(track.getPath(),Row.from(track));
  }
  unique.put(current.getPath(),Row.from(current));
  var rows=new ArrayList<>(unique.values());
  rows.sort(Comparator.comparingInt(Row::disc)
      .thenComparingInt(row->row.track()>0?row.track():Integer.MAX_VALUE)
      .thenComparing(row->row.item().getPath(),String.CASE_INSENSITIVE_ORDER));
  for(int i=0;i<rows.size();i++){
   Row row=rows.get(i);
   if(row.track()==0){
    int next=i>0&&rows.get(i-1).disc()==row.disc()?rows.get(i-1).track()+1:1;
    rows.set(i,new Row(row.item(),row.disc(),next));
   }
  }
  var sources=rows.stream().map(Row::item).toList();
  return new Album(title(current),artist(current),current.getYear(),List.copyOf(rows),complete,
      BookletQueue.Playlist.of(sources),null,null);
 }

 static String spineTitle(Album album,MediaItem current){
  if(album!=null)return album.title();
  return current==null?null:title(current);
 }
 private static String title(MediaItem item){
  if(!blank(item.getAlbum()))return item.getAlbum();
  return blank(item.getTitle())?"曲目":item.getTitle();
 }

 private static boolean sameAlbum(Key target,String sourceArtist,MediaItem candidate){
  if(target.year()>0&&candidate.getYear()>0&&target.year()!=candidate.getYear())return false;
  if(!target.title().equals(clean(candidate.getAlbum())))return false;
  Path root=target.folder();
  Path other=albumRoot(candidate.getPath());
  if(root!=null||other!=null){
   if(!Objects.equals(root,other))return false;
   if(target.artist().isEmpty()||blank(candidate.getAlbumArtist()))return true;
  }
  return !sourceArtist.isEmpty()&&sourceArtist.equals(clean(artist(candidate)));
 }
 static Path albumRoot(String path){
  Path file=AlbumArtworkDirectory.audioPath(path);
  if(file==null||file.getParent()==null)return null;
  Path parent=file.getParent();
  return FramingAlbumLibrary.isDiscFolder(parent)&&parent.getParent()!=null?parent.getParent():parent;
 }
 // Missing tags are only tolerable for two known members of the same
 // currently open booklet. Never make Key.equals() itself fuzzy.
 static boolean sameOpenAlbum(Key from,Key to,String fromId,String toId,Album booklet){
  if(from==null||to==null||from.folder()==null||from.title().isBlank())return false;
  if(from.equals(to))return true;
  if(booklet==null||!booklet.complete()||booklet.albumQueue()==null||blank(fromId)||blank(toId)
      ||!from.folder().equals(to.folder())||!from.title().equals(to.title())
      ||from.year()>0&&to.year()>0&&from.year()!=to.year()
      ||!from.artist().isBlank()&&!to.artist().isBlank()&&!from.artist().equals(to.artist()))return false;
  var ids=booklet.albumQueue().index();
  return ids.containsKey(fromId)&&ids.containsKey(toId);
 }
 static boolean playable(Row row,MediaItem current){
  return row.matches(current)||(!blank(row.item().getId())&&AlbumArtworkDirectory.audioPath(row.item().getPath())!=null);
 }
 static String time(long millis){
  long seconds=Math.max(0,millis)/1000;
  long part=seconds%60;
  return seconds/60+(part<10?":0":":")+part;
 }
 private static boolean blank(String text){return text==null||text.isBlank();}
 private static String value(String text){return text==null?"":text;}
 private static String clean(String text){return value(text).strip().toLowerCase(Locale.ROOT);}
 private static String artist(MediaItem track){
  return blank(track.getAlbumArtist())?value(track.getArtist()):track.getAlbumArtist();
 }
 private JewelCaseBooklet(){}
}
