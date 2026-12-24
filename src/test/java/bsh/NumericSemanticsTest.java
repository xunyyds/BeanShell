package bsh;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.math.BigInteger;

import org.junit.Test;

public class NumericSemanticsTest {
    private static Object check(String expression) throws EvalError {
        return new Interpreter().eval("return " + expression + ";");
    }

    @Test
    public void literalSeparatorsAndRadices() throws EvalError {
        assertEquals(153, check("0x99"));
        assertEquals(153, check("0x_9_9"));
        assertEquals(153, check("0231"));
        assertEquals(153, check("0b10011001"));
        assertEquals(153, check("0b_1001_1001"));
        assertEquals(15500000000L, check("15_500_000_000L"));
        assertEquals(0xff0000, check("0xff0000"));
    }

    @Test
    public void unsignedLiteralPromotionFollowsSmallestFittingType() throws EvalError {
        assertEquals(0xff000000L, check("0xff000000"));
        assertEquals(4294967295L, check("0xffffffff"));
        assertEquals(4294967296L, check("0x100000000"));
        assertEquals(new BigInteger("ff00000000000000", 16), check("0xff00000000000000"));
        assertThrows(EvalError.class, () -> check("0xffffffffI"));
        assertEquals(4294967295L, check("0xffffffffL"));
    }

    @Test
    public void minimumNegativeLiteralsUseUnaryMinusCarveOut() throws EvalError {
        assertEquals(-2147483648L, check("-2147483648"));
        assertEquals(Long.MIN_VALUE, check("-9223372036854775808L"));
        assertEquals(-2147483648L, check("- 2147483648"));
    }

    @Test
    public void explicitCastsWrapButAssignmentsRejectOutOfRange() throws EvalError {
        assertEquals(-1, check("(int) 0xffffffffL"));
        assertEquals((byte) 44, check("(byte) 300"));
        assertEquals(3, check("(int) 3.7"));
        assertThrows(EvalError.class, () -> new Interpreter().eval("int x = 0xffffffff;"));
        assertThrows(EvalError.class, () -> new Interpreter().eval("byte b = 300;"));
        assertThrows(EvalError.class, () -> new Interpreter().eval("int x = 3.7;"));
    }
}
