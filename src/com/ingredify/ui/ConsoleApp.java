package com.ingredify.ui;

import com.ingredify.db.DatabaseConnection;
import com.ingredify.db.RecipeDAO;
import com.ingredify.dsa.RecentHistoryStack;
import com.ingredify.dsa.RecipeMatcher;
import com.ingredify.model.MealPlanEntry;
import com.ingredify.model.NutritionInfo;
import com.ingredify.model.Recipe;
import com.ingredify.model.RecipeMatch;
import com.ingredify.model.RecipeNote;
import com.ingredify.model.ShoppingItem;
import com.ingredify.service.JsonDatasetParser;
import com.ingredify.service.NutritionCalculator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;

/**
 * Interactive, attractive Console UI for Ingredify backed by MySQL via JDBC.
 */
public class ConsoleApp {
    private static final Path[] DATASET_CANDIDATES = {
        Path.of("..", "dataset", "cleaned_recipes.json"),
        Path.of("dataset", "cleaned_recipes.json")
    };
    private static final int BOX_WIDTH = 78;
    private static final int LINE_WIDTH = 78;

    private static final String[] DIET_OPTIONS = {
        "Vegetarian", "Non-Vegetarian", "Eggetarian", "Vegan",
        "Sattvic", "Diabetic", "High Protein", "Gluten Free"
    };

    private static final String[] DIET_LABELS = {
        "Vegetarian", "Non-Vegetarian", "Eggetarian", "Vegan",
        "Sattvic (No Onion, No Garlic)", "Diabetic Friendly", "High Protein", "Gluten Free"
    };

    private static final String[] DAYS_OF_WEEK = {
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };

    private static final String[] MEAL_SLOTS = {
        "Breakfast", "Lunch", "Snack", "Dinner"
    };

    private final Scanner scanner = new Scanner(System.in);
    private final RecipeDAO recipeDAO = new RecipeDAO();
    private final RecipeMatcher matcher = new RecipeMatcher();
    private final RecentHistoryStack recentHistory = new RecentHistoryStack(15);
    private final Set<String> pantry = new LinkedHashSet<>();
    private String dbStatus = "MySQL via JDBC";

    private static class FilterOptions {
        String diet = "";
        String dietLabel = "Any";
        String cuisine = "";
        int maxPrepMinutes = 0;

        void clear() {
            diet = "";
            dietLabel = "Any";
            cuisine = "";
            maxPrepMinutes = 0;
        }

        String timeLabel() {
            return maxPrepMinutes > 0 ? ("Under " + maxPrepMinutes + " min") : "Any";
        }

        String summary() {
            List<String> parts = new ArrayList<>();
            if (!diet.isEmpty()) parts.add("Diet: " + dietLabel);
            if (!cuisine.isEmpty()) parts.add("Cuisine: " + cuisine);
            if (maxPrepMinutes > 0) parts.add("Time: <= " + maxPrepMinutes + " min");
            return parts.isEmpty() ? "None (showing all)" : String.join("  |  ", parts);
        }
    }

    public void start() {
        printWelcomeBanner();

        if (!initializeApp()) {
            return;
        }

        boolean running = true;
        while (running) {
            printMainMenu();
            String choice = prompt("  Select an option (0-9)");
            switch (choice) {
                case "1" -> whatCanICookFlow();
                case "2" -> managePantryMenu();
                case "3" -> browseAndSearchMenu();
                case "4" -> openRecipeByIdPrompt();
                case "5" -> shoppingListMenu();
                case "6" -> mealPlannerMenu();
                case "7" -> favoritesRatedAndRecentMenu();
                case "8" -> manageCustomRecipesMenu();
                case "9" -> databaseAndSettingsMenu();
                case "0" -> {
                    System.out.println("\n" + ConsoleTheme.green("  Happy cooking! See you next meal.\n"));
                    running = false;
                }
                default -> System.out.println(ConsoleTheme.warn("Please enter a number from 0 to 9."));
            }
        }
    }

    private boolean initializeApp() {
        System.out.println(ConsoleTheme.info("Connecting to MySQL via JDBC..."));
        try {
            dbStatus = DatabaseConnection.getDatabaseStatusSummary();
            recipeDAO.ensureTablesExist();
            int count = recipeDAO.getRecipeCount();

            if (count == 0) {
                Path datasetPath = resolveDatasetPath();
                if (datasetPath != null) {
                    System.out.println(ConsoleTheme.warn("Your MySQL recipe table is currently empty."));
                    String ans = prompt("  Import 3,200+ Indian recipes into MySQL now? (Y/n)");
                    if (ans.isEmpty() || ans.equalsIgnoreCase("y") || ans.equalsIgnoreCase("yes")) {
                        importStarterRecipes(datasetPath);
                    }
                }
            }

            reloadRecipesAndPantry();
            System.out.println(ConsoleTheme.ok(
                String.format("Connected to %s | %d recipes loaded | %d pantry item(s).",
                    ConsoleTheme.bold(dbStatus), matcher.getIndexedRecipeCount(), pantry.size())
            ));
            return true;
        } catch (SQLException e) {
            System.out.println("\n" + ConsoleTheme.err("Could not connect to MySQL database via JDBC."));
            System.out.println("      " + e.getMessage());
            System.out.println("\n  Quick checklist:");
            System.out.println("   1. Ensure MySQL Server is running on localhost:3306.");
            System.out.println("   2. Verify db.user & db.password in 'db.properties'.");
            return false;
        }
    }

    private void reloadRecipesAndPantry() throws SQLException {
        List<Recipe> recipes = recipeDAO.loadAllRecipes();
        matcher.rebuildIndex(recipes);
        pantry.clear();
        pantry.addAll(recipeDAO.loadPantryItems());
    }

    private void printWelcomeBanner() {
        System.out.println();
        ConsoleTheme.printBoxTop("INGREDIFY  ·  PANTRY-TO-PLATE KITCHEN", BOX_WIDTH);
        ConsoleTheme.printBoxLine(
            ConsoleTheme.bold("Turn ingredients at home into delicious Indian dishes"),
            BOX_WIDTH
        );
        ConsoleTheme.printBoxLine(
            ConsoleTheme.dim("Powered by Java + MySQL JDBC + Simple Data Structures"),
            BOX_WIDTH
        );
        ConsoleTheme.printBoxBottom(BOX_WIDTH);
    }

