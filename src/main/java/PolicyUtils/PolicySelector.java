package PolicyUtils;

import QueryUtils.QueryParser;

import java.util.*;
import java.util.stream.Collectors;

public class PolicySelector {


    private List<Policy> policies;
    private String userQuery;
    private Set<String> allowedRoleNames;

    private Map<String, List<Policy>> tablePolicies;
    public Map<Policy, List<String>> policyCoverage;

    public PolicySelector(List<Policy> allPolicies, String userQuery, Set<String> allowedRoleNames) {

        this.userQuery = userQuery;
        this.allowedRoleNames = allowedRoleNames;

        List<Policy> filteredForCurrentRole = getPoliciesForCurrentRole(allPolicies, allowedRoleNames);
        List<Policy> filteredForQr = getPoliciesRelevantForQr(filteredForCurrentRole);

        this.policies = filteredForQr;

        this.tablePolicies = buildTablePolicies(this.policies, userQuery);
        this.policyCoverage = buildPolicyCoverage(tablePolicies);
    }


    public List<List<Policy>> getRelevantPolicies() {

        List<List<Policy>> pq = getPq();

        QueryParser qe = new QueryParser(userQuery);
        Set<String> aq = qe.getAllAttributes();

        List<List<Policy>> out = new ArrayList<>();

        for (List<Policy> tuple : pq) {
            Set<String> coveredAttributesByTuple = tuple.stream()
                    .map(Policy::getCoveredAttributes)
                    .flatMap(Set::stream)
                    .collect(Collectors.toSet());
            if (coveredAttributesByTuple.containsAll(aq)) out.add(tuple);
        }
        return out;
    }

    private List<Policy> getPoliciesForCurrentRole(List<Policy> allPolicies, Set<String> allowedRoleNames) {
        if (allPolicies == null || allPolicies.isEmpty()) return List.of();
        if (allowedRoleNames == null || allowedRoleNames.isEmpty()) return List.of();

        final Set<String> allowed = allowedRoleNames.stream()
                .filter(Objects::nonNull)
                .map(s -> s.trim().toLowerCase())
                .collect(Collectors.toUnmodifiableSet());

        return allPolicies.stream()
                .filter(p -> {
                    List<String> groups = p.getUserGroups();
                    if (groups == null || groups.isEmpty()) return false;
                    for (String g : groups) {
                        if (g != null && allowed.contains(g.trim().toLowerCase())) return true;
                    }
                    return false;
                })
                .collect(Collectors.toList());
    }


    private List<Policy> getPoliciesRelevantForQr(List<Policy> allPolicies) {

        List<String> qr = getRelations(userQuery);

        return allPolicies.stream()
                .filter(x -> qr.containsAll(x.getRelations()))
                .collect(Collectors.toList());
    }


    public List<List<Policy>> getPq() {
        if (tablePolicies == null || policyCoverage == null) throw new IllegalStateException();

        LinkedHashSet<String> Qr = new LinkedHashSet<>(tablePolicies.keySet());

        Map<Policy, Set<String>> coverage = new LinkedHashMap<>();
        policyCoverage.forEach((p, ts) -> coverage.put(p, new LinkedHashSet<>(ts)));


        for (String t : Qr) {
            boolean ok = coverage.entrySet().stream().anyMatch(en -> en.getValue().contains(t));
            if (!ok) return List.of();
        }

        List<Policy> cands = coverage.keySet().stream()
                .sorted(
                        Comparator
                                .comparingInt((Policy p) -> coverage.get(p).size())
                                .reversed()
                                .thenComparing(Policy::getPolicyName)
                )
                .collect(Collectors.toList());


        List<List<Policy>> out = new ArrayList<>();
        LinkedHashSet<String> remaining = new LinkedHashSet<>(Qr);
        List<Policy> chosen = new ArrayList<>();
        Deque<Frame> stack = new ArrayDeque<>();
        Deque<Set<String>> undo = new ArrayDeque<>();

        stack.push(new Frame(0));

        while (!stack.isEmpty()) {

            if (remaining.isEmpty()) {
                out.add(new ArrayList<>(chosen));
                stack.pop();

                if (undo.isEmpty()) break;

                chosen.remove(chosen.size() - 1);
                remaining.addAll(undo.pop());

                if (!stack.isEmpty()) stack.peek().i++;
                continue;
            }

            Frame f = stack.peek();
            if (f.i >= cands.size()) {
                stack.pop();
                if (undo.isEmpty()) break;
                chosen.remove(chosen.size() - 1);
                remaining.addAll(undo.pop());
                if (!stack.isEmpty()) stack.peek().i++;
                continue;
            }

            Policy p = cands.get(f.i);
            Set<String> cov = coverage.get(p);

            if (remaining.containsAll(cov)) {
                chosen.add(p);
                remaining.removeAll(cov);
                undo.push(new LinkedHashSet<>(cov));
                stack.push(new Frame(f.i + 1));
            } else {
                f.i++;
            }
        }
        return out;
    }

