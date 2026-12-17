/*
 * Copyright 2014-2026 Real Logic Limited.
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

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.lessThanOrEqualTo;

class HighResolutionClockTest
{
    private static final int ITERATIONS = 10_000;
    private static final long MAX_CLOCK_DRIFT_MILLIS = 30;
    private static final long MAX_CLOCK_DRIFT_MICROS = MAX_CLOCK_DRIFT_MILLIS * 1000;
    private static final long MAX_CLOCK_DRIFT_NANOS = MAX_CLOCK_DRIFT_MICROS * 1000;

    @Test
    void epochMillis()
    {
        for (int i = 0; i < ITERATIONS; i++)
        {
            final long baseTime = System.currentTimeMillis();
            final long epochMillis = HighResolutionClock.epochMillis();
            assertThat(epochMillis - baseTime, lessThanOrEqualTo(MAX_CLOCK_DRIFT_MILLIS));
        }
    }

    @Test
    void epochMicros()
    {
        for (int i = 0; i < ITERATIONS; i++)
        {
            final Instant now = Instant.now();
            final long baseMicros = now.getEpochSecond() * 1_000_000 + Math.floorDiv(now.getNano(), 1000);
            final long epochMicros = HighResolutionClock.epochMicros();
            assertThat(epochMicros - baseMicros, lessThanOrEqualTo(MAX_CLOCK_DRIFT_MICROS));
        }
    }

    @Test
    void epochNanos()
    {
        for (int i = 0; i < ITERATIONS; i++)
        {
            final Instant now = Instant.now();
            final long baseNanos = now.getEpochSecond() * 1_000_000_000 + now.getNano();
            final long epochNanos = HighResolutionClock.epochNanos();
            assertThat(epochNanos - baseNanos, lessThanOrEqualTo(MAX_CLOCK_DRIFT_NANOS));
        }
    }
}
