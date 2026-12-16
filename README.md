# Ingredify Console Edition (Java + Simple DSA + MySQL JDBC)

A standalone, interactive console Pantry-to-Plate Indian Recipe Recommender built with **Core Java 17**, **Object-Oriented Programming (OOP)**, **Simple Data Structures**, and **MySQL JDBC**.

This project lives completely inside `java-console/` and does not modify the existing web app.

---

## Project Structure

```
java-console/
├── lib/
│   └── mysql-connector-j-8.4.0.jar   # MySQL JDBC Driver
├── sql/
│   └── schema.sql                    # Normalized MySQL schema (8 tables)
├── src/com/ingredify/
│   ├── Main.java                     # Entry point
│   ├── model/
│   │   ├── Recipe.java               # Encapsulated Recipe entity
│   │   ├── RecipeMatch.java          # Comparable match result for sorting
│   │   ├── NutritionInfo.java        # Immutable nutrition value object
│   │   ├── ShoppingItem.java         # Shopping list row entity
│   │   ├── MealPlanEntry.java        # Weekly meal plan entry entity
│   │   └── RecipeNote.java           # User star rating & personal note entity
│   ├── dsa/
│   │   ├── RecipeMatcher.java        # ArrayList + HashMap + HashSet matcher & suggestions
│   │   └── RecentHistoryStack.java   # LIFO Stack (LinkedList) for recently viewed recipes
│   ├── db/
│   │   ├── DatabaseConnection.java   # MySQL JDBC connection loader (reads db.properties)
│   │   └── RecipeDAO.java            # JDBC PreparedStatement CRUD, batch inserts, transactions
│   ├── service/
│   │   ├── JsonDatasetParser.java    # Pure Java JSON parser for ../dataset/cleaned_recipes.json
│   │   └── NutritionCalculator.java  # HashMap-based per-serving calorie/macro estimator
│   └── ui/
│       ├── ConsoleTheme.java         # ANSI color badges, match bars & aligned boxes
│       └── ConsoleApp.java           # Interactive menu-driven console interface
├── db.properties                     # MySQL URL, username, password
├── compile.bat                       # Windows compile script
└── run.bat                           # Windows compile + run script
```

---

## Prerequisites & Setup

1. **Java JDK 17+**
2. **MySQL Server 8.x** running on `localhost:3306`
3. Update `db.properties` with your MySQL username and password:
   ```properties
   db.url=jdbc:mysql://localhost:3306/ingredify_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
   db.user=root
   db.password=YOUR_MYSQL_PASSWORD
   ```
4. Run `sql/schema.sql` in MySQL Workbench or CLI — or simply run the app and it creates `ingredify_db` and all 8 tables automatically via JDBC, then imports all **3,214 recipes** from `../dataset/cleaned_recipes.json`.

### Compile & Run (Windows)
```bat
cd java-console
compile.bat
run.bat
```

---

## Key Features & Simple Data Structures

### 1. Simple Data Structures Used
| Structure | Where Used | Purpose |
|---|---|---|
| **`ArrayList<Recipe>` & `Collections.sort()`** | `RecipeMatcher.java` | Stores loaded recipes, collects matches, and ranks dishes by match %, missing items, and prep time. |
| **`HashMap<Integer, Recipe>`** | `RecipeMatcher.java`, `RecipeDAO.java` | Fast O(1) recipe lookup by `#ID`. |
| **`HashMap<String, List<String>>` & `HashMap<String, String>`** | `RecipeMatcher.java` | Indian ingredient synonyms (`aloo` <-> `potato`) and kitchen substitution tips (`paneer` -> `tofu`). |
| **`ArrayList<String>` + `HashSet<String>`** | `RecipeMatcher.java` | Stores sorted unique ingredients for simple prefix/substring ingredient suggestions. |
| **`LinkedHashSet<String>`** | `ConsoleApp.java`, `RecipeDAO.java` | Deduplicated kitchen pantry items preserving insertion order. |
| **`LinkedList<Recipe>` (LIFO Stack)** | `RecentHistoryStack.java` | Tracks recently viewed recipes with newest at the top. |

### 2. MySQL JDBC Backend (`DatabaseConnection.java` & `RecipeDAO.java`)
- **8 MySQL Tables**: `recipes`, `recipe_ingredients`, `recipe_steps`, `pantry_items`, `favorite_recipes`, `shopping_list`, `meal_plan`, `recipe_notes` with `FOREIGN KEY ... ON DELETE CASCADE`.
- **SQL Injection Prevention**: Every query uses `PreparedStatement` with `?` placeholders.
- **Transactions & Batching**: `seedRecipes()` and `insertRecipe()` use `conn.setAutoCommit(false)`, `addBatch()`, `executeBatch()`, `commit()`, and `rollback()`.

### 3. User-Friendly Features
- **What Can I Cook? + Almost Ready Mode**: Ranked matches with colored progress bars, plus a 1-click filter for dishes missing at most 2 ingredients.
- **Ingredient Substitutions**: Helpful Indian kitchen substitutes shown alongside missing ingredients.
- **Guided Step-by-Step Cooking Mode**: Clean step-by-step progress view with quick ingredient peek.
- **MySQL Shopping List & Weekly Meal Planner**: Schedule Mon–Sun meals and auto-generate a shopping list of missing ingredients.
- **5-Star Ratings & Personal Notes**, **Surprise Me! Random Dish Picker**, **Favorites**, **Recently Viewed**, and **Custom Recipes**.
