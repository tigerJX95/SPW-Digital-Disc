package io.github.tigerjx95.spwcdprobe;

import java.util.LinkedHashMap;
import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.Font;
import org.jetbrains.skia.FontHinting;
import org.jetbrains.skia.FontMgr;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.Rect;
import org.jetbrains.skia.Typeface;

/** Real, upright title cells in the ink column between the hinge and tray.
 * The private type cache owns a single installed face per title. No font files are registered.
 * Complex clusters, missing glyphs and mixed lines use the paragraph renderer.
 */
final class PaperLettering implements AutoCloseable {
 static final float WIDTH=.0435f, STEP=.061f;
 private static final float EM=64;
 private static final String[] KAI={"KaiTi","楷体","DFKai-SB","標楷體","Kaiti TC","STKaiti",
     "BiauKai","LXGW WenKai","LXGW WenKai TC","FandolKai","AR PL KaitiM GB","AR PL UKai TW","AR PL UKai CN","KaiTi_GB2312"};
 private Typeface face;
 private Font font;
 private boolean kai;
 private String selected;
 private final LinkedHashMap<String,Rect> bounds=new LinkedHashMap<>(64,.75f,true);

 // Check all Han characters once per album. Do not jump between handwriting
 // and print in a single name. A format tag still uses the existing shaping.
 boolean select(String title){
  if(title.equals(selected))return face!=null;
  close();
  selected=title;
  int[] han=title.codePoints().filter(cp->Character.UnicodeScript.of(cp)==Character.UnicodeScript.HAN).distinct().toArray();
  if(han.length==0)return false;
  try{
   var manager=FontMgr.Companion.getDefault();
   for(String family:KAI){
    try(var styles=manager.matchFamily(family)){
     if(styles==null||styles.count()==0)continue;
     int style=0;
     for(int i=0;i<styles.count();i++){
      if("Regular".equalsIgnoreCase(styles.getStyleName(i))){style=i;break;}
     }
     if(use(styles.getTypeface(style),han,true))return true;
    }
   }
   // Use the original bold serif fallback with the same ink centering.
   return use(JewelCaseRenderer.paperFallback(),han,false);
  }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){/* Use the regular paragraph fallback. */}
  return false;
 }
 private boolean use(Typeface candidate,int[] han,boolean handwriting){
  if(candidate==null)return false;
  try{
   for(int cp:han)if(candidate.getUTF32Glyph(cp)==0)return false;
   font=new Font(candidate,EM);
   // Preserve fractional origins through the final canvas transform. Snapping
   // individual bearings or baselines can move two adjacent cells differently.
   font.setSubpixel(true);
   font.setBaselineSnapped(false);
   font.setHinting(FontHinting.NONE);
   kai=handwriting;
   face=candidate;
   return true;
  }finally{
   if(face!=candidate){
    if(font!=null){font.close();font=null;}
    candidate.close();
   }
  }
 }
 int inkColor(){return kai?0xff362216:JewelCaseRenderer.SPINE_INK;}
 private Rect measure(String cell){
  if(face==null||cell.isEmpty()||cell.codePointCount(0,cell.length())!=1)return null;
  int cp=cell.codePointAt(0);
  if(Character.UnicodeScript.of(cp)!=Character.UnicodeScript.HAN)return null;
  if(bounds.containsKey(cell))return bounds.get(cell);
  // Measure actual curves once. A rounded advance box includes side bearings
  // and can shift even full-width Han characters off the printed centerline.
  short glyph=face.getUTF32Glyph(cp);
  Rect ink=null;
  if(glyph!=0){
   try(var outline=font.getPath(glyph)){
    if(outline!=null)ink=outline.computeTightBounds();
   }catch(RuntimeException|LinkageError unavailable){/* Retain text metrics on older backends. */}
   if(ink==null||ink.getWidth()<=0||ink.getHeight()<=0)ink=font.measureText(cell,null);
  }
  if(bounds.size()>=96)bounds.pollFirstEntry();
  bounds.put(cell,ink);
  return ink;
 }
 boolean draw(Canvas c,Paint paint,String cell,float width,float height,float y){
  Rect b=measure(cell);
  if(b==null||b.getWidth()<=0||b.getHeight()<=0)return false;
  // Fit the actual stroke bounds. Keep short marks such as 一 in proportion.
  float scale=kai?Math.min(width*1.2f/EM,Math.min(width*.97f/b.getWidth(),height*.91f/b.getHeight()))
      :Math.min(Math.round(width*1.10f*4)/4f/EM,Math.min(width*.98f/b.getWidth(),height*.95f/b.getHeight()));
  c.save();
  try{
   c.translate(0,y);
   c.scale(scale,scale);
   c.drawString(cell,-(b.getLeft()+b.getRight())*.5f,-(b.getTop()+b.getBottom())*.5f,font,paint);
  }finally{c.restore();}
  return true;
 }
 @Override public void close(){
  bounds.clear();
  selected=null;
  if(font!=null){font.close();font=null;}
  if(face!=null){face.close();face=null;}
 }
}
