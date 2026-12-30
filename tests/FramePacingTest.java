package io.github.tigerjx95.spwcdprobe;

import java.awt.DisplayMode;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;

/** Deterministic clocks. Nothing in this test depends on the OS frame rate. */
public final class FramePacingTest {
 private static final long MS=1_000_000L, S=1000*MS;
 private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 private static final class Monitor extends GraphicsDevice {
  int rate,reads;
  Monitor(int rate){this.rate=rate;}
  public String getIDstring(){throw new AssertionError("no display identifiers");}
  public int getType(){return TYPE_RASTER_SCREEN;}
  public GraphicsConfiguration[] getConfigurations(){throw new AssertionError();}
  public GraphicsConfiguration getDefaultConfiguration(){throw new AssertionError();}
  public DisplayMode getDisplayMode(){
   reads++;
   if(rate<0)throw new UnsupportedOperationException();
   return new DisplayMode(1920,1080,32,rate);
  }
 }
 private static void display(){
  var d=new FramePacing.Display();
  var a=new Monitor(100);var b=new Monitor(60);
  check(!d.poll(null,S)&&d.hz()==0,"no monitor");
  check(d.sample(a,S)&&d.hz()==100,"current monitor");
  a.rate=165;
  for(int i=1;i<20;i++)check(!d.sample(a,S+i*100*MS),"poll throttling");
  check(a.reads==1&&d.sample(a,3*S)&&d.hz()==165,"same screen mode change");
  check(d.sample(b,3*S+MS)&&d.hz()==60,"switch bypasses polling delay");
  check(d.sample(new Monitor(0),4*S)&&d.hz()==0,"unknown refresh");
  check(d.sample(a,4*S)&&d.sample(new Monitor(-1),4*S)&&d.hz()==0,"failing display");
  check(FramePacing.period(1)==0&&FramePacing.period(999)==0,"invalid driver readings");
 }
 private static void clocks(int hz){
  long dt=FramePacing.period(hz);
  for(var speed:DiscSpeed.values())for(var style:DiscMotionStyle.values()){
   var m=new DiscTransition();var reference=new DiscTransition();
   for(var v:new DiscTransition[]{m,reference}){
    v.setSpeed(speed);v.setStyle(style);v.displayHz(hz);v.enter();v.ready(S);
   }
   for(int i=1;i<500&&reference.entryAnimating();i++){
    long elapsed=Math.round(i*1e9/hz);
    long jitter=i==1?0:(i%2==0?dt/6:-dt/6);
    m.tickEntryFrame(S+elapsed+jitter,true,41*S+elapsed);
    // Classic and rolling transitions preserve the RC33 wall clock.
    reference.tick(S+elapsed+(style==DiscMotionStyle.JEWEL_CASE?0:jitter));
    check(reference.pose().equals(m.pose())&&reference.phase()==m.phase(),"jitter "+hz+" "+style+" "+i);
   }
   check(m.phase()==DiscTransition.Phase.OPEN,"exact open");
  }
  for(long stall:new long[]{166_083_000L,233_198_000L}){
   var c=new FramePacing.Cadence();
   c.displayHz(hz);
   for(int i=1;i<=8;i++)check(c.hostBudget(dt,34*MS)==34*MS,"normal frame");
   check(c.reference()==dt&&c.bridgeBudget(stall,34*MS)==dt,"recovery interval");
   check(c.hostBudget(stall,34*MS)==dt&&c.bridgeDelay()==34*MS,"fresh history after stall");
   c.displayHz(0);
   check(c.reference()==0,"unknown after display change");
  }
 }
 private static void rotation(int hz){
  for(var speed:DiscSpeed.values()){
   long period=speed.rotationPeriod;
   var r=new DiscRotation();
   r.sample("track",true,true,true,S,period);
   long media=0;
   int wraps=0;
   float previous=0;
   for(int n=1;n<=hz*61;n++){
    long t=Math.round(n*1e9/hz);
    while(media+16*MS<=t){media+=16*MS;r.sample("track",true,true,true,S+media,period);}
    float angle=r.drawAngle(S+t);
    check(r.drawAngle(S+t)==angle&&angle==r.angleAt(S+t),"read-only subframe");
    if(t>DiscRotation.STARTUP){
     double expected=(t-DiscRotation.STARTUP*.5)*360/period%360;
     double difference=Math.abs(expected-angle);
     check(Math.min(difference,360-difference)<.00002,"fractional angle "+hz);
     float turn=(angle-previous+360)%360;
     check(turn>0&&turn<1,"no repeated whole-degree grid "+turn);
    }
    if(angle<previous)wraps++;
    previous=angle;
   }
   check(wraps>=2,"wrap at all speeds");
   check(r.drawAngle(S+media+S)==r.angleAt(S+media+34*MS),"unavailable observer");
   r.parkOnHinge(previous,S+media+MS);
   check(r.drawAngle(900*S)==previous,"no projection while parked");
  }
 }
 private static void telemetry(){
  var t=new FrameTrace("OPEN","JEWEL_CASE","JEWEL",10,1,S,100);
  t.paint(S-MS);
  long now=S;
  for(long step:new long[]{0,10*MS,10*MS,10*MS,20*MS,10*MS,10*MS,166_083_000,100*MS}){
   now+=step;t.callback(now,now+80*S);t.paint(now);
  }
  t.bridge();
  String out=t.summary("DONE");
  for(String key:new String[]{"occurrence=1 ","draws=9 ","firstDrawUs=0 ","bridges=1 ",
      "drawPeakUs=166083 ","drawP50Us=10125 ","drawP95Us=20125 ","shortLate=1 ",
      "hostLong=2 drawLong=2","hostBins=0/5/0/1/0/0/2","drawBins=0/5/0/1/0/0/2"})
   check(out.contains(key),out);
  var a=new FrameTrace("SPIN","CLASSIC","NONE",0,2,S,0);
  check(!a.sampled()&&!a.expired(3*S-1)&&a.expired(3*S),"bounded sample");
  a.paint(S);a.paint(S+16*MS);
  check(a.summary("WINDOW").contains("hostHz=NA stampHz=NA drawHz=62.5"),"no invented host clock");
  a.display(144);a.callback(S,55*S);a.callback(S+10*MS,55*S);
  out=a.summary("WINDOW");
  check(out.contains("modeChanges=1")&&out.contains("invalidStamps=1")&&out.contains("shortLate=NA"),"no mixed mode classification");
 }
 public static void main(String[] args){
  display();telemetry();
  for(int hz:new int[]{60,100,120,144,165}){clocks(hz);rotation(hz);}
  System.out.println("PASS per-window mode changes, unknown mode, 45 timed entries, 15 continuous 61s rotation sequences and gap distributions");
 }
}
