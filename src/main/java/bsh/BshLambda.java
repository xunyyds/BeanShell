package bsh;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.Base64;
import java.util.Collections;
import java.util.Map;
import java.util.Map.Entry;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import bsh.org.objectweb.asm.ClassWriter;
import bsh.org.objectweb.asm.FieldVisitor;
import bsh.org.objectweb.asm.MethodVisitor;
import bsh.org.objectweb.asm.Opcodes;
import bsh.org.objectweb.asm.Type;

@SuppressWarnings("unchecked")
public abstract class BshLambda {

    private static final Map<BshLambda, Class<?>> dummyTypesLambdas = Collections.synchronizedMap(new WeakHashMap<>());
    private static final String DUMMY_TYPE_PREFIX = BshLambda.class.getName() + "Type";
    private static final AtomicInteger dummyTypeCount = new AtomicInteger(1);

    private static final Map<Class<?>, Class<?>> ADAPTER_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Method> FI_METHOD_CACHE = new ConcurrentHashMap<>();
    protected final Node expressionNode;
    protected final Class<?> dummyType;
    protected final BshClassManager classManager;

    private BshLambda(Node expressionNode, BshClassManager classManager) {
        this.expressionNode = expressionNode;
        this.classManager = classManager;
        this.dummyType = BshLambda.generateDummyType(classManager);
        BshLambda.dummyTypesLambdas.put(this, dummyType);
    }

    private static Class<?> generateDummyType(BshClassManager classManager) {
        final String interfaceName = DUMMY_TYPE_PREFIX + dummyTypeCount.getAndIncrement();

        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC + Opcodes.ACC_ABSTRACT + Opcodes.ACC_INTERFACE, interfaceName.replace(".", "/"), null, "java/lang/Object", null);
        cw.visitEnd();

