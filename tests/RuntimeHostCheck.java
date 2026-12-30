package io.github.tigerjx95.spwcdprobe;

/** Standalone binding check. Does not start SPW or register any hooks. */
public final class RuntimeHostCheck {
    public static void main(String[] args) throws Exception {
        var loader=RuntimeHostCheck.class.getClassLoader();
        var profile=HostCompatibility.current();
        new HostBindings(profile,loader);
        ComposeHostBindings.verify();
        ComposeHostBindings.verifyRasterSize();
        ComposeHostBindings.Projection.requireForCase();
        if(PainterDrawBinding.METHOD==null)throw new IllegalStateException("no painter draw method");
        boolean observer=true;
        try { profile.verifyArtwork(loader); }
        catch (IllegalStateException unsupported) { observer=false; }
        System.out.println("PASS mode="+(profile.structural()?"STRUCTURAL":"KNOWN")
                +" cover="+(profile.layer()==null?"SHADER":"LAYER_OR_SHADER")
                +" optionalArtwork="+observer+" build="+profile.build());
    }
}
