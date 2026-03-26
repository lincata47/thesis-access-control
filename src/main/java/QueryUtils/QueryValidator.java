package QueryUtils;

import java.sql.*;

public class QueryValidator {


    public static boolean viewExists(Connection conn, String schema, String viewName) throws SQLException {
        DatabaseMetaData meta = conn.getMetaData();
        try (ResultSet rs = meta.getTables(null, schema, viewName, new String[]{"VIEW"})) {
            return rs.next();
        }
    }

}