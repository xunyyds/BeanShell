package bsh.classpath;

import java.nio.ByteBuffer;

import bsh.util.DexClassLoaderHelper;

public final class DexClassDefiner {
    private static final DexClassLoaderHelper dexHelper = new DexClassLoaderHelper();

    private DexClassDefiner() {
    }

    public static ByteBuffer toDex(String name, byte[] code) {
        try {
            return ByteBuffer.wrap(dexHelper.convertClassToDex(name, code));
        } catch (Exception e) {
            throw new RuntimeException("Failed to convert class " + name + " to DEX", e);
        }
    }
}
