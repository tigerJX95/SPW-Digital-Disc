package io.github.tigerjx95.spwcdprobe;

import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Base64;

/** Observes a logical CUE segment independently of the physical audio path. */
final class CuePlaybackTrack {
 static final String PROPERTY="spw.cue.support.playback.segment.v1";
 static final String ARTISTS_PROPERTY="spw.cue.support.playback.artists.v1";
 private String audio,digest;
 private Long startFrame;
 private String lastMarker,lastArtists;
 private Segment cachedSegment;

 record Segment(long startFrame,String artist,String albumArtist){}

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
