package io.github.tigerjx95.spwcdprobe;

/** The shipped plugin uses A. Other variants are exercised by offline rendering tests. */
enum CaseTrial {
 A("FULL"), B("FULL"), C("BLOCKS"), D("SOLID"), E("PRINT"), F("TRAY"),
 G("TRAY_BLOCK_DISC"), H("BLOCK_TRAY_DISC"), I("TRAY_NO_DIFF"),
 J("CD_SQUARE"), K("CD_LIVE_CLIP"), L("CD_BAKED_CIRCLE");
 private final String painter;
 CaseTrial(String painter){this.painter=painter;}
 String painter(){return painter;}
 boolean full(){return this==A||this==B;}
 boolean projected(){return !full()&&!blocks();}
 boolean prints(){return projected()&&this!=D;}
 // These flags control the diagnostic panels only. A and B use the full renderer.
 boolean cdStudy(){return this==J||this==K||this==L;}
 boolean realTray(){return this==F||this==G||this==I||cdStudy();}
 boolean realDisc(){return this==F||this==H||this==I||cdStudy();}
 boolean fitted(){return realTray()||realDisc();}
 boolean skipTrayClip(){return this==I;}
 boolean simulateCases(){return this==A;}
 boolean blocks(){return this==C;}
}
