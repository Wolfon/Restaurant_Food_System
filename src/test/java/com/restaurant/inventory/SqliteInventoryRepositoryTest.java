package com.restaurant.inventory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteInventoryRepositoryTest {
    private static final LocalDate FIXED_DATE = LocalDate.of(2026, 12, 6);
    private static final Clock FIXED_CLOCK = Clock.fixed(
            FIXED_DATE.atStartOfDay(ZoneId.systemDefault()).toInstant(),
            ZoneId.systemDefault());

    @TempDir
    Path tempDir;

    private String dbUrl() {
        return "jdbc:sqlite:" + tempDir.resolve("test_inventory.db").toAbsolutePath();
    }

    @Test
    void initializesDefaultLocationsIdempotentlyAndPersistsFullWorkflowAcrossRestarts() throws Exception {
        String url = dbUrl();

        Inventory firstSession = new Inventory(new Database(url), FIXED_CLOCK);
        assertEquals(3, firstSession.getLocationList().size());

        StorageLocation fridge = firstSession.findLocation(1).orElseThrow();
        firstSession.addFoodItem(new FoodItem(1, "Chicken", "Meat", "kg", 5));

        int b1 = firstSession.generateBatchID();
        int tx1 = firstSession.generateTransactionID();
        StockBatch batch1 = new StockBatch(b1, 1, 10, FIXED_DATE.minusDays(2), FIXED_DATE.plusDays(15), fridge);
        firstSession.executeTransaction(new StockIn(tx1, FIXED_DATE, 10, 1, b1, batch1));

        int b2 = firstSession.generateBatchID();
        int tx2 = firstSession.generateTransactionID();
        StockBatch batch2 = new StockBatch(b2, 1, 10, FIXED_DATE, FIXED_DATE.plusDays(4), fridge);
        firstSession.executeTransaction(new StockIn(tx2, FIXED_DATE, 10, 1, b2, batch2));

        firstSession.transferBatchLocation(b1, 2);

        int tx3 = firstSession.generateTransactionID();
        firstSession.executeTransaction(new StockOut(tx3, FIXED_DATE, 12, 1, 0, StockTransaction.RotationMethod.FEFO));

        Inventory secondSession = new Inventory(new Database(url), FIXED_CLOCK);
        assertEquals(3, secondSession.getLocationList().size());
        assertEquals(1, secondSession.getFoodItemList().size());
        assertEquals(8, secondSession.checkStock(1));
        assertEquals(8, secondSession.findBatch(b1).orElseThrow().getQuantity());
        assertEquals(2, secondSession.findBatch(b1).orElseThrow().getStorageLocation().getLocationID());
        assertEquals(0, secondSession.findBatch(b2).orElseThrow().getQuantity());
        assertEquals(3, secondSession.getTransactionHistory().size());

        assertEquals(b2 + 1, secondSession.generateBatchID());
        assertEquals(tx3 + 1, secondSession.generateTransactionID());
    }

    @Test
    void deletingFoodItemRemovesEmptyBatchesWhilePreservingTransactionHistory() throws Exception {
        String url = dbUrl();
        Inventory session = new Inventory(new Database(url), FIXED_CLOCK);
        StorageLocation dry = session.findLocation(3).orElseThrow();

        session.addFoodItem(new FoodItem(10, "Sugar", "Dry", "kg", 2));
        int b1 = session.generateBatchID();
        int tx1 = session.generateTransactionID();
        session.executeTransaction(new StockIn(
                tx1, FIXED_DATE, 5, 10, b1,
                new StockBatch(b1, 10, 5, FIXED_DATE, FIXED_DATE.plusDays(60), dry)));

        int tx2 = session.generateTransactionID();
        session.executeTransaction(new StockOut(tx2, FIXED_DATE, 5, 10, 0, StockTransaction.RotationMethod.FIFO));

        session.deleteFoodItem(10);

        Inventory reloaded = new Inventory(new Database(url), FIXED_CLOCK);
        assertTrue(reloaded.getFoodItemList().isEmpty());
        assertTrue(reloaded.getStockBatchList().isEmpty());
        assertEquals(2, reloaded.getTransactionHistory().size());
    }

    @Test
    void foreignKeyConstraintRejectsOrphanBatch() {
        Database repo = new Database(dbUrl());
        repo.initialize();

        StorageLocation fridge = repo.loadLocations().get(0);
        StockBatch orphanBatch = new StockBatch(1, 999, 5, FIXED_DATE, FIXED_DATE.plusDays(5), fridge);
        StockTransaction.Record tx = new StockTransaction.Record(
                1, StockTransaction.Type.STOCK_IN, FIXED_DATE, 5, 999, 1);

        assertThrows(DataAccessException.class, () -> repo.saveStockIn(orphanBatch, tx));
    }
}
