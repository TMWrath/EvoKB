package com.tmwrath.evokb.keyboard;

import org.junit.Test;
import static org.junit.Assert.*;

public class FireFieldTest {
    @Test public void fastSwipeIsContinuousAndHotThenRisesAndDies() {
        FireField field = new FireField(240,120);
        field.stroke(12,90,225,90,3,100);
        int[] pixels = field.frame(100);
        for (int x=13;x<225;x++) assertTrue((pixels[90*240+x] >>> 24)>200);
        for (int t=116;t<260;t+=16) assertSame(pixels,field.frame(t));
        int lifted=0;
        for (int i=0;i<80*240;i++) if ((pixels[i]>>>24)>35) lifted++;
        assertTrue("flames should lift off the path",lifted>40);
        assertFalse(field.alive(800));
        for(int p:field.frame(800)) assertEquals(0,p);
    }
    @Test public void resetAndClippedEdgesNeverBridgeGestures() {
        FireField field = new FireField(120,100);
        field.stroke(-5,0,121,100,5,0);
        field.frame(0);
        field.clear();
        assertFalse(field.alive(1));
        field.stroke(100,80,101,81,2,2);
        assertEquals(0,field.frame(2)[50*120+60]);
    }
}