    private void printMainMenu() {
        int shoppingCount = 0;
        int mealPlanCount = 0;
        int favCount = 0;
        try {
            for (ShoppingItem s : recipeDAO.loadShoppingList()) {
                if (!s.isBought()) shoppingCount++;
            }
            mealPlanCount = recipeDAO.loadMealPlan().size();
            favCount = recipeDAO.getFavoriteRecipeIds().size();
        } catch (SQLException ignored) {}

        System.out.println();
        ConsoleTheme.printBoxTop("KITCHEN DASHBOARD", BOX_WIDTH);
        ConsoleTheme.printBoxLine(
            ConsoleTheme.green("● ") + ConsoleTheme.bold(dbStatus) +
            ConsoleTheme.dim("  |  Recipes: ") + ConsoleTheme.accent(String.valueOf(matcher.getIndexedRecipeCount())),
            BOX_WIDTH
        );
        String pantrySummary = pantry.isEmpty()
            ? ConsoleTheme.amber("Empty — add ingredients in Option 2")
            : ConsoleTheme.green(pantry.size() + " items") + ConsoleTheme.dim(" (" + truncate(String.join(", ", pantry), 44) + ")");
        ConsoleTheme.printBoxLine("Pantry: " + pantrySummary, BOX_WIDTH);
        ConsoleTheme.printBoxLine(
            "Favorites: " + ConsoleTheme.yellow(String.valueOf(favCount)) +
            "   |   Shopping To-Buy: " + ConsoleTheme.cyan(String.valueOf(shoppingCount)) +
            "   |   Planned Meals: " + ConsoleTheme.magenta(String.valueOf(mealPlanCount)),
            BOX_WIDTH
        );
        ConsoleTheme.printBoxDivider(BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.accent("1.") + " What Can I Cook?            " + ConsoleTheme.dim("Best matches & 'Almost Ready' dishes"), BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.accent("2.") + " My Kitchen Pantry           " + ConsoleTheme.dim("Add, quick-add bundles, remove items"), BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.accent("3.") + " Browse, Search & Surprise   " + ConsoleTheme.dim("Search by keyword, filter, or random pick"), BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.accent("4.") + " Open a Recipe by #ID        " + ConsoleTheme.dim("Ingredients, nutrition, cook mode & notes"), BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.accent("5.") + " Shopping List               " + ConsoleTheme.dim("Track missing ingredients in MySQL"), BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.accent("6.") + " Weekly Meal Planner         " + ConsoleTheme.dim("Plan Mon-Sun meals & auto-build shopping list"), BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.accent("7.") + " Favorites, Rated & Recent   " + ConsoleTheme.dim("Saved dishes, 5-star notes & view history"), BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.accent("8.") + " My Custom Recipes           " + ConsoleTheme.dim("Add or remove your own recipes in MySQL"), BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.accent("9.") + " Database & Settings         " + ConsoleTheme.dim("JDBC status, collection stats, colors & reset"), BOX_WIDTH);
        ConsoleTheme.printBoxLine(ConsoleTheme.dim("0. Exit"), BOX_WIDTH);
        ConsoleTheme.printBoxBottom(BOX_WIDTH);
    }

    // =========================================================================
    // 1. WHAT CAN I COOK? (Best Matches + Almost Ready Mode)
    // =========================================================================

    private void whatCanICookFlow() {
        if (pantry.isEmpty()) {
            System.out.println("\n" + ConsoleTheme.warn("Your pantry is empty! Let's add a few ingredients first."));
            String go = prompt("  Go to My Kitchen Pantry now? (Y/n)");
            if (go.isEmpty() || go.equalsIgnoreCase("y") || go.equalsIgnoreCase("yes")) {
                managePantryMenu();
            }
            if (pantry.isEmpty()) return;
        }

        FilterOptions filters = new FilterOptions();
        int limit = 15;
        boolean almostReadyOnly = false;

        String quick = prompt("\n  Press Enter for best matches, 'a' for Almost Ready (missing <=2), or 'f' for filters");
        if (quick.equalsIgnoreCase("f")) {
            editFiltersMenu(filters);
        } else if (quick.equalsIgnoreCase("a")) {
            almostReadyOnly = true;
        }

        while (true) {
            List<RecipeMatch> matches = almostReadyOnly
                ? matcher.findAlmostReadyMatches(pantry, 2, filters.diet, filters.cuisine, filters.maxPrepMinutes, limit)
                : matcher.findTopMatches(pantry, filters.diet, filters.cuisine, filters.maxPrepMinutes, limit);

            System.out.println();
            String heading = almostReadyOnly
                ? "ALMOST READY DISHES (MISSING <= 2 ITEMS)"
                : "RECOMMENDED DISHES FOR YOUR PANTRY";
            ConsoleTheme.printBoxTop(heading, BOX_WIDTH);
            System.out.println("  " + ConsoleTheme.dim("Filters: ") + filters.summary());
            System.out.println(ConsoleTheme.dim("  " + "─".repeat(BOX_WIDTH)));

            if (matches.isEmpty()) {
                System.out.println(ConsoleTheme.warn("No dishes matched your current pantry + filters."));
                System.out.println(ConsoleTheme.info("Tip: Clear a filter or add 1-2 staple ingredients to your pantry."));
            } else {
                System.out.printf("  %-5s │ %-17s │ %-16s │ %-8s │ %-24s%n",
                    "#ID", "Match", "Ingredients", "Time", "Dish Name");
                System.out.println("  ──────┼───────────────────┼──────────────────┼──────────┼─────────────────────────");

                for (RecipeMatch m : matches) {
                    Recipe r = m.getRecipe();
                    String bar = ConsoleTheme.matchBar(m.getMatchPercent());
                    String haveNeed = String.format("%d have, %d need",
                        m.getMatchedIngredients().size(), m.getMissingIngredients().size());
                    System.out.printf("  %-5s │ %s %3d%% │ %-16s │ %4d min │ %s %s%n",
                        ConsoleTheme.cyan(String.valueOf(r.getId())),
                        bar, m.getMatchPercent(), haveNeed,
                        r.getPrepTimeMinutes(),
                        ConsoleTheme.dietBadge(r.getDiet()),
                        truncate(r.getName(), 22));
                }
            }

            System.out.println(ConsoleTheme.dim("  " + "─".repeat(BOX_WIDTH)));
            String modeToggle = almostReadyOnly ? "[a] All Matches" : "[a] Almost Ready (<=2 missing)";
            String action = prompt("  #ID open | " + modeToggle + " | [f] Filters | [m] More | [0] Back");
            if (action.equals("0") || action.isEmpty()) {
                return;
            } else if (action.equalsIgnoreCase("f")) {
                editFiltersMenu(filters);
            } else if (action.equalsIgnoreCase("a")) {
                almostReadyOnly = !almostReadyOnly;
            } else if (action.equalsIgnoreCase("m")) {
                limit += 15;
            } else {
                openRecipeFromInput(action);
            }
        }
    }

    // =========================================================================
    // CLEAN NUMBERED FILTER BUILDER
    // =========================================================================

    private void editFiltersMenu(FilterOptions filters) {
        while (true) {
            System.out.println();
            ConsoleTheme.printBoxTop("CHOOSE FILTERS", 66);
            ConsoleTheme.printBoxLine("1. Diet         : " + ConsoleTheme.bold(filters.dietLabel), 66);
            ConsoleTheme.printBoxLine("2. Cuisine      : " + ConsoleTheme.bold(filters.cuisine.isEmpty() ? "Any" : filters.cuisine), 66);
            ConsoleTheme.printBoxLine("3. Cooking Time : " + ConsoleTheme.bold(filters.timeLabel()), 66);
            ConsoleTheme.printBoxBottom(66);
            String pick = prompt("  Enter to apply | Pick 1-3 to change | [c] Clear all");

            if (pick.isEmpty()) {
                return;
            } else if (pick.equalsIgnoreCase("c")) {
                filters.clear();
                System.out.println(ConsoleTheme.ok("Filters cleared."));
            } else if (pick.equals("1")) {
                pickDietFilter(filters);
            } else if (pick.equals("2")) {
                pickCuisineFilter(filters);
            } else if (pick.equals("3")) {
                pickTimeFilter(filters);
            } else {
                System.out.println(ConsoleTheme.warn("Please choose 1, 2, 3, c, or press Enter."));
            }
        }
    }

    private void pickDietFilter(FilterOptions filters) {
        System.out.println("\n  Pick a diet preference:");
        System.out.println("    [0] Any diet");
        for (int i = 0; i < DIET_LABELS.length; i++) {
            System.out.printf("    [%d] %s%n", i + 1, DIET_LABELS[i]);
        }
        int idx = promptInt("  Choice", -1);
        if (idx == 0) {
            filters.diet = "";
            filters.dietLabel = "Any";
        } else if (idx >= 1 && idx <= DIET_OPTIONS.length) {
            filters.diet = DIET_OPTIONS[idx - 1];
            filters.dietLabel = DIET_LABELS[idx - 1];
        } else if (idx != -1) {
            System.out.println(ConsoleTheme.warn("Invalid choice, keeping current diet filter."));
        }
    }

