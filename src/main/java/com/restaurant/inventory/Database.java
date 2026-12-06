package com.restaurant.inventory;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// =====================================================================
// DATABASE (SQLite through JDBC)
// All SQL lives here, so the other classes stay simple.
// The file "restaurant_inventory.db" is created automatically in the
// folder where the program runs. Data saved in it survives restarts.
// =====================================================================
public class Database implements InventoryRepository {
    // "jdbc:sqlite:" + file name. SQLite creates the file if it is missing.
    private static final String DEFAULT_URL = "jdbc:sqlite:restaurant_inventory.db";
    private final String jdbcUrl;

    public Database() {
        this(DEFAULT_URL);
    }

    public Database(String jdbcUrl) {
        if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:sqlite:")) {
            throw new IllegalArgumentException("JDBC URL must start with 'jdbc:sqlite:'.");
        }
        this.jdbcUrl = jdbcUrl;
    }

    // Opens a connection to the database file
    private Connection connect() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        // SQLite ignores foreign keys unless this is turned on per connection
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
        }
        return conn;
    }

    // ---------- Setup ----------

    // Creates the tables if they don't exist yet (safe to run every start)
    // and inserts the 3 default locations ("OR IGNORE" skips them if they exist)
    @Override
    public void initialize() {
        String locationsSql = """
                CREATE TABLE IF NOT EXISTS storage_locations (
                    location_id INTEGER PRIMARY KEY,
                    location_name TEXT NOT NULL,
                    storage_type TEXT NOT NULL
                )
                """;
        String itemsSql = """
                CREATE TABLE IF NOT EXISTS food_items (
                    item_id INTEGER PRIMARY KEY,
                    item_name TEXT NOT NULL,
                    category TEXT NOT NULL,
                    unit TEXT NOT NULL,
                    minimum_stock INTEGER NOT NULL
                )
                """;
        // Each batch points to a food item AND a storage location
        String batchesSql = """
                CREATE TABLE IF NOT EXISTS stock_batches (
                    batch_id INTEGER PRIMARY KEY,
                    item_id INTEGER NOT NULL,
                    quantity INTEGER NOT NULL,
                    date_received TEXT NOT NULL,
                    expiration_date TEXT NOT NULL,
                    location_id INTEGER NOT NULL,
                    FOREIGN KEY (item_id) REFERENCES food_items(item_id),
                    FOREIGN KEY (location_id) REFERENCES storage_locations(location_id)
                )
                """;
        // History log. No foreign keys, so records stay even if an item is deleted.
        String transactionsSql = """
                CREATE TABLE IF NOT EXISTS transactions (
                    transaction_id INTEGER PRIMARY KEY,
                    transaction_type TEXT NOT NULL,
                    transaction_date TEXT NOT NULL,
                    quantity INTEGER NOT NULL,
                    item_id INTEGER NOT NULL,
                    batch_id INTEGER
                )
                """;
        String seedSql = "INSERT OR IGNORE INTO storage_locations "
                + "(location_id, location_name, storage_type) VALUES (?, ?, ?)";

        Object[][] defaults = {
                {1, "Refrigerator", "Cold Storage"},
                {2, "Freezer", "Frozen Storage"},
                {3, "Dry Storage", "Room Temperature"}
        };

        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try {
                try (Statement st = conn.createStatement()) {
                    st.execute(locationsSql);
                    st.execute(itemsSql);
                    st.execute(batchesSql);
                    st.execute(transactionsSql);
                }

                try (PreparedStatement seedPs = conn.prepareStatement(seedSql)) {
                    for (Object[] row : defaults) {
                        seedPs.setInt(1, (Integer) row[0]);
                        seedPs.setString(2, (String) row[1]);
                        seedPs.setString(3, (String) row[2]);
                        seedPs.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to initialize SQLite database.", e);
        }
    }

    // ---------- Loading (database -> memory), done once at startup ----------

    @Override
    public List<StorageLocation> loadLocations() {
        List<StorageLocation> list = new ArrayList<>();
        String sql = "SELECT location_id, location_name, storage_type "
                + "FROM storage_locations ORDER BY location_id";

        try (Connection conn = connect();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {   // One loop per row
                list.add(new StorageLocation(
                        rs.getInt("location_id"),
                        rs.getString("location_name"),
                        rs.getString("storage_type")));
            }
            return list;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to load storage locations.", e);
        }
    }

    @Override
    public List<FoodItem> loadFoodItems() {
        List<FoodItem> list = new ArrayList<>();
        String sql = "SELECT item_id, item_name, category, unit, minimum_stock "
                + "FROM food_items ORDER BY item_id";

        try (Connection conn = connect();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new FoodItem(
                        rs.getInt("item_id"),
                        rs.getString("item_name"),
                        rs.getString("category"),
                        rs.getString("unit"),
                        rs.getInt("minimum_stock")));
            }
            return list;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to load food items.", e);
        }
    }

    // Needs the location list so each batch can point to its StorageLocation object
    @Override
    public List<StockBatch> loadBatches(List<StorageLocation> locations) {
        Objects.requireNonNull(locations, "Locations list cannot be null.");
        Map<Integer, StorageLocation> locationById = new HashMap<>();
        for (StorageLocation loc : locations) {
            locationById.put(loc.getLocationID(), loc);
        }

        List<StockBatch> list = new ArrayList<>();
        String sql = "SELECT batch_id, item_id, quantity, date_received, expiration_date, location_id "
                + "FROM stock_batches ORDER BY batch_id";

        try (Connection conn = connect();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                // Find the StorageLocation that matches this row's location_id
                int locationId = rs.getInt("location_id");
                StorageLocation location = locationById.get(locationId);
                if (location == null) {
                    throw new DataAccessException(
                            "Batch " + rs.getInt("batch_id") + " references missing location ID " + locationId,
                            null);
                }
                // Dates are stored as text ("2026-12-31") and converted back
                list.add(new StockBatch(
                        rs.getInt("batch_id"),
                        rs.getInt("item_id"),
                        rs.getInt("quantity"),
                        LocalDate.parse(rs.getString("date_received")),
                        LocalDate.parse(rs.getString("expiration_date")),
                        location));
            }
            return list;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to load stock batches.", e);
        }
    }

    @Override
    public List<StockTransaction.Record> loadTransactions() {
        List<StockTransaction.Record> list = new ArrayList<>();
        String sql = "SELECT transaction_id, transaction_type, transaction_date, quantity, item_id, batch_id "
                + "FROM transactions ORDER BY transaction_id";

        try (Connection conn = connect();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new StockTransaction.Record(
                        rs.getInt("transaction_id"),
                        StockTransaction.Type.valueOf(rs.getString("transaction_type")),
                        LocalDate.parse(rs.getString("transaction_date")),
                        rs.getInt("quantity"),
                        rs.getInt("item_id"),
                        rs.getInt("batch_id")));
            }
            return list;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to load transaction history.", e);
        }
    }

    // Returns the biggest ID in a column (0 if the table is empty).
    // Used so new batch/transaction IDs continue where they left off.
    @Override
    public int getMaxBatchId() {
        return queryMaxId("SELECT COALESCE(MAX(batch_id), 0) FROM stock_batches", "batch");
    }

    @Override
    public int getMaxTransactionId() {
        return queryMaxId("SELECT COALESCE(MAX(transaction_id), 0) FROM transactions", "transaction");
    }

    private int queryMaxId(String sql, String label) {
        try (Connection conn = connect();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to read max " + label + " ID.", e);
        }
    }

    // ---------- Saving (memory -> database), done after each change ----------

    @Override
    public void insertFoodItem(FoodItem item) {
        Objects.requireNonNull(item, "Food item cannot be null.");
        // The ? marks are filled in below, which also prevents SQL injection
        String sql = "INSERT INTO food_items (item_id, item_name, category, unit, minimum_stock) "
                + "VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, item.getItemID());
            ps.setString(2, item.getItemName());
            ps.setString(3, item.getCategory());
            ps.setString(4, item.getUnit());
            ps.setInt(5, item.getMinimumStock());
            ps.executeUpdate();   // Runs the INSERT
        } catch (SQLException e) {
            throw new DataAccessException("Failed to insert food item ID " + item.getItemID() + ".", e);
        }
    }

    @Override
    public void updateFoodItem(FoodItem item) {
        Objects.requireNonNull(item, "Food item cannot be null.");
        String sql = "UPDATE food_items SET item_name = ?, category = ?, unit = ?, minimum_stock = ? "
                + "WHERE item_id = ?";

        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.getItemName());
            ps.setString(2, item.getCategory());
            ps.setString(3, item.getUnit());
            ps.setInt(4, item.getMinimumStock());
            ps.setInt(5, item.getItemID());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Failed to update food item ID " + item.getItemID() + ".", e);
        }
    }

    @Override
    public void deleteFoodItem(int itemID) {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            // Delete the item's (empty) batches first, because batches
            // reference the item through a foreign key
            try (PreparedStatement deleteBatches = conn.prepareStatement(
                    "DELETE FROM stock_batches WHERE item_id = ?");
                 PreparedStatement deleteItem = conn.prepareStatement(
                         "DELETE FROM food_items WHERE item_id = ?")) {
                deleteBatches.setInt(1, itemID);
                deleteBatches.executeUpdate();

                deleteItem.setInt(1, itemID);
                deleteItem.executeUpdate();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to delete food item ID " + itemID + ".", e);
        }
    }

    @Override
    public void saveStockIn(StockBatch batch, StockTransaction.Record transaction) {
        Objects.requireNonNull(batch, "Stock batch cannot be null.");
        Objects.requireNonNull(transaction, "Transaction record cannot be null.");

        String batchSql = "INSERT INTO stock_batches "
                + "(batch_id, item_id, quantity, date_received, expiration_date, location_id) "
                + "VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try (PreparedStatement batchPs = conn.prepareStatement(batchSql)) {
                batchPs.setInt(1, batch.getBatchID());
                batchPs.setInt(2, batch.getItemID());
                batchPs.setInt(3, batch.getQuantity());
                batchPs.setString(4, batch.getDateReceived().toString());     // LocalDate -> text
                batchPs.setString(5, batch.getExpirationDate().toString());
                batchPs.setInt(6, batch.getStorageLocation().getLocationID());
                batchPs.executeUpdate();

                insertTransaction(conn, transaction);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to save stock-in batch ID " + batch.getBatchID() + ".", e);
        }
    }

    // Saves the new remaining quantities of batches after a stock-out
    @Override
    public void saveStockOut(Map<Integer, Integer> updatedBatchQuantities, StockTransaction.Record transaction) {
        Objects.requireNonNull(updatedBatchQuantities, "Updated batch quantities cannot be null.");
        Objects.requireNonNull(transaction, "Transaction record cannot be null.");

        String updateSql = "UPDATE stock_batches SET quantity = ? WHERE batch_id = ?";

        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try (PreparedStatement updatePs = conn.prepareStatement(updateSql)) {
                for (Map.Entry<Integer, Integer> entry : updatedBatchQuantities.entrySet()) {
                    updatePs.setInt(1, entry.getValue());
                    updatePs.setInt(2, entry.getKey());
                    updatePs.executeUpdate();
                }

                insertTransaction(conn, transaction);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Failed to save stock-out transaction ID " + transaction.transactionID() + ".", e);
        }
    }

    @Override
    public void updateBatchLocation(int batchID, int newLocationID) {
        String sql = "UPDATE stock_batches SET location_id = ? WHERE batch_id = ?";

        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, newLocationID);
            ps.setInt(2, batchID);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Failed to update location for batch ID " + batchID + ".", e);
        }
    }

    private void insertTransaction(Connection conn, StockTransaction.Record tx) throws SQLException {
        String txSql = "INSERT INTO transactions "
                + "(transaction_id, transaction_type, transaction_date, quantity, item_id, batch_id) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(txSql)) {
            ps.setInt(1, tx.transactionID());
            ps.setString(2, tx.transactionType().name());
            ps.setString(3, tx.date().toString());
            ps.setInt(4, tx.quantity());
            ps.setInt(5, tx.itemID());
            ps.setInt(6, tx.batchID());
            ps.executeUpdate();
        }
    }
}
