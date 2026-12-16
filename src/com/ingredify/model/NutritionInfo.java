package com.ingredify.model;

/**
 * Immutable value object representing estimated per-serving macronutrients.
 */
public class NutritionInfo {
    private final int calories;
    private final double protein;
    private final double carbs;
    private final double fat;
    private final double fiber;
    private final boolean available;

    private NutritionInfo(int calories, double protein, double carbs, double fat, double fiber, boolean available) {
        this.calories = calories;
        this.protein = protein;
        this.carbs = carbs;
        this.fat = fat;
        this.fiber = fiber;
        this.available = available;
    }

    public static NutritionInfo of(int calories, double protein, double carbs, double fat, double fiber) {
        return new NutritionInfo(calories, protein, carbs, fat, fiber, true);
    }

    public static NutritionInfo unavailable() {
        return new NutritionInfo(0, 0, 0, 0, 0, false);
    }

    public int getCalories() { return calories; }
    public double getProtein() { return protein; }
    public double getCarbs() { return carbs; }
    public double getFat() { return fat; }
    public double getFiber() { return fiber; }
    public boolean isAvailable() { return available; }

    @Override
    public String toString() {
        if (!available) {
            return "Nutrition: N/A (unrecognized ingredients)";
        }
        return String.format(
            "~%d kcal | Protein: %.1fg | Carbs: %.1fg | Fat: %.1fg | Fiber: %.1fg (per serving)",
            calories, protein, carbs, fat, fiber
        );
    }
}
