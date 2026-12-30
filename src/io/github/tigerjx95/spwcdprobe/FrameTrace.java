package io.github.tigerjx95.spwcdprobe;

/** One action or one bounded sample of steady rotation. The diagnostics
 * thread receives the detached object. Nothing in here can request a frame. */
final class FrameTrace {
 static final long LONG_NS=100_000_000L;
 private static final long BIN=250_000L;
 private static final class Intervals {
  final int[] bins=new int[(int)(LONG_NS/BIN)];
  long last,sum,max;
  int samples,intervals,stalls;
  void add(long at){
   if(samples++!=0){
    long gap=at-last;
    if(gap>0){
     sum+=gap;intervals++;max=Math.max(max,gap);
     if(gap>=LONG_NS)stalls++;
     else bins[(int)(gap/BIN)]++;
    }
   }
   last=at;
  }
  String hz(){return intervals==0?"NA":String.valueOf(Math.round(intervals*1e10/sum)/10.0);}
  int percentile(int percent){
   int rank=((intervals-stalls)*percent+99)/100;
   if(rank==0)return 0;
   for(int i=0;i<bins.length;i++)if((rank-=bins[i])<=0)return i;
   return 0;
  }
  long mid(int percent){
   return intervals==stalls?0:percentile(percent)*BIN+BIN/2;
  }
  // Only the distribution and short-gap counters are rounded. Rate and peak
  // use the exact deltas, including stalls and repeated unpaced draws.
  int above(long bound){
   int count=0;
   for(int i=0;i<bins.length;i++)if(i*BIN+BIN/2>=bound)count+=bins[i];
   return count;
  }
  String distribution(){
   int[] edges={8,12,20,33,50,100};
   int lower=0;
   var s=new StringBuilder();
   for(int upper:edges){
    int n=0;
    for(int i=lower;i<upper*4;i++)n+=bins[i];
    s.append(n).append('/');lower=upper*4;
   }
   return s.append(stalls).toString();
  }
 }
 final String action;
 private final String style,packaging;
 private final long id,origin;
 private final int ordinal,initialHz;
 private int hz,switches,bridges,invalid;
 private long first=-1,previousStamp;
 private final Intervals host=new Intervals(),draw=new Intervals();
 private long stampSum;
 private int stampCount;
 FrameTrace(String action,String style,String packaging,long id,int ordinal,long origin,int hz){
  this.action=action;this.style=style;this.packaging=packaging;this.id=id;
  this.ordinal=ordinal;this.origin=origin;this.hz=initialHz=hz;
 }
 void display(int value){if(hz!=value){switches++;hz=value;}}
 void callback(long now,long stamp){
  if(now<origin)return;
  host.add(now);
  if(previousStamp!=0){
   if(stamp>previousStamp){stampSum+=stamp-previousStamp;stampCount++;}
   else invalid++;
  }
  previousStamp=stamp;
 }
 // Count timer dispatches separately from published poses. Zero bridges
 // alone could also mean the frame clock was unavailable from the start.
 private int timerHeld,timerCalls;
 private String policy,loss="none";
 private String trial;
 private int blockPasses,fullPasses,coverPasses;
 private int projectionPasses,printPasses,trayPasses,discPasses;
 // The two submissions bracketing the longest draw interval are more
 // useful than totals alone. Resolve names after detaching this trace.
 // Only count operations actually submitted in a paint. Multiple visible
 // panels can contribute to the same bit, but cannot add extra frames.
 static final int PROJECTED=1, PRINTED=2, TRAY=4, DISC=8;
 static final int SUBTRACTED=16, BYPASSED=32, HIDDEN_DISC=64, BLOCK_DISC=128;
 private int trayClipPasses,trayBypassPasses,hiddenDiscPasses,blockDiscPasses;
 // Separate the tray difference rectangle from the circular CD outline.
 static final int CD_SQUARE=256, CD_CLIP=512, CD_BAKED=1024, CD_FALLBACK=2048, CD_OTHER=4096;
 static final int CD_FLAGS=CD_SQUARE|CD_CLIP|CD_BAKED|CD_FALLBACK|CD_OTHER;
 private int squareCdPasses,liveClipCdPasses,bakedCdPasses,cdFallbackPasses,cdOtherPasses;
 static String cdState(int flags){
  if(flags<=0)return "NONE";
  return switch(flags&CD_FLAGS){
   case CD_SQUARE->"SQUARE";case CD_CLIP->"LIVE_CLIP";case CD_BAKED->"BAKED";
   case CD_FALLBACK->"FALLBACK";case CD_OTHER->"OTHER";
   case 0->(flags&HIDDEN_DISC)!=0?"HIDDEN":"NONE";
   default->"MIXED";
  };
 }
 static String clipState(int flags){
  if(flags<=0)return "NONE";
  return (flags&SUBTRACTED)!=0?"CUT":(flags&BYPASSED)!=0?"BYPASS":"NONE";
 }
 private static final int FULL=-1, BLOCKS=-2, COVER=-3;
 private int submitted,previous,peakFrom,peakTo;
 // Count actual generated-CD calls in the full renderer independently
 // of the diagnostic material flags. Hidden and local discs make no call.
 private int cdHitPasses,cdDirectPasses;
 private String raster="NONE",lastRaster="NONE",peakRasterFrom="NONE",peakRasterTo="NONE";
 void cdRaster(boolean attempted,boolean hit){
  raster=!attempted?"NONE":hit?"HIT":"DIRECT";
 }
 private static String describe(int flags){
  return switch(flags){
   case FULL->"FULL";case BLOCKS->"BLOCKS";case COVER->"COVER";case 0->"NONE";
   default->"SOLID"+((flags&PRINTED)!=0?"_PRINT":"")
       +((flags&TRAY)!=0?"_TRAY":"")+((flags&DISC)!=0?"_DISC":"");
  };
 }
 void trial(String value){trial=value;}
 void casePass(boolean blocks,boolean handoff,int flags){
  if((flags&PROJECTED)!=0){
   submitted=flags;projectionPasses++;
   if((flags&PRINTED)!=0)printPasses++;
   if((flags&TRAY)!=0)trayPasses++;
   if((flags&DISC)!=0)discPasses++;
   if((flags&SUBTRACTED)!=0)trayClipPasses++;
   if((flags&BYPASSED)!=0)trayBypassPasses++;
   if((flags&HIDDEN_DISC)!=0)hiddenDiscPasses++;
   if((flags&BLOCK_DISC)!=0)blockDiscPasses++;
   if((flags&CD_SQUARE)!=0)squareCdPasses++;
   if((flags&CD_CLIP)!=0)liveClipCdPasses++;
   if((flags&CD_BAKED)!=0)bakedCdPasses++;
   if((flags&CD_FALLBACK)!=0)cdFallbackPasses++;
   if((flags&CD_OTHER)!=0)cdOtherPasses++;
  }else if(blocks){submitted=BLOCKS;blockPasses++;}
  else if(handoff){submitted=COVER;coverPasses++;}
  else{submitted=FULL;fullPasses++;}
 }
 void policy(String value){policy=value;}
 void clockLoss(String reason){loss=reason;}
 void timerHeld(){timerHeld++;}
 void timerCall(){timerCalls++;}
 void bridge(){bridges++;}
 void paint(long now){
  if(now<origin)return;
  if(first<0)first=now-origin;
  if(trial!=null){
   if(draw.samples>0&&now-draw.last>draw.max){
    peakFrom=previous;peakTo=submitted;peakRasterFrom=lastRaster;peakRasterTo=raster;
   }
   if("HIT".equals(raster))cdHitPasses++;
   if("DIRECT".equals(raster))cdDirectPasses++;
   lastRaster=raster;raster="NONE";
   previous=submitted;submitted=0;
  }
  draw.add(now);
 }
 boolean rotation(){return "SPIN".equals(action);}
 boolean expired(long now){return rotation()&&now-origin>=2*FramePacing.SECOND;}
 boolean sampled(){return host.samples!=0||draw.samples!=0;}
 private static String nominal(int hz){return hz>0?Integer.toString(hz):"NA";}
 String summary(String end){
  long ref=Math.max(FramePacing.period(hz),draw.mid(50));
  String stamps=stampCount==0?"NA":String.valueOf(Math.round(stampCount*1e10/stampSum)/10.0);
  return "FRAME_PACING action="+action+" motion="+style+" packaging="+packaging+" lidId="+id
      +" occurrence="+ordinal+" end="+end+" displayHz="+nominal(hz)+" initialHz="+nominal(initialHz)
      +" modeChanges="+switches+" hostHz="+host.hz()+" stampHz="+stamps+" drawHz="+draw.hz()
      +" callbacks="+host.samples+" draws="+draw.samples+" bridges="+bridges+" invalidStamps="+invalid
      +" firstDrawUs="+(first<0?-1:first/1000)+" hostPeakUs="+host.max/1000+" drawPeakUs="+draw.max/1000
      +" hostP50Us="+host.mid(50)/1000+" hostP95Us="+host.mid(95)/1000
      +" drawP50Us="+draw.mid(50)/1000+" drawP95Us="+draw.mid(95)/1000
      +" shortRefUs="+ref/1000+" shortLate="+(ref==0||switches!=0?"NA":draw.above(ref+ref/2))
      +" hostLong="+host.stalls+" drawLong="+draw.stalls
      +(policy==null?"":" clockPolicy="+policy+" timerHeld="+timerHeld+" timerCalls="+timerCalls+" clockLoss="+loss)
      +(trial==null?"":" trial="+trial+" fullPasses="+fullPasses+" blockPasses="+blockPasses+" coverPasses="+coverPasses
          +" projectionPasses="+projectionPasses+" printPasses="+printPasses+" trayPasses="+trayPasses+" discPasses="+discPasses
          +" peakFrom="+describe(peakFrom)+" peakTo="+describe(peakTo)
          +" trayClipPasses="+trayClipPasses+" trayBypassPasses="+trayBypassPasses
          +" hiddenDiscPasses="+hiddenDiscPasses+" blockDiscPasses="+blockDiscPasses
          +" peakClipFrom="+clipState(peakFrom)+" peakClipTo="+clipState(peakTo)
          +" cdHitPasses="+cdHitPasses+" cdDirectPasses="+cdDirectPasses
          +" peakRasterFrom="+peakRasterFrom+" peakRasterTo="+peakRasterTo
          +("J".equals(trial)||"K".equals(trial)||"L".equals(trial)
             ?" squareCdPasses="+squareCdPasses+" liveClipCdPasses="+liveClipCdPasses+" bakedCdPasses="+bakedCdPasses
              +" cdFallbackPasses="+cdFallbackPasses+" cdOtherPasses="+cdOtherPasses
              +" peakCdFrom="+cdState(peakFrom)+" peakCdTo="+cdState(peakTo):""))
      +" hostBins="+host.distribution()+" drawBins="+draw.distribution();
 }
}
