package PolicyUtils;

import RoleManagement.Role;
import RoleManagement.RoleHierarchy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

public class PolicySelectorEffectivenessTest {

    private RoleHierarchy rh;

    @BeforeEach
    void setUp() {

        Role employee = new Role("Employee");
        rh = new RoleHierarchy(employee);

        rh.addRole(new Role("Analyst"), "employee");
        rh.addRole(new Role("Senior_Analyst"), "analyst");
        rh.addRole(new Role("Doctor"), "employee");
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

    private Set<String> allowedRolesFor(String roleName) {
        return rh.pathToRoot(roleName).stream()
                .map(Role::getName)
                .collect(Collectors.toSet());
    }

    @Test
    void analystSeesOnlyAnalystPolicies() {
        List<Policy> all = buildBasePolicies();
        String query = "SELECT * FROM Patients, Diagnosis, Doctors"; // covers all R(P)

        Set<String> allowed = allowedRolesFor("Analyst"); // {analyst, employee}
        PolicySelector selector = new PolicySelector(all, query, allowed);


        Set<String> names = selector.getPolicies()
                .stream()
                .map(Policy::getPolicyName)
                .collect(Collectors.toSet());


        Set<String> expected = Set.of("P1", "P2", "P3", "P5", "P6", "P7");
        System.out.println(names);
        assertEquals(expected, names, "Analyst should only see analyst policies P1, P2, P3, P5, P6, P7");
    }

    @Test
    void seniorAnalystSeesAnalystAndSeniorAnalystPolicies() {
        List<Policy> all = buildBasePolicies();
        String query = "SELECT * FROM Patients, Diagnosis, Doctors";

        Set<String> allowed = allowedRolesFor("Senior_Analyst");

        PolicySelector selector = new PolicySelector(all, query, allowed);

        Set<String> names = selector.getPolicies()
                .stream()
                .map(Policy::getPolicyName)
                .collect(Collectors.toSet());

        Set<String> expected = Set.of("P1", "P2", "P3", "P4", "P5", "P6", "P7");

        assertEquals(expected, names,
                "Senior_Analyst should see analyst and senior_analyst policies (P1–P7 but not P10)");
    }

    @Test
    void doctorSeesOnlyDoctorPolicies() {
        List<Policy> all = buildBasePolicies();
        String query = "SELECT * FROM Patients, Diagnosis, Doctors";

        Set<String> allowed = allowedRolesFor("Doctor");
        PolicySelector selector = new PolicySelector(all, query, allowed);

        Set<String> names = selector.getPolicies()
                .stream()
                .map(Policy::getPolicyName)
                .collect(Collectors.toSet());


        Set<String> expected = Set.of("P10");

        assertEquals(expected, names, "Doctor should only see P10 in this policy set");
    }


    @Test
    void analystPatientsDiagnosisQueryHasExpectedExactCovers() {
        List<Policy> all = buildBasePolicies();


        String query = "SELECT * FROM Patients, Diagnosis";


        Set<String> allowed = allowedRolesFor("Analyst");

        PolicySelector selector = new PolicySelector(all, query, allowed);


        Set<String> survivingNames = selector.getPolicies().stream()
                .map(Policy::getPolicyName)
                .collect(Collectors.toSet());
        assertEquals(
                Set.of("P1", "P2", "P3", "P5", "P6"),
                survivingNames,
                "After RBAC + FROM filter, Analyst should have P1, P2, P3, P5, P6 for (Patients, Diagnosis) queries"
        );


        List<List<Policy>> pq = selector.getPq();
        assertFalse(pq.isEmpty(), "P(Q) should not be empty for Patients+Diagnosis");


        Set<Set<String>> tupleNameSets = pq.stream()
                .map(tuple -> tuple.stream()
                        .map(Policy::getPolicyName)
                        .collect(Collectors.toCollection(LinkedHashSet::new)))
                .collect(Collectors.toSet());


        Set<String> singleP5 = Set.of("P5");
        Set<String> singleP6 = Set.of("P6");
        Set<String> comboP1P3 = Set.of("P1", "P3");
        Set<String> comboP2P3 = Set.of("P2", "P3");

        assertTrue(tupleNameSets.contains(singleP5),
                "P(Q) should contain the single-policy cover {P5} for Patients+Diagnosis");
        assertTrue(tupleNameSets.contains(singleP6),
                "P(Q) should contain the single-policy cover {P6} for Patients+Diagnosis");
        assertTrue(tupleNameSets.contains(comboP1P3),
                "P(Q) should contain the combined cover {P1, P3} (Patients + Diagnosis)");
        assertTrue(tupleNameSets.contains(comboP2P3),
                "P(Q) should contain the combined cover {P2, P3} (Patients + Diagnosis)");


        assertTrue(
                tupleNameSets.stream().noneMatch(names -> names.contains("P7") || names.contains("P10")),
                "No exact-cover tuple for Patients+Diagnosis should contain P7 or P10"
        );
    }

    @Test
    void analystThreeTableQueryRanksBestTupleFirst() {
        List<Policy> all = buildBasePolicies();

        String query =
                "SELECT p_age, p_gender, p_zipcode, d_disease, dr_department FROM Patients, Diagnosis, Doctors WHERE p_id = d_patients_id AND d_dr_id = dr_id AND p_zipcode = '10999' AND d_disease = 'M03.1'";


        Set<String> allowed = allowedRolesFor("Analyst");

        PolicySelector selector = new PolicySelector(all, query, allowed);


        Set<String> survivingNames = selector.getPolicies().stream()
                .map(Policy::getPolicyName)
                .collect(Collectors.toSet());


        assertEquals(
                Set.of("P1", "P2", "P3", "P5", "P6", "P7"),
                survivingNames,
                "Unexpected policy set after RBAC + FROM filter for 3-table query"
        );


        List<List<Policy>> top = selector.getRelevantPolicies(3);
        assertFalse(top.isEmpty(), "Relevant policy tuples should not be empty");


        Function<List<Policy>, Set<String>> namesOfTuple =
                tuple -> tuple.stream()
                        .map(Policy::getPolicyName)
                        .collect(Collectors.toCollection(LinkedHashSet::new));

        System.out.println(top);
        List<Policy> best = top.get(0);
        Set<String> bestNames = namesOfTuple.apply(best);
        assertEquals(
                Set.of("P5", "P7"),
                bestNames,
                "Best-ranked tuple should be {P5, P7} for this 3-table query"
        );


        if (top.size() >= 2) {
            List<Policy> second = top.get(1);
            Set<String> secondNames = namesOfTuple.apply(second);
            assertEquals(
                    Set.of("P6", "P7"),
                    secondNames,
                    "Second-ranked tuple should be {P6, P7}"
            );
        }
    }


    @Test
    void analystQueryOverPatientsAndAppointmentsYieldsNoExactCovers() {
        List<Policy> all = buildBasePolicies();

        String query =
                "SELECT p_age, ap_date " +
                        "FROM Patients , Appointments " +
                        "WHERE p_id = ap_p_id " +
                        "  AND p_zipcode = '10999' " +
                        "GROUP BY p_age, ap_date";


        Set<String> allowed = allowedRolesFor("Analyst");

        PolicySelector selector = new PolicySelector(all, query, allowed);


        Set<String> survivingNames = selector.getPolicies().stream()
                .map(Policy::getPolicyName)
                .collect(Collectors.toSet());

        assertEquals(
                Set.of("P1", "P2"),
                survivingNames,
                "Only Patients policies should survive RBAC + FROM for Patients+Appointments query"
        );


        List<List<Policy>> pq = selector.getPq();
        assertTrue(pq.isEmpty(), "P(Q) must be empty when a query table has no covering policies");


        List<List<Policy>> ranked = selector.getRelevantPolicies(5);
        assertTrue(ranked.isEmpty(), "No relevant policy tuples should be returned without full table coverage");
    }


    @Test
    void seniorAnalystGetsStrongerDiagnosisPolicyThanAnalyst() {
        List<Policy> all = buildBasePolicies();

        String query = "SELECT d_weight, d_height, d_disease FROM Diagnosis";


        Set<String> analystRoles = allowedRolesFor("Analyst");
        PolicySelector analystSelector = new PolicySelector(all, query, analystRoles);

        List<List<Policy>> analystRanked = analystSelector.getRelevantPolicies(1);
        assertEquals(1, analystRanked.size(), "Analyst should have exactly one best tuple");
        List<Policy> analystBest = analystRanked.get(0);
        assertEquals(1, analystBest.size(), "Best tuple for Analyst should be a single policy");
        assertEquals("P3", analystBest.get(0).getPolicyName(),
                "Analyst must only see the diagnosis policy P3");


        Set<String> seniorRoles = allowedRolesFor("Senior_Analyst");
        PolicySelector seniorSelector = new PolicySelector(all, query, seniorRoles);

        List<List<Policy>> seniorRanked = seniorSelector.getRelevantPolicies(1);
        assertEquals(1, seniorRanked.size(), "Senior_Analyst should have exactly one best tuple");
        List<Policy> seniorBest = seniorRanked.get(0);
        assertEquals(1, seniorBest.size(), "Best tuple for Senior_Analyst should be a single policy");
        assertEquals("P4", seniorBest.get(0).getPolicyName(),
                "Senior_Analyst should prefer P4, which covers more selected attributes");
    }


    @Test
    void doctorGetsIdentifyingTupleWhereAnalystCannot() {
        List<Policy> all = buildBasePolicies();

        String query =
                "SELECT p_first_name, p_last_name, p_age, p_gender, p_address, d_disease, dr_last_name, dr_department " +
                        "FROM Patients, Diagnosis, Doctors " +
                        "WHERE p_id = d_patients_id AND d_dr_id = dr_id";


        Set<String> analystRoles = allowedRolesFor("Analyst");
        PolicySelector analystSelector = new PolicySelector(all, query, analystRoles);

        List<List<Policy>> analystRanked = analystSelector.getRelevantPolicies(1);
        assertFalse(analystRanked.isEmpty(), "Analyst should get at least one policy tuple");

        List<Policy> analystBest = analystRanked.get(0);
        System.out.println("Analyst best " + analystBest.stream().map(Policy::getPolicyName).collect(Collectors.toList()));

        Set<String> analystNames =
                analystBest.stream().map(Policy::getPolicyName).collect(Collectors.toSet());
        assertFalse(analystNames.contains("P10"),
                "Analyst must not see the doctor-only policy P10");


        Set<String> analystDisclosed = analystBest.stream()
                .flatMap(p -> p.getCoveredAttributes().stream())
                .collect(Collectors.toSet());

        assertFalse(analystDisclosed.contains("p_first_name"),
                "Analyst tuple must not disclose patient first name");
        assertFalse(analystDisclosed.contains("p_last_name"),
                "Analyst tuple must not disclose patient last name");
        assertFalse(analystDisclosed.contains("dr_last_name"),
                "Analyst tuple must not disclose doctor last name");


        Set<String> doctorRoles = allowedRolesFor("Doctor");
        PolicySelector doctorSelector = new PolicySelector(all, query, doctorRoles);

        List<List<Policy>> doctorRanked = doctorSelector.getRelevantPolicies(1);
        assertEquals(1, doctorRanked.size(), "Doctor should have exactly one best tuple");

        List<Policy> doctorBest = doctorRanked.get(0);
        assertEquals(1, doctorBest.size(), "Best tuple for Doctor should be a single policy");
        assertEquals("P10", doctorBest.get(0).getPolicyName(),
                "Doctor must get the full, unmasked cross-table policy P10");

        Set<String> doctorDisclosed = doctorBest.stream()
                .flatMap(p -> p.getCoveredAttributes().stream())
                .collect(Collectors.toSet());


        assertTrue(doctorDisclosed.containsAll(
                        Set.of("p_first_name", "p_last_name", "p_age",
                                "p_gender", "p_address", "d_disease",
                                "dr_last_name", "dr_department")),
                "Doctor tuple should disclose all requested identifiers and disease info");
    }


    @Test
    void tuplesWithRealJoinPredicatesArePreferredOverSoftJoinTuples() {

        List<String> analyst = List.of("analyst");


        Map<String, MaskFunction> hardMasks = new LinkedHashMap<>();
        hardMasks.put("p_zipcode", new MaskFunction("blur_zip", List.of("3")));
        hardMasks.put("p_address", null);

        Policy pHard = new Policy(
                "pHard",
                List.of("Patients", "Diagnosis"),
                List.of("p_id = d_patients_id"),
                hardMasks,
                analyst,
                false
        );


        Map<String, MaskFunction> softPMasks = new LinkedHashMap<>();
        softPMasks.put("p_zipcode", new MaskFunction("blur_zip", List.of("3")));
        softPMasks.put("p_address", null);
        softPMasks.put("p_id", new MaskFunction("id_mask", List.of()));

        Policy pSoftP = new Policy(
                "pSoftP",
                List.of("Patients"),
                Collections.emptyList(),
                softPMasks,
                analyst,
                false
        );


        Map<String, MaskFunction> softDMasks = new LinkedHashMap<>();
        softDMasks.put("d_patients_id", new MaskFunction("id_mask", List.of()));

        Policy pSoftD = new Policy(
                "pSoftD",
                List.of("Diagnosis"),
                Collections.emptyList(),
                softDMasks,
                analyst,
                false
        );

        List<Policy> all = List.of(pHard, pSoftP, pSoftD);

        String query =
                "SELECT p_zipcode, p_address FROM Patients, Diagnosis WHERE p_id = d_patients_id AND p_zipcode = '10999'";


        Set<String> allowed = allowedRolesFor("Analyst");

        PolicySelector selector = new PolicySelector(all, query, allowed);


        Set<String> surviving = selector.getPolicies().stream()
                .map(Policy::getPolicyName)
                .collect(Collectors.toSet());
        assertEquals(
                Set.of("pHard", "pSoftP", "pSoftD"),
                surviving,
                "All three policies should survive RBAC + FROM filter for this query"
        );


        List<List<Policy>> pq = selector.getPq();
        assertEquals(2, pq.size(), "We expect two exact-cover tuples: {pHard} and {pSoftP, pSoftD}");


        List<List<Policy>> ranked = selector.getRelevantPolicies(2);
        assertEquals(2, ranked.size(), "We asked for the top 2 tuples");

        List<Policy> best = ranked.get(0);
        List<Policy> second = ranked.get(1);


        assertEquals(1, best.size(), "Best tuple should use a single policy");
        assertEquals("pHard", best.get(0).getPolicyName(),
                "Tuple with real join predicate should be preferred");


        Set<String> secondNames = second.stream()
                .map(Policy::getPolicyName)
                .collect(Collectors.toSet());
        assertEquals(Set.of("pSoftP", "pSoftD"), secondNames,
                "Second-best tuple should be the soft-join combination");
    }


}
