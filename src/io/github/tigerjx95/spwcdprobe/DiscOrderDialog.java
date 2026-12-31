package io.github.tigerjx95.spwcdprobe;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.event.MouseInputAdapter;

/** Opens the disc source and filename ordering editor from the host's preference button. */
public final class DiscOrderDialog implements AutoCloseable {
 static final Color TEXT=new Color(0xeaf0f4);
 static final Color MUTED=new Color(0xb9c5ce);
 static final Color BLUE=new Color(0x49bdeb);
 static final Font UI_FONT=chooseFont();
 private static volatile DiscOrderDialog active;
 private final DiscSettings settings;
 private final Supplier<DiscSettings.ArtworkSource> artworkSource;
 private JDialog window;
 private CompletableFuture<DiscSettings.ArtworkSource> lookup;

 DiscOrderDialog(DiscSettings settings,Supplier<DiscSettings.ArtworkSource> artworkSource){
  this.settings=settings;
  this.artworkSource=artworkSource;
  active=this;
 }

 // Called by the host preference schema through the plugin class loader.
 public static void open(){
  DiscOrderDialog editor=active;
  if(editor!=null)SwingUtilities.invokeLater(()->{
   if(active==editor&&!GraphicsEnvironment.isHeadless())editor.show();
  });
 }

 private void show(){
  if(window!=null&&window.isDisplayable()){window.toFront();return;}
  var owner=KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
  var dialog=new JDialog(owner,"自定义盘面查找顺序",Dialog.ModalityType.MODELESS);
  window=dialog;
  dialog.setUndecorated(true);
  dialog.getAccessibleContext().setAccessibleName("自定义盘面查找顺序");
  dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
  dialog.addWindowListener(new WindowAdapter(){
   @Override public void windowClosed(WindowEvent event){if(window==dialog)window=null;}
  });

  dialog.setContentPane(content(settings.order(),settings::saveOrder,dialog::dispose,this::readStatus));
  fitSettingsWindow(dialog);
  dialog.setVisible(true);
 }

 static Rectangle settingsBounds(Dimension preferred,Rectangle screen,Rectangle anchor){
  Rectangle size=CoverFramingDialog.fittedBounds(preferred,screen,null);
  if(anchor==null)return size;
  Rectangle visible=screen.intersection(anchor);
  if(visible.isEmpty())return size;
  size.x=Math.clamp(visible.x+(visible.width-size.width)/2,screen.x,screen.x+screen.width-size.width);
  size.y=Math.clamp(visible.y+(visible.height-size.height)/2,screen.y,screen.y+screen.height-size.height);
  return size;
 }

 static void fitSettingsWindow(JDialog dialog){
  Window owner=dialog.getOwner();
  boolean owned=owner!=null&&owner.isShowing();
  var display=owned?owner.getGraphicsConfiguration():dialog.getGraphicsConfiguration();
  dialog.setBounds(settingsBounds(dialog.getPreferredSize(),CoverFramingDialog.usableScreen(display),
      owned?owner.getBounds():null));
 }

 static JScrollPane settingsScroll(JComponent controls){
  var scroll=new JScrollPane(controls);
  scroll.setBorder(BorderFactory.createEmptyBorder());
  scroll.setOpaque(false);
  scroll.getViewport().setOpaque(false);
  scroll.getVerticalScrollBar().setUnitIncrement(16);
  return scroll;
 }

 private CompletableFuture<DiscSettings.ArtworkSource> readStatus(){
  if(lookup==null||lookup.isDone())lookup=CompletableFuture.supplyAsync(artworkSource);
  return lookup;
 }

