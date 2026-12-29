/*****************************************************************************
 * Licensed to the Apache Software Foundation (ASF) under one                *
 * or more contributor license agreements.  See the NOTICE file              *
 * distributed with this work for additional information                     *
 * regarding copyright ownership.  The ASF licenses this file                *
 * to you under the Apache License, Version 2.0 (the                         *
 * "License"); you may not use this file except in compliance                *
 * with the License.  You may obtain a copy of the License at                *
 *                                                                           *
 *     http://www.apache.org/licenses/LICENSE-2.0                            *
 *                                                                           *
 * Unless required by applicable law or agreed to in writing,                *
 * software distributed under the License is distributed on an               *
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY                    *
 * KIND, either express or implied.  See the License for the                 *
 * specific language governing permissions and limitations                   *
 * under the License.                                                        *
 *                                                                           *
 *                                                                           *
 * This file is part of the BeanShell Java Scripting distribution.           *
 * Documentation and updates may be found at http://www.beanshell.org/       *
 * Patrick Niemeyer (pat@pat.net)                                            *
 * Author of Learning Java, O'Reilly & Associates                            *
 *                                                                           *
 *****************************************************************************/

package bsh;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.lang.FunctionalInterface;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.AbstractMap.SimpleEntry;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Locale;

class Types {
    static boolean isObjectMethod(Method m) {
        String name = m.getName();
        int paramCount = m.getParameterCount();
        if (paramCount == 0) return name.equals("hashCode") || name.equals("toString");
        if (paramCount == 1)
            return name.equals("equals") && m.getParameterTypes()[0] == Object.class;
        return false;
    }

    public static boolean isFunctionalInterface(Class<?> clas) {
        if (clas == null || !clas.isInterface()) return false;
        if (clas.getAnnotation(FunctionalInterface.class) != null) return true;
        int abstractCount = 0;
        for (Method m : clas.getMethods()) {
            if (Modifier.isAbstract(m.getModifiers())
                    && !isObjectMethod(m)
                    && !m.isBridge()
                    && !m.isSynthetic()) {
                abstractCount++;
            }
        }
        return abstractCount == 1;
    }

    static class MapEntry extends SimpleEntry<Object, Object> {
        private static final long serialVersionUID = 1L;
        public MapEntry(Object key, Object value) {
            super(key, value);
        }
    }

    static final int CAST=0, ASSIGNMENT=1;

    private static final Map<Class<?>, Integer> NUMBER_ORDER
        = Collections.unmodifiableMap(new HashMap<Class<?>, Integer>() {
            private static final long serialVersionUID = 1L;
        {
            put(Byte.TYPE, 0);
            put(Byte.class, 1);
            put(Short.TYPE, 2);
            put(Short.class, 3);
            put(Character.TYPE, 4);
            put(Character.class, 5);
            put(Integer.TYPE, 6);
            put(Integer.class, 7);
            put(Long.TYPE, 8);
            put(Long.class, 9);
            put(Float.TYPE, 10);
            put(Float.class, 11);
            put(Double.TYPE, 12);
            put(Double.class, 13);
            put(BigInteger.class, 14);
            put(BigDecimal.class, 15);
        }
    });

    public static class Suffix {
        private static final Map<String, Class<?>> m
            = Collections.unmodifiableMap(new HashMap<String, Class<?>>() {
                private static final long serialVersionUID = 1L;
            {
                put("O", Byte.TYPE);
                put("S", Short.TYPE);
                put("I", Integer.TYPE);
                put("L", Long.TYPE);
                put("W", BigInteger.class);
                put("w", BigDecimal.class);
                put("d", Double.TYPE);
                put("f", Float.TYPE);
            }
        });

        private static String toUpperKey(Character key) {
            return key.toString().toUpperCase(Locale.ROOT);
        }

        private static String toLowerKey(Character key) {
            return key.toString().toLowerCase(Locale.ROOT);
        }

