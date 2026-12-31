package io.github.tigerjx95.spwcdprobe;
import com.xuncorp.spw.workshop.api.config.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.*;
import javax.swing.SwingUtilities;
/** Uses the host's persisted settings; only UI-state publication runs on the EDT. */
final class DiscSettings implements AutoCloseable {
 static final String FRONT_KEY="disc_in_front";
 static final String ROTATE_KEY="disc_rotation";
 static final String VINYL_KEY="disc_vinyl";
 static final String STYLE_KEY="disc_style";
 static final String ALBUM_STYLES_KEY="album_styles";
 static final String APPEARANCE_CONFIG="disc_appearance.json";
 static final String VINYL_COLOR_KEY="disc_vinyl_color";
 static final String MOTION_SPEED_KEY="disc_motion_speed";
 static final String MOTION_STYLE_KEY="disc_motion_style";
 static final int PATTERN_TRANSPARENCY=18;
 static final String PACKAGING_KEY="case_packaging";
 enum Packaging { JEWEL, GATEFOLD }
 static final String TRIM_COVER_KEY="cover_white_border_mode";
 static final String COVER_FRAMING_KEY="cover_framing";
 static final String LEGACY_TRIM_COVER_KEY="trim_cover_white_borders";
 static final String ROTATION_SPEED_KEY="disc_rotation_speed";
 static final String LOCAL_NAMES_KEY="disc_local_names";
 static final int VINYL_COLOR_SALT=java.util.concurrent.ThreadLocalRandom.current().nextInt();
 enum VinylColor implements VinylDye {
  BLACK("黑色",0x555555), BLUE("海洋蓝",0x25b5d6), GREEN("翡翠绿",0x4ec68b),
  AMBER("琥珀金",0xffaa16), PURPLE("鸢尾紫",0xb98de1), PINK("樱花粉",0xf4a8cb), RED("玫瑰红",0xd25970), RANDOM("随机色",0x25b5d6);
  private static final List<VinylColor> PALETTE=List.of(BLUE,GREEN,AMBER,PURPLE,PINK,RED);
  VinylColor resolve(String album,String albumArtist,String artist,int year,String path,int salt){
   if(this!=RANDOM)return this;
   int key=AlbumKey.of(album,albumArtist,artist,year,path).colorHash();
   return randomFor(key,salt);
  }
  static VinylColor randomFor(int key,int salt){
   int mixed=(key^salt)*0x9e3779b9;
   return PALETTE.get(Math.floorMod(mixed^(mixed>>>16),PALETTE.size()));
  }
  final String label;
  private final int rgb;
  VinylColor(String label,int rgb){this.label=label;this.rgb=rgb;}
  public int rgb(){return rgb;}
 }
 // Zero is a sampled neutral sleeve. Unavailable pixels must never enter the lottery.
 sealed interface VinylDye permits VinylColor,CoverDye {
  VinylDye PENDING=new CoverDye(0x878787);
  int rgb();
  static VinylDye fromCover(int tint,int albumHash){
   if(tint>0)return new CoverDye(tint);
   return tint==0?VinylColor.randomFor(albumHash,VINYL_COLOR_SALT):PENDING;
  }
  default int shade(int level){
   int rgb=rgb();
   int red=(rgb>>16&255)*level/85;
   int green=(rgb>>8&255)*level/85;
   int blue=(rgb&255)*level/85;
   return 0xff000000|red<<16|green<<8|blue;
  }
 }
 record CoverDye(int rgb) implements VinylDye {
  CoverDye{if((rgb&0xff000000)!=0)throw new IllegalArgumentException("Invalid RGB");}
  @Override public String toString(){return "RGB";}
 }
 enum ReelColor {
  SILVER("拉丝银",0xa7a8ab,0xb5b7bb,55), GOLD("香槟金",0xc9a879,0xc9aa79,35),
  ORANGE("活力橙",0xff6710,0xcd9175,12), WHITE("象牙白",0xf5f4f1,0xaaaeb1,3),
  GRAPHITE("石墨灰",0x484a50,0x787b80,37), WINE("深酒红",0x682332,0x9a4355,35),
  RANDOM("随机色",0xff6710,0xcd9175,12);
  static final ReelColor DEFAULT=SILVER;
  static final List<ReelColor> PALETTE=List.of(ORANGE,WHITE,SILVER,GOLD,GRAPHITE,WINE);
  final String label;
  final int rgb, trim, sheen;
  ReelColor(String label,int rgb,int trim,int sheen){
   this.label=label;this.rgb=rgb;this.trim=trim;this.sheen=sheen;
  }
 }
 record AlbumKey(String album,String artist,int year,String path){
  static AlbumKey of(String album,String albumArtist,String artist,int year,String path){
   return album==null||album.isBlank()?new AlbumKey(null,null,0,path):
    new AlbumKey(album,albumArtist==null||albumArtist.isBlank()?artist:albumArtist,year,null);
  }
  int colorHash(){
   // Match Objects.hash(album,artist,year) without the varargs array on rotating frames.
   return album==null?Objects.hashCode(path):31*(31*(31+album.hashCode())+Objects.hashCode(artist))+year;
  }
 }
 static final class ReelRandom {
  private AlbumKey album;
  private ReelColor color;
  synchronized ReelColor resolve(AlbumKey next){
   if(!next.equals(album)){
    var palette=ReelColor.PALETTE;
    int previous=palette.indexOf(color==null?ReelColor.RANDOM:color);
    int pick=java.util.concurrent.ThreadLocalRandom.current().nextInt(palette.size()-(previous<0?0:1));
    if(previous>=0&&pick>=previous)pick++;
    color=palette.get(pick);
    album=next;
   }
   return color;
  }
 }
 enum Style {
  CD("专辑封面 CD"), BLACK_VINYL("经典黑胶唱片"), COLORED_VINYL("彩胶唱片"), REEL("开盘磁带"), REEL_COVER("专辑封面开盘磁带");
  final String label;
  Style(String label){this.label=label;}
  boolean reel(){return this==REEL||this==REEL_COVER;}
  boolean vinyl(){return this==BLACK_VINYL||this==COLORED_VINYL;}
  Style forMissingCover(boolean missing){return missing?CD:this;}
 }
 enum ArtworkKind { CUSTOM, GENERATED, UNKNOWN }
 record ArtworkSource(String description,ArtworkKind kind){
  ArtworkSource(String description){this(description,ArtworkKind.UNKNOWN);}
  boolean customImage(){return kind==ArtworkKind.CUSTOM;}
 }
 record Appearance(Style style,VinylColor color,ReelColor reelColor,VinylLabelFraming vinylLabel,
                   boolean patterned,VinylPattern.Shape fixedPattern,boolean followCover,CoverDye picked){
  Appearance(Style style,VinylColor color,ReelColor reelColor,VinylLabelFraming label,
      boolean patterned,VinylPattern.Shape shape,boolean followCover){
   this(style,color,reelColor,label,patterned,shape,followCover,null);
  }
  // Legacy pattern choices have no explicit color source. Start with the stored
  // vinyl palette. Only an explicit opt-in may override that color.
  Appearance(Style style,VinylColor color,ReelColor reelColor,VinylLabelFraming vinylLabel,
      boolean patterned,VinylPattern.Shape fixedPattern){
   this(style,color,reelColor,vinylLabel,patterned,fixedPattern,false);
  }
  Appearance(Style style,VinylColor color,ReelColor reelColor,VinylLabelFraming vinylLabel,boolean patterned){
   this(style,color,reelColor,vinylLabel,patterned,null);
  }
  Appearance(Style style,VinylColor color,ReelColor reelColor,VinylLabelFraming vinylLabel){
   this(style,color,reelColor,vinylLabel,false);
  }
  boolean usePattern(){return style==Style.COLORED_VINYL&&patterned;}
  Appearance(Style style,VinylColor color,ReelColor reelColor){this(style,color,reelColor,VinylLabelFraming.DEFAULT);}
  Appearance(Style style,VinylColor color){this(style,color,ReelColor.DEFAULT);}
  Appearance {
   if(picked!=null&&followCover)throw new IllegalArgumentException("Only one color source");
   if(color==VinylColor.BLACK)color=VinylColor.BLUE;
   if(!patterned)fixedPattern=null;
   if(style!=Style.COLORED_VINYL)vinylLabel=VinylLabelFraming.DEFAULT;
  }
  String colorChoice(){return picked!=null?"MANUAL":followCover?"COVER":color.name();}
  String colorLabel(){return picked!=null?"手动取色":followCover?"随封面配色":color.label;}
  // The legacy enum slot is retained for round-tripping. It is inactive in both RGB modes.
  VinylDye renderBase(){
   if(style!=Style.COLORED_VINYL)return VinylColor.BLACK;
   return picked!=null?picked:followCover?VinylDye.PENDING:color;
  }
  String displayName(){
   if(style==Style.COLORED_VINYL&&(DiscText.traditional(DiscText.locale())||"en".equals(DiscText.locale().getLanguage()))){
    String part=!patterned?DiscText.text("纯色"):fixedPattern==null?DiscText.text("随机花纹"):fixedPattern.title(DiscText.locale());
    return DiscText.text(style.label)+" · "+part+" · "+DiscText.text(colorLabel());
   }
   return switch(style){
    case REEL -> reelColor.label+style.label;
    case COLORED_VINYL -> !patterned?(picked!=null||followCover?"纯色彩胶（"+colorLabel()+"）":color.label+style.label)
        :(fixedPattern==null?"随机花纹":fixedPattern.title)+"彩胶（"+colorLabel()+"）";
    default -> style.label;
   };
  }
  VinylColor finish(){return style==Style.COLORED_VINYL?color:VinylColor.BLACK;}
 }
 enum FramingTarget {
  BLACK_VINYL("黑胶"), COLORED_VINYL("彩胶"), BOTH_VINYL("黑胶和彩胶"),
  CD("CD"), REEL_COVER(Style.REEL_COVER.label), BOTH_DISC("CD 和"+Style.REEL_COVER.label);

