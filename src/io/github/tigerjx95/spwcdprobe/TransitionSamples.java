package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.jetbrains.skia.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/** Private records for the first-use pass. The worker cannot read window
 * content, library data, playback state or the current renderer. */
final class TransitionSamples implements AutoCloseable {
 static final int W=160,H=96;
 // Preserve the existing indices and order for paper, rolling and the closed viewer.
 enum Step {
  ENTRY, LATCH, CLOSED, EDGE, MOVE, FACE, TURN, RETURN, FRONT, BAND, REVEAL, INSIDE, EARLY_050, EARLY_075;
  int bit(){return 1<<ordinal();}
 }
 private static final Step[] STEPS=Step.values();
 private static final int ALL=(1<<STEPS.length)-1;
 private static final int PAPER=(Step.RETURN.bit()<<1)-1;
 // Generated CDs never record or submit the extra vinyl/local edge samples.
 // Keep the original step indices for existing page priorities and resume.
 private static final int COVER_CD=ALL&~(Step.EDGE.bit()|Step.EARLY_050.bit()|Step.EARLY_075.bit());
 // Actual hinge lift, not travel to/from the viewer. REVEAL shows the
 // tray and spine with the outer cover still facing the camera. INSIDE
 // exposes the inner print. These constants do not drive animation.
 // HOME changes from a visible lid spine to an edge-on lid near 0.066.
 // Exercise both sides without modifying the visible hinge or its timing.
 static final float EARLY_BEFORE=.050f,EARLY_AFTER=.075f;
 static final float REVEAL_LIFT=.492f,INSIDE_LIFT=.520f;
 static final float LATCH_TRAVEL=.318f,FRONT_TRAVEL=.336f,BAND_TRAVEL=.400f,TURN_TRAVEL=.905f;
 static int plan(TransitionWarmup.Key key){
  if(key.packaging()==null)return Step.ENTRY.bit();
  if(key.packaging()!=Packaging.JEWEL)return PAPER;
  return key.generatedJewelCd()?COVER_CD:ALL;
 }
 static int countFor(TransitionWarmup.Key key){return Integer.bitCount(plan(key));}
 private static final Step[] BEFORE_VIEWER={Step.FRONT,Step.BAND,Step.TURN,Step.LATCH};
 private static final Step[] PRIMARY_CASE={Step.ENTRY,Step.EARLY_050,Step.EARLY_075,Step.EDGE,Step.CLOSED,Step.LATCH};
 private static final Step[] CLOSED_VIEWER={Step.EARLY_050,Step.EARLY_075,Step.EDGE,Step.CLOSED,Step.REVEAL,Step.INSIDE,Step.FACE};
 static int next(int used,TransitionWarmup.Key key,TransitionWarmup.Page page){
  int pending=plan(key)&~used;
  if(pending==0)throw new IllegalStateException("No pending sample");
  if(key.packaging()==Packaging.JEWEL){
   Step[] order=switch(page){
    case PRIMARY->PRIMARY_CASE;
    case VIEWER->CLOSED_VIEWER;
    case SECONDARY->BEFORE_VIEWER;
    case ENTERING->null;
   };
   if(order!=null)for(var step:order)if((pending&step.bit())!=0)return step.ordinal();
  }
  // The viewer starts with CLOSED, then wraps to ENTRY and LATCH.
  int viewer=pending&~(Step.ENTRY.bit()|Step.LATCH.bit());
  return Integer.numberOfTrailingZeros(page==TransitionWarmup.Page.VIEWER&&viewer!=0?viewer:pending);
 }
 private static final float SIDE=320, BOX=SIDE*.77f;
 record Part(String name,String tray,Picture picture) implements AutoCloseable {
  @Override public void close(){picture.close();}
 }
 // A step owns at most one picture. Unselected steps remain empty.
 private final Part[] parts=new Part[STEPS.length];
 private int recorded;
 int count(){return recorded;}
 Part get(int i){
  var part=parts[i];
  if(part==null)throw new IndexOutOfBoundsException(i);
  return part;
 }
 @Override public void close(){
  for(int i=0;i<parts.length;i++)if(parts[i]!=null){parts[i].close();parts[i]=null;}
  recorded=0;
 }

