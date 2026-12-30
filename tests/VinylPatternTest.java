package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.awt.Container;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.swing.*;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettingsTest.check;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.*;

/** Settings, 4000 px sampling budget, rapid album changes and late raster publication. */
public class VinylPatternTest {
 static AbstractButton visible(Container parent,String text){
  for(var c:parent.getComponents())if(c.isVisible()){
   if(c instanceof AbstractButton b&&text.equals(b.getText()))return b;
   if(c instanceof Container group){var b=visible(group,text);if(b!=null)return b;}
  }
  return null;
 }
 private static AbstractButton findColor(Container p,VinylColor dye){
  for(var child:p.getComponents())if(child.isVisible()){
   if(child instanceof AbstractButton b&&b.getActionCommand().equals(dye.name())
      &&dye.label.equals(b.getAccessibleContext().getAccessibleName()))return b;
   if(child instanceof Container c){
    var button=findColor(c,dye);
    if(button!=null)return button;
   }
  }
  return null;
 }
 private static void settings()throws Exception{
  var album=AlbumKey.of("Album","Band","Singer",2026,"one.flac");
  var other=AlbumKey.of("Other","Band","Band",2026,"two.flac");
  var old=new Appearance(Style.COLORED_VINYL,VinylColor.RED,ReelColor.GOLD);
  var value=new AtomicReference<Appearance>();
  SwingUtilities.invokeAndWait(()->{
   var previewReads=new AtomicInteger();
   var panel=DiscAppearanceDialog.content(old,a->{value.set(a);return true;},()->{},()->{
    previewReads.incrementAndGet();return 0x2687ef;
   });
   check(previewReads.get()==0,"manual settings skip cover sample");
   int width=panel.getPreferredSize().width;
   int height=panel.getPreferredSize().height;
   check(visible(panel,"颜色").isSelected()&&visible(panel,"玫瑰红").isSelected(),"remembered original");
   check(visible(panel,"泼墨纹")==null&&visible(panel,"无花纹（纯色）")==null,"no shape controls on color page");
   var follow=visible(panel,"随封面配色");
   var colors=visible(panel,"随机色");
   check(colors!=null&&colors.isEnabled()&&visible(panel,"颜色").isSelected(),"independent pigment and shape");
   check(follow!=null&&!follow.isSelected()&&findColor(panel,VinylColor.RED).isSelected(),"saved color is default");
   visible(panel,"花纹").doClick(0);
   check(visible(panel,"随机色")==null&&visible(panel,"随封面配色")==null&&findColor(panel,VinylColor.RED)==null,
       "no color controls on pattern page");
   check(panel.getPreferredSize().height==height,"fixed height");
   var none=visible(panel,"无花纹（纯色）");
   check(none.isSelected()&&none.getIcon()!=null,"explicit solid option");
   visible(panel,"确认").doClick(0);
   check(value.get().equals(old),"viewing pattern choices leaves a solid disc alone");
   var random=visible(panel,"随机花纹");
   random.doClick(0);
   check(random.getIcon()!=null&&random.getIcon().getIconWidth()>=60,"dedicated shuffle disc");
   int inset=random.getInsets().left;
   for(var s:Shape.values()){
    var b=visible(panel,s.title);
    check(b.getIcon()!=null&&b.getHorizontalAlignment()==SwingConstants.LEFT&&b.getInsets().left==inset
      &&random.getHorizontalAlignment()==SwingConstants.LEFT&&random.getIcon().getIconWidth()==b.getIcon().getIconWidth(),"disc alignment");
   }
   visible(panel,"颜色").doClick(0);
   for(var dye:VinylColor.values()){
    if(dye==VinylColor.BLACK)continue;
    var pick=findColor(panel,dye);
    check(pick!=null&&pick.isEnabled()&&pick.getIcon()!=null,"six dyes plus random");
    pick.doClick(0);
    visible(panel,"确认").doClick(0);
    check(value.get().color()==dye&&value.get().finish()==dye
        &&!value.get().followCover()&&value.get().usePattern()&&value.get().fixedPattern()==null,"one shared color preserves random shape");
   }
   visible(panel,"花纹").doClick(0);
   visible(panel,"泼墨纹").doClick(0);
   visible(panel,"颜色").doClick(0);
   follow.doClick(0);
   check(previewReads.get()==1&&follow.getToolTipText().contains("占比最高"),"preview and hint use real dye");
   check(colors.isEnabled()&&!colors.isSelected()&&follow.isSelected()&&findColor(panel,VinylColor.GREEN).isEnabled(),"one source, alternatives clickable");
   check(((DefaultButtonModel)follow.getModel()).getGroup().getButtonCount()==8&&visible(panel,"手动取色")==null,"album-only sampler");
   visible(panel,"确认").doClick(0);
   check(value.get().followCover()&&value.get().fixedPattern()==Shape.INK&&value.get().colorChoice().equals("COVER")
       &&value.get().displayName().contains("随封面配色"),"follow is independent");
   var followPanel=DiscAppearanceDialog.content(value.get(),a->true,()->{});
   check(visible(followPanel,"泼墨纹").isSelected(),"pattern survives reopen");
   visible(followPanel,"颜色").doClick(0);
   check(visible(followPanel,"随封面配色").isSelected()&&!visible(followPanel,"随机色").isSelected(),"follow survives reopen");
   visible(panel,"花纹").doClick(0);
   none.doClick(0);
   visible(panel,"确认").doClick(0);
   check(!value.get().patterned()&&value.get().followCover()&&value.get().colorChoice().equals("COVER"),
       "removing ink preserves the color source");
   visible(panel,"泼墨纹").doClick(0);
   visible(panel,"颜色").doClick(0);
   follow.doClick(0);
   check(follow.isSelected()&&!colors.isSelected(),"repeated click does not toggle off");
   colors.doClick(0);
   check(!follow.isSelected(),"random clears cover choice");
   visible(panel,"花纹").doClick(0);
   check(colors.isEnabled()&&colors.isSelected()&&visible(panel,"泼墨纹").isSelected(),"restore after disabling follow");
   visible(panel,"颜色").doClick(0);
   var blue=findColor(panel,VinylColor.BLUE);
   blue.doClick(0);
   visible(panel,"花纹").doClick(0);
   visible(panel,"颜色").doClick(0);
   check(blue==visible(panel,"海洋蓝")&&blue.isSelected(),"same swatch and selection after returning to solid");
   visible(panel,"翡翠绿").doClick(0);
   visible(panel,"花纹").doClick(0);
   check(findColor(panel,VinylColor.GREEN)==null&&visible(panel,"泼墨纹").isSelected(),"changing solid updates ink");
   visible(panel,"确认").doClick(0);
   check(value.get().finish()==VinylColor.GREEN&&value.get().fixedPattern()==Shape.INK&&!value.get().followCover(),
       "ink takes the actual solid color");
   visible(panel,"颜色").doClick(0);
   findColor(panel,VinylColor.RED).doClick(0);
   visible(panel,"花纹").doClick(0);
   random.doClick(0);
   check(visible(panel,"随机花纹").isSelected(),"automatic by default");
   for(var shape:Shape.values()){
    var button=visible(panel,shape.title);
    button.doClick(0);
    check(button.isSelected()&&!visible(panel,"随机花纹").isSelected(),"mutually exclusive");
    visible(panel,"确认").doClick(0);
    check(value.get().fixedPattern()==shape&&value.get().usePattern(),"choice "+shape);
    if(shape==Shape.AMBER){
     check(value.get().renderBase()==VinylColor.RED&&!value.get().followCover(),"Amber keeps the red swatch chosen earlier");
     visible(panel,"颜色").doClick(0);
     findColor(panel,VinylColor.RED).doClick(0);
     visible(panel,"花纹").doClick(0);
     visible(panel,"确认").doClick(0);
     check(value.get().renderBase()==VinylColor.RED&&value.get().fixedPattern()==shape,"explicit recolor survives tab change");
    }
    var reopened=DiscAppearanceDialog.content(value.get(),a->{value.set(a);return true;},()->{});
    check(visible(reopened,shape.title).isSelected()&&value.get().displayName().contains(shape.title),"named choice on reopen");
    visible(reopened,"无花纹（纯色）").doClick(0);
    visible(reopened,"确认").doClick(0);
    check(value.get().equals(old),"fixed to original solid");
   }
   visible(panel,"随机花纹").doClick(0);
   check(width==panel.getPreferredSize().width,"fixed width");
   visible(panel,"经典黑胶唱片").doClick();
   check(visible(panel,"花纹")==null,"black vinyl remains independent");
   visible(panel,"彩胶唱片").doClick();
   visible(panel,"确认").doClick();
   var next=value.get();
   check(next.usePattern()&&next.fixedPattern()==null&&next.color()==VinylColor.RED&&next.reelColor()==ReelColor.GOLD,"confirmed pattern");
   var restored=DiscAppearanceDialog.content(next,a->{value.set(a);return true;},()->{});
   check(visible(restored,"花纹").isSelected(),"pattern selected on reopen");
   visible(restored,"无花纹（纯色）").doClick();
   visible(restored,"确认").doClick();
   check(old.equals(value.get()),"restores original pigment exactly");
   value.set(next);
  });
  var file=Files.createTempDirectory("disc-pattern").resolve("config.json");
  var values=new ArrayList<Values>();
  var framing=new VinylLabelFraming(new VinylLabelFraming.Crop(100,100,100,100),false,115,.5f,0);
  var framed=new Appearance(Style.COLORED_VINYL,VinylColor.RANDOM,ReelColor.DEFAULT,framing,true);
  try(var conf=new DiscSettings(new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file)),values::add)){
   check(conf.saveAppearance(value.get()),"save global");
   check(conf.saveAlbumAppearance(album,old),"save original preset");
   check(conf.saveAlbumAppearance(other,framed),"save per album pattern");
  }
  try(var conf=new DiscSettings(new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file)),values::add)){
   check(conf.appearance().equals(value.get())&&conf.albumAppearance(other).equals(framed),"restore pattern and crop");
   check(conf.albumAppearance(album).equals(old),"other album remains solid");
   check(conf.saveAlbumAppearance(album,null),"reset independent choice");
   DiscSettingsTest.flush();
   check(values.getLast().appearanceFor(album).usePattern(),"restores global pattern");
  }
 }
 private static void migrations()throws Exception{
  for(String saved:new String[]{"SWIRL","AMBER","SUNBURST","INK"}){
   var expectedShape=saved.equals("SWIRL")?Shape.FIREWORKS:saved.equals("INK")?Shape.INK:Shape.AMBER;
   var profile=Files.createTempDirectory("remap").resolve("config.json");
   var store=new DiscSettingsTest.Manager(profile,DiscSettingsTest.helper(profile));
   var key=AlbumKey.of("A","B","C",2026,"song");
   var selection=new Appearance(Style.COLORED_VINYL,VinylColor.AMBER,ReelColor.DEFAULT,VinylLabelFraming.DEFAULT,true,expectedShape,true);
   try(var old=new DiscSettings(store,v->{})){check(old.saveAlbumAppearance(key,selection),"seed album");}
   String oldAlbum=store.appearance.get(ALBUM_STYLES_KEY,"").replace("~"+expectedShape.name(),"~"+saved);
   check(oldAlbum.contains("~"+saved+"+COVER"),"legacy album token");
   store.appearance.set(ALBUM_STYLES_KEY,oldAlbum);
   store.appearance.set(STYLE_KEY,"COLORED_VINYL:AMBER:SILVER:COVER_PATTERN~"+saved+"+COVER");
   check(store.appearance.save(),"seed old pressing profile");
   try(var current=new DiscSettings(new DiscSettingsTest.Manager(profile,DiscSettingsTest.helper(profile)),v->{})){
    check(current.appearance().equals(selection)&&selection.equals(current.albumAppearance(key)),"migrate both "+saved);
   }
  }
  var file=Files.createTempDirectory("rc14-upgrade").resolve("config.json");
  var manager=new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file));
  String legacy="COLORED_VINYL:PURPLE:GOLD:COVER_PATTERN";
  manager.appearance.set(STYLE_KEY,legacy);
  check(manager.appearance.save(),"seed RC14");
  var old=new Appearance(Style.COLORED_VINYL,VinylColor.PURPLE,ReelColor.GOLD,VinylLabelFraming.DEFAULT,true);
  var framing=new VinylLabelFraming(new VinylLabelFraming.Crop(100,25,30,40),false,120,.2f,-.1f);
  var expected=new LinkedHashMap<AlbumKey,Appearance>();
  try(var conf=new DiscSettings(manager,v->{})){
   check(old.equals(conf.appearance())&&!conf.appearance().followCover(),"RC14 random style, palette default");
   var rc15=new Appearance(Style.COLORED_VINYL,VinylColor.PURPLE,ReelColor.GOLD,VinylLabelFraming.DEFAULT,true,Shape.RAYS);
   check(conf.saveAppearance(rc15)&&manager.appearance.get(STYLE_KEY,"").equals(legacy+"~RAYS"),"RC15 fixed original format");
   check(!conf.appearance().followCover()&&conf.appearance().finish()==VinylColor.PURPLE,"opt-in only");
   for(var shape:Shape.values()){
    var album=new AlbumKey("Album "+shape,"Singer",2026,null);
    var fixed=new Appearance(Style.COLORED_VINYL,VinylColor.GREEN,ReelColor.WINE,framing,true,shape);
    check(conf.saveAlbumAppearance(album,fixed),"store per album "+shape);
    expected.put(album,fixed);
    for(var dye:VinylColor.values())if(dye!=VinylColor.BLACK)for(boolean useCover:new boolean[]{false,true}){
     var key=new AlbumKey("LP "+shape+dye+useCover,"Singer",2026,null);
     var selection=new Appearance(Style.COLORED_VINYL,dye,ReelColor.GOLD,framing,true,shape,useCover);
     check(conf.saveAlbumAppearance(key,selection),"save dye source "+selection);
     expected.put(key,selection);
    }
    check(conf.saveAppearance(fixed)&&conf.appearance().equals(fixed),"save global "+shape);
   }
  }
  var other=new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file));
  try(var conf=new DiscSettings(other,v->{})){
   check(conf.appearance().fixedPattern()==Shape.INK,"global choice survives restart");
   expected.forEach((album,fixed)->check(conf.albumAppearance(album).equals(fixed),"restart "+album));
   var plain=new Appearance(Style.COLORED_VINYL,VinylColor.AMBER,ReelColor.WINE,framing,false,null,true);
   check(conf.saveAppearance(plain)&&plain.equals(conf.appearance()),"solid cover mode round trip");
   check(conf.saveAppearance(old)&&legacy.equals(other.appearance.get(STYLE_KEY,"")),"RC14 automatic encoding");
   check(conf.saveAppearance(new Appearance(Style.COLORED_VINYL,VinylColor.BLUE,ReelColor.WINE,framing,true,null,true)),
       "persist follow across global random");
  }
  try(var conf=new DiscSettings(new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file)),v->{})){
   var a=conf.appearance();
   check(a.followCover()&&a.usePattern()&&a.fixedPattern()==null&&a.color()==VinylColor.BLUE&&a.finish()==VinylColor.BLUE
       &&a.vinylLabel().equals(framing),"global pigment source and fallback survive restart");
  }
 }
 private static void inkContrast(){
  // Follow Cover preserves an album's resolved random swatch on a neutral
  // sleeve. A real cover pigment must take precedence over that swatch.
  int neutral=dominant(679,679,(x,y)->y<260?0xff242d23:0xffe9e9ea);
  check(neutral==0,"slightly green shadows are still neutral");
  boolean green=false;
  for(int salt=0;salt<60;salt++){
   var first=VinylColor.RANDOM.resolve("Album","Band","Singer A",1999,"1.flac",salt);
   var next=VinylColor.RANDOM.resolve("Album","Band","Singer B",1999,"2.flac",salt);
   check(first==next,"fallback must stay stable across the album");
   int fallback=first.shade(85);
   check(select(1,salt,neutral,fallback,Shape.INK).pigment()==first.rgb(),"random swatch fallback");
   check(select(1,salt,0xae799c,fallback,Shape.INK).pigment()==0xae799c,"cover hue overrides swatch");
   green|=first==VinylColor.GREEN;
  }
  check(green,"green is a valid random fallback");
  // The new plate carries real pools at every radius. All dyes now use
  // the same density at a given tone, without a second radial darkening pass.
  for(int tint:new int[]{0xae799c,VinylColor.PINK.rgb(),VinylColor.PURPLE.rgb(),VinylColor.GREEN.rgb(),
      0x31d0a8,0x88ffce,0x1d2831,0xafb9a2}){
   var ramp=palette(new Key(Shape.INK,tint));
   check(luma(ramp[192])-luma(ramp[43])>85,"deposits retain contrast "+tint);
   check((ramp[43]>>>24)==255&&(ramp[192]>>>24)==255
       &&strength(false,PATTERN_TRANSPARENCY)==209,"single 18 percent ink pass");
  }
 }
 private static double luma(int color){
  return .2126*(color>>16&255)+.7152*(color>>8&255)+.0722*(color&255);
 }
 private static void pigmentDepth(){
  // The same 256-entry table is used by the player, picker and label preview.
  // Reference tones from RC22 before the contrast adjustment. Guard both
  // ends of the range so a change cannot darken the ground or the edges.
  int[][] samples={
   {0x6bffd884,0xdcffbf3a,0xddffd06d,0xdffedf9b,0xdffef1d2,0xe0fefcf2}, // MARBLE
   {0x6bffd75c,0xcef0a125,0xd0ffcd38,0xd3fedf7f,0xd6fef1c5,0xd7fefae9}, // RAYS
   {0x6beba420,0xd9734005,0xd5ce8111,0xd1ffcc38,0xcdfefbee,0xcafefcf2}, // FIREWORKS
   null, // New amber pressing has its own pigment ramp.
   {0x6bffd581,0xdcffbd3b,0xddffcd6a,0xdfffdd98,0xdffff1d2,0xe0fffdf6}, // CLOUD
   {0x6bffc33d,0xd9744104,0xd5e39e1e,0xd1ffd26d,0xcdfef8e3,0xcafefbed}, // INK
  };
  for(int i=0;i<samples.length;i++){
   int[] old=samples[i];
   var shape=Shape.values()[i];
   var ramp=palette(new Key(shape,0xf2d34a));
   if(polished(shape)){
    var jade=palette(new Key(shape,VinylColor.GREEN.rgb()));
    int dark=switch(shape){case MARBLE->0x056e49;case RAYS->0x064934;case FIREWORKS->0x031815;case INK->0x00130e;default->throw new AssertionError();};
    check(jade[16]==(0xff000000|dark)&&jade[0]==0&&ramp[8]==old[0],"jade tone and unchanged edge "+shape);
    check(jade.length==257&&(jade[256]>>>24)<255&&jade[256]!=jade[104],"separate label backing "+shape);
    var gray=palette(new Key(shape,0x717171));
    for(int j=16;j<256;j++){
     int v=gray[j];
     check((v&255)==(v>>8&255)&&(v&255)==(v>>16&255),"neutral cover "+shape);
     check((jade[j]>>>24)==255,"transparency only once "+shape);
    }
    check(luma(jade[220])-luma(jade[36])>99,"depth "+shape);
    check((ramp[90]>>16&255)>(ramp[90]&255)&&ramp[90]!=jade[90],"warm recolor "+shape);
    continue;
   }
   if(shape==Shape.AMBER){
    check(VinylColor.AMBER.rgb()==0xffaa16&&"琥珀金".equals(VinylColor.AMBER.label),"RC23 gold swatch");
    var golden=palette(new Key(shape,VinylColor.AMBER.rgb()));
    for(var design:Shape.values()){
     var warm=palette(new Key(design,VinylColor.AMBER.rgb()));
     int tone=warm[101],r=tone>>16&255,g=tone>>8&255,b=tone&255;
     check(r>186&&r>g+50&&g>b+65,"gold body hue "+design);
     check(luma(warm[38])+64<luma(warm[217]),"washes out on gold "+design);
    }
    check("琥珀纹".equals(shape.title(java.util.Locale.SIMPLIFIED_CHINESE))
       &&"琥珀紋".equals(shape.title(java.util.Locale.TRADITIONAL_CHINESE))
       &&"Amber".equals(shape.title(java.util.Locale.ENGLISH)),"amber names");
    check(shape.ordinal()==3&&Shape.values().length==6&&Shape.decode("SUNBURST")==shape,"saved slot");
    var custom=palette(new Key(shape,VinylColor.RED.rgb()));
    check((custom[8]>>>24)==107&&(custom[55]>>>24)==217&&(custom[220]>>>24)==205,"recolored amber alpha");
    check(golden[0]==0&&(golden[8]>>>24)==128&&(golden[55]>>>24)==255&&(golden[220]>>>24)==255,"backlit plate coverage");
    check(strength(true,0)==255&&strength(true,18)==247&&strength(false,18)==209&&strength(true,100)==0,"backlit gold transmittance");
    check((golden[75]&255)<5&&(golden[121]&255)<5&&(golden[221]>>8&255)>137,"honey seams and gold highlights");
    check(luma(golden[42])+38<luma(golden[121])&&luma(golden[121])+42<luma(golden[225]),"amber contrast");
    check((golden[121]>>16&255)>(golden[121]>>8&255)+90&&(golden[121]&255)<38,"deep honey");
    check(!java.util.Arrays.equals(golden,palette(new Key(shape,VinylColor.GREEN.rgb()))),"amber is dyeable");
    continue;
   }
   if(shape==Shape.CLOUD){
    var ocean=new Key(shape,VinylColor.BLUE.rgb());
    var other=new Key(shape,VinylColor.GREEN.rgb());
    check(ocean.oceanCloud()&&ocean.lightRelief()&&!ocean.amberGold(),"calibrated ocean cloud");
    check(!other.oceanCloud()&&!other.lightRelief()&&!new Key(Shape.RAYS,ocean.pigment()).oceanCloud(),"cloud scope");
    var blue=palette(ocean);
    check(blue[0]==0&&(blue[10]>>>24)==160&&(blue[147]>>>24)==255,"ocean cloud coverage");
    check(luma(blue[23])+60<luma(blue[149])&&luma(blue[149])+22<luma(blue[240]),"blue cloud shadows, body and curls");
    check(!java.util.Arrays.equals(blue,palette(other)),"cloud recolors");
   }
   check(ramp[8]==old[0]&&ramp[160]==old[3]&&ramp[220]==old[4]&&ramp[255]==old[5],"background and edge "+shape);
   for(int j=1;j<=2;j++){
    int k=j==1?55:110;
    check((ramp[k]>>>24)==(old[j]>>>24),"coverage changed "+shape);
    check(luma(ramp[k])<luma(old[j])&&luma(ramp[k])>=luma(old[j])*.77-1,"deposit strength "+shape);
   }
  }
 }
 private static void colors(){
  var random=EnumSet.noneOf(VinylColor.class);
  for(int album=0;album<300;album++){
   var neutral=VinylDye.fromCover(0,album);
   check(neutral==VinylColor.randomFor(album,VINYL_COLOR_SALT)&&neutral==VinylDye.fromCover(0,album),"same session and album");
   random.add((VinylColor)neutral);
  }
  check(random.equals(EnumSet.complementOf(EnumSet.of(VinylColor.RANDOM,VinylColor.BLACK))),"all six fallbacks");
  check(VinylDye.fromCover(-1,1)==VinylDye.PENDING&&VinylDye.fromCover(-2,1)==VinylDye.PENDING,"unavailable never random");
  check(inspect(64,64,(x,y)->0x00f47722)<0&&inspect(0,1,(x,y)->0)<0,"no visible image");
  check(inspect(32,32,(x,y)->x%8==1&&y%8==1?0xff244dde:x>=26&&x<=27&&y>=26&&y<=27?0xffef4355:0xff888888)==0xef4355,
    "isolated noise cannot displace a contiguous accent");
  for(int tint:new int[]{0xff7711,0x00bf53,0x5574bb,0x89d252,0xff3200}){
   var surface=VinylDye.fromCover(tint,13);
   check(surface.shade(85)==(tint|0xff000000)&&surface.equals(VinylDye.fromCover(tint,14)),
       "cover dye must retain original RGB and share a raster key");
  }
  var samples=new AtomicInteger();
  int orange=dominant(4000,4000,(x,y)->{
   samples.incrementAndGet();
   return x<230||y<300?0xffffffff:x<3200?0xfff47720:0xff0055ff;
  });
  check(samples.get()==256&&orange==0xf47720,"dominant orange survives white borders and blue stripe");
  check(dominant(4000,4000,(x,y)->x<400&&y<400?0xffe3384b:0xffffffff)==0xe3384b,"1% red on white");
  check(dominant(4000,4000,(x,y)->x>=3600&&y>=3600?0xff2562dc:0xff030403)==0x2562dc,"1% blue on black");
  check(dominant(1600,1600,(x,y)->x<900?0xff8295b0:0xffff0000)==0x8295b0,"muted blue majority beats bright red");
  check(dominant(1600,1600,(x,y)->x<500?0xff27c260:x<1000?0xff27c27c:0xffdb123d)==0x27c26e,"neighboring greens beat isolated red");
  check(dominant(1600,1600,(x,y)->x<1100?0xffebedef:x<1300?0xff2a61dc:0xffef6824)==0xef6824,"neutral field with two accents");
  check(dominant(32,32,(x,y)->x%8==1&&y%8==1?0xffba2323:0xff555555)==0,"isolated single pixel noise");
  samples.set(0);
  check(dominant(4000,4000,(x,y)->{samples.incrementAndGet();return y<2000?0xff111111:0xfffdfdfd;})==0&&samples.get()<=1280,"bounded monochrome fallback");
  check(dominant(1,1,(x,y)->0x00f78300)==0,"transparent fallback");
  check(dominant(200,100,(x,y)->x<180?0x00ff5511:0xff10d650)==0x10d650,"ignore transparent regions");
  check(dominant(1000,4000,(x,y)->x<500?0xfffe0021:0xfffe2100)==0xfe1010,"red wrap");
  samples.set(0);
  int yellow=dominant(2048,2048,(x,y)->{
   samples.incrementAndGet();
   return x<320&&y<256?0xfff5f3dc:y<820?0xff181817:0xfff9f9f9;
  });
  check(yellow==0xf5f3dc&&samples.get()<=1280,"pale print on a neutral field, bounded sampling");
  check(select(1,2,yellow,VinylColor.PURPLE.shade(85),Shape.RAYS).pigment()==yellow,"pale before purple fallback");
  check(dominant(32,32,(x,y)->x<2&&y<2?0xffd3e6e9:0xff151617)==0xd3e6e9,"2x2 weak blue");
  check(dominant(32,32,(x,y)->x==4?0xfff1f0d9:0xff888888)==0,"seam is not a pastel subject");
  check(dominant(32,32,(x,y)->x%2==0?0xfff1f0d9:0xff888888)==0,"sparse color noise");
  check(dominant(32,32,(x,y)->x<4?0xffbb1514:0xffefe9d5)==0xbb1514,"red subject on warm paper");
  check(dominant(32,32,(x,y)->y>12?0xffe4e9df:0xff232b21)==0,"subtle scan cast");
  check(dominant(8,3,(x,y)->0xff969696)==0,"gray fallback");
  int redTitle=dominant(16,16,(x,y)->y<13?0xff211e1d:x<4?0xffe3090a:0xffdba790);
  check(redTitle==0xe3090a&&select(1,2,redTitle,VinylColor.PURPLE.shade(85),Shape.FIREWORKS).pigment()==redTitle,
      "a dark sleeve's red print retains its own dye, even with a purple fallback");
  check(dominant(16,16,(x,y)->y<13?0xff17181b:x<4?0xffe3090a:0xff8295b0)==0x8295b0,
      "a saturated minority cannot displace the winning blue family");
  check(dominant(16,16,(x,y)->y<13?0xff17181b:x<4?0xff0a39d9:0xff8393bd)==0x0a39d9,
      "same-family selection works for non-red dye");
  check(dominant(16,16,(x,y)->y<13?0xff17181b:y==13&&x==0?0xffe3090a:0xffdba790)!=0xe3090a,
      "an isolated red pixel cannot recolor the whole family");
  check(dominant(16,16,(x,y)->x+y<2?0xffff0000:0xffdddddd)==0,"tiny accent on gray");
  check(dominant(1,1,(x,y)->0xff000070)==0x0000ae,"lift dark blue");
  var album=AlbumKey.of("Album","Band","Singer one",1999,"1.flac");
  var same=AlbumKey.of("Album","Band","Singer two",1999,"2.flac");
  var a=select(album.colorHash(),87,orange,0x24bbcc,null);
  check(a.equals(select(same.colorHash(),87,orange,0x999900,null))&&a.pigment()==orange,"same album / track");
  check(select(1,2,0,0xffab7698,null).pigment()==0xab7698,"remembered fallback");
  var seen=EnumSet.noneOf(Shape.class);
  for(int i=0;i<300;i++)seen.add(select(i,12,orange,0,null).shape());
  check(seen.equals(EnumSet.allOf(Shape.class)),"six patterns reachable");
  check(seen.size()==6,"all six and no obsolete crack texture");
  for(var shape:seen){
   for(int salt:new int[]{0,1,-11,Integer.MIN_VALUE,Integer.MAX_VALUE}){
    check(select(-8349,salt,orange,0,shape).equals(new Key(shape,orange)),"fixed choice ignores salt");
    check(select(42,salt,0,0xff659ccb,shape).equals(new Key(shape,0x659ccb)),"fixed gray cover fallback");
   }
   int[] colors=palette(new Key(shape,orange));
   check(colors[0]==0&&(colors[90]>>>24)>180&&((colors[255]>>>24)==255)==polished(shape),"alpha levels");
  }
 }
 static final class Fake implements DiscSurfaceRaster.Raster {
  int draws,closes;
  public void draw(DrawScope scope,float x,float y,float d){draws++;}
  public void close(){closes++;}
 }
 private static void handoff(boolean samePigment)throws Exception{
  var a=new Key(Shape.INK,0xff6112);
  var b=samePigment?new Key(Shape.CLOUD,a.pigment()):new Key(Shape.INK,0xbb0031);
  var scope=new RootRasterTest.Raster(480,240).scope;
  var first=new Fake();var last=new Fake();
  var entered=new CountDownLatch(1);var unblock=new CountDownLatch(1);var ready=new CountDownLatch(1);
  var prepares=new AtomicInteger();
  var plugin=new CdPageProbePlugin(new PluginContext("test","test",".","1.20.0",Channel.Steam));
  var frameClass=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=frameClass.getDeclaredConstructor(CdPageProbePlugin.class);ctor.setAccessible(true);
  var frame=ctor.newInstance(plugin);
  var method=frameClass.getDeclaredMethod("drawPattern",DiscSurfaceRaster.class,Key.class,DrawScope.class,
      float.class,float.class,DiscSurfaceRaster.PatternPass.class,boolean.class);
  method.setAccessible(true);
  try(var cache=new DiscSurfaceRaster<Key>(key->{
   prepares.incrementAndGet();
   if(a.equals(key)){entered.countDown();unblock.await(5,TimeUnit.SECONDS);return first;}
   return last;
  },s->{if(s.contains("READY"))ready.countDown();},System::nanoTime,"PATTERN")){
   cache.prepare(a);check(entered.await(5,TimeUnit.SECONDS),"job started");
   for(int i=0;i<1000;i++)cache.prepare(new Key(Shape.INK,a.pigment()));
   cache.prepare(b);
   check(method.invoke(frame,cache,b,scope,100f,0f,DiscSurfaceRaster.PatternPass.FULL,true)==null,"motion never waits");
   unblock.countDown();check(ready.await(5,TimeUnit.SECONDS),"second result");
   check(!cache.ready(a,200)&&cache.ready(b,200)&&first.closes==1,"old color cannot leak");
   check(method.invoke(frame,cache,b,scope,100f,0f,DiscSurfaceRaster.PatternPass.FULL,true)==null,"no mid-motion swap");
   check(b.equals(method.invoke(frame,cache,b,scope,100f,0f,DiscSurfaceRaster.PatternPass.FULL,false)),"adopt when still");
   check(b.equals(method.invoke(frame,cache,b,scope,100f,1f,DiscSurfaceRaster.PatternPass.STRIP,true)),"retain while moving");
   check(last.draws==2&&prepares.get()==2,"no redraw work on worker");
  }finally{unblock.countDown();}
  check(last.closes==1&&first.closes==1,"single release per job");
 }
 public static void main(String[] args)throws Exception{
  java.util.Locale.setDefault(java.util.Locale.Category.DISPLAY,java.util.Locale.SIMPLIFIED_CHINESE);
  colors();inkContrast();pigmentDepth();settings();migrations();handoff(false);handoff(true);
  SwingUtilities.invokeAndWait(()->{
   for(var locale:List.of(Locale.ENGLISH,Locale.TAIWAN,Locale.SIMPLIFIED_CHINESE)){
    Locale.setDefault(Locale.Category.DISPLAY,locale);
    var initial=new Appearance(Style.COLORED_VINYL,VinylColor.GREEN,ReelColor.DEFAULT,
        VinylLabelFraming.DEFAULT,true,Shape.INK,true);
    var panel=DiscAppearanceDialog.content(initial,v->true,()->{});
    check(visible(panel,DiscText.text("花纹")).isSelected(),"localized pattern tab");
    for(var shape:Shape.values()){
     var option=visible(panel,shape.title(locale));
     check(option!=null&&option.getActionCommand().equals(shape.name()),"localized choice "+shape);
     int space=option.getPreferredSize().width-option.getIcon().getIconWidth()-option.getIconTextGap()
         -option.getInsets().left-option.getInsets().right;
     check(option.getFontMetrics(option.getFont()).stringWidth(option.getText())<=space,"truncated "+shape+" "+locale);
    }
    check(initial.displayName().contains(Shape.INK.title(locale)),"translated name");
   }
  });
  System.out.println("PASS six album patterns, tint sampling, fallback, persistence, UI, stale and late worker results");
 }
}
