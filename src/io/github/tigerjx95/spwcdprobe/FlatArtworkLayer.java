package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.geometry.Rect;
import androidx.compose.ui.graphics.Canvas;
import androidx.compose.ui.graphics.Paint;

/** Per presentation, keep the primary sleeve and disc in one transparent
 *  group on OpenGL. The reflection owns a different layer and fade mask. */
final class FlatArtworkLayer {
 private Paint paint;
 private Rect bounds;
 private float width,side,pad,left,top;
 private String backend;

 void reset(){backend=null;}
 String backend(){return backend;}
 void select(String api){backend=api;}
 boolean needsProbe(boolean firstReveal){
  return backend==null||firstReveal&&switch(backend){
   case "NO_WINDOW","NOT_EDT","HIDDEN","NO_LAYER","UNAVAILABLE","UNKNOWN" -> true;
   default -> false;
  };
 }

 // Coordinates are local to the already translated and scaled group. Leave
 // room for the six-degree hover projection and for bitmap rounding.
 boolean begin(Canvas canvas,DiscMotionStyle motion,int amount,SelfDrawLayout plan,boolean tilted){
  if(!"OPENGL".equals(backend)||amount<=0||
      (motion!=DiscMotionStyle.CLASSIC&&motion!=DiscMotionStyle.ROLLING))return false;
  float width=plan.width(),side=plan.side();
  if(!(width>0&&side>0)||!Float.isFinite(width)||!Float.isFinite(side))return false;
  float pad=tilted?side*.08f+2f:2f;
  // Keep the viewport origin inside the layer during lateral travel so
  // round edges and the moving center hole keep the same sampling origin.
  // The cover moves by at most half a side. Limit the allowance on wide
  // displays. The host clip still bounds the final render target.
  float left=Math.min(side,Math.max(pad,plan.left()+(width-side)*.5f+2f));
  float top=Math.min(side*.5f,Math.max(pad,plan.top()+2f));
  if(bounds==null||width!=this.width||side!=this.side||pad!=this.pad||left!=this.left||top!=this.top){
   bounds=new Rect(-left,-top,width+pad,side+pad);
   this.left=left;this.top=top;
   this.width=width;this.side=side;this.pad=pad;
  }
  if(paint==null)paint=ComposeHostBindings.paint();
  canvas.saveLayer(bounds,paint);
  return true;
 }
}
