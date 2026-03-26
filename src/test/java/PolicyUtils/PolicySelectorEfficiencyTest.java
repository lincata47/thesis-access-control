package PolicyUtils;

import RoleManagement.Role;
import RoleManagement.RoleHierarchy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.stream.Collectors;

public class PolicySelectorEfficiencyTest {

    private RoleHierarchy rh;
    private List<Policy> basePolicies;

    @BeforeEach
    void setUp() {

        Role employee = new Role("employee");
        rh = new RoleHierarchy(employee);
        rh.addRole(new Role("analyst"), "employee");
        rh.addRole(new Role("senior_analyst"), "analyst");
        rh.addRole(new Role("doctor"), "employee");


        basePolicies = buildBasePolicies();
    }

    private List<Policy> buildBasePolicies() {
        List<Policy> out = new ArrayList<>();


        List<String> analyst = List.of("analyst");
        List<String> seniorAnalyst = List.of("senior_analyst");
        List<String> doctor = List.of("doctor");

        Map<String, MaskFunction> p1Masks = new LinkedHashMap<>();
        p1Masks.put("p_age", new MaskFunction("bucketize", List.of("5")));
        p1Masks.put("p_gender", null);
        p1Masks.put("p_zipcode", new MaskFunction("blur_zip", List.of("3")));
        p1Masks.put("p_expenses", new MaskFunction("add_noise", List.of()));

        out.add(new Policy(
                "P1",
                List.of("Patients"),
                Collections.emptyList(),
                p1Masks,
                analyst,
                false
        ));


        Map<String, MaskFunction> p2Masks = new LinkedHashMap<>();
        p2Masks.put("p_zipcode", new MaskFunction("blur_zip", List.of("3")));
        p2Masks.put("p_address", null);
        p2Masks.put("p_expenses", new MaskFunction("add_noise", List.of()));

        out.add(new Policy(
                "P2",
                List.of("Patients"),
                Collections.emptyList(),
                p2Masks,
                analyst,
                false
        ));


        Map<String, MaskFunction> p3Masks = new LinkedHashMap<>();
        p3Masks.put("d_disease", new MaskFunction("generalize_icd10gm", List.of()));

        out.add(new Policy(
                "P3",
                List.of("Diagnosis"),
                Collections.emptyList(),
                p3Masks,
                analyst,
                false
        ));


        Map<String, MaskFunction> p4Masks = new LinkedHashMap<>();
        p4Masks.put("d_weight", new MaskFunction("round_to", List.of("5")));
        p4Masks.put("d_height", new MaskFunction("round_to", List.of("5")));
        p4Masks.put("d_disease", new MaskFunction("generalize_icd10gm", List.of()));

        out.add(new Policy(
                "P4",
                List.of("Diagnosis"),
                Collections.emptyList(),
                p4Masks,
                seniorAnalyst,
                false
        ));


        List<String> joinPatientsDiagnosis = List.of("p_id = d_patients_id");

        List<String> joinPatientsDiagnosisDoctors = List.of(
                "p_id = d_patients_id",
                "d_dr_id = dr_id"
        );

        Map<String, MaskFunction> p5Masks = new LinkedHashMap<>();
        p5Masks.put("p_age", new MaskFunction("add_noise", List.of()));
        p5Masks.put("p_gender", null);
        p5Masks.put("p_zipcode", new MaskFunction("blur_zip", List.of("3")));
        p5Masks.put("d_disease", null);

        out.add(new Policy(
                "P5",
                List.of("Patients", "Diagnosis"),
                joinPatientsDiagnosis,
                p5Masks,
                analyst,
                false
        ));

        Map<String, MaskFunction> p6Masks = new LinkedHashMap<>();
        p6Masks.put("d_disease", new MaskFunction("generalize_icd10gm", List.of()));
        p6Masks.put("p_expenses", new MaskFunction("add_noise", List.of()));

        out.add(new Policy(
                "P6",
                List.of("Patients", "Diagnosis"),
                joinPatientsDiagnosis,
                p6Masks,
                analyst,
                false
        ));


        Map<String, MaskFunction> p7Masks = new LinkedHashMap<>();
        p7Masks.put("dr_department", null);
        p7Masks.put("dr_start_date", new MaskFunction("truncate_to_year", List.of()));

        out.add(new Policy(
                "P7",
                List.of("Doctors"),
                Collections.emptyList(),
                p7Masks,
                analyst,
                false
        ));


        Map<String, MaskFunction> p10Masks = new LinkedHashMap<>();
        p10Masks.put("p_first_name", null);
        p10Masks.put("p_last_name", null);
        p10Masks.put("p_age", null);
        p10Masks.put("p_gender", null);
        p10Masks.put("p_address", null);
        p10Masks.put("d_disease", null);
        p10Masks.put("dr_last_name", null);
        p10Masks.put("dr_department", null);

        out.add(new Policy(
                "P10",
                List.of("Patients", "Diagnosis", "Doctors"),
                joinPatientsDiagnosisDoctors,
                p10Masks,
                doctor,
                false
        ));

        return out;
    }


