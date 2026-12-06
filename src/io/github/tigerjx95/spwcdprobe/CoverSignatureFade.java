package io.github.tigerjx95.spwcdprobe;

/** Samples reveal progress once per sleeve draw, shared by the main image and its reflection. */
final class CoverSignatureFade {
 private static final long MAX_FRAME_STEP_NS = 32_000_000L;
 static final long RETURN_DURATION_NS = 180_000_000L;
 enum Reveal {
  FADE(240), SWEEP(480);
  final long duration;
  Reveal(long millis){duration=millis*1_000_000L;}
 }
 private boolean started;
 private boolean advancing;
 private long presentation;
 private Object artwork;
 private long lastFrame;
 private long elapsed;
 private Reveal reveal=Reveal.FADE;
 record Sample(float progress,float opacity,boolean sweep) {
  private static final Sample HIDDEN = new Sample(0f,0f,false);
  boolean visible(){return progress>0f&&opacity>0f;}
 }

 static Sample returning(Sample painted,long elapsed) {
  float progress=Math.clamp((float)elapsed/RETURN_DURATION_NS,0f,1f);
  float remaining=1f-progress*progress*(3f-2f*progress);
  return new Sample(painted.progress,painted.opacity*remaining,painted.sweep);
 }

 static boolean settled(DiscTransition.Phase phase, boolean coverOnly) {
  // In cover-only mode the remaining virtual disc motion cannot move the sleeve.
  return phase == DiscTransition.Phase.OPEN || (coverOnly && phase == DiscTransition.Phase.OPENING);
 }

 static DiscTransition.Phase playbackPhase(DiscTransition.Phase phase,boolean pageEntry,boolean continuing) {
  if(continuing&&!pageEntry&&(phase==DiscTransition.Phase.TRACK_WAIT||phase==DiscTransition.Phase.OPENING))
   return DiscTransition.Phase.OPEN;
  return phase;
 }

 void bind(long presentation,Object artwork) {
  if(this.presentation==presentation&&this.artwork==artwork)return;
  reset();
  this.presentation=presentation;
  this.artwork=artwork;
 }

 Sample sample(DiscTransition.Phase phase,boolean coverOnly,boolean prepared,Reveal requested,boolean animate,long now) {
  advancing=false;
  if (!settled(phase, coverOnly)) {
   reset();
   return Sample.HIDDEN;
  }
  if (!prepared) {
   lastFrame=now;
   return Sample.HIDDEN;
  }
  advancing=true;
  if (!started) {
   started = true;
   lastFrame = now;
   reveal = requested;
   if (animate) return Sample.HIDDEN;
   elapsed = reveal.duration;
   return new Sample(1f,1f,false);
  }
  // A dropped frame cannot turn the entire fade into one visible step.
  long step = Math.clamp(now - lastFrame, 0L, MAX_FRAME_STEP_NS);
  lastFrame = now;
  elapsed = Math.min(reveal.duration, elapsed + step);
  return new Sample(progress(),1f,reveal==Reveal.SWEEP);
 }

 boolean active() { return advancing && started && elapsed < reveal.duration; }

 void reset() {
  started = false;
  advancing = false;
  elapsed = 0;
  artwork = null;
 }

 private float progress() {
  float progress = (float) elapsed / reveal.duration;
  return progress * progress * (3f - 2f * progress);
 }
}