    private void pickCuisineFilter(FilterOptions filters) {
        List<Map.Entry<String, Integer>> top = matcher.getTopCuisines(12);
        System.out.println("\n  Pick a cuisine style:");
        System.out.println("    [0] Any cuisine");
        for (int i = 0; i < top.size(); i += 2) {
            String left = String.format("[%2d] %-22s (%d)",
                i + 1, truncate(top.get(i).getKey(), 22), top.get(i).getValue());
            String right = "";
            if (i + 1 < top.size()) {
                right = String.format("[%2d] %-22s (%d)",
                    i + 2, truncate(top.get(i + 1).getKey(), 22), top.get(i + 1).getValue());
            }
            System.out.printf("    %-34s  %s%n", left, right);
        }
        int searchOption = top.size() + 1;
        System.out.printf("    [%2d] Search all cuisines by name%n", searchOption);

        int idx = promptInt("  Choice", -1);
        if (idx == 0) {
            filters.cuisine = "";
        } else if (idx >= 1 && idx <= top.size()) {
            filters.cuisine = top.get(idx - 1).getKey();
        } else if (idx == searchOption) {
            String q = prompt("  Type part of cuisine name (e.g. Kashmiri, Chettinad, Parsi)");
            if (q.isEmpty()) return;
            List<String> matches = new ArrayList<>();
            for (String c : matcher.getAvailableCuisines()) {
                if (c.toLowerCase().contains(q.toLowerCase())) {
                    matches.add(c);
                }
            }
            if (matches.isEmpty()) {
                System.out.println(ConsoleTheme.warn("No cuisine found matching '" + q + "'."));
            } else if (matches.size() == 1) {
                filters.cuisine = matches.get(0);
            } else {
                System.out.println("  Matching cuisines:");
                for (int i = 0; i < matches.size(); i++) {
                    System.out.printf("    [%d] %s%n", i + 1, matches.get(i));
                }
                int pick = promptInt("  Pick number", 0);
                if (pick >= 1 && pick <= matches.size()) {
                    filters.cuisine = matches.get(pick - 1);
                }
            }
        }
    }

    private void pickTimeFilter(FilterOptions filters) {
        System.out.println("\n  Maximum cooking / prep time:");
        System.out.println("    [0] Any time");
        System.out.println("    [1] Quick      (20 mins or less)");
        System.out.println("    [2] Everyday   (45 mins or less)");
        System.out.println("    [3] Leisurely  (90 mins or less)");
        System.out.println("    [4] Custom minutes");

        int idx = promptInt("  Choice", -1);
        switch (idx) {
            case 0 -> filters.maxPrepMinutes = 0;
            case 1 -> filters.maxPrepMinutes = 20;
            case 2 -> filters.maxPrepMinutes = 45;
            case 3 -> filters.maxPrepMinutes = 90;
            case 4 -> {
                int custom = promptInt("  Enter max minutes", 0);
                if (custom >= 0) filters.maxPrepMinutes = custom;
            }
            default -> {
                if (idx != -1) System.out.println(ConsoleTheme.warn("Invalid choice."));
            }
        }
    }

    // =========================================================================
    // 2. MY KITCHEN PANTRY
    // =========================================================================

    private void managePantryMenu() {
        while (true) {
            System.out.println();
            ConsoleTheme.printBoxTop("MY KITCHEN PANTRY", BOX_WIDTH);
            printWrapped("  Items (" + pantry.size() + "): "
                + (pantry.isEmpty() ? "Empty" : String.join(", ", pantry)), LINE_WIDTH);
            System.out.println(ConsoleTheme.dim("  " + "─".repeat(BOX_WIDTH)));
            System.out.println("  1. Add ingredients (with smart suggestions)");
            System.out.println("  2. Quick-add common kitchen staple bundles");
            System.out.println("  3. Remove an item");
            System.out.println("  4. Clear entire pantry");
            System.out.println("  0. Back to main menu");

            String cmd = prompt("  Choose");
            try {
                switch (cmd) {
                    case "1" -> addIngredientsFriendly();
                    case "2" -> quickAddStaplesMenu();
                    case "3" -> removePantryItemFriendly();
                    case "4" -> {
                        if (pantry.isEmpty()) {
                            System.out.println(ConsoleTheme.info("Pantry is already empty."));
                        } else {
                            String confirm = prompt("  Clear all " + pantry.size() + " items? (y/N)");
                            if (confirm.equalsIgnoreCase("y")) {
                                pantry.clear();
                                recipeDAO.clearPantry();
                                System.out.println(ConsoleTheme.ok("Pantry cleared in MySQL."));
                            }
                        }
                    }
                    case "0", "" -> { return; }
                    default -> System.out.println(ConsoleTheme.warn("Please enter 0-4."));
                }
            } catch (SQLException e) {
                System.out.println(ConsoleTheme.err("Could not save pantry change: " + e.getMessage()));
            }
        }
    }

    private void addIngredientsFriendly() throws SQLException {
        String input = prompt("  Type ingredient(s) separated by commas (e.g. onion, tomato, pot)");
        if (input.isEmpty()) return;

        for (String rawPart : input.split(",")) {
            String term = rawPart.trim().toLowerCase();
            if (term.isEmpty()) continue;

            List<String> suggestions = matcher.suggestIngredients(term, 8);
            boolean exactKnown = suggestions.contains(term);

            if (exactKnown || suggestions.isEmpty() || term.contains(" ")) {
                addSinglePantryItem(term);
            } else {
                System.out.println("\n  Suggestions matching '" + term + "':");
                System.out.printf("    [0] Add '%s' as typed%n", term);
                for (int i = 0; i < suggestions.size(); i++) {
                    System.out.printf("    [%d] %s%n", i + 1, suggestions.get(i));
                }
                int pick = promptInt("  Pick number (Enter for 0)", 0);
                if (pick >= 1 && pick <= suggestions.size()) {
                    addSinglePantryItem(suggestions.get(pick - 1));
                } else {
                    addSinglePantryItem(term);
                }
            }
        }
    }

    private void addSinglePantryItem(String item) throws SQLException {
        if (pantry.add(item)) {
            recipeDAO.addPantryItem(item);
            System.out.println(ConsoleTheme.ok("Added to pantry: " + item));
        } else {
            System.out.println(ConsoleTheme.info("Already in pantry: " + item));
        }
    }

    private void quickAddStaplesMenu() throws SQLException {
        System.out.println("\n  Quick-add a starter bundle:");
        System.out.println("    [1] Everyday Veggies   (onion, tomato, potato, garlic, ginger, green chilli)");
        System.out.println("    [2] Spices & Oils      (turmeric powder, cumin seeds, mustard seeds, salt, oil, ghee)");
        System.out.println("    [3] Grains & Lentils   (rice, wheat flour, toor dal, moong dal, besan)");
        System.out.println("    [4] Dairy & Proteins   (curd, milk, paneer, eggs, butter)");
        System.out.println("    [5] Add ALL Essentials (Veggies + Spices + Rice)");
        System.out.println("    [0] Cancel");

        String pick = prompt("  Pick bundle");
        List<String> toAdd = switch (pick) {
            case "1" -> List.of("onion", "tomato", "potato", "garlic", "ginger", "green chilli");
            case "2" -> List.of("turmeric powder", "cumin seeds", "mustard seeds", "salt", "oil", "ghee");
            case "3" -> List.of("rice", "wheat flour", "toor dal", "moong dal", "besan");
            case "4" -> List.of("curd", "milk", "paneer", "eggs", "butter");
            case "5" -> List.of("onion", "tomato", "potato", "garlic", "ginger",
                "turmeric powder", "cumin seeds", "salt", "oil", "rice");
            default -> List.of();
        };

        for (String item : toAdd) {
            addSinglePantryItem(item);
        }
    }

