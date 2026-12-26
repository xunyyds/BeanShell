package bsh;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Test;

public class MethodInvocationWithoutResolverCacheTest {

    public static class Calc {
        private final int base;
        public Calc(int base) { this.base = base; }
        public int add(int a) { return base + a; }
        public Calc next() { return new Calc(base + 10); }
        public String describe(String s) { return s + ":" + base; }
    }

    @Test
    public void instanceAndChainedMethodCallsInLoop() throws Exception {
        Interpreter interp = new Interpreter();
        interp.set("c", new Calc(1));
        Object result = interp.eval(
            "int s = 0; for (int i = 0; i < 200; i++) { s = s + c.add(i); } s");
        assertEquals(200 + 19900, ((Number) result).intValue());
        assertEquals("x:11", interp.eval("c.next().describe(\"x\")"));
        Object chained = interp.eval(
            "String r = \"\"; for (int i = 0; i < 5; i++) { r = c.next().describe(r); } r");
        assertEquals(":11:11:11:11:11", chained);
    }

    @Test
    public void staticMethodAndLocalMethodCallsInLoop() throws Exception {
        Interpreter interp = new Interpreter();
        Object result = interp.eval(
            "int f(int a) { return a * 2; } int s = 0;"
                + " for (int i = 0; i < 100; i++) { s = Math.max(s, f(i)); } s");
        assertEquals(198, ((Number) result).intValue());
    }

    @Test
    public void thisAndSuperMethodCallsResolveCorrectly() throws Exception {
        Interpreter interp = new Interpreter();
        interp.eval("class Base { public int val() { return 3; } }");
        interp.eval("class Sub extends Base { public int val() { return super.val() + 4; }"
            + " public int self() { return this.val(); } }");
        interp.eval("Sub sub = new Sub();");
        assertEquals(7, ((Integer) interp.eval("sub.val()")).intValue());
        assertEquals(7, ((Integer) interp.eval("sub.self()")).intValue());
    }

    @Test
    public void methodInvocationDoesNotLeaveStaleNameInNamespaceResolver() throws Exception {
        Interpreter interp = new Interpreter();
        interp.set("c", new Calc(5));
        assertEquals(6, ((Integer) interp.eval("c.add(1)")).intValue());
        try {
            interp.eval("namespaceChangedCall();");
            fail("expected EvalError for missing method");
        } catch (EvalError e) {
            assertTrue(String.valueOf(e).contains("namespaceChangedCall"));
        }
    }

    private void namespaceChangedCall() {
    }

    @Test
    public void concurrentMethodCallsInSharedNamespaceStayIsolated() throws Exception {
        final Interpreter interp = new Interpreter();
        interp.eval("int doubleIt(int x) { return x * 2; }");
        final int threads = 4;
        final int iterations = 2000;
        final CountDownLatch start = new CountDownLatch(1);
        final List<Thread> pool = new ArrayList<>();
        final AtomicReference<Throwable> error = new AtomicReference<>();
        for (int t = 0; t < threads; t++) {
            final int tid = t;
            Thread th = new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        start.await();
                        for (int i = 0; i < iterations; i++) {
                            int expected = (tid * 1000 + i) * 2;
                            Object got = interp.eval("doubleIt(" + (tid * 1000 + i) + ")");
                            if (((Number) got).intValue() != expected) {
                                throw new AssertionError("expected " + expected + " got " + got);
                            }
                        }
                    } catch (Throwable e) {
                        error.compareAndSet(null, e);
                    }
                }
            });
            th.start();
            pool.add(th);
        }
        start.countDown();
        for (Thread th : pool) th.join(TimeUnit.SECONDS.toMillis(60));
        if (error.get() != null) throw new AssertionError(error.get());
    }
}
