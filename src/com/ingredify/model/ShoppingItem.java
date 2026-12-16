package com.ingredify.model;

/**
 * Represents a single item on the user's MySQL-backed Shopping List.
 */
public class ShoppingItem {
    private final int id;
    private final String itemName;
    private final String recipeName;
    private final boolean bought;

    public ShoppingItem(int id, String itemName, String recipeName, boolean bought) {
        this.id = id;
        this.itemName = itemName;
        this.recipeName = recipeName == null ? "" : recipeName;
        this.bought = bought;
    }

    public int getId() { return id; }
    public String getItemName() { return itemName; }
    public String getRecipeName() { return recipeName; }
    public boolean isBought() { return bought; }
}
