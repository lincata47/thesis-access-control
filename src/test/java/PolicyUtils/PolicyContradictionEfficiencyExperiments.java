package PolicyUtils;

import RoleManagement.Role;
import RoleManagement.RoleHierarchy;
import org.junit.jupiter.api.Test;

import java.sql.*;
import java.util.*;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class PolicyContradictionEfficiencyExperiments {

    private static final String URL  = "jdbc:postgresql://localhost:5433/hospital";
    private static final String USER = "postgres";
    private static final String PASS = "quatsch";

    private RoleHierarchy buildHierarchy() {
        Role root = new Role("employee");
        RoleHierarchy rh = new RoleHierarchy(root);
        rh.addRole(new Role("analyst"),         "employee");
        rh.addRole(new Role("senior_analyst"),  "analyst");
        rh.addRole(new Role("r1"),              "senior_analyst");
        rh.addRole(new Role("r2"),              "r1");
        return rh;
    }

    private boolean exists(Connection c, String sql) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }

    @Test
    public void runtimeScanFirstContradictor() throws Exception {
        int[] sizes = {100, 200, 400, 800, 1600, 2000};
        int trials = 15;

        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {

            assumeTrue(exists(conn, "SELECT 1 FROM patients WHERE p_age >= 40 LIMIT 1"),
                    "Need at least one patients with p_age >= 40");
            assumeTrue(exists(conn, "SELECT 1 FROM patients WHERE p_age >= 30 AND p_age < 40 LIMIT 1"),
                    "Need at least one patients with 30 <= p_age < 40");

            RoleHierarchy rh = buildHierarchy();
            PolicyContradictionDetector det = new PolicyContradictionDetector(rh, conn);

            Policy p1 = buildP1NarrowR1();
            Policy p2 = buildP2BroadR2();

            boolean masking = det.maskingContradiction(p1,p2);
            boolean attribute = det.attributeContainmentContradiction(p1,p2);
            boolean row = det.rowContainmentContradictionEitherWay(p1,p2);

            System.out.println(masking + " " + attribute + " " + row);

            for (int n : sizes) {
                long sumNanos = 0L;

                for (int t = 0; t < trials; t++) {
                    List<Policy> catalog = new ArrayList<>(PolicyGenerator.generatePolicies(Math.max(0, n - 1)));
                    catalog.add(p2);



                    long t0 = System.nanoTime();
                    for (Policy cand : catalog) {
//                        boolean masking1 = det.maskingContradiction(p1,cand);
//                        boolean attribute1 = det.attributeContainmentContradiction(p1,cand);
//                        boolean row1 = det.rowContainmentContradictionEitherWay(p1,cand);
//                        System.out.println("masking" + masking1);
//                        System.out.println("attribute" + attribute1);
//                        System.out.println("row1" + row1);
                        if (det.rowContainmentContradiction(p1, cand)
                                && det.attributeContainmentContradiction(p1, cand)
                                && det.maskingContradiction(p1, cand)) {
                            break;
                        }
                    }
                    long t1 = System.nanoTime();
                    sumNanos += (t1 - t0);
                }

                long avgNanos  = sumNanos / trials;
                long avgMillis = avgNanos / 1_000_000L;

                System.out.printf("%d,%d%n", n, avgMillis);
            }
        }
    }

    private Policy buildP1NarrowR1() {
        Map<String, MaskFunction> masksP1 = new LinkedHashMap<>();
        masksP1.put("p_age",      null);
        masksP1.put("p_expenses", new MaskFunction("bucketize", List.of("100")));
        masksP1.put("p_zipcode",  null);

        return new Policy(
                "P1ProbeR1Narrow",
                List.of("patients"),
                List.of("p_age >= 30"),
                masksP1,
                List.of("r1"),
                false
        );
    }

    private Policy buildP2BroadR2() {
        Map<String, MaskFunction> masksP2 = new LinkedHashMap<>();
        masksP2.put("p_expenses", new MaskFunction("bucketize", List.of("100")));
        masksP2.put("p_zipcode",  new MaskFunction("blur_zip",  List.of("3")));

        return new Policy(
                "P2TrueContradictorR2Broad",
                List.of("patients"),
                List.of("p_age >= 40"),
                masksP2,
                List.of("r2"),
                false
        );
    }
}

