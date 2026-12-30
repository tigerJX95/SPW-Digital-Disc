package io.github.tigerjx95.spwcdprobe;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;
public class TrackEntryGateTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  long t=1_000_000_000L;Object art=new Object();TrackEntryGate gate=new TrackEntryGate();DiscTransition motion=new DiscTransition();
  check(!gate.observe("A",t),"initial page binds without extra track replay");
  motion.enter();motion.ready(t);motion.tick(t+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);check(motion.pose().exposed()==1,"page entry settles");
  int entries=0;String song="A";
  // Ten rapid changes, every 80 ms. None may start until the final selection settles.
  for(int i=0;i<10;i++){
   song="song"+i;long now=t+2_000_000_000L+i*80_000_000L;
   check(gate.observe(song,now),"new request replaces pending song");motion.trackChanged();
   check(motion.pose().exposed()==0&&motion.pose().scale()==1&&motion.pose().centered()==0,"hide disc without moving/rescaling cover");
   check(!gate.ready(song,art,true,true,now),"no immediate eject");
   check(!gate.ready(song,art,true,true,now+79_000_000L),"rapid burst stays coalesced");
   check(!gate.ready("oldSong",art,true,true,now+500_000_000L),"stale readiness cannot consume latest request");
  }
  long last=t+2_000_000_000L+9*80_000_000L;
  check(!gate.ready(song,art,true,true,last+279_000_000L),"quiet boundary respected");
  if(gate.ready(song,art,true,true,last+280_000_000L)){entries++;motion.trackReady(last+280_000_000L);}
  check(entries==1,"one eject for ten rapid selections");
  check(!gate.ready(song,art,true,true,last+900_000_000L),"same pending request fires once");
  motion.tick(last+630_000_000L);check(Math.abs(motion.pose().exposed()-.5f)<.001&&motion.pose().centered()==0,"track entry eases with stationary cover");
  motion.tick(last+980_000_000L);check(motion.pose().exposed()==1,"last disc settles");
  // Separate, ready track changes all receive their own one-way eject.
  for(int i=0;i<3;i++){
   long now=last+2_000_000_000L+i*2_000_000_000L;song="isolated"+i;
   check(gate.observe(song,now),"spaced selection observed");motion.trackChanged();gate.ready(song,art,true,true,now);
   if(gate.ready(song,art,true,true,now+280_000_000L)){entries++;motion.trackReady(now+280_000_000L);}
   motion.tick(now+980_000_000L);check(motion.pose().exposed()==1,"each isolated track animates");
  }
  check(entries==4,"three spaced changes not swallowed");
  long now=last+10_000_000_000L;gate.observe("slow",now);motion.trackChanged();
  check(!gate.ready("slow",art,true,false,now+2_000_000_000L),"decode must finish");
  check(!gate.ready("slow",art,false,true,now+3_000_000_000L),"cover must finish");
  check(!gate.ready("slow",art,true,true,now+4_000_000_000L),"ready settle starts after decode");
  Object replacement=new Object();check(!gate.ready("slow",replacement,true,true,now+4_110_000_000L),"changing native source restarts readiness settle");
  check(!gate.ready("slow",replacement,true,true,now+4_229_000_000L),"new source still settling");
  check(gate.ready("slow",replacement,true,true,now+4_230_000_000L),"only stable ready source starts");
  motion.trackReady(now+4_230_000_000L);motion.tick(now+4_580_000_000L);AtomicInteger back=new AtomicInteger();motion.close(now+4_580_000_000L,back::incrementAndGet);
  float closing=motion.pose().exposed();motion.trackChanged();check(motion.closing()&&motion.pose().exposed()==closing,"track change cannot cancel pending return");
  motion.tick(now+6_000_000_000L);check(back.get()==1,"return completes once");
  gate.observe("cancel",now);gate.reset();check(!gate.ready("cancel",art,true,true,now+9_000_000_000L),"unload clears pending request");
  gate.reset();gate.observe("A",now);
  gate.request("B",now+1);gate.request("A",now+2);
  check(!gate.ready("A",art,true,true,now+2),"draw-time ABA starts settle");
  check(gate.ready("A",art,true,true,now+280_000_002L),"draw-time requests cannot strand TRACK_WAIT between timer ticks");
  pressedTracks();
  rollingBurst();
  cueSegmentChanges();
  cueMediaGap();
  System.out.println("PASS latest-only track entry, stable artwork, return protection and CUE segment/cross-disc transitions");
 }

 private static void rollingBurst(){
  long ms=1_000_000L,t=4_000*ms;
  var g=new TrackEntryGate();Object art=new Object(),replacement=new Object();
  for(int i=0;i<12;i++){
   t+=80*ms;g.request("r"+i,t);
   check(!g.ready("r"+i,art,true,true,t,true,true),"hold first tick");
   check(!g.ready("r"+i,art,true,true,t+79*ms,true,true),"coalesce intermediate records");
  }
  check(!g.ready("r11",art,true,true,t+175*ms,true,true),"176 ms final quiet time");
  check(!g.ready("r10",art,true,true,t+176*ms,true,true),"stale ready record");
  check(g.ready("r11",art,true,true,t+176*ms,true,true)&&g.timing(t+176*ms).contains("rollingBurst=true"),"ready rolling burst");
  check(!g.ready("r11",art,true,true,t+280*ms,true,true),"no repeat");
  t+=1000*ms;g.request("b",t-ms);g.request("c",t);
  check(!g.ready("c",art,true,true,t,true,true),"start readiness");
  check(!g.ready("c",replacement,true,true,t+165*ms,true,true),"changed artwork");
  check(!g.ready("c",replacement,true,true,t+228*ms,true,true),"hold unstable replacement");
  check(g.ready("c",replacement,true,true,t+229*ms,true,true),"64 ms stable replacement");
  t+=1000*ms;g.request("y",t-ms);g.request("z",t);
  check(!g.ready("z",art,true,true,t,false,true),"cold burst");
  check(!g.ready("z",art,true,true,t+279*ms,false,true),"cold guard retained");
  check(g.ready("z",art,true,true,t+280*ms,false,true),"cold burst original gate");
  System.out.println("PASS rolling burst: stable 64 ms, quiet 176 ms, cold 280 ms, replacement and last-track only");
 }

 private static void pressedTracks(){
  long ms=1_000_000L,t=1_000*ms;
  Object art=new Object(),next=new Object();
  var gate=new TrackEntryGate();
  gate.request("A",t);
  check(!gate.ready("A",art,true,true,t,true),"do not start on a single callback");
  check(!gate.ready("A",art,true,true,t+95*ms,true),"minimum quiet window");
  check(gate.ready("A",art,true,true,t+96*ms,true)&&gate.timing(t+96*ms).contains("fastPattern=true"),"warm isolated change");
  check(!gate.ready("A",art,true,true,t+97*ms,true),"once per warm change");
  t+=500*ms;gate.request("B",t);
  check(!gate.ready("B",art,false,true,t+1500*ms,true),"a retained placeholder cannot start");
  check(!gate.ready("B",art,true,false,t+1510*ms,true),"disc lookup still pending");
  check(!gate.ready("B",art,true,true,t+1520*ms,true),"first real source");
  check(!gate.ready("B",next,true,true,t+1551*ms,true),"replacement resets stable time");
  check(!gate.ready("B",next,true,true,t+1582*ms,true),"short stable boundary");
  check(gate.ready("B",next,true,true,t+1583*ms,true),"late current cover needs only its own settle time");
  t+=2000*ms;gate.request("C",t);
  gate.ready("C",next,true,true,t,false);
  check(!gate.ready("C",next,true,true,t+96*ms,false),"cold surface keeps conservative window");
  check(gate.ready("C",next,true,true,t+104*ms,true),"worker publication does not restart stable time");
  t+=500*ms;
  for(int n=0;n<10;n++){
   String song="track"+n;
   gate.request(song,t);
   check(!gate.ready(song,art,true,true,t,true)&&!gate.ready(song,art,true,true,t+79*ms,true),"rapid changes are coalesced");
   if(n<9)t+=80*ms;
  }
  check(!gate.ready("track9",art,true,true,t+279*ms,true),"burst keeps original debounce");
  check(gate.ready("track9",art,true,true,t+280*ms,true)&&gate.timing(t+280*ms).contains("burst=true"),"only the last track");
  gate.reset();
  check(!gate.ready("track9",art,true,true,t+400*ms,true),"nothing after reset");
 }

 private static void cueMediaGap()throws Exception{
  record Item(String path){}
  String path="Album/CD1/image.wav";
  var a=new Item(path);
  var b=new Item("Other/b.flac");
  var handoff=new CuePlaybackTrack.MediaHandoff<>(Item::path);
  long t=1_000_000_000L,hold=CuePlaybackTrack.MediaHandoff.HOLD_NS;
  check(handoff.observe(a,null,t)==a&&handoff.visible(null,t+1)==null,"ordinary playback gets no CUE hold");
  check(handoff.observe(a,cueState(path,0),t)==a,"matching CUE marker establishes the confirmed media");
  check(handoff.observe(a,null,t+4)==a&&handoff.observe(null,null,t+16_000_000L)==a
      &&handoff.visible(null,t+hold-1)==a,"one missing sample retains the actual physical CUE source");
  check(handoff.observe(null,null,t+hold)==null,"brief CUE handoff expires without extending a real stop");
  check(handoff.observe(a,cueState(path,750),t+hold)==a,"another confirmed cue frame refreshes the baseline");
  check(handoff.observe(b,cueState(path,750),t+hold+1)==b&&handoff.visible(null,t+hold+2)==null,
      "a new unrelated playback item wins even if the old cue marker is still present");
  handoff.observe(a,cueState(path,0),t+hold+3);
  handoff.reset();
  check(handoff.visible(null,t+hold+4)==null,"disposal drops the retained media");
 }

 private static void cueSegmentChanges()throws Exception{
  String discOne="专辑/第1碟.wav",discTwo="专辑/第2碟.wav";
  String first=cueState(discOne,0),second=cueState(discOne,750),third=cueState(discOne,1500);
  CuePlaybackTrack cue=new CuePlaybackTrack();
  TrackEntryGate gate=new TrackEntryGate();
  Object cover=new Object();
  long now=100_000L;
  check(!cue.changed(discOne,null)&&!gate.observe(discOne,now),"page entry with CUE discovery pending");
  check(!cue.changed(discOne,first),"first CUE advertisement only establishes playback identity");
  check(!cue.changed(discOne,first),"unchanged during pause, resume and seek within the first segment");
  for(String next:new String[]{second,third,second,third}){
   now+=2_000_000_000L;
   check(cue.changed(discOne,next),"natural advance, direct selection and previous/next change the segment");
   check(!gate.observe(discOne,now),"physical audio remains unchanged");
   gate.request(discOne,now);
   check(!gate.ready(discOne,cover,true,true,now),"use the existing selection settle period");
   check(gate.ready(discOne,cover,true,true,now+TrackEntryGate.QUIET_NS),"same cover/artwork can animate the CUE track");
   check(!gate.ready(discOne,cover,true,true,now+TrackEntryGate.QUIET_NS+1),"one eject per settled CUE segment");
   check(!cue.changed(discOne,next)&&!cue.changed(discOne,null)&&!cue.changed(discOne,next),
       "a repeated segment or temporary CUE refresh cannot replay the animation");
  }
  now+=2_000_000_000L;
  check(gate.observe(discTwo,now)&&!cue.changed(discTwo,third),"cross-disc uses the physical transition and ignores old CUE data");
  check(!cue.changed(discTwo,cueState(discTwo,0)),"new disc advertisement cannot trigger a duplicate eject");
  gate.ready(discTwo,cover,true,true,now);
  check(gate.ready(discTwo,cover,true,true,now+TrackEntryGate.QUIET_NS),"cross-disc eject is consumed once");
  check(!cue.changed(discTwo,"bad value")&&!cue.changed(discTwo,cueState(discTwo,-1)),
      "malformed CUE state has no effect");
  cue.reset();
  check(!cue.changed(discTwo,cueState(discTwo,750)),"reopening the page only binds the current segment");
  String artistOne=first+":"+encodeArtist("孙燕姿")+":"+encodeArtist("配乐作者");
  var segment=cue.segment(discOne,first,artistOne);
  check(segment.startFrame()==0&&"孙燕姿".equals(segment.artist())&&"配乐作者".equals(segment.albumArtist()),
      "segment provides the two independent artist credits");
  check(cue.segment(discOne,second,artistOne).artist()==null,"details from the preceding segment cannot follow a seek");
  String artistTwo=second+":"+encodeArtist("梁靜茹")+":";
  var sought=cue.segment(discOne,second,artistTwo);
  check("梁靜茹".equals(sought.artist())&&sought.albumArtist()==null,"late artist data updates the existing frame");
  check(cue.segment(discTwo,second,artistTwo)==null,"another physical file cannot use the CUE credits");
  check(cue.segment(discOne,first,first+":%:").artist()==null,"malformed artist data leaves the segment usable");
 }

 private static String encodeArtist(String text){
  return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
 }

 private static String cueState(String audio,long frame)throws Exception{
  var digest=MessageDigest.getInstance("SHA-256").digest(audio.getBytes(StandardCharsets.UTF_8));
  return HexFormat.of().formatHex(digest)+":"+frame+":66564bb7-4e6e-4d09-a89a-0834b3cd3f41";
 }
}
