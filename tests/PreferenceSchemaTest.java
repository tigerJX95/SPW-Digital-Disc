package io.github.tigerjx95.spwcdprobe;
import java.nio.file.*;
import java.util.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
/** Executes the pinned host's actual native-settings schema parser. */
public class PreferenceSchemaTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 // Use the same config helper as the player, with its native slider holding
 // a stale, independent config.json. Drive actual Swing button events.
 static int[] pixels(javax.swing.JToggleButton option){
  check(!option.isEnabled(),"inspect disabled control");
  option.setSize(282,44);
  var image=new java.awt.image.BufferedImage(282,44,java.awt.image.BufferedImage.TYPE_INT_RGB);
  var g=image.createGraphics();
  try{
   g.setColor(new java.awt.Color(0x26343e));g.fillRect(0,0,282,44);
   option.printAll(g);
  }finally{g.dispose();}
  int[] ink=image.getRGB(8,4,266,36,null,0,266);
  int green=Arrays.stream(ink).map(c->c>>8&255).max().orElse(0);
  check(green>=160&&Math.abs(green-option.getForeground().getGreen())<=3,"dimmed label is unreadable: "+option.getText()+" ("+green+")");
  return ink;
 }
 static void linkedEditor()throws Exception{
  Path dir=Files.createTempDirectory("spw-case-menu"),file=dir.resolve("config.json");
  try{
   var prefs=DiscSettingsTest.helper(file);
   prefs.set(MOTION_STYLE_KEY,"GATEFOLD_CASE");prefs.set(PACKAGING_KEY,"JEWEL");
   prefs.set("vinyl_pattern_transparency",100f);prefs.set(DiscExposure.KEY,93f);check(prefs.save(),"legacy");
   var manager=new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file));
   try(var settings=new DiscSettings(manager,v->{})){
    check(settings.entrySettings().packaging()==Packaging.GATEFOLD,"migrate old case code");
    var picked=new java.util.concurrent.atomic.AtomicReference<Transition>();
    var cancelled=new java.util.concurrent.atomic.AtomicBoolean();
    javax.swing.SwingUtilities.invokeAndWait(()->{
     var editor=new CaseOptionsDialog.Editor(settings.entrySettings(),()->cancelled.set(true));
     editor.save=picked::set;
     check(editor.caseMode.isSelected()&&editor.paper.isSelected()&&editor.clear.isEnabled(),"open on old choice");
     var size=editor.getPreferredSize();
     editor.slide.doClick(0);
     check(!editor.clear.isEnabled()&&!editor.paper.isEnabled()&&editor.clear.isVisible(),"disabled but visible");
     int[] paperOn=pixels(editor.paper),clearOff=pixels(editor.clear);
     editor.clear.doClick(0);
     editor.roll.doClick(0);
     check(editor.paper.isSelected()&&!editor.clear.isEnabled()&&size.equals(editor.getPreferredSize()),"locked / no shift");
     editor.caseMode.doClick(0);
     check(editor.paper.isSelected()&&editor.clear.isEnabled(),"restore selected paper");
     editor.clear.doClick(0);editor.roll.doClick(0);
     check(editor.clear.isSelected()&&!editor.paper.isSelected(),"remember transparent case");
     check(Arrays.equals(paperOn,pixels(editor.paper))&&Arrays.equals(clearOff,pixels(editor.clear)),
         "disabled text depends on saved selection");
     editor.caseMode.doClick(0);editor.cancel.doClick(0);
     check(cancelled.get()&&picked.get()==null,"cancel discards draft");
     editor.busy(true);
     check(!editor.roll.isEnabled()&&!editor.clear.isEnabled()&&!editor.cancel.isEnabled(),"prevent double submit");
     editor.busy(false);editor.confirm.doClick(0);
    });
    check(picked.get().equals(new Transition(DiscMotionStyle.JEWEL_CASE,Packaging.JEWEL)),"confirmed pair");
    check(settings.entrySettings().packaging()==Packaging.GATEFOLD,"dialog edits do not alter playback");
    check(settings.saveTransition(picked.get()),"apply independent case setting");
    check(settings.saveTransition(new Transition(DiscMotionStyle.ROLLING,Packaging.GATEFOLD)),"switch to roll");
    check(settings.entrySettings().packaging()==Packaging.JEWEL,"disabled packaging cannot overwrite last case");
    prefs.set(DiscExposure.KEY,72f);check(prefs.save(),"native preference after editor");
    manager.fire(prefs);DiscSettingsTest.flush();
    check(settings.entrySettings().motionStyle()==DiscMotionStyle.ROLLING&&settings.entrySettings().amount()==72,
        "native control preserves editor choice");
   }
   try(var settings=new DiscSettings(new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file)),v->{})){
    check(settings.entrySettings().motionStyle()==DiscMotionStyle.ROLLING&&settings.entrySettings().packaging()==Packaging.JEWEL,
        "restart after stale native write");
    check(settings.saveTransition(new Transition(DiscMotionStyle.JEWEL_CASE,Packaging.GATEFOLD)),"select paper");
    check(settings.entrySettings().packaging()==Packaging.GATEFOLD&&settings.entrySettings().amount()==72,"retain exposure");
   }
   try(var settings=new DiscSettings(new DiscSettingsTest.Manager(file,DiscSettingsTest.helper(file)),v->{})){
    check(settings.entrySettings().motionStyle()==DiscMotionStyle.JEWEL_CASE&&settings.entrySettings().packaging()==Packaging.GATEFOLD,
        "restart with paper");
   }
  }finally{
   try(var files=Files.walk(dir)){for(var path:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);}
  }
 }
 public static void main(String[] args)throws Exception{
  var parser=Class.forName(TestHost.parser()).getMethod("\u037f",String.class);
  String publicSchema=Files.readString(Path.of("plugin/preference_config.json"));
  var clean=(List<?>)parser.invoke(null,publicSchema);
  check(clean.size()==1&&((List<?>)clean.getFirst().getClass().getMethod("ԩ").invoke(clean.getFirst())).size()==10,"only normal preferences");
  check(!publicSchema.contains("case_trial_")&&!publicSchema.contains("showCaseTrial")&&!publicSchema.contains("对照测试"),"clean release settings");
  String schema=Files.readString(Path.of("build/generated/plugin/preference_config.json"));
  check(schema.equals(publicSchema),"RC and release builds ship only the public settings");
  var groups=(List<?>)parser.invoke(null,schema);
  check(groups.size()==1,"one native settings group");Object group=groups.get(0);
  var preferences=(List<?>)group.getClass().getMethod("ԩ").invoke(group);
  check(preferences.size()==10,"linked editor, no dye slider");
  Object linked=preferences.getFirst();
  check(linked.getClass().getName().equals(TestHost.model()+"$Ϳ"),"linked settings button");
  check(linked.getClass().getMethod("Ԫ").invoke(linked).equals(CaseOptionsDialog.class.getName()+".open"),"linked callback");
  CaseOptionsDialog.open();
  linkedEditor();
  var items=preferences.subList(1,preferences.size());
  Object slider=items.get(0);var type=slider.getClass();check(type.getName().equals(TestHost.model()+"$Ԫ"),"host recognizes actual seekbar model");
  check(type.getMethod("\u037f").invoke(slider).equals(DiscExposure.KEY),"schema and runtime use same key");
  check(type.getMethod("Ԭ").invoke(slider).equals("config.json"),"schema and runtime use same file");
  check((Float)type.getMethod("ԩ").invoke(slider)==0f&&(Float)type.getMethod("Ԫ").invoke(slider)==100f&&(Float)type.getMethod("ԫ").invoke(slider)==50f,"native slider bounds/default");
  check(items.stream().filter(type::isInstance).count()==1,"exposure is the only slider");
  Object toggle=items.get(1);var toggleType=toggle.getClass();
  check(toggleType.getName().equals(TestHost.model()+"$ԫ"),"native switch model");
  check(toggleType.getMethod("\u037f").invoke(toggle).equals(DiscSettings.FRONT_KEY),"matching front key");
  check(!(Boolean)toggleType.getMethod("Ԫ").invoke(toggle),"front mode defaults off");
  check(toggleType.getMethod("ԫ").invoke(toggle).equals("config.json"),"front and exposure share persisted file");
  Object rotation=items.get(2);var rt=rotation.getClass();
  check(rt.getMethod("\u037f").invoke(rotation).equals(DiscSettings.ROTATE_KEY),"rotation key");
  check(!(Boolean)rt.getMethod("Ԫ").invoke(rotation),"rotation defaults off");
  Object appearance=items.get(3);var appearanceType=appearance.getClass();
  check(appearanceType.getName().equals(TestHost.model()+"$Ϳ"),"native appearance button model");
  check(appearanceType.getMethod("Ԫ").invoke(appearance).equals(DiscAppearanceDialog.class.getName()+".open"),"appearance callback");
  DiscAppearanceDialog.open();
  Object album=items.get(4);
  check(album.getClass()==appearanceType,"native album appearance button model");
  check(appearanceType.getMethod("Ԫ").invoke(album).equals(DiscAppearanceDialog.class.getName()+".openAlbum"),"album appearance callback");
  DiscAppearanceDialog.openAlbum();
  for(int i=5;i<7;i++){
   Object speed=items.get(i);var list=speed.getClass();
   check(list.getName().equals(TestHost.model()+"$ԩ"),"native list model");
   check(list.getMethod("Ϳ").invoke(speed).equals(i==5?DiscSettings.MOTION_SPEED_KEY:DiscSettings.ROTATION_SPEED_KEY),"speed key");
   check(list.getMethod("Ԫ").invoke(speed).equals(List.of("慢速","标准","快速")),"speed labels");
   check(list.getMethod("ԫ").invoke(speed).equals(List.of("SLOW","STANDARD","FAST")),"speed values");
   check(list.getMethod("Ԭ").invoke(speed).equals("STANDARD"),"standard default");
  }
  Object order=items.get(7);var button=order.getClass();
  check(button.getName().equals(TestHost.model()+"$Ϳ"),"native button model");
  check(!schema.contains("case_hinge_set")&&!schema.contains("组合预热"),"retired settings must not return");
  String action=(String)button.getMethod("Ԫ").invoke(order);
  check(action.equals(DiscOrderDialog.class.getName()+".open"),"button targets the plugin callback");
  var method=DiscOrderDialog.class.getMethod("open");
  check(java.lang.reflect.Modifier.isStatic(method.getModifiers()),"callback is public and static");
  method.invoke(null); // Host may open settings even while the plugin is stopped.
  Object trim=items.get(8);var trimType=trim.getClass();
  check(trimType==button,"native cover framing button model");
  check(trimType.getMethod("Ԫ").invoke(trim).equals(CoverFramingDialog.class.getName()+".open"),"cover framing callback");
  CoverFramingDialog.class.getMethod("open").invoke(null);
  var file=Files.createTempFile("spw-trim-test",".json");
  try{
   Files.writeString(file,"{}");
   var config=DiscSettingsTest.helper(file);
   check(DiscSettings.trimCover(config)==CoverWhiteBorders.Mode.OFF,"fresh default");
   config.set(DiscSettings.LEGACY_TRIM_COVER_KEY,true);
   check(DiscSettings.trimCover(config)==CoverWhiteBorders.Mode.PAIRED,"legacy enabled becomes paired");
   config.set(DiscSettings.TRIM_COVER_KEY,"OFF");
   check(DiscSettings.trimCover(config)==CoverWhiteBorders.Mode.OFF,"explicit off overrides legacy");
  }finally{Files.deleteIfExists(file);}
  var right=CoverWhiteBorders.Mode.RIGHT;
  check(CoverWhiteBorders.find(100,100,(x,y)->x<10||x>=76?-1:0xff224466,right)
      .equals(new CoverWhiteBorders.Bounds(0,0,76,100)),"right-only keeps left side");
  check(!CoverWhiteBorders.find(100,100,(x,y)->x>=76?-1:0xff224466,right)
      .trimmedFrom(100,100),"right-only leaves artwork with a white background on just the right intact");
  check(!CoverWhiteBorders.find(100,100,(x,y)->x>=76||x<10&&y!=50?-1:0xff224466,right)
      .trimmedFrom(100,100),"right-only requires an uninterrupted left margin too");
  var fringe=CoverWhiteBorders.find(400,200,(x,y)->{
   if(x<80||x>=300)return -1;
   if(x>=297)return y==50?0xff444444:0xffe8e8e8;
   if(x==296&&y<195)return 0xffeeeeee;
   return 0xff224466;
  },right);
  check(fringe.equals(new CoverWhiteBorders.Bounds(0,0,297,200)),
      "right-only removes a near-white fringe but stops at cover detail");
  check(!CoverWhiteBorders.find(400,200,(x,y)->x>=398?0xffe8e8e8:0xff224466,right)
      .trimmedFrom(400,200),"fringe cleanup requires a confirmed white margin");
  check(!CoverWhiteBorders.find(100,100,(x,y)->x<10||x>=76&&y!=50?-1:0xff224466,right).trimmedFrom(100,100),
      "right-only rejects interrupted white strip");

  check(CoverWhiteBorders.find(100,100,(x,y)->x<24||x>=76?-1:0xff224466)
      .equals(new CoverWhiteBorders.Bounds(24,0,52,100)),"vertical white strips");
  check(CoverWhiteBorders.find(100,100,(x,y)->y<18||y>=82?-1:0xff224466)
      .equals(new CoverWhiteBorders.Bounds(0,18,100,64)),"horizontal white strips");
  check(!CoverWhiteBorders.find(100,100,(x,y)->{
   if(y==83&&x==40)return 0xff982b20;
   return y<18||y>=82?-1:0xff224466;
  }).trimmedFrom(100,100),"horizontal trimming preserves both margins when bottom has title detail");
  check(!CoverWhiteBorders.find(100,100,(x,y)->-1).trimmedFrom(100,100),"all-white artwork stays intact");
  check(!CoverWhiteBorders.find(100,100,(x,y)->x<24?-1:0xff224466).trimmedFrom(100,100),"one-sided white stays intact");
  check(new CoverWhiteBorders.Bounds(3,0,94,100).displayAspect()==1f,"thin border fills square");
  check(new CoverWhiteBorders.Bounds(24,0,52,100).displayAspect()==.52f,"thick border preserves portrait");
  check(new CoverWhiteBorders.Bounds(0,20,100,60).displayAspect()>1.6f,"thick border preserves landscape");
  check(CoverWhiteBorders.find(100,100,(x,y)->x<19||x>=81?(y==50?0xff444444:0xffeeeeee):0xff224466)
      .equals(new CoverWhiteBorders.Bounds(19,0,62,100)),"near-white edge tolerates isolated noise");
  System.out.println("PASS actual SPW preference schema: motion styles, case packaging, speeds, seekbar, switches and buttons");
 }
}
