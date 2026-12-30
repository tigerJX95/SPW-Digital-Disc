package io.github.tigerjx95.spwcdprobe;
public class DiscRotationTest {
 static void near(float actual,float expected,String why){if(Math.abs(actual-expected)>.001f)throw new AssertionError(why+": "+actual);}
 public static void main(String[] args){
  var r=new DiscRotation();long t=1_000_000_000L;
  near(r.sample("a",true,true,true,t),0,"initial angle");
  near(r.sample("a",true,true,true,t+5_000_000_000L),87.84f,"20 second clockwise revolution after soft start");
  near(r.sample("a",true,false,true,t+10_000_000_000L),177.84f,"pause at current angle");
  near(r.sample("a",true,false,true,t+70_000_000_000L),177.84f,"paused wall time excluded");
  near(r.sample("a",true,true,true,t+75_000_000_000L),177.84f,"resume no jump");
  near(r.sample("a",true,true,false,t+80_000_000_000L),265.68f,"freeze during hidden/retract/not-ready");
  near(r.sample("a",true,true,true,t+180_000_000_000L),265.68f,"hidden time excluded");
  near(r.sample("a",true,true,true,t+185_000_000_000L),353.52f,"independent resumed soft starts");
  near(r.sample("b",true,true,true,t+186_000_000_000L),0,"new track resets despite playing");
  near(r.sample("b",true,true,true,t+191_000_000_000L),87.84f,"new track advances");
  near(r.sample("b",false,true,true,t+192_000_000_000L),0,"disable restores upright");
  near(r.sample("b",true,true,true,t+200_000_000_000L),0,"re-enable starts upright");
  r.reset();near(r.sample(null,true,true,true,t),0,"no media");
  near(r.sample(null,true,true,true,t+5_000_000_000L),0,"no media never spins");
  near(r.sample("c",true,true,false,t+10_000_000_000L),0,"opening waits upright");
  near(r.sample("c",true,true,true,t+30_000_000_000L),0,"first ready frame upright");
  near(r.sample("c",true,true,true,t+35_000_000_000L),87.84f,"ready resumes");
  r.reset();
  long fast=DiscSpeed.FAST.rotationPeriod,slow=DiscSpeed.SLOW.rotationPeriod;
  r.sample("speed",true,true,true,t,fast);
  near(r.sample("speed",true,true,true,t+3_120_000_000L,slow),90,"speed change integrates old rate up to the change");
  near(r.sample("speed",true,true,true,t+10_620_000_000L,slow),180,"new rate continues from same angle");
  for(DiscSpeed speed:DiscSpeed.values()){
   long period=speed.rotationPeriod;
   r.reset();
   long now=3_000_000_000L;
   r.sample("new",true,true,true,now,period);
   r.parkOnHinge(64,now);
   now+=85_000_000_000L;
   near(r.sample("new",true,true,true,now,period),64,"parked lid excludes listening time");
   near(r.angleAt(now),64,"first visible angle");
   for(int i=0;i<35;i++){
    now+=16_000_000L;
    near(r.sample("new",true,true,true,now,period),64,"lid ignores playback timer");
    near(r.angleAt(now+8_000_000L),64,"no interpolated spin");
   }
   r.parkOnHinge(88,now);
   near(r.angleAt(now+=431_000_000L),64,"no timer debt from blocked render or reversal");
   r.leaveHinge(now);
   float v=64;
   for(int i=0;i<15;i++){
    now+=16_000_000L;
    float step=r.sample("new",true,true,true,now,period);
    if(!(step>v&&step-v<=(360f*16_000_000L/period)+.0001f))throw new AssertionError("bounded ramp");
    v=step;
   }
   near(v,64+360*.12f/(period/1e9f),"240ms smooth start once after open draw");
   near(r.sample("new",true,false,true,now,period),v,"pause holds pose");
   r.parkOnHinge(v,now);
   now+=50_000_000_000L;
   near(r.angleAt(now),v,"paused during opening");
   r.leaveHinge(now);
   near(r.angleAt(now+=1_000_000_000L),v,"opening while paused never starts rotation");
   near(r.sample("new",true,true,true,now,period),v,"resume");
   float eased=r.sample("new",true,true,true,now+=16_000_000L,period);
   if(!(eased>v&&eased-v<.01f))throw new AssertionError("soft resume");
   r.leaveHinge(now);
   near(r.angleAt(now),eased,"handoff to timer");
   near(r.angleAt(now+224_000_000L),v+360*.12f/(period/1e9f),"second release cannot restart ramp");
   r.parkOnHinge(eased,now);
   near(r.sample("reset",true,true,true,now,period),0,"album identity while closed");
   r.parkOnHinge(128,now);
   near(r.angleAt(now),0,"old angle not reused");
   near(r.sample("reset",false,true,true,now,period),0,"switch off in viewer");
   r.leaveHinge(now);
   near(r.angleAt(now+500_000_000L),0,"disabled during opening");
   r.reset();
  }
  System.out.println("PASS three speed ramps, hidden listening, pause, album changes and early handoff");
  System.out.println("PASS rotation clock: speed, pause/resume, hidden/readiness freeze, modulo, track reset, toggle reset, lifecycle reset and null media");
 }
}
