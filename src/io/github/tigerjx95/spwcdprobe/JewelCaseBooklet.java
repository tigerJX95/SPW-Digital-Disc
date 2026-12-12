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
import java.util.regex.Pattern;

final class JewelCaseBooklet {
 private static final Pattern DISC_NUMBER=Pattern.compile("[0-9]+$");


 record Key(String title,String artist,int year,Path folder,String unknownPath){}
 static Key key(MediaItem item){
  return new Key(clean(item.getAlbum()),clean(item.getAlbumArtist()),item.getYear(),albumRoot(item.getPath()),
      blank(item.getAlbum())?item.getPath():null);
 }
 record Row(MediaItem item,int disc,int track,long frame,String segmentTitle,long duration){
  Row(MediaItem item,int disc,int track){this(item,disc,track,-1,null,Math.max(0,item.getDuration()));}
  static Row from(MediaItem item){
   // SPW packs disc and track as disc * 1000 + track. Older entries can hold a plain track.
   int number=Math.max(0,item.getNumber());
   int disc=number>=1000?number/1000:discNumber(item.getPath());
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
  Path sourceRoot=albumRoot(current.getPath());
  var unique=new LinkedHashMap<String,Row>();
  for(MediaItem track:library){
   if(track==null||blank(track.getPath())||!track.getReadable()
       ||blank(current.getAlbum())||!sameAlbum(current,sourceRoot,track))continue;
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

 private static boolean sameAlbum(MediaItem current,Path root,MediaItem candidate){
  if(!clean(current.getAlbum()).equals(clean(candidate.getAlbum())))return false;
  if(current.getYear()>0&&candidate.getYear()>0&&current.getYear()!=candidate.getYear())return false;
  Path other=albumRoot(candidate.getPath());
  if(root!=null||other!=null){
   if(!Objects.equals(root,other))return false;
   if(blank(current.getAlbumArtist())||blank(candidate.getAlbumArtist()))return true;
  }
  return !blank(artist(current))&&clean(artist(current)).equals(clean(artist(candidate)));
 }
 private static Path albumRoot(String path){
  Path file=AlbumArtworkDirectory.audioPath(path);
  if(file==null||file.getParent()==null)return null;
  Path parent=file.getParent();
  return FramingAlbumLibrary.isDiscFolder(parent)&&parent.getParent()!=null?parent.getParent():parent;
 }
 private static int discNumber(String path){
  Path file=AlbumArtworkDirectory.audioPath(path);
  if(file==null||file.getParent()==null||!FramingAlbumLibrary.isDiscFolder(file.getParent()))return 1;
  var number=DISC_NUMBER.matcher(file.getParent().getFileName().toString());
  try{return number.find()?Integer.parseInt(number.group()):1;}
  catch(NumberFormatException ignored){return 1;}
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
