package com.vindroid.skipads.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TreeLineTest {
    @Test
    public void formatEscapesNewlinesAndPipes() {
        assertEquals("V|i|a b c|d e|[1,2,3,4]|true",
                TreeLine.format(0, "V", "i", "a\nb|c", "d\re", 1, 2, 3, 4, true));
        assertEquals("||||[0,0,0,0]|false",
                TreeLine.format(0, null, null, null, null, 0, 0, 0, 0, false));
    }

    @Test
    public void formatIndentsByDepth() {
        assertEquals("      c||||[0,0,1,1]|false",
                TreeLine.format(3, "c", "", "", null, 0, 0, 1, 1, false));
    }
}
