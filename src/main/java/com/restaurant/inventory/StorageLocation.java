package com.restaurant.inventory;

import java.util.Objects;

// =====================================================================
// STORAGE LOCATION
// WHERE food is kept (e.g., Refrigerator, Freezer, Dry Storage).
// =====================================================================
public class StorageLocation {
    private final int locationID;        // Unique number of the location
    private String locationName;         // Example: "Freezer"
    private String storageType;          // Example: "Frozen Storage"

    // Constructor: sets the values when a new location is created
    public StorageLocation(int locationID, String locationName, String storageType) {
        this.locationID = Validation.requirePositive(locationID, "Location ID");
        this.locationName = Validation.requireNonBlank(locationName, "Location name");
        this.storageType = Validation.requireNonBlank(storageType, "Storage type");
    }

    public void updateLocation(String locationName, String storageType) {
        String cleanName = Validation.requireNonBlank(locationName, "Location name");
        String cleanType = Validation.requireNonBlank(storageType, "Storage type");
        this.locationName = cleanName;
        this.storageType = cleanType;
    }

    // Formats the location like: "2. Freezer - Frozen Storage"
    public String formatSummary() {
        return locationID + ". " + locationName + " - " + storageType;
    }

    // Getters: let other classes read the private fields
    public int getLocationID() {
        return locationID;
    }

    public String getLocationName() {
        return locationName;
    }

    public String getStorageType() {
        return storageType;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof StorageLocation that)) {
            return false;
        }
        return locationID == that.locationID;
    }

    @Override
    public int hashCode() {
        return Objects.hash(locationID);
    }

    @Override
    public String toString() {
        return formatSummary();
    }
}
