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
package org.agrona.concurrent;

import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

import static org.agrona.BitUtil.SIZE_OF_LONG;

/**
 * Benchmark for the bounds checks of {@link UnsafeBuffer}'s primitive accessors in a loop, with bounds checks enabled.
 */
@Fork(value = 3, jvmArgsPrepend = "-Dagrona.disable.bounds.checks=false")
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 10, time = 1)
@State(Scope.Benchmark)
public class UnsafeBufferBoundsCheckBenchmark
{
    private final UnsafeBuffer buffer = new UnsafeBuffer(new byte[1024]);

    /**
     * Default constructor.
     */
    public UnsafeBufferBoundsCheckBenchmark()
    {
    }

    /**
     * Read the buffer with {@link UnsafeBuffer#getLong(int)}.
     *
     * @return the sum.
     */
    @Benchmark
    public long getLongLoop()
    {
        final UnsafeBuffer buffer = this.buffer;
        final int limit = buffer.capacity() - SIZE_OF_LONG;
        long sum = 0;
        for (int i = 0; i <= limit; i += SIZE_OF_LONG)
        {
            sum += buffer.getLong(i);
        }

        return sum;
    }

    /**
     * Fill the buffer with {@link UnsafeBuffer#putLong(int, long)}.
     */
    @Benchmark
    public void putLongLoop()
    {
        final UnsafeBuffer buffer = this.buffer;
        final int limit = buffer.capacity() - SIZE_OF_LONG;
        for (int i = 0; i <= limit; i += SIZE_OF_LONG)
        {
            buffer.putLong(i, i);
        }
    }
}
