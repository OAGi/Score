package org.oagi.score.gateway.http.common.filter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The words that a set of names is made of, to correct the spelling of a search that found nothing.
 * <p>
 * Only a word that no name contains is corrected, so a word is never replaced when it could be what was meant. A
 * dictionary of other real words can be given as well: its words are never corrected either, but no word is
 * corrected to one of them, because the searched names need not have it. A
 * word of joined words, such as {@code GetBOMHeadr}, is taken apart where its case or punctuation shows a new word,
 * and only the parts that no word of the names starts with are corrected. The
 * correction is the word of the names that needs the fewest edits, see {@link DamerauLevenshtein}. Among words with
 * as many edits, the one that more names have comes first.
 */
public class NameWordDictionary {

    /**
     * A shorter word is too close to too many other words.
     */
    private static final int MIN_CORRECTABLE_LENGTH = 4;
    /**
     * From this length on, two edits are allowed instead of one.
     */
    private static final int TWO_EDITS_LENGTH = 8;
    private static final int MAX_SUGGESTIONS = 3;
    /**
     * How many adjacent words of a name are joined into one candidate, to correct a query that joins words.
     */
    private static final int MAX_PHRASE_WORDS = 3;
    private static final Pattern PUNCTUATION = Pattern.compile("[^A-Za-z0-9\\s]+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private static final String CAMEL_CASE_BOUNDARY_REGEX = "(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])";
    private static final Pattern CAMEL_CASE_BOUNDARY = Pattern.compile(CAMEL_CASE_BOUNDARY_REGEX);
    // Where a word of a query can be taken apart without losing a character: between joined words, and around
    // punctuation, such as the "." or "_" that a word of a DEN ends with.
    private static final Pattern PART_BOUNDARY = Pattern.compile(CAMEL_CASE_BOUNDARY_REGEX
            + "|(?<=[^A-Za-z0-9])(?=[A-Za-z0-9])|(?<=[A-Za-z0-9])(?=[^A-Za-z0-9])");
    private static final Pattern NOT_ALPHANUMERIC = Pattern.compile("[^A-Za-z0-9]+");
    private static final Pattern LETTERS = Pattern.compile("[A-Za-z]+");

    private record Word(String lowerCase, String spelling, int nameCount) {
    }

    // The names in each form that a search compares a word with, one name to a line.
    private final String searchedText;
    private final List<Word> words;
    // Adjacent words of the names joined into one, spelled with a space between them.
    private final List<Word> phrases;

    public NameWordDictionary(Collection<String> names) {
        StringBuilder text = new StringBuilder();
        // For each word in lower case, how many times it is written in each way.
        Map<String, Map<String, Integer>> spellings = new HashMap<>();
        Map<String, Integer> nameCounts = new HashMap<>();
        Map<String, Map<String, Integer>> phraseSpellings = new HashMap<>();
        Map<String, Integer> phraseCounts = new HashMap<>();

        for (String name : names) {
            if (name == null) {
                continue;
            }
            for (String form : List.of(name, ContainsFilterBuilder.compact(name),
                    ContainsFilterBuilder.compact(name.replace("Identifier", "ID")))) {
                text.append(form.toLowerCase(Locale.ROOT)).append('\n');
            }

            Set<String> wordsOfName = new LinkedHashSet<>();
            NOT_ALPHANUMERIC.splitAsStream(name)
                    .flatMap(part -> Arrays.stream(CAMEL_CASE_BOUNDARY.split(part)))
                    .filter(word -> !word.isEmpty())
                    .forEach(word -> {
                        String lowerCase = word.toLowerCase(Locale.ROOT);
                        spellings.computeIfAbsent(lowerCase, k -> new HashMap<>()).merge(word, 1, Integer::sum);
                        wordsOfName.add(lowerCase);
                    });
            wordsOfName.forEach(word -> nameCounts.merge(word, 1, Integer::sum));

            Set<String> phrasesOfName = new LinkedHashSet<>();
            for (String segment : PUNCTUATION.split(name)) {
                List<String> segmentWords = WHITESPACE.splitAsStream(segment.trim())
                        .flatMap(part -> Arrays.stream(CAMEL_CASE_BOUNDARY.split(part)))
                        .filter(word -> !word.isEmpty())
                        .toList();
                for (int from = 0; from < segmentWords.size(); ++from) {
                    for (int to = from + 2; to <= Math.min(segmentWords.size(), from + MAX_PHRASE_WORDS); ++to) {
                        List<String> phraseWords = segmentWords.subList(from, to);
                        String spelling = String.join(" ", phraseWords);
                        String lowerCase = String.join("", phraseWords).toLowerCase(Locale.ROOT);
                        phraseSpellings.computeIfAbsent(lowerCase, k -> new HashMap<>()).merge(spelling, 1, Integer::sum);
                        phrasesOfName.add(lowerCase);
                    }
                }
            }
            phrasesOfName.forEach(phrase -> phraseCounts.merge(phrase, 1, Integer::sum));
        }

        this.searchedText = text.toString();
        this.words = nameCounts.entrySet().stream()
                .map(e -> new Word(e.getKey(), usualSpelling(spellings.get(e.getKey())), e.getValue()))
                .toList();
        this.phrases = phraseCounts.entrySet().stream()
                .map(e -> new Word(e.getKey(), usualSpelling(phraseSpellings.get(e.getKey())), e.getValue()))
                .toList();
    }

