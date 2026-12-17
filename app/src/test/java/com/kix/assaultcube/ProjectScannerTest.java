package com.kix.assaultcube;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProjectScannerTest {
    @Test
    public void recognizesNativeSourceAndHeaderFiles() {
        assertTrue(ProjectScanner.isSourceFileName("main.cpp"));
        assertTrue(ProjectScanner.isSourceFileName("GAME.C"));
        assertTrue(ProjectScanner.isSourceFileName("engine.hpp"));
        assertFalse(ProjectScanner.isSourceFileName("map.cfg"));
        assertFalse(ProjectScanner.isSourceFileName("texture.png"));
    }
}
