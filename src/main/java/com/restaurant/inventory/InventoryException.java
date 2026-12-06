package com.restaurant.inventory;

// =====================================================================
// CUSTOM EXCEPTIONS
// Our own error types, so we can throw meaningful errors that the
// menus catch and display as "Error: ..."
// =====================================================================

public class InventoryException extends Exception {
    public InventoryException(String message) {
        super(message);
    }

    public InventoryException(String message, Throwable cause) {
        super(message, cause);
    }
}

// Thrown for any invalid input or invalid action
class InvalidOptionException extends InventoryException {
    InvalidOptionException(String message) {
        super(message);
    }
}

// Thrown when there isn't enough usable stock to remove
class OutOfStockException extends InventoryException {
    OutOfStockException(String message) {
        super(message);   // Pass the message to the parent Exception class
    }
}

class DataAccessException extends RuntimeException {
    DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
