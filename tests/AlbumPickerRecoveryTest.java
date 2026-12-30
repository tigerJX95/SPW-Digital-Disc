package io.github.tigerjx95.spwcdprobe;

import java.awt.image.BufferedImage;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.*;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import static io.github.tigerjx95.spwcdprobe.FramingAlbumLibrary.*;
import static io.github.tigerjx95.spwcdprobe.FramingAlbumPicker.ThumbnailReads;

/** Real EDT subscriptions. No window, native decoder or wall-clock pause required. */
public class AlbumPickerRecoveryTest {
 static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
 static MediaItem media(String id,String path){
  return new MediaItem("Track","Artist","Edition","Artist",path,id,2003,"",1001,30000,false,true);
 }
 static void edt(Runnable work)throws Exception{SwingUtilities.invokeAndWait(work);}
 public static void main(String[] args)throws Exception{
  var a=media("a","/Albums/A/CD1/main.wav");
  var b=media("b","/Albums/A/Disc 2/bonus.wav");
  var c=media("c","/Albums/B/CD1.wav");
  var editions=group(List.of(a,b,c));
  var first=editions.stream().filter(e->e.trackIds().contains("a")).findFirst().orElseThrow();
  var other=entry(c);
  check(editions.size()==2&&first.trackIds().equals(List.of("a","b")),"shared disc root, distinct physical editions");
  check(first.sameSource(entry(b))&&!first.sameSource(other)&&first.withAlternatives(other)==first,"no cross-directory borrowing");
  var model=new DefaultListModel<Entry>();
  var none=new Entry(first.key(),List.of());
  model.addAll(List.of(first,other,none));
  var clock=new AtomicLong(0);var attempts=new AtomicInteger();var callbacks=new AtomicInteger();
  var image=new BufferedImage(120,60,BufferedImage.TYPE_INT_RGB);
  var pending=new CompletableFuture<BufferedImage>();
  var reader=new ThumbnailReads(clock::get,entry->{
   if(entry==other)return pending;
   check(entry==first,"no request for missing sources");
   return switch(attempts.incrementAndGet()){
    case 1->CompletableFuture.failedFuture(new java.io.IOException());
    case 2->CompletableFuture.completedFuture(null);
    case 3->throw new IllegalStateException("temporary");
    default->CompletableFuture.completedFuture(image);
   };
  },callbacks::incrementAndGet);
  Runnable demand=()->reader.visible(model,0,0);
  edt(()->{for(int i=0;i<100;i++)demand.run();});
  edt(()->{
   clock.set(4_999_999_999L);demand.run();
   check(attempts.get()==1&&reader.get(first)==null,"no busy retries");
   clock.incrementAndGet();demand.run();
  });
  edt(()->{
   clock.set(14_999_999_999L);demand.run();check(attempts.get()==2,"null also cools down");
   clock.incrementAndGet();demand.run();check(attempts.get()==3,"sync exception");
   clock.set(35_000_000_000L);demand.run();
  });
  edt(()->{
   check(reader.get(first).getIconWidth()==42&&reader.get(first).getIconHeight()==21,"same window recovered");
   check(reader.get(other)==null,"same tags do not share a thumbnail");
   reader.visible(model,0,2);
   reader.put(other,new BufferedImage(20,40,BufferedImage.TYPE_INT_RGB));
   pending.complete(image);
  });
  edt(()->{
   check(reader.get(other).getIconWidth()==20,"late callback did not overwrite newer cover");
   for(int i=0;i<96;i++)reader.put(entry(media("n"+i,"/Albums/E"+i+"/a.wav")),image);
   check(reader.get(first)==null&&reader.get(other)==null,"capacity stays at 96");
   reader.close();
  });
  var delayed=new CompletableFuture<BufferedImage>();
  var closing=new ThumbnailReads(clock::get,e->delayed,callbacks::incrementAndGet);
  int completed=callbacks.get();
  edt(()->{closing.visible(model,0,1);closing.close();delayed.complete(image);});
  edt(()->check(!delayed.isCancelled()&&closing.get(first)==null&&completed==callbacks.get(),"close detaches shared host read"));
  System.out.println("PASS edition isolation, visible-only 5/10/20s thumbnail retry, publication and close");
 }
}
