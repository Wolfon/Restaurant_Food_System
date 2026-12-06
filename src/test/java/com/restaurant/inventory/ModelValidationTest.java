package com.restaurant.inventory;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelValidationTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);

    @Test
    void foodItemRejectsInvalidFieldsAndTrimsValidOnes() {
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(0, "Chicken", "Meat", "kg", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(-1, "Chicken", "Meat", "kg", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(1, null, "Meat", "kg", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(1, "   ", "Meat", "kg", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(1, "Chicken", "", "kg", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(1, "Chicken", "Meat", " ", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(1, "Chicken", "Meat", "50 kg", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(1, "Chicken", "Meat", "50", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(1, "Chicken", "Meat", "100ml", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(1, "Chicken", "Meat", "!!!", 5));
        assertThrows(IllegalArgumentException.class, () -> new FoodItem(1, "Chicken", "Meat", "kg", -1));

        FoodItem item = new FoodItem(1, "  Chicken Breast  ", " Meat ", " kg ", 10);
        assertEquals("Chicken Breast", item.getItemName());
        assertEquals("Meat", item.getCategory());
        assertEquals("kg", item.getUnit());
        assertEquals(10, item.getMinimumStock());

        assertEquals("liters", new FoodItem(2, "Milk", "Dairy", "liters", 5).getUnit());
        assertEquals("fl oz", new FoodItem(3, "Vanilla", "Baking", "fl oz", 1).getUnit());
        assertEquals("pcs.", new FoodItem(4, "Eggs", "Dairy", "pcs.", 12).getUnit());
    }

    @Test
    void foodItemUpdateLeavesStateIntactOnValidationFailure() {
        FoodItem item = new FoodItem(1, "Rice", "Grains", "kg", 20);

        assertThrows(IllegalArgumentException.class, () -> item.updateItem("Jasmine Rice", "Grains", " ", 15));
        assertThrows(IllegalArgumentException.class, () -> item.updateItem("Jasmine Rice", "Grains", "50 kg", 15));
        assertThrows(IllegalArgumentException.class, () -> item.updateItem("Jasmine Rice", "Grains", "50", 15));
        assertThrows(IllegalArgumentException.class, () -> item.updateItem("Jasmine Rice", "Grains", "100ml", 15));
        assertThrows(IllegalArgumentException.class, () -> item.updateItem("Jasmine Rice", "Grains", "!!!", 15));
        assertEquals("Rice", item.getItemName());
        assertEquals("kg", item.getUnit());
        assertEquals(20, item.getMinimumStock());

        item.updateItem(" Jasmine Rice ", " Dry Goods ", " sacks ", 5);
        assertEquals("Jasmine Rice", item.getItemName());
        assertEquals("Dry Goods", item.getCategory());
        assertEquals("sacks", item.getUnit());
        assertEquals(5, item.getMinimumStock());
    }

    @Test
    void storageLocationValidatesAndTrims() {
        assertThrows(IllegalArgumentException.class, () -> new StorageLocation(0, "Freezer", "Frozen"));
        assertThrows(IllegalArgumentException.class, () -> new StorageLocation(1, " ", "Frozen"));
        assertThrows(IllegalArgumentException.class, () -> new StorageLocation(1, "Freezer", null));

        StorageLocation loc = new StorageLocation(1, "  Walk-in Cooler ", " Cold Storage ");
        assertEquals("Walk-in Cooler", loc.getLocationName());
        assertEquals("Cold Storage", loc.getStorageType());

        assertThrows(IllegalArgumentException.class, () -> loc.updateLocation(" ", "Cold"));
        assertEquals("Walk-in Cooler", loc.getLocationName());
    }

    @Test
    void stockBatchValidatesDatesQuantitiesOverflowAndTransfer() {
        StorageLocation fridge = new StorageLocation(1, "Refrigerator", "Cold Storage");

        assertThrows(IllegalArgumentException.class,
                () -> new StockBatch(0, 1, 5, TODAY, TODAY.plusDays(3), fridge));
        assertThrows(IllegalArgumentException.class,
                () -> new StockBatch(1, 0, 5, TODAY, TODAY.plusDays(3), fridge));
        assertThrows(IllegalArgumentException.class,
                () -> new StockBatch(1, 1, -1, TODAY, TODAY.plusDays(3), fridge));
        assertThrows(NullPointerException.class,
                () -> new StockBatch(1, 1, 5, null, TODAY.plusDays(3), fridge));
        assertThrows(NullPointerException.class,
                () -> new StockBatch(1, 1, 5, TODAY, null, fridge));
        assertThrows(NullPointerException.class,
                () -> new StockBatch(1, 1, 5, TODAY, TODAY.plusDays(3), null));
        assertThrows(IllegalArgumentException.class,
                () -> new StockBatch(1, 1, 5, TODAY, TODAY.minusDays(1), fridge));

        StockBatch batch = new StockBatch(1, 1, 10, TODAY, TODAY.plusDays(5), fridge);
        assertThrows(IllegalArgumentException.class, () -> batch.updateBatchQuantity(-11));
        assertEquals(10, batch.getQuantity());

        assertThrows(IllegalArgumentException.class, () -> batch.updateBatchQuantity(Integer.MAX_VALUE));
        assertEquals(10, batch.getQuantity());

        assertThrows(NullPointerException.class, () -> batch.transferTo(null));
    }

    @Test
    void stockBatchCheckExpirationBoundaries() {
        StorageLocation fridge = new StorageLocation(1, "Refrigerator", "Cold Storage");

        StockBatch expiredYesterday = new StockBatch(1, 1, 5, TODAY.minusDays(5), TODAY.minusDays(1), fridge);
        StockBatch expiresToday = new StockBatch(2, 1, 5, TODAY.minusDays(5), TODAY, fridge);
        StockBatch expiresInSevenDays = new StockBatch(3, 1, 5, TODAY, TODAY.plusDays(7), fridge);
        StockBatch expiresInEightDays = new StockBatch(4, 1, 5, TODAY, TODAY.plusDays(8), fridge);

        assertEquals(Expirable.Status.EXPIRED, expiredYesterday.checkExpiration(TODAY));
        assertEquals(Expirable.Status.NEAR_EXPIRATION, expiresToday.checkExpiration(TODAY));
        assertEquals(Expirable.Status.NEAR_EXPIRATION, expiresInSevenDays.checkExpiration(TODAY));
        assertEquals(Expirable.Status.FRESH, expiresInEightDays.checkExpiration(TODAY));
    }

    @Test
    void stockTransactionsValidateConsistency() {
        StorageLocation fridge = new StorageLocation(1, "Refrigerator", "Cold Storage");
        StockBatch batch = new StockBatch(10, 2, 15, TODAY, TODAY.plusDays(5), fridge);

        assertThrows(IllegalArgumentException.class,
                () -> new StockIn(1, TODAY, 15, 99, 10, batch));
        assertThrows(IllegalArgumentException.class,
                () -> new StockIn(1, TODAY, 15, 2, 99, batch));
        assertThrows(IllegalArgumentException.class,
                () -> new StockIn(1, TODAY, 10, 2, 10, batch));
        assertThrows(NullPointerException.class,
                () -> new StockOut(2, TODAY, 5, 2, 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new StockOut(2, TODAY, 0, 2, 0, StockTransaction.RotationMethod.FIFO));
    }

    @Test
    void userHierarchySupportsPolymorphicMenusAndNullSafeLogin() {
        assertThrows(IllegalArgumentException.class, () -> new Administrator(0, "Admin", "admin", "secret"));
        assertThrows(IllegalArgumentException.class, () -> new Staff(1, " ", "staff", "secret"));
        assertThrows(IllegalArgumentException.class, () -> new Staff(2, "Staff", "staff", "   "));

        List<User> users = List.of(
                new Administrator(1, "Admin", "admin", "admin123"),
                new Staff(2, "Staff", "staff", "staff123")
        );

        assertTrue(users.get(0).login(" admin ", "admin123"));
        assertFalse(users.get(0).login(null, "admin123"));
        assertFalse(users.get(0).login("admin", null));
        assertFalse(users.get(0).login("admin", "wrong"));

        assertEquals("Administrator", users.get(0).getRoleName());
        assertEquals("Inventory Staff", users.get(1).getRoleName());

        assertTrue(users.get(0).canPerform(User.MenuAction.ADD_FOOD_ITEM));
        assertFalse(users.get(1).canPerform(User.MenuAction.ADD_FOOD_ITEM));
        assertTrue(users.get(1).canPerform(User.MenuAction.TRANSFER_BATCH_LOCATION));
        assertTrue(users.get(1).canPerform(User.MenuAction.RECORD_STOCK_OUT));

        assertTrue(users.get(0).displayOptions().contains("ADMINISTRATOR MENU"));
        assertTrue(users.get(1).displayOptions().contains("INVENTORY STAFF MENU"));
    }
}
