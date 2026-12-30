package io.github.tigerjx95.spwcdprobe;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.Sheet;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.List;

public class JewelCaseBookletTest {
 public static void main(String[] args)throws Exception{
  var first=track("one","Guest One","Album Artist","release/CD1",1,2024);
  var second=track("two","Guest Two","","release/CD1",2,2024);
  var third=track("three","Guest Three","Album Artist","release/CD2",1,2024);
  var fourth=track("four","Guest Four","Album Artist","release/CD2",2,2024);
  var otherRelease=track("foreign","Guest","Album Artist","different/CD1",1,2024);
  var otherYear=track("edition","Guest","Album Artist","release/CD1",3,2025);
  var otherArtist=track("other","Guest","Different Album Artist","release/CD1",3,2024);
  var book=JewelCaseBooklet.group(third,List.of(fourth,third,second,otherRelease,first,otherYear,otherArtist,third),true);
  check(JewelCaseBooklet.key(first).equals(JewelCaseBooklet.key(third))
      &&!JewelCaseBooklet.key(first).equals(JewelCaseBooklet.key(otherRelease)),
      "a confirmed album spans numbered directories and excludes similarly titled releases");
  check(book.rows().stream().map(row->row.item().getId()).toList().equals(List.of("one","two","three","four")),
      "distinct guests and disc directories share the right booklet, sorted by disc then track");
  check(book.duration()==240_000&&book.pageFor(third,2)==1&&book.pageFor(first,2)==0,"times and current-track page");
  var currentRow=book.rows().get(2);
  check(currentRow.matches(third)&&currentRow.number().equals("01"),"the active row keeps its two-digit track tag");
  checkTrackNumbers();
  checkTrackColumns();
  checkMaterials();
  checkRearContrast();
  var incomplete=JewelCaseBooklet.group(second,List.of(),false);
  check(!incomplete.complete()&&incomplete.rows().size()==1&&incomplete.rows().getFirst().matches(second),
      "unavailable album access leaves the active track visible");
  check(JewelCaseBooklet.spineTitle(null,second).equals("Album")&&JewelCaseBooklet.spineTitle(book,null).equals(book.title()),
      "the spine can print the album title before the booklet loads");
  check(JewelCaseRenderer.hinge(0)==.5f&&JewelCaseRenderer.hinge(1)==1,"hinge follows closed and open geometry");
  check(JewelCaseRenderer.blankTrayOpacity(.02f)==0&&JewelCaseRenderer.blankTrayOpacity(.20f)==1,
      "closing a translucent placeholder conceals the disc before the lid reaches its endpoint");
  float trayAlpha=1;
  for(int i=100;i>=0;i--){
   float current=JewelCaseRenderer.blankTrayOpacity(i/100f);
   check(current>=0&&current<=trayAlpha,"the uncovered tray fades smoothly as the lid closes");
   trayAlpha=current;
  }
  float[] matrix=new float[16];
  PlanarPerspective.write(matrix,0,-Math.PI/2,.1f);
  check(Math.abs(matrix[0])<.0001f&&matrix[3]<0,"the edge-on lid remains perspective-correct");
  check(JewelCaseRenderer.lidDepth(0)==0&&JewelCaseRenderer.lidDepth(1)==0,
      "a flat lid has no projected side wall, including the native-cover handoff");
  check(JewelCaseRenderer.TOGGLE_TOP+JewelCaseRenderer.TOGGLE_H<JewelCaseRenderer.METADATA_TOP
      &&JewelCaseRenderer.METADATA_TOP<JewelCaseRenderer.METADATA_BOTTOM
      &&JewelCaseRenderer.METADATA_BOTTOM<JewelCaseRenderer.ROW_TOP,
      "the toggle has a dedicated title-row target and leaves the album totals visible");
  check(JewelCaseRenderer.TOGGLE_CENTER_Y==JewelCaseRenderer.TOGGLE_TOP+JewelCaseRenderer.TOGGLE_H*.5f
      &&JewelCaseRenderer.HINT_CENTER+JewelCaseRenderer.HINT_HEIGHT*.5f<JewelCaseRenderer.TOGGLE_CENTER_Y-.023f
      &&JewelCaseRenderer.hintCenterX(true)==JewelCaseRenderer.REAR_TOGGLE_X+JewelCaseRenderer.TOGGLE_W*.5f
      &&JewelCaseRenderer.hintCenterX(false)==JewelCaseRenderer.TOGGLE_X+JewelCaseRenderer.TOGGLE_W*.5f,
      "each hint is centered above its own icon without taking up the album title");
  check(Sheet.TRACKS.left().label.equals("显示封底")&&Sheet.TRACKS.right().label.equals("显示封面"),
      "two direct artwork entrances");
  check(Sheet.COVER.left()==Sheet.REAR&&Sheet.REAR.left()==Sheet.COVER,"the left slot switches faces");
  for(var sheet:new Sheet[]{Sheet.COVER,Sheet.REAR})
   check(sheet.right()==Sheet.TRACKS&&sheet.right().label.equals("返回曲目")&&sheet.left()!=Sheet.TRACKS,
       "one consistent right-hand return action independent of history");
  check(JewelCaseRenderer.verticalSpineCells("A Cup Of Coffee").isEmpty(),"English keeps the original rotation");
  check(JewelCaseRenderer.verticalSpineCells("仙剑奇侠传四 原声音乐CD").equals(
      List.of("仙","剑","奇","侠","传","四"," ","原","声","音","乐","CD")),"Chinese reads upright with a compact Latin abbreviation");
  check(JewelCaseRenderer.verticalSpineCells("《𠀀》").equals(List.of("︽","𠀀","︾")),
      "supplementary Han characters stay whole with vertical punctuation");
  check(JewelCaseRenderer.verticalSpineCells("笨小孩 国语精选[1993-1998]").equals(
      List.of("笨","小","孩"," ","国","语","精","选","﹇","1","9","9","3","│","1","9","9","8","﹈")),
      "both years have one digit per cell, a vertical separator and vertical brackets");
  check(JewelCaseRenderer.verticalSpineCells("THE BEST OF 2008-2012").isEmpty(),
      "the year range within a Latin title is still typeset as part of its rotated line");
  check(JewelCaseRenderer.verticalSpineCells("？").equals(List.of("？"))
      &&JewelCaseRenderer.verticalSpineCells("?").equals(List.of("?"))
      &&JewelCaseRenderer.verticalSpineCells("！？").equals(List.of("！","？")),
      "punctuation-only titles are upright and preserve their literal glyphs on both spines");
  check(JewelCaseRenderer.verticalSpineCells("Who?").isEmpty()
      &&JewelCaseRenderer.verticalSpineCells("   ").isEmpty(),
      "punctuation within a Latin title keeps the original run orientation");
  var wav=JewelCaseRenderer.verticalSpineCells("1993-十万个为什么[香港首版][WAV]");
  check(wav.contains("WAV")&&!wav.contains("WA")&&!wav.contains("V"),
      "WAV is a single upright spine cell even after the year and edition metadata");
  var longLatin="MULTIVERSE OF CINEPOLY 40TH ANNIVERSARY";
  for(String name:List.of(longLatin,longLatin+"（群星）","精选 Anniversary [FLAC]","王菲 ABC","U2王菲","A-王菲")){
   check(JewelCaseRenderer.verticalSpineCells(name).isEmpty(),"single horizontal line for "+name);
  }
  for(String dash:List.of("-","–","—","－")){
   check(JewelCaseRenderer.verticalSpineCells(longLatin+" "+dash+" 王菲").isEmpty()
       &&JewelCaseRenderer.verticalSpineCells("王菲"+dash+longLatin).isEmpty(),
       "keep Chinese and the original dash on the English baseline in both orders");
  }
  check(JewelCaseRenderer.verticalSpineCells("十万个为什么").equals(List.of("十","万","个","为","什","么"))
      &&JewelCaseRenderer.verticalSpineCells("王菲 [FLAC]").contains("FLAC"),
      "Chinese and format-only suffixes keep their upright layout");
  check(JewelCaseRenderer.marqueePhase(0,300,50)==-1.15
      &&JewelCaseRenderer.marqueePhase(1_100_000_000L,300,50)<0
      &&JewelCaseRenderer.marqueePhase(1_160_000_000L,300,50)>0
      &&JewelCaseRenderer.marqueePhase(7_500_000_000L,300,50)<0,
      "title-only redraws wait through each hold and resume for motion");
  check(JewelCaseRenderer.marqueeOffset(1_000_000_000L,300,50)==0
      &&Math.abs(JewelCaseRenderer.marqueeOffset(2_150_000_000L,300,50)-50)<.001f
      &&JewelCaseRenderer.marqueeOffset(7_500_000_000L,300,50)==0,
      "the title pauses at its start, moves at a fixed speed and loops after its gap");
  checkLatinSpineFit();
  float previous=JewelCaseRenderer.glareOffset(0);
  for(int step=1;step<=100;step++){
   float progress=step/100f;
   float offset=JewelCaseRenderer.glareOffset(progress);
   check(offset>=previous&&offset-previous<.008f,"glare travels continuously in either direction");
   float depth=JewelCaseRenderer.lidDepth(progress);
   check(depth>=0&&depth<=.013f&&Math.abs(depth-JewelCaseRenderer.lidDepth(1-progress))<.000001f,
       "the lid edge has a bounded symmetric silhouette");
   previous=offset;
  }
  for(float density:new float[]{1,1.25f,2}){
   var plan=SelfDrawLayout.fit(1536*density,864*density,density,true,100);
   check(plan.usable(density)&&plan.width()==2*plan.side(),"two measured panels at desktop scaling");
   int pageSize=JewelCaseRenderer.pageSize(plan.side(),density);
   check(JewelCaseRenderer.rowHeight(pageSize)*plan.side()>=30*density,"booklet rows remain usable");
  }
  checkTrayArtwork();
  System.out.println("PASS jewel case geometry, multidisc booklet, current page and unavailable-library fallback");
 }
 private static void checkRearContrast(){
  var scan=new java.awt.image.BufferedImage(720,360,java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
  var g=scan.createGraphics();
  try{
   check(JewelCaseRenderer.RearPixels.prepare(null)==null,"missing artwork has no control colors");
   check(JewelCaseRenderer.SheetControls.sample(scan).coverHint()==SheetInk.DARK,
       "transparent pixels reveal the pale printed insert");
   for(boolean light:new boolean[]{false,true}){
    g.setColor(light?java.awt.Color.WHITE:java.awt.Color.BLACK);
    g.fillRect(0,0,720,360);
    var style=JewelCaseRenderer.RearPixels.prepare(scan).controls();
    var ink=light?SheetInk.DARK:SheetInk.LIGHT;
    check(style.coverHint()==ink&&style.backHint()==ink&&style.cover()==ink&&style.back()==ink,
        "all controls have contrast on flat scans");
   }
   // The actual center line is 7.2% down the scan, after the paper inset.
   // Leave the rest of this bright, non-square scan untouched.
   g.setColor(java.awt.Color.BLACK);
   g.fillRect(563,16,42,20);
   g.fillRect(446,16,36,20);
   var split=JewelCaseRenderer.SheetControls.sample(scan);
   check(split.back()==SheetInk.LIGHT&&split.cover()==SheetInk.DARK,"icons sample independently");
   check(split.forHint(true)==SheetInk.DARK_GUARDED&&split.forHint(false)==SheetInk.DARK_GUARDED,
       "hint ink samples above the two icons");
   g.fillRect(540,0,80,12);
   var above=JewelCaseRenderer.SheetControls.sample(scan);
   check(above.forHint(true)==SheetInk.LIGHT_GUARDED&&above.forHint(false)==SheetInk.DARK_GUARDED,
       "separate tooltip backgrounds follow the image over each button");
   g.fillRect(646,0,6,100);
   check(JewelCaseRenderer.SheetControls.sample(scan).coverHint()==SheetInk.DARK_GUARDED
       &&JewelCaseRenderer.SheetControls.sample(scan).cover()==SheetInk.DARK_GUARDED,
       "protect dark strokes over busy light print");
   g.setColor(java.awt.Color.WHITE);
   g.fillRect(580,0,6,100);
   check(JewelCaseRenderer.SheetControls.sample(scan).back()==SheetInk.LIGHT_GUARDED,
       "protect bright strokes over busy dark print");
   var pixel=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
   pixel.setRGB(0,0,0xff777777);
   check(JewelCaseRenderer.SheetControls.sample(pixel).coverHint()==SheetInk.DARK,
       "flat middle gray uses higher-contrast black without an outline");
   pixel.setRGB(0,0,0xff757575);
   check(JewelCaseRenderer.SheetControls.sample(pixel).coverHint()==SheetInk.LIGHT,
       "gray below the contrast crossover uses pure white");
   pixel.setRGB(0,0,0xff767676);
   check(JewelCaseRenderer.SheetControls.sample(pixel).coverHint()==SheetInk.DARK,
       "gray above the contrast crossover uses pure black");
   pixel.setRGB(0,0,0xffffef04);
   check(JewelCaseRenderer.SheetControls.sample(pixel).cover()==SheetInk.DARK,"saturated bright scan");
   pixel.setRGB(0,0,0xff0000ff);
   check(JewelCaseRenderer.SheetControls.sample(pixel).cover()==SheetInk.LIGHT,"saturated dark scan");
   CoverWhiteBorders.Pixels splitCover=(x,y)->x<780?0xffffffff:0xff000000;
   var withBack=JewelCaseRenderer.SheetControls.sample(1000,1000,1,true,splitCover);
   var frontOnly=JewelCaseRenderer.SheetControls.sample(1000,1000,1,false,splitCover);
   check(withBack.coverHint()==SheetInk.LIGHT&&withBack.back()==SheetInk.LIGHT
       &&frontOnly.coverHint()==withBack.coverHint()&&frontOnly.backHint()==SheetInk.DEFAULT,
       "cover hint stays anchored when the back icon disappears");
   var wide=JewelCaseRenderer.SheetControls.sample(1000,500,2,true,splitCover);
   check(wide.cover()==SheetInk.LIGHT_GUARDED&&wide.coverHint()==SheetInk.LIGHT_GUARDED,
       "buttons over glass beyond a wide insert use guarded fallback ink");
  }finally{g.dispose();}
 }
 private static void checkTrackNumbers(){
  var one=track("01","Artist","","release",1001,0);
  var two=track("02","Artist","","release",2,0);
  var six=track("06","Artist","","release",1006,0);
  var eleven=track("11","Artist","","release",1011,0);
  var otherDisc=track("another","Artist","","release",2001,0);
  var untagged=track("unknown","Artist","","release/CD2",0,0);
  var missingTrack=track("third-disc","Artist","","release",3000,0);
  var mixed=JewelCaseBooklet.group(one,List.of(eleven,otherDisc,untagged,missingTrack,six,two,one),true);
  check(mixed.rows().stream().map(JewelCaseBooklet.Row::number).toList()
      .equals(List.of("01","02","06","11","01","02","01")),"packed and plain tags preserve gaps, group by disc and restart for each disc");
  check(mixed.rows().stream().map(JewelCaseBooklet.Row::disc).toList().equals(List.of(1,1,1,1,2,2,3)),
      "packed disc numbers also work in one directory");
  check(mixed.rows().get(4).matches(otherDisc)&&mixed.pageFor(otherDisc,4)==1,"point playback and paging use track identity");
  check(JewelCaseBooklet.Row.from(track("long","Artist","","release",2103,0)).number().equals("103"),
      "three-digit tracks are preserved");
  var raw=track("none","Artist","","release",-1,0);
  check(JewelCaseBooklet.group(raw,List.of(),false).rows().getFirst().number().equals("01"),
      "untagged, partial library access has a usable number");
 }
 private static void checkTrackColumns(){
  var one=track("one","Artist","","release",1001,0);
  var two=track("two","Artist","","release",2002,0);
  var ten=track("ten","Artist","","release",10103,0);
  var multi=JewelCaseBooklet.group(one,List.of(one,two,ten),true);
  var single=JewelCaseBooklet.group(one,List.of(one),true);
  var context=new java.awt.font.FontRenderContext(null,true,true);
  for(float side:new float[]{240,460,680,1024,1360}){
   for(float density:new float[]{1,1.25f,2}){
    int count=JewelCaseRenderer.pageSize(side,density);
    var layout=JewelCaseRenderer.TrackLayout.of(multi,count);
    var singleLayout=JewelCaseRenderer.TrackLayout.of(single,count);
    float discX=JewelCaseRenderer.TrackLayout.NUMBER_X;
    check(singleLayout.discWidth()==0&&singleLayout.trackX()==discX&&singleLayout.titleX()<layout.titleX(),
        "single-disc booklets keep their title space");
    check((discX-JewelCaseRenderer.MARKER_RIGHT)*side>=3&&discX+layout.discWidth()<layout.trackX()
        &&layout.trackX()+layout.trackWidth()<layout.titleX(),"the playing marker, disc and track columns have separate gutters");
    check(layout.titleWidth()>.35f&&layout.titleX()+layout.titleWidth()<JewelCaseRenderer.TrackLayout.TIME_X,
        "a long title has an independent ellipsis boundary before the duration");
    float pixels=Math.round(layout.size()*side*4)/4f;
    for(String family:new String[]{"Microsoft YaHei UI","Noto Sans CJK SC","SansSerif"}){
     var font=new java.awt.Font(family,java.awt.Font.PLAIN,1).deriveFont(pixels);
     for(var row:multi.rows()){
      check(font.getStringBounds("CD"+row.disc(),context).getWidth()<=Math.round(layout.discWidth()*side)
          &&font.getStringBounds(row.number(),context).getWidth()<=Math.round(layout.trackWidth()*side),
          "both columns fit CD1, CD2, CD10, 01 and 103 at the row font size");
     }
    }
    for(int i=1;i<count;i++)
     check(Math.abs(layout.baseline(i)-layout.baseline(i-1)-JewelCaseRenderer.rowHeight(count))<.00001f,
         "every row advances by the same baseline interval");
   }
  }
 }
 private static void checkMaterials()throws Exception{
  var dir=java.nio.file.Path.of("plugin","cd-material");
  var tray=javax.imageio.ImageIO.read(dir.resolve("case-tray.png").toFile());
  var paper=javax.imageio.ImageIO.read(dir.resolve("case-spine.png").toFile());
  var atlas=javax.imageio.ImageIO.read(dir.resolve("case-fittings.png").toFile());
  check(tray.getWidth()==1024&&tray.getHeight()==1024&&(tray.getRGB(0,0)>>>24)==0,
      "the molded tray has a transparent exterior");
  var board=javax.imageio.ImageIO.read(dir.resolve("paper-tray.png").toFile());
  check(board.getWidth()==1024&&board.getHeight()==1024&&!board.getColorModel().hasAlpha(),"opaque printed cardboard");
  int cx=Math.round(JewelCaseDisc.X*board.getWidth());
  // Follow the actual lip after aligning it with the .033 printed sheet.
  int lip=Math.round(JewelCaseRenderer.PAPER_INSET*board.getHeight());
  for(int y:new int[]{lip+10,board.getHeight()-1-lip-10}){
   int notch=board.getRGB(cx,y),deck=board.getRGB(cx+130,y);
   check((notch>>16&255)>(deck>>16&255)+80,"finger recess missing");
  }
  check((board.getRGB(39,500)>>16&255)>160,"paper binding missing");
  checkSpineChannel(tray,paper);
  checkRimComposite(tray,paper);
  for(var part:JewelCaseMaterial.Fitting.values()){
   var sprite=atlas.getSubimage(part.x,part.y,part.width,part.height);
   int center=sprite.getRGB(part.width/2,part.height/2)>>>24;
   check((sprite.getRGB(0,0)>>>24)==0,"fittings have no rectangular backing");
   boolean hub=part==JewelCaseMaterial.Fitting.HUB||part==JewelCaseMaterial.Fitting.VINYL_SPINDLE
       ||part==JewelCaseMaterial.Fitting.REEL_SPINDLE;
   check(hub?center==255:center>0&&center<190,"mounts are opaque and clear fittings transmit the booklet");
   if(part==JewelCaseMaterial.Fitting.VINYL_SPINDLE||part==JewelCaseMaterial.Fitting.REEL_SPINDLE){
    int edges=0;boolean previous=false;
    for(int degree=0;degree<=360;degree++){
     double angle=Math.toRadians(degree);
     int x=(int)(part.width*(.5+.40*Math.cos(angle))),y=(int)(part.height*(.5+.40*Math.sin(angle)));
     boolean tooth=(sprite.getRGB(x,y)>>>24)>170;
     if(degree>0&&tooth!=previous)edges++;
     previous=tooth;
    }
    check(edges==(part==JewelCaseMaterial.Fitting.VINYL_SPINDLE?8:6),"individual molded fingers are visible");
   }
  }
 }
 // CPU reference for a faded tray. Compare only pixels that the opaque
 // printed cover does not hide, using its inverse transform independently.
 private static void checkRimComposite(java.awt.image.BufferedImage tray,java.awt.image.BufferedImage paper){
  int frames=0,visible=0,partials=0;
  float[] matrix=new float[16];
  var insert=JewelCaseOrbit.INSERT;
  for(float density:new float[]{1,1.25f,1.5f,2}){
   float side=542.784f*density;
   for(float zoom:new float[]{.5f,1f,1.28f})for(int direction:new int[]{1,-1}){
    for(int i=0;i<11;i++){
     float pos=(direction==1?28+i:38-i)/60f;
     var closing=JewelCaseOrbit.Closing.at(pos,side,side*.76f*zoom,330);
     float alpha=Math.round(255*(1-closing.shadow()))/255f;
     if(alpha<=0||alpha>=1)continue;
     double angle=Math.PI*closing.progress();
     PlanarPerspective.write(matrix,0,-angle,.1f/side);
     float split=JewelCaseRenderer.coveredTrayWidth(closing,side,matrix);
     if(split<=0||split>=side)continue;
     int w=Math.round(side*closing.scaleX()),h=Math.round(side*closing.scaleY());
     int edge=Math.round(w*split/side);
     int type=java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE;
     var base=new java.awt.image.BufferedImage(w,h,type);
     var full=new java.awt.image.BufferedImage(w,h,type);
     var g=base.createGraphics();
     g.drawImage(tray,0,0,w,h,null);
     g.dispose();
     g=full.createGraphics();
     g.drawImage(base,0,0,null);
     g.drawImage(paper,Math.round(w*.023f),Math.round(h*.133f),Math.round(w*.031f),Math.round(h*.732f),null);
     g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
     g.setColor(java.awt.Color.MAGENTA);
     g.fill(new java.awt.geom.Ellipse2D.Double(w*.099,h*.066,w*.872,h*.872));
     g.dispose();
     var reference=new java.awt.image.BufferedImage(w,h,type);
     var candidate=new java.awt.image.BufferedImage(w,h,type);
     for(var image:new java.awt.image.BufferedImage[]{reference,candidate}){
      g=image.createGraphics();
      g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,w,h);
      g.setComposite(java.awt.AlphaComposite.SrcOver.derive(alpha));
      if(image==candidate){
       g.setClip(0,0,edge,h);g.drawImage(base,0,0,null);
       g.setClip(edge,0,w-edge,h);
      }
      g.drawImage(full,0,0,null);
      g.dispose();
     }
     double cos=Math.cos(angle),sin=Math.sin(angle);
     for(int x=0;x<w;x++){
      double a=(x+.5)/w,u=a/(cos+.1*a*sin);
      for(int y=0;y<h;y++){
       double v=.5+((y+.5)/h-.5)*(1-.1*u*sin);
       if(u>insert.left()&&u<insert.right()&&v>insert.top()+.003&&v<insert.bottom()-.003)continue;
       check(reference.getRGB(x,y)==candidate.getRGB(x,y),"exposed rim, seam and disc must match the complete layer");
       visible++;
      }
     }
     frames++;
     if(edge>0&&edge<w)partials++;
    }
   }
  }
  check(frames>20&&partials==frames&&visible>100000,"partial view coverage at several magnifications");
  System.out.println("PASS Java2D partial fade: "+frames+" frames, "+visible+" visible pixels, four densities, both directions");
 }
 private static void checkSpineChannel(java.awt.image.BufferedImage tray,java.awt.image.BufferedImage paper){
  int side=tray.getWidth();
  int left=Math.round(side*JewelCaseRenderer.SPINE_LEFT),right=Math.round(side*JewelCaseRenderer.SPINE_RIGHT);
  int center=(left+right)/2,rail=tray.getRGB(center,Math.round(side*.125f))>>8&255;
  int ink=JewelCaseRenderer.SPINE_INK>>8&255;
  for(float pos:new float[]{.17f,.35f,.50f,.69f,.82f}){
   int y=Math.round(pos*side);
   int floor=tray.getRGB(center,y)>>8&255;
   int shadow=tray.getRGB(left+2,y)>>8&255,glint=tray.getRGB(right-1,y)>>8&255;
   check(Math.abs(floor-rail)<22,"the molded rail remains continuous behind the paper");
   check(floor-shadow>10&&glint-floor>8,"both molded sidewalls remain visible beside the title");
   for(int x=left-2;x<right+2;x++)
    check((tray.getRGB(x,y)>>8&255)<100,"the underlying tray keeps its graphite finish");
  }
  int sample=paper.getRGB(paper.getWidth()/2,paper.getHeight()/2);
  check(paper.getHeight()>=1024&&(sample>>16&255)>(sample&255)+17&&(sample&255)-ink>145,
      "the packaged paper is warm ivory with dark contrasting lettering");
  var numerals=java.util.Arrays.stream(JewelCaseRenderer.SPINE_NUMERALS)
      .collect(java.util.stream.Collectors.toMap(org.jetbrains.skia.FontFeature::getTag,org.jetbrains.skia.FontFeature::getValue));
  check(numerals.equals(java.util.Map.of("onum",0,"lnum",1,"tnum",1)),
      "the title disables oldstyle figures and uses even-width lining numerals");
  for(float panel:new float[]{240,400,680,1024,1360}){
   float channel=panel*(JewelCaseRenderer.SPINE_RIGHT-JewelCaseRenderer.SPINE_LEFT);
   float type=panel*JewelCaseRenderer.SPINE_WIDTH;
   float insert=channel-panel*2*JewelCaseRenderer.SPINE_PAPER_INSET;
   check(type<insert&&insert<channel&&channel-insert>=panel*.0059f,
       "the paper and lettering leave both molded sidewalls exposed at every panel size");
   checkSpineSpacing(panel*JewelCaseRenderer.SPINE_LENGTH,panel*JewelCaseRenderer.SPINE_STEP,type);
   checkSpineSpacing(panel*JewelCaseRenderer.ORBIT_SPINE_RUN_LENGTH,panel*JewelCaseRenderer.ORBIT_SPINE_STEP,
       JewelCaseRenderer.orbitSpineWidth(panel));
  }
  float step=JewelCaseRenderer.spineCellStep(JewelCaseRenderer.SPINE_LENGTH,JewelCaseRenderer.SPINE_STEP,
      JewelCaseRenderer.SPINE_WIDTH,19);
  check(step<JewelCaseRenderer.SPINE_STEP&&step*19<=JewelCaseRenderer.SPINE_LENGTH+.0001f,
      "a full two-year title uses tighter spacing without losing the trailing year");
 }
 private static void checkSpineSpacing(float length,float maxStep,float width){
  for(int count:new int[]{1,3,19,24,100}){
   float step=JewelCaseRenderer.spineCellStep(length,maxStep,width,count);
   check(step>=width&&step<=maxStep,"upright glyphs retain the full column width");
   if(count*maxStep<=length)check(step==maxStep,"short titles keep their natural spacing");
   if(count*width>length)check(step*count>length,"long titles scroll instead of shrinking");
  }
 }
 private static void checkLatinSpineFit(){
  for(float ink:new float[]{20,25,30}){
   float printed=JewelCaseRenderer.latinSpineScale(19.4f,ink)*ink;
   check(printed>19&&printed<19.4f,"Latin ink fills the column independently of title length");
  }
 }
 private static void checkTrayArtwork()throws Exception{
  float side=400,radius=JewelCaseRenderer.discDiameter(side)*.5f;
  for(var style:DiscSettings.Style.values()){
   var raster=new RootRasterTest.Raster(400,400);
   raster.graphics.setClip(0,0,400,400);
   var face=RootRenderer.paintDiscFace(raster.scope,raster::source,(s,x,y,d)->false,raster::path,
       1,side*.535f,side*.502f,radius,19,style,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.GOLD,
       new RootRenderer.Finishes(),null);
   var mount=JewelCaseRenderer.Mount.forFace(face);
   check(face==style&&mount==(style.reel()?JewelCaseRenderer.Mount.REEL:style.vinyl()?JewelCaseRenderer.Mount.VINYL:JewelCaseRenderer.Mount.CD),
       "each visible face selects its physical fitting");
   if(style!=DiscSettings.Style.CD)
    check(Math.abs(side*mount.radius-radius*(style.reel()?ReelGeometry.SPINDLE_RADIUS:RootRenderer.VINYL_HOLE_RATIO))<.001f,
        "the fixed spindle stays inside the artwork's center hole");
   check((raster.bitmap.getRGB(315,200)>>>24)>0&&raster.saved.isEmpty(),"selected disc renders within the tray and restores the canvas");
  }
  var custom=new RootRasterTest.Raster(400,400);
  var customFace=RootRenderer.paintDiscFace(custom.scope,custom::source,(s,x,y,d)->{
   check(Math.abs(d-2*radius)<.001f,"local disc fits the same tray");
   return true;
  },custom::path,1,214,201,radius,0,DiscSettings.Style.COLORED_VINYL,DiscSettings.VinylColor.BLUE,
      DiscSettings.ReelColor.GOLD,new RootRenderer.Finishes(),null);
  check(customFace==DiscSettings.Style.CD&&custom.circles==0&&custom.sourceCalls==0,"a custom CD takes precedence over the configured vinyl");
  var waiting=new RootRasterTest.Raster(400,400);
  var unresolved=new RootRenderer.Disc(){
   public boolean draw(androidx.compose.ui.graphics.drawscope.DrawScope s,float x,float y,float diameter){
    throw new AssertionError("the old boolean path cannot describe a pending case");
   }
   public RootRenderer.LocalFace localFace(androidx.compose.ui.graphics.drawscope.DrawScope s,float x,float y,float diameter){
    return RootRenderer.LocalFace.PENDING;
   }
  };
  var pendingFace=RootRenderer.paintDiscFace(waiting.scope,waiting::source,unresolved,waiting::path,1,214,201,radius,18,
      DiscSettings.Style.COLORED_VINYL,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.GOLD,new RootRenderer.Finishes(),null);
  check(pendingFace==null&&waiting.circles==0&&waiting.sourceCalls==0&&waiting.saved.isEmpty()
      &&(waiting.bitmap.getRGB(214,201)>>>24)==0,
      "the pending state paints neither a fallback vinyl nor a mounted CD");
  var cache=new RootRenderer.Disc(){
   public boolean draw(androidx.compose.ui.graphics.drawscope.DrawScope s,float x,float y,float diameter){return false;}
   public boolean drawReelFace(androidx.compose.ui.graphics.drawscope.DrawScope s,float x,float y,float diameter){return true;}
  };
  check(RootRenderer.paintDiscFace(custom.scope,custom::source,cache,custom::path,1,214,201,radius,0,
      DiscSettings.Style.REEL,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.GOLD,
      new RootRenderer.Finishes(),null)==DiscSettings.Style.REEL&&custom.circles==0,"a cached reel uses the reel spindle");
  var blank=new RootRenderer.Source(){
   public void draw(androidx.compose.ui.graphics.drawscope.DrawScope s,float w,float h){throw new AssertionError();}
   public boolean blankDisc(){return true;}
  };
  check(RootRenderer.paintDiscFace(custom.scope,blank,cache,custom::path,1,214,201,radius,0,
      DiscSettings.Style.REEL,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.GOLD,
      new RootRenderer.Finishes(),null)==DiscSettings.Style.CD,"the blank CD fallback uses the CD fitting");
 }
 private static MediaItem track(String id,String artist,String albumArtist,String directory,int number,int year){
  return new MediaItem("Track "+id,artist,"Album",albumArtist,"/music/"+directory+"/"+id+".flac",
      id,year,"",number,60_000,false,true);
 }
 private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
