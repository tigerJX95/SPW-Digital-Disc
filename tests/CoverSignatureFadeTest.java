package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.DiscTransition.Phase.*;

public final class CoverSignatureFadeTest {
 private static final long MS = 1_000_000L;

 private static void check(boolean condition, String message) {
  if (!condition) throw new AssertionError(message);
 }

 private static float alpha(CoverSignatureFade fade, DiscTransition.Phase phase,boolean coverOnly,
     boolean prepared,long now){
  var sample=fade.sample(phase,coverOnly,prepared,CoverSignatureFade.Reveal.FADE,true,now);
  return sample.progress()*sample.opacity();
 }

 private static void directional(){
  var fade=new CoverSignatureFade();
  check(!fade.sample(OPENING,false,true,CoverSignatureFade.Reveal.SWEEP,true,0).visible(),"ejection suppresses even a ready directional reveal");
  check(!fade.sample(OPEN,false,true,CoverSignatureFade.Reveal.SWEEP,true,0).visible()&&fade.active(),"first open frame begins a sweep");
  CoverSignatureFade.Sample sample=null;
  for(int i=1;i<=8;i++)sample=fade.sample(OPEN,false,true,CoverSignatureFade.Reveal.SWEEP,i==1,i*30*MS);
  check(sample.progress()==.5f&&sample.opacity()==1f,"the sweep is halfway after 240ms without dimming exposed ink");
  var closing=CoverSignatureFade.returning(sample,90*MS);
  check(closing.progress()==.5f&&closing.opacity()==.5f,"closing freezes the revealed portion and fades it out");
  fade.reset();
  fade.sample(OPEN,false,true,CoverSignatureFade.Reveal.SWEEP,true,0);
  for(int i=1;i<=15;i++)sample=fade.sample(OPEN,false,true,CoverSignatureFade.Reveal.SWEEP,false,i*30*MS);
  check(sample.progress()<1f&&fade.active(),"directional reveal is still active at 450ms");
  sample=fade.sample(OPEN,false,true,CoverSignatureFade.Reveal.SWEEP,false,480*MS);
  check(sample.progress()==1f&&!fade.active(),"directional reveal completes after 480ms");
 }

 private static void alreadyShown() {
  var fade = new CoverSignatureFade();
  var style = CoverSignatureFade.Reveal.SWEEP;
  for (var phase : new DiscTransition.Phase[]{TRACK_WAIT, OPENING}) {
   fade.reset();
   var carrying = CoverSignatureFade.playbackPhase(phase, false, true);
   var continued = fade.sample(carrying, false, true, style, false, 0L);
   check(continued.progress() == 1f && continued.opacity() == 1f && !fade.active(),
       "the same artwork stays fully visible during " + phase);
  }
  fade.reset();
  check(CoverSignatureFade.playbackPhase(OPENING, true, true) == OPENING,
      "reopening the page still waits for the first cover expansion");
  check(CoverSignatureFade.playbackPhase(OPENING, false, false) == OPENING,
      "a different signature still waits for track motion to settle");
  check(!fade.sample(OPENING, false, true, CoverSignatureFade.Reveal.SWEEP, false, 0L).visible(),
      "a replacement signature stays hidden during disc ejection");
  check(!fade.sample(OPEN, false, false, CoverSignatureFade.Reveal.SWEEP, false, 20 * MS).visible(),
      "a previously shown signature still waits for matching artwork");
  var settled = fade.sample(OPEN, false, true, CoverSignatureFade.Reveal.SWEEP, false, 40 * MS);
  check(settled.progress() == 1f && settled.opacity() == 1f && settled.visible() && !fade.active(),
      "the same album shows the complete signature without scheduling fade frames");
  var closing = CoverSignatureFade.returning(settled,90*MS);
  check(closing.progress() == 1f && closing.opacity() == .5f,
      "the fully visible signature still follows the cover on return");
  fade.reset();
  check(!fade.sample(OPEN, false, true, CoverSignatureFade.Reveal.SWEEP, true, 80 * MS).visible() && fade.active(),
      "the first settled frame of a different album starts a new reveal");
 }

 private static void temporaryTextureLoss(){
  var fade=new CoverSignatureFade();
  var style=CoverSignatureFade.Reveal.FADE;
  check(!fade.sample(OPENING,false,true,style,true,0).visible(),"fade waits until the disc docks");
  check(!fade.sample(OPEN,false,true,style,true,10*MS).visible(),"fade begins fully transparent");
  var before=fade.sample(OPEN,false,true,style,true,40*MS);
  check(before.visible()&&!before.sweep()&&before.progress()<.06f,"fade starts uniformly");
  check(!fade.sample(OPEN,false,false,style,false,70*MS).visible(),"a missing texture is not drawn");
  var resumed=fade.sample(OPEN,false,true,style,false,100*MS);
  check(resumed.progress()>before.progress()&&resumed.progress()<.2f,
      "a temporary texture loss cannot jump the reveal to full visibility");
  for(int i=1;i<=8;i++)resumed=fade.sample(OPEN,false,true,style,false,(100+i*30)*MS);
  check(resumed.progress()==1f&&!resumed.sweep()&&!fade.active(),"fade reaches a stable frame");
 }