    private void removePantryItemFriendly() throws SQLException {
        if (pantry.isEmpty()) {
            System.out.println(ConsoleTheme.info("Pantry is empty."));
            return;
        }
        List<String> items = new ArrayList<>(pantry);
        System.out.println("\n  Select item to remove:");
        for (int i = 0; i < items.size(); i++) {
            System.out.printf("    [%d] %s%n", i + 1, items.get(i));
        }
        String input = prompt("  Enter number or ingredient name (Enter to cancel)");
        if (input.isEmpty()) return;

        String target = null;
        try {
            int idx = Integer.parseInt(input) - 1;
            if (idx >= 0 && idx < items.size()) target = items.get(idx);
        } catch (NumberFormatException ignored) {
            target = input.toLowerCase();
        }

        if (target != null && pantry.remove(target)) {
            recipeDAO.removePantryItem(target);
            System.out.println(ConsoleTheme.ok("Removed: " + target));
        } else {
            System.out.println(ConsoleTheme.warn("Item not found in pantry."));
        }
    }

    // =========================================================================
    // 3. BROWSE, SEARCH & SURPRISE ME
    // =========================================================================

    private void browseAndSearchMenu() {
        while (true) {
            System.out.println();
            ConsoleTheme.printBoxTop("BROWSE, SEARCH & DISCOVER", 64);
            ConsoleTheme.printBoxLine("1. Search & Browse All Recipes (with filters & sorting)", 64);
            ConsoleTheme.printBoxLine("2. Surprise Me! (Pick a random dish for today)", 64);
            ConsoleTheme.printBoxLine("3. Quick 20-Minute Meals", 64);
            ConsoleTheme.printBoxLine("0. Back to main menu", 64);
            ConsoleTheme.printBoxBottom(64);

            String choice = prompt("  Select");
            switch (choice) {
                case "1" -> browseAndSearchFlow("", new FilterOptions());
                case "2" -> surpriseMeFlow();
                case "3" -> {
                    FilterOptions quick = new FilterOptions();
                    quick.maxPrepMinutes = 20;
                    browseAndSearchFlow("", quick);
                }
                case "0", "" -> { return; }
                default -> System.out.println(ConsoleTheme.warn("Please enter 0-3."));
            }
        }
    }

    private void surpriseMeFlow() {
        FilterOptions filters = new FilterOptions();
        String pick = prompt("\n  Any preference? [1] Vegetarian | [2] Quick (<=25 min) | [Enter] Any dish");
        if (pick.equals("1")) {
            filters.diet = "Vegetarian";
        } else if (pick.equals("2")) {
            filters.maxPrepMinutes = 25;
        }

        while (true) {
            Recipe randomDish = matcher.pickRandomRecipe(filters.diet, filters.maxPrepMinutes);
            if (randomDish == null) {
                System.out.println(ConsoleTheme.warn("No matching recipes found."));
                return;
            }
            System.out.println();
            ConsoleTheme.printBoxTop("CHEF'S RANDOM PICK", BOX_WIDTH);
            ConsoleTheme.printBoxLine(
                ConsoleTheme.cyan("#" + randomDish.getId()) + "  " + ConsoleTheme.bold(randomDish.getName()) + "  " + ConsoleTheme.dietBadge(randomDish.getDiet()),
                BOX_WIDTH
            );
            ConsoleTheme.printBoxLine(
                String.format("Cuisine: %s  |  Course: %s  |  Time: %d min  |  Ingredients: %d",
                    randomDish.getCuisine(), randomDish.getCourse(), randomDish.getPrepTimeMinutes(), randomDish.getIngredients().size()),
                BOX_WIDTH
            );
            ConsoleTheme.printBoxBottom(BOX_WIDTH);

            String cmd = prompt("  [o] Open full recipe | [r] Spin again | [0] Back");
            if (cmd.equalsIgnoreCase("o")) {
                showRecipeDetails(randomDish.getId());
                return;
            } else if (!cmd.equalsIgnoreCase("r")) {
                return;
            }
        }
    }

    private void browseAndSearchFlow(String initialKeyword, FilterOptions filters) {
        String keyword = initialKeyword;
        if (keyword.isEmpty() && filters.maxPrepMinutes == 0) {
            keyword = prompt("\n  Search by dish name or ingredient (Enter to browse all)");
        }
        String sortBy = "name";
        int page = 0;
        final int pageSize = 12;

        while (true) {
            List<Recipe> results = matcher.searchRecipes(
                keyword, filters.diet, filters.cuisine, filters.maxPrepMinutes, sortBy
            );

            System.out.println();
            ConsoleTheme.printBoxTop("BROWSE RECIPES", BOX_WIDTH);
            System.out.println("  Search : " + (keyword.isEmpty() ? "All dishes" : "'" + keyword + "'")
                + "   |   Sort: " + sortLabel(sortBy));
            System.out.println("  Filters: " + filters.summary());
            System.out.println(ConsoleTheme.dim("  " + "─".repeat(BOX_WIDTH)));

            if (results.isEmpty()) {
                System.out.println(ConsoleTheme.warn("No recipes found. Try changing your search word or clearing filters."));
                page = 0;
            } else {
                int totalPages = (int) Math.ceil(results.size() / (double) pageSize);
                if (page >= totalPages) page = totalPages - 1;
                int from = page * pageSize;
                int to = Math.min(from + pageSize, results.size());

                System.out.printf("  Showing %d-%d of %d recipes (Page %d of %d)%n%n",
                    from + 1, to, results.size(), page + 1, totalPages);
                System.out.printf("  %-5s │ %-33s │ %-18s │ %-7s%n", "#ID", "Dish Name", "Diet", "Time");
                System.out.println("  ──────┼───────────────────────────────────┼────────────────────┼────────");
                for (int i = from; i < to; i++) {
                    Recipe r = results.get(i);
                    System.out.printf("  %-5s │ %-33s │ %-18s │ %3d min%n",
                        ConsoleTheme.cyan(String.valueOf(r.getId())),
                        truncate(r.getName(), 33),
                        truncate(r.getDiet(), 18),
                        r.getPrepTimeMinutes());
                }
            }

            System.out.println(ConsoleTheme.dim("  " + "─".repeat(BOX_WIDTH)));
            String nav = prompt("  #ID open | [n] Next | [p] Prev | [f] Filters | [s] Sort | [k] Keyword | [0] Back");
            if (nav.equals("0") || nav.isEmpty()) {
                return;
            } else if (nav.equalsIgnoreCase("n")) {
                if ((page + 1) * pageSize < results.size()) page++;
                else System.out.println(ConsoleTheme.info("Already on the last page."));
            } else if (nav.equalsIgnoreCase("p")) {
                if (page > 0) page--;
                else System.out.println(ConsoleTheme.info("Already on the first page."));
            } else if (nav.equalsIgnoreCase("f")) {
                editFiltersMenu(filters);
                page = 0;
            } else if (nav.equalsIgnoreCase("k")) {
                keyword = prompt("  New search keyword (Enter for all)");
                page = 0;
            } else if (nav.equalsIgnoreCase("s")) {
                sortBy = pickSortOrder();
                page = 0;
            } else {
                openRecipeFromInput(nav);
            }
        }
    }

    private String pickSortOrder() {
        System.out.println("\n  Sort recipes by:");
        System.out.println("    [1] Name (A - Z)");
        System.out.println("    [2] Fastest cooking time");
        System.out.println("    [3] Fewest ingredients");
        String pick = prompt("  Choice");
        return switch (pick) {
            case "2" -> "time";
            case "3" -> "ingredients";
            default -> "name";
        };
    }

    private static String sortLabel(String sortBy) {
        return switch (sortBy) {
            case "time" -> "Fastest first";
            case "ingredients" -> "Fewest ingredients";
            default -> "A-Z";
        };
    }

    // =========================================================================
    // 4. OPEN RECIPE DETAILS + GUIDED COOKING MODE + SUBSTITUTIONS + NOTES
    // =========================================================================

    private void openRecipeByIdPrompt() {
        int id = promptInt("\n  Enter Recipe #ID (0 to go back)", 0);
        if (id > 0) {
            showRecipeDetails(id);
        }
    }

