package PolicyUtils;

import RoleManagement.Role;
import RoleManagement.RoleHierarchy;

import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;

public final class PolicyContradictionDetector {

    private final RoleHierarchy rh;
    private final Connection db;

    public PolicyContradictionDetector(RoleHierarchy rh, Connection db) {
        this.rh = rh;
        this.db = db;
    }

    public boolean maskingContradiction(Policy p1, Policy p2) {

        if (!haveSameRelations(p1, p2)) return false;
        if (!strictSeniorityEitherWay(p1, p2)) return false;
        if (!hasOverlap(p1, p2)) return false;
        return !sameMasksOnSharedAttributes(p1, p2);
    }

    public boolean maskingContradictionEitherWay(Policy a, Policy b) {
        return maskingContradiction(a, b) || maskingContradiction(b, a);
    }

    public boolean rowContainmentContradiction(Policy p1, Policy p2) {
        if (db == null) return false;
        if (!haveSameRelations(p1, p2)) return false;
        if (!strictSeniority(p1, p2)) return false;

        final String from = trimToEmpty(p1.getFromRelations());
        final String w1 = normalizeToTrue(p1.getWherePredicates());
        final String w2 = normalizeToTrue(p2.getWherePredicates());

        String sql = "SELECT 1 FROM " + from + " WHERE (" + w1 + ") AND NOT (" + w2 + ") LIMIT 1";

        try (PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setMaxRows(1);
            ps.setFetchSize(1);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            return false;
        }
    }

    public boolean rowContainmentContradictionEitherWay(Policy a, Policy b) {
        return rowContainmentContradiction(a, b) || rowContainmentContradiction(b, a);
    }

    public boolean attributeContainmentContradiction(Policy p1, Policy p2) {
        if (!haveSameRelations(p1, p2)) return false;
        if (!strictSeniority(p1, p2)) return false;
        if (!hasOverlap(p1, p2)) return false;

        Set<String> a1 = (p1.getCoveredAttributes() == null) ? Set.of() : p1.getCoveredAttributes();
        Set<String> a2 = (p2.getCoveredAttributes() == null) ? Set.of() : p2.getCoveredAttributes();

        return !a2.containsAll(a1);
    }

    public boolean attributeContainmentContradictionEitherWay(Policy a, Policy b) {
        return attributeContainmentContradiction(a, b) || attributeContainmentContradiction(b, a);
    }

    public static boolean haveSameRelations(Policy p1, Policy p2) {
        if (p1 == null || p2 == null) return false;
        List<String> r1 = p1.getRelations();
        List<String> r2 = p2.getRelations();
        if (r1 == null || r2 == null || r1.isEmpty() || r2.isEmpty()) return false;
        return toNormalizedSet(r1).equals(toNormalizedSet(r2));
    }

    public boolean userGroupsSubset(Policy p1, Policy p2) {
        Set<String> effU1 = effectiveAudience(p1);
        Set<String> effU2 = effectiveAudience(p2);
        return effU2.containsAll(effU1);
    }

    private Set<String> effectiveAudience(Policy p) {
        Set<String> out = new LinkedHashSet<>();
        List<String> groups = (p.getUserGroups() == null) ? List.of() : p.getUserGroups();
        for (String g : groups) {
            if (g == null) continue;
            String key = g.trim().toLowerCase(Locale.ROOT);
            if (key.isEmpty()) continue;
            Role r = rh.get(key);
            if (r != null) {
                out.addAll(rh.descendantNames(key).stream()
                        .filter(Objects::nonNull)
                        .map(s -> s.trim().toLowerCase(Locale.ROOT))
                        .filter(s -> !s.isEmpty())
                        .collect(Collectors.toCollection(LinkedHashSet::new)));
            } else {
                out.add(key);
            }

        }
        return out;
    }


    private boolean strictSeniority(Policy pJunior, Policy pSenior) {
        Set<String> uj = effectiveAudience(pJunior);
        Set<String> us = effectiveAudience(pSenior);

        for (String rjName : uj) {
            Role rj = rh.get(rjName);
            if (rj == null) continue;
            for (String rsName : us) {
                Role rs = rh.get(rsName);
                if (rs == null) continue;
                if (rj.isAncestorOf(rs)) return true;
            }
        }
        return false;
    }


