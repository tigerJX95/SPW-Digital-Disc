package io.github.tigerjx95.spwcdprobe;

import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Run the delivered plugin in a fresh JVM against a private, short-lived host fixture.
 * Uses real host methods, a test Workshop registrar and optionally a native offscreen canvas. */
public final class HostVariantBootTest {
    public static void main(String... args)throws Exception{
        if(args.length>0 && args[0].equals("--child")){
            var host=HostCompatibility.current();
            if(!host.structural())throw new AssertionError("Expected the structural path");
            HostLifecycleTest.main(new String[0]);
            if(args.length>1 && host.layer()!=null)PlaybackLayerTest.main(new String[0]);
            System.out.println("PASS isolated plugin startup mode=STRUCTURAL source="+host.build());
            return;
        }
        Path dir=Files.createTempDirectory("spw-host-variant-");
        try{
            Path variant=dir.resolve("test-host.jar");
            HostContractTest.fixture(variant,"new-build");
            var command=new ArrayList<>(List.of(Path.of(System.getProperty("java.home"),"bin",
                File.separatorChar=='\\'?"java.exe":"java").toString(),
                // The mocked Workshop manager in DiscSettingsTest needs the base fixture's
                // concrete config helper. No production class reads these test properties.
                "-Dspw.test.fixtureVersion="+HostCompatibility.current().version(),
                "-Dspw.test.fixtureBuild="+HostCompatibility.current().build(),
                "-ea","--enable-native-access=ALL-UNNAMED","-Djava.awt.headless=true","-cp",
                variant+File.pathSeparator+System.getProperty("java.class.path"),HostVariantBootTest.class.getName(),"--child"));
            if(Arrays.asList(args).contains("--pixels"))command.add("--pixels");
            var process=new ProcessBuilder(command).inheritIO().start();
            if(!process.waitFor(120,TimeUnit.SECONDS)){
                process.destroyForcibly().waitFor();
                throw new AssertionError("Host boot timeout");
            }
            if(process.exitValue()!=0)throw new AssertionError("Host boot failed");
        }finally{
            try(var files=Files.walk(dir)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
