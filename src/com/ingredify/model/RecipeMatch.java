package com.ingredify.model;

import java.util.Collections;
import java.util.List;

/**
 * Represents a scored recipe match against the user's pantry.
 * Implements Comparable so Collections.sort() can rank recipes directly.
 */
public class RecipeMatch implements Comparable<RecipeMatch> {
    private final Recipe recipe;
    private final int matchPercent;
    private final List<String> matchedIngredients;
    private final List<String> missingIngredients;
    private final int priorityScore;
    private NutritionInfo nutrition;

    public RecipeMatch(Recipe recipe, int matchPercent,
                       List<String> matchedIngredients,
                       List<String> missingIngredients,
                       NutritionInfo nutrition) {
        this(recipe, matchPercent, matchedIngredients, missingIngredients, nutrition, 0);
    }

    public RecipeMatch(Recipe recipe, int matchPercent,
                       List<String> matchedIngredients,
                       List<String> missingIngredients,
                       NutritionInfo nutrition,
                       int priorityScore) {
        this.recipe = recipe;
        this.matchPercent = matchPercent;
        this.matchedIngredients = Collections.unmodifiableList(matchedIngredients);
        this.missingIngredients = Collections.unmodifiableList(missingIngredients);
        this.nutrition = nutrition;
        this.priorityScore = priorityScore;
    }

    public Recipe getRecipe() { return recipe; }
    public int getMatchPercent() { return matchPercent; }
    public List<String> getMatchedIngredients() { return matchedIngredients; }
    public List<String> getMissingIngredients() { return missingIngredients; }
    public int getPriorityScore() { return priorityScore; }
    public NutritionInfo getNutrition() { return nutrition; }
    public void setNutrition(NutritionInfo nutrition) { this.nutrition = nutrition; }

    /**
     * Best match comes first:
     * 1. Higher priority score (e.g. non-veg/egg priority when non-veg items are in pantry)
     * 2. Higher match percentage
     * 3. Fewer missing ingredients
     * 4. Shorter prep time
     * 5. Alphabetical by recipe name
     */
    @Override
    public int compareTo(RecipeMatch other) {
        int cmp = Integer.compare(other.priorityScore, this.priorityScore);
        if (cmp != 0) return cmp;

        cmp = Integer.compare(other.matchPercent, this.matchPercent);
        if (cmp != 0) return cmp;

        cmp = Integer.compare(this.missingIngredients.size(), other.missingIngredients.size());
        if (cmp != 0) return cmp;

        cmp = Integer.compare(this.recipe.getPrepTimeMinutes(), other.recipe.getPrepTimeMinutes());
        if (cmp != 0) return cmp;

        return this.recipe.getName().compareToIgnoreCase(other.recipe.getName());
    }
}
