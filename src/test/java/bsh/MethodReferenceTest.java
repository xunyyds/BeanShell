package bsh;

import static bsh.TestUtil.eval;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(FilteredTestRunner.class)
public class MethodReferenceTest {

    @Test
    public void unbound_instance_method_reference() throws Exception {
        Object result = eval(
            "import java.util.function.*;",
            "Function<String, Integer> length = String::length;",
            "length.apply(\"abcd\");");
        assertEquals(4, result);
    }

    @Test
    public void bound_instance_method_reference() throws Exception {
        Object result = eval(
            "import java.util.function.*;",
            "Supplier<String> trimmed = \"  hi  \"::trim;",
            "trimmed.get();");
        assertEquals("hi", result);
    }

    @Test
    public void bound_reference_can_be_a_consumer() throws Exception {
        Object result = eval(
            "import java.util.*;",
            "import java.util.function.*;",
            "List<String> out = new ArrayList<String>();",
            "Consumer<String> add = out::add;",
            "add.accept(\"x\");",
            "add.accept(\"y\");",
            "out.toString();");
        assertEquals("[x, y]", result);
    }

    @Test
    public void static_method_reference_selects_overload_by_argument_value() throws Exception {
        Object intResult = eval(
            "import java.util.function.*;",
            "Function<Integer, String> valueOf = String::valueOf;",
            "valueOf.apply(123);");
        assertEquals("123", intResult);
        Object objectResult = eval(
            "import java.util.function.*;",
            "Function<Object, String> valueOf = String::valueOf;",
            "valueOf.apply(new Integer(77));");
        assertEquals("77", objectResult);
        Object maxResult = eval(
            "import java.util.function.*;",
            "BiFunction<Integer, Integer, Integer> max = Math::max;",
            "max.apply(3, 9);");
        assertEquals(9, maxResult);
    }

    @Test
    public void primitive_functional_interfaces_are_supported() throws Exception {
        Object abs = eval(
            "import java.util.function.*;",
            "IntUnaryOperator abs = Math::abs;",
            "abs.applyAsInt(-5);");
        assertEquals(5, abs);
        Object length = eval(
            "import java.util.function.*;",
            "ToIntFunction<String> length = String::length;",
            "length.applyAsInt(\"abcd\");");
        assertEquals(4, length);
    }

    @Test
    public void constructor_references_for_classes_and_arrays() throws Exception {
        Object created = eval(
            "import java.util.*;",
            "import java.util.function.*;",
            "Supplier<List<String>> factory = ArrayList::new;",
            "factory.get() instanceof ArrayList;");
        assertEquals(true, created);
        Object text = eval(
            "import java.util.function.*;",
            "Function<String, StringBuilder> build = StringBuilder::new;",
            "build.apply(\"hi\").toString();");
        assertEquals("hi", text);
        Object arrayLength = eval(
            "import java.util.function.*;",
            "Function<Integer, int[]> f = int[]::new;",
            "f.apply(4).length;");
        assertEquals(4, arrayLength);
        Object stringArray = eval(
            "import java.util.function.*;",
            "Function<Integer, String[]> f = String[]::new;",
            "f.apply(3) instanceof String[];");
        assertEquals(true, stringArray);
    }

    @Test
    public void method_references_work_as_call_arguments() throws Exception {
        Object result = eval(
            "import java.util.*;",
            "import java.util.stream.*;",
            "List<String> sorted = Stream.of(\"ccc\", \"a\", \"bb\")",
            "    .sorted(String::compareTo).collect(Collectors.toList());",
            "sorted.stream().map(String::toUpperCase).collect(Collectors.toList()).toString();");
        assertEquals("[A, BB, CCC]", result);
    }

    @Test
    public void varargs_method_reference() throws Exception {
        Object result = eval(
            "import java.util.function.*;",
            "Function<String, String> format = String::format;",
            "format.apply(\"plain\");");
        assertEquals("plain", result);
        Object formatted = eval(
            "import java.util.function.*;",
            "BiFunction<String, Object[], String> format = String::format;",
            "format.apply(\"%s-%s\", new Object[]{\"a\", Integer.valueOf(1)});");
        assertEquals("a-1", formatted);
    }

    @Test
    public void scripted_class_members_can_be_referenced() throws Exception {
        Object staticResult = eval(
            "import java.util.function.*;",
            "class Text { static String twice(String s) { return s + s; } }",
            "Function<String, String> twice = Text::twice;",
            "twice.apply(\"ab\");");
        assertEquals("abab", staticResult);
        Object instanceResult = eval(
            "import java.util.function.*;",
            "class Adder { int add(int x) { return x + 1; } }",
            "Adder adder = new Adder();",
            "Function<Integer, Integer> add = adder::add;",
            "add.apply(5);");
        assertEquals(6, instanceResult);
    }

