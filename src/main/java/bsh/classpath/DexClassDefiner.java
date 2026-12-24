package bsh.classpath;

import java.nio.ByteBuffer;
import java.lang.reflect.Field;

import bsh.util.DexClassLoaderHelper;
import dalvik.system.InMemoryDexClassLoader;

public final class DexClassDefiner {
    private static final DexClassLoaderHelper dexHelper = new DexClassLoaderHelper();

    private DexClassDefiner() {
    }

    public static boolean isAndroidRuntime() {
        try {
            Field sdk = Class.forName("android.os.Build$VERSION").getField("SDK_INT");
            return sdk.getInt(null) > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static byte[] defineBytes(String name, byte[] code) {
        return isAndroidRuntime() ? toDex(name, code) : code;
    }

    public static byte[] toDex(String name, byte[] code) {
        try {
            return dexHelper.convertClassToDex(name, code);
        } catch (Exception e) {
            throw new RuntimeException("Failed to convert class " + name + " to DEX", e);
        }
    }

    public static Class<?> loadDexClass(String name, byte[] dex, ClassLoader parent) {
        try {
            return new InMemoryDexClassLoader(ByteBuffer.wrap(dex), parent).loadClass(name);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Cannot load DEX class " + name, e);
        }
    }
}
