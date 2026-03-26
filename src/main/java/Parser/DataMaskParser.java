package Parser;

import PolicyUtils.MaskFunction;
import PolicyUtils.Policy;
import QueryUtils.QueryValidator;

import java.sql.*;
import java.util.*;

public class DataMaskParser {

    private String dataMask;

    public static void main(String[] args) {
        DataMaskParser d = new DataMaskParser("disclose age,sex,zipcode,disease from patients,diagnoses with mask on age using bucketize(5) with mask on zipcode using blur_zip() where patients.p_id = diagnoses.p_id and age > 3 and $user.id=‘1’ and $user.role=‘analyst’");
        DataMaskParser d1 = new DataMaskParser("disclose age,sex,zipcode,disease from patients,diagnoses with mask on age using bucketize(5) with mask on zipcode using blur_zip() where patients.p_id=diagnoses.p_id");
        System.out.println(d.getRelations());
        System.out.println(d.getPredicates());
        System.out.println(d.getDisclosedAttributes());
        printMaskNames(d.getMasks());
        System.out.println();
        System.out.println(d.getNormalPredicates(d.getPredicates()));
        System.out.println(d.getParameterPredicates(d.getPredicates()));
        System.out.println(d.getUserGroups(d.getPredicates()));
        System.out.println(d.isMaterialised());
        Policy p = d.getFormalPolicy();
        System.out.println();
        System.out.println(p);
        System.out.println("----------");
        System.out.println(p.createView("P3"));
        System.out.println("FROM relation: " + d.getFormalPolicy().getFromRelations());

        String url = "jdbc:postgresql://localhost:5433/hospital";
        String user = "postgres";
        String password = "quatsch";


        try (Connection conn = DriverManager.getConnection(url, user, password)) {

            boolean exists = QueryValidator.viewExists(conn, "public", "doctors_id");

            if (exists) {
                System.out.println("The view 'doctors_id' already exists.");
            } else {
                System.out.println("The view 'doctors_id' does NOT exist.");
            }

            exists = QueryValidator.viewExists(conn, "public", "P3");
            String viewQuery = p.createView("P3");
            if (!exists) {
                try (Statement s = conn.createStatement()) {
                    s.execute(viewQuery);
                } catch (SQLException s) {
                    //TODO: Make it look nicer if enough time
                    System.out.println("Submission failed");
                    s.printStackTrace();
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }

    }

    public DataMaskParser(String dataMask) {
        this.dataMask = dataMask;
    }

    public Policy getFormalPolicy() {

        List<String> relations = getRelations();
        List<String> allPredicates = getPredicates();
        List<String> nPredicates = getNormalPredicates(allPredicates);
        List<String> pPredicates = getParameterPredicates(allPredicates);
        Map<String, MaskFunction> masks = getMasks();
        List<String> userGroups = getUserGroups(allPredicates);
        boolean materialised = isMaterialised();
        return new Policy(relations, allPredicates, nPredicates, pPredicates, masks, userGroups, materialised);
    }

    private List<String> getRelations() throws IllegalArgumentException {
        String loweredDataMask = dataMask.toLowerCase();
        int fromIndex = loweredDataMask.indexOf(" from ");
        if (fromIndex < 0) {
            throw new IllegalArgumentException("Invalid data mask: missing FROM clause");
        }
        int start = fromIndex + " from ".length();
        int withIndex = loweredDataMask.indexOf(" with ", start);
        int whereIndex = loweredDataMask.indexOf(" where ", start);
        int setIndex = loweredDataMask.indexOf(" set ", start);
        int end = dataMask.length();
        if (withIndex >= start && withIndex < end) end = withIndex;
        if (whereIndex >= start && whereIndex < end) end = whereIndex;
        if (setIndex >= start && setIndex < end) end = setIndex;
        String tablesPart = dataMask.substring(start, end).trim();

        String[] tables = tablesPart.split(",");
        List<String> result = new ArrayList<>();
        for (String t : tables) {
            String tableName = t.trim();
            if (!tableName.isEmpty()) {
                result.add(tableName);
            }
        }
        return result;
    }

    public List<String> getPredicates() {
        String lowerCaseDataMask = dataMask.toLowerCase();
        int whereIndex = lowerCaseDataMask.indexOf(" where ");
        if (whereIndex < 0) {
            return List.of();
        }

        int start = whereIndex + " where ".length();
        int setIndex = lowerCaseDataMask.indexOf(" set ", start);

        int end = dataMask.length();
        if (setIndex >= start && setIndex < end) end = setIndex;

        String wherePart = dataMask.substring(start, end).trim();
        String wherePartLowered = wherePart.toLowerCase();

        List<String> predicates = new ArrayList<>();
        int pos = 0;
        final String AND_TOKEN = " and ";

        while (pos < wherePartLowered.length()) {
            int andIndex = wherePartLowered.indexOf(AND_TOKEN, pos);

            if (andIndex >= 0) {

                String clause = wherePart.substring(pos, andIndex).trim();
                if (!clause.isEmpty()) {
                    predicates.add(clause);
                }
                pos = andIndex + AND_TOKEN.length();

            } else {

                String clause = wherePart.substring(pos).trim();
                if (!clause.isEmpty()) {

                    predicates.add(clause);
                }

                break;
            }
        }

        return predicates;
    }

    public List<String> getDisclosedAttributes() throws IllegalArgumentException {
        String loweredDataMask = dataMask.toLowerCase();
        int discloseIndex = loweredDataMask.indexOf("disclose ");
        if (discloseIndex < 0) {
            throw new IllegalArgumentException("Invalid data mask: missing DISCLOSE clause");
        }
        int start = discloseIndex + "disclose ".length();
        int fromIndex = loweredDataMask.indexOf(" from ", start);
        if (fromIndex < start) {
            throw new IllegalArgumentException("Invalid data mask: missing FROM clause after DISCLOSE");
        }
        String part = dataMask.substring(start, fromIndex).trim();
        String[] attrs = part.split(",");
        List<String> result = new ArrayList<>();
        for (String a : attrs) {
            String attributeName = a.trim();
            if (!attributeName.isEmpty()) {
                result.add(attributeName);
            }
        }
        return result;
    }

    public Map<String, MaskFunction> getMasks() {
        Map<String, MaskFunction> masks = new LinkedHashMap<>();
        for (String attr : getDisclosedAttributes()) {
            masks.put(attr, null);
        }
        String loweredDataMask = dataMask.toLowerCase();
        int searchPos = 0;

        while (true) {
            int idxMask = loweredDataMask.indexOf(" with mask on ", searchPos);
            if (idxMask < 0) break;
            int start = idxMask + " with mask on ".length();

            int idxNextMask = loweredDataMask.indexOf(" with mask on ", start);
            int idxWhere = loweredDataMask.indexOf(" where ", start);
            int idxSet = loweredDataMask.indexOf(" set ", start);
            int end = dataMask.length();
            if (idxNextMask >= start && idxNextMask < end) end = idxNextMask;
            if (idxWhere >= start && idxWhere < end) end = idxWhere;
            if (idxSet >= start && idxSet < end) end = idxSet;

            String spec = dataMask.substring(start, end).trim();
            String specLower = spec.toLowerCase();
            int idxUsing = specLower.indexOf(" using ");
            if (idxUsing >= 0) {
                String attr = spec.substring(0, idxUsing).trim();
                String fnAndParams = spec.substring(idxUsing + " using ".length()).trim();
                int pStart = fnAndParams.indexOf('(');
                int pEnd = fnAndParams.lastIndexOf(')');
                if (pStart >= 0 && pEnd > pStart) {
                    String fnName = fnAndParams.substring(0, pStart).trim();
                    String paramsString = fnAndParams.substring(pStart + 1, pEnd).trim();
                    List<String> paramsList = new ArrayList<>();
                    if (!paramsString.isEmpty()) {
                        for (String p : paramsString.split(",")) {
                            paramsList.add(p.trim());
                        }
                    }
                    masks.put(attr, new MaskFunction(fnName, paramsList));
                }
            }

            searchPos = end;
        }
        return masks;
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

    public List<String> getUserGroups(List<String> allPredicates) {
        List<String> paramPredicates = getParameterPredicates(allPredicates);
        List<String> userGroups = new ArrayList<>();

        for (String p : paramPredicates) {
            if (p == null) continue;
            String temp = p.trim();

            int equalIndex = temp.indexOf('=');
            if (equalIndex >= 0 && equalIndex < temp.length() - 1) {
                String value = temp.substring(equalIndex + 1).trim();

                if ((value.startsWith("'") && value.endsWith("'")) ||
                        (value.startsWith("\"") && value.endsWith("\""))) {
                    value = value.substring(1, value.length() - 1);
                }

                userGroups.add(value);
            }
        }

        return userGroups;
    }

    public boolean isMaterialised() {
        String lower = dataMask.toLowerCase();
        int index = lower.indexOf(" set to ");

        if (index < 0) return false;

        int start = index + " set to ".length();
        String flag = dataMask.substring(start).trim();
        return flag.equalsIgnoreCase("static");
    }

    // Helper functions for debugging

    public static void printMaskNames(Map<String, MaskFunction> masks) {
        for (Map.Entry<String, MaskFunction> entry : masks.entrySet()) {
            MaskFunction mf = entry.getValue();
            if (mf != null) {
                System.out.print(entry.getKey() + " -> " + mf.getName() + ", ");
            } else {
                System.out.print(entry.getKey() + " -> null ,");
            }
        }
    }

}


