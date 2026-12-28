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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;
import org.junit.runner.RunWith;

import bsh.classpath.ClassManagerImpl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(FilteredTestRunner.class)
public class ClassLoaderListenerRegistrationTest {

    private static class Manager extends ClassManagerImpl {
        final AtomicInteger registrations = new AtomicInteger();

        @Override
        public void addListener(Listener listener) {
            registrations.incrementAndGet();
            super.addListener(listener);
        }
    }

    @Test
    public void blockNamespaceRegistersListenerOnceItCachesClass() throws Exception {
        Manager manager = new Manager();
        NameSpace block = BlockNameSpace.getInstance(new NameSpace("global", manager), 1);
        assertEquals(0, manager.registrations.get());
        Name name = block.getNameResolver("java.util.ArrayList");
        assertSame(ArrayList.class, name.toClass());
        assertSame(name, block.getNameResolver("java.util.ArrayList"));
        assertEquals(1, manager.registrations.get());

        manager.reset();
        assertNotSame(name, block.getNameResolver("java.util.ArrayList"));
        assertSame(ArrayList.class, block.getNameResolver("java.util.ArrayList").toClass());
        assertEquals(1, manager.registrations.get());
    }

    @Test
    public void blockNamespaceWithoutCachedClassDoesNotRegisterListener() throws Exception {
        Manager manager = new Manager();
        NameSpace block = BlockNameSpace.getInstance(new NameSpace("global", manager), 2);

        block.setVariable("value", Integer.valueOf(1), false);
        block.importClass("java.util.ArrayList");

        assertEquals(0, manager.registrations.get());
    }

    @Test
    public void failedRegistrationDoesNotPublishTheClassAndCanRetry() throws Exception {
        Manager manager = new Manager() {
            @Override
            public void addListener(Listener listener) {
                if (registrations.compareAndSet(0, 1))
                    throw new IllegalStateException("first registration");
                super.addListener(listener);
            }
        };
        Name name = new NameSpace("scope", manager).getNameResolver("java.lang.String");
        assertThrows(IllegalStateException.class, name::toClass);
        assertNull(name.asClass);
        assertSame(String.class, name.toClass());
        assertSame(String.class, name.asClass);
        assertEquals(2, manager.registrations.get());
    }

    @Test
    public void registeringDoesNotLockTheNamespaceOrPublishNestedLookups() throws Exception {
        Manager manager = new Manager() {
            @Override
            public void addListener(Listener listener) {
                assertFalse(Thread.holdsLock(listener));
                assertEquals(0, registrations.get());
                super.addListener(listener);
                NameSpace scope = (NameSpace) listener;
                Name nested = scope.getNameResolver("java.lang.Integer");
                Name concurrent = scope.getNameResolver("java.lang.Long");
                try {
                    assertSame(Integer.class, nested.toClass());
                    FutureTask<Class<?>> lookup = new FutureTask<>(concurrent::toClass);
                    Thread thread = new Thread(lookup);
                    thread.setDaemon(true);
                    thread.start();
                    assertSame(Long.class, lookup.get(10, TimeUnit.SECONDS));
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                assertNull(nested.asClass);
                assertNull(concurrent.asClass);
            }
        };
        NameSpace scope = new NameSpace("scope", manager);
        assertSame(String.class, scope.getNameResolver("java.lang.String").toClass());
        Name nested = scope.getNameResolver("java.lang.Integer");
        assertSame(Integer.class, nested.toClass());
        assertSame(Integer.class, nested.asClass);
        assertEquals(1, manager.registrations.get());
    }

    @Test
    public void concurrentLookupsDuringFirstRegistrationSkipCaching() throws Exception {
        CountDownLatch inAdd = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Manager manager = new Manager() {
            @Override
            public void addListener(Listener listener) {
                inAdd.countDown();
                try {
                    if (!release.await(5, TimeUnit.SECONDS))
                        throw new AssertionError("listener release timed out");
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
                super.addListener(listener);
            }
        };
        NameSpace scope = new NameSpace("scope", manager);
        ExecutorService pool = Executors.newFixedThreadPool(5);
        try {
            Name stringName = scope.getNameResolver("java.lang.String");
            Future<Class<?>> first = pool.submit(stringName::toClass);
            assertTrue(inAdd.await(5, TimeUnit.SECONDS));
            Name integerName = scope.getNameResolver("java.lang.Integer");
            List<Future<Class<?>>> others = new ArrayList<>();
            for (int i = 0; i < 4; i++)
                others.add(pool.submit(integerName::toClass));
            for (Future<Class<?>> future : others)
                assertSame(Integer.class, future.get(2, TimeUnit.SECONDS));
            assertNull(integerName.asClass);
            assertNull(stringName.asClass);
            release.countDown();
            assertSame(String.class, first.get(2, TimeUnit.SECONDS));
            assertSame(String.class, stringName.asClass);
            assertSame(Integer.class, integerName.toClass());
            assertSame(Integer.class, integerName.asClass);
            assertEquals(1, manager.registrations.get());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    public void copiedNamespaceRegistersItsOwnListener() throws Exception {
        Manager manager = new Manager();
        NameSpace scope = new NameSpace("scope", manager);
        Name name = scope.getNameResolver("java.lang.String");
        assertSame(String.class, name.toClass());
        NameSpace copy = scope.copy();
        Name other = copy.getNameResolver("java.lang.String");
        assertNotSame(name, other);
        assertSame(String.class, other.toClass());
        assertEquals(2, manager.registrations.get());
        manager.reset();
        assertNotSame(other, copy.getNameResolver("java.lang.String"));
    }
}
