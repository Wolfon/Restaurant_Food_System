package com.restaurant.inventory;

import org.jline.terminal.Attributes;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.NonBlockingReader;

import java.io.Console;
import java.io.IOException;
import java.io.PrintStream;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Scanner;

public class ConsoleUI {
    private static final int RECENT_TRANSACTION_LIMIT = 15;
    private static final int MIN_HEADER_WIDTH = 58;

    private final Inventory inventory;
    private final AuthService authService;
    private final Scanner scanner;
    private final PrintStream out;
    private final boolean interactiveTerminal;

    public ConsoleUI(Inventory inventory, AuthService authService) {
        this(inventory, authService, new Scanner(System.in), System.out, true);
    }

    public ConsoleUI(Inventory inventory, AuthService authService, Scanner scanner, PrintStream out) {
        this(inventory, authService, scanner, out, false);
    }

    private ConsoleUI(Inventory inventory,
                      AuthService authService,
                      Scanner scanner,
                      PrintStream out,
                      boolean interactiveTerminal) {
        this.inventory = Objects.requireNonNull(inventory, "Inventory cannot be null.");
        this.authService = Objects.requireNonNull(authService, "AuthService cannot be null.");
        this.scanner = Objects.requireNonNull(scanner, "Scanner cannot be null.");
        this.out = Objects.requireNonNull(out, "PrintStream cannot be null.");
        this.interactiveTerminal = interactiveTerminal;
    }

    public void start() {
        // Main menu loop: repeats until the user chooses 0 (Exit)
        boolean running = true;
        while (running) {
            clearScreen();
            printHeader("RESTAURANT FOOD INVENTORY SYSTEM");
            out.println("1. Administrator Login");
            out.println("2. Inventory Staff Login");
            out.println("0. Exit System");
            out.println();

            try {
                int choice = readInt("Choose your role: ");
                // Exit option
                if (choice == 0) {
                    clearScreen();
                    printHeader("RESTAURANT FOOD INVENTORY SYSTEM");
                    out.println("Thank you for using the system!");
                    running = false;
                    continue;   // Skip the rest and end the loop
                }

                Class<? extends User> expectedRole = switch (choice) {
                    case 1 -> Administrator.class;
                    case 2 -> Staff.class;
                    default -> throw new InvalidOptionException("Invalid login option!");
                };

                // Ask for login details
                String username = readLine("Username: ");
                String password = readPassword("Password: ");

                Optional<User> authenticated = authService.authenticate(expectedRole, username, password);
                if (authenticated.isPresent()) {
                    runUserSession(authenticated.get());
                } else {
                    out.println("Invalid credentials for selected role!");
                    pauseForEnter();
                }
            } catch (EndOfInputException e) {
                out.println("\nInput stream closed. Exiting system.");
                running = false;
            } catch (InventoryException | IllegalArgumentException e) {
                // Show the error and loop back to the menu (program keeps running)
                out.println("Error: " + e.getMessage());
                pauseOnError();
            } catch (DataAccessException e) {
                out.println("Database error: " + e.getMessage());
                pauseOnError();
            }
        }
    }

    // Menu loop for the logged-in user. Repeats until they choose 0 (Logout).
    private void runUserSession(User user) {
        List<User.MenuAction> actions = user.getAllowedActions();
        boolean loggedIn = true;

        while (loggedIn) {
            clearScreen();
            printHeader(user.getRoleName().toUpperCase() + " MENU | " + user.getName());
            for (int i = 0; i < actions.size(); i++) {
                out.println((i + 1) + ". " + actions.get(i).getLabel());
            }
            out.println("0. Logout");
            out.println();

            try {
                int choice = readInt("Choose an option: ");
                if (choice == 0) {
                    out.println("Logged out successfully!");
                    pauseForEnter();
                    loggedIn = false;   // Ends the while loop
                    continue;
                }
                if (choice < 1 || choice > actions.size()) {
                    throw new InvalidOptionException("Invalid option!");
                }
                User.MenuAction action = actions.get(choice - 1);
                if (action == User.MenuAction.VIEW_STORAGE_LOCATIONS) {
                    handleViewStorageLocations(user);
                } else {
                    clearScreen();
                    executeAction(action);
                    pauseForEnter();
                }
            } catch (EndOfInputException e) {
                out.println("\nInput stream closed. Logging out.");
                loggedIn = false;
            } catch (InventoryException | IllegalArgumentException e) {
                // Show the error and loop back to the menu (program keeps running)
                out.println("Error: " + e.getMessage());
                pauseOnError();
            } catch (DataAccessException e) {
                out.println("Database error: " + e.getMessage());
                pauseOnError();
            }
        }
    }

