package com.vicro.iptv;

import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** La estable lleva créditos de Bryan/Vicro TV visibles en Perfil. */
public class CreditsTest {
    @Test public void creditsNameBryanAndVicroTv() {
        assertTrue(Credits.TEXT.contains("Vicro TV"));
        assertTrue(Credits.TEXT.contains("Bryan"));
    }
}
