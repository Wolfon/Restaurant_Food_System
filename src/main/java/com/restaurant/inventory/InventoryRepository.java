package com.restaurant.inventory;

import java.util.List;
import java.util.Map;

public interface InventoryRepository {
    void initialize();

    List<StorageLocation> loadLocations();

    List<FoodItem> loadFoodItems();

    List<StockBatch> loadBatches(List<StorageLocation> locations);

    List<StockTransaction.Record> loadTransactions();

    int getMaxBatchId();

    int getMaxTransactionId();

    void insertFoodItem(FoodItem item);

    void updateFoodItem(FoodItem item);

    void deleteFoodItem(int itemID);

    void saveStockIn(StockBatch batch, StockTransaction.Record transaction);

    void saveStockOut(Map<Integer, Integer> updatedBatchQuantities, StockTransaction.Record transaction);

    void updateBatchLocation(int batchID, int newLocationID);
}
