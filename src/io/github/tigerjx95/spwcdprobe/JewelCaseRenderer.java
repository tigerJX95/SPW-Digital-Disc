package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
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
import org.jetbrains.skia.Picture;
import org.jetbrains.skia.PictureRecorder;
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
 static final float HINT_SIZE=.0235f, HINT_HEIGHT=.038f, HINT_CENTER=TOGGLE_TOP-.018f;
 static float hintCenterX(boolean rear){return (rear?REAR_TOGGLE_X:TOGGLE_X)+TOGGLE_W*.5f;}
 static final float METADATA_TOP=.148f, METADATA_BOTTOM=.178f;
 private static final float METADATA_SIZE=.029f;
 private static final float TITLE_LEFT=.075f, TITLE_TOP=.074f, TITLE_SIZE=.050f;
 static final float PAGE_TOP=.893f, PAGE_W=.09f, PAGE_H=.068f;
 // Keep arrows anchored even when discovery finishes late, or the center is empty.
 enum Footer {
  PREVIOUS(.38f), BOOKLET(.5f), NEXT(.62f);
  final float center;
  Footer(float center){this.center=center;}
  float left(){return center-PAGE_W*.5f;}
  boolean visible(boolean hasBooklet,boolean paged){return this==BOOKLET?hasBooklet:paged;}
  static boolean paged(JewelCaseBooklet.Album album,int capacity,BookletScans.View<?> scan){
   return scan!=null&&scan.reading()?scan.count()>1:album!=null&&album.rows().size()>capacity;
  }
  boolean enabled(JewelCaseBooklet.Album album,int page,int capacity,BookletScans.View<?> scan){
   if(this==BOOKLET)return scan!=null;
   if(scan!=null&&scan.reading())return scan.canTurn(this==PREVIOUS?-1:1);
   return album!=null&&(this==PREVIOUS?page>0:(page+1)*capacity<album.rows().size());
  }
 }
 private static final Method PROJECT=ComposeHostBindings.Projection.requireForCase();
 private static final float[] HINGES={.044f,.887f}, PAPER_CLIPS={.142f,.795f};
 private static final float DISC_X=JewelCaseDisc.X, DISC_Y=JewelCaseDisc.Y, DISC_RADIUS=JewelCaseDisc.RADIUS;
 private JewelCaseDisc.Flight lastFlight;
 private final float[] rimXY=new float[JewelCaseDisc.RIM_FLOATS];
 private final JewelCaseOrbit.ShadowProjection projectionBuffer=new JewelCaseOrbit.ShadowProjection();
 private JewelCaseOrbit.Pose closedOrientation;
 private List<JewelCaseOrbit.Panel> closedPanels;
 private JewelCaseDisc.Mesh discMesh;
 private Mount discMount;
 private Path discWall,discBore;
 private PathBuilder rimBuilder;
 static final float PAPER_INSET=.033f, SCAN_WIDTH=1-2*PAPER_INSET, LENS_CENTER=.851f;
 private static final int COVER_PAPER=0xffd9d4c8;
 // Physical bounds of the molded channel in case-tray.png (build_jewel_case.py).
 static final float SPINE_LEFT=.020f, SPINE_RIGHT=.057f, SPINE_TOP=.130f, SPINE_BOTTOM=.868f;
 // The two pairs of rules and every upright title cell share the same axis.
 static final float SPINE_CENTER=(SPINE_LEFT+SPINE_RIGHT)*.5f;
 static final float SPINE_PAPER_INSET=.003f;
 static final float SPINE_GUTTER=.004f, SPINE_END_INSET=.030f;
 static final float SPINE_WIDTH=SPINE_RIGHT-SPINE_LEFT-2*SPINE_GUTTER;
 static final float SPINE_LENGTH=SPINE_BOTTOM-SPINE_TOP-2*SPINE_END_INSET, SPINE_STEP=.039f;
 // The fully opened lid sets the permanent print width. Positions below
 // describe that endpoint, in full spine coordinates (back = 0, front = 1).
 static final float ORBIT_SPINE_PAPER_LEFT=.04f, ORBIT_SPINE_PAPER_RIGHT=1-2*JewelCaseHinge.LID_SHARE;
 static final float ORBIT_SPINE_PAPER_TOP=.029f, ORBIT_SPINE_PAPER_BOTTOM=.971f;
 static final float ORBIT_SPINE_INSET=.02f, ORBIT_SPINE_RUN_LENGTH=.85f, ORBIT_SPINE_STEP=.058f;
 private static final String VERTICAL_DASH="│";
 static final int SPINE_INK=0xff362821;
 private SpinePalette spineColors=SpinePalette.STOCK;
 void setSpineCover(DiscImage cover){
  var colors=cover==null?SpinePalette.STOCK:cover.spinePalette();
  if(colors==spineColors||colors.equals(spineColors))return;
  // A pickup backdrop includes the whole tray. Other caches contain only
  // neutral stock or explicitly keyed ink and remain reusable.
  clearTransfer();
  if(colors.ink()!=spineColors.ink()){
   warmCell=0;
   if(swingSpine!=null){swingSpine.close();swingSpine=null;}
  }
  spineColors=colors;
 }
 static final FontFeature[] SPINE_NUMERALS={new FontFeature("onum",false),new FontFeature("lnum"),new FontFeature("tnum")};
 private static final float[] SPINE_RULE_INSETS={.009f,.0135f};
 private final Paint paint=new Paint();
 // Allocated only for the diagnostic renderer, never for prepared samples.
 private CaseBlocks blocks;
 private boolean blockDrawn;
 // Only the C renderer uses screen-space rectangles. D through L replace
 // materials after the production hinge or panel matrix has been applied.
 private CaseTrial trial=CaseTrial.A;
 private CaseBlocks planes;
 private int trialFlags;
 int trialFlags(){return trialFlags;}
 void useTrial(CaseTrial mode){
  trial=mode;
  if(mode.blocks())blocks=new CaseBlocks();
  if(mode.projected())planes=new CaseBlocks();
 }
 boolean blockDrawn(){return blockDrawn;}
 private static final Method TEXT_COLOR=textSetter("setColor"), TEXT_SIZE=textSetter("setFontSize"),
     TEXT_FAMILIES=textSetter("setFontFamilies"), TEXT_WEIGHT=textSetter("setFontStyle"),
     TEXT_SPACING=textSetter("setLetterSpacing");
 private static final String[] FAMILIES={"Microsoft YaHei UI","Microsoft YaHei","Segoe UI","Noto Sans CJK SC","sans-serif"};
 private static final String[] LATIN_SPINE={"Times New Roman","Liberation Serif","Noto Serif","Noto Serif CJK SC","SimSun","Songti SC","Microsoft YaHei","serif"};
 private static final String[] CJK_SPINE={"Noto Serif CJK SC","SimSun","Songti SC","Microsoft YaHei","sans-serif"};
 private static final int NORMAL=fontStyle("NORMAL"), BOLD=fontStyle("BOLD"), BOLD_ITALIC=fontStyle("BOLD_ITALIC");
 private static final Method MATCH_FAMILIES=fontFamilyMatcher();
 private final JewelCaseMaterial material;
 final DiscSettings.Packaging packaging;
 private final boolean gatefold;
 final boolean profiled,direct3D;
 // Only flags are accumulated in the draw path. Format once on the log worker.
 private int swingPath;
 int swingPath(){return swingPath;}
 boolean fastSwing(){return movingLid&&direct3D;}
 private final PaperBinding binding;
 private final RootRenderer.Finishes finishes=new RootRenderer.Finishes();
 private final float[] matrix=new float[16],orbitMatrix=new float[16];
 private BookletLayerKey bookletLayerKey;
 private Image bookletLayer;
 // Keep only value keys alongside the paper. Paragraphs belong to the bounded
 // typography cache and may be evicted or swapped in from the opening worker.
 private List<TrackLine> cachedTrackLines=List.of();
 private final Marquee trackMarquee=new Marquee();
 private JewelCaseBooklet.Row scrollingTrack;
 int hoveredTrack=-1;
 private boolean bookletLayerAttempted;
 private CompletableFuture<Image> scanPaper;
 private float scanPaperSide;
 private BookletScans.View<Image> readingView;
 private boolean readingRedrawn;
 final CaseDrawTiming drawTiming=new CaseDrawTiming();
 private LayerJob readingJob;
 private CompletableFuture<Image> flatTray;
 private float traySide;
 // Paragraphs and their FontCollection always move and close as one unit.
 private static final class TypeCache implements AutoCloseable {
  PaperLettering lettering;
  PaperLettering selectPaperFace(String title){
   if(lettering==null)lettering=new PaperLettering();
   lettering.select(title);
   return lettering;
  }
  final FontCollection fonts=new FontCollection().setDefaultFontManager(FontMgr.Companion.getDefault());
  final LinkedHashMap<Text,Typeset> paragraphs=new LinkedHashMap<>(64,.75f,true);
  @Override public void close(){
   paragraphs.values().forEach(Typeset::close);
   paragraphs.clear();
   if(lettering!=null)lettering.close();
   fonts.close();
  }
 }
 private TypeCache type=new TypeCache();
 private CompletableFuture<Opening> opening;
 private enum Prep { NONE, QUEUED, READY, LATE, STALE, FALLBACK }
 private Prep openingStatus=Prep.NONE;
 private final Shader tray,acrylic,orbitRearTray,orbitFrontLid,orbitRearShell,orbitSpineWall,
     orbitTrayEdge,orbitLidEdge,orbitEdgeGlint,orbitLatch,orbitFrontReflection,orbitRearReflection,glare;
 private final Shader paper=gradient(.07f,.03f,.95f,1f,new float[]{0,.46f,.83f,1},
     0xff222a34,0xff141c26,0xff0e1721,0xff131923);
 private final Shader rearPaper=gradient(.04f,.02f,1f,.96f,new float[]{0,.50f,1},
     0xffeee3cd,0xffe6d5b6,0xffcdb998);
 // Both faces share the beam profile. The front carries a slightly
 // cooler tint so the reflection reads on white artwork.
 static final int ORBIT_FRONT_GLINT=0x3bd5deeb, ORBIT_REAR_GLINT=0x32e4eef7;
 // The ends of both highlights are fully transparent. On the hinged
 // page only yaw changes, so a single convex band can bound the shader.
 private record Highlight(float x,float y,float endX,float endY){
  Shader shader(float[] stops,int... colors){return gradient(x,y,endX,endY,stops,colors);}
  Path band(float start,float end){
   // Solve dot(p - origin, axis) = stop * lengthSquared(axis) at y=0,1.
   // Keep an extra 4% on both sides for subpixel edges and perspective.
   float dx=endX-x,dy=endY-y,slope=dy/dx,span=(dx*dx+dy*dy)/dx;
   float left=x+y*slope+start*span-.04f,right=x+y*slope+end*span+.04f;
   try(var b=new PathBuilder()){
    return b.moveTo(left,0).lineTo(right,0).lineTo(right-slope,1).lineTo(left-slope,1).closePath().snapshot();
   }
  }
 }
 private static final Highlight LID_LIGHT=new Highlight(.07f,.02f,.93f,.65f);
 private static final Highlight CASE_LIGHT=new Highlight(.05f,0,.81f,.27f);
 private static final float GLARE_START=.30f,GLARE_END=.65f;
 private final Path lidBand,caseBand;
 private final Image molding,dropOval;
 private final Beam lidLight,frontLight,backLight;
 private final long rendererId,lightOwner;
 private final boolean sharedLight;
 private boolean seenFront,seenSwing;
 // No live textures are exchanged with the synthetic sample recorder.
 // These immutable 1024 x 1 strips use constant gradients without artwork.
 static record Reflections(Beam lid,Beam front,Beam back,long owner) implements AutoCloseable {
  boolean complete(){return lid!=null&&front!=null&&back!=null;}
  @Override public void close(){
   if(lid!=null)lid.close();
   if(front!=null)front.close();
   if(back!=null)back.close();
  }
 }
 private Reflections bakeReflections(){
  return new Reflections(Beam.bake(LID_LIGHT,glare,GLARE_START,GLARE_END),
      Beam.bake(CASE_LIGHT,orbitFrontReflection,0,1),
      Beam.bake(CASE_LIGHT,orbitRearReflection,0,1),rendererId);
 }
 // Observations refer to this renderer, never to the window's warm mask.
 String liveState(){
  String light=frontLight==null?"FALLBACK":!sharedLight?"PRIVATE":lightOwner==rendererId?"NEW":"REUSED";
  return " renderer="+rendererId+" light="+light+" lightOwner="+lightOwner
      +" seenFront="+seenFront+" seenSwing="+seenSwing;
 }
 // A linear highlight depends on only one coordinate. Sample its original
 // Skia shader once and transform the tiny strip with the actual lid.
 // This keeps the highlight moving continuously even on reversals.
 private record Beam(Image image,float left,float right,float slope) implements AutoCloseable {
  static Beam bake(Highlight axis,Shader shader,float start,float end){
   if(shader==null)return null;
   float dx=axis.endX()-axis.x(),dy=axis.endY()-axis.y();
   float slope=dy/dx,span=(dx*dx+dy*dy)/dx;
   float x=axis.x()+axis.y()*slope+start*span,width=(end-start)*span;
   try(var sheet=org.jetbrains.skia.Surface.Companion.makeRasterN32Premul(1024,1);var brush=new org.jetbrains.skia.Paint()){
    Canvas c=sheet.getCanvas();
    c.clear(0);c.scale(1024/width,1);c.translate(-x,.5f);
    brush.setShader(shader);c.drawPaint(brush);
    return new Beam(sheet.makeImageSnapshot(),x,x+width,slope);
   }catch(RuntimeException|LinkageError unavailable){return null;}
  }
  @Override public void close(){image.close();}
 }
 // The caller already restores the local transform and clips the rounded pane.
 private void drawBeam(Canvas c,Beam strip,float strength){
  ink(Math.round(strength*255)<<24|0xffffff,0);
  c.skew(-strip.slope(),0);
  c.drawImageRect(strip.image(),0,0,1024,1,strip.left(),0,strip.right(),1,
       SamplingMode.Companion.getLINEAR(),paint,false);
 }
 private static Image makeDropOval(){
  // Only the diffuse floor shadow is normalized. The attached shadow and
  // projected outline still follow the live lift, yaw and pitch.
  try(var sheet=org.jetbrains.skia.Surface.Companion.makeRasterN32Premul(384,64);
      var blur=MaskFilter.Companion.makeBlur(FilterBlurMode.NORMAL,7,true);
      var brush=new org.jetbrains.skia.Paint()){
   brush.setAntiAlias(true);brush.setColor(0xff080910);brush.setMaskFilter(blur);
   var c=sheet.getCanvas();c.clear(0);c.drawOval(32,24,352,40,brush);
   return sheet.makeImageSnapshot();
  }catch(RuntimeException|LinkageError unavailable){return null;}
 }
 private final boolean movingLid;
 // The paper lid uses a uniform radius. Skia accepts a single radius for all
 // corners. Avoid building a new Compose Path for each frame of the handoff.
 private final float[] printRadius=new float[1];
 private EntryTiming.PaperFace paperFace;
 EntryTiming.PaperFace paperFace(){return paperFace;}
 private final Shader contact=gradient(0,.968f,0,1.026f,new float[]{0,.26f,.49f,1},
     0x00000000,0x7803090e,0x3803090e,0x00000000);
 private final Shader hub=gradient(DISC_X-.04f,DISC_Y-.039f,DISC_X+.042f,DISC_Y+.045f,new float[]{0,.30f,.55f,.82f,1},
     0xffa6aeb6,0xff656f7c,0xff464d58,0xff333b44,0xff7c8790);
 private float opacity=1;
 // Observations of the current spread only. Never used to select a drawing path.
 private int hingePath;
 private float hingeSize;
 int hingePath(){return hingePath;}
 float hingeSize(){return hingeSize;}
 private boolean rimDrawn;
 boolean rimDrawn(){return rimDrawn;}
 boolean rimReady(){
  return profiled&&material!=null&&material.lid.frontRim!=null&&material.lid.pageRim!=null
      &&material.lid.frontRim.ready()&&material.lid.pageRim.ready();
 }
 private Image rearArtwork;
 private MaskFilter orbitBlur;
 private float orbitBlurSigma;
 private ShadowPaths shadowPaths;
 private Image paperShade,preparedShade,movingSlice;
 private int shadeLeft,shadeTop,shadeStep;
 private boolean shadeTried;
 private void resetShade(){
  paintedShade=null;
  if(movingSlice!=null){movingSlice.close();movingSlice=null;}
  if(preparedShade!=null){preparedShade.close();preparedShade=null;}
  if(paperShade!=null){paperShade.close();paperShade=null;}
  shadeTried=false;
 }
 // Rasterize only the narrow shadow strip. Reuse across all fade values
 // and idle draws, discard on pose/size changes. The mask is independent
 // of the cover, the record angle, the title and screen translation.
 private void rasterPaperShade(){
  if(!shadeTried){
   shadeTried=true;
   var b=shadowPaths.bounds();
   float pad=orbitBlurSigma*4+2;
   shadeLeft=(int)Math.floor(b.getLeft()-pad);
   shadeTop=(int)Math.floor(b.getTop()-pad);
   int w=(int)Math.ceil(b.getRight()+pad)-shadeLeft,h=(int)Math.ceil(b.getBottom()+pad)-shadeTop;
   // At least two mask samples per standard deviation. Only the soft
   // penumbra is sampled here. The hard outline clip stays at full resolution.
   shadeStep=orbitBlurSigma>=8?4:orbitBlurSigma>=4?2:1;
   w=Math.ceilDiv(w,shadeStep);h=Math.ceilDiv(h,shadeStep);
   if(w>0&&h>0&&w<=4096&&(long)w*h<=524288){
    try(var strip=org.jetbrains.skia.Surface.Companion.makeRasterN32Premul(w,h)){
     var mask=strip.getCanvas();
     mask.clear(0);
     mask.scale(1f/shadeStep,1f/shadeStep);
     mask.translate(-shadeLeft,-shadeTop);
     paint.setColor(0xff0b1018);paint.setMode(PaintMode.FILL);
     paint.setMaskFilter(orbitBlur);
     try{mask.drawPath(shadowPaths.shadow(),paint);}finally{paint.setMaskFilter(null);}
     paperShade=strip.makeImageSnapshot();
    }catch(RuntimeException|LinkageError ignored){/* Original vector fallback below. */}
   }
  }
 }
 // A moving projected lid changes its silhouette on every frame. Keep a
 // bounded reusable strip instead of filtering a full-resolution path on
 // the live canvas, or allocating a new paper surface for every new pose.
 // The case cutout still uses the exact high resolution mesh.
 private Surface movingShade;
 private ShadowPaths paintedShade;
 private boolean stripFailed,sliceUnavailable;
 private int stripPixels,stripCapacity;
 int stripPixels(){return stripPixels;}
 int stripCapacity(){return stripCapacity;}
 // Keep the padded CPU allocation for the next pose. A recorded draw only
 // needs the active part plus a transparent border for bilinear sampling.
 // A small saving is not worth a subset copy. A repeated pose retains the
 // same immutable image, including when only the record or text moves.
 private Image activeShade(int w,int h){
  int width=movingShade.getWidth(),height=movingShade.getHeight();
  w=Math.min(w+2,width);h=Math.min(h+2,height);
  if(!sliceUnavailable&&4L*w*h<=3L*width*height){
   try{return movingShade.makeImageSnapshot(0,0,w,h);}
   catch(RuntimeException|LinkageError unavailable){sliceUnavailable=true;}
  }
  return null;
 }
 // Reserve one reusable strip while preparing the booklet. The regular
 // swing spans two panels; the floor projection compresses height by .14.
 // Allow for perspective and tilt at the home pose. This is capacity only:
 // the actual projected bounds still determine the mask on every frame.
 private void reserveMovingShade(float viewer){
  if(movingShade!=null||shadeStep<=0||!(viewer>0&&viewer<=4096))return;
  float guard=8*orbitBlurSigma+6;
  int w=Math.ceilDiv((int)Math.ceil((2.25f*viewer+guard)/shadeStep),128)*128;
  int h=Math.ceilDiv((int)Math.ceil((.25f*viewer+guard)/shadeStep),64)*64;
  if(w>4096||(long)w*h>262144)return;
  try{
   movingShade=Surface.Companion.makeRasterN32Premul(w,h);
   movingShade.getCanvas().clear(0);
  }catch(RuntimeException|LinkageError unavailable){
   if(movingShade!=null){movingShade.close();movingShade=null;}
  }
 }
 private boolean drawMovingShade(Canvas target,float alpha){
  if(stripFailed)return false;
  if(paintedShade!=shadowPaths){
   var bounds=shadowPaths.bounds();
   float pad=4*orbitBlurSigma+2;
   int left=(int)Math.floor(bounds.getLeft()-pad),top=(int)Math.floor(bounds.getTop()-pad);
   int step=orbitBlurSigma>=8?4:orbitBlurSigma>=4?2:1;
   int w=Math.ceilDiv((int)Math.ceil(bounds.getRight()+pad)-left,step);
   int h=Math.ceilDiv((int)Math.ceil(bounds.getBottom()+pad)-top,step);
   if(w<=0||h<=0||w>4096||(long)w*h>524288L)return false;
   try{
    if(movingShade==null||w>movingShade.getWidth()||h>movingShade.getHeight()){
     // Round the backing storage up in blocks, never the projected content.
     int width=Math.max(movingShade==null?0:movingShade.getWidth(),Math.ceilDiv(w,128)*128);
     int height=Math.max(movingShade==null?0:movingShade.getHeight(),Math.ceilDiv(h,64)*64);
     if((long)width*height>524288L)return false;
     if(movingShade!=null){movingShade.close();movingShade=null;}
     movingShade=Surface.Companion.makeRasterN32Premul(width,height);
    }
    var mask=movingShade.getCanvas();
    mask.clear(0);
    mask.save();
    try{
     mask.scale(1f/step,1f/step);
     mask.translate(-left,-top);
     ink(0xff0b1018,0);paint.setMaskFilter(orbitBlur);
     mask.drawPath(shadowPaths.shadow(),paint);
     if(fastSwing()){
      // Cut the silhouette after the blur in the existing small mask.
      // No new surface or projected antialiased stencil on the GPU.
      paint.setMaskFilter(null);
      paint.setBlendMode(org.jetbrains.skia.BlendMode.DST_OUT);
      try{mask.drawPath(shadowPaths.outline(),paint);}
      finally{paint.setBlendMode(org.jetbrains.skia.BlendMode.SRC_OVER);}
     }
    }finally{paint.setMaskFilter(null);mask.restore();}
    shadeLeft=left;shadeTop=top;shadeStep=step;
    movingSlice=activeShade(w,h);
    paintedShade=shadowPaths;
   }catch(RuntimeException|LinkageError unavailable){stripFailed=true;return false;}
  }
  ink(Math.round(0x60*alpha)<<24|0xffffff,0);
  target.save();
  try{
   target.translate(shadeLeft,shadeTop);
   target.scale(shadeStep,shadeStep);
   stripCapacity=movingShade.getWidth()*movingShade.getHeight();
   stripPixels=stripCapacity;
   if(movingSlice==null)movingShade.draw(target,0,0,SamplingMode.Companion.getLINEAR(),paint);
   else{
    int w=movingSlice.getWidth(),h=movingSlice.getHeight();
    target.drawImageRect(movingSlice,0,0,w,h,0,0,w,h,SamplingMode.Companion.getLINEAR(),paint,false);
    stripPixels=w*h;
   }
   return true;
  }catch(RuntimeException|LinkageError unavailable){
   stripPixels=stripCapacity=0;stripFailed=true;return false;
  }finally{target.restore();}
 }
 private boolean drawPaperShade(Canvas c,float alpha){
  // prepareShadow discards both masks on a size or camera change.
  if(preparedShade!=null){
   paperShade=preparedShade;
   preparedShade=null;
   shadeTried=true;
  }
  rasterPaperShade();
  if(paperShade==null)return false;
  ink(Math.round(0x60*alpha)<<24|0xffffff,0);
  int w=paperShade.getWidth(),h=paperShade.getHeight();
  c.drawImageRect(paperShade,0,0,w,h,shadeLeft,shadeTop,shadeLeft+w*shadeStep,shadeTop+h*shadeStep,
      org.jetbrains.skia.SamplingMode.Companion.getLINEAR(),paint,true);
  return true;
 }
 private final JewelCaseHinge.TrayOcclusion trayCut=new JewelCaseHinge.TrayOcclusion();
 private record ShadowPaths(List<JewelCaseOrbit.Panel> panels,float size,float side,Path outline,Path shadow,org.jetbrains.skia.Rect bounds,org.jetbrains.skia.Rect latch)
     implements AutoCloseable {
  @Override public void close(){try{outline.close();}finally{shadow.close();}}
  static ShadowPaths build(List<JewelCaseOrbit.Panel> panels,float size,float side,JewelCaseOrbit.ShadowProjection buffer){
   buffer.project(panels,size,side);
   Path outline=orbitPath(buffer.outline,panels.size());
   try{
    var shadow=orbitPath(buffer.drop,panels.size());
    try{return new ShadowPaths(panels,size,side,outline,shadow,shadow.getBounds(),
        panels==JewelCaseOrbit.latchedPanels()?outline.getBounds():null);}
    catch(RuntimeException|Error failed){shadow.close();throw failed;}
   }
   catch(RuntimeException|Error failed){outline.close();throw failed;}
  }
 }
 private record SpinePart(String value,float advance,boolean rotated){}
 private record SpineLayout(String title,float width,float length,float step,List<SpinePart> parts,float run){}
 private SpineLayout spineLayout,outerSpineLayout;
 // The booklet, inside hinge and outside spine share text but not widths or scroll clocks.
 private String sourceTitle,printedTitle;
 private List<String> titleCells;
 private int warmCell;
 private final Marquee outerMarquee=new Marquee();
 private final Marquee bookletMarquee=new Marquee(),spineMarquee=new Marquee();
 private long nextTitleMovement=Long.MAX_VALUE;
 private long nextTitleFrame;
 private enum Lettering { BODY, BOOKLET_TITLE, TRACK, METADATA, LATIN_SPINE, CJK_SPINE, ORBIT_MARK }
 enum OrbitControl {
  ENTER("360° 欣赏",0), RESET("复位",-2), HINGE("开盖",-1), DISC("取碟",0),
  FIT("完整显示",1), RETURN("返回盒内",2);
  static final float HIT_WIDTH=50, HEIGHT=42, BOX_GAP=14, TOP_INSET=4, SIDE_ROOM=98;
  static final float ICON_SIZE=32, ENTRY_SIZE=34;
  static final float ENTRY_RING_RADIUS=14, ENTRY_RING_STROKE=2.1f;
  private static final float ENTRY_TEXT_GAP=1.45f;
  private static final float HINT_GAP=5, HINT_HEIGHT=28;
  final String label;
  private final int offset;
  OrbitControl(String label,int offset){
   this.label=label;this.offset=offset;
  }
  String caption(boolean open,boolean out,boolean fitted){
   return switch(this){
    case HINGE->open?"合盖":label;
    case DISC->out?"放回":label;
    case FIT->fitted?"恢复缩放":label;
    default->label;
   };
  }
  boolean visible(boolean inspecting){return visible(inspecting,false);}
  boolean visible(boolean inspecting,boolean fixed){
   return inspecting!=(this==ENTER)&&(!fixed||this!=RESET&&this!=FIT);
  }
  float centerX(float width,float density){return centerX(width,density,false);}
  float centerX(float width,float density,boolean fixed){
   float step=Math.min(62*density,(width-HIT_WIDTH*density)/(fixed?2:4));
   return width*.5f+(fixed&&this==RETURN?1:offset)*step;
  }
  static float rowTop(float boxTop,float density){return boxTop-(HEIGHT+BOX_GAP)*density;}
  static float entryScale(float width,float height,float density){
   return Math.min(density,Math.min(width,height)/ENTRY_SIZE);
  }
  static float entryTextScale(float width,float height){
   float innerRadius=ENTRY_RING_RADIUS-ENTRY_RING_STROKE*.5f-ENTRY_TEXT_GAP;
   return Math.min(1,innerRadius/Math.max(1,(float)Math.hypot(width*.5f,height*.5f)));
  }
  OrbitHint hint(float width,float height,float density){return hint(width,height,density,false);}
  OrbitHint hint(float width,float height,float density,boolean fixed){
   float center=centerX(width,density,fixed);
   if(this==ENTER){
    float right=center-(HIT_WIDTH*.5f+HINT_GAP)*density;
    float w=Math.min(right,96*density);
    return new OrbitHint(right-w,0,w,height);
   }
   // Shrink the hint symmetrically so even the edge actions stay centered.
   float half=Math.min((this==FIT?88:44)*density,Math.min(center,width-center)-8*density);
   return new OrbitHint(center-half,-(HINT_HEIGHT+HINT_GAP)*density,half*2,HINT_HEIGHT*density);
  }
 }
 record OrbitHint(float x,float y,float width,float height){
  String label(OrbitControl control,String caption,float density){
   if(control==OrbitControl.RETURN&&width<64*density)return "返回";
   return control==OrbitControl.FIT&&width>=152*density?caption+" · 滚轮缩放":caption;
  }
 }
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

 JewelCaseRenderer(JewelCaseMaterial material){this(material,material!=null);}
 JewelCaseRenderer(JewelCaseMaterial material,boolean movingLid){
  this(material,movingLid,false);
 }
 JewelCaseRenderer(JewelCaseMaterial material,boolean movingLid,boolean direct3D){
  this(material,movingLid,direct3D,0,false);
 }
 JewelCaseRenderer(JewelCaseMaterial material,boolean movingLid,boolean direct3D,long id,boolean shareLight){
  this(material,movingLid,material==null?DiscSettings.Packaging.JEWEL:material.packaging,
       direct3D&&material!=null&&material.lid!=null&&material.lid.ready()==ClearLid.Profile.values().length,direct3D,id,shareLight);
 }
 private JewelCaseRenderer(JewelCaseMaterial material,boolean movingLid,DiscSettings.Packaging packaging,boolean profiled,boolean direct3D){
  this(material,movingLid,packaging,profiled,direct3D,0,false);
 }
 private JewelCaseRenderer(JewelCaseMaterial material,boolean movingLid,DiscSettings.Packaging packaging,
     boolean profiled,boolean direct3D,long id,boolean shareLight){
  this.rendererId=id;
  this.direct3D=direct3D;
  this.profiled=profiled;
  this.packaging=packaging;
  gatefold=packaging==DiscSettings.Packaging.GATEFOLD;
  this.material=material;
  binding=material!=null?material.binding:gatefold?new PaperBinding(true):null;
  this.movingLid=movingLid;
  // A paper package and its offscreen page drafts do not need any glass shaders.
  tray=gatefold?null:gradient(.05f,.015f,1f,.92f,new float[]{0,.24f,.57f,.82f,1},
     0xd04e5560,0xbb222933,0xbd303641,0xd01b2028,0xd22d343d);
  acrylic=gatefold?null:ClearLid.Profile.ACRYLIC.shader(material,profiled);
  orbitRearTray=gatefold?null:gradient(0,.025f,.93f,1,new float[]{0,.17f,.61f,1},
     0xbd66737e,0xab3f4953,0xba1d232b,0xcc10161d);
  orbitFrontLid=gatefold?null:ClearLid.Profile.FRONT.shader(material,profiled);
  orbitRearShell=gatefold?null:gradient(.02f,.015f,.94f,1,new float[]{0,.20f,.56f,.86f,1},
     0x88919fa8,0x66a7b7c0,0x57515f68,0x6a596b75,0x69404c56);
  orbitSpineWall=gatefold?null:ClearLid.Profile.SPINE.shader(material,profiled);
  orbitTrayEdge=gatefold?null:ClearLid.Profile.TRAY.shader(material,profiled);
  orbitLidEdge=gatefold?null:ClearLid.Profile.EDGE.shader(material,profiled);
  orbitEdgeGlint=gatefold?null:ClearLid.Profile.GLINT.shader(material,profiled);
  orbitLatch=gatefold?null:ClearLid.Profile.LATCH.shader(material,profiled);
  orbitFrontReflection=gatefold?null:faceReflection(ORBIT_FRONT_GLINT);
  orbitRearReflection=gatefold?null:faceReflection(ORBIT_REAR_GLINT);
  glare=gatefold?null:LID_LIGHT.shader(new float[]{0,GLARE_START,.41f,.45f,.485f,.50f,.56f,GLARE_END,1},
     0x00ffffff,0x00ffffff,0x10e6eff5,0x07e9eef5,0x33f5f8fa,0x14ebf0f5,0x09edf3f6,0x00ffffff,0x00ffffff);
  // Offscreen page drafts never animate the outer lid.
  lidBand=!movingLid||glare==null?null:LID_LIGHT.band(GLARE_START,GLARE_END);
  caseBand=!movingLid||orbitFrontReflection==null?null:CASE_LIGHT.band(0,1);
  paint.setAntiAlias(true);
  boolean clear=material!=null&&!gatefold;
  molding=clear?makeMolding():null;
  boolean borrow=clear&&shareLight&&direct3D&&movingLid&&id>0;
  Reflections lights=borrow?material.lights(this::bakeReflections):clear?bakeReflections():null;
  sharedLight=borrow&&lights.complete();
  lightOwner=lights==null?0:lights.owner();
  lidLight=lights==null?null:lights.lid();
  frontLight=lights==null?null:lights.front();
  backLight=lights==null?null:lights.back();
  dropOval=material==null?null:makeDropOval();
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
 // The right slot always goes back to the tracks from either image.
 // The left slot, when present, switches directly to the opposite face.
 enum Sheet {
  TRACKS("返回曲目"), COVER("显示封面"), REAR("显示封底");
  final String label;
  Sheet(String label){this.label=label;}
  Sheet right(){return this==TRACKS?COVER:TRACKS;}
  Sheet left(){return this==REAR?COVER:REAR;}
  void draw(DrawScope scope,SheetIcons icons,float x,float y,float size,SheetInk ink){
   icons.draw(scope,x,y,size,this==REAR,this==TRACKS,ink);
  }
 }
 // Sample in the same inset square as the printed artwork. Front and rear
 // controls share this geometry even when only one button is available.
 record SheetControls(SheetInk cover,SheetInk back,SheetInk coverHint,SheetInk backHint){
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
   var image=new Print(w,h,(1-2*PAPER_INSET)*RootRenderer.fittedWidth(1,aspect),
       (1-2*PAPER_INSET)*RootRenderer.fittedHeight(1,aspect),pixels);
   return new SheetControls(
       ink(image,hintCenterX(false),TOGGLE_CENTER_Y,SHEET_ICON_SIZE,SHEET_ICON_SIZE),
       hasRear?ink(image,hintCenterX(true),TOGGLE_CENTER_Y,SHEET_ICON_SIZE,SHEET_ICON_SIZE):SheetInk.DEFAULT,
       ink(image,hintCenterX(false),HINT_CENTER,4*HINT_SIZE,HINT_SIZE),
       hasRear?ink(image,hintCenterX(true),HINT_CENTER,4*HINT_SIZE,HINT_SIZE):SheetInk.DEFAULT);
  }
  SheetInk forHint(boolean rear){
   // This band can also contain a plastic retaining clip. Back the text only.
   return (rear?backHint:coverHint).getDark()?SheetInk.DARK_GUARDED:SheetInk.LIGHT_GUARDED;
  }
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
  private static SheetInk ink(Print image,float center,float cy,float width,float height){
   int cols=width>height?33:13,rows=11,bright=0,dim=0;
   for(int j=0;j<rows;j++){
    float y=cy+((j+.5f)/rows-.5f)*height;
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
 static final BookletScans.Factory<Image> SCAN_FACTORY=new BookletScans.Factory<>(){
  @Override public Image create(int w,int h,byte[] pixels){return scanRaster(w,h,pixels);}
  @Override public Image decodeDetail(int w,int h,byte[] bytes){
   // Both readers must agree on the validated dimensions before allocating.
   // Force decoding here on the worker rather than at the first zoomed paint.
   try(var input=Image.Companion.makeFromEncoded(bytes);var pixels=new org.jetbrains.skia.Bitmap()){
    if(input==null||input.getWidth()!=w||input.getHeight()!=h)return null;
    if(!pixels.allocPixels(new ImageInfo(w,h,ColorType.BGRA_8888,input.isOpaque()?ColorAlphaType.OPAQUE:ColorAlphaType.PREMUL))
        ||!input.readPixels(pixels))return null;
    pixels.setImmutable();
    return Image.Companion.makeFromBitmap(pixels);
   }catch(RuntimeException|LinkageError unavailable){return null;}
  }
 };
 static Image scanRaster(int w,int h,byte[] pixels){
  return Image.Companion.makeRaster(new ImageInfo(w,h,ColorType.BGRA_8888,ColorAlphaType.PREMUL),pixels,w*4);
 }
 SheetControls setRearArtwork(RearPixels artwork){
  if(rearArtwork!=null){rearArtwork.close();rearArtwork=null;}
  Image next=null;
  if(artwork!=null){
   int w=artwork.width(),h=artwork.height();
   next=scanRaster(w,h,artwork.pixels());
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
 void prepareDisc(float side,DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,boolean pressed)throws Exception{
  RootRenderer.prepareDiscFace(side*DISC_RADIUS,style,color,reelColor,ComposeHostBindings::path,finishes,pressed);
 }

 void drawOrbit(DrawScope scope,RootRenderer.Source source,float width,float side,float aspect,
     JewelCaseOrbit.Pose pose,float size,float centerY,String title,boolean hasRear)throws Exception{
  drawOrbit(scope,source,width,side,aspect,pose,size,centerY,title,hasRear,false);
 }
 void drawOrbit(DrawScope scope,RootRenderer.Source source,float width,float side,float aspect,
     JewelCaseOrbit.Pose pose,float size,float centerY,String title,boolean hasRear,boolean dragging)throws Exception{
  blockDrawn=false;trialFlags=0;
  float light=CaseLight.viewer(gatefold,dragging,false,0);
  nextTitleMovement=Long.MAX_VALUE;
  stripPixels=stripCapacity=0;rimDrawn=false;swingPath=0;
  trayPass="CASE";
  if(!pose.sameRotation(closedOrientation)){
   closedPanels=pose.sameRotation(JewelCaseOrbit.LATCHED)?JewelCaseOrbit.latchedPanels():JewelCaseOrbit.panels(pose);
   closedOrientation=pose;
  }
  var panels=closedPanels;
  var compose=scope.getDrawContext().getCanvas();
  var canvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(compose);
  if(blocks!=null){
   blocks.closed(canvas,panels,width,centerY,size);
   blockDrawn=true;return;
  }
  compose.save();
  try{
   compose.translate(width*.5f,centerY);
   if(planes==null)orbitShadow(canvas,panels,size,side,1);
   for(var panel:panels){
    compose.save();
    try{
     panel.edgeFromFront().write(orbitMatrix,size);
     PROJECT.invoke(compose,(Object)orbitMatrix);
     if(planes!=null){
      switch(panel.face()){
       case FRONT->trialFront(scope,canvas,source,null,size,aspect,false);
       case BACK->trialBack(canvas,size,hasRear);
       default->trialPlane(canvas,CaseBlocks.EDGE,size);
      }
      continue;
     }
     var normal=pose.turn(panel.face().normal);
     float gloss=light>0||gatefold?JewelCaseOrbit.gloss(normal):0;
     switch(panel.face()){
      case FRONT->orbitFront(scope,canvas,source,size,aspect,gloss,normal,null,side,light);
      case BACK->orbitBack(canvas,size,gloss,normal,hasRear,light);
      case SPINE->{
       // As on the open case, shape text in stable page units. Zoom
       // changes only the transform, not the font or the scroll phase.
       canvas.scale(size/side,size/side);
       orbitSpine(canvas,side,title,gloss,normal,1,0,light);
      }
      case EDGE,TOP,BOTTOM->orbitEdge(canvas,size,panel,normal,gloss,false,false,light);
     }
    }finally{compose.restore();}
   }
  }finally{compose.restore();}
 }

 // Draw in the booklet's original pixel units. The page cache is independent of the
 // zoom, current viewing direction and the opening angle.
 void drawSpread(DrawScope scope,RootRenderer.Source source,RootRenderer.Disc disc,RootRenderer.CoverLayer coverLayer,
     SelfDrawLayout plan,float aspect,float corner,JewelCaseHinge.View view,float viewerSize,SelfDrawLayout.OrbitArea area,JewelCaseDisc.Flight flight,boolean customDisc,
     float angle,DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,boolean hasRear,boolean showRear,
     int page,int pageSize,BookletScans.View<Image> scan)throws Exception{
  drawSpread(scope,source,disc,coverLayer,plan,aspect,corner,view,viewerSize,area,flight,customDisc,
      angle,style,color,reelColor,album,current,frame,showCover,hasRear,showRear,page,pageSize,scan,false,false);
 }
 void drawSpread(DrawScope scope,RootRenderer.Source source,RootRenderer.Disc disc,RootRenderer.CoverLayer coverLayer,
     SelfDrawLayout plan,float aspect,float corner,JewelCaseHinge.View view,float viewerSize,SelfDrawLayout.OrbitArea area,JewelCaseDisc.Flight flight,boolean customDisc,
     float angle,DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,boolean hasRear,boolean showRear,
     int page,int pageSize,BookletScans.View<Image> scan,boolean preflight)throws Exception{
  drawSpread(scope,source,disc,coverLayer,plan,aspect,corner,view,viewerSize,area,flight,customDisc,
      angle,style,color,reelColor,album,current,frame,showCover,hasRear,showRear,page,pageSize,scan,preflight,false);
 }
 void drawSpread(DrawScope scope,RootRenderer.Source source,RootRenderer.Disc disc,RootRenderer.CoverLayer coverLayer,
     SelfDrawLayout plan,float aspect,float corner,JewelCaseHinge.View view,float viewerSize,SelfDrawLayout.OrbitArea area,JewelCaseDisc.Flight flight,boolean customDisc,
     float angle,DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,boolean hasRear,boolean showRear,
     int page,int pageSize,BookletScans.View<Image> scan,boolean preflight,boolean dragging)throws Exception{
  nextTitleMovement=Long.MAX_VALUE;
  var compose=scope.getDrawContext().getCanvas();
  var canvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(compose);
  float side=plan.side(),width=plan.width(),viewerCenterY=area.centerY()-plan.top();
  float blend=view.flatten(),size=view.size(viewerSize,side);
  hingePath=0;hingeSize=size;
  blockDrawn=false;trialFlags=0;
  if(blocks!=null){
   stripPixels=stripCapacity=0;rimDrawn=false;swingPath=0;transferDrawn=false;
   trayPass=flight!=null?"LOOSE":view.trayVisible()?"FACE":"HIDDEN";
   blocks.spread(canvas,plan,view,viewerSize,area,flight,angle);
   blockDrawn=true;return;
  }
  compose.save();
  try{
   // Preserve the top inset. Only the window edge clips a lower corner;
   // both the case and its shadow pass behind the transparent controls.
   if(blend==0)canvas.clipRect(-plan.left(),area.top()-plan.top(),width+plan.left(),area.paintBottom()-plan.top(),false);
   compose.translate(width*.5f,viewerCenterY*(1-blend)+side*.5f*blend);
   if(blend>0&&planes==null){
    canvas.save();
    try{canvas.translate(-side,-side*.5f);contactShadow(canvas,side,side,1,blend);}
    finally{canvas.restore();}
   }
   stripPixels=stripCapacity=0;rimDrawn=false;swingPath=0;
   trayPass=flight==null?"CASE":"LOOSE";
   var mount=customDisc?Mount.CD:Mount.forFace(style);
   int body=flight==null?255:Math.round(flight.caseAlpha()*255);
   // Only the record moves after the case has squared up. Reuse the
   // stationary background as soon as it is ready during the lift, then
   // through the fade. The disc and its moving shadows stay live.
   boolean stationary=flight!=null&&JewelCaseDisc.parked(view);
   // After the fade the moving disc is the entire scene. A completed
   // backing remains available for reversal. Its key is rechecked on the
   // first nonzero-alpha draw, before it can contribute a single pixel.
   if(stationary&&body==0){
    transferDrawn=false;
    transferAttempted=true;
    if(transfer!=null&&transfer.job.result.getNow(null)==null){dropTransfer();transferReason="LATE";}
    drawLoose(scope,canvas,source,disc,coverLayer,aspect,side,angle,style,color,reelColor,
        mount,flight,flight.placement(viewerSize,width,area.verticalRadius()),customDisc);
    return;
   }
   // Never use the empty-tray image while the disc is still mounted.
   // Preparation records a separate, final aligned view into a picture.
   boolean early=preflight&&flight==null&&blend==0&&size==viewerSize;
   if(!stationary&&!early)clearTransfer();
   boolean printable=planes==null&&(stationary||early)&&!showCover&&!showRear&&(scan==null||!scan.reading())
       &&album!=null&&BookletLayerKey.fits(side);
   if(transfer!=null&&(!printable||!transfer.matches(size,mount,hasRear,side,album,current,frame,page,pageSize)))
    {dropTransfer();transferReason="CHANGED";}
   // Choose once at the first translucent frame. Do not switch paths
   // mid-fade or on reversal: layer and image blending round differently.
   if(flight!=null&&body>0&&!transferAttempted&&(body==255||"NONE".equals(transferReason)))
    transferReason=!stationary?"ALIGN":showCover||showRear?"COVER":scan!=null&&scan.reading()?"READING":
        album==null?"NO_ALBUM":!BookletLayerKey.fits(side)?"SIZE":body<255?"FADE":"LIVE_PAGE";
   if(body<255){
    transferAttempted=true;
    if(transfer!=null&&transfer.job.result.getNow(null)==null){dropTransfer();transferReason="LATE";}
   }
   transferDrawn=stationary&&body>0&&transfer!=null&&transfer.draw(canvas,body,flight.lift());
   if(body>0&&!transferDrawn){
    if(body<255){
     ink(body<<24|0xffffff,0);
     float pad=.12f*side;
     canvas.saveLayer(-size-pad,-size*.5f-pad,size+pad,size*.5f+pad,paint);
    }else compose.save();
    try{
     drawPanels(scope,canvas,source,disc,coverLayer,side,aspect,corner,view,size,
         flight==null?null:mount,angle,style,color,reelColor,album,current,frame,
         showCover,hasRear,showRear,page,pageSize,scan,
         // Preparing a future transfer must never change the mounted frame.
         planes==null?CaseLight.viewer(gatefold,dragging,flight!=null,view.lift()):0);
     if(view.swinging())seenSwing=true;
    }finally{compose.restore();}
   }
   if(printable&&!transferAttempted&&nextTitleMovement!=Long.MAX_VALUE)transferReason="SCROLL";
   if(printable&&!transferAttempted&&bookletLayer!=null&&nextTitleMovement==Long.MAX_VALUE){
    transferAttempted=true;
    // One attempt per trip. Late output, unsupported transforms and invalidated
    // content all use the original drawing path without waiting on a worker.
    var aligned=early?JewelCaseDisc.tray(JewelCaseOrbit.LATCHED,JewelCaseDisc.ALIGN):view;
    long titleDeadline=nextTitleMovement;
    prepareTransfer(canvas,source,disc,coverLayer,side,aspect,corner,aligned,size,mount,
        angle,style,color,reelColor,album,current,frame,hasRear,page,pageSize,scan);
    nextTitleMovement=titleDeadline;
    if(transfer!=null){
     transfer.preparedEarly=early;
     transfer.directThrough=early?0:flight.lift();
    }
   }
   if(flight!=null){
    drawLoose(scope,canvas,source,disc,coverLayer,aspect,side,angle,style,color,reelColor,
        mount,flight,flight.placement(viewerSize,width,area.verticalRadius()),customDisc);
   }else if(lastFlight!=null)releaseDiscMesh();
  }finally{compose.restore();}
 }
 // Pixel alignment matters for the small type and borders. The Kotlin
 // matrix getter is optional, like the other Skia bindings in this renderer.
 private static final class TransferTransform {
  static final Method getter=resolve();
  static Method resolve(){
   try{return Canvas.class.getMethod("getLocalToDeviceAsMatrix33-RX1V4R0");}
   catch(ReflectiveOperationException|SecurityException unavailable){return null;}
  }
  static float[] translation(Canvas canvas){
   var m=aligned(canvas);
   return m!=null&&m[0]==1&&m[4]==1?m:null;
  }
  static float[] aligned(Canvas canvas){
   if(getter==null)return null;
   try{
    var m=(float[])getter.invoke(canvas);
    if(m==null||m.length!=9||!(m[0]>0&&m[4]>0)||!Float.isFinite(m[0])||!Float.isFinite(m[4])
        ||m[1]!=0||m[3]!=0||m[6]!=0||m[7]!=0||m[8]!=1
        ||!Float.isFinite(m[2])||!Float.isFinite(m[5]))return null;
    return m;
   }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){return null;}
  }
 }
 private String trayPass="NONE";
 String trayPass(){return trayPass;}
 // Decide from the actual clip and pose. The estimated progress at which
 // a disc becomes visible changes with camera orientation and zoom.
 static DiscSurfaceRaster.PatternPass patternPass(JewelCaseRenderer renderer,JewelCaseHinge.View view,
     boolean stripClipped,float radius,String action){
  if(view==null)return DiscSurfaceRaster.PatternPass.PLANAR;
  if(renderer!=null&&renderer.direct3D&&!renderer.gatefold&&view.swinging()
      &&Float.isFinite(radius)&&radius*2>=DiscSurfaceRaster.GUARD_DIAMETER){
   if(stripClipped)return DiscSurfaceRaster.PatternPass.STRIP;
   // Only the mounted vinyl during an explicit hinge command. Never
   // relax this guard for a loose disc, a normal drag or the full pose.
   if(("OPEN".equals(action)||"CLOSE".equals(action))&&"FACE".equals(renderer.trayPass))
    return DiscSurfaceRaster.PatternPass.SWING;
  }
  return DiscSurfaceRaster.PatternPass.FULL;
 }
 void tracePath(CasePhaseTrace trace){
  trace.swing.record(swingPath);
  trace.trayFlags(trialFlags);
  trace.path(stripPixels,stripCapacity,"LOOSE".equals(trayPass)&&discWall!=null);
 }
 private Transfer transfer;
 boolean preparedEarly(){return transfer!=null&&transfer.preparedEarly;}
 private boolean transferAttempted,transferDrawn;
 // Diagnostics use constants. No strings are built in the frame loop.
 private String transferReason="NONE";
 String transferState(){return transferDrawn?"HIT":transferReason;}
 boolean transferDrawn(){return transferDrawn;}
 private final class Transfer {
  final BookletLayerKey pageKey=bookletLayerKey;
  final Image paper=bookletLayer;
  final float size,x,y,left,top;
  final Mount mount;
  final boolean rear;
  final LayerJob job;
  // UI thread only. Remember the last opaque pose painted directly while
  // the job was pending. Revisit those poses the same way on reversal.
  boolean preparedEarly;
  float directThrough;
  Transfer(float size,Mount mount,boolean rear,float[] m,int w,int h){
   this.size=size;this.mount=mount;this.rear=rear;
   x=m[2];y=m[5];left=(float)Math.floor(x-w*.5f)-x;top=(float)Math.floor(y-h*.5f)-y;
   job=new LayerJob(w,h);
  }
  boolean matches(float size,Mount mount,boolean rear,float side,JewelCaseBooklet.Album album,MediaItem item,
      long frame,int page,int pageSize){
   return this.size==size&&this.mount==mount&&this.rear==rear&&paper==bookletLayer&&pageKey==bookletLayerKey
       &&pageKey.side()==side&&pageKey.album()==album&&pageKey.frame()==frame&&pageKey.page()==page
       &&pageKey.pageSize()==pageSize&&java.util.Objects.equals(pageKey.song(),item==null?null:item.getPath());
  }
  boolean draw(Canvas canvas,int alpha,float lift){
   if(alpha==255&&lift<=directThrough){transferReason="DIRECT";return false;}
   var img=job.result.getNow(null);
   if(img==null){directThrough=lift;transferReason="PENDING";return false;}
   var m=TransferTransform.translation(canvas);
   if(m==null||x!=m[2]||y!=m[5]){transferReason="TRANSFORM";return false;}
   ink(alpha<<24|0xffffff,0);
   canvas.drawImage(img,left,top,paint);
   return true;
  }
 }
 private void dropTransfer(){
  if(transfer!=null)transfer.job.cancel();
  transfer=null;
 }
 void clearTransfer(){dropTransfer();transferAttempted=false;transferDrawn=false;transferReason="NONE";}
 private void prepareTransfer(Canvas canvas,RootRenderer.Source source,RootRenderer.Disc disc,
     RootRenderer.CoverLayer coverLayer,float side,float aspect,float corner,JewelCaseHinge.View view,float size,
     Mount empty,float angle,DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean hasRear,
     int page,int pageSize,BookletScans.View<Image> scan){
  var m=TransferTransform.translation(canvas);
  if(m==null){transferReason="TRANSFORM";return;}
  if(bookletLayerKey==null){transferReason="LIVE_PAGE";return;}
  transferReason="SIZE";
  if(size<64||size>1600)return;
  // Enclose both projected boards plus the entire blur and contact fringe.
  int w=(int)Math.ceil(size*2.12f+side*.26f)+4,h=(int)Math.ceil(size+side*.26f)+4;
  if(w<1||h<1||(long)w*h>2_097_152L)return;
  transferReason="WORKER";
  var layer=new Transfer(size,empty,hasRear,m,w,h);
  try(var recorder=new PictureRecorder()){
   var recording=recorder.beginRecording(0,0,w,h,null);
   recording.translate(-layer.left,-layer.top);
   var local=new CanvasDrawScope();
   local.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(recording));
   // The stationary view contains only the printed insert and empty tray.
   // No host painter, album lookup or mutable Compose state is used on the worker.
   drawPanels(local,recording,source,disc,coverLayer,side,aspect,corner,view,size,empty,
       angle,style,color,reelColor,album,current,frame,false,hasRear,false,page,pageSize,scan,0);
   layer.job.commands=recorder.finishRecordingAsPicture();
   if(nextTitleMovement!=Long.MAX_VALUE||layer.paper!=bookletLayer){transferReason="CHANGED";layer.job.cancel();return;}
   java.util.concurrent.ForkJoinPool.commonPool().execute(layer.job);
   transfer=layer;transferReason="PENDING";
  }catch(Exception|LinkageError unavailable){layer.job.cancel();transfer=null;}
 }
 private void drawPanels(DrawScope scope,Canvas canvas,RootRenderer.Source source,RootRenderer.Disc disc,
     RootRenderer.CoverLayer coverLayer,float side,float aspect,float corner,JewelCaseHinge.View view,float size,
     Mount empty,float angle,DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,boolean hasRear,boolean showRear,
     int page,int pageSize,BookletScans.View<Image> scan,float light)throws Exception{
   var compose=scope.getDrawContext().getCanvas();
   float blend=view.flatten();
   String title=JewelCaseBooklet.spineTitle(album,current);
   compose.scale(1,view.stretch());
   compose.translate(size*view.panX(),size*view.panY());
   if(planes==null&&blend<1)orbitShadow(canvas,view.panels(),size,side,1-blend);
   compose.scale(size/side,size/side);
   for(int i=0;i<view.panels().size();i++){
    var panel=view.panels().get(i);
    boolean lid=view.lid(i);
    compose.save();
    try{
     // Paint the visible rim even when the lid hides the CD. Never skip
     // through a transparent sleeve or while the disc is in flight.
     // Keep the same geometric coverage test for F/G/H/I. In I only the
     // Canvas operation is bypassed, even when the entire disc is hidden.
     boolean clipped=(planes==null||trial.fitted())&&empty==null&&!lid&&trayCut.project(view,i,side,size,gatefold)&&!source.blankDisc()&&source.opaqueCover();
     // Cull in screen coordinates before entering either tray's perspective.
     // For a paper lid the quadrilateral can still hide the entire label
     // even when the guarded axis-aligned rectangle is too small to clip.
     if(clipped&&trayCut.hasCut){
      subtractTrayRect(canvas,trayCut.left,trayCut.top,trayCut.right,trayCut.bottom);
      if(planes==null)hingePath|=CaseHingeTrace.TRAY_CUT;
     }
     panel.edgeFromFront().write(orbitMatrix,side);
     PROJECT.invoke(compose,(Object)orbitMatrix);
     if(planes!=null){
      switch(panel.face()){
       case FRONT->{
        if(lid){trialFront(scope,canvas,source,null,side,aspect,false);continue;}
        trialTray(canvas,side,angle,empty==null);
        if(!trial.fitted()){trayPass=empty==null?"SOLID":"LOOSE";continue;}
        // Use the original fit and rail position even for a block replacement.
       }
       case BACK->{
        if(lid)trialInsert(scope,canvas,source,coverLayer,side,aspect,album,current,frame,showCover,
            SheetControls.BOOKLET,hasRear,showRear,page,pageSize,view.swinging()?PagePass.SWING:PagePass.INSPECT,null,scan,blend);
        else trialBack(canvas,side,hasRear);
        continue;
       }
       default->{trialPlane(canvas,CaseBlocks.EDGE,side);continue;}
      }
     }
     var normal=panel.normal();
     float gloss=planes==null&&(light>0||gatefold)?JewelCaseOrbit.gloss(normal):0;
     if(lid&&panel.face()==JewelCaseOrbit.Face.FRONT){
      hingePath|=CaseHingeTrace.FRONT;
      orbitFront(scope,canvas,source,side,aspect,gloss,normal,null,side,light);
     }else if(!lid&&panel.face()==JewelCaseOrbit.Face.BACK){
      orbitBack(canvas,side,gloss,normal,hasRear,light);
     }else if(lid&&panel.face()==JewelCaseOrbit.Face.BACK){
      hingePath|=CaseHingeTrace.INSIDE;
      drawInsert(scope,canvas,source,coverLayer,side,aspect,corner,1,album,current,frame,showCover,
          SheetControls.BOOKLET,hasRear,showRear,page,pageSize,view.swinging()?PagePass.SWING:PagePass.INSPECT,true,null,scan,blend,light);
     }else if(!lid&&panel.face()==JewelCaseOrbit.Face.FRONT){
      // Keep the disc round on the rectangular physical tray. The square
      // booklet fills the viewport again only during the direct return.
      float fit=JewelCaseOrbit.HEIGHT+(1-JewelCaseOrbit.HEIGHT)*blend;
      if(fit<1&&planes==null){
       canvas.save();
       try{
        canvas.scale(side,side);
        if(gatefold){
         // Only the two shoulders of the case are visible around the square tray.
         float shift=(1-fit)*JewelCaseDisc.RAIL;
         canvas.clipRect(shift+.012f,.002f,shift+fit-.012f,.998f,ClipMode.DIFFERENCE,false);
         wrappedBoard(canvas,false);
        }else tinted(canvas,0,0,1,1,.008f,orbitTrayEdge,1);
        float rail=(1-fit)*JewelCaseDisc.RAIL;
        if(!gatefold&&rail>.004f)for(float y:HINGES){
         plate(canvas,0,y,rail,y+.068f,.003f,0xff182029);
         tinted(canvas,.002f,y+.005f,rail,y+.062f,.002f,orbitLatch,.95f);
        }
       }finally{canvas.restore();}
      }
      compose.translate(side*(1-fit)*JewelCaseDisc.RAIL,0);
      compose.scale(fit,1);
      boolean showSpine=!clipped||!trayCut.coversSpine(panel,side,size);
      boolean hiddenDisc=clipped&&(style==DiscSettings.Style.CD||style.vinyl())&&trayCut.coversDisc(panel,side,size);
      boolean realTray=planes==null||trial.realTray();
      if(realTray)tray(canvas,side,showSpine);
      if(empty!=null){
       if(realTray)discHub(canvas,side,empty);
      }else if(hiddenDisc){
       trayPass="HIDDEN";
       if(planes!=null)trialFlags|=FrameTrace.HIDDEN_DISC;
       disc.coveredMount();
      }else{
       // Reuse the existing label/hub occlusion logic. No extra clip on
       // the visible disc, even with a custom CD selected instead of vinyl.
       boolean labelHidden=clipped&&style.vinyl()&&trayCut.coversLabel(panel,side,size);
       float covered=labelHidden?trayCut.coveredVinylX(panel,side,size):0;
       trayPass=trial==CaseTrial.G?"BLOCK":labelHidden?"EDGE":"FACE";
       drawMountedDisc(scope,canvas,source,disc,coverLayer,side,aspect,angle,style,color,reelColor,covered);
      }
      if(planes==null&&showSpine&&!(view.swinging()&&swingSpine!=null&&source.opaqueCover()&&drawSwingSpine(canvas,side,title,1)))
       spineTitle(canvas,side,title,1);
     }else{
      // Split the original edge texture at the seam. Both pieces keep their
      // original material coordinates when the lid seats against the tray.
      boolean spine=panel.face()==JewelCaseOrbit.Face.SPINE;
      float fraction=lid?JewelCaseHinge.LID_SHARE:1-JewelCaseHinge.LID_SHARE;
      float start=lid==spine?1-fraction:0;
      canvas.clipRect(0,0,side,side,true);
      canvas.scale(1/fraction,1);
      canvas.translate(-start*side,0);
      if(spine)orbitSpine(canvas,side,lid?null:title,gloss,normal,view.spineEnd(),view.lift(),light);
      else orbitEdge(canvas,side,panel,normal,gloss,true,lid,light);
     }
    }finally{compose.restore();}
   }
 }

 private void releaseDiscMesh(){
  if(discWall!=null){discWall.close();discWall=null;}
  lastFlight=null;discMesh=null;discMount=null;
 }
 private void prepareDiscMesh(JewelCaseDisc.Flight flight,Mount mount){
  if(discMount==mount&&lastFlight!=null&&lastFlight.lift()==flight.lift()
      &&lastFlight.pose().sameRotation(flight.pose()))return;
  releaseDiscMesh();
  double depth=switch(mount){case CD->.010;case VINYL->.008;case REEL->.045;};
  discMesh=JewelCaseDisc.mesh(flight.pose(),depth*flight.lift());
  if(discMesh.arcLength()>0){
   // Project the visible section of the cylinder. At edge-on views this
   // strip is the entire disc, so avoid a singular face transform.
   if(rimBuilder==null)rimBuilder=new PathBuilder();
   discMesh.projectRim(rimXY);
   // detach returns an independent immutable path and resets the builder.
   rimBuilder.addPoly(rimXY,true);
   discWall=rimBuilder.detach();
  }
  lastFlight=flight;discMount=mount;
 }
 private void drawLoose(DrawScope scope,Canvas c,RootRenderer.Source source,RootRenderer.Disc disc,
     RootRenderer.CoverLayer coverLayer,float aspect,float side,float angle,DiscSettings.Style style,
     DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,Mount mount,JewelCaseDisc.Flight flight,
     JewelCaseDisc.Placement at,boolean customDisc)throws Exception{
  if(planes!=null&&!trial.realDisc()){
   float span=at.radius()*1.5f;
   var face=JewelCaseDisc.mesh(flight.pose(),0).face();
   c.save();
   try{
    c.translate(at.x(),at.y());
    if(face!=null){
     face.write(orbitMatrix,span);
     PROJECT.invoke(scope.getDrawContext().getCanvas(),(Object)orbitMatrix);
     planes.record(c,span*.5f,span*.5f,span,span,angle);
    }else planes.record(c,0,0,Math.max(1,span*.01f),span,angle);
    trialFlags|=FrameTrace.PROJECTED;
    if(trial==CaseTrial.G)trialFlags|=FrameTrace.BLOCK_DISC;
   }finally{c.restore();}
   return;
  }
  prepareDiscMesh(flight,mount);
  if(planes!=null)trialFlags|=FrameTrace.PROJECTED;
  var compose=scope.getDrawContext().getCanvas();
  float r=at.radius(),diameter=discDiameter(side);
  compose.save();
  try{
   compose.translate(at.x(),at.y());
   // The shadow lifts clear of the spindle, then settles beneath the floating disc.
   float up=flight.lift(),move=flight.move();
   int contact=Math.round(91*up*(1-move));
   if(contact>0){
    float drop=r*up*.076f;
    circle(c,-drop*.45f,drop,r*(1-.038f*up),contact<<24|0x090910,0);
   }
   int underside=Math.round(70*move);
   if(underside>0){
    var u=discMesh.u();var v=discMesh.v();
    float extent=r*(float)Math.hypot(u.x(),v.x());
    float bottom=r*(float)Math.hypot(u.y(),v.y());
    float w=(extent*.64f+r*.17f),h=.037f*r,y=bottom+.067f*r;
    if(dropOval!=null){
     ink(underside<<24|0xffffff,0);
     c.drawImageRect(dropOval,0,0,384,64,-1.2f*w,y-4*h,1.2f*w,y+4*h,
         SamplingMode.Companion.getLINEAR(),paint,false);
    }else{
     ink(underside<<24|0x080910,0);
     paint.setMaskFilter(orbitBlur);
     try{c.drawOval(-w,y-h,w,y+h,paint);}finally{paint.setMaskFilter(null);}
    }
   }
   if(discWall!=null){
    c.save();
    try{
     c.scale(2*r,2*r);
     ink(switch(mount){case CD->0xffbcc6d1;case VINYL->0xff262730;case REEL->reelColor.rgb;},0);
     c.drawPath(discWall,paint);
     ink(0x8047505c,.0014f);c.drawPath(discWall,paint);
    }finally{c.restore();}
   }
   if(discMesh.edgeOnly())return;
   compose.scale(2*r/diameter,2*r/diameter);
   discMesh.face().write(orbitMatrix,diameter);
   PROJECT.invoke(compose,(Object)orbitMatrix);
   float mid=diameter*.5f;
   if(trial.cdStudy()&&style==DiscSettings.Style.CD&&!customDisc&&!source.blankDisc()){
    trialFlags|=RootRenderer.paintTrialCd(scope,source,disc,ComposeHostBindings::path,aspect,
        mid,mid,mid,angle,finishes,coverLayer,trial);
    return;
   }
   if(trial.cdStudy())trialFlags|=FrameTrace.CD_OTHER;
   // Keep the existing raster size and playback angle. Only projection changes.
   if(mount==Mount.CD){
    if(discBore==null)try(var b=new PathBuilder()){
     b.addCircle(0,0,RootRenderer.CD_HOLE_RATIO,org.jetbrains.skia.PathDirection.CLOCKWISE);
     discBore=b.detach();
    }
    c.translate(mid,mid);c.scale(mid,mid);
    c.clipPath(discBore,ClipMode.DIFFERENCE,true);
    c.scale(1/mid,1/mid);c.translate(-mid,-mid);
   }
   var painted=RootRenderer.paintDiscFace(scope,source,disc,ComposeHostBindings::path,aspect,
       mid,mid,mid,angle,style,color,reelColor,finishes,coverLayer);
   if(planes!=null&&painted!=null)trialFlags|=FrameTrace.DISC;
  }finally{compose.restore();}
 }
 private void prepareShadow(List<JewelCaseOrbit.Panel> panels,float size,float side){
  float sigma=Math.max(2,Math.round(side*.014f));
  if(orbitBlur==null||sigma!=orbitBlurSigma){
   if(orbitBlur!=null)orbitBlur.close();
   orbitBlur=null;
   orbitBlur=MaskFilter.Companion.makeBlur(FilterBlurMode.NORMAL,sigma,true);
   orbitBlurSigma=sigma;
  }
  // A spinning record or scrolling title doesn't move the projected silhouette.
  // Keep only the most recent pair and release it on replacement or teardown.
  if(shadowPaths==null||shadowPaths.panels()!=panels||shadowPaths.size()!=size||shadowPaths.side()!=side){
   resetShade();
   if(shadowPaths!=null){shadowPaths.close();shadowPaths=null;}
   shadowPaths=ShadowPaths.build(panels,size,side,projectionBuffer);
  }
 }
 private void orbitShadow(Canvas c,List<JewelCaseOrbit.Panel> panels,float size,float side,float alpha){
  prepareShadow(panels,size,side);
  float sigma=orbitBlurSigma;
  c.save();
  try{
   // The only paint inside this save is the flattened drop shadow. Bound
   // the antialiased difference mask to it, keeping the full blur fringe.
   float pad=4*sigma+2;
   var bounds=shadowPaths.bounds();
   c.clipRect(bounds.getLeft()-pad,bounds.getTop()-pad,bounds.getRight()+pad,bounds.getBottom()+pad,false);
   // The fixed latch is exactly one front-facing rectangle. Avoid
   // preparing a path clip just as the shadow first becomes visible.
   var latch=shadowPaths.latch();
   if(latch!=null){
    c.clipRect(latch.getLeft(),latch.getTop(),latch.getRight(),latch.getBottom(),ClipMode.DIFFERENCE,true);
    if(drawPaperShade(c,alpha))return;
   }else{
    if(fastSwing()&&drawMovingShade(c,alpha)){
     swingPath|=CasePhaseTrace.SHADOW_CUT;
     return;
    }
    c.clipPath(shadowPaths.outline(),ClipMode.DIFFERENCE,true);
    if(!fastSwing()&&drawMovingShade(c,alpha))return;
   }
   ink(Math.round(0x60*alpha)<<24|0x0b1018,0);
   paint.setMaskFilter(orbitBlur);
   try{c.drawPath(shadowPaths.shadow(),paint);}finally{paint.setMaskFilter(null);}
  }finally{c.restore();}
 }
 private static Path orbitPath(float[][] faces,int count){
  try(var builder=new PathBuilder()){
   for(int i=0;i<count;i++)builder.addPoly(faces[i],true);
   return builder.detach();
  }
 }

 // The host rounds destination sizes to whole pixels. Map that exact
 // rectangle to the board so fractional zoom cannot expose an unprinted seam.
 private void printCover(DrawScope scope,Canvas c,RootRenderer.Source source,float side)throws Exception{
  float n=Math.max(1,Math.round(side));
  c.save();
  try{
   c.scale(1/n,1/n);
   source.draw(scope,n,n);
   source.drawSleeveOverlay(scope,n,n);
  }finally{c.restore();}
  ink(0xffffffff,0);
  binding.print(c,paint);
 }
 // Choose the same border resolution across the latch, free view and hinge.
 // Zoom and angle only affect the transform, not the mesh selection.
 private void orbitFront(DrawScope scope,Canvas c,RootRenderer.Source source,float side,float aspect,float gloss,
     JewelCaseOrbit.Point normal,Path band,float rimSide,float light)throws Exception{
  c.save();
  try{
   c.scale(side,side);
   if(gatefold&&!source.blankDisc()){
    // Ink goes all the way to the fold. Keep the stock below alpha pixels.
    if(!source.opaqueCover())wrappedBoard(c,false);
    printCover(scope,c,source,side);
    plate(c,0,0,1,1,0,PaperBinding.shade(normal,.46f));
    return;
   }
   var insert=JewelCaseOrbit.INSERT;
   c.save();
   try{
    // Only the exposed rim needs the plastic undercoat behind an opaque
    // insert. Keep the full undercoat for translucent and grazing views.
    if(side>=200&&normal.z()>(gatefold?.32:.65)&&source.opaqueCover()){
     c.clipRect(.04f,.04f,.96f,.96f,ClipMode.DIFFERENCE,false);
     hingePath|=CaseHingeTrace.GLASS_CUT;
    }
    if(gatefold)wrappedBoard(c,false);
    else tinted(c,0,0,1,1,.009f,orbitFrontLid,1);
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
   if(gatefold){mattePrint(c,insert,normal);return;}
   if(light>0){
    orbitReflection(c,orbitFrontReflection,frontReflectionStrength(gloss)*light,(float)normal.x(),band);
    if(orbitFrontReflection!=null)hingePath|=CaseHingeTrace.LIGHT;
   }
   orbitFaceRim(c,insert,gloss,normal,1,0x57283136,rimSide,light);
   seenFront=true;
  }finally{c.restore();}
 }

 private void orbitBack(Canvas c,float side,float gloss,JewelCaseOrbit.Point normal,boolean hasRear,float light){
  c.save();
  try{
   c.scale(side,side);
   var insert=JewelCaseOrbit.INSERT;
   if(gatefold){
    boolean printed=hasRear&&rearArtwork!=null;
    c.save();
    try{
     if(printed&&rearArtwork.isOpaque()&&side>=200&&normal.z()>.65)
      c.clipRect(.04f,.04f,.96f,.96f,ClipMode.DIFFERENCE,false);
     wrappedBoard(c,true);
    }finally{c.restore();}
    if(printed){
     rearPrint(c,insert.left(),insert.top(),insert.right(),insert.bottom());
     mattePrint(c,insert,normal);
    }else{
     embossedBack(c,gloss);
     plate(c,0,0,1,1,0,PaperBinding.shade(normal,.80f));
    }
    return;
   }
   tinted(c,0,0,1,1,.009f,orbitRearShell,1);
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
   if(light>0)orbitReflection(c,orbitRearReflection,gloss*light,(float)normal.x(),null);
   orbitFaceRim(c,insert,gloss,normal,.82f,0x75232e37,0,light);
  }finally{c.restore();}
 }
 private void rearPrint(Canvas c,float left,float top,float right,float bottom){
  c.drawImageRect(rearArtwork,0,0,rearArtwork.getWidth(),rearArtwork.getHeight(),left,top,right,bottom,
      SamplingMode.Companion.getLINEAR(),null,false);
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
  return CASE_LIGHT.shader(new float[]{0,.20f,.39f,.53f,.67f,1},
      tint,Math.round(.24f*alpha)<<24|tint,peak,Math.round(.40f*alpha)<<24|tint,
      Math.round(.08f*alpha)<<24|tint,tint);
 }
 private void drawHighlight(Canvas c,Path band,Shader shader,float strength){
  ink(Math.round(strength*255)<<24|0xffffff,0);
  paint.setShader(shader);
  try{c.drawPath(band,paint);}finally{paint.setShader(null);}
 }
 private void orbitReflection(Canvas c,Shader reflection,float strength,float turn,Path band){
  if(reflection==null)return;
  c.save();
  try{
   c.clipRRect(RRect.Companion.makeXYWH(.007f,.007f,.986f,.986f,.009f),true);
   c.translate(turn*.35f,0);
   Beam strip=reflection==orbitFrontReflection?frontLight:backLight;
   if(strip!=null)drawBeam(c,strip,strength);
   else if(band!=null)drawHighlight(c,band,reflection,strength);
   else tinted(c,-.38f,0,1.38f,1,0,reflection,strength);
  }finally{c.restore();}
 }
 private void orbitFaceRim(Canvas c,JewelCaseOrbit.Insert insert,float gloss,JewelCaseOrbit.Point normal,
     float glintStrength,int insertEdge,float frontSide,float light){
  // Preserve the molded frame. Only an active drag adds the four live glints.
  if(frontSide>0&&rimReady()&&material.lid.frontRim.draw(c,paint,frontSide,1))rimDrawn=true;
  else ClearRim.front(c,paint,insert,insertEdge);
  if(light<1)return;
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

 // The projected side wall is rigid. Keep both latch positions and the
 // moving glint live; cache only the nine molded layers beneath them.
 private void clearMolding(Canvas c){
   // Local x runs from the clear front lip to the back shell on all three sides.
   tinted(c,0,0,.965f,1,0,orbitTrayEdge,1);
   tinted(c,.965f,0,1,1,0,orbitRearShell,1);
   plate(c,.73f,.008f,.94f,.992f,.013f,0x3d121c23);
   plate(c,.936f,.009f,.970f,.991f,.011f,0x3d8595a0);
   tinted(c,.012f,.006f,.668f,.994f,.018f,orbitLidEdge,1);
   plate(c,.018f,.007f,.040f,.993f,.010f,0x7799afbc);
   // The two shells overlap above a narrow recessed seam.
   plate(c,.630f,.010f,.668f,.990f,.009f,0x50657783);
   plate(c,.668f,0,.712f,1,0,0xeb091219);
   plate(c,.712f,.013f,.735f,.987f,.009f,0x658196a4);
 }
 private Image makeMolding(){
  try(var sheet=org.jetbrains.skia.Surface.Companion.makeRasterN32Premul(96,1024)){
   Canvas c=sheet.getCanvas();c.clear(0);c.scale(96,1024);
   clearMolding(c);
   return sheet.makeImageSnapshot();
  }catch(RuntimeException|LinkageError unavailable){return null;}
 }
 private void orbitEdge(Canvas c,float side,JewelCaseOrbit.Panel panel,JewelCaseOrbit.Point normal,
     float gloss,boolean split,boolean lid,float light){
  boolean opening=panel.face()==JewelCaseOrbit.Face.EDGE;
  c.save();
  try{
   c.scale(side,side);
   if(gatefold){
    ink(0xffffffff,0);
    if(!binding.edge(c,paint,panel,normal,split,lid)){
     plate(c,0,0,1,1,0,0xffe2d6bf);
     plate(c,JewelCaseHinge.LID_SHARE,0,1-JewelCaseHinge.LID_SHARE,1,0,0xff203c39);
    }
    return;
   }
   if(molding==null)clearMolding(c);
   else{
    ink(0xffffffff,0);
    c.drawImageRect(molding,0,0,96,1024,0,0,1,1,SamplingMode.Companion.getLINEAR(),paint,false);
   }
   if(light==1)tinted(c,.041f,.011f,.088f,.989f,.013f,orbitEdgeGlint,.32f+gloss*.68f);
   float length=opening?.050f:.027f;
   float inset=opening?.092f:.072f;
   orbitLatch(c,inset,length,gloss*light);
   orbitLatch(c,1-inset-length,length,gloss*light);
  }finally{c.restore();}
 }
 private void orbitLatch(Canvas c,float top,float length,float gloss){
  float bottom=top+length;
  plate(c,.214f,top+.003f,.556f,bottom+.003f,.011f,0x660a151c);
  tinted(c,.214f,top,.548f,bottom,.010f,orbitLatch,.76f+gloss*.24f);
  plate(c,.237f,top+.002f,.529f,top+.005f,.002f,0x7db2c6d3);
  plate(c,.234f,bottom-.004f,.529f,bottom-.002f,.001f,0x59424f5a);
 }
 // Only the physical hinge angle moves the printed band. Basing the offset
 // on the camera-dependent silhouette would make it drift during a drag.
 static float orbitSpineOffset(float lift){
  float openCenter=(ORBIT_SPINE_PAPER_LEFT+ORBIT_SPINE_PAPER_RIGHT)*.5f;
  return (.5f-openCenter)*(1-JewelCaseOrbit.ease(lift));
 }
 private void orbitSpine(Canvas c,float side,String title,float gloss,JewelCaseOrbit.Point normal,float end,float lift,float light)throws Exception{
  float offset=orbitSpineOffset(lift);
  float paperLeft=ORBIT_SPINE_PAPER_LEFT+offset,paperRight=ORBIT_SPINE_PAPER_RIGHT+offset;
  c.save();
  try{
   c.scale(side,side);
   if(gatefold){
    ink(0xffffffff,0);
    if(!binding.spine(c,paint,normal))tinted(c,0,0,1,1,0,rearPaper,1);
   }else{
    // The spine runs from the rear lip towards the front lid.
    tinted(c,.035f,0,1,1,0,orbitSpineWall,1);
    tinted(c,0,0,.035f,1,0,orbitRearShell,1);
    if(light==1){
     int highlight=Math.round((.18f+gloss*.60f)*255)<<24|0xd5e4ed;
     line(c,.022f,.013f,.022f,.987f,.024f,highlight);
    }
    // Keep the full rail on the base, even on the first split frame.
    float halfRail=Math.min(.014f,(1-JewelCaseHinge.LID_SHARE-paperRight-.002f)*.5f);
    float rail=paperRight+.001f+halfRail;
    line(c,rail,.015f,rail,.985f,2*halfRail,0xa51a2028);
    ink(0xffffffff,0);
    if(!material.drawSpine(c,paint,paperLeft,ORBIT_SPINE_PAPER_TOP,paperRight,ORBIT_SPINE_PAPER_BOTTOM))
     tinted(c,paperLeft,ORBIT_SPINE_PAPER_TOP,paperRight,ORBIT_SPINE_PAPER_BOTTOM,.006f,rearPaper,.91f);
   }
   if(gatefold)washSpine(c,0,0,1,1);
   else washSpine(c,paperLeft,ORBIT_SPINE_PAPER_TOP,paperRight,ORBIT_SPINE_PAPER_BOTTOM);
   spineRules(c,paperLeft,ORBIT_SPINE_PAPER_TOP,paperRight,ORBIT_SPINE_PAPER_BOTTOM,.065f);
  }finally{c.restore();}
  title=displayTitle(title);
  if(title.isBlank())return;
  float across=JewelCaseOrbit.DEPTH/JewelCaseOrbit.HEIGHT;
  c.save();
  try{
   float center=(paperLeft+paperRight)*.5f;
   float left=paperLeft+ORBIT_SPINE_INSET;
   // Only skip fully occluded paper. The nearer lid is painted last, so
   // its own silhouette masks partial strokes without a second moving clip.
   if(end<=left)return;
   float right=paperRight-ORBIT_SPINE_INSET;
   c.clipRect(side*left,side*(.5f-ORBIT_SPINE_RUN_LENGTH*.5f),
       side*right,side*(.5f+ORBIT_SPINE_RUN_LENGTH*.5f),false);
   c.translate(side*center,side*.5f);
   // The projection already scales this panel by its physical depth. Restore
   // equal horizontal and vertical units before shaping the paper insert.
   c.scale(1f/across,1);
   outerSpineLayout=printSpineTitle(c,title,orbitSpineWidth(side),side*ORBIT_SPINE_RUN_LENGTH,side*ORBIT_SPINE_STEP,outerSpineLayout,outerMarquee);
  }finally{c.restore();}
 }
 // The first sliver of the outer spine appears close to the end of
 // the handoff. Populate its normal text cache on idle booklet ticks.
 void prepareOrbitSpine(float side,String title)throws Exception{
  if(side<=0)return;
  title=displayTitle(title);
  if(title.isBlank())return;
  float width=orbitSpineWidth(side),length=side*ORBIT_SPINE_RUN_LENGTH;
  if(outerSpineLayout==null||!title.equals(outerSpineLayout.title())||width!=outerSpineLayout.width()){
   outerSpineLayout=layoutSpine(title,width,length,side*ORBIT_SPINE_STEP);
   warmCell=0;
  }
  var parts=outerSpineLayout.parts();
  float step=outerSpineLayout.step();
  int visible=Math.min(parts.size(),(int)Math.ceil(length/(step*.48f)));
  for(int n=0;n<3&&warmCell<visible;n++){
   var part=parts.get(warmCell++);
   if(part.rotated()||part.value().isBlank()||VERTICAL_DASH.equals(part.value()))continue;
   if(gatefold&&type.lettering!=null&&type.lettering.select(title))continue;
   spineText(part.value(),width,step,width*1.10f,Lettering.CJK_SPINE);
  }
 }
 // Current renderer only. A completed CPU tray never proves that the
 // presentation backend has seen its textures or compiled a pipeline.
 String preparationState(float side){
  var tray=flatTray;
  String status=tray==null||traySide!=side?"NONE":!tray.isDone()?"PENDING":
      tray.isCompletedExceptionally()||tray.getNow(null)==null?"FALLBACK":"READY";
  var spine=outerSpineLayout;
  int cells=spine==null||spine.width()!=orbitSpineWidth(side)?-1:
      Math.min(spine.parts().size(),(int)Math.ceil(spine.length()/(spine.step()*.48f)));
  return " tray="+status+" spineCells="+(cells<0?-1:Math.min(cells,warmCell))+"/"+cells+
      " page="+openingStatus.name()+" booklet="+(bookletLayer!=null)+" rim="+rimReady();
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
     DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,SheetControls controls,
     boolean hasRear,boolean showRear,int page,int pageSize,
     JewelCaseOrbit.Closing closing,SheetIcons icons,BookletScans.View<Image> scan)throws Exception{
  draw(scope,source,disc,coverLayer,side,aspect,corner,progress,angle,style,color,reelColor,
      album,current,frame,showCover,controls,hasRear,showRear,page,pageSize,closing,icons,scan,null);
 }
 void draw(DrawScope scope,RootRenderer.Source source,RootRenderer.Disc disc,RootRenderer.CoverLayer coverLayer,
     float side,float aspect,float corner,float progress,float angle,
     DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,SheetControls controls,
     boolean hasRear,boolean showRear,int page,int pageSize,
     JewelCaseOrbit.Closing closing,SheetIcons icons,BookletScans.View<Image> scan,EntryTiming.Trace trace)throws Exception{
  draw(scope,source,disc,coverLayer,side,aspect,corner,progress,angle,style,color,reelColor,
      album,current,frame,showCover,controls,hasRear,showRear,page,pageSize,closing,icons,scan,trace,null);
 }
 void draw(DrawScope scope,RootRenderer.Source source,RootRenderer.Disc disc,RootRenderer.CoverLayer coverLayer,
     float side,float aspect,float corner,float progress,float angle,
     DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,SheetControls controls,
     boolean hasRear,boolean showRear,int page,int pageSize,
     JewelCaseOrbit.Closing closing,SheetIcons icons,BookletScans.View<Image> scan,EntryTiming.Trace trace,
     CasePhaseTrace intoViewer)throws Exception{
  draw(scope,source,disc,coverLayer,side,aspect,corner,progress,angle,style,color,reelColor,
      album,current,frame,showCover,controls,hasRear,showRear,page,pageSize,closing,icons,scan,trace,intoViewer,null);
 }
 void draw(DrawScope scope,RootRenderer.Source source,RootRenderer.Disc disc,RootRenderer.CoverLayer coverLayer,
     float side,float aspect,float corner,float progress,float angle,
     DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,SheetControls controls,
     boolean hasRear,boolean showRear,int page,int pageSize,
     JewelCaseOrbit.Closing closing,SheetIcons icons,BookletScans.View<Image> scan,EntryTiming.Trace trace,
     CasePhaseTrace intoViewer,ClosedCoverPass handoff)throws Exception{
  nextTitleMovement=Long.MAX_VALUE;
  paperFace=null;
  trayPass="CASE";
  stripPixels=stripCapacity=0;rimDrawn=false;swingPath=0;
  boolean steady=progress==1f&&closing==null;
  if(!steady||showCover||showRear||scan!=null&&scan.reading())stopTrackScroll();
  blockDrawn=false;trialFlags=0;
  if(steady&&blocks==null)drawTiming.begin(System.nanoTime(),side,scan);else drawTiming.reset();
  if(opening!=null){
   long start=trace==null?0:System.nanoTime();
   acceptOpening(side,album,current,frame,page,pageSize,progress>.5f||closing!=null);
   if(trace!=null)trace.prep=System.nanoTime()-start;
  }
  if(trace!=null)trace.page=openingStatus.name();
  var compose=scope.getDrawContext().getCanvas();
  if(progress<=0&&closing==null){
   compose.save();
   try{
    compose.translate(side*.5f,0);
    if(handoff!=null)handoff.startMain(compose,side);
    boolean painted=false;
    try{
     RootRenderer.paintCaseCover(scope,source,ComposeHostBindings::path,side,aspect,coverLayer,corner);
     painted=true;
    }finally{if(handoff!=null)handoff.endMain(compose,painted);}
   }finally{compose.restore();}
   return;
  }
  if(blocks!=null){
   blocks.page(SkiaBackedCanvas_skikoKt.getNativeCanvas(compose),side,progress,angle,closing);
   blockDrawn=true;return;
  }
  float pivot=side*hinge(progress);
  var nativeCanvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(compose);
  float shadow=planes!=null||closing==null?0:closing.shadow();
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
   boolean fullPrint=closing!=null&&gatefold&&source.opaqueCover()&&!source.blankDisc()
       &&(style==DiscSettings.Style.CD||style.vinyl());
   if(closing!=null){
    // Apply the same moving center to the lid, tray and their contents.
    compose.translate(side,closing.centerY());
    compose.scale(closing.scaleX(),gatefold?closing.paperHeight(fullPrint):closing.scaleY());
    compose.translate(-side,-side*.5f);
   }
   // Only the handoff to the native flat cover fades the shell. The orbit
   // handoff keeps the closed front face at its normal material opacity.
   opacity=planes==null&&closing==null?ease(progress/.21f):1;
   drawHinged(scope,source,disc,coverLayer,side,aspect,corner,progress,angle,style,color,reelColor,album,
       current,frame,showCover,controls,hasRear,showRear,page,pageSize,closing,fullPrint,pivot,icons,scan,trace,intoViewer);
   if(steady)drawTiming.end(System.nanoTime(),scan!=null&&scan.reading()&&!showCover&&!showRear);
  }finally{
   opacity=1;
   compose.restore();
  }
 }

 // All three diagnostic passes use the same opaque backing and live
 // transform. A real print is counted only if that side is actually seen.
 private void trialPlane(Canvas c,int fill,float side){
  planes.plane(c,fill,side);
  trialFlags|=FrameTrace.PROJECTED;
 }
 private void trialTray(Canvas c,float side,float angle,boolean mounted){
  trialPlane(c,CaseBlocks.TRAY,side);
  if(mounted&&!trial.fitted())planes.record(c,DISC_X*side,DISC_Y*side,.65f*side,.65f*side,angle);
 }
 private void trialFront(DrawScope scope,Canvas c,RootRenderer.Source source,RootRenderer.CoverLayer layer,
     float side,float aspect,boolean inner)throws Exception{
  trialPlane(c,inner?CaseBlocks.INNER:CaseBlocks.FRONT,side);
  if(!trial.prints())return;
  float inset=inner?PAPER_INSET:gatefold?0:.02f;
  c.save();
  try{
   c.translate(inset*side,inset*side);
   c.scale(1-2*inset,1-2*inset);
   RootRenderer.paintCaseCover(scope,source,ComposeHostBindings::path,side,aspect,layer,0);
   trialFlags|=FrameTrace.PRINTED;
  }finally{c.restore();}
 }
 private void trialBack(Canvas c,float side,boolean hasRear){
  trialPlane(c,CaseBlocks.BACK,side);
  if(trial.prints()&&hasRear&&rearArtwork!=null){
   rearPrint(c,0,0,side,side);
   trialFlags|=FrameTrace.PRINTED;
  }
 }
 private void trialInsert(DrawScope scope,Canvas c,RootRenderer.Source source,RootRenderer.CoverLayer layer,
     float side,float aspect,JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,
     SheetControls controls,boolean hasRear,boolean showRear,int page,int count,PagePass pass,SheetIcons icons,
     BookletScans.View<Image> scan,float flat)throws Exception{
  if(!trial.prints()){trialPlane(c,CaseBlocks.INNER,side);return;}
  boolean rear=hasRear&&showRear&&rearArtwork!=null;
  if(rear)trialBack(c,side,true);
  else if(showCover)trialFront(scope,c,source,layer,side,aspect,true);
  else{
   trialPlane(c,CaseBlocks.INNER,side);
   boolean reading=scan!=null&&scan.reading();
   if(reading){
    boolean solid=pass==PagePass.FLAT;
    long start=solid?System.nanoTime():0;
    scanPrint(c,side,scan,flat,solid,false,solid);
    if(solid)drawTiming.scan=System.nanoTime()-start;
    if(!pass.inViewer())text(c,scan.label(),side,.075f,PAGE_TOP+.015f,.245f,.029f,0xffb8c5d3,false);
   }else{
    boolean cached=drawBookletLayer(c,side,album,current,frame,page,count,pass);
    drawTrackLines(c,cached?cachedTrackLines:booklet(c,side,album,current,frame,page,count,false),pass);
    bookletTitle(c,side,album,hasRear);
   }
   trialFlags|=FrameTrace.PRINTED;
   if(!pass.inViewer())drawFooter(c,side,album,page,count,scan);
   if(reading)return;
  }
  if(icons!=null)drawSheetIcons(scope,icons,side,hasRear,showCover,rear,controls);
 }
 private void drawHinged(DrawScope scope,RootRenderer.Source source,RootRenderer.Disc disc,RootRenderer.CoverLayer coverLayer,
     float side,float aspect,float corner,float progress,float angle,
     DiscSettings.Style style,DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,
     JewelCaseBooklet.Album album,MediaItem current,long frame,boolean showCover,SheetControls controls,
     boolean hasRear,boolean showRear,int page,int pageSize,
     JewelCaseOrbit.Closing closing,boolean fullPrint,float pivot,SheetIcons icons,BookletScans.View<Image> scan,
     EntryTiming.Trace trace,CasePhaseTrace intoViewer)throws Exception{
  boolean closingForOrbit=closing!=null;
  float shadow=closingForOrbit?closing.shadow():0;
  var compose=scope.getDrawContext().getCanvas();
  var nativeCanvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(compose);
  if(planes==null)contactShadow(nativeCanvas,side,pivot,progress,1-shadow);
  // The flat handoff is artwork only. A letterboxed or translucent cover
  // cannot hide a full-strength disc on the very first non-zero hinge pose.
  // Fade that group with the stock in both directions. Leave the hot opaque
  // square and the independent 360-degree latch on their original path.
  boolean revealTray=!closingForOrbit&&progress<.14f
      &&(aspect!=1f||!source.opaqueCover()||coverLayer!=null&&coverLayer.tilt!=CoverHover.Tilt.FLAT);
  float trayOpacity=source.blankDisc()?blankTrayOpacity(progress):revealTray?ease(progress/.14f):1;
  if(closingForOrbit){
   // The printed board is opaque right up to the edge. Keep the carrier
   // solid while the disc is visible. Fade the last rim after the lid
   // passes it. The contact shadow and hinge keep their original timing.
   trayOpacity*=fullPrint?ease(progress/.075f):1-shadow;
  }
  boolean flat=progress==1f;
  if(!flat)PlanarPerspective.write(matrix,0,-Math.PI*progress,.10f/side);
  if(planes!=null){
   compose.save();
   try{
    compose.translate(pivot,0);
    trialTray(nativeCanvas,side,angle,true);
   }finally{compose.restore();}
   trayOpacity=trial.fitted()?1:0;
  }
  if(trayOpacity>0){
   compose.save();
   try{
    compose.translate(pivot,0);
    boolean cut=progress<.46f&&side>=160&&(closingForOrbit||
        (aspect==1f&&(coverLayer==null||coverLayer.tilt==CoverHover.Tilt.FLAT)))&&source.opaqueCover();
    float behindGlass=cut&&!gatefold?clipHiddenTray(nativeCanvas,side,closingForOrbit?0:corner,false):0;
    // The printed strip is entirely behind the front cover for most of
    // its fade. Avoid a paragraph pass and a layer for invisible lettering.
    float covered=0;
    if(cut&&!source.blankDisc()){
     if(closingForOrbit)covered=coveredTrayWidth(closing,side,matrix);
     else if(gatefold&&movingLid)covered=printedCoverWidth(side,corner*(1-opacity),matrix);
    }
    float split=trayOpacity<1&&(style==DiscSettings.Style.CD||style.vinyl())?covered:0;
    if(split>0&&!fadeTrayRim(nativeCanvas,side,trayOpacity,split))split=0;
    if(split<side){
     if(trayOpacity<1){
      // saveLayer bounds alone are only a hint. Clip to the exact
      // complement of the directly painted part before creating a layer.
      if(split>0)nativeCanvas.clipRect(split,0,side,side,false);
      paint.setColor(Math.round(trayOpacity*255)<<24|0xffffff);
      nativeCanvas.saveLayer(split,0,side,side,paint);
     }
     try{
      // An enlarged tray can cross the viewport edge. Keep its original
      // sampler bounds there, and leave group fades and the disc untouched.
      long trayStart=trace==null?0:System.nanoTime();
      boolean realTray=planes==null||trial.realTray();
      boolean trimTray=!closingForOrbit||fullPrint&&trayOpacity==1&&closing.scaleX()<=1;
      if(gatefold&&movingLid&&covered>0&&trimTray){
       nativeCanvas.save();
       try{
        clipHiddenTray(nativeCanvas,side,corner*(1-opacity),!closingForOrbit);
        if(realTray)tray(nativeCanvas,side,false);
       }finally{nativeCanvas.restore();}
      }else if(realTray&&(!flat||closingForOrbit||!drawFlatTray(nativeCanvas,side)))tray(nativeCanvas,side,covered==0);
      long discStart=trace!=null||(flat&&!closingForOrbit)?System.nanoTime():0;
      if(trace!=null)trace.tray=discStart-trayStart;
      // During entry, coveredTrayWidth only reports a full side once the
      // entire disc fits behind the guarded opaque print. During return
      // require a square, untilted cover with room for the rounded corners.
      // Keep disc identity live across track changes, even on the last
      // closing frame. The first exposed pixel takes the full draw path.
      boolean trimDisc=!closingForOrbit&&covered>side*(DISC_X+DISC_RADIUS)+3;
      boolean behindInsert=movingLid&&behindGlass>side*(DISC_X+DISC_RADIUS)+3&&!source.blankDisc();
      if((behindInsert||trimDisc||fullPrint&&covered>=side)&&(style==DiscSettings.Style.CD||style.vinyl())){
       if(planes!=null)trialFlags|=FrameTrace.HIDDEN_DISC;
       disc.coveredMount();
      }else{
       if(trimDisc){
        nativeCanvas.save();
        nativeCanvas.clipRect(Math.min(covered,side),0,side,side,false);
       }
       try{
        drawMountedDisc(scope,nativeCanvas,source,disc,coverLayer,side,aspect,angle,style,color,reelColor,
            movingLid?Math.max(covered,behindGlass):0);
       }finally{if(trimDisc)nativeCanvas.restore();}
      }
      if(discStart!=0){
       long elapsed=System.nanoTime()-discStart;
       if(flat&&!closingForOrbit)drawTiming.disc=elapsed;
       if(trace!=null)trace.disc=elapsed;
      }
      if(planes==null&&covered==0&&progress>.25f){
       boolean opaque=movingLid&&!flat&&!source.blankDisc()&&source.opaqueCover()
           &&(closingForOrbit||aspect==1f&&(coverLayer==null||coverLayer.tilt==CoverHover.Tilt.FLAT));
       if(opaque&&progress<.50f&&spineBehindPrint(side,closing,corner))swingPath|=CasePhaseTrace.COVERED;
       else{
        String label=JewelCaseBooklet.spineTitle(album,current);
        float visibility=ease((progress-.25f)/.29f);
        if(!opaque||progress>=.92f||!drawSwingSpine(nativeCanvas,side,label,visibility))
         spineTitle(nativeCanvas,side,label,visibility,closingForOrbit?intoViewer:null);
       }
      }
     }finally{if(trayOpacity<1)nativeCanvas.restore();}
    }
   }finally{compose.restore();}
  }
  long lidStart=trace==null?0:System.nanoTime();
  compose.save();
  try{
   boolean inside=progress>.5f;
   float light=gatefold?0:CaseLight.hinge(progress);
   // At full opening the hinge and inside mirror cancel exactly. Avoid the
   // residual perspective from sin(pi), especially on a spinning disc.
   if(!flat){
    compose.translate(pivot,side*.5f);
    PROJECT.invoke(compose,(Object)matrix);
    compose.translate(0,-side*.5f);
    if(inside){compose.scale(-1,1);compose.translate(-side,0);}
   }
   if(planes!=null){
    if(inside)trialInsert(scope,nativeCanvas,source,coverLayer,side,aspect,album,current,frame,showCover,
        controls,hasRear,showRear,page,pageSize,flat?PagePass.FLAT:closingForOrbit?PagePass.TRANSITION:PagePass.TURN,icons,scan,1);
    else trialFront(scope,nativeCanvas,source,closingForOrbit?null:coverLayer,side,aspect,false);
   }else if(closingForOrbit&&!inside){
    double yaw=-Math.PI*progress;
    var normal=new JewelCaseOrbit.Point(Math.sin(yaw),0,Math.cos(yaw));
    // Keep the original rectangle for small or nearly edge-on views,
    // and for every freely rotated panel outside this hinge transition.
    float projected=side*Math.min(closing.scaleX(),closing.scaleY());
    orbitFront(scope,nativeCanvas,source,side,aspect,JewelCaseOrbit.gloss(normal),normal,
        projected>=192&&normal.z()>.25?caseBand:null,side,light);
   }else{
    drawInsert(scope,nativeCanvas,source,coverLayer,side,aspect,corner,progress,album,current,frame,
        showCover,controls,hasRear,showRear,page,pageSize,
        flat?PagePass.FLAT:closingForOrbit?PagePass.TRANSITION:PagePass.TURN,inside,icons,scan,1,light);
   }
  }finally{compose.restore();}
  if(planes==null)lidEdge(nativeCanvas,side,pivot,progress);
  if(trace!=null)trace.lid=System.nanoTime()-lidStart;
 }

 private void drawMountedDisc(DrawScope scope,Canvas nativeCanvas,RootRenderer.Source source,RootRenderer.Disc disc,
     RootRenderer.CoverLayer coverLayer,float side,float aspect,float angle,DiscSettings.Style style,
     DiscSettings.VinylDye color,DiscSettings.ReelColor reelColor,float covered)throws Exception{
  if(trial==CaseTrial.G){
   // Paint after the real tray, through the same matrix and visibility gate
   // as the fitted disc. No local or generated disc image is drawn in G.
   planes.record(nativeCanvas,DISC_X*side,DISC_Y*side,.65f*side,.65f*side,angle);
   trialFlags|=FrameTrace.BLOCK_DISC;
   return;
  }
  if(trial.cdStudy()&&style==DiscSettings.Style.CD&&!source.blankDisc()){
   int pass=RootRenderer.paintTrialCd(scope,source,disc,ComposeHostBindings::path,aspect,
       side*DISC_X,side*DISC_Y,side*DISC_RADIUS,angle,finishes,coverLayer,trial);
   trialFlags|=pass;
   // Retain the original custom CD path. Generated study images have no
   // extra hub bitmap, glass strokes or case spindle in any of the three arms.
   if((pass&FrameTrace.CD_OTHER)!=0&&(pass&FrameTrace.DISC)!=0&&covered<=side*(DISC_X+Mount.CD.radius))
    discHub(nativeCanvas,side,Mount.CD);
   return;
  }
  if(trial.cdStudy())trialFlags|=FrameTrace.CD_OTHER;
  var face=RootRenderer.paintDiscFace(scope,source,disc,ComposeHostBindings::path,aspect,
      side*DISC_X,side*DISC_Y,side*DISC_RADIUS,angle,style,color,reelColor,finishes,coverLayer,covered,gatefold);
  if(face!=null){
   if(planes!=null)trialFlags|=FrameTrace.DISC;
   // A custom disc can replace the selected style. Test the actual mount.
   var mount=Mount.forFace(face);
   if(covered<=side*(DISC_X+mount.radius))discHub(nativeCanvas,side,mount);
  }
 }
 enum PagePass {
  FLAT, TURN, TRANSITION, INSPECT, SWING;
  boolean inViewer(){return this==INSPECT||this==SWING;}
  boolean canBuild(boolean first,boolean ready){
   // The orbit rotates a fixed-size page, so track changes can refresh its
   // texture once even though the texture is sampled through a perspective.
   return this==FLAT||inViewer()||this==TURN&&first&&ready;
  }
 }
 private void drawInsert(DrawScope scope,Canvas nativeCanvas,RootRenderer.Source source,RootRenderer.CoverLayer coverLayer,
     float side,float aspect,float corner,float progress,JewelCaseBooklet.Album album,MediaItem current,long frame,
     boolean showCover,SheetControls controls,boolean hasRear,boolean showRear,int page,int pageSize,
     PagePass pass,boolean inside,SheetIcons icons,BookletScans.View<Image> scan,float flatAmount,float light)throws Exception{
  var compose=scope.getDrawContext().getCanvas();
  boolean rear=inside&&hasRear&&showRear&&rearArtwork!=null;
  boolean booklet=inside&&!showCover&&!rear;
  if(booklet&&scan!=null&&scan.reading()){
   boolean solid=pass==PagePass.FLAT&&opacity==1;
   long scanStart=solid?System.nanoTime():0;
   Image printed=null;
   if(solid&&scan==readingView&&side==scanPaperSide){
    if(readingJob==null)readingRedrawn=true;
    else printed=readingJob.result.getNow(null);
   }
   if(printed!=null)nativeCanvas.drawImage(printed,0,0);
   else{
    boolean cached=solid&&drawScanPaper(nativeCanvas,side);
    if(!cached){
     if(solid||opacity==1&&paper!=null)lidRim(nativeCanvas,side,progress);
     else lidSurface(nativeCanvas,side,progress,0);
    }
    scanPrint(nativeCanvas,side,scan,flatAmount,solid,cached,solid);
   }
   bookletGlint(nativeCanvas,side,progress,light);
   if(solid)drawTiming.scan=System.nanoTime()-scanStart;
   clips(nativeCanvas,side);
   if(!pass.inViewer()){
    text(nativeCanvas,scan.label(),side,.075f,PAGE_TOP+.015f,.245f,.029f,0xffb8c5d3,false);
    drawFooter(nativeCanvas,side,album,page,pageSize,scan);
   }
   return;
  }
  if(scan==null&&scanPaper!=null)clearScanPaper();
  boolean cached=booklet&&drawBookletLayer(nativeCanvas,side,album,current,frame,page,pageSize,pass);
  if(cached&&pass.inViewer())hingePath|=CaseHingeTrace.INNER_CACHE;
  // A track change or resize during 360° viewing can leave the first
  // returning frames without a matching page. Draw the live rows immediately,
  // but skip glass and shadow passes behind their solid paper, just as for
  // a scanned insert. Keep a full draw near edge-on and in arbitrary 3D views.
  boolean rimOnly=inside&&booklet&&!cached&&movingLid&&opacity==1&&paper!=null
      &&side>=192&&progress>=.65f&&(pass==PagePass.TRANSITION||pass==PagePass.TURN);
  if(!inside&&gatefold&&!source.blankDisc()){
   // Match the flat host cover at the start and the printed orbit face at
   // the end. Keep the original fit and tilt for a non-square handoff.
   boolean full=aspect==1f&&(coverLayer==null||coverLayer.tilt==CoverHover.Tilt.FLAT);
   float radius=corner*(1-opacity);
   boolean opaque=full&&source.opaqueCover();
   boolean rounded=full&&radius>0&&coverLayer!=null;
   if(pass==PagePass.TURN&&full&&opaque)
    paperFace=radius==0?EntryTiming.PaperFace.PRINT:
        Math.round(255*opacity)==255?EntryTiming.PaperFace.RIM:EntryTiming.PaperFace.ROUND;
   if(!full||!opaque||radius>0){
    nativeCanvas.save();
    try{
     // Only the stock outside the rounded opaque artwork can show.
     float margin=0;
     if(full&&opaque&&side>=256&&radius>0&&radius<side*.12f){
      margin=radius+5;
      nativeCanvas.clipRect(margin,margin,side-margin,side-margin,ClipMode.DIFFERENCE,false);
     }
     nativeCanvas.scale(side,side);
     if(movingLid&&margin>0){
      ink(0xffffffff,0);
      if(!binding.board(nativeCanvas,paint,false,margin/side))board(nativeCanvas,false);
     }else wrappedBoard(nativeCanvas,false);
    }finally{nativeCanvas.restore();}
   }
   if(full&&radius==0){
    nativeCanvas.save();
    try{nativeCanvas.scale(side,side);printCover(scope,nativeCanvas,source,side);}
    finally{nativeCanvas.restore();}
   }else{
    if(movingLid&&rounded){
     printRadius[0]=Math.min(radius,side*.5f);
     nativeCanvas.save();
     try{
      nativeCanvas.clipRRect(0,0,side,side,printRadius,true);
      source.draw(scope,side,side);
      source.drawSleeveOverlay(scope,side,side);
     }finally{nativeCanvas.restore();}
    }else RootRenderer.paintCaseCover(scope,source,ComposeHostBindings::path,side,aspect,coverLayer,radius);
    nativeCanvas.save();
    try{
     nativeCanvas.scale(side,side);
     ink(0xffffffff,0);
     binding.print(nativeCanvas,paint);
    }finally{nativeCanvas.restore();}
   }
   return;
  }
  if(!inside&&gatefold){
   // A missing-cover placeholder stays centered on the unprinted stock.
   nativeCanvas.save();
   try{nativeCanvas.scale(side,side);wrappedBoard(nativeCanvas,false);}
   finally{nativeCanvas.restore();}
  }
  if(inside&&!cached){
   if(gatefold&&!booklet){
    nativeCanvas.save();
    try{nativeCanvas.scale(side,side);wrappedBoard(nativeCanvas,true);}
    finally{nativeCanvas.restore();}
   }else if(rimOnly)lidRim(nativeCanvas,side,progress);
   else lidSurface(nativeCanvas,side,progress,booklet?0:light);
  }
  if(booklet){
   bookletGlint(nativeCanvas,side,progress,light);
   drawTrackLines(nativeCanvas,cached?cachedTrackLines:
       booklet(nativeCanvas,side,album,current,frame,page,pageSize,rimOnly),pass);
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
  if(!inside){
   if(!gatefold)lidSurface(nativeCanvas,side,progress,light);
  }else if(!cached)clips(nativeCanvas,side);
  if(booklet){
   // Oblique poses can sample a fitted title. Keep flat pages,
   // stationary inspection, long titles and unfamiliar sources live.
   if(cached&&(pass==PagePass.SWING||!pass.inViewer()&&pass!=PagePass.FLAT&&progress<.70f)&&swingTitle!=null
       &&album!=null&&source.opaqueCover()&&swingTitle.matches(side,displayTitle(album.title()))){
    bookletMarquee.clear();
    swingTitle.draw(nativeCanvas,null);
    swingPath|=CasePhaseTrace.TITLE_PRINT;
   }else bookletTitle(nativeCanvas,side,album,hasRear);
   if(!pass.inViewer())drawFooter(nativeCanvas,side,album,page,pageSize,scan);
  }
  if(inside&&icons!=null)drawSheetIcons(scope,icons,side,hasRear,showCover,rear,controls);
 }
 // During a flat opening, a square printed lid expands vertically away
 // from the hinge. Leave four pixels for rounding and the host scale.
 // Bounds enclose the disc, both kinds of lettering and the paired rules.
 static float printedCoverWidth(float side,float corner,float[] m){
  if(side<256||m[0]<=0||m[3]>0)return 0;
  // The left/right cut is only applied to the mounted disc and type,
  // never to the tray itself. The corner cannot intersect their y range.
  float margin=Math.min(DISC_Y-DISC_RADIUS,1-DISC_Y-DISC_RADIUS);
  if(corner+4>=side*margin)return 0;
  float guard=4/side;
  float near=SPINE_CENTER-PaperLettering.WIDTH*.5f;
  if(guard>=near)return 0;
  float far=side*(1-guard);
  float end=m[0]*far/(1+m[3]*far)-4;
  if(end<=side*(SPINE_CENTER+PaperLettering.WIDTH*.5f))return 0;
  return end;
 }
 // Width measured from the hinge for which only the molded tray is
 // visible. Zero keeps all details. A full width skips the group fade.
 static float coveredTrayWidth(JewelCaseOrbit.Closing closing,float side,float[] transform){
  if(closing.progress()>=.46f||side<160)return 0;
  // The lid swings towards the viewer, expanding vertically about y=.5.
  // Test a rectangle inside the print, away from the rounded corners,
  // with guard pixels both before and after the viewer's scaling.
  float small=side*Math.min(closing.scaleX(),closing.scaleY());
  if(small<160)return 0;
  var insert=JewelCaseOrbit.INSERT;
  float guard=Math.max(2.5f/small,1/side+1.5f/small);
  float left=insert.left()+.001f,right=insert.right()-.001f;
  float x0=transform[0]*left/(1+transform[3]*side*left);
  float x1=transform[0]*right/(1+transform[3]*side*right);
  if(x0+guard>=Math.min(SPINE_LEFT+SPINE_PAPER_INSET,DISC_X-DISC_RADIUS)
      ||x1-guard<=SPINE_RIGHT-SPINE_PAPER_INSET
      ||insert.top()+.004f+guard>=Math.min(SPINE_TOP,DISC_Y-DISC_RADIUS)
      ||insert.bottom()-.004f-guard<=Math.max(SPINE_BOTTOM,DISC_Y+DISC_RADIUS))return 0;
  return x1-guard>DISC_X+DISC_RADIUS?side:side*(x1-guard);
 }
 private boolean fadeTrayRim(Canvas canvas,float side,float alpha,float split){
  canvas.save();
  try{
   // Both clips share one unrounded boundary and disable edge antialiasing.
   // No pixel is blended twice, even at fractional window scaling.
   if(split<side)canvas.clipRect(split,0,side,side,ClipMode.DIFFERENCE,false);
   canvas.scale(side,side);
   ink(Math.round(alpha*255)<<24|0xffffff,0);
   return material.drawTray(canvas,paint);
  }finally{canvas.restore();}
 }
 // The disc and spine have different bounds. Near the edge-on pose the
 // insert can cover the lettering even when the disc is already exposed.
 // Test the whole printed band with a device-space sampling guard. Never
 // suppress the visible edge of a translucent sleeve or a tilted cover.
 private boolean spineBehindPrint(float side,JewelCaseOrbit.Closing closing,float corner){
  if(side<240||matrix[0]<=0||matrix[3]>0)return false;
  float scale=closing==null?1:Math.min(closing.scaleX(),closing.scaleY());
  if(!(scale>0&&side*scale>=192))return false;
  float guard=2+2/scale;
  float inset=gatefold?0:closing!=null?JewelCaseOrbit.INSERT.left():.020f;
  if(closing==null&&corner>side*.10f)return false;
  float left=inset*side,right=side-left;
  float a=matrix[0]*left/(1+matrix[3]*left),b=matrix[0]*right/(1+matrix[3]*right);
  float half=gatefold?PaperLettering.WIDTH*.5f:SPINE_WIDTH*.5f;
  return a+guard<side*(SPINE_CENTER-half)&&b-guard>side*(SPINE_CENTER+half);
 }
 // Shared by the flat page, the latch transition and the 360° hinge.
 // Never disable the viewport, disc outline, hub or booklet clips here.
 private void subtractTrayRect(Canvas canvas,float left,float top,float right,float bottom){
  if(trial.skipTrayClip()){trialFlags|=FrameTrace.BYPASSED;return;}
  canvas.clipRect(left,top,right,bottom,ClipMode.DIFFERENCE,false);
  if(planes!=null)trialFlags|=FrameTrace.SUBTRACTED;
 }
 private float clipHiddenTray(Canvas c,float side,float corner,boolean printed){
  // Use the lid's own projection. It expands vertically about the middle,
  // so the unprojected y limits stay safely within the opaque print. Leave
  // the insert and corner clearances for plastic and the orbit transition.
  // Full-bleed paper has no insert margin. Retain the live corner radius
  // plus four pixels for sampling and the rounded host destination size.
  float inset=(printed?corner:.020f*side+Math.max(.007f*side,corner))+4;
  float far=side-inset;
  float left=matrix[0]*inset/(1+matrix[3]*inset)+2;
  float right=matrix[0]*far/(1+matrix[3]*far)-2;
  if(right<=left||far<=inset)return 0;
  subtractTrayRect(c,left,inset,right,far);
  // Coverage depends on the opaque lid, including in the no-clip control.
  // Require space for the filtered rim on all three other
  // sides. Leave the clear frame, spine, tray and custom disc untouched.
  float guard=4+side*DISC_RADIUS*.02f;
  if(left+guard>=side*(DISC_X-DISC_RADIUS)||inset+guard>=side*(DISC_Y-DISC_RADIUS)
      ||far-guard<=side*(DISC_Y+DISC_RADIUS))return 0;
  return Math.max(0,right-3);
 }

 private static void drawSheetIcons(DrawScope scope,SheetIcons icons,float side,
     boolean hasRear,boolean cover,boolean rear,SheetControls controls){
  float size=SHEET_ICON_SIZE*side,y=TOGGLE_CENTER_Y*side;
  Sheet sheet=rear?Sheet.REAR:cover?Sheet.COVER:Sheet.TRACKS;
  sheet.right().draw(scope,icons,hintCenterX(false)*side,y,size,controls.cover());
  if(hasRear)sheet.left().draw(scope,icons,hintCenterX(true)*side,y,size,controls.back());
 }

 // Keep the footer outside the printed-page cache. An insert becoming
 // available changes only the center glyph, never the track raster.
 private void drawFooter(Canvas c,float side,JewelCaseBooklet.Album album,int page,int capacity,
     BookletScans.View<Image> scan){
  if(Footer.paged(album,capacity,scan)){
   footerGlyph(c,side,Footer.PREVIOUS.center,material.previous,Footer.PREVIOUS.enabled(album,page,capacity,scan));
   footerGlyph(c,side,Footer.NEXT.center,material.next,Footer.NEXT.enabled(album,page,capacity,scan));
  }
  if(scan!=null)footerGlyph(c,side,Footer.BOOKLET.center,scan.reading()?material.tracks:material.book,true);
  if(scan!=null&&scan.reading())
   footerGlyph(c,side,LENS_CENTER,scan.focus().enlarged()?material.fit:material.magnify,true);
 }
 private void footerGlyph(Canvas c,float side,float center,Path glyph,boolean enabled){
  float size=PAGE_H*side*.66f;
  c.save();
  try{
   c.translate(center*side-size*.5f,(PAGE_TOP+PAGE_H*.5f)*side-size*.5f);
   c.scale(size/24f,size/24f);
   ink(enabled?0xfff1f5fa:0xff71808e,0);
   c.drawPath(glyph,paint);
  }finally{c.restore();}
 }

 record BookletLayerKey(float side,JewelCaseBooklet.Album album,String song,long frame,int page,int pageSize) {
  static boolean fits(float side){return side>0&&side<=1200;}
 }
 private static Surface paperSurface(float side){
  return Surface.Companion.makeRasterN32Premul((int)Math.ceil(side*1.003f)+1,(int)Math.ceil(side)+1);
 }
 private void printPage(Surface surface,float side,JewelCaseBooklet.Album album,MediaItem item,
     long frame,int page,int pageSize)throws Exception{
  var layer=surface.getCanvas();
  layer.clear(0);
  if(!trial.projected())lidRim(layer,side,1);
  cachedTrackLines=booklet(layer,side,album,item,frame,page,pageSize,false);
 }
 // A solid insert hides the center of the glass even on a moving lid.
 // Retain a guard around its rounded edges and the antialiased border.
 private void lidRim(Canvas layer,float side,float progress){
  layer.save();
  try{
   float inset=side*(PAPER_INSET+.008f)+2;
   if(side>2*inset)layer.clipRect(inset,inset,side-inset,side-inset,ClipMode.DIFFERENCE,false);
   // Shared booklet and scanned-page pixels never retain a transient beam.
   lidSurface(layer,side,progress,0);
  }finally{layer.restore();}
 }
 private Image finishPage(Surface surface,float side){
  // The shared fitting sprites belong to the live renderer, never the worker.
  if(!trial.projected())clips(surface.getCanvas(),side);
  return surface.makeImageSnapshot();
 }

 // One private CPU surface per opening. The worker never touches a live canvas,
 // Compose state, a GPU-backed image, or the active renderer's native objects.
 private record Opening(BookletLayerKey key,Surface paper,JewelCaseRenderer draft) implements AutoCloseable {
  @Override public void close(){try{paper.close();}finally{draft.close();}}
 }
 boolean needsOpening(){return openingStatus==Prep.NONE&&bookletLayerKey==null;}
 String openingStatus(){return openingStatus.name();}
 void prepareOpening(float side,float orbitSize,JewelCaseBooklet.Album album,MediaItem item,
     long frame,int page,int count,Executor worker){
  if(album==null||item==null||!BookletLayerKey.fits(side)||!needsOpening())return;
  var key=new BookletLayerKey(side,album,item.getPath(),frame,page,count);
  var result=new CompletableFuture<Opening>();
  opening=result;
  openingStatus=Prep.QUEUED;
  // Workers receive only the stock, sampling choice and immutable colours. No live canvas, fitting or image crosses threads.
  var stock=packaging;boolean rows=profiled,prints=fastSwing();
  var mode=trial;
  var colors=spineColors;
  try{worker.execute(()->printOpening(result,key,item,orbitSize,stock,rows,prints,mode,colors));}
  catch(RuntimeException unavailable){result.complete(null);}
 }
 private static void printOpening(CompletableFuture<Opening> result,BookletLayerKey key,MediaItem item,float orbitSize,
     DiscSettings.Packaging stock,boolean rows,boolean prints,CaseTrial mode,SpinePalette colors){
  if(result.isDone())return;
  JewelCaseRenderer draft=null;
  Surface surface=null;
  try{
   float side=key.side();
   // The draft owns its private paper margin. No live fitting is shared.
   draft=new JewelCaseRenderer(null,false,stock,rows,prints);
   draft.spineColors=colors;
   draft.trial=mode; // The worker must not bake a glass rim into an E/F page.
   surface=paperSurface(side);
   String title=key.album().title();
   var canvas=surface.getCanvas();
   // Shape both spine sizes before the paper clears this private surface.
   // The live marquee timers start only when the user actually sees the title.
   draft.spineTitle(canvas,side,title,1);
   if(result.isDone())return;
   draft.bookletTitle(canvas,side,key.album(),false);
   if(prints&&!result.isDone())draft.prepareSwingPrints(side,key.album());
   draft.typeset(ORBIT_LABEL);
   draft.prepareOrbitSpine(side,title);
   if(orbitSize>0)draft.prepareShadow(JewelCaseOrbit.latchedPanels(),orbitSize,side);
   if(result.isDone())return;
   draft.printPage(surface,side,key.album(),item,key.frame(),key.page(),key.pageSize());
   // Use the private renderer and its own paint. Warm the two small
   // latch masks only after the booklet itself has been painted.
   if(draft.shadowPaths!=null&&!result.isDone()){
    if(draft.contact!=null)draft.rasterContact();
    if(!result.isDone())draft.rasterPaperShade();
    if(!result.isDone())draft.reserveMovingShade(orbitSize);
   }
   if(result.complete(new Opening(key,surface,draft))){surface=null;draft=null;}
  }catch(Exception|LinkageError unavailable){
   result.complete(null); // Live drawing remains available.
  }finally{
   if(surface!=null)surface.close();
   if(draft!=null)draft.close();
  }
 }
 // First visible paper is the deadline. complete(null) races publication, never
 // waits, and leaves exactly one owner to release a late or unused result.
 private Opening takeOpening(){
  var job=opening;
  opening=null;
  job.complete(null);
  return job.getNow(null);
 }
 private void acceptOpening(float side,JewelCaseBooklet.Album album,MediaItem item,long frame,
     int page,int count,boolean deadline){
  boolean ready=opening.isDone();
  if(!ready&&!deadline)return;
  try(var prepared=takeOpening()){
   if(prepared==null){openingStatus=ready?Prep.FALLBACK:Prep.LATE;return;}
   var key=prepared.key();
   if(bookletLayerKey!=null||key.album()!=album||item==null||key.side()!=side||key.page()!=page||
      key.pageSize()!=count||key.frame()!=frame||!java.util.Objects.equals(key.song(),item.getPath())){
    openingStatus=Prep.STALE;return;
   }
   var layer=finishPage(prepared.paper(),side);
   if(layer==null){openingStatus=Prep.FALLBACK;return;}
   var draft=prepared.draft();
   var previous=type;type=draft.type;draft.type=previous;
   releaseSwingPrints();
   // A new front may arrive before this job. Reuse the neutral page, but
   // never flash the wrong ink on the moving lid.
   if(draft.spineColors.ink()==spineColors.ink()){
    swingSpine=draft.swingSpine;draft.swingSpine=null;
   }
   swingTitle=draft.swingTitle;draft.swingTitle=null;
   sourceTitle=draft.sourceTitle;printedTitle=draft.printedTitle;titleCells=draft.titleCells;
   spineLayout=draft.spineLayout;outerSpineLayout=draft.outerSpineLayout;
   warmCell=draft.spineColors.ink()==spineColors.ink()?draft.warmCell:0;
   if(contactStrip==null&&draft.contactStrip!=null){
    contactStrip=draft.contactStrip;draft.contactStrip=null;
    contactTried=true;
   }
   if(shadowPaths==null&&orbitBlur==null){
    // Transfer ownership together with the projection. A stale draft,
    // cancellation or non-matching size never contributes a mask.
    if(draft.paperShade!=null){
     preparedShade=draft.paperShade;draft.paperShade=null;
     shadeLeft=draft.shadeLeft;shadeTop=draft.shadeTop;shadeStep=draft.shadeStep;
    }
    if(movingShade==null){
     movingShade=draft.movingShade;draft.movingShade=null;
    }
    shadowPaths=draft.shadowPaths;draft.shadowPaths=null;
    orbitBlur=draft.orbitBlur;orbitBlurSigma=draft.orbitBlurSigma;draft.orbitBlur=null;
   }
   cachedTrackLines=draft.cachedTrackLines;
   bookletLayer=layer;bookletLayerKey=key;bookletLayerAttempted=true;
   openingStatus=Prep.READY;
  }catch(RuntimeException|LinkageError unavailable){openingStatus=Prep.FALLBACK;}
 }
 private boolean drawBookletLayer(Canvas canvas,float side,JewelCaseBooklet.Album album,MediaItem item,
     long frame,int page,int pageSize,PagePass pass){
  if(!BookletLayerKey.fits(side))return false;
  var key=new BookletLayerKey(side,album,item==null?null:item.getPath(),frame,page,pageSize);
  // Build the first complete page when it turns into view. During a turn,
  // resize or track changes fall back to live drawing until the lid settles.
  if(!key.equals(bookletLayerKey)){
   if(!pass.canBuild(bookletLayerKey==null,album!=null))return false;
   clearBookletLayer();
   bookletLayerKey=key;
   bookletLayerAttempted=false;
  }
  // Draw a changed page through the same raster path as a steady page so
  // switching tracks cannot change edge or text sampling for a frame.
  if(bookletLayer==null){
   if(bookletLayerAttempted)return false;
   bookletLayerAttempted=true;
   try(var surface=paperSurface(side)){
    printPage(surface,side,album,item,frame,page,pageSize);
    bookletLayer=finishPage(surface,side);
   }catch(Exception|LinkageError unavailable){
    return false;
   }
  }
  canvas.drawImageRect(bookletLayer,0,0,bookletLayer.getWidth(),bookletLayer.getHeight(),
      0,0,bookletLayer.getWidth(),bookletLayer.getHeight(),
      pass==PagePass.FLAT?SamplingMode.Companion.getDEFAULT():SamplingMode.Companion.getLINEAR(),null,false);
  return true;
 }
 private void clearBookletLayer(){
  cachedTrackLines=List.of();
  if(bookletLayer!=null){bookletLayer.close();bookletLayer=null;}
 }
 // When the board changes aspect, a rounded gradient under the last
 // few degrees of travel can select a separate shader. Reuse a narrow,
 // transparent strip of that same shadow across every aspect and fade.
 private Image contactStrip;
 private boolean contactTried;
 private void rasterContact(){
  if(!contactTried){
   contactTried=true;
   try(var surface=Surface.Companion.makeRasterN32Premul(1024,64)){
    var mask=surface.getCanvas();
    mask.clear(0);
    mask.translate(0,-990);
    mask.scale(1024,1024);
    tinted(mask,.016f,.968f,.995f,1.026f,.025f,contact,1);
    contactStrip=surface.makeImageSnapshot();
   }catch(RuntimeException|LinkageError ignored){/* Keep the vector fallback. */}
  }
 }
 private boolean paperContact(Canvas c,float strength){
  rasterContact();
  if(contactStrip==null)return false;
  ink(Math.round(255*.76f*strength)<<24|0xffffff,0);
  c.drawImageRect(contactStrip,0,0,1024,64,0,990f/1024,1,1054f/1024,
      SamplingMode.Companion.getLINEAR(),paint,true);
  return true;
 }
 private void contactShadow(Canvas c,float side,float pivot,float progress,float strength){
  if(contact==null||strength<=0)return;
  c.save();
  try{
   c.translate(pivot,0);
   c.scale(side,side);
   if(progress>=.18f||strength>=1||opacity!=1||!paperContact(c,strength))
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
   if(gatefold){
    ink(0xffffffff,0);
    if(!binding.lip(c,paint,-depth*.45f,top,depth*.55f,bottom))
     plate(c,-depth*.45f,top,depth*.55f,bottom,.001f,0xffded1b6);
    return;
   }
   plate(c,-depth*.45f,top,depth*.55f,bottom,depth*.36f,0xc839444f);
   line(c,-depth*.24f,top+.006f,-depth*.24f,bottom-.010f,depth*.22f,0xa6e0e7ec);
   line(c,depth*.43f,top+.017f,depth*.43f,bottom-.015f,depth*.13f,0x9a111721);
  }finally{c.restore();}
 }
 // Only prepare after two idle polls at the same size. The source contains
 // no album data, so changing the track, page or disc cannot invalidate it.
 void prepareTray(float side,Executor worker){
  if(side!=traySide){
   discard(flatTray);
   flatTray=null;
   traySide=side;
   return;
  }
  if(flatTray!=null||material==null||!BookletLayerKey.fits(side))return;
  var result=new CompletableFuture<Image>();
  flatTray=result;
  var sprites=material;
  try{
   worker.execute(()->{
    if(result.isDone())return;
    try{
     var image=sprites.sampleTray(side);
     if(!result.complete(image)&&image!=null)image.close();
    }catch(RuntimeException|LinkageError unavailable){result.complete(null);}
   });
  }catch(RuntimeException unavailable){result.complete(null);}
 }
 private boolean drawFlatTray(Canvas c,float side){
  if(flatTray==null||side!=traySide)return false;
  var image=flatTray.getNow(null);
  if(image==null)return false;
  c.drawImage(image,(int)side-side,0);
  if(planes!=null)trialFlags|=FrameTrace.TRAY;
  c.save();
  try{c.scale(side,side);trayBinding(c,true);}finally{c.restore();}
  return true;
 }
 private void tray(Canvas c,float side,boolean showSpine){
  if(planes!=null)trialFlags|=FrameTrace.TRAY;
  c.save();
  try{
   c.scale(side,side);
   ink(0xffffffff,0);
   if(!material.drawTray(c,paint)){
    if(gatefold){
     board(c,false);
     plate(c,.071f,.010f,.991f,.990f,.002f,0xff25403f);
     circle(c,DISC_X,DISC_Y,.451f,0xff152423,0);
     trayBinding(c,showSpine);
     return;
    }
    tinted(c,.005f,.004f,.994f,.990f,.013f,tray,1);
    ClearRim.bevel(c,paint,opacity,.006f,.004f,.993f,.991f);
    circle(c,DISC_X,DISC_Y,.453f,0xff192027,0);
    arc(c,DISC_X,DISC_Y,.458f,18,150,.003f,0xff58636c);
    plate(c,SPINE_LEFT,SPINE_TOP,SPINE_RIGHT,SPINE_BOTTOM,.004f,0xff303337);
    line(c,SPINE_LEFT+.001f,SPINE_TOP+.004f,SPINE_LEFT+.001f,SPINE_BOTTOM-.004f,.0017f,0xff242629);
    line(c,SPINE_RIGHT-.001f,SPINE_TOP+.004f,SPINE_RIGHT-.001f,SPINE_BOTTOM-.004f,.0017f,0xff55595c);
    for(float y:HINGES)plate(c,.010f,y,.043f,y+.066f,.006f,0xff53606a);
   }
   trayBinding(c,showSpine);
  }finally{c.restore();}
 }
 private void washSpine(Canvas c,float left,float top,float right,float bottom){
  if(spineColors.wash()==0)return;
  ink(spineColors.wash(),0);
  c.drawRect(left,top,right,bottom,paint);
 }
 private void trayBinding(Canvas c,boolean showSpine){
  // The gatefold has the paper built into its tray. Tint the exposed band
  // between its folded joint and the raised mount, including the shoulders
  // beyond the title clip. A prepared tray stays album-independent.
  if(gatefold)washSpine(c,.013f,.018f,.064f,.982f);
  if(showSpine)spinePaper(c);
 }
 private void spinePaper(Canvas c){
  float left=SPINE_LEFT+SPINE_PAPER_INSET,right=SPINE_RIGHT-SPINE_PAPER_INSET;
  float top=SPINE_TOP+SPINE_PAPER_INSET,bottom=SPINE_BOTTOM-SPINE_PAPER_INSET;
  ink(0xffffffff,0);
  // On card stock the rules and title are printed directly on the binding.
  if(!gatefold&&!material.drawSpine(c,paint,left,top,right,bottom))
   plate(c,left,top,right,bottom,.0015f,0xffe7dcc0);
  if(!gatefold)washSpine(c,left,top,right,bottom);
  spineRules(c,left,top,right,bottom,.0035f);
 }
 private void spineRules(Canvas c,float left,float top,float right,float bottom,float margin){
  for(float inset:SPINE_RULE_INSETS){
   line(c,left+margin,top+inset,right-margin,top+inset,.00165f,spineColors.rule());
   line(c,left+margin,bottom-inset,right-margin,bottom-inset,.00165f,spineColors.rule());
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
 // The first translucent spine coincides with the edge-on lid on entry.
 // On the profiled D3D path, paint the letters together at their final pixel
 // positions, then fade one image. Do not tint each glyph or resample a
 // cached title. The live canvas keeps its original clip and parent matrix.
 private boolean fadeSpine(Canvas c,String title,float side,float width,float step,
     float left,float top,float right,float bottom,float visibility){
  var m=TransferTransform.aligned(c);
  if(m==null)return false;
  float x=(float)Math.floor(m[2]+m[0]*left)-1,y=(float)Math.floor(m[5]+m[4]*top)-1;
  int w=(int)(Math.ceil(m[2]+m[0]*right)-x+1),h=(int)(Math.ceil(m[5]+m[4]*bottom)-y+1);
  // A strip is local to this recorded pose. At most 256 KiB of RGBA.
  if(w<=0||h<=0||(long)w*h>65536)return false;
  try(var strip=Surface.Companion.makeRasterN32Premul(w,h)){
   var canvas=strip.getCanvas();
   canvas.clear(0);
   // Round the projected centre first, just as on the parent canvas.
   // Subtracting the strip offset earlier can shift a long run by one pixel.
   canvas.translate((m[2]+m[0]*((left+right)*.5f))-x,(m[5]+m[4]*((top+bottom)*.5f))-y);
   canvas.scale(m[0],m[4]);
   spineLayout=printSpineTitle(canvas,title,width,side*SPINE_LENGTH,step,spineLayout,spineMarquee);
   try(var print=strip.makeImageSnapshot()){
    ink(Math.round(visibility*255)<<24|0xffffff,0);
    c.save();
    try{c.resetMatrix();c.drawImage(print,x,y,paint);}finally{c.restore();}
   }
   return true;
  }catch(Exception|LinkageError unavailable){return false;}
 }
 // The artwork, record and moving glare never enter these strips. Only
 // unmoving, fully fitted lines of type are safe to prepare. Transparent
 // margins protect the letters under bilinear sampling in perspective.
 private record SwingPrint(String title,float side,Image image,int x,int y,int sampling) implements AutoCloseable {
  boolean matches(float size,String text){return side==size&&title.equals(text);}
  @Override public void close(){image.close();}
  void draw(Canvas c,Paint p){
   float w=image.getWidth(),h=image.getHeight();
   c.drawImageRect(image,0,0,w,h,x,y,x+w/sampling,y+h/sampling,SamplingMode.Companion.getLINEAR(),p,false);
  }
 }
 private SwingPrint swingSpine,swingTitle;
 private boolean drawSwingSpine(Canvas c,float side,String label,float visibility){
  if(swingSpine==null||!swingSpine.matches(side,displayTitle(label)))return false;
  spineMarquee.clear();
  ink(Math.round(visibility*255)<<24|0xffffff,0);
  swingSpine.draw(c,paint);
  swingPath|=CasePhaseTrace.SPINE_PRINT;
  return true;
 }
 private void releaseSwingPrints(){
  if(swingSpine!=null){swingSpine.close();swingSpine=null;}
  if(swingTitle!=null){swingTitle.close();swingTitle=null;}
 }
 // Called only on the private opening draft. Never allocate a title
 // surface or block for one when the UI reaches the hinge.
 private void prepareSwingPrints(float side,JewelCaseBooklet.Album album){
  // Bound ink storage to 96K pixels per strip. At small and medium
  // sizes double the sampling grid to keep the original stroke weight.
  if(side<240||side>1200)return;
  String title=displayTitle(album.title());
  if(title.isBlank())return;
  try{
   if(spineLayout!=null&&spineLayout.title().equals(title)&&spineLayout.run()<=side*SPINE_LENGTH){
    float width=spineLayout.width();
    int x=(int)Math.floor(side*SPINE_CENTER-width*.5f)-2,y=(int)Math.floor(side*(SPINE_TOP+SPINE_END_INSET))-2;
    int w=(int)Math.ceil(width)+5,h=(int)Math.ceil(side*SPINE_LENGTH)+5;
    int samples=(long)w*h<=24576?2:1;
    try(var strip=Surface.Companion.makeRasterN32Premul(w*samples,h*samples)){
     var c=strip.getCanvas();c.clear(0);c.scale(samples,samples);c.translate(-x,-y);
     spineTitle(c,side,title,1);
     swingSpine=new SwingPrint(title,side,strip.makeImageSnapshot(),x,y,samples);
    }
   }
   float size=Math.round(TITLE_SIZE*side*4)/4f;
   var text=typeset(new Text(title,size,0,0,0xfff5f7fc,Alignment.LEFT,Lettering.BOOKLET_TITLE));
   // Fit even the narrower layout with both image buttons. A long
   // title must always retain its real scroll clock and live clipping.
   float limit=(Math.min(.803f,REAR_TOGGLE_X-.009f)-TITLE_LEFT)*side;
   if(!(text.width()>0&&text.width()+size*.2f<=limit))return;
   int x=(int)Math.floor(side*TITLE_LEFT)-2,y=(int)Math.floor(side*TITLE_TOP)-2;
   int w=(int)Math.ceil(text.width()+size*.2f)+5,h=(int)Math.ceil(text.height())+5;
   if(w<5||h<5||(long)w*h>98304)return;
   int samples=(long)w*h<=24576?2:1;
   try(var strip=Surface.Companion.makeRasterN32Premul(w*samples,h*samples)){
    var c=strip.getCanvas();c.clear(0);c.scale(samples,samples);c.translate(-x,-y);
    bookletTitle(c,side,album,true);
    swingTitle=new SwingPrint(title,side,strip.makeImageSnapshot(),x,y,samples);
   }
  }catch(Exception|LinkageError unavailable){releaseSwingPrints();}
 }
 private void spineTitle(Canvas c,float side,String title,float visibility)throws Exception{
  spineTitle(c,side,title,visibility,null);
 }
 private void spineTitle(Canvas c,float side,String title,float visibility,CasePhaseTrace intoViewer)throws Exception{
  if(visibility<=0)return;
  title=displayTitle(title);
  if(title.isBlank())return;
  c.save();
  try{
   // Leave the continuous Latin or mixed line at the original size.
   boolean large=gatefold&&!spineCells(title).isEmpty();
   float width=side*(large?PaperLettering.WIDTH:SPINE_WIDTH);
   float step=side*(large?PaperLettering.STEP:SPINE_STEP);
   float left=large?side*SPINE_CENTER-width*.5f:side*(SPINE_LEFT+SPINE_GUTTER);
   float right=large?left+width:side*(SPINE_RIGHT-SPINE_GUTTER);
   float top=side*(SPINE_TOP+SPINE_END_INSET),bottom=side*(SPINE_BOTTOM-SPINE_END_INSET);
   c.clipRect(left,top,right,bottom,false);
   if(visibility<1){
    if(intoViewer!=null){
     boolean strip=profiled&&fadeSpine(c,title,side,width,step,left,top,right,bottom,visibility);
     intoViewer.spine(strip);
     if(strip)return;
    }
    ink(Math.round(visibility*255)<<24|0xffffff,0);
    c.saveLayer(left,top,right,bottom,paint);
   }
   try{
    c.translate((left+right)*.5f,(top+bottom)*.5f);
    spineLayout=printSpineTitle(c,title,width,side*SPINE_LENGTH,step,spineLayout,spineMarquee);
   }finally{if(visibility<1)c.restore();}
  }finally{c.restore();}
 }
 private SpineLayout printSpineTitle(Canvas c,String title,float width,float length,float maxStep,
     SpineLayout spineLayout,Marquee spineMarquee)throws Exception{
  if(spineLayout==null||!title.equals(spineLayout.title())||width!=spineLayout.width()||length!=spineLayout.length())
   spineLayout=layoutSpine(title,width,length,maxStep);
  // Keep shaping and the clock in page units. The projected width must
  // never enter the paragraph cache key or restart an overflowing title.
  float run=spineLayout.run(),limit=.5f*length;
  if(run<=2*limit+.01f){
   spineMarquee.clear();
   paintSpineCells(c,spineLayout,-run*.5f,limit);
  }else{
   float gap=Math.max(2*width,.10f*length);
   float start=-limit-scroll(spineMarquee,title,length,run,gap,width*2.15f);
   paintSpineCells(c,spineLayout,start,limit);
   if(start+run+gap<limit)paintSpineCells(c,spineLayout,start+run+gap,limit);
  }
  return spineLayout;
 }
 private SpineLayout layoutSpine(String title,float width,float length,float maxStep)throws Exception{
  var cells=spineCells(title);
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
 private void paintSpineCells(Canvas c,SpineLayout layout,float start,float limit)throws Exception{
  float width=layout.width(),step=layout.step();
  var letters=gatefold&&!layout.parts().getFirst().rotated()?type.selectPaperFace(layout.title()):null;
  for(var part:layout.parts()){
   if(start>=limit)break;
   float end=start+part.advance(),y=(start+end)*.5f;
   String glyph=part.value();
   if(end> -limit&&!glyph.isBlank()){
    if(glyph.equals(VERTICAL_DASH)){
     float halfLength=Math.min(step*.36f,width*.44f);
     line(c,0,y-halfLength,0,y+halfLength,Math.max(.8f,width*.085f),spineColors.ink());
    }else if(part.rotated()){
     var text=latinSpineText(glyph,width);
     c.save();
     try{
      c.translate(0,y);
      c.rotate(90);
      paintSpineText(c,text,-text.width()*text.scale()*.5f,0);
     }finally{c.restore();}
    }else{
     if(letters!=null){
      ink(spineColors==SpinePalette.STOCK?letters.inkColor():spineColors.ink(),0);
      if(letters.draw(c,paint,glyph,width,step,y)){start=end;continue;}
     }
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
  return typeset(new Text(value,size,width,height,spineColors.ink(),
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
  String text=displayText(title).strip();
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
 // Normalized paper panels share the original hinge and print rectangle.
 // Front and back bind on opposite edges. The scores stay outside the artwork.
 private void wrappedBoard(Canvas c,boolean bindRight){
  ink(0xffffffff,0);
  if(!binding.board(c,paint,bindRight))board(c,bindRight);
 }
 private void board(Canvas c,boolean bindRight){
  if(rearPaper!=null)tinted(c,0,0,1,1,.003f,rearPaper,1);
  else plate(c,0,0,1,1,.003f,0xffddc39a);
  float fold=bindRight?.991f:.009f;
  line(c,fold,.001f,fold,.999f,.006f,0x77805430);
  line(c,fold+.0035f,.001f,fold+.0035f,.999f,.0018f,0xcffff2cc);
  strokeBox(c,.0015f,.0015f,.9985f,.9985f,.002f,.0023f,0x94684329);
 }
 private void mattePrint(Canvas c,JewelCaseOrbit.Insert insert,JewelCaseOrbit.Point normal){
  // Keep contrast in dark scans. The exposed binding gets a stronger falloff.
  plate(c,0,0,1,1,0,PaperBinding.shade(normal,.46f));
  strokeBox(c,insert.left(),insert.top(),insert.right(),insert.bottom(),.003f,.0017f,0x48291e15);
 }
 private void embossedBack(Canvas c,float gloss){
  // Shallow blind impression: the two sides of the same groove catch
  // different amounts of light. The center is left unprinted.
  strokeBox(c,.0415f,.039f,.9515f,.965f,.004f,.0026f,0xb5fffaf0);
  strokeBox(c,.040f,.037f,.950f,.963f,.004f,.0026f,0x54604a32);
  c.save();
  try{
   c.translate(.5f,.5f);
   c.scale(1,1/JewelCaseOrbit.HEIGHT);
   c.translate(.0023f,.0028f);
   recordMark(c,0xedfffdf3);
   c.translate(-.0023f,-.0028f);
   recordMark(c,Math.round(112+45*gloss)<<24|0x675841);
  }finally{c.restore();}
 }
 private void recordMark(Canvas c,int shade){
  circle(c,0,0,.123f,shade,.0035f);
  circle(c,0,0,.114f,shade,.0016f);
  circle(c,0,0,.048f,shade,.0035f);
  circle(c,0,0,.009f,shade,0);
  for(int i=0;i<5;i++){
   float r=.062f+i*.010f;
   arc(c,0,0,r,16,58,.0025f,shade);
   arc(c,0,0,r,196,58,.0025f,shade);
  }
 }
 // A shared page is always printed without a transient reflection. The
 // narrow exposed lip uses one draw in both cached and live views, outside
 // the paper inset. No extra page, clip mask or reprint on a light change.
 private void bookletGlint(Canvas c,float side,float progress,float light){
  if(glare==null||light<=0)return;
  float shift=glareOffset(progress);
  c.save();
  try{
   c.scale(side,side);c.translate(shift,0);
   tinted(c,.016f-shift,.011f,.984f-shift,.025f,.004f,glare,.60f*light);
  }finally{c.restore();}
 }
 /** On the inside this is drawn before the paper, so reflected light can only cross exposed plastic. */
 private void lidSurface(Canvas c,float side,float progress,float light){
  c.save();
  try{
   c.scale(side,side);
   if(gatefold){board(c,true);return;}
   tinted(c,.004f,.003f,.996f,.995f,.011f,acrylic,.78f);
   if(glare!=null&&light>0){
    c.save();
    try{
     c.clipRRect(RRect.Companion.makeXYWH(.009f,.007f,.982f,.982f,.010f),true);
     c.translate(glareOffset(progress),0);
     if(lidLight!=null&&progress<=.5f)drawBeam(c,lidLight,.60f*light);
     else if(lidBand!=null&&side>=192&&progress<.42f)drawHighlight(c,lidBand,glare,.60f*light);
     else tinted(c,-.28f,0,1.28f,1,0,glare,.60f*light);
    }finally{c.restore();}
   }
   if(progress<=.5f&&rimReady()&&material.lid.pageRim.draw(c,paint,side,opacity))rimDrawn=true;
   else ClearRim.page(c,paint,opacity);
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
  if(gatefold)return;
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
 // Constrain shaping work before splitting characters or creating native
 // paragraphs. Never change the lookup key, player metadata or CUE identity.
 static final int TEXT_LIMIT=1024;
 static String displayText(String value){
  if(value==null)return "";
  if(value.length()<=TEXT_LIMIT)return value;
  // Bound the iterator's input too. Keep a complete grapheme before the ellipsis.
  var iterator=BreakIterator.getCharacterInstance(Locale.ROOT);
  iterator.setText(value.substring(0,Math.min(value.length(),TEXT_LIMIT+2)));
  int end=iterator.preceding(TEXT_LIMIT);
  return value.substring(0,Math.max(0,end))+"…";
 }
 private String displayTitle(String raw){
  if(printedTitle==null||sourceTitle!=raw){
   sourceTitle=raw;
   String next=oneLineTitle(displayText(raw));
   if(!next.equals(printedTitle)){printedTitle=next;titleCells=null;}
  }
  return printedTitle;
 }
 private List<String> spineCells(String title){
  if(titleCells==null)titleCells=verticalSpineCells(title);
  return titleCells;
 }
 private static String oneLineTitle(String title){
  return title.replace('\r',' ').replace('\n',' ').replace(' ',' ').replace(' ',' ');
 }
 private void bookletTitle(Canvas c,float side,JewelCaseBooklet.Album album,boolean hasRear)throws Exception{
  if(album==null)return;
  String title=displayTitle(album.title());
  if(title.isBlank())return;
  float right=hasRear?REAR_TOGGLE_X-.009f:.803f;
  float x=TITLE_LEFT*side,y=TITLE_TOP*side,extent=(right-TITLE_LEFT)*side;
  if(extent<=0)return;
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
 // Compensate for the 360° case's physical height before the perspective transform.
 static float scanHeight(float flat){return JewelCaseOrbit.HEIGHT+(1-JewelCaseOrbit.HEIGHT)*flat;}
 static float scanRoom(float flat){return SCAN_WIDTH-.085f*flat;}
 static float scanScale(int width,int height,float flat){
  return Math.min(SCAN_WIDTH/width,scanRoom(flat)*scanHeight(flat)/height);
 }
 // Prepare the empty paper independently of the page. It stays reusable
 // across zooms, drags and page changes.
 void prepareScanPaper(float side,Executor worker){
  if(planes!=null)return; // Projected scans never use the glass-backed composite.
  if(side==scanPaperSide&&scanPaper!=null)return;
  clearScanPaper();
  if(!BookletLayerKey.fits(side))return;
  var result=new CompletableFuture<Image>();
  scanPaperSide=side;
  scanPaper=result;
  var stock=packaging;boolean rows=profiled;
  try{worker.execute(()->printScanPaper(result,side,stock,rows));}
  catch(RuntimeException unavailable){result.complete(null);}
 }
 private static void printScanPaper(CompletableFuture<Image> result,float side,DiscSettings.Packaging stock,boolean rows){
  if(result.isDone())return;
  try(var draft=new JewelCaseRenderer(null,false,stock,rows,false);var surface=paperSurface(side)){
   var layer=surface.getCanvas();
   layer.clear(0);
   draft.lidRim(layer,side,1);
   if(result.isDone())return;
   layer.scale(side,side);
   draft.paperBacking(layer,false,false,0,0,0,0);
   var image=surface.makeImageSnapshot();
   if(!result.complete(image)&&image!=null)image.close();
  }catch(RuntimeException|LinkageError unavailable){result.complete(null);}
 }
 private boolean drawScanPaper(Canvas canvas,float side){
  // During resize, wait for two identical layouts before submitting work.
  if(scanPaperSide!=side){
   clearScanPaper();
   scanPaperSide=side;
   return false;
  }
  if(scanPaper==null&&BookletLayerKey.fits(side))
   prepareScanPaper(side,java.util.concurrent.ForkJoinPool.commonPool());
  var layer=scanPaper==null?null:scanPaper.getNow(null);
  if(layer==null)return false;
  canvas.drawImage(layer,0,0);
  return true;
 }
 private static void discard(CompletableFuture<Image> job){
  if(job==null)return;
  // A late worker closes its own image when completion loses this race.
  job.complete(null);
  var image=job.getNow(null);
  if(image!=null)image.close();
 }
 void clearScanPaper(){
  clearReading();
  discard(scanPaper);
  scanPaper=null;
  scanPaperSide=0;
 }
 // Transfer only immutable SkPicture commands to the worker. Queued
 // commands and completed snapshots each have one owner, even on close.
 private static final class LayerJob implements Runnable {
  final CompletableFuture<Image> result=new CompletableFuture<>();
  private final int width,height;
  private Picture commands;
  LayerJob(int width,int height){this.width=width;this.height=height;}
  private synchronized Picture take(){
   var owned=commands;commands=null;return owned;
  }
  void cancel(){
   discard(result);
   var unused=take();
   if(unused!=null)unused.close();
  }
  @Override public void run(){
   try(var owned=take()){
    if(owned==null||result.isDone())return;
    try(var surface=Surface.Companion.makeRasterN32Premul(width,height)){
     var canvas=surface.getCanvas();
     canvas.clear(0);
     owned.playback(canvas,null);
     var image=surface.makeImageSnapshot();
     if(!result.complete(image)&&image!=null)image.close();
    }
   }catch(RuntimeException|LinkageError unavailable){result.complete(null);}
  }
 }
 void clearReading(){
  if(readingJob!=null)readingJob.cancel();
  readingJob=null;
  readingView=null;
  readingRedrawn=false;
 }
 // BookletScans publishes a new immutable view for every move, page turn
 // and late detail image. Require a real flat redraw between two stable
 // idle polls. A paused, unchanged page needs no work. Nothing queues in
 // the draw loop, and only one viewport is retained, including at 8x.
 void prepareReading(float side,BookletScans.View<Image> scan,Executor worker){
  if(scan==null||!scan.reading()||scan.busy()||side!=scanPaperSide||scanPaper==null){
   if(readingView!=null)clearReading();
   return;
  }
  if(scan!=readingView){
   clearReading();
   readingView=scan;
   return;
  }
  if(!readingRedrawn||readingJob!=null)return;
  var base=scanPaper.getNow(null);
  if(base==null)return;
  var job=new LayerJob(base.getWidth(),base.getHeight());
  readingJob=job;
  try(var recorder=new PictureRecorder()){
   var canvas=recorder.beginRecording(0,0,base.getWidth(),base.getHeight(),null);
   canvas.drawImage(base,0,0);
   scanPrint(canvas,side,scan,1,true,true,false);
   job.commands=recorder.finishRecordingAsPicture();
   worker.execute(job);
  }catch(RuntimeException|LinkageError unavailable){job.cancel();}
 }
 private void paperBacking(Canvas c,boolean projected,boolean covered,float l,float t,float r,float b){
  if(trial.projected()){
   ink(0xff1d2935,0);
   c.drawRect(new org.jetbrains.skia.Rect(PAPER_INSET,PAPER_INSET,1-PAPER_INSET,1-PAPER_INSET),paint);
   return;
  }
  // While turning, skip the interior of the four shadow and edge passes.
  // The paper gradient is opaque under both the track list and scans.
  boolean rim=projected&&opacity==1&&paper!=null;
  if(rim)c.save();
  try{
   if(rim){
    float edge=PAPER_INSET+.012f;
    c.clipRect(edge,edge,1-edge,1-edge,ClipMode.DIFFERENCE,false);
   }
   if(gatefold)ink(0xffffffff,0);
   if(!gatefold||!binding.pageEdges(c,paint))
    paperEdge(c,PAPER_INSET,PAPER_INSET,1-PAPER_INSET,1-PAPER_INSET,.005f,false);
  }finally{if(rim)c.restore();}
  if(covered)c.save();
  try{
   if(covered)c.clipRect(l,t,r,b,ClipMode.DIFFERENCE,false);
   tinted(c,PAPER_INSET,PAPER_INSET,1-PAPER_INSET,1-PAPER_INSET,.005f,paper,1);
  }finally{if(covered)c.restore();}
 }
 private void scanPrint(Canvas c,float side,BookletScans.View<Image> scan,float flat,boolean solid,boolean cached,boolean interactive){
  var focus=scan.focus();
  // In the 3D case show the whole printed insert. Blend back to the same
  // reading position on a direct return with the lid already open.
  float room=scanRoom(flat),zoom=1+(focus.zoom()-1)*flat;
  float scale=scanScale(scan.width(),scan.height(),flat)*zoom;
  float w=scan.width()*scale,h=scan.height()*scale/scanHeight(flat);
  float x=(1-w)*.5f,y=PAPER_INSET+(room-h)*.5f;
  var image=scan.image();
  if(zoom>1){
   float dx=Math.max(0,(w-SCAN_WIDTH)*.5f),dy=Math.max(0,(h-room)*.5f);
   x+=Math.clamp(focus.x()*SCAN_WIDTH*flat,-dx,dx);
   y+=Math.clamp(focus.y()*room*flat,-dy,dy);
   if(scan.detail()!=null)image=scan.detail();
  }
  c.save();
  try{
   c.scale(side,side);
   float l=Math.max(PAPER_INSET,x),r=Math.min(1-PAPER_INSET,x+w);
   float t=Math.max(PAPER_INSET,y),b=Math.min(PAPER_INSET+room,y+h);
   if(!cached){
    // Preserve paper under transparent pixels. Skip only the area guaranteed
    // to be completely covered by an opaque magnified scan.
    float guard=Math.max(.006f,2/side);
    boolean covered=solid&&zoom>1&&image.isOpaque()&&r-l>2*guard&&b-t>2*guard;
    paperBacking(c,!solid,covered,l+guard,t+guard,r-guard,b-guard);
   }
   c.clipRRect(RRect.Companion.makeXYWH(PAPER_INSET,PAPER_INSET,SCAN_WIDTH,SCAN_WIDTH,.005f),true);
   // Crop the source directly. Even at 8x the destination never covers the
   // footer, hinge or tray, and no rescaled bitmap is allocated during a drag.
   if(zoom>1){
    float sx=image.getWidth()/w,sy=image.getHeight()/h;
    boolean quick=interactive&&scan.detail()!=null&&!scan.busy()
        &&drawTiming.quick(image.isOpaque(),sx/side,sy/side);
    c.drawImageRect(image,(l-x)*sx,(t-y)*sy,(r-x)*sx,(b-y)*sy,l,t,r,b,
        quick?SamplingMode.Companion.getDEFAULT():SamplingMode.Companion.getLINEAR(),null,true);
   }else c.drawImageRect(image,0,0,scan.width(),scan.height(),x,y,x+w,y+h,
       SamplingMode.Companion.getLINEAR(),null,true);
  }finally{c.restore();}
 }
 private record TrackLine(int slot,JewelCaseBooklet.Row row,boolean playing,Text text,
     float left,float baseline,float top,float bottom){}
 private void stopTrackScroll(){
  scrollingTrack=null;
  trackMarquee.clear();
 }
 // The printed sheet already contains all short names, numbers and durations.
 // Only overflow cells are live. Prefer the pointed row to the playing row.
 private void drawTrackLines(Canvas c,List<TrackLine> lines,PagePass pass)throws Exception{
  TrackLine focus=null;
  if(pass==PagePass.FLAT)for(var line:lines){
   if(line.slot()==hoveredTrack){focus=line;break;}
   if(line.playing())focus=line;
  }
  if(focus==null)stopTrackScroll();
  for(var line:lines){
   var text=line.text();
   var x=line.left();
   float width=text.width();
   c.save();
   try{
    c.clipRect(x,line.top(),x+width,line.bottom(),false);
    if(line!=focus){
     var p=typeset(text).paragraph();
     p.paint(c,x,line.baseline()-p.getAlphabeticBaseline());
     continue;
    }
    if(scrollingTrack!=line.row()){
     trackMarquee.clear();
     scrollingTrack=line.row();
    }
    var full=typeset(new Text(text.value(),text.size(),0,0,text.color(),Alignment.LEFT,Lettering.BOOKLET_TITLE));
    var p=full.paragraph();
    float run=full.width(),gap=text.size()*1.75f;
    float y=line.baseline()-p.getAlphabeticBaseline();
    float start=x-scroll(trackMarquee,text.value(),width,run,gap,text.size()*1.55f);
    p.paint(c,start,y);
    if(start+run+gap<x+width)p.paint(c,start+run+gap,y);
   }finally{c.restore();}
  }
 }
 private List<TrackLine> booklet(Canvas c,float side,JewelCaseBooklet.Album album,MediaItem current,long frame,int page,int count,
     boolean rimOnly)throws Exception{
  c.save();
  try{
   c.scale(side,side);
   paperBacking(c,rimOnly,false,0,0,0,0);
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
   return List.of();
  }
  String year=album.year()>0?Integer.toString(album.year()):"";
  String artist=displayText(album.artist())+(album.artist().isEmpty()||year.isEmpty()?"":" · ")+year;
  text(c,artist,side,.077f,METADATA_BOTTOM,.57f,METADATA_SIZE,0xffb5c1cc,Alignment.LEFT,Lettering.METADATA);
  if(album.complete())bookletTotals(c,side,album.rows().size(),JewelCaseBooklet.time(album.duration()));
  List<JewelCaseBooklet.Row> rows=album.rows();
  TrackLayout columns=TrackLayout.of(album,count);
  var overflow=new ArrayList<TrackLine>();
  for(int i=0;i<count&&i+page*count<rows.size();i++){
   var row=rows.get(i+page*count);
   float baseline=columns.baseline(i),size=columns.size();
   int color=row.matches(current,frame)?0xffffdba8:0xffe4eaf0;
   if(columns.discWidth()>0)text(c,"CD"+row.disc(),side,TrackLayout.NUMBER_X,baseline,columns.discWidth(),size,color,Alignment.LEFT,Lettering.TRACK);
   text(c,row.number(),side,columns.trackX(),baseline,columns.trackWidth(),size,color,Alignment.RIGHT,Lettering.TRACK);
   var label=new Text(oneLineTitle(displayText(row.title())),Math.round(size*side*4)/4f,
       Math.round(columns.titleWidth()*side),0,color,Alignment.LEFT,Lettering.TRACK);
   var p=typeset(label).paragraph();
   float left=columns.titleX()*side,y=baseline*side;
   if(p.didExceedMaxLines()||p.getMaxIntrinsicWidth()>label.width()+.5f){
    overflow.add(new TrackLine(i,row,row.matches(current,frame),label,left,y,
        (ROW_TOP+i*columns.height())*side,(ROW_TOP+(i+.92f)*columns.height())*side));
   }else p.paint(c,left,y-p.getAlphabeticBaseline());
   if(row.duration()>0)text(c,JewelCaseBooklet.time(row.duration()),
       side,TrackLayout.TIME_X,baseline,TrackLayout.TIME_WIDTH,size,color,Alignment.RIGHT,Lettering.TRACK);
  }
  if(rows.size()>count)
   text(c,(page+1)+" / "+((rows.size()+count-1)/count),side,.075f,PAGE_TOP+.015f,.17f,.029f,0xffb8c5d3,false);
  return List.copyOf(overflow);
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
  var key=new Text(displayText(string),Math.round(size*side*4)/4f,Math.round(width*side),0,color,alignment,lettering);
  var line=typeset(key);
  float top=y*side;
  if(lettering==Lettering.TRACK)top-=line.paragraph().getAlphabeticBaseline();
  if(lettering==Lettering.METADATA)top-=line.inkBottom();
  line.paragraph().paint(c,x*side,top);
 }
 private Typeset typeset(Text key)throws Exception{
  var paragraphs=type.paragraphs;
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
    try(var builder=new ParagraphBuilder(layout,type.fonts)){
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
 private static Typeface matchFace(String[] families,int style)throws ReflectiveOperationException{
  return MATCH_FAMILIES==null?null:(Typeface)MATCH_FAMILIES.invoke(FontMgr.Companion.getDefault(),families,style);
 }
 static Typeface paperFallback()throws ReflectiveOperationException{
  return matchFace(CJK_SPINE,BOLD);
 }
 private static org.jetbrains.skia.Rect textInk(String value,float size,String[] families,int style){
  try(var typeface=matchFace(families,style)){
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
 static Shader gradient(float x,float y,float endX,float endY,float[] stops,int... colors){
  try{
   var values=new Color4f[colors.length];
   for(int i=0;i<values.length;i++)values[i]=new Color4f(colors[i]);
   var gradient=new Gradient(new Gradient.Colors(values,stops,FilterTileMode.CLAMP,null),new Gradient.Interpolation());
   return (Shader)Shader.Companion.getClass().getMethod("makeLinearGradient-OmZatL4",float.class,float.class,
       float.class,float.class,Gradient.class,float[].class).invoke(Shader.Companion,x,y,endX,endY,gradient,null);
  }catch(Exception|LinkageError unavailable){return null;}
 }
 @Override public void close(){
  if(opening!=null){
   var unused=takeOpening();
   if(unused!=null)unused.close();
  }
  releaseSwingPrints();
  clearTransfer();
  releaseDiscMesh();
  if(rimBuilder!=null){rimBuilder.close();rimBuilder=null;}
  if(contactStrip!=null){contactStrip.close();contactStrip=null;}
  if(discBore!=null){discBore.close();discBore=null;}
  clearBookletLayer();
  clearScanPaper();
  discard(flatTray);
  flatTray=null;
  setRearArtwork(null);
  resetShade();
  if(movingShade!=null){movingShade.close();movingShade=null;}
  if(shadowPaths!=null){shadowPaths.close();shadowPaths=null;}
  if(orbitBlur!=null){orbitBlur.close();orbitBlur=null;}
  if(dropOval!=null)dropOval.close();
  if(molding!=null)molding.close();
  if(!sharedLight){
   if(lidLight!=null)lidLight.close();
   if(frontLight!=null)frontLight.close();
   if(backLight!=null)backLight.close();
  }
  if(lidBand!=null)lidBand.close();
  if(caseBand!=null)caseBand.close();
  if(material==null&&binding!=null)binding.close();
  if(blocks!=null){blocks.close();blocks=null;}
  if(planes!=null){planes.close();planes=null;}
  type.close();paint.close();
  for(Shader shader:new Shader[]{tray,acrylic,paper,rearPaper,orbitRearTray,orbitFrontLid,orbitRearShell,orbitSpineWall,orbitTrayEdge,
      orbitLidEdge,orbitEdgeGlint,orbitLatch,orbitFrontReflection,orbitRearReflection,glare,contact,hub})
   if(shader!=null)shader.close();
 }
}
