import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * java scripts/BuildPaperTray.java   (JDK 25, from the project root)
 * All measurements are fractions of the appropriate panel, not screen pixels.
 * The box is wrapped board with a glued-in paper block and a die-cut insert.
 * Bake the diffuse response, corner turn-ins and short-range occlusion once.
 * Display lighting, projection, cover art, type, disc and controls stay live.
 */
class BuildPaperTray {
 private static final int SIZE=1024, BORDER=52, FACE=768, SLICE=96;
 private static final double CX=.535, CY=.502;
 // Both dark panels start on the same line, independent of the backing shadow.
 private static final double INSET=.033;
 private static double unit(double v){return Math.clamp(v,0,1);}
 private static double ramp(double v){double t=unit(v);return t*t*(3-2*t);}
 private static double hill(double d,double width){return ramp(1-Math.abs(d)/width);}
 private static double fall(double d,double reach){return StrictMath.exp(-Math.max(0,d)/reach);}
 private static int shade(int rgb,double v){
  int c=0;
  for(int i=0;i<24;i+=8)c|=Math.clamp((int)Math.round(((rgb>>i)&255)+v),0,255)<<i;
  return c;
 }
 private static int mix(int a,int b,double t){
  t=unit(t);
  int c=0;
  for(int i=0;i<24;i+=8)c|=(int)Math.round(((a>>i)&255)*(1-t)+((b>>i)&255)*t)<<i;
  return c;
 }
 private static double noise(int x,int y){
  int n=x*0x9e3779b9+y*0x1f1f123b;
  n=(n^(n>>>16))*0x85ebca6b;
  return ((n^(n>>>13))&1023)/511.5-1;
 }
 private static double fibre(int i,int j){
  // Two paper directions and occasional short fibres, with no per-frame random seed.
  double fleck=noise(i/5,(j+i/4));
  return noise(i,j)*2.9+noise(i/2,j/2)*2.35+noise(i/3,j)*1.65+noise(i,j/6)*1.45
      +noise(i/7,j/4)*1.25+noise(i/11,j/12)*.7+Math.min(0,fleck+.96)*125;
 }
 // Signed distance to a rounded rectangular sheet. Negative inside.
 private static double rect(double x,double y,double l,double t,double r,double b,double radius){
  double u=Math.max(l-x,x-r)+radius,v=Math.max(t-y,y-b)+radius;
  return Math.min(0,Math.max(u,v))+Math.hypot(Math.max(0,u),Math.max(0,v))-radius;
 }
 private static double lip(double d,double light){
  return -44*hill(d,.0019)+light*39*hill(d-.0023,.0028)-7*hill(d-.0052,.0028);
 }
 private static double fold(double u){
  // A broad rounded shoulder, the compressed cloth joint, and a rolled return.
  return -63*fall(u,.010)-40*hill(u-.007,.012)-18*hill(u-.006,.004)
      +20*hill(u-.018,.008)-10*hill(u-.027,.009);
 }
 private static int endpaper(double x,double y,boolean left,double grain){
  double hinge=left?1-x:x,free=1-hinge,edge=Math.min(y,1-y);
  double v=11-6*x-13*y+grain+fold(hinge)+(left?-17:7)*hill(hinge-.013,.015)+lip(free,left?.85:-.94)+lip(edge,y<.5?1:-1);
  // Mitred corner under the pasted-down endpaper.
  double limit=1-ramp((Math.max(free,edge)-.010)/.012);
  v+=limit*(-34*hill(free-edge,.0014)+18*hill(free-edge-.0014,.0018));
  double turn=Math.min(free,edge);
  v+=(-22*hill(turn-.014,.0017)+19*hill(turn-.016,.0019))*ramp((hinge-.014)/.014);
  v-=8*ramp((turn-.014)/.002);
  return shade(0xe7deca,v);
 }
 private static int lining(int i,int j){
  double x=(i+.5)/SIZE,y=(j+.5)/SIZE;
  double grain=fibre(i,j);
  int p=endpaper(x,y,true,grain);
  // The glued edge is at the right. The loose fore-edge is slightly proud.
  double block=rect(x,y,.028,.032,.971,.978,.005);
  double shadow=rect(x,y,.032,.038,.974,.981,.009);
  double ambient=fall(block,.0043),cast=fall(shadow,.008);
  p=mix(p,0x271a13,.42*ambient+.36*cast);
  double seam=rect(x,y,.032,INSET,.967,1-INSET,.0045);
  // Compressed leaves are only visible outside the printed sheet.
  double u=seam+.00022*noise(i/9,j/6);
  double bands=14*hill(u-.002,.0011)-31*hill(u-.0032,.001)
              +16*hill(u-.0046,.0011)-43*hill(u-.0057,.0009)+14*hill(u-.0066,.0011);
  int pages=shade(0xe3d8bd,grain*.6+bands-64*hill(block,.0015)-35*y-14*x-16*hill(u-.0085,.0011));
  p=mix(p,pages,ramp(.5-block/.001));
  int ink=shade(0x34404a,grain*.45+28*(1-y)-22*y);
  return mix(p,ink,ramp(.5-(seam-.0013)/.0012));
 }

