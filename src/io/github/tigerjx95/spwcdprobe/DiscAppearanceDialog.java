package io.github.tigerjx95.spwcdprobe;

import java.awt.*;
import static io.github.tigerjx95.spwcdprobe.DiscText.text;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.swing.*;
import static io.github.tigerjx95.spwcdprobe.DiscOrderDialog.*;

public final class DiscAppearanceDialog implements AutoCloseable {
 private static volatile DiscAppearanceDialog active;
 private final DiscSettings settings;
 record PlayingArtwork(DiscSettings.AlbumKey album,DiscSettings.ArtworkSource source){}
 private final Supplier<PlayingArtwork> playingArtwork;
 private final CoverFramingDialog.WindowRead albumRead=new CoverFramingDialog.WindowRead();
 private final Consumer<DiscSettings.Appearance> prepareDefault;
 private JDialog window;
 private boolean saving;
 private DiscSettings.AlbumKey windowAlbum;

 DiscAppearanceDialog(DiscSettings settings,Supplier<PlayingArtwork> playingArtwork,
     Consumer<DiscSettings.Appearance> prepareDefault){
  this.settings=settings;
  this.playingArtwork=playingArtwork;
  this.prepareDefault=prepareDefault;
  active=this;
 }

 public static void open(){open(false);}
 public static void openAlbum(){open(true);}
 private static void open(boolean albumScope){
  var editor=active;
  if(editor!=null)SwingUtilities.invokeLater(()->{
   if(active==editor&&!GraphicsEnvironment.isHeadless())editor.show(albumScope);
  });
 }

 private void show(boolean albumScope){
  if(saving&&window!=null){window.toFront();return;}
  if(albumScope){
   if(albumRead.pending())return;
   var owner=CoverFramingDialog.playerWindow();
   var previous=window!=null&&window.isShowing()?window:null;
   albumRead.listen(CompletableFuture.supplyAsync(playingArtwork),(playing,error)->{
    if(active!=this||saving||owner!=null&&!owner.isDisplayable()||previous!=null&&!previous.isShowing())return;
    if(playing==null||playing.album()==null||playing.album().album()==null){
     JOptionPane.showMessageDialog(owner,text("请先播放带有专辑信息的曲目。"),text("当前专辑盘面样式"),JOptionPane.INFORMATION_MESSAGE);
    }else showWindow(owner,playing);
   });
  }else{
   albumRead.clear();
   showWindow(CoverFramingDialog.playerWindow(),null);
  }
 }

 private void showWindow(Window owner,PlayingArtwork playing){
  var album=playing==null?null:playing.album();
  if(window!=null&&window.isDisplayable()){
   if(Objects.equals(windowAlbum,album)){window.toFront();return;}
   window.dispose();
  }
  String title=playing!=null?text("当前专辑盘面样式"):text("默认盘面样式");
  var dialog=new JDialog(owner,title,Dialog.ModalityType.MODELESS);
  window=dialog;
  windowAlbum=album;
  dialog.setUndecorated(true);
  dialog.getAccessibleContext().setAccessibleName(title);
  dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
  dialog.addWindowListener(new WindowAdapter(){
   @Override public void windowClosed(WindowEvent event){if(window==dialog)window=null;}
  });
  dialog.setContentPane(playing!=null?albumContent(dialog,album,playing.source()):
      content(settings.displayedAppearance(),value->saveInBackground(dialog,()->saveDefault(value),text("无法保存盘面样式。")),
          ()->{if(!saving)dialog.dispose();},text("默认盘面样式"),null,null,null,()->settings.previewTint.apply(null),DiscSettings.PATTERN_TRANSPARENCY,null,null));
  fitSettingsWindow(dialog);
  dialog.setVisible(true);
 }

 boolean saveDefault(DiscSettings.Appearance appearance){
  if(!appearance.equals(settings.appearance()))prepareDefault.accept(appearance);
  return settings.saveAppearance(appearance);
 }

