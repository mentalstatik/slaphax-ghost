package slaphax.asm;

import net.minecraft.launchwrapper.IClassTransformer;

public class ClassTransformer implements IClassTransformer {
    @Override
    public byte[] transform(String classname, String transformedName, byte[] basicClass) {
        if(!classname.contains("slaphax") || classname.contains("slaphax.asm.ClassTransformer"))
            return basicClass;
        return AnnotationTransformer.transform(basicClass);
    }
}
