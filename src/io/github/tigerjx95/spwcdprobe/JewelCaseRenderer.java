package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.ClipMode;
import org.jetbrains.skia.Color4f;
import org.jetbrains.skia.ColorAlphaType;
import org.jetbrains.skia.ColorType;
import org.jetbrains.skia.FilterTileMode;
import org.jetbrains.skia.FilterBlurMode;
import org.jetbrains.skia.FontFeature;
import org.jetbrains.skia.Font;
import org.jetbrains.skia.FontMgr;
import org.jetbrains.skia.FontStyle;
import org.jetbrains.skia.Gradient;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.ImageInfo;
import org.jetbrains.skia.MaskFilter;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.PaintMode;
import org.jetbrains.skia.Path;
import org.jetbrains.skia.PathBuilder;
import org.jetbrains.skia.RRect;
import org.jetbrains.skia.SamplingMode;
import org.jetbrains.skia.Shader;
import org.jetbrains.skia.Surface;
import org.jetbrains.skia.Typeface;
import org.jetbrains.skia.paragraph.Alignment;
import org.jetbrains.skia.paragraph.FontCollection;
import org.jetbrains.skia.paragraph.Paragraph;
import org.jetbrains.skia.paragraph.ParagraphBuilder;
import org.jetbrains.skia.paragraph.ParagraphStyle;
import org.jetbrains.skia.paragraph.Shadow;
import org.jetbrains.skia.paragraph.TextStyle;

/** A left-hinged jewel case. Coordinates for the tray, lid and booklet are relative to panel width. */
final class JewelCaseRenderer implements AutoCloseable {
 static final float ROW_TOP=.235f, ROW_BOTTOM=.875f;
 static final float ROW_X=.068f, ROW_RIGHT=.917f;
 static final float MARKER_RIGHT=ROW_X+.007f;
 static final float TOGGLE_X=.832f, TOGGLE_TOP=.064f, TOGGLE_W=.086f, TOGGLE_H=.072f;
 static final float TOGGLE_CENTER_Y=TOGGLE_TOP+TOGGLE_H*.5f;
 private static final float SHEET_ICON_SIZE=TOGGLE_H*.62f;
 static final float REAR_TOGGLE_X=TOGGLE_X-TOGGLE_W;
 static final float HINT_RIGHT=TOGGLE_X+TOGGLE_W*.5f-.020f-.014f, HINT_SIZE=.0235f;
 static final float METADATA_TOP=.148f, METADATA_BOTTOM=.178f;
 private static final float METADATA_SIZE=.029f;
 private static final float TITLE_LEFT=.075f, TITLE_TOP=.074f, TITLE_SIZE=.050f;
 static final float PAGE_TOP=.893f, PAGE_W=.103f, PAGE_H=.068f;
 static final float PREV_X=.69f, NEXT_X=.814f;
 private static final Method PROJECT=projection();
 private static final float[] HINGES={.044f,.887f}, PAPER_CLIPS={.142f,.795f};
 private static final float DISC_X=.535f, DISC_Y=.502f, DISC_RADIUS=.436f;
 private static final float PAPER_INSET=.033f;
 private static final int COVER_PAPER=0xffd9d4c8;
 // Physical bounds of the molded channel in case-tray.png (build_jewel_case.py).
 static final float SPINE_LEFT=.020f, SPINE_RIGHT=.057f, SPINE_TOP=.130f, SPINE_BOTTOM=.868f;
 static final float SPINE_PAPER_INSET=.003f;
 static final float SPINE_GUTTER=.004f, SPINE_END_INSET=.030f;
 static final float SPINE_WIDTH=SPINE_RIGHT-SPINE_LEFT-2*SPINE_GUTTER;
 static final float SPINE_LENGTH=SPINE_BOTTOM-SPINE_TOP-2*SPINE_END_INSET, SPINE_STEP=.039f;
 static final float ORBIT_SPINE_PAPER_LEFT=.17f, ORBIT_SPINE_PAPER_RIGHT=.77f;
 static final float ORBIT_SPINE_PAPER_TOP=.029f, ORBIT_SPINE_PAPER_BOTTOM=.971f;
 static final float ORBIT_SPINE_INSET=.025f, ORBIT_SPINE_RUN_LENGTH=.85f, ORBIT_SPINE_STEP=.058f;
 private static final String VERTICAL_DASH="│";
 static final int SPINE_INK=0xff362821;
 static final FontFeature[] SPINE_NUMERALS={new FontFeature("onum",false),new FontFeature("lnum"),new FontFeature("tnum")};
 private static final float[] SPINE_RULE_INSETS={.009f,.0135f};
 private final Paint paint=new Paint();
 private static final Method TEXT_COLOR=textSetter("setColor"), TEXT_SIZE=textSetter("setFontSize"),
     TEXT_FAMILIES=textSetter("setFontFamilies"), TEXT_WEIGHT=textSetter("setFontStyle"),
     TEXT_SPACING=textSetter("setLetterSpacing");
 private static final String[] FAMILIES={"Microsoft YaHei UI","Microsoft YaHei","Segoe UI","Noto Sans CJK SC","sans-serif"};
 private static final String[] LATIN_SPINE={"Times New Roman","Liberation Serif","Noto Serif","Noto Serif CJK SC","SimSun","Songti SC","Microsoft YaHei","serif"};
 private static final String[] CJK_SPINE={"Noto Serif CJK SC","SimSun","Songti SC","Microsoft YaHei","sans-serif"};
 private static final int NORMAL=fontStyle("NORMAL"), BOLD=fontStyle("BOLD"), BOLD_ITALIC=fontStyle("BOLD_ITALIC");
 private static final Method MATCH_FAMILIES=fontFamilyMatcher();
 private final JewelCaseMaterial material;
 private final RootRenderer.Finishes finishes=new RootRenderer.Finishes();
 private final float[] matrix=new float[16],orbitMatrix=new float[16];
 private BookletLayerKey bookletLayerKey;
 private Image bookletLayer;
 private boolean bookletLayerAttempted;
 private final FontCollection fonts=new FontCollection().setDefaultFontManager(FontMgr.Companion.getDefault());
 private final LinkedHashMap<Text,Typeset> paragraphs=new LinkedHashMap<>(64,.75f,true);
 private final Shader tray=gradient(.05f,.015f,1f,.92f,new float[]{0,.24f,.57f,.82f,1},
     0xd04e5560,0xbb222933,0xbd303641,0xd01b2028,0xd22d343d);
 private final Shader acrylic=gradient(.02f,.01f,.98f,.85f,new float[]{0,.12f,.35f,.68f,.91f,1},
     0x49dce5ef,0x1ca4b3c5,0x01788896,0x068994a6,0x19bac7d0,0x3ad7e0e6);
 private final Shader paper=gradient(.07f,.03f,.95f,1f,new float[]{0,.46f,.83f,1},
     0xff222a34,0xff141c26,0xff0e1721,0xff131923);
 private final Shader rearPaper=gradient(.04f,.02f,1f,.96f,new float[]{0,.50f,1},
     0xffeee3cd,0xffe6d5b6,0xffcdb998);
 private final Shader orbitRearTray=gradient(0,.025f,.93f,1,new float[]{0,.17f,.61f,1},
     0xbd66737e,0xab3f4953,0xba1d232b,0xcc10161d);
 private final Shader orbitFrontLid=gradient(.02f,.015f,.94f,1,new float[]{0,.20f,.56f,.86f,1},
     0x739eafb7,0x52c1d1d7,0x4259676c,0x5464777e,0x56414c54);
 private final Shader orbitRearShell=gradient(.02f,.015f,.94f,1,new float[]{0,.20f,.56f,.86f,1},
     0x88919fa8,0x66a7b7c0,0x57515f68,0x6a596b75,0x69404c56);
 private final Shader orbitSpineWall=gradient(0,0,1,0,new float[]{0,.09f,.23f,.43f,.72f,.91f,1},
     0xce9eaeba,0xe137414b,0xda52606c,0xe92a3038,0xec20262c,0xf11e252d,0xb9556572);
 private final Shader orbitTrayEdge=gradient(0,.10f,1,.34f,new float[]{0,.14f,.42f,.68f,.95f,1},
     0xe0434f59,0xf02d3740,0xf1232d35,0xf5172028,0xf239454f,0xe064737c);
 private final Shader orbitLidEdge=gradient(0,0,.67f,.025f,new float[]{0,.07f,.15f,.25f,.65f,.9f,1},
     0x5a718999,0xc3d8eaf3,0x909bafbc,0x31476a7d,0x30728c9c,0x517e96a6,0x9c455867);
 private final Shader orbitEdgeGlint=gradient(.03f,0,.04f,1,new float[]{0,.10f,.31f,.58f,.82f,1},
     0x28a5bdcc,0x6fc8dde8,0xade5f1f9,0x79c1d9e8,0x4d9fbbc9,0x26a7bac7);
 private final Shader orbitLatch=gradient(.21f,0,.54f,0,new float[]{0,.32f,.73f,1},
     0x8dc9dce9,0x6294a9b8,0x2d718998,0x48526370);
 // Both faces share the beam profile. The front carries a slightly
 // cooler tint so the reflection reads on white artwork.
 static final int ORBIT_FRONT_GLINT=0x3bd5deeb, ORBIT_REAR_GLINT=0x32e4eef7;
 private final Shader orbitFrontReflection=faceReflection(ORBIT_FRONT_GLINT);
 private final Shader orbitRearReflection=faceReflection(ORBIT_REAR_GLINT);
 private final Shader glare=gradient(.07f,.02f,.93f,.65f,new float[]{0,.30f,.41f,.45f,.485f,.50f,.56f,.65f,1},
     0x00ffffff,0x00ffffff,0x10e6eff5,0x07e9eef5,0x33f5f8fa,0x14ebf0f5,0x09edf3f6,0x00ffffff,0x00ffffff);
 private final Shader contact=gradient(0,.968f,0,1.026f,new float[]{0,.26f,.49f,1},
     0x00000000,0x7803090e,0x3803090e,0x00000000);
 private final Shader hub=gradient(DISC_X-.04f,DISC_Y-.039f,DISC_X+.042f,DISC_Y+.045f,new float[]{0,.30f,.55f,.82f,1},
     0xffa6aeb6,0xff656f7c,0xff464d58,0xff333b44,0xff7c8790);
 private float opacity=1;
 private Image rearArtwork;
 private MaskFilter orbitBlur;
 private float orbitBlurSigma;
 private record SpinePart(String value,float advance,boolean rotated){}
 private record SpineLayout(String title,float width,float length,float step,List<SpinePart> parts,float run){}
 private SpineLayout spineLayout;
 private final Marquee bookletMarquee=new Marquee(),spineMarquee=new Marquee();
 private long nextTitleMovement=Long.MAX_VALUE;
 private long nextTitleFrame;
 private enum Lettering { BODY, BOOKLET_TITLE, TRACK, METADATA, LATIN_SPINE, CJK_SPINE, ORBIT_MARK }
 enum OrbitControl {
  ENTER("360° 欣赏",0,true), RESET("复位",-35,true), RETURN("返回盒内",35,false);
  static final float HIT_WIDTH=50, HEIGHT=42, BOX_GAP=14, TOP_INSET=4, SIDE_ROOM=8;
  static final float ICON_SIZE=32, ENTRY_SIZE=34;
  static final float ENTRY_RING_RADIUS=14, ENTRY_RING_STROKE=2.1f;
  private static final float ENTRY_TEXT_GAP=1.45f;
  private static final float HINT_GAP=5, HINT_WIDTH=96;
  final String label;
  private final int offset;
  private final boolean hintOnLeft;
  OrbitControl(String label,int offset,boolean hintOnLeft){
   this.label=label;this.offset=offset;this.hintOnLeft=hintOnLeft;
  }
  boolean visible(boolean inspecting){return inspecting!=(this==ENTER);}
  float centerX(float width,float density){return width*.5f+offset*density;}
  static float rowTop(float boxTop,float density){return boxTop-(HEIGHT+BOX_GAP)*density;}
  static float entryScale(float width,float height,float density){
   return Math.min(density,Math.min(width,height)/ENTRY_SIZE);
  }
  static float entryTextScale(float width,float height){
   float innerRadius=ENTRY_RING_RADIUS-ENTRY_RING_STROKE*.5f-ENTRY_TEXT_GAP;
   return Math.min(1,innerRadius/Math.max(1,(float)Math.hypot(width*.5f,height*.5f)));
  }
  OrbitHint hint(float width,float height,float density){
   float center=centerX(width,density);
   float inset=(HIT_WIDTH*.5f+HINT_GAP)*density;
   float edge=center+(hintOnLeft?-inset:inset);
   float left=hintOnLeft?Math.max(0,edge-HINT_WIDTH*density):edge;
   float right=hintOnLeft?edge:Math.min(width,edge+HINT_WIDTH*density);
   return new OrbitHint(left,height*.5f,right-left,hintOnLeft?Alignment.RIGHT:Alignment.LEFT);
  }
 }
 record OrbitHint(float x,float centerY,float width,Alignment alignment){}
 enum Mount {
  CD(JewelCaseMaterial.Fitting.HUB,.056f,12),
  VINYL(JewelCaseMaterial.Fitting.VINYL_SPINDLE,DISC_RADIUS*RootRenderer.VINYL_HOLE_RATIO,4),
  REEL(JewelCaseMaterial.Fitting.REEL_SPINDLE,DISC_RADIUS*ReelGeometry.SPINDLE_RADIUS,3);
  final JewelCaseMaterial.Fitting sprite;
  final float radius;
  final int teeth;
  Mount(JewelCaseMaterial.Fitting sprite,float radius,int teeth){this.sprite=sprite;this.radius=radius;this.teeth=teeth;}
  static Mount forFace(DiscSettings.Style face){return face.reel()?REEL:face.vinyl()?VINYL:CD;}
 }
 private record Text(String value,float size,float width,float maxHeight,int color,Alignment alignment,Lettering lettering){}
 private static final Text ORBIT_LABEL=new Text("360°",12,64,0,0xfff1f5fa,Alignment.CENTER,Lettering.ORBIT_MARK);
 private record Typeset(Paragraph paragraph,float width,float height,float scale,float centerY,float inkBottom) implements AutoCloseable {
  @Override public void close(){paragraph.close();}
 }

