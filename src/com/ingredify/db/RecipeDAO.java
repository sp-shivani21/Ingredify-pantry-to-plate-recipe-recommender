package com.ingredify.db;

import com.ingredify.model.MealPlanEntry;
import com.ingredify.model.Recipe;
import com.ingredify.model.RecipeNote;
import com.ingredify.model.ShoppingItem;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Data Access Object (DAO) for all MySQL JDBC operations.
 * Demonstrates PreparedStatement, Batch Inserts, Transactions, and N+1 Query Avoidance.
 */
public class RecipeDAO {

    public void ensureTablesExist() throws SQLException {
        String createRecipes = """
            CREATE TABLE IF NOT EXISTS recipes (
                id INT AUTO_INCREMENT PRIMARY KEY,
                name VARCHAR(255) NOT NULL,
                cuisine VARCHAR(100) DEFAULT 'Indian',
                course VARCHAR(100) DEFAULT 'Main Course',
                diet VARCHAR(100) DEFAULT 'Vegetarian',
                prep_time_minutes INT DEFAULT 0,
                description TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                INDEX idx_recipe_name (name),
                INDEX idx_recipe_diet (diet),
                INDEX idx_recipe_cuisine (cuisine)
            )
            """;

        String createIngredients = """
            CREATE TABLE IF NOT EXISTS recipe_ingredients (
                id INT AUTO_INCREMENT PRIMARY KEY,
                recipe_id INT NOT NULL,
                ingredient_name VARCHAR(255) NOT NULL,
                FOREIGN KEY (recipe_id) REFERENCES recipes(id) ON DELETE CASCADE,
                INDEX idx_ingredient_name (ingredient_name),
                INDEX idx_recipe_ing (recipe_id)
            )
            """;

        String createSteps = """
            CREATE TABLE IF NOT EXISTS recipe_steps (
                id INT AUTO_INCREMENT PRIMARY KEY,
                recipe_id INT NOT NULL,
                step_number INT NOT NULL,
                instruction TEXT NOT NULL,
                FOREIGN KEY (recipe_id) REFERENCES recipes(id) ON DELETE CASCADE,
                INDEX idx_recipe_step (recipe_id, step_number)
            )
            """;

        String createPantry = """
            CREATE TABLE IF NOT EXISTS pantry_items (
                id INT AUTO_INCREMENT PRIMARY KEY,
                ingredient_name VARCHAR(150) NOT NULL UNIQUE,
                added_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """;

        String createFavorites = """
            CREATE TABLE IF NOT EXISTS favorite_recipes (
                recipe_id INT PRIMARY KEY,
                saved_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (recipe_id) REFERENCES recipes(id) ON DELETE CASCADE
            )
            """;

        String createShoppingList = """
            CREATE TABLE IF NOT EXISTS shopping_list (
                id INT AUTO_INCREMENT PRIMARY KEY,
                item_name VARCHAR(255) NOT NULL UNIQUE,
                recipe_name VARCHAR(255) DEFAULT '',
                is_bought BOOLEAN DEFAULT FALSE,
                added_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """;

        String createMealPlan = """
            CREATE TABLE IF NOT EXISTS meal_plan (
                id INT AUTO_INCREMENT PRIMARY KEY,
                day_of_week VARCHAR(20) NOT NULL,
                meal_slot VARCHAR(20) NOT NULL DEFAULT 'Dinner',
                recipe_id INT NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (recipe_id) REFERENCES recipes(id) ON DELETE CASCADE,
                UNIQUE KEY uniq_day_slot_recipe (day_of_week, meal_slot, recipe_id)
            )
            """;

        String createRecipeNotes = """
            CREATE TABLE IF NOT EXISTS recipe_notes (
                recipe_id INT PRIMARY KEY,
                rating INT DEFAULT 0,
                note TEXT,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                FOREIGN KEY (recipe_id) REFERENCES recipes(id) ON DELETE CASCADE
            )
            """;

        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(createRecipes);
            stmt.execute(createIngredients);
            stmt.execute(createSteps);
            stmt.execute(createPantry);
            stmt.execute(createFavorites);
            stmt.execute(createShoppingList);
            stmt.execute(createMealPlan);
            stmt.execute(createRecipeNotes);
        }
    }

    public int getRecipeCount() throws SQLException {
        String sql = "SELECT COUNT(*) FROM recipes";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /**
     * Clears existing recipe tables and batch-inserts all recipes inside a single transaction.
     */
    public int seedRecipes(List<Recipe> recipes) throws SQLException {
        String insertRecipeSql = "INSERT INTO recipes (name, cuisine, course, diet, prep_time_minutes, description) VALUES (?, ?, ?, ?, ?, ?)";
        String insertIngSql = "INSERT INTO recipe_ingredients (recipe_id, ingredient_name) VALUES (?, ?)";
        String insertStepSql = "INSERT INTO recipe_steps (recipe_id, step_number, instruction) VALUES (?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (Statement stmt = conn.createStatement()) {
                    stmt.execute("DELETE FROM favorite_recipes");
                    stmt.execute("DELETE FROM recipe_steps");
                    stmt.execute("DELETE FROM recipe_ingredients");
                    stmt.execute("DELETE FROM recipes");
                }

                try (PreparedStatement psRecipe = conn.prepareStatement(insertRecipeSql, Statement.RETURN_GENERATED_KEYS);
                     PreparedStatement psIng = conn.prepareStatement(insertIngSql);
                     PreparedStatement psStep = conn.prepareStatement(insertStepSql)) {

                    int ingBatchCount = 0;
                    int stepBatchCount = 0;

                    for (Recipe r : recipes) {
                        psRecipe.setString(1, truncate(r.getName(), 255));
                        psRecipe.setString(2, truncate(r.getCuisine(), 100));
                        psRecipe.setString(3, truncate(r.getCourse(), 100));
                        psRecipe.setString(4, truncate(r.getDiet(), 100));
                        psRecipe.setInt(5, r.getPrepTimeMinutes());
                        psRecipe.setString(6, r.getDescription());
                        psRecipe.executeUpdate();

                        int generatedId;
                        try (ResultSet keys = psRecipe.getGeneratedKeys()) {
                            if (!keys.next()) continue;
                            generatedId = keys.getInt(1);
                            r.setId(generatedId);
                        }

                        for (String ing : r.getIngredients()) {
                            psIng.setInt(1, generatedId);
                            psIng.setString(2, truncate(ing, 255));
                            psIng.addBatch();
                            if (++ingBatchCount % 500 == 0) psIng.executeBatch();
                        }

                        int stepNum = 1;
                        for (String step : r.getSteps()) {
                            psStep.setInt(1, generatedId);
                            psStep.setInt(2, stepNum++);
                            psStep.setString(3, step);
                            psStep.addBatch();
                            if (++stepBatchCount % 500 == 0) psStep.executeBatch();
                        }
                    }

                    psIng.executeBatch();
                    psStep.executeBatch();
                }

                conn.commit();
                return recipes.size();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    /**
     * Loads all recipes with ingredients and steps using 3 bulk queries (avoids N+1 queries).
     */
    public List<Recipe> loadAllRecipes() throws SQLException {
        Map<Integer, Recipe> recipeMap = new LinkedHashMap<>();

        String recipeSql = "SELECT id, name, cuisine, course, diet, prep_time_minutes, description FROM recipes ORDER BY id";
        String ingSql = "SELECT recipe_id, ingredient_name FROM recipe_ingredients ORDER BY id";
        String stepSql = "SELECT recipe_id, instruction FROM recipe_steps ORDER BY recipe_id, step_number";

        try (Connection conn = DatabaseConnection.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(recipeSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Recipe r = new Recipe();
                    r.setId(rs.getInt("id"));
                    r.setName(rs.getString("name"));
                    r.setCuisine(rs.getString("cuisine"));
                    r.setCourse(rs.getString("course"));
                    r.setDiet(rs.getString("diet"));
                    r.setPrepTimeMinutes(rs.getInt("prep_time_minutes"));
                    r.setDescription(rs.getString("description"));
                    recipeMap.put(r.getId(), r);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(ingSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Recipe r = recipeMap.get(rs.getInt("recipe_id"));
                    if (r != null) r.addIngredient(rs.getString("ingredient_name"));
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(stepSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Recipe r = recipeMap.get(rs.getInt("recipe_id"));
                    if (r != null) r.addStep(rs.getString("instruction"));
                }
            }
        }

        return new ArrayList<>(recipeMap.values());
    }

    public int insertRecipe(Recipe recipe) throws SQLException {
        String insertRecipeSql = "INSERT INTO recipes (name, cuisine, course, diet, prep_time_minutes, description) VALUES (?, ?, ?, ?, ?, ?)";
        String insertIngSql = "INSERT INTO recipe_ingredients (recipe_id, ingredient_name) VALUES (?, ?)";
        String insertStepSql = "INSERT INTO recipe_steps (recipe_id, step_number, instruction) VALUES (?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int newId;
                try (PreparedStatement ps = conn.prepareStatement(insertRecipeSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, truncate(recipe.getName(), 255));
                    ps.setString(2, truncate(recipe.getCuisine(), 100));
                    ps.setString(3, truncate(recipe.getCourse(), 100));
                    ps.setString(4, truncate(recipe.getDiet(), 100));
                    ps.setInt(5, recipe.getPrepTimeMinutes());
                    ps.setString(6, recipe.getDescription());
                    ps.executeUpdate();

                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) throw new SQLException("Failed to retrieve generated recipe ID.");
                        newId = keys.getInt(1);
                        recipe.setId(newId);
                    }
                }

                try (PreparedStatement psIng = conn.prepareStatement(insertIngSql)) {
                    for (String ing : recipe.getIngredients()) {
                        psIng.setInt(1, newId);
                        psIng.setString(2, truncate(ing, 255));
                        psIng.addBatch();
                    }
                    psIng.executeBatch();
                }

                try (PreparedStatement psStep = conn.prepareStatement(insertStepSql)) {
                    int stepNum = 1;
                    for (String step : recipe.getSteps()) {
                        psStep.setInt(1, newId);
                        psStep.setInt(2, stepNum++);
                        psStep.setString(3, step);
                        psStep.addBatch();
                    }
                    psStep.executeBatch();
                }

                conn.commit();
                return newId;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public boolean deleteRecipe(int recipeId) throws SQLException {
        String sql = "DELETE FROM recipes WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, recipeId);
            return ps.executeUpdate() > 0;
        }
    }

    // ---- Pantry Persistence ----

    public Set<String> loadPantryItems() throws SQLException {
        Set<String> items = new LinkedHashSet<>();
        String sql = "SELECT ingredient_name FROM pantry_items ORDER BY id";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                items.add(rs.getString("ingredient_name"));
            }
        }
        return items;
    }

    public void addPantryItem(String ingredient) throws SQLException {
        String sql = "INSERT IGNORE INTO pantry_items (ingredient_name) VALUES (?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, truncate(ingredient.trim().toLowerCase(), 150));
            ps.executeUpdate();
        }
    }

    public void removePantryItem(String ingredient) throws SQLException {
        String sql = "DELETE FROM pantry_items WHERE ingredient_name = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ingredient.trim().toLowerCase());
            ps.executeUpdate();
        }
    }

    public void clearPantry() throws SQLException {
        String sql = "DELETE FROM pantry_items";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    // ---- Favorites Persistence ----

    public void addFavorite(int recipeId) throws SQLException {
        String sql = "INSERT IGNORE INTO favorite_recipes (recipe_id) VALUES (?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, recipeId);
            ps.executeUpdate();
        }
    }

    public boolean removeFavorite(int recipeId) throws SQLException {
        String sql = "DELETE FROM favorite_recipes WHERE recipe_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, recipeId);
            return ps.executeUpdate() > 0;
        }
    }

    public List<Integer> getFavoriteRecipeIds() throws SQLException {
        List<Integer> ids = new ArrayList<>();
        String sql = "SELECT recipe_id FROM favorite_recipes ORDER BY saved_at DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ids.add(rs.getInt("recipe_id"));
            }
        }
        return ids;
    }

    public boolean isFavorite(int recipeId) throws SQLException {
        String sql = "SELECT 1 FROM favorite_recipes WHERE recipe_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, recipeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // ---- Shopping List Persistence ----

    public List<ShoppingItem> loadShoppingList() throws SQLException {
        List<ShoppingItem> items = new ArrayList<>();
        String sql = "SELECT id, item_name, recipe_name, is_bought FROM shopping_list ORDER BY is_bought ASC, id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                items.add(new ShoppingItem(
                    rs.getInt("id"),
                    rs.getString("item_name"),
                    rs.getString("recipe_name"),
                    rs.getBoolean("is_bought")
                ));
            }
        }
        return items;
    }

    public int addShoppingItems(List<String> itemNames, String recipeName) throws SQLException {
        if (itemNames == null || itemNames.isEmpty()) return 0;
        String sql = "INSERT IGNORE INTO shopping_list (item_name, recipe_name) VALUES (?, ?)";
        int added = 0;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (String item : itemNames) {
                if (item == null || item.isBlank()) continue;
                ps.setString(1, truncate(item.trim().toLowerCase(), 255));
                ps.setString(2, truncate(recipeName == null ? "" : recipeName.trim(), 255));
                added += ps.executeUpdate();
            }
        }
        return added;
    }

    public boolean toggleShoppingItem(int id) throws SQLException {
        String sql = "UPDATE shopping_list SET is_bought = NOT is_bought WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean removeShoppingItem(int id) throws SQLException {
        String sql = "DELETE FROM shopping_list WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public int clearBoughtShoppingItems() throws SQLException {
        String sql = "DELETE FROM shopping_list WHERE is_bought = TRUE";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            return stmt.executeUpdate(sql);
        }
    }

    public void clearShoppingList() throws SQLException {
        String sql = "DELETE FROM shopping_list";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    // ---- Weekly Meal Plan Persistence ----

    public List<MealPlanEntry> loadMealPlan() throws SQLException {
        List<MealPlanEntry> entries = new ArrayList<>();
        String sql = "SELECT id, day_of_week, meal_slot, recipe_id FROM meal_plan ORDER BY FIELD(day_of_week,'Monday','Tuesday','Wednesday','Thursday','Friday','Saturday','Sunday'), FIELD(meal_slot,'Breakfast','Lunch','Snack','Dinner'), id";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                entries.add(new MealPlanEntry(
                    rs.getInt("id"),
                    rs.getString("day_of_week"),
                    rs.getString("meal_slot"),
                    rs.getInt("recipe_id")
                ));
            }
        }
        return entries;
    }

    public boolean addMealPlanEntry(String dayOfWeek, String mealSlot, int recipeId) throws SQLException {
        String sql = "INSERT IGNORE INTO meal_plan (day_of_week, meal_slot, recipe_id) VALUES (?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, truncate(dayOfWeek, 20));
            ps.setString(2, truncate(mealSlot, 20));
            ps.setInt(3, recipeId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean removeMealPlanEntry(int id) throws SQLException {
        String sql = "DELETE FROM meal_plan WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public void clearMealPlan() throws SQLException {
        String sql = "DELETE FROM meal_plan";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    // ---- Recipe Ratings & Notes Persistence ----

    public RecipeNote getRecipeNote(int recipeId) throws SQLException {
        String sql = "SELECT recipe_id, rating, note FROM recipe_notes WHERE recipe_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, recipeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new RecipeNote(
                        rs.getInt("recipe_id"),
                        rs.getInt("rating"),
                        rs.getString("note")
                    );
                }
            }
        }
        return null;
    }

    public void saveRecipeNote(int recipeId, int rating, String note) throws SQLException {
        String sql = """
            INSERT INTO recipe_notes (recipe_id, rating, note)
            VALUES (?, ?, ?)
            ON DUPLICATE KEY UPDATE rating = VALUES(rating), note = VALUES(note)
            """;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, recipeId);
            ps.setInt(2, Math.max(0, Math.min(5, rating)));
            ps.setString(3, note == null ? "" : note.trim());
            ps.executeUpdate();
        }
    }

    public List<RecipeNote> loadAllRecipeNotes() throws SQLException {
        List<RecipeNote> notes = new ArrayList<>();
        String sql = "SELECT recipe_id, rating, note FROM recipe_notes ORDER BY updated_at DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                notes.add(new RecipeNote(
                    rs.getInt("recipe_id"),
                    rs.getInt("rating"),
                    rs.getString("note")
                ));
            }
        }
        return notes;
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) return "";
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
