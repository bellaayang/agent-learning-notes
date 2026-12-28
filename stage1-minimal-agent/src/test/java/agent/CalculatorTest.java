package agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class CalculatorTest {

    private static Calculator calculator(double left, Calculator.Operation operation, double right) {
        Calculator calculator = new Calculator();
        calculator.left = left;
        calculator.operation = operation;
        calculator.right = right;
        return calculator;
    }

    @Test
    void supportsFourOperations() {
        assertEquals(12, calculator(10, Calculator.Operation.ADD, 2).execute());
        assertEquals(8, calculator(10, Calculator.Operation.SUBTRACT, 2).execute());
        assertEquals(20, calculator(10, Calculator.Operation.MULTIPLY, 2).execute());
        assertEquals(2.5, calculator(10, Calculator.Operation.DIVIDE, 4).execute());
    }

    @Test
    void rejectsDivisionByZero() {
        Calculator byZero = calculator(1, Calculator.Operation.DIVIDE, 0);
        assertThrows(IllegalArgumentException.class, byZero::execute);
    }

    @Test
    void rejectsMissingOperation() {
        Calculator missing = calculator(1, null, 2);
        assertThrows(IllegalArgumentException.class, missing::execute);
    }

    @Test
    void rejectsOverflow() {
        Calculator huge = calculator(Double.MAX_VALUE, Calculator.Operation.MULTIPLY, 2);
        assertThrows(IllegalArgumentException.class, huge::execute);
    }
}