    private void openRecipeFromInput(String input) {
        try {
            int id = Integer.parseInt(input);
            if (id > 0) showRecipeDetails(id);
        } catch (NumberFormatException e) {
            System.out.println(ConsoleTheme.warn("Invalid command or recipe ID."));
        }
    }

    private void showRecipeDetails(int recipeId) {
        Recipe recipe = matcher.getRecipeById(recipeId);
        if (recipe == null) {
            System.out.println(ConsoleTheme.warn("Sorry, Recipe #" + recipeId + " was not found."));
            return;
        }

        recentHistory.push(recipe);
        NutritionInfo nutrition = NutritionCalculator.calculate(recipe);

        while (true) {
            boolean isFav = false;
            RecipeNote note = null;
            try {
                isFav = recipeDAO.isFavorite(recipeId);
                note = recipeDAO.getRecipeNote(recipeId);
            } catch (SQLException ignored) {}

            System.out.println();
            ConsoleTheme.printBoxTop("RECIPE #" + recipe.getId(), BOX_WIDTH);
            String favTag = isFav ? ConsoleTheme.yellow(" ★ FAVORITE") : "";
            ConsoleTheme.printBoxLine(
                ConsoleTheme.bold(recipe.getName()) + "  " + ConsoleTheme.dietBadge(recipe.getDiet()) + favTag,
                BOX_WIDTH
            );
            ConsoleTheme.printBoxDivider(BOX_WIDTH);

            System.out.printf("  Cuisine: %s  |  Course: %s  |  Time: %d min%n",
                ConsoleTheme.cyan(recipe.getCuisine()), recipe.getCourse(), recipe.getPrepTimeMinutes());
            System.out.println("  " + ConsoleTheme.dim(nutrition.toString()));

            if (note != null && (note.getRating() > 0 || !note.getNote().isEmpty())) {
                System.out.print("  Your Rating: " + ConsoleTheme.starRating(note.getRating()));
                if (!note.getNote().isEmpty()) {
                    System.out.print("   |   Note: " + ConsoleTheme.cyan(note.getNote()));
                }
                System.out.println();
            }

            if (recipe.getDescription() != null && !recipe.getDescription().isBlank()) {
                System.out.println();
                printWrapped("  " + recipe.getDescription(), LINE_WIDTH);
            }

            List<String> expandedPantry = matcher.expandUserIngredients(pantry);
            int haveCount = 0;
            List<String> missingList = new ArrayList<>();

            System.out.println("\n  " + ConsoleTheme.bold("INGREDIENTS (" + recipe.getIngredients().size() + ")"));
            System.out.println(ConsoleTheme.dim("  ──────────────────────────────────────────────────────────────────────────"));
            for (String ing : recipe.getIngredients()) {
                boolean have = !expandedPantry.isEmpty() && RecipeMatcher.matchesUserIngredient(ing, expandedPantry);
                if (have) {
                    haveCount++;
                } else {
                    missingList.add(ing);
                }

                if (pantry.isEmpty()) {
                    System.out.printf("    [•] %s%n", ing);
                } else if (have) {
                    System.out.printf("    [%s] %s%n", ConsoleTheme.green("✓"), ing);
                } else {
                    System.out.printf("    [%s] %s%n", ConsoleTheme.red(" "), ing);
                    String subTip = RecipeMatcher.getSubstitutionTip(ing);
                    if (subTip != null) {
                        System.out.println("        " + ConsoleTheme.cyan("↳ Substitute: " + subTip));
                    }
                }
            }

            if (!pantry.isEmpty()) {
                String readyMsg = missingList.isEmpty()
                    ? ConsoleTheme.green(" (You can make this right now!)")
                    : ConsoleTheme.amber(" (" + missingList.size() + " missing)");
                System.out.printf("%n  Pantry readiness: %d of %d ingredients ready%s%n",
                    haveCount, recipe.getIngredients().size(), readyMsg);
            }

            System.out.println("\n  " + ConsoleTheme.bold("COOKING STEPS (" + recipe.getSteps().size() + ")"));
            System.out.println(ConsoleTheme.dim("  ──────────────────────────────────────────────────────────────────────────"));
            int stepNum = 1;
            for (String step : recipe.getSteps()) {
                printWrapped(String.format("  %d. %s", stepNum++, step), LINE_WIDTH);
            }
            ConsoleTheme.printBoxBottom(BOX_WIDTH);

            String favAction = isFav ? "[f] Unfavorite" : "[f] Favorite";
            String cmd = prompt("  [c] Cook Step-by-Step | " + favAction + " | [s] Add Missing to Shopping | [m] Meal Plan | [r] Rate/Note | [0] Back");
            if (cmd.equals("0") || cmd.isEmpty()) {
                return;
            } else if (cmd.equalsIgnoreCase("c")) {
                startCookingMode(recipe);
            } else if (cmd.equalsIgnoreCase("f")) {
                toggleFavorite(recipe.getId(), isFav);
            } else if (cmd.equalsIgnoreCase("s")) {
                List<String> toAdd = missingList.isEmpty() ? recipe.getIngredients() : missingList;
                addIngredientsToShoppingList(toAdd, recipe.getName());
            } else if (cmd.equalsIgnoreCase("m")) {
                addRecipeToMealPlanPrompt(recipe);
            } else if (cmd.equalsIgnoreCase("r")) {
                rateAndNoteRecipe(recipe);
            } else {
                System.out.println(ConsoleTheme.warn("Please choose c, f, s, m, r, or 0."));
            }
        }
    }

    private void startCookingMode(Recipe recipe) {
        List<String> steps = recipe.getSteps();
        if (steps.isEmpty()) {
            System.out.println(ConsoleTheme.warn("This recipe does not have step-by-step instructions."));
            return;
        }

        int idx = 0;
        while (true) {
            System.out.println();
            ConsoleTheme.printBoxTop("COOKING MODE: " + truncate(recipe.getName(), 45), BOX_WIDTH);
            ConsoleTheme.printBoxLine(
                "Step " + (idx + 1) + " of " + steps.size() + "   " + ConsoleTheme.progressBar(idx + 1, steps.size()),
                BOX_WIDTH
            );
            ConsoleTheme.printBoxDivider(BOX_WIDTH);
            System.out.println();
            printWrapped("  " + ConsoleTheme.bold(steps.get(idx)), LINE_WIDTH);
            System.out.println();
            ConsoleTheme.printBoxBottom(BOX_WIDTH);

            String nextLabel = (idx == steps.size() - 1) ? "[Enter] Finish!" : "[Enter/n] Next Step";
            String nav = prompt("  " + nextLabel + " | [p] Previous | [i] Ingredients | [0] Exit");
            if (nav.equals("0")) {
                return;
            } else if (nav.equalsIgnoreCase("p")) {
                if (idx > 0) idx--;
                else System.out.println(ConsoleTheme.info("Already on Step 1."));
            } else if (nav.equalsIgnoreCase("i")) {
                System.out.println("\n  Quick Ingredients Check:");
                for (String ing : recipe.getIngredients()) {
                    System.out.println("    • " + ing);
                }
                prompt("  Press Enter to return to Step " + (idx + 1));
            } else if (nav.isEmpty() || nav.equalsIgnoreCase("n")) {
                if (idx < steps.size() - 1) {
                    idx++;
                } else {
                    System.out.println("\n" + ConsoleTheme.ok("Dish complete! Enjoy your " + ConsoleTheme.bold(recipe.getName()) + "!"));
                    String rateNow = prompt("  Would you like to rate or save a note for this dish? (y/N)");
                    if (rateNow.equalsIgnoreCase("y")) {
                        rateAndNoteRecipe(recipe);
                    }
                    return;
                }
            }
        }
    }

