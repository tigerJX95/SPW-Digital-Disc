package io.github.tigerjx95.spwcdprobe;

import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Base64;
import java.util.function.Function;

/** Observes a logical CUE segment independently of the physical audio path. */
final class CuePlaybackTrack {
 static final String PROPERTY="spw.cue.support.playback.segment.v1";
 static final String ARTISTS_PROPERTY="spw.cue.support.playback.artists.v1";
 private String audio,digest;
 private Long startFrame;
 private String lastMarker,lastArtists;
 private Segment cachedSegment;

 record Segment(long startFrame,String artist,String albumArtist){}

 /** The queue can briefly report no physical item while switching CUE entries. */
 static final class MediaHandoff<T> {
  static final long HOLD_NS=80_000_000L;
  private final CuePlaybackTrack cue=new CuePlaybackTrack();
  private final Function<? super T,String> pathOf;
  private record Last<T>(T item,String path,long seenAt){}
  private volatile Last<T> last;

  MediaHandoff(Function<? super T,String> pathOf){this.pathOf=pathOf;}

  // Only the UI observers update the baseline. The drawing and image worker
  // may read it, but a retained sample never extends the deadline.
  T observe(T current,String marker,long now){
   String path=path(current);
   if(!hasPath(path))return retained(current,now);
   if(cue.segment(path,marker,null)!=null)last=new Last<>(current,path,now);
   else{
    var previous=last;
    if(previous!=null&&!previous.path().equals(path))last=null;
   }
   return current;
  }
  T visible(T current,long now){return hasPath(path(current))?current:retained(current,now);}
  private T retained(T current,long now){
   var previous=last;
   return previous!=null&&now-previous.seenAt()<HOLD_NS?previous.item():current;
  }
  void reset(){last=null;cue.reset();}
  private String path(T item){return item==null?null:pathOf.apply(item);}
  private static boolean hasPath(String path){return path!=null&&!path.isBlank();}
 }

 static String snapshot(){
  return property(PROPERTY);
 }
 static String artistSnapshot(){return property(ARTISTS_PROPERTY);}
 private static String property(String key){
  try{return System.getProperty(key);}
  catch(SecurityException unavailable){return null;}
 }

 private void select(String path){
  if(!Objects.equals(audio,path)){
   reset();
   audio=path;
   digest=path==null?null:fingerprint(path);
  }
 }

 boolean changed(String path,String snapshot){
  select(path);
  Long frame=read(snapshot);
  if(frame==null)return false; // Keep the baseline through temporary CUE refreshes.
  boolean changed=startFrame!=null&&!startFrame.equals(frame);
  startFrame=frame;
  return changed;
 }

 void reset(){audio=digest=lastMarker=lastArtists=null;startFrame=null;cachedSegment=null;}
 // Last logical selection accepted by the playback observer, independent
 // of the marker that might have just changed between a paint and a hide.
 long observedFrame(String path){
  return startFrame!=null&&Objects.equals(audio,path)?startFrame:-1L;
 }

 Segment segment(String path,String marker,String artists){
  select(path);
  if(Objects.equals(marker,lastMarker)&&Objects.equals(artists,lastArtists))return cachedSegment;
  lastMarker=marker; lastArtists=artists;
  Long frame=read(marker);
  if(frame==null)return cachedSegment=null;
  String artist=null,album=null;
  // Entries belong to a single logical segment and publisher, including when
  // the physical file stays the same or the two properties update separately.
  if(artists!=null&&artists.length()<=2300&&artists.startsWith(marker+":")){
   int separator=artists.indexOf(':',marker.length()+1);
   if(separator>=0){
    artist=decodeArtist(artists.substring(marker.length()+1,separator));
    album=decodeArtist(artists.substring(separator+1));
   }
  }
  return cachedSegment=new Segment(frame,artist,album);
 }

 private static String decodeArtist(String encoded){
  if(encoded.isEmpty()||encoded.length()>1024)return null;
  try{
   byte[] utf8=Base64.getUrlDecoder().decode(encoded);
   String name=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(utf8)).toString();
   return name.isBlank()||name.length()>256?null:name.strip();
  }catch(IllegalArgumentException|CharacterCodingException invalid){return null;}
 }

 private Long read(String snapshot){
  if(digest==null||snapshot==null||snapshot.length()>128||snapshot.length()<=65
      ||snapshot.charAt(64)!=':'||!snapshot.startsWith(digest))return null;
  int end=snapshot.indexOf(':',65);
  if(end<=65)return null;
  try{
   long frame=Long.parseLong(snapshot,65,end,10);
   return frame<0?null:frame;
  }catch(NumberFormatException invalid){return null;}
 }

 private static String fingerprint(String path){
  try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(path.getBytes(StandardCharsets.UTF_8)));}
  catch(NoSuchAlgorithmException unavailable){return null;}
 }
}
