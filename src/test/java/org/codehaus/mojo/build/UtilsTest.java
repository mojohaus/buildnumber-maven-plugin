package org.codehaus.mojo.build;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UtilsTest {

    @Test
    void shouldTreatNullEmptyAndWhiteSpaceAsBlank() {
        assertTrue(Utils.isBlank(null));
        assertTrue(Utils.isBlank(""));
        assertTrue(Utils.isBlank(" \t\n"));
    }

    @Test
    void shouldNotTreatTextAsBlank() {
        assertFalse(Utils.isBlank("a"));
        assertFalse(Utils.isBlank(" a "));
    }
}
