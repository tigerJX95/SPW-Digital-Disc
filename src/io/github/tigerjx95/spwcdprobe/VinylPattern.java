package io.github.tigerjx95.spwcdprobe;

import java.util.function.IntBinaryOperator;

/** A compact surface key. Neither cover pixels nor track names reach the raster worker. */
final class VinylPattern {
 enum Shape {
  MARBLE("流云大理石纹","流雲大理石紋","Marble","marble"),
  RAYS("羽化放射纹","羽化放射紋","Feathered","rays"),
  FIREWORKS("烟花纹","煙花紋","Fireworks","fireworks"),
  AMBER("琥珀纹","琥珀紋","Amber","amber"),
  CLOUD("云雾纹","雲霧紋","Cloud","cloud"),
  INK("泼墨纹","潑墨紋","Splatter","ink");
  final String title,traditional,english,resource;
  Shape(String title,String traditional,String english,String name){
   this.title=title;this.traditional=traditional;this.english=english;resource="/cd-material/vinyl-"+name;
  }
  String title(java.util.Locale locale){
   if("en".equals(locale.getLanguage()))return english;
   return DiscText.traditional(locale)?traditional:title;
  }
  static Shape decode(String saved){
   return switch(saved){
    case "SWIRL" -> FIREWORKS;
    case "SUNBURST" -> AMBER; // Retired fourth slot. Also accept original AMBER via valueOf.
    default -> valueOf(saved);
   };
  }
 }
 private static final Shape[] SHAPES=Shape.values();
 record Key(Shape shape,int pigment){
  // The first lookup after primary-page preparation compares two different
  // instances on the drawing thread. Avoid linking the record comparison there.
  @Override public boolean equals(Object other){
   return this==other||other instanceof Key k&&shape==k.shape&&pigment==k.pigment;
  }
  @Override public int hashCode(){return 31*shape.ordinal()+pigment;}
  @Override public String toString(){return shape.name();}
  boolean amberGold(){return shape==Shape.AMBER&&pigment==DiscSettings.VinylColor.AMBER.rgb();}
  boolean oceanCloud(){return shape==Shape.CLOUD&&pigment==DiscSettings.VinylColor.BLUE.rgb();}
  boolean lightRelief(){return amberGold()||oceanCloud();}
  int rim(){return oceanCloud()?0x825adbf4:amberGold()?0x55a34200:0x68000000|mix(pigment,0,.19f);}
  int label(){return 0xff000000|mix(pigment,0,.24f);}
 }
 static final float SOFT_RELIEF=.49f;
 static final float LIGHT_RELIEF=.075f;
 // The amber plate was lit from behind. At the original tint both the front
 // and back carry dye. Combine their transmittances once, with no extra draw.
 static int strength(boolean amberGold,int transparency){
  int t=Math.clamp(transparency,0,100);
  return amberGold?255-(t*t*255+5000)/10000:((100-t)*255+50)/100;
 }
 // Match the approved honey-gold proof. The lacquer keeps its deeper
 // seams and the brightest transmitted highlights. Density and alpha are
 // independent of this palette, including when the user changes dye.
 private static final int[] AMBER_LIGHT={
    0x641900,0x752200,0x892d00,0x943400,0xa03c00,0xad4500,0xb54c00,
    0xbc5200,0xc65c00,0xd06500,0xdb7100,0xe17a00,0xe88400,0xf39100,
    0xfc9f00,0xffaf04,0xffbc0c,0xffc71b,0xffd128,0xffdb36,0xffe147,
    0xffe959,0xfff16c,0xfff67e,0xfffa9a
 };
 // Shifting the hue of the jade reference rotates some gold shadows toward
 // olive. Preserve each pressing's light/dark structure with warm stops.
 private static final int[] GOLD_MAR={
   0xe66800,0xf87900,0xff8800,0xff9600,0xffa609,0xffb32a,0xffc454,
   0xffce7b,0xffdaaa,0xffe1bf,0xffe8d0,0xfff2df,0xfff9ef
 };
 private static final int[] GOLD_RAY={
   0x962e00,0xb14600,0xc95600,0xe16a00,0xf48200,0xff9802,0xffac1d,
   0xffbd47,0xffcd75,0xffda9e,0xffe5be,0xfff0da,0xfffaf0
 };
 private static final int[] GOLD_FIR={
   0x782100,0x962e00,0xb94500,0xd45900,0xf27400,0xff8700,0xff9600,
   0xffa40d,0xffb936,0xffcc6c,0xffe0ad,0xffefd5,0xfffaf1
 };
 private static final int[] GOLD_INK={
   0x661800,0x912c00,0xb64500,0xdc5c00,0xf57100,0xff8500,0xff9707,
   0xffaf30,0xffc562,0xffd592,0xffe2b9,0xffefd4,0xfffaf2
 };
 private static final int[] GOLD_CLOUD={
   0xda6200,0xec7100,0xf78000,0xff9000,0xff9e09,0xffad21,0xffbc40,
   0xffcd69,0xffdf9f,0xffecbf,0xfff2d6,0xfff8e9,0xfffdf8
 };
 // Ocean blue calibrated against the cloud artwork on a dark backing.
 // Recreate cyan folds and white filaments with the normal 18% transmission.
 private static final int[] OCEAN_LIGHT={
    0x007ec1,0x008dd0,0x009fde,0x00b1ed,0x00c2fb,0x00cffe,0x0bd4ff,
    0x1ad5ff,0x27d6ff,0x32daff,0x3eddff,0x4be1ff,0x57e4ff,0x64e8ff,
    0x6eeaff,0x79edff,0x84efff,0x8ff2ff,0x9bf4ff,0xa6f6ff,0xb1f9ff,
    0xbbfbff,0xc6fdff,0xd1feff,0xe1ffff
 };
 private static int[] artworkPalette(int[] ramp,int edge){
  int[] tones=new int[256];
  for(int i=1;i<16;i++)tones[i]=(i*16)<<24|edge;
  for(int i=16;i<256;i++){
   float t=(i-16)*(ramp.length-1)/239f;
   int j=Math.min((int)t,ramp.length-2);
   tones[i]=0xff000000|mix(ramp[j],ramp[j+1],t-j);
  }
  return tones;
 }
 // Calibrated samples from the approved Jade material study, deep to light.
 // Only the small dye ramp changes on a recolor. The density map is immutable.
 private static final int[] JADE_MAR={
   0x056e49,0x138251,0x199561,0x27a871,0x37b37b,0x4ec28c,0x6dd3a0,0x93e6b4,0xb6f0cb,0xd6f6de,0xe5fae7,0xf0fbef,0xf9fff6
 };
 private static final int[] JADE_RAY={
   0x064934,0x0d6142,0x0d7852,0x118e5e,0x1c9d67,0x2daf73,0x4ec18a,0x73d49f,0x93e4b3,0xadecc5,0xc6f3d6,0xdff8e8,0xf5fcf8
 };
 private static final int[] JADE_FIR={
   0x031815,0x012c21,0x003b2a,0x005437,0x017a4a,0x05995c,0x1cb66c,0x29c574,0x4cd687,0x84e8a8,0xc2f6c9,0xe6fadf,0xfafef1
 };
 private static final int[] JADE_INK={
   0x00130e,0x012a1b,0x034b34,0x076744,0x0a8753,0x139e64,0x30b97d,0x5dd39d,0x96e5bb,0xb8efd1,0xcdf6dd,0xe6f8e9,0xf7fcf3
 };
 static boolean polished(Shape s){
  return s==Shape.MARBLE||s==Shape.RAYS||s==Shape.FIREWORKS||s==Shape.INK;
 }
 static final String CLASSIC_SURFACE="/cd-material/record-surface";
 // Plain color picker, general amber/cloud, calibrated gold/blue and
 // polished stock each have their own baked response to the same light.
 static final String SOFT_SURFACE="/cd-material/record-soft";
 static final String BACKLIT_SURFACE="/cd-material/record-backlit";
 static final String POLISHED_SURFACE="/cd-material/record-polished";
 static final int POLISHED_NEUTRAL=96; // signed brightness deltas range from -96 to +159
 static String surface(boolean polished,boolean backlit){
  return polished?POLISHED_SURFACE:backlit?BACKLIT_SURFACE:SOFT_SURFACE;
 }
 static boolean softRelief(Shape shape){return shape==Shape.AMBER||shape==Shape.CLOUD;}
 private static float[] hsb(int rgb,float[] work){
  return java.awt.Color.RGBtoHSB(rgb>>16&255,rgb>>8&255,rgb&255,work);
 }
 private static int[] tintRamp(int[] ramp,int pigment){
  int jade=DiscSettings.VinylColor.GREEN.rgb();
  if(pigment==jade)return ramp;
  float[] ref=hsb(jade,null),dye=hsb(pigment,null),tone=new float[3];
  int[] tinted=new int[ramp.length];
  // Preserve the small hue shifts between thick and thin deposits. Scale
  // chroma around the reference dye, including an exactly neutral gray axis.
  float saturation=dye[1]/ref[1],offset=dye[0]-ref[0];
  for(int i=0;i<tinted.length;i++){
   hsb(ramp[i],tone);
   float s=saturation<=1f?tone[1]*saturation:
       tone[1]+(1f-tone[1])*tone[1]*(saturation-1f);
   float value=tone[2];
   float weight=4f*value*(1f-value);
   value=Math.clamp(value+weight*(dye[2]-ref[2])*.37f,0f,1f);
   tinted[i]=rgb(tone[0]+offset,s,value);
  }
  return tinted;
 }
 // A separate sample for the vinyl underneath the paper keeps the partially
 // covered pixels along the spindle hole exactly as they were before.
 static final int UNDER_LABEL=256;
 private static int[] polishedPalette(Key key,int[] original){
  var shape=key.shape();
  int[] ramp=key.pigment()==DiscSettings.VinylColor.AMBER.rgb()
      ?switch(shape){
       case MARBLE->GOLD_MAR;case RAYS->GOLD_RAY;
       case FIREWORKS->GOLD_FIR;case INK->GOLD_INK;
       default->throw new IllegalArgumentException("No polished finish for "+shape);
      }
      :tintRamp(shape==Shape.MARBLE?JADE_MAR:shape==Shape.RAYS?JADE_RAY:
      shape==Shape.FIREWORKS?JADE_FIR:JADE_INK,key.pigment());
  int[] colors=java.util.Arrays.copyOf(original,UNDER_LABEL+1);
  colors[UNDER_LABEL]=original[104]; // 16 + round(.37 * 239), as in BuildVinylPattern
  for(int i=16;i<256;i++){
   double t=(i-16)*12./239;
   int j=Math.min(11,(int)t);
   colors[i]=0xff000000|mix(ramp[j],ramp[j+1],(float)(t-j));
  }
  return colors;
 }
 // Let some background light through the dye without attenuating the
 // independently drawn grooves, highlights, paper label or spindle.
 private static final float PATTERN_OPACITY=.89f;
 private VinylPattern(){}

