package com.vicro.iptv;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RemoteConfigTest {
    @Test public void bannerTemporadaEnInicioYSinConfigNo(){
        MainActivity a=Robolectric.buildActivity(MainActivity.class).create().start().resume().visible().get();
        a.showShell(); a.season=RemoteConfig.parse(
            "{\"activo\":true,\"tema\":\"navidad\",\"mensaje\":\"Feliz Navidad\"}");
        a.showHome();
        assertNotNull(a.rootFrame.findViewWithTag("seasonBanner"));
        a.season=new RemoteConfig.Season(); a.showHome();
        assertNull(a.rootFrame.findViewWithTag("seasonBanner"));
    }
    @Test public void navidadParseaYSeMuestra(){
        RemoteConfig.Season s=RemoteConfig.parse(
            "{\"activo\":true,\"tema\":\"navidad\",\"mensaje\":\"Feliz Navidad\","
            +"\"banner_url\":\"https://example.com/navidad.png\","
            +"\"color_acento\":\"#E5484D\",\"color_fondo\":\"#0B1F16\"}");
        assertTrue(s.visible());
        assertEquals("navidad",s.tema);
        assertEquals(0xFFE5484D,s.colorAcento);
        assertEquals(0xFF0B1F16,s.colorFondo);
    }
    @Test public void apagadoORotoCaeAlDisenoNormal(){
        assertFalse(RemoteConfig.parse("{\"activo\":false,\"mensaje\":\"x\"}").visible());
        assertFalse(RemoteConfig.parse("no es json").visible());
        assertFalse(RemoteConfig.parse("").visible());
        assertFalse(RemoteConfig.parse(null).visible());
    }
    @Test public void bannerSoloHttpsYColoresValidos(){
        RemoteConfig.Season s=RemoteConfig.parse(
            "{\"activo\":true,\"mensaje\":\"Hola\",\"banner_url\":\"http://x/y.png\","
            +"\"color_acento\":\"rojo\",\"color_fondo\":\"#12345\"}");
        assertEquals("",s.bannerUrl);
        assertEquals(0,s.colorAcento);
        assertEquals(0,s.colorFondo);
        assertTrue(s.visible()); // el mensaje sí se muestra
    }
}
