package com.restaurant.inventory;

import java.util.Objects;

final class Validation {
    private Validation() {
    }

    static int requirePositive(int value, String fieldName) {
        if (value <= 0) {
            throw new IllegalArgumentException(fieldName + " must be greater than 0.");
        }
        return value;
    }

    static int requireNonNegative(int value, String fieldName) {
        if (value < 0) {
            throw new IllegalArgumentException(fieldName + " cannot be negative.");
        }
        return value;
    }

    static String requireNonBlank(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " cannot be blank.");
        }
        return value.trim();
    }

    static String requireValidUnit(String value) {
        String clean = requireNonBlank(value, "Unit");
        if (!clean.matches("[A-Za-z][A-Za-z ./-]*")) {
            throw new IllegalArgumentException(
                    "Unit must be a measurement label only without numbers (e.g., kg, liters, pieces). "
                            + "Enter stock quantities via Staff > Record Stock-In.");
        }
        return clean;
    }

    static <T> T requireNonNull(T value, String fieldName) {
        return Objects.requireNonNull(value, fieldName + " cannot be null.");
    }
}
