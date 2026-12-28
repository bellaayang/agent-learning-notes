package agent;

import com.fasterxml.jackson.annotation.JsonClassDescription;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** Calculator tool: the fields define the schema, execute() does the work. */
@JsonClassDescription(
        "对两个数做一次加、减、乘、除运算，返回计算结果。"
        + "当用户需要精确的数值结果时使用，尤其是大数或带小数的运算。"
        + "闲聊、概念解释或不涉及具体数值计算的问题不要使用。"
        + "每次只能计算两个数和一个运算符，多步算式需要分多次调用；使用双精度浮点数，除数不能为 0。")
public class Calculator {

    public enum Operation {
        ADD,
        SUBTRACT,
        MULTIPLY,
        DIVIDE
    }

    @JsonPropertyDescription("第一个操作数。减法中是被减数，除法中是被除数。")
    public double left;

    @JsonPropertyDescription("第二个操作数。减法中是减数，除法中是除数，除法时不能为 0。")
    public double right;

    @JsonPropertyDescription("运算类型：ADD 加，SUBTRACT 减，MULTIPLY 乘，DIVIDE 除。")
    public Operation operation;

    /** Throws IllegalArgumentException for input that has no valid numeric result. */
    public double execute() {
        if (operation == null) {
            throw new IllegalArgumentException("缺少 operation");
        }
        if (operation == Operation.DIVIDE && right == 0) {
            throw new IllegalArgumentException("除数不能为 0");
        }
        double result = switch (operation) {
            case ADD -> left + right;
            case SUBTRACT -> left - right;
            case MULTIPLY -> left * right;
            case DIVIDE -> left / right;
        };
        if (!Double.isFinite(result)) {
            throw new IllegalArgumentException("结果超出可表示范围");
        }
        return result;
    }
}