 // The complete, self-contained layer is recorded before it can ever be
 // offered to the player. At restore its source is constant transparent
 // black. SrcOver therefore preserves every destination channel, even on a
 // translucent window. No live target is read back, cleared or flushed.
 private void capture(String name,Step step,JewelCaseRenderer renderer,CanvasDrawScope scope,Pass pass)throws Exception{
  try(var recorder=new PictureRecorder();var paint=new Paint();
      var blank=ColorFilter.Companion.makeBlend(0,BlendMode.SRC)){
   if(blank==null)throw new IllegalStateException("filter unavailable");
   paint.setColorFilter(blank);
   var c=recorder.beginRecording(0,0,W,H,null);
   c.save();
   try{
    c.clipRect(0,0,W,H,false);
    c.saveLayer(0,0,W,H,paint);
    try{
     c.translate(0,(H-W*.5f)*.5f);
     c.scale(W/(2*SIDE),W/(2*SIDE));
     scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(c));
     pass.draw();
    }finally{c.restore();}
   }finally{c.restore();}
   parts[step.ordinal()]=new Part(name,renderer==null?"NONE":renderer.trayPass(),recorder.finishRecordingAsPicture());
   recorded++;
  }
 }
 private interface Pass { void draw()throws Exception; }

 static TransitionSamples record(TransitionWarmup.Key key,BooleanSupplier stopped)throws Exception{
  var batch=new TransitionSamples();
  boolean complete=false;
  try{
   if(!stopped.getAsBoolean())batch.build(key,stopped);
   complete=true;
   return batch;
  }finally{if(!complete)batch.close();}
 }

 private void build(TransitionWarmup.Key key,BooleanSupplier stopped)throws Exception{
  var scope=new CanvasDrawScope();
  var params=scope.getDrawParams();
  ComposeHostBindings.setRasterSize(params,RootRenderer.pack(SIDE*2,SIDE));
  try(var tile=Surface.Companion.makeRasterN32Premul(48,48)){
   tile.getCanvas().clear(0xff435778);
   try(var texture=tile.makeImageSnapshot()){
    var cover=new RootRenderer.Source(){
     public boolean opaqueCover(){return true;}
     public void draw(DrawScope target,float w,float h){
      image(target,texture,0,0,w,h);
     }
    };
    // Use the same layer count and transforms with a synthetic sample.
    // Never access the live album's pattern cache or paint its artwork.
    var disc=new RootRenderer.Disc(){
     private final VinylPattern.Key sample=new VinylPattern.Key(VinylPattern.Shape.AMBER,VinylColor.AMBER.rgb());
     public boolean draw(DrawScope dst,float x,float y,float d){
      if(!key.custom())return false;
      image(dst,texture,x-d*.5f,y-d*.5f,x+d*.5f,y+d*.5f);
      return true;
     }
     public VinylPattern.Key drawVinylPattern(DrawScope dst,float r,float angle){
      var c=dst.getDrawContext().getCanvas();
      c.save();
      try{c.rotate(angle);image(dst,texture,-r,-r,r,r);}finally{c.restore();}
      image(dst,texture,-r,-r,r,r);
      return sample;
     }
    };
    // The real, already prepared CD uses a single print under the rim.
    // Match the live, prepared print under the circular clip. Only the
    // synthetic image is used, never the player's actual cache.
    RootRenderer.Disc mounted=key.packaging()!=Packaging.JEWEL||key.vinyl()||key.custom()?disc:new RootRenderer.Disc(){
     public boolean draw(DrawScope dst,float x,float y,float d){return false;}
     public boolean drawCoverCd(DrawScope dst,float x,float y,float d){
      image(dst,texture,x-d*.5f,y-d*.5f,x+d*.5f,y+d*.5f);
      return true;
     }
    };
    var corners=new RootRenderer.CoverLayer();
    var style=key.vinyl()?Style.COLORED_VINYL:Style.CD;
    if(key.packaging()==null){
     var finishes=new RootRenderer.Finishes();
     var reflection=new ReflectionRenderer();
     ReflectionRenderer.Content paint=()->RootRenderer.paint(scope,1,cover,disc,ComposeHostBindings::path,.57f,
       100,false,null,36,style,VinylColor.AMBER,false,ReelColor.DEFAULT,corners,8,finishes);
     capture("ROLL",Step.ENTRY,null,scope,()->{paint.draw();reflection.draw(scope,SIDE,SIDE*2,22,4,paint);});
     return;
    }
    if(stopped.getAsBoolean())return;
    try(var stock=new JewelCaseMaterial(key.packaging(),true);var r=new JewelCaseRenderer(stock,true,true)){
     var page=new JewelCaseBooklet.Album("SPW","",0,List.of(),false,null,null,null);
     var layout=new SelfDrawLayout(0,0,SIDE,SIDE*2,SIDE,true);
     var area=new SelfDrawLayout.OrbitArea(0,SIDE,SIDE,SIDE);
     int selected=plan(key);
     for(var step:STEPS){
      if((selected&step.bit())==0)continue;
      if(stopped.getAsBoolean())return;
      capture(step.name(),step,r,scope,()->{
       if(step==Step.ENTRY||step==Step.LATCH||step==Step.FRONT||step==Step.BAND){
        var closing=step==Step.ENTRY?null:Closing.at(switch(step){
         case LATCH->LATCH_TRAVEL;case FRONT->FRONT_TRAVEL;case BAND->BAND_TRAVEL;
         default->throw new IllegalStateException("Unexpected closing pose");
        },SIDE,BOX,SIDE*.5f);
        r.draw(scope,cover,disc,corners,SIDE,1,8,closing==null?.205f:closing.progress(),36,
          style,VinylColor.AMBER,ReelColor.DEFAULT,page,null,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,
          false,false,0,11,closing,null,null,null,closing==null?null:new CasePhaseTrace());
       }else if(step==Step.TURN){
        r.drawOrbit(scope,cover,SIDE*2,SIDE,1,viewAt(TURN_TRAVEL,HOME,1),BOX,SIDE*.5f,page.title(),false);
       }else{
        var flight=step==Step.MOVE?JewelCaseDisc.flight(.475f):null;
        var view=flight!=null?JewelCaseDisc.tray(HOME,.475f):
          step==Step.RETURN?JewelCaseHinge.returning(HOME,1,.623f):
          JewelCaseHinge.assemble(HOME,switch(step){
           case EARLY_050->EARLY_BEFORE;case EARLY_075->EARLY_AFTER;
           case CLOSED->.026f;case EDGE->.311f;case FACE->.462f;
           case REVEAL->REVEAL_LIFT;case INSIDE->INSIDE_LIFT;
           default->throw new IllegalArgumentException(step.name());
          },0);
        var surface=step==Step.REVEAL||step==Step.INSIDE?mounted:disc;
        r.drawSpread(scope,cover,surface,corners,layout,1,0,view,BOX,area,flight,key.custom(),36,
          style,VinylColor.AMBER,ReelColor.DEFAULT,page,null,-1,false,false,false,0,11,null);
       }
      });
     }
    }
   }
  }
 }
 private static void image(DrawScope scope,Image tile,float x,float y,float right,float bottom){
  var c=SkiaBackedCanvas_skikoKt.getNativeCanvas(scope.getDrawContext().getCanvas());
  c.drawImageRect(tile,0,0,48,48,x,y,right,bottom,SamplingMode.Companion.getLINEAR(),null,false);
 }
}

