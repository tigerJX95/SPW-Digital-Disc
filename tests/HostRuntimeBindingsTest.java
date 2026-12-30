package io.github.tigerjx95.spwcdprobe;

/** Test-only eager probes. The actual plugin keeps optional raster bindings lazy. */
public final class HostRuntimeBindingsTest {
 public static void main(String[] args)throws Exception{
  var boot=ModuleLayer.boot();
  if(Boolean.getBoolean("spw.test.limited")&&boot.findModule("jdk.charsets").isPresent())
   throw new AssertionError("Unrestricted JDK in reduced runtime test");
  var loader=HostRuntimeBindingsTest.class.getClassLoader();
  for(String name:new String[]{"RootRenderer","DiscImage","ComposeHostBindings","ReflectionRenderer","CoverSignatureOverlay$Mask"})
   Class.forName(HostRuntimeBindingsTest.class.getPackageName()+"."+name,true,loader);
  ComposeHostBindings.verify();
  ComposeHostBindings.verifyRasterSize();
  ComposeHostBindings.Projection.requireForCase();
  System.out.println("PASS Compose factories, layout and raster draw size, Skia and reflection entry points");
 }
}
