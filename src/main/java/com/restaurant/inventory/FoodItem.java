package com.restaurant.inventory;

import java.util.Objects;

// =====================================================================
// FOOD ITEM
// The DEFINITION of a food (what it is). It does NOT hold quantity or
// location. Quantity and location belong to StockBatch.
// =====================================================================
public class FoodItem {
    private final int itemID;         // Unique ID of the food
    private String itemName;          // Example: "Chicken"
    private String category;          // Descriptive label only (e.g., "Meat"); not used in any logic
    private String unit;              // How it is measured: kg, liters, pieces (NOT an amount)
    private int minimumStock;         // Warning threshold: at or below this = LOW STOCK

    // Constructor: creates a food item definition
    public FoodItem(int itemID, String itemName, String category, String unit, int minimumStock) {
        this.itemID = Validation.requirePositive(itemID, "Item ID");
        this.itemName = Validation.requireNonBlank(itemName, "Item name");
        this.category = Validation.requireNonBlank(category, "Category");
        this.unit = Validation.requireValidUnit(unit);
        this.minimumStock = Validation.requireNonNegative(minimumStock, "Minimum stock");
    }

    // Replaces the item's details with new values
    public void updateItem(String itemName, String category, String unit, int minimumStock) {
        String cleanName = Validation.requireNonBlank(itemName, "Item name");
        String cleanCategory = Validation.requireNonBlank(category, "Category");
        String cleanUnit = Validation.requireValidUnit(unit);
        int validMinimum = Validation.requireNonNegative(minimumStock, "Minimum stock");

        this.itemName = cleanName;
        this.category = cleanCategory;
        this.unit = cleanUnit;
        this.minimumStock = validMinimum;
    }

    // Getters
    public int getItemID() {
        return itemID;
    }

    public String getItemName() {
        return itemName;
    }

    // Needed so the Database class can save the category
    public String getCategory() {
        return category;
    }

    public String getUnit() {
        return unit;
    }

    public int getMinimumStock() {
        return minimumStock;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof FoodItem foodItem)) {
            return false;
        }
        return itemID == foodItem.itemID;
    }

    @Override
    public int hashCode() {
        return Objects.hash(itemID);
    }

    @Override
    public String toString() {
        return "FoodItem{"
                + "itemID=" + itemID
                + ", itemName='" + itemName + '\''
                + ", category='" + category + '\''
                + ", unit='" + unit + '\''
                + ", minimumStock=" + minimumStock
                + '}';
    }
}
