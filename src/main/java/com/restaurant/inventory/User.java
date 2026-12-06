package com.restaurant.inventory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

// =====================================================================
// USER (Parent Class)
// Common data and behavior for every type of user.
// =====================================================================
public abstract class User {

    public enum MenuAction {
        ADD_FOOD_ITEM("Add Food Item"),
        UPDATE_FOOD_ITEM("Update Food Item"),
        DELETE_FOOD_ITEM("Delete Food Item"),
        RECORD_STOCK_IN("Record Stock-In"),
        RECORD_STOCK_OUT("Record Stock-Out"),
        VIEW_INVENTORY("View Inventory"),
        VIEW_STOCK_BATCHES("View Stock Batches"),
        VIEW_EXPIRATION_ALERTS("View Expiration Alerts"),
        VIEW_STORAGE_LOCATIONS("View Storage Locations"),
        TRANSFER_BATCH_LOCATION("Transfer Batch Storage Location"),
        GENERATE_REPORT("Generate Report");

        private final String label;

        MenuAction(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private final int userID;
    private final String name;
    private final String username;
    private final String password;

    protected User(int userID, String name, String username, String password) {
        this.userID = Validation.requirePositive(userID, "User ID");
        this.name = Validation.requireNonBlank(name, "Name");
        this.username = Validation.requireNonBlank(username, "Username");
        if (password == null || password.trim().isEmpty()) {
            throw new IllegalArgumentException("Password cannot be blank.");
        }
        this.password = password;
    }

    // Returns true only if BOTH username and password match
    public boolean login(String username, String password) {
        if (username == null || password == null) {
            return false;
        }
        return this.username.equals(username.trim()) && this.password.equals(password);
    }

    public abstract String getRoleName();

    public abstract List<MenuAction> getAllowedActions();

    public boolean canPerform(MenuAction action) {
        return action != null && getAllowedActions().contains(action);
    }

    // Child classes provide their own role name and actions for this menu
    public String displayOptions() {
        StringBuilder sb = new StringBuilder();
        sb.append("\n========== ")
          .append(getRoleName().toUpperCase())
          .append(" MENU ==========\n");

        List<MenuAction> actions = getAllowedActions();
        for (int i = 0; i < actions.size(); i++) {
            sb.append(i + 1)
              .append(". ")
              .append(actions.get(i).getLabel())
              .append('\n');
        }
        sb.append("0. Logout");
        return sb.toString();
    }

    public int getUserID() {
        return userID;
    }

    public String getName() {
        return name;
    }

    public String getUsername() {
        return username;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof User user)) {
            return false;
        }
        return userID == user.userID;
    }

    @Override
    public int hashCode() {
        return Objects.hash(userID);
    }
}

// =====================================================================
// INHERITANCE + POLYMORPHISM: Administrator
// Gets everything from User, and replaces menu options with its own.
// =====================================================================
class Administrator extends User {
    private static final List<MenuAction> ALLOWED_ACTIONS = List.of(
            MenuAction.ADD_FOOD_ITEM,
            MenuAction.UPDATE_FOOD_ITEM,
            MenuAction.DELETE_FOOD_ITEM,
            MenuAction.VIEW_INVENTORY,
            MenuAction.VIEW_EXPIRATION_ALERTS,
            MenuAction.GENERATE_REPORT,
            MenuAction.VIEW_STORAGE_LOCATIONS
    );

    Administrator(int userID, String name, String username, String password) {
        super(userID, name, username, password);
    }

    @Override
    public String getRoleName() {
        return "Administrator";
    }

    @Override
    public List<MenuAction> getAllowedActions() {
        return ALLOWED_ACTIONS;
    }
}

// =====================================================================
// INHERITANCE + POLYMORPHISM: Staff
// =====================================================================
class Staff extends User {
    private static final List<MenuAction> ALLOWED_ACTIONS = List.of(
            MenuAction.RECORD_STOCK_IN,
            MenuAction.RECORD_STOCK_OUT,
            MenuAction.VIEW_INVENTORY,
            MenuAction.VIEW_STOCK_BATCHES,
            MenuAction.VIEW_EXPIRATION_ALERTS,
            MenuAction.VIEW_STORAGE_LOCATIONS,
            MenuAction.TRANSFER_BATCH_LOCATION
    );

    Staff(int userID, String name, String username, String password) {
        super(userID, name, username, password);
    }

    @Override
    public String getRoleName() {
        return "Inventory Staff";
    }

    @Override
    public List<MenuAction> getAllowedActions() {
        return ALLOWED_ACTIONS;
    }
}

class AuthService {
    private final List<User> users;

    AuthService(List<User> users) {
        this.users = List.copyOf(Objects.requireNonNull(users, "Users list cannot be null."));
    }

    static AuthService createDefault() {
        return new AuthService(List.of(
                new Administrator(1, "Administrator", "admin", "admin123"),
                new Staff(2, "Inventory Staff", "staff", "staff123")
        ));
    }

    Optional<User> authenticate(String username, String password) {
        if (username == null || password == null) {
            return Optional.empty();
        }
        for (User user : users) {
            if (user.login(username, password)) {
                return Optional.of(user);
            }
        }
        return Optional.empty();
    }

    Optional<User> authenticate(Class<? extends User> expectedRole, String username, String password) {
        if (expectedRole == null || username == null || password == null) {
            return Optional.empty();
        }
        for (User user : users) {
            if (expectedRole.isInstance(user) && user.login(username, password)) {
                return Optional.of(user);
            }
        }
        return Optional.empty();
    }

    List<User> getUsers() {
        return users;
    }
}