    private boolean strictSeniorityEitherWay(Policy a, Policy b) {
        return strictSeniority(a, b) || strictSeniority(b, a);
    }

    public boolean hasOverlap(Policy p1, Policy p2) {
        if (db == null || p1 == null || p2 == null) return false;
        if (!haveSameRelations(p1, p2)) return false;

        final String from = trimToEmpty(p1.getFromRelations());
        final String w1 = trimToEmpty(p1.getWherePredicates());
        final String w2 = trimToEmpty(p2.getWherePredicates());

        StringBuilder sql = new StringBuilder("SELECT 1 FROM ").append(from);
        String where = buildWhere(w1, w2);
        if (!where.isEmpty()) sql.append(' ').append(where);
        sql.append(" LIMIT 1");

        try (PreparedStatement ps = db.prepareStatement(sql.toString())) {
            ps.setMaxRows(1);
            ps.setFetchSize(1);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            return false;
        }
    }

    public boolean sameMasksOnSharedAttributes(Policy p1, Policy p2) {
        if (p1 == null || p2 == null) return false;

        Map<String, MaskFunction> m1 = normalizeMaskKeys(p1.getMasks());
        Map<String, MaskFunction> m2 = normalizeMaskKeys(p2.getMasks());

        Set<String> shared = new LinkedHashSet<>(m1.keySet());
        shared.retainAll(m2.keySet());

        for (String attr : shared) {
            MaskFunction f1 = m1.get(attr);
            MaskFunction f2 = m2.get(attr);
            if (!maskSqlEqual(attr, f1, f2)) return false;
        }
        return true;
    }

    private static Map<String, MaskFunction> normalizeMaskKeys(Map<String, MaskFunction> masks) {
        Map<String, MaskFunction> out = new LinkedHashMap<>();
        if (masks == null) return out;
        for (Map.Entry<String, MaskFunction> e : masks.entrySet()) {
            String k = e.getKey();
            if (k == null) continue;
            String key = k.trim().toLowerCase(Locale.ROOT);
            if (!key.isEmpty()) out.put(key, e.getValue());
        }
        return out;
    }

    private static boolean maskSqlEqual(String attrLower, MaskFunction a, MaskFunction b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        String s1 = safeSql(a, attrLower);
        String s2 = safeSql(b, attrLower);
        return s1.equalsIgnoreCase(s2);
    }

    private static String safeSql(MaskFunction f, String attribute) {
        String s = f.toSqlNoAlias(attribute);
        return (s == null) ? "" : s.trim();
    }

    private static String trimToEmpty(String s) {
        return (s == null) ? "" : s.trim();
    }

    private static String buildWhere(String w1, String w2) {
        List<String> parts = new ArrayList<>(2);
        if (!w1.isEmpty()) parts.add("(" + w1 + ")");
        if (!w2.isEmpty()) parts.add("(" + w2 + ")");
        if (parts.isEmpty()) return "";
        return "WHERE " + String.join(" AND ", parts);
    }

    private static String normalizeToTrue(String s) {
        String t = (s == null) ? "" : s.trim();
        return t.isEmpty() ? "TRUE" : t;
    }

    private static Set<String> toSet(List<String> rels) {
        if (rels == null) return Collections.emptySet();
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String r : rels) {
            if (r != null) {
                String t = r.trim().toLowerCase(Locale.ROOT);
                if (!t.isEmpty()) out.add(t);
            }
        }
        return out;
    }

    private static Set<String> toNormalizedSet(List<String> rels) {
        return rels.stream()
                .filter(Objects::nonNull)
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static boolean sameRelations(Policy p1, Policy p2) {
        Set<String> s1 = toSet(p1.getRelations());
        Set<String> s2 = toSet(p2.getRelations());
        return !s1.isEmpty() && s1.equals(s2);
    }
}