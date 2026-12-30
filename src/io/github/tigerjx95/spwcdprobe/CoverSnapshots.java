package io.github.tigerjx95.spwcdprobe;

import java.lang.ref.WeakReference;
import java.util.Objects;
import org.jetbrains.skia.Shader;
import androidx.compose.ui.graphics.layer.GraphicsLayer;

/** Reuse only after the normal host selection supplies the same live image.
 * Neither the painter nor its native shader is kept alive by this cache. */
final class CoverSnapshots {
 static final int MAX_BYTES=16*1024*1024;
 record Capture(DiscImage image,boolean reused,float hostWidth,float hostHeight){}
 private record Slot(WeakReference<Object> source,float width,float height,DiscImage pixels,int bytes){
  boolean matches(Object key,float w,float h){return source.get()==key&&width==w&&height==h;}
  boolean stale(){var s=source.get();return s instanceof Shader shader?shader.isClosed():!HostCoverBridge.imageReady(s);}
  void release(){pixels.close();}
 }
 // Two slots accommodate the temporary and settled publishers of one track.
 // The budget includes both. Every owner closes its own immutable Bitmap handle.
 private Slot recent,older;
 private String song;
 synchronized void observe(String current){
  if(!Objects.equals(song,current)){clear();song=current;return;}
  if(older!=null&&older.stale()){older.release();older=null;}
  if(recent!=null&&recent.stale()){recent.release();recent=older;older=null;}
 }
 synchronized void clear(){
  if(older!=null)older.release();
  if(recent!=null)recent.release();
  recent=older=null;song=null;
 }
 Capture capture(String track,Shader shader,float width,float height)throws Exception{
  if(shader==null||shader.isClosed())throw new IllegalStateException("No decoded host cover");
  return capture(track,shader,width,height,()->DiscImage.capture(shader,width,height));
 }
 Capture captureLayer(String track,Object painter,GraphicsLayer layer,float width,float height)throws Exception{
  return capture(track,painter,width,height,()->DiscImage.captureLayer(layer,width,height));
 }
 @FunctionalInterface private interface Copy { DiscImage read()throws Exception; }
 private synchronized Capture capture(String track,Object key,float width,float height,Copy copy)throws Exception{
  observe(track);
  if(track==null||track.isBlank())return new Capture(copy.read(),false,width,height);
  if(older!=null&&older.matches(key,width,height)){
   Slot previous=older;older=recent;recent=previous;
  }
  if(recent!=null&&recent.matches(key,width,height)){
   try{return new Capture(recent.pixels().shareCover(),true,width,height);}
   catch(RuntimeException|LinkageError unavailable){clear();song=track;}
  }
  DiscImage image=copy.read();
  try{
   int bytes=image.coverBytes();
   if(bytes>0&&bytes<=MAX_BYTES){
    if(older!=null){older.release();older=null;}
    if(recent!=null&&recent.bytes()>MAX_BYTES-bytes){recent.release();recent=null;}
    var saved=new Slot(new WeakReference<>(key),width,height,image.shareCover(),bytes);
    older=recent;recent=saved;
   }
  }catch(RuntimeException|LinkageError unavailable){/* The newly captured frame still owns its copy. */}
  return new Capture(image,false,width,height);
 }
}
