package com.restaurant.inventory;

// =====================================================================
// MAIN PROGRAM
// Handles user input/output (the console menus) and calls the classes above.
// =====================================================================
public class Main {
    // Program starts here
    public static void main(String[] args) {
        try {
            InventoryRepository repository = new Database();
            Inventory inventory = new Inventory(repository);
            AuthService authService = AuthService.createDefault();
            ConsoleUI ui = new ConsoleUI(inventory, authService);
            ui.start();
        } catch (DataAccessException e) {
            System.err.println("Startup failed: " + e.getMessage());
            if (e.getCause() != null) {
                System.err.println("Cause: " + e.getCause().getMessage());
            }
        }
    }
}
