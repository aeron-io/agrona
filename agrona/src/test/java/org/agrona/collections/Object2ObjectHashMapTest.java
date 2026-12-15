/*
 * Copyright 2014-2025 Real Logic Limited.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.agrona.collections;

import java.util.*;
import java.util.Map.Entry;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Object2ObjectHashMapTest
{
    @Test
    void testToArray()
    {
        final Object2ObjectHashMap<String, String> cut = new Object2ObjectHashMap<>();
        cut.put("a", "valA");
        cut.put("b", "valA");
        cut.put("c", "valA");

        final Object[] array = cut.entrySet().toArray();
        for (final Object entry : array)
        {
            cut.remove(((Entry<?, ?>)entry).getKey());
        }

        assertTrue(cut.isEmpty());
    }

    @Test
    @SuppressWarnings("rawtypes")
    void testToArrayTyped()
    {
        final Object2ObjectHashMap<String, String> map = new Object2ObjectHashMap<>();
        map.put("a", "valA");
        map.put("b", "valA");
        map.put("c", "valA");

        final Entry<?, ?>[] type = new Entry[1];
        final Entry<?, ?>[] array = map.entrySet().toArray(type);
        for (final Entry<?, ?> entry : array)
        {
            map.remove(entry.getKey());
        }

        assertTrue(map.isEmpty());
    }

    @Test
    void testToArrayWithArrayListConstructor()
    {
        final Object2ObjectHashMap<String, String> map = new Object2ObjectHashMap<>();
        map.put("a", "valA");
        map.put("b", "valA");
        map.put("c", "valA");

        final List<Entry<String, String>> list = new ArrayList<>(map.entrySet());
        for (final Map.Entry<String, String> entry : list)
        {
            map.remove(entry.getKey());
        }

        assertTrue(map.isEmpty());
    }

    @Test
    void shouldForEachEntries()
    {
        class Entry
        {
            final String key;
            final String value;

            Entry(final String key, final String value)
            {
                this.key = key;
                this.value = value;
            }

            @Override
            public boolean equals(final Object o)
            {
                if (this == o)
                {
                    return true;
                }

                if (o == null || getClass() != o.getClass())
                {
                    return false;
                }

                final Entry entry = (Entry)o;
                return Objects.equals(key, entry.key) && Objects.equals(value, entry.value);
            }

            @Override
            public int hashCode()
            {
                return Objects.hash(key, value);
            }

            @Override
            public String toString()
            {
                return "Entry{" +
                    "key='" + key + '\'' +
                    ", value='" + value + '\'' +
                    '}';
            }
        }

        final Object2ObjectHashMap<String, String> map = new Object2ObjectHashMap<>();

        for (int i = 0; i < 11; i++)
        {
            final String val = Integer.toString(i);
            final String key = "key-" + val;
            final String value = "value-" + val;

            map.put(key, value);
        }

        final HashSet<Entry> copyOne = new HashSet<>();
        for (final Map.Entry<String, String> entry : map.entrySet())
        {
            copyOne.add(new Entry(entry.getKey(), entry.getValue()));
        }

        final HashSet<Entry> copyTwo = new HashSet<>();
        map.forEach((key, value) -> copyTwo.add(new Entry(key, value)));

        assertEquals(copyOne, copyTwo);
    }

    @Test
    void shouldForEachValues()
    {
        final Object2ObjectHashMap<String, String> map = new Object2ObjectHashMap<>();
        for (int i = 0; i < 11; i++)
        {
            final String val = Integer.toString(i);
            map.put("key-" + val, "value-" + val);
        }

        final Collection<String> copyOne = new HashSet<>();
        for (final String s : map.values())
        {
            //noinspection UseBulkOperation
            copyOne.add(s);
        }

        final Collection<String> copyTwo = new HashSet<>();
        map.values().forEach(copyTwo::add);

        assertEquals(copyTwo, copyOne);
    }

    @Test
    void shouldForEachKeys()
    {
        final Object2ObjectHashMap<String, String> map = new Object2ObjectHashMap<>();
        for (int i = 0; i < 11; i++)
        {
            final String val = Integer.toString(i);
            map.put("key-" + val, "value-" + val);
        }

        final Collection<String> copyOne = new HashSet<>();
        for (final String s : map.keySet())
        {
            //noinspection UseBulkOperation
            copyOne.add(s);
        }

        final Collection<String> copyTwo = new HashSet<>();
        map.keySet().forEach(copyTwo::add);

        assertEquals(copyTwo, copyOne);
    }

    @Test
    void shouldCopyConstructAndBeEqual()
    {
        final int[] testEntries = { 3, 1, 19, 7, 11, 12, 7 };

        final Object2ObjectHashMap<String, Integer> map = new Object2ObjectHashMap<>();
        for (final int testEntry : testEntries)
        {
            map.put(String.valueOf(testEntry), testEntry);
        }

        final Object2ObjectHashMap<String, Integer> mapCopy = new Object2ObjectHashMap<>(map);
        assertEquals(map, mapCopy);
    }

    @Test
    void shouldSetValueThroughAllocatingEntryIteratorAfterCompact()
    {
        final Object2ObjectHashMap<String, String> map = new Object2ObjectHashMap<>(8, 0.65f, false);
        final int size = 21;
        for (int i = 0; i < size; i++)
        {
            map.put(Integer.toString(i), Integer.toString(i));
        }
        map.compact();

        int visited = 0;
        for (final Map.Entry<String, String> entry : map.entrySet())
        {
            entry.setValue("updated");
            visited++;
        }

        assertEquals(size, visited);
        assertEquals(size, map.size());
        for (int i = 0; i < size; i++)
        {
            assertEquals("updated", map.get(Integer.toString(i)));
        }
    }

    @Test
    void shouldReplaceAllAfterCompact()
    {
        final Object2ObjectHashMap<String, String> map = new Object2ObjectHashMap<>(8, 0.65f, false);
        final int size = 21;
        for (int i = 0; i < size; i++)
        {
            map.put(Integer.toString(i), Integer.toString(i));
        }
        map.compact();

        map.replaceAll((key, value) -> "updated");

        assertEquals(size, map.size());
        for (int i = 0; i < size; i++)
        {
            assertEquals("updated", map.get(Integer.toString(i)));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void shouldThrowNullPointerExceptionWhenEntryValueIsSetToNull(final boolean shouldAvoidAllocation)
    {
        final Object2ObjectHashMap<String, String> map = new Object2ObjectHashMap<>(
            8, Hashing.DEFAULT_LOAD_FACTOR, shouldAvoidAllocation);
        map.put("one", "1");

        final Entry<String, String> entry = map.entrySet().iterator().next();

        assertThrows(NullPointerException.class, () -> entry.setValue(null));
        assertEquals("1", map.get("one"));
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void shouldThrowNullPointerExceptionWhenReplaceAllReturnsNull(final boolean shouldAvoidAllocation)
    {
        final Object2ObjectHashMap<String, String> map = new Object2ObjectHashMap<>(
            8, Hashing.DEFAULT_LOAD_FACTOR, shouldAvoidAllocation);
        map.put("one", "1");

        assertThrows(NullPointerException.class, () -> map.replaceAll((key, value) -> null));
        assertEquals("1", map.get("one"));
    }
}
