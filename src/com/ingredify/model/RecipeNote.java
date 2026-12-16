package com.ingredify.model;

/**
 * Represents a user's personal rating (1-5 stars) and note for a recipe stored in MySQL.
 */
public class RecipeNote {
    private final int recipeId;
    private final int rating;
    private final String note;

    public RecipeNote(int recipeId, int rating, String note) {
        this.recipeId = recipeId;
        this.rating = rating;
        this.note = note == null ? "" : note;
    }

    public int getRecipeId() { return recipeId; }
    public int getRating() { return rating; }
    public String getNote() { return note; }
}
