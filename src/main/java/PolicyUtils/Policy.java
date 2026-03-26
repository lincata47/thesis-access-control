package PolicyUtils;

import java.util.*;
import java.util.stream.Collectors;

public class Policy {

    private String policyName = "";

    private List<String> relations;
    private List<String> nPredicates;

    private List<String> allPredicates;
    private List<String> pPredicates;

    private Map<String, MaskFunction> masks;
    private List<String> userGroups;
    private boolean materialised;

    public Policy(String policyName, List<String> relations, List<String> allPredicates, Map<String, MaskFunction> masks, List<String> userGroups, boolean materialised) {
        this.policyName = policyName;
        this.relations = relations;
        this.allPredicates = allPredicates;

        this.nPredicates = getNormalPredicates(allPredicates);
        this.pPredicates = getParameterPredicates(allPredicates);

        this.masks = masks;
        this.userGroups = userGroups;
        this.materialised = materialised;
    }

    public Policy(List<String> relations,
                  List<String> allPredicates,
                  List<String> nPredicates,
                  List<String> pPredicate,
                  Map<String, MaskFunction> masks,
                  List<String> userGroups,
                  boolean materialised) {
        this.relations = relations;
        this.allPredicates = allPredicates;
        this.nPredicates = nPredicates;
        this.pPredicates = pPredicate;
        this.masks = masks;
        this.userGroups = userGroups;
        this.materialised = materialised;
    }

    public Policy(String policyName) {
        this.policyName = policyName;
    }

    public String createView(String name) {
        String view = isMaterialised() ? ("CREATE MATERIALIZED VIEW " + name + " AS ") : ("CREATE VIEW " + name + " AS ");
        view += "SELECT " + getSelectAttributes() + " ";
        view += "FROM " + getFromRelations() + " ";
        view += "WHERE " + getWherePredicates();

        return view;
    }

    public static boolean isParameterized(String predicate) {
        return predicate.startsWith("$");
    }

    public String getSelectAttributes() {
        StringJoiner joiner = new StringJoiner(", ");
        for (Map.Entry<String, MaskFunction> e : masks.entrySet()) {
            String attribute = e.getKey();
            MaskFunction mf = e.getValue();
            if (mf != null) {
                joiner.add(mf.toSql(attribute));
            } else {
                joiner.add(attribute);
            }
        }
        return joiner.toString();
    }

    public String getFromRelations() {
        StringJoiner joiner = new StringJoiner(", ");
        for (String s : relations) {
            joiner.add(s);
        }
        return joiner.toString();
    }

    public String getWherePredicates() {
        if (nPredicates == null || nPredicates.isEmpty()) return "";
        StringJoiner j = new StringJoiner(" AND ");
        for (String p : nPredicates) {
            if (p != null && !p.isBlank()) j.add(p.trim());
        }
        return j.toString();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Policy)) return false;
        Policy other = (Policy) o;
        return Objects.equals(this.policyName, other.policyName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.policyName);
    }

    @Override
    public String toString() {
        return "Relations: " + relations.toString() + "\n"
//                + "All Predicates: " + allPredicates.toString() + "\n"
                + "Normal Predicates: " + nPredicates + "\n"
//                + "Param Predicates: " + pPredicates + "\n"
                + "Masks: " + printMaskNames(masks) + "\n"
                + "User groups: " + userGroups.toString() + "\n"
//                + "Materialised: " + isMaterialised()
                + "\n";

        //return policyName.equalsIgnoreCase(" ") ? "EMPTY" : policyName;

    }

    public Set<String> getCoveredAttributes() {
        return masks.keySet().stream()
                .map(String::toLowerCase)
                .collect(Collectors.toSet());
    }

    public List<String> getRelations() {
        return relations.stream()
                .map(x -> x.toLowerCase(Locale.ROOT))
                .collect(Collectors.toList());
    }

    public List<String> getNormalPredicates(List<String> allPredicates) {
        List<String> normals = new ArrayList<>();
        for (String predRaw : allPredicates) {
            String pred = predRaw.trim();
            if (!Policy.isParameterized(pred)) {
                normals.add(pred);
            }
        }
        return normals;
    }

    public List<String> getParameterPredicates(List<String> allPredicates) {
        List<String> params = new ArrayList<>();
        for (String predRaw : allPredicates) {
            String p = predRaw.trim();
            if (Policy.isParameterized(p)) {
                params.add(p);
            }
        }
        return params;
    }


    public void setRelations(List<String> relations) {
        this.relations = relations;
    }

    public void addRelations(String relation) {
        this.relations.add(relation);
    }

    public List<String> getAllPredicates() {
        return allPredicates;
    }

    public void setAllPredicates(List<String> allPredicates) {
        this.allPredicates = allPredicates;
    }

    public void addPredicate(String predicate) {
        this.allPredicates.add(predicate);
    }

    public Map<String, MaskFunction> getMasks() {
        return masks;
    }

    public void setMasks(Map<String, MaskFunction> masks) {
        this.masks = masks;
    }

    public void addMaskFunction(String attribute, String functionName, List<String> params) {
        masks.put(attribute, new MaskFunction(functionName, params));
    }

    public List<String> getUserGroups() {
        return userGroups;
    }

    public void setUserGroups(List<String> userGroups) {
        this.userGroups = userGroups;
    }

    public void addUserGroup(String userGroup) {
        this.userGroups.add(userGroup);
    }

    public boolean isMaterialised() {
        return materialised;
    }

    public void setMaterialised(boolean materialised) {
        this.materialised = materialised;
    }

    public String getPolicyName() {
        return policyName;
    }

    public void setPolicyName(String policyName) {
        this.policyName = policyName;
    }

    public String printMapPredicates(Map<Integer, String> map) {
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        boolean first = true;
        for (Map.Entry<Integer, String> e : map.entrySet()) {
            if (!first) sb.append(", ");
            sb.append(e.getKey()).append(" -> ").append(e.getValue());
            first = false;
        }
        sb.append("]");
        return sb.toString();
    }

    public static String printMaskNames(Map<String, MaskFunction> masks) {
        String r = "[";
        for (Map.Entry<String, MaskFunction> entry : masks.entrySet()) {
            MaskFunction mf = entry.getValue();
            if (mf != null) {
                r += entry.getKey() + " -> " + mf.getName() + ", ";
            } else {
                r += entry.getKey() + " -> null ,";
            }
        }
        return r + "]";
    }

    public List<String> getJoinAttrs() {

        List<String> preds = nPredicates;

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
        List<String> preds = nPredicates;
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
