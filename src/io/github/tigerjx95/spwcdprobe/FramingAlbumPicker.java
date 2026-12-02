package io.github.tigerjx95.spwcdprobe;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import static io.github.tigerjx95.spwcdprobe.DiscOrderDialog.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.AlbumKey;
import static io.github.tigerjx95.spwcdprobe.FramingAlbumLibrary.Entry;

final class FramingAlbumPicker extends JPanel {
 private final DefaultListModel<Entry> results=new DefaultListModel<>();
 private final JList<Entry> list=new JList<>(results);
 private final JTextField search=new AlbumSearchField();
 private final JLabel status=label("正在读取曲库…",15,Font.PLAIN,MUTED);
 private final LinkedHashMap<AlbumKey,Icon> thumbnails=new LinkedHashMap<>(16,.75f,true);
 private final Set<AlbumKey> missing=new HashSet<>();
 private final JScrollPane scroll=new JScrollPane(list);
 private List<Entry> catalog=List.of();
 private final CoverFramingDialog.WindowRead read=new CoverFramingDialog.WindowRead();
 private Entry editing;
 private boolean reading,loaded,thumbnailPending,closed;
 private final javax.swing.Timer filterDelay=new javax.swing.Timer(120,event->filter());

 FramingAlbumPicker(Entry current,Consumer<Entry> edit){
  super(new BorderLayout(0,8));
  editing=current;
  setBackground(new Color(0x25313a));
  setBorder(BorderFactory.createEmptyBorder(6,10,10,10));
  setPreferredSize(new Dimension(340,300));
  var heading=new JPanel(new BorderLayout(0,6));
  heading.setOpaque(false);
  status.setFont(search.getFont());
  heading.add(search,BorderLayout.NORTH);
  heading.add(status,BorderLayout.SOUTH);
  add(heading,BorderLayout.NORTH);

  list.setFixedCellHeight(58);
  list.setBackground(new Color(0x1d2831));
  list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
  list.setCellRenderer(new AlbumRow());
  scroll.setBorder(BorderFactory.createEmptyBorder());
  scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
  add(scroll,BorderLayout.CENTER);
  scroll.getViewport().addChangeListener(event->loadThumbnail());
  list.addMouseListener(new MouseAdapter(){
   @Override public void mouseClicked(MouseEvent event){
    if(!SwingUtilities.isLeftMouseButton(event)||event.getClickCount()!=1)return;
    int index=list.locationToIndex(event.getPoint());
    if(index<0||!list.getCellBounds(index,index).contains(event.getPoint()))return;
    edit.accept(results.get(index));
   }
  });
  list.registerKeyboardAction(event->{if(list.getSelectedValue()!=null)edit.accept(list.getSelectedValue());},
      KeyStroke.getKeyStroke("ENTER"),WHEN_FOCUSED);
  filterDelay.setRepeats(false);
  search.getDocument().addDocumentListener(new DocumentListener(){
   public void insertUpdate(DocumentEvent event){scheduleFilter();}
   public void removeUpdate(DocumentEvent event){scheduleFilter();}
   public void changedUpdate(DocumentEvent event){scheduleFilter();}
  });
  search.addActionListener(event->filter());
 }

 void setEditingAlbum(Entry entry){
  editing=entry;
  list.repaint();
 }

 Entry coverEntry(Entry preferred){
  for(var entry:catalog){
   if(entry.key().equals(preferred.key()))return preferred.withAlternatives(entry);
  }
  return preferred;
 }

 void setThumbnail(Entry entry,BufferedImage artwork){
  var image=FramingAlbumLibrary.scaled(artwork,artwork.getWidth(),artwork.getHeight(),42);
  missing.remove(entry.key());
  thumbnails.put(entry.key(),new ImageIcon(image));
  if(thumbnails.size()>96)thumbnails.pollFirstEntry();
  list.repaint();
 }

 void open(Supplier<CompletionStage<List<Entry>>> loadAlbums){
  SwingUtilities.invokeLater(this::loadThumbnail);
  if(reading||loaded||closed)return;
  reading=true;
  status.setText("正在读取曲库…");
  try{
   read.listen(loadAlbums.get(),(albums,error)->{
    if(closed)return;
    reading=false;
    if(error!=null){status.setText("暂时无法读取曲库");return;}
    var entries=new ArrayList<>(albums);
    int index=0;
    while(index<entries.size()&&!isEditing(entries.get(index)))index++;
    if(index<entries.size())entries.addFirst(entries.remove(index));
    else if(hasEditingAlbum())entries.addFirst(editing);
    catalog=List.copyOf(entries);
    loaded=true;
    filter();
   });
  }catch(RuntimeException|LinkageError unavailable){
   reading=false;
   status.setText("暂时无法读取曲库");
  }
 }

 private void scheduleFilter(){
  if(!closed)filterDelay.restart();
 }