    private void toggleFavorite(int recipeId, boolean currentlyFav) {
        try {
            if (currentlyFav) {
                recipeDAO.removeFavorite(recipeId);
                System.out.println(ConsoleTheme.ok("Removed from Favorites."));
            } else {
                recipeDAO.addFavorite(recipeId);
                System.out.println(ConsoleTheme.ok("Saved to Favorites in MySQL!"));
            }
        } catch (SQLException e) {
            System.out.println(ConsoleTheme.err("Could not update favorite: " + e.getMessage()));
        }
    }

    private void addIngredientsToShoppingList(List<String> items, String recipeName) {
        if (items.isEmpty()) {
            System.out.println(ConsoleTheme.info("Nothing to add."));
            return;
        }
        try {
            int added = recipeDAO.addShoppingItems(items, recipeName);
            System.out.println(ConsoleTheme.ok("Added " + added + " item(s) to your MySQL Shopping List."));
        } catch (SQLException e) {
            System.out.println(ConsoleTheme.err("Could not add to shopping list: " + e.getMessage()));
        }
    }

    private void rateAndNoteRecipe(Recipe recipe) {
        int rating = promptInt("  Rating (1 to 5 stars, 0 to skip)", 5);
        if (rating < 0 || rating > 5) rating = 5;
        String note = prompt("  Personal cooking note (e.g. 'Less salt next time', Enter to leave blank)");
        try {
            recipeDAO.saveRecipeNote(recipe.getId(), rating, note);
            System.out.println(ConsoleTheme.ok("Saved rating & note to MySQL!"));
        } catch (SQLException e) {
            System.out.println(ConsoleTheme.err("Could not save note: " + e.getMessage()));
        }
    }

    // =========================================================================
    // 5. SHOPPING LIST (MySQL-Backed)
    // =========================================================================

    private void shoppingListMenu() {
        while (true) {
            List<ShoppingItem> items;
            try {
                items = recipeDAO.loadShoppingList();
            } catch (SQLException e) {
                System.out.println(ConsoleTheme.err("Could not load shopping list: " + e.getMessage()));
                return;
            }

            System.out.println();
            ConsoleTheme.printBoxTop("MY SHOPPING LIST (MySQL)", BOX_WIDTH);
            if (items.isEmpty()) {
                System.out.println(ConsoleTheme.info("Your shopping list is empty."));
                System.out.println(ConsoleTheme.dim("  Tip: Open any recipe and press [s] to add missing ingredients."));
            } else {
                for (int i = 0; i < items.size(); i++) {
                    ShoppingItem item = items.get(i);
                    String status = item.isBought() ? ConsoleTheme.green("[✓]") : ConsoleTheme.amber("[ ]");
                    String source = item.getRecipeName().isEmpty() ? "" : ConsoleTheme.dim("  (for " + truncate(item.getRecipeName(), 25) + ")");
                    System.out.printf("  %2d. %s %s%s%n", i + 1, status, item.getItemName(), source);
                }
            }
            System.out.println(ConsoleTheme.dim("  " + "─".repeat(BOX_WIDTH)));
            System.out.println("  [t] Toggle bought (#) | [a] Add item | [d] Remove (#) | [b] Clear bought | [c] Clear all | [0] Back");
            String cmd = prompt("  Action");

            try {
                if (cmd.equals("0") || cmd.isEmpty()) {
                    return;
                } else if (cmd.equalsIgnoreCase("t")) {
                    int num = promptInt("  Enter item number to toggle", 0);
                    if (num >= 1 && num <= items.size()) {
                        recipeDAO.toggleShoppingItem(items.get(num - 1).getId());
                    }
                } else if (cmd.equalsIgnoreCase("a")) {
                    String raw = prompt("  Item(s) to add (comma-separated)");
                    if (!raw.isEmpty()) {
                        List<String> toAdd = new ArrayList<>();
                        for (String part : raw.split(",")) {
                            if (!part.isBlank()) toAdd.add(part.trim());
                        }
                        int added = recipeDAO.addShoppingItems(toAdd, "Manual");
                        System.out.println(ConsoleTheme.ok("Added " + added + " item(s)."));
                    }
                } else if (cmd.equalsIgnoreCase("d")) {
                    int num = promptInt("  Enter item number to remove", 0);
                    if (num >= 1 && num <= items.size()) {
                        recipeDAO.removeShoppingItem(items.get(num - 1).getId());
                        System.out.println(ConsoleTheme.ok("Removed item."));
                    }
                } else if (cmd.equalsIgnoreCase("b")) {
                    int cleared = recipeDAO.clearBoughtShoppingItems();
                    System.out.println(ConsoleTheme.ok("Cleared " + cleared + " bought item(s)."));
                } else if (cmd.equalsIgnoreCase("c")) {
                    String confirm = prompt("  Clear entire shopping list? (y/N)");
                    if (confirm.equalsIgnoreCase("y")) {
                        recipeDAO.clearShoppingList();
                        System.out.println(ConsoleTheme.ok("Shopping list cleared."));
                    }
                }
            } catch (SQLException e) {
                System.out.println(ConsoleTheme.err("Shopping list update failed: " + e.getMessage()));
            }
        }
    }

    // =========================================================================
    // 6. WEEKLY MEAL PLANNER (MySQL-Backed)
    // =========================================================================

    private void mealPlannerMenu() {
        while (true) {
            List<MealPlanEntry> entries;
            try {
                entries = recipeDAO.loadMealPlan();
            } catch (SQLException e) {
                System.out.println(ConsoleTheme.err("Could not load meal plan: " + e.getMessage()));
                return;
            }

            Map<String, List<MealPlanEntry>> byDay = new LinkedHashMap<>();
            for (String day : DAYS_OF_WEEK) byDay.put(day, new ArrayList<>());
            for (MealPlanEntry entry : entries) {
                byDay.computeIfAbsent(entry.getDayOfWeek(), k -> new ArrayList<>()).add(entry);
            }

            System.out.println();
            ConsoleTheme.printBoxTop("WEEKLY MEAL PLANNER (MySQL)", BOX_WIDTH);
            if (entries.isEmpty()) {
                System.out.println(ConsoleTheme.info("No meals planned yet for this week."));
            } else {
                for (String day : DAYS_OF_WEEK) {
                    List<MealPlanEntry> dayMeals = byDay.get(day);
                    if (dayMeals.isEmpty()) continue;
                    System.out.println("  " + ConsoleTheme.accent(day));
                    for (MealPlanEntry m : dayMeals) {
                        Recipe r = matcher.getRecipeById(m.getRecipeId());
                        String name = r != null ? r.getName() : ("Recipe #" + m.getRecipeId());
                        System.out.printf("    [Entry %d] %-9s -> #%-4d %s%n",
                            m.getId(), ConsoleTheme.cyan(m.getMealSlot()), m.getRecipeId(), name);
                    }
                }
            }
            System.out.println(ConsoleTheme.dim("  " + "─".repeat(BOX_WIDTH)));
            System.out.println("  [a] Add recipe to a day | [o] Open recipe (#ID) | [r] Remove entry | [s] Build weekly shopping list | [c] Clear week | [0] Back");
            String cmd = prompt("  Action");

            try {
                if (cmd.equals("0") || cmd.isEmpty()) {
                    return;
                } else if (cmd.equalsIgnoreCase("a")) {
                    int id = promptInt("  Enter Recipe #ID to schedule", 0);
                    Recipe r = matcher.getRecipeById(id);
                    if (r == null) {
                        System.out.println(ConsoleTheme.warn("Recipe #" + id + " not found."));
                    } else {
                        addRecipeToMealPlanPrompt(r);
                    }
                } else if (cmd.equalsIgnoreCase("o")) {
                    int id = promptInt("  Enter Recipe #ID to open", 0);
                    if (id > 0) showRecipeDetails(id);
                } else if (cmd.equalsIgnoreCase("r")) {
                    int entryId = promptInt("  Enter Entry ID to remove", 0);
                    if (entryId > 0 && recipeDAO.removeMealPlanEntry(entryId)) {
                        System.out.println(ConsoleTheme.ok("Removed from meal plan."));
                    }
                } else if (cmd.equalsIgnoreCase("s")) {
                    generateWeeklyShoppingList(entries);
                } else if (cmd.equalsIgnoreCase("c")) {
                    String confirm = prompt("  Clear entire weekly meal plan? (y/N)");
                    if (confirm.equalsIgnoreCase("y")) {
                        recipeDAO.clearMealPlan();
                        System.out.println(ConsoleTheme.ok("Meal plan cleared."));
                    }
                }
            } catch (SQLException e) {
                System.out.println(ConsoleTheme.err("Meal plan error: " + e.getMessage()));
            }
        }
    }

