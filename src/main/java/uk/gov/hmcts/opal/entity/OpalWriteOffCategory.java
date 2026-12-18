package uk.gov.hmcts.opal.entity;

import jakarta.persistence.EnumeratedValue;

public enum OpalWriteOffCategory {
    ADMIN("Admin"),
    JUDICIAL("Judicial"),
    SYSTEM("System");

    @EnumeratedValue
    private final String databaseValue;

    OpalWriteOffCategory(String databaseValue) {
        this.databaseValue = databaseValue;
    }
}
