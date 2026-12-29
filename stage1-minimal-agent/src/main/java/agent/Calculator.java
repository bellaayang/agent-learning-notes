package agent;

import com.fasterxml.jackson.annotation.JsonClassDescription;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** Calculator tool: the fields define the schema, execute() does the work. */
@JsonClassDescription(
        "Performs one addition, subtraction, multiplication or division on two numbers and returns the result. "
        + "Use it when an exact numeric result is needed, especially for large or decimal numbers. "
        + "Do not use it for small talk, concept explanations or questions without a concrete calculation. "
        + "It takes two operands and one operator per call, so multi-step expressions need several calls. It uses double precision and cannot divide by zero.")
public class Calculator {

    public enum Operation {
        ADD,
        SUBTRACT,
        MULTIPLY,
        DIVIDE
    }

    @JsonPropertyDescription("First operand: the minuend in subtraction, the dividend in division.")
    public double left;

    @JsonPropertyDescription("Second operand: the subtrahend in subtraction, the divisor in division. Must not be 0 when dividing.")
    public double right;

    @JsonPropertyDescription("Operation to perform: ADD, SUBTRACT, MULTIPLY or DIVIDE.")
    public Operation operation;

    /** Throws IllegalArgumentException for input that has no valid numeric result. */
    public double execute() {
        if (operation == null) {
            throw new IllegalArgumentException("operation is missing");
        }
        if (operation == Operation.DIVIDE && right == 0) {
            throw new IllegalArgumentException("cannot divide by zero");
        }
        double result = switch (operation) {
            case ADD -> left + right;
            case SUBTRACT -> left - right;
            case MULTIPLY -> left * right;
            case DIVIDE -> left / right;
        };
        if (!Double.isFinite(result)) {
            throw new IllegalArgumentException("result is out of range");
        }
        return result;
    }
}
