package io.github.tigerjx95.spwcdprobe;

import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.Consumer;
import javax.swing.*;
import static io.github.tigerjx95.spwcdprobe.DiscOrderDialog.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.DiscText.text;

/** Linked preferences live in one editor because the host's lists are static. */
public final class CaseOptionsDialog implements AutoCloseable {
 private static volatile CaseOptionsDialog active;
 private final DiscSettings settings;
 private JDialog window;
 CaseOptionsDialog(DiscSettings settings){this.settings=settings;active=this;}

 // Called from preference_config.json via the plugin class loader.
 public static void open(){
  var editor=active;
  if(editor!=null)SwingUtilities.invokeLater(()->{
   if(active==editor&&!GraphicsEnvironment.isHeadless())editor.show();
  });
 }
 private void show(){
  if(window!=null&&window.isDisplayable()){window.toFront();return;}
  var title=text("出碟动画与包装");
  var dialog=new JDialog(CoverFramingDialog.playerWindow(),title,Dialog.ModalityType.MODELESS);
  window=dialog;
  dialog.setUndecorated(true);
  dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
  dialog.getAccessibleContext().setAccessibleName(title);
  dialog.addWindowListener(new WindowAdapter(){
   @Override public void windowClosed(WindowEvent event){if(window==dialog)window=null;}
  });
  var editor=new Editor(settings.entrySettings(),dialog::dispose);
  editor.save=choice->{
   editor.busy(true);
   dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
   DiscAppearanceDialog.runSave(()->settings.saveTransition(choice),ok->{
    if(window!=dialog||!dialog.isDisplayable())return;
    if(ok){dialog.dispose();return;}
    dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    editor.busy(false);
    JOptionPane.showMessageDialog(dialog,text("无法保存出碟动画与包装。"),text("保存失败"),JOptionPane.ERROR_MESSAGE);
   });
  };
  dialog.setContentPane(editor);
  dialog.getRootPane().setDefaultButton(editor.confirm);
  dialog.getRootPane().registerKeyboardAction(e->{if(editor.cancel.isEnabled())dialog.dispose();},
      KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
  fitSettingsWindow(dialog);
  dialog.setVisible(true);
 }
 @Override public void close(){
  if(active==this)active=null;
  SwingUtilities.invokeLater(()->{if(window!=null)window.dispose();window=null;});
 }

 static final class Editor extends JPanel {
  private final ButtonGroup motion=new ButtonGroup(),pack=new ButtonGroup();
  private final JLabel heading=label(text("唱片盒包装样式"),16,Font.BOLD,TEXT);
  private final JLabel hint=label("",14,Font.PLAIN,MUTED);
  final ActionButton cancel=new ActionButton(text("取消"),false),confirm=new ActionButton(text("确认"),true);
  final JToggleButton slide,roll,caseMode,clear,paper;
  Consumer<Transition> save;
  Editor(Values initial,Runnable close){
   super(new BorderLayout(0,18));
   setBackground(new Color(0x26343e));
   setBorder(BorderFactory.createEmptyBorder(19,21,20,21));
   add(label(text("出碟动画与包装"),22,Font.BOLD,TEXT),BorderLayout.NORTH);
   var rows=new JPanel();
   rows.setOpaque(false);
   rows.setLayout(new BoxLayout(rows,BoxLayout.Y_AXIS));
   slide=choice("经典平移",DiscMotionStyle.CLASSIC,motion,initial.motionStyle());
   roll=choice("滚动出碟",DiscMotionStyle.ROLLING,motion,initial.motionStyle());
   caseMode=choice("唱片盒",DiscMotionStyle.JEWEL_CASE,motion,initial.motionStyle());
   clear=choice("透明盒",Packaging.JEWEL,pack,initial.packaging());
   paper=choice("双折纸盒",Packaging.GATEFOLD,pack,initial.packaging());
   var whenOff=text("选择「唱片盒」动画后可更改包装。");
   var whenOn=text("开合盖动画与 360° 展示使用同一款包装。");
   var metrics=hint.getFontMetrics(hint.getFont());
   hint.setPreferredSize(new Dimension(Math.max(496,Math.max(metrics.stringWidth(whenOn),metrics.stringWidth(whenOff)))+6,24));
   hint.setMaximumSize(new Dimension(Integer.MAX_VALUE,Math.max(hint.getPreferredSize().height,metrics.getHeight()+2)));
   row(rows,label(text("出碟动画样式"),16,Font.BOLD,TEXT),slide,roll,caseMode);
   rows.add(Box.createVerticalStrut(16));
   row(rows,heading,clear,paper);
   rows.add(Box.createVerticalStrut(6));
   rows.add(hint);
   var apply=label(text(initial.amount()==0?"出碟量为 0 时仅显示封面。":"重新进入二级页生效。"),14,Font.PLAIN,MUTED);
   rows.add(apply);
   add(settingsScroll(rows),BorderLayout.CENTER);
   var actions=new JPanel(new GridLayout(1,2,10,0));
   actions.setOpaque(false);actions.add(cancel);actions.add(confirm);
   add(actions,BorderLayout.SOUTH);
   for(var b:new JToggleButton[]{slide,roll,caseMode})b.addItemListener(e->busy(false));
   cancel.addActionListener(e->close.run());
   confirm.addActionListener(e->save.accept(new Transition(DiscMotionStyle.valueOf(motion.getSelection().getActionCommand()),
        Packaging.valueOf(pack.getSelection().getActionCommand()))));
   busy(false);
  }
  private static JToggleButton choice(String title,Enum<?> key,ButtonGroup group,Enum<?> current){
   var button=DiscAppearanceDialog.option(text(title),key.name(),group,key==current,null);
   if(key instanceof Packaging){
    // Some Swing themes draw the disabled selected label in black. Use the
    // same foreground for both choices without clearing the saved selection.
    button.setUI(new javax.swing.plaf.basic.BasicToggleButtonUI(){
     @Override protected void paintText(Graphics g,AbstractButton b,Rectangle rect,String title){
      if(b.isEnabled()){super.paintText(g,b,rect,title);return;}
      g.setColor(b.getForeground());
      javax.swing.plaf.basic.BasicGraphicsUtils.drawStringUnderlineCharAt(
          g,title,-1,rect.x,rect.y+g.getFontMetrics().getAscent());
     }
    });
   }
   return button;
  }
  private static void row(JPanel rows,JLabel heading,JToggleButton... choices){
   var line=new JPanel(new GridLayout(1,choices.length,10,0));
   line.setAlignmentX(LEFT_ALIGNMENT);line.setOpaque(false);
   line.getAccessibleContext().setAccessibleName(heading.getText());
   for(var b:choices)line.add(b);
   rows.add(heading);rows.add(Box.createVerticalStrut(8));rows.add(line);
  }
  void busy(boolean saving){
   boolean enabled=caseMode.isSelected()&&!saving;
   for(var b:new AbstractButton[]{slide,roll,caseMode,cancel,confirm})b.setEnabled(!saving);
   heading.setForeground(enabled?TEXT:new Color(0x9baab5));
   hint.setText(text(caseMode.isSelected()?"开合盖动画与 360° 展示使用同一款包装。":"选择「唱片盒」动画后可更改包装。"));
   for(var b:new JToggleButton[]{clear,paper}){
    b.setForeground(enabled?TEXT:new Color(0xa4b3bf));
    b.setEnabled(enabled);
    b.getAccessibleContext().setAccessibleDescription(hint.getText());
   }
  }
 }
}
