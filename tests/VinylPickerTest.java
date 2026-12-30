package io.github.tigerjx95.spwcdprobe;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;
import javax.swing.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettingsTest.check;
import static io.github.tigerjx95.spwcdprobe.VinylPatternTest.visible;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.Shape;

/** Headless interactions against the real album editor, picker and background renderer. */
public class VinylPickerTest {
 static final AlbumKey ALBUM=new AlbumKey("Album","Artist",2026,null);
 static final Appearance ORIGINAL=new Appearance(Style.COLORED_VINYL,VinylColor.PURPLE,ReelColor.GOLD,
      VinylLabelFraming.DEFAULT,true,Shape.RAYS,true);
 static void layout(Container p){
  p.doLayout();
  for(Component c:p.getComponents())if(c instanceof Container nested)layout(nested);
 }
 static Object field(Object parent,String name){
  try{var f=parent.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(parent);}
  catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
 }
 static void await(BooleanSupplier condition)throws Exception{
  long stop=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
  while(System.nanoTime()<stop){
   var ok=new AtomicBoolean();
   SwingUtilities.invokeAndWait(()->ok.set(condition.getAsBoolean()));
   if(ok.get())return;
   Thread.sleep(4);
  }
  throw new AssertionError("No picker update");
 }
 static JComponent albumEditor(Appearance initial,java.util.function.Consumer<Appearance> save,DiscAppearanceDialog.Picker picker){
  return DiscAppearanceDialog.content(initial,save,()->{},DiscText.text("当前专辑盘面样式"),"Album · Artist",
     new ArtworkSource("test"),new JButton(DiscText.text("恢复默认")),()->new CoverDye(0xae0a0b),DiscSettings.PATTERN_TRANSPARENCY,ALBUM,picker);
 }
 static void amberTile(JComponent ui,VinylPatternIcons icons,VinylDye expected){
  var icon=visible(ui,"琥珀纹").getIcon();
  var actual=(BufferedImage)field(icon,"image");
  var target=icons.thumbnail(Shape.AMBER,expected);
  check(actual.getWidth()==target.getWidth()&&actual.getHeight()==target.getHeight(),"Amber tile size");
  check(java.util.Arrays.equals(((java.awt.image.DataBufferInt)actual.getRaster().getDataBuffer()).getData(),
      ((java.awt.image.DataBufferInt)target.getRaster().getDataBuffer()).getData()),"Amber tile must match "+expected);
 }
 static void amberOrder(){
  var icons=new VinylPatternIcons(PATTERN_TRANSPARENCY);
  for(boolean album:new boolean[]{false,true})for(var dye:VinylColor.values()){
   if(dye==VinylColor.RANDOM||dye==VinylColor.BLACK)continue;
   var saved=new AtomicReference<Appearance>();
   java.util.function.Function<Appearance,JComponent> open=a->album?albumEditor(a,saved::set,(s,c)->null):
       DiscAppearanceDialog.content(a,v->{saved.set(v);return true;},()->{});
   var ui=open.apply(ORIGINAL);
   visible(ui,"颜色").doClick(0);visible(ui,dye.label).doClick(0);
   visible(ui,"花纹").doClick(0);
   amberTile(ui,icons,dye);
   visible(ui,"琥珀纹").doClick(0);
   amberTile(ui,icons,dye);
   check(saved.get()==null,"draft until confirmed");
   visible(ui,"确认").doClick(0);
   var first=saved.get();
   check(first.renderBase()==dye&&first.fixedPattern()==Shape.AMBER,"color before Amber "+dye);
   var reversed=open.apply(ORIGINAL);
   visible(reversed,"琥珀纹").doClick(0);visible(reversed,"颜色").doClick(0);
   visible(reversed,dye.label).doClick(0);visible(reversed,"花纹").doClick(0);
   visible(reversed,"确认").doClick(0);
   check(first.equals(saved.get()),"same appearance in both orders "+dye);
   var reopen=open.apply(first);
   amberTile(reopen,icons,dye);
   visible(reopen,"琥珀纹").doClick(0);
   visible(reopen,"确认").doClick(0);
   check(first.equals(saved.get()),"reopen and reclick keep "+dye);
   visible(reopen,"泼墨纹").doClick(0);amberTile(reopen,icons,dye);
   visible(reopen,"确认").doClick(0);
   check(saved.get().renderBase()==dye&&saved.get().fixedPattern()==Shape.INK,"ink retains dye "+dye);
   var fromInk=open.apply(saved.get());
   amberTile(fromInk,icons,dye);
   visible(fromInk,"琥珀纹").doClick(0);visible(fromInk,"确认").doClick(0);
   check(first.equals(saved.get()),"saved color before Amber "+dye);
  }
  System.out.println("PASS real Amber thumbnails, both orders, reopen, repeat, Ink and back for six colors in both editors");
 }
 static void amberClick(){
  var saved=new AtomicReference<Appearance>();
  var icons=new VinylPatternIcons(PATTERN_TRANSPARENCY);
  var stock=new Appearance(Style.CD,VinylColor.BLUE);
  var fresh=albumEditor(stock,saved::set,(s,rgb)->null);
  visible(fresh,"彩胶唱片").doClick(0);
  visible(fresh,"手动取色").doClick(0); // dismissed, no choice
  visible(fresh,"花纹").doClick(0);
  amberTile(fresh,icons,VinylColor.AMBER);
  visible(fresh,"琥珀纹").doClick(0);
  check(saved.get()==null,"draft, no write on select");
  visible(fresh,"确认").doClick(0);
  check(saved.get().fixedPattern()==Shape.AMBER&&saved.get().renderBase()==VinylColor.AMBER,"first pattern with no prior dye");
  var picker=(DiscAppearanceDialog.Picker)(shape,rgb)->{
   check(shape==Shape.AMBER&&rgb==VinylColor.AMBER.rgb(),"manual starts on gold");
   return 0xf47198;
  };
  var ui=albumEditor(saved.get(),saved::set,picker);
  visible(ui,"颜色").doClick(0);visible(ui,"手动取色").doClick(0);visible(ui,"确认").doClick(0);
  check(saved.get().picked().rgb()==0xf47198&&saved.get().fixedPattern()==Shape.AMBER,"manual after amber");
  var reopened=albumEditor(saved.get(),saved::set,picker);
  visible(reopened,"确认").doClick(0);
  check(saved.get().picked().rgb()==0xf47198,"open keeps manual color");
  visible(reopened,"琥珀纹").doClick(0);visible(reopened,"确认").doClick(0);
  check(saved.get().picked().rgb()==0xf47198,"repeat click keeps manual color");
  visible(reopened,"颜色").doClick(0);visible(reopened,"随封面配色").doClick(0);
  visible(reopened,"花纹").doClick(0);visible(reopened,"确认").doClick(0);
  check(saved.get().followCover()&&saved.get().fixedPattern()==Shape.AMBER,"explicit cover after gold");
  visible(reopened,"随机花纹").doClick(0);visible(reopened,"确认").doClick(0);
  check(saved.get().followCover()&&saved.get().fixedPattern()==null,"random does not force gold");
  for(String source:java.util.List.of("海洋蓝","随机色","随封面配色","手动取色")){
   var panel=albumEditor(stock,saved::set,(s,rgb)->0x1975c3);
   visible(panel,"彩胶唱片").doClick(0);visible(panel,source).doClick(0);
   visible(panel,"花纹").doClick(0);
   VinylDye dye=switch(source){
    case "海洋蓝" -> VinylColor.BLUE;
    case "随机色" -> VinylColor.randomFor(ALBUM.colorHash(),VINYL_COLOR_SALT);
    case "随封面配色" -> new CoverDye(0xae0a0b);
    default -> new CoverDye(0x1975c3);
   };
   amberTile(panel,icons,dye);
   visible(panel,"琥珀纹").doClick(0);visible(panel,"确认").doClick(0);
   check(saved.get().fixedPattern()==Shape.AMBER&&saved.get().colorLabel().equals(source),"preserve "+source);
   if(source.equals("手动取色"))check(saved.get().picked().equals(dye),"manual RGB preserved");
   var cancel=albumEditor(saved.get(),v->{throw new AssertionError("saved on cancel");},picker);
   visible(cancel,"颜色").doClick(0);visible(cancel,"琥珀金").doClick(0);visible(cancel,"取消").doClick(0);
  }
  System.out.println("PASS untouched first-use gold, explicit blue, manual RGB, repeat, cover, random and cancel");
 }
 static Appearance edit(){
  var choice=new AtomicReference<Integer>();
  var saved=new AtomicReference<Appearance>();
  var ui=albumEditor(ORIGINAL,saved::set,(shape,rgb)->{
   check(shape==Shape.RAYS,"picked preview gets the selected shape");
   check(rgb==0xae0a0b||rgb==0xf30105,"dialog gets current dye");
   return choice.get();
  });
  ui.setSize(ui.getPreferredSize());layout(ui);
  visible(ui,"颜色").doClick(0);
  var automatic=visible(ui,"随封面配色");var random=visible(ui,"随机色");var manual=visible(ui,"手动取色");
  check(((DefaultButtonModel)manual.getModel()).getGroup().getButtonCount()==9,"nine mutually exclusive choices");
  check(automatic.isSelected()&&!random.isSelected()&&!manual.isSelected(),"starts with saved follow");
  manual.doClick(0);
  check(automatic.isSelected()&&saved.get()==null,"abort to follow");
  choice.set(0xf30105);manual.doClick(0);
  check(manual.isSelected()&&!automatic.isSelected()&&!random.isSelected()&&saved.get()==null,"uncommitted sample");
  choice.set(null);manual.doClick(0);check(manual.isSelected(),"reopen and cancel keeps sample");
  visible(ui,"确认").doClick(0);
  var result=saved.get();
  check(result.picked().rgb()==0xf30105&&result.renderBase()==result.picked()&&!result.followCover(),"exact manual color");
  check(result.displayName().contains("手动取色")&&result.colorChoice().equals("MANUAL"),"manual source");
  random.doClick(0);visible(ui,"确认").doClick(0);
  check(!automatic.isSelected()&&!manual.isSelected()&&saved.get().renderBase()==VinylColor.RANDOM,"manual to random");
  automatic.doClick(0);visible(ui,"确认").doClick(0);
  check(saved.get().followCover()&&saved.get().picked()==null&&!random.isSelected(),"random to cover");
  visible(ui,"琥珀金").doClick(0);visible(ui,"确认").doClick(0);
  check(saved.get().renderBase()==VinylColor.AMBER&&!automatic.isSelected(),"cover to preset");
  for(var locale:java.util.List.of(Locale.ENGLISH,Locale.TAIWAN,Locale.SIMPLIFIED_CHINESE)){
   Locale.setDefault(Locale.Category.DISPLAY,locale);
   var reopen=albumEditor(result,saved::set,(s,c)->{throw new AssertionError();});
   reopen.setSize(reopen.getPreferredSize());layout(reopen);
   visible(reopen,DiscText.text("颜色")).doClick(0);
   for(String key:new String[]{"手动取色","随机色","随封面配色"}){
    var button=visible(reopen,DiscText.text(key));
    check(button!=null&&button.isSelected()==key.equals("手动取色"),"localized source "+locale);
    int room=button.getWidth()-button.getIcon().getIconWidth()-button.getIconTextGap()-button.getInsets().left-33;
    check(room>=button.getFontMetrics(button.getFont()).stringWidth(button.getText()),"width "+button.getText()+" "+room);
   }
   visible(reopen,DiscText.text("确认")).doClick(0);
   check(saved.get().equals(result),"reopen and confirm "+locale);
  }
  return result;
 }
 static void persistence(Appearance chosen)throws Exception{
  var path=Files.createTempDirectory("manual-vinyl").resolve("config.json");
  var other=new AlbumKey("Other","Artist",2026,null);
  var plain=new Appearance(Style.COLORED_VINYL,VinylColor.RANDOM,ReelColor.DEFAULT,
        VinylLabelFraming.DEFAULT,false,null,false,new CoverDye(0));
  try(var conf=new DiscSettings(new DiscSettingsTest.Manager(path,DiscSettingsTest.helper(path)),v->{})){
   check(conf.saveAppearance(ORIGINAL)&&!conf.saveAppearance(chosen),"global excludes picker");
   check(conf.saveAlbumAppearance(ALBUM,chosen)&&conf.saveAlbumAppearance(other,plain),"persist RGB and pure black");
  }
  try(var conf=new DiscSettings(new DiscSettingsTest.Manager(path,DiscSettingsTest.helper(path)),v->{})){
   check(conf.appearance().equals(ORIGINAL)&&chosen.equals(conf.albumAppearance(ALBUM)),"album isolation and restart");
   check(conf.albumAppearance(other).equals(plain),"leading zeros survive");
   check(conf.saveAlbumAppearance(ALBUM,null)&&conf.entrySettings().appearanceFor(ALBUM).equals(ORIGINAL),"reset inherits global");
   check(conf.albumAppearance(other).equals(plain),"reset preserves unrelated picks");
  }
 }
 static BufferedImage fixture(){
  var image=new BufferedImage(440,352,BufferedImage.TYPE_INT_ARGB);
  for(int y=0;y<352;y++)for(int x=0;x<440;x++)
   image.setRGB(x,y,x==0?0:0xff000000|(x%256<<16)|(y%256<<8)|((x^y)&255));
  return image;
 }
 static VinylPicker open(CompletableFuture<BufferedImage> stage,Shape shape){
  var p=new VinylPicker("Album · Artist",shape,DiscSettings.PATTERN_TRANSPARENCY,0xababab,()->{});
  p.setSize(p.getPreferredSize());layout(p);p.load(stage,shape,DiscSettings.PATTERN_TRANSPARENCY);return p;
 }
 static void send(VinylPicker p,int id,int x,int y){
  boolean move=id==MouseEvent.MOUSE_DRAGGED;
  p.sleeve.dispatchEvent(new MouseEvent(p.sleeve,id,System.currentTimeMillis(),
    id==MouseEvent.MOUSE_RELEASED?0:MouseEvent.BUTTON1_DOWN_MASK,x,y,1,false,move?MouseEvent.NOBUTTON:MouseEvent.BUTTON1));
 }
 static int presented(VinylPicker p){
  var preview=field(p,"preview");return preview==null?-1:(int)field(preview,"displayed");
 }
 static void actions()throws Exception{
  var loading=new CompletableFuture<BufferedImage>();var holder=new AtomicReference<VinylPicker>();
  SwingUtilities.invokeAndWait(()->{
   var stale=open(loading,Shape.INK);stale.close();
   check(!loading.isCancelled(),"shared cover not cancelled");
   holder.set(open(CompletableFuture.completedFuture(fixture()),Shape.RAYS));
  });
  var picker=holder.get();loading.complete(fixture());
  await(()->presented(picker)==0xababab);
  SwingUtilities.invokeAndWait(()->{
   check(!visible(picker,"使用此颜色").isEnabled(),"must sample before use");
   send(picker,MouseEvent.MOUSE_PRESSED,50,3);
   check(!visible(picker,"使用此颜色").isEnabled(),"ignore margins");
   send(picker,MouseEvent.MOUSE_PRESSED,30,90);
   for(int i=0;i<2500;i++)send(picker,MouseEvent.MOUSE_DRAGGED,1+i%400,108+i%208);
   send(picker,MouseEvent.MOUSE_RELEASED,216,214);
   check(visible(picker,"使用此颜色").isEnabled(),"final release");
   visible(picker,"使用此颜色").doClick(0);
   check((Integer)field(picker,"result")==(int)field(picker,"selected"),"save latest not queued color");
  });
  await(()->presented(picker)==(int)field(picker,"selected"));
  SwingUtilities.invokeAndWait(()->{
   var screen=new BufferedImage(picker.getWidth(),picker.getHeight(),BufferedImage.TYPE_INT_RGB);
   Graphics2D g=screen.createGraphics();
   try{picker.printAll(g);}finally{g.dispose();}
   picker.close();check(field(picker,"preview")==null&&picker.sleeve.art==null,"release dialog resources");
   holder.set(open(CompletableFuture.failedFuture(new IllegalStateException("unavailable")),null));
  });
  await(()->((JLabel)field(holder.get(),"message")).getText().contains("无法读取"));
  SwingUtilities.invokeAndWait(()->{
   var fail=holder.get();
   check(!visible(fail,"使用此颜色").isEnabled()&&field(fail,"result")==null,"missing image is not a choice");
   fail.close();
  });
 }
 static void codes()throws Exception{
  for(String value:new String[]{"","#FFF","0xF81449","#FFFF0000","##123456","123 45","G01234","-12345","+FF001","ＦＦ００１１"})
   check(VinylPicker.parseColor(value)==-1,"reject "+value);
  check(VinylPicker.parseColor(" #f81449 ")==0xf81449&&VinylPicker.parseColor("00fF00")==0xff00,"hex syntax");
  check(VinylPicker.parseColor("#000000")==0&&VinylPicker.parseColor("FFFFFF")==0xffffff,"RGB limits");
  for(var locale:java.util.List.of(Locale.ENGLISH,Locale.TAIWAN,Locale.SIMPLIFIED_CHINESE)){
   var holder=new AtomicReference<VinylPicker>();
   var future=new CompletableFuture<BufferedImage>();
   SwingUtilities.invokeAndWait(()->{
    Locale.setDefault(Locale.Category.DISPLAY,locale);
    var p=open(future,Shape.INK);holder.set(p);
    check(!((JTextField)field(p,"code")).isEnabled(),"wait for cover");
   });
   var p=holder.get();future.complete(fixture());
   await(()->presented(p)==0xababab);
   SwingUtilities.invokeAndWait(()->{
    layout(p);
    var code=(JTextField)field(p,"code");
    var apply=visible(p,DiscText.text("使用此颜色"));
    var help=(JLabel)field(p,"message");
    check(code.isEnabled()&&code.getText().equals("#ABABAB")&&!apply.isEnabled(),"initial color is not an edit");
    check(code.getAccessibleContext().getAccessibleName().equals(DiscText.text("已选颜色")),"field label");
    check(code.getWidth()>=code.getFontMetrics(code.getFont()).stringWidth("#FFFFFF")+16,"code width");
    send(p,MouseEvent.MOUSE_PRESSED,50,100);
    int sample=(int)field(p,"selected");
    check(code.getText().equals(VinylPicker.hex(sample)),"sample updates field");
    send(p,MouseEvent.MOUSE_DRAGGED,265,165);
    code.selectAll();code.replaceSelection("#f81449");
    check(!(boolean)field(p,"dirty")&&!((Timer)field(p,"pulse")).isRunning(),"old drag cannot overwrite code");
    check(apply.isEnabled()&&(int)field(p,"selected")==0xf81449&&field(p,"result")==null,"valid draft");
    check((((JLabel)field(p,"chip")).getBackground().getRGB()&0xffffff)==0xf81449,"exact swatch");
    code.setText("FFF0000");
    code.postActionEvent();apply.doClick(0);
    check(!apply.isEnabled()&&field(p,"result")==null,"invalid input cannot reuse a previous selection");
    check(help.getText().equals(DiscText.text("请输入六位色号，如 #F81449"))&&help.getPreferredSize().width<=help.getWidth(),"localized help fits");
    send(p,MouseEvent.MOUSE_PRESSED,50,100);
    check(code.getText().equals(VinylPicker.hex(sample))&&apply.isEnabled(),"resume sampling the same point");
    for(int i=0;i<100;i++)code.setText(VinylPicker.hex(i));
    code.setText("f81449");
   });
   await(()->presented(p)==0xf81449);
   SwingUtilities.invokeAndWait(()->{
    var code=(JTextField)field(p,"code");
    check(field(p,"result")==null,"preview is still a draft");
    if(locale.equals(Locale.ENGLISH)){
     visible(p,DiscText.text("取消")).doClick(0);
     check(field(p,"result")==null,"cancel discards typed color");
    }else{
     if(locale.equals(Locale.TAIWAN))code.postActionEvent();
     else visible(p,DiscText.text("使用此颜色")).doClick(0);
     check((Integer)field(p,"result")==0xf81449,"exact RGB from Enter or button");
    }
    p.close();
   });
  }
  System.out.println("PASS hex edit, paste, invalid entry, drag handoff, cancellation, Enter, button and localized hints");
 }
 static void labelCrop()throws Exception{
  var image=new BufferedImage(100,100,BufferedImage.TYPE_INT_RGB);
  for(int y=0;y<100;y++)for(int x=0;x<100;x++)image.setRGB(x,y,x<50?0xbb2200:0x33bbff);
  var framing=new VinylLabelFraming(new VinylLabelFraming.Crop(520,0,0,0),false,120,0,0);
  var session=new VinylPreview(image,Shape.RAYS,DiscSettings.PATTERN_TRANSPARENCY,framing,CoverWhiteBorders.Mode.OFF);
  try{
   var done=new CompletableFuture<BufferedImage>();
   SwingUtilities.invokeAndWait(()->session.request(0x551188,done::complete));
   var rendered=done.get(5,TimeUnit.SECONDS);
   check((rendered.getRGB(204,256)&0xffffff)==0x33bbff,"album crop on picker label");
   check((image.getRGB(3,5)&0xffffff)==0xbb2200,"picker keeps the untrimmed source");
  }finally{SwingUtilities.invokeAndWait(session::close);}
 }
 static int[] snapshot(VinylPreview session,int rgb)throws Exception{
  var ready=new CompletableFuture<BufferedImage>();
  SwingUtilities.invokeAndWait(()->session.request(rgb,ready::complete));
  var image=ready.get(5,TimeUnit.SECONDS);
  return ((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData().clone();
 }
 static void roundTrip()throws Exception{
  for(var shape:new Shape[]{Shape.AMBER,Shape.CLOUD}){
   var session=new VinylPreview(fixture(),shape,PATTERN_TRANSPARENCY);
   int calibrated=shape==Shape.AMBER?VinylColor.AMBER.rgb():VinylColor.BLUE.rgb();
   try{
    int[] normal=snapshot(session,0xf81449);
    int[] special=snapshot(session,calibrated);
    check(!java.util.Arrays.equals(normal,special),"lighting changes "+shape);
    check(java.util.Arrays.equals(normal,snapshot(session,0xf81449)),"round trip preserves full label edge "+shape);
    check(java.util.Arrays.equals(special,snapshot(session,calibrated)),"repeat calibrated lighting "+shape);
   }finally{SwingUtilities.invokeAndWait(session::close);}
  }
  System.out.println("PASS Amber and Cloud round trips including antialiased label edges");
 }
 static void preview()throws Exception{
  for(var shape:new Shape[]{null,Shape.MARBLE,Shape.RAYS,Shape.INK,Shape.CLOUD,Shape.AMBER,Shape.FIREWORKS}){
   var session=new VinylPreview(fixture(),shape,DiscSettings.PATTERN_TRANSPARENCY);
   var arrived=new CountDownLatch(1);
   var count=new AtomicInteger();
   SwingUtilities.invokeAndWait(()->{
    for(int i=0;i<2000;i++){
     int n=i;
     session.request(0x2b0000+i,image->{
      check(n==1999&&image!=null&&SwingUtilities.isEventDispatchThread(),"latest frame and EDT only");
      check(image.getRGB(256,256)==VinylPicker.BACK.getRGB(),"center unaffected");
      count.incrementAndGet();arrived.countDown();
     });
    }
   });
   check(arrived.await(6,TimeUnit.SECONDS)&&count.get()==1,"old requests suppressed "+shape);
   SwingUtilities.invokeAndWait(()->{
    session.request(0xe01264,image->{throw new AssertionError("late frame");});
    session.close();
   });
  }
  await(()->Thread.getAllStackTraces().keySet().stream().noneMatch(t->t.getName().equals("SPW Digital Disc color preview")));
 }
 public static void main(String[] args)throws Exception{
  Locale.setDefault(Locale.Category.DISPLAY,Locale.SIMPLIFIED_CHINESE);
  var chosen=new AtomicReference<Appearance>();
  SwingUtilities.invokeAndWait(VinylPickerTest::amberOrder);
  SwingUtilities.invokeAndWait(VinylPickerTest::amberClick);
  SwingUtilities.invokeAndWait(()->chosen.set(edit()));
  persistence(chosen.get());actions();codes();labelCrop();roundTrip();preview();
  System.out.println("PASS album-only RGB editor, reset/reload, 3 locales, 2500 drags, 7 surfaces x 2000 replacements, cancellation and release");
 }
}
