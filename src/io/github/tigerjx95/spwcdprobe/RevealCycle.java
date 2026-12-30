package io.github.tigerjx95.spwcdprobe;
/** Track one visible presentation, including a clicked entry that continues through settling. */
final class RevealCycle {
 enum Edge { NONE, HIDDEN, SHOWN }
 private boolean initialized,visible;
 boolean visible(){return visible;}
 Edge sample(boolean presentationVisible){
  if(initialized&&visible==presentationVisible)return Edge.NONE;
  initialized=true;visible=presentationVisible;
  return visible?Edge.SHOWN:Edge.HIDDEN;
 }
 void reset(){initialized=false;visible=false;}
}
