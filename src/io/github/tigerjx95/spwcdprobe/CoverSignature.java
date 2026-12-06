package io.github.tigerjx95.spwcdprobe;

import java.awt.AlphaComposite;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

/** Loads a local signature independently of cover and disc readiness. */
final class CoverSignature implements AutoCloseable {
 private static final int MAX_SIDE = 512;
 private static final String LOGO = "album-logo.png";
 private static final String LOGO_ZH = "专辑标志.png";
 private static final String IMAGE = "signature.png";
 private static final String IMAGE_ZH = "签名.png";
 private static final String SETTINGS = "signature.properties";
 private final Consumer<CoverSignature> changed;
 private final ThreadPoolExecutor worker = new ThreadPoolExecutor(0, 1, 2, TimeUnit.SECONDS,
     new ArrayBlockingQueue<>(1), task -> {
      var thread = new Thread(task, "SPW Digital Disc signature");
      thread.setDaemon(true);
      return thread;
     }, new ThreadPoolExecutor.DiscardOldestPolicy());
 private Track current;
 private Lookup lookup;
 private Path logoDirectory;
 private AlbumVisit album;
 private long presentation;
 private boolean shown;
 private volatile long generation;
 private Artwork artwork;
 private Artwork lastPainted;
 private volatile boolean closed;

 CoverSignature(Consumer<CoverSignature> changed) {
  this.changed = changed;
 }

 record Track(String path,Long cueFrame,String title,String artist,String albumArtist,String cueAlbumArtist) {}
 record Display(long presentation,Artwork artwork,boolean continuing,boolean animate) {}

 synchronized void beginDisplay() {
  presentation++;
  shown=false;
  lastPainted=null;
 }

 synchronized void request(Track next) {
  if (closed || Objects.equals(current, next)) return;
  current=next;
  var requested=next!=null?Lookup.forTrack(next):null;
  boolean sameAlbum=false;
  if(requested!=null){
   // Host tags keep the visit stable when optional CUE metadata arrives late.
   var candidate=new AlbumVisit(tag(next.title),tag(next.albumArtist),requested.root);
   sameAlbum=album!=null&&album.matches(candidate);
   if(sameAlbum){
    album=album.continueWith(candidate);
   }else{
    album=candidate;
    beginDisplay();
   }
  }
  if (Objects.equals(lookup, requested)) return;
  lookup=requested;
  // A root logo wins for every artist and every numbered disc in the album.
  if(sameAlbum&&requested!=null&&requested.root.equals(logoDirectory))return;
  artwork = null;
  logoDirectory=null;
  long ticket = ++generation;
  worker.getQueue().clear();
  if (requested != null) worker.execute(() -> load(requested, ticket));
 }