        public static boolean isIntegral(Character key) {
            return m.containsKey(toUpperKey(key));
        }
        public static Class<?> getIntegralType(Character key) {
            return m.get(toUpperKey(key));
        }
        public static boolean isFloatingPoint(Character key) {
            return m.containsKey(toLowerKey(key));
        }
        public static Class<?> getFloatingPointType(Character key) {
            return m.get(toLowerKey(key));
        }
    };

    static final int
        JAVA_BASE_ASSIGNABLE = 1,
        JAVA_BOX_TYPES_ASSIGABLE = 2,
        JAVA_VARARGS_ASSIGNABLE = 3,
        BSH_ASSIGNABLE = 4;

    static final int
        FIRST_ROUND_ASSIGNABLE = JAVA_BASE_ASSIGNABLE,
        LAST_ROUND_ASSIGNABLE = BSH_ASSIGNABLE;

    static Primitive VALID_CAST = new Primitive(1);
    static Primitive INVALID_CAST = new Primitive(-1);

    public static Class<?>[] getTypes( Object[] args )
    {
        if ( args == null || args.length == 0 )
            return Reflect.ZERO_TYPES;

        Class<?>[] types = new Class[ args.length ];

        for( int i=0; i < args.length; i++ )
            types[i] = getArgumentType(args[i]);

        return types;
    }

    static Class<?> getArgumentType( Object arg ) {
        return getType(arg);
    }

    public static Class<?> getType( Object arg ) {
        return getType(arg, false);
    }

    public static Class<?> getType( boolean arg ) { return Boolean.TYPE; }
    public static Class<?> getType( byte arg ) { return Byte.TYPE; }
    public static Class<?> getType( char arg ) { return Character.TYPE; }
    public static Class<?> getType( int arg ) { return Integer.TYPE; }
    public static Class<?> getType( long arg ) { return Long.TYPE; }
    public static Class<?> getType( short arg ) { return Short.TYPE; }
    public static Class<?> getType( double arg ) { return Double.TYPE; }
    public static Class<?> getType( float arg ) { return Float.TYPE; }

    public static Class<?> getType( Object arg, boolean boxed ) {
        if ( null == arg || Primitive.NULL == arg )
            return null;
        if ( arg instanceof Primitive && !boxed )
            return ((Primitive) arg).getType();
        if ( arg instanceof BshLambda )
            return ((BshLambda) arg).dummyType;
        return Primitive.unwrap(arg).getClass();
    }

    static boolean isAssignable( Class<?> from, Class<?> to, int round ) {
        if ( to != null && to.isInterface() && from != null && from.isInterface()
                && BshLambda.isAssignable(from, to, round) )
            return true;
        switch ( round ) {
            case JAVA_BASE_ASSIGNABLE:
                return isJavaBaseAssignable(to, from);
            case JAVA_BOX_TYPES_ASSIGABLE:
                return isJavaBoxTypesAssignable(to, from);
            case BSH_ASSIGNABLE:
                return isBshAssignable(to, from);
            case JAVA_VARARGS_ASSIGNABLE:
                return false;
            default:
                throw new InterpreterError("bad case");
        }
    }

    static boolean isSignatureAssignable( Class<?>[] from, Class<?>[] to, int round )
    {
        if ( round != JAVA_VARARGS_ASSIGNABLE && from.length != to.length )
            return false;
        for ( int i=0; i<from.length; i++ )
            if ( !isAssignable(from[i], to[i], round) )
                return false;
        return true;
    }

    static boolean areSignaturesEqual(Class<?>[] from, Class<?>[] to)
    {
        if (from.length != to.length)
            return false;

        for (int i = 0; i < from.length; i++)
            if (from[i] != to[i])
                return false;

        return true;
    }