  final String label;
  FramingTarget(String label){this.label=label;}

  boolean accepts(Style style){
   return switch(this){
    case BLACK_VINYL -> style==Style.BLACK_VINYL;
    case COLORED_VINYL -> style==Style.COLORED_VINYL;
    case BOTH_VINYL -> style.vinyl();
    case CD -> style==Style.CD;
    case REEL_COVER -> style==Style.REEL_COVER;
    case BOTH_DISC -> style==Style.CD||style==Style.REEL_COVER;
   };
  }

  boolean vinyl(){return this==BLACK_VINYL||this==COLORED_VINYL||this==BOTH_VINYL;}
 }
 record FramingChoice(FramingTarget target,VinylLabelFraming framing){
  VinylLabelFraming forStyle(Style style){return target.accepts(style)?framing:null;}
  String encode(){return target.name()+":"+framing.encode();}

  static FramingChoice decode(String value,boolean vinyl){
   if(value.equals("-"))return null;
   int split=value.indexOf(':');
   if(split<0)return vinyl?new FramingChoice(FramingTarget.COLORED_VINYL,VinylLabelFraming.decode(value)):null;
   var target=FramingTarget.valueOf(value.substring(0,split));
   return target.vinyl()==vinyl?new FramingChoice(target,VinylLabelFraming.decode(value.substring(split+1))):null;
  }
 }
 record AlbumFraming(FramingChoice label,VinylLabelFraming cd,VinylLabelFraming reel){
  static final AlbumFraming FOLLOW=new AlbumFraming(null,null,null);