 private static String tag(String value) {
  return value == null || value.isBlank() ? null
      : Normalizer.normalize(value.strip(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
 }

 /** Tracks under one album root can have inconsistent artist tags. */
 private record AlbumVisit(String title, String artist, Path root) {
  boolean matches(AlbumVisit other) {
   if (root != null && root.equals(other.root)) {
    if(title!=null&&other.title!=null)return title.equals(other.title);
    return artist==null||other.artist==null||artist.equals(other.artist);
   }
   return title != null && artist != null && title.equals(other.title) && artist.equals(other.artist);
  }

  AlbumVisit continueWith(AlbumVisit other) {
   return new AlbumVisit(other.title != null ? other.title : title,
       other.artist != null ? other.artist : artist, other.root);
  }
 }

 synchronized Artwork artwork(String current) {
  return !closed && this.current!=null && current!=null && current.equals(this.current.path) ? artwork : null;
 }

 synchronized Display display(String current) {
  var image=artwork(current);
  if(image==null)return null;
  boolean continuing=image==lastPainted;
  return new Display(presentation,image,continuing,!shown&&(lastPainted==null||continuing));
 }

 synchronized void recordPaint(String current,Display painted,boolean completed) {
  if(painted.presentation!=presentation||artwork(current)!=painted.artwork)return;
  lastPainted=painted.artwork;
  shown |= completed;
 }

 private void load(Lookup requested, long ticket) {
  BooleanSupplier cancelled = () -> closed || generation != ticket || Thread.currentThread().isInterrupted();
  Resolved result;
  try {
   result = requested.read(cancelled);
  } catch (IOException | RuntimeException invalid) {
   return;
  }
  if (result == null) return;
  synchronized (this) {
   if (closed || generation != ticket) return;
   // Different lookup paths or artist credits can resolve to the same visible image.
   artwork = lastPainted!=null&&lastPainted.sameImage(result.artwork)?lastPainted:result.artwork;
   logoDirectory = result.logoDirectory;
  }
  changed.accept(this);
 }

 @Override public synchronized void close() {
  closed = true;
  artwork = null;
  lastPainted = null;
  lookup = null;
  current = null;
  logoDirectory = null;
  album = null;
  shown = false;
  worker.shutdownNow();
 }

 private record Resolved(Artwork artwork,Path logoDirectory){}
 private record Lookup(Path directory,Path root,String artist,String cueAlbumArtist,String albumArtist){
  static Lookup forTrack(Track track){
   Path audio=AlbumArtworkDirectory.audioPath(track.path);
   Path directory=audio==null?null:audio.getParent();
   if(directory==null)return null;
   Path root=FramingAlbumLibrary.isDiscFolder(directory)&&directory.getParent()!=null?directory.getParent():directory;
   return new Lookup(directory,root,artistFile(track.artist,false),artistFile(track.cueAlbumArtist,true),
       artistFile(track.albumArtist,true));
  }

  Resolved read(BooleanSupplier cancelled)throws IOException{
   try(var local=open(directory);var parent=root.equals(directory)?null:open(root)){
    var albumRoot=root.equals(directory)?local:parent;
    var logo=readNames(albumRoot,List.of(LOGO,LOGO_ZH),cancelled);
    if(logo!=null)return new Resolved(logo,root);
    if(!root.equals(directory)){
     logo=readNames(local,List.of(LOGO,LOGO_ZH),cancelled);
     if(logo!=null)return new Resolved(logo,directory);
    }
    var names=new LinkedHashSet<String>();
    for(String name:new String[]{artist,cueAlbumArtist,albumArtist})
     if(name!=null)names.add(name);
    for(String name:names){
     var signature=readNames(local,List.of(name),cancelled);
     if(signature==null)signature=readNames(parent,List.of(name),cancelled);
     if(signature!=null)return new Resolved(signature,null);
    }
    var generic=List.of(IMAGE,IMAGE_ZH);
    var signature=readNames(local,generic,cancelled);
    if(signature==null)signature=readNames(parent,generic,cancelled);
    return signature==null?null:new Resolved(signature,null);
   }
  }
 }

 private static String artistFile(String credit,boolean albumCredit){
  if(credit==null)return null;
  String name=credit.strip();
  if(name.isEmpty()||name.length()>251
      ||name.chars().anyMatch(c->Character.isISOControl(c)||"/\\:*?\"<>|".indexOf(c)>=0))return null;
  String key=tag(name);
  if(albumCredit&&List.of("various artists","various","群星","众艺人","眾藝人").contains(key))return null;
  if(List.of("unknown artist","未知艺术家","未知藝術家","signature","签名","album-logo","专辑标志").contains(key))return null;
  return name+".png";
 }

 private static AlbumArtworkDirectory open(Path path){
  try{return AlbumArtworkDirectory.open(path);}
  catch(IOException|SecurityException unavailable){return null;}
 }

 private static Artwork readNames(AlbumArtworkDirectory folder,List<String> names,BooleanSupplier cancelled)throws IOException{
  if(folder==null)return null;
  for(String name:names){
   DiscArtwork.checkCancelled(cancelled);
   try{
    Path directory=folder.path();
    byte[] png=folder.readImage(directory.resolve(name),DiscArtwork.MAX_BYTES,cancelled);
    if(png!=null){
     var result=decode(png,options(folder,directory,cancelled),cancelled);
     if(result!=null)return result;
    }
   }catch(IOException|SecurityException invalid){
    DiscArtwork.checkCancelled(cancelled);
   }
  }
  return null;
 }

 private static Options options(AlbumArtworkDirectory album, Path directory, BooleanSupplier cancelled) throws IOException {
  var properties = new Properties();
  try {
   var bytes = album.readImage(directory.resolve(SETTINGS), 4096, cancelled);
   if (bytes != null) properties.load(new java.io.ByteArrayInputStream(bytes));
  } catch (IOException | IllegalArgumentException ignored) {
   DiscArtwork.checkCancelled(cancelled);
   return Options.DEFAULT;
  }
  return Options.from(properties);
 }

 enum Corner { BOTTOM_LEFT, BOTTOM_RIGHT, TOP_LEFT, TOP_RIGHT }
 enum Edge { NONE, DARK, LIGHT }
 record Options(Corner corner, float proportion, boolean autoContrast) {
  static final Options DEFAULT = new Options(Corner.BOTTOM_LEFT, .30f, true);
  static Options from(Properties properties) {
   Corner corner = DEFAULT.corner;
   try { corner = Corner.valueOf(properties.getProperty("corner", corner.name()).strip()
       .replace('-', '_').toUpperCase(Locale.ROOT)); }
   catch (IllegalArgumentException ignored) {}
   float size = DEFAULT.proportion;
   String width = properties.getProperty("width");
   if (width != null) {
    try { size = Math.clamp(Integer.parseInt(width.strip()), 10, 45) / 100f; }
    catch (NumberFormatException ignored) {}
   }
   return new Options(corner, size, !"false".equalsIgnoreCase(properties.getProperty("autoContrast", "true").strip()));
  }
 }
 record Placement(float x, float y, float width, float height) {}
 record Sample(float x, float y, float ink, float coverage) {}
 record Artwork(int width, int height, byte[] original, byte[] dark, byte[] light, List<Sample> samples, Options options,
     CoverSignatureDirection direction) {
  boolean sameImage(Artwork other) {
   return width==other.width&&height==other.height&&options.equals(other.options)
       &&java.util.Arrays.equals(original,other.original);
  }

  Placement place(float coverWidth, float coverHeight) {
   float margin = Math.min(coverWidth, coverHeight) * .055f;
   float scale = Math.min(coverWidth * options.proportion / width, coverHeight * .33f / height);
   float w = width * scale, h = height * scale;
   boolean left = options.corner == Corner.BOTTOM_LEFT || options.corner == Corner.TOP_LEFT;
   boolean top = options.corner == Corner.TOP_LEFT || options.corner == Corner.TOP_RIGHT;
   return new Placement(left ? margin : coverWidth - margin - w,
       top ? margin : coverHeight - margin - h, w, h);
  }

  Edge edge(Placement position, SurfaceColor cover) {
   if (!options.autoContrast) return Edge.NONE;
   float total = 0, lostLightStrokes = 0, lostDarkStrokes = 0;
   for (var s : samples) {
    int pixel = cover.at(position.x + s.x * position.width, position.y + s.y * position.height);
    float bg = luma(pixel);
    float mixed = bg + (s.ink - bg) * s.coverage;
    total += s.coverage;
    float ratio = (Math.max(bg, mixed) + .05f) / (Math.min(bg, mixed) + .05f);
    if (ratio >= 2.4f) continue;
    // Choose a soft edge with more contrast against the actual background.
    if (bg >= .18f) lostLightStrokes += s.coverage;
    else lostDarkStrokes += s.coverage;
   }
   if (lostLightStrokes + lostDarkStrokes < total * .18f) return Edge.NONE;
   return lostLightStrokes >= lostDarkStrokes ? Edge.DARK : Edge.LIGHT;
  }

  byte[] pixels(Edge edge) {
   return switch (edge) {
    case NONE -> original;
    case DARK -> dark;
    case LIGHT -> light;
   };
  }
 }
 @FunctionalInterface interface SurfaceColor { int at(float x, float y); }

 static Artwork decode(byte[] png, Options options, BooleanSupplier cancelled) throws IOException {
  DiscArtwork.checkCancelled(cancelled);
  if (png.length < 24 || (png[0] & 255) != 137) return null;
  int[] dimensions = DiscArtwork.dimensions(png);
  try (var input = new DiscArtwork.ArtworkInput(png, cancelled)) {
   var readers = ImageIO.getImageReaders(input);
   boolean supported = readers.hasNext();
   DiscArtwork.checkCancelled(cancelled);
   if (!supported) return null;
   var reader = readers.next();
   try {
    if (!reader.getFormatName().equalsIgnoreCase("PNG")) return null;
    reader.setInput(input, true, true);
    var params = reader.getDefaultReadParam();
    int step = Math.max(1, Math.max(dimensions[0], dimensions[1]) / (MAX_SIDE * 2));
    params.setSourceSubsampling(step, step, 0, 0);
    var image = reader.read(0, params);
    if (image == null) return null;
    try { return prepare(image, options, cancelled); } finally { image.flush(); }
   } finally { reader.dispose(); }
  }
 }

 private static Artwork prepare(BufferedImage image, Options options, BooleanSupplier cancelled) throws IOException {
  if (!image.getColorModel().hasAlpha()) return null;
  int left = image.getWidth(), top = image.getHeight(), right = -1, bottom = -1;
  boolean transparent = false;
  for (int y = 0; y < image.getHeight(); y++) {
   DiscArtwork.checkCancelled(cancelled);
   for (int x = 0; x < image.getWidth(); x++) {
    int alpha = image.getRGB(x, y) >>> 24;
    if (alpha == 0) transparent = true;
    if (alpha < 16) continue;
    left = Math.min(left, x);
    top = Math.min(top, y);
    right = Math.max(right, x);
    bottom = Math.max(bottom, y);
   }
  }
  if (!transparent || right < left) return null;
  int sourceWidth = right - left + 1, sourceHeight = bottom - top + 1;
  float scale = Math.min(1, (MAX_SIDE - 8f) / Math.max(sourceWidth, sourceHeight));
  int w = Math.max(1, Math.round(sourceWidth * scale)), h = Math.max(1, Math.round(sourceHeight * scale));
  var ink = new BufferedImage(w + 8, h + 8, BufferedImage.TYPE_INT_ARGB_PRE);
  var graphics = ink.createGraphics();
  try {
   graphics.setComposite(AlphaComposite.Src);
   graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
   graphics.drawImage(image, 4, 4, w + 4, h + 4, left, top, right + 1, bottom + 1, null);
  } finally { graphics.dispose(); }
  try {
   var samples = samples(ink);
   if (samples.isEmpty()) return null;
   byte[] original = DiscArtwork.pixels(ink);
   var direction = CoverSignatureDirection.detect(original, ink.getWidth(), ink.getHeight(), cancelled);
   return new Artwork(ink.getWidth(), ink.getHeight(), original,
       options.autoContrast ? outlined(ink, 0x090c12, cancelled) : original,
       options.autoContrast ? outlined(ink, 0xf5f6f8, cancelled) : original, samples, options, direction);
  } finally { ink.flush(); }
 }

 private static List<Sample> samples(BufferedImage ink) {
  int width = ink.getWidth(), height = ink.getHeight();
  int columns = Math.min(width, 24), rows = Math.min(height, 14);
  var samples = new ArrayList<Sample>(columns * rows);
  for (int row = 0; row < rows; row++) {
   for (int col = 0; col < columns; col++) {
    int best = 0, bestX = 0, bestY = 0;
    for (int y = row * height / rows; y < (row + 1) * height / rows; y++) {
     for (int x = col * width / columns; x < (col + 1) * width / columns; x++) {
      int argb = ink.getRGB(x, y);
      if ((argb >>> 24) > (best >>> 24)) { best = argb; bestX = x; bestY = y; }
     }
    }
    if ((best >>> 24) >= 32) {
     samples.add(new Sample((bestX + .5f) / width, (bestY + .5f) / height, luma(best), (best >>> 24) / 255f));
    }
   }
  }
  return List.copyOf(samples);
 }

 private static byte[] outlined(BufferedImage ink, int color, BooleanSupplier cancelled) throws IOException {
  int width = ink.getWidth(), height = ink.getHeight();
  int[] source = ink.getRGB(0, 0, width, height, null, 0, width);
  int radius = Math.clamp(Math.round(width * .005f), 1, 3);
  var out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
  try {
   for (int y = 0; y < height; y++) {
    DiscArtwork.checkCancelled(cancelled);
    for (int x = 0; x < width; x++) {
     int edge = 0;
     for (int dy = -radius; dy <= radius; dy++) {
      if (y + dy < 0 || y + dy >= height) continue;
      for (int dx = -radius; dx <= radius; dx++) {
       if (x + dx < 0 || x + dx >= width) continue;
       int alpha = source[(y + dy) * width + x + dx] >>> 24;
       int weight = (dx * dx + dy * dy > radius * radius) ? 1 : 2;
       edge = Math.max(edge, alpha * weight);
      }
     }
     if (edge != 0) out.setRGB(x, y, (edge / 3) << 24 | color);
    }
   }
   var graphics = out.createGraphics();
   try { graphics.drawImage(ink, 0, 0, null); } finally { graphics.dispose(); }
   return DiscArtwork.pixels(out);
  } finally { out.flush(); }
 }

 private static float luma(int rgb) {
  return .2126f * LINEAR[rgb >> 16 & 255] + .7152f * LINEAR[rgb >> 8 & 255] + .0722f * LINEAR[rgb & 255];
 }

 private static final float[] LINEAR = new float[256];
 static {
  for (int i = 0; i < LINEAR.length; i++) {
   float channel = i / 255f;
   LINEAR[i] = channel <= .04045f ? channel / 12.92f : (float) Math.pow((channel + .055f) / 1.055f, 2.4);
  }
 }
}
