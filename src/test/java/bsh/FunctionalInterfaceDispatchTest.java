package bsh;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class FunctionalInterfaceDispatchTest {
    public interface OptionalApi {
        default MissingDependency unused() {
            return null;
        }
    }

    public static class MissingDependency {}

    public static class Implementation implements OptionalApi {}

    private static final class IsolatedLoader extends ClassLoader {
        IsolatedLoader() {
            super(null);
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            if (!name.equals(OptionalApi.class.getName()) && !name.equals(Implementation.class.getName()))
                throw new ClassNotFoundException(name);
            String resource = "/" + name.replace('.', '/') + ".class";
            try (InputStream input = FunctionalInterfaceDispatchTest.class.getResourceAsStream(resource)) {
                if (input == null)
                    throw new ClassNotFoundException(name);
                byte[] bytes = input.readAllBytes();
                return defineClass(name, bytes, 0, bytes.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }

    @Test
    public void ordinaryArgumentsDoNotResolveInterfaceMethods() throws Exception {
        ClassLoader loader = new IsolatedLoader();
        Class<?> api = loader.loadClass(OptionalApi.class.getName());
        Class<?> impl = loader.loadClass(Implementation.class.getName());
        Object value = impl.getConstructor().newInstance();
        assertThrows(NoClassDefFoundError.class, api::getMethods);
        assertTrue(Types.isAssignable(impl, api, Types.JAVA_BASE_ASSIGNABLE));
        assertFalse(Types.isAssignable(int.class, api, Types.JAVA_BASE_ASSIGNABLE));
        assertTrue(Types.isAssignable(api, api, Types.JAVA_BASE_ASSIGNABLE));
        assertSame(Types.VALID_CAST, Types.castObject(api, impl, null, Types.ASSIGNMENT, true));
        assertSame(value, Types.castObject(value, api, Types.ASSIGNMENT));
    }

    @Test
    public void concreteValuesAndLambdasSelectDifferentOverloads() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.set("items", new ArrayList<>());
        interpreter.eval("int pick(List v) { return 1; } int pick(Runnable v) { return 2; }");
        assertEquals(1, interpreter.eval("pick(items);"));
        assertEquals(2, interpreter.eval("pick(() -> {});"));
        assertEquals(1, interpreter.eval("pick(items);"));
    }
}
