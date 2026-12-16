package com.ingredify.dsa;

import com.ingredify.model.Recipe;
import com.ingredify.model.RecipeMatch;
import com.ingredify.service.NutritionCalculator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Clean, easy-to-understand Recipe Matching & Search Engine using simple data structures:
 * 1. ArrayList<Recipe>              -> Stores all recipes loaded from MySQL
 * 2. HashMap<Integer, Recipe>       -> O(1) recipe lookup by ID
 * 3. HashMap<String, List<String>>  -> Indian ingredient synonyms (e.g. aloo <-> potato)
 * 4. HashMap<String, String>        -> Common kitchen ingredient substitutions
 * 5. ArrayList<String> + HashSet    -> Sorted list of unique ingredients for suggestions
 * 6. Collections.sort(List)         -> Ranks RecipeMatch results cleanly
 */
public class RecipeMatcher {
    private static final Map<String, List<String>> SYNONYMS = new HashMap<>();
    private static final Map<String, String> SUBSTITUTIONS = new HashMap<>();
    private static final Set<String> NON_VEG_TERMS = Set.of(
        "chicken", "murgh", "mutton", "lamb", "goat", "gosht", "keema", "kheema",
        "fish", "prawn", "prawns", "shrimp", "crab", "lobster", "seafood",
        "salmon", "tuna", "pomfret", "rohu", "surmai", "hilsa", "mackerel", "sardine",
        "squid", "calamari", "beef", "pork", "bacon", "ham", "sausage", "salami",
        "duck", "turkey", "meat"
    );
    private static final Set<String> EGG_TERMS = Set.of("egg", "eggs", "anda", "ande");

    static {
        addSynonymGroup("potato", "aloo", "potatoes");
        addSynonymGroup("onion", "pyaz", "onions");
        addSynonymGroup("tomato", "tamatar", "tomatoes");
        addSynonymGroup("curd", "yogurt", "yoghurt", "dahi");
        addSynonymGroup("cumin", "jeera", "cumin seeds");
        addSynonymGroup("turmeric", "haldi", "turmeric powder");
        addSynonymGroup("spinach", "palak");
        addSynonymGroup("peas", "matar", "green peas");
        addSynonymGroup("cauliflower", "gobi", "gobhi");
        addSynonymGroup("okra", "bhindi", "ladies finger");
        addSynonymGroup("brinjal", "baingan", "eggplant");
        addSynonymGroup("paneer", "cottage cheese");
        addSynonymGroup("rice", "chawal", "basmati rice");
        addSynonymGroup("ginger", "adrak");
        addSynonymGroup("garlic", "lehsun");
        addSynonymGroup("fenugreek", "methi");
        addSynonymGroup("coriander", "dhaniya", "cilantro");
        addSynonymGroup("asafoetida", "hing");
        addSynonymGroup("chickpeas", "chana", "chole", "garbanzo");
        addSynonymGroup("egg", "eggs", "anda");
        addSynonymGroup("chicken", "murgh");
        addSynonymGroup("mutton", "lamb", "goat", "gosht");
        addSynonymGroup("prawn", "prawns", "shrimp");

        SUBSTITUTIONS.put("paneer", "tofu or firm ricotta / cottage cheese");
        SUBSTITUTIONS.put("curd", "plain yogurt, buttermilk, or 1 tbsp lemon juice + milk");
        SUBSTITUTIONS.put("yogurt", "fresh dahi / curd or sour cream");
        SUBSTITUTIONS.put("cream", "fresh malai, blended cashews, or coconut cream");
        SUBSTITUTIONS.put("ghee", "unsalted butter or neutral cooking oil");
        SUBSTITUTIONS.put("butter", "ghee or olive/vegetable oil");
        SUBSTITUTIONS.put("garam masala", "pinch of cumin + coriander + cinnamon + cardamom");
        SUBSTITUTIONS.put("amchur", "lemon juice or chaat masala");
        SUBSTITUTIONS.put("tamarind", "lemon juice or raw mango powder (amchur)");
        SUBSTITUTIONS.put("kasuri methi", "pinch of dried celery leaves or fresh coriander");
        SUBSTITUTIONS.put("hing", "1 clove crushed garlic or extra onion");
        SUBSTITUTIONS.put("jaggery", "brown sugar or honey");
        SUBSTITUTIONS.put("besan", "cornflour or rice flour (for binding)");
        SUBSTITUTIONS.put("coconut milk", "cashew paste thinned with water or dairy milk");
        SUBSTITUTIONS.put("coriander", "flat-leaf parsley or mint leaves");
    }

