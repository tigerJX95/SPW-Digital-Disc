package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.spw.workshop.api.WorkshopApi;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class WorkshopPlaybackTest {
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 private static MediaItem track(String album,int no,boolean favorite){
  return new MediaItem("Song","Artist",album,"Artist","/music/Album/CD1/001.flac","001",2026,"",no,120000,favorite,true);
 }
 static void snapshots(){
  var source=new AtomicReference<>(track("A",1001,false));
  var fail=new AtomicBoolean();
  try(var sampler=new CurrentPlayback(()->{
   if(fail.get())throw new CompletionException(new IllegalStateException("unavailable"));
   return source.get();
  })){
   sampler.sample();
   var original=sampler.latest();
   check(original.available()&&original.album()!=null&&original.caseAlbum()!=null,"missing derived identities");
   check(original.caseAlbum().equals(JewelCaseBooklet.key(source.get())),"disc subfolder grouping");
   for(int n=0;n<1000;n++){
    source.set(track("A",1001,false));
    sampler.sample();
    check(sampler.latest()==original,"same data must not invalidate artwork");
    check(original.caseAlbumFor(original.item())==original.caseAlbum(),"hot path reparsed the directory");
    check(original.albumFor(original.item())==original.album(),"hot path replaced the album");
   }
   for(var change:List.of(track("A",1001,true),track("A",1002,true),track("B",1002,true))){
    source.set(change);sampler.sample();
    check(sampler.latest().item()==change,"same file metadata change lost");
   }
   var next=sampler.latest();
   check("B".equals(next.album().album())&&!original.caseAlbum().equals(next.caseAlbum()),"stale album");
   check(next.albumFor(original.item()).equals(original.album())&&next.caseAlbumFor(original.item()).equals(original.caseAlbum()),
       "CUE retained sample used the newly published album");
   fail.set(true);sampler.sample();
   check(!sampler.latest().available()&&sampler.latest().item()==next.item(),"retain last track while offline");
   fail.set(false);sampler.sample();
   check(sampler.latest().available()&&sampler.latest().caseAlbum()==next.caseAlbum(),"recovery");
   source.set(null);sampler.sample();
   var empty=sampler.latest();
   check(empty.available()&&empty.item()==null&&empty.album()==null&&empty.caseAlbum()==null,"stale empty result");
   check(empty.caseAlbumFor(original.item()).equals(original.caseAlbum()),"CUE hold during null playback");
   source.set(track("",1,false));sampler.sample();
   check(sampler.latest().caseAlbum()==null&&sampler.latest().album().path()!=null,"unnamed album must not share a rotation key");
  }
 }
 static void lateCompletion()throws Exception{
  var started=new CountDownLatch(1);
  var release=new CountDownLatch(1);
  var sampler=new CurrentPlayback(()->{
   started.countDown();
   try{release.await(3,TimeUnit.SECONDS);}catch(InterruptedException ex){throw new AssertionError(ex);}
   return track("late",1,false);
  });
  var read=CompletableFuture.runAsync(sampler::sample);
  try{
   check(started.await(3,TimeUnit.SECONDS),"no query");
   sampler.close();
  }finally{release.countDown();}
  read.get(3,TimeUnit.SECONDS);
  check(sampler.latest()==CurrentPlayback.Sample.INITIAL,"late result republished after disposal");
 }
 static void state(){
  var calls=new AtomicInteger();
  var current=new AtomicReference<WorkshopApi.Playback>();
  var saved=WorkshopApi.Companion.instance;
  var loader=WorkshopApi.class.getClassLoader();
  var messages=new ArrayList<String>();
  var reader=new PlaybackStateReader();
  try{
   WorkshopApi.Companion.setInstance((WorkshopApi)Proxy.newProxyInstance(loader,new Class[]{WorkshopApi.class},(p,m,a)->{
    if(!m.getName().equals("getPlayback"))throw new AssertionError(m);
    return current.get();
   }));
   check(reader.prepare(messages::add),"public binding");
   for(Boolean playing:new Boolean[]{true,false,null,null,true,false}){
    current.set((WorkshopApi.Playback)Proxy.newProxyInstance(loader,new Class[]{WorkshopApi.Playback.class},(p,m,a)->{
     if(!m.getName().equals("isPlaying"))throw new AssertionError(m);
     calls.incrementAndGet();
     if(playing==null)throw new IllegalStateException("sensitive detail");
     return playing;
    }));
    check(reader.playing(messages::add)==Boolean.TRUE.equals(playing),"player change, pause, outage or restart");
   }
   check(calls.get()==6,"query once per sample");
   check(messages.equals(List.of("ROTATION_STATE_UNAVAILABLE stage=read cause=IllegalStateException",
       "ROTATION_STATE_RECOVERED stage=read")),"diagnostic leak or duplicate "+messages);
  }finally{WorkshopApi.Companion.instance=saved;}
 }
 public static void main(String[] args)throws Exception{
  snapshots();lateCompletion();state();
  System.out.println("PASS Workshop playback public getter, 1000 identical snapshots, metadata, CUE, pause, recovery and late shutdown");
 }
}