 private JComponent albumContent(JDialog dialog,DiscSettings.AlbumKey album,DiscSettings.ArtworkSource source){
  var saved=settings.albumAppearance(album);
  var reset=new ActionButton(text("恢复默认"),false);
  reset.setEnabled(saved!=null);
  reset.addActionListener(event->saveInBackground(dialog,()->settings.saveAlbumAppearance(album,null),text("无法清除专辑设置。")));
  String description=album.album()+(album.artist()==null?"":" · "+album.artist());
  return content(saved==null?settings.displayedAppearance():saved,
      value->saveInBackground(dialog,()->settings.saveAlbumAppearance(album,value),text("无法保存盘面样式。")),
      ()->{if(!saving)dialog.dispose();},text("当前专辑盘面样式"),description,source,reset,()->settings.previewTint.apply(album),DiscSettings.PATTERN_TRANSPARENCY,
      album,(shape,rgb)->{
       var values=settings.entrySettings();
       return VinylPicker.choose(dialog,description,shape,DiscSettings.PATTERN_TRANSPARENCY,rgb,()->settings.pickerCover(album),
           values.framingFor(album,DiscSettings.Style.COLORED_VINYL),values.trimCover());
      });
 }

 private void saveInBackground(JDialog dialog,Supplier<Boolean> save,String failureMessage){
  if(saving)return;
  saving=true;
  dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
  var controls=new ArrayList<AbstractButton>();
  disableButtons(dialog.getContentPane(),controls);
  dialog.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
  runSave(save,saved->{
   saving=false;
   if(active!=this||!dialog.isDisplayable())return;
   if(saved){dialog.dispose();return;}
   dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
   controls.forEach(button->button.setEnabled(true));
   dialog.setCursor(Cursor.getDefaultCursor());
   JOptionPane.showMessageDialog(dialog,failureMessage,text("保存失败"),JOptionPane.ERROR_MESSAGE);
  });
 }

 private static void disableButtons(Container parent,ArrayList<AbstractButton> controls){
  for(var child:parent.getComponents()){
   if(child instanceof AbstractButton button&&button.isEnabled()){
    controls.add(button);
    button.setEnabled(false);
   }else if(child instanceof Container container)disableButtons(container,controls);
  }
 }

 static void runSave(Supplier<Boolean> save,Consumer<Boolean> completion){
  new SwingWorker<Boolean,Void>(){
   @Override protected Boolean doInBackground(){return save.get();}
   @Override protected void done(){
    boolean saved=false;
    try{saved=get();}
    catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
    catch(ExecutionException failed){ /* Report failure on the EDT. */ }
    completion.accept(saved);
   }
  }.execute();
 }

 static JLabel plainAlbumLabel(String description){
  var label=label("",14,Font.PLAIN,new Color(0xff999f));
  label.putClientProperty("html.disable",Boolean.TRUE);
  int length=description.codePointCount(0,description.length());
  label.setText(length>48?description.substring(0,description.offsetByCodePoints(0,48))+"…":description);
  return label;
 }

 private static final class AlbumTitleViewport extends JViewport {
  private static final int PAUSE_MS=1000;
  private static final double PIXELS_PER_MS=.06;
  private final JLabel title;
  private final Timer timer=new Timer(30,event->scroll());
  private int distance;
  private long started;

  AlbumTitleViewport(String description){
   title=plainAlbumLabel("");
   title.setText(description);
   title.setToolTipText("<html>"+description.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")+"</html>");
   setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
   setOpaque(false);
   setView(title);
   addComponentListener(new ComponentAdapter(){
    @Override public void componentResized(ComponentEvent event){updateScrolling();}
   });
   addHierarchyListener(event->{
    if((event.getChangeFlags()&HierarchyEvent.SHOWING_CHANGED)!=0)updateScrolling();
   });
  }

  @Override public Dimension getPreferredSize(){
   var preferred=super.getPreferredSize();
   return new Dimension(Math.min(preferred.width,440),preferred.height);
  }

  private void updateScrolling(){
   int width=getExtentSize().width;
   int overflow=isShowing()&&width>0?Math.max(0,title.getPreferredSize().width-width):0;
   if(overflow==distance)return;
   distance=overflow;
   setViewPosition(new Point());
   timer.stop();
   if(distance>0){
    started=System.nanoTime();
    timer.start();
   }
  }

  private void scroll(){
   double elapsed=(System.nanoTime()-started)/1_000_000.;
   double cycle=elapsed%(distance/PIXELS_PER_MS+2*PAUSE_MS);
   int x=(int)Math.min(distance,Math.max(0,cycle-PAUSE_MS)*PIXELS_PER_MS);
   if(x!=getViewPosition().x)setViewPosition(new Point(x,0));
  }
 }

