package bsh.classpath;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import bsh.util.DataUtil;
import dalvik.system.InMemoryDexClassLoader;

public class BshLoaderManager {
    private static final Set<ClassLoader> loaders = ConcurrentHashMap.newKeySet();
    private static final Map<String, ClassLoader> dexLoaders = new ConcurrentHashMap<>();

    public static void addLoader(ClassLoader loader) {
        if (loader != null) loaders.add(loader);
    }

    public static ClassLoader getDexLoader(String dexPath, ClassLoader parentLoader) {
        String dexMd5 = DataUtil.getFileMD5(dexPath);
        if (dexMd5 == null) return null;
        return dexLoaders.computeIfAbsent(dexMd5, key -> createDexLoader(dexPath, parentLoader));
    }

    private static ClassLoader createDexLoader(String dexPath, ClassLoader parentLoader) {
        try {
            byte[] dexBytes = Files.readAllBytes(new File(dexPath).toPath());
            return new InMemoryDexClassLoader(ByteBuffer.wrap(dexBytes), parentLoader);
        } catch (Exception e) {
            return null;
        }
    }

    public static Class<?> getClass(String name) {
        for (ClassLoader loader : loaders) {
            try {
                return loader.loadClass(name);
            } catch (ClassNotFoundException ignored) {
            }
        }
        return null;
    }
}
