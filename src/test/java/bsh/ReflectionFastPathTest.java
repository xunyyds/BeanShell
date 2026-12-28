package bsh;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(FilteredTestRunner.class)
public class ReflectionFastPathTest {

    @BeforeClass
    public static void initializeTestAccessibility() {
        TestUtil.script("");
    }

    public static class Bean implements Serializable {
        public int fieldValue = 7;
        private String storedName = "initial";
        public int getterCalls;
        public int setterCalls;

        public String getName() {
            getterCalls++;
            return storedName;
        }

        public void setName(String value) {
            setterCalls++;
            storedName = value;
        }

        public int getFieldValue() {
            return -1;
        }

        public void setFieldValue(int value) {
            fieldValue = -100;
        }

        public String getThrowing() {
            throw new IllegalStateException("boom");
        }

        public String getFailure() throws UtilEvalException {
            throw new UtilEvalException("getter failure");
        }

        public void setExploding(String value) {
            throw new IllegalArgumentException("setter-boom");
        }
    }

    public static class RestrictedBean {
        int writes;

        private void setLabel(String value) {
            writes++;
        }

        public String changeMode() {
            Capabilities.setAccessibility(false);
            return "changed";
        }
    }

    public static class InheritedBean extends Bean {
        public int extra = 3;
    }

    public static class BaseProps {
        private String label = "base";

        public String getLabel() {
            return label;
        }

        public void setLabel(String value) {
            label = value;
        }
    }

    public static class InheritedProps extends BaseProps {
    }

    public static class StaticBean {
        public static String getLabel() {
            return "static";
        }
    }

    @Test
    public void plain_bean_getter_and_setter_are_used() throws Exception {
        Interpreter interpreter = new Interpreter();
        Bean bean = new Bean();
        interpreter.set("bean", bean);

        assertEquals("initial", interpreter.eval("bean.name;"));
        assertEquals(1, bean.getterCalls);

        interpreter.eval("bean.name = \"changed\";");
        assertEquals("changed", bean.getName());
        assertEquals(1, bean.setterCalls);
    }

    @Test
    public void public_field_takes_precedence_over_accessors() throws Exception {
        Interpreter interpreter = new Interpreter();
        Bean bean = new Bean();
        interpreter.set("bean", bean);

        assertEquals(7, ((Number) interpreter.eval("bean.fieldValue;")).intValue());
        interpreter.eval("bean.fieldValue = 11;");
        assertEquals(11, bean.fieldValue);
    }

    @Test
    public void missing_property_keeps_void_read_and_write_error() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.set("bean", new Bean());

        assertNull(interpreter.eval("bean.missing;"));