    private static boolean isSignatureVarargsAssignable(
        Class<?>[] from, Class<?>[] to )
    {
        if ( to.length == 0 || to.length > from.length + 1 )
            return false;

        int last = to.length - 1;
        if ( to[last] == null || !to[last].isArray() )
            return false;

        if ( from.length == to.length
                && from[last] != null
                && from[last].isArray()
                && !isJavaAssignable(to[last].getComponentType(),
                        from[last].getComponentType()) )
            return false;

        if ( from.length >= to.length
                && from[last] != null
                && !from[last].isArray() )
            for ( int i = last; i < from.length; i++ )
                if ( !isJavaAssignable(to[last].getComponentType(), from[i]) )
                    return false;

        for ( int i = 0; i < last; i++ )
            if ( !isJavaAssignable(to[i], from[i]) )
                return false;

        return true;
    }

    static boolean isJavaAssignable( Class<?> lhsType, Class<?> rhsType ) {
        return isJavaBaseAssignable( lhsType, rhsType )
            || isJavaBoxTypesAssignable( lhsType, rhsType );
    }

    public static boolean isJavaBaseAssignable( Class<?> lhsType, Class<?> rhsType )
    {
        if ( lhsType == null )
            return false;

        if ( rhsType == null )
            return lhsType == String.class;

        if ( lhsType.isPrimitive() && rhsType.isPrimitive() ) {
            if ( lhsType == rhsType )
                return true;

            return isWideningPrimitiveConversion( rhsType, lhsType );
        }

        else if ((lhsType == BigInteger.class||lhsType == BigDecimal.class) && Types.isNumeric(rhsType))
            return true;
        else if ( lhsType.isAssignableFrom(rhsType) )
            return true;

        return false;
    }

    static boolean isJavaBoxTypesAssignable(
        Class<?> lhsType, Class<?> rhsType )
    {
        if ( lhsType == null )
            return false;

        if ( lhsType == Object.class )
            return true;

        if (rhsType == null)
            return !lhsType.isPrimitive();

        if ( lhsType == Number.class
            && rhsType != Character.TYPE
            && rhsType != Boolean.TYPE
        )
            return true;

        if ( Primitive.wrapperMap.get( lhsType ) == rhsType )
            return true;

        if ( isUnboxThenWidenAssignable( lhsType, rhsType ) )
            return true;

        return isJavaBaseAssignable(lhsType, rhsType);
    }

    private static boolean isUnboxThenWidenAssignable( Class<?> lhsType, Class<?> rhsType ) {
        if ( !lhsType.isPrimitive() )
            return false;
        Class<?> unboxed = Primitive.wrapperMap.get( rhsType );
        if ( unboxed == null || !unboxed.isPrimitive() )
            return false;
        return isWideningPrimitiveConversion( unboxed, lhsType );
    }

    private static boolean isWideningPrimitiveConversion( Class<?> from, Class<?> to ) {
        if ( from == Byte.TYPE )
            return to == Short.TYPE || to == Integer.TYPE || to == Long.TYPE
                || to == Float.TYPE || to == Double.TYPE;
        if ( from == Short.TYPE || from == Character.TYPE )
            return to == Integer.TYPE || to == Long.TYPE
                || to == Float.TYPE || to == Double.TYPE;
        if ( from == Integer.TYPE )
            return to == Long.TYPE || to == Float.TYPE || to == Double.TYPE;
        if ( from == Long.TYPE )
            return to == Float.TYPE || to == Double.TYPE;
        if ( from == Float.TYPE )
            return to == Double.TYPE;
        return false;
    }

    static boolean isBshAssignable( Class<?> toType, Class<?> fromType )
    {
        try {
            return castObject(
                toType, fromType, null,
                ASSIGNMENT, true
            ) == VALID_CAST;
        } catch ( UtilEvalError e ) {
            throw new InterpreterError("err in cast check: "+e, e);
        }
    }

    public static Class<?> arrayElementType(Class<?> arrType) {
        if ( null == arrType )
            return null;
        while ( arrType.isArray() )
            arrType = arrType.getComponentType();
        return arrType;
    }

