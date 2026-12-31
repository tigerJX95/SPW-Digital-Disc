package io.github.tigerjx95.spwcdprobe;

import java.awt.image.BufferedImage;
import java.awt.RenderingHints;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Optional printed inserts. Only the worker visits disk or creates a raster.
 * Selection, publication and the two retained pages belong to the UI thread. */
final class BookletScans<T extends AutoCloseable> {
 static final int PAGE_LIMIT=128, EDGE=1280;
 // One optional detail raster, requested only after a zoom. Cap each large
 // temporary buffer at one eighth of the heap, even in a small host.
 static final int DETAIL_EDGE=(int)Math.min(4096,Math.sqrt(Runtime.getRuntime().maxMemory()/32d));
 private static final Pattern NUMBERED=Pattern.compile("(?:booklet|内页)[ _.-]*[0-9]*",Pattern.CASE_INSENSITIVE);
 record View<T>(T image,int width,int height,int page,int target,int count,String label,
     BookletViewport focus,T detail,int unavailable){
  View(T image,int width,int height,int page,int target,int count,String label,BookletViewport focus,T detail){
   this(image,width,height,page,target,count,label,focus,detail,-1);
  }
  View(T image,int width,int height,int page,int target,int count,String label){
   this(image,width,height,page,target,count,label,BookletViewport.FIT,null);
  }
  // The preview is also the page identity. A sharper raster must not move
  // the controls or interrupt a drag already in progress.
  View<T> controls(){
   return focus.enlarged()?new View<>(image,width,height,page,target,count,label,BookletViewport.FIT,null,unavailable):this;
  }
  boolean sameControls(View<?> previous){
   return previous!=null&&image==previous.image()&&page==previous.page()
       &&target==previous.target()&&count==previous.count()&&unavailable==previous.unavailable();
  }
  boolean reading(){return image!=null;}
  boolean busy(){return target!=page;}
  boolean canTurn(int step){return reading()&&target+step>=0&&target+step<count;}
  String action(){return reading()?JewelCaseRenderer.Sheet.TRACKS.label:"专辑内页";}
 }
 record Page(Path base,Path folder,Path name,FlacPictures.Picture picture){
  Page(Path base,Path folder,Path name){this(base,folder,name,null);}
 }
 private record Loaded<T extends AutoCloseable>(Page page,T image,int width,int height,
     int sourceEdge,AlbumArtworkDirectory.Stamp stamp){}
 private record Result<T extends AutoCloseable>(List<Page> files,Loaded<T> loaded,boolean shared){}
 interface Factory<T>{
  T create(int width,int height,byte[] pixels);
  default T decodeDetail(int width,int height,byte[] encoded){return null;}
 }
 private final Executor worker,ui;
 private final Factory<T> factory;
 private final Consumer<View<T>> publish;
 private List<Page> files=List.of();
 private Loaded<T> current,previous,detail;
 private BookletViewport focus=BookletViewport.FIT;
 private boolean detailRequested;
 private String label;
 private int shown,target,unavailable=-1;
 private boolean reading,shared,active,exact;
 private volatile long revision;
 private Runnable waiting;

 BookletScans(Executor worker,Executor ui,Factory<T> factory,Consumer<View<T>> publish){
  this.worker=worker;this.ui=ui;this.factory=factory;this.publish=publish;
 }