    // Run the action that matches the chosen option
    private void executeAction(User.MenuAction action) throws InventoryException {
        switch (action) {
            case ADD_FOOD_ITEM -> handleAddFoodItem();
            case UPDATE_FOOD_ITEM -> handleUpdateFoodItem();
            case DELETE_FOOD_ITEM -> handleDeleteFoodItem();
            case RECORD_STOCK_IN -> handleStockIn();
            case RECORD_STOCK_OUT -> handleStockOut();
            case VIEW_INVENTORY -> displayInventory();
            case VIEW_STOCK_BATCHES -> displayBatches();
            case VIEW_EXPIRATION_ALERTS -> displayExpirationAlerts();
            case TRANSFER_BATCH_LOCATION -> handleTransferBatchLocation();
            case GENERATE_REPORT -> displayReport();
            case VIEW_STORAGE_LOCATIONS -> { }
        }
    }

    // ADMIN: Add a new food item (the definition only, no stock yet)
    private void handleAddFoodItem() throws InvalidOptionException {
        printHeader("ADD FOOD ITEM");
        // Ask for each detail
        int id = readInt("Enter Item ID: ");
        String name = readLine("Enter Food Name: ");
        String category = readLine("Enter Category: ");
        // The unit is the measurement type (kg, liters, pieces), not an amount.
        String unit = readLine("Enter Unit of Measurement only (e.g., kg, liters, pieces; quantity is added via Stock-In): ");
        int minimum = readInt("Enter Minimum Stock: ");

        FoodItem item = new FoodItem(id, name, category, unit, minimum);
        inventory.addFoodItem(item);
        out.println("\n" + item.getItemName() + " successfully added! (Stock starts at 0 "
                + item.getUnit() + "; record deliveries via Inventory Staff > Record Stock-In)");
    }

    // ADMIN: Update an existing food item
    private void handleUpdateFoodItem() throws InvalidOptionException {
        printHeader("UPDATE FOOD ITEM");
        showFoodItemsSummary();   // Show items so the admin can choose an ID
        if (inventory.getFoodItemList().isEmpty()) {
            return;
        }

        int id = readInt("\nEnter Item ID to update: ");
        FoodItem existing = inventory.findFoodItem(id)
                .orElseThrow(() -> new InvalidOptionException("Food item ID " + id + " not found!"));

        out.println("Updating: " + existing.getItemName() + " (" + existing.getCategory() + ", " + existing.getUnit() + ")");
        String name = readLine("New Food Name: ");
        String category = readLine("New Category: ");
        String unit = readLine("New Unit of Measurement (e.g., kg, liters, pieces): ");
        int minimum = readInt("New Minimum Stock: ");

        inventory.updateFoodItem(id, name, category, unit, minimum);
        out.println("\nFood item updated successfully!");
    }

    // ADMIN: Delete a food item
    private void handleDeleteFoodItem() throws InvalidOptionException {
        printHeader("DELETE FOOD ITEM");
        showFoodItemsSummary();
        if (inventory.getFoodItemList().isEmpty()) {
            return;
        }

        int id = readInt("\nEnter Item ID to delete: ");
        FoodItem existing = inventory.findFoodItem(id)
                .orElseThrow(() -> new InvalidOptionException("Food item ID " + id + " not found!"));

        inventory.deleteFoodItem(id);
        out.println("\n" + existing.getItemName() + " deleted.");
    }

