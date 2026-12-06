package com.restaurant.inventory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryServiceTest {
    private static final LocalDate FIXED_DATE = LocalDate.of(2026, 12, 6);
    private static final Clock FIXED_CLOCK = Clock.fixed(
            FIXED_DATE.atStartOfDay(ZoneId.systemDefault()).toInstant(),
            ZoneId.systemDefault());

    private InMemoryInventoryRepository repository;
    private Inventory inventory;
    private StorageLocation fridge;
    private StorageLocation freezer;

    @BeforeEach
    void setUp() {
        repository = new InMemoryInventoryRepository();
        inventory = new Inventory(repository, FIXED_CLOCK);
        fridge = inventory.findLocation(1).orElseThrow();
        freezer = inventory.findLocation(2).orElseThrow();
    }

    @Test
    void foodItemCrudEnforcesUniquenessAndStockDeletionRule() throws Exception {
        FoodItem chicken = new FoodItem(1, "Chicken", "Meat", "kg", 5);
        inventory.addFoodItem(chicken);

        assertThrows(InvalidOptionException.class,
                () -> inventory.addFoodItem(new FoodItem(1, "Pork", "Meat", "kg", 5)));
        assertThrows(InvalidOptionException.class,
                () -> inventory.addFoodItem(new FoodItem(2, "chicken", "Meat", "kg", 5)));

        assertThrows(InvalidOptionException.class,
                () -> inventory.updateFoodItem(99, "Beef", "Meat", "kg", 5));
        assertThrows(InvalidOptionException.class,
                () -> inventory.updateFoodItem(1, "  ", "Meat", "kg", 5));
        assertThrows(InvalidOptionException.class,
                () -> inventory.updateFoodItem(1, "Chicken", "Meat", "50 kg", 5));
        assertEquals("Chicken", inventory.findFoodItem(1).orElseThrow().getItemName());
        assertEquals("kg", inventory.findFoodItem(1).orElseThrow().getUnit());

        inventory.updateFoodItem(1, "Chicken Thigh", "Poultry", "kg", 8);
        assertEquals("Chicken Thigh", inventory.findFoodItem(1).orElseThrow().getItemName());
        assertEquals(8, inventory.findFoodItem(1).orElseThrow().getMinimumStock());

        int batchId = inventory.generateBatchID();
        StockBatch batch = new StockBatch(batchId, 1, 10, FIXED_DATE, FIXED_DATE.plusDays(10), freezer);
        inventory.executeTransaction(
                new StockIn(inventory.generateTransactionID(), FIXED_DATE, 10, 1, batchId, batch));

        assertThrows(InvalidOptionException.class, () -> inventory.deleteFoodItem(1));

        inventory.executeTransaction(new StockOut(
                inventory.generateTransactionID(), FIXED_DATE, 10, 1, 0, StockTransaction.RotationMethod.FIFO));
        inventory.deleteFoodItem(1);

        assertTrue(inventory.findFoodItem(1).isEmpty());
        assertTrue(inventory.getStockBatchList().isEmpty());
    }

    @Test
    void stockInRejectsInvalidDatesUnknownEntitiesAndDuplicateBatchIds() throws Exception {
        inventory.addFoodItem(new FoodItem(1, "Milk", "Dairy", "liters", 5));
        StorageLocation invalidLocation = new StorageLocation(99, "Garage", "Unknown");

        StockBatch futureBatch = new StockBatch(1, 1, 10, FIXED_DATE.plusDays(1), FIXED_DATE.plusDays(5), fridge);
        assertThrows(InvalidOptionException.class,
                () -> inventory.executeTransaction(new StockIn(1, FIXED_DATE, 10, 1, 1, futureBatch)));

        StockBatch expiredBatch = new StockBatch(2, 1, 10, FIXED_DATE.minusDays(5), FIXED_DATE.minusDays(1), fridge);
        assertThrows(InvalidOptionException.class,
                () -> inventory.executeTransaction(new StockIn(2, FIXED_DATE, 10, 1, 2, expiredBatch)));

        StockBatch badLocationBatch = new StockBatch(3, 1, 10, FIXED_DATE, FIXED_DATE.plusDays(5), invalidLocation);
        assertThrows(InvalidOptionException.class,
                () -> inventory.executeTransaction(new StockIn(3, FIXED_DATE, 10, 1, 3, badLocationBatch)));

        StockBatch missingItemBatch = new StockBatch(4, 999, 10, FIXED_DATE, FIXED_DATE.plusDays(5), fridge);
        assertThrows(InvalidOptionException.class,
                () -> inventory.executeTransaction(new StockIn(4, FIXED_DATE, 10, 999, 4, missingItemBatch)));

        StockBatch validBatch = new StockBatch(5, 1, 10, FIXED_DATE, FIXED_DATE.plusDays(5), fridge);
        inventory.executeTransaction(new StockIn(5, FIXED_DATE, 10, 1, 5, validBatch));

        StockBatch duplicateBatch = new StockBatch(5, 1, 10, FIXED_DATE, FIXED_DATE.plusDays(8), fridge);
        assertThrows(InvalidOptionException.class,
                () -> inventory.executeTransaction(new StockIn(6, FIXED_DATE, 10, 1, 5, duplicateBatch)));
    }

    @Test
    void fifoConsumesEarliestReceivedFirst() throws Exception {
        inventory.addFoodItem(new FoodItem(1, "Flour", "Dry", "kg", 5));

        StockBatch earlierReceived = new StockBatch(
                1, 1, 10, FIXED_DATE.minusDays(3), FIXED_DATE.plusDays(30), fridge);
        StockBatch laterReceivedExpiresSooner = new StockBatch(
                2, 1, 10, FIXED_DATE.minusDays(1), FIXED_DATE.plusDays(10), fridge);

        inventory.executeTransaction(new StockIn(1, FIXED_DATE, 10, 1, 1, earlierReceived));
        inventory.executeTransaction(new StockIn(2, FIXED_DATE, 10, 1, 2, laterReceivedExpiresSooner));

        inventory.executeTransaction(new StockOut(3, FIXED_DATE, 12, 1, 0, StockTransaction.RotationMethod.FIFO));

        assertEquals(0, inventory.findBatch(1).orElseThrow().getQuantity());
        assertEquals(8, inventory.findBatch(2).orElseThrow().getQuantity());
        assertEquals(8, inventory.checkStock(1));
    }

    @Test
    void fefoConsumesEarliestExpiringFirst() throws Exception {
        inventory.addFoodItem(new FoodItem(1, "Yogurt", "Dairy", "liters", 5));

        StockBatch earlierReceived = new StockBatch(
                1, 1, 10, FIXED_DATE.minusDays(3), FIXED_DATE.plusDays(20), fridge);
        StockBatch laterReceivedExpiresSooner = new StockBatch(
                2, 1, 10, FIXED_DATE.minusDays(1), FIXED_DATE.plusDays(3), fridge);

        inventory.executeTransaction(new StockIn(1, FIXED_DATE, 10, 1, 1, earlierReceived));
        inventory.executeTransaction(new StockIn(2, FIXED_DATE, 10, 1, 2, laterReceivedExpiresSooner));

        inventory.executeTransaction(new StockOut(3, FIXED_DATE, 12, 1, 0, StockTransaction.RotationMethod.FEFO));

        assertEquals(8, inventory.findBatch(1).orElseThrow().getQuantity());
        assertEquals(0, inventory.findBatch(2).orElseThrow().getQuantity());
    }

    @Test
    void expiredStockIsExcludedFromUsableStockAndInsufficientStockIsAtomic() throws Exception {
        inventory.addFoodItem(new FoodItem(1, "Tomatoes", "Produce", "kg", 5));

        StockBatch expiredBatch = new StockBatch(1, 1, 20, FIXED_DATE.minusDays(10), FIXED_DATE.minusDays(1), fridge);
        repository.insertFoodItem(new FoodItem(1, "Tomatoes", "Produce", "kg", 5));
        repository.saveStockIn(
                expiredBatch,
                new StockTransaction.Record(1, StockTransaction.Type.STOCK_IN, FIXED_DATE.minusDays(10), 20, 1, 1));

        Inventory reloaded = new Inventory(repository, FIXED_CLOCK);
        StockBatch freshBatch = new StockBatch(2, 1, 5, FIXED_DATE, FIXED_DATE.plusDays(4), fridge);
        reloaded.executeTransaction(new StockIn(2, FIXED_DATE, 5, 1, 2, freshBatch));

        assertEquals(5, reloaded.checkStock(1));
        assertEquals(20, reloaded.checkExpiredStock(1));

        assertThrows(OutOfStockException.class, () -> reloaded.executeTransaction(
                new StockOut(3, FIXED_DATE, 6, 1, 0, StockTransaction.RotationMethod.FEFO)));
        assertEquals(5, reloaded.findBatch(2).orElseThrow().getQuantity());
        assertEquals(20, reloaded.findBatch(1).orElseThrow().getQuantity());
    }

    @Test
    void transferBatchLocationValidatesAndUpdatesLocation() throws Exception {
        inventory.addFoodItem(new FoodItem(1, "Beef", "Meat", "kg", 3));
        StockBatch batch = new StockBatch(1, 1, 10, FIXED_DATE, FIXED_DATE.plusDays(14), fridge);
        inventory.executeTransaction(new StockIn(1, FIXED_DATE, 10, 1, 1, batch));

        assertThrows(InvalidOptionException.class, () -> inventory.transferBatchLocation(99, 2));
        assertThrows(InvalidOptionException.class, () -> inventory.transferBatchLocation(1, 99));
        assertThrows(InvalidOptionException.class, () -> inventory.transferBatchLocation(1, 1));

        inventory.transferBatchLocation(1, 2);
        assertEquals(2, inventory.findBatch(1).orElseThrow().getStorageLocation().getLocationID());
        assertEquals(0, inventory.getBatchesByLocation(1).size());
        assertEquals(1, inventory.getBatchesByLocation(2).size());
    }

    @Test
    void alertsReportAndEncapsulationWorkAccurately() throws Exception {
        inventory.addFoodItem(new FoodItem(1, "Butter", "Dairy", "kg", 10));
        StockBatch nearBatch = new StockBatch(1, 1, 6, FIXED_DATE, FIXED_DATE.plusDays(5), fridge);
        StockBatch freshBatch = new StockBatch(2, 1, 3, FIXED_DATE, FIXED_DATE.plusDays(15), fridge);
        inventory.executeTransaction(new StockIn(1, FIXED_DATE, 6, 1, 1, nearBatch));
        inventory.executeTransaction(new StockIn(2, FIXED_DATE, 3, 1, 2, freshBatch));

        List<StockBatch> alerts = inventory.getExpirationAlerts();
        assertEquals(1, alerts.size());
        assertEquals(1, alerts.get(0).getBatchID());

        Inventory.Report report = inventory.generateReport();
        assertEquals(FIXED_DATE, report.generatedDate());
        assertEquals(1, report.totalFoodItems());
        assertEquals(2, report.totalBatches());
        assertEquals(0, report.expiredBatchCount());
        assertEquals(1, report.nearExpirationBatchCount());
        assertEquals(2, report.transactions().size());
        assertTrue(report.items().get(0).lowStock());
        assertEquals(9, report.items().get(0).usableStock());

        assertThrows(UnsupportedOperationException.class, () -> inventory.getFoodItemList().clear());
        assertThrows(UnsupportedOperationException.class, () -> inventory.getStockBatchList().clear());
        assertThrows(UnsupportedOperationException.class, () -> inventory.getLocationList().clear());
        assertThrows(UnsupportedOperationException.class, () -> inventory.getTransactionHistory().clear());
    }

    @Test
    void repositoryFailureLeavesInMemoryStateUnchanged() throws Exception {
        InMemoryInventoryRepository failingRepo = new InMemoryInventoryRepository() {
            @Override
            public void saveStockOut(Map<Integer, Integer> updatedBatchQuantities, StockTransaction.Record transaction) {
                throw new DataAccessException("Simulated disk error", null);
            }
        };

        Inventory guardedInventory = new Inventory(failingRepo, FIXED_CLOCK);
        FoodItem item = new FoodItem(1, "Salmon", "Seafood", "kg", 2);
        guardedInventory.addFoodItem(item);
        StockBatch batch = new StockBatch(1, 1, 10, FIXED_DATE, FIXED_DATE.plusDays(5), fridge);
        guardedInventory.executeTransaction(new StockIn(1, FIXED_DATE, 10, 1, 1, batch));

        assertThrows(DataAccessException.class, () -> guardedInventory.executeTransaction(
                new StockOut(2, FIXED_DATE, 4, 1, 0, StockTransaction.RotationMethod.FEFO)));
        assertEquals(10, guardedInventory.checkStock(1));
        assertEquals(1, guardedInventory.getTransactionHistory().size());
        assertFalse(guardedInventory.isLowStock(item));
    }
}
