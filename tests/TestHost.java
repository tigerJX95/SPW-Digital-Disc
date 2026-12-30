package io.github.tigerjx95.spwcdprobe;
final class TestHost {
 private static String version(){
  String fixture=System.getProperty("spw.test.fixtureVersion");
  return fixture==null?HostCompatibility.current().version():fixture;
 }
 static boolean latest(){
  String fixture=System.getProperty("spw.test.fixtureBuild");
  return "alpha-20261229".equals(fixture==null?HostCompatibility.current().build():fixture);
 }
 static boolean v120(){return version().equals("1.20.0");}
 static boolean v121(){return version().equals("1.21.0");}
 static boolean newer(){return !version().equals("1.19.0");}
 static String helper(){return "androidx.compose.ui."+(latest()?"ನ":v121()?"ସ":v120()?"\u0c8e":newer()?"ე":"Ƌ");}
 static String parser(){return "androidx.compose.ui."+(latest()?"ঈ":v121()?"ߥ":v120()?"Ջ":newer()?"ӣ":"ҽ");}
 static String model(){return "androidx.compose.ui."+(latest()?"Ę":v121()?"ߋ":v120()?"Ź":newer()?"ݻ":"Ⴆ");}
}
