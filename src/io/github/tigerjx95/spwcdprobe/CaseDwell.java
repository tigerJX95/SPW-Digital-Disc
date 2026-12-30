package io.github.tigerjx95.spwcdprobe;

/** UI-thread observations only. Never schedules a task or decides when a command runs. */
final class CaseDwell {
 private String origin;
 private long readyAt;
 private int polls;
 void reset(){origin=null;readyAt=0;polls=0;}
 void painted(String phase,long at){
  if(origin!=null)return;
  origin=phase;readyAt=at;
 }
 void prepared(){
  if("ENTRY".equals(origin)||"EXIT".equals(origin))polls++;
 }
 String take(String action,long at){
  boolean enter="ENTER".equals(action);
  boolean match=enter?("ENTRY".equals(origin)||"EXIT".equals(origin)):
      "OPEN".equals(action)&&("ENTER".equals(origin)||"CLOSE".equals(origin));
  long micros=match&&at>=readyAt?(at-readyAt)/1000:-1;
  String result=" from="+(match?origin:"NONE")+" dwellUs="+micros+" idlePolls="+(enter&&match?polls:0);
  reset();
  return result;
 }
}