 static JComponent content(DiscSettings.Appearance initial,Predicate<DiscSettings.Appearance> save,Runnable close){
  return content(initial,save,close,()->null);
 }
 static JComponent content(DiscSettings.Appearance initial,Predicate<DiscSettings.Appearance> save,Runnable close,
      Supplier<Integer> preview){
  return content(initial,value->{
   if(save.test(value))close.run();
  },close,text("默认盘面样式"),null,null,null,()->{
   Integer tint=preview.get();
   return tint==null||tint<0?null:DiscSettings.VinylDye.fromCover(tint,0);
  },DiscSettings.PATTERN_TRANSPARENCY,null,null);
 }
 @FunctionalInterface interface Picker { Integer choose(VinylPattern.Shape shape,int initialRgb); }
 static JComponent content(DiscSettings.Appearance initial,Consumer<DiscSettings.Appearance> save,Runnable close,
      String title,String subtitle,DiscSettings.ArtworkSource artwork,JButton scopeAction,Supplier<DiscSettings.VinylDye> previewTint,int transparency,
      DiscSettings.AlbumKey album,Picker picker){
  var panel=new JPanel(new BorderLayout(0,14));
  panel.setBackground(new Color(0x28343d));
  panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x47535c)),
      BorderFactory.createEmptyBorder(20,24,16,24)));
  var header=new JPanel(new BorderLayout(12,4));
  header.setOpaque(false);
  header.add(label(title,22,Font.BOLD,TEXT),BorderLayout.CENTER);
  if(scopeAction!=null)header.add(scopeAction,BorderLayout.EAST);
  if(subtitle==null){
   header.add(label(text("用于未单独设置盘面样式的专辑"),14,Font.PLAIN,MUTED),BorderLayout.SOUTH);
  }else{
   var details=new JPanel(new GridLayout(0,1,0,4));
   details.setOpaque(false);
   details.add(new AlbumTitleViewport(subtitle));
   String source=text("打开时的盘面：")+artwork.description();
   var sourceLabel=label(source.length()>52?source.substring(0,52)+"…":source,14,Font.PLAIN,MUTED);
   sourceLabel.setToolTipText(source);
   details.add(sourceLabel);
   if(artwork.customImage()){
    details.add(label(text("自定义图片优先。没有可用的自定义图片时，才会显示所设样式。"),14,Font.PLAIN,new Color(0xffcf87)));
   }
   header.add(details,BorderLayout.SOUTH);
  }
  panel.add(header,BorderLayout.NORTH);

  var fields=new JPanel();
  fields.setOpaque(false);
  fields.setLayout(new BoxLayout(fields,BoxLayout.Y_AXIS));
  var styles=new ButtonGroup();
  var colors=new ButtonGroup();
  var colorButtons=new ArrayList<JToggleButton>();
  // Tabs only control which editor is visible. None, shuffle and the
  // six fixed shapes are an independent, mutually exclusive selection.
  var vinylModes=new ButtonGroup();
  var vinylSection=new JPanel(new GridLayout(1,2,8,0));
  vinylSection.setOpaque(false);
  vinylSection.setBorder(BorderFactory.createEmptyBorder(14,0,0,0));
  vinylSection.getAccessibleContext().setAccessibleName(text("彩胶设置"));
  var colorTab=option(text("颜色"),"COLOR_TAB",vinylModes,!initial.patterned(),null);
  var pattern=option(text("花纹"),"PATTERN_TAB",vinylModes,initial.patterned(),null);
  vinylSection.add(colorTab);
  vinylSection.add(pattern);
  var patterns=new ButtonGroup();
  var shapes=new ArrayList<JToggleButton>();
  for(var shape:VinylPattern.Shape.values())
   shapes.add(option(shape.title(DiscText.locale()),shape.name(),patterns,initial.patterned()&&shape==initial.fixedPattern(),null));
  var amberButton=shapes.get(VinylPattern.Shape.AMBER.ordinal());
  var random=option(text("随机花纹"),"RANDOM_SHAPE",patterns,initial.patterned()&&initial.fixedPattern()==null,null);
  random.setToolTipText(text("从六种花纹中随机选择，同一专辑切歌时保持不变。"));
  var solid=option(text("无花纹（纯色）"),"SOLID",patterns,!initial.patterned(),null);
  solid.setToolTipText(text("去掉花纹，保留唱片沟槽和当前颜色设置。"));
  shapes.add(random);shapes.add(solid);
  for(var button:shapes)alignPattern(button);
  var follow=option(text("随封面配色"),"FOLLOW_COVER",colors,initial.followCover(),null);
  follow.setToolTipText(text("使用封面中占比最高的有彩色。仅在封面只有黑白灰时，从六色中随机选取。"));
  follow.setIcon(new ColorToolIcon(false));
  var manual=album==null?null:option(text("手动取色"),"MANUAL",colors,initial.picked()!=null,null);
  if(manual!=null)manual.setIcon(new ColorToolIcon(true));
  class Draft {
   DiscSettings.VinylColor swatch=initial.color();
   DiscSettings.CoverDye picked=initial.picked();
   DiscSettings.VinylDye preview;
   ButtonModel previous;
   // A stock CD/black vinyl stores a dormant blue swatch. Offer gold only
   // before the first choice. A saved vinyl color is already a choice.
   boolean offerGold=initial.style()!=DiscSettings.Style.COLORED_VINYL&&!initial.patterned()
       &&initial.color()==DiscSettings.VinylColor.BLUE&&!initial.followCover()&&initial.picked()==null;
   boolean manualMode(){return manual!=null&&manual.isSelected();}
  }
  var draft=new Draft();
  var colorSection=vinylGrid(text("盘面颜色"));
  var patternSection=vinylGrid(text("盘面花纹"));
  for(int i=0;i<shapes.size();i++)addChoice(patternSection,shapes.get(i),i);
  var editor=new JPanel(new CardLayout());
  editor.setOpaque(false);
  editor.setBorder(BorderFactory.createEmptyBorder(12,0,0,0));
  editor.add(colorSection,"COLOR");
  editor.add(patternSection,"PATTERN");
  var summary=new JPanel(new BorderLayout(12,0));
  summary.setOpaque(false);
  summary.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(12,0,0,0),
     BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,new Color(0x44535d)),
          BorderFactory.createEmptyBorder(9,0,0,0))));
  var previewIcon=new JLabel();
  previewIcon.setPreferredSize(new Dimension(64,64));
  summary.add(previewIcon,BorderLayout.WEST);
  var status=label("",16,Font.BOLD,TEXT);
  var hint=label("",13,Font.PLAIN,MUTED);
  var captions=new JPanel(new GridLayout(2,1,0,1));
  captions.setOpaque(false);
  status.setVerticalAlignment(SwingConstants.BOTTOM);
  hint.setVerticalAlignment(SwingConstants.TOP);
  captions.add(status);captions.add(hint);
  summary.add(captions);
  var reelOptions=new ButtonGroup();
  var reelColors=new ButtonGroup();
  var reelPalette=new JPanel(new GridLayout(0,3,8,8));
  reelPalette.setOpaque(false);
  reelPalette.setBorder(BorderFactory.createEmptyBorder(8,0,0,0));
  reelPalette.getAccessibleContext().setAccessibleName(text("开盘磁带颜色"));
  for(var color:DiscSettings.ReelColor.values()){
   var button=option(text(color.label),color.name(),reelColors,color==initial.reelColor(),
     color==DiscSettings.ReelColor.RANDOM?null:new Color(color.rgb));
   if(color==DiscSettings.ReelColor.RANDOM){
    var icon=new RandomSwatch(DiscSettings.ReelColor.PALETTE.stream().mapToInt(entry->entry.rgb).toArray());
    button.setIcon(icon);
    button.setDisabledIcon(icon);
   }
   reelPalette.add(button);
  }
  var reelSection=new JPanel(new GridLayout(1,2,8,0));
  reelSection.setOpaque(false);
  reelSection.setBorder(BorderFactory.createEmptyBorder(14,0,0,0));
  reelSection.getAccessibleContext().setAccessibleName(text("开盘磁带外观"));
  reelSection.add(option(text("纯色"),DiscSettings.Style.REEL.name(),reelOptions,
      initial.style()!=DiscSettings.Style.REEL_COVER,null));
  reelSection.add(option(text("专辑封面"),DiscSettings.Style.REEL_COVER.name(),reelOptions,
      initial.style()==DiscSettings.Style.REEL_COVER,null));
  Runnable refresh=()->{
   var style=DiscSettings.Style.valueOf(styles.getSelection().getActionCommand());
   boolean colored=style==DiscSettings.Style.COLORED_VINYL;
   boolean showPattern=pattern.isSelected();
   boolean auto=follow.isSelected();
   if(colored){
    ((CardLayout)editor.getLayout()).show(editor,showPattern?"PATTERN":"COLOR");
    draft.previous=colors.getSelection();
    if(!auto&&!draft.manualMode())draft.swatch=DiscSettings.VinylColor.valueOf(draft.previous.getActionCommand());
    var dye=draft.swatch;
    // Resolve lazily on opening Match Cover. Keep one immutable RGB per dialog.
    var tint=(DiscSettings.VinylDye)editor.getClientProperty("vinyl.tint");
    if(auto&&tint==null){
     tint=previewTint.get();
     editor.putClientProperty("vinyl.tint",tint);
    }
    var preview=draft.manualMode()?draft.picked:auto?(tint==null?VinylPatternIcons.COVER_EXAMPLE:tint):
        album!=null&&dye==DiscSettings.VinylColor.RANDOM?DiscSettings.VinylColor.randomFor(album.colorHash(),DiscSettings.VINYL_COLOR_SALT):dye;
    draft.preview=preview;
    boolean example=auto&&tint==null;
    var icons=(VinylPatternIcons)editor.getClientProperty("vinyl.icons");
    if(icons==null){
     icons=new VinylPatternIcons(transparency);
     editor.putClientProperty("vinyl.icons",icons);
     setThumbnail(random,icons.randomIcon());
    }
    if(!preview.equals(editor.getClientProperty("vinyl.preview"))){
     for(var shape:VinylPattern.Shape.values())
      if(shape!=VinylPattern.Shape.AMBER)setThumbnail(shapes.get(shape.ordinal()),icons.thumbnail(shape,preview));
     setThumbnail(solid,icons.solid(preview));
     editor.putClientProperty("vinyl.preview",preview);
    }
    // Preview and click use the same rule, even before Amber is selected.
    var amberTint=draft.offerGold?DiscSettings.VinylColor.AMBER:preview;
    amberButton.setToolTipText(text(draft.offerGold?"琥珀纹默认搭配琥珀金，可在「颜色」中改色。":"琥珀纹沿用当前颜色。原色可选「琥珀金」。"));
    if(!amberTint.equals(editor.getClientProperty("vinyl.amberTint"))){
     setThumbnail(amberButton,icons.thumbnail(VinylPattern.Shape.AMBER,amberTint));
     editor.putClientProperty("vinyl.amberTint",amberTint);
    }
    JToggleButton choice=solid.isSelected()?solid:random.isSelected()?random:
        shapes.get(VinylPattern.Shape.valueOf(patterns.getSelection().getActionCommand()).ordinal());
    previewIcon.setIcon(choice.getIcon());
    previewIcon.setToolTipText(example?text("缩略图为示例色，播放时按实际封面取色。"):null);
    String source=draft.manualMode()?text("手动取色"):auto?text("随封面配色"):text(dye.label);
    status.setText(source+"  ·  "+choice.getText()+(example?text("  ·  示例色"):""));
    String hex=example||preview==DiscSettings.VinylColor.RANDOM?"":VinylPicker.hex(preview.rgb())+"  ·  ";
    hint.setIcon(hex.isEmpty()?null:new Swatch(new Color(preview.rgb())));
    hint.setText(hex+(draft.manualMode()?text("仅用于当前专辑。再次点击「手动取色」可重选。"):
       auto?(tint instanceof DiscSettings.VinylColor chosen?text("封面只有黑白灰，已随机选用")+text(chosen.label):
          text("仅当封面只有黑、白、灰时，才从六色中随机选取。")):
       dye==DiscSettings.VinylColor.RANDOM?text("从六色中随机选取，同一专辑切歌时保持不变。"):
       random.isSelected()?text("同一专辑切歌时保持不变。"):
       showPattern&&(draft.offerGold||choice==amberButton)?amberButton.getToolTipText():
       showPattern?text("更换花纹时保留当前颜色。"):text("更换颜色时保留当前花纹。")));
    hint.setToolTipText(hint.getText());
   }
   for(var button:colorButtons)button.setEnabled(colored);
   boolean showReelPalette=style.reel()&&reelOptions.getSelection().getActionCommand().equals(DiscSettings.Style.REEL.name());
   if(vinylSection.isVisible()!=colored||reelSection.isVisible()!=style.reel()||reelPalette.isVisible()!=showReelPalette){
    vinylSection.setVisible(colored);
    editor.setVisible(colored);
    summary.setVisible(colored);
    reelPalette.setVisible(showReelPalette);
    reelSection.setVisible(style.reel());
    var dialog=SwingUtilities.getWindowAncestor(panel);
    if(dialog instanceof JDialog settingsWindow)fitSettingsWindow(settingsWindow);
   }
  };
  var styleRow=new JPanel(new GridLayout(1,4,8,0));
  styleRow.setOpaque(false);
  for(var style:DiscSettings.Style.values()){
   if(style==DiscSettings.Style.REEL_COVER)continue;
   var button=option(text(style.label),style.name(),styles,style==initial.style()||style.reel()&&initial.style().reel(),null);
   var size=button.getPreferredSize();
   var insets=button.getInsets();
   int textWidth=button.getFontMetrics(button.getFont()).stringWidth(text(style.label));
   button.setPreferredSize(new Dimension(Math.max(136,Math.max(size.width,textWidth+insets.left+insets.right+12)),size.height));
   button.addActionListener(event->refresh.run());
   styleRow.add(button);
  }
  fields.add(styleRow);
  for(var color:DiscSettings.VinylColor.values()){
   if(color==DiscSettings.VinylColor.BLACK)continue;
   var button=option(text(color.label),color.name(),colors,!initial.followCover()&&initial.picked()==null&&color==initial.color(),color==DiscSettings.VinylColor.RANDOM?null:new Color(color.shade(85)));
   // Action events also fire for an explicit click on the current swatch.
   button.addActionListener(event->{draft.offerGold=false;refresh.run();});
   button.getAccessibleContext().setAccessibleName(text(color.label));
   button.setToolTipText(color==DiscSettings.VinylColor.RANDOM?text("本次启动中，同一专辑沿用同一颜色。"):text(color.label));
   button.setHorizontalAlignment(SwingConstants.LEFT);
   button.setIconTextGap(13);
   button.setBorder(BorderFactory.createEmptyBorder(8,18,8,8));
   if(color!=DiscSettings.VinylColor.RANDOM)addChoice(colorSection,button,colorButtons.size());
   colorButtons.add(button);
  }
  var sources=new JPanel(new GridLayout(1,manual==null?2:3,8,0));
  sources.setOpaque(false);
  sources.add(colorButtons.getLast());
  follow.addActionListener(event->{draft.offerGold=false;refresh.run();});
  colorButtons.add(follow);
  sources.add(follow);
  if(manual!=null){
   colorButtons.add(manual);
   sources.add(manual);
   manual.addActionListener(event->{
    var shape=solid.isSelected()?null:VinylPattern.select(album.colorHash(),DiscSettings.VINYL_COLOR_SALT,
        0,0,random.isSelected()?null:VinylPattern.Shape.valueOf(patterns.getSelection().getActionCommand())).shape();
    Integer result=picker.choose(shape,draft.preview.rgb());
    if(result==null)colors.setSelected(draft.previous,true);
    else {draft.picked=new DiscSettings.CoverDye(result);draft.offerGold=false;}
    refresh.run();
   });
  }
  for(var button:colorButtons){
   button.setHorizontalAlignment(SwingConstants.LEFT);
   button.setIconTextGap(11);
   button.setBorder(BorderFactory.createEmptyBorder(8,16,8,21));
   button.putClientProperty("vinyl.swatch",Boolean.TRUE);
  }
  var c=new GridBagConstraints();
  c.gridx=0;c.gridy=2;c.gridwidth=3;c.fill=GridBagConstraints.BOTH;
  c.insets=new Insets(4,0,0,0);
  sources.setPreferredSize(new Dimension(567,74));
  colorSection.add(sources,c);
  fields.add(reelSection);
  fields.add(vinylSection);
  fields.add(editor);
  fields.add(summary);
  fields.add(reelPalette);
  var goldButton=colorButtons.stream().filter(b->DiscSettings.VinylColor.AMBER.name().equals(b.getActionCommand())).findFirst().orElseThrow();
  for(var button:shapes)button.addActionListener(event->{
   if(button==amberButton&&draft.offerGold)goldButton.setSelected(true);
   draft.offerGold=false;
   refresh.run();
  });
  colorTab.addActionListener(event->refresh.run());
  pattern.addActionListener(event->refresh.run());
  for(var button:reelSection.getComponents())((JToggleButton)button).addActionListener(event->refresh.run());
  panel.add(settingsScroll(fields),BorderLayout.CENTER);
  refresh.run();

  var actions=new JPanel(new GridLayout(1,2,14,0));
  actions.setOpaque(false);
  var cancel=new ActionButton(text("取消"),false);
  cancel.addActionListener(event->close.run());
  var confirm=new ActionButton(text("确认"),true);
  confirm.addActionListener(event->{
   var style=DiscSettings.Style.valueOf(styles.getSelection().getActionCommand());
   var color=draft.swatch;
   if(style.reel())style=DiscSettings.Style.valueOf(reelOptions.getSelection().getActionCommand());
   var reelColor=DiscSettings.ReelColor.valueOf(reelColors.getSelection().getActionCommand());
   var shape=solid.isSelected()||random.isSelected()?null:
       VinylPattern.Shape.valueOf(patterns.getSelection().getActionCommand());
   save.accept(new DiscSettings.Appearance(style,color,reelColor,initial.vinylLabel(),!solid.isSelected(),shape,follow.isSelected(),draft.manualMode()?draft.picked:null));
  });
  actions.add(cancel);
  actions.add(confirm);
  panel.add(actions,BorderLayout.SOUTH);
  panel.registerKeyboardAction(event->close.run(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
  return panel;
 }

 private static JPanel vinylGrid(String name){
  var grid=new GridBagLayout();
  grid.columnWeights=new double[]{1,1,1};
  grid.rowWeights=new double[]{1,1,1};
  var panel=new JPanel(grid);
  panel.getAccessibleContext().setAccessibleName(name);
  panel.setOpaque(false);
  return panel;
 }
 private static void addChoice(JPanel group,JToggleButton button,int index){
  var c=new GridBagConstraints();
  c.gridx=index%3;c.gridy=index/3;c.gridwidth=index==7?2:1;
  c.fill=GridBagConstraints.BOTH;
  int left=c.gridx==0?0:c.gridx==1?3:5,right=c.gridx+c.gridwidth==3?0:c.gridx==0?5:3;
  c.insets=new Insets(c.gridy==0?0:4,left,c.gridy==2?0:4,right);
  // Reserve space for all thumbnails before lazy loading. Tab changes do
  // not resize the dialog or displace the shared summary and action buttons.
  button.setPreferredSize(new Dimension(189*c.gridwidth-left-right,74));
  group.add(button,c);
 }

 static JToggleButton option(String text,String command,ButtonGroup group,boolean selected,Color swatch){
  var button=new JToggleButton(text){
   @Override protected void paintComponent(Graphics graphics){
    var g=(Graphics2D)graphics.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    boolean highlighted=isEnabled()&&isSelected();
    g.setColor(highlighted?new Color(0x375669):new Color(255,255,255,isEnabled()?18:9));
    g.fillRoundRect(0,0,getWidth()-1,getHeight()-1,14,14);
    g.setColor(highlighted||hasFocus()?BLUE:new Color(255,255,255,32));
    g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,14,14);
    if(highlighted&&Boolean.TRUE.equals(getClientProperty("vinyl.swatch"))){
     int x=getWidth()-22,y=getHeight()/2;
     g.setColor(BLUE);g.fillOval(x-8,y-8,16,16);
     g.setColor(new Color(0x142f40));g.setStroke(new BasicStroke(1.8f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
     g.drawLine(x-4,y,x-1,y+3);g.drawLine(x-1,y+3,x+4,y-3);
    }
    g.dispose();
    super.paintComponent(graphics);
   }
  };
  button.setFont(UI_FONT.deriveFont(Font.PLAIN,15f));
  button.setForeground(TEXT);
  button.setBorder(BorderFactory.createEmptyBorder(10,12,10,12));
  button.setContentAreaFilled(false);
  button.setFocusPainted(false);
  button.setActionCommand(command);
  if(swatch!=null){
   button.setIcon(new Swatch(swatch));
   button.setDisabledIcon(new Swatch(swatch.darker().darker()));
   button.setIconTextGap(8);
  }
  if(command.equals(DiscSettings.VinylColor.RANDOM.name())){
   var icon=new RandomSwatch(java.util.Arrays.stream(DiscSettings.VinylColor.values())
     .filter(color->color!=DiscSettings.VinylColor.BLACK&&color!=DiscSettings.VinylColor.RANDOM)
     .mapToInt(color->color.shade(85)).toArray());
   button.setIcon(icon);
   button.setDisabledIcon(icon);
   button.setIconTextGap(8);
  }
  if(group!=null)group.add(button);
  button.setSelected(selected);
  return button;
 }

 private static void alignPattern(JToggleButton button){
  button.setHorizontalAlignment(SwingConstants.LEFT);
  button.setBorder(BorderFactory.createEmptyBorder(5,8,5,5));
  button.setIconTextGap(8);
  button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
 }
 private static void setThumbnail(JToggleButton button,Image image){
  if(image==null)return;
  var icon=new PatternIcon(image);
  button.setIcon(icon);
  button.setDisabledIcon(icon);
 }
 record ColorToolIcon(boolean dropper) implements Icon {
  public int getIconWidth(){return 21;}
  public int getIconHeight(){return 21;}
  public void paintIcon(Component component,Graphics graphics,int x,int y){
   var g=(Graphics2D)graphics.create();
   try{
    g.translate(x,y);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(component instanceof AbstractButton button&&!button.isSelected()?TEXT:BLUE);
    g.setStroke(new BasicStroke(1.7f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
    if(dropper){
     g.rotate(Math.PI/4,10,10);
     g.drawRoundRect(8,-1,4,8,4,4);g.drawLine(5,6,15,6);
     g.drawPolyline(new int[]{8,8,10,12,12},new int[]{6,17,21,17,6},5);
    }else{
     g.drawRoundRect(2,2,17,17,5,5);g.fillOval(12,5,3,3);
     g.drawPolyline(new int[]{2,7,12,15,19},new int[]{15,10,15,12,16},5);
    }
   }finally{g.dispose();}
  }
 }
 // Use the original thumbnail at high DPI instead of enlarging a 1x intermediate bitmap.
 private record PatternIcon(Image image) implements Icon {
  @Override public int getIconWidth(){return 64;}
  @Override public int getIconHeight(){return 64;}
  @Override public void paintIcon(Component c,Graphics graphics,int x,int y){
   var g=(Graphics2D)graphics.create();
   try{
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.drawImage(image,x,y,getIconWidth(),getIconHeight(),c);
   }finally{g.dispose();}
  }
 }
 private record RandomSwatch(int[] colors) implements Icon {
  @Override public int getIconWidth(){return 20;}
  @Override public int getIconHeight(){return 20;}
  @Override public void paintIcon(Component component,Graphics graphics,int x,int y){
   var g=(Graphics2D)graphics.create();
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   for(int i=0;i<colors.length;i++){
    var color=new Color(colors[i]);
    g.setColor(component.isEnabled()?color:color.darker().darker());
    g.fillArc(x,y,19,19,90+i*60,60);
   }
   g.setColor(new Color(255,255,255,65));
   g.drawOval(x,y,19,19);
   g.dispose();
  }
 }

 private record Swatch(Color color) implements Icon {
  @Override public int getIconWidth(){return 20;}
  @Override public int getIconHeight(){return 20;}
  @Override public void paintIcon(Component component,Graphics graphics,int x,int y){
   var g=(Graphics2D)graphics.create();
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   g.setColor(color);
   g.fillOval(x,y,19,19);
   g.setColor(new Color(255,255,255,65));
   g.drawOval(x,y,19,19);
   g.dispose();
  }
 }

 @Override public void close(){
  if(active==this)active=null;
  SwingUtilities.invokeLater(()->{albumRead.clear();if(window!=null)window.dispose();});
 }
}
