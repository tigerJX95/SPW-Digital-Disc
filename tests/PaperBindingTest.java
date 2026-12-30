package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.Arrays;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Bitmap;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;

/** Check projection against explicit 3D samples, including split and nearly grazing sides. */
public final class PaperBindingTest {
 private static int count;
 private static void verify(Panel original,boolean split){
  if(original.face()!=Face.TOP&&original.face()!=Face.BOTTOM&&original.face()!=Face.EDGE)return;
  var p=original.edgeFromFront();
  var normal=original.normal();
  float k=PaperBinding.recession(p,normal);
  double f=split?1-JewelCaseHinge.LID_SHARE:1;
  double x=1-f+f*(.5+PaperBinding.eye(p.center(),p.u()));
  double y=.5+PaperBinding.eye(p.center(),p.v());
  check(k>0&&k<=1,"bad recess depth");
  for(double u:new double[]{.27,.62,.80})for(double v:new double[]{.044,.5,.986}){
   // The inset tray is 0.0115 case widths behind the face.
   var real=p.center().add(p.u().scale((u-1)/f+.5)).add(p.v().scale(v-.5)).add(normal.scale(-.0115));
   double a=u+(x-u)*k,b=v+(y-v)*k;
   var uv=p.center().add(p.u().scale((a-1)/f+.5)).add(p.v().scale(b-.5));
   check(Math.abs(uv.x()/uv.perspective()-real.x()/real.perspective())<1e-5&&
       Math.abs(uv.y()/uv.perspective()-real.y()/real.perspective())<1e-5,"parallax mismatch");
   count++;
  }
 }
 private static void geometry(){
  for(int pitch=-6;pitch<=6;pitch++)for(int yaw=-12;yaw<=12;yaw++){
   var pose=LATCHED.rotate(pitch*.26,0).rotate(0,yaw*Math.PI/12);
   for(var p:panels(pose))verify(p,false);
   var open=JewelCaseHinge.assemble(pose,.48f,0);
   for(int i=0;i<open.panels().size();i++)if(!open.lid(i))verify(open.panels().get(i),true);
  }
  check(count>5000,"not enough oblique samples");
  check((PaperBinding.shade(new Point(0,-1,0),1)>>>24)<(PaperBinding.shade(new Point(0,1,0),1)>>>24),
      "top and base should receive different light");
 }
 private static int red(int c){return (c>>>16)&255;}
 private static void image()throws Exception{
  try(var clear=new JewelCaseMaterial()){
   check(clear.binding==null,"paper material loaded for acrylic");
  }
  Image wrap,lining,relief,lastShade;
  org.jetbrains.skia.Surface moving;
  var stock=new JewelCaseMaterial(GATEFOLD);
  try(stock;var renderer=new JewelCaseRenderer(stock);var test=new CasePackagingTest(678f)){
   wrap=(Image)value(stock.binding,"wrap");
   lining=(Image)value(stock.binding,"lining");
   check(wrap!=null&&wrap.getWidth()==1056&&wrap.getHeight()==768,"missing wrap atlas");
   check(lining!=null&&lining.getWidth()==1024&&lining.getHeight()==208,"missing page rims");
   relief=(Image)value(stock.binding,"relief");
   check(relief!=null&&relief.getWidth()==512&&relief.getHeight()==512,"missing print relief");
   try(var tex=Bitmap.Companion.makeFromImage(wrap)){
    for(int y:new int[]{16,751}){
     int well=tex.getColor(768+96+48,y);
     check((well&255)>red(well)+12,"bare brown cutout at corner");
     check(red(tex.getColor(768+96+48,y==16?2:765))>red(well)+80,"missing paper turn-in");
    }
   }
   test.prepare(renderer);
   var pixels=test.frame(renderer,2,.5f);
   int w=test.surface.getWidth(),mid=339*w;
   check(red(pixels[mid+678+4])+40<red(pixels[mid+678+15]),"missing inset hinge");
   check(red(pixels[659*w+338])>red(pixels[651*w+338])+65,"missing page stack");
   check(red(pixels[659*w+338])>red(pixels[666*w+338])+15,"missing page contact shadow");
   check(red(pixels[mid+678+46])>red(pixels[mid+678+56])+30,"missing tray lip");
   int inset=Math.round(JewelCaseRenderer.PAPER_INSET*678);
   for(int x:new int[]{112,180,497,563}){
    int a=678+x;
    for(int sign:new int[]{1,-1}){
     int y=sign==1?inset:677-inset;
     for(int at:new int[]{x,a}){
      check(red(pixels[(y-6*sign)*w+at])>135&&red(pixels[(y+3*sign)*w+at])<100,"paper margin mismatch");
     }
     int tray=pixels[(y+14*sign)*w+a];
     check((tray&255)>red(tray)+12,"expected a blue-grey tray");
    }
    int l=0,r=0;
    while(l<50&&red(pixels[l*w+x])>100)l++;
    while(r<50&&red(pixels[r*w+a])>100)r++;
    check(Math.abs(l-r)<=1&&Math.abs(l-inset)<=1,"inserts must start on the same row");
   }
   check(value(renderer,"paperShade")==null,"unnecessary shadow strip when open");
   var canvas=test.surface.getCanvas();
   canvas.clear(test.background);
   renderer.drawOrbit(test.scope,test.cover,1356,678,1,LATCHED,625,339,"Sea",false);
   try(var img=test.surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(img)){
    var face=panels(LATCHED).getFirst();
    var a=face.project(0,0,625);var b=face.project(1,1,625);
    int x0=Math.round(678+a.x()),x1=Math.round(678+b.x()),y0=Math.round(339+a.y()),y1=Math.round(339+b.y());
    for(int y:new int[]{y0+4,339,y1-5}){
     for(int x:new int[]{x0+4,x0+130,x1-130,x1-5}){
      int ink=bmp.getColor(x,y);
      check(x<678?red(ink)>(ink&255)+60:(ink&255)>red(ink)+35,"unprinted face at "+x+","+y);
     }
    }
   }
   test.paint(renderer,1,.81f);
   var mask=(Image)value(renderer,"paperShade");
   check(mask!=null&&mask.getWidth()*mask.getHeight()<=524288,"unbounded shadow");
   test.paint(renderer,1,.87f);
   check(value(renderer,"paperShade")==mask,"latch should reuse the mask");
   test.paint(renderer,3,.25f);
   check(mask.isClosed(),"changed pose did not release the old shadow");
   // A held case never changes its fibre pattern as the disc timer advances.
   for(int i=0;i<=16;i++){
    var a=test.frame(renderer,3,i/16f);
    test.frame(renderer,4,.28f);
    check(Arrays.equals(a,test.frame(renderer,3,i/16f)),"unstable material at "+i);
   }
   // Motion now reuses a surface. The latched shadow has an independent
   // image. Leave both alive and verify that shutdown releases both.
   moving=(org.jetbrains.skia.Surface)value(renderer,"movingShade");
   check(moving!=null&&!moving.isClosed()&&(long)moving.getWidth()*moving.getHeight()<=524288,
       "missing or unbounded moving shadow");
   test.paint(renderer,3,.25f);
   check(value(renderer,"movingShade")==moving,"lost reusable strip on a previously drawn pose");
   test.paint(renderer,1,.81f);
   lastShade=(Image)value(renderer,"paperShade");
   check(lastShade!=null&&!lastShade.isClosed()&&lastShade!=mask,"missing replacement latch shadow");
   check(value(renderer,"movingShade")==moving&&!moving.isClosed(),"strip discarded at latch");
  }
  check(lastShade.isClosed()&&moving.isClosed(),"shadow retained after shutdown");
  check(wrap.isClosed()&&lining.isClosed()&&relief.isClosed(),"binding image retained after shutdown");
 }
 // The reference paints the complete mounted disc and lettering behind
 // an identical opaque lid. Compare the composited pixels, not draw counts.
 private static void opening()throws Exception{
  int hidden=0;
  for(float side:new float[]{320,540.25f,678.48004f}){
   try(var stock=new JewelCaseMaterial(GATEFOLD);var test=new CasePackagingTest(side);
       var fast=new JewelCaseRenderer(stock);var full=new JewelCaseRenderer(stock,false)){
    test.prepare(fast);test.prepare(full);
    for(float progress:new float[]{.001f,.025f,.082f,.15f,.206f,.21f,.253f,.29f,.331f,.37f,.402f,.44f,.459f,.46f,.495f}){
     var m=new float[16];PlanarPerspective.write(m,0,-Math.PI*progress,.10f/side);
     float end=JewelCaseRenderer.printedCoverWidth(side,0,m);
     if(end>side*.71f)hidden++;
     check(JewelCaseRenderer.printedCoverWidth(side,side*.1f,m)==0,"large handoff corner");
     check(Arrays.equals(test.frame(fast,0,progress),test.frame(full,0,progress)),"visible pixels lost "+side+" "+progress);
    }
   }
  }
  check(hidden>10,"early hidden disc was not exercised");
 }
 // Exercise the real mounted texture at the fractional size seen during
 // primary-page entry. Only the baked surface may use a smaller clip.
 private static void openingVinyl()throws Exception{
  var ready=new java.util.concurrent.CountDownLatch(1);
  var green=DiscSettings.VinylColor.GREEN;
  try(var stock=new JewelCaseMaterial(GATEFOLD);var f=new CasePackagingTest(678.48004f);
      var fast=new JewelCaseRenderer(stock);var full=new JewelCaseRenderer(stock,false);
      var cache=DiscSurfaceRaster.vinyl(line->ready.countDown())){
   cache.prepare(green);
   check(ready.await(15,java.util.concurrent.TimeUnit.SECONDS)&&cache.ready(green,600),"vinyl raster");
   f.prepare(fast);f.prepare(full);
   var canvas=f.surface.getCanvas();
   class Vinyl implements RootRenderer.Disc{
    boolean fallback,clipped;
    EntryTiming.Trace trace;
    public boolean draw(androidx.compose.ui.graphics.drawscope.DrawScope s,float x,float y,float d){return false;}
    public boolean drawVinylSurface(androidx.compose.ui.graphics.drawscope.DrawScope s,float radius){
     clipped=canvas.getLocalClipBounds().getLeft()>0;
     return !fallback&&cache.drawMountedVinyl(green,s,radius);
    }
    byte[] render(JewelCaseRenderer renderer,RootRenderer.Source source,float p)throws Exception{
     clipped=false;
     int depth=canvas.getSaveCount();
     canvas.clear(f.background);canvas.save();
     try{
      canvas.translate(f.side,.5f*f.side);canvas.scale(.97f,.97f);canvas.translate(-f.side,-.5f*f.side);
      renderer.draw(f.scope,source,this,f.layer,f.side,1f,18f/.97f,p,37.5f,DiscSettings.Style.COLORED_VINYL,
          green,DiscSettings.ReelColor.SILVER,f.album,f.item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,
          false,false,0,11,null,null,null,trace);
     }finally{canvas.restore();}
     check(depth==canvas.getSaveCount(),"vinyl clip leaked");
     try(var snap=f.surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
      return java.util.Objects.requireNonNull(bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0));
     }
    }
   }
   var disc=new Vinyl();
   RootRenderer.Source unverified=(s,w,h)->f.cover.draw(s,w,h);
   int comparisons=0;
   for(int mode=0;mode<3;mode++){
    disc.fallback=mode==1;
    var source=mode==2?unverified:f.cover;
    for(float p:new float[]{.14f,.194f,.204f,.21f,.225f,.28f,.32f,.37f}){
     var original=disc.render(full,source,p);
     check(!disc.clipped,"reference must draw the full surface");
     var changed=disc.render(fast,source,p);
     if(p==.194f||p==.225f)check(disc.clipped==(mode!=2),"opaque paper only");
     if(p==.37f)check(!disc.clipped,"visible hub");
     check(Arrays.equals(original,changed),"vinyl visual change "+p+" mode "+mode);
     comparisons++;
    }
   }
   System.out.println("PASS "+comparisons+" opening vinyl comparisons, mounted texture, live fallback and unverified cover");
   disc.fallback=false;
   for(float p:new float[]{.194f,.20f,.204f,.2045f,.2046f,.205f,.207f,.2099f,.21f,.225f,.251f}){
    var reference=disc.render(full,f.cover,p);
    var actual=disc.render(fast,f.cover,p);
    var expected=p<.2046f?EntryTiming.PaperFace.ROUND:
        p<.21f?EntryTiming.PaperFace.RIM:EntryTiming.PaperFace.PRINT;
    check(fast.paperFace()==expected,"wrong printed cover branch at "+p+" got "+fast.paperFace());
    if(expected!=EntryTiming.PaperFace.RIM){
     check(Arrays.equals(reference,actual),"cover changed at "+p);
     continue;
    }
    // The combined bilinear draw may round the outermost samples differently.
    int count=0;
    float hinge=f.side+(JewelCaseRenderer.hinge(p)-1)*f.side*.97f;
    for(int i=0;i<actual.length;i++)if(actual[i]!=reference[i]){
     int x=i/4%f.surface.getWidth(),y=i/4/f.surface.getWidth();
     check(Math.abs((actual[i]&255)-(reference[i]&255))<=4,"rim colour at "+p);
     check(Math.abs(x-hinge)<3||y<f.side*.015f+3||y>f.side*.985f-3,"outside rim "+p+" at "+x+","+y);
     count++;
    }
    check(count<actual.length/10000,"oversized rim difference at "+p);
   }
   disc.render(fast,unverified,.206f);
   check(fast.paperFace()==null,"unverified cover inherited a paper marker");
   System.out.println("PASS printed cover boundary, 11 positions plus unverified opacity");
   var series=new EntryTiming.Series();
   var timing=series.beginCase(1,GATEFOLD);
   long now=1;
   for(float p:new float[]{.14f,.194f,.204f,.206f,.21f,.225f,.28f}){
    disc.trace=null;
    var reference=disc.render(fast,f.cover,p);
    disc.trace=timing.trace();
    var traced=disc.render(fast,f.cover,p);
    check(Arrays.equals(reference,traced),"trace affected opening pixels "+p);
    check(disc.trace.tray>=0&&disc.trace.disc>=0&&disc.trace.lid>=0,"missing stage times "+p);
    check(disc.trace.page.equals(fast.openingStatus()),"invalid page state");
    timing.paint(DiscTransition.Phase.OPENING,now+=10_000_000L,100_000L,0,p,true,fast.paperFace());
   }
   var output=new java.util.ArrayList<String>();
   timing.emitTrace(EntryTiming.End.RETURN,output::add);
   check(output.size()==8&&output.get(0).contains("centerDraw=5")&&output.get(4).contains("face=RIM")
       &&output.get(5).contains("face=PRINT"),"renderer to trace");
   System.out.println("PASS traced stages and 7 identical paper opening renders");
  }
 }
 private static void shadowTransfer()throws Exception{
  for(var stock:java.util.List.of(GATEFOLD,JEWEL))for(int mode=0;mode<4;mode++){
   Image shade,strip;
   try(var m=new JewelCaseMaterial(stock);var t=new CasePackagingTest(486.25f);var r=new JewelCaseRenderer(m)){
    r.prepareOpening(t.side,t.box,t.album,t.item,-1,0,11,Runnable::run);
    var job=(java.util.concurrent.CompletableFuture<?>)value(r,"opening");
    var draft=value(job.getNow(null),"draft");
    shade=(Image)value(draft,"paperShade");strip=(Image)value(draft,"contactStrip");
    check(shade!=null&&strip!=null&&!shade.isClosed()&&!strip.isClosed(),"missing precomputed shadows");
    if(mode!=0){
     if(mode==1){
      try(var resized=new CasePackagingTest(512)){resized.paint(r,0,.7f);}
      check(shade.isClosed()&&strip.isClosed(),"stale masks retained");
      continue;
     }
     t.paint(r,0,.7f);
     check(value(r,"preparedShade")==shade&&value(r,"contactStrip")==strip,"no mask handoff");
     check(!shade.isClosed()&&!strip.isClosed(),"draft closed transferred resources");
     if(mode==2){
      t.paint(r,1,.86f);
      check(value(r,"paperShade")==shade&&value(r,"preparedShade")==null,"expected prepared latch");
      check(value(r,"contactStrip")==strip,"contact mask replaced in motion");
      t.paint(r,1,.91f);
      check(value(r,"paperShade")==shade,"reused latch at different opacity");
      if(stock==JEWEL){
       t.paint(r,3,.33f);
       check(shade.isClosed()&&value(r,"paperShade")==null,"free camera cannot keep or rebuild clear latch mask");
      }
     }else{
      t.paint(r,3,.21f);
      check(shade.isClosed()&&value(r,"preparedShade")==null,"camera change kept a stale mask");
     }
    }
   }
   check(shade.isClosed()&&strip.isClosed(),"shadow resources survived close");
  }
 }
 private static void hiddenMount()throws Exception{
  try(var m=new JewelCaseMaterial(GATEFOLD);var t=new CasePackagingTest(480);var r=new JewelCaseRenderer(m)){
   class Probe implements RootRenderer.Disc{
    int draws,observations;
    public void coveredMount(){observations++;}
    public boolean draw(androidx.compose.ui.graphics.drawscope.DrawScope scope,float x,float y,float d){draws++;return true;}
   }
   var probe=new Probe();
   RootRenderer.Source translucent=(s,w,h)->t.cover.draw(s,w,h);
   for(var style:new DiscSettings.Style[]{DiscSettings.Style.CD,DiscSettings.Style.COLORED_VINYL}){
    for(int pass=0;pass<4;pass++){
     boolean opaque=pass!=2;
     float aspect=pass==3?.74f:1;
     int before=probe.observations,drawn=probe.draws;
     for(int i=0;i<50;i++){
      float progress=(pass==1?50-i:i+1)*.01f;
      r.draw(t.scope,opaque?t.cover:translucent,probe,t.layer,t.side,aspect,0,progress,i*8,style,
        DiscSettings.VinylColor.AMBER,DiscSettings.ReelColor.SILVER,t.album,t.item,-1,false,
        JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,null,null,null);
     }
     int kept=probe.observations-before;
     check((pass<2?kept>0:kept==0)&&probe.draws-drawn+kept==50,"wrong covered mount dispatch");
    }
   }
   System.out.println("PASS hidden mount: "+probe.observations+" skipped paints, "+probe.draws+" normal paints, 400 selections");
  }
 }
 // Isolate the printed pixels by subtracting a blank title. Compare the real
 // spread with the same projected spine alone, without a lid to hide strokes.
 private static int[] printSpread(CasePackagingTest f,JewelCaseRenderer r,JewelCaseHinge.View view,String title,float size)throws Exception{
  var album=new JewelCaseBooklet.Album(title,"",0,java.util.List.of(),true,null,null,null);
  var canvas=f.surface.getCanvas();
  canvas.clear(f.background);
  int depth=canvas.getSaveCount();
  r.drawSpread(f.scope,f.cover,f.disc,f.layer,f.layout,1,0,view,size,f.area,null,true,0,
      DiscSettings.Style.CD,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.SILVER,
      album,f.item,-1,false,false,false,0,11,null);
  check(depth==canvas.getSaveCount(),"spine transform leak");
  // Include the rightward pan of the closed case as well as the full spread.
  int w=300,h=(int)f.side;
  int[] pixels=new int[w*h];
  try(var img=f.surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(img)){
   for(int y=0,i=0;y<h;y++)for(int x=(int)f.side-130;x<(int)f.side-130+w;x++)
    pixels[i++]=bmp.getColor(x,y);
  }
  return pixels;
 }
 // At closure the lid edge can precede the base in painter order.
 private static Panel baseSpine(JewelCaseHinge.View view){
  for(int i=0;i<view.panels().size();i++){
   var panel=view.panels().get(i);
   if(!view.lid(i)&&panel.face()==Face.SPINE)return panel;
  }
  throw new AssertionError("missing tray spine");
 }
 // Hold camera, paper, and pan fixed. Only the moving lid's silhouette
 // changes. Before compositing the lid, the printed strip must be identical.
 private static int fixedInk(CasePackagingTest f,JewelCaseRenderer r,Pose pose,float lift)throws Exception{
  var view=JewelCaseHinge.assemble(pose,lift,0);
  var spine=baseSpine(view);
  var parts=java.util.List.of(spine);
  var full=new JewelCaseHinge.View(parts,1,1,false,view.panX(),view.panY(),0,1-JewelCaseHinge.LID_SHARE,view.lift());
  int[] paper=printSpread(f,r,full,"",535);
  int samples=0;
  for(String title:new String[]{"老情歌","逆光","Backlight","光 2008"}){
   int[] original=printSpread(f,r,full,title,535);
   var layout=value(r,"outerSpineLayout");
   check(!Arrays.equals(paper,original),"blank ink control");
   for(float end:new float[]{.79f,.73f,.66f,.60f,.49f,.35f,.015f,.35f,.49f,.60f,.66f,.73f,.79f}){
    var partial=new JewelCaseHinge.View(parts,1,1,false,view.panX(),view.panY(),0,end,view.lift());
    int[] image=printSpread(f,r,partial,title,535);
    check(Arrays.equals(image,end==.015f?paper:original),"moving ink at "+end+" "+title);
    check(value(r,"outerSpineLayout")==layout,"layout changed during occlusion");
    samples++;
   }

  }
  return samples;
 }
 private static void spineInk()throws Exception{
  // Oblique rear view with both outside faces visible, plus a level view.
  var oblique=new Pose(.62855749,-.02137666,.77586138,-.04997636,1);
  int checks=0,fixed=0;
  for(var packaging:new DiscSettings.Packaging[]{GATEFOLD,JEWEL}){
   try(var stock=new JewelCaseMaterial(packaging);var f=new CasePackagingTest(678.48f);var r=new JewelCaseRenderer(stock)){
    f.prepare(r);
    for(float lift:new float[]{0,.5f,1})fixed+=fixedInk(f,r,oblique,lift);
    for(var pose:new Pose[]{oblique,LATCHED.rotate(0,1.93)}){
     var view=JewelCaseHinge.assemble(pose,1,0);
     var spine=baseSpine(view);
     var isolated=new JewelCaseHinge.View(java.util.List.of(spine),1,1,false,view.panX(),view.panY(),0,view.spineEnd(),view.lift());
     for(float size:new float[]{311,535}){
      int[] base=printSpread(f,r,view,"",size),empty=printSpread(f,r,isolated,"",size);
      for(String title:new String[]{"THE BEST OF 2008-2012","Backlight gjpqy","逆光","逆光 Backlight"}){
       int[] actual=printSpread(f,r,view,title,size);
       Object layout=value(r,"outerSpineLayout");
       boolean overflow=(float)value(layout,"run")>(float)value(layout,"length")+.01f;
       check(((long)value(r,"nextTitleMovement")!=Long.MAX_VALUE)==overflow,"scroll must follow the full paper length: "+title);
       int[] reference=printSpread(f,r,isolated,title,size);
       check(layout==value(r,"outerSpineLayout"),"relaid out projected lettering");
       int ink=0;
       for(int i=0;i<base.length;i++){
        int delta=red(empty[i])-red(reference[i]);
        if(delta<28)continue;
        ink++;
        check(red(base[i])-red(actual[i])>=delta-2,"stroke covered: "+title+" at "+i);
       }
       check(ink>30,"missing printed title: "+title);
       checks++;
      }
     }
    }
    String longTitle="Backlight ".repeat(12);
    var view=JewelCaseHinge.assemble(oblique,1,0);
    printSpread(f,r,view,longTitle,535);
    check((long)value(r,"nextTitleMovement")!=Long.MAX_VALUE,"missing long-title scroll");
    var layout=value(r,"outerSpineLayout");
    var clock=value(r,"outerMarquee");
    long started=(long)value(clock,"started");
    for(float t:new float[]{.96f,.81f,.67f,.83f,1}){
     printSpread(f,r,JewelCaseHinge.assemble(oblique,t,0),longTitle,420);
     check(layout==value(r,"outerSpineLayout")&&(long)value(clock,"started")==started,"angle restarted the marquee");
    }
   }
  }
  System.out.println("PASS outer spine: "+fixed+" stationary samples, "+checks+" exposed ink comparisons, cached layout and continuous scrolling");
 }
 // Measure the rasterized strokes against the printed rules, independently
 // of layout constants. The red mark on a screenshot is not an axis.
 private static float[] inkCenter(Bitmap bmp,int width,int y0,int y1){
  int l=width,r=-1,t=y1,b=-1;
  for(int y=y0;y<y1;y++)for(int x=0;x<width;x++){
   if((bmp.getColor(x,y)>>>24)<25)continue;
   l=Math.min(l,x);r=Math.max(r,x);t=Math.min(t,y);b=Math.max(b,y);
  }
  check(r>=l&&b>=t,"missing spine ink at "+y0);
  return new float[]{(l+r+1)*.5f,(t+b+1)*.5f};
 }
 static void innerSpineInk()throws Exception{
  var rules=method(JewelCaseRenderer.class,"spinePaper",org.jetbrains.skia.Canvas.class);
  var print=method(JewelCaseRenderer.class,"spineTitle",org.jetbrains.skia.Canvas.class,float.class,String.class,float.class);
  int cells=0;
  try(var stock=new JewelCaseMaterial(GATEFOLD);var r=new JewelCaseRenderer(stock)){
   for(float side:new float[]{450.3f,540,678.48f,700,970,1235.75f}){
    int w=(int)Math.ceil(side*.08f)+14,h=(int)Math.ceil(side)+6;
    try(var surface=org.jetbrains.skia.Surface.Companion.makeRasterN32Premul(w,h)){
     var c=surface.getCanvas();
     c.translate(6.51f,1.25f);
     for(String title:new String[]{"启示录","啟示錄","逆光","張學友","鄧麗君","光輝歲月","天与地","木马一"}){
      c.clear(0);
      c.save();
      try{c.scale(side,side);rules.invoke(r,c);}finally{c.restore();}
      print.invoke(r,c,side,title,1f);
      try(var snap=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
       var a=inkCenter(bmp,w,0,h/4);
       var z=inkCenter(bmp,w,h*3/4,h);
       float x=(a[0]+z[0])*.5f,y=(a[1]+z[1])*.5f,step=side*PaperLettering.STEP;
       float min=w,max=0;
       for(int i=0;i<title.length();i++){
        float row=y+(i-(title.length()-1)*.5f)*step;
        var p=inkCenter(bmp,w,Math.round(row-step*.49f),Math.round(row+step*.49f));
        check(Math.abs(p[0]-x)<=1&&Math.abs(p[1]-row)<=1.25f,
            "off-center "+title.charAt(i)+" size="+side+" dx="+(p[0]-x)+" dy="+(p[1]-row));
        min=Math.min(min,p[0]);max=Math.max(max,p[0]);
        cells++;
       }
       check(max-min<=1,"staggered column "+title+" size="+side+" spread="+(max-min));
      }
     }
    }
   }
  }
  System.out.println("PASS gatefold inner spine: "+cells+" printed cells against both pairs of rules");
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  innerSpineInk();
  openingVinyl();shadowTransfer();hiddenMount();
  geometry();image();opening();spineInk();
  System.out.println("PASS paper binding: "+count+" 3D projections, aligned inserts, tray colour, shadow reuse, page stack, tray lip, joint, 17 repeated poses, printed edges, lined corners, 45 occlusion comparisons and cleanup");
 }
}