    public static int arrayDimensions(Class<?> arrType) {
        if ( null == arrType || !arrType.isArray() )
            return 0;
        return arrType.getName().lastIndexOf('[') + 1;
    }

    public static Class<?> getCommonType(Class<?> common, Class<?> compare) {
        if ( null == common )
            return compare;
        if ( null == compare || common.isAssignableFrom(compare) )
            return common;

        if ( NUMBER_ORDER.containsKey(common)
                && NUMBER_ORDER.containsKey(compare) )
            if ( NUMBER_ORDER.get(common) >= NUMBER_ORDER.get(compare) )
                return common;
            else
                return compare;

        Class<?> supr = common;
        while ( null != (supr = supr.getSuperclass()) && Object.class != supr )
            if ( supr.isAssignableFrom(compare) )
                return supr;

        return Object.class;
    }

    public static Object castObject(
        Object fromValue, Class<?> toType, int operation )
        throws UtilEvalError
    {
        if ( fromValue == null ) {
            if ( operation == Types.CAST )
                if ( !toType.isPrimitive() )
                    return Primitive.NULL;
                else
                    throw castError( "primitive type " + toType.getSimpleName(),
                        "null value", operation );

            throw new InterpreterError(
                    "Cast error: null fromValue for toType: "
                    + toType.getSimpleName());
        }

        Class<?> fromType = getType(fromValue);

        return castObject(
            toType, fromType, fromValue, operation, false );
    }

    public static Object castObject( Class<?> toType, Class<?> fromType, Object fromValue,
            int operation, boolean checkOnly ) throws UtilEvalError {
        if ( toType == null || toType == fromType )
            return checkOnly ? VALID_CAST :
                fromValue;

        if ( null != fromType && fromType.isArray() )
            if ( operation == Types.CAST
                    || Collection.class.isAssignableFrom(toType) )
                return checkOnly ? VALID_CAST : BshArray.castArray(
                        toType, fromType, fromValue );

        if ( toType.isPrimitive() ) {
            if ( fromType == Void.TYPE || fromType == null || fromType.isPrimitive() ) {
                if (!Primitive.class.isInstance(fromValue))
                    fromValue = Primitive.wrap(fromValue, fromType);

                return Primitive.castPrimitive( toType, fromType, (Primitive) fromValue,
                    checkOnly, operation );
            } else {
                if ((Types.isNumeric(fromType) && Types.isNumeric(toType))
                        || (fromType == Boolean.class && toType == Boolean.TYPE)) {
                    if (checkOnly)
                        return VALID_CAST;
                    else
                        return Primitive.wrap(
                            Primitive.castWrapper(toType, fromValue), toType);
                } else {
                    if ( checkOnly )
                        return INVALID_CAST;
                    else
                        throw castError(toType, fromType, fromValue, operation);
                }
            }
        }

        if ( fromType == Void.TYPE || fromType == null || fromType.isPrimitive() ) {
            if ( Primitive.isWrapperType( toType ) && fromType != Void.TYPE && fromType != null ) {
                if ( (toType == Boolean.class) != (fromType == Boolean.TYPE) ) {
                    if ( checkOnly )
                        return INVALID_CAST;
                    throw castError(toType, fromType, fromValue, operation);
                }

                return checkOnly ? VALID_CAST :
                    Primitive.castWrapper(Primitive.unboxType(toType), fromValue);
            }

            if ( toType == Object.class && fromType != Void.TYPE && fromType != null ) {
                return checkOnly ? VALID_CAST : Primitive.unwrap(fromValue);
            }

            if (fromType != null && !fromType.isPrimitive() &&
                toType.isAssignableFrom( fromType ))
                return fromValue;

            return Primitive.castPrimitive(
                toType, fromType, (Primitive)fromValue, checkOnly, operation );
        }

        if ( toType.isInterface() && fromValue != null ) {
            if ( fromValue instanceof BshLambda ) {
                if ( Types.isFunctionalInterface(toType) )
                    return ((BshLambda) fromValue).convertTo(toType);
            } else if ( fromValue.getClass().getName().contains("BshLambdaGenerated")
                    && Types.isFunctionalInterface(toType) )
                return fromValue;
        }

        if ( toType.isAssignableFrom( fromType ) )
            return checkOnly ? VALID_CAST
                : Reflect.isGeneratedClass(toType) && !toType.isInterface()
                    && !Proxy.isProxyClass(fromType)
                ? Reflect.getClassInstanceThis(fromValue, toType)
                : fromValue;

        if (This.class.isInstance(fromValue)
                && ((This)fromValue).getNameSpace().classStatic == toType)
            return checkOnly ? VALID_CAST : fromValue;

        if ( toType.isInterface() && bsh.This.class.isAssignableFrom( fromType ) )
            return checkOnly ? VALID_CAST :
                ((bsh.This)fromValue).getInterface( toType );

        if ( Primitive.isWrapperType( toType ) && Types.isNumeric( toType )
            && Primitive.isWrapperType( fromType ) && Types.isNumeric( fromType ) )
            return checkOnly ? VALID_CAST :
                Primitive.castWrapper( toType, fromValue );

        if ( checkOnly )
            return INVALID_CAST;
        else
            throw castError(toType, fromType, fromValue, operation);
    }

