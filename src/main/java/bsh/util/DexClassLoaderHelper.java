package bsh.util;

import com.android.dx.cf.direct.DirectClassFile;
import com.android.dx.cf.direct.StdAttributeFactory;
import com.android.dx.command.dexer.DxContext;
import com.android.dx.dex.DexOptions;
import com.android.dx.dex.cf.CfOptions;
import com.android.dx.dex.cf.CfTranslator;
import com.android.dx.dex.file.DexFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class DexClassLoaderHelper {
    private final DexOptions dexOptions = new DexOptions();
    private final DxContext dxContext = new DxContext();
    private final CfOptions cfOptions = new CfOptions();

    public DexClassLoaderHelper() {
        dexOptions.minSdkVersion = 26;
    }

    public byte[] convertClassToDex(String name, byte[] classCode) throws IOException {
        String classFilePath = String.format("%s.class", name.replace('.', '/'));
        try (ByteArrayOutputStream byteStream = new ByteArrayOutputStream()) {
            DirectClassFile directClassFile = new DirectClassFile(classCode, classFilePath, true);
            directClassFile.setAttributeFactory(StdAttributeFactory.THE_ONE);
            DexFile dexFile = new DexFile(dexOptions);
            dexFile.add(CfTranslator.translate(dxContext, directClassFile, classCode, cfOptions, dexOptions, dexFile));
            dexFile.writeTo(byteStream, null, true);
            return byteStream.toByteArray();
        }
    }
}
