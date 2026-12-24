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

import java.util.HashSet;
import java.util.Set;

class BSHLambdaExpression extends SimpleNode
{
    public static final String UNTYPED_SINGLE_PARAM = null;
    public String paramName = UNTYPED_SINGLE_PARAM;

    BSHLambdaExpression(int id) { super(id); }

    @Override
    public Object eval(CallStack callstack, Interpreter interpreter) throws EvalError {
        String[] paramNames;
        Class<?>[] paramTypes;
        Modifiers[] paramModifiers;
        Node bodyNode;

        if (paramName != null) {
            paramNames = new String[] { paramName };
            paramTypes = new Class<?>[] { null };
            paramModifiers = new Modifiers[] { new Modifiers(Modifiers.PARAMETER) };
            bodyNode = (Node) jjtGetChild(0);
        } else {
            BSHFormalParameters params = (BSHFormalParameters) jjtGetChild(0);
            paramNames = params.getParamNames();
            paramTypes = (Class<?>[]) params.eval(callstack, interpreter);
            paramModifiers = params.getParamModifiers();
            bodyNode = (Node) jjtGetChild(1);
            validateParameterList(params, paramNames, paramTypes, callstack);
        }

        return BshLambda.fromLambdaExpression(this, callstack.top(),
            paramModifiers, paramTypes, paramNames, bodyNode, interpreter.getClassManager(), interpreter);
    }

    private void validateParameterList(BSHFormalParameters params, String[] paramNames,
            Class<?>[] paramTypes, CallStack callstack) throws EvalException {
        boolean anyTyped = false, anyUntyped = false;
        for (Class<?> type : paramTypes)
            if (type != null) anyTyped = true; else anyUntyped = true;
        if (anyTyped && anyUntyped)
            throw new EvalException(
                "A lambda's parameters must be either all typed or all untyped", this, callstack);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < paramNames.length; i++) {
            if (!seen.add(paramNames[i]))
                throw new EvalException(
                    "Duplicate lambda parameter name: " + paramNames[i], this, callstack);
            if (paramTypes[i] == null && ((BSHFormalParameter) params.jjtGetChild(i)).annotated)
                throw new EvalException(
                    "An inferred lambda parameter cannot be annotated: " + paramNames[i], this, callstack);
        }
    }

    static Node unwrap(Node node) {
        while (node.jjtGetNumChildren() == 1 && (node instanceof BSHPrimaryExpression
                || node instanceof BSHAssignment && ((BSHAssignment) node).operator == null))
            node = node.jjtGetChild(0);
        return node;
    }
}
