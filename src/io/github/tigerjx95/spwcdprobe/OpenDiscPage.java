package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.Sheet;
import java.util.Objects;

/** One window's last fully drawn disc. No painters, textures, coordinates or playback queues. */
record OpenDiscPage(MediaItem item,long segment,DiscMotionStyle style,DiscSettings.Packaging packaging,
                    int amount,Sheet sheet,int page,JewelCaseBooklet.Album preview) {
 OpenDiscPage {
  // The live Album also references the whole library playlist and the CUE service.
  // Only its immutable printed rows can bridge the asynchronous booklet reload.
  if(preview!=null)preview=new JewelCaseBooklet.Album(preview.title(),preview.artist(),preview.year(),
      preview.rows(),preview.complete(),null,null,null,preview.duration(),preview.maxTrack());
 }
 boolean sameTrack(MediaItem current,CuePlaybackTrack cue,String marker){
  if(current==null||!Objects.equals(item.getPath(),current.getPath())
      ||!JewelCaseBooklet.samePrintedTrack(item,current))return false;
  var track=cue.segment(current.getPath(),marker,null);
  return segment==(track==null?-1L:track.startFrame());
 }
 boolean matches(CurrentPlayback.Sample sample,CuePlaybackTrack cue,String marker,DiscSettings.Values settings){
  return sample.available()&&settings.amount()==amount&&settings.motionStyle()==style
      &&(style!=DiscMotionStyle.JEWEL_CASE||settings.packaging()==packaging)
      &&sameTrack(sample.item(),cue,marker);
 }
}
