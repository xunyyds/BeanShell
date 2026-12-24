package bsh;

import java.lang.reflect.UndeclaredThrowableException;
import java.util.concurrent.Callable;
import java.util.function.IntSupplier;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

public class StaleNamespaceProxyTest {

    @Test
    public void proxyCallsAfterNamespaceClearReturnDefaults() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.eval(
            "hits = 0;\n"
            + "task = new java.lang.Runnable() {\n"
            + "    public void run() { hits++; }\n"
            + "};\n"
            + "call = new java.util.concurrent.Callable() {\n"
            + "    public Object call() { return \"ok\"; }\n"
            + "};\n"
            + "supplier = new java.util.function.IntSupplier() {\n"
            + "    public int getAsInt() { return 42; }\n"
            + "};\n"
        );
        Runnable task = (Runnable) interpreter.get("task");
        Callable<?> call = (Callable<?>) interpreter.get("call");
        IntSupplier supplier = (IntSupplier) interpreter.get("supplier");

        task.run();
        assertEquals(1, interpreter.get("hits"));
        assertEquals("ok", call.call());
        assertEquals(42, supplier.getAsInt());

        interpreter.getNameSpace().clear();

        task.run();
        assertNull(call.call());
        assertEquals(0, supplier.getAsInt());
    }

    @Test
    public void proxyErrorsBeforeClearStillPropagate() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.eval(
            "broken = new java.lang.Runnable() {\n"
            + "    public void run() { missingVariable.toString(); }\n"
            + "};\n"
        );
        Runnable task = (Runnable) interpreter.get("broken");
        try {
            task.run();
            fail("expected proxy invocation to fail before namespace clear");
        } catch (UndeclaredThrowableException expected) {
            assertEquals(EvalError.class, expected.getCause().getClass());
        }

        interpreter.getNameSpace().clear();
        task.run();
    }
}
