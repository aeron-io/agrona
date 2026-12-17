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

/**
 * Implementation that calls {@link HighResolutionClock#epochMicros()}.
 */
public class SystemEpochMicroClock implements EpochMicroClock
{
    /**
     * As there is no instance state then this object can be used to save on allocation.
     */
    public static final SystemEpochMicroClock INSTANCE = new SystemEpochMicroClock();

    /**
     * Create a new instance.
     */
    public SystemEpochMicroClock()
    {
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long microTime()
    {
        return HighResolutionClock.epochMicros();
    }
}
