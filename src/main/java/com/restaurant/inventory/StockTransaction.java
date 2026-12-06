package com.restaurant.inventory;

import java.time.LocalDate;

// =====================================================================
// ABSTRACTION: StockTransaction
// An abstract class can't be created directly. It is a template for
// StockIn and StockOut, holding what they have in common.
// =====================================================================
public abstract class StockTransaction {

    public enum Type {
        STOCK_IN,
        STOCK_OUT
    }

    public enum RotationMethod {
        FIFO("First In, First Out"),
        FEFO("First Expired, First Out");

        private final String description;

        RotationMethod(String description) {
            this.description = description;
        }

        public String getDescription() {
            return description;
        }
    }

    public record Record(
            int transactionID,
            Type transactionType,
            LocalDate date,
            int quantity,
            int itemID,
            int batchID) {

        public Record {
            Validation.requirePositive(transactionID, "Transaction ID");
            Validation.requireNonNull(transactionType, "Transaction type");
            Validation.requireNonNull(date, "Transaction date");
            Validation.requirePositive(quantity, "Quantity");
            Validation.requirePositive(itemID, "Item ID");
            Validation.requireNonNegative(batchID, "Batch ID");
        }
    }

    private final int transactionID;
    private final LocalDate date;
    private final int quantity;
    private final int itemID;
    private final int batchID;

    protected StockTransaction(int transactionID,
                               LocalDate date,
                               int quantity,
                               int itemID,
                               int batchID) {
        this.transactionID = Validation.requirePositive(transactionID, "Transaction ID");
        this.date = Validation.requireNonNull(date, "Transaction date");
        this.quantity = Validation.requirePositive(quantity, "Quantity");
        this.itemID = Validation.requirePositive(itemID, "Item ID");
        this.batchID = Validation.requireNonNegative(batchID, "Batch ID");
    }

    public abstract Type getTransactionType();

    // Abstract method: has no body here. Each child class MUST
    // write its own version (this is what enables polymorphism).
    public abstract void processTransaction(Inventory inventory)
            throws InvalidOptionException, OutOfStockException;

    public Record toRecord() {
        return new Record(
                transactionID,
                getTransactionType(),
                date,
                quantity,
                itemID,
                batchID);
    }

    public int getTransactionID() {
        return transactionID;
    }

    public LocalDate getDate() {
        return date;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getItemID() {
        return itemID;
    }

    public int getBatchID() {
        return batchID;
    }
}

// =====================================================================
// INHERITANCE: StockIn (receiving new stock)
// "extends" means StockIn inherits everything from StockTransaction.
// =====================================================================
class StockIn extends StockTransaction {
    private final StockBatch batch;   // The new batch being added

    StockIn(int transactionID,
            LocalDate date,
            int quantity,
            int itemID,
            int batchID,
            StockBatch batch) {
        // super(...) calls the parent constructor to fill the shared fields
        super(transactionID, date, quantity, itemID, batchID);
        this.batch = Validation.requireNonNull(batch, "Stock batch");

        if (batch.getItemID() != itemID) {
            throw new IllegalArgumentException("Batch item ID does not match StockIn item ID.");
        }
        if (batch.getBatchID() != batchID) {
            throw new IllegalArgumentException("Batch ID does not match StockIn batch ID.");
        }
        if (batch.getQuantity() != quantity) {
            throw new IllegalArgumentException("Batch quantity does not match StockIn quantity.");
        }
    }

    StockBatch getBatch() {
        return batch;
    }

    @Override
    public Type getTransactionType() {
        return Type.STOCK_IN;
    }

    // Stock-in version of processTransaction: adds the batch to inventory
    @Override
    public void processTransaction(Inventory inventory) throws InvalidOptionException {
        Validation.requireNonNull(inventory, "Inventory").recordStockIn(this);
    }
}

// =====================================================================
// INHERITANCE: StockOut (using/removing stock)
// =====================================================================
class StockOut extends StockTransaction {
    private final RotationMethod rotationMethod;

    StockOut(int transactionID,
             LocalDate date,
             int quantity,
             int itemID,
             int batchID,
             RotationMethod rotationMethod) {
        super(transactionID, date, quantity, itemID, batchID);
        this.rotationMethod = Validation.requireNonNull(rotationMethod, "Rotation method");
    }

    RotationMethod getRotationMethod() {
        return rotationMethod;
    }

    @Override
    public Type getTransactionType() {
        return Type.STOCK_OUT;
    }

    // Stock-out version of processTransaction: removes stock from batches
    @Override
    public void processTransaction(Inventory inventory)
            throws InvalidOptionException, OutOfStockException {
        Validation.requireNonNull(inventory, "Inventory").recordStockOut(this);
    }
}