 private void filter(){
  if(!loaded||closed)return;
  filterDelay.stop();
  String query=search.getText().strip().toLowerCase(Locale.ROOT);
  results.clear();
  results.addAll(catalog.stream().filter(entry->entry.searchText().contains(query)).toList());
  status.setText(results.isEmpty()?"没有匹配的专辑":"点击专辑编辑取景");
  loadThumbnail();
 }

 private static String artistAndYear(Entry entry){
  String details=entry.artist();
  if(entry.key().year()>0)details+=(details.isEmpty()?"":" · ")+entry.key().year();
  return details;
 }

 private boolean hasEditingAlbum(){
  return editing!=null&&editing.key().album()!=null;
 }

 private boolean isEditing(Entry entry){
  return editing!=null&&editing.key().equals(entry.key());
 }

 private void loadThumbnail(){
  if(thumbnailPending||closed||!isShowing())return;
  int first=Math.max(0,list.getFirstVisibleIndex());
  int last=Math.min(results.size()-1,list.getLastVisibleIndex());
  for(int i=first;i<=last;i++){
   Entry entry=results.get(i);
   if(!entry.hasSources()||thumbnails.containsKey(entry.key())||missing.contains(entry.key()))continue;
   thumbnailPending=true;
   try{
    read.listen(FramingAlbumLibrary.cover(entry,42),(image,error)->{
     if(closed)return;
     if(!thumbnails.containsKey(entry.key())){
      if(image!=null)setThumbnail(entry,image);
      else missing.add(entry.key());
     }
     thumbnailPending=false;
     loadThumbnail();
    });
   }catch(RuntimeException|LinkageError unavailable){
    missing.add(entry.key());
    thumbnailPending=false;
    continue;
   }
   break;
  }
 }

 void finishSearchInput(){
  if(!search.isShowing())return;
  var input=search.getInputContext();
  if(input!=null)input.endComposition();
  if(search.isFocusOwner())search.transferFocus();
 }

 void close(){
  closed=true;
  filterDelay.stop();
  read.clear();
  thumbnails.clear();
 }

 private static final class AlbumSearchField extends JTextField {
  private static final String HINT="搜索专辑或艺人";

  AlbumSearchField(){
   setOpaque(false);
   setFont(UI_FONT.deriveFont(Font.PLAIN,15f));
   setForeground(TEXT);
   setCaretColor(TEXT);
   setBackground(new Color(0x28353e));
   setBorder(BorderFactory.createEmptyBorder(7,36,7,12));
   setToolTipText(HINT);
   getAccessibleContext().setAccessibleName(HINT);
  }

  @Override protected void paintComponent(Graphics graphics){
   var g=(Graphics2D)graphics.create();
   try{
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    int width=getWidth()-1,height=getHeight()-1;
    g.setColor(getBackground());
    g.fillRoundRect(0,0,width,height,height,height);
    g.setColor(hasFocus()?BLUE:new Color(0x4b5963));
    g.drawRoundRect(0,0,width,height,height,height);
    g.setColor(MUTED);
    g.setStroke(new BasicStroke(1.6f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
    int cy=getHeight()/2;
    g.drawOval(12,cy-7,11,11);
    g.drawLine(22,cy+3,26,cy+7);
    if(getDocument().getLength()==0){
     g.setFont(getFont());
     var metrics=g.getFontMetrics();
     g.drawString(HINT,getInsets().left,(getHeight()-metrics.getHeight())/2+metrics.getAscent());
    }
   }finally{g.dispose();}
   super.paintComponent(graphics);
  }
 }

 private final class AlbumRow extends JPanel implements ListCellRenderer<Entry>{
  private final JLabel image=new JLabel("♪",SwingConstants.CENTER);
  private final JLabel title=label("",14,Font.BOLD,TEXT);
  private final JLabel artist=label("",13,Font.PLAIN,MUTED);

  AlbumRow(){
   super(new BorderLayout(7,0));
   setBorder(BorderFactory.createEmptyBorder(3,6,3,6));
   image.setPreferredSize(new Dimension(42,42));
   image.setForeground(MUTED);
   title.putClientProperty("html.disable",true);
   artist.putClientProperty("html.disable",true);
   add(image,BorderLayout.WEST);
   var labels=new JPanel(new GridLayout(2,1));
   labels.setOpaque(false);
   labels.add(title);
   labels.add(artist);
   add(labels,BorderLayout.CENTER);
  }

  @Override public Component getListCellRendererComponent(JList<? extends Entry> source,Entry entry,int index,boolean selected,boolean focus){
   setBackground(isEditing(entry)?new Color(0x315363):selected?new Color(0x35434e):new Color(0x1d2831));
   Icon thumbnail=thumbnails.get(entry.key());
   image.setIcon(thumbnail);
   image.setText(thumbnail==null?"♪":"");
   title.setText(entry.key().album());
   artist.setText(artistAndYear(entry));
   return this;
  }
 }
}
