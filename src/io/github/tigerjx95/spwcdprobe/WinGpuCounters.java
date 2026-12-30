package io.github.tigerjx95.spwcdprobe;

import com.sun.jna.platform.win32.Pdh;
import com.sun.jna.platform.win32.PdhUtil;
import com.sun.jna.platform.win32.WinDef.DWORDByReference;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.platform.win32.WinNT.HANDLEByReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Optional Windows support. Loaded only by the measurement worker.
 * Only the player's 3D engine instances enter the query. No adapter names,
 * counter paths, process identifiers or native error text go into the log. */
final class WinGpuCounters implements CaseGpuMeter.Counter {
 private static final String OBJECT="GPU Engine";
 // The numerator of PERF_100NSEC_TIMER is cumulative active time in 100 ns.
 private static final long TIMER_100NS=542180608L;
 private final Pdh api=Pdh.INSTANCE;
 private final List<HANDLE> counters=new ArrayList<>();
 private final DWORDByReference type=new DWORDByReference();
 private final Pdh.PDH_RAW_COUNTER raw=new Pdh.PDH_RAW_COUNTER();
 private HANDLE query;

 private static List<String> enumerate(String object){
  return PdhUtil.PdhEnumObjectItems(null,null,object,400).getInstances();
 }
 private static List<String> instances(){
  try{return enumerate(OBJECT);}
  catch(PdhUtil.PdhException e){
   // Resolve a localized object name once. Counter creation itself uses
   // the language-neutral PDH entry point on every Windows installation.
   int index=PdhUtil.PdhLookupPerfIndexByEnglishName(OBJECT);
   if(index<=0)throw e;
   return enumerate(PdhUtil.PdhLookupPerfNameByIndex(null,index));
  }
 }
 static boolean matches(String instance,long pid){
  if(instance==null||pid<=0||instance.length()>200)return false;
  String s=instance.toLowerCase(Locale.ROOT);
  String prefix="pid_"+pid+"_";
  return s.startsWith(prefix)&&s.endsWith("_engtype_3d")
      &&s.substring(prefix.length()).matches("luid_0x[0-9a-f]+_0x[0-9a-f]+_phys_[0-9]+_eng_[0-9]+_engtype_3d");
 }
 public void open(){
  long pid=ProcessHandle.current().pid();
  var names=instances().stream().filter(name->matches(name,pid)).distinct().limit(17).toList();
  if(names.isEmpty())throw new CaseGpuMeter.Failure("NO_3D_ENGINE");
  if(names.size()>16)throw new CaseGpuMeter.Failure("ENGINE_LIMIT");
  var handle=new HANDLEByReference();
  if(api.PdhOpenQuery(null,null,handle)!=0)throw new CaseGpuMeter.Failure("QUERY_FAILED");
  query=handle.getValue();
  for(var name:names){
   var target=new HANDLEByReference();
   if(api.PdhAddEnglishCounter(query,"\\GPU Engine("+name+")\\Utilization Percentage",null,target)!=0)
    throw new CaseGpuMeter.Failure("COUNTER_UNAVAILABLE");
   counters.add(target.getValue());
  }
 }
 public CaseGpuMeter.Values read(){
  if(api.PdhCollectQueryData(query)!=0)throw new CaseGpuMeter.Failure("COLLECT_FAILED");
  long[] active=new long[counters.size()],ticks=new long[active.length];
  for(int i=0;i<active.length;i++){
   if(api.PdhGetRawCounterValue(counters.get(i),type,raw)!=0||(raw.CStatus!=0&&raw.CStatus!=1))
    throw new CaseGpuMeter.Failure("INVALID_COUNTER");
   if(type.getValue().longValue()!=TIMER_100NS)throw new CaseGpuMeter.Failure("COUNTER_TYPE");
   active[i]=raw.FirstValue;ticks[i]=raw.SecondValue;
  }
  return new CaseGpuMeter.Values(active,ticks);
 }
 @Override public void close(){
  if(query!=null){
   var q=query;query=null;counters.clear();api.PdhCloseQuery(q);
  }
 }
}
