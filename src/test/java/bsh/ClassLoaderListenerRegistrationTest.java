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
/****************************************************************************/

package bsh;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Map;

import org.junit.Test;
import org.junit.runner.RunWith;

import bsh.classpath.ClassManagerImpl;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

@RunWith(FilteredTestRunner.class)
public class ClassLoaderListenerRegistrationTest {

    @Test
    public void blockNamespaceRegistersListenerOnceItCachesClass() throws Exception {
        Interpreter interpreter = new Interpreter();
        NameSpace global = interpreter.getNameSpace();
        NameSpace block = BlockNameSpace.getInstance(global, 1);

        assertFalse(listenerRegistered(block));

        Name name = block.getNameResolver("java.util.ArrayList");
        assertSame(ArrayList.class, name.toClass());

        assertTrue(listenerRegistered(block));
        assertTrue(names(block).containsKey("java.util.ArrayList"));

        ((ClassManagerImpl) global.getClassManager()).reset();

        assertTrue(names(block).isEmpty());
        assertSame(ArrayList.class, block.getNameResolver("java.util.ArrayList").toClass());
    }

    @Test
    public void blockNamespaceWithoutCachedClassDoesNotRegisterListener() throws Exception {
        Interpreter interpreter = new Interpreter();
        NameSpace block = BlockNameSpace.getInstance(interpreter.getNameSpace(), 2);

        block.setVariable("value", Integer.valueOf(1), false);
        block.importClass("java.util.ArrayList");

        assertFalse(listenerRegistered(block));
    }

    private static boolean listenerRegistered(NameSpace namespace) throws Exception {
        Field field = NameSpace.class.getDeclaredField("classLoaderListenerRegistered");
        field.setAccessible(true);
        return field.getBoolean(namespace);
    }

    private static Map<String, Name> names(NameSpace namespace) throws Exception {
        Field field = NameSpace.class.getDeclaredField("names");
        field.setAccessible(true);
        return (Map<String, Name>) field.get(namespace);
    }
}
