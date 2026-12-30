package io.github.tigerjx95.spwcdprobe;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.concurrent.TimeUnit;
import io.github.tigerjx95.spwcdprobe.FramingAlbumLibrary.PreviewKey;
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
 private final ThumbnailReads thumbnails=new ThumbnailReads(
    System::nanoTime,entry->FramingAlbumLibrary.cover(entry,42),()->{list.repaint();loadThumbnail();});
 private final Set<AlbumKey> multipleEditions=new HashSet<>();
 private final JScrollPane scroll=new JScrollPane(list);
 private List<Entry> catalog=List.of();
 private final CoverFramingDialog.WindowRead read=new CoverFramingDialog.WindowRead();
 private Entry editing;
 private boolean reading,loaded,closed;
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
  addHierarchyListener(event->{
   if((event.getChangeFlags()&java.awt.event.HierarchyEvent.SHOWING_CHANGED)!=0&&isShowing())
    SwingUtilities.invokeLater(this::loadThumbnail);
  });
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
   if(entry.sameSource(preferred))return preferred.withAlternatives(entry);
  }
  return preferred;
 }

 void setThumbnail(Entry entry,BufferedImage artwork){
  if(closed)return;
  thumbnails.put(entry,artwork);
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
    var seen=new HashSet<AlbumKey>();
    for(var entry:entries)if(!seen.add(entry.key()))multipleEditions.add(entry.key());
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

 private String artistAndYear(Entry entry){
  String details=entry.artist();
  if(entry.key().year()>0)details+=(details.isEmpty()?"":" · ")+entry.key().year();
  var root=entry.previewKey().root();
  if(multipleEditions.contains(entry.key())&&root!=null&&root.getFileName()!=null)
   details+=(details.isEmpty()?"":" · ")+root.getFileName();
  return details;
 }

 private boolean hasEditingAlbum(){
  return editing!=null&&editing.key().album()!=null;
 }

 private boolean isEditing(Entry entry){
  return entry.sameSource(editing);
 }

 private void loadThumbnail(){
  if(closed||!isShowing())return;
  thumbnails.visible(results,list.getFirstVisibleIndex(),list.getLastVisibleIndex());
 }

 // Confined to the EDT. A null result may be a temporarily unavailable
 // library, not proof that the album will never have artwork.
 static final class ThumbnailReads implements AutoCloseable {
  private static final int LIMIT=96;
  private final LinkedHashMap<PreviewKey,Icon> icons=new LinkedHashMap<>(16,.75f,true);
  private final LinkedHashMap<PreviewKey,Failure> failures=new LinkedHashMap<>();
  private final CoverFramingDialog.WindowRead pending=new CoverFramingDialog.WindowRead();
  private final LongSupplier clock;
  private final Function<Entry,CompletionStage<BufferedImage>> load;
  private final Runnable next;
  private boolean closed;
  private record Failure(long retryAt,int step){}
  ThumbnailReads(LongSupplier clock,Function<Entry,CompletionStage<BufferedImage>> load,Runnable next){
   this.clock=clock;this.load=load;this.next=next;
  }
  Icon get(Entry entry){return icons.get(entry.previewKey());}
  void put(Entry entry,BufferedImage image){
   if(closed)return;
   var icon=FramingAlbumLibrary.scaled(image,image.getWidth(),image.getHeight(),42);
   failures.remove(entry.previewKey());
   icons.put(entry.previewKey(),new ImageIcon(icon));
   if(icons.size()>LIMIT)icons.pollFirstEntry();
  }
  private void failed(PreviewKey key){
   var old=failures.remove(key);
   int step=old==null?0:Math.min(3,old.step()+1);
   failures.put(key,new Failure(clock.getAsLong()+TimeUnit.SECONDS.toNanos(5L<<step),step));
   if(failures.size()>LIMIT)failures.pollFirstEntry();
  }
  void visible(ListModel<Entry> model,int first,int last){
   if(closed||pending.pending()||first<0||last<first)return;
   // A viewport change, filter or reopening provides demand. No repeating retry timer.
   int end=Math.min(Math.min(last+1,model.getSize()),first+LIMIT);
   for(int i=first;i<end;i++){
    var entry=model.getElementAt(i);
    var key=entry.previewKey();
    if(!entry.hasSources()||icons.containsKey(key))continue;
    var failure=failures.get(key);
    if(failure!=null&&clock.getAsLong()-failure.retryAt()<0)continue;
    try{
     // Time out only our view. Do not cancel a shared player request.
     var result=load.apply(entry).toCompletableFuture().copy().orTimeout(15,TimeUnit.SECONDS);
     pending.listen(result,(image,error)->{
      if(closed)return;
      if(!icons.containsKey(key)){
       if(error==null&&image!=null)put(entry,image);else failed(key);
      }
      next.run();
     });
     return;
    }catch(RuntimeException|LinkageError unavailable){failed(key);}
   }
  }
  @Override public void close(){
   closed=true;pending.clear();icons.clear();failures.clear();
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
  thumbnails.close();
  multipleEditions.clear();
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
   Icon thumbnail=thumbnails.get(entry);
   image.setIcon(thumbnail);
   image.setText(thumbnail==null?"♪":"");
   title.setText(entry.key().album());
   artist.setText(artistAndYear(entry));
   return this;
  }
 }
}
