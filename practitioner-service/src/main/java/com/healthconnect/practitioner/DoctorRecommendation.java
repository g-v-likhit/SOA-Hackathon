package com.healthconnect.practitioner;

import java.util.Locale;

public class DoctorRecommendation {

    public static String recommend(String symptoms) {
        String s = symptoms.toLowerCase(Locale.ROOT);

        if (s.matches(".*(skin|rash|acne|itching).*"))
            return "Dermatologist";

        if (s.matches(".*(joint|knee|bone|back pain).*"))
            return "Orthopedic";

        if (s.matches(".*(eye|vision).*"))
            return "Ophthalmologist";

        if (s.matches(".*(ear|nose|throat).*"))
            return "ENT";

        return "General Medicine";
    }
}
