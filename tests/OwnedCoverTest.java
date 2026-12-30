package io.github.tigerjx95.spwcdprobe;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.Sheet;
import java.lang.reflect.*;
import org.jetbrains.skia.Bitmap;
import com.xuncorp.spw.workshop.api.*;
/** Requires a Skiko native test backend; does not launch the SPW application. */
public class OwnedCoverTest {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 static Field field(Class<?> type,String name)throws Exception{var f=type.getDeclaredField(name);f.setAccessible(true);return f;}
 public static void main(String[] args)throws Exception{
  Bitmap bitmap=new Bitmap();check(bitmap.allocN32Pixels(512,256,false),"allocate host bitmap");bitmap.erase(0xffc42637);
  var painterType=Class.forName(HostCompatibility.current().painter());var pctor=painterType.getDeclaredConstructor(Bitmap.class);pctor.setAccessible(true);
  Object painter=pctor.newInstance(bitmap);check(HostCoverBridge.imageReady(painter),"actual host mipmap painter ready");
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.0.1",".","1.19.0",Channel.MS));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);Object frame=ctor.newInstance(plugin);
  field(type,"observedSong").set(frame,"song A");
  var resolve=type.getDeclaredMethod("resolveCover",Object.class);resolve.setAccessible(true);
  check(resolve.invoke(frame,painter)==painter,"handoff captures independent pixels");
  var owned=(DiscImage)field(type,"ownedCover").get(frame);check(owned!=null,"snapshot created");
  check(owned.opaqueCover()&&owned.opaqueCover(),"immutable captured cover can hide the tray");
  byte[] pixels=new byte[64*64*4];
  for(int i=3;i<pixels.length;i+=4)pixels[i]=(byte)255;
  pixels[pixels.length-1]=(byte)254;
  try(var translucent=DiscImage.fromPixels(pixels,64,64)){
   check(!translucent.opaqueCover()&&!translucent.opaqueCover(),"a single translucent pixel disables occlusion");
  }
  RootRenderer.Source unknown=(target,w,h)->{};
  check(!unknown.opaqueCover(),"unknown host painter must preserve the full tray");
  Bitmap copy=(Bitmap)field(DiscImage.class,"nativeBitmap").get(owned);
  check(copy.getWidth()==512&&copy.getHeight()==256,"source aspect and full dimensions preserved");
  ((AutoCloseable)painter).close();bitmap.close();check(!HostCoverBridge.imageReady(painter),"closed native shader cannot be accepted again");
  for(int i=0;i<100;i++){
   check(resolve.invoke(frame,new Object[]{null})==painter,"native node disappearance cannot revoke current song pixels");
   check(copy.getColor(100,100)==0xffc42637,"independent pixels survive native painter and bitmap disposal");
  }
  var preview=owned.labelPreview();
  check(preview!=null&&preview.getWidth()==480&&preview.getHeight()==240&&preview.getRGB(100,100)==0xffc42637,
      "visible cover supplies a correctly scaled and colored preview after the host painter closes");
  var observe=type.getDeclaredMethod("observe",String.class,DiscSettings.AlbumKey.class);observe.setAccessible(true);observe.invoke(frame,"song B",null);
  check(field(type,"ownedCover").get(frame)==null&&field(type,"pendingCover").get(frame)==owned&&!copy.isClosed(),"track change moves snapshot to visual-only waiting state");
  check(resolve.invoke(frame,new Object[]{null})==owned&&!HostCoverBridge.imageReady(owned),"waiting pixels are not decoded new-track readiness");
  var clear=type.getDeclaredMethod("clearCover");clear.setAccessible(true);clear.invoke(frame);
  check(copy.isClosed()&&resolve.invoke(frame,new Object[]{null})==null,"hide/dispose releases waiting pixels");
  checkSheetColors(type,frame);
  System.out.println("PASS actual host mipmap painter capture, native shader/bitmap disposal, 100 detached-node handoffs with intact pixels, original aspect, visual-only track wait, no early readiness and explicit cleanup");
 }
 @SuppressWarnings("unchecked")
 private static void checkSheetColors(Class<?> type,Object frame)throws Exception{
  var sheet=(androidx.compose.runtime.MutableState<Sheet>)field(type,"caseSheet").get(frame);
  var right=(androidx.compose.runtime.MutableState<Boolean>)field(type,"caseToggleHovered").get(frame);
  var hover=(androidx.compose.runtime.MutableState<Boolean>)field(type,"caseRearHovered").get(frame);
  var back=(androidx.compose.runtime.MutableState<JewelCaseRenderer.SheetControls>)field(type,"caseRearControls").get(frame);
  var controls=type.getDeclaredMethod("sheetControls",boolean.class,CoverWhiteBorders.Mode.class);
  var hint=type.getDeclaredMethod("sheetHint",boolean.class);
  controls.setAccessible(true);hint.setAccessible(true);
  var off=CoverWhiteBorders.Mode.OFF;
  var image=new java.awt.image.BufferedImage(200,200,java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
  var g=image.createGraphics();
  g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,200,200);
  try(var white=DiscImage.fromPixels(DiscArtwork.pixels(image),200,200)){
   field(type,"ownedCover").set(frame,white);
   g.setColor(java.awt.Color.BLACK);g.fillRect(0,0,200,200);
   back.setValue(JewelCaseRenderer.SheetControls.sample(image));
   hover.setValue(true);sheet.setValue(Sheet.COVER);
   var front=(JewelCaseRenderer.SheetControls)controls.invoke(frame,true,off);
   check(hint.invoke(frame,true).equals("显示封底")&&front.backHint()==SheetInk.DARK
       &&front.cover()==SheetInk.DARK&&front.back()==SheetInk.DARK,
       "white front cover: black back/track icons and hover label before opening the scan");
   check(front==controls.invoke(frame,true,off),"repeat frames reuse the front palette");
   hover.setValue(false);right.setValue(true);
   check(hint.invoke(frame,true).equals("返回曲目")&&hint.invoke(frame,false).equals("返回曲目"),"same exit with or without a back");
   sheet.setValue(Sheet.REAR);
   check(hint.invoke(frame,true).equals("返回曲目"),"rear returns to tracks in one step");
   right.setValue(false);hover.setValue(true);
   check(hint.invoke(frame,true).equals("显示封面")&&controls.invoke(frame,true,off)==back.getValue()
       &&back.getValue().backHint()==SheetInk.LIGHT,"dark rear overrides the white front");
   sheet.setValue(Sheet.COVER);
   check(controls.invoke(frame,true,off)==front,"return immediately restores front contrast");
   sheet.setValue(Sheet.TRACKS);
   check(controls.invoke(frame,true,off)==JewelCaseRenderer.SheetControls.BOOKLET,"booklet keeps its own palette");
   sheet.setValue(Sheet.COVER);
   field(type,"ownedCover").set(frame,null);
   field(type,"pendingCover").set(frame,white);
   check(controls.invoke(frame,true,off)==front,"outgoing cover keeps its colors while waiting");
   field(type,"pendingCover").set(frame,null);
   check(controls.invoke(frame,false,off)==JewelCaseRenderer.SheetControls.UNKNOWN,"no stale palette after release");
   g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,200,30);
   try(var split=DiscImage.fromPixels(DiscArtwork.pixels(image),200,200)){
    var crop=new CoverWhiteBorders.Bounds(50,50,100,100);
    check(split.sheetControls(null,true).backHint()==SheetInk.DARK
        &&split.sheetControls(crop,true).backHint()==SheetInk.LIGHT
        &&split.sheetControls(null,true).backHint()==SheetInk.DARK,
        "front sampling follows crop and restoration");
   }
  }finally{g.dispose();field(type,"ownedCover").set(frame,null);field(type,"pendingCover").set(frame,null);}
 }
}
