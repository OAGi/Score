package org.oagi.score.gateway.http.common.filter;

/**
 * The number of edits between two words, where an edit inserts, removes, or replaces a letter, or swaps two letters
 * next to each other. This is the restricted form of the Damerau-Levenshtein distance, also called the optimal
 * string alignment distance: letters that were swapped are not edited again, so {@code ca} is three edits from
 * {@code abc}, not two.
 * <p>
 * The {@code levenshtein} function of the database counts a swap as two edits, which would put a common typo such as
 * {@code invocie} too far from a short word to correct it.
 */
public final class DamerauLevenshtein {

    private DamerauLevenshtein() {
    }

    public static int distance(String a, String b) {
        int[][] distance = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); ++i) {
            distance[i][0] = i;
        }
        for (int j = 0; j <= b.length(); ++j) {
            distance[0][j] = j;
        }
        for (int i = 1; i <= a.length(); ++i) {
            for (int j = 1; j <= b.length(); ++j) {
                int replacement = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                distance[i][j] = Math.min(distance[i - 1][j - 1] + replacement,
                        Math.min(distance[i - 1][j], distance[i][j - 1]) + 1);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    distance[i][j] = Math.min(distance[i][j], distance[i - 2][j - 2] + 1);
                }
            }
        }
        return distance[a.length()][b.length()];
    }
}
