package com.restaurant.inventory;

import java.time.LocalDate;

// =====================================================================
// INTERFACE
// An interface is a "contract": any class that implements it MUST
// provide the methods listed here.
// =====================================================================
public interface Expirable {
    int NEAR_EXPIRATION_DAYS = 7;

    enum Status {
        EXPIRED("EXPIRED"),
        NEAR_EXPIRATION("NEAR EXPIRATION"),
        FRESH("NOT EXPIRED");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    Status checkExpiration(LocalDate referenceDate);   // Implementing classes must define this

    default Status checkExpiration() {
        return checkExpiration(LocalDate.now());
    }

    default boolean isExpired(LocalDate referenceDate) {
        return checkExpiration(referenceDate) == Status.EXPIRED;
    }

    default boolean isNearExpiration(LocalDate referenceDate) {
        return checkExpiration(referenceDate) == Status.NEAR_EXPIRATION;
    }
}
