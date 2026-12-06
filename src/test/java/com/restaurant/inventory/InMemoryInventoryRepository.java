package com.restaurant.inventory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class InMemoryInventoryRepository implements InventoryRepository {
    private final List<StorageLocation> locations = new ArrayList<>();
    private final Map<Integer, FoodItem> foodItems = new HashMap<>();
    private final Map<Integer, StockBatch> batches = new HashMap<>();
    private final List<StockTransaction.Record> transactions = new ArrayList<>();

    @Override
    public void initialize() {
        if (locations.isEmpty()) {
            locations.add(new StorageLocation(1, "Refrigerator", "Cold Storage"));
            locations.add(new StorageLocation(2, "Freezer", "Frozen Storage"));
            locations.add(new StorageLocation(3, "Dry Storage", "Room Temperature"));
        }
    }

    @Override
    public List<StorageLocation> loadLocations() {
        List<StorageLocation> copy = new ArrayList<>();
        for (StorageLocation loc : locations) {
            copy.add(new StorageLocation(loc.getLocationID(), loc.getLocationName(), loc.getStorageType()));
        }
        return copy;
    }

    @Override
    public List<FoodItem> loadFoodItems() {
        List<FoodItem> copy = new ArrayList<>();
        for (FoodItem item : foodItems.values()) {
            copy.add(copyItem(item));
        }
        return copy;
    }

    @Override
    public List<StockBatch> loadBatches(List<StorageLocation> availableLocations) {
        Map<Integer, StorageLocation> locMap = new HashMap<>();
        for (StorageLocation loc : availableLocations) {
            locMap.put(loc.getLocationID(), loc);
        }
        List<StockBatch> copy = new ArrayList<>();
        for (StockBatch batch : batches.values()) {
            StorageLocation loc = locMap.get(batch.getStorageLocation().getLocationID());
            if (loc != null) {
                copy.add(copyBatch(batch, loc));
            }
        }
        return copy;
    }

    @Override
    public List<StockTransaction.Record> loadTransactions() {
        return new ArrayList<>(transactions);
    }

    @Override
    public int getMaxBatchId() {
        return batches.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    @Override
    public int getMaxTransactionId() {
        return transactions.stream().mapToInt(StockTransaction.Record::transactionID).max().orElse(0);
    }

    @Override
    public void insertFoodItem(FoodItem item) {
        foodItems.put(item.getItemID(), copyItem(item));
    }

    @Override
    public void updateFoodItem(FoodItem item) {
        foodItems.put(item.getItemID(), copyItem(item));
    }

    @Override
    public void deleteFoodItem(int itemID) {
        batches.values().removeIf(b -> b.getItemID() == itemID);
        foodItems.remove(itemID);
    }

    @Override
    public void saveStockIn(StockBatch batch, StockTransaction.Record transaction) {
        batches.put(batch.getBatchID(), copyBatch(batch, batch.getStorageLocation()));
        transactions.add(transaction);
    }

    @Override
    public void saveStockOut(Map<Integer, Integer> updatedBatchQuantities, StockTransaction.Record transaction) {
        for (Map.Entry<Integer, Integer> entry : updatedBatchQuantities.entrySet()) {
            StockBatch stored = batches.get(entry.getKey());
            if (stored != null) {
                int delta = entry.getValue() - stored.getQuantity();
                stored.updateBatchQuantity(delta);
            }
        }
        transactions.add(transaction);
    }

    @Override
    public void updateBatchLocation(int batchID, int newLocationID) {
        StockBatch stored = batches.get(batchID);
        if (stored != null) {
            for (StorageLocation loc : locations) {
                if (loc.getLocationID() == newLocationID) {
                    stored.transferTo(loc);
                    break;
                }
            }
        }
    }

    private FoodItem copyItem(FoodItem item) {
        return new FoodItem(
                item.getItemID(),
                item.getItemName(),
                item.getCategory(),
                item.getUnit(),
                item.getMinimumStock());
    }

    private StockBatch copyBatch(StockBatch batch, StorageLocation location) {
        return new StockBatch(
                batch.getBatchID(),
                batch.getItemID(),
                batch.getQuantity(),
                batch.getDateReceived(),
                batch.getExpirationDate(),
                location);
    }
}
