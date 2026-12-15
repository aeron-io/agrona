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

import org.agrona.LangUtil;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.time.Instant;

/**
 * Clock that provides the number of time units since the 1 Jan 1970 UTC.
 * <p>
 * On OpenJDK, allow access to {@code jdk.internal.misc.VM.getNanoTimeAdjustment} for allocation-free
 * microsecond and nanosecond reads with {@code --add-exports=java.base/jdk.internal.misc=ALL-UNNAMED}
 * or {@code --add-opens=java.base/jdk.internal.misc=ALL-UNNAMED}. Agrona 2.x already needs access to
 * this package for {@code org.agrona.UnsafeApi}. On the module path, replace {@code ALL-UNNAMED} with
 * {@code org.agrona}. If the VM method cannot be resolved or used at class initialisation, the clock
 * uses {@link Instant#now()} instead.
 * <p>
 * <b>Note:</b> The actual provided resolution may be a higher granularity than the possible precision.
 * For example, on Java 8 many JVMs will only advance a millisecond per tick so when requesting micros or nanos
 * then the returned time may be a multiple of milliseconds. Later JVMs tend to improve on this.
 */
public final class HighResolutionClock
{
    private static volatile long baseSeconds = newBaseSeconds();
    private static final MethodHandle NANO_TIME_ADJUSTMENT = findNanoTimeAdjustment();

    private HighResolutionClock()
    {
    }

    /**
     * Indicates whether microsecond and nanosecond reads are allocation-free after initialisation.
     *
     * @return true for the primitive VM clock, false for the {@link Instant} fallback which may allocate.
     * @since 2.8.0
     */
    public static boolean isAllocationFree()
    {
        return null != NANO_TIME_ADJUSTMENT;
    }

    /**
     * The number of milliseconds since the 1 Jan 1970 UTC.
     *
     * @return the number of milliseconds since the 1 Jan 1970 UTC.
     */
    public static long epochMillis()
    {
        return System.currentTimeMillis();
    }

    /**
     * The number of microseconds since the 1 Jan 1970 UTC.
     *
     * @return the number of microseconds since the 1 Jan 1970 UTC.
     */
    public static long epochMicros()
    {
        return Math.floorDiv(epochNanos(), 1_000);
    }

    /**
     * The number of nanoseconds since the 1 Jan 1970 UTC.
     * <p>
     * Precision depends upon the JVM version used. Hotspot/OpenJDK 8 provides millisecond level precision, 11 provides
     * microsecond or lower granularity.
     *
     * @return the number of nanoseconds since the 1 Jan 1970 UTC.
     */
    public static long epochNanos()
    {
        if (null == NANO_TIME_ADJUSTMENT)
        {
            final Instant now = Instant.now();
            return (now.getEpochSecond() * 1_000_000_000L) + now.getNano();
        }

        try
        {
            long seconds = baseSeconds;
            long adjustment = (long)NANO_TIME_ADJUSTMENT.invokeExact(seconds);
            if (-1 == adjustment)
            {
                // The base is outside the VM's supported range. Retry once with a recent base.
                seconds = newBaseSeconds();
                adjustment = (long)NANO_TIME_ADJUSTMENT.invokeExact(seconds);
                if (-1 == adjustment)
                {
                    throw new InternalError("Unable to obtain nano time adjustment for " + seconds);
                }

                baseSeconds = seconds;
            }

            return (seconds * 1_000_000_000L) + adjustment;
        }
        catch (final Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
            return -1;
        }
    }

    // Only used during initialisation. Keep the static final handle visible at both epochNanos call sites.
    private static long probeNanoTimeAdjustment(final MethodHandle handle, final long seconds)
    {
        try
        {
            return (long)handle.invokeExact(seconds);
        }
        catch (final Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
            return -1;
        }
    }

    private static long newBaseSeconds()
    {
        // Match java.time.Clock's margin so small backwards steps still give a positive adjustment.
        return (System.currentTimeMillis() / 1_000) - 1_024;
    }

    private static MethodHandle findNanoTimeAdjustment()
    {
        try
        {
            final MethodHandle handle = MethodHandles.lookup().findStatic(
                Class.forName("jdk.internal.misc.VM"),
                "getNanoTimeAdjustment",
                MethodType.methodType(long.class, long.class));

            // A VM can expose the method without supplying a working native implementation.
            return -1 == probeNanoTimeAdjustment(handle, baseSeconds) ? null : handle;
        }
        catch (final ReflectiveOperationException | RuntimeException | LinkageError ignore)
        {
            return null;
        }
    }
}