    private void addRecipeToMealPlanPrompt(Recipe recipe) {
        System.out.println("\n  Schedule '" + recipe.getName() + "' for which day?");
        for (int i = 0; i < DAYS_OF_WEEK.length; i++) {
            System.out.printf("    [%d] %s%n", i + 1, DAYS_OF_WEEK[i]);
        }
        int dayIdx = promptInt("  Day (1-7)", 0);
        if (dayIdx < 1 || dayIdx > DAYS_OF_WEEK.length) return;

        System.out.println("  Meal slot: [1] Breakfast  [2] Lunch  [3] Snack  [4] Dinner");
        int slotIdx = promptInt("  Slot (1-4)", 4);
        if (slotIdx < 1 || slotIdx > MEAL_SLOTS.length) slotIdx = 4;

        try {
            boolean added = recipeDAO.addMealPlanEntry(DAYS_OF_WEEK[dayIdx - 1], MEAL_SLOTS[slotIdx - 1], recipe.getId());
            if (added) {
                System.out.println(ConsoleTheme.ok("Scheduled for " + DAYS_OF_WEEK[dayIdx - 1] + " (" + MEAL_SLOTS[slotIdx - 1] + ")."));
            } else {
                System.out.println(ConsoleTheme.info("Already scheduled in that slot."));
            }
        } catch (SQLException e) {
            System.out.println(ConsoleTheme.err("Could not schedule meal: " + e.getMessage()));
        }
    }

    private void generateWeeklyShoppingList(List<MealPlanEntry> entries) throws SQLException {
        if (entries.isEmpty()) {
            System.out.println(ConsoleTheme.info("Plan at least 1 meal first."));
            return;
        }
        List<String> expandedPantry = matcher.expandUserIngredients(pantry);
        int totalAdded = 0;
        for (MealPlanEntry entry : entries) {
            Recipe r = matcher.getRecipeById(entry.getRecipeId());
            if (r == null) continue;
            List<String> missing = new ArrayList<>();
            for (String ing : r.getIngredients()) {
                if (expandedPantry.isEmpty() || !RecipeMatcher.matchesUserIngredient(ing, expandedPantry)) {
                    missing.add(ing);
                }
            }
            totalAdded += recipeDAO.addShoppingItems(missing, r.getName());
        }
        System.out.println(ConsoleTheme.ok("Added " + totalAdded + " missing ingredient(s) from your weekly meals to Shopping List!"));
    }

    // =========================================================================
    // 7. FAVORITES, RATED NOTES & RECENTLY VIEWED
    // =========================================================================

    private void favoritesRatedAndRecentMenu() {
        while (true) {
            System.out.println();
            ConsoleTheme.printBoxTop("FAVORITES, RATINGS & HISTORY", 64);
            ConsoleTheme.printBoxLine("1. My Saved Favorites", 64);
            ConsoleTheme.printBoxLine("2. My Rated Recipes & Cooking Notes", 64);
            ConsoleTheme.printBoxLine("3. Recently Viewed Recipes (Stack)", 64);
            ConsoleTheme.printBoxLine("4. Remove a Favorite", 64);
            ConsoleTheme.printBoxLine("0. Back", 64);
            ConsoleTheme.printBoxBottom(64);
            String choice = prompt("  Select");

            switch (choice) {
                case "1" -> {
                    try {
                        List<Integer> favIds = recipeDAO.getFavoriteRecipeIds();
                        if (favIds.isEmpty()) {
                            System.out.println(ConsoleTheme.info("No saved favorites yet."));
                            continue;
                        }
                        System.out.println("\n  Saved Favorites:");
                        for (int id : favIds) {
                            Recipe r = matcher.getRecipeById(id);
                            if (r != null) {
                                System.out.printf("    #%-5d %s %s (%d min)%n",
                                    r.getId(), ConsoleTheme.dietBadge(r.getDiet()), r.getName(), r.getPrepTimeMinutes());
                            }
                        }
                        int id = promptInt("  Enter #ID to open (0 to go back)", 0);
                        if (id > 0) showRecipeDetails(id);
                    } catch (SQLException e) {
                        System.out.println(ConsoleTheme.err("Could not load favorites: " + e.getMessage()));
                    }
                }
                case "2" -> {
                    try {
                        List<RecipeNote> notes = recipeDAO.loadAllRecipeNotes();
                        if (notes.isEmpty()) {
                            System.out.println(ConsoleTheme.info("No rated recipes or notes yet. Open any recipe and press [r]."));
                            continue;
                        }
                        System.out.println("\n  Rated Recipes & Notes:");
                        for (RecipeNote rn : notes) {
                            Recipe r = matcher.getRecipeById(rn.getRecipeId());
                            String name = r != null ? r.getName() : ("Recipe #" + rn.getRecipeId());
                            System.out.printf("    #%-5d %s  %s%n",
                                rn.getRecipeId(), ConsoleTheme.starRating(rn.getRating()), ConsoleTheme.bold(name));
                            if (!rn.getNote().isEmpty()) {
                                System.out.println("           " + ConsoleTheme.dim("Note: " + rn.getNote()));
                            }
                        }
                        int id = promptInt("  Enter #ID to open (0 to go back)", 0);
                        if (id > 0) showRecipeDetails(id);
                    } catch (SQLException e) {
                        System.out.println(ConsoleTheme.err("Could not load notes: " + e.getMessage()));
                    }
                }
                case "3" -> {
                    if (recentHistory.isEmpty()) {
                        System.out.println(ConsoleTheme.info("You haven't opened any recipes yet in this session."));
                        continue;
                    }
                    System.out.println("\n  Recently Viewed (newest first):");
                    for (Recipe r : recentHistory.getAllRecent()) {
                        System.out.printf("    #%-5d %s %s (%d min)%n",
                            r.getId(), ConsoleTheme.dietBadge(r.getDiet()), r.getName(), r.getPrepTimeMinutes());
                    }
                    int id = promptInt("  Enter #ID to open again (0 to go back)", 0);
                    if (id > 0) showRecipeDetails(id);
                }
                case "4" -> {
                    int id = promptInt("  Enter Recipe #ID to remove from Favorites", 0);
                    if (id > 0) {
                        try {
                            boolean removed = recipeDAO.removeFavorite(id);
                            System.out.println(removed
                                ? ConsoleTheme.ok("Removed from Favorites.")
                                : ConsoleTheme.warn("That recipe wasn't in Favorites."));
                        } catch (SQLException e) {
                            System.out.println(ConsoleTheme.err("Could not remove favorite: " + e.getMessage()));
                        }
                    }
                }
                case "0", "" -> { return; }
                default -> System.out.println(ConsoleTheme.warn("Please enter 0-4."));
            }
        }
    }

    // =========================================================================
    // 8. CUSTOM RECIPES
    // =========================================================================

    private void manageCustomRecipesMenu() {
        System.out.println();
        ConsoleTheme.printBoxTop("MY CUSTOM RECIPES", 64);
        ConsoleTheme.printBoxLine("1. Add a New Recipe to MySQL", 64);
        ConsoleTheme.printBoxLine("2. Delete a Recipe by #ID", 64);
        ConsoleTheme.printBoxLine("0. Back", 64);
        ConsoleTheme.printBoxBottom(64);
        String choice = prompt("  Select");

        switch (choice) {
            case "1" -> addCustomRecipe();
            case "2" -> deleteCustomRecipe();
            case "0", "" -> {}
            default -> System.out.println(ConsoleTheme.warn("Invalid option."));
        }
    }

