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
 ****************************************************************************/

package bsh;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(FilteredTestRunner.class)
public class FieldLookupWithoutExceptionTest {

    public static class Target {
        public int value = 5;
        public static int staticValue = 9;
    }

    @Test
    public void missing_field_returns_null_without_throwing() throws Exception {
        assertNull(Reflect.resolveJavaField(Target.class, "missingField", false));
        assertNull(Reflect.resolveJavaField(Target.class, "missingField", true));
    }

    @Test
    public void existing_fields_resolve_with_static_only_rules() throws Exception {
        Invocable instanceField = Reflect.resolveJavaField(Target.class, "value", false);
        assertNotNull(instanceField);
        assertEquals("value", instanceField.getName());

        Invocable staticField = Reflect.resolveJavaField(Target.class, "staticValue", true);
        assertNotNull(staticField);
        assertTrue(staticField.isStatic());

    }

    @Test
    public void static_only_instance_field_still_fails_loudly() throws Exception {
        try {
            Reflect.resolveJavaField(Target.class, "value", true);
            fail("expected UtilEvalError for instance field in static context");
        } catch (UtilEvalError expected) {
            assertTrue(expected.getMessage().contains("value"));
        }

        try {
            Reflect.resolveExpectedJavaField(Target.class, "value", true);
            fail("expected UtilEvalError for instance field in static context");
        } catch (UtilEvalError expected) {
            assertTrue(expected.getMessage().contains("value"));
        }
    }

    @Test
    public void expected_lookup_still_throws_reflect_error() throws Exception {
        try {
            Reflect.resolveExpectedJavaField(Target.class, "missingField", false);
            fail("expected ReflectError");
        } catch (ReflectError expected) {
            assertTrue(expected.getMessage().contains("missingField"));
        } catch (UtilEvalError e) {
            fail("unexpected UtilEvalError: " + e);
        }

        assertNotNull(Reflect.resolveExpectedJavaField(Target.class, "staticValue", true));
    }

    @Test
    public void imported_object_fields_and_outer_variables_still_resolve() throws Exception {
        Interpreter interpreter = new Interpreter();
        interpreter.set("t", new Target());
        Object result = interpreter.eval(
            "int outer = 40;\n" +
            "int read() {\n" +
            "  importObject(t);\n" +
            "  int s = 0;\n" +
            "  for (int i = 0; i < 100; i++) { s = s + outer + value + missingOuterFallback; }\n" +
            "  return s;\n" +
            "}\n" +
            "missingOuterFallback = 2;\n" +
            "return read();\n");
        assertEquals(100 * (40 + 5 + 2), ((Number) result).intValue());
    }

    @Test
    public void imported_static_field_used_in_loop() throws Exception {
        Interpreter interpreter = new Interpreter();
        Object result = interpreter.eval(
            "import static java.lang.Math.*;\n" +
            "int s = 0;\n" +
            "for (int i = 0; i < 10; i++) { s += PI > 3 ? 1 : 0; }\n" +
            "return s;\n");
        assertEquals(10, ((Number) result).intValue());
    }

}
