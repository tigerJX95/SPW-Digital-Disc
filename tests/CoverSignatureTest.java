package io.github.tigerjx95.spwcdprobe;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.TimeUnit;

public final class CoverSignatureTest {
 private static void check(boolean condition, String message) {
  if (!condition) throw new AssertionError(message);
 }

 private static byte[] png(Color color, boolean transparent) throws Exception {
  var image = new BufferedImage(320, 180, transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
  var graphics = image.createGraphics();
  try {
   graphics.setColor(color);
   graphics.fillRect(140, 100, 90, 12);
  } finally { graphics.dispose(); }
  return DiscArtwork.encode(image);
 }

 private static void contrast(byte[] silver, byte[] black) throws Exception {
  var ink = CoverSignature.decode(silver, CoverSignature.Options.DEFAULT, () -> false);
  var darkInk = CoverSignature.decode(black, CoverSignature.Options.DEFAULT, () -> false);
  var at = ink.place(400, 400);
  check(Math.abs(at.width() - 120) < .001f && Math.abs(at.x() - 22) < .001f && at.y() > 350,
      "transparent whitespace is removed, then signature lands at the specified local cover position");
  check(ink.edge(at, (x, y) -> 0xffffffff) == CoverSignature.Edge.DARK, "silver on white gains a dark outline");
  check(ink.edge(at, (x, y) -> 0xff10131e) == CoverSignature.Edge.NONE, "silver on navy retains original pixels");
  check(darkInk.edge(at, (x, y) -> 0xff050505) == CoverSignature.Edge.LIGHT, "black on black gains a light outline");
  check(darkInk.edge(at, (x, y) -> 0xffffffff) == CoverSignature.Edge.NONE, "black on white retains original pixels");
  check(ink.edge(at, (x, y) -> y > 350 && x < 145 ? 0xffffffff : 0xff000000) == CoverSignature.Edge.DARK,
      "contrast comes from beneath the strokes, even when almost all the cover is dark");
  check(!java.util.Arrays.equals(ink.pixels(CoverSignature.Edge.DARK), ink.pixels(CoverSignature.Edge.NONE)),
      "the outlined buffer includes a visible stroke");
  var properties = new java.util.Properties();
  properties.setProperty("corner", "top-right");
  check(CoverSignature.Options.from(properties).proportion() == .30f, "missing width inherits the larger default");
  properties.setProperty("width", "25");
  check(CoverSignature.Options.from(properties).proportion() == .25f, "explicit test.1 size remains in force");
  properties.setProperty("width", "invalid");
  check(CoverSignature.Options.from(properties).proportion() == .30f, "bad width falls back to the default");
  check(CoverSignature.decode(png(Color.WHITE, false), CoverSignature.Options.DEFAULT, () -> false) == null,
      "an opaque PNG cannot cover the sleeve");
 }

 private static CoverSignatureDirection stroke(double degrees)throws Exception{
  var image=new BufferedImage(260,260,BufferedImage.TYPE_INT_ARGB_PRE);
  var graphics=image.createGraphics();
  try{
   graphics.setColor(Color.WHITE);
   graphics.setStroke(new java.awt.BasicStroke(5f));
   double angle=Math.toRadians(degrees);
   int dx=(int)Math.round(100*Math.cos(angle)),dy=(int)Math.round(100*Math.sin(angle));
   graphics.drawLine(130-dx,130-dy,130+dx,130+dy);
   return CoverSignatureDirection.detect(DiscArtwork.pixels(image),260,260,()->false);
  }finally{graphics.dispose();image.flush();}
 }

 private static CoverSignatureDirection slantedLayout(boolean vertical)throws Exception{
  int w=vertical?100:240,h=vertical?240:100;
  var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB_PRE);
  var graphics=image.createGraphics();
  try{
   graphics.setColor(Color.WHITE);
   graphics.setStroke(new java.awt.BasicStroke(10));
   // Two heavy slanted strokes and a small, distant flourish.
   for(int d:new int[]{0,14}){
    if(vertical)graphics.drawLine(12,25+d,84,91+d);
    else graphics.drawLine(25+d,12,91+d,84);
   }
   if(vertical)graphics.fillOval(74,213,12,12);
   else graphics.fillOval(213,74,12,12);
   return CoverSignatureDirection.detect(DiscArtwork.pixels(image),w,h,()->false);
  }finally{graphics.dispose();image.flush();}
 }

