package io.github.tigerjx95.spwcdprobe;

/** Compare an early click with a repeated open without treating a repaint as a new origin. */
public final class CaseDwellTest {
 private static void expect(String value,String expected){
  if(!value.trim().equals(expected))throw new AssertionError(value+" vs "+expected);
 }
 public static void main(String...args){
  CaseDwell d=new CaseDwell();
  d.prepared();
  expect(d.take("ENTER",42),"from=NONE dwellUs=-1 idlePolls=0");
  d.painted("ENTRY",100);d.prepared();d.painted("ENTRY",800);d.prepared();
  expect(d.take("ENTER",2_005_000_100L),"from=ENTRY dwellUs=2005000 idlePolls=2");
  d.painted("ENTER",20_000);d.prepared();
  expect(d.take("OPEN",4_968_020_000L),"from=ENTER dwellUs=4968000 idlePolls=0");
  expect(d.take("OPEN",6_000_000_000L),"from=NONE dwellUs=-1 idlePolls=0");
  d.painted("CLOSE",8000);
  expect(d.take("OPEN",9000),"from=CLOSE dwellUs=1 idlePolls=0");
  d.painted("EXIT",100);d.prepared();
  expect(d.take("ENTER",3_323_000_100L),"from=EXIT dwellUs=3323000 idlePolls=1");
  d.painted("ENTRY",100);d.reset();
  expect(d.take("ENTER",7000),"from=NONE dwellUs=-1 idlePolls=0");
  d.painted("CLOSE",1000);
  expect(d.take("ENTER",7000),"from=NONE dwellUs=-1 idlePolls=0");
  System.out.println("PASS independent booklet and closed-view dwell, repaint, early/repeated click and interruption");
 }
}
