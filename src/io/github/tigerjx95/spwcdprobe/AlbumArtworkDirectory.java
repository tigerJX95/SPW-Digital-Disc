package io.github.tigerjx95.spwcdprobe;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.channels.Channels;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.FileTime;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Shared directory identity and bounded reads for artwork beside a track. */
record AlbumArtworkDirectory(Path path,DirectoryIdentity identity,DirectoryStream<Path> stream,
                             SecureDirectoryStream<Path> secure) implements AutoCloseable {
 static AlbumArtworkDirectory open(Path path)throws IOException{
  var identity=DirectoryIdentity.read(path);
  var stream=Files.newDirectoryStream(identity.realPath());
  try{
   SecureDirectoryStream<Path> secure=stream instanceof SecureDirectoryStream<Path> handle?handle:null;
   if(secure!=null){
    var attrs=secure.getFileAttributeView(BasicFileAttributeView.class).readAttributes();
    if(!attrs.isDirectory()||!Objects.equals(identity.fileKey(),attrs.fileKey())
       ||!identity.created().equals(attrs.creationTime()))throw new DirectoryChanged();
   }
   var album=new AlbumArtworkDirectory(path,identity,stream,secure);
   album.verify();return album;
  }catch(IOException|RuntimeException error){
   try{stream.close();}catch(IOException closeError){error.addSuppressed(closeError);}
   throw error;
  }
 }
 Path verifiedPath()throws DirectoryChanged{verify();return identity.realPath();}
 void verify()throws DirectoryChanged{
  try{if(identity.equals(DirectoryIdentity.read(path)))return;}
  catch(IOException|SecurityException ignored){}
  throw new DirectoryChanged();
 }
 boolean directChildOf(Path parent)throws IOException{
  // Check the directory actually opened, including on a later page read.
  return Files.isDirectory(path,NOFOLLOW_LINKS)&&path.getFileName()!=null
      &&identity.realPath().equals(parent.toRealPath().resolve(path.getFileName()));
 }
 Stamp stamp(Path file)throws IOException{
  verify();
  BasicFileAttributes attrs;
  Path name=file.getFileName();
  try{
   attrs=secure==null?Files.readAttributes(identity.realPath().resolve(name),BasicFileAttributes.class,NOFOLLOW_LINKS):
    secure.getFileAttributeView(name,BasicFileAttributeView.class,NOFOLLOW_LINKS).readAttributes();
  }catch(NoSuchFileException missing){verify();return null;}
  verify();
  if(!attrs.isRegularFile())return null;
  return new Stamp(file,identity,attrs.size(),attrs.lastModifiedTime(),attrs.creationTime(),attrs.fileKey());
 }
 byte[] readImage(Path file)throws IOException{
  return readImage(file,DiscArtwork.MAX_BYTES,()->false);
 }
 byte[] readImage(Path file,int maxBytes,BooleanSupplier cancelled)throws IOException{
  var observed=stamp(file);
  if(observed==null)return null;
  if(observed.size()>maxBytes)throw new IOException("image size limit");
  return readImage(observed,cancelled);
 }
 byte[] readImage(Stamp observed,BooleanSupplier cancelled)throws IOException{
  var file=observed.path();
  byte[] bytes;
  try(var input=read(file)){
   if(!observed.equals(stamp(file)))throw new IOException("image changed before reading");
   bytes=DiscArtwork.readImageBytes(input,observed.size(),cancelled);
  }
  if(!observed.equals(stamp(file)))throw new IOException("image changed while decoding");
  return bytes;
 }
 InputStream read(Path file)throws IOException{return Channels.newInputStream(channel(file));}
 java.nio.channels.SeekableByteChannel channel(Path file)throws IOException{
  verify();
  Path name=file.getFileName();
  var flags=Set.<OpenOption>of(StandardOpenOption.READ,NOFOLLOW_LINKS);
  return secure==null?Files.newByteChannel(identity.realPath().resolve(name),flags):secure.newByteChannel(name,flags);
 }
 @Override public void close()throws IOException{stream.close();}
 static final class DirectoryChanged extends IOException {}
 record Stamp(Path path,DirectoryIdentity directory,long size,FileTime modified,FileTime created,Object key) {}

 private record DirectoryIdentity(Path realPath,Object fileKey,FileTime created){
  static DirectoryIdentity read(Path path)throws IOException{
   Path real=path.toRealPath();
   var attrs=Files.readAttributes(real,BasicFileAttributes.class,NOFOLLOW_LINKS);
   if(!attrs.isDirectory())throw new DirectoryChanged();
   return new DirectoryIdentity(real,attrs.fileKey(),attrs.creationTime());
  }
 }

 private static final java.util.regex.Pattern SCHEME=java.util.regex.Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*:");
 static Path audioPath(String song){
  if(song==null||song.isBlank())return null;
  try{
   Path file;
   if(song.regionMatches(true,0,"file:",0,5))file=fileUrl(song);
   else{
    boolean drive=song.length()>2&&Character.isLetter(song.charAt(0))&&song.charAt(1)==':'&&(song.charAt(2)=='\\'||song.charAt(2)=='/');
    // Test only the prefix. Never let a line break in a URI turn it into a local path.
    if(!drive&&song.indexOf(':')>=0&&SCHEME.matcher(song).lookingAt())return null;
    file=Paths.get(song);
   }
   return file.toAbsolutePath().normalize();
  }catch(Exception e){return null;}
 }
 private static Path fileUrl(String value)throws java.net.URISyntaxException{
  URI uri;
  try{uri=new URI(value);if(uri.getQuery()!=null||uri.getFragment()!=null)throw new java.net.URISyntaxException(value,"raw URL");}
  catch(java.net.URISyntaxException raw){
   String rest=value.substring(5),authority=null;
   if(rest.startsWith("//")){
    rest=rest.substring(2);int slash=rest.indexOf('/');if(slash<0)throw raw;
    authority=rest.substring(0,slash);if(authority.isEmpty())authority=null;rest=rest.substring(slash);
   }
   uri=new URI("file",authority,rest,null);
  }
  return Paths.get(uri);
 }
}