 boolean shared(){return shared;}
 // The booklet key has already mapped numbered discs to their album root.
 // Reuse that path even if individual WAV files carry different or empty tags.
 boolean usesSharedRoot(Path root){
  return shared&&current!=null&&current.page().base().equals(root);
 }
 boolean external(){return current!=null&&current.page().picture()==null;}
 void discover(Path directory){discover(directory,null);}
 void discover(Path directory,Path audio){
  clear();
  if(directory!=null)enqueue(directory,audio,null);
 }
 void clear(){
  cancel();
  resetFocus();
  files=List.of();shared=reading=false;shown=target=0;
  if(current!=null)publish.accept(null);
  release(current);release(previous);current=previous=null;
 }
 private void cancel(){
  revision++;waiting=null;target=shown;exact=false;unavailable=-1;
  if(detail==null)detailRequested=false;
 }
 private void resetFocus(){
  focus=BookletViewport.FIT;
  release(detail);detail=null;detailRequested=false;
 }
 private boolean accepts(Object page){
  return reading&&current!=null&&current.image()==page&&shown==target;
 }
 void wheel(Object page,float x,float y,float delta){
  if(accepts(page))move(focus.wheel(current.width(),current.height(),x,y,delta));
 }
 void magnify(Object page,float x,float y){
  if(accepts(page))move(focus.toggle(current.width(),current.height(),x,y));
 }
 void drag(Object page,float dx,float dy){
  if(accepts(page))move(focus.drag(current.width(),current.height(),dx,dy));
 }
 private void move(BookletViewport next){
  if(next==focus)return;
  focus=next;
  if(!focus.enlarged()){cancel();resetFocus();}
  repaint();
  resumeDetail();
 }
 // A pending page change cancels the original request. Returning to the same
 // crop must also restore its quality, even if the pointer no longer moves.
 void resumeDetail(){
  if(reading&&shown==target&&focus.enlarged()&&!detailRequested&&current.sourceEdge()>EDGE&&DETAIL_EDGE>EDGE){
   detailRequested=true;
   enqueue(null,null,current.page(),current);
  }
 }
 // Return true when first-page discovery must restart after the transition.
 boolean stopTurning(){
  if(current==null&&active){cancel();return true;}
  if(target!=shown||unavailable>=0){cancel();update();}
  else if(active&&detailRequested&&detail==null)cancel();
  return false;
 }
 void toggle(){
  if(current==null)return;
  cancel();resetFocus();reading=!reading;update();
 }
 void turn(int step){
  if(!reading||Math.abs(step)!=1)return;
  int next=target+step;
  if(next<0||next>=files.size())return;
  cancel();target=next;
  select();
 }
 // Zero-based, just like shown/target. A menu belongs to one preview.
 // A second choice can supersede a pending decode before it publishes.
 void jump(Object page,int index){
  if(!reading||current==null||page!=current.image()||index<0||index>=files.size())return;
  if(index==target&&(exact||index==shown&&unavailable<0))return;
  cancel();target=index;exact=target!=shown;
  select();
 }
 private void select(){
  if(target!=shown){
   Page file=files.get(target);
   if(previous!=null&&previous.page().equals(file)){
    resetFocus();
    var restored=previous;previous=current;current=restored;shown=target;exact=false;
   }else enqueue(null,null,file);
  }
  update();
  if(target==shown)resumeDetail();
 }
 private void update(){
  label=(shown+1)+" / "+files.size()+(target==shown?"":" …");
  repaint();
 }
 private void repaint(){
  publish.accept(new View<>(reading?current.image():null,current.width(),current.height(),
      shown,target,files.size(),label,focus,detail==null?null:detail.image(),unavailable));
 }
 // At most one running job and one latest intent, including across album changes.
 private void enqueue(Path directory,Path audio,Page page){
  enqueue(directory,audio,page,null);
 }
 private void enqueue(Path directory,Path audio,Page page,Loaded<T> preview){
  long token=++revision;
  Runnable job=()->{
   BooleanSupplier stale=()->token!=revision;
   Result<T> result=null;
   try{
    if(!stale.getAsBoolean())result=page==null?find(directory,audio,stale):new Result<>(null,load(page,stale,preview),false);
   }catch(RuntimeException|LinkageError unavailable){/* Leave other pages usable. */}
   var finished=result;
   ui.execute(()->{
    try{
     if(token!=revision){if(finished!=null)release(finished.loaded());}
     else if(preview!=null){
      // A missing/replaced detail file never invalidates a readable preview.
      if(finished!=null&&finished.loaded()!=null){
       if(current==preview&&reading&&focus.enlarged()){
        detail=finished.loaded();repaint();
       }else release(finished.loaded());
      }
     }else accept(page,finished);
    }finally{
     active=false;
     if(waiting!=null){var next=waiting;waiting=null;start(next);}
    }
   });
  };
  if(active)waiting=job;else start(job);
 }
 private void start(Runnable job){active=true;worker.execute(job);}
 private void accept(Page page,Result<T> result){
  if(page==null){
   if(result==null)return;
   files=result.files();current=result.loaded();shared=result.shared();
  }else if(result==null||result.loaded()==null){
   // An explicit page number must never silently choose a neighbour.
   // Retain the page list so a restored file can be retried by number.
   if(exact){
    int failed=target;
    cancel();unavailable=failed;update();resumeDetail();return;
   }
   // Remove a deleted or unreadable page, then continue in the requested direction.
   boolean back=target<shown;
   var valid=new ArrayList<>(files);valid.remove(target);files=List.copyOf(valid);
   if(back){shown--;target=Math.max(0,target-1);}
   else target=Math.min(target,files.size()-1);
   select();return;
  }else{
   resetFocus();
   release(previous);previous=current;current=result.loaded();shown=target;exact=false;
  }
  update();
 }
 private static void release(Loaded<?> page){
  if(page!=null)try{page.image().close();}catch(Exception|LinkageError ignored){}
 }
 private Result<T> find(Path dir,Path audio,BooleanSupplier stale){
  if(FramingAlbumLibrary.isDiscFolder(dir)&&dir.getParent()!=null){
   var common=findIn(dir.getParent(),true,stale);
   if(common!=null)return common;
  }
  var local=findIn(dir,false,stale);
  if(local!=null||audio==null||!dir.equals(audio.getParent())||stale.getAsBoolean())return local;
  var pictures=FlacPictures.booklet(audio,stale);
  if(pictures.isEmpty())return null;
  return first(pictures.stream().limit(PAGE_LIMIT).map(pic->new Page(dir,dir,audio.getFileName(),pic)).toList(),false,stale);
 }
 private Result<T> findIn(Path base,boolean common,BooleanSupplier stale){
  if(stale.getAsBoolean())return null;
  var loose=new TreeSet<Path>(BookletScans::compareLoose);
  Path booklet=null,chinese=null,artwork=null;
  try(var root=AlbumArtworkDirectory.open(base)){
   for(var entry:root.stream()){
    if(stale.getAsBoolean())return null;
    var name=entry.getFileName();
    String s=name.toString();
    if(s.equalsIgnoreCase("Booklet")){
     if(booklet==null||s.compareTo(booklet.toString())<0)booklet=name;
    }else if(s.equals("内页"))chinese=name;
    else if(s.equalsIgnoreCase("Artwork")){
     if(artwork==null||s.compareTo(artwork.toString())<0)artwork=name;
    }else if(isPageImage(s)&&NUMBERED.matcher(s).region(0,s.lastIndexOf('.')).matches())add(loose,name);
   }
   root.verify();
  }catch(IOException|RuntimeException unavailable){return null;}
  for(Path name:new Path[]{booklet,chinese,artwork}){
   if(name==null||stale.getAsBoolean())continue;
   Path folder=base.resolve(name);
   // The folder identifies the group. Only loose images beside audio need a name check.
   var names=new TreeSet<Path>(BookletScans::comparePages);
   if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))continue;
   try(var dir=AlbumArtworkDirectory.open(folder)){
    if(!dir.directChildOf(base))continue;
    for(var file:dir.stream()){
     if(stale.getAsBoolean())return null;
     Path leaf=file.getFileName();
     if(isPageImage(leaf.toString()))add(names,leaf);
    }
    dir.verify();
   }catch(IOException|RuntimeException unavailable){continue;}
   var found=first(base,folder,names,common,stale);
   if(found!=null)return found;
  }
  return first(base,base,loose,common,stale);
 }
 private static void add(TreeSet<Path> files,Path file){
  files.add(file);
  if(files.size()>PAGE_LIMIT)files.pollLast();
 }
 private Result<T> first(Path base,Path dir,Collection<Path> names,boolean common,BooleanSupplier stale){
  return first(names.stream().map(n->new Page(base,dir,n)).toList(),common,stale);
 }
 private Result<T> first(List<Page> pages,boolean common,BooleanSupplier stale){
  for(int i=0;i<pages.size()&&!stale.getAsBoolean();i++){
   var loaded=load(pages.get(i),stale,null);
   if(loaded!=null)return new Result<>(pages.subList(i,pages.size()),loaded,common);
  }
  return null;
 }
 private static boolean isPageImage(String name){
  int dot=name.lastIndexOf('.');
  if(dot<=0||name.startsWith("."))return false;
  String ext=name.substring(dot+1);
  return ext.equalsIgnoreCase("png")||ext.equalsIgnoreCase("jpg")||ext.equalsIgnoreCase("jpeg");
 }
 private static boolean hasPageNumber(Path name){
  String s=name.toString();
  int dot=s.lastIndexOf('.');
  return dot>0&&digit(s.charAt(dot-1));
 }
 private static int comparePages(Path a,Path b){
  // Numbered scans stay together, even when unnumbered extras share the folder.
  boolean x=hasPageNumber(a),y=hasPageNumber(b);
  if(x!=y)return x?-1:1;
  return x?compareLoose(a,b):compare(a,b);
 }
 private static int compareLoose(Path a,Path b){
  // A space, dash, or language change before the number must not reorder pages.
  String x=a.toString(),y=b.toString();
  int endX=x.lastIndexOf('.'),endY=y.lastIndexOf('.');
  int i=numberStart(x,endX),j=numberStart(y,endY);
  int length=endX-i;
  if(length!=endY-j)return Integer.compare(length,endY-j);
  while(i<endX){
   int order=x.charAt(i++)-y.charAt(j++);
   if(order!=0)return order;
  }
  return compare(a,b);
 }
 private static int numberStart(String s,int end){
  int start=end;
  while(start>0&&digit(s.charAt(start-1)))start--;
  while(start<end&&s.charAt(start)=='0')start++;
  return start;
 }
 // Compare digit runs by significant length, then by value. No integer overflow.
 static int compare(Path a,Path b){
  String x=a.toString(),y=b.toString();
  int i=0,j=0;
  while(i<x.length()&&j<y.length()){
   char p=x.charAt(i),q=y.charAt(j);
   if(digit(p)&&digit(q)){
    while(i<x.length()&&x.charAt(i)=='0')i++;
    while(j<y.length()&&y.charAt(j)=='0')j++;
    int first=i,second=j;
    while(i<x.length()&&digit(x.charAt(i)))i++;
    while(j<y.length()&&digit(y.charAt(j)))j++;
    int length=i-first;
    if(length!=j-second)return Integer.compare(length,j-second);
    for(int n=0;n<length;n++){
     int delta=x.charAt(first+n)-y.charAt(second+n);
     if(delta!=0)return delta;
    }
   }else{
    int delta=Character.toLowerCase(p)-Character.toLowerCase(q);
    if(delta!=0)return delta;
    i++;j++;
   }
  }
  int rest=Integer.compare(x.length()-i,y.length()-j);
  return rest!=0?rest:x.compareTo(y);
 }
 private static boolean digit(char ch){return ch>='0'&&ch<='9';}
 private Loaded<T> load(Page page,BooleanSupplier stale,Loaded<T> preview){
  try{
   byte[] bytes;
   AlbumArtworkDirectory.Stamp stamp=null;
   if(page.picture()!=null)bytes=page.picture().read(stale);
   else try(var dir=AlbumArtworkDirectory.open(page.folder())){
    if(!page.base().equals(page.folder())&&!dir.directChildOf(page.base()))return null;
    stamp=dir.stamp(page.name());
    if(stamp==null||stamp.size()>DiscArtwork.MAX_BYTES||preview!=null&&!stamp.equals(preview.stamp()))return null;
    bytes=dir.readImage(stamp,stale);
   }
   if(bytes==null||stale.getAsBoolean())return null;
   return decode(page,bytes,stale,stamp,preview!=null);
  }catch(IOException|RuntimeException|LinkageError unavailable){return null;}
 }
 // Read the header once, interrupt stale reads, and scale directly into the premultiplied raster.
 private Loaded<T> decode(Page page,byte[] bytes,BooleanSupplier stale,
     AlbumArtworkDirectory.Stamp stamp,boolean full)throws IOException{
  DiscArtwork.validateSignature(bytes);
  try(var stream=new DiscArtwork.ArtworkInput(bytes,stale)){
   var readers=ImageIO.getImageReaders(stream);
   if(!readers.hasNext())return null;
   var reader=readers.next();
   try{
    reader.setInput(stream,true,true);
    int width=reader.getWidth(0),height=reader.getHeight(0);
    if(!DiscArtwork.allowedDimensions(width,height)||stale.getAsBoolean())return null;
    int edge=Math.max(width,height);
    int limit=full?DETAIL_EDGE:EDGE;
    if(full&&edge<=limit){
     // Full-sized pages can go directly to an immutable native CPU raster.
     // Oversized sources and unsupported codecs use the bounded sampler below.
     T decoded=factory.decodeDetail(width,height,bytes);
     if(decoded!=null)return new Loaded<>(page,decoded,width,height,edge,stamp);
     if(stale.getAsBoolean())return null;
    }
    var image=DiscArtwork.readSampled(reader,width,height,Math.max(1,edge/limit));
    if(image==null)return null;
    try{
     if(stale.getAsBoolean())return null;
     double factor=Math.min(1d,(double)limit/edge);
     if(full){
      int decoded=Math.max(image.getWidth(),image.getHeight());
      if(decoded<=EDGE)return null;
      factor=Math.min(factor,(double)decoded/edge);
     }
     int w=Math.max(1,(int)Math.round(width*factor)),h=Math.max(1,(int)Math.round(height*factor));
     byte[] pixels=raster(image,w,h,stale);
     if(pixels==null||stale.getAsBoolean())return null;
     T bitmap=factory.create(w,h,pixels);
     return bitmap==null?null:new Loaded<>(page,bitmap,w,h,edge,stamp);
    }finally{image.flush();}
   }finally{reader.dispose();}
  }
 }
 // Convert large pages in strips. A 4000 x 4000 scan needs no second
 // full-size BufferedImage, and changing pages can interrupt the conversion.
 private static byte[] raster(BufferedImage source,int w,int h,BooleanSupplier stale){
  int rows=Math.min(h,Math.max(1,(1024*1024)/w));
  var strip=new BufferedImage(w,rows,BufferedImage.TYPE_INT_ARGB_PRE);
  var g=strip.createGraphics();
  try{
   g.setComposite(java.awt.AlphaComposite.Src);
   g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
   var out=new byte[w*h*4];
   int[] packed=((java.awt.image.DataBufferInt)strip.getRaster().getDataBuffer()).getData();
   for(int y=0;y<h;y+=rows){
    if(stale.getAsBoolean())return null;
    g.drawImage(source,0,-y,w,h,null);
    DiscArtwork.copyPixels(packed,Math.min(rows,h-y)*w,out,y*w*4);
   }
   return out;
  }finally{g.dispose();strip.flush();}
 }
}
