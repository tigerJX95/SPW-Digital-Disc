package io.github.tigerjx95.spwcdprobe;
final class TestHost {
 private static String version(){
  String fixture=System.getProperty("spw.test.fixtureVersion");
  return fixture==null?HostCompatibility.current().version():fixture;
 }
 static boolean v120(){return version().equals("1.20.0");}
 static boolean newer(){return !version().equals("1.19.0");}
 static String helper(){return "androidx.compose.ui."+(v120()?"\u0c8e":newer()?"ე":"Ƌ");}
 static String parser(){return "androidx.compose.ui."+(v120()?"Ջ":newer()?"ӣ":"ҽ");}
 static String model(){return "androidx.compose.ui."+(v120()?"Ź":newer()?"ݻ":"Ⴆ");}
}