 static Key select(int albumHash,int salt,int dominant,int fallback,Shape fixed){
  int pigment=(dominant==0?fallback:dominant)&0xffffff;
  return new Key(selectShape(albumHash,salt,fixed),pigment);
 }
 static Shape selectShape(int albumHash,int salt,Shape fixed){
  if(fixed!=null)return fixed;
  // Stable for the album, independent of the currently playing track and rotation.
  int h=(albumHash^salt)*0x9e3779b9;
  h=(h^(h>>>16))*0x85ebca6b;
  return SHAPES[Math.floorMod(h^(h>>>13),SHAPES.length)];
 }

 static final int MIN_PIGMENT_PEAK=174;
 /** Choose the largest chromatic area. Every eligible sample gets one vote,
  * including pastels. Sparse covers get a second, finer pass instead of
  * rejecting a small colored subject against a neutral background. */
 static int dominant(int width,int height,IntBinaryOperator pixels){
  return Math.max(0,inspect(width,height,pixels));
 }
 // Negative: no usable image. Zero: visible image with no coherent chromatic print.
 static int inspect(int width,int height,IntBinaryOperator pixels){
  if(width<1||height<1)return -2;
  return sample(width,height,pixels,16);
 }
 private static int sample(int width,int height,IntBinaryOperator pixels,int grid){
  final int bins=36,cols=Math.min(grid,width),rows=Math.min(grid,height);
  int[] votes=new int[bins],red=new int[bins],green=new int[bins],blue=new int[bins];
  byte[] cells=new byte[cols*rows]; // 0 = neutral, 1..36 = hue
  // Keep the small set of saturated samples from the same pixel reads.
  // The winning hue always comes from the full area vote, even on dark art.
  int[] accents=new int[cells.length];
  // Store borderline pastels on the fine pass only. They cannot outvote
  // the regular candidates on a tinted white or grey background.
  int[] pale=null;
  int count=0,dark=0,visible=0;
  for(int j=0;j<rows;j++)for(int i=0;i<cols;i++){
   int x=(int)((2L*i+1)*width/(cols*2)),y=(int)((2L*j+1)*height/(rows*2));
   int argb=pixels.applyAsInt(x,y);
   int r=argb>>16&255,g=argb>>8&255,b=argb&255;
   int v=Math.max(r,Math.max(g,b)),d=v-Math.min(r,Math.min(g,b));
   if((argb>>>24)<144)continue;
   visible++;
   if(v<64)dark++;
   if(v<40||d<18||d*7<v){
    if((grid==32||width<=grid&&height<=grid)&&v>=144&&d>=16&&d*12>=v){
     if(pale==null)pale=new int[cells.length];
     pale[j*cols+i]=argb;
    }
    continue;
   }
   count++;
   int k=hueBin(r,g,b,v,d,bins);
   cells[j*cols+i]=(byte)(k+1);
   if(d>=56&&d*3>=v*2)accents[j*cols+i]=argb;
   votes[k]++;red[k]+=r;green[k]+=g;blue[k]+=b;
  }
  if(grid==16&&count*8<=cells.length&&(width>grid||height>grid))
   return sample(width,height,pixels,32);
  if(visible==0)return -2;
  if(count==0)return pastel(pale,cols);
  // Equal-weight 30 degree windows merge nearby shades, including across red.
  int best=0,total=0;
  for(int i=0;i<bins;i++){
   int score=neighbors(votes,i);
   if(score>total||score==total&&votes[i]>votes[best]){best=i;total=score;}
  }
  // Don't tint a monochrome sleeve from a few isolated compression artifacts.
  if(cells.length>=64&&total*24<cells.length&&(total<4||!adjacent(cells,cols,best,bins))){
   // Isolated noise of one hue must not hide a small contiguous print of another.
   total=0;
   for(int i=0;i<bins;i++){
    int n=neighbors(votes,i);
    if(n>=4&&(n>total||n==total&&votes[i]>votes[best])&&adjacent(cells,cols,i,bins)){total=n;best=i;}
   }
   if(total==0)return pastel(pale,cols);
  }
  int r=neighbors(red,best)/total,g=neighbors(green,best)/total,b=neighbors(blue,best)/total;
  // On a mostly dark neutral cover, a title can share its hue with
  // pale skin or brown shadows. Keep a coherent, substantial color within
  // that winning family instead of diluting its dye with the whole family.
  if(dark*2>=visible&&count*3<=visible&&total>=4){
   int n=0,sr=0,sg=0,sb=0;
   boolean joined=false;
   for(int i=0;i<cells.length;i++){
    int c=accents[i];
    if(c==0||!matches(cells[i],best,bins))continue;
    n++;sr+=c>>16&255;sg+=c>>8&255;sb+=c&255;
    if(i>=cols&&accents[i-cols]!=0&&matches(cells[i-cols],best,bins)
        ||i%cols!=0&&accents[i-1]!=0&&matches(cells[i-1],best,bins))joined=true;
   }
   if(joined&&n>=4&&n*6>=total){r=sr/n;g=sg/n;b=sb/n;}
  }
  // Lift dark pigments without changing their hue. Keep light pastels chromatic.
  float lift=Math.max(1f,(float)MIN_PIGMENT_PEAK/Math.max(r,Math.max(g,b)));
  return Math.round(r*lift)<<16|Math.round(g*lift)<<8|Math.round(b*lift);
 }
 // A faint but coherent print can be the only color on a white sleeve.
 // Require a 2x2 patch, then use the largest supported hue family. No
 // second bitmap, pixel read, fixed palette or per-frame statistics.
 private static int pastel(int[] raw,int cols){
  if(raw==null||cols<2||raw.length<2*cols)return 0;
  final int bins=36;
  byte[] cells=new byte[raw.length];
  int[] votes=new int[bins];
  for(int i=0;i<raw.length;i++)if(raw[i]!=0){
   int value=raw[i],r=value>>16&255,g=value>>8&255,b=value&255;
   int v=Math.max(r,Math.max(g,b)),d=v-Math.min(r,Math.min(g,b));
   int k=hueBin(r,g,b,v,d,bins);
   cells[i]=(byte)(k+1);votes[k]++;
  }
  int best=-1,total=0;
  for(int i=cols+1;i<cells.length;i++){
   if(i%cols==0||cells[i]==0)continue;
   int k=cells[i]-1;
   if(!matches(cells[i-1],k,bins)||!matches(cells[i-cols],k,bins)||!matches(cells[i-cols-1],k,bins))continue;
   int weight=neighbors(votes,k);
   if(weight>total||weight==total&&votes[k]>votes[best]){best=k;total=weight;}
  }
  if(total==0)return 0;
  int r=0,g=0,b=0;
  for(int i=0;i<raw.length;i++)if(matches(cells[i],best,bins)){
   r+=raw[i]>>16&255;g+=raw[i]>>8&255;b+=raw[i]&255;
  }
  return (r/total)<<16|(g/total)<<8|b/total;
 }
 private static int hueBin(int r,int g,int b,int v,int d,int bins){
  float hue=v==r?6f*(g-b)/d:v==g?12+6f*(b-r)/d:24+6f*(r-g)/d;
  return (Math.round(hue)+bins)%bins;
 }
 private static boolean adjacent(byte[] cells,int cols,int best,int bins){
  for(int i=0;i<cells.length;i++){
   if(!matches(cells[i],best,bins))continue;
   if(i>=cols&&matches(cells[i-cols],best,bins))return true;
   if(i%cols!=0&&matches(cells[i-1],best,bins))return true;
  }
  return false;
 }
 private static boolean matches(int cell,int best,int bins){
  int delta=Math.abs(cell-1-best);
  return cell!=0&&(delta<=1||delta==bins-1);
 }
 private static int neighbors(int[] values,int i){
  return values[(i+values.length-1)%values.length]+values[i]+values[(i+1)%values.length];
 }
 private static int mix(int a,int b,float weight){
  int result=0;
  for(int shift=0;shift<=16;shift+=8){
   int l=(a>>shift)&255,r=(b>>shift)&255;
   result|=Math.round(l+(r-l)*weight)<<shift;
  }
  return result;
 }
 // The offline maps contain one unsigned byte per texel. 0 is clear, 1..15
 // encode fractional edge coverage, 16..255 range from deep pigment to milk.
 static int[] palette(Key key){
  if(key.amberGold())return artworkPalette(AMBER_LIGHT,0xa43b00);
  if(key.shape()==Shape.CLOUD&&key.pigment()==DiscSettings.VinylColor.AMBER.rgb())return artworkPalette(GOLD_CLOUD,0xf79300);
  if(key.oceanCloud())return artworkPalette(OCEAN_LIGHT,0x53dcfd);
  int[] lut=new int[256];
  int tint=key.pigment();
  float[] hsb=java.awt.Color.RGBtoHSB(tint>>16&255,tint>>8&255,tint&255,null);
  // The masks contain only density. Build a color ramp once on the worker,
  // never a full-size texture per accent or per frame.
  boolean marble=key.shape()==Shape.MARBLE;
  boolean amber=key.shape()==Shape.AMBER;
  boolean sparks=key.shape()==Shape.FIREWORKS;
  boolean ink=key.shape()==Shape.INK;
  boolean burst=key.shape()==Shape.RAYS;
  boolean cloud=key.shape()==Shape.CLOUD;
  float hue=hsb[0],sat=hsb[1],light=Math.min(1f,hsb[2]*1.07f);
  // Increase depth in translucent dyes, especially the pastel presets.
  // The amber preset separates into warm yellow PVC and vermilion streaks.
  float warm=Math.max(0f,1f-Math.abs(hue-.106f)*10);
  float rose=Math.max(0,1-Math.abs(hue-.925f)*12);
  float deepHue=hue-(burst?.058f:.025f)*warm-.012f*rose;
  float vivid=Math.min(1f,sat+(1-sat)*(burst?.54f+.18f*rose:.39f));
  int deep=rgb(deepHue,vivid,light*(burst?.85f:.77f));
  int mid=rgb(deepHue+.012f*warm,vivid*.98f,light*(burst?.96f:.91f));
  int base=rgb(hue-.016f*warm,Math.min(1f,sat+(1-sat)*(burst?.29f:.13f)),light);
  int rich=rgb(hue+.029f*warm,Math.min(.94f,sat+.14f),Math.min(1,light*1.11f));
  int milk=mix(0xfffefa,tint,cloud?.023f:burst?.095f:.045f);
  // Wide marble folds blend a single saturated dye into translucent cream.
  // Preserve a warm orange core on amber vinyl without warming cool colors.
  int marbleCore=marble?rgb(hue-.50f*warm*(hue-.068f),
      sat+(1-sat)*(.43f+.41f*warm),Math.min(1f,light*1.045f)):0;
  // A continuous cloud ramp preserves contrast in the outer half.
  // Keep the cover hue visible even on lightly saturated sleeves.
  int cloudCore=cloud?rgb(hue-.52f*warm*(hue-.066f),
      sat+(1-sat)*(.40f+.36f*warm),Math.min(1f,light*1.046f)):0;

  int clear=mix(base,milk,.57f);
  // A continuous ramp for each new pressing. Limit the hue spread on
  // muted artwork. Keep a dark pool even with a bright green stock.
  float chroma=Math.min(1,sat*1.55f);
  float stock=Math.max(.62f,light);
  float saturation=sat+(1-sat)*(.21f+.43f*chroma);
  float emerald=Math.max(0,1-Math.abs(hue-.412f)*6f);
  float low=hue-.066f*warm+.018f*emerald;
  int pool=rgb(low,saturation,stock*(ink?.095f:.15f));
  int dye=rgb(low,Math.min(1,saturation+.08f),stock*(ink?.66f:.72f));
  int bright=rgb(hue-.030f*warm,saturation*.94f,Math.min(1,stock*1.09f));
  int spark=rgb(hue+(.045f*warm-.067f*emerald)*chroma,saturation*.66f,Math.min(1,stock*1.21f));
  // The transparent resin has a dark wine-coloured fold, a body of
  // burnt orange, and narrow golden seams. Rotate those tones with the
  // selected pigment. Near-grey picks retain the neutral ramp below.
  int vein=0,resin=0,honey=0,glow=0;
  if(amber){
   float heat=chroma*Math.max(0f,1f-Math.abs(hue-.107f)*9f);
   float density=sat+(1-sat)*(.36f+.57f*heat);
   vein=rgb(hue-.124f*heat+.019f*emerald,density*.88f,stock*.36f);
   resin=rgb(hue-.074f*heat+.012f*emerald,density*.992f,stock*.84f);
   honey=rgb(hue-.042f*heat,density*.91f,Math.min(1,stock*1.16f));
   glow=rgb(hue+.031f*heat-.035f*emerald,density*.79f,Math.min(1,stock*1.35f));
  }
  int glass=mix(0xfffefa,tint,.075f);
  int frosted=mix(0xfffefa,tint,.075f);
  for(int i=1;i<lut.length;i++){
   float t=i<16?.50f:(i-16)/239f;
   int rgb;
   if(marble){
    rgb=mix(marbleCore,milk,t);
   }else if(cloud){
    rgb=mix(cloudCore,milk,t*(.87f+.13f*t));
   }else if(ink){
    rgb=t<.255f?mix(pool,dye,t/.255f):t<.46f?mix(dye,bright,(t-.255f)/.205f)
        :mix(bright,glass,Math.min(1,(t-.46f)/.415f));
   }else if(amber){
    rgb=t<.26f?mix(vein,resin,t/.26f):t<.56f?mix(resin,honey,(t-.26f)/.30f)
        :t<.94f?mix(honey,glow,(t-.56f)/.38f):mix(glow,milk,(t-.94f)*4.1f);
   }else if(sparks){
    rgb=t<.31f?mix(pool,dye,t/.31f):t<.575f?mix(dye,bright,(t-.31f)/.265f)
        :t<.70f?mix(bright,spark,(t-.575f)/.125f):t<.811f?mix(spark,frosted,(t-.70f)/.111f)
        :mix(frosted,milk,(t-.811f)/.189f);
   }else{
    rgb=t<.20f?mix(deep,mid,t/.2f):t<.39f?mix(mid,base,(t-.2f)/.19f)
        :t<.69f?mix(base,clear,(t-.39f)/.30f):mix(clear,milk,(t-.69f)/.31f);
   }
   int alpha=i<16?i*15:(marble||cloud)?Math.round(246+6*t):(ink||amber||sparks)?Math.round(247-20*t):Math.round(229+13*t);
   // Manual neutral picks must not acquire the HSB red axis on the way to white.
   if(sat<.12f){
    int gray=((rgb>>16&255)*54+(rgb>>8&255)*183+(rgb&255)*19)>>8;
    rgb=mix(gray*0x010101,rgb,sat/.12f);
   }
   // Pigment deposits occupy the low end of the mask. Taper the
   // extra depth to zero before the pale ground. Neither the coverage
   // ramp at the outer edge nor the separate grooves change opacity.
   if(i>=16&&i<160){
    float depth=(burst||amber)?.12f:.10f;
    rgb=mix(rgb,0,depth*((160-i)/144f));
   }
   lut[i]=Math.round(alpha*PATTERN_OPACITY)<<24|rgb;
  }
  return polished(key.shape())?polishedPalette(key,lut):lut;
 }
 static int[] reflections(boolean polished){
  if(!polished)return reflections();
  int[] lut=new int[256];
  for(int i=0;i<256;i++){
   int n=i-POLISHED_NEUTRAL;
   lut[i]=Math.abs(n)<<24|(n>0?0xf9fff9:0x051814);
  }
  return lut;
 }
 // Neutral density in the shared surface map means no reflected light.
 // Each side of neutral uses its own alpha curve. A groove stays visible on
 // saturated and milky pigments because it never passes through the dye ramp.
 static int[] reflections(){
  int[] lut=new int[256];
  for(int i=0;i<256;i++){
   int n=i-128;
   lut[i]=n>0?n<<24|0xfffefa:n<0?(-n)<<24|0x120e19:0;
  }
  return lut;
 }
 private static int rgb(float h,float s,float b){
  return java.awt.Color.HSBtoRGB(h,s,b)&0xffffff;
 }
}
