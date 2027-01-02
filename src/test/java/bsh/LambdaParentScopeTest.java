package bsh;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class LambdaParentScopeTest {

    @Test
    public void lambdaInsideMethodCallsScriptMethod() throws Exception {
        Interpreter interpreter = new Interpreter();
        Object result = interpreter.eval(
            "String greet() { return \"hi\"; }"
            + "String run() { Runnable r = () -> greet();"
            + " java.util.concurrent.Callable c = () -> greet();"
            + " return c.call(); }"
            + "run();");
        assertEquals("hi", result);
    }

    @Test
    public void nearestScopeVariableShadowsOuter() throws Exception {
        Interpreter interpreter = new Interpreter();
        Object result = interpreter.eval(
            "String x = \"outer\";"
            + "String run() { String x = \"inner\";"
            + " java.util.concurrent.Callable c = () -> x;"
            + " return c.call(); }"
            + "run();");
        assertEquals("inner", result);
    }

    @Test
    public void lambdaOwnVariableShadowsParent() throws Exception {
        Interpreter interpreter = new Interpreter();
        Object result = interpreter.eval(
            "String x = \"outer\";"
            + "String run() { String x = \"inner\";"
            + " java.util.concurrent.Callable c = () -> {"
            + " String x = \"lambda\"; return x; };"
            + " return c.call(); }"
            + "run();");
        assertEquals("lambda", result);
    }

    @Test
    public void sameSignatureMethodNearestScopeWins() throws Exception {
        Interpreter interpreter = new Interpreter();
        Object result = interpreter.eval(
            "String who() { return \"outer\"; }"
            + "String run() { String who() { return \"inner\"; }"
            + " java.util.concurrent.Callable c = () -> who();"
            + " return c.call(); }"
            + "run();");
        assertEquals("inner", result);
    }

    @Test
    public void overloadsFromParentRemainVisible() throws Exception {
        Interpreter interpreter = new Interpreter();
        Object result = interpreter.eval(
            "String pick(int v) { return \"int\"; }"
            + "String pick(String v) { return \"string\"; }"
            + "String run() {"
            + " java.util.concurrent.Callable c = () -> pick(1) + pick(\"a\");"
            + " return c.call(); }"
            + "run();");
        assertEquals("intstring", result);
    }

    @Test
    public void importedClassVisibleInsideMethodLambda() throws Exception {
        Interpreter interpreter = new Interpreter();
        Object result = interpreter.eval(
            "import java.util.ArrayList;"
            + "Object run() {"
            + " java.util.concurrent.Callable c = () -> new ArrayList();"
            + " return c.call().getClass().getSimpleName(); }"
            + "run();");
        assertEquals("ArrayList", result);
    }

    @Test
    public void lambdaCreationDoesNotMutateDeclaringMethodScope() throws Exception {
        Interpreter interpreter = new Interpreter();
        Object result = interpreter.eval(
            "String f(String value) { return \"outer-string\"; }"
            + "String run() { String f(Object value) { return \"inner-object\"; }"
            + " java.util.concurrent.Callable c = () -> f(\"x\");"
            + " return c.call() + \":\" + f(\"x\"); }"
            + "run();");
        assertEquals("outer-string:inner-object", result);
    }

    public static class ImportedTarget {
        public String greet(String value) {
            return "java";
        }
    }

    @Test
    public void importedJavaMethodKeepsPrecedenceOverParentScriptMethod() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.set("target", new ImportedTarget());
        Object result = interpreter.eval(
            "String greet(String value) { return \"script\"; }"
            + "String run() { importObject(target);"
            + " java.util.concurrent.Callable c = () -> greet(\"x\");"
            + " return c.call(); }"
            + "run();");
        assertEquals("java", result);
    }
}
