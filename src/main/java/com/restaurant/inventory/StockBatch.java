package com.restaurant.inventory;

import java.time.LocalDate;
import java.util.Objects;

// =====================================================================
// STOCK BATCH
// One actual DELIVERY of a food: how much, when it arrived, when it
// expires, and WHERE it is stored. "Implements Expirable" means this
// class must provide checkExpiration().
// =====================================================================
public class StockBatch implements Expirable {
    private final int batchID;                      // Unique ID of this delivery
    private final int itemID;                       // Which FoodItem this batch belongs to
    private int quantity;                           // How much is left in this batch
    private final LocalDate dateReceived;           // Day it arrived
    private final LocalDate expirationDate;         // Day it expires
    private StorageLocation storageLocation;        // Where it is kept (the link to location)

    // Constructor: creates a batch
    public StockBatch(int batchID,
                      int itemID,
                      int quantity,
                      LocalDate dateReceived,
                      LocalDate expirationDate,
                      StorageLocation storageLocation) {
        this.batchID = Validation.requirePositive(batchID, "Batch ID");
        this.itemID = Validation.requirePositive(itemID, "Item ID");
        this.quantity = Validation.requireNonNegative(quantity, "Quantity");
        this.dateReceived = Validation.requireNonNull(dateReceived, "Date received");
        this.expirationDate = Validation.requireNonNull(expirationDate, "Expiration date");
        this.storageLocation = Validation.requireNonNull(storageLocation, "Storage location");

        if (this.expirationDate.isBefore(this.dateReceived)) {
            throw new IllegalArgumentException("Expiration date cannot be before received date.");
        }
    }

    // Adds the given amount to the quantity.
    // Pass a NEGATIVE number to subtract (stock-out uses -used).
    public void updateBatchQuantity(int delta) {
        int updated;
        try {
            updated = Math.addExact(this.quantity, delta);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Quantity overflow when updating batch.", e);
        }
        if (updated < 0) {
            throw new IllegalArgumentException(
                    "Batch quantity cannot become negative (current=" + this.quantity + ", delta=" + delta + ").");
        }
        this.quantity = updated;
    }

    public void transferTo(StorageLocation newLocation) {
        this.storageLocation = Validation.requireNonNull(newLocation, "Destination storage location");
    }

    // Required by the Expirable interface.
    @Override
    public Status checkExpiration(LocalDate referenceDate) {
        LocalDate ref = Validation.requireNonNull(referenceDate, "Reference date");
        if (expirationDate.isBefore(ref)) {
            // Expiration date is already past
            return Status.EXPIRED;
        }
        if (!expirationDate.isAfter(ref.plusDays(NEAR_EXPIRATION_DAYS))) {
            // Expires within the next 7 days (including today)
            return Status.NEAR_EXPIRATION;
        }
        return Status.FRESH;
    }

    // Getters
    public int getBatchID() {
        return batchID;
    }

    public int getItemID() {
        return itemID;
    }

    public int getQuantity() {
        return quantity;
    }

    public LocalDate getDateReceived() {
        return dateReceived;
    }

    public LocalDate getExpirationDate() {
        return expirationDate;
    }

    public StorageLocation getStorageLocation() {
        return storageLocation;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof StockBatch that)) {
            return false;
        }
        return batchID == that.batchID;
    }

    @Override
    public int hashCode() {
        return Objects.hash(batchID);
    }

    @Override
    public String toString() {
        return "StockBatch{"
                + "batchID=" + batchID
                + ", itemID=" + itemID
                + ", quantity=" + quantity
                + ", dateReceived=" + dateReceived
                + ", expirationDate=" + expirationDate
                + ", storageLocation=" + storageLocation.getLocationName()
                + '}';
    }
}
