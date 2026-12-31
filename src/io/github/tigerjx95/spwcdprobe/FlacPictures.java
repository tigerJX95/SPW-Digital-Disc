package io.github.tigerjx95.spwcdprobe;

import io.github.tigerjx95.spwcdprobe.AlbumArtworkDirectory.Stamp;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Worker-only FLAC PICTURE index (RFC 9639 §8.8). Cache immutable offsets,
 * never compressed payloads, decoded images, or open music files. */
final class FlacPictures {
 static final int FRONT=3, BACK=4, INSERT=5, DISC=6;
 private static final int OTHER=0, LEAD_ARTIST=7, ILLUSTRATION=18, PUBLISHER_LOGO=20;
 private static final int MAX_BLOCKS=2048, MAX_PER_TYPE=128, MAX_INDEXES=8;
 private static final long MAX_METADATA=512L<<20;
 private static final Map<Stamp,List<Picture>> indexes=new LinkedHashMap<>(16,.75f,true);
 private FlacPictures(){}
 static boolean supports(Path path){
  if(path==null||path.getFileName()==null)return false;
  String name=path.getFileName().toString();
  return name.regionMatches(true,name.length()-5,".flac",0,5);
 }

 record Picture(Stamp source,int type,long offset,int length){
  byte[] read(BooleanSupplier stale)throws IOException{
   check(stale);
   try(var album=AlbumArtworkDirectory.open(source.path().getParent())){
    verify(album,source);
    byte[] data=new byte[length];
    try(var channel=album.channel(source.path())){
     verify(album,source);
     channel.position(offset);
     ByteBuffer out=ByteBuffer.wrap(data);
     while(out.hasRemaining()){
      check(stale);
      out.limit(Math.min(data.length,out.position()+65536));
      if(channel.read(out)<=0)throw new IOException("short picture");
      out.limit(data.length);
     }
     verify(album,source);
    }
    check(stale);
    DiscArtwork.validateSignature(data);
    return data;
   }
  }
 }

 // RFC 9639 table 13. Include publisher/studio logos with the extras.
 // File icons (1,2) and band/artist logos (19) stay out of the booklet.
 private static boolean extra(int type){
  return type==OTHER||(type>=LEAD_ARTIST&&type<=ILLUSTRATION)||type==PUBLISHER_LOGO;
 }
 static List<Picture> booklet(Path audio,BooleanSupplier stale){
  return indexed(audio,stale).stream().filter(p->p.type()==INSERT||extra(p.type())).toList();
 }
 static List<Picture> find(Path audio,int type,BooleanSupplier stale){
  return matching(indexed(audio,stale),type);
 }
 private static List<Picture> indexed(Path audio,BooleanSupplier stale){
  if(!supports(audio)||audio.getParent()==null||stale.getAsBoolean())return List.of();
  try(var album=AlbumArtworkDirectory.open(audio.getParent())){
   return indexed(album,album.stamp(audio),stale);
  }catch(IOException|RuntimeException unavailable){return List.of();}
 }
 static List<Picture> find(AlbumArtworkDirectory album,Stamp stamp,int type,BooleanSupplier stale)throws IOException{
  return matching(indexed(album,stamp,stale),type);
 }
 private static List<Picture> indexed(AlbumArtworkDirectory album,Stamp stamp,BooleanSupplier stale)throws IOException{
  if(stamp==null||!supports(stamp.path())||stamp.size()<42)return List.of();
  check(stale);
  List<Picture> all;
  synchronized(indexes){all=indexes.get(stamp);}
  if(all==null){
   try(var channel=album.channel(stamp.path())){
    verify(album,stamp);
    all=index(channel,stamp,stale);
    verify(album,stamp);
   }
   check(stale);
   synchronized(indexes){
    indexes.put(stamp,all);
    if(indexes.size()>MAX_INDEXES)indexes.remove(indexes.keySet().iterator().next());
   }
  }
  return all;
 }
 private static List<Picture> matching(List<Picture> all,int type){
  if(all.isEmpty())return all;
  List<Picture> matches=null;
  for(var pic:all)if(pic.type()==type){
   if(matches==null)matches=new ArrayList<>();
   matches.add(pic);
  }
  return matches==null?List.of():List.copyOf(matches);
 }
 private static void verify(AlbumArtworkDirectory album,Stamp expected)throws IOException{
  if(!expected.equals(album.stamp(expected.path())))throw new IOException("audio changed");
 }
 private static void check(BooleanSupplier stale)throws InterruptedIOException{
  if(stale.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
 }

 private static List<Picture> index(SeekableByteChannel channel,Stamp stamp,BooleanSupplier stale)throws IOException{
  var scratch=ByteBuffer.allocate(80);
  if(read(channel,0,scratch,4).getInt()!=0x664c6143)return List.of();
  long pos=4;
  var items=new ArrayList<Picture>();
  var extras=new ArrayList<Picture>();
  int[] count=new int[DISC+1];
  for(int n=0;n<MAX_BLOCKS;n++){
   check(stale);
   if(pos+4>stamp.size())return List.of();
   int header=read(channel,pos,scratch,4).getInt();
   int block=header>>>24&127,size=header&0xffffff;
   pos+=4;
   long end=pos+size;
   if(end>stamp.size()||end>MAX_METADATA||block==127||
      (n==0?(block!=0||size!=34):block==0))return List.of();
   if(block==6&&size>=32){
    var pic=picture(channel,scratch,stamp,pos,end);
    if(pic!=null){
     if(extra(pic.type())){
      if(extras.size()<MAX_PER_TYPE)extras.add(pic);
     }else if(count[pic.type()]<MAX_PER_TYPE){
      count[pic.type()]++;items.add(pic);
     }
    }
   }
   if(header<0){
    // Even a late liner note has priority over earlier extras. Both
    // groups retain file order and share the original 128-page budget.
    int room=MAX_PER_TYPE-count[INSERT];
    items.addAll(extras.subList(0,Math.min(room,extras.size())));
    return List.copyOf(items);
   }
   // Seek over padding, comments, and all unrelated pictures without reading their bytes.
   pos=end;
  }
  return List.of();
 }
 private static Picture picture(SeekableByteChannel channel,ByteBuffer b,Stamp stamp,long pos,long end)throws IOException{
  read(channel,pos,b,8);
  int type=b.getInt(),mime=b.getInt();
  if((!extra(type)&&(type<FRONT||type>DISC))||mime<0||mime>64||pos+32+mime>end)return null;
  read(channel,pos+8,b,mime+4);
  var media=new String(b.array(),0,mime,StandardCharsets.US_ASCII);
  // Linked images ("-->") are never followed. Validate the actual file separately.
  if(!media.isEmpty()&&!media.equalsIgnoreCase("image/png")&&!media.equalsIgnoreCase("image/jpeg")
      &&!media.equalsIgnoreCase("image/jpg"))return null;
  long description=Integer.toUnsignedLong(b.getInt(mime));
  long data=pos+32+mime+description;
  if(data>end)return null;
  // Width, height, depth and palette are informational, never allocation sizes.
  int bytes=read(channel,data-4,b,4).getInt();
  if(bytes<24||bytes>DiscArtwork.MAX_BYTES||bytes!=end-data)return null;
  return new Picture(stamp,type,data,bytes);
 }
 private static ByteBuffer read(SeekableByteChannel channel,long pos,ByteBuffer b,int length)throws IOException{
  channel.position(pos);
  b.clear().limit(length);
  while(b.hasRemaining())if(channel.read(b)<=0)throw new IOException("short FLAC metadata");
  return b.flip();
 }
}