    // STAFF: Stock-In. Record a new delivery. This is where quantity,
    // expiration date, and storage location are entered.
    private void handleStockIn() throws InventoryException {
        printHeader("STOCK IN");
        showFoodItemsSummary();
        if (inventory.getFoodItemList().isEmpty()) {
            return;
        }

        int itemID = readInt("\nEnter Food Item ID: ");
        // The food item must already exist (added by the admin)
        FoodItem item = inventory.findFoodItem(itemID)
                .orElseThrow(() -> new InvalidOptionException("Food item ID " + itemID + " not found!"));

        // This is the real amount received (in the item's unit)
        int quantity = readInt("Enter Quantity Received (" + item.getUnit() + "): ");
        if (quantity < 1) {
            throw new InvalidOptionException("Quantity must be at least 1!");
        }

        // Received date is automatically today
        LocalDate receivedDate = LocalDate.now();
        LocalDate expiration = readDate("Enter Expiration Date (YYYY-MM-DD): ");
        if (expiration.isBefore(receivedDate)) {
            throw new InvalidOptionException("Expiration date cannot be before today!");
        }

        // Show locations and let staff pick where the batch will be stored
        out.println();
        displayLocationsTable();
        int locationID = readInt("\nChoose Storage Location ID: ");
        StorageLocation location = inventory.findLocation(locationID)
                .orElseThrow(() -> new InvalidOptionException("Invalid storage location!"));

        // Generate unique IDs for the new batch and transaction
        int batchID = inventory.generateBatchID();
        int transactionID = inventory.generateTransactionID();
        // Create the batch (this links the food, quantity, dates, and location)
        StockBatch batch = new StockBatch(batchID, itemID, quantity, receivedDate, expiration, location);
        // Wrap it in a StockIn transaction and process it
        StockIn stockIn = new StockIn(transactionID, receivedDate, quantity, itemID, batchID, batch);

        inventory.executeTransaction(stockIn);
        out.println("\nStock-in transaction recorded!");
        out.println("Batch ID: " + batchID);
        out.println("New Total Usable Stock: " + inventory.checkStock(itemID) + " " + item.getUnit());
    }

    // STAFF: Stock-Out. Record ingredients used.
    private void handleStockOut() throws InventoryException {
        printHeader("STOCK OUT");
        showFoodItemsSummary();
        if (inventory.getFoodItemList().isEmpty()) {
            return;
        }

        int itemID = readInt("\nEnter Food Item ID: ");
        FoodItem item = inventory.findFoodItem(itemID)
                .orElseThrow(() -> new InvalidOptionException("Food item ID " + itemID + " not found!"));

        int quantity = readInt("Enter Quantity Used (" + item.getUnit() + "): ");
        if (quantity < 1) {
            throw new InvalidOptionException("Quantity must be at least 1!");
        }

        // Let staff choose which batches are used first
        out.println("\nChoose Stock Rotation Method:");
        out.println("1. FIFO (" + StockTransaction.RotationMethod.FIFO.getDescription() + ")");
        out.println("2. FEFO (" + StockTransaction.RotationMethod.FEFO.getDescription() + ")");
        int methodChoice = readInt("Choose: ");

        StockTransaction.RotationMethod method = switch (methodChoice) {
            case 1 -> StockTransaction.RotationMethod.FIFO;
            case 2 -> StockTransaction.RotationMethod.FEFO;
            default -> throw new InvalidOptionException("Invalid rotation method!");
        };

        // The batch ID is 0 because batches are chosen automatically.
        StockOut stockOut = new StockOut(
                inventory.generateTransactionID(),
                LocalDate.now(),
                quantity,
                itemID,
                0,
                method);

        inventory.executeTransaction(stockOut);
        out.println("\nStock-out transaction recorded!");
        out.println("Remaining Usable Stock: " + inventory.checkStock(itemID) + " " + item.getUnit());
    }

    // Lets the user pick a storage location and view the foods inside it.
    private void handleViewStorageLocations(User user) throws InvalidOptionException {
        boolean selecting = true;
        while (selecting) {
            clearScreen();
            printHeader("STORAGE LOCATIONS");
            displayLocationsTable();
            out.println("\n0. Back to " + user.getRoleName() + " Menu");

            int choice = readInt("\nChoose Storage Location: ");
            // 0 = go back to the previous menu
            if (choice == 0) {
                selecting = false;
                continue;
            }

            Optional<StorageLocation> location = inventory.findLocation(choice);
            if (location.isEmpty()) {
                out.println("Invalid storage location! Please try again.");
                pauseForEnter();
                continue;
            }

            // Show the chosen location and the foods stored in it
            StorageLocation selected = location.get();
            clearScreen();
            printHeader("FOODS IN " + selected.getLocationName().toUpperCase(Locale.ROOT));
            List<StockBatch> batches = inventory.getBatchesByLocation(choice);
            if (batches.isEmpty()) {
                out.println("No food items stored in this location.");
            } else {
                printBatchesTable(batches, false);
            }
            pauseForEnter();
        }
    }