 private static void orientation()throws Exception{
  var horizontal=stroke(5);
  var vertical=stroke(88);
  check(horizontal.x()==1f&&horizontal.y()==0f,"horizontal sweeps from left");
  check(vertical.x()==0f&&vertical.y()==1f,"vertical sweeps from top");
  var wide=slantedLayout(false);
  var tall=slantedLayout(true);
  check(wide.x()==1f&&wide.y()==0f,"a wide signature with slanted strokes still reveals horizontally");
  check(tall.x()==0f&&tall.y()==1f,"a tall signature with slanted strokes still reveals vertically");
  for(double angle:new double[]{-44,-45,-46}){
   var diagonal=stroke(angle);
   check(diagonal.x()>.65f&&diagonal.y()<-.65f,"rising 45 degree stroke starts at the lower left on a square canvas");
   check(diagonal.opaqueUntil(0)+diagonal.feather()<=diagonal.first()+.001f
       &&diagonal.opaqueUntil(1)>=diagonal.last()-.001f,"soft edge moves from outside the ink to fully revealed");
  }
  var descending=stroke(45);
  check(descending.x()>.65f&&descending.y()>.65f,"descending diagonal starts at upper left");
  for(String file:new String[]{"signature.png","signature-vertical.png","signature-diagonal.png"}){
   var decoded=CoverSignature.decode(Files.readAllBytes(Path.of("examples",file)),
       CoverSignature.Options.DEFAULT,()->false);
   var axis=decoded.direction();
   if(file.contains("vertical"))check(axis.x()==0f&&axis.y()==1f,"included vertical sample");
   else if(file.contains("diagonal"))check(axis.x()>.4f&&axis.y()<-.4f,"included rising diagonal sample");
   else check(axis.x()==1f&&axis.y()==0f,"included horizontal sample");
  }
  var steep=stroke(-60);
  check(steep.x()<-.4f&&steep.y()>.8f,"steep diagonal starts at the top");
  var square=new byte[40*40*4];
  java.util.Arrays.fill(square,(byte)255);
  check(CoverSignatureDirection.detect(square,40,40,()->false)==null,"no sweep when the ink has no dominant axis");
 }

 private static void cancelledDecode(byte[] pixels) throws Exception {
  var reads = new AtomicInteger();
  try {
   CoverSignature.decode(pixels, CoverSignature.Options.DEFAULT, () -> reads.incrementAndGet() >= 30);
   throw new AssertionError("stale signature decode should stop");
  } catch (IOException cancelled) {
   check(reads.get() >= 30, "stop occurs after decoding has started");
  }
  check(CoverSignature.decode(pixels, CoverSignature.Options.DEFAULT, () -> false) != null,
      "the next signature can still use the decoder");
 }

