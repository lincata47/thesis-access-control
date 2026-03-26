package QueryUtils;

import java.util.*;
import java.util.stream.Collectors;

public class QueryParser {

    public static void main(String[] args) {
        String query = "SELECT a1, a2, count(aT) FROM x WHERE a3 = a4 AND a5 = '2' AND  GROUP BY x, yyy";
        QueryParser qe = new QueryParser(query);
        System.out.println("Join attributes: " + qe.getJoinAttrs());
        System.out.println("Filtering attributes: " + qe.getFilteringAttributes());
        System.out.println("Select attributes: " + qe.getSelectAttrs());
        System.out.println("Group by attributes: " + qe.getGroupByAttrs());
    }

    final private String query;

    public QueryParser(String query) {
        this.query = query;
    }

    public Set<String> getAllAttributes() {
        Set<Set<String>> attributesNotMerged = new LinkedHashSet<>();
        attributesNotMerged.add(getSelectAttrs());
        attributesNotMerged.add(new HashSet<>(getJoinAttrs()));
        attributesNotMerged.add(new HashSet<>(getFilteringAttributes()));
        attributesNotMerged.add(getGroupByAttrs());
        return attributesNotMerged.stream().flatMap(Set::stream).collect(Collectors.toSet());
    }


    public Set<String> getSelectAttrs() {

        String q = query.toLowerCase(Locale.ROOT);


        int sel = q.indexOf("select");
        int from = q.indexOf("from", sel + 6);
        if (sel < 0 || from < 0) return Collections.emptySet();


        String list = q.substring(sel + 6, from).trim();
        if (list.isEmpty()) return Collections.emptySet();


        Set<String> out = new LinkedHashSet<>();


        int start = 0;
        for (int i = 0; i <= list.length(); i++) {
            if (i == list.length() || list.charAt(i) == ',') {
                String item = list.substring(start, i).trim();
                if (!item.isEmpty()) {

                    int l = item.indexOf('('), r = item.lastIndexOf(')');
                    String attr = (l >= 0 && r > l) ? item.substring(l + 1, r).trim()
                            : item;
                    if (!attr.isEmpty()) out.add(attr);
                }
                start = i + 1;
            }
        }
        return out;
    }


    public Set<String> getGroupByAttrs() {
        String q = query.toLowerCase(Locale.ROOT);
        int g = q.indexOf("group by");
        if (g < 0) return Collections.emptySet();

        String list = q.substring(g + "group by".length()).trim();
        if (list.isEmpty()) return Collections.emptySet();

        Set<String> out = new LinkedHashSet<>();
        for (String part : list.split(",")) {
            String a = part.trim();
            if (!a.isEmpty()) out.add(a);
        }
        return out;
    }


    public List<String> getPredicates(String query) {
        String q = query.toLowerCase(Locale.ROOT);

        int w = q.indexOf("where");
        if (w < 0) return Collections.emptyList();
        int afterWhere = w + "where".length();

        int end = q.indexOf("group by", afterWhere);
        if (end < 0) end = q.length();

        String s = q.substring(afterWhere, end).trim();
        if (s.isEmpty()) return Collections.emptyList();


        List<String> preds = new ArrayList<>();
        boolean inSingleQuotes = false;
        int start = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'') inSingleQuotes = !inSingleQuotes;

            if (!inSingleQuotes && i + 3 <= s.length() && s.startsWith("and", i)) {
                char before = (i > 0) ? s.charAt(i - 1) : ' ';
                char after = (i + 3 < s.length()) ? s.charAt(i + 3) : ' ';
                if (Character.isWhitespace(before) && Character.isWhitespace(after)) {
                    preds.add(s.substring(start, i).trim());
                    start = i + 3;
                    i += 2;
                }
            }
        }
        preds.add(s.substring(start).trim());

        return preds;
    }

    public List<String> getJoinAttrs() {

        List<String> preds = getPredicates(query);

        List<String> joins = new ArrayList<>();
        for (String p : preds) {
            int eq = p.indexOf('=');
            if (eq < 0) continue;

            if (eq > 0) {
                char leftBefore = p.charAt(eq - 1);
                if (leftBefore == '<' || leftBefore == '>') continue;
            }

            if (eq + 1 >= p.length() || p.charAt(eq + 1) != ' ') continue;

            String left = p.substring(0, eq).trim();
            String right = p.substring(eq + 1).trim();

            if (looksLikeAttrUnderSingleQuoteRule(left) && looksLikeAttrUnderSingleQuoteRule(right)) {
                joins.add(left);
                joins.add(right);
            }
        }
        return joins;
    }

    public List<String> getFilteringAttributes() {
        List<String> preds = getPredicates(query);
        List<String> out = new ArrayList<>();

        for (String p : preds) {
            int[] op = findOpOutsideQuotes(p);
            if (op[0] < 0) continue;

            int opPos = op[0], opLen = op[1];
            String left = p.substring(0, opPos).trim();
            String right = p.substring(opPos + opLen).trim();

            boolean leftIsConst = isSingleQuoted(left) || isNumeric(left);
            boolean rightIsConst = isSingleQuoted(right) || isNumeric(right);


            if (leftIsConst ^ rightIsConst) {
                out.add(leftIsConst ? right : left);
            }
        }
        return out;
    }


    private static int[] findOpOutsideQuotes(String s) {
        boolean inSingle = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'') {
                inSingle = !inSingle;
                continue;
            }
            if (inSingle) continue;


            if (i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                if (c == '<' && n == '=') return new int[]{i, 2};
                if (c == '>' && n == '=') return new int[]{i, 2};
            }

            if (c == '=' || c == '<' || c == '>') {
                return new int[]{i, 1};
            }
        }
        return new int[]{-1, 0};
    }


    private static boolean looksLikeAttrUnderSingleQuoteRule(String t) {
        if (t.isEmpty()) return false;
        if (isSingleQuoted(t)) return false;
        if (isNumeric(t)) return false;
        return true;
    }

    private static boolean isSingleQuoted(String t) {
        return t.length() >= 2 && t.charAt(0) == '\'' && t.charAt(t.length() - 1) == '\'';
    }

    private static boolean isNumeric(String t) {
        try {
            Double.parseDouble(t);
            return true;
        } catch (Exception e) {
            return false;
        }
    }


}
