package com.smartrecruit.ai.ml;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextRedactorTest {

    @Test
    void removesNameEmailPhoneAndProfileLinks() {
        String out = TextRedactor.redact("Ahmed Ben Ali\nahmed.benali@gmail.com +216 20 123 456 / 20123456\n"
                + "linkedin.com/in/ahmed https://github.com/ahmed/projet Java Spring Boot", "Ahmed Ben Ali");
        assertFalse(out.contains("Ahmed"));
        assertFalse(out.contains("@gmail"));
        assertFalse(out.contains("123 456"));
        assertFalse(out.contains("20123456"));
        assertFalse(out.contains("linkedin.com"));
        assertTrue(out.contains("Java Spring Boot"));
    }

    @Test
    void keepsDatesAndNumbersNeededForScoring() {
        String text = "Développeur 2019 - 2021 puis 01/2022 - 03/2024 ; Bac+4 ; Janvier 2022 - Présent ; Java 21, PostgreSQL 16";
        assertEquals(text, TextRedactor.redact(text, null));
    }

    @Test
    void nullOrBlankGivesEmptyText() {
        assertEquals("", TextRedactor.redact(null, "X"));
        assertEquals("", TextRedactor.redact("   ", "X"));
    }
}
