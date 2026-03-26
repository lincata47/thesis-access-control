package PolicyUtils;

import java.util.*;
import java.util.stream.Collectors;

public class PolicyGenerator {

    public static List<Policy> generatePolicies(int numberOfPolicies) {

        if (numberOfPolicies <= 0) return List.of();

        List<Policy> out = new ArrayList<>();

        List<String> analyst = List.of("analyst");
        List<String> seniorAnalyst = List.of("senior_analyst");
        List<List<String>> groupVariants = List.of(analyst, seniorAnalyst);

        List<List<String>> relationVariants = List.of(
                List.of("Patients"),
                List.of("Diagnosis"),
                List.of("Doctors"),
                List.of("Appointments"),
                List.of("Patients", "Diagnosis"),
                List.of("Patients", "Doctors"),
                List.of("Patients", "Appointments"),
                List.of("Diagnosis", "Doctors"),
                List.of("Diagnosis", "Appointments"),
                List.of("Doctors", "Appointments"),
                List.of("Patients", "Diagnosis", "Doctors"),
                List.of("Patients", "Diagnosis", "Appointments"),
                List.of("Patients", "Doctors", "Appointments"),
                List.of("Diagnosis", "Doctors", "Appointments"),
                List.of("Patients", "Diagnosis", "Doctors", "Appointments")
        );

        Map<String, List<String>> attrsByTable = new LinkedHashMap<>();
        attrsByTable.put("Patients", Arrays.asList(
                "p_id", "p_first_name", "p_last_name", "p_gender", "p_age",
                "p_phone_number", "p_address", "p_zipcode", "p_expenses"
        ));
        attrsByTable.put("Diagnosis", Arrays.asList(
                "d_id", "d_patients_id", "d_dr_id", "d_weight", "d_height", "d_disease"
        ));
        attrsByTable.put("Doctors", Arrays.asList(
                "dr_id", "dr_first_name", "dr_last_name", "dr_department", "dr_start_date"
        ));
        attrsByTable.put("Appointments", Arrays.asList(
                "ap_id", "ap_p_id", "ap_dr_id", "ap_date", "ap_reason"
        ));

        int id = 1;

        outer:
        while (out.size() < numberOfPolicies) {
            for (List<String> rels : relationVariants) {
                for (List<String> groups : groupVariants) {
                    if (out.size() >= numberOfPolicies) break outer;

                    int variant = id;

                    Map<String, MaskFunction> masks = new LinkedHashMap<>();

                    for (String rel : rels) {
                        List<String> cols = attrsByTable.get(rel);
                        if (cols == null) continue;

                        for (int i = 0; i < cols.size(); i++) {
                            String col = cols.get(i);


                            boolean disclose = ((i + variant) % 2 == 0);
                            if (!disclose) continue;

                            boolean masked = ((i + variant) % 3 == 0);
                            if (masked) {
                                masks.put(col, pickMaskForColumn(col));
                            } else {
                                masks.put(col, null);
                            }
                        }
                    }

                    List<String> allPredicates = buildJoinsForRelations(rels);

                    String policyName = "P_gen_" + id++;
                    out.add(new Policy(
                            policyName,
                            rels,
                            allPredicates,
                            masks,
                            groups,
                            false
                    ));
                }
            }
        }

        return out;
    }

    private static MaskFunction pickMaskForColumn(String column) {
        String col = column.toLowerCase(Locale.ROOT);

        if (col.contains("zipcode")) {
            return new MaskFunction("blur_zip", List.of("3"));
        }
        if (col.contains("age") || col.contains("weight") || col.contains("height")) {
            return new MaskFunction("round_to", List.of("5"));
        }
        if (col.contains("expenses")) {
            return new MaskFunction("add_noise", List.of());
        }
        if (col.contains("disease")) {
            return new MaskFunction("generalize_icd10gm", List.of());
        }
        if (col.endsWith("_date")) {
            return new MaskFunction("truncate_to_year", List.of());
        }

        return new MaskFunction("someMaskingFunction", List.of("5"));
    }

    private static List<String> buildJoinsForRelations(List<String> rels) {
        List<String> preds = new ArrayList<>();
        Set<String> set = rels.stream()
                .map(r -> r.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());


        if (set.contains("patients") && set.contains("diagnosis")) {
            preds.add("p_id = d_patients_id");
        }

        if (set.contains("diagnosis") && set.contains("doctors")) {
            preds.add("d_dr_id = dr_id");
        }

        if (set.contains("patients") && set.contains("appointments")) {
            preds.add("p_id = ap_p_id");
        }

        if (set.contains("doctors") && set.contains("appointments")) {
            preds.add("dr_id = ap_dr_id");
        }

        return preds;
    }

}
