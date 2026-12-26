package bsh;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.StringReader;
import org.junit.Test;

public class SimpleVariableNameFastPathTest {

    private static Interpreter interpreter() {
        return new Interpreter();
    }

    @Test
    public void localVariableReadWriteAndLoopCounter() throws Exception {
        Interpreter interp = interpreter();
        assertEquals(499500L, ((Number) interp.eval(
                "long s = 0; for (int i = 0; i < 1000; i++) { s += i; } s;")).longValue());
        assertEquals(10, ((Number) interp.eval(
                "int x = 1; x = x + 9; x++;")).intValue());
    }

    @Test
    public void variablesPersistInTopLevelNamespace() throws Exception {
        Interpreter interp = interpreter();
        interp.eval("int kept = 5;");
        assertEquals(5, ((Number) interp.eval("kept;")).intValue());
        interp.eval("kept = kept + 2;");
        assertEquals(7, ((Number) interp.eval("kept;")).intValue());
        interp.set("fromJava", 11);
        assertEquals(22, ((Number) interp.eval("fromJava * 2;")).intValue());
        interp.eval("fromJava = fromJava + 1;");
        assertEquals(Integer.valueOf(12), interp.get("fromJava"));
    }

    @Test
    public void blockScopeShadowingAndOuterMutation() throws Exception {
        Interpreter interp = interpreter();
        assertEquals(30, ((Number) interp.eval(
                "int a = 1; { a = 20; } { int a = 5; a = a + 2; } a + 10;")).intValue());
        assertEquals(7, ((Number) interp.eval(
                "int b = 0; for (int i = 0; i < 3; i++) { int b2 = i; b += b2; } b + 4;")).intValue());
    }

    @Test
    public void methodParametersAndClosureCapture() throws Exception {
        Interpreter interp = interpreter();
        interp.eval("int add(int a, int b) { int c = a + b; return c; }");
        assertEquals(11, ((Number) interp.eval("add(5, 6);")).intValue());
        interp.eval("int outer = 3; int readOuter() { return outer; }");
        assertEquals(3, ((Number) interp.eval("readOuter();")).intValue());
        interp.eval("void bump() { outer = outer + 1; } bump();");
        assertEquals(4, ((Number) interp.eval("outer;")).intValue());
    }

    @Test
    public void classFieldsViaUnqualifiedNames() throws Exception {
        Interpreter interp = interpreter();
        interp.eval("class Counter { int value = 5; int inc() { value = value + 1; return value; }"
                + " int get() { return this.value; } }");
        interp.eval("c = new Counter();");
        assertEquals(6, ((Number) interp.eval("c.inc();")).intValue());
        assertEquals(6, ((Number) interp.eval("c.get();")).intValue());
    }

    @Test
    public void specialNamesStillResolve() throws Exception {
        Interpreter interp = interpreter();
        interp.eval("class Box { int v = 9; int getV() { return v; } }");
        interp.eval("b = new Box();");
        assertEquals(9, ((Number) interp.eval("b.getV();")).intValue());
        assertTrue(interp.eval("global;") instanceof This);
        assertTrue(interp.eval("this;") instanceof This);
        try {
            interp.eval("this = 5;");
            fail("Assigning to 'this' must fail");
        } catch (EvalError expected) {
            assertTrue(expected.getMessage().contains("this"));
        }
    }

    @Test
    public void undefinedVariableStillFailsWithEvalError() throws Exception {
        Interpreter interp = interpreter();
        try {
            interp.eval("noSuchVar123 + 1;");
            fail("Expected undefined variable to fail");
        } catch (EvalError expected) {
            assertTrue(expected.getMessage() != null);
        }
        org.junit.Assert.assertNull(interp.eval("undefinedField99;"));
        try {
            interp.eval("undefinedField99 + 1;");
            fail("Expected arithmetic on undefined name to fail");
        } catch (EvalError expected) {
            assertTrue(expected.getMessage() != null);
        }
    }

    @Test
    public void importedStaticFieldAndClassNamesStillResolve() throws Exception {
        Interpreter interp = interpreter();
        interp.eval("import static java.lang.Math.*;");
        assertEquals(Double.valueOf(Math.PI), interp.eval("PI;"));
        interp.eval("import java.util.ArrayList;");
        interp.eval("ArrayList list = new ArrayList();");
        assertEquals(0, ((Number) interp.eval("list.size();")).intValue());
    }

    public static class Bean {
        public int field = 42;
    }

    @Test
    public void importedObjectFieldVersusOuterVariable() throws Exception {
        Interpreter interp = interpreter();
        Bean bean = new Bean();
        interp.set("bean", bean);
        interp.eval("importObject(bean);");
        assertEquals(42, ((Number) interp.eval("field;")).intValue());
        interp.eval("int localOnly = 7;");
        assertEquals(49, ((Number) interp.eval("field + localOnly;")).intValue());
        interp.eval("field = 100;");
        assertEquals(100, bean.field);
    }

    @Test
    public void declaredTypePreservedForNullArguments() throws Exception {
        Interpreter interp = interpreter();
        interp.eval("String pick(String s) { return \"string\"; }"
                + " String pick(Object o) { return \"object\"; }");
        interp.eval("String s = null;");
        assertEquals("string", interp.eval("pick(s);"));
        interp.eval("Object o = null;");
        assertEquals("object", interp.eval("pick(o);"));
        interp.eval("String pick2(Integer i) { return \"int\"; }"
                + " String pick2(Number n) { return \"number\"; }");
        interp.eval("Integer num = null;");
        assertEquals("int", interp.eval("pick2(num);"));
    }

    @Test
    public void callArgumentsResultFilledForSimpleVariable() throws Exception {
        Interpreter interp = interpreter();
        interp.eval("String v = null;");
        Parser parser = new Parser(new StringReader("v;"));
        SimpleNode stmt = null;
        while (!parser.Line())
            stmt = parser.popNode();
        BSHAmbiguousName nameNode = findAmbiguousName(stmt, "v");
        CallStack callstack = new CallStack();
        callstack.push(interp.getNameSpace());
        CallArguments.Result result = new CallArguments.Result();
        Object value = nameNode.toObject(callstack, interp, false, result);
        assertEquals(Primitive.NULL, value);
        assertEquals(String.class, result.type);
        assertEquals(Primitive.NULL,
                CallArguments.eval(nameNode, callstack, interp, result));
    }

    private static BSHAmbiguousName findAmbiguousName(Node node, String text) {
        if (node instanceof BSHAmbiguousName
                && text.equals(((BSHAmbiguousName) node).text))
            return (BSHAmbiguousName) node;
        for (int i = 0; i < node.jjtGetNumChildren(); i++) {
            BSHAmbiguousName found = findAmbiguousName(node.jjtGetChild(i), text);
            if (found != null)
                return found;
        }
        return null;
    }
}
