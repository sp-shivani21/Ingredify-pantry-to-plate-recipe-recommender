package com.ingredify.service;

import com.ingredify.model.NutritionInfo;
import com.ingredify.model.Recipe;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Estimates per-serving macronutrients using a HashMap of per-100g USDA/IFCT reference values.
 */
public class NutritionCalculator {
    private static final int DEFAULT_SERVINGS = 4;

    // Key: lowercase ingredient name, Value: [calories, protein, carbs, fat, fiber] per 100g
    private static final Map<String, double[]> NUTRITION_PER_100G = new HashMap<>();

    private static final Pattern SPICE_PATTERN = Pattern.compile(
        "cumin|turmeric|coriander powder|chilli powder|chili powder|garam masala|mustard seed|hing|asafoetida|cardamom|cinnamon|clove|bay leaf|fenugreek|salt|pepper|masala",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern GARNISH_PATTERN = Pattern.compile(
        "coriander leaves|curry leaves|mint leaves|lemon|lime",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern LIQUID_PATTERN = Pattern.compile(
        "water|stock|broth",
        Pattern.CASE_INSENSITIVE
    );

    static {
        NUTRITION_PER_100G.put("rice", new double[]{130, 2.7, 28, 0.3, 0.4});
        NUTRITION_PER_100G.put("basmati rice", new double[]{130, 2.7, 28, 0.3, 0.4});
        NUTRITION_PER_100G.put("wheat flour", new double[]{340, 12, 72, 1.7, 11});
        NUTRITION_PER_100G.put("atta", new double[]{340, 12, 72, 1.7, 11});
        NUTRITION_PER_100G.put("maida", new double[]{350, 10, 76, 1, 2.7});
        NUTRITION_PER_100G.put("besan", new double[]{387, 22, 58, 6.7, 11});
        NUTRITION_PER_100G.put("potato", new double[]{77, 2, 17, 0.1, 2.2});
        NUTRITION_PER_100G.put("aloo", new double[]{77, 2, 17, 0.1, 2.2});
        NUTRITION_PER_100G.put("onion", new double[]{40, 1.1, 9.3, 0.1, 1.7});
        NUTRITION_PER_100G.put("tomato", new double[]{18, 0.9, 3.9, 0.2, 1.2});
        NUTRITION_PER_100G.put("garlic", new double[]{149, 6.4, 33, 0.5, 2.1});
        NUTRITION_PER_100G.put("ginger", new double[]{80, 1.8, 18, 0.8, 2});
        NUTRITION_PER_100G.put("chicken", new double[]{165, 31, 0, 3.6, 0});
        NUTRITION_PER_100G.put("mutton", new double[]{250, 25, 0, 16, 0});
        NUTRITION_PER_100G.put("fish", new double[]{140, 22, 0, 5, 0});
        NUTRITION_PER_100G.put("prawn", new double[]{99, 21, 0.2, 1.4, 0});
        NUTRITION_PER_100G.put("egg", new double[]{143, 13, 1.1, 10, 0});
        NUTRITION_PER_100G.put("paneer", new double[]{265, 18, 3.6, 21, 0});
        NUTRITION_PER_100G.put("curd", new double[]{60, 3.5, 4.7, 3.3, 0});
        NUTRITION_PER_100G.put("yogurt", new double[]{60, 3.5, 4.7, 3.3, 0});
        NUTRITION_PER_100G.put("milk", new double[]{61, 3.2, 4.8, 3.3, 0});
        NUTRITION_PER_100G.put("ghee", new double[]{900, 0, 0, 100, 0});
        NUTRITION_PER_100G.put("butter", new double[]{717, 0.9, 0.1, 81, 0});
        NUTRITION_PER_100G.put("oil", new double[]{884, 0, 0, 100, 0});
        NUTRITION_PER_100G.put("sugar", new double[]{387, 0, 100, 0, 0});
        NUTRITION_PER_100G.put("jaggery", new double[]{383, 0.4, 98, 0.1, 0});
        NUTRITION_PER_100G.put("toor dal", new double[]{343, 22, 63, 1.5, 15});
        NUTRITION_PER_100G.put("moong dal", new double[]{347, 24, 63, 1.2, 16});
        NUTRITION_PER_100G.put("chana dal", new double[]{364, 20, 61, 5.4, 17});
        NUTRITION_PER_100G.put("masoor dal", new double[]{353, 25, 60, 1.1, 11});
        NUTRITION_PER_100G.put("rajma", new double[]{333, 24, 60, 0.8, 15});
        NUTRITION_PER_100G.put("chana", new double[]{364, 19, 61, 6, 17});
        NUTRITION_PER_100G.put("soya", new double[]{173, 18, 9.9, 9, 4});
        NUTRITION_PER_100G.put("tofu", new double[]{76, 8, 1.9, 4.8, 0.3});
        NUTRITION_PER_100G.put("cheese", new double[]{402, 25, 1.3, 33, 0});
        NUTRITION_PER_100G.put("cream", new double[]{340, 2.1, 2.8, 36, 0});
        NUTRITION_PER_100G.put("coconut", new double[]{354, 3.3, 15, 33, 9});
        NUTRITION_PER_100G.put("peas", new double[]{81, 5.4, 14, 0.4, 5.1});
        NUTRITION_PER_100G.put("carrot", new double[]{41, 0.9, 10, 0.2, 2.8});
        NUTRITION_PER_100G.put("spinach", new double[]{23, 2.9, 3.6, 0.4, 2.2});
        NUTRITION_PER_100G.put("cauliflower", new double[]{25, 1.9, 5, 0.3, 2});
        NUTRITION_PER_100G.put("bread", new double[]{265, 9, 49, 3.2, 2.7});
        NUTRITION_PER_100G.put("noodles", new double[]{138, 4.5, 25, 2.1, 1.2});
        NUTRITION_PER_100G.put("pasta", new double[]{131, 5, 25, 1.1, 1.8});
    }

    private static int estimateGrams(String ingredientName) {
        if (SPICE_PATTERN.matcher(ingredientName).find()) return 3;
        if (GARNISH_PATTERN.matcher(ingredientName).find()) return 5;
        if (LIQUID_PATTERN.matcher(ingredientName).find()) return 0;
        return 40;
    }

    private static double[] lookupNutrition(String ingredientName) {
        String lower = ingredientName.toLowerCase();
        if (NUTRITION_PER_100G.containsKey(lower)) {
            return NUTRITION_PER_100G.get(lower);
        }
        for (Map.Entry<String, double[]> entry : NUTRITION_PER_100G.entrySet()) {
            if (lower.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    public static NutritionInfo calculate(Recipe recipe) {
        double calories = 0, protein = 0, carbs = 0, fat = 0, fiber = 0;
        boolean matchedAny = false;

        for (String ing : recipe.getIngredients()) {
            double[] per100 = lookupNutrition(ing);
            if (per100 == null) continue;

            matchedAny = true;
            double factor = estimateGrams(ing) / 100.0;
            calories += per100[0] * factor;
            protein += per100[1] * factor;
            carbs += per100[2] * factor;
            fat += per100[3] * factor;
            fiber += per100[4] * factor;
        }

        if (!matchedAny) {
            return NutritionInfo.unavailable();
        }

        return NutritionInfo.of(
            (int) Math.round(calories / DEFAULT_SERVINGS),
            Math.round((protein / DEFAULT_SERVINGS) * 10.0) / 10.0,
            Math.round((carbs / DEFAULT_SERVINGS) * 10.0) / 10.0,
            Math.round((fat / DEFAULT_SERVINGS) * 10.0) / 10.0,
            Math.round((fiber / DEFAULT_SERVINGS) * 10.0) / 10.0
        );
    }
}
