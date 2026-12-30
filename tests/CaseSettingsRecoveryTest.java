package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettingsTest.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.method;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;

/** Separate host helpers simulate a plugin reload and a slider overwriting legacy data. */
public final class CaseSettingsRecoveryTest {
 private static final ArrayList<String> missing=new ArrayList<>();
 private static void inspect(DiscSettings settings,Packaging pack,String step)throws Exception{
  inspect(settings,DiscMotionStyle.JEWEL_CASE,pack,step);
 }
 private static void inspect(DiscSettings settings,DiscMotionStyle expected,Packaging pack,String step)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.MS));
  var field=CdPageProbePlugin.class.getDeclaredField("discSettings");
  field.setAccessible(true);field.set(plugin,settings);
  var cls=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=cls.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var frame=ctor.newInstance(plugin);
  var enter=method(cls,"enterMotion",boolean.class);
  var m=(DiscTransition)value(frame,"motion");
  for(boolean primary:new boolean[]{true,false}){
   enter.invoke(frame,primary);
   m.ready(1);
   boolean boxed=expected==DiscMotionStyle.JEWEL_CASE;
   check(m.phase()==(boxed?DiscTransition.Phase.OPENING:DiscTransition.Phase.COVER),step+" first phase");
   m.tick(1+(boxed?410_000_000L:(primary?DiscTransition.PRIMARY_COVER_NS:100_000_000L)+350_000_000L));
   if(m.style()!=expected||pack!=value(frame,"casePackaging")
       ||m.phase()!=DiscTransition.Phase.OPENING||Math.abs(m.pose().exposed()-.5f)>.001f)
    missing.add(step+" "+pack+" primary="+primary+" became "+m.style()+"/"+value(frame,"casePackaging"));
  }
 }
 private static void defaultsAndSavedChoices()throws Exception{
  var path=Files.createTempDirectory("case-default").resolve("config.json");
  for(int pass=0;pass<2;pass++){
   var manager=new Manager(path,helper(path));
   try(var settings=new DiscSettings(manager,v->{})){
    var current=settings.entrySettings();
    check(current.motionStyle()==DiscMotionStyle.CLASSIC&&current.packaging()==Packaging.JEWEL,"slide with jewel preset");
    check(current.amount()==50&&!current.rotate()&&!current.front(),"other defaults unchanged");
    inspect(settings,DiscMotionStyle.CLASSIC,Packaging.JEWEL,"no saved selection");
    var choice=new AtomicReference<Transition>();
    javax.swing.SwingUtilities.invokeAndWait(()->{
     var editor=new CaseOptionsDialog.Editor(current,()->{});
     editor.save=choice::set;
     check(editor.slide.isSelected()&&!editor.caseMode.isSelected()&&editor.clear.isSelected()
         &&!editor.clear.isEnabled()&&!editor.paper.isEnabled(),"slide with packaging disabled");
     editor.caseMode.doClick(0);
     check(editor.clear.isSelected()&&!editor.paper.isSelected()&&editor.clear.isEnabled()
         &&editor.paper.isEnabled(),"first case choice activates transparent packaging");
     editor.confirm.doClick(0);
    });
    check(choice.get().equals(new Transition(DiscMotionStyle.JEWEL_CASE,Packaging.JEWEL)),"confirmed case preset");
    if(pass==0){
     manager.helper.set(DiscExposure.KEY,50f);
     check(manager.helper.save(),"save unrelated preference");
    }else{
     check(settings.saveTransition(choice.get()),"save first case choice");
     inspect(settings,Packaging.JEWEL,"first case choice");
    }
   }
  }
  try(var s=new DiscSettings(new Manager(path,helper(path)),v->{})){
   inspect(s,Packaging.JEWEL,"restart after choosing case");
  }
  var packOnly=Files.createTempDirectory("pack-only").resolve("config.json");
  var prefs=helper(packOnly);
  prefs.set(PACKAGING_KEY,"GATEFOLD");
  check(prefs.save(),"legacy packaging only");
  try(var s=new DiscSettings(new Manager(packOnly,helper(packOnly)),v->{})){
   inspect(s,DiscMotionStyle.CLASSIC,Packaging.GATEFOLD,"packaging alone must not activate case mode");
  }
  for(var style:new DiscMotionStyle[]{DiscMotionStyle.CLASSIC,DiscMotionStyle.ROLLING}){
   var old=Files.createTempDirectory("case-saved").resolve("config.json");
   var config=helper(old);
   config.set(MOTION_STYLE_KEY,style.name());
   check(config.save(),"save legacy motion only");
   try(var s=new DiscSettings(new Manager(old,helper(old)),v->{})){
    check(s.entrySettings().motionStyle()==style,"explicit legacy motion retained "+style);
    check(s.saveTransition(new Transition(DiscMotionStyle.JEWEL_CASE,Packaging.GATEFOLD)),"select gatefold");
    check(s.saveTransition(new Transition(style,Packaging.GATEFOLD)),"store motion and last packaging");
   }
   try(var s=new DiscSettings(new Manager(old,helper(old)),v->{})){
    check(s.entrySettings().motionStyle()==style&&s.entrySettings().packaging()==Packaging.GATEFOLD,
        "explicit choice and remembered package survive restart "+style);
   }
  }
  System.out.println("PASS fresh and unconfigured profiles, editor, both entry routes, explicit slide and roll after reload");
 }
 private static void reload(Packaging pack)throws Exception{
  var dir=Files.createTempDirectory("case-reload");
  var path=dir.resolve("config.json");
  var runtime=helper(path);
  runtime.set(DiscExposure.KEY,85f);runtime.set(MOTION_STYLE_KEY,"CLASSIC");check(runtime.save(),"runtime");
  var stale=new Manager(path,helper(path));
  try(var first=new DiscSettings(new Manager(path,helper(path)),v->{})){
   check(first.saveTransition(new Transition(DiscMotionStyle.JEWEL_CASE,pack)),"case dialog saved");
  }
  flush();
  var active=new AtomicReference<Values>();
  try(var settings=new DiscSettings(stale,active::set)){
   inspect(settings,pack,"reused helper");
   check(settings.saveAppearance(new Appearance(Style.COLORED_VINYL,VinylColor.AMBER)),"appearance save");
   stale.fire(runtime);flush();
   inspect(settings,pack,"unrelated update");
   check(active.get().amount()==85,"preserve slider");
  }
  try(var reopened=new DiscSettings(new Manager(path,helper(path)),active::set)){
   inspect(reopened,pack,"restart");
   check(reopened.saveTransition(new Transition(DiscMotionStyle.ROLLING,pack)),"switch to rolling");
   flush();check(active.get().motionStyle()==DiscMotionStyle.ROLLING,"explicit rolling");
  }
 }
 private static void partial(Packaging pack)throws Exception{
  var dir=Files.createTempDirectory("case-partial");var path=dir.resolve("config.json");
  var slider=helper(path);
  var runtime=helper(path);
  runtime.set(DiscExposure.KEY,75f);runtime.set(MOTION_STYLE_KEY,"JEWEL_CASE");runtime.set(PACKAGING_KEY,pack.name());
  check(runtime.save(),"old case");
  var manager=new Manager(path,helper(path));
  var active=new AtomicReference<Values>();
  try(var settings=new DiscSettings(manager,active::set)){
   inspect(settings,pack,"legacy");
   slider.set(DiscExposure.KEY,80f);check(slider.save(),"partial native write");
   manager.fire(slider);flush();
   inspect(settings,pack,"partial slider update");
   check(active.get().amount()==80,"updated amount");
   slider.set(DiscExposure.KEY,0f);manager.fire(slider);flush();
   check(active.get().amount()==0,"cover only");
   slider.set(DiscExposure.KEY,80f);manager.fire(slider);flush();
   inspect(settings,pack,"return from zero");
   slider.set(MOTION_STYLE_KEY,"CLASSIC");manager.fire(slider);flush();
   check(active.get().motionStyle()==DiscMotionStyle.CLASSIC,"explicit slide");
  }
 }
 private static void incompleteProfile(String motion,String pack,String legacyMotion,String legacyPack,
                                       DiscMotionStyle expected,Packaging expectedPack)throws Exception{
  var dir=Files.createTempDirectory("disc-choice");
  try{
   var file=dir.resolve("config.json");
   var prefs=helper(file);
   if(legacyMotion!=null)prefs.set(MOTION_STYLE_KEY,legacyMotion);
   if(legacyPack!=null)prefs.set(PACKAGING_KEY,legacyPack);
   check(prefs.save(),"prepare legacy preferences");
   var profilePath=dir.resolve(APPEARANCE_CONFIG);
   var profile=helper(profilePath);
   if(motion!=null)profile.set(MOTION_STYLE_KEY,motion);
   if(pack!=null)profile.set(PACKAGING_KEY,pack);
   check(profile.save(),"prepare partial appearance profile");
   var mgr=new Manager(file,helper(file));
   var state=new AtomicReference<Values>();
   try(var s=new DiscSettings(mgr,state::set)){
    var v=s.entrySettings();
    check(v.motionStyle()==expected&&v.packaging()==expectedPack,
       "profile "+motion+"/"+pack+" expected "+expected+"/"+expectedPack+" got "+v.motionStyle()+"/"+v.packaging());
    var fresh=helper(dir.resolve("slider.json"));
    fresh.set(DiscExposure.KEY,71f);mgr.fire(fresh);flush();
    check(state.get().amount()==71&&state.get().motionStyle()==expected&&state.get().packaging()==expectedPack,
        "slider must keep recovered choices");
    var disk=helper(profilePath);
    check(disk.get(MOTION_STYLE_KEY,"").equals(motion==null?"":motion)
       &&disk.get(PACKAGING_KEY,"").equals(pack==null?"":pack),"do not rewrite on load");
    check(s.saveTransition(new Transition(expected,expectedPack)),"confirm recovered selection");
   }
   var disk=helper(profilePath);
   check(expected.name().equals(disk.get(MOTION_STYLE_KEY,""))&&expectedPack.name().equals(disk.get(PACKAGING_KEY,"")),
       "confirm must write a complete pair");
   try(var s=new DiscSettings(new Manager(file,helper(file)),v->{})){
    inspect(s,expected,expectedPack,"recovered profile after restart");
   }
  }finally{
   try(var walk=Files.walk(dir)){
    for(var file:walk.sorted(java.util.Comparator.reverseOrder()).toList())Files.deleteIfExists(file);
   }
  }
 }
 public static void main(String[] args)throws Exception{
  defaultsAndSavedChoices();
  incompleteProfile("JEWEL_CASE",null,null,null,DiscMotionStyle.JEWEL_CASE,Packaging.JEWEL);
  incompleteProfile(null,"GATEFOLD",null,null,DiscMotionStyle.CLASSIC,Packaging.GATEFOLD);
  incompleteProfile("ROLLING",null,"JEWEL_CASE","GATEFOLD",DiscMotionStyle.ROLLING,Packaging.GATEFOLD);
  incompleteProfile("CLASSIC","invalid","GATEFOLD_CASE",null,DiscMotionStyle.CLASSIC,Packaging.GATEFOLD);
  incompleteProfile("invalid","GATEFOLD","JEWEL_CASE","JEWEL",DiscMotionStyle.JEWEL_CASE,Packaging.GATEFOLD);
  incompleteProfile("invalid","invalid",null,null,DiscMotionStyle.CLASSIC,Packaging.JEWEL);
  System.out.println("PASS 6 partial profiles, slider changes, explicit save and reopen");
  for(var p:Packaging.values()){reload(p);partial(p);}
  check(missing.isEmpty(),missing.toString());
  System.out.println("PASS both case packages, stale profile, slider-only changes, cover-only roundtrip, appearance, restart, both entries and explicit unboxed styles");
 }
}
