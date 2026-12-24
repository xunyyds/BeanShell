package bsh.classpath;

import java.lang.reflect.Field;

import bsh.util.DexClassLoaderHelper;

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

    public static synchronized byte[] toDex(String name, byte[] code) {
        try {
            return dexHelper.convertClassToDex(name, code);
        } catch (Exception e) {
            throw new RuntimeException("Failed to convert class " + name + " to DEX", e);
        }
    }
}
