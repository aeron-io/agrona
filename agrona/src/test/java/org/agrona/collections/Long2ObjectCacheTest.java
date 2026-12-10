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

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class Long2ObjectCacheTest
{
    @ParameterizedTest
    @CsvSource({ "65536, 32768", "65536, 65536", "1073741824, 4" })
    void shouldRejectTotalCapacityAboveMaxArraySize(final int numSets, final int setSize)
    {
        final IllegalArgumentException exception = assertThrowsExactly(
            IllegalArgumentException.class, () -> new Long2ObjectCache<String>(numSets, setSize, (v) -> {}));

        assertEquals(
            "total capacity must be <= max array size: numSets=" + numSets + " setSize=" + setSize,
            exception.getMessage());
    }
}