 static JComponent content(LocalDiscService.LookupOrder order,Predicate<LocalDiscService.LookupOrder> saveOrder,Runnable close,
     Supplier<CompletableFuture<DiscSettings.ArtworkSource>> readStatus){
  var model=new DefaultListModel<String>();
  model.addAll(order.files());
  var sources=new ButtonGroup();
  var external=DiscAppearanceDialog.option("外置图片优先","external",sources,!order.embeddedFirst(),null);
  var embedded=DiscAppearanceDialog.option("FLAC 内嵌优先","flac",sources,order.embeddedFirst(),null);
  var priority=new JPanel(new GridLayout(1,2,10,0));
  priority.setOpaque(false);
  priority.add(external);priority.add(embedded);
  var sequence=label(" ",14,Font.PLAIN,MUTED);
  Runnable refreshSequence=()->sequence.setText(embedded.isSelected()
      ?"FLAC 内嵌盘面（类型 6） → 同碟号图片 → 通用图片"
      :"同碟号图片 → 通用图片 → FLAC 内嵌盘面（类型 6）");
  embedded.addItemListener(event->refreshSequence.run());
  refreshSequence.run();
  var list=new JList<>(model){
   // Keep the rank visible when a short display needs a vertical scrollbar.
   @Override public boolean getScrollableTracksViewportWidth(){return true;}
  };
  list.setOpaque(false);
  list.setCellRenderer(new OrderRow());
  list.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
  list.setVisibleRowCount(LocalDiscService.DEFAULT_NAMES.size());
  list.setFixedCellHeight(64);
  list.setFixedCellWidth(480);
  list.getAccessibleContext().setAccessibleName("盘面文件优先级");
  var drag=new MouseInputAdapter(){
   private int row=-1;
   @Override public void mousePressed(MouseEvent event){
    row=-1;
    if(!SwingUtilities.isLeftMouseButton(event))return;
    int index=list.locationToIndex(event.getPoint());
    if(index>=0&&list.getCellBounds(index,index).contains(event.getPoint()))row=index;
   }
   @Override public void mouseDragged(MouseEvent event){
    if(row<0)return;
    int target=list.locationToIndex(event.getPoint());
    if(target>=0&&target!=row){
     move(list,model,row,target);
     row=target;
    }
   }
   @Override public void mouseReleased(MouseEvent event){row=-1;}
  };
  list.addMouseListener(drag);
  list.addMouseMotionListener(drag);

  list.getAccessibleContext().setAccessibleDescription("拖动文件名，或选中后按 Alt 加上下方向键排序。");
  list.registerKeyboardAction(event->move(list,model,list.getSelectedIndex(),list.getSelectedIndex()-1),
    KeyStroke.getKeyStroke("alt UP"),JComponent.WHEN_FOCUSED);
  list.registerKeyboardAction(event->move(list,model,list.getSelectedIndex(),list.getSelectedIndex()+1),
    KeyStroke.getKeyStroke("alt DOWN"),JComponent.WHEN_FOCUSED);
  var reset=new ActionButton("恢复默认",false);
  reset.addActionListener(event->{
   external.setSelected(true);
   model.clear();
   model.addAll(LocalDiscService.DEFAULT_NAMES);
   list.clearSelection();
  });
  var cancel=new ActionButton("取消",false);
  cancel.addActionListener(event->close.run());
  var confirm=new ActionButton("确认",true);
  confirm.addActionListener(event->{
   var orderToSave=new LocalDiscService.LookupOrder(Collections.list(model.elements()),embedded.isSelected());
   external.setEnabled(false);embedded.setEnabled(false);
   list.setEnabled(false);reset.setEnabled(false);cancel.setEnabled(false);confirm.setEnabled(false);
   DiscAppearanceDialog.runSave(()->saveOrder.test(orderToSave),saved->{
    if(!list.isDisplayable())return;
    if(saved){close.run();return;}
    external.setEnabled(true);embedded.setEnabled(true);
    list.setEnabled(true);reset.setEnabled(true);cancel.setEnabled(true);confirm.setEnabled(true);
    JOptionPane.showMessageDialog(list,"无法保存自定义盘面查找顺序。","保存失败",JOptionPane.ERROR_MESSAGE);
   });
  });

  var heading=new JPanel(new BorderLayout(0,12));
  heading.setOpaque(false);
  heading.add(label("自定义盘面查找顺序",22,Font.BOLD,TEXT),BorderLayout.NORTH);
  var hint=new JPanel(new BorderLayout(12,0));
  hint.setOpaque(false);
  hint.setBorder(BorderFactory.createEmptyBorder(0,0,0,4));
  hint.add(label("外置图片顺序 · 拖动调整",16,Font.BOLD,TEXT),BorderLayout.CENTER);
  hint.add(reset,BorderLayout.EAST);
  var sourcePanel=new JPanel(new BorderLayout(0,6));
  sourcePanel.setOpaque(false);
  sourcePanel.add(priority,BorderLayout.NORTH);
  sourcePanel.add(sequence,BorderLayout.CENTER);
  heading.add(sourcePanel,BorderLayout.CENTER);
  heading.add(hint,BorderLayout.SOUTH);

  var actions=new JPanel(new GridLayout(1,2,14,0));
  actions.setOpaque(false);
  actions.setBorder(BorderFactory.createEmptyBorder(12,0,0,0));
  actions.add(cancel);
  actions.add(confirm);

  var content=new JPanel(new BorderLayout(0,10)){
   @Override protected void paintComponent(Graphics graphics){
    var g=(Graphics2D)graphics.create();
    g.setPaint(new GradientPaint(0,0,new Color(0x252d34),0,getHeight(),new Color(0x2c414d)));
    g.fillRect(0,0,getWidth(),getHeight());
    g.setColor(new Color(0x47535c));
    g.drawRect(0,0,getWidth()-1,getHeight()-1);
    g.dispose();
   }
  };
  content.setBorder(BorderFactory.createEmptyBorder(16,24,14,24));
  content.add(heading,BorderLayout.NORTH);
  content.add(settingsScroll(list),BorderLayout.CENTER);
  var status=label(" ",15,Font.BOLD,TEXT);
  status.putClientProperty("html.disable",Boolean.TRUE);
  var orderEffect=label(" ",14,Font.PLAIN,new Color(0xffcf87));
  var details=new JPanel(new GridLayout(0,1,0,4));
  details.setOpaque(false);
  details.add(status);
  details.add(orderEffect);
  var footer=new JPanel(new BorderLayout(0,10));
  footer.setOpaque(false);
  footer.add(details,BorderLayout.NORTH);
  footer.add(actions,BorderLayout.SOUTH);
  content.add(footer,BorderLayout.SOUTH);
  var statusRead=new CoverFramingDialog.WindowRead();
  Runnable refreshStatus=()->{
   if(statusRead.pending())return;
   statusRead.listen(readStatus.get(),(source,error)->{
    status.setText("当前曲目盘面："+(source==null?"盘面来源暂不可用":source.description()));
    orderEffect.setText(source!=null&&source.kind()==DiscSettings.ArtworkKind.GENERATED
        ?"当前曲目没有可用的自定义盘面，调整顺序对当前曲目无效。":" ");
   });
  };
  var refresh=new Timer(500,event->refreshStatus.run());
  content.addHierarchyListener(event->{
   if((event.getChangeFlags()&HierarchyEvent.SHOWING_CHANGED)==0)return;
   if(content.isShowing()){
    refreshStatus.run();
    refresh.start();
   }else{
    refresh.stop();
    statusRead.clear();
   }
  });
  content.registerKeyboardAction(event->close.run(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
  content.addHierarchyListener(event->{
   JRootPane root=SwingUtilities.getRootPane(content);
   if(root!=null)root.setDefaultButton(confirm);
  });
  return content;
 }

 private static Font chooseFont(){
  for(String family:List.of("Microsoft YaHei UI","Microsoft YaHei","Noto Sans CJK SC","PingFang SC")){
   var font=new Font(family,Font.PLAIN,16);
   if(font.getFamily(java.util.Locale.ROOT).equalsIgnoreCase(family)&&font.canDisplayUpTo("自定义盘面查找顺序")==-1)return font;
  }
  return new Font(Font.SANS_SERIF,Font.PLAIN,16);
 }

 static JLabel label(String text,int size,int style,Color color){
  var label=new JLabel(text);
  label.setFont(UI_FONT.deriveFont(style,(float)size));
  label.setForeground(color);
  return label;
 }

 private static final class OrderRow extends JPanel implements ListCellRenderer<String> {
  private final Font nameFont=UI_FONT.deriveFont(Font.BOLD,17f);
  private final Font rankFont=UI_FONT.deriveFont(Font.PLAIN,15f);
  private String name,rank;
  private boolean selected;

  @Override public Component getListCellRendererComponent(JList<? extends String> list,String value,int index,boolean selected,boolean focused){
   name=value;
   rank=Integer.toString(index+1);
   this.selected=selected;
   getAccessibleContext().setAccessibleName(value);
   return this;
  }

  @Override protected void paintComponent(Graphics graphics){
   var g=(Graphics2D)graphics.create();
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   int height=getHeight()-12;
   g.setColor(selected?new Color(0x405563):new Color(255,255,255,14));
   g.fillRoundRect(0,0,getWidth()-1,height-1,14,14);
   g.setColor(selected?new Color(0x638497):new Color(255,255,255,32));
   g.drawRoundRect(0,0,getWidth()-1,height-1,14,14);
   g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
   g.setColor(TEXT);
   g.setFont(nameFont);
   var metrics=g.getFontMetrics();
   g.drawString(name,60,(height+metrics.getAscent()-metrics.getDescent())/2);
   g.setColor(MUTED);
   g.setFont(rankFont);
   metrics=g.getFontMetrics();
   g.drawString(rank,getWidth()-18-metrics.stringWidth(rank),(height+metrics.getAscent()-metrics.getDescent())/2);
   g.setColor(TEXT);
   for(int y=height/2-9;y<=height/2+7;y+=8){
    g.fillOval(25,y,3,3);
    g.fillOval(34,y,3,3);
   }
   g.dispose();
  }
 }

 static final class ActionButton extends JButton {
  private final boolean primary;

  ActionButton(String text,boolean primary){
   super(text);
   this.primary=primary;
   setForeground(primary?new Color(0x142f40):TEXT);
   setFont(UI_FONT.deriveFont(Font.BOLD,text.equals("恢复默认")?14f:16f));
   setBorder(BorderFactory.createEmptyBorder(9,14,9,14));
   setContentAreaFilled(false);
   setOpaque(false);
   setFocusPainted(false);
   setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  }

  @Override protected void paintComponent(Graphics graphics){
   var g=(Graphics2D)graphics.create();
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
   var outline=new RoundRectangle2D.Float(.5f,.5f,getWidth()-1f,getHeight()-1f,14,14);
   boolean hover=getModel().isRollover();
   g.setColor(primary?(hover?BLUE.brighter():BLUE):new Color(255,255,255,hover?30:16));
   g.fill(outline);
   g.setColor(hasFocus()?TEXT:new Color(255,255,255,32));
   g.draw(outline);
   g.dispose();
   super.paintComponent(graphics);
  }
 }

 private static void move(JList<String> list,DefaultListModel<String> model,int from,int to){
  if(!list.isEnabled()||from<0||from>=model.size()||to<0||to>=model.size()||from==to)return;
  model.add(to,model.remove(from));
  list.setSelectedIndex(to);
 }

 @Override public void close(){
  if(active==this)active=null;
  SwingUtilities.invokeLater(()->{if(window!=null)window.dispose();});
 }
}
