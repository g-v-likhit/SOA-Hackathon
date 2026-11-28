package com.healthconnect.practitioner;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DoctorRecommendationTest {

    @Test
    void skinTest() {
        assertEquals("Dermatologist",
            DoctorRecommendation.recommend("skin rash"));
    }

    @Test
    void jointTest() {
        assertEquals("Orthopedic",
            DoctorRecommendation.recommend("knee pain"));
    }

    @Test
    void eyeTest() {
        assertEquals("Ophthalmologist",
            DoctorRecommendation.recommend("eye pain"));
    }

    @Test
    void throatTest() {
        assertEquals("ENT",
            DoctorRecommendation.recommend("throat pain"));
    }

    @Test
    void feverTest() {
        assertEquals("General Medicine",
            DoctorRecommendation.recommend("fever"));
    }
}