    private static void addSynonymGroup(String... terms) {
        List<String> group = List.of(terms);
        for (String t : terms) {
            SYNONYMS.put(t, group);
        }
    }

    private final List<Recipe> allRecipes = new ArrayList<>();
    private final Map<Integer, Recipe> recipeById = new HashMap<>();
    private final Map<String, Integer> cuisineCounts = new HashMap<>();
    private final List<String> knownIngredients = new ArrayList<>();
    private final Random random = new Random();

    public void rebuildIndex(List<Recipe> recipes) {
        allRecipes.clear();
        recipeById.clear();
        cuisineCounts.clear();
        knownIngredients.clear();

        Set<String> uniqueIngredients = new HashSet<>();

        for (Recipe recipe : recipes) {
            allRecipes.add(recipe);
            recipeById.put(recipe.getId(), recipe);

            String cuisine = cleanLabel(recipe.getCuisine());
            if (!cuisine.isEmpty()) {
                cuisineCounts.merge(cuisine, 1, Integer::sum);
            }

            for (String ing : recipe.getIngredients()) {
                String clean = ing.trim().toLowerCase();
                if (!clean.isEmpty()) {
                    uniqueIngredients.add(clean);
                }
            }
        }

        knownIngredients.addAll(uniqueIngredients);
        Collections.sort(knownIngredients);
    }

    /**
     * Simple prefix + substring ingredient suggestions using ArrayList.
     */
    public List<String> suggestIngredients(String prefix, int limit) {
        List<String> startsWithMatches = new ArrayList<>();
        List<String> containsMatches = new ArrayList<>();
        if (prefix == null || prefix.isBlank() || limit <= 0) {
            return startsWithMatches;
        }

        String q = prefix.trim().toLowerCase();
        for (String ing : knownIngredients) {
            if (ing.startsWith(q)) {
                startsWithMatches.add(ing);
                if (startsWithMatches.size() >= limit) {
                    return startsWithMatches;
                }
            } else if (ing.contains(q) && containsMatches.size() < limit) {
                containsMatches.add(ing);
            }
        }

        for (String match : containsMatches) {
            if (startsWithMatches.size() >= limit) break;
            startsWithMatches.add(match);
        }
        return startsWithMatches;
    }

    public Recipe getRecipeById(int id) {
        return recipeById.get(id);
    }

    public int getIndexedRecipeCount() {
        return allRecipes.size();
    }

    public int getKnownIngredientCount() {
        return knownIngredients.size();
    }

    public List<String> expandUserIngredients(Set<String> pantryIngredients) {
        Set<String> expanded = new LinkedHashSet<>();
        for (String item : pantryIngredients) {
            String clean = item.trim().toLowerCase();
            if (clean.isEmpty()) continue;
            expanded.add(clean);
            List<String> syns = SYNONYMS.get(clean);
            if (syns != null) {
                expanded.addAll(syns);
            }
        }
        return new ArrayList<>(expanded);
    }

