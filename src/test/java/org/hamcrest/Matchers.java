package org.hamcrest;

import org.hamcrest.core.IsEqual;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

public final class Matchers {
    private Matchers() {
    }

    public static <T> Matcher<T> equalTo(T operand) {
        return IsEqual.equalTo(operand);
    }

    public static Matcher<Object> notNullValue() {
        return CoreMatchers.notNullValue();
    }

    public static <T> Matcher<T> notNullValue(Class<T> type) {
        return CoreMatchers.notNullValue(type);
    }

    public static Matcher<Object> nullValue() {
        return CoreMatchers.nullValue();
    }

    public static <T> Matcher<T> nullValue(Class<T> type) {
        return CoreMatchers.nullValue(type);
    }

    public static Matcher<Object> instanceOf(Class<?> type) {
        return CoreMatchers.instanceOf(type);
    }

    public static <T> Matcher<T> sameInstance(T target) {
        return CoreMatchers.sameInstance(target);
    }

    public static <T> Matcher<T> not(T value) {
        return CoreMatchers.not(value);
    }

    public static <T> Matcher<T> not(Matcher<T> matcher) {
        return CoreMatchers.not(matcher);
    }

    @SafeVarargs
    public static <T> Matcher<T> anyOf(Matcher<? super T>... matchers) {
        return CoreMatchers.anyOf(matchers);
    }

    public static Matcher<String> containsString(String substring) {
        return new StringMatcher("a string containing \"" + substring + "\"") {
            @Override
            protected boolean matchesString(String value) {
                return value.contains(substring);
            }
        };
    }

    public static Matcher<String> startsWith(String prefix) {
        return new StringMatcher("a string starting with \"" + prefix + "\"") {
            @Override
            protected boolean matchesString(String value) {
                return value.startsWith(prefix);
            }
        };
    }

    public static Matcher<String> endsWith(String suffix) {
        return new StringMatcher("a string ending with \"" + suffix + "\"") {
            @Override
            protected boolean matchesString(String value) {
                return value.endsWith(suffix);
            }
        };
    }

    public static Matcher<String> isEmptyString() {
        return new StringMatcher("an empty string") {
            @Override
            protected boolean matchesString(String value) {
                return value.isEmpty();
            }
        };
    }

    public static <T extends Comparable<? super T>> Matcher<T> lessThan(T value) {
        return new BaseMatcher<T>() {
            @Override
            public boolean matches(Object actual) {
                return compare(actual, value) < 0;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("less than ").appendValue(value);
            }
        };
    }

    public static <T extends Comparable<? super T>> Matcher<T> lessThanOrEqualTo(T value) {
        return new BaseMatcher<T>() {
            @Override
            public boolean matches(Object actual) {
                return compare(actual, value) <= 0;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("less than or equal to ").appendValue(value);
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static int compare(Object actual, Object expected) {
        return ((Comparable<Object>) actual).compareTo(expected);
    }

    public static Matcher<Object> arrayWithSize(int size) {
        return new BaseMatcher<Object>() {
            @Override
            public boolean matches(Object actual) {
                return actual != null && actual.getClass().isArray() && Array.getLength(actual) == size;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("an array with size ").appendValue(size);
            }
        };
    }

    @SafeVarargs
    public static <E> Matcher<E[]> arrayContaining(E... items) {
        return new BaseMatcher<E[]>() {
            @Override
            public boolean matches(Object actual) {
                if (actual == null || !actual.getClass().isArray())
                    return false;
                int length = Array.getLength(actual);
                if (length != items.length)
                    return false;
                for (int i = 0; i < length; i++)
                    if (!java.util.Objects.equals(Array.get(actual, i), items[i]))
                        return false;
                return true;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("an array containing ").appendValue(Arrays.asList(items));
            }
        };
    }

    @SafeVarargs
    public static <E> Matcher<Iterable<? extends E>> contains(E... items) {
        return new BaseMatcher<Iterable<? extends E>>() {
            @Override
            public boolean matches(Object actual) {
                if (!(actual instanceof Iterable<?> iterable))
                    return false;
                Iterator<?> iterator = iterable.iterator();
                for (E item : items)
                    if (!iterator.hasNext() || !java.util.Objects.equals(iterator.next(), item))
                        return false;
                return !iterator.hasNext();
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("an iterable containing ").appendValue(Arrays.asList(items));
            }
        };
    }

    public static Matcher<Collection<?>> hasSize(int size) {
        return new BaseMatcher<Collection<?>>() {
            @Override
            public boolean matches(Object actual) {
                return actual instanceof Collection<?> collection && collection.size() == size;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("a collection with size ").appendValue(size);
            }
        };
    }

    public static <T> Matcher<Iterable<?>> hasItem(T item) {
        return new BaseMatcher<Iterable<?>>() {
            @Override
            public boolean matches(Object actual) {
                if (!(actual instanceof Iterable<?> iterable))
                    return false;
                for (Object element : iterable)
                    if (java.util.Objects.equals(element, item))
                        return true;
                return false;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("an iterable containing ").appendValue(item);
            }
        };
    }

    @SafeVarargs
    public static <T> Matcher<Iterable<?>> hasItems(T... items) {
        return new BaseMatcher<Iterable<?>>() {
            @Override
            public boolean matches(Object actual) {
                if (!(actual instanceof Iterable<?> iterable))
                    return false;
                List<Object> elements = new ArrayList<>();
                for (Object element : iterable)
                    elements.add(element);
                for (T item : items)
                    if (!elements.contains(item))
                        return false;
                return true;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("an iterable containing ").appendValue(Arrays.asList(items));
            }
        };
    }

    private abstract static class StringMatcher extends BaseMatcher<String> {
        private final String description;

        StringMatcher(String description) {
            this.description = description;
        }

        @Override
        public final boolean matches(Object actual) {
            return actual instanceof String value && matchesString(value);
        }

        protected abstract boolean matchesString(String value);

        @Override
        public final void describeTo(Description description) {
            description.appendText(this.description);
        }
    }
}