    private static String usualSpelling(Map<String, Integer> spellings) {
        return spellings.entrySet().stream()
                .max(Map.Entry.<String, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                .orElseThrow()
                .getKey();
    }

    /**
     * The queries to try instead of one that found nothing, the likeliest first. The list is empty when there is
     * nothing to correct: the query is quoted, every word of it is in some name, or a word that is in none has no
     * close enough word to replace it with.
     */
    public List<String> suggest(String query) {
        return suggest(query, null);
    }

    /**
     * Like {@link #suggest(String)}, but a word of {@code otherRealWords} is not corrected, even when no name of
     * this dictionary has it.
     */
    public List<String> suggest(String query, NameWordDictionary otherRealWords) {
        String q = query.trim();
        if (q.isEmpty() || ContainsFilterBuilder.isQuoted(q)) {
            return List.of();
        }

        String[] tokens = q.split("\\s+");
        List<List<String>> choices = new ArrayList<>();
        boolean corrected = false;
        for (int i = 0; i < tokens.length; ++i) {
            String word = tokens[i];
            if (isInSomeName(word) || (otherRealWords != null && otherRealWords.isInSomeName(word))) {
                choices.add(List.of(word));
                continue;
            }
            List<String> corrections = wordCorrections(word, otherRealWords);
            if (corrections.isEmpty() && i + 1 < tokens.length) {
                // The words may have been meant to be one, such as "wok time" for "work time" typed apart.
                corrections = phraseCorrections(word + tokens[i + 1]);
                if (!corrections.isEmpty()) {
                    ++i;
                }
            }
            if (corrections.isEmpty()) {
                return List.of();
            }
            choices.add(corrections);
            corrected = true;
        }
        if (!corrected) {
            return List.of();
        }

        return combine(choices, " ");
    }

    /**
     * Up to {@link #MAX_SUGGESTIONS} texts made of one choice for each place, the likeliest first: the n-th text
     * takes the n-th choice of each place, or its last one when it has fewer.
     */
    private static List<String> combine(List<List<String>> choices, String separator) {
        Set<String> texts = new LinkedHashSet<>();
        for (int n = 0; n < MAX_SUGGESTIONS; ++n) {
            List<String> text = new ArrayList<>(choices.size());
            for (List<String> choice : choices) {
                text.add(choice.get(Math.min(n, choice.size() - 1)));
            }
            texts.add(String.join(separator, text));
        }
        return List.copyOf(texts);
    }

    /**
     * What a word that no name has may have been meant to be, first with its parts corrected one by one, and then
     * as one word, in case it was not meant to be taken apart, such as {@code IdenTifer}.
     */
    private List<String> wordCorrections(String word, NameWordDictionary otherRealWords) {
        Set<String> corrections = new LinkedHashSet<>(partCorrections(word, otherRealWords));
        if (LETTERS.matcher(word).matches()) {
            corrections.addAll(corrections(word));
            corrections.addAll(phraseCorrections(word));
        }
        return corrections.stream().limit(MAX_SUGGESTIONS).toList();
    }

    /**
     * The word with each of its parts that no word of the names starts with corrected; none when there is no such
     * part, or when one of them cannot be corrected.
     */
    private List<String> partCorrections(String word, NameWordDictionary otherRealWords) {
        List<List<String>> choices = new ArrayList<>();
        boolean corrected = false;
        for (String part : PART_BOUNDARY.split(word)) {
            // Punctuation is kept as it is.
            if (NOT_ALPHANUMERIC.matcher(part).matches() || startsSomeWord(part)
                    || (otherRealWords != null && otherRealWords.startsSomeWord(part))) {
                choices.add(List.of(part));
                continue;
            }
            List<String> corrections = LETTERS.matcher(part).matches() ? corrections(part) : List.of();
            if (corrections.isEmpty()) {
                return List.of();
            }
            choices.add(corrections);
            corrected = true;
        }
        return corrected ? combine(choices, "") : List.of();
    }

    /**
     * Whether the search of {@link ContainsFilterBuilder#containsName} would find the word in some name.
     */
    private boolean isInSomeName(String word) {
        String lowerCase = word.toLowerCase(Locale.ROOT);
        Set<String> forms = new LinkedHashSet<>();
        forms.add(lowerCase);
        forms.addAll(WordNumbers.regularSingulars(lowerCase));
        for (String form : forms) {
            String compact = ContainsFilterBuilder.compact(form);
            if (searchedText.contains(form) || (!compact.isEmpty() && searchedText.contains(compact))) {
                return true;
            }
        }
        return startsSomeWord(WordNumbers.exceptionForms(lowerCase));
    }

    /**
     * Whether a part of joined words is a word of the names, or the start of one. Being in some name is not enough:
     * a part begins a word, but {@code itme} is also in {@code UnitMeasure} with its words joined.
     */
    private boolean startsSomeWord(String part) {
        String lowerCase = part.toLowerCase(Locale.ROOT);
        Set<String> forms = new LinkedHashSet<>();
        forms.add(lowerCase);
        forms.addAll(WordNumbers.regularSingulars(lowerCase));
        forms.addAll(WordNumbers.exceptionForms(lowerCase));
        return startsSomeWord(forms);
    }

    private boolean startsSomeWord(Set<String> forms) {
        return words.stream().anyMatch(w -> forms.stream().anyMatch(w.lowerCase()::startsWith));
    }

    /**
     * The words of the names that are closest to the given one, spelled as the names usually spell them, but
     * starting with a capital when the given one does, as the parts of a joined word do.
     */
    private List<String> corrections(String typed) {
        String word = typed.toLowerCase(Locale.ROOT);
        if (word.length() < MIN_CORRECTABLE_LENGTH) {
            return List.of();
        }
        int maxEdits = word.length() < TWO_EDITS_LENGTH ? 1 : 2;

        record Candidate(Word word, int edits) {
        }
        return words.stream()
                .filter(w -> Math.abs(w.lowerCase().length() - word.length()) <= maxEdits)
                .map(w -> new Candidate(w, DamerauLevenshtein.distance(word, w.lowerCase())))
                .filter(c -> c.edits() <= maxEdits)
                .sorted(Comparator.<Candidate>comparingInt(Candidate::edits)
                        .thenComparing(c -> c.word().nameCount(), Comparator.reverseOrder())
                        .thenComparing(c -> c.word().lowerCase()))
                .limit(MAX_SUGGESTIONS)
                .map(c -> capitalizedLike(typed, c.word().spelling()))
                .toList();
    }

    /**
     * The adjacent words of the names, closest to the given text typed as one word, such as {@code woktime} for
     * {@code Work Time}. They are spelled apart, as the names spell them.
     */
    private List<String> phraseCorrections(String typed) {
        String text = typed.toLowerCase(Locale.ROOT);
        if (!LETTERS.matcher(text).matches() || text.length() < MIN_CORRECTABLE_LENGTH) {
            return List.of();
        }
        int maxEdits = text.length() < TWO_EDITS_LENGTH ? 1 : 2;

        record Candidate(Word word, int edits) {
        }
        return phrases.stream()
                .filter(w -> Math.abs(w.lowerCase().length() - text.length()) <= maxEdits)
                .map(w -> new Candidate(w, DamerauLevenshtein.distance(text, w.lowerCase())))
                .filter(c -> c.edits() <= maxEdits)
                .sorted(Comparator.<Candidate>comparingInt(Candidate::edits)
                        .thenComparing(c -> c.word().nameCount(), Comparator.reverseOrder())
                        .thenComparing(c -> c.word().lowerCase()))
                .limit(MAX_SUGGESTIONS)
                .map(c -> capitalizedLike(typed, c.word().spelling()))
                .toList();
    }

    private static String capitalizedLike(String typed, String spelling) {
        if (!Character.isUpperCase(typed.charAt(0))) {
            return spelling;
        }
        return Character.toUpperCase(spelling.charAt(0)) + spelling.substring(1);
    }
}
