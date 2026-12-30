package io.github.tigerjx95.spwcdprobe;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import static io.github.tigerjx95.spwcdprobe.DiscOrderDialog.*;
import static io.github.tigerjx95.spwcdprobe.DiscText.text;

/** A modal draft editor owned by the selected album. Never writes preferences itself. */
final class VinylPicker extends JPanel implements AutoCloseable {
 static final Color BACK=new Color(0x28343d);
 private static final Color LINE=new Color(0x47535c);
 private static final Color ERROR=new Color(0xffb5ab);
 private final JTextField code=new JTextField(8);
 private final String hint=text("可输入六位色号，如 #F81449");
 private final JLabel chip=new JLabel();
 private final JLabel message=label(text("正在加载封面…"),14,Font.PLAIN,MUTED);
 private final ActionButton use=new ActionButton(text("使用此颜色"),true);
 final Sleeve sleeve=new Sleeve();
 private final Face face=new Face();
 private final Timer pulse=new Timer(16,event->flushSelection());
 private boolean closed,dirty,writingCode,invalid;
 private VinylPreview preview;
 private int selected=-1,requested=-1;
 private Integer result;
 private record Prepared(BufferedImage image,VinylPreview preview){}
 private CompletableFuture<Prepared> preparing;

 static String hex(int rgb){return "#"+Integer.toHexString(rgb|0x1000000).substring(1).toUpperCase(Locale.ROOT);}
 static int parseColor(String input){
  String value=input.strip();
  int start=value.startsWith("#")?1:0;
  if(value.length()-start!=6)return -1;
  for(int i=start;i<value.length();i++)if(!HexFormat.isHexDigit(value.charAt(i)))return -1;
  return HexFormat.fromHexDigits(value,start,value.length());
 }
 static Integer choose(JDialog owner,String album,VinylPattern.Shape shape,int transparency,int initial,
        Supplier<CompletableFuture<BufferedImage>> source,VinylLabelFraming framing,CoverWhiteBorders.Mode trim){
  var dialog=new JDialog(owner,text("手动取色"),Dialog.ModalityType.DOCUMENT_MODAL);
  dialog.setUndecorated(true);
  dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
  try(var picker=new VinylPicker(album,shape,transparency,initial,dialog::dispose)){
   dialog.setContentPane(picker);
   fitSettingsWindow(dialog);
   try{picker.load(source.get(),shape,transparency,framing,trim);}
   catch(RuntimeException|LinkageError error){picker.failed();}
   dialog.setVisible(true);
   return picker.result;
  }finally{dialog.dispose();}
 }
 private static JPanel row(int gap){var p=new JPanel(new BorderLayout(gap,0));p.setOpaque(false);return p;}
 private static JPanel column(String title,String help,JComponent contents){
  var container=row(0);
  var top=row(8);
  top.setBorder(BorderFactory.createEmptyBorder(0,0,12,0));
  top.add(label(text(title),16,Font.BOLD,TEXT),BorderLayout.WEST);
  var hint=label(help,14,Font.PLAIN,MUTED);hint.setHorizontalAlignment(SwingConstants.RIGHT);
  top.add(hint,BorderLayout.CENTER);
  container.add(top,BorderLayout.NORTH);container.add(contents,BorderLayout.CENTER);
  return container;
 }
 VinylPicker(String album,VinylPattern.Shape shape,int transparency,int initial,Runnable close){
  super(new BorderLayout(0,18));setBackground(BACK);
  setPreferredSize(new Dimension(962,674));
  setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),
    BorderFactory.createEmptyBorder(21,28,21,28)));
  var header=row(18);
  header.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,LINE),
     BorderFactory.createEmptyBorder(0,0,17,0)));
  var title=label(text("手动取色"),23,Font.BOLD,TEXT);
  title.setIcon(new DiscAppearanceDialog.ColorToolIcon(true));title.setIconTextGap(11);
  header.add(title,BorderLayout.WEST);
  var name=DiscAppearanceDialog.plainAlbumLabel(album);
  name.setForeground(MUTED);name.setBorder(BorderFactory.createEmptyBorder(0,12,0,0));
  header.add(name);
  var exit=new JButton("×");exit.setFont(UI_FONT.deriveFont(23f));exit.setForeground(MUTED);
  exit.getAccessibleContext().setAccessibleName(text("关闭"));
  exit.setContentAreaFilled(false);exit.setBorder(BorderFactory.createEmptyBorder(0,6,0,2));
  exit.addActionListener(e->close.run());header.add(exit,BorderLayout.EAST);
  add(header,BorderLayout.NORTH);
  var columns=new JPanel(new GridLayout(1,2,32,0));columns.setOpaque(false);
  columns.add(column("专辑封面",text("点击或拖动选取颜色"),sleeve));
  String detail=shape==null?text("无花纹（纯色）"):shape.title(DiscText.locale());
  columns.add(column("盘面预览",detail,face));
  add(columns);
  var footer=row(12);
  footer.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,LINE),
     BorderFactory.createEmptyBorder(17,0,0,0)));
  var readout=row(12);
  chip.setPreferredSize(new Dimension(48,42));chip.setOpaque(true);
  var labels=row(0);
  var caption=label(text("已选颜色"),13,Font.PLAIN,MUTED);caption.setLabelFor(code);
  code.setFont(new Font(Font.MONOSPACED,Font.BOLD,16));
  code.setForeground(TEXT);code.setDisabledTextColor(MUTED);code.setCaretColor(TEXT);
  code.setBackground(new Color(0x1d2932));code.setSelectionColor(BLUE);code.setSelectedTextColor(BACK);
  code.setToolTipText(hint);code.getAccessibleContext().setAccessibleDescription(hint);
  code.setEnabled(false);styleCode();
  code.addFocusListener(new FocusAdapter(){
   @Override public void focusGained(FocusEvent e){code.selectAll();styleCode();}
   @Override public void focusLost(FocusEvent e){styleCode();}
  });
  code.getDocument().addDocumentListener(new DocumentListener(){
   public void insertUpdate(DocumentEvent e){edited();}
   public void removeUpdate(DocumentEvent e){edited();}
   public void changedUpdate(DocumentEvent e){edited();}
  });
  code.addActionListener(e->{if(use.isEnabled())use.doClick(0);});
  labels.add(caption,BorderLayout.NORTH);labels.add(code);
  readout.add(chip,BorderLayout.WEST);readout.add(labels);footer.add(readout,BorderLayout.WEST);
  report(initial);footer.add(message);
  var actions=row(10);var cancel=new ActionButton(text("取消"),false);
  cancel.setPreferredSize(new Dimension(118,44));use.setPreferredSize(new Dimension(160,44));use.setEnabled(false);
  cancel.addActionListener(e->close.run());
  use.addActionListener(e->{if(!closed&&sleeve.art!=null&&selected>=0){result=selected;close.run();}});
  actions.add(cancel,BorderLayout.WEST);actions.add(use,BorderLayout.EAST);
  footer.add(actions,BorderLayout.EAST);add(footer,BorderLayout.SOUTH);
  registerKeyboardAction(e->close.run(),KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE,0),WHEN_IN_FOCUSED_WINDOW);
  pulse.setRepeats(false);
 }
 void load(CompletableFuture<BufferedImage> source,VinylPattern.Shape shape,int transparency){
  load(source,shape,transparency,null,CoverWhiteBorders.Mode.OFF);
 }
 private void load(CompletableFuture<BufferedImage> source,VinylPattern.Shape shape,int transparency,
        VinylLabelFraming framing,CoverWhiteBorders.Mode trim){
  // Subscribe to the host's published preview without ever cancelling its shared future.
  preparing=source.thenApplyAsync(image->{
   if(image==null)return null;
   try{return new Prepared(image,new VinylPreview(image,shape,transparency,framing,trim));}
   catch(IOException error){throw new CompletionException(error);}
  });
  preparing.whenCompleteAsync((data,error)->{
   if(closed){if(data!=null)data.preview().close();return;}
   if(error!=null||data==null){failed();return;}
   preview=data.preview();sleeve.art=data.image();code.setEnabled(true);message.setText(hint);
   sleeve.repaint();refreshDisc(chip.getBackground().getRGB()&0xffffff);
  },SwingUtilities::invokeLater);
 }
 private void failed(){
  use.setEnabled(false);code.setEnabled(false);sleeve.art=null;
  message.setText(text("无法读取当前专辑封面，请稍后重试。"));message.setToolTipText(message.getText());
 }
 private void refreshDisc(int rgb){
  requested=rgb;
  preview.request(rgb,frame->{
   if(frame==null){failed();return;}
   face.frame=frame;face.repaint();
  });
 }
 private void styleCode(){
  var line=invalid?ERROR:code.hasFocus()?BLUE:LINE;
  code.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(line),
      BorderFactory.createEmptyBorder(2,7,2,7)));
 }
 private void markInvalid(boolean value){
  if(invalid==value)return;
  invalid=value;
  code.setForeground(invalid?ERROR:TEXT);styleCode();
  message.setText(invalid?text("请输入六位色号，如 #F81449"):hint);
  message.setForeground(invalid?ERROR:MUTED);
 }
 private void report(int rgb){
  writingCode=true;
  try{code.setText(hex(rgb));}finally{writingCode=false;}
  chip.setBackground(new Color(rgb));
  markInvalid(false);
 }
 private void edited(){
  if(writingCode||closed||sleeve.art==null)return;
  // The field owns this draft now. Neither an old drag nor an old sample point may win.
  pulse.stop();dirty=false;
  sleeve.sx=sleeve.sy=-1;sleeve.repaint();
  selected=parseColor(code.getText());
  boolean valid=selected>=0;
  use.setEnabled(valid);
  markInvalid(!valid);
  if(valid){
   chip.setBackground(new Color(selected));
   if(selected!=requested)refreshDisc(selected);
  }
 }
 private void flushSelection(){
  if(closed||!dirty||sleeve.art==null)return;
  dirty=false;sleeve.repaint();
  if(selected>=0){
   report(selected);use.setEnabled(true);
   if(selected!=requested)refreshDisc(selected);
  }
 }
 @Override public void close(){
  closed=true;pulse.stop();
  if(preparing!=null)preparing.cancel(false);
  if(preview!=null)preview.close();
  preparing=null;preview=null;sleeve.art=null;face.frame=null;
 }
 private static final class Face extends JComponent {
  BufferedImage frame;
  @Override protected void paintComponent(Graphics graphics){
   if(frame==null)return;
   int size=Math.min(getWidth(),getHeight());
   var g=(Graphics2D)graphics.create();
   try{
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(frame,(getWidth()-size)/2,(getHeight()-size)/2,size,size,null);
   }finally{g.dispose();}
  }
 }
 final class Sleeve extends JComponent {
  BufferedImage art;
  private int sx=-1,sy=-1;
  Sleeve(){
   setFocusable(true);setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
   var mouse=new MouseAdapter(){
    @Override public void mousePressed(MouseEvent e){
     if(SwingUtilities.isLeftMouseButton(e)){requestFocusInWindow();point(e,true);}
    }
    @Override public void mouseDragged(MouseEvent e){if(SwingUtilities.isLeftMouseButton(e))point(e,false);}
    @Override public void mouseReleased(MouseEvent e){if(SwingUtilities.isLeftMouseButton(e))point(e,true);}
   };
   addMouseListener(mouse);addMouseMotionListener(mouse);
   addKeyListener(new KeyAdapter(){
    @Override public void keyPressed(KeyEvent e){
     if(art==null)return;
     int x=sx<0?art.getWidth()/2:sx,y=sy<0?art.getHeight()/2:sy;
     switch(e.getKeyCode()){
      case KeyEvent.VK_UP -> y--;
      case KeyEvent.VK_DOWN -> y++;
      case KeyEvent.VK_LEFT -> x--;
      case KeyEvent.VK_RIGHT -> x++;
      default -> {return;}
     }
     sample(Math.clamp(x,0,art.getWidth()-1),Math.clamp(y,0,art.getHeight()-1),true);
    }
   });
  }
  private Rectangle boundsOfArt(){
   double zoom=Math.min((double)getWidth()/art.getWidth(),(double)getHeight()/art.getHeight());
   int w=Math.max(1,(int)Math.round(art.getWidth()*zoom)),h=Math.max(1,(int)Math.round(art.getHeight()*zoom));
   return new Rectangle((getWidth()-w)/2,(getHeight()-h)/2,w,h);
  }
  private void point(MouseEvent e,boolean immediate){
   if(art==null)return;
   var r=boundsOfArt();
   if(r.contains(e.getPoint()))sample((e.getX()-r.x)*art.getWidth()/r.width,(e.getY()-r.y)*art.getHeight()/r.height,immediate);
   else if(immediate)flushSelection();
  }
  private void sample(int x,int y,boolean immediate){
   int argb=art.getRGB(x,y);
   if((argb>>>24)==0){if(immediate)flushSelection();return;}
   if(x!=sx||y!=sy){sx=x;sy=y;selected=argb&0xffffff;dirty=true;}
   if(immediate){pulse.stop();flushSelection();}
   else if(dirty&&!pulse.isRunning())pulse.start();
  }
  @Override protected void paintComponent(Graphics graphics){
   if(art==null)return;
   var g=(Graphics2D)graphics.create();
   try{
    var r=boundsOfArt();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.clip(new RoundRectangle2D.Double(r.x,r.y,r.width,r.height,18,18));
    g.drawImage(art,r.x,r.y,r.width,r.height,null);
    if(sx<0)return;
    int x=r.x+(int)((sx+.5)*r.width/art.getWidth()),y=r.y+(int)((sy+.5)*r.height/art.getHeight());
    g.setClip(graphics.getClip());
    g.setStroke(new BasicStroke(4));g.setColor(new Color(0x90212b36,true));g.drawOval(x-10,y-10,20,20);
    g.setStroke(new BasicStroke(2));g.setColor(Color.WHITE);g.drawOval(x-10,y-10,20,20);g.fillOval(x-2,y-2,4,4);
    int z=Math.min(10,Math.min(getWidth(),getHeight())/28);
    if(z<3)return;
    int radius=6*z,xx=Math.clamp(x+(x<getWidth()/2?radius+12:-radius-12),radius+3,getWidth()-radius-3);
    int yy=Math.clamp(y+(y>getHeight()/2?-radius-22:radius+22),radius+3,getHeight()-radius-3);
    var clip=g.getClip();
    g.clip(new java.awt.geom.Ellipse2D.Double(xx-radius,yy-radius,2*radius,2*radius));
    g.setColor(BACK);g.fillRect(xx-radius,yy-radius,radius*2,radius*2);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    int a=xx-6*z-z/2,b=yy-6*z-z/2;
    g.drawImage(art,a,b,a+13*z,b+13*z,sx-6,sy-6,sx+7,sy+7,null);
    g.setStroke(new BasicStroke(1));g.setColor(new Color(0x3b051624,true));
    for(int i=0;i<14;i++){
     g.drawLine(a+i*z,b,a+i*z,b+13*z);g.drawLine(a,b+i*z,a+13*z,b+i*z);
    }
    g.setClip(clip);
    g.setColor(BACK);g.setStroke(new BasicStroke(4));g.drawRect(xx-z/2,yy-z/2,z,z);
    g.setColor(Color.WHITE);g.setStroke(new BasicStroke(2));g.drawRect(xx-z/2,yy-z/2,z,z);
    g.setStroke(new BasicStroke(3));g.drawOval(xx-radius,yy-radius,2*radius,2*radius);
   }finally{g.dispose();}
  }
 }
}