    static UtilEvalError castError(Class<?> lhsType, Class<?> rhsType, Object value, int operation) {
        return castError(
            StringUtil.typeString(lhsType),
            StringUtil.typeString(rhsType), value, operation);
    }

    static UtilEvalError castError(String lhs, String rhs, int operation) {
        return castError(lhs, rhs, null, operation);
    }

    static UtilEvalError castError(String lhs, String rhs, Object value, int operation) {
        Exception cce = new ClassCastException(
            (operation == ASSIGNMENT ? "Cannot assign " : "Cannot cast ")
            + rhs + (null == value ? "" : " with value \""+value+"\"") + " to " + lhs );
        return new UtilTargetError( cce );
    }

    public static String getBaseName(String className) {
        int i = className.lastIndexOf("$");
        if (i == -1)
            return className;

        return className.substring(i + 1);
    }

    public static boolean isPrimitive(Class<?> type) {
        return type.isPrimitive() || type == BigInteger.class || type == BigDecimal.class;
    }

    public static boolean isNumeric(Object value) {
        return value instanceof Number || value instanceof Character;
    }

    public static boolean isNumeric(Class<?> type) {
        return Number.class.isAssignableFrom(
            type.isPrimitive() ? Primitive.boxType(type) : type)
            || Character.class.isAssignableFrom(
                type.isPrimitive() ? Primitive.boxType(type) : type);
    }

    public static boolean isFloatingpoint(Object number) {
        return number instanceof Float || number instanceof Double
                || number instanceof BigDecimal;
    }

    public static boolean isPropertyTypeMap(Object obj) {
        return obj instanceof Map;
    }

    public static boolean isPropertyTypeMap(Class<?> clas) {
        return Map.class.isAssignableFrom(clas);
    }

    public static boolean isPropertyTypeEntry(Object obj) {
        return obj instanceof Entry;
    }

    public static boolean isPropertyTypeEntry(Class<?> clas) {
        return Entry.class.isAssignableFrom(clas);
    }

    public static boolean isPropertyTypeEntryList(Class<?> clas) {
        return clas.isArray()
                && isPropertyTypeEntry(clas.getComponentType());
    }

    public static boolean isPropertyType(Class<?> clas) {
        return isPropertyTypeMap(clas)
                || isPropertyTypeEntry(clas)
                || isPropertyTypeEntryList(clas);
    }

    public static boolean isCollectionType(Class<?> clas) {
        return Collection.class.isAssignableFrom(clas)
            || Map.class.isAssignableFrom(clas)
            || Entry.class.isAssignableFrom(clas);
    }

}
