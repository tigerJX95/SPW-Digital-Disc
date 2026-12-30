package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.DirectContext;
import org.jetbrains.skia.ImageInfo;
import org.jetbrains.skia.Surface;
import java.security.MessageDigest;
import java.util.HexFormat;

public final class CaseOpenGLControls extends CasePackagingTest {
 CaseOpenGLControls()throws Exception{super(288);}
 private void orbit(DirectContext gl)throws Exception{
  try(var s=Surface.Companion.makeRenderTarget(gl,false,ImageInfo.Companion.makeN32Premul(576,288));var b=new Bitmap()){
   if(!b.allocN32Pixels(576,288,false))throw new AssertionError();
   var cv=s.getCanvas();
   scope.getDrawParams().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(cv));
   for(var box:DiscSettings.Packaging.values())try(var m=new JewelCaseMaterial(box);var r=new JewelCaseRenderer(m,true,false)){
    prepare(r);
    MessageDigest sum=MessageDigest.getInstance("SHA-256");
    int n=0;
    for(int scene:new int[]{1,3,4})for(int k=0;k<=24;k++){
     int depth=cv.getSaveCount();
     cv.clear(background);paint(r,scene,k/24f);
     if(depth!=cv.getSaveCount()||!s.readPixels(b,0,0))throw new AssertionError("unbalanced viewer");
     int count=0;
     for(int y=1;y<288;y+=5)for(int x=1;x<576;x+=5)if(b.getColor(x,y)!=background)count++;
     if(count<5)throw new AssertionError("blank scene "+scene+" at "+k);
     sum.update(b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0));n++;
    }
    System.out.println("PASS viewer "+box+" frames="+n+" SHA-256 "+HexFormat.of().formatHex(sum.digest()));
   }
  }
 }
 public static void runGL(DirectContext gl)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var test=new CaseOpenGLControls()){test.orbit(gl);}
  try(var target=Surface.Companion.makeRenderTarget(gl,false,ImageInfo.Companion.makeN32Premul(900,900))){
   PrimaryArtworkLayerTest.run(target);
  }
  try(var target=Surface.Companion.makeRenderTarget(gl,false,ImageInfo.Companion.makeN32Premul(1642,1024))){
   FlatArtworkLayerTest.run(target);
  }
 }
}
