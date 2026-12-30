package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.nio.file.Path;
import java.nio.file.Files;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import org.jetbrains.skia.*;
/** Manual CPU raster benchmark. Run in a temporary directory, outside normal regression tests.
 * Replays six inputs from long frames with exactly the same angles and source rectangles.
 * Timing observations are not pass/fail conditions and do not measure the host compositor.
 */
public class LongFrameProbe implements AutoCloseable{
 final CanvasDrawScope scope=new CanvasDrawScope();
 final MediaItem item=new MediaItem("Track","Band","Album","Band","/music/1.wav","1",2013,"",1,150000,false,true);
 final JewelCaseBooklet.Album album=JewelCaseBooklet.group(item,List.of(item),true);
 final JewelCaseMaterial m=new JewelCaseMaterial();
 final JewelCaseRenderer r=new JewelCaseRenderer(m);
 final Surface s;
 final DiscImage face=makeDisc();
 static DiscImage makeDisc()throws Exception{
  int dim=1500;
  var buffer=new BufferedImage(dim,dim,BufferedImage.TYPE_INT_ARGB_PRE);
  var g=buffer.createGraphics();
  g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
  g.setPaint(new java.awt.GradientPaint(10,800,new java.awt.Color(165,53,161),dim,dim,new java.awt.Color(10,174,195)));
  g.fillOval(0,0,dim,dim);g.setFont(new java.awt.Font("Serif",java.awt.Font.BOLD,82));g.setColor(java.awt.Color.WHITE);
  g.drawString("SPW     /     01",447,360);g.setStroke(new java.awt.BasicStroke(2));
  for(int k=25;k<110;k+=6)g.drawOval(k,k,dim-2*k,dim-2*k);
  g.setComposite(java.awt.AlphaComposite.Clear);
  g.fillOval(650,650,200,200);g.dispose();
  return DiscImage.decoder().decode(DiscArtwork.encode(buffer),dim,dim);
 }
 private static void init() throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  Path dir=Path.of("fixture");Files.createDirectories(dir);
  var art=dir.resolve("booklet1.jpg");
  if(Files.exists(art))throw new IllegalStateException("Run in an empty temporary directory");
  var img=new BufferedImage(4000,4000,BufferedImage.TYPE_INT_RGB);
  var g=img.createGraphics();
  g.setPaint(new java.awt.GradientPaint(0,0,java.awt.Color.LIGHT_GRAY,4000,4000,java.awt.Color.WHITE));
  g.fillRect(0,0,4000,4000);g.setColor(java.awt.Color.BLACK);g.setFont(new java.awt.Font("Serif",0,32));
  for(int i=0;i<5;i++) for(int y=0;y<90;y++)g.drawString("Track "+(y+1)+"   —   Booklet / SPW Digital Disc",38+i*798,42+y*44);
  g.dispose();ImageIO.write(img,"jpg",art.toFile());img.flush();
 }
 float spin;boolean noFace;
 long discTime;
 final RootRenderer.Disc disc=(g,x,y,d)->{if(!noFace){long t=System.nanoTime();face.drawMounted(g,x,y,d,spin,true);discTime=System.nanoTime()-t;}return true;};
 final float side;
 BookletScans.View<Image> scan,zoom,now;
 BookletScans<Image> pages=new BookletScans<>(Runnable::run,Runnable::run,JewelCaseRenderer.SCAN_FACTORY,v->scan=v);
 LongFrameProbe(int w)throws Exception{
  side=w;
  s=Surface.Companion.makeRasterN32Premul(w*2+3,w+3);
  scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(s.getCanvas()));
  pages.discover(Path.of("fixture").toAbsolutePath());pages.toggle();
  if(scan==null||scan.width()!=1280)throw new AssertionError("preview");
  pages.wheel(scan.image(),.5f,.5f,-6);zoom=scan;
  if(zoom.detail()==null||zoom.detail().getWidth()!=4000||zoom.focus().zoom()!=4)throw new AssertionError("HD");
  r.prepareTray(side,Runnable::run);r.prepareTray(side,Runnable::run);r.prepareScanPaper(side,Runnable::run);
 }
 public void stage(String kind)throws Exception{
  noFace=kind.equals("panOnly");
  now=zoom;
  r.prepareScanPaper(side,Runnable::run);
  for(int n=0;n<2;n++){
   r.prepareReading(side,kind.equals("zoom")?now:null,Runnable::run);
   if(n==0)draw(kind,0);
  }
 }
 public void draw(String kind,int i)throws Exception{
  if(!kind.equals("zoom")){
   int w=zoom.width(),h=zoom.height();
   var focus=zoom.focus().drag(w,h,(float)Math.sin(.119*i),(float)Math.cos(.17*i));
   now=new BookletScans.View<>(zoom.image(),w,h,0,0,1,"1 / 1",focus,zoom.detail());
  }
  spin=kind.equals("panStill")?0:(i*3.17f)%360;
  discTime=0;
  if(!kind.equals("zoom"))r.drawTiming.pan(System.nanoTime());
  r.draw(scope,(g,x,y)->{},disc,null,side,1,0,1,spin,DiscSettings.Style.CD,
      DiscSettings.VinylColor.BLACK,DiscSettings.ReelColor.SILVER,album,item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,
      true,false,0,11,null,null,now);
  r.drawTiming.take();
 }
 public void close(){r.close();face.close();m.close();pages.clear();s.close();}
 private static final int[] REPLAY={5224,28,1832,433,715,680};
 private static double percentile(long[] ordered,double p){
  return ordered[(int)Math.ceil(p*ordered.length)-1]/1e6;
 }
 void measure(String scene,int count)throws Exception{
  stage(scene);
  var clock=ManagementFactory.getThreadMXBean();
  boolean cpu=clock.isCurrentThreadCpuTimeSupported()&&clock.isThreadCpuTimeEnabled();
  final int warm=24;
  long[] elapsed=new long[count],disc=new long[count],thread=new long[count];
  int[] frame=new int[count];
  int slow=0,peak=0;
  for(int j=-warm;j<count;j++){
   int i=scene.equals("replay")?REPLAY[Math.floorMod(j,REPLAY.length)]:j+warm;
   long cpuStart=cpu?clock.getCurrentThreadCpuTime():0;
   long start=System.nanoTime();
   draw(scene,i);
   long wall=System.nanoTime()-start;
   if(j<0)continue;
   thread[j]=cpu?clock.getCurrentThreadCpuTime()-cpuStart:-1;
   elapsed[j]=wall;disc[j]=discTime;frame[j]=i;
   if(wall>=100_000_000)slow++;
   if(wall>elapsed[peak])peak=j;
  }
  for(int j=0;j<count;j++){
   System.out.println(scene+","+frame[j]+","+((frame[j]*3.17f)%360)+","+elapsed[j]+","+thread[j]+","+disc[j]);
  }
  Arrays.sort(elapsed);
  System.err.printf(java.util.Locale.ROOT,"%s n=%d p50=%.3f p95=%.3f p99=%.3f max=%.3f ms frame=%d >=100ms=%d%n",
      scene,count,percentile(elapsed,.5),percentile(elapsed,.95),percentile(elapsed,.99),percentile(elapsed,1),frame[peak],slow);
 }
 public static void main(String... args)throws Exception{
  init();
  int n=Integer.parseInt(args[0]);
  if(n<1||n>50000)throw new IllegalArgumentException("Expected 1 to 50000 frames");
  System.out.println("scene,input,angle,wallNs,threadNs,discFaceNs");
  try(var p=new LongFrameProbe(950)){
   for(int i=1;i<args.length;i++){
    String stage=args[i];
    switch(stage){
     case "pan","panStill","panOnly","zoom","replay"->p.measure(stage,n);
     default->throw new IllegalArgumentException(stage);
    }
   }
  }
 }
}
