package bsh;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

public class NameCompoundResolutionTest {

    public static class Node {
        public int value;
        public Node child;
        public Node(int value) { this.value = value; }
        public Node(int value, Node child) { this.value = value; this.child = child; }
        public int add(int a, int b) { return value + a + b; }
    }

    private static Interpreter newInterp() throws Exception {
        Interpreter interp = new Interpreter();
        Node leaf = new Node(10);
        Node mid = new Node(20, leaf);
        Node root = new Node(5, mid);
        interp.set("root", root);
        interp.set("leaf", leaf);
        interp.set("arr", new int[]{4, 5, 6});
        return interp;
    }

    @Test
    public void compoundFieldChainsResolveAndAssign() throws Exception {
        Interpreter interp = newInterp();
        assertEquals(10, ((Integer) interp.eval("root.child.child.value")).intValue());
        assertEquals(20, ((Integer) interp.eval("root.child.value")).intValue());
        assertEquals(5, ((Integer) interp.eval("root.value")).intValue());
        assertEquals(10, ((Integer) interp.eval("leaf.value")).intValue());
        interp.eval("root.child.child.value = 77;");
        interp.eval("leaf.value = 88;");
        assertEquals(88, ((Node) interp.get("leaf")).value);
        assertEquals(88, ((Node) interp.get("root")).child.child.value);
        interp.eval("root.child.value = 33;");
        assertEquals(33, ((Node) interp.get("root")).child.value);
    }

    @Test
    public void compoundMethodCallsResolveTargetObject() throws Exception {
        Interpreter interp = newInterp();
        assertEquals(15, ((Integer) interp.eval("root.child.child.add(3, 2)")).intValue());
        assertEquals(21, ((Integer) interp.eval("root.add(10, 6)")).intValue());
        assertEquals(12, ((Integer) interp.eval("leaf.add(1, 1)")).intValue());
        interp.eval("int s = 0; for (int i = 0; i < 100; i++) { s = s + leaf.add(i, 1); }");
        assertEquals(4950 + 1100, ((Integer) interp.get("s")).intValue());
    }

    @Test
    public void staticFieldAndStaticMethodThroughClassPrefix() throws Exception {
        Interpreter interp = newInterp();
        assertEquals(Integer.MAX_VALUE, ((Integer) interp.eval("Integer.MAX_VALUE")).intValue());
        assertEquals(5, ((Integer) interp.eval("Math.max(3, 5)")).intValue());
        assertEquals(3, ((Integer) interp.eval("Math.min(3, 5)")).intValue());
        assertEquals(7L, ((Long) interp.eval("Long.parseLong(\"7\")")).longValue());
    }

    @Test
    public void staticMethodCacheKeepsCorrectMethodNameAcrossCalls() throws Exception {
        Interpreter interp = newInterp();
        Object result = interp.eval(
            "long s = 0; for (int i = 0; i < 50; i++) { s = s + Math.min(i, 10); } s");
        assertEquals(445L, ((Number) result).longValue());
        Object result2 = interp.eval(
            "long m = 0; for (int i = 0; i < 20; i++) { m = Math.max(m, i + 1); } m");
        assertEquals(20L, ((Number) result2).longValue());
    }

    @Test
    public void localMethodAndVariableWithSameNameAsClassPrefix() throws Exception {
        Interpreter interp = newInterp();
        interp.eval("int f(int x) { return x * 2; }");
        assertEquals(42, ((Integer) interp.eval("f(21)")).intValue());
        interp.eval("nodeVar = leaf;");
        assertEquals(10, ((Integer) interp.eval("nodeVar.value")).intValue());
        assertEquals(101, ((Integer) interp.eval("nodeVar.add(90, 1)")).intValue());
    }

    @Test
    public void arrayLengthAndNullFieldErrors() throws Exception {
        Interpreter interp = newInterp();
        assertEquals(3, ((Integer) interp.eval("arr.length")).intValue());
        interp.eval("Node nullNode = null;");
        try {
            interp.eval("nullNode.child.value");
            fail("expected EvalError for null field access");
        } catch (EvalError expected) {
            assertTrue(expected.getMessage() != null);
        }
    }

    @Test
    public void superclassMethodInvocationStillWorks() throws Exception {
        Interpreter interp = newInterp();
        interp.eval("class Base { public int val() { return 3; } }");
        interp.eval("class Sub extends Base { public int val() { return super.val() + 4; } }");
        interp.eval("Sub sub = new Sub();");
        assertEquals(7, ((Integer) interp.eval("sub.val()")).intValue());
    }

    @Test
    public void undefinedPrefixMethodStillFailsWithEvalError() throws Exception {
        Interpreter interp = newInterp();
        try {
            interp.eval("missingVar.someMethod(1)");
            fail("expected EvalError");
        } catch (EvalError expected) {
            assertTrue(expected.getMessage().contains("someMethod"));
        }
    }

    @Test
    public void singlePartPrefixSuffixContractPreserved() {
        assertEquals(1, Name.countParts("name"));
        assertEquals("name", Name.prefix("name", 1));
        assertEquals("name", Name.suffix("name", 1));
        assertNull(Name.prefix("name", 0));
        assertNull(Name.suffix("name", 2));
        assertNull(Name.prefix("name"));
        assertNull(Name.suffix("name"));
        assertEquals(2, Name.countParts("a.b"));
        assertEquals("a", Name.prefix("a.b"));
        assertEquals("b", Name.suffix("a.b"));
        assertEquals("a.b", Name.prefix("a.b.c"));
        assertEquals("b.c", Name.suffix("a.b.c", 2));
        assertNull(Name.prefix(null, 1));
        assertNull(Name.suffix(null, 1));
    }
}