    private void handleTransferBatchLocation() throws InvalidOptionException {
        printHeader("TRANSFER BATCH LOCATION");
        List<StockBatch> nonEmptyBatches = inventory.getStockBatchList().stream()
                .filter(b -> b.getQuantity() > 0)
                .toList();

        if (nonEmptyBatches.isEmpty()) {
            out.println("No active stock batches available to transfer.");
            return;
        }

        printBatchesTable(nonEmptyBatches, true);

        int batchID = readInt("\nEnter Batch ID to transfer: ");
        StockBatch batch = inventory.findBatch(batchID)
                .orElseThrow(() -> new InvalidOptionException("Batch ID " + batchID + " not found!"));
        if (batch.getQuantity() <= 0) {
            throw new InvalidOptionException("Cannot transfer an empty batch.");
        }

        out.println();
        displayLocationsTable();
        int newLocationID = readInt("\nChoose Destination Storage Location ID: ");
        inventory.transferBatchLocation(batchID, newLocationID);

        String newLocationName = inventory.findLocation(newLocationID)
                .map(StorageLocation::getLocationName)
                .orElse("Unknown");
        out.println("\nBatch " + batchID + " transferred to " + newLocationName + "!");
    }

    // Prints a short list of food items (ID, name, stock)
    // so the user can pick an ID
    private void showFoodItemsSummary() {
        List<FoodItem> items = inventory.getFoodItemList();
        if (items.isEmpty()) {
            out.println("No food items available.");
            return;
        }
        String rule = "+------+----------------------+--------------+--------------+------------+";
        out.println(rule);
        out.printf("| %-4s | %-20s | %-12s | %-12s | %-10s |%n", "ID", "Name", "Category", "Usable Stock", "Unit");
        out.println(rule);
        for (FoodItem item : items) {
            out.printf("| %-4d | %-20s | %-12s | %-12d | %-10s |%n",
                    item.getItemID(),
                    truncate(item.getItemName(), 20),
                    truncate(item.getCategory(), 12),
                    inventory.checkStock(item.getItemID()),
                    truncate(item.getUnit(), 10));
        }
        out.println(rule);
    }

    // Shows every food item with its available stock and status
    private void displayInventory() {
        printHeader("FOOD INVENTORY");
        List<FoodItem> items = inventory.getFoodItemList();
        if (items.isEmpty()) {
            out.println("No food items available.");
            return;   // Stop the method early
        }

        String rule = "+------+--------------------+--------------+--------------+---------+-------+------------+------------+";
        out.println(rule);
        out.printf("| %-4s | %-18s | %-12s | %-12s | %-7s | %-5s | %-10s | %-10s |%n",
                "ID", "Name", "Category", "Usable Stock", "Expired", "Min", "Unit", "Status");
        out.println(rule);
        for (FoodItem item : items) {
            int usable = inventory.checkStock(item.getItemID());
            int expired = inventory.checkExpiredStock(item.getItemID());
            String status = inventory.isLowStock(item) ? "LOW STOCK" : "NORMAL";
            out.printf("| %-4d | %-18s | %-12s | %-12d | %-7d | %-5d | %-10s | %-10s |%n",
                    item.getItemID(),
                    truncate(item.getItemName(), 18),
                    truncate(item.getCategory(), 12),
                    usable,
                    expired,
                    item.getMinimumStock(),
                    truncate(item.getUnit(), 10),
                    status);
        }
        out.println(rule);
    }

    // Shows every stock batch (each delivery) with its details
    private void displayBatches() {
        printHeader("STOCK BATCHES");
        List<StockBatch> batches = inventory.getStockBatchList();
        if (batches.isEmpty()) {
            out.println("No stock batches available.");
            return;
        }
        printBatchesTable(batches, true);
    }

    private void displayExpirationAlerts() {
        printHeader("EXPIRATION ALERTS");
        List<StockBatch> alerts = inventory.getExpirationAlerts();
        if (alerts.isEmpty()) {
            out.println("No expired or near-expiration batches.");
            return;
        }
        printBatchesTable(alerts, true);
    }