    @Test
    void runtimeScalesWithNumberOfPolicies() {
        String query =
                "SELECT p_age, p_zipcode, d_disease, dr_department " +
                        "FROM Patients, Diagnosis, Doctors " +
                        "WHERE p_id = d_patients_id AND d_dr_id = dr_id";

        Set<String> allowedRoles = rh.pathToRoot("senior_analyst").stream()
                .map(Role::getName)
                .collect(Collectors.toSet());

        int[] sizes = {10, 20, 40, 80, 160, 320, 640};

        System.out.println("size,totalMillis");
        for (int size : sizes) {
            List<Policy> policies = PolicyGenerator.generatePolicies(size);

            runOnce(policies, query, allowedRoles);

            int runs = 15;
            long totalNanos = 0;
            for (int i = 0; i < runs; i++) {
                long start = System.nanoTime();
                runOnce(policies, query, allowedRoles);
                long end = System.nanoTime();
                totalNanos += (end - start);
            }
            long avgMillis = totalNanos / runs / 1_000_000;
            System.out.println(size + "," + avgMillis);
        }
    }


    private void runOnce(List<Policy> policies, String query, Set<String> allowedRoles) {
        PolicySelector selector = new PolicySelector(policies, query, allowedRoles);
        System.out.println("Pq size: " + selector.getPq().size());
        selector.getRelevantPolicies(5);
    }


    @Test
    void runtimeVsTableNumbers() {

        final int policyCount = 320;
        List<Policy> allPolicies = PolicyGenerator.generatePolicies(policyCount);

        Set<String> allowedRoles = rh.pathToRoot("senior_analyst").stream()
                .map(Role::getName)
                .collect(Collectors.toSet());


        String q1 = "SELECT p_age, p_zipcode " +
                "FROM Patients " +
                "WHERE p_age >= 30 AND p_age <= 40";

        String q2 =
                "SELECT p_age, p_zipcode, d_disease " +
                        "FROM Patients, Diagnosis " +
                        "WHERE p_id = d_patients_id " +
                        "AND p_zipcode >= 10000 AND p_zipcode <= 10999";

        String q3 =
                "SELECT p_age, p_zipcode, d_disease, dr_department " +
                        "FROM Patients, Diagnosis, Doctors " +
                        "WHERE p_id = d_patients_id " +
                        "AND d_dr_id = dr_id";

        String q4 =
                "SELECT p_age, d_disease, dr_department, ap_reason " +
                        "FROM Patients, Diagnosis, Doctors, Appointments " +
                        "WHERE p_id = d_patients_id " +
                        "AND d_dr_id = dr_id " +
                        "AND p_id = ap_p_id " +
                        "AND dr_id = ap_dr_id";

        String[] labels = {"Q1", "Q2", "Q3", "Q4"};
        String[] queries = {q1, q2, q3, q4};

        System.out.println("noOfTables,avgMillis");

        for (int idx = 0; idx < queries.length; idx++) {
            String label = labels[idx];
            String query = queries[idx];

            PolicySelector selector = new PolicySelector(allPolicies, query, allowedRoles);

            runOnce(allPolicies, query, allowedRoles);

            int runs = 15;
            long totalNanos = 0L;
            int pqSize = 0;

            for (int i = 0; i < runs; i++) {

                long start = System.nanoTime();
                runOnce(allPolicies, query, allowedRoles);
                long end = System.nanoTime();

                totalNanos += (end - start);
            }

            long avgMillis = totalNanos / runs / 1_000_000L;
            System.out.println((idx + 1) + "," + avgMillis);
        }
    }


