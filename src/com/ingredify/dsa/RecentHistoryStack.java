package com.ingredify.dsa;

import com.ingredify.model.Recipe;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/**
 * Simple LIFO Stack backed by a LinkedList to track recently viewed recipes.
 * Most recently opened recipe is always at the top (front) of the list.
 */
public class RecentHistoryStack {
    private final LinkedList<Recipe> stack = new LinkedList<>();
    private final int maxCapacity;

    public RecentHistoryStack(int maxCapacity) {
        this.maxCapacity = maxCapacity;
    }

    public void push(Recipe recipe) {
        if (recipe == null) return;
        stack.removeIf(r -> r.getId() == recipe.getId());
        stack.addFirst(recipe);
        while (stack.size() > maxCapacity) {
            stack.removeLast();
        }
    }

    public Recipe peek() {
        return stack.isEmpty() ? null : stack.getFirst();
    }

    public List<Recipe> getAllRecent() {
        return new ArrayList<>(stack);
    }

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public int size() {
        return stack.size();
    }
}
