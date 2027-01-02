package bsh;

import static bsh.TestUtil.eval;
import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(FilteredTestRunner.class)
public class KotlinFunctionLambdaTest {

    @Test
    public void kotlin_function_accepts_block_with_bare_return() throws Exception {
        Object result = eval(
            "import java.util.*;",
            "import kotlin.jvm.functions.Function1;",
            "List<String> seen = new ArrayList<String>();",
            "Function1 f = p -> {",
            "    seen.add(p);",
            "    if (p == null) return;",
            "    seen.add(p.toUpperCase());",
            "};",
            "Object returned = f.invoke(\"a\");",
            "seen.toString() + \":\" + (returned == null);");
        assertEquals("[a, A]:true", result);
    }

    @Test
    public void kotlin_function_accepts_block_that_completes_normally() throws Exception {
        Object result = eval(
            "import java.util.*;",
            "import kotlin.jvm.functions.Function1;",
            "List<String> seen = new ArrayList<String>();",
            "Function1 f = p -> {",
            "    if (p != null) {",
            "        seen.add(p);",
            "    }",
            "};",
            "Object returned = f.invoke(\"x\");",
            "f.invoke(null);",
            "seen.toString() + \":\" + (returned == null);");
        assertEquals("[x]:true", result);
    }

    @Test
    public void java_function_accepts_bare_return_block() throws Exception {
        Object result = eval(
            "import java.util.function.*;",
            "Function<String, Object> f = p -> { return; };",
            "f.apply(\"x\") == null;");
        assertEquals(true, result);
    }

    @Test
    public void kotlin_function_inside_method_calls_parent_script_method() throws Exception {
        Object result = eval(
            "import kotlin.jvm.functions.Function1;",
            "String greet(String value) { return value.toUpperCase(); }",
            "String run() {",
            "    Function1 f = value -> greet(value);",
            "    return f.invoke(\"x\");",
            "}",
            "run();");
        assertEquals("X", result);
    }
}