 JewelCaseRenderer(JewelCaseMaterial material){
  this.material=material;
  paint.setAntiAlias(true);
 }
 static int pageSize(float side,float density){return Math.max(3,Math.min(11,(int)(side*.64f/(31*density))));}
 static float rowHeight(int rows){return (ROW_BOTTOM-ROW_TOP)/rows;}
 boolean titleFrameDue(long now){
  if(now<nextTitleMovement||now<nextTitleFrame)return false;
  nextTitleFrame=now+32_000_000L;
  return true;
 }
 private static final class Marquee {
  private String title;
  private float extent;
  private long started;
  long elapsed(String title,float extent,long now){
   if(!title.equals(this.title)||extent!=this.extent){
    this.title=title;
    this.extent=extent;
    started=now;
   }
   return now-started;
  }
  void clear(){title=null;}
 }
 // A negative phase is the remaining hold at the beginning of this cycle.
 static double marqueePhase(long elapsed,float distance,float speed){
  return Math.max(0,elapsed)/1_000_000_000d%(1.15+distance/speed)-1.15;
 }
 static float marqueeOffset(long elapsed,float distance,float speed){
  return (float)(Math.max(0,marqueePhase(elapsed,distance,speed))*speed);
 }
 /** All pages reserve the same number columns. Dimensions are fractions of the booklet side. */
 record TrackLayout(float height,float size,float discWidth,float trackX,float trackWidth,float titleX){
  static final float NUMBER_X=MARKER_RIGHT+.014f, GAP=.016f, TIME_X=.751f, TIME_WIDTH=.145f;
  static TrackLayout of(JewelCaseBooklet.Album album,int count){
   var rows=album.rows();
   int lastDisc=rows.isEmpty()?0:rows.getLast().disc();
   boolean multi=!rows.isEmpty()&&rows.getFirst().disc()!=lastDisc;
   // Leave bearing room for the regular sans-serif digits and the two capital letters.
   float discEm=multi?1.65f+.72f*Integer.toString(lastDisc).length():0;
   float trackEm=.72f*Math.max(2,Integer.toString(album.maxTrack()).length());
   float height=rowHeight(count);
   float numberSpace=TIME_X-NUMBER_X-.16f-3*GAP;
   float size=Math.min(Math.min(.040f,height*.55f),numberSpace/(discEm+trackEm));
   float discWidth=discEm*size;
   float trackX=multi?NUMBER_X+discWidth+GAP:NUMBER_X;
   float trackWidth=Math.max(.053f,trackEm*size);
   float titleX=Math.max(.162f,trackX+trackWidth+GAP);
   return new TrackLayout(height,size,discWidth,trackX,trackWidth,titleX);
  }
  float baseline(int row){return ROW_TOP+(row+.45f)*height+size*.34f;}
  float titleWidth(){return TIME_X-GAP-titleX;}
 }
 static float discDiameter(float side){return 2*DISC_RADIUS*side;}
 static String toggleLabel(boolean showingCover){return showingCover?"显示曲目列表":"显示封面";}
 static String rearLabel(boolean showingRear,boolean showingCover){
  return !showingRear?"显示背封":showingCover?"返回封面":"返回曲目";
 }
 // Sample in the same inset square as the printed artwork. Front and rear
 // controls share this geometry even when only one button is available.
 record SheetControls(SheetInk cover,SheetInk back,SheetInk hint,SheetInk longHint){
  static final SheetControls BOOKLET=uniform(SheetInk.DEFAULT);
  static final SheetControls UNKNOWN=uniform(SheetInk.LIGHT_GUARDED);
  private static SheetControls uniform(SheetInk ink){return new SheetControls(ink,ink,ink,ink);}
  // The crossover where pure black and white have equal contrast.
  private static final double CROSSOVER=Math.sqrt(.05*1.05)-.05;
  private static final double[] LINEAR=linearChannels();
  private static double[] linearChannels(){
   var result=new double[256];
   for(int i=0;i<256;i++){
    double c=i/255d;
    result[i]=c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);
   }
   return result;
  }
  static SheetControls sample(BufferedImage scan){
   return sample(scan.getWidth(),scan.getHeight(),1f,true,scan::getRGB);
  }
  static SheetControls sample(int w,int h,float aspect,boolean hasRear,CoverWhiteBorders.Pixels pixels){
   float right=HINT_RIGHT-(hasRear?TOGGLE_W:0);
   var image=new Print(w,h,(1-2*PAPER_INSET)*RootRenderer.fittedWidth(1,aspect),
       (1-2*PAPER_INSET)*RootRenderer.fittedHeight(1,aspect),pixels);
   return new SheetControls(
       ink(image,TOGGLE_X+TOGGLE_W*.5f,SHEET_ICON_SIZE,SHEET_ICON_SIZE),
       hasRear?ink(image,REAR_TOGGLE_X+TOGGLE_W*.5f,SHEET_ICON_SIZE,SHEET_ICON_SIZE):SheetInk.DEFAULT,
       ink(image,right-2*HINT_SIZE,4*HINT_SIZE,HINT_SIZE),
       ink(image,right-3*HINT_SIZE,6*HINT_SIZE,HINT_SIZE));
  }
  SheetInk forHint(String label){return label.length()>4?longHint:hint;}
  private record Print(int w,int h,float width,float height,CoverWhiteBorders.Pixels pixels){
   long pixel(float x,float y){
    float u=(x-.5f)/width+.5f,v=(y-.5f)/height+.5f;
    // Outside a fitted non-square cover the underlying glass is translucent.
    if(u<0||u>=1||v<0||v>=1)return -1;
    return Integer.toUnsignedLong(pixels.color(Math.min(w-1,(int)(u*w)),Math.min(h-1,(int)(v*h))));
   }
  }
  private static double channel(int argb,int shift){
   int a=argb>>>24,c=(argb>>>shift)&255;
   if(a<255)c=(c*a+((COVER_PAPER>>>shift)&255)*(255-a)+127)/255;
   return LINEAR[c];
  }
  private static SheetInk ink(Print image,float center,float width,float height){
   int cols=width>height?33:13,rows=11,bright=0,dim=0;
   for(int j=0;j<rows;j++){
    float y=TOGGLE_CENTER_Y+((j+.5f)/rows-.5f)*height;
    for(int i=0;i<cols;i++){
     float x=center+((i+.5f)/cols-.5f)*width;
     long sample=image.pixel(x,y);
     if(sample<0)continue;
     int color=(int)sample;
     double luma=.2126*channel(color,16)+.7152*channel(color,8)+.0722*channel(color,0);
     if(luma>=CROSSOVER)bright++;else dim++;
    }
   }
   int count=cols*rows;
   if(bright+dim==0)return SheetInk.LIGHT_GUARDED;
   boolean guard=bright+dim<count||Math.min(bright,dim)*25>=count;
   if(bright>=dim)return guard?SheetInk.DARK_GUARDED:SheetInk.DARK;
   return guard?SheetInk.LIGHT_GUARDED:SheetInk.LIGHT;
  }
 }
 record RearPixels(int width,int height,byte[] pixels,SheetControls controls){
  static RearPixels prepare(BufferedImage image){
   return image==null?null:new RearPixels(image.getWidth(),image.getHeight(),DiscArtwork.pixels(image),SheetControls.sample(image));
  }
 }
 SheetControls setRearArtwork(RearPixels artwork){
  if(rearArtwork!=null){rearArtwork.close();rearArtwork=null;}
  Image next=null;
  if(artwork!=null){
   int w=artwork.width(),h=artwork.height();
   next=Image.Companion.makeRaster(new ImageInfo(w,h,ColorType.BGRA_8888,ColorAlphaType.PREMUL),
       artwork.pixels(),w*4);
  }
  rearArtwork=next;
  return next==null?null:artwork.controls();
 }
 static float hinge(float progress){return .5f+.5f*progress;}
 static float lidDepth(float progress){
  float t=Math.clamp(progress,0f,1f);
  return .013f*(float)Math.sin(Math.PI*Math.min(t,1-t));
 }
 static float glareOffset(float progress){return -.24f+.48f*ease(progress);}
 static float blankTrayOpacity(float progress){return ease((progress-.025f)/.165f);}
 void prepareDisc(float side,DiscSettings.Style style,DiscSettings.VinylColor color,DiscSettings.ReelColor reelColor)throws Exception{
  RootRenderer.prepareDiscFace(side*DISC_RADIUS,style,color,reelColor,ComposeHostBindings::path,finishes);
 }

 void drawOrbit(DrawScope scope,RootRenderer.Source source,float width,float side,float aspect,
     JewelCaseOrbit.Pose pose,float size,float centerY,String title,boolean hasRear)throws Exception{
  nextTitleMovement=Long.MAX_VALUE;
  var panels=JewelCaseOrbit.panels(pose);
  var compose=scope.getDrawContext().getCanvas();
  var canvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(compose);
  compose.save();
  try{
   compose.translate(width*.5f,centerY);
   orbitShadow(canvas,panels,size,side,1);
   for(var panel:panels){
    compose.save();
    try{
     panel.edgeFromFront().write(orbitMatrix,size);
     PROJECT.invoke(compose,(Object)orbitMatrix);
     var normal=pose.turn(panel.face().normal);
     float gloss=JewelCaseOrbit.gloss(normal);
     switch(panel.face()){
      case FRONT->orbitFront(scope,canvas,source,size,aspect,gloss,normal);
      case BACK->orbitBack(canvas,size,gloss,normal,hasRear);
      case SPINE->orbitSpine(canvas,size,title,gloss);
      case EDGE,TOP,BOTTOM->orbitEdge(canvas,size,panel.face()==JewelCaseOrbit.Face.EDGE,gloss);
     }
    }finally{compose.restore();}
   }
  }finally{compose.restore();}
 }

 private void orbitShadow(Canvas c,List<JewelCaseOrbit.Panel> panels,float size,float side,float alpha){
  float sigma=Math.max(2,Math.round(side*.014f));
  if(orbitBlur==null||sigma!=orbitBlurSigma){
   if(orbitBlur!=null)orbitBlur.close();
   orbitBlur=null;
   orbitBlur=MaskFilter.Companion.makeBlur(FilterBlurMode.NORMAL,sigma,true);
   orbitBlurSigma=sigma;
  }
  var faces=JewelCaseOrbit.projectedFaces(panels,size);
  try(var silhouette=orbitPath(faces);var shadow=orbitPath(JewelCaseOrbit.shadow(faces,side))){
   c.save();
   try{
    // The shadow lives on the background. A translucent case face should
    // not carry the blurred copy of its own silhouette.
    c.clipPath(silhouette,ClipMode.DIFFERENCE,true);
    ink(Math.round(0x60*alpha)<<24|0x0b1018,0);
    paint.setMaskFilter(orbitBlur);
    try{c.drawPath(shadow,paint);}finally{paint.setMaskFilter(null);}
   }finally{c.restore();}
  }
 }
 private static Path orbitPath(List<List<JewelCaseOrbit.ScreenPoint>> faces){
  try(var builder=new PathBuilder()){
   for(var face:faces){
    var first=face.getFirst();
    builder.moveTo(first.x(),first.y());
    for(int i=1;i<face.size();i++){
     var point=face.get(i);
     builder.lineTo(point.x(),point.y());
    }
    builder.closePath();
   }
   return builder.detach();
  }
 }

 private void orbitFront(DrawScope scope,Canvas c,RootRenderer.Source source,float side,float aspect,float gloss,
     JewelCaseOrbit.Point normal)throws Exception{
  c.save();
  try{
   c.scale(side,side);
   var insert=JewelCaseOrbit.INSERT;
   c.save();
   try{
    // Only the exposed rim needs the plastic undercoat behind an opaque
    // insert. Keep the full undercoat for translucent and grazing views.
    if(side>=200&&normal.z()>.65&&source.opaqueCover())
     c.clipRect(.04f,.04f,.96f,.96f,ClipMode.DIFFERENCE,false);
    tinted(c,0,0,1,1,.009f,orbitFrontLid,1);
   }finally{c.restore();}
   c.save();
   try{
    c.clipRRect(RRect.Companion.makeXYWH(insert.left(),insert.top(),insert.width(),insert.height(),.003f),true);
    if(source.blankDisc()){
     // Keep the native placeholder centered and undistorted on a case without artwork.
     c.translate(.5f,.5f);
     c.scale(JewelCaseOrbit.HEIGHT*.78f,.78f);
     c.translate(-.5f,-.5f);
     c.scale(1/side,1/side);
     RootRenderer.paintCaseCover(scope,source,ComposeHostBindings::path,side,aspect,null,0);
    }else{
     c.translate(insert.left(),insert.top());
     float w=Math.max(1,Math.round(side*insert.width())),h=Math.max(1,Math.round(side*insert.height()));
     c.scale(insert.width()/w,insert.height()/h);
     source.draw(scope,w,h);
     source.drawSleeveOverlay(scope,w,h);
    }
   }finally{c.restore();}
   orbitReflection(c,orbitFrontReflection,frontReflectionStrength(gloss),(float)normal.x());
   orbitFaceRim(c,insert,gloss,normal,1,0x57283136);
  }finally{c.restore();}
 }

 private void orbitBack(Canvas c,float side,float gloss,JewelCaseOrbit.Point normal,boolean hasRear){
  c.save();
  try{
   c.scale(side,side);
   tinted(c,0,0,1,1,.009f,orbitRearShell,1);
   var insert=JewelCaseOrbit.INSERT;
   // Keep the dark tray inside the rim, including under transparent scan pixels.
   tinted(c,insert.left(),insert.top(),insert.right(),insert.bottom(),.003f,orbitRearTray,.76f);
   c.save();
   try{
    c.clipRRect(RRect.Companion.makeXYWH(insert.left(),insert.top(),insert.width(),insert.height(),.003f),true);
    if(hasRear&&rearArtwork!=null){
     rearPrint(c,insert.left(),insert.top(),insert.right(),insert.bottom());
    }else{
     c.translate(.5f,.5f);
     c.scale(1,1/JewelCaseOrbit.HEIGHT);
     circle(c,0,0,.406f,0x3d0b1017,.009f);
     circle(c,0,0,.401f,0x4596a5b4,.0025f);
     circle(c,0,0,.046f,0x8096a5b4,.0025f);
     circle(c,0,0,.034f,0x45202a33,.006f);
    }
   }finally{c.restore();}
   orbitReflection(c,orbitRearReflection,gloss,(float)normal.x());
   orbitFaceRim(c,insert,gloss,normal,.82f,0x75232e37);
  }finally{c.restore();}
 }
 private void rearPrint(Canvas c,float left,float top,float right,float bottom){
  c.drawImageRect(rearArtwork,0,0,rearArtwork.getWidth(),rearArtwork.getHeight(),left,top,right,bottom,
      SamplingMode.Companion.getLINEAR(),null,true);
 }
 private void leftRearPrint(Canvas c,float side,float corner){
  c.save();
  try{
   c.scale(side,side);
   float radius=corner/side;
   paperEdge(c,0,0,1,1,radius,true);
   c.clipRRect(RRect.Companion.makeXYWH(0,0,1,1,radius),true);
   rearPrint(c,0,0,1,1);
  }finally{c.restore();}
 }

 static float frontReflectionStrength(float gloss){return Math.min(.97f,.47f+.92f*gloss);}
 private static Shader faceReflection(int peak){
  int tint=peak&0xffffff, alpha=peak>>>24;
  return gradient(.05f,0,.81f,.27f,new float[]{0,.20f,.39f,.53f,.67f,1},
      tint,Math.round(.24f*alpha)<<24|tint,peak,Math.round(.40f*alpha)<<24|tint,
      Math.round(.08f*alpha)<<24|tint,tint);
 }
 private void orbitReflection(Canvas c,Shader reflection,float strength,float turn){
  if(reflection==null)return;
  c.save();
  try{
   c.clipRRect(RRect.Companion.makeXYWH(.007f,.007f,.986f,.986f,.009f),true);
   c.translate(turn*.35f,0);
   tinted(c,-.38f,0,1.38f,1,0,reflection,strength);
  }finally{c.restore();}
 }
 private void orbitFaceRim(Canvas c,JewelCaseOrbit.Insert insert,float gloss,JewelCaseOrbit.Point normal,
     float glintStrength,int insertEdge){
  // The mold line, plastic bevel and printed insert sit at different depths.
  strokeBox(c,.0025f,.003f,.9975f,.997f,.010f,.0025f,0x7a2d3c46);
  strokeBox(c,.008f,.009f,.992f,.991f,.009f,.0054f,0x46dfebee);
  float grooveX=.0118f,grooveY=grooveX/JewelCaseOrbit.HEIGHT;
  strokeBox(c,grooveX,grooveY,1-grooveX,1-grooveY,.005f,.0015f,0x5c536973);
  strokeBox(c,insert.left(),insert.top(),insert.right(),insert.bottom(),.003f,.0016f,insertEdge);
  float left=Math.clamp(.69f-(float)normal.x()*.52f,.20f,.94f);
  float top=Math.clamp(.73f-(float)normal.y()*.52f,.20f,.94f);
  line(c,.025f,.008f,.975f,.008f,.0026f,rimGlint(gloss,top,glintStrength));
  line(c,.007f,.026f,.007f,.974f,.0026f,rimGlint(gloss,left,glintStrength));
  line(c,.025f,.992f,.975f,.992f,.0021f,rimGlint(gloss,1-top,glintStrength));
  line(c,.993f,.026f,.993f,.974f,.0021f,rimGlint(gloss,1-left,glintStrength));
 }
 private static int rimGlint(float gloss,float facing,float strength){
  return Math.round((.085f+.46f*facing+.18f*gloss)*strength*255)<<24|0xeaf5fa;
 }

 private void orbitEdge(Canvas c,float side,boolean opening,float gloss){
  c.save();
  try{
   c.scale(side,side);
   // Local x runs from the clear front lip to the back shell on all three sides.
   tinted(c,0,0,.965f,1,0,orbitTrayEdge,1);
   tinted(c,.965f,0,1,1,0,orbitRearShell,1);
   plate(c,.73f,.008f,.94f,.992f,.013f,0x3d121c23);
   plate(c,.936f,.009f,.970f,.991f,.011f,0x3d8595a0);
   tinted(c,.012f,.006f,.668f,.994f,.018f,orbitLidEdge,1);
   plate(c,.018f,.007f,.040f,.993f,.010f,0x7799afbc);
   tinted(c,.041f,.011f,.088f,.989f,.013f,orbitEdgeGlint,.32f+gloss*.68f);
   // The two shells overlap above a narrow recessed seam.
   plate(c,.630f,.010f,.668f,.990f,.009f,0x50657783);
   plate(c,.668f,0,.712f,1,0,0xeb091219);
   plate(c,.712f,.013f,.735f,.987f,.009f,0x658196a4);
   float length=opening?.050f:.027f;
   float inset=opening?.092f:.072f;
   orbitLatch(c,inset,length,gloss);
   orbitLatch(c,1-inset-length,length,gloss);
  }finally{c.restore();}
 }
 private void orbitLatch(Canvas c,float top,float length,float gloss){
  float bottom=top+length;
  plate(c,.214f,top+.003f,.556f,bottom+.003f,.011f,0x660a151c);
  tinted(c,.214f,top,.548f,bottom,.010f,orbitLatch,.76f+gloss*.24f);
  plate(c,.237f,top+.002f,.529f,top+.005f,.002f,0x7db2c6d3);
  plate(c,.234f,bottom-.004f,.529f,bottom-.002f,.001f,0x59424f5a);
 }
 private void orbitSpine(Canvas c,float side,String title,float gloss)throws Exception{
  c.save();
  try{
   c.scale(side,side);
   // The spine runs from the rear lip towards the front lid.
   tinted(c,.035f,0,1,1,0,orbitSpineWall,1);
   tinted(c,0,0,.035f,1,0,orbitRearShell,1);
   int highlight=Math.round((.18f+gloss*.60f)*255)<<24|0xd5e4ed;
   line(c,.116f,.013f,.116f,.987f,.024f,highlight);
   line(c,.78f,.015f,.78f,.985f,.028f,0xa51a2028);
   ink(0xffffffff,0);
   if(!material.drawSpine(c,paint,ORBIT_SPINE_PAPER_LEFT,ORBIT_SPINE_PAPER_TOP,ORBIT_SPINE_PAPER_RIGHT,ORBIT_SPINE_PAPER_BOTTOM))
    tinted(c,ORBIT_SPINE_PAPER_LEFT,ORBIT_SPINE_PAPER_TOP,ORBIT_SPINE_PAPER_RIGHT,ORBIT_SPINE_PAPER_BOTTOM,.006f,rearPaper,.91f);
   spineRules(c,ORBIT_SPINE_PAPER_LEFT,ORBIT_SPINE_PAPER_TOP,ORBIT_SPINE_PAPER_RIGHT,ORBIT_SPINE_PAPER_BOTTOM,.065f);
  }finally{c.restore();}
  if(title==null||title.isBlank())return;
  float across=JewelCaseOrbit.DEPTH/JewelCaseOrbit.HEIGHT;
  c.save();
  try{
   c.clipRect(side*(ORBIT_SPINE_PAPER_LEFT+ORBIT_SPINE_INSET),side*(.5f-ORBIT_SPINE_RUN_LENGTH*.5f),
       side*(ORBIT_SPINE_PAPER_RIGHT-ORBIT_SPINE_INSET),side*(.5f+ORBIT_SPINE_RUN_LENGTH*.5f),false);
   c.translate(side*(ORBIT_SPINE_PAPER_LEFT+ORBIT_SPINE_PAPER_RIGHT)*.5f,side*.5f);
   // The projection already scales this panel by its physical depth. Restore
   // equal horizontal and vertical units before shaping the paper insert.
   c.scale(1/across,1);
   printSpineTitle(c,title,orbitSpineWidth(side),side*ORBIT_SPINE_RUN_LENGTH,side*ORBIT_SPINE_STEP);
  }finally{c.restore();}
 }
 static float orbitSpineWidth(float side){
  return side*(ORBIT_SPINE_PAPER_RIGHT-ORBIT_SPINE_PAPER_LEFT-2*ORBIT_SPINE_INSET)
      *JewelCaseOrbit.DEPTH/JewelCaseOrbit.HEIGHT;
 }

 void orbitEntryMark(DrawScope scope,float density)throws Exception{
  var canvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(scope.getDrawContext().getCanvas());
  long size=RootRenderer.drawSize(scope);
  float width=RootRenderer.x(size),height=RootRenderer.y(size);
  float scale=OrbitControl.entryScale(width,height,density);
  if(scale<=0)return;
  canvas.save();
  try{
   canvas.translate(width*.5f,height*.5f);
   canvas.scale(scale,scale);
   circularArrow(canvas,OrbitControl.ENTRY_RING_RADIUS,4,313,OrbitControl.ENTRY_RING_STROKE,0xfff1f5fa);
   var label=typeset(ORBIT_LABEL);
   canvas.scale(label.scale(),label.scale());
   label.paragraph().paint(canvas,-ORBIT_LABEL.width()*.5f,-label.centerY());
  }finally{canvas.restore();}
 }

 private void circularArrow(Canvas c,float radius,float start,float sweep,float width,int color){
  arc(c,0,0,radius,start,sweep,width,color);
  double angle=Math.toRadians(start+sweep);
  float radialX=(float)Math.cos(angle),radialY=(float)Math.sin(angle);
  float direction=Math.signum(sweep),dx=-direction*radialY,dy=direction*radialX;
  float x=radius*radialX,y=radius*radialY;
  float baseX=x-dx*5f,baseY=y-dy*5f;
  line(c,x,y,baseX+radialX*2.8f,baseY+radialY*2.8f,width,color);
  line(c,x,y,baseX-radialX*2.8f,baseY-radialY*2.8f,width,color);
 }

 void draw(DrawScope scope,RootRenderer.Source source,RootRenderer.Disc disc,RootRenderer.CoverLayer coverLayer,
     float side,float aspect,float corner,float progress,float angle,
     DiscSettings.Style style,DiscSettings.VinylColor color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,SheetControls controls,
     boolean hasRear,boolean showRear,String hint,int page,int pageSize,
     JewelCaseOrbit.Closing closing,SheetIcons icons)throws Exception{
  nextTitleMovement=Long.MAX_VALUE;
  var compose=scope.getDrawContext().getCanvas();
  if(progress<=0&&closing==null){
   compose.save();
   try{
    compose.translate(side*.5f,0);
    RootRenderer.paintCaseCover(scope,source,ComposeHostBindings::path,side,aspect,coverLayer,corner);
   }finally{compose.restore();}
   return;
  }
  float pivot=side*hinge(progress);
  var nativeCanvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(compose);
  float shadow=closing==null?0:closing.shadow();
  if(shadow>0){
   var panels=JewelCaseOrbit.latchedPanels();
   compose.save();
   try{
    compose.translate(side,closing.centerY());
    orbitShadow(nativeCanvas,panels,closing.latchedSize(),side,shadow);
   }finally{compose.restore();}
  }
  compose.save();
  try{
   if(closing!=null){
    // Apply the same moving center to the lid, tray and their contents.
    compose.translate(side,closing.centerY());
    compose.scale(closing.scaleX(),closing.scaleY());
    compose.translate(-side,-side*.5f);
   }
   // Only the handoff to the native flat cover fades the shell. The orbit
   // handoff keeps the closed front face at its normal material opacity.
   opacity=closing==null?ease(progress/.21f):1;
   drawHinged(scope,source,disc,coverLayer,side,aspect,corner,progress,angle,style,color,reelColor,album,
       current,frame,showCover,controls,hasRear,showRear,hint,page,pageSize,closing!=null,pivot,shadow,icons);
  }finally{
   opacity=1;
   compose.restore();
  }
 }

 private void drawHinged(DrawScope scope,RootRenderer.Source source,RootRenderer.Disc disc,RootRenderer.CoverLayer coverLayer,
     float side,float aspect,float corner,float progress,float angle,
     DiscSettings.Style style,DiscSettings.VinylColor color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,SheetControls controls,
     boolean hasRear,boolean showRear,String hint,int page,int pageSize,
     boolean closingForOrbit,float pivot,float shadow,SheetIcons icons)throws Exception{
  var compose=scope.getDrawContext().getCanvas();
  var nativeCanvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(compose);
  contactShadow(nativeCanvas,side,pivot,progress,1-shadow);
  // A translucent placeholder cannot hide the tray as the front cover closes.
  float trayOpacity=source.blankDisc()?blankTrayOpacity(progress):1;
  if(closingForOrbit)trayOpacity*=1-shadow;
  boolean flat=progress==1f;
  if(!flat)PlanarPerspective.write(matrix,0,-Math.PI*progress,.10f/side);
  if(trayOpacity>0){
   compose.save();
   try{
    compose.translate(pivot,0);
    if(progress<.46f&&side>=160&&(closingForOrbit||
        (aspect==1f&&(coverLayer==null||coverLayer.tilt==CoverHover.Tilt.FLAT)))&&source.opaqueCover()){
     clipHiddenTray(nativeCanvas,side,closingForOrbit?0:corner);
    }
    if(trayOpacity<1){
     paint.setColor(Math.round(trayOpacity*255)<<24|0xffffff);
     nativeCanvas.saveLayer(0,0,side,side,paint);
    }
    try{
     tray(nativeCanvas,side);
     var face=RootRenderer.paintDiscFace(scope,source,disc,ComposeHostBindings::path,aspect,
         side*DISC_X,side*DISC_Y,side*DISC_RADIUS,angle,style,color,reelColor,finishes,coverLayer);
     if(face!=null)discHub(nativeCanvas,side,Mount.forFace(face));
     if(progress>.25f)spineTitle(nativeCanvas,side,JewelCaseBooklet.spineTitle(album,current),ease((progress-.25f)/.29f));
    }finally{if(trayOpacity<1)nativeCanvas.restore();}
   }finally{compose.restore();}
  }
  compose.save();
  try{
   boolean inside=progress>.5f;
   // At full opening the hinge and inside mirror cancel exactly. Avoid the
   // residual perspective from sin(pi), especially on a spinning disc.
   if(!flat){
    compose.translate(pivot,side*.5f);
    PROJECT.invoke(compose,(Object)matrix);
    compose.translate(0,-side*.5f);
    if(inside){compose.scale(-1,1);compose.translate(-side,0);}
   }
   if(closingForOrbit&&!inside){
    double yaw=-Math.PI*progress;
    var normal=new JewelCaseOrbit.Point(Math.sin(yaw),0,Math.cos(yaw));
    orbitFront(scope,nativeCanvas,source,side,aspect,JewelCaseOrbit.gloss(normal),normal);
   }else{
    boolean rear=inside&&hasRear&&showRear&&rearArtwork!=null;
    float hintRight=hasRear?HINT_RIGHT-TOGGLE_W:HINT_RIGHT;
    boolean booklet=inside&&!showCover&&!rear;
    boolean cached=booklet&&drawBookletLayer(nativeCanvas,side,album,current,frame,page,pageSize,!flat,closingForOrbit);
    if(inside&&!cached)lidGlass(nativeCanvas,side,progress);
    if(booklet){
     if(!cached)booklet(nativeCanvas,side,album,current,frame,page,pageSize);
    }else{
     float inset=inside?PAPER_INSET:.020f*opacity;
     float fit=1-2*inset;
     float paperCorner=corner+(side*.007f-corner)*opacity;
     compose.save();
     try{
      compose.translate(side*inset,side*inset);
      compose.scale(fit,fit);
      if(rear)leftRearPrint(nativeCanvas,side,paperCorner);
      else{
       if(inside){
        float w=RootRenderer.fittedWidth(side,aspect),h=RootRenderer.fittedHeight(side,aspect);
        compose.save();
        try{
         compose.translate((side-w)*.5f,(side-h)*.5f);
         if(coverLayer!=null)coverLayer.applyTilt(compose,w,h);
         nativeCanvas.scale(side,side);
         paperEdge(nativeCanvas,0,0,w/side,h/side,paperCorner/side,true);
        }finally{compose.restore();}
       }
       RootRenderer.paintCaseCover(scope,source,ComposeHostBindings::path,side,aspect,coverLayer,paperCorner);
      }
     }finally{compose.restore();}
    }
    // A cached inside page already includes the glass below the paper and the clips above it.
    if(!inside)lidGlass(nativeCanvas,side,progress);
    else if(!cached)clips(nativeCanvas,side);
    if(booklet)bookletTitle(nativeCanvas,side,album,hasRear,hint,hintRight);
    if(inside)drawSheetIcons(scope,icons,side,hasRear,showCover,rear,controls);
   }
  }finally{compose.restore();}
  lidEdge(nativeCanvas,side,pivot,progress);
 }

 private void clipHiddenTray(Canvas c,float side,float corner){
  // Use the lid's own projection. It expands vertically about the middle,
  // so the unprojected y limits stay safely within the opaque print. Leave
  // the inset, rounded corners and a guard for antialiasing and rounding.
  float inset=.020f*side+Math.max(.007f*side,corner)+4;
  float far=side-inset;
  float left=matrix[0]*inset/(1+matrix[3]*inset)+2;
  float right=matrix[0]*far/(1+matrix[3]*far)-2;
  if(right>left&&far>inset)c.clipRect(left,inset,right,far,ClipMode.DIFFERENCE,false);
 }

 private static void drawSheetIcons(DrawScope scope,SheetIcons icons,float side,
     boolean hasRear,boolean cover,boolean rear,SheetControls controls){
  float size=SHEET_ICON_SIZE*side,y=TOGGLE_CENTER_Y*side;
  icons.draw(scope,(TOGGLE_X+TOGGLE_W*.5f)*side,y,size,false,cover,controls.cover());
  if(hasRear)icons.draw(scope,(REAR_TOGGLE_X+TOGGLE_W*.5f)*side,y,size,true,rear,controls.back());
 }

 record BookletLayerKey(float side,JewelCaseBooklet.Album album,String song,long frame,int page,int pageSize) {
  static boolean fits(float side){return side>0&&side<=1200;}
 }
 private boolean drawBookletLayer(Canvas canvas,float side,JewelCaseBooklet.Album album,MediaItem item,
     long frame,int page,int pageSize,boolean moving,boolean orbit){
  if(!BookletLayerKey.fits(side))return false;
  var key=new BookletLayerKey(side,album,item==null?null:item.getPath(),frame,page,pageSize);
  // Build the first complete page when it turns into view. During a turn,
  // resize or track changes fall back to live drawing until the lid settles.
  if(moving&&!key.equals(bookletLayerKey)&&(orbit||album==null||bookletLayerKey!=null))return false;
  if(!key.equals(bookletLayerKey)){
   clearBookletLayer();
   bookletLayerKey=key;
   bookletLayerAttempted=false;
  }
  // Draw a changed page through the same raster path as a steady page so
  // switching tracks cannot change edge or text sampling for a frame.
  if(bookletLayer==null){
   if(bookletLayerAttempted)return false;
   bookletLayerAttempted=true;
   int width=(int)Math.ceil(side*1.003f)+1;
   try(var surface=Surface.Companion.makeRasterN32Premul(width,(int)Math.ceil(side)+1)){
    var layer=surface.getCanvas();
    layer.clear(0);
    layer.save();
    try{
     float inset=side*(PAPER_INSET+.008f)+2;
     if(side>2*inset)layer.clipRect(inset,inset,side-inset,side-inset,ClipMode.DIFFERENCE,false);
     lidGlass(layer,side,1f);
    }finally{layer.restore();}
    booklet(layer,side,album,item,frame,page,pageSize);
    clips(layer,side);
    bookletLayer=surface.makeImageSnapshot();
   }catch(Exception|LinkageError unavailable){
    return false;
   }
  }
  canvas.drawImageRect(bookletLayer,0,0,bookletLayer.getWidth(),bookletLayer.getHeight(),
      0,0,bookletLayer.getWidth(),bookletLayer.getHeight(),
      moving?SamplingMode.Companion.getLINEAR():SamplingMode.Companion.getDEFAULT(),null,true);
  return true;
 }
 private void clearBookletLayer(){
  if(bookletLayer!=null){bookletLayer.close();bookletLayer=null;}
 }
 private void contactShadow(Canvas c,float side,float pivot,float progress,float strength){
  if(contact==null||strength<=0)return;
  c.save();
  try{
   c.translate(pivot,0);
   c.scale(side,side);
   tinted(c,.016f,.968f,.995f,1.026f,.025f,contact,.76f*strength);
   float flattened=ease((progress-.74f)/.26f);
   if(flattened>0){
    c.translate(-1,0);
    tinted(c,.017f,.968f,.991f,1.026f,.025f,contact,.57f*flattened*strength);
   }
  }finally{c.restore();}
 }
 private void lidEdge(Canvas c,float side,float pivot,float progress){
  float depth=lidDepth(progress);
  if(depth*side<.25f)return;
  // Project the free edge using the same homogeneous divisor as the lid face.
  float scale=1/(1+matrix[3]*side);
  float edge=pivot+side*matrix[0]*scale;
  float top=.5f*(1-scale)+.012f;
  float bottom=.5f*(1+scale)-.011f;
  c.save();
  try{
   c.translate(edge,0);
   c.scale(side,side);
   plate(c,-depth*.45f,top,depth*.55f,bottom,depth*.36f,0xc839444f);
   line(c,-depth*.24f,top+.006f,-depth*.24f,bottom-.010f,depth*.22f,0xa6e0e7ec);
   line(c,depth*.43f,top+.017f,depth*.43f,bottom-.015f,depth*.13f,0x9a111721);
  }finally{c.restore();}
 }
 private void tray(Canvas c,float side){
  c.save();
  try{
   c.scale(side,side);
   ink(0xffffffff,0);
   if(!material.drawTray(c,paint)){
    tinted(c,.005f,.004f,.994f,.990f,.013f,tray,1);
    bevel(c,.006f,.004f,.993f,.991f);
    circle(c,DISC_X,DISC_Y,.453f,0xff192027,0);
    arc(c,DISC_X,DISC_Y,.458f,18,150,.003f,0xff58636c);
    plate(c,SPINE_LEFT,SPINE_TOP,SPINE_RIGHT,SPINE_BOTTOM,.004f,0xff303337);
    line(c,SPINE_LEFT+.001f,SPINE_TOP+.004f,SPINE_LEFT+.001f,SPINE_BOTTOM-.004f,.0017f,0xff242629);
    line(c,SPINE_RIGHT-.001f,SPINE_TOP+.004f,SPINE_RIGHT-.001f,SPINE_BOTTOM-.004f,.0017f,0xff55595c);
    for(float y:HINGES)plate(c,.010f,y,.043f,y+.066f,.006f,0xff53606a);
   }
   spinePaper(c);
  }finally{c.restore();}
 }
 private void spinePaper(Canvas c){
  float left=SPINE_LEFT+SPINE_PAPER_INSET,right=SPINE_RIGHT-SPINE_PAPER_INSET;
  float top=SPINE_TOP+SPINE_PAPER_INSET,bottom=SPINE_BOTTOM-SPINE_PAPER_INSET;
  ink(0xffffffff,0);
  if(!material.drawSpine(c,paint,left,top,right,bottom))
   plate(c,left,top,right,bottom,.0015f,0xffe7dcc0);
  spineRules(c,left,top,right,bottom,.0035f);
 }
 private void spineRules(Canvas c,float left,float top,float right,float bottom,float margin){
  for(float inset:SPINE_RULE_INSETS){
   line(c,left+margin,top+inset,right-margin,top+inset,.00165f,0xff927058);
   line(c,left+margin,bottom-inset,right-margin,bottom-inset,.00165f,0xff927058);
  }
 }
 private void discHub(Canvas c,float side,Mount mount){
  c.save();
  try{
   c.scale(side,side);
   ink(0xffffffff,0);
   float r=mount.radius;
   if(material.draw(c,paint,mount.sprite,DISC_X-r,DISC_Y-r,2*r,2*r))return;
   if(mount==Mount.CD){
    tinted(c,DISC_X-.048f,DISC_Y-.048f,DISC_X+.048f,DISC_Y+.048f,.048f,hub,1);
    circle(c,DISC_X,DISC_Y,.021f,0xff262e36,0);
   }else{
    c.translate(DISC_X,DISC_Y);
    circle(c,0,0,r*.69f,0xff3c4245,0);
    for(int i=0;i<mount.teeth;i++){
     plate(c,-r*.24f,-r*.92f,r*.24f,-r*.21f,r*.18f,0xff8d969a);
     c.rotate(360f/mount.teeth);
    }
    circle(c,0,0,r*.23f,0xff20272b,0);
   }
  }finally{c.restore();}
 }
 private void spineTitle(Canvas c,float side,String title,float visibility)throws Exception{
  if(visibility<=0||title==null||title.isBlank())return;
  c.save();
  try{
   float left=side*(SPINE_LEFT+SPINE_GUTTER),right=side*(SPINE_RIGHT-SPINE_GUTTER);
   float top=side*(SPINE_TOP+SPINE_END_INSET),bottom=side*(SPINE_BOTTOM-SPINE_END_INSET);
   c.clipRect(left,top,right,bottom,false);
   if(visibility<1){
    ink(Math.round(visibility*255)<<24|0xffffff,0);
    c.saveLayer(left,top,right,bottom,paint);
   }
   try{
    c.translate((left+right)*.5f,(top+bottom)*.5f);
    printSpineTitle(c,title,side*SPINE_WIDTH,side*SPINE_LENGTH,side*SPINE_STEP);
   }finally{if(visibility<1)c.restore();}
  }finally{c.restore();}
 }
 private void printSpineTitle(Canvas c,String title,float width,float length,float maxStep)throws Exception{
  title=oneLineTitle(title);
  if(spineLayout==null||!title.equals(spineLayout.title())||width!=spineLayout.width()||length!=spineLayout.length())
   spineLayout=layoutSpine(title,width,length,maxStep);
  float run=spineLayout.run();
  if(run<=length+.01f){
   spineMarquee.clear();
   paintSpineCells(c,spineLayout,-run*.5f);
  }else{
   float gap=Math.max(2*width,.10f*length);
   float start=-length*.5f-scroll(spineMarquee,title,length,run,gap,width*2.15f);
   paintSpineCells(c,spineLayout,start);
   if(start+run+gap<length*.5f)paintSpineCells(c,spineLayout,start+run+gap);
  }
 }
 private SpineLayout layoutSpine(String title,float width,float length,float maxStep)throws Exception{
  var cells=verticalSpineCells(title);
  boolean horizontal=cells.isEmpty();
  if(horizontal)cells=List.of(title);
  float step=spineCellStep(length,maxStep,width,cells.size());
  var parts=new ArrayList<SpinePart>(cells.size());
  float run=0;
  for(String value:cells){
   float advance=step;
   if(horizontal){
    var line=latinSpineText(value,width);
    advance=line.width()*line.scale()+width*.22f;
   }else if(value.isBlank())advance=step*.48f;
   parts.add(new SpinePart(value,advance,horizontal));
   run+=advance;
  }
  // Cache measurements only. Paragraphs are owned by the bounded text cache.
  return new SpineLayout(title,width,length,step,parts,run);
 }
 private Typeset latinSpineText(String value,float width)throws Exception{
  return spineText(value,0,width,width*1.60f,Lettering.LATIN_SPINE);
 }
 private void paintSpineCells(Canvas c,SpineLayout layout,float start)throws Exception{
  float width=layout.width(),step=layout.step(),limit=layout.length()*.5f;
  for(var part:layout.parts()){
   if(start>=limit)break;
   float end=start+part.advance(),y=(start+end)*.5f;
   String glyph=part.value();
   if(end> -limit&&!glyph.isBlank()){
    if(glyph.equals(VERTICAL_DASH)){
     float halfLength=Math.min(step*.36f,width*.44f);
     line(c,0,y-halfLength,0,y+halfLength,Math.max(.8f,width*.085f),SPINE_INK);
    }else if(part.rotated()){
     var text=latinSpineText(glyph,width);
     c.save();
     try{
      c.translate(0,y);
      c.rotate(90);
      paintSpineText(c,text,-text.width()*text.scale()*.5f,0);
     }finally{c.restore();}
    }else{
     var text=spineText(glyph,width,step,width*1.10f,Lettering.CJK_SPINE);
     paintSpineText(c,text,-text.width()*text.scale()*.5f,y);
    }
   }
   start=end;
  }
 }
 private float scroll(Marquee marquee,String title,float length,float run,float gap,float speed){
  long now=System.nanoTime();
  speed=Math.max(1,speed);
  double phase=marqueePhase(marquee.elapsed(title,length,now),run+gap,speed);
  // An open case can have two independent titles. Wake for the earlier one.
  nextTitleMovement=Math.min(nextTitleMovement,now+(long)(Math.max(0,-phase)*1_000_000_000d));
  return (float)(Math.max(0,phase)*speed);
 }
 static float spineCellStep(float length,float maxStep,float width,int count){
  return Math.min(maxStep,Math.max(width*1.08f,length/count));
 }
 private Typeset spineText(String value,float width,float height,float size,Lettering lettering)throws Exception{
  size=Math.round(size*4)/4f;
  return typeset(new Text(value,size,width,height,SPINE_INK,
      lettering==Lettering.LATIN_SPINE?Alignment.LEFT:Alignment.CENTER,lettering));
 }
 private static void paintSpineText(Canvas c,Typeset line,float x,float y){
  c.save();
  try{
   c.translate(x,y);c.scale(line.scale(),line.scale());
   line.paragraph().paint(c,0,-line.centerY());
  }finally{c.restore();}
 }
 static List<String> verticalSpineCells(String title){
  String text=title.strip();
  if(text.isEmpty())return List.of();
  if(!text.codePoints().anyMatch(JewelCaseRenderer::isHan)
      &&!text.codePoints().allMatch(cp->Character.isSpaceChar(cp)||isSpinePunctuation(cp)))return List.of();
  var iterator=BreakIterator.getCharacterInstance(Locale.ROOT);
  iterator.setText(text);
  var cells=new ArrayList<String>();
  // Only a Chinese title with format tags still uses upright cells. An
  // English phrase anywhere switches the entire unmodified title to one line.
  var phrase=new StringBuilder();
  for(int start=iterator.first(),end=iterator.next();end!=BreakIterator.DONE;start=end,end=iterator.next()){
   String glyph=text.substring(start,end);
   int first=glyph.codePointAt(0);
   if(isLatin(first)||Character.isDigit(first)||glyph.isBlank()){
    phrase.append(glyph);
    continue;
   }
   appendSpinePhrase(cells,phrase);
   cells.add(switch(glyph){
    case "(","（"->"︵";
    case ")","）"->"︶";
    case "[","［"->"﹇";
    case "]","］"->"﹈";
    case "《"->"︽";
    case "》"->"︾";
    case "-","‐","‑","‒","–","—","−","－"->VERTICAL_DASH;
    default->glyph;
   });
  }
  appendSpinePhrase(cells,phrase);
  for(String cell:cells){
   if(cell.codePoints().anyMatch(JewelCaseRenderer::isLatin)&&!isFormatTag(cell))return List.of();
  }
  return List.copyOf(cells);
 }
 private static boolean isFormatTag(String value){
  return switch(value.toUpperCase(Locale.ROOT)){
   case "CD","HDCD","SACD","WAV","FLAC","APE","MP3","AAC","ALAC","DSD"->true;
   default->false;
  };
 }
 private static boolean isHan(int codePoint){
  return Character.UnicodeScript.of(codePoint)==Character.UnicodeScript.HAN;
 }
 private static boolean isSpinePunctuation(int cp){
  return switch(Character.getType(cp)){
   case Character.CONNECTOR_PUNCTUATION,Character.DASH_PUNCTUATION,
       Character.START_PUNCTUATION,Character.END_PUNCTUATION,
       Character.INITIAL_QUOTE_PUNCTUATION,Character.FINAL_QUOTE_PUNCTUATION,
       Character.OTHER_PUNCTUATION->true;
   default->false;
  };
 }
 private static boolean isLatin(int codePoint){
  return Character.UnicodeScript.of(codePoint)==Character.UnicodeScript.LATIN;
 }
 private static void appendSpinePhrase(List<String> cells,StringBuilder phrase){
  if(phrase.isEmpty())return;
  String raw=phrase.toString();
  phrase.setLength(0);
  String value=raw.strip();
  if(Character.isWhitespace(raw.codePointAt(0)))cells.add(" ");
  if(value.isEmpty())return;
  if(value.codePoints().anyMatch(JewelCaseRenderer::isLatin))cells.add(value);
  else value.codePoints().forEach(cp->cells.add(Character.toString(cp)));
  if(Character.isWhitespace(raw.codePointBefore(raw.length())))cells.add(" ");
 }
 /** On the inside this is drawn before the paper, so reflected light can only cross exposed plastic. */
 private void lidGlass(Canvas c,float side,float progress){
  c.save();
  try{
   c.scale(side,side);
   tinted(c,.004f,.003f,.996f,.995f,.011f,acrylic,.78f);
   if(glare!=null){
    c.save();
    try{
     c.clipRRect(RRect.Companion.makeXYWH(.009f,.007f,.982f,.982f,.010f),true);
     c.translate(glareOffset(progress),0);
     tinted(c,-.28f,0,1.28f,1,0,glare,.60f);
    }finally{c.restore();}
   }
   bevel(c,.004f,.003f,.996f,.995f);
   strokeBox(c,.017f,.018f,.983f,.980f,.008f,.0027f,0x5b1d2830);
   strokeBox(c,.019f,.020f,.981f,.978f,.007f,.0016f,0x8ac9d2d6);
   if(progress>.5f){
    // The two small round mold marks sit in the rim, beside the insert.
    for(float y:HINGES){
     circle(c,.016f,y+.033f,.0039f,0x57111b20,0);
     arc(c,.016f,y+.033f,.0037f,22,155,.0015f,0xa6dee4e5);
    }
   }
  }finally{c.restore();}
 }
 private void paperEdge(Canvas c,float x,float y,float right,float bottom,float radius,boolean cover){
  // Soft contact to the tray, a dark cut edge, and a thin light-facing edge of the printed sheet.
  plate(c,x-.001f,y+.002f,right+.009f,bottom+.012f,radius+.005f,0x29091116);
  plate(c,x+.001f,y+.003f,right+.006f,bottom+.009f,radius+.002f,0x510b1013);
  plate(c,x+.002f,y+.002f,right+.0035f,bottom+.005f,radius,cover?0xff8e8981:0xff424952);
  plate(c,x-.0013f,y-.0014f,right+.001f,bottom+.002f,radius,cover?COVER_PAPER:0xff80868b);
 }
 private void clips(Canvas c,float side){
  c.save();
  try{
   c.scale(side,side);
   for(float x:PAPER_CLIPS){
    clip(c,JewelCaseMaterial.Fitting.TOP_TAB,x-.008f,.008f,.097f,.059f);
    clip(c,JewelCaseMaterial.Fitting.BOTTOM_TAB,x-.008f,.932f,.097f,.059f);
   }
   for(float y:HINGES)clip(c,JewelCaseMaterial.Fitting.HINGE_ARM,.946f,y+.002f,.056f,.058f);
  }finally{c.restore();}
 }
 private void clip(Canvas c,JewelCaseMaterial.Fitting part,float x,float y,float w,float h){
  ink(0xffffffff,0);
  if(material.draw(c,paint,part,x,y,w,h))return;
  plate(c,x+.1f*w,y+.22f*h,x+.90f*w,y+.70f*h,h*.20f,0x7588939b);
 }
 private void bevel(Canvas c,float x,float y,float right,float bottom){
  strokeBox(c,x,y,right,bottom,.014f,.0054f,0x9b0c131b);
  strokeBox(c,x+.006f,y+.006f,right-.006f,bottom-.006f,.009f,.0018f,0x91aebbc7);
  line(c,x+.017f,y+.003f,right-.020f,y+.003f,.0019f,0xb3e3ebef);
  line(c,x+.004f,y+.016f,x+.004f,bottom-.015f,.0018f,0x8cbdc9d2);
  line(c,x+.019f,bottom-.007f,right-.017f,bottom-.007f,.0015f,0x6e9eacb9);
  line(c,x+.016f,bottom-.002f,right-.016f,bottom-.002f,.0029f,0xa5091016);
  line(c,right-.003f,y+.016f,right-.003f,bottom-.013f,.0023f,0x72535761);
 }

 private static String oneLineTitle(String title){
  return title.replace('\r',' ').replace('\n',' ').replace(' ',' ').replace(' ',' ');
 }
 private void bookletTitle(Canvas c,float side,JewelCaseBooklet.Album album,boolean hasRear,String hint,
     float hintRight)throws Exception{
  if(album==null||album.title().isBlank())return;
  float right=hint==null?(hasRear?REAR_TOGGLE_X-.009f:.803f):hintRight-hint.length()*HINT_SIZE-.018f;
  float x=TITLE_LEFT*side,y=TITLE_TOP*side,extent=(right-TITLE_LEFT)*side;
  if(extent<=0)return;
  String title=oneLineTitle(album.title());
  float size=Math.round(TITLE_SIZE*side*4)/4f;
  var text=typeset(new Text(title,size,0,0,0xfff5f7fc,Alignment.LEFT,Lettering.BOOKLET_TITLE));
  c.save();
  try{
   c.clipRect(x,y,x+extent,y+text.height(),false);
   float run=text.width();
   if(run<=extent){
    bookletMarquee.clear();
    text.paragraph().paint(c,x,y);
   }else{
    float gap=size*1.75f;
    float start=x-scroll(bookletMarquee,title,extent,run,gap,size*1.55f);
    text.paragraph().paint(c,start,y);
    if(start+run+gap<x+extent)text.paragraph().paint(c,start+run+gap,y);
   }
  }finally{c.restore();}
 }
 private void booklet(Canvas c,float side,JewelCaseBooklet.Album album,MediaItem current,long frame,int page,int count)throws Exception{
  c.save();
  try{
   c.scale(side,side);
   paperEdge(c,PAPER_INSET,PAPER_INSET,1-PAPER_INSET,1-PAPER_INSET,.005f,false);
   tinted(c,PAPER_INSET,PAPER_INSET,1-PAPER_INSET,1-PAPER_INSET,.005f,paper,1);
   line(c,.053f,.198f,.921f,.198f,.0016f,0x92646f80);
   if(album!=null){
    for(int i=0;i<count&&i+page*count<album.rows().size();i++){
     var row=album.rows().get(i+page*count);
     float top=ROW_TOP+i*rowHeight(count);
     if(row.matches(current,frame)){
      float bottom=top+rowHeight(count)*.90f;
      plate(c,ROW_X,top,ROW_RIGHT,bottom,.007f,0xe937414b);
      plate(c,ROW_X+.0035f,top+rowHeight(count)*.13f,MARKER_RIGHT,bottom-rowHeight(count)*.13f,.0015f,0xd2e9bc86);
     }else line(c,ROW_X+.012f,top+rowHeight(count)*.94f,ROW_RIGHT,top+rowHeight(count)*.94f,.0012f,0x5d56616c);
    }
   }
  }finally{c.restore();}
  if(album==null){
   text(c,"正在读取专辑曲目…",side,.075f,.15f,.80f,.033f,0xffc7d3df,false);
   return;
  }
  String year=album.year()>0?Integer.toString(album.year()):"";
  String artist=album.artist()+(album.artist().isEmpty()||year.isEmpty()?"":" · ")+year;
  text(c,artist,side,.077f,METADATA_BOTTOM,.57f,METADATA_SIZE,0xffb5c1cc,Alignment.LEFT,Lettering.METADATA);
  if(album.complete())bookletTotals(c,side,album.rows().size(),JewelCaseBooklet.time(album.duration()));
  List<JewelCaseBooklet.Row> rows=album.rows();
  TrackLayout columns=TrackLayout.of(album,count);
  for(int i=0;i<count&&i+page*count<rows.size();i++){
   var row=rows.get(i+page*count);
   float baseline=columns.baseline(i),size=columns.size();
   int color=row.matches(current,frame)?0xffffdba8:0xffe4eaf0;
   if(columns.discWidth()>0)text(c,"CD"+row.disc(),side,TrackLayout.NUMBER_X,baseline,columns.discWidth(),size,color,Alignment.LEFT,Lettering.TRACK);
   text(c,row.number(),side,columns.trackX(),baseline,columns.trackWidth(),size,color,Alignment.RIGHT,Lettering.TRACK);
   text(c,row.title(),side,columns.titleX(),baseline,columns.titleWidth(),size,color,Alignment.LEFT,Lettering.TRACK);
   if(row.duration()>0)text(c,JewelCaseBooklet.time(row.duration()),
       side,TrackLayout.TIME_X,baseline,TrackLayout.TIME_WIDTH,size,color,Alignment.RIGHT,Lettering.TRACK);
  }
  if(rows.size()>count)
   text(c,(page+1)+" / "+((rows.size()+count-1)/count),side,.075f,PAGE_TOP+.015f,.17f,.029f,0xffb8c5d3,false);
 }
 private void bookletTotals(Canvas c,float side,int count,String duration)throws Exception{
  float timeX=TrackLayout.TIME_X*side,timeWidth=Math.round(TrackLayout.TIME_WIDTH*side);
  float bottom=METADATA_BOTTOM*side;
  int color=0xffa9b9c9;
  var time=typeset(new Text(duration,Math.round(METADATA_SIZE*side*4)/4f,timeWidth,0,color,Alignment.RIGHT,Lettering.METADATA));
  // Use the same right edge as the row times, and leave only a small gap after the count.
  float countWidth=(timeX+timeWidth-time.paragraph().getLongestLine())/side-.647f-.010f;
  if(countWidth>0)text(c,count+" 首 ·",side,.647f,METADATA_BOTTOM,countWidth,METADATA_SIZE,color,Alignment.RIGHT,Lettering.METADATA);
  time.paragraph().paint(c,timeX,bottom-time.inkBottom());
 }
 private void text(Canvas c,String string,float side,float x,float y,float width,float size,int color,boolean right)throws Exception{
  text(c,string,side,x,y,width,size,color,right?Alignment.RIGHT:Alignment.LEFT,Lettering.BODY);
 }
 private void text(Canvas c,String string,float side,float x,float y,float width,float size,int color,
     Alignment alignment,Lettering lettering)throws Exception{
  if(string==null||string.isBlank())return;
  var key=new Text(string,Math.round(size*side*4)/4f,Math.round(width*side),0,color,alignment,lettering);
  var line=typeset(key);
  float top=y*side;
  if(lettering==Lettering.TRACK)top-=line.paragraph().getAlphabeticBaseline();
  if(lettering==Lettering.METADATA)top-=line.inkBottom();
  line.paragraph().paint(c,x*side,top);
 }
 private Typeset typeset(Text key)throws Exception{
  var line=paragraphs.get(key);
  if(line==null){
   var lettering=key.lettering();
   try(var style=new TextStyle();var layout=new ParagraphStyle()){
    String[] families=switch(lettering){case LATIN_SPINE->LATIN_SPINE;case CJK_SPINE->CJK_SPINE;default->FAMILIES;};
    TEXT_COLOR.invoke(style,key.color());TEXT_SIZE.invoke(style,key.size());TEXT_FAMILIES.invoke(style,(Object)families);
    if(lettering==Lettering.LATIN_SPINE||lettering==Lettering.CJK_SPINE)style.addFontFeatures(SPINE_NUMERALS);
    if(lettering==Lettering.LATIN_SPINE){
     TEXT_WEIGHT.invoke(style,BOLD_ITALIC);
     TEXT_SPACING.invoke(style,key.size()*.018f);
    }else if(lettering==Lettering.CJK_SPINE||lettering==Lettering.ORBIT_MARK){
     TEXT_WEIGHT.invoke(style,BOLD);
    }
    if(lettering==Lettering.ORBIT_MARK){
     style.addShadow(new Shadow(0xe0121720,0,key.size()*.035f,key.size()*.05f));
    }
    layout.setMaxLinesCount(1);layout.setEllipsis("…");layout.setTextStyle(style);
    layout.setAlignment(key.alignment());
    try(var builder=new ParagraphBuilder(layout,fonts)){
     var paragraph=builder.addText(key.value()).build();
     try{line=fitParagraph(paragraph,key);}
     catch(RuntimeException|Error failure){paragraph.close();throw failure;}
    }
   }
   if(paragraphs.size()>=96)paragraphs.pollFirstEntry().getValue().close();
   paragraphs.put(key,line);
  }
  return line;
 }
 private static Typeset fitParagraph(Paragraph p,Text key){
  if(key.lettering()==Lettering.LATIN_SPINE)return fitLatinSpine(p,key);
  boolean upright=key.lettering()==Lettering.CJK_SPINE;
  // Shape a full title or abbreviation before applying the final clipping or scale.
  boolean title=key.lettering()==Lettering.BOOKLET_TITLE;
  float width=upright||title?layoutUnwrapped(p,key.size()):key.width();
  if(!upright&&!title)p.layout(width);
  float height=p.getHeight(),scale=1;
  if(upright){
   // Font leading is outside the printed glyph. Fit the ink, keeping narrow characters proportional.
   var ink=textInk(key.value(),key.size(),CJK_SPINE,BOLD);
   float inkHeight=ink==null?key.size():ink.getHeight();
   float inkWidth=ink==null?p.getLongestLine():ink.getWidth();
   float center=ink==null?height*.5f:p.getAlphabeticBaseline()+(ink.getTop()+ink.getBottom())*.5f;
   float fit=Math.min(key.width()*.98f/Math.max(1,inkWidth),key.maxHeight()*.95f/Math.max(1,inkHeight));
   return new Typeset(p,width,height,Math.min(1,fit),center,0);
  }
  if(key.maxHeight()>0){
   scale=Math.min(1,key.maxHeight()/Math.max(1,height));
   if(scale<1&&p.didExceedMaxLines()){
    // Use the whole reading length, including when the installed italic font has taller metrics.
    width=(float)Math.floor(key.width()/scale);
    p.layout(width);height=p.getHeight();
    scale=Math.min(scale,key.maxHeight()/Math.max(1,height));
   }
  }
  float inkBottom=p.getAlphabeticBaseline();
  if(key.lettering()==Lettering.ORBIT_MARK){
   var ink=textInk(key.value(),key.size(),FAMILIES,BOLD);
   float centerY=ink==null?height*.5f:inkBottom+(ink.getTop()+ink.getBottom())*.5f;
   float inkHeight=ink==null?height:ink.getHeight();
   float labelWidth=Math.max(p.getLongestLine(),ink==null?0:ink.getWidth());
   return new Typeset(p,width,height,OrbitControl.entryTextScale(labelWidth,inkHeight),centerY,inkBottom);
  }
  if(key.lettering()==Lettering.METADATA){
   var ink=textInk(key.value(),key.size(),FAMILIES,NORMAL);
   if(ink!=null)inkBottom+=ink.getBottom();
  }
  return new Typeset(p,title?p.getLongestLine():width,height,scale,height*.5f,inkBottom);
 }
 private static float layoutUnwrapped(Paragraph paragraph,float size){
  paragraph.layout(Math.max(1,size*8));
  float width=Math.max(1,(float)Math.ceil(paragraph.getMaxIntrinsicWidth())+2);
  paragraph.layout(width);
  return width;
 }
 private static Typeset fitLatinSpine(Paragraph p,Text key){
  // Paragraph height includes font leading, which leaves the ink needlessly small.
  // Fit the glyphs across the paper, then center the rendered run along the spine.
  var ink=textInk(key.value(),key.size(),LATIN_SPINE,BOLD_ITALIC);
  float top=ink==null?-key.size()*.77f:ink.getTop();
  float bottom=ink==null?key.size()*.19f:ink.getBottom();
  // The Latin face often measures missing Han glyphs as empty boxes.
  // Include the fallback font's ink in the shared line's cross-axis fit.
  if(key.value().codePoints().anyMatch(JewelCaseRenderer::isHan)){
   var han=textInk(key.value(),key.size(),CJK_SPINE,BOLD_ITALIC);
   top=Math.min(top,han==null?-key.size()*.88f:han.getTop());
   bottom=Math.max(bottom,han==null?key.size()*.12f:han.getBottom());
  }
  layoutUnwrapped(p,key.size());
  float scale=latinSpineScale(key.maxHeight(),bottom-top);
  return new Typeset(p,p.getLongestLine(),p.getHeight(),scale,p.getAlphabeticBaseline()+(top+bottom)*.5f,0);
 }
 static float latinSpineScale(float paperWidth,float inkHeight){
  // Length is handled by the marquee, so the type can fill the available width.
  return Math.min(1,paperWidth*.98f/Math.max(1,inkHeight));
 }
 private static org.jetbrains.skia.Rect textInk(String value,float size,String[] families,int style){
  if(MATCH_FAMILIES!=null)try(var typeface=(Typeface)MATCH_FAMILIES.invoke(FontMgr.Companion.getDefault(),families,style)){
   if(typeface!=null)try(var font=new Font(typeface,size)){
    var ink=font.measureText(value,null);
    if(ink.getHeight()>0)return ink;
   }
  }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){
   // Older native backends can still use the paragraph with conservative metrics.
  }
  return null;
 }
 private static Method fontFamilyMatcher(){
  try{return FontMgr.class.getMethod("matchFamiliesStyle-ooATI1c",String[].class,int.class);}
  catch(NoSuchMethodException unavailable){return null;}
 }
 private void ink(int color,float width){
  paint.setColor(((Math.round((color>>>24)*opacity))<<24)|(color&0xffffff));
  paint.setMode(width==0?PaintMode.FILL:PaintMode.STROKE);
  paint.setStrokeWidth(width);
 }
 private void plate(Canvas c,float x,float y,float right,float bottom,float radius,int color){
  ink(color,0);
  c.drawRRect(RRect.Companion.makeXYWH(x,y,right-x,bottom-y,radius),paint);
 }
 private void strokeBox(Canvas c,float x,float y,float right,float bottom,float radius,float width,int color){
  ink(color,width);
  c.drawRRect(RRect.Companion.makeXYWH(x,y,right-x,bottom-y,radius),paint);
 }
 private void tinted(Canvas c,float x,float y,float right,float bottom,float radius,Shader shader,float alpha){
  if(shader==null){plate(c,x,y,right,bottom,radius,Math.round(128*alpha)<<24|0x182637);return;}
  ink(Math.round(alpha*255)<<24|0xffffff,0);
  paint.setShader(shader);
  try{c.drawRRect(RRect.Companion.makeXYWH(x,y,right-x,bottom-y,radius),paint);}
  finally{paint.setShader(null);}
 }
 private void line(Canvas c,float x,float y,float right,float bottom,float width,int color){
  ink(color,width);c.drawLine(x,y,right,bottom,paint);
 }
 private void circle(Canvas c,float x,float y,float radius,int color,float width){
  ink(color,width);c.drawCircle(x,y,radius,paint);
 }
 private void arc(Canvas c,float x,float y,float radius,float start,float sweep,float width,int color){
  ink(color,width);c.drawArc(x-radius,y-radius,x+radius,y+radius,start,sweep,false,paint);
 }
 private static float ease(float amount){
  float t=Math.clamp(amount,0f,1f);
  return t*t*(3-2*t);
 }
 private static Method textSetter(String name){
  // Kotlin exposes both a property setter and a fluent setter with the same Java parameters.
  for(Method method:TextStyle.class.getMethods())
   if((method.getName().equals(name)||method.getName().startsWith(name+"-"))
       &&method.getParameterCount()==1&&method.getReturnType()==TextStyle.class)return method;
  throw new IllegalStateException("Missing Skia text setter "+name);
 }
 private static int fontStyle(String name){
  try{
   var styles=FontStyle.Companion;
   for(Method method:styles.getClass().getMethods())
    if(method.getName().startsWith("get"+name+"-")&&method.getParameterCount()==0)
     return (int)method.invoke(styles);
  }catch(ReflectiveOperationException error){throw new IllegalStateException("Skia font style "+name,error);}
  throw new IllegalStateException("Missing Skia font style "+name);
 }
 private static Method projection(){
  try{return androidx.compose.ui.graphics.Canvas.class.getMethod("concat-58bKbWc",float[].class);}
  catch(ReflectiveOperationException unavailable){throw new ExceptionInInitializerError(unavailable);}
 }
 private static Shader gradient(float x,float y,float endX,float endY,float[] stops,int... colors){
  try{
   var values=new Color4f[colors.length];
   for(int i=0;i<values.length;i++)values[i]=new Color4f(colors[i]);
   var gradient=new Gradient(new Gradient.Colors(values,stops,FilterTileMode.CLAMP,null),new Gradient.Interpolation());
   return (Shader)Shader.Companion.getClass().getMethod("makeLinearGradient-OmZatL4",float.class,float.class,
       float.class,float.class,Gradient.class,float[].class).invoke(Shader.Companion,x,y,endX,endY,gradient,null);
  }catch(Exception|LinkageError unavailable){return null;}
 }
 @Override public void close(){
  clearBookletLayer();
  setRearArtwork(null);
  if(orbitBlur!=null){orbitBlur.close();orbitBlur=null;}
  paragraphs.values().forEach(Typeset::close);
  paragraphs.clear();
  fonts.close();paint.close();
  for(Shader shader:new Shader[]{tray,acrylic,paper,rearPaper,orbitRearTray,orbitFrontLid,orbitRearShell,orbitSpineWall,orbitTrayEdge,
      orbitLidEdge,orbitEdgeGlint,orbitLatch,orbitFrontReflection,orbitRearReflection,glare,contact,hub})
   if(shader!=null)shader.close();
 }
}
