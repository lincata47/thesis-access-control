package PolicyUtils;

import RoleManagement.Role;
import RoleManagement.RoleHierarchy;
import org.junit.jupiter.api.Test;

import java.sql.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class PolicyContradictionEffectivenessExperiments {


    private static final String URL  = "jdbc:postgresql://localhost:5433/hospital";
    private static final String USER = "postgres";
    private static final String PASS = "quatsch";


    private RoleHierarchy buildHierarchy() {
        Role root = new Role("employee");
        RoleHierarchy rh = new RoleHierarchy(root);
        rh.addRole(new Role("analyst"), "employee");
        rh.addRole(new Role("senior_analyst"), "analyst");
        return rh;
    }

    private boolean exists(Connection c, String sql) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }

    @Test
    public void rowContainmentContradictionTrue() throws Exception {
        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {

            assumeTrue(exists(conn, "SELECT 1 FROM patients LIMIT 1"));

            RoleHierarchy rh = buildHierarchy();
            PolicyContradictionDetector det = new PolicyContradictionDetector(rh, conn);


            Policy p1 = new Policy(
                    "pRowNarrow",
                    List.of("patients"),
                    List.of(),
                    new LinkedHashMap<>(),
                    List.of("analyst"),
                    false
            );

            Policy p2 = new Policy(
                    "pRowBroad",
                    List.of("patients"),
                    List.of("p_age >= 40"),
                    new LinkedHashMap<>(),
                    List.of("senior_analyst"),
                    false
            );

            boolean contradicts = det.rowContainmentContradiction(p1, p2);
            assertTrue(contradicts, "Expected row-containment contradiction to be TRUE");

            Policy p1Reverse = new Policy(
                    "pRowNarrows",
                    List.of("patients"),
                    List.of(),
                    new LinkedHashMap<>(),
                    List.of("senior_analyst"),
                    false
            );

            Policy p2Reverse = new Policy(
                    "pRowBroad",
                    List.of("patients"),
                    List.of("p_age >= 40"),
                    new LinkedHashMap<>(),
                    List.of("analyst"),
                    false
            );

            assertFalse(det.rowContainmentContradiction(p1Reverse, p2Reverse), "Reversing roles between P1 and P2 should not cotradict");
        }
    }

    @Test
    public void attributeContainmentContradictionTrue() throws Exception {
        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {

            assumeTrue(exists(conn, "SELECT 1 FROM patients LIMIT 1"));

            RoleHierarchy rh = buildHierarchy();
            PolicyContradictionDetector det = new PolicyContradictionDetector(rh, conn);


            Map<String, MaskFunction> m1 = new LinkedHashMap<>();
            m1.put("p_age", null);
            m1.put("p_expenses", new MaskFunction("bucketize", List.of("100")));

            Map<String, MaskFunction> m2 = new LinkedHashMap<>();
            m2.put("p_expenses", new MaskFunction("bucketize", List.of("100")));

            Policy p1 = new Policy(
                    "pAttrNarrow",
                    List.of("patients"),
                    List.of(),
                    m1,
                    List.of("analyst"),
                    false
            );
            Policy p2 = new Policy(
                    "pAttrBroad",
                    List.of("patients"),
                    List.of(),
                    m2,
                    List.of("senior_analyst"),
                    false
            );

            boolean contradicts = det.attributeContainmentContradictionEitherWay(p1, p2);
            assertTrue(contradicts, "Expected attribute-containment contradiction to be TRUE");

            Policy p1Reverse = new Policy(
                    "pAttrNarrow",
                    List.of("patients"),
                    List.of(),
                    m1,
                    List.of("senior_analyst"),
                    false
            );
            Policy p2Reverse = new Policy(
                    "pAttrBroad",
                    List.of("patients"),
                    List.of(),
                    m2,
                    List.of("analyst"),
                    false
            );

            assertFalse(det.attributeContainmentContradiction(p1Reverse, p2Reverse), "When roles are reversed between P1 and P2 they should not contradict");
        }
    }

    @Test
    public void maskingContradictionTrue() throws Exception {
        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {

            assumeTrue(exists(conn, "SELECT 1 FROM patients LIMIT 1"));

            RoleHierarchy rh = buildHierarchy();
            PolicyContradictionDetector det = new PolicyContradictionDetector(rh, conn);


            Map<String, MaskFunction> m1 = new LinkedHashMap<>();
            m1.put("p_zipcode", new MaskFunction("bucketize", List.of("1000")));

            Map<String, MaskFunction> m2 = new LinkedHashMap<>();
            m2.put("p_zipcode", null);

            Policy p1 = new Policy(
                    "pMaskNarrow",
                    List.of("patients"),
                    List.of(),
                    m1,
                    List.of("analyst"),
                    false
            );
            Policy p2 = new Policy(
                    "pMaskBroad",
                    List.of("patients"),
                    List.of(),
                    m2,
                    List.of("senior_analyst"),
                    false
            );

            boolean contradicts = det.maskingContradiction(p1, p2);
            assertTrue(contradicts, "Expected masking contradiction to be TRUE");
        }
    }
}

