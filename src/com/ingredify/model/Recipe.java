package com.ingredify.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Domain model representing a Recipe entity stored in MySQL.
 * Demonstrates OOP encapsulation and defensive copying of collections.
 */
public class Recipe {
    private int id;
    private String name;
    private String cuisine;
    private String course;
    private String diet;
    private int prepTimeMinutes;
    private String description;
    private List<String> ingredients;
    private List<String> steps;

    public Recipe() {
        this.ingredients = new ArrayList<>();
        this.steps = new ArrayList<>();
    }

    public Recipe(int id, String name, String cuisine, String course, String diet,
                  int prepTimeMinutes, String description,
                  List<String> ingredients, List<String> steps) {
        this.id = id;
        this.name = name;
        this.cuisine = cuisine;
        this.course = course;
        this.diet = diet;
        this.prepTimeMinutes = prepTimeMinutes;
        this.description = description;
        this.ingredients = ingredients != null ? new ArrayList<>(ingredients) : new ArrayList<>();
        this.steps = steps != null ? new ArrayList<>(steps) : new ArrayList<>();
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCuisine() { return cuisine; }
    public void setCuisine(String cuisine) { this.cuisine = cuisine; }

    public String getCourse() { return course; }
    public void setCourse(String course) { this.course = course; }

    public String getDiet() { return diet; }
    public void setDiet(String diet) { this.diet = diet; }

    public int getPrepTimeMinutes() { return prepTimeMinutes; }
    public void setPrepTimeMinutes(int prepTimeMinutes) { this.prepTimeMinutes = prepTimeMinutes; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public List<String> getIngredients() {
        return Collections.unmodifiableList(ingredients);
    }

    public void setIngredients(List<String> ingredients) {
        this.ingredients = ingredients != null ? new ArrayList<>(ingredients) : new ArrayList<>();
    }

    public void addIngredient(String ingredient) {
        if (ingredient != null && !ingredient.isBlank()) {
            this.ingredients.add(ingredient.trim());
        }
    }

    public List<String> getSteps() {
        return Collections.unmodifiableList(steps);
    }

    public void setSteps(List<String> steps) {
        this.steps = steps != null ? new ArrayList<>(steps) : new ArrayList<>();
    }

    public void addStep(String step) {
        if (step != null && !step.isBlank()) {
            this.steps.add(step.trim());
        }
    }

    @Override
    public String toString() {
        return String.format("[%d] %s (%s | %s | %d min)", id, name, cuisine, diet, prepTimeMinutes);
    }
}