        return classManager.defineClass(interfaceName, cw.toByteArray());
    }

    protected static BshLambda fromLambdaExpression(Node expressionNode, NameSpace declaringNameSpace, Modifiers[] paramsModifiers, Class<?>[] paramsTypes, String[] paramsNames, Node bodyNode, BshClassManager classManager, Interpreter declaringInterpreter) {
        return new BshLambdaFromLambdaExpression(expressionNode, declaringNameSpace, paramsModifiers, paramsTypes, paramsNames, bodyNode, classManager, declaringInterpreter);
    }

    protected static BshLambda fromMethodReference(Node expressionNode, Object thisArg, String methodName, BshClassManager classManager, Interpreter declaringInterpreter) {
        return new BshLambdaFromMethodReference(expressionNode, thisArg, methodName, classManager, declaringInterpreter);
    }

    protected static boolean isAssignable(Class<?> from, Class<?> to, int round) {
        if (from == null || !from.getName().startsWith(DUMMY_TYPE_PREFIX) || !Types.isFunctionalInterface(to))
            return false;
        return matchesFunctionalInterface(from, to, round);
    }

    private static boolean matchesFunctionalInterface(Class<?> from, Class<?> to, int round) {
        Method method = BshLambda.methodFromFI(to);
        synchronized (BshLambda.dummyTypesLambdas) {
            for (Entry<BshLambda, Class<?>> entry : BshLambda.dummyTypesLambdas.entrySet())
                if (entry.getValue() == from)
                    return entry.getKey().isAssignable(method, round);
        }
        return false;
    }

    protected static Method methodFromFI(Class<?> functionalInterface) {
        return FI_METHOD_CACHE.computeIfAbsent(functionalInterface, fi -> {
            for (Method method : fi.getMethods()) {
                if (Modifier.isAbstract(method.getModifiers())
                        && !method.isBridge()
                        && !method.isSynthetic()
                        && !Types.isObjectMethod(method)) {
                    return method;
                }
            }
            throw new IllegalArgumentException("This class isn't a valid Functional Interface: " + fi.getName());
        });
    }

    protected static <T> Class<T> getClassForFI(Class<T> fi, BshClassManager classManager) {
        return (Class<T>) ADAPTER_CACHE.computeIfAbsent(fi,
                k -> WrapperGenerator.generateClass(k, classManager));
    }

    protected abstract Object invokeImpl(Object[] args) throws UtilEvalError, EvalError, TargetError;

    public final Object invoke(Object[] args, Class<?>[] exceptionTypes) throws Throwable {
        try {
            return Primitive.unwrap(this.invokeImpl(args));
        } catch (TargetError e) {
            for (Class<?> exceptionType : exceptionTypes)
                if (exceptionType.isInstance(e.getTarget()))
                    throw e.getTarget();
            throw new RuntimeEvalError("Can't invoke lambda: Unexpected Exception: " + e.getTarget().getMessage(), expressionNode, null, e.getTarget());
        } catch (EvalError e) {
            throw new RuntimeEvalError("Can't invoke lambda: " + e.getMessage(), expressionNode, null, e);
        } catch (UtilEvalError e) {
            throw new RuntimeEvalError(e.toEvalError(expressionNode, null));
        }
    }

    public final char invokeChar(Object[] args, Class<?>[] exceptionTypes) throws Throwable {
        Object result = this.invoke(args, exceptionTypes);
        if (result instanceof Character) return ((Character) result).charValue();
        throw new RuntimeEvalError("Can't convert " + StringUtil.typeString(result) + " to char", expressionNode, null);
    }

    public final boolean invokeBoolean(Object[] args, Class<?>[] exceptionTypes) throws Throwable {
        Object result = this.invoke(args, exceptionTypes);
        if (result instanceof Boolean) return ((Boolean) result).booleanValue();
        throw new RuntimeEvalError("Can't convert " + StringUtil.typeString(result) + " to boolean", expressionNode, null);
    }

    public final byte invokeByte(Object[] args, Class<?>[] exceptionTypes) throws Throwable {
        Object result = this.invoke(args, exceptionTypes);
        if (result instanceof Number) return ((Number) result).byteValue();
        throw new RuntimeEvalError("Can't convert " + StringUtil.typeString(result) + " to byte", expressionNode, null);
    }

    public final short invokeShort(Object[] args, Class<?>[] exceptionTypes) throws Throwable {
        Object result = this.invoke(args, exceptionTypes);
        if (result instanceof Number) return ((Number) result).shortValue();
        throw new RuntimeEvalError("Can't convert " + StringUtil.typeString(result) + " to short", expressionNode, null);
    }

    public final int invokeInt(Object[] args, Class<?>[] exceptionTypes) throws Throwable {
        Object result = this.invoke(args, exceptionTypes);
        if (result instanceof Number) return ((Number) result).intValue();
        throw new RuntimeEvalError("Can't convert " + StringUtil.typeString(result) + " to int", expressionNode, null);
    }

    public final long invokeLong(Object[] args, Class<?>[] exceptionTypes) throws Throwable {
        Object result = this.invoke(args, exceptionTypes);
        if (result instanceof Number) return ((Number) result).longValue();
        throw new RuntimeEvalError("Can't convert " + StringUtil.typeString(result) + " to long", expressionNode, null);
    }

    public final float invokeFloat(Object[] args, Class<?>[] exceptionTypes) throws Throwable {
        Object result = this.invoke(args, exceptionTypes);
        if (result instanceof Number) return ((Number) result).floatValue();
        throw new RuntimeEvalError("Can't convert " + StringUtil.typeString(result) + " to float", expressionNode, null);
    }

    public final double invokeDouble(Object[] args, Class<?>[] exceptionTypes) throws Throwable {
        Object result = this.invoke(args, exceptionTypes);
        if (result instanceof Number) return ((Number) result).doubleValue();
        throw new RuntimeEvalError("Can't convert " + StringUtil.typeString(result) + " to double", expressionNode, null);
    }

    public final <T> T invokeObject(Object[] args, Class<?>[] exceptionTypes, Class<T> returnType) throws Throwable {
        Object result = this.invoke(args, exceptionTypes);
        if (result == null) return null;
        try {
            return (T) Types.castObject(result, returnType, Types.ASSIGNMENT);
        } catch (UtilEvalError e) {
            throw new RuntimeEvalError(e.toEvalError(expressionNode, null));
        }
    }

    protected abstract boolean isAssignable(Method to, int round);

    protected <T> T convertTo(Class<T> functionalInterface) throws UtilEvalError {
        if (!matchesFunctionalInterface(this.dummyType, functionalInterface, Types.BSH_ASSIGNABLE))
            throw new UtilEvalError("This BshLambda can't be converted to " + functionalInterface.getName());
        Class<T> _class = getClassForFI(functionalInterface, classManager);

        try {
            return (T) _class.getConstructors()[0].newInstance(this);
        } catch (Throwable e) {
            throw new UtilEvalError("Can't create a instance for the generate class for the BshLambda: " + e.getMessage(), e);
        }
    }

    private static class BshLambdaFromLambdaExpression extends BshLambda {
        private final NameSpace declaringNameSpace;
        private final Modifiers[] paramsModifiers;
        private final Class<?>[] paramsTypes;
        private final String[] paramsNames;
        private final Node bodyNode;
        private final Interpreter declaringInterpreter;

        public BshLambdaFromLambdaExpression(Node expressionNode, NameSpace declaringNameSpace, Modifiers[] paramsModifiers, Class<?>[] paramsTypes, String[] paramsNames, Node bodyNode, BshClassManager classManager, Interpreter declaringInterpreter) {
            super(expressionNode, classManager);
            this.declaringNameSpace = declaringNameSpace != null ? declaringNameSpace.toLambdaNameSpace() : null;
            this.paramsModifiers = paramsModifiers;
            this.paramsTypes = paramsTypes;
            this.paramsNames = paramsNames;
            this.bodyNode = bodyNode;
            this.declaringInterpreter = declaringInterpreter;

            if (paramsModifiers.length != paramsTypes.length || paramsTypes.length != paramsNames.length)
                throw new IllegalArgumentException("The length of 'paramsModifiers', 'paramsTypes' and 'paramsNames' can't be different!");
        }

        protected final Object invokeImpl(Object[] args) throws UtilEvalError, EvalError, TargetError {
            if (args.length != this.paramsTypes.length)
                throw new UtilEvalError("Wrong number of arguments!");
            NameSpace nameSpace = this.initNameSpace(args);
            CallStack callStack = new CallStack(nameSpace);
            Interpreter interpreter = null == this.declaringInterpreter
                    ? new Interpreter(nameSpace)
                    : new Interpreter(nameSpace, this.declaringInterpreter);
            interpreter.setStrictJava(false);

            try {
                if (this.bodyNode instanceof BSHBlock) {
                    Object result = this.bodyNode.eval(callStack, interpreter);
                    if (result instanceof ReturnControl) {
                        ReturnControl returnControl = (ReturnControl) result;
                        if (returnControl.kind == ReturnControl.RETURN)
                            return returnControl.value;
                    }
                    return null;
                }
                return this.bodyNode.eval(callStack, interpreter);
            } finally {
                interpreter.releaseParser(true);
            }
        }

        private NameSpace initNameSpace(Object[] args) throws UtilEvalError {
            NameSpace nameSpace = new NameSpace(this.declaringNameSpace, "LambdaExpression");
            nameSpace.isMethod = true;
            for (int i = 0; i < paramsNames.length; i++) {
                Class<?> paramType = this.paramsTypes[i];
                if (paramType != null)
                    nameSpace.setTypedVariable(this.paramsNames[i], paramType, args[i], this.paramsModifiers[i]);
                else
                    nameSpace.setVariable(this.paramsNames[i], args[i], false);
            }
            return nameSpace;
        }

        protected boolean isAssignable(Method to, int round) {
            Class<?>[] toParamsTypes = to.getParameterTypes();
            if (this.paramsTypes.length != toParamsTypes.length) return false;

            for (int i = 0; i < this.paramsTypes.length; i++) {
                if (this.paramsTypes[i] != null
                        && !Types.isAssignable(this.paramsTypes[i], toParamsTypes[i], round))
                    return false;
            }
            return true;
        }

    }

    private static class BshLambdaFromMethodReference extends BshLambda {
        private final Object thisArg;
        private final String methodName;
        private final Interpreter declaringInterpreter;

        public BshLambdaFromMethodReference(Node expressionNode, Object thisArg, String methodName, BshClassManager classManager, Interpreter declaringInterpreter) {
            super(expressionNode, classManager);
            this.thisArg = thisArg;
            this.methodName = methodName;
            this.declaringInterpreter = declaringInterpreter;
        }

        protected final Object invokeImpl(Object[] args) throws UtilEvalError, EvalError, TargetError {
            NameSpace nameSpace = new NameSpace("MethodReferenceLambda");
            Interpreter interpreter = null == this.declaringInterpreter
                    ? new Interpreter(nameSpace)
                    : new Interpreter(nameSpace, this.declaringInterpreter);
            interpreter.setStrictJava(false);
            CallStack callStack = new CallStack(nameSpace);
            try {
            if (thisArg instanceof ClassIdentifier || thisArg instanceof Class<?>) {
                    Class<?> _class = thisArg instanceof ClassIdentifier
                            ? ((ClassIdentifier) thisArg).clas : (Class<?>) thisArg;

                    if (methodName.equals("new")) {
                        if (_class.isArray()) {
                            if (args.length != 1)
                                throw new EvalError("Array constructor requires one length argument", expressionNode, null);
                            return Array.newInstance(_class.getComponentType(),
                                    ((Number) Primitive.unwrap(args[0])).intValue());
                        }
                        return Reflect.constructObject(_class, args);
                    }

                    try {

                        return Reflect.invokeStaticMethod(nameSpace.getClassManager(), _class, methodName, args, expressionNode);
                    } catch (Exception e) {

                        if (args.length > 0 && args[0] != null) {
                            Object instance = Primitive.unwrap(args[0]);

                            if (_class.isInstance(instance) || _class.isAssignableFrom(instance.getClass())) {
                                Object[] newArgs = new Object[args.length - 1];
                                System.arraycopy(args, 1, newArgs, 0, newArgs.length);
                                return Reflect.invokeObjectMethod(instance, methodName, newArgs, interpreter, callStack, expressionNode);
                            }
                        }
                        throw e;
                    }
                }

                return Reflect.invokeObjectMethod(this.thisArg, methodName, args, interpreter, callStack, expressionNode);
            } catch (InvocationTargetException e) {
                throw new TargetError(e.getTargetException(), expressionNode, null);
            } finally {
                interpreter.releaseParser(true);
            }
        }

        protected boolean isAssignable(Method to, int round) {

            if (this.thisArg instanceof This) {
                NameSpace ns = ((This) this.thisArg).getNameSpace();
                int targetParamCount = to.getParameterCount();

                while (ns != null) {
                    for (BshMethod m : ns.getMethods()) {

                        if (m.getName().equals(this.methodName)
                                && m.getParameterTypes().length == targetParamCount) {
                            return true;
                        }
                    }
                    ns = ns.getParent();
                }

                return false;
            }

            boolean staticRef = this.thisArg instanceof ClassIdentifier || this.thisArg instanceof Class<?>;
            Class<?> _class = staticRef
                    ? (this.thisArg instanceof ClassIdentifier ? ((ClassIdentifier) this.thisArg).clas : (Class<?>) this.thisArg)
                    : this.thisArg.getClass();

            if (staticRef && this.methodName.equals("new")) {
                Class<?>[] targetParams = to.getParameterTypes();
                if (_class.isArray())
                    return targetParams.length == 1
                            && Types.isAssignable(int.class, targetParams[0], round);
                for (Constructor<?> constructor : _class.getConstructors()) {
                    if (parametersFit(constructor.getParameterTypes(), constructor.isVarArgs(),
                            targetParams, 0, round))
                        return true;
                }
                return false;
            }

            Class<?>[] targetParams = to.getParameterTypes();
            for (Method method : _class.getMethods()) {
                if (!this.methodName.equals(method.getName())) continue;

                boolean isStaticMethod = Reflect.isStatic(method);
                Class<?>[] methodParams = method.getParameterTypes();
                boolean returnFits = to.getReturnType() == void.class
                        || Types.isAssignable(method.getReturnType(), to.getReturnType(), round);

                if (isStaticMethod == staticRef) {
                    if (parametersFit(methodParams, method.isVarArgs(), targetParams, 0, round)
                            && returnFits) {
                        return true;
                    }
                }

                if (staticRef && !isStaticMethod) {
                    if (targetParams.length >= 1) {

                        if (Types.isAssignable(_class, targetParams[0], round)) {
                            if (parametersFit(methodParams, method.isVarArgs(), targetParams, 1, round)
                                    && returnFits) {
                                return true;
                            }
                        }
                    }
                }
            }
            return false;
        }

        private static boolean parametersFit(Class<?>[] methodParams, boolean varargs,
                Class<?>[] targetParams, int targetOffset, int round) {
            int provided = targetParams.length - targetOffset;
            if (!varargs) {
                if (provided != methodParams.length) return false;
                for (int i = 0; i < methodParams.length; i++)
                    if (!Types.isAssignable(methodParams[i], targetParams[targetOffset + i], round))
                        return false;
                return true;
            }
            int fixedCount = methodParams.length - 1;
            if (provided < fixedCount) return false;
            for (int i = 0; i < fixedCount; i++)
                if (!Types.isAssignable(methodParams[i], targetParams[targetOffset + i], round))
                    return false;
            Class<?> componentType = methodParams[fixedCount].getComponentType();
            for (int i = fixedCount; i < provided; i++)
                if (!Types.isAssignable(componentType, targetParams[targetOffset + i], round))
                    return false;
            return true;
        }
    }

    private static class WrapperGenerator {

        private static String[] getInternalNames(Class<?>[] types) {
            final String[] internalNames = new String[types.length];
            for (int i = 0; i < types.length; i++)
                internalNames[i] = Type.getInternalName(types[i]);
            return internalNames;
        }

        protected static <T> Class<T> generateClass(Class<T> functionalInterface, BshClassManager classManager) {

            String fiName = functionalInterface.getName();
            String packageName = "";
            int lastDot = fiName.lastIndexOf('.');
            if (lastDot != -1) {
                packageName = fiName.substring(0, lastDot + 1);
            }
            if (packageName.startsWith("java.") || packageName.startsWith("javax.")
                    || packageName.startsWith("jdk.") || packageName.startsWith("sun.")) {
                packageName = "bsh.";
            }

            final String encodedFIName = Base64.getEncoder().encodeToString(fiName.getBytes())
                    .replace('=', '_').replace('+', '_').replace('/', '_');

            final String className = packageName + "BshLambdaGenerated" + encodedFIName;

            byte[] bytes = WrapperGenerator.generateClassBytes(className.replace(".", "/"), functionalInterface);
            return (Class<T>) classManager.defineClass(className, bytes);
        }

        private static byte[] generateClassBytes(String className, Class<?> functionalInterface) {
            ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);

            final String[] interfacesPrimitiveNames = {Type.getInternalName(functionalInterface)};
            final String superPrimitiveName = "java/lang/Object";
            cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, className, null, superPrimitiveName, interfacesPrimitiveNames);

            FieldVisitor fieldVisitor = cw.visitField(Opcodes.ACC_PRIVATE, "bshLambda", Type.getDescriptor(BshLambda.class), null, null);
            fieldVisitor.visitEnd();

            WrapperGenerator.writeConstructor(cw, className);

            Method method = methodFromFI(functionalInterface);
            WrapperGenerator.writeMethod(cw, className, method);

            cw.visitEnd();
            return cw.toByteArray();
        }

        private static void writeConstructor(ClassWriter cw, String className) {

            final String constructorDescriptor = Type.getMethodDescriptor(Type.getType(void.class), Type.getType(BshLambda.class));
            MethodVisitor constructor = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", constructorDescriptor, null, null);
            constructor.visitCode();

            constructor.visitVarInsn(Opcodes.ALOAD, 0);
            constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);

            constructor.visitVarInsn(Opcodes.ALOAD, 0);
            constructor.visitVarInsn(Opcodes.ALOAD, 1);
            constructor.visitFieldInsn(Opcodes.PUTFIELD, className, "bshLambda", Type.getDescriptor(BshLambda.class));

            constructor.visitInsn(Opcodes.RETURN);
            constructor.visitMaxs(0, 0);
            constructor.visitEnd();
        }

        private static void writeMethod(ClassWriter cw, String className, Method method) {
            final String BSH_LAMBDA_NAME = Type.getInternalName(BshLambda.class);
            final Parameter[] params = method.getParameters();
            final Class<?>[] exceptionTypes = method.getExceptionTypes();

            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, method.getName(), Type.getMethodDescriptor(method), null, getInternalNames(exceptionTypes));
            mv.visitCode();

            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitFieldInsn(Opcodes.GETFIELD, className, "bshLambda", Type.getDescriptor(BshLambda.class));

            mv.visitLdcInsn(params.length);
            mv.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");

            int paramLocalVarIndex = 1;
            for (int paramIndex = 0; paramIndex < params.length; paramIndex++) {
                Class<?> paramType = params[paramIndex].getType();
                mv.visitInsn(Opcodes.DUP);
                mv.visitLdcInsn(paramIndex);
                if (paramType == char.class) {

                    mv.visitVarInsn(Opcodes.ILOAD, paramLocalVarIndex);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Character", "valueOf", "(C)Ljava/lang/Character;", false);
                } else if (paramType == boolean.class) {

                    mv.visitVarInsn(Opcodes.ILOAD, paramLocalVarIndex);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Boolean", "valueOf", "(Z)Ljava/lang/Boolean;", false);
                } else if (paramType == byte.class) {

                    mv.visitVarInsn(Opcodes.ILOAD, paramLocalVarIndex);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Byte", "valueOf", "(B)Ljava/lang/Byte;", false);
                } else if (paramType == short.class) {

                    mv.visitVarInsn(Opcodes.ILOAD, paramLocalVarIndex);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Short", "valueOf", "(S)Ljava/lang/Short;", false);
                } else if (paramType == int.class) {

                    mv.visitVarInsn(Opcodes.ILOAD, paramLocalVarIndex);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false);
                } else if (paramType == long.class) {

                    mv.visitVarInsn(Opcodes.LLOAD, paramLocalVarIndex);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Long", "valueOf", "(J)Ljava/lang/Long;", false);
                } else if (paramType == float.class) {

                    mv.visitVarInsn(Opcodes.FLOAD, paramLocalVarIndex);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Float", "valueOf", "(F)Ljava/lang/Float;", false);
                } else if (paramType == double.class) {

                    mv.visitVarInsn(Opcodes.DLOAD, paramLocalVarIndex);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Double", "valueOf", "(D)Ljava/lang/Double;", false);
                } else {

                    mv.visitVarInsn(Opcodes.ALOAD, paramLocalVarIndex);
                }
                mv.visitInsn(Opcodes.AASTORE);

                paramLocalVarIndex += paramType == long.class || paramType == double.class ? 2 : 1;
            }

            mv.visitLdcInsn(exceptionTypes.length);
            mv.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Class");
            for (int i = 0; i < exceptionTypes.length; i++) {
                Class<?> exceptionType = exceptionTypes[i];
                mv.visitInsn(Opcodes.DUP);
                mv.visitLdcInsn(i);
                mv.visitLdcInsn(Type.getType(exceptionType));
                mv.visitInsn(Opcodes.AASTORE);
            }

            final Class<?> returnType = method.getReturnType();
            if (returnType == void.class) {
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invoke", "([Ljava/lang/Object;[Ljava/lang/Class;)Ljava/lang/Object;", false);
                mv.visitInsn(Opcodes.POP);
                mv.visitInsn(Opcodes.RETURN);
            } else if (returnType == boolean.class) {
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invokeBoolean", "([Ljava/lang/Object;[Ljava/lang/Class;)Z", false);
                mv.visitInsn(Opcodes.IRETURN);
            } else if (returnType == char.class) {
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invokeChar", "([Ljava/lang/Object;[Ljava/lang/Class;)C", false);
                mv.visitInsn(Opcodes.IRETURN);
            } else if (returnType == byte.class) {
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invokeByte", "([Ljava/lang/Object;[Ljava/lang/Class;)B", false);
                mv.visitInsn(Opcodes.IRETURN);
            } else if (returnType == short.class) {
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invokeShort", "([Ljava/lang/Object;[Ljava/lang/Class;)S", false);
                mv.visitInsn(Opcodes.IRETURN);
            } else if (returnType == int.class) {
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invokeInt", "([Ljava/lang/Object;[Ljava/lang/Class;)I", false);
                mv.visitInsn(Opcodes.IRETURN);
            } else if (returnType == long.class) {
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invokeLong", "([Ljava/lang/Object;[Ljava/lang/Class;)J", false);
                mv.visitInsn(Opcodes.LRETURN);
            } else if (returnType == float.class) {
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invokeFloat", "([Ljava/lang/Object;[Ljava/lang/Class;)F", false);
                mv.visitInsn(Opcodes.FRETURN);
            } else if (returnType == double.class) {
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invokeDouble", "([Ljava/lang/Object;[Ljava/lang/Class;)D", false);
                mv.visitInsn(Opcodes.DRETURN);
            } else {
                mv.visitLdcInsn(Type.getType(returnType));
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BSH_LAMBDA_NAME, "invokeObject", "([Ljava/lang/Object;[Ljava/lang/Class;Ljava/lang/Class;)Ljava/lang/Object;", false);
                if (!returnType.equals(Object.class)) {
                    mv.visitTypeInsn(Opcodes.CHECKCAST, Type.getInternalName(returnType));
                }
                mv.visitInsn(Opcodes.ARETURN);
            }

            mv.visitMaxs(0, 0);
            mv.visitEnd();
        }

    }
}