 private static void presentationAndArtwork(){
  var fade=new CoverSignatureFade();
  var style=CoverSignatureFade.Reveal.SWEEP;
  Object artwork=new Object();
  fade.bind(1,artwork);
  var initiallyShown=fade.sample(OPEN,false,true,style,false,0);
  check(initiallyShown.progress()==1f,"same-album replacement can display immediately after docking");
  fade.bind(2,artwork);
  check(!fade.sample(OPENING,false,true,style,true,100*MS).visible(),"reopening waits for the disc");
  fade.bind(2,artwork);
  check(!fade.sample(OPEN,false,true,style,true,150*MS).visible(),"reopening rearms even the identical logo");
  var first=fade.sample(OPEN,false,true,style,true,180*MS);
  fade.bind(2,artwork);
  var phase=CoverSignatureFade.playbackPhase(TRACK_WAIT,false,true);
  var during=fade.sample(phase,false,true,style,true,210*MS);
  check(first.visible()&&during.progress()>first.progress()&&during.progress()<1f,
      "a shared logo continues its sweep through a fast same-album track change");
  fade.bind(3,artwork);
  check(!fade.sample(OPEN,false,true,style,true,240*MS).visible(),
      "a new album ignores even the same image and the previous canvas progress");
 }

 public static void main(String[] args) {
  directional();
  alreadyShown();
  temporaryTextureLoss();
  presentationAndArtwork();
  var fade = new CoverSignatureFade();
  for (var phase : new DiscTransition.Phase[]{WAITING, COVER, OPENING, TRACK_WAIT}) {
   check(alpha(fade,phase, false, true, 600 * MS) == 0f && !fade.active(),
       "preloaded signature stays invisible through " + phase);
  }
  check(alpha(fade,OPEN, false, true, 700 * MS) == 0f && fade.active(),
      "the first settled frame paints without the signature and schedules the fade");
  float afterStall = alpha(fade,OPEN, false, true, 1150 * MS);
  check(afterStall > 0f && afterStall < .1f, "a stalled frame cannot flash to full opacity");
  for (int i = 1; i <= 13; i++) alpha(fade,OPEN, false, true, (1150 + i * 16) * MS);
  check(!fade.active() && alpha(fade,OPEN, false, true, 1400 * MS) == 1f,
      "reaches full opacity and does not request idle redraws");

  check(alpha(fade,TRACK_WAIT, false, true, 1450 * MS) == 0f && !fade.active(),
      "new playback clears the outgoing fade");
  check(alpha(fade,OPEN, false, false, 1600 * MS) == 0f && !fade.active(),
      "a slow file leaves the settled sleeve unsigned");
  check(alpha(fade,OPEN, false, true, 2200 * MS) == 0f && fade.active(),
      "a late signature starts from transparent");
  float midpoint = 0f;
  for (int i = 1; i <= 6; i++) midpoint = alpha(fade,OPEN, false, true, (2200 + i * 20) * MS);
  check(midpoint == .5f, "half opacity after 120ms");
  var painted=new CoverSignatureFade.Sample(midpoint,1f,false);
  var returning=CoverSignatureFade.returning(painted,90*MS);
  check(CoverSignatureFade.returning(painted,0).equals(painted)
      && returning.progress()*returning.opacity()==.25f
      && !CoverSignatureFade.returning(painted,180*MS).visible(),
      "early return fades continuously from the last painted frame to transparent");
  check(alpha(fade,FINISHED, false, true, 2450 * MS) == 0f && !fade.active(),
      "final native cover handoff cannot flash");
  check(alpha(fade,CLOSING, false, true, 2600 * MS) == 0f,
      "exiting before the first settled frame never shows the signature");
  check(alpha(fade,COVER, true, true, 2700 * MS) == 0f && !fade.active(),
      "cover-only reveal still waits for enlargement");
  check(alpha(fade,OPENING, true, true, 2800 * MS) == 0f && fade.active(),
      "cover-only reveal can start once the visible layout settles");
  check(alpha(fade,OPENING, true, true, 2830 * MS) > 0f, "no wait for a hidden disc");
  fade.reset();
  check(!fade.active(), "hidden page and plugin stop discard the current fade");
  System.out.println("PASS signature fade after settled cover, slow image, dropped frame, track change and early return");
 }
}
