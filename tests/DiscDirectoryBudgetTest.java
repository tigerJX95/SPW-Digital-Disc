package io.github.tigerjx95.spwcdprobe;

import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicReference;
import static io.github.tigerjx95.spwcdprobe.LocalDiscServiceTest.*;

public class DiscDirectoryBudgetTest {
 public static void main(String[] args)throws Exception{
  var dir=Files.createTempDirectory("disc-scan");
  try{
   var one=Files.createFile(dir.resolve("album CD1.wav")).toString();
   var two=Files.createFile(dir.resolve("album CD2.wav")).toString();
   for(int i=0;i<NumberedDiscArtwork.BATCH+1;i++)Files.createFile(dir.resolve("track-"+i));
   Files.write(dir.resolve("cd.png"),png(0xff334455));
   Files.write(dir.resolve("disc1.png"),png(0xff666644));
   Files.write(dir.resolve("CD02.png"),png(0xff224477));
   var current=new AtomicReference<>(one);
   try(var service=new LocalDiscService<Asset>(current::get,(bytes,w,h)->new Asset(bytes),()->{},s->{},()->1L)){
    service.poll();
    check(!service.isResolved(one)&&get(service,one)==null,"no partial or fallback while incomplete");
    current.set(two);service.poll();
    check(!service.isResolved(two)&&get(service,one)==null,"restart after source switch");
    service.poll();
    check("CD02.png".equals(service.artworkStatus(two).fileName()),"finish and preserve priority");
    current.set(one);service.poll();
    check(!service.isResolved(one),"first batch only");
    Files.write(dir.resolve("cd1.png"),png(0xff996688));
    Files.setLastModifiedTime(dir,java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()+5000));
    service.poll();
    check(!service.isResolved(one),"discard partial result when directory changes");
    service.poll();
    check("cd1.png".equals(service.artworkStatus(one).fileName()),"new higher priority file");
    current.set(two);service.poll(); // close while suspended between batches
   }
  }finally{
   try(var files=Files.walk(dir)){for(var f:files.sorted(Comparator.reverseOrder()).toList())Files.delete(f);}
  }
  System.out.println("PASS large-directory yield, resume, restart, cancellation, priority and shutdown");
 }
}
