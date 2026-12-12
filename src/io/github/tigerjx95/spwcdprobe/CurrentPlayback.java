package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Workshop's current item can wait for the library. UI readers only use the published sample. */
final class CurrentPlayback implements AutoCloseable {
 record Sample(MediaItem item, boolean available) {
  static final Sample INITIAL = new Sample(null, false);
 }

 private final Supplier<MediaItem> read;
 private volatile Sample latest = Sample.INITIAL;
 private ScheduledExecutorService worker;

 CurrentPlayback(Supplier<MediaItem> read) {
  this.read = read;
 }

 void start() {
  worker = Executors.newSingleThreadScheduledExecutor(task -> {
   Thread thread = new Thread(task, "SPW Digital Disc current track");
   thread.setDaemon(true);
   return thread;
  });
  worker.scheduleWithFixedDelay(this::sample, 0, 50, TimeUnit.MILLISECONDS);
 }

 void sample() {
  try {
   latest = new Sample(read.get(), true);
  } catch (RuntimeException | LinkageError unavailable) {
   latest = new Sample(latest.item(), false);
  }
 }

 Sample latest() {
  return latest;
 }

 @Override public void close() {
  if (worker != null) worker.shutdownNow();
 }
}
