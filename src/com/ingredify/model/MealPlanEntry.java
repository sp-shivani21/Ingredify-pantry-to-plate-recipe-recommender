package com.ingredify.model;

/**
 * Represents a planned meal entry for a specific day and meal slot in MySQL.
 */
public class MealPlanEntry {
    private final int id;
    private final String dayOfWeek;
    private final String mealSlot;
    private final int recipeId;

    public MealPlanEntry(int id, String dayOfWeek, String mealSlot, int recipeId) {
        this.id = id;
        this.dayOfWeek = dayOfWeek;
        this.mealSlot = mealSlot;
        this.recipeId = recipeId;
    }

    public int getId() { return id; }
    public String getDayOfWeek() { return dayOfWeek; }
    public String getMealSlot() { return mealSlot; }
    public int getRecipeId() { return recipeId; }
}