    /**
     * Scores all matching recipes using an ArrayList and sorts with Collections.sort().
     * Prioritizes non-veg / eggetarian recipes when the pantry contains egg, chicken, fish, or mutton.
     */
    public List<RecipeMatch> findTopMatches(Set<String> pantryIngredients,
                                            String dietFilter,
                                            String cuisineFilter,
                                            int maxPrepMinutes,
                                            int topK) {
        List<RecipeMatch> matches = scorePantryMatches(
            pantryIngredients, dietFilter, cuisineFilter, maxPrepMinutes, Integer.MAX_VALUE
        );
        int limit = Math.min(topK, matches.size());
        List<RecipeMatch> topResults = new ArrayList<>(matches.subList(0, limit));
        for (RecipeMatch m : topResults) {
            m.setNutrition(NutritionCalculator.calculate(m.getRecipe()));
        }
        return topResults;
    }

    /**
     * Finds dishes where the user only needs at most 'maxMissing' extra ingredients.
     */
    public List<RecipeMatch> findAlmostReadyMatches(Set<String> pantryIngredients,
                                                    int maxMissing,
                                                    String dietFilter,
                                                    String cuisineFilter,
                                                    int maxPrepMinutes,
                                                    int topK) {
        List<RecipeMatch> almostReady = scorePantryMatches(
            pantryIngredients, dietFilter, cuisineFilter, maxPrepMinutes, maxMissing
        );
        int limit = Math.min(topK, almostReady.size());
        return new ArrayList<>(almostReady.subList(0, limit));
    }

    private List<RecipeMatch> scorePantryMatches(Set<String> pantryIngredients,
                                                 String dietFilter,
                                                 String cuisineFilter,
                                                 int maxPrepMinutes,
                                                 int maxMissing) {
        List<String> expandedUserIngs = expandUserIngredients(pantryIngredients);
        if (expandedUserIngs.isEmpty()) {
            return Collections.emptyList();
        }

        boolean pantryHasMeatOrFish = hasAnyTerm(expandedUserIngs, NON_VEG_TERMS);
        boolean pantryHasEgg = hasAnyTerm(expandedUserIngs, EGG_TERMS);

        List<RecipeMatch> matches = new ArrayList<>();
        for (Recipe recipe : allRecipes) {
            if (!passesFilters(recipe, dietFilter, cuisineFilter, maxPrepMinutes)) continue;
            if (recipe.getIngredients().isEmpty()) continue;

            List<String> matched = new ArrayList<>();
            List<String> missing = new ArrayList<>();
            for (String recIng : recipe.getIngredients()) {
                if (matchesUserIngredient(recIng, expandedUserIngs)) {
                    matched.add(recIng);
                } else {
                    missing.add(recIng);
                }
            }

            if (matched.isEmpty() || missing.size() > maxMissing) continue;

            int total = recipe.getIngredients().size();
            int matchPercent = (int) Math.round((matched.size() * 100.0) / total);
            if (matchPercent <= 0) continue;

            int priorityScore = computePriorityScore(recipe, matched, pantryHasMeatOrFish, pantryHasEgg);
            matches.add(new RecipeMatch(recipe, matchPercent, matched, missing, null, priorityScore));
        }

        Collections.sort(matches);
        return matches;
    }