    private static final class Frame {
        int i;

        Frame(int i) {
            this.i = i;
        }
    }


    public static void printTablePolicies(Map<String, List<Policy>> tablePolicies) {
        if (tablePolicies == null || tablePolicies.isEmpty()) {
            System.out.println("No table policies available.");
            return;
        }

        for (Map.Entry<String, List<Policy>> entry : tablePolicies.entrySet()) {
            String table = entry.getKey();
            List<Policy> policies = entry.getValue();

            System.out.println("Table: " + table);
            if (policies == null || policies.isEmpty()) {
                System.out.println("  (no policies)");
            } else {
                for (int i = 0; i < policies.size(); i++) {
                    Policy p = policies.get(i);
                    System.out.println(p.getPolicyName());
                }
            }
        }
    }


    private static List<String> getJoinPredicates(String query) {
        List<String> result = new ArrayList<>();
        if (query == null) return result;

        final String JOIN = " join ";
        final String ON = " on ";
        final String FROM = " from ";
        final String WHERE = " where ";
        final String GROUP_BY = " group by ";


        String norm = normalizeWhitespace(query);
        String lower = norm.toLowerCase();

        int fromIdx = lower.indexOf(FROM);
        if (fromIdx < 0) return result;
        int fromStart = fromIdx + FROM.length();

        int whereIdx = lower.indexOf(WHERE, fromStart);
        int groupIdx = lower.indexOf(GROUP_BY, fromStart);
        int fromEnd = lower.length();
        if (whereIdx >= 0) fromEnd = Math.min(fromEnd, whereIdx);
        if (groupIdx >= 0) fromEnd = Math.min(fromEnd, groupIdx);
        if (fromStart >= fromEnd) return result;

        String fromClauseLower = lower.substring(fromStart, fromEnd).trim();
        String fromClauseOrig = norm.substring(fromStart, fromEnd).trim();

        int pos = 0;
        while (true) {
            int joinIdx = fromClauseLower.indexOf(JOIN, pos);
            if (joinIdx < 0) break;

            int onIdx = fromClauseLower.indexOf(ON, joinIdx + JOIN.length());
            if (onIdx < 0) break;

            int predStartRel = onIdx + ON.length();
            int nextJoinRel = fromClauseLower.indexOf(JOIN, predStartRel);
            int predEndRel = (nextJoinRel >= 0) ? nextJoinRel : fromClauseLower.length();

            String predicate = fromClauseOrig.substring(predStartRel, predEndRel).trim();
            if (!predicate.isEmpty()) result.add(predicate);

            pos = predEndRel;
        }

        return result;
    }


