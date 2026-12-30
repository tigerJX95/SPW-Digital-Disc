package io.github.tigerjx95.spwcdprobe;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;

/** Headless rendering of the two actual editor states, for localization checks. */
public final class CaseOptionsProof {
 private static void layout(Container node){
  node.doLayout();
  for(var part:node.getComponents())if(part instanceof Container child)layout(child);
 }
 static BufferedImage render(){
  var editor=new CaseOptionsDialog.Editor(DEFAULT,()->{});
  int gap=12,scale=2;
  var size=editor.getPreferredSize();
  int w=size.width,h=size.height;
  var result=new BufferedImage((2*w+gap)*scale,h*scale,BufferedImage.TYPE_INT_RGB);
  var g=result.createGraphics();
  try{
   g.scale(scale,scale);
   g.setColor(new Color(0x121b22));g.fillRect(0,0,2*w+gap,h);
   g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
   editor.setSize(size);layout(editor);
   editor.printAll(g);
   editor.caseMode.doClick(0);
   editor.paper.doClick(0);
   layout(editor);
   g.translate(w+gap,0);
   editor.printAll(g);
  }finally{g.dispose();}
  return result;
 }
 public static void main(String[] args)throws Exception{
  Locale.setDefault(Locale.Category.DISPLAY,Locale.forLanguageTag(args.length>1?args[1]:"zh-CN"));
  var output=new BufferedImage[1];
  SwingUtilities.invokeAndWait(()->output[0]=render());
  ImageIO.write(output[0],"png",new File(args[0]));
 }
}
