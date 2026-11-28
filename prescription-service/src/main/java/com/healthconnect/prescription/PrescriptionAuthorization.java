package com.healthconnect.prescription;

public interface PrescriptionAuthorization {

    void requireAuthenticated(String authorizationHeader);
}