    public static List<String> getRelations(String query) {

        if (query == null) return List.of();

        String normalized = normalizeWhitespace(query).toLowerCase();

        int fromIdx = normalized.indexOf(" from ");
        if (fromIdx < 0) return List.of();

        int fromStart = fromIdx + " from ".length();
        int whereIdx = normalized.indexOf(" where ", fromStart);
        int groupIdx = normalized.indexOf(" group by ", fromStart);

        int fromEnd = normalized.length();
        if (whereIdx >= 0) fromEnd = Math.min(fromEnd, whereIdx);
        if (groupIdx >= 0) fromEnd = Math.min(fromEnd, groupIdx);

        if (fromStart >= fromEnd) return List.of();

        String fromClause = normalized.substring(fromStart, fromEnd).trim();
        if (fromClause.isEmpty()) return List.of();


        Set<String> tables = new LinkedHashSet<>();

        if (fromClause.contains(" join ")) {

            int firstJoin = fromClause.indexOf(" join ");
            String firstTerm = fromClause.substring(0, firstJoin).trim();
            addFirstTokenIfTable(tables, firstTerm);

            int pos = firstJoin;
            while (pos >= 0) {
                int tableStart = pos + " join ".length();
                int onIdx = fromClause.indexOf(" on ", tableStart);

                String joinedTerm;
                if (onIdx >= 0) {
                    joinedTerm = fromClause.substring(tableStart, onIdx).trim();
                    addFirstTokenIfTable(tables, joinedTerm);
                    pos = fromClause.indexOf(" join ", onIdx + " on ".length());
                } else {

                    joinedTerm = fromClause.substring(tableStart).trim();
                    addFirstTokenIfTable(tables, joinedTerm);
                    break;
                }
            }
        } else {

            int start = 0;
            while (start <= fromClause.length()) {
                int comma = fromClause.indexOf(',', start);
                String term = (comma >= 0)
                        ? fromClause.substring(start, comma).trim()
                        : fromClause.substring(start).trim();
                addFirstTokenIfTable(tables, term);
                if (comma < 0) break;
                start = comma + 1;
            }
        }

        return new ArrayList<>(tables);
    }