 private static int tray(int i,int j){
  double x=(i+.5)/SIZE,y=(j+.5)/SIZE;
  double dx=x-CX,dy=y-CY,r=Math.hypot(dx,dy);
  double grain=fibre(i,j),light=13-9*x-16*y;
  int paper=endpaper(x,y,false,grain);
  // The mount stands above its backing. Top and left catch the key light.
  double rim=-rect(x,y,.073,INSET,.987,1-INSET,.006);
  double offset=rect(x,y,.077,INSET+.007,.991,1-INSET+.007,.008);
  paper=mix(paper,0x21170f,.46*fall(-rim,.005)+.33*fall(offset,.007));
  if(rim<-.0007)return paper;
  double up=Math.min(x-.073,y-INSET),down=Math.min(.987-x,1-INSET-y);
  double key=2*ramp(.5+(down-up)/.009)-1;
  double outer=(26*key-22)*hill(rim,.006)+30*key*hill(rim-.003,.0035)
      -16*hill(rim-.0063,.002)+6*hill(rim-.009,.003);
  // A narrow break in the curved wall leads into each finger recess.
  double sy=Math.abs(y-.5)-(.5-INSET-.0555),dist=Math.hypot(dx,sy);
  double notch=dist-.0555,well=r-.451;
  double d=Math.min(well,notch);
  double normal=(.53*dx+.85*dy)/Math.max(.01,r);
  double turn=ramp(.5+(well-notch)/.014);
  double n=normal*(1-turn)+turn*(.53*dx+.85*sy*Math.signum(dy))/Math.max(.01,dist);
  double tooth=grain*.74+noise(i/2,j/3)*1.8;
  double field=light+tooth+outer-8*fall(rim,.016)+5*hill(r-.51,.065)+4*key*hill(rim,.012);
  int mat=shade(0x273344,field-2*x);
  // Light catches the upturned lip on the far side of the seat.
  double shoulder=(27*n+8)*hill(d-.005,.005)-14*hill(d-.001,.0025);
  mat=shade(mat,shoulder*ramp((rim-.004)/.006));
  double rule=hill(well-.008,.00155)*ramp((notch-.004)/.009)*ramp((rim-.004)/.008);
  mat=mix(mat,shade(0xc8ad76,grain+32*normal+light),rule*.91);
  double depth=Math.max(0,-d);
  double sidewall=14+28*n-25*hill(depth-.007,.006)+26*n*hill(depth-.002,.002);
  int wall=shade(0x182230,tooth*.6+sidewall+light*.5);
  // Below the rim: recessed seat, darker below the overhang, with a quiet
  // concentric impression. This remains visible after the disc is lifted.
  double shade=(1-.60*n)*fall(depth,.014);
  double rings=hill(r-.382,.002)-hill(r-.379,.002)+hill(r-.365,.0014)
       +hill(r-.087,.002)-hill(r-.084,.002)+hill(r-.066,.0017);
  int bed=shade(0x101925,tooth*.62+light*.55-22*shade+rings*(6+13*normal)+6*hill(r-.31,.12));
  // Follow the circular lip under the transparent rim of a coloured disc.
  double scoop=ramp((r-.432)/.009)*ramp((.002-notch)/.005);
  int exposed=shade(0xd9c7a8,light+grain-91*shade-18*fall(r-.438,.009));
  bed=mix(bed,exposed,scoop);
  wall=mix(wall,shade(0xb29a70,tooth+light-49+39*n),scoop*.9);
  int seat=mix(wall,bed,ramp((depth-.0055)/.004));
  int deck=mix(seat,mat,ramp(.5+d/.0012));
  return mix(paper,deck,ramp(.5+rim/.0013));
 }
 private static int cover(int i,int j){
  double x=(i+.5)/FACE,y=(j+.5)/FACE;
  double d=1-x,edge=Math.min(y,1-y)*.89;
  // Low-pass the broad unprinted areas before projection. Retain the
  // diagonal grain of the turning without a noisy highlight at low zoom.
  double grain=(fibre(i,j)*2+fibre(i-1,j)+fibre(i+1,j)+fibre(i,j-1)+fibre(i,j+1))/6;
  double soft=13-9*x-13*y+grain*.94;
  // Outer case hinge: a round raised cap, pressed gutter and a long shoulder.
  double score=14*hill(d-.009,.010)-49*hill(d-.022,.012)-18*hill(d-.019,.004)
      +18*hill(d-.035,.009)-7*hill(d-.047,.018);
  double roll=lip(edge,y<.5?1:-1)+lip(x,.8)+lip(d,-.75);
  double corner=Math.min(d,x)-edge;
  double turn=(-26*hill(corner,.0017)+12*hill(corner+.002,.0015))*hill(edge,.016);
  return shade(0xeee6d5,soft+roll+turn+score);
 }
 private static int spine(double u,double y,double grain){
  double d=Math.min(u,1-u),end=Math.min(y,1-y);
  double crown=-21*Math.pow(2*u-1,2)+7*hill(u-.28,.33);
  double roll=24*hill(u-.05,.064)-42*hill(d,.037)-23*hill(u-.965,.05);
  double channel=-34*hill(u-.80,.052)+15*hill(u-.855,.048);
  double cap=-59*hill(end,.003)+22*hill(end-.004,.003)-12*hill(end-.007,.004);
  return shade(0xece3ce,grain+6-12*y+crown+roll+channel+cap);
 }
 private static int edges(double u,double y,double grain){
  double end=Math.min(y,1-y),d=Math.min(u,1-u);
  // Two 1/5-depth, paper-wrapped boards enclose the recessed carrier.
  // The well has real side walls: a lighter rear return, a shaded front and
  // folded corners. Its moving part is projected separately in PaperBinding.
  double light=8-15*y+grain;
  if(d<.2){
   double v=d/.20;
   double round=-46*hill(v,.13)+23*hill(v-.18,.18)-16*v-51*hill(1-v,.17);
   double seam=-22*hill(v-.79,.055)+10*hill(v-.84,.06);
   double bevel=-22*hill(end,.004)+12*hill(end-.004,.003);
   double joint=-37*hill(end-.017*v,.0012)*hill(end,.024);
   if(u>.155&&u<.2){
    // The bound leaves move with the lid, even when it is lifted off the tray.
    double page=hill(u-.169,.010)*37-52*hill(u-.181,.006)+13*hill(u-.19,.008);
    return shade(0xcfbfa7,light+page-14+joint);
   }
   return shade(0xede5d4,light+round+seam+bevel+joint);
  }
  // A tucked paper end closes each corner of the well. Behind the moving
  // tray the backing is lined in the same blue-grey, including at grazing angles.
  double wrap=.009+.003*hill(u-.46,.34);
  double turn=29*hill(end-.003,.004)-28*hill(end-wrap,.002)
      -21*hill(end-.016*(d-.20),.0015);
  int paper=shade(0xcabda6,light+turn-36*hill(u-.27,.23)+14*hill(u-.71,.16));
  double corner=24*hill(end-wrap-.003,.005)-13*hill(end-wrap-.010,.006);
  double inner=20*hill(u-.31,.086)-16*hill(u-.24,.04)-20*hill(u-.775,.05);
  int lining=shade(0x202d3e,grain*.7+inner+corner+3-6*y);
  return mix(paper,lining,ramp((end-wrap+.002)/.004));
 }
 // A translucent relief laid over the ink. A shallow score on the bound
 // side and the turned edges share the same texture as the printed center.
 private static int printRelief(int i,int j,int n){
  double x=(i+.5)/n,y=(j+.5)/n,dx=Math.min(x,1-x),dy=Math.min(y,1-y)*.89;
  double d=Math.min(dx,dy),grain=fibre(i,j);
  double light=dx<dy?(x<.5?.65:-.83):(y<.5?1:-.94);
  double roll=light*(46*hill(d-.003,.004)+14*hill(d-.006,.008))
      -41*hill(d,.0025)-10*hill(d-.008,.006);
  double crease=-28*hill(x-.022,.006)+15*hill(x-.028,.006)+8*hill(x-.014,.007);
  double joint=-20*hill(dx-dy,.0017)*hill(d,.016);
  double value=grain*.92+roll+crease+joint;
  int alpha=Math.clamp((int)Math.round(Math.abs(value)),0,84);
  return alpha==0?0:alpha<<24|(value<0?0x211b1a:0xfff9e9);
 }
 private static int insert(double u,double y,double grain){
  double end=Math.min(y,1-y),ao=-28*fall(end,.016);
  // Scored turn-ins round the ends of the mount, catching a sliver of light.
  double corner=hill(end-.007,.007)*20-13*hill(end-.015,.004);
  double profile=35*hill(u-.065,.067)-13*hill(u-.17,.045)-21*hill(u,.044)
      -25*hill(u-.97,.20)-15*hill(u-.82,.033)+15*hill(u-.86,.032);
  return shade(0x2b394c,grain*.72+profile+ao+corner+6-y*13);
 }
 private static void write(String name,BufferedImage image)throws Exception{
  ImageIO.write(image,"png",new File("plugin/cd-material/"+name+".png"));
 }
 public static void main(String[] args)throws Exception{
  var deck=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_RGB);
  for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++)deck.setRGB(x,y,tray(x,y));
  write("paper-tray",deck);
  // Four narrow strips instead of a second full-size page. Vertical strips
  // are rotated back by 90 degrees on the canvas. Names and sizes must
  // match PaperBinding. Top/bottom and sides have identical corner texels.
  var strips=new BufferedImage(SIZE,4*BORDER,BufferedImage.TYPE_INT_RGB);
  for(int y=0;y<BORDER;y++)for(int x=0;x<SIZE;x++){
   strips.setRGB(x,y,lining(x,y));
   strips.setRGB(x,BORDER+y,lining(x,SIZE-BORDER+y));
   strips.setRGB(x,2*BORDER+y,lining(SIZE-1-y,x));
   strips.setRGB(x,3*BORDER+y,lining(BORDER-1-y,x));
  }
  write("paper-lining",strips);
  var wrap=new BufferedImage(FACE+SLICE*3,FACE,BufferedImage.TYPE_INT_RGB);
  for(int j=0;j<FACE;j++){
   for(int i=0;i<FACE;i++)wrap.setRGB(i,j,cover(i,j));
   for(int i=0;i<SLICE;i++){
    double u=(i+.5)/SLICE,y=(j+.5)/FACE,g=fibre(i,j);
    wrap.setRGB(FACE+i,j,spine(u,y,g));
    wrap.setRGB(FACE+SLICE+i,j,edges(u,y,g));
    wrap.setRGB(FACE+SLICE*2+i,j,insert(u,y,g));
   }
  }
  write("paper-wrap",wrap);
  int n=512;
  var print=new BufferedImage(n,n,BufferedImage.TYPE_INT_ARGB);
  for(int y=0;y<n;y++)for(int x=0;x<n;x++)print.setRGB(x,y,printRelief(x,y,n));
  write("paper-print",print);
 }
}