  VinylLabelFraming forStyle(Style style){
   return switch(style){
    case BLACK_VINYL,COLORED_VINYL -> label==null?null:label.forStyle(style);
    case CD -> cd;
    case REEL_COVER -> reel;
    case REEL -> null;
   };
  }

  String encode(){return (label==null?"-":label.encode())+" "+encode(cd)+" "+encode(reel);}
  private static String encode(VinylLabelFraming framing){return framing==null?"-":framing.encode();}
  private static VinylLabelFraming decodeFace(String value){
   return value.equals("-")?null:VinylLabelFraming.decode(value);
  }

  static AlbumFraming decode(String[] fields){
   var label=FramingChoice.decode(fields[3],true);
   if(fields.length==6)return new AlbumFraming(label,decodeFace(fields[4]),decodeFace(fields[5]));
   // Previous versions stored one optional face crop with a CD/reel scope.
   var face=fields.length==5?FramingChoice.decode(fields[4],false):null;
   return face==null?new AlbumFraming(label,null,null):
       new AlbumFraming(label,face.forStyle(Style.CD),face.forStyle(Style.REEL_COVER));
  }
 }
 record CoverFraming(CoverWhiteBorders.Mode mode,Map<AlbumKey,AlbumFraming> albums,Map<String,FramingChoice> presets){
  AlbumFraming forAlbum(AlbumKey album){return album==null?AlbumFraming.FOLLOW:albums.getOrDefault(album,AlbumFraming.FOLLOW);}
 }
 record Values(int amount,boolean front,boolean rotate,Appearance appearance,DiscSpeed motionSpeed,DiscSpeed rotationSpeed,LocalDiscService.LookupOrder lookupOrder,CoverWhiteBorders.Mode trimCover,Map<AlbumKey,Appearance> albumStyles,Map<AlbumKey,AlbumFraming> albumFramings,DiscMotionStyle motionStyle,Packaging packaging){
  Values(int amount,boolean front,boolean rotate,boolean vinyl,DiscSpeed motionSpeed,DiscSpeed rotationSpeed){
   this(amount,front,rotate,new Appearance(vinyl?Style.BLACK_VINYL:Style.CD,VinylColor.BLUE),motionSpeed,rotationSpeed,LocalDiscService.LookupOrder.DEFAULT,CoverWhiteBorders.Mode.OFF,Map.of(),Map.of(),DiscMotionStyle.CLASSIC,Packaging.JEWEL);
  }
  Values(int amount,boolean front,boolean rotate,boolean vinyl){this(amount,front,rotate,vinyl,DiscSpeed.STANDARD,DiscSpeed.STANDARD);}
  Appearance appearanceFor(AlbumKey album){return album==null?appearance:albumStyles.getOrDefault(album,appearance);}
  VinylLabelFraming framingFor(AlbumKey album,Style style){
   var framing=album==null?null:albumFramings.get(album);
   return framing==null?null:framing.forStyle(style);
  }
  boolean vinyl(){return appearance.style().vinyl();}
  VinylColor vinylColor(){return appearance.finish();}
 }
 static final Values DEFAULT=new Values(DiscExposure.DEFAULT,false,false,false);
 private final ConfigManager manager;
 private final ConfigHelper appearanceConfig;
 private WatchService preferenceWatch;
 private Thread preferenceThread;
 private volatile Map<AlbumKey,Appearance> albumStyles=Map.of();
 private volatile CoverFraming coverFraming;
 private volatile LocalDiscService.LookupOrder localOrder=LocalDiscService.LookupOrder.DEFAULT;
 // The host can hand the native list a different helper from getConfig().
 // Keep the last native snapshot even if its EDT publication is still queued.
 private final Object snapshotLock=new Object();
 private volatile Values latest=DEFAULT;
 private volatile long nativeRevision;
 Values entrySettings(){return latest;}
 private Values displayed=DEFAULT; // Published together with player settings; dialog reads run on the EDT.
 private final Consumer<Values> update;
 private final AtomicLong revision=new AtomicLong();
 private final Consumer<ConfigHelper> listener=this::changed;
 private volatile boolean active=true;
 private DiscOrderDialog orderDialog;
 private CaseOptionsDialog caseDialog;
 private DiscAppearanceDialog appearanceDialog;
 Function<AlbumKey,VinylDye> previewTint=album->null;
 private final Function<AlbumKey,CompletableFuture<java.awt.image.BufferedImage>> pickerSource;
 CompletableFuture<java.awt.image.BufferedImage> pickerCover(AlbumKey album){return pickerSource.apply(album);}
 private CoverFramingDialog framingDialog;
 DiscSettings(ConfigManager manager,Consumer<Values> update){
  this(manager,update,()->new ArtworkSource("盘面来源暂不可用"),()->null);
 }
 DiscSettings(ConfigManager manager,Consumer<Values> update,Supplier<ArtworkSource> artworkSource,Supplier<AlbumKey> playingAlbum){
  this(manager,update,artworkSource,playingAlbum,appearance->{});
 }
 DiscSettings(ConfigManager manager,Consumer<Values> update,Supplier<ArtworkSource> artworkSource,Supplier<AlbumKey> playingAlbum,
     Consumer<Appearance> prepareDefault){
  this(manager,update,artworkSource,()->new DiscAppearanceDialog.PlayingArtwork(playingAlbum.get(),artworkSource.get()),prepareDefault,(album,color)->null,new PlayingCoverPreview(entry->FramingAlbumLibrary.cover(entry,480)),()->null);
 }
 DiscSettings(ConfigManager manager,Consumer<Values> update,Supplier<ArtworkSource> artworkSource,Supplier<DiscAppearanceDialog.PlayingArtwork> playingArtwork,
     Consumer<Appearance> prepareDefault,BiFunction<AlbumKey,VinylColor,VinylLabelEditor.Sample> labelSample,PlayingCoverPreview previews,
     Supplier<FramingAlbumLibrary.Entry> playingEntry){
  this.manager=manager;this.update=update;
  try{
   appearanceConfig=manager.getConfig(APPEARANCE_CONFIG);
   // Re-enabling a plugin can hand us the helper that predates the
   // last dialog save. Refresh before migration or any appearance write.
   // Never hit the filesystem during a paint or a page transition.
   refreshAppearanceProfile(appearanceConfig);
   var runtimeConfig=manager.getConfig("config.json");
   // A native control may save an out-of-date config.json. Once confirmed
   // in the linked editor both keys belong to the plugin's own profile.
   savedTransition=new Transition(profileChoice(appearanceConfig,MOTION_STYLE_KEY,DiscMotionStyle.class),
       profileChoice(appearanceConfig,PACKAGING_KEY,Packaging.class));
   if(!savedTransition.complete())migrateMotionStyle(runtimeConfig);
   migrateAppearance(runtimeConfig);
   albumStyles=readAlbumStyles();
   coverFraming=readCoverFraming();
   localOrder=readOrder(runtimeConfig);
   latest=read(runtimeConfig);
   manager.addConfigChangeListener("config.json",listener);
   publish(latest);
   caseDialog=new CaseOptionsDialog(this);
   orderDialog=new DiscOrderDialog(this,artworkSource);
   pickerSource=album->{
    var entry=playingEntry.get();
    if(entry==null||!entry.key().equals(album))return CompletableFuture.completedFuture(null);
    return previews.forOpening(entry);
   };
   appearanceDialog=new DiscAppearanceDialog(this,playingArtwork,prepareDefault);
   framingDialog=new CoverFramingDialog(this,playingEntry,labelSample,previews);
  }catch(RuntimeException|LinkageError error){
   try{close();}catch(RuntimeException|LinkageError cleanup){if(cleanup!=error)error.addSuppressed(cleanup);}
   throw error;
  }
 }
 private static void refreshAppearanceProfile(ConfigHelper profile){
  try{
   Path file=profile.getConfigPath();
   if(file!=null&&file.getFileName()!=null&&file.getFileName().toString().equals(APPEARANCE_CONFIG)
       &&Files.isRegularFile(file)&&Files.size(file)>1)profile.reload();
  }catch(IOException|RuntimeException unavailable){ /* Use the last readable helper. */ }
 }
 private Values read(ConfigHelper config){
  int amount;boolean front;
  try{amount=DiscExposure.percent(config.get(DiscExposure.KEY,50f));}
  catch(RuntimeException invalid){amount=DiscExposure.DEFAULT;}
  try{Object value=config.get(FRONT_KEY,false);front=Boolean.TRUE.equals(value)||value instanceof String s&&s.equalsIgnoreCase("true");}
  catch(RuntimeException invalid){front=false;}
  boolean rotate;
  try{Object value=config.get(ROTATE_KEY,false);rotate=Boolean.TRUE.equals(value)||value instanceof String text&&text.equalsIgnoreCase("true");}
  catch(RuntimeException invalid){rotate=false;}
  var framing=coverFraming;
  var mode=framing.mode()==null?trimCover(config):framing.mode();
  var transition=savedTransition;
  if(!transition.complete())transition=transition.withFallback(transition(config,latest));
  return new Values(amount,front,rotate,appearance(config),speed(config,MOTION_SPEED_KEY),speed(config,ROTATION_SPEED_KEY),localOrder,mode,albumStyles,framing.albums(),transition.style(),transition.packaging());
 }
 static CoverWhiteBorders.Mode trimCover(ConfigHelper config){
  try{
   String mode=config.get(TRIM_COVER_KEY,"");
   if(!mode.isEmpty())return CoverWhiteBorders.Mode.valueOf(mode);
   return Boolean.parseBoolean(String.valueOf(config.get(LEGACY_TRIM_COVER_KEY,false)))
     ?CoverWhiteBorders.Mode.PAIRED:CoverWhiteBorders.Mode.OFF;
  }catch(RuntimeException invalid){return CoverWhiteBorders.Mode.OFF;}
 }
 Appearance displayedAppearance(){return displayed.appearance();}
 CoverFraming displayedFraming(){
  var saved=coverFraming;
  return saved.mode()==null?new CoverFraming(displayed.trimCover(),saved.albums(),saved.presets()):saved;
 }
 Appearance appearance(){return appearance(manager.getConfig("config.json"));}
 private Appearance appearance(ConfigHelper config){
  Appearance saved=savedAppearance(appearanceConfig);
  if(saved!=null)return saved;
  return previousAppearance(config);
 }
 private static Appearance savedAppearance(ConfigHelper config){
  try{
   var global=decodeAppearance(config.get(STYLE_KEY,""));
   return global!=null&&global.picked()==null?global:null;
  }
  catch(RuntimeException invalid){return null;}
 }
 private static Appearance decodeAppearance(String value){
  String[] saved=value.split(":",-1);
  if(saved.length<2||saved.length>4)return null;
  boolean solidCover=saved.length==4&&"SOLID+COVER".equals(saved[3]);
  boolean patterned=saved.length==4&&!solidCover;
  VinylPattern.Shape shape=null;
  String[] swatch=saved[1].split("~",-1);
  if(swatch.length>2||swatch.length==2&&!swatch[1].matches("[0-9A-Fa-f]{6}"))return null;
  var solid=VinylColor.valueOf(swatch[0]);
  var picked=swatch.length==2?new CoverDye(Integer.parseInt(swatch[1],16)):null;
  // RC14/15 used the token COVER_PATTERN even though there was no switch.
  // Only the explicit suffix opts into sampling, including for older albums.
  boolean follow=solidCover||patterned&&saved[3].endsWith("+COVER");
  if(patterned){
   String code=follow?saved[3].substring(0,saved[3].length()-"+COVER".length()):saved[3];
   if(!"COVER_PATTERN".equals(code)){
    String prefix="COVER_PATTERN~";
    if(!code.startsWith(prefix))return null;
    shape=VinylPattern.Shape.decode(code.substring(prefix.length()));
   }
  }
  String[] options=saved.length>=3?saved[2].split("~",2):new String[]{ReelColor.DEFAULT.name()};
  return new Appearance(Style.valueOf(saved[0]),solid,parseReelColor(options[0]),
      options.length==2?VinylLabelFraming.decode(options[1]):VinylLabelFraming.DEFAULT,patterned,shape,follow,picked);
 }
 private static String encodeAppearance(Appearance appearance){
  String encoded=appearance.style().name()+":"+appearance.color().name();
  if(appearance.picked()!=null)encoded+="~"+Integer.toHexString(0x1000000|appearance.picked().rgb()).substring(1);
  boolean framed=!VinylLabelFraming.DEFAULT.equals(appearance.vinylLabel());
  if(appearance.patterned()||appearance.followCover()||framed||appearance.reelColor()!=ReelColor.DEFAULT)
   encoded+=":"+appearance.reelColor().name();
  if(framed)encoded+="~"+appearance.vinylLabel().encode();
  if(!appearance.patterned())return appearance.followCover()?encoded+":SOLID+COVER":encoded;
  encoded+=":COVER_PATTERN"+(appearance.fixedPattern()==null?"":"~"+appearance.fixedPattern().name());
  return appearance.followCover()?encoded+"+COVER":encoded;
 }
 Appearance albumAppearance(AlbumKey album){return albumStyles.get(album);}
 synchronized boolean saveAlbumAppearance(AlbumKey album,Appearance appearance){
  if(!active||album==null||album.album()==null)return false;
  if(Objects.equals(appearance,albumStyles.get(album)))return true;
  var framing=coverFraming;
  if(framing.mode()==null&&framing.forAlbum(album).label()!=null
      &&!saveCoverFraming(coverFraming().mode(),null,AlbumFraming.FOLLOW))return false;
  var next=new HashMap<>(albumStyles);
  if(appearance==null)next.remove(album);else next.put(album,appearance);
  var records=new StringJoiner("\n");
  next.forEach((key,value)->records.add(packAlbumField(key.album())+" "+packAlbumField(key.artist())+" "
      +key.year()+" "+encodeAppearance(value)));
  Map<AlbumKey,Appearance> snapshot=Map.copyOf(next);
  try{
   // Read runtime settings before committing so an unavailable config
   // cannot make an already persisted album update look like a failed save.
   manager.getConfig("config.json");
   String previous=appearanceConfig.get(ALBUM_STYLES_KEY,"");
   appearanceConfig.set(ALBUM_STYLES_KEY,records.toString());
   boolean saved;
   try{saved=appearanceConfig.save();}
   catch(RuntimeException invalid){saved=false;}
   if(!saved){
    appearanceConfig.set(ALBUM_STYLES_KEY,previous);
    return false;
   }
  }catch(RuntimeException invalid){return false;}
  albumStyles=snapshot;
  appearanceChanged();
  return true;
 }
 CoverFraming coverFraming(){
  var saved=coverFraming;
  return saved.mode()==null?new CoverFraming(trimCover(manager.getConfig("config.json")),saved.albums(),saved.presets()):saved;
 }
 synchronized boolean saveCoverFraming(CoverWhiteBorders.Mode mode,AlbumKey album,AlbumFraming framing){
  var edited=album==null||album.album()==null?Map.<AlbumKey,AlbumFraming>of():Map.of(album,framing);
  return saveCoverFraming(mode,edited,coverFraming.presets());
 }
 synchronized boolean saveCoverFraming(CoverWhiteBorders.Mode mode,Map<AlbumKey,AlbumFraming> edited,Map<String,FramingChoice> presets){
  if(!active)return false;
  var albums=new HashMap<>(coverFraming.albums());
  edited.forEach((album,framing)->{
   if(album.album()==null)return;
   if(AlbumFraming.FOLLOW.equals(framing))albums.remove(album);else albums.put(album,framing);
  });
  var next=new CoverFraming(mode,Map.copyOf(albums),Map.copyOf(presets));
  if(next.equals(coverFraming))return true;
  var records=new StringJoiner("\n").add(mode.name());
  next.albums().forEach((key,value)->records.add(packAlbumField(key.album())+" "+packAlbumField(key.artist())+" "
      +key.year()+" "+value.encode()));
  next.presets().forEach((name,preset)->records.add("@preset "+packAlbumField(name)+" "+preset.encode()));
  manager.getConfig("config.json");
  if(!persistSetting(COVER_FRAMING_KEY,records.toString()))return false;
  coverFraming=next;
  appearanceChanged();
  return true;
 }
 private CoverFraming readCoverFraming(){
  String stored;
  try{stored=appearanceConfig.get(COVER_FRAMING_KEY,"");}
  catch(RuntimeException invalid){stored="";}
  var albums=new HashMap<AlbumKey,AlbumFraming>();
  var presets=new LinkedHashMap<String,FramingChoice>();
  if(stored.isBlank()){
   albumStyles.forEach((key,value)->{
    if(!VinylLabelFraming.DEFAULT.equals(value.vinylLabel()))
     albums.put(key,new AlbumFraming(new FramingChoice(FramingTarget.COLORED_VINYL,value.vinylLabel()),null,null));
   });
   return new CoverFraming(null,Map.copyOf(albums),Map.of());
  }
  String[] records=stored.split("\n");
  CoverWhiteBorders.Mode mode;
  try{mode=CoverWhiteBorders.Mode.valueOf(records[0]);}
  catch(IllegalArgumentException invalid){mode=CoverWhiteBorders.Mode.OFF;}
  for(int i=1;i<records.length;i++)try{
   String[] fields=records[i].split(" ",-1);
   if(fields.length==3&&fields[0].equals("@preset")){
    String name=unpackAlbumField(fields[1]);
    var target=FramingTarget.valueOf(fields[2].split(":",2)[0]);
    var choice=FramingChoice.decode(fields[2],target.vinyl());
    if(!name.isBlank()&&choice!=null&&choice.target()!=FramingTarget.BOTH_DISC)presets.put(name,choice);
    continue;
   }
   if(fields.length<4||fields.length>6)continue;
   String title=unpackAlbumField(fields[0]);
   if(title.isBlank())continue;
   String artist=fields[1].equals("-")?null:unpackAlbumField(fields[1]);
   var framing=AlbumFraming.decode(fields);
   if(!AlbumFraming.FOLLOW.equals(framing))albums.put(new AlbumKey(title,artist,Integer.parseInt(fields[2]),null),framing);
  }catch(IllegalArgumentException invalid){ /* Ignore just the damaged record. */ }
  return new CoverFraming(mode,Map.copyOf(albums),Map.copyOf(presets));
 }
 private Map<AlbumKey,Appearance> readAlbumStyles(){
  var records=new HashMap<AlbumKey,Appearance>();
  String stored;
  try{stored=appearanceConfig.get(ALBUM_STYLES_KEY,"");}
  catch(RuntimeException invalid){return Map.of();}
  for(String record:stored.split("\n"))try{
   String[] fields=record.split(" ",-1);
   if(fields.length!=4)continue;
   String title=unpackAlbumField(fields[0]);
   Appearance appearance=decodeAppearance(fields[3]);
   if(!title.isBlank()&&appearance!=null){
    String artist=fields[1].equals("-")?null:unpackAlbumField(fields[1]);
    records.put(new AlbumKey(title,artist,Integer.parseInt(fields[2]),null),appearance);
   }
  }catch(IllegalArgumentException invalid){ /* Ignore just the damaged record. */ }
  return Map.copyOf(records);
 }
 private static String packAlbumField(String text){
  return text==null?"-":Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
 }
 private static String unpackAlbumField(String text){
  return new String(Base64.getDecoder().decode(text),StandardCharsets.UTF_8);
 }
 private static ReelColor parseReelColor(String value){
  try{return ReelColor.valueOf(value);}catch(IllegalArgumentException invalid){return ReelColor.DEFAULT;}
 }
 private static Appearance previousAppearance(ConfigHelper config){
  Appearance saved=savedAppearance(config);
  if(saved!=null)return saved;
  boolean vinyl;
  try{Object value=config.get(VINYL_KEY,false);vinyl=Boolean.TRUE.equals(value)||value instanceof String text&&text.equalsIgnoreCase("true");}
  catch(RuntimeException invalid){vinyl=false;}
  VinylColor color=vinylColor(config);
  Style style=!vinyl?Style.CD:color==VinylColor.BLACK?Style.BLACK_VINYL:Style.COLORED_VINYL;
  return new Appearance(style,color);
 }
 private void migrateAppearance(ConfigHelper previous){
  if(savedAppearance(appearanceConfig)!=null)return;
  // Native preferences can save an older snapshot of config.json.
  // Copy existing choices before that file can be rewritten.
  try{
   if(savedAppearance(previous)!=null||!previous.get(VINYL_KEY,"").isEmpty()
       ||!previous.get(VINYL_COLOR_KEY,"").isEmpty()){
    persistAppearance(previousAppearance(previous));
   }
  }catch(RuntimeException invalid){ /* Use the legacy read path if migration fails. */ }
 }
 synchronized boolean saveAppearance(Appearance appearance){
  if(appearance.picked()!=null)return false;
  if(!active)return false;
  try{manager.getConfig("config.json");}
  catch(RuntimeException unavailable){return false;}
  if(!persistAppearance(appearance))return false;
  appearanceChanged();
  return true;
 }
 private boolean persistAppearance(Appearance appearance){
  return persistSetting(STYLE_KEY,encodeAppearance(appearance));
 }
 private boolean persistSetting(String key,String value){
  try{
   Object previous=appearanceConfig.get(key,"");
   appearanceConfig.set(key,value);
   try{
    if(appearanceConfig.save())return true;
   }catch(RuntimeException invalid){ /* Restore the previous value below. */ }
   appearanceConfig.set(key,previous);
  }catch(RuntimeException invalid){return false;}
  return false;
 }
 LocalDiscService.LookupOrder order(){return localOrder;}
 synchronized boolean saveOrder(LocalDiscService.LookupOrder next){
  if(!active)return false;
  try{
   manager.getConfig("config.json");
   if(!persistSetting(LOCAL_NAMES_KEY,next.encode()))return false;
   localOrder=next;
   appearanceChanged();
   return true;
  }catch(RuntimeException invalid){return false;}
 }
 private LocalDiscService.LookupOrder readOrder(ConfigHelper runtimeConfig){
  String saved=storedOrder(appearanceConfig);
  if(!saved.isBlank())return LocalDiscService.LookupOrder.parse(saved);
  String legacy=storedOrder(runtimeConfig);
  var order=LocalDiscService.LookupOrder.parse(legacy);
  if(!legacy.isBlank())persistSetting(LOCAL_NAMES_KEY,order.encode());
  return order;
 }
 private static String storedOrder(ConfigHelper config){
  try{return Objects.requireNonNullElse(config.get(LOCAL_NAMES_KEY,""),"");}
  catch(RuntimeException invalid){return "";}
 }
 private static VinylColor vinylColor(ConfigHelper config){
  try{return VinylColor.valueOf(config.get(VINYL_COLOR_KEY,VinylColor.BLACK.name()));}
  catch(RuntimeException invalid){return VinylColor.BLACK;}
 }
 private static DiscSpeed speed(ConfigHelper config,String key){
  try{return DiscSpeed.valueOf(config.get(key,DiscSpeed.STANDARD.name()));}
  catch(RuntimeException invalid){return DiscSpeed.STANDARD;}
 }
 private static Packaging packaging(ConfigHelper config,Packaging fallback){
  try{
   Object stored=config.get(PACKAGING_KEY,fallback.name());
   return switch(String.valueOf(stored).trim().toUpperCase(Locale.ROOT)){
    case "GATEFOLD","双折纸盒","1","1.0" -> Packaging.GATEFOLD;
    default -> Packaging.JEWEL;
   };
  }
  catch(RuntimeException invalid){return fallback;}
 }
 record Transition(DiscMotionStyle style,Packaging packaging){
  boolean complete(){return style!=null&&packaging!=null;}
  Transition withFallback(Transition fallback){
   if(style==null&&packaging==null)return fallback;
   return new Transition(style!=null?style:fallback.style(),packaging!=null?packaging:fallback.packaging());
  }
 }
 // Keep only what the profile actually contains. A resolved fallback is not
 // a saved choice until the user confirms both fields in the editor.
 private volatile Transition savedTransition;
 private static <T extends Enum<T>> T profileChoice(ConfigHelper config,String key,Class<T> type){
  try{return Enum.valueOf(type,motionCode(config.get(key,"")));}
  catch(RuntimeException absent){return null;}
 }
 // One file write, one publication. Keep the two settings independent,
 // and retain the previous package while the packing row is disabled.
 synchronized boolean saveTransition(Transition next){
  if(!active||next==null||!next.complete())return false;
  if(next.style()!=DiscMotionStyle.JEWEL_CASE)next=new Transition(next.style(),latest.packaging());
  if(next.equals(savedTransition))return true;
  var profile=appearanceConfig;
  try{
   Object style=profile.get(MOTION_STYLE_KEY,""),pack=profile.get(PACKAGING_KEY,"");
   boolean saved=false;
   try{
    profile.set(MOTION_STYLE_KEY,next.style().name());
    profile.set(PACKAGING_KEY,next.packaging().name());
    saved=profile.save();
   }finally{
    if(!saved)try{profile.set(MOTION_STYLE_KEY,style);}finally{profile.set(PACKAGING_KEY,pack);}
   }
   if(!saved)return false;
  }catch(RuntimeException failure){return false;}
  synchronized(snapshotLock){
   savedTransition=next;
   var v=latest;
   queue(new Values(v.amount(),v.front(),v.rotate(),v.appearance(),v.motionSpeed(),v.rotationSpeed(),v.lookupOrder(),
       v.trimCover(),v.albumStyles(),v.albumFramings(),next.style(),next.packaging()));
  }
  return true;
 }
 // A legacy combined code is authoritative until migration succeeds.
 private static String motionCode(Object saved){
  return String.valueOf(saved).trim().toUpperCase(Locale.ROOT);
 }
 private static Transition transition(ConfigHelper config){return transition(config,DEFAULT);}
 private static Transition transition(ConfigHelper config,Values last){
  String code;
  try{code=motionCode(config.get(MOTION_STYLE_KEY,""));}
  catch(RuntimeException unavailable){code="";}
  // A callback from the native slider may omit the two legacy keys.
  // Absence is not an instruction to leave the case. A named motion
  // (including CLASSIC), a saved editor choice and zero exposure still win.
  var pack=packaging(config,last.packaging());
  return switch(code){
   case "" -> new Transition(last.motionStyle(),pack);
   case "CLEAR_CASE","唱片盒（透明盒）","透明盒" -> new Transition(DiscMotionStyle.JEWEL_CASE,Packaging.JEWEL);
   case "GATEFOLD_CASE","唱片盒（双折纸盒）","双折纸盒","3","3.0" -> new Transition(DiscMotionStyle.JEWEL_CASE,Packaging.GATEFOLD);
   case "JEWEL_CASE","唱片盒","2","2.0" -> new Transition(DiscMotionStyle.JEWEL_CASE,pack);
   case "ROLLING","滚动出碟","1","1.0" -> new Transition(DiscMotionStyle.ROLLING,pack);
   default -> new Transition(DiscMotionStyle.CLASSIC,pack);
  };
 }
 private static void migrateMotionStyle(ConfigHelper config){
  try{
   Object old=config.get(MOTION_STYLE_KEY,"");
   String code=motionCode(old);
   // Decode both fields before touching either one. Persist a former
   // combined choice in one save, retaining other settings as-is.
   boolean combined=switch(code){
    case "CLEAR_CASE","唱片盒（透明盒）","透明盒","GATEFOLD_CASE","唱片盒（双折纸盒）","双折纸盒","3","3.0" -> true;
    default -> false;
   };
   var choice=transition(config);
   String next=choice.style().name();
   if(!combined&&!code.equals("PERSPECTIVE")&&!code.equals("唱片盒")
       &&!code.matches("[012](?:[.]0)?")&&!code.equals("经典平移")&&!code.equals("滚动出碟"))return;
   Object previous=config.get(PACKAGING_KEY,Packaging.JEWEL.name());
   boolean saved=false;
   try{
    if(combined)config.set(PACKAGING_KEY,choice.packaging().name());
    config.set(MOTION_STYLE_KEY,next);
    saved=config.save();
   }finally{
    if(!saved){
     try{config.set(MOTION_STYLE_KEY,old);}
     finally{if(combined)config.set(PACKAGING_KEY,previous);}
    }
   }
  }catch(RuntimeException unavailable){ /* Read-only profiles are decoded in transition(). */ }
 }
 private void publish(Values value){
  displayed=value;
  update.accept(value);
 }
 // Native exposure and any legacy snapshot must survive unrelated dialog saves.
 // Saving a plugin-owned preference must not read those fields from a stale helper.
 private void appearanceChanged(){
  synchronized(snapshotLock){
   if(!active)return;
   var old=latest;
   var framing=coverFraming;
   var appearance=savedAppearance(appearanceConfig);
   queue(new Values(old.amount(),old.front(),old.rotate(),appearance==null?old.appearance():appearance,
       old.motionSpeed(),old.rotationSpeed(),localOrder,framing.mode()==null?old.trimCover():framing.mode(),
       albumStyles,framing.albums(),old.motionStyle(),old.packaging()));
  }
 }
 private void changed(ConfigHelper config){
  synchronized(snapshotLock){
   if(!active||config==null)return;
   Values value;
   try{value=read(config);}catch(RuntimeException unavailable){return;}
   nativeRevision++;
   if(!value.equals(latest))queue(value);
  }
 }
 private void queue(Values next){
  latest=next;
  long ticket=revision.incrementAndGet();
  SwingUtilities.invokeLater(()->{if(active&&ticket==revision.get())publish(next);});
 }
 // Some hosts write list changes through a different ConfigManager.
 // A single blocking file subscription covers missed notifications. No
 // timer, file access or reload is added to playback/animation callbacks.
 synchronized boolean watchPreferences(){
  if(!active)return false;
  if(preferenceWatch!=null)return true;
  try{
   var config=manager.getConfig("config.json");
   Path path=config.getConfigPath();
   if(path==null||!path.getFileName().toString().equals("config.json"))return false;
   Path file=path.toAbsolutePath();
   preferenceWatch=file.getFileSystem().newWatchService();
   file.getParent().register(preferenceWatch,StandardWatchEventKinds.ENTRY_CREATE,StandardWatchEventKinds.ENTRY_MODIFY);
   var watch=preferenceWatch;
   preferenceThread=new Thread(()->watchNativeChanges(watch,file,config),"SPW Disc preferences");
   preferenceThread.setDaemon(true);
   preferenceThread.start();
   return true;
  }catch(IOException|RuntimeException|LinkageError unavailable){
   stopPreferenceWatch();
   return false; // Normal host notifications remain active.
  }
 }
 private void rereadNative(Path file,ConfigHelper config,long expected){
  try{
   if(!active||nativeRevision!=expected||Files.size(file)<2||!config.reload())return;
   synchronized(snapshotLock){
    if(!active||nativeRevision!=expected)return;
    var snapshot=read(config);
    if(!snapshot.equals(latest))queue(snapshot);
   }
  }catch(IOException|RuntimeException temporary){ /* Keep the last working selection. */ }
 }
 private void watchNativeChanges(WatchService watch,Path file,ConfigHelper config){
  try{
   // Reconcile a manager cached across plugin re-enables before sleeping.
   rereadNative(file,config,nativeRevision);
   while(active){
    var key=watch.take();
    boolean changed=false;
    for(var event:key.pollEvents())
     if(event.kind()==StandardWatchEventKinds.OVERFLOW||file.getFileName().equals(event.context()))changed=true;
    if(!key.reset())break;
    if(!changed)continue;
    // Wait for a truncate/write or atomic replace to finish. A newer
    // native callback wins. A concurrent disc-only save still merges.
    long ticket=nativeRevision;
    Thread.sleep(75);
    rereadNative(file,config,ticket);
   }
  }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
  catch(ClosedWatchServiceException closed){ /* Plugin shutdown. */ }
 }
 private void stopPreferenceWatch(){
  if(preferenceThread!=null){preferenceThread.interrupt();preferenceThread=null;}
  if(preferenceWatch!=null){
   try{preferenceWatch.close();}catch(IOException ignored){}
   preferenceWatch=null;
  }
 }
 @Override public synchronized void close(){
  if(!active)return;active=false;revision.incrementAndGet();
  stopPreferenceWatch();
  if(framingDialog!=null){framingDialog.close();framingDialog=null;}
  if(appearanceDialog!=null){appearanceDialog.close();appearanceDialog=null;}
  if(caseDialog!=null){caseDialog.close();caseDialog=null;}
  if(orderDialog!=null){orderDialog.close();orderDialog=null;}
  try{manager.removeConfigChangeListener(listener);}
  finally{if(manager instanceof AutoCloseable closeable)try{closeable.close();}catch(Exception ignored){}}
 }
}