    private void printBatchesTable(List<StockBatch> batches, boolean includeLocation) {
        String rule = includeLocation
                ? "+-------+------------------+------------+------------+------------+--------------+---------------+"
                : "+-------+------------------+------------+------------+------------+---------------+";
        out.println(rule);
        if (includeLocation) {
            out.printf("| %-5s | %-16s | %-10s | %-10s | %-10s | %-12s | %-13s |%n",
                    "Batch", "Food Item", "Qty", "Received", "Expires", "Location", "Status");
        } else {
            out.printf("| %-5s | %-16s | %-10s | %-10s | %-10s | %-13s |%n",
                    "Batch", "Food Item", "Qty", "Received", "Expires", "Status");
        }
        out.println(rule);

        for (StockBatch batch : batches) {
            // Look up the food's name using the batch's item ID
            Optional<FoodItem> itemOpt = inventory.findFoodItem(batch.getItemID());
            String foodName = itemOpt.map(FoodItem::getItemName).orElse("Unknown");
            String unit = itemOpt.map(FoodItem::getUnit).orElse("");
            String qtyText = batch.getQuantity() + (unit.isEmpty() ? "" : " " + unit);
            Expirable.Status status = inventory.getBatchExpirationStatus(batch);

            if (includeLocation) {
                out.printf("| %-5d | %-16s | %-10s | %-10s | %-10s | %-12s | %-13s |%n",
                        batch.getBatchID(),
                        truncate(foodName, 16),
                        truncate(qtyText, 10),
                        batch.getDateReceived(),
                        batch.getExpirationDate(),
                        truncate(batch.getStorageLocation().getLocationName(), 12),
                        status.getLabel());
            } else {
                out.printf("| %-5d | %-16s | %-10s | %-10s | %-10s | %-13s |%n",
                        batch.getBatchID(),
                        truncate(foodName, 16),
                        truncate(qtyText, 10),
                        batch.getDateReceived(),
                        batch.getExpirationDate(),
                        status.getLabel());
            }
        }
        out.println(rule);
    }

    // Prints all storage locations
    private void displayLocationsTable() {
        String rule = "+------+--------------------+----------------------+";
        out.println(rule);
        out.printf("| %-4s | %-18s | %-20s |%n", "ID", "Location Name", "Storage Type");
        out.println(rule);
        for (StorageLocation location : inventory.getLocationList()) {
            out.printf("| %-4d | %-18s | %-20s |%n",
                    location.getLocationID(),
                    truncate(location.getLocationName(), 18),
                    truncate(location.getStorageType(), 20));
        }
        out.println(rule);
    }

    // Prints a summary report of all items and their stock status
    private void displayReport() {
        Inventory.Report report = inventory.generateReport();
        printHeader("INVENTORY REPORT (" + report.generatedDate() + ")");

        if (report.items().isEmpty()) {
            out.println("No food items recorded.");
        } else {
            String rule = "+------+--------------------+--------------+---------+-------+------------+------------+";
            out.println(rule);
            out.printf("| %-4s | %-18s | %-12s | %-7s | %-5s | %-10s | %-10s |%n",
                    "ID", "Food Item", "Usable Stock", "Expired", "Min", "Unit", "Status");
            out.println(rule);
            for (Inventory.ReportItem row : report.items()) {
                FoodItem item = row.item();
                out.printf("| %-4d | %-18s | %-12d | %-7d | %-5d | %-10s | %-10s |%n",
                        item.getItemID(),
                        truncate(item.getItemName(), 18),
                        row.usableStock(),
                        row.expiredStock(),
                        item.getMinimumStock(),
                        truncate(item.getUnit(), 10),
                        row.lowStock() ? "LOW STOCK" : "NORMAL");
            }
            out.println(rule);
        }

        // Totals at the bottom of the report
        out.println("\n--- Summary ---");
        out.println("Total Food Items: " + report.totalFoodItems());
        out.println("Total Stock Batches: " + report.totalBatches());
        out.println("Active Expired Batches: " + report.expiredBatchCount());
        out.println("Near-Expiration Batches (<= 7 days): " + report.nearExpirationBatchCount());
        out.println("Total Recorded Transactions: " + report.transactions().size());

        List<StockTransaction.Record> transactions = report.transactions();
        if (!transactions.isEmpty()) {
            out.println("\n--- Recent Transactions ---");
            String txRule = "+------+------------+-----------+------------------+----------+-------+";
            out.println(txRule);
            out.printf("| %-4s | %-10s | %-9s | %-16s | %-8s | %-5s |%n",
                    "ID", "Date", "Type", "Food Item", "Qty", "Batch");
            out.println(txRule);
            int start = Math.max(0, transactions.size() - RECENT_TRANSACTION_LIMIT);
            for (int i = start; i < transactions.size(); i++) {
                StockTransaction.Record tx = transactions.get(i);
                String itemName = inventory.findFoodItem(tx.itemID())
                        .map(FoodItem::getItemName)
                        .orElse("Item#" + tx.itemID());
                String batchCol = tx.batchID() > 0 ? "#" + tx.batchID() : "-";
                out.printf("| %-4d | %-10s | %-9s | %-16s | %-8d | %-5s |%n",
                        tx.transactionID(),
                        tx.date(),
                        tx.transactionType(),
                        truncate(itemName, 16),
                        tx.quantity(),
                        batchCol);
            }
            out.println(txRule);
        }
    }

