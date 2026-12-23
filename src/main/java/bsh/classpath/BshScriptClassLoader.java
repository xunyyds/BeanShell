package bsh.classpath;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dalvik.system.InMemoryDexClassLoader;

public class BshScriptClassLoader extends ClassLoader {
    private final Map<String, Class<?>> scriptClassCache = new ConcurrentHashMap<>();

    public BshScriptClassLoader(ClassLoader parent) {
        super(parent);
    }

    public Class<?> addClass(String name, byte[] code) {
        try {
            ClassLoader dexLoader = new InMemoryDexClassLoader(DexClassDefiner.toDex(name, code), this);
            Class<?> clazz = dexLoader.loadClass(name);
            scriptClassCache.put(name, clazz);
            return clazz;
        } catch (Exception e) {
            throw new RuntimeException("Failed to define class " + name + " in script context", e);
        }
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        Class<?> clazz = scriptClassCache.get(name);
        if (clazz != null) return clazz;
        return super.loadClass(name, resolve);
    }

    public Class<?> findScriptClass(String name) {
        return scriptClassCache.get(name);
    }
}