    private static String normalizeWhitespace(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        boolean inSpace = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                if (!inSpace) {
                    sb.append(' ');
                    inSpace = true;
                }
            } else {
                sb.append(c);
                inSpace = false;
            }
        }

        String out = sb.toString().trim();
        return out;
    }


    private static String firstToken(String term) {

        while (!term.isEmpty() && (term.charAt(0) == '(')) {
            term = term.substring(1).trim();
        }
        int space = term.indexOf(' ');
        if (space >= 0) term = term.substring(0, space).trim();

        while (!term.isEmpty() && (term.charAt(term.length() - 1) == ')')) {
            term = term.substring(0, term.length() - 1).trim();
        }
        return term;
    }

    private static void addFirstTokenIfTable(Set<String> acc, String term) {
        if (term == null || term.isEmpty()) return;
        String t = firstToken(term);
        if (!t.isEmpty()) acc.add(t);
    }


    public Map<String, List<Policy>> buildTablePolicies(List<Policy> policies, String query) {
        if (policies == null) policies = Collections.emptyList();
        if (query == null) query = "";

        LinkedHashSet<String> qRelations = new LinkedHashSet<>();
        for (String rel : getRelations(query)) {
            qRelations.add(rel.toLowerCase());
        }

        Map<String, List<Policy>> result = new LinkedHashMap<>();
        for (String rel : qRelations) {
            result.put(rel, new ArrayList<>());
        }

        for (Policy p : policies) {
            if (p.getRelations() == null) continue;

            for (String rel : p.getRelations()) {
                String relNorm = rel.toLowerCase();
                if (qRelations.contains(relNorm)) {
                    result.get(relNorm).add(p);
                }
            }
        }
        return result;
    }


    public static Map<Policy, List<String>> buildPolicyCoverage(Map<String, List<Policy>> tablePolicies) {
        if (tablePolicies == null || tablePolicies.isEmpty()) {
            return Collections.emptyMap();
        }

        LinkedHashMap<Policy, LinkedHashSet<String>> tmp = new LinkedHashMap<>();

        for (Map.Entry<String, List<Policy>> e : tablePolicies.entrySet()) {
            String table = (e.getKey() == null) ? "" : e.getKey().toLowerCase(Locale.ROOT).trim();
            if (table.isEmpty()) continue;

            List<Policy> plist = e.getValue();
            if (plist == null) continue;

            for (Policy p : plist) {
                if (p == null) continue;
                tmp.computeIfAbsent(p, k -> new LinkedHashSet<>()).add(table);
            }
        }

        LinkedHashMap<Policy, List<String>> out = new LinkedHashMap<>();
        for (Map.Entry<Policy, LinkedHashSet<String>> e : tmp.entrySet()) {
            out.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
        return out;
    }


    public List<Policy> getPolicies() {
        return policies;
    }

    public void setPolicies(List<Policy> policies) {
        this.policies = policies;
    }

    public String getUserQuery() {
        return userQuery;
    }

    public void setUserQuery(String userQuery) {
        this.userQuery = userQuery;
    }

    public Set<String> getAllowedRoleNames() {
        return allowedRoleNames;
    }

    public void setAllowedRoleNames(Set<String> allowedRoleNames) {
        this.allowedRoleNames = allowedRoleNames;
    }

    public Map<String, List<Policy>> getTablePolicies() {
        return tablePolicies;
    }

    public void setTablePolicies(Map<String, List<Policy>> tablePolicies) {
        this.tablePolicies = tablePolicies;
    }

    public List<List<Policy>> getRelevantPolicies(int topK) {

        List<List<Policy>> pq = getPq();
        if (pq.isEmpty()) return List.of();


        QueryParser qe = new QueryParser(userQuery);
        Set<String> JQ = canonSet(qe.getJoinAttrs());
        Set<String> FQ = canonSet(qe.getFilteringAttributes());
        Set<String> SQ = canonSet(qe.getSelectAttrs());


        final List<TupleScore> scored = new ArrayList<>(pq.size());
        for (List<Policy> tuple : pq) {

            Set<String> disclosed = new LinkedHashSet<>();
            Set<String> joinInternal = new LinkedHashSet<>();
            Set<String> filterInternal = new LinkedHashSet<>();

            for (Policy p : tuple) {
                disclosed.addAll(canonSet(p.getCoveredAttributes()));
                joinInternal.addAll(canonList(p.getJoinAttrs()));
                filterInternal.addAll(canonList(p.getFilteringAttributes()));
            }

            Map<String, MaskFunction> maskByAttr = new HashMap<>();
            for (Policy p : tuple) {
                Map<String, MaskFunction> m = p.getMasks();
                if (m != null) {
                    m.forEach((attr, mf) -> maskByAttr.putIfAbsent(canon(attr), mf));
                }
            }

            int jHard = 0;
            int jSoft = 0;
            for (String a : JQ) {
                if (joinInternal.contains(a)) {
                    jHard++;
                } else if (disclosed.contains(a)) {
                    MaskFunction mf = maskByAttr.get(a);
                    if (mf == null) jHard++;
                    else jSoft++;
                }
            }

            Set<String> F_eff = new LinkedHashSet<>(filterInternal);
            F_eff.addAll(disclosed);

            int fHit = intersectCount(FQ, F_eff);
            int sHit = intersectCount(SQ, disclosed);

            scored.add(new TupleScore(tuple, jHard, jSoft, fHit, sHit));
        }

        scored.sort(
                Comparator.comparingInt(TupleScore::jScore).reversed()
                        .thenComparing(Comparator.comparingInt(TupleScore::sHit).reversed())
                        .thenComparing(Comparator.comparingInt(TupleScore::fHit).reversed())
                        .thenComparingInt(ts -> ts.tuple.size())
                        .thenComparing(ts -> tupleName(ts.tuple))
        );

        if (topK > 0 && scored.size() > topK) {
            scored.subList(topK, scored.size()).clear();
        }

        List<List<Policy>> out = new ArrayList<>(scored.size());
        for (TupleScore ts : scored) out.add(ts.tuple);
        return out;
    }

    private static final class TupleScore {
        final List<Policy> tuple;
        final int jHard;
        final int jSoft;
        final int fHit;
        final int sHit;

        TupleScore(List<Policy> tuple, int jHard, int jSoft, int fHit, int sHit) {
            this.tuple = tuple;
            this.jHard = jHard;
            this.jSoft = jSoft;
            this.fHit = fHit;
            this.sHit = sHit;
        }

        int jScore() {
            return 2 * jHard + jSoft;
        }

        int jHard() {
            return jHard;
        }

        int jSoft() {
            return jSoft;
        }

        int fHit() {
            return fHit;
        }

        int sHit() {
            return sHit;
        }
    }

    private Set<String> canonSet(Collection<String> in) {
        if (in == null) return Set.of();
        LinkedHashSet<String> out = new LinkedHashSet<>(in.size());
        for (String s : in) if (s != null) out.add(canon(s));
        return out;
    }

    private Set<String> canonList(List<String> in) { // alias of canonSet for Lists
        return canonSet(in);
    }

    private int intersectCount(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int count = 0;

        Set<String> small = (a.size() <= b.size()) ? a : b;
        Set<String> big = (small == a) ? b : a;
        for (String x : small) if (big.contains(x)) count++;
        return count;
    }

    private String canon(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private String tupleName(List<Policy> tuple) {

        return tuple.stream()
                .map(Policy::getPolicyName)
                .sorted()
                .collect(Collectors.joining("+"));
    }


}