import org.jetbrains.skia.*;
public class EglContext {
 static native String start();
 static native void stop();
 static native long proc();
 public static void main(String[] args)throws Exception{
  System.load(System.getProperty("test.egl"));
  String info=start();
  if(info==null)throw new IllegalStateException("No EGL context");
  System.out.println("GL "+info);
  try{
   try(var gl=GLAssembledInterface.Companion.createFromNativePointers(0L,proc());var gpu=DirectContext_jvmKt.makeGLWithInterface(DirectContext.Companion,gl);var surface=Surface.Companion.makeRenderTarget(gpu,false,ImageInfo.Companion.makeN32Premul(640,420))){
    surface.getCanvas().clear(0xffffcc00);
    surface.flushAndSubmit(true);try(var b=new Bitmap()){if(!b.allocN32Pixels(640,420,false)||!surface.readPixels(b,0,0))throw new AssertionError("readback");
     if(b.getColor(24,24)!=0xffffcc00)throw new AssertionError();
    }
    System.out.println("PASS GL-backed Skiko readback");
    if(args.length>0)Class.forName(args[0]).getMethod("runGL",DirectContext.class).invoke(null,gpu);
   }
  }finally{stop();}
 }
}
