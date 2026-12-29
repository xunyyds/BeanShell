package bsh;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class SimpleArgumentLookupTest {
    private static final class CountingScope extends NameSpace {
        int lookups;

        CountingScope(NameSpace parent) {
            super(parent, "arguments");
        }

        @Override
        protected Variable getVariableImpl(String name, boolean recurse) throws UtilEvalError {
            if ("item".equals(name))
                lookups++;
            return super.getVariableImpl(name, recurse);
        }
    }

    @Test
    public void eachOrdinaryArgumentIsLookedUpOnce() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.eval("Object item = 7; int sum(int a, int b) { return a + b; }");
        CountingScope scope = new CountingScope(interpreter.getNameSpace());
        NameSpace caller = new NameSpace(scope, "caller");
        assertEquals(14, interpreter.eval("sum(item, item);", caller));
        assertEquals(2, scope.lookups);
        scope.lookups = 0;
        assertEquals(7, interpreter.eval("Math.max(item, 1);", new BlockNameSpace(scope, 1)));
        assertEquals(1, scope.lookups);
    }

    @Test
    public void typedNullAndArrayArgumentsTraverseParentOnce() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.eval("int pick(Object x) { return 1; } int pick(String x) { return 2; }");
        CountingScope scope = new CountingScope(interpreter.getNameSpace());
        NameSpace caller = new NameSpace(scope, "caller");
        interpreter.eval("Object item = null;", scope);
        scope.lookups = 0;
        assertEquals(1, interpreter.eval("pick(item);", caller));
        assertEquals(1, scope.lookups);
        scope.unsetVariable("item");
        interpreter.eval("Object[] item; item = new String[1];", scope);
        scope.lookups = 0;
        assertEquals(1, interpreter.eval("pick(item[0]);", caller));
        assertEquals(1, scope.lookups);
    }

    @Test
    public void customVariableLookupIsNotBypassed() throws Exception {
        NameSpace custom = new NameSpace("custom") {
            @Override
            public Object getVariable(String name, boolean recurse) throws UtilEvalError {
                return "virtualValue".equals(name) ? "provided" : super.getVariable(name, recurse);
            }
        };
        Interpreter interpreter = new Interpreter(custom);
        assertEquals("provided", interpreter.eval("String.valueOf(virtualValue);"));
    }

    @Test
    public void typedNullAndCovariantArrayKeepDeclaredTypes() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.eval("int pick(int a, Object b) { return 1; }"
                + " int pick(int a, String b) { return 2; }"
                + " int x = 7; Object obj = null; String str = null;"
                + " Object[] array; array = new String[1];");
        assertSame(String[].class, interpreter.get("array").getClass());
        assertEquals(1, interpreter.eval("pick(x, obj);"));
        assertEquals(2, interpreter.eval("pick(x, str);"));
        assertEquals(1, interpreter.eval("pick(x, array[0]);"));
    }
}