        EvalError write = assertThrows(EvalError.class,
                () -> interpreter.eval("bean.missing = 1;"));
        assertTrue(write.getMessage().contains("No such property: missing"));
    }

    @Test
    public void getter_exception_is_preserved() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.set("bean", new Bean());

        TargetError error = assertThrows(TargetError.class,
                () -> interpreter.eval("bean.throwing;"));
        assertTrue(error.getTarget() instanceof IllegalStateException);
        assertEquals("boom", error.getTarget().getMessage());

        TargetError failure = assertThrows(TargetError.class,
                () -> interpreter.eval("bean.failure;"));
        assertTrue(failure.getTarget() instanceof UtilEvalException);
    }

    @Test
    public void static_getter_on_class_value_is_used() throws Exception {
        assertEquals("static", Reflect.getObjectFieldValue(
                StaticBean.class, "label", null));
    }

    @Test
    public void dynamic_callbacks_receive_independent_empty_arrays() throws Exception {
        Interpreter interpreter = new Interpreter();
        List<Object[]> received = new ArrayList<>();
        interpreter.set("received", received);
        interpreter.eval("invoke(name, args) { received.add(args); return args; }");
        for (String call : new String[] { "missing();", "this.missing();" }) {
            Object[] first = (Object[]) interpreter.eval(call);
            assertEquals(0, first.length);
            assertNotSame(Reflect.ZERO_ARGS, first);
            assertNotSame(first, interpreter.eval(call));
        }
        for (Object[] args : new Object[][] { null, new Object[0], Reflect.ZERO_ARGS }) {
            Object[] first = (Object[]) interpreter.getNameSpace()
                    .invokeMethod("missing", args, interpreter);
            assertEquals(0, first.length);
            assertNotSame(Reflect.ZERO_ARGS, first);
            assertNotSame(first, interpreter.getNameSpace()
                    .invokeMethod("missing", args, interpreter));
        }
        received.clear();
        This scriptObject = (This) interpreter.eval("this;");
        scriptObject.run();
        scriptObject.run();
        assertEquals(2, received.size());
        Object[] afterRun = received.get(0);
        assertEquals(0, afterRun.length);
        assertNotSame(Reflect.ZERO_ARGS, afterRun);
        assertNotSame(afterRun, received.get(1));
        received.clear();
        interpreter.set("zeroArgs", Reflect.ZERO_ARGS);
        for (int i = 0; i < 2; i++) {
            Object[] args = (Object[]) interpreter.eval(
                    "this.invokeMethod(\"missing\", zeroArgs);");
            assertNotSame(Reflect.ZERO_ARGS, args);
            assertSame(args, received.get(received.size() - 1));
        }
        assertEquals(2, received.size());
        assertNotSame(received.get(0), received.get(1));
        received.clear();
        Callable callable = (Callable) interpreter.getInterface(Callable.class);
        Object[] first = (Object[]) callable.call();
        Object[] second = (Object[]) callable.call();
        assertEquals(0, first.length);
        assertNotSame(Reflect.ZERO_ARGS, first);
        assertNotSame(first, second);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void property_assignment_uses_visibility_after_rhs_evaluation() throws Exception {
        Field field = Capabilities.class.getDeclaredField("ACCESSIBILITY");
        field.setAccessible(true);
        ThreadLocal<Boolean> accessibility = (ThreadLocal<Boolean>) field.get(null);
        FutureTask<Void> assignment = new FutureTask<>(() -> {
            Boolean previous = accessibility.get();
            try {
                accessibility.set(true);
                Interpreter interpreter = new Interpreter();
                RestrictedBean bean = new RestrictedBean();
                interpreter.set("bean", bean);
                interpreter.eval("bean.label = \"initial\";");
                assertEquals(1, bean.writes);
                EvalError error = assertThrows(EvalError.class,
                        () -> interpreter.eval("bean.label = bean.changeMode();"));
                assertTrue(error.getMessage().contains("No such property: label"));
                assertEquals(1, bean.writes);
            } catch (Exception e) {
                throw new AssertionError(e);
            } finally {
                accessibility.set(previous);
                BshClassManager.memberCache.clear();
            }
            return null;
        });
        new Thread(assignment).start();
        assignment.get(5, TimeUnit.SECONDS);
    }

    @Test
    public void property_lhs_can_be_serialized() throws Exception {
        try (ObjectOutputStream out = new ObjectOutputStream(new ByteArrayOutputStream())) {
            out.writeObject(Reflect.getLHSObjectField(new Bean(), "name"));
        }
    }

    @Test
    public void empty_argument_types_reuse_shared_array() throws Exception {
        assertSame(Reflect.ZERO_TYPES, Types.getTypes(new Object[0]));
        assertSame(Reflect.ZERO_TYPES, Types.getTypes(null));
    }

    @Test
    public void inherited_field_read_and_write_use_plain_field() throws Exception {
        Interpreter interpreter = new Interpreter();
        InheritedBean bean = new InheritedBean();
        interpreter.set("bean", bean);

        assertEquals(7, ((Number) interpreter.eval("bean.fieldValue;")).intValue());
        interpreter.eval("bean.fieldValue = 21;");
        assertEquals(21, bean.fieldValue);
        assertEquals(0, bean.getterCalls);
        assertEquals(0, bean.setterCalls);
        assertEquals(3, ((Number) interpreter.eval("bean.extra;")).intValue());
        interpreter.eval("bean.extra = 9;");
        assertEquals(9, bean.extra);
    }

    @Test
    public void inherited_getter_and_setter_are_used() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.set("props", new InheritedProps());

        assertEquals("base", interpreter.eval("props.label;"));
        interpreter.eval("props.label = \"sub\";");
        assertEquals("sub", interpreter.eval("props.label;"));
    }

    @Test
    public void setter_exception_preserves_cause_chain() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.set("bean", new Bean());

        TargetError error = assertThrows(TargetError.class,
                () -> interpreter.eval("bean.exploding = \"x\";"));
        assertTrue(error.getTarget() instanceof IllegalArgumentException);
        assertEquals("setter-boom", error.getTarget().getMessage());
    }

    @Test
    public void setter_type_mismatch_keeps_cause_chain() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.set("bean", new Bean());

        TargetError error = assertThrows(TargetError.class,
                () -> interpreter.eval("bean.name = 123;"));
        assertTrue(error.getTarget() instanceof ClassCastException);
        assertTrue(error.getTarget().getMessage().contains("123"));
    }

    @Test
    public void missing_property_direct_reflect_errors_keep_message() throws Exception {
        Bean bean = new Bean();
        ReflectError read = assertThrows(ReflectError.class,
                () -> Reflect.getObjectFieldValue(bean, "missing", null));
        ReflectError write = assertThrows(ReflectError.class,
                () -> Reflect.getLHSObjectField(bean, "missing"));
        String suffix = "No such field: missing for class: " + Bean.class.getName();
        assertTrue(read.getMessage().contains(suffix));
        assertTrue(write.getMessage().contains(suffix));
    }

    @Test
    public void generated_class_namespace_semantics_are_preserved() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.eval(TestUtil.script(
                "class ScriptBean {",
                    "String name = \"scripted\";",
                    "String getName() { return \"getter\"; }",
                "}",
                "b = new ScriptBean();"));
        assertEquals("scripted", interpreter.eval("b.name;"));
        assertEquals("assigned", interpreter.eval("b.name = \"assigned\"; b.name;"));
        assertNull(interpreter.eval("b.missing;"));
        EvalError write = assertThrows(EvalError.class, () -> interpreter.eval("b.missing = 1;"));
        assertTrue(write.getMessage().contains("No such property: missing"));
    }

    @Test
    public void scripted_interface_constant_fallback_is_preserved() throws Exception {
        Interpreter interpreter = new Interpreter();
        Class<?> iface = (Class<?>) interpreter.eval(
                "interface ConstIface { int LIMIT = 42; } return ConstIface.class;");
        Object proxy = Proxy.newProxyInstance(iface.getClassLoader(),
                new Class<?>[] { iface }, (p, method, args) -> null);
        interpreter.set("p", proxy);

        assertEquals(42, ((Number) interpreter.eval("p.LIMIT;")).intValue());
        assertNull(interpreter.eval("p.nope;"));
    }

    @Test
    public void zero_argument_call_arguments_are_not_mutated() throws Exception {
        Invocable getter = BshClassManager.memberCache.get(Bean.class)
                .findGetter("name");
        assertSame(Reflect.ZERO_ARGS, CallArguments.EMPTY.values);
        assertSame(Reflect.ZERO_TYPES, CallArguments.EMPTY.types);
        assertEquals("initial", getter.invokeWithArguments(new Bean(), CallArguments.EMPTY));
        assertEquals(0, CallArguments.EMPTY.values.length);
        assertEquals(0, CallArguments.EMPTY.types.length);
    }
}
