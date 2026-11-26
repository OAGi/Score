package org.oagi.score.gateway.http.common.filter;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The singular and plural forms of an English word, so that a search treats them as the same word.
 * <p>
 * Nothing here knows whether a word is singular or plural. A word that is in the list of exceptions has the forms
 * that the list gives. The forms of any other word are guessed from its ending, so a guess may not be a real word,
 * and an irregular plural that is not in the list is not found.
 */
final class WordNumbers {

    private record NumberPair(String singular, String plural) {
    }

    // The plurals that the endings do not tell, or tell wrongly. "data" and "media" are not here: names use them as
    // words of their own, and "medium" also means a size or a degree.
    private static final List<NumberPair> EXCEPTIONS = List.of(
            new NumberPair("analysis", "analyses"),
            new NumberPair("axis", "axes"),
            new NumberPair("axe", "axes"),
            new NumberPair("basis", "bases"),
            new NumberPair("base", "bases"),
            new NumberPair("child", "children"),
            new NumberPair("criterion", "criteria"),
            new NumberPair("half", "halves"),
            new NumberPair("index", "indices"),
            new NumberPair("life", "lives"),
            new NumberPair("person", "people"));

    // Words of the list that also have the plural that their ending tells.
    private static final Map<String, String> ALSO_REGULAR = Map.of("index", "indexes", "person", "persons");

    private WordNumbers() {
    }

    /**
     * The words that the given word may be the plural of, in lower case, guessed from its ending; none if it does not
     * look like a regular plural, or if it is a plural of the list of exceptions.
     */
    static Set<String> regularSingulars(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        Set<String> singulars = new LinkedHashSet<>();
        if (!exceptionSingulars(w).isEmpty()) {
            return singulars;
        }
        if (w.equals("ids")) {
            singulars.add("id");
        }
        // "status", "analysis", and "class" end with an "s" but are singular. Short words are mostly abbreviations.
        if (w.length() < 4 || !w.endsWith("s") || w.endsWith("ss") || w.endsWith("us") || w.endsWith("is")) {
            return singulars;
        }
        if (w.endsWith("ies")) {
            singulars.add(w.substring(0, w.length() - 3) + "y");
            return singulars;
        }
        if (w.matches(".*(sses|uses|xes|zes|ches|shes)")) {
            singulars.add(w.substring(0, w.length() - 2));
        }
        if (!w.endsWith("sses")) {
            singulars.add(w.substring(0, w.length() - 1));
        }
        return singulars;
    }

    /**
     * The other forms that the list of exceptions gives for the word, or for the singular that its ending tells, so
     * that {@code persons} also gives {@code people}. These are spelled too differently, or are too much alike to
     * unrelated words, to be searched anywhere in a name: {@code axes} is a part of {@code taxes}.
     */
    static Set<String> exceptionForms(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        Set<String> forms = new LinkedHashSet<>(exceptionSingulars(w));
        forms.addAll(exceptionPlurals(w));
        regularSingulars(w).forEach(singular -> forms.addAll(exceptionPlurals(singular)));
        forms.remove(w);
        return forms;
    }

    /**
     * The word itself followed by its other forms.
     */
    static Set<String> forms(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        Set<String> forms = new LinkedHashSet<>();
        forms.add(w);

        Set<String> exceptionSingulars = exceptionSingulars(w);
        Set<String> exceptionPlurals = exceptionPlurals(w);
        if (!exceptionSingulars.isEmpty() || !exceptionPlurals.isEmpty()) {
            forms.addAll(exceptionSingulars);
            forms.addAll(exceptionPlurals);
            if (ALSO_REGULAR.containsKey(w)) {
                forms.add(ALSO_REGULAR.get(w));
            }
            return forms;
        }

        Set<String> singulars = regularSingulars(w);
        if (singulars.isEmpty()) {
            forms.add(regularPlural(w));
        } else {
            forms.addAll(singulars);
            singulars.forEach(singular -> forms.addAll(exceptionPlurals(singular)));
        }
        return forms;
    }

    private static Set<String> exceptionSingulars(String plural) {
        Set<String> singulars = new LinkedHashSet<>();
        EXCEPTIONS.stream().filter(e -> e.plural().equals(plural)).forEach(e -> singulars.add(e.singular()));
        return singulars;
    }

    private static Set<String> exceptionPlurals(String singular) {
        Set<String> plurals = new LinkedHashSet<>();
        EXCEPTIONS.stream().filter(e -> e.singular().equals(singular)).forEach(e -> plurals.add(e.plural()));
        return plurals;
    }

    private static String regularPlural(String w) {
        if (w.matches(".*[^aeiou]y")) {
            return w.substring(0, w.length() - 1) + "ies";
        }
        if (w.matches(".*(s|x|z|ch|sh)")) {
            return w + "es";
        }
        return w + "s";
    }
}
