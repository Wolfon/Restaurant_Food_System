package com.restaurant.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceTest {

    @Test
    void authenticatesValidRolesAndRejectsWrongCredentialsOrRole() {
        AuthService auth = AuthService.createDefault();

        assertTrue(auth.authenticate(Administrator.class, "admin", "admin123").isPresent());
        assertTrue(auth.authenticate(Staff.class, "staff", "staff123").isPresent());

        assertTrue(auth.authenticate(Administrator.class, "staff", "staff123").isEmpty());
        assertTrue(auth.authenticate(Staff.class, "admin", "admin123").isEmpty());
        assertTrue(auth.authenticate(Staff.class, "staff", "wrong").isEmpty());
        assertTrue(auth.authenticate(null, null).isEmpty());
        assertTrue(auth.authenticate(" ", "admin123").isEmpty());
    }
}