 private static void loading(Path root, byte[] silver, byte[] black) throws Exception {
  var cd1 = Files.createDirectories(root.resolve("Disc 1"));
  var cd2 = Files.createDirectories(root.resolve("CD2"));
  var unrelated = Files.createDirectories(root.resolve("Other"));
  Files.write(root.resolve("签名.png"), silver);
  Files.writeString(root.resolve("signature.properties"), "corner=top-right\nwidth=38\nautoContrast=false\n");
  Files.write(cd2.resolve("signature.png"), black);
  Files.write(cd2.resolve("签名.png"), silver);
  String first = cd1.resolve("one.flac").toString(), next = cd1.resolve("two.flac").toString();
  String secondDisc = cd2.resolve("three.flac").toString(), unsigned = unrelated.resolve("four.flac").toString();
  var ready = new java.util.concurrent.LinkedBlockingQueue<Boolean>();
  try (var service = new CoverSignature(owner -> ready.add(true))) {
   service.request(track(first, "Compilation", "Various Artists"));
   check(ready.poll(5, TimeUnit.SECONDS) != null, "numbered disc loads shared album signature");
   var shared = service.artwork(first);
   check(shared != null && shared.options().corner() == CoverSignature.Corner.TOP_RIGHT
       && shared.options().proportion() == .38f && !shared.options().autoContrast(),
       "Chinese filename in the album root uses its directory settings");
   check(shared.edge(shared.place(200, 200), (x, y) -> 0xffffffff) == CoverSignature.Edge.NONE,
       "manual color adjustment override");
   var outgoingDisplay=service.display(first);
   service.request(track(next, "compilation", null));
   check(service.artwork(first) == null && service.artwork(next) == shared, "reuse within folder without publishing to an outgoing track");
   service.recordPaint(first, outgoingDisplay, true);
   check(service.display(next).animate(), "a previous track that never drew its signature cannot consume the reveal");
   service.recordPaint(next, service.display(next), false);
   check(service.display(next).animate() && service.display(next).continuing(),
       "a partial paint keeps the same sweep eligible during a track change");
   service.request(track(first, "Compilation", "Various Artists"));
   check(service.display(first).animate() && service.display(first).continuing(),
       "a quick same-album cut does not complete a partial reveal");
   service.request(track(secondDisc, "compilation", "Various Artists"));
   check(service.artwork(first) == null, "cross-folder switch immediately drops the old signature");
   check(ready.poll(5, TimeUnit.SECONDS) != null && service.artwork(secondDisc).options().equals(CoverSignature.Options.DEFAULT),
       "signature inside the individual disc folder takes priority");
   var englishSignature = CoverSignature.decode(black, CoverSignature.Options.DEFAULT, () -> false);
   check(Arrays.equals(service.artwork(secondDisc).original(), englishSignature.original()),
       "signature.png takes priority when both filenames exist in one folder");
   check(!service.display(secondDisc).animate(), "the same album does not replay even with a different disc folder and image");
   check(!service.display(secondDisc).continuing(), "a newly selected image waits until the new cover settles");
   service.request(null);
   service.request(track(secondDisc, "compilation", null));
   check(ready.poll(5, TimeUnit.SECONDS) != null && !service.display(secondDisc).animate(),
       "a gap in playback does not create a new album visit");
   service.request(track(unsigned, "Other Album", null));
   service.request(track(first, "Compilation", null));
   check(ready.poll(5, TimeUnit.SECONDS) != null && service.display(first).animate(),
       "returning to an album after an unsigned album rearms the reveal");
   service.recordPaint(first, service.display(first), true);
   check(!service.display(first).animate(), "a completed reveal is consumed for the current album");
   service.request(track(next, "Compilation", "Different Album Artist"));
   check(ready.poll(5, TimeUnit.SECONDS) != null && service.display(next).continuing() && !service.display(next).animate(),
       "conflicting album-artist tags under the same root keep matching artwork on screen");
   var oldDisplay=service.display(next);
   service.beginDisplay();
   service.recordPaint(next, oldDisplay, true);
   check(service.display(next).animate() && !service.display(next).continuing(),
       "an explicit reopen rearms the same image and rejects an outgoing canvas paint");
   service.recordPaint(next,service.display(next),true);
   service.request(track(first, "Other Album", "Different Album Artist"));
   check(service.display(first).animate() && !service.display(first).continuing(),
       "a different album in the same folder rearms the reveal with cached artwork");
   for (int i = 0; i < 50; i++) { service.request(track(first, "Compilation", null)); service.request(track(unsigned, "Other Album", null)); }
   check(service.artwork(unsigned) == null && service.artwork(first) == null,
       "superseded folders can never leak a signature onto the latest unsigned track");
   service.close();
   check(service.artwork(secondDisc) == null, "stop clears publication");
  }
 }

 private static CoverSignature.Track track(String path,String title,String albumArtist) {
  return new CoverSignature.Track(path,null,title,null,albumArtist,null);
 }