    private void addCustomRecipe() {
        String name = prompt("  Dish Name");
        if (name.isEmpty()) {
            System.out.println(ConsoleTheme.warn("Dish name cannot be empty."));
            return;
        }
        String cuisine = promptOrDefault("  Cuisine", "Indian");
        String course = promptOrDefault("  Course", "Main Course");
        String diet = promptOrDefault("  Diet (Vegetarian / Non-Vegetarian / Vegan)", "Vegetarian");
        int prep = promptInt("  Cooking time (minutes)", 30);
        String desc = prompt("  Short description");
        String ingLine = prompt("  Ingredients (comma-separated)");
        String stepLine = prompt("  Cooking steps (separate steps with ';')");

        Recipe recipe = new Recipe();
        recipe.setName(name);
        recipe.setCuisine(cuisine);
        recipe.setCourse(course);
        recipe.setDiet(diet);
        recipe.setPrepTimeMinutes(prep);
        recipe.setDescription(desc);
        for (String ing : ingLine.split(",")) recipe.addIngredient(ing);
        for (String step : stepLine.split(";")) recipe.addStep(step);

        try {
            int newId = recipeDAO.insertRecipe(recipe);
            reloadRecipesAndPantry();
            System.out.println(ConsoleTheme.ok("Added '" + recipe.getName() + "' to MySQL as Recipe #" + newId + "!"));
        } catch (SQLException e) {
            System.out.println(ConsoleTheme.err("Could not save recipe: " + e.getMessage()));
        }
    }

    private void deleteCustomRecipe() {
        int id = promptInt("  Enter Recipe #ID to delete", 0);
        if (id <= 0) return;

        Recipe target = matcher.getRecipeById(id);
        String label = target != null ? target.getName() : ("#" + id);
        String confirm = prompt("  Delete '" + label + "'? (yes/no)");
        if (!confirm.equalsIgnoreCase("yes")) {
            System.out.println(ConsoleTheme.info("Cancelled."));
            return;
        }
        try {
            if (recipeDAO.deleteRecipe(id)) {
                reloadRecipesAndPantry();
                System.out.println(ConsoleTheme.ok("Deleted '" + label + "' from MySQL."));
            } else {
                System.out.println(ConsoleTheme.warn("Recipe #" + id + " not found."));
            }
        } catch (SQLException e) {
            System.out.println(ConsoleTheme.err("Could not delete recipe: " + e.getMessage()));
        }
    }

    // =========================================================================
    // 9. DATABASE & SETTINGS
    // =========================================================================

    private void databaseAndSettingsMenu() {
        while (true) {
            System.out.println();
            ConsoleTheme.printBoxTop("DATABASE & SETTINGS", BOX_WIDTH);
            ConsoleTheme.printBoxLine("Backend Connection : " + ConsoleTheme.green(dbStatus), BOX_WIDTH);
            ConsoleTheme.printBoxLine("Data Structures    : ArrayList, HashMap, HashSet, LinkedList (Stack)", BOX_WIDTH);
            ConsoleTheme.printBoxLine("Total Recipes      : " + matcher.getIndexedRecipeCount(), BOX_WIDTH);
            ConsoleTheme.printBoxLine("Regional Cuisines  : " + matcher.getAvailableCuisines().size(), BOX_WIDTH);
            ConsoleTheme.printBoxLine("Known Ingredients  : " + matcher.getKnownIngredientCount(), BOX_WIDTH);
            ConsoleTheme.printBoxLine("Console Colors     : " + (ConsoleTheme.isColorEnabled() ? "ON" : "OFF"), BOX_WIDTH);
            ConsoleTheme.printBoxDivider(BOX_WIDTH);
            ConsoleTheme.printBoxLine("1. Test Live MySQL JDBC Connection", BOX_WIDTH);
            ConsoleTheme.printBoxLine("2. Toggle Console Colors (ON/OFF)", BOX_WIDTH);
            ConsoleTheme.printBoxLine("3. Reset & Re-import 3,214 Starter Recipes from JSON", BOX_WIDTH);
            ConsoleTheme.printBoxLine("0. Back", BOX_WIDTH);
            ConsoleTheme.printBoxBottom(BOX_WIDTH);

            String cmd = prompt("  Select");
            switch (cmd) {
                case "1" -> {
                    try {
                        dbStatus = DatabaseConnection.getDatabaseStatusSummary();
                        int count = recipeDAO.getRecipeCount();
                        System.out.println(ConsoleTheme.ok("Live JDBC Test Passed: " + dbStatus + " (" + count + " recipes in DB)."));
                    } catch (SQLException e) {
                        System.out.println(ConsoleTheme.err("JDBC Connection Test Failed: " + e.getMessage()));
                    }
                }
                case "2" -> {
                    ConsoleTheme.setColorEnabled(!ConsoleTheme.isColorEnabled());
                    System.out.println(ConsoleTheme.ok("Console colors turned " + (ConsoleTheme.isColorEnabled() ? "ON" : "OFF") + "."));
                }
                case "3" -> {
                    String ans = prompt("  Reset & re-import starter recipe book into MySQL? (y/N)");
                    if (ans.equalsIgnoreCase("y")) {
                        Path datasetPath = resolveDatasetPath();
                        if (datasetPath != null) importStarterRecipes(datasetPath);
                        else System.out.println(ConsoleTheme.warn("Starter dataset file cleaned_recipes.json not found."));
                    }
                }
                case "0", "" -> { return; }
                default -> System.out.println(ConsoleTheme.warn("Please enter 0-3."));
            }
        }
    }

    private Path resolveDatasetPath() {
        for (Path p : DATASET_CANDIDATES) {
            if (Files.exists(p)) return p;
        }
        return null;
    }

    private void importStarterRecipes(Path datasetPath) {
        try {
            System.out.println(ConsoleTheme.info("Importing recipes from " + datasetPath + " into MySQL via JDBC..."));
            List<Recipe> recipes = JsonDatasetParser.parseRecipesFile(datasetPath);
            int inserted = recipeDAO.seedRecipes(recipes);
            reloadRecipesAndPantry();
            System.out.println(ConsoleTheme.ok("Done! Imported " + inserted + " recipes into MySQL."));
        } catch (Exception e) {
            System.out.println(ConsoleTheme.err("Import failed: " + e.getMessage()));
        }
    }

    // =========================================================================
    // FORMATTING & INPUT HELPERS
    // =========================================================================

    private static void printWrapped(String text, int width) {
        if (text == null || text.isEmpty()) return;
        String indent = text.startsWith("    ") ? "    " : "  ";
        String[] words = text.trim().split("\\s+");
        StringBuilder line = new StringBuilder(indent);

        for (String w : words) {
            if (ConsoleTheme.visibleLength(line.toString()) + ConsoleTheme.visibleLength(w) + 1 > width
                && line.length() > indent.length()) {
                System.out.println(line);
                line = new StringBuilder(indent).append(w);
            } else {
                if (line.length() > indent.length()) line.append(' ');
                line.append(w);
            }
        }
        if (line.length() > indent.length()) {
            System.out.println(line);
        }
    }

    private String prompt(String label) {
        System.out.print(label + ": ");
        return scanner.nextLine().trim();
    }

    private String promptOrDefault(String label, String fallback) {
        String val = prompt(label + " [" + fallback + "]");
        return val.isEmpty() ? fallback : val;
    }

    private int promptInt(String label, int fallback) {
        String val = prompt(label);
        if (val.isEmpty()) return fallback;
        try {
            return Integer.parseInt(val);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 2) + "..";
    }
}
