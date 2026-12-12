package io.github.tigerjx95.spwcdprobe;

import androidx.compose.material.icons.Icons;
import androidx.compose.material.icons.outlined.ImageKt;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.graphics.vector.GroupComponent;
import androidx.compose.ui.graphics.vector.VectorPainterKt;
import androidx.compose.ui.unit.DensityKt;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.ArrayList;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Surface;

/** Native Skiko regression. The printed area must reach the screen without a second glass pass. */
public class JewelCaseGlareTest {
 private static final int SIDE=670;

 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var image=ImageKt.getImage(Icons.Outlined.INSTANCE);
  var group=VectorPainterKt.createGroupComponent(new GroupComponent(),image.getRoot());
  var icon=VectorPainterKt.createVectorPainterFromImageVector(DensityKt.Density(1,1),image,group,null);
  var icons=new SheetIcons(icon,icon,icon,icon);
  var items=new ArrayList<MediaItem>();
  for(int i=1;i<=11;i++){
   items.add(new MediaItem("Track "+i,"王菲","十万个为什么","王菲","/album/"+i+".wav",
       "track"+i,1993,"",i,210000,false,true));
  }
  var album=JewelCaseBooklet.group(items.getFirst(),items,true);
  var layer=JewelCaseRenderer.class.getDeclaredField("bookletLayer");
  layer.setAccessible(true);
  try(var material=new JewelCaseMaterial();var renderer=new JewelCaseRenderer(material);
      var surface=Surface.Companion.makeRasterN32Premul(2*SIDE,SIDE)){
   var scope=new CanvasDrawScope();
   scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(surface.getCanvas()));
   Image firstPage=null;
   for(float progress:new float[]{.56f,.80f,1f,.82f}){
    surface.getCanvas().clear(0xff666666);
    renderer.draw(scope,(s,w,h)->{},(s,x,y,d)->true,null,SIDE,1,0,progress,0,
        DiscSettings.Style.CD,DiscSettings.VinylColor.BLACK,DiscSettings.ReelColor.SILVER,
        album,items.get(2),0,false,JewelCaseRenderer.SheetControls.BOOKLET,true,false,null,0,11,null,icons);
    var page=(Image)layer.get(renderer);
    if(page==null||firstPage!=null&&page!=firstPage)throw new AssertionError("Page rebuilt during normal turn");
    firstPage=page;
   }
   for(int track:new int[]{3,3,4}){
    surface.getCanvas().clear(0xff666666);
    renderer.draw(scope,(s,w,h)->{},(s,x,y,d)->true,null,SIDE,1,0,1,0,
        DiscSettings.Style.CD,DiscSettings.VinylColor.BLACK,DiscSettings.ReelColor.SILVER,
        album,items.get(track-1),0,false,JewelCaseRenderer.SheetControls.BOOKLET,true,false,null,0,11,null,icons);
    var cached=(Image)layer.get(renderer);
    if(track==4&&cached==firstPage)throw new AssertionError("Stale highlight after track change");
    if(cached==null)throw new AssertionError("Missing open booklet raster");
    try(var snapshot=surface.makeImageSnapshot();var actual=Bitmap.Companion.makeFromImage(snapshot);
        var printed=Bitmap.Companion.makeFromImage(cached)){
     // Exclude the rim, moving title and icons. Include the highlight and text.
     int changed=0;
     for(int y=150;y<600;y++)for(int x=45;x<625;x++){
      if(printed.getColor(x,y)!=actual.getColor(x,y))changed++;
     }
     if(changed!=0)throw new AssertionError("Overpainted booklet pixels: "+changed);
    }
   }
  }
  System.out.println("PASS native booklet pixels on first draw, cache reuse and track change");
 }
}