    @Test
    public void scripted_overloads_are_chosen_by_runtime_argument() throws Exception {
        Object stringResult = eval(
            "import java.util.function.*;",
            "class Overloaded {",
            "    int m(int x) { return x * 2; }",
            "    int m(String s) { return s.length(); }",
            "}",
            "Overloaded o = new Overloaded();",
            "Function<String, Integer> fromString = o::m;",
            "fromString.apply(\"abc\");");
        assertEquals(3, stringResult);
        Object intResult = eval(
            "import java.util.function.*;",
            "class Overloaded {",
            "    int m(int x) { return x * 2; }",
            "    int m(String s) { return s.length(); }",
            "}",
            "Overloaded o = new Overloaded();",
            "Function<Integer, Integer> fromInt = o::m;",
            "fromInt.apply(4);");
        assertEquals(8, intResult);
    }

    @Test
    public void this_reference_inside_a_scripted_method() throws Exception {
        Object result = eval(
            "import java.util.function.*;",
            "class Adder {",
            "    int base = 10;",
            "    Function<Integer, Integer> ref() { return this::add; }",
            "    int add(int x) { return base + x; }",
            "}",
            "new Adder().ref().apply(5);");
        assertEquals(15, result);
    }

    @Test
    public void cast_target_is_honoured() throws Exception {
        Object result = eval(
            "import java.util.function.*;",
            "Function<String, Integer> length = (Function<String, Integer>) String::length;",
            "length.apply(\"hello\");");
        assertEquals(5, result);
    }

    @Test
    public void rejects_missing_member() throws Exception {
        try {
            eval(
                "import java.util.function.*;",
                "Function<String, Integer> f = String::noSuchMethod;",
                "f;");
            fail("expected EvalError");
        } catch (EvalError e) {
            assertThat(e.getMessage(), containsString("can't be converted to java.util.function.Function"));
        }
    }

    @Test
    public void rejects_wrong_arity() throws Exception {
        try {
            eval(
                "import java.util.function.*;",
                "Supplier<String> f = String::valueOf;",
                "f;");
            fail("expected EvalError");
        } catch (EvalError e) {
            assertThat(e.getMessage(), containsString("can't be converted to java.util.function.Supplier"));
        }
    }

    @Test
    public void rejects_static_member_through_bound_receiver() throws Exception {
        try {
            eval(
                "Runnable r = \"abc\"::valueOf;",
                "r;");
            fail("expected EvalError");
        } catch (EvalError e) {
            assertThat(e.getMessage(), containsString("can't be converted to java.lang.Runnable"));
        }
    }

    @Test
    public void reports_runtime_argument_mismatch() throws Exception {
        try {
            eval(
                "import java.util.function.*;",
                "Function<Integer, Integer> f = String::length;",
                "f.apply(Integer.valueOf(5));");
            fail("expected EvalError");
        } catch (EvalError e) {
            assertThat(e.getMessage(), containsString("length"));
        }
    }

    @Test
    public void generic_constructor_reference_with_explicit_type_arguments() throws Exception {
        Object created = eval(
            "import java.util.*;",
            "import java.util.function.*;",
            "Supplier<ArrayList<String>> factory = ArrayList<String>::new;",
            "factory.get() instanceof ArrayList;");
        assertEquals(true, created);
        Object sized = eval(
            "import java.util.*;",
            "import java.util.function.*;",
            "Function<Integer, ArrayList<String>> factory = ArrayList<String>::new;",
            "factory.apply(3).size();");
        assertEquals(0, sized);
    }

    @Test
    public void rejects_abstract_constructor_reference() throws Exception {
        try {
            eval(
                "import java.util.*;",
                "import java.util.function.*;",
                "Supplier<AbstractList<String>> factory = AbstractList::new;",
                "factory;");
            fail("expected EvalError");
        } catch (EvalError e) {
            assertThat(e.getMessage(), containsString("can't be converted to java.util.function.Supplier"));
        }
    }

    @Test
    public void rejects_null_argument_for_primitive_parameter() throws Exception {
        try {
            eval(
                "import java.util.function.*;",
                "Function<Object, String> f = Integer::toHexString;",
                "f.apply(null);");
            fail("expected EvalError");
        } catch (EvalError e) {
            assertThat(e.getMessage(), containsString("Cannot cast null value to int"));
        }
    }
}
