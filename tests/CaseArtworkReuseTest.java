package io.github.tigerjx95.spwcdprobe;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.jetbrains.skia.*;
import static io.github.tigerjx95.spwcdprobe.FlacPicturesTest.*;
import static io.github.tigerjx95.spwcdprobe.RearArtworkCache.Source.*;
import static io.github.tigerjx95.spwcdprobe.OwnedCoverTest.check;

/** Real host painters, independent native handles and validated disk reads. */
public final class CaseArtworkReuseTest {
 static AutoCloseable painter(int w,int h,int alpha)throws Exception{
  try(Bitmap b=new Bitmap()){
   check(b.allocN32Pixels(w,h,false),"cover bitmap");
   b.erase(alpha<<24|0xcb5a73);
   try(Canvas c=new Canvas(b,new SurfaceProps());Paint p=new Paint()){
    p.setColor(0xae476abd);p.setAntiAlias(true);
    c.drawCircle(.51f*w,.42f*h,.34f*Math.min(w,h),p);
   }
   var ctor=Class.forName(HostCompatibility.current().painter()).getDeclaredConstructor(Bitmap.class);
   ctor.setAccessible(true);return (AutoCloseable)ctor.newInstance(b);
  }
 }
 private static Shader shader(Object host)throws Exception{
  var m=HostCoverBridge.class.getDeclaredMethod("readyShader",Object.class);
  m.setAccessible(true);return (Shader)m.invoke(null,host);
 }
 private static Bitmap bitmap(DiscImage image)throws Exception{
  return (Bitmap)OwnedCoverTest.field(DiscImage.class,"nativeBitmap").get(image);
 }
 private static byte[] pixels(Bitmap b){return b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0);}
 private static void covers()throws Exception{
  CoverSnapshots cache=new CoverSnapshots();
  try{
   for(int[] dim:new int[][]{{1,1,0},{117,298,5},{511,333,128},{1000,1000,255},{3000,1325,165},{4000,4000,0}}){
    int w=dim[0],h=dim[1];
    try(var host=painter(w,h,dim[2])){
     float scale=Math.min(1,2048f/Math.max(w,h));
     int x=Math.round(scale*w),y=Math.round(scale*h);
     try(Surface s=Surface.Companion.makeRasterN32Premul(x,y);Paint p=new Paint()){
      var c=s.getCanvas();c.scale(x/(float)w,y/(float)h);p.setShader(shader(host));
      c.drawRect(new Rect(0,0,w,h),p);
      var first=HostCoverBridge.capture(host,cache,"song");
      check(!first.reused(),"fresh shader cannot be a hit");
      int id;
      try(var old=s.makeImageSnapshot();var original=Bitmap.Companion.makeFromImage(old);var image=first.image()){
       var actual=bitmap(image);id=actual.getGenerationId();
       check(actual.isImmutable()&&Arrays.equals(pixels(original),pixels(actual)),"capture changed pixels "+w);
      }
      var again=HostCoverBridge.capture(host,cache,"song");
      try(var second=again.image()){
       check(again.reused()&&id==bitmap(second).getGenerationId(),"reuse same immutable pixels");
       cache.clear();
       check(bitmap(second).getGenerationId()==id&&!bitmap(second).isClosed(),"display owns a separate live handle");
      }
     }
    }
   }
   try(var a=painter(252,190,255);var b=painter(252,190,128);var c=painter(252,190,44)){
    check(!hit(a,"a",cache)&&!hit(b,"a",cache)&&hit(a,"a",cache),"temporary then settled painters");
    check(!hit(c,"a",cache)&&hit(a,"a",cache)&&!hit(b,"a",cache),"two-slot LRU");
    check(!hit(b,"b",cache)&&hit(b,"b",cache),"track boundary");
    try(var change=cache.capture("b",shader(b),250,194).image()){
     check(bitmap(change).getWidth()==250,"intrinsic size change");
    }
    cache.observe(null);check(!hit(a,"a",cache),"no-media invalidation");
    check(!hit(b,null,cache)&&!hit(b,null,cache),"unknown song always bypasses");
   }
   var disposed=painter(400,400,255);
   try(disposed){check(!hit(disposed,"c",cache),"first capture before disposal");}
   try{hit(disposed,"c",cache);throw new AssertionError("disposed painter accepted");}
   catch(IllegalStateException expected){}
   cache.observe("c");
   try(var big=painter(2048,2048,255);var small=painter(20,20,255)){
    check(!hit(big,"x",cache)&&hit(big,"x",cache)&&!hit(small,"x",cache)&&!hit(big,"x",cache),"combined byte budget");
   }
  }finally{cache.clear();cache.clear();}
  System.out.println("PASS six exact cover captures, alpha, shared pixels, live ownership, stale shader, identity, LRU and byte limits");
 }
 private static boolean hit(Object host,String track,CoverSnapshots cache)throws Exception{
  var copy=HostCoverBridge.capture(host,cache,track);
  try(var image=copy.image()){check(!bitmap(image).isClosed(),"closed bitmap");return copy.reused();}
 }
 private static void backs()throws Exception{
  Path root=Files.createTempDirectory("spw-back");
  var cache=new RearArtworkCache();
  var cd=Files.createDirectory(root.resolve("CD1"));var other=Files.createDirectory(root.resolve("CD2"));
  var a=cd.resolve("a.flac");var b=cd.resolve("b.flac");
  try{
   flac(a,picture(4,pngWidth(52)));flac(b,picture(4,pngWidth(48)));
   var first=cache.read(cd,a,null,()->false);
   check(first.source()==DECODE&&first.pixels().width()==52,"embedded source");
   check(cache.read(cd,a,null,()->false).source()==DECODE,"unpublished work cannot populate cache");
   cache.installed(first);
   check(cache.read(cd,a,first.stamp(),()->false).source()==CURRENT,"live renderer can retain its image");
   var again=cache.read(cd,a,null,()->false);
   check(again.source()==REUSE&&again.pixels()==first.pixels(),"reuse bytes across renderers");
   check(cache.read(cd,b,null,()->false).pixels().width()==48,"do not mix different FLACs");
   var child=cd.resolve("back.png");Files.write(child,pngWidth(65));
   var side=cache.read(cd,a,null,()->false);check(side.pixels().width()==65,"external overrides embedded");
   cache.installed(side);
   var parent=root.resolve("back.png");Files.write(parent,pngWidth(75));
   var shared=cache.read(cd,a,null,()->false);check(shared.pixels().width()==75,"higher priority album cover");
   cache.installed(shared);
   check(cache.read(other,null,null,()->false).pixels()==shared.pixels(),"album parent across discs");
   Files.write(parent,pngWidth(84));
   check(cache.read(other,null,null,()->false).pixels().width()==84,"replacement invalidates cache");
   Files.delete(parent);
   check(cache.read(other,null,null,()->false).source()==ABSENT,"deleted source cannot leak into a new presentation");
   check(cache.read(cd,a,null,()->true)==null,"cancellation");
   check(cache.read(cd,a,null,()->false).pixels().width()==65,"restore next eligible source");
   cache.clear();
   check(cache.read(cd,a,null,()->false).source()==DECODE,"disabled plugin cannot retain previous pixels");
  }finally{
   cache.clear();
   try(var files=Files.walk(root)){for(var file:files.sorted(java.util.Comparator.reverseOrder()).toList())Files.delete(file);}
  }
  System.out.println("PASS validated back cover reuse, external and embedded priority, different discs, replacement, deletion and cancellation");
 }
 public static void main(String[] args)throws Exception{covers();backs();}
}
