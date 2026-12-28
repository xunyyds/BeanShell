package bsh;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import bsh.classpath.BshScriptClassLoader;
import bsh.classpath.ClassManagerImpl;
import fixture.ClassCacheProbe;
import fixture.OptionalMethodFixture;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;

@RunWith(FilteredTestRunner.class)
public class BshClassManagerTest {
    private static final String PROBE = "fixture.ClassCacheProbe";
    private static final String PROBE_INNER = "fixture.ClassCacheProbe$Inner";

    @Test
    public void constructing_an_interpreter_keeps_the_shared_member_cache()
            throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.eval("x = \"s\"; x.length(); x.substring(0, 1);");
        int cached = BshClassManager.memberCache.size();
        assertTrue("member cache populated", cached > 0);

        new Interpreter();

        assertEquals("memberCache is shared by every interpreter in the JVM",
                cached, BshClassManager.memberCache.size());
    }

    @Test
    public void class_literal_does_not_resolve_unused_method_dependencies()
            throws Exception {
        ClassLoader loader = new MissingDependencyClassLoader();
        Class<?> fixture = loader.loadClass(OptionalMethodFixture.class.getName());
        assertSame(loader, fixture.getClassLoader());
        assertThrows(NoClassDefFoundError.class, fixture::getDeclaredMethods);

        Interpreter interpreter = new Interpreter();
        interpreter.setClassLoader(loader);
        assertSame(fixture, interpreter.eval("return " + fixture.getName() + ".class;"));
    }

    private static byte[] probeBytes() throws Exception {
        try (InputStream in = ClassCacheProbe.class.getResourceAsStream("ClassCacheProbe.class")) {
            assertNotNull(in);
            return in.readAllBytes();
        }
    }

    private static byte[] probeInnerBytes() throws Exception {
        try (InputStream in = ClassCacheProbe.class.getResourceAsStream("ClassCacheProbe$Inner.class")) {
            assertNotNull(in);
            return in.readAllBytes();
        }
    }

    private static final class BytesLoader extends ClassLoader implements AutoCloseable {
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        private final byte[] bytes;
        private final byte[] innerBytes;
        private final boolean define;
        private final boolean gate;

        BytesLoader(byte[] bytes, boolean define, boolean gate) {
            this(bytes, null, define, gate);
        }

        BytesLoader(byte[] bytes, byte[] innerBytes, boolean define, boolean gate) {
            super(ClassCacheProbe.class.getClassLoader());
            this.bytes = bytes;
            this.innerBytes = innerBytes;
            this.define = define;
            this.gate = gate;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] definition = PROBE.equals(name) ? bytes
                : PROBE_INNER.equals(name) ? innerBytes : null;
            if (definition == null)
                throw new ClassNotFoundException(name);
            if (gate && (PROBE.equals(name) || PROBE_INNER.equals(name))) {
                entered.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS))
                        throw new AssertionError("gate release timed out");
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
            }
            if (!define)
                throw new ClassNotFoundException(name);
            return defineClass(name, definition, 0, definition.length);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!PROBE.equals(name) && !PROBE_INNER.equals(name))
                return super.loadClass(name, resolve);
            Class<?> c = findLoadedClass(name);
            if (c == null)
                c = findClass(name);
            if (resolve)
                resolveClass(c);
            return c;
        }

        @Override
        public void close() {
        }
    }

    @Test
    public void stalePositiveLookupDoesNotRepublishAfterClassLoaderSwitch() throws Exception {
        byte[] bytes = probeBytes();
        ClassManagerImpl cm = new ClassManagerImpl();
        try (BytesLoader old = new BytesLoader(bytes, true, true);
                BytesLoader next = new BytesLoader(bytes, true, false);
                ExecutorService pool = Executors.newSingleThreadExecutor()) {
            cm.setClassLoader(old);
            NameSpace ns = new NameSpace("scope", cm);
            ns.importClass(PROBE);
            Future<Class<?>> pending = pool.submit(() -> ns.getClass("ClassCacheProbe"));
            assertTrue(old.entered.await(5, TimeUnit.SECONDS));

            cm.setClassLoader(next);
            Class<?> expected = next.loadClass(PROBE);
            assertSame(expected, cm.classForName(PROBE));
            assertSame(expected, ns.getClass("ClassCacheProbe"));

            old.release.countDown();
            assertSame(old, pending.get(5, TimeUnit.SECONDS).getClassLoader());
            assertSame(expected, cm.classForName(PROBE));
            assertSame(expected, ns.getClass("ClassCacheProbe"));
        }
    }

    @Test
    public void staleNegativeLookupDoesNotShadowClassAfterClassLoaderSwitch() throws Exception {
        byte[] bytes = probeBytes();
        ClassManagerImpl cm = new ClassManagerImpl();
        try (BytesLoader old = new BytesLoader(bytes, false, true);
                BytesLoader next = new BytesLoader(bytes, true, false);
                ExecutorService pool = Executors.newSingleThreadExecutor()) {
            cm.setClassLoader(old);
            NameSpace ns = new NameSpace("scope", cm);
            ns.importClass(PROBE);
            Future<Class<?>> pending = pool.submit(() -> ns.getClass("ClassCacheProbe"));
            assertTrue(old.entered.await(5, TimeUnit.SECONDS));

            cm.setClassLoader(next);
            Class<?> expected = next.loadClass(PROBE);
            assertSame(expected, cm.classForName(PROBE));
            assertSame(expected, ns.getClass("ClassCacheProbe"));

            old.release.countDown();
            assertNotSame(expected, pending.get(5, TimeUnit.SECONDS));
            assertSame(expected, cm.classForName(PROBE));
            assertSame(expected, ns.getClass("ClassCacheProbe"));
        }
    }

    @Test
    public void sequentialClassLoaderSwitchDoesNotReturnPreviousClass() throws Exception {
        byte[] bytes = probeBytes();
        ClassManagerImpl cm = new ClassManagerImpl();
        try (BytesLoader first = new BytesLoader(bytes, true, false);
                BytesLoader second = new BytesLoader(bytes, true, false)) {
            cm.setClassLoader(first);
            Class<?> firstClass = cm.classForName(PROBE);
            assertSame(first, firstClass.getClassLoader());

            cm.setClassLoader(second);
            Class<?> secondClass = cm.classForName(PROBE);
            assertSame(second, secondClass.getClassLoader());
            assertNotSame(firstClass, secondClass);
        }
    }

    @Test
    public void contextClassLoaderResultsDoNotPolluteSharedCache() throws Exception {
        byte[] bytes = probeBytes();
        ClassLoader saved = Thread.currentThread().getContextClassLoader();
        try (BytesLoader first = new BytesLoader(bytes, true, false);
                BytesLoader second = new BytesLoader(bytes, true, false);
                BytesLoader empty = new BytesLoader(bytes, false, false)) {
            ClassManagerImpl positive = new ClassManagerImpl();
            Thread.currentThread().setContextClassLoader(first);
            assertSame(first.loadClass(PROBE), positive.classForName(PROBE));
            Thread.currentThread().setContextClassLoader(second);
            assertSame(second.loadClass(PROBE), positive.classForName(PROBE));
            Thread.currentThread().setContextClassLoader(empty);
            assertSame(ClassCacheProbe.class, positive.classForName(PROBE));

            ClassManagerImpl negative = new ClassManagerImpl();
            Thread.currentThread().setContextClassLoader(empty);
            assertSame(ClassCacheProbe.class, negative.classForName(PROBE));
            Thread.currentThread().setContextClassLoader(first);
            assertSame(first.loadClass(PROBE), negative.classForName(PROBE));
        } finally {
            Thread.currentThread().setContextClassLoader(saved);
        }
    }

    @Test
    public void classpathExtensionClearsStaleNegativeCache() throws Exception {
        ClassManagerImpl cm = new ClassManagerImpl();
        assertNull(cm.classForName("AddClass"));
        cm.addClassPath(Path.of("src/test/resources/test-scripts/Data/addclass.jar").toUri().toURL());
        assertEquals("AddClass", cm.classForName("AddClass").getName());
    }

    @Test
    public void memberCacheSurvivesClassLoaderSwitchAndKeepsClassIdentity() throws Exception {
        byte[] bytes = probeBytes();
        ClassManagerImpl cm = new ClassManagerImpl();
        Interpreter interpreter = new Interpreter();
        interpreter.eval("x = \"s\"; x.length();");
        int before = BshClassManager.memberCache.size();
        assertTrue(before > 0);
        try (BytesLoader first = new BytesLoader(bytes, true, false);
                BytesLoader second = new BytesLoader(bytes, true, false)) {
            cm.setClassLoader(first);
            Class<?> firstClass = cm.classForName(PROBE);
            interpreter.setClassLoader(first);
            assertEquals(5, interpreter.eval("new " + PROBE + "().getFive();"));

            cm.setClassLoader(second);
            Class<?> secondClass = cm.classForName(PROBE);
            interpreter.setClassLoader(second);
            assertEquals(5, interpreter.eval("new " + PROBE + "().getFive();"));
            assertNotSame(firstClass, secondClass);
            assertTrue(BshClassManager.memberCache.size() >= before);
        }
    }

    @Test
    public void cachedNameAndNamespaceResolversRespectClassLoaderGeneration() throws Exception {
        byte[] bytes = probeBytes();
        ClassManagerImpl cm = new ClassManagerImpl();
        try (BytesLoader first = new BytesLoader(bytes, true, false);
                BytesLoader second = new BytesLoader(bytes, true, false)) {
            cm.setClassLoader(first);
            NameSpace ns = new NameSpace("scope", cm);
            ns.importClass(PROBE);
            Name name = ns.getNameResolver("ClassCacheProbe");
            assertSame(first.loadClass(PROBE), name.toClass());
            assertSame(first.loadClass(PROBE), ns.getClass("ClassCacheProbe"));

            cm.setClassLoader(second);
            Class<?> expected = second.loadClass(PROBE);
            assertSame(expected, name.toClass());
            assertSame(expected, ns.getClass("ClassCacheProbe"));
        }
    }

    @Test
    public void importedInnerClassResolutionDoesNotRepublishToNewGeneration() throws Exception {
        byte[] bytes = probeBytes();
        byte[] inner = probeInnerBytes();
        ClassManagerImpl cm = new ClassManagerImpl();
        try (BytesLoader old = new BytesLoader(bytes, inner, true, true);
                BytesLoader next = new BytesLoader(bytes, inner, true, false);
                ExecutorService pool = Executors.newSingleThreadExecutor()) {
            cm.setClassLoader(old);
            NameSpace ns = new NameSpace("scope", cm);
            ns.importClass("fixture.ClassCacheProbe.Inner");
            Future<Class<?>> pending = pool.submit(() -> ns.getClass("Inner"));
            assertTrue(old.entered.await(5, TimeUnit.SECONDS));

            cm.setClassLoader(next);
            assertNull(cm.classForName("fixture.ClassCacheProbe.Inner"));

            old.release.countDown();
            assertEquals(PROBE_INNER, pending.get(5, TimeUnit.SECONDS).getName());
            assertNull(cm.classForName("fixture.ClassCacheProbe.Inner"));
        }
    }

    @Test
    public void baseClassManagerSetClassLoaderInvalidatesCachedClass() throws Exception {
        byte[] bytes = probeBytes();
        BshClassManager cm = new BshClassManager();
        try (BytesLoader first = new BytesLoader(bytes, true, false);
                BytesLoader second = new BytesLoader(bytes, true, false)) {
            cm.setClassLoader(first);
            assertSame(first.loadClass(PROBE), cm.classForName(PROBE));

            cm.setClassLoader(second);
            assertSame(second.loadClass(PROBE), cm.classForName(PROBE));
        }
    }

    @Test
    public void astTypeCacheDoesNotSurviveLostClassLoaderNotification() throws Exception {
        byte[] bytes = probeBytes();
        ClassManagerImpl cm = new ClassManagerImpl();
        try (BytesLoader first = new BytesLoader(bytes, true, true);
                BytesLoader second = new BytesLoader(bytes, true, false);
                ExecutorService pool = Executors.newSingleThreadExecutor()) {
            cm.setClassLoader(first);
            Interpreter interpreter = new Interpreter();
            interpreter.getNameSpace().setClassManager(cm);
            Future<Object> pending = pool.submit(() -> interpreter.eval("new " + PROBE + "();"));
            assertTrue(first.entered.await(5, TimeUnit.SECONDS));

            cm.setClassLoader(second);
            first.release.countDown();
            assertSame(first, pending.get(5, TimeUnit.SECONDS).getClass().getClassLoader());
            Object secondObject = interpreter.eval("new " + PROBE + "();");
            assertSame(second, secondObject.getClass().getClassLoader());
        }
    }

    @Test
    public void staleScriptLoaderDefinitionIsNotPublishedToNewGeneration() throws Exception {
        byte[] bytes = probeBytes();
        ClassManagerImpl cm = new ClassManagerImpl();
        try (BytesLoader other = new BytesLoader(bytes, true, false)) {
            Method getScriptClassLoader = ClassManagerImpl.class.getDeclaredMethod("getScriptClassLoader");
            getScriptClassLoader.setAccessible(true);
            BshScriptClassLoader captured = (BshScriptClassLoader) getScriptClassLoader.invoke(cm);
            Class<?> stale = captured.addClass(PROBE, bytes);

            cm.setClassLoader(other);
            Method publish = ClassManagerImpl.class.getDeclaredMethod(
                "publishDefinedClass", BshScriptClassLoader.class, String.class, Class.class);
            publish.setAccessible(true);
            try {
                assertFalse((Boolean) publish.invoke(cm, captured, PROBE, stale));
            } catch (InvocationTargetException e) {
                throw new AssertionError(e);
            }
            assertSame(other.loadClass(PROBE), cm.classForName(PROBE));
        }
    }

    private static class MissingDependencyClassLoader extends ClassLoader {
        MissingDependencyClassLoader() {
            super(BshClassManagerTest.class.getClassLoader());
        }

        @Override
        protected synchronized Class<?> loadClass(String name, boolean resolve)
                throws ClassNotFoundException {
            if (name.equals(OptionalMethodFixture.MissingDependency.class.getName()))
                throw new ClassNotFoundException(name);
            if (!name.equals(OptionalMethodFixture.class.getName()))
                return super.loadClass(name, resolve);

            // Define the fixture here so its method dependency uses this loader.
            Class<?> fixture = findLoadedClass(name);
            if (fixture == null) {
                String resource = name.replace('.', '/') + ".class";
                try (InputStream input = getParent().getResourceAsStream(resource)) {
                    if (input == null)
                        throw new ClassNotFoundException(name);
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    byte[] buffer = new byte[1024];
                    int count;
                    while ((count = input.read(buffer)) != -1)
                        bytes.write(buffer, 0, count);
                    byte[] definition = bytes.toByteArray();
                    fixture = defineClass(name, definition, 0, definition.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
            if (resolve)
                resolveClass(fixture);
            return fixture;
        }
    }
}