    private void printHeader(String title) {
        int innerWidth = Math.max(MIN_HEADER_WIDTH, title.length() + 4);
        String border = "+" + "-".repeat(innerWidth) + "+";
        int padding = innerWidth - 2 - title.length();
        out.println(border);
        out.println("| " + title + " ".repeat(Math.max(0, padding)) + " |");
        out.println(border);
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLen) {
            return value;
        }
        if (maxLen <= 3) {
            return value.substring(0, maxLen);
        }
        return value.substring(0, maxLen - 3) + "...";
    }

    private void clearScreen() {
        if (!interactiveTerminal) {
            return;
        }
        Console console = System.console();
        if (console != null) {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            try {
                ProcessBuilder pb = os.contains("win")
                        ? new ProcessBuilder("cmd", "/c", "cls")
                        : new ProcessBuilder("clear");
                int exitCode = pb.inheritIO().start().waitFor();
                if (exitCode == 0) {
                    return;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) {
            }
        }
        out.print("\033[H\033[2J\033[3J");
        out.flush();
    }

    private void pauseForEnter() {
        out.print("\nPress Enter to continue...");
        out.flush();
        if (!scanner.hasNextLine()) {
            throw new EndOfInputException();
        }
        try {
            scanner.nextLine();
        } catch (NoSuchElementException e) {
            throw new EndOfInputException();
        }
    }

    private void pauseOnError() {
        if (!scanner.hasNextLine()) {
            return;
        }
        pauseForEnter();
    }

    // Prompts the user and reads a whole number.
    // If the input isn't a number, throws an InvalidOptionException
    // instead of crashing the program.
    private int readInt(String prompt) throws InvalidOptionException {
        String raw = readLine(prompt).trim();
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw new InvalidOptionException("Please enter a valid number!");
        }
    }

    // Convert the typed text into a date; wrong format = error
    private LocalDate readDate(String prompt) throws InvalidOptionException {
        String raw = readLine(prompt).trim();
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException e) {
            throw new InvalidOptionException("Invalid date format! Use YYYY-MM-DD.");
        }
    }

    private String readPassword(String prompt) {
        if (interactiveTerminal && System.console() != null) {
            try (Terminal terminal = TerminalBuilder.builder()
                    .system(true)
                    .jni(true)
                    .dumb(false)
                    .build()) {
                Attributes saved = terminal.enterRawMode();
                try {
                    out.print(prompt);
                    out.flush();
                    return readMaskedChars(terminal.reader(), out);
                } finally {
                    terminal.setAttributes(saved);
                }
            } catch (IOException e) {
                Console console = System.console();
                if (console != null) {
                    char[] chars = console.readPassword("%s", prompt);
                    if (chars == null) {
                        throw new EndOfInputException();
                    }
                    String password = new String(chars);
                    Arrays.fill(chars, '\0');
                    return password;
                }
            }
        }
        return readLine(prompt);
    }

    static String readMaskedChars(NonBlockingReader reader, PrintStream out) throws IOException {
        StringBuilder buffer = new StringBuilder();
        try {
            while (true) {
                int ch = reader.read();
                if (ch == -1 || ch == 3 || ch == 4) {
                    out.println();
                    out.flush();
                    throw new EndOfInputException();
                }
                if (ch == '\r' || ch == '\n') {
                    out.println();
                    out.flush();
                    break;
                }
                if (ch == '\b' || ch == 127) {
                    if (buffer.length() > 0) {
                        buffer.deleteCharAt(buffer.length() - 1);
                        out.print("\b \b");
                        out.flush();
                    }
                    continue;
                }
                if (ch == 27) {
                    while (reader.read(15L) >= 0) {
                    }
                    continue;
                }
                if (ch >= 32) {
                    buffer.append((char) ch);
                    out.print('*');
                    out.flush();
                }
            }
            return buffer.toString();
        } finally {
            buffer.setLength(0);
        }
    }

    private String readLine(String prompt) {
        out.print(prompt);
        out.flush();
        if (!scanner.hasNextLine()) {
            throw new EndOfInputException();
        }
        try {
            return scanner.nextLine();
        } catch (NoSuchElementException e) {
            throw new EndOfInputException();
        }
    }

    static final class EndOfInputException extends RuntimeException {
    }
}
