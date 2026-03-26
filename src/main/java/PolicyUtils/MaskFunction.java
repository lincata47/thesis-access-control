package PolicyUtils;

import java.util.List;

public class MaskFunction {

    private String name;
    private List<String> parameters;


    public MaskFunction(String name, List<String> parameters) {
        this.name = name;
        this.parameters = parameters;
    }

    public String getName() {
        return name;
    }

    public List<String> getParameters() {
        return parameters;
    }

    public String toSql(String attribute) {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append("(").append(attribute);
        for (String param : parameters) {
            sb.append(", ").append(param);
        }
        sb.append(")");

        sb.append(" AS ").append(attribute);
        return sb.toString();
    }

    public String toSqlNoAlias(String attribute) {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append("(").append(attribute);
        for (String param : parameters) {
            sb.append(", ").append(param);
        }
        sb.append(")");
        return sb.toString();
    }

//    public static void main(String[] args) {
//        List<String> params = new ArrayList<>();
//        params.add("5");
//        System.out.println(new MaskFunction("bucketsize",params).toSql("age"));
//    }

}
