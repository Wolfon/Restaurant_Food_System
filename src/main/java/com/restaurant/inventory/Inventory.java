package com.restaurant.inventory;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

// =====================================================================
// INVENTORY
// The "brain" of the system. Holds all food items, batches, and
// locations, and contains the logic to manage them.
// =====================================================================
public class Inventory {

    public record ReportItem(
            FoodItem item,
            int usableStock,
            int expiredStock,
            boolean lowStock) {

        public ReportItem {
            Objects.requireNonNull(item, "Food item cannot be null.");
            if (usableStock < 0 || expiredStock < 0) {
                throw new IllegalArgumentException("Stock counts cannot be negative.");
            }
        }
    }

    public record Report(
            LocalDate generatedDate,
            List<ReportItem> items,
            int totalFoodItems,
            int totalBatches,
            int expiredBatchCount,
            int nearExpirationBatchCount,
            List<StockTransaction.Record> transactions) {

        public Report {
            Objects.requireNonNull(generatedDate, "Generated date cannot be null.");
            items = List.copyOf(Objects.requireNonNull(items, "Report items cannot be null."));
            transactions = List.copyOf(Objects.requireNonNull(transactions, "Transactions cannot be null."));
        }
    }

    private final InventoryRepository repository;
    private final Clock clock;

    // Lists that store all the data while the program runs
    private final List<FoodItem> foodItemList = new ArrayList<>();
    private final List<StockBatch> stockBatchList = new ArrayList<>();
    private final List<StorageLocation> locationList = new ArrayList<>();
    private final List<StockTransaction.Record> transactionHistory = new ArrayList<>();

    // Counters used to auto-generate unique IDs
    private int nextBatchID;
    private int nextTransactionID;

    public Inventory(InventoryRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    // Constructor: runs once at startup. Sets up the database and loads
    // everything that was saved last time into the lists.
    public Inventory(InventoryRepository repository, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "Inventory repository cannot be null.");
        this.clock = Objects.requireNonNull(clock, "Clock cannot be null.");

        this.repository.initialize();
        this.locationList.addAll(this.repository.loadLocations());
        this.foodItemList.addAll(this.repository.loadFoodItems());
        this.stockBatchList.addAll(this.repository.loadBatches(this.locationList));
        this.transactionHistory.addAll(this.repository.loadTransactions());

        // Continue numbering after the biggest saved ID
        this.nextBatchID = this.repository.getMaxBatchId() + 1;
        this.nextTransactionID = this.repository.getMaxTransactionId() + 1;
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    public List<FoodItem> getFoodItemList() {
        return Collections.unmodifiableList(foodItemList);
    }

    public List<StockBatch> getStockBatchList() {
        return Collections.unmodifiableList(stockBatchList);
    }

    public List<StorageLocation> getLocationList() {
        return Collections.unmodifiableList(locationList);
    }

    public List<StockTransaction.Record> getTransactionHistory() {
        return Collections.unmodifiableList(transactionHistory);
    }

    // Searches the list for an item with this ID.
    public Optional<FoodItem> findFoodItem(int id) {
        for (FoodItem item : foodItemList) {
            if (item.getItemID() == id) {
                return Optional.of(item);
            }
        }
        return Optional.empty();
    }

    // Finds a storage location by ID
    public Optional<StorageLocation> findLocation(int id) {
        for (StorageLocation location : locationList) {
            if (location.getLocationID() == id) {
                return Optional.of(location);
            }
        }
        return Optional.empty();
    }

    public Optional<StockBatch> findBatch(int id) {
        for (StockBatch batch : stockBatchList) {
            if (batch.getBatchID() == id) {
                return Optional.of(batch);
            }
        }
        return Optional.empty();
    }

    // Adds a new food item (with validation)
    public void addFoodItem(FoodItem item) throws InvalidOptionException {
        if (item == null) {
            throw new InvalidOptionException("Food item cannot be null.");
        }
        // ID must not already be used
        if (findFoodItem(item.getItemID()).isPresent()) {
            throw new InvalidOptionException("Item ID " + item.getItemID() + " already exists!");
        }
        ensureUniqueItemName(item.getItemName(), -1);

        repository.insertFoodItem(item);   // Save to SQLite
        foodItemList.add(item);
    }

    // Updates an existing food item found by ID
    public void updateFoodItem(int id, String name, String category, String unit, int minimumStock)
            throws InvalidOptionException {
        FoodItem existing = findFoodItem(id)
                .orElseThrow(() -> new InvalidOptionException("Food item ID " + id + " not found!"));

        FoodItem validatedCopy;
        try {
            validatedCopy = new FoodItem(id, name, category, unit, minimumStock);
        } catch (IllegalArgumentException e) {
            throw new InvalidOptionException(e.getMessage());
        }

        ensureUniqueItemName(validatedCopy.getItemName(), id);

        repository.updateFoodItem(validatedCopy);   // Save the changes to SQLite
        existing.updateItem(
                validatedCopy.getItemName(),
                validatedCopy.getCategory(),
                validatedCopy.getUnit(),
                validatedCopy.getMinimumStock());
    }

    // Deletes a food item, but only if no stock of it remains
    public void deleteFoodItem(int id) throws InvalidOptionException {
        FoodItem existing = findFoodItem(id)
                .orElseThrow(() -> new InvalidOptionException("Food item ID " + id + " not found!"));

        // Block deletion if any batch of this item still has quantity
        for (StockBatch batch : stockBatchList) {
            if (batch.getItemID() == id && batch.getQuantity() > 0) {
                throw new InvalidOptionException("Cannot delete item with remaining stock!");
            }
        }

        repository.deleteFoodItem(id);   // Remove from SQLite too
        foodItemList.remove(existing);
        // Also drop this item's leftover (empty) batches from memory
        stockBatchList.removeIf(b -> b.getItemID() == id);
    }

    public void executeTransaction(StockTransaction transaction)
            throws InvalidOptionException, OutOfStockException {
        if (transaction == null) {
            throw new InvalidOptionException("Transaction cannot be null.");
        }
        transaction.processTransaction(this);
    }

    // Validates a batch and, if everything is OK, adds it to the list
    void recordStockIn(StockIn stockIn) throws InvalidOptionException {
        if (stockIn == null) {
            throw new InvalidOptionException("Stock-in transaction cannot be null.");
        }

        StockBatch batch = stockIn.getBatch();
        int itemID = stockIn.getItemID();

        // The food item must exist
        if (findFoodItem(itemID).isEmpty()) {
            throw new InvalidOptionException("Food item ID " + itemID + " not found!");
        }

        StorageLocation canonicalLocation = findLocation(batch.getStorageLocation().getLocationID())
                .orElseThrow(() -> new InvalidOptionException(
                        "Invalid storage location ID " + batch.getStorageLocation().getLocationID() + "!"));

        // Quantity must be positive
        if (batch.getQuantity() < 1) {
            throw new InvalidOptionException("Stock-in quantity must be at least 1.");
        }

        LocalDate currentDate = today();
        // Received date can't be in the future
        if (batch.getDateReceived().isAfter(currentDate)) {
            throw new InvalidOptionException("Received date cannot be in the future!");
        }
        // Don't accept food that is already expired
        if (batch.getExpirationDate().isBefore(currentDate)) {
            throw new InvalidOptionException("Cannot add an already expired batch!");
        }
        // Batch ID must be unique
        if (findBatch(batch.getBatchID()).isPresent()) {
            throw new InvalidOptionException("Batch ID " + batch.getBatchID() + " already exists!");
        }
        ensureUniqueTransactionId(stockIn.getTransactionID());

        if (!batch.getStorageLocation().equals(canonicalLocation)) {
            batch.transferTo(canonicalLocation);
        }

        StockTransaction.Record record = stockIn.toRecord();
        repository.saveStockIn(batch, record);   // Save the new batch and transaction to SQLite
        stockBatchList.add(batch);
        transactionHistory.add(record);
        advanceCountersIfNeeded(batch.getBatchID(), record.transactionID());
    }

    // Removes stock of an item, taking from batches in FIFO or FEFO order
    void recordStockOut(StockOut stockOut)
            throws InvalidOptionException, OutOfStockException {
        if (stockOut == null) {
            throw new InvalidOptionException("Stock-out transaction cannot be null.");
        }

        int itemID = stockOut.getItemID();
        if (findFoodItem(itemID).isEmpty()) {
            throw new InvalidOptionException("Food item ID " + itemID + " not found!");
        }
        ensureUniqueTransactionId(stockOut.getTransactionID());

        // Step 1: collect only usable batches
        // (same item, quantity left, and not expired)
        LocalDate currentDate = today();
        List<StockBatch> usableBatches = new ArrayList<>();
        int available = 0;
        for (StockBatch batch : stockBatchList) {
            if (batch.getItemID() == itemID
                    && batch.getQuantity() > 0
                    && !batch.isExpired(currentDate)) {
                usableBatches.add(batch);
                available += batch.getQuantity();
            }
        }

        // Step 2: check available usable stock before removing anything
        int requested = stockOut.getQuantity();
        if (requested > available) {
            // Not enough stock: stop and report how much is available
            throw new OutOfStockException("Insufficient usable stock! Available: " + available);
        }

        // Step 3: sort the batches
        // FEFO = earliest expiration date first
        // FIFO = earliest received date first
        Comparator<StockBatch> comparator = stockOut.getRotationMethod() == StockTransaction.RotationMethod.FEFO
                ? Comparator.comparing(StockBatch::getExpirationDate)
                        .thenComparing(StockBatch::getDateReceived)
                        .thenComparingInt(StockBatch::getBatchID)
                : Comparator.comparing(StockBatch::getDateReceived)
                        .thenComparing(StockBatch::getExpirationDate)
                        .thenComparingInt(StockBatch::getBatchID);
        usableBatches.sort(comparator);

        // Step 4: remove stock, batch by batch, until the request is met
        Map<Integer, Integer> updatedQuantities = new LinkedHashMap<>();
        List<BatchDeduction> deductions = new ArrayList<>();
        int remaining = requested;

        for (StockBatch batch : usableBatches) {
            if (remaining == 0) {
                break;   // Done; nothing more to remove
            }
            // Take as much as possible from this batch, but no more than needed
            int used = Math.min(remaining, batch.getQuantity());
            int newQuantity = batch.getQuantity() - used;
            updatedQuantities.put(batch.getBatchID(), newQuantity);
            deductions.add(new BatchDeduction(batch, used));
            remaining -= used;
        }

        // Save updated batch quantities and transaction record to SQLite
        StockTransaction.Record record = stockOut.toRecord();
        repository.saveStockOut(updatedQuantities, record);

        for (BatchDeduction deduction : deductions) {
            deduction.batch().updateBatchQuantity(-deduction.used());   // Negative = subtract
        }
        transactionHistory.add(record);
        advanceCountersIfNeeded(0, record.transactionID());
    }

    public void transferBatchLocation(int batchID, int newLocationID) throws InvalidOptionException {
        StockBatch batch = findBatch(batchID)
                .orElseThrow(() -> new InvalidOptionException("Batch ID " + batchID + " not found!"));

        if (batch.getQuantity() <= 0) {
            throw new InvalidOptionException("Cannot transfer an empty batch.");
        }

        StorageLocation destination = findLocation(newLocationID)
                .orElseThrow(() -> new InvalidOptionException("Invalid storage location ID " + newLocationID + "!"));

        if (batch.getStorageLocation().getLocationID() == newLocationID) {
            throw new InvalidOptionException("Batch is already stored in " + destination.getLocationName() + ".");
        }

        repository.updateBatchLocation(batchID, newLocationID);
        batch.transferTo(destination);
    }

    // Returns the total USABLE (non-expired) stock for an item,
    // adding up all of its batches
    public int checkStock(int itemID) {
        LocalDate currentDate = today();
        int total = 0;
        for (StockBatch batch : stockBatchList) {
            if (batch.getItemID() == itemID && !batch.isExpired(currentDate)) {
                total += batch.getQuantity();
            }
        }
        return total;
    }

    public int checkExpiredStock(int itemID) {
        LocalDate currentDate = today();
        int total = 0;
        for (StockBatch batch : stockBatchList) {
            if (batch.getItemID() == itemID && batch.isExpired(currentDate)) {
                total += batch.getQuantity();
            }
        }
        return total;
    }

    // At or below minimum = LOW STOCK
    public boolean isLowStock(FoodItem item) {
        Objects.requireNonNull(item, "Food item cannot be null.");
        return checkStock(item.getItemID()) <= item.getMinimumStock();
    }

    public List<StockBatch> getBatchesByLocation(int locationID) throws InvalidOptionException {
        if (findLocation(locationID).isEmpty()) {
            throw new InvalidOptionException("Storage location ID " + locationID + " not found!");
        }
        List<StockBatch> result = new ArrayList<>();
        for (StockBatch batch : stockBatchList) {
            if (batch.getStorageLocation().getLocationID() == locationID && batch.getQuantity() > 0) {
                result.add(batch);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public List<StockBatch> getExpirationAlerts() {
        LocalDate currentDate = today();
        List<StockBatch> alerts = new ArrayList<>();
        for (StockBatch batch : stockBatchList) {
            if (batch.getQuantity() > 0) {
                Expirable.Status status = batch.checkExpiration(currentDate);
                if (status == Expirable.Status.EXPIRED || status == Expirable.Status.NEAR_EXPIRATION) {
                    alerts.add(batch);
                }
            }
        }
        alerts.sort(Comparator.comparing(StockBatch::getExpirationDate)
                .thenComparingInt(StockBatch::getBatchID));
        return Collections.unmodifiableList(alerts);
    }

    // Builds a summary report of all items and their stock status
    public Report generateReport() {
        LocalDate currentDate = today();
        List<ReportItem> reportItems = new ArrayList<>();
        for (FoodItem item : foodItemList) {
            int usable = checkStock(item.getItemID());
            int expired = checkExpiredStock(item.getItemID());
            reportItems.add(new ReportItem(item, usable, expired, usable <= item.getMinimumStock()));
        }

        int expiredBatches = 0;
        int nearExpirationBatches = 0;
        for (StockBatch batch : stockBatchList) {
            if (batch.getQuantity() <= 0) {
                continue;
            }
            Expirable.Status status = batch.checkExpiration(currentDate);
            if (status == Expirable.Status.EXPIRED) {
                expiredBatches++;
            } else if (status == Expirable.Status.NEAR_EXPIRATION) {
                nearExpirationBatches++;
            }
        }

        return new Report(
                currentDate,
                reportItems,
                foodItemList.size(),
                stockBatchList.size(),
                expiredBatches,
                nearExpirationBatches,
                transactionHistory);
    }

    // Returns the next batch ID, then increases the counter (1, 2, 3, ...)
    public int generateBatchID() {
        return nextBatchID++;
    }

    // Returns the next transaction ID, then increases the counter
    public int generateTransactionID() {
        return nextTransactionID++;
    }

    public Expirable.Status getBatchExpirationStatus(StockBatch batch) {
        Objects.requireNonNull(batch, "Stock batch cannot be null.");
        return batch.checkExpiration(today());
    }

    private void ensureUniqueItemName(String candidateName, int excludedItemId) throws InvalidOptionException {
        for (FoodItem item : foodItemList) {
            if (item.getItemID() != excludedItemId
                    && item.getItemName().equalsIgnoreCase(candidateName)) {
                throw new InvalidOptionException("Food item name '" + candidateName + "' already exists!");
            }
        }
    }

    private void ensureUniqueTransactionId(int transactionID) throws InvalidOptionException {
        for (StockTransaction.Record tx : transactionHistory) {
            if (tx.transactionID() == transactionID) {
                throw new InvalidOptionException("Transaction ID " + transactionID + " already exists!");
            }
        }
    }

    private void advanceCountersIfNeeded(int batchID, int transactionID) {
        if (batchID >= nextBatchID) {
            nextBatchID = batchID + 1;
        }
        if (transactionID >= nextTransactionID) {
            nextTransactionID = transactionID + 1;
        }
    }

    private record BatchDeduction(StockBatch batch, int used) {
    }
}