    @Test
    void runtimeVsPQSize_enumerationOnly() {

        final int policyCount = 320;
        List<Policy> allPolicies = PolicyGenerator.generatePolicies(policyCount);

        Set<String> allowedRoles = rh.pathToRoot("senior_analyst").stream()
                .map(Role::getName)
                .collect(Collectors.toSet());

        String q1 =
                "SELECT p_age, p_zipcode " +
                        "FROM Patients " +
                        "WHERE p_age >= 30 AND p_age <= 40";


        String q2 =
                "SELECT p_age, p_zipcode, d_disease " +
                        "FROM Patients, Diagnosis " +
                        "WHERE p_id = d_patients_id " +
                        "AND p_zipcode >= 10000 AND p_zipcode <= 10999";

        String q3 =
                "SELECT p_age, p_zipcode, d_disease, dr_department " +
                        "FROM Patients, Diagnosis, Doctors " +
                        "WHERE p_id = d_patients_id " +
                        "AND d_dr_id = dr_id";

        String q4 =
                "SELECT p_age, d_disease, dr_department, ap_reason " +
                        "FROM Patients, Diagnosis, Doctors, Appointments " +
                        "WHERE p_id = d_patients_id " +
                        "AND d_dr_id = dr_id " +
                        "AND p_id = ap_p_id " +
                        "AND dr_id = ap_dr_id";

        String[] labels = {"Q1", "Q2", "Q3", "Q4"};
        String[] queries = {q1, q2, q3, q4};

        System.out.println("label,|P_global|,|P(Q)|,avgMillis_getPq");

        for (int idx = 0; idx < queries.length; idx++) {
            String label = labels[idx];
            String query = queries[idx];

            PolicySelector selector = new PolicySelector(allPolicies, query, allowedRoles);

            selector.getPq();

            int runs = 15;
            long totalNanos = 0L;
            int pqSize = 0;

            for (int i = 0; i < runs; i++) {
                long start = System.nanoTime();
                List<List<Policy>> tuples = selector.getPq();
                long end = System.nanoTime();

                totalNanos += (end - start);
                pqSize = tuples.size();
            }

            long avgMillis = totalNanos / runs / 1_000_000L;
            System.out.println(label + "," + policyCount + "," + pqSize + "," + avgMillis);
        }
    }

    @Test
    void runtimeVsPQSizeFullPipeline() {
        final int policyCount = 320;
        List<Policy> allPolicies = PolicyGenerator.generatePolicies(policyCount);

        Set<String> allowedRoles = rh.pathToRoot("senior_analyst").stream()
                .map(Role::getName)
                .collect(Collectors.toSet());


        String q1 =
                "SELECT p_age, p_zipcode " +
                        "FROM Patients " +
                        "WHERE p_age >= 30 AND p_age <= 40";

        String q2 =
                "SELECT p_age, p_zipcode, d_disease " +
                        "FROM Patients, Diagnosis " +
                        "WHERE p_id = d_patients_id " +
                        "AND p_zipcode >= 10000 AND p_zipcode <= 10999";

        String q3 =
                "SELECT p_age, p_zipcode, d_disease, dr_department " +
                        "FROM Patients, Diagnosis, Doctors " +
                        "WHERE p_id = d_patients_id " +
                        "AND d_dr_id = dr_id";

        String q4 =
                "SELECT p_age, d_disease, dr_department, ap_reason " +
                        "FROM Patients, Diagnosis, Doctors, Appointments " +
                        "WHERE p_id = d_patients_id " +
                        "AND d_dr_id = dr_id " +
                        "AND p_id = ap_p_id " +
                        "AND dr_id = ap_dr_id";

        String[] labels = {"Q1", "Q2", "Q3", "Q4"};
        String[] queries = {q1, q2, q3, q4};

        System.out.println("label,|P_global|,|P(Q)|,avgMillis_full");

        for (int idx = 0; idx < queries.length; idx++) {
            String label = labels[idx];
            String query = queries[idx];

            PolicySelector selector = new PolicySelector(allPolicies, query, allowedRoles);
            int pqSize = selector.getPq().size();

            runOnce(allPolicies, query, allowedRoles);

            int runs = 15;
            long totalNanos = 0L;
            for (int i = 0; i < runs; i++) {
                long start = System.nanoTime();
                runOnce(allPolicies, query, allowedRoles);
                long end = System.nanoTime();
                totalNanos += (end - start);
            }

            long avgMillis = totalNanos / runs / 1_000_000L;
            System.out.println(label + "," + policyCount + "," + pqSize + "," + avgMillis);
        }
    }


}