    /**
     * Searches recipes by dish name or ingredient keyword + filters, with sorting options.
     * Prioritizes non-veg / eggetarian dishes when searching for meat, fish, chicken, mutton, or egg.
     */
    public List<Recipe> searchRecipes(String keyword, String dietFilter, String cuisineFilter,
                                      int maxPrepMinutes, String sortBy) {
        String query = keyword == null ? "" : keyword.trim().toLowerCase();
        List<Recipe> results = new ArrayList<>();

        for (Recipe recipe : allRecipes) {
            if (!passesFilters(recipe, dietFilter, cuisineFilter, maxPrepMinutes)) continue;
            if (query.isEmpty() || matchesKeyword(recipe, query)) {
                results.add(recipe);
            }
        }

        Comparator<Recipe> comparator = switch (sortBy == null ? "name" : sortBy) {
            case "time" -> Comparator.comparingInt(Recipe::getPrepTimeMinutes)
                .thenComparing(Recipe::getName, String.CASE_INSENSITIVE_ORDER);
            case "ingredients" -> Comparator.comparingInt((Recipe r) -> r.getIngredients().size())
                .thenComparing(Recipe::getName, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(Recipe::getName, String.CASE_INSENSITIVE_ORDER);
        };

        if ((sortBy == null || sortBy.equals("name")) && !query.isEmpty()) {
            List<String> queryWords = List.of(query);
            boolean queryHasMeatOrFish = hasAnyTerm(queryWords, NON_VEG_TERMS);
            boolean queryHasEgg = hasAnyTerm(queryWords, EGG_TERMS);
            if (queryHasMeatOrFish || queryHasEgg) {
                comparator = Comparator
                    .<Recipe>comparingInt(r -> computeSearchDietPriority(r, queryHasMeatOrFish, queryHasEgg))
                    .reversed()
                    .thenComparing(comparator);
            }
        }

        results.sort(comparator);
        return results;
    }

    /**
     * Picks a random recipe matching optional diet and time filters.
     */
    public Recipe pickRandomRecipe(String dietFilter, int maxPrepMinutes) {
        List<Recipe> candidates = new ArrayList<>();
        for (Recipe r : allRecipes) {
            if (passesFilters(r, dietFilter, "", maxPrepMinutes)) {
                candidates.add(r);
            }
        }
        if (candidates.isEmpty()) return null;
        return candidates.get(random.nextInt(candidates.size()));
    }

    public static String getSubstitutionTip(String ingredientName) {
        if (ingredientName == null) return null;
        String lower = ingredientName.trim().toLowerCase();
        for (Map.Entry<String, String> entry : SUBSTITUTIONS.entrySet()) {
            if (lower.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private boolean matchesKeyword(Recipe recipe, String query) {
        if (recipe.getName() != null && textMatchesQuery(recipe.getName().toLowerCase(), query)) {
            return true;
        }
        for (String ing : recipe.getIngredients()) {
            if (textMatchesQuery(ing.toLowerCase(), query)) {
                return true;
            }
        }
        return false;
    }

    private static boolean textMatchesQuery(String text, String query) {
        if (query.length() <= 3) {
            return containsWholeWord(text, query)
                || containsWholeWord(text, query + "s")
                || containsWholeWord(text, query + "es");
        }
        return text.contains(query);
    }

    private int computePriorityScore(Recipe recipe, List<String> matchedIngredients,
                                     boolean pantryHasMeatOrFish, boolean pantryHasEgg) {
        if (!pantryHasMeatOrFish && !pantryHasEgg) {
            return 0;
        }

        boolean matchedNonVegItem = hasAnyTerm(matchedIngredients, NON_VEG_TERMS);
        boolean matchedEggItem = hasAnyTerm(matchedIngredients, EGG_TERMS);

        String diet = recipe.getDiet() == null ? "" : recipe.getDiet().toLowerCase();
        boolean isNonVegDiet = diet.contains("non");
        boolean isEggDiet = diet.contains("egg");
        boolean isExplicitlyVeg = !isNonVegDiet && !isEggDiet
            && (diet.contains("vegetarian") || diet.contains("vegan") || diet.contains("sattvic"));

        boolean hasNonVegIngredient = !isExplicitlyVeg && hasAnyTerm(recipe.getIngredients(), NON_VEG_TERMS);
        boolean hasEggIngredient = !isExplicitlyVeg && hasAnyTerm(recipe.getIngredients(), EGG_TERMS);

        int score = 0;
        if (!isExplicitlyVeg) {
            if (pantryHasMeatOrFish && matchedNonVegItem) {
                score += 20;
            } else if (pantryHasEgg && matchedEggItem) {
                score += 20;
            }
        }

        if (isNonVegDiet || hasNonVegIngredient) {
            score += (pantryHasMeatOrFish ? 12 : 10);
        } else if (isEggDiet || hasEggIngredient) {
            score += (pantryHasEgg ? 12 : 6);
        }
        return score;
    }

    private int computeSearchDietPriority(Recipe recipe, boolean queryHasMeatOrFish, boolean queryHasEgg) {
        String diet = recipe.getDiet() == null ? "" : recipe.getDiet().toLowerCase();
        boolean isNonVegDiet = diet.contains("non");
        boolean isEggDiet = diet.contains("egg");
        boolean isExplicitlyVeg = !isNonVegDiet && !isEggDiet
            && (diet.contains("vegetarian") || diet.contains("vegan") || diet.contains("sattvic"));

        if (isNonVegDiet || (!isExplicitlyVeg && hasAnyTerm(recipe.getIngredients(), NON_VEG_TERMS))) {
            return queryHasMeatOrFish ? 2 : 1;
        }
        if (isEggDiet || (!isExplicitlyVeg && hasAnyTerm(recipe.getIngredients(), EGG_TERMS))) {
            return queryHasEgg ? 2 : 1;
        }
        return 0;
    }

    private static boolean hasAnyTerm(List<String> items, Set<String> terms) {
        for (String item : items) {
            String lower = item.trim().toLowerCase();
            if (lower.isEmpty()) continue;
            for (String term : terms) {
                if (lower.equals(term) || containsWholeWord(lower, term)) {
                    return true;
                }
            }
        }
        return false;
    }

    public List<Map.Entry<String, Integer>> getTopCuisines(int limit) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(cuisineCounts.entrySet());
        entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return entries.subList(0, Math.min(limit, entries.size()));
    }

    public List<String> getAvailableCuisines() {
        List<String> sorted = new ArrayList<>(cuisineCounts.keySet());
        Collections.sort(sorted, String.CASE_INSENSITIVE_ORDER);
        return sorted;
    }

    public static boolean matchesUserIngredient(String recipeIng, List<String> expandedUserIngs) {
        String recLower = recipeIng.trim().toLowerCase();
        for (String u : expandedUserIngs) {
            if (recLower.equals(u)) return true;
            if (recLower.equals(u + "s") || (recLower + "s").equals(u)
                || recLower.equals(u + "es") || (recLower + "es").equals(u)) {
                return true;
            }
            if (u.length() > 2 && (containsWholeWord(recLower, u) || containsWholeWord(u, recLower))) {
                return true;
            }
        }
        return false;
    }

    private boolean passesFilters(Recipe recipe, String dietFilter, String cuisineFilter, int maxPrepMinutes) {
        if (dietFilter != null && !dietFilter.isBlank()) {
            String filterLower = dietFilter.trim().toLowerCase();
            String recDiet = recipe.getDiet() == null ? "" : recipe.getDiet().toLowerCase();
            if (filterLower.equals("vegetarian")) {
                if (recDiet.contains("non") || recDiet.contains("eggetarian")) {
                    return false;
                }
            } else if (filterLower.equals("non-vegetarian")) {
                if (!recDiet.contains("non")) {
                    return false;
                }
            } else if (!recDiet.contains(filterLower)) {
                return false;
            }
        }

        if (cuisineFilter != null && !cuisineFilter.isBlank()) {
            String recCuisine = cleanLabel(recipe.getCuisine()).toLowerCase();
            if (!recCuisine.contains(cuisineFilter.trim().toLowerCase())) {
                return false;
            }
        }

        if (maxPrepMinutes > 0 && recipe.getPrepTimeMinutes() > maxPrepMinutes) {
            return false;
        }
        return true;
    }

    private static boolean containsWholeWord(String text, String target) {
        int idx = text.indexOf(target);
        while (idx >= 0) {
            boolean startOk = (idx == 0) || !Character.isLetterOrDigit(text.charAt(idx - 1));
            int end = idx + target.length();
            boolean endOk = (end == text.length()) || !Character.isLetterOrDigit(text.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            idx = text.indexOf(target, idx + 1);
        }
        return false;
    }

    private static String cleanLabel(String s) {
        return s == null ? "" : s.replace("\uFEFF", "").trim();
    }
}