 private static void artistAndLogo(Path root,byte[] silver,byte[] black) throws Exception {
  var album=Files.createDirectories(root.resolve("Soundtrack"));
  var disc1=Files.createDirectories(album.resolve("CD1"));
  var disc2=Files.createDirectories(album.resolve("CD2"));
  String ordinary=disc1.resolve("single.flac").toString();
  String whole=disc1.resolve("whole.flac").toString();
  String otherDisc=disc2.resolve("whole.flac").toString();
  Files.write(disc1.resolve("signature.png"),black);
  Files.write(album.resolve("孙燕姿.png"),silver);
  Files.write(disc1.resolve("梁靜茹.png"),black);
  Files.write(disc1.resolve("孙燕姿 & 梁靜茹.png"),silver);
  Files.write(album.resolve("配乐作者.png"),silver);
  Files.write(album.resolve("宿主专辑艺术家.png"),black);
  Files.write(disc1.resolve("群星.png"),silver);
  Files.write(album.resolve("损坏.png"),new byte[]{1,2,3});
  var expectedSilver=CoverSignature.decode(silver,CoverSignature.Options.DEFAULT,()->false);
  var expectedBlack=CoverSignature.decode(black,CoverSignature.Options.DEFAULT,()->false);
  var ready=new java.util.concurrent.LinkedBlockingQueue<Boolean>();
  try(var service=new CoverSignature(owner->ready.add(true))){
   var regular=new CoverSignature.Track(ordinary,null,"Soundtrack","孙燕姿","宿主专辑艺术家",null);
   var cueOne=new CoverSignature.Track(whole,0L,"Soundtrack","梁靜茹","宿主专辑艺术家","配乐作者");
   var cueTwo=new CoverSignature.Track(whole,750L,"Soundtrack","孙燕姿","宿主专辑艺术家","配乐作者");
   matches(service,ready,regular,expectedSilver,"artist at album root outranks a generic image in CD1");
   service.recordPaint(ordinary,service.display(ordinary),true);
   matches(service,ready,cueOne,expectedBlack,"CUE track performer wins");
   check(!service.display(whole).continuing()&&!service.display(whole).animate(),
       "a CUE artist change waits for its own image and does not replay the sweep");
   matches(service,ready,cueTwo,expectedSilver,"artist changes on the same physical path");
   check(!service.display(whole).animate(),"switching CUE singers keeps the album's reveal state");
   matches(service,ready,new CoverSignature.Track(whole,1500L,"Soundtrack",null,"宿主专辑艺术家","配乐作者"),
       expectedSilver,"an undeclared CUE track credit falls back to the CUE album credit");
   matches(service,ready,new CoverSignature.Track(whole,2250L,"Soundtrack",null,"宿主专辑艺术家","无图片"),
       expectedBlack,"a missing CUE album image falls back to the host album artist");
   matches(service,ready,new CoverSignature.Track(ordinary,null,"Soundtrack","孙燕姿 & 梁靜茹","群星",null),
       expectedSilver,"exact combined artist credit can supply its own signature");
   matches(service,ready,new CoverSignature.Track(ordinary,null,"Soundtrack","损坏","群星",null),
       expectedBlack,"invalid artist artwork and compilation placeholders fall back to a generic signature");

   Files.write(album.resolve("专辑标志.png"),silver);
   Files.write(disc1.resolve("album-logo.png"),black);
   service.request(null);
   matches(service,ready,regular,expectedSilver,"album-root Chinese logo outranks the disc logo and named signature");
   var logo=service.artwork(ordinary);
   service.recordPaint(ordinary,service.display(ordinary),true);
   service.request(cueOne);
   check(service.display(whole).continuing()&&service.artwork(whole)==logo,"changing artists keeps the resolved shared logo");
   service.request(new CoverSignature.Track(otherDisc,0L,"Soundtrack","梁靜茹","宿主专辑艺术家","配乐作者"));
   check(service.artwork(otherDisc)==logo&&!service.display(otherDisc).animate(),"album-root logo remains across numbered discs");
   Files.write(album.resolve("album-logo.png"),black);
   service.request(null);
   matches(service,ready,regular,expectedBlack,"English logo name takes priority within the same directory");
  }
 }

 private static void matches(CoverSignature service,java.util.concurrent.LinkedBlockingQueue<Boolean> ready,
     CoverSignature.Track track,CoverSignature.Artwork expected,String context)throws Exception {
  service.request(track);
  check(ready.poll(5,TimeUnit.SECONDS)!=null,"signature published: "+context);
  var found=service.artwork(track.path());
  check(found!=null&&Arrays.equals(found.original(),expected.original()),context);
 }

 public static void main(String[] args) throws Exception {
  byte[] silver = png(new Color(230, 230, 237), true), black = png(new Color(14, 17, 20), true);
  contrast(silver, black);
  orientation();
  cancelledDecode(silver);
  Path root = Files.createTempDirectory("signature-overlay");
  try { loading(root, silver, black); artistAndLogo(root, silver, black); }
  finally {
   try (var paths = Files.walk(root)) {
    for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
   }
  }
  System.out.println("PASS album logo aliases, ordinary and CUE artists, signature filenames, album-based reveal, orientation, placement, contrast, disc folder precedence, cancellation and track-scoped publication");
 }
}
