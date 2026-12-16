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
package org.agrona.concurrent.errors;

import org.agrona.concurrent.AtomicBuffer;
import org.agrona.concurrent.EpochClock;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.agrona.BitUtil.align;
import static org.agrona.concurrent.errors.DistinctErrorLog.*;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErrorLogReaderTest
{
    private final AtomicBuffer buffer = new UnsafeBuffer(ByteBuffer.allocateDirect(64 * 1024));
    private final EpochClock clock = mock(EpochClock.class);
    private final DistinctErrorLog log = new DistinctErrorLog(buffer, clock);

    @Test
    void shouldReadNoExceptionsFromEmptyLog()
    {
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        assertThat(ErrorLogReader.read(buffer, consumer), is(0));

        verifyNoInteractions(consumer);
    }

    @Test
    void shouldReadFirstObservation()
    {
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestamp = 7;
        final RuntimeException error = new RuntimeException("Test Error");

        when(clock.time()).thenReturn(timestamp);

        log.record(error);

        assertThat(ErrorLogReader.read(buffer, consumer), is(1));

        verify(consumer).accept(eq(1), eq(timestamp), eq(timestamp), any(String.class));
    }

    @Test
    void shouldReadFirstObservationUsingAscii()
    {
        final DistinctErrorLog log = new DistinctErrorLog(buffer, clock, StandardCharsets.US_ASCII);
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestamp = 7;
        final RuntimeException error = new RuntimeException("Hello!");

        when(clock.time()).thenReturn(timestamp);

        log.record(error);

        assertThat(ErrorLogReader.read(buffer, consumer, 0, StandardCharsets.US_ASCII), is(1));

        final ArgumentCaptor<String> encodedExceptionCaptor = ArgumentCaptor.forClass(String.class);
        verify(consumer).accept(eq(1), eq(timestamp), eq(timestamp), encodedExceptionCaptor.capture());

        final String encodedException = encodedExceptionCaptor.getValue();
        final String exceptionHeader = getNormalizedExceptionHeader(encodedException);
        assertEquals("java.lang.RuntimeException: Hello!", exceptionHeader);
    }

    @Test
    void shouldReadFirstObservationUsingCustomCharset()
    {
        final DistinctErrorLog log = new DistinctErrorLog(buffer, clock, StandardCharsets.UTF_16);
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestamp = 7;
        final RuntimeException error = new RuntimeException("Hello, 日本");

        when(clock.time()).thenReturn(timestamp);

        log.record(error);

        assertThat(ErrorLogReader.read(buffer, consumer, 0, StandardCharsets.UTF_16), is(1));

        final ArgumentCaptor<String> encodedExceptionCaptor = ArgumentCaptor.forClass(String.class);
        verify(consumer).accept(eq(1), eq(timestamp), eq(timestamp), encodedExceptionCaptor.capture());

        final String encodedException = encodedExceptionCaptor.getValue();
        final String exceptionHeader = getNormalizedExceptionHeader(encodedException);
        assertEquals("java.lang.RuntimeException: Hello, 日本", exceptionHeader);
    }

    @Test
    void shouldReadSummarisedObservation()
    {
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestampOne = 7;
        final long timestampTwo = 10;
        final RuntimeException error = new RuntimeException("Test Error");

        final StringWriter stringWriter = new StringWriter();
        error.printStackTrace(new PrintWriter(stringWriter));
        final String errorAsString = stringWriter.toString();

        when(clock.time()).thenReturn(timestampOne).thenReturn(timestampTwo);

        log.record(error);
        log.record(error);

        assertThat(ErrorLogReader.read(buffer, consumer), is(1));

        verify(consumer).accept(eq(2), eq(timestampOne), eq(timestampTwo), eq(errorAsString));
    }

    @Test
    void shouldReadTwoDistinctObservations()
    {
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestampOne = 7;
        final long timestampTwo = 10;
        final RuntimeException errorOne = new RuntimeException("Test Error One");
        final IllegalStateException errorTwo = new IllegalStateException("Test Error Two");

        when(clock.time()).thenReturn(timestampOne).thenReturn(timestampTwo);

        log.record(errorOne);
        log.record(errorTwo);

        assertThat(ErrorLogReader.read(buffer, consumer), is(2));

        final InOrder inOrder = inOrder(consumer);
        inOrder.verify(consumer).accept(eq(1), eq(timestampOne), eq(timestampOne), any(String.class));
        inOrder.verify(consumer).accept(eq(1), eq(timestampTwo), eq(timestampTwo), any(String.class));
    }

    @Test
    void shouldReadTwoDistinctObservationsUsingAscii()
    {
        final DistinctErrorLog log = new DistinctErrorLog(buffer, clock, StandardCharsets.US_ASCII);
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestampOne = 7;
        final long timestampTwo = 10;
        final RuntimeException errorOne = new RuntimeException("Test Error One");
        final IllegalStateException errorTwo = new IllegalStateException("Test Error Two");

        when(clock.time()).thenReturn(timestampOne).thenReturn(timestampTwo);

        log.record(errorOne);
        log.record(errorTwo);

        assertThat(ErrorLogReader.read(buffer, consumer, 0, StandardCharsets.US_ASCII), is(2));

        final InOrder inOrder = inOrder(consumer);

        final ArgumentCaptor<String> encodedExceptionCaptor = ArgumentCaptor.forClass(String.class);
        inOrder.verify(consumer).accept(eq(1), eq(timestampOne), eq(timestampOne), encodedExceptionCaptor.capture());
        inOrder.verify(consumer).accept(eq(1), eq(timestampTwo), eq(timestampTwo), encodedExceptionCaptor.capture());

        final List<String> encodedExceptions = encodedExceptionCaptor.getAllValues();
        assertEquals(2, encodedExceptions.size());

        final String exceptionHeader1 = getNormalizedExceptionHeader(encodedExceptions.get(0));
        assertEquals("java.lang.RuntimeException: Test Error One", exceptionHeader1);

        final String exceptionHeader2 = getNormalizedExceptionHeader(encodedExceptions.get(1));
        assertEquals("java.lang.IllegalStateException: Test Error Two", exceptionHeader2);
    }

    @Test
    void shouldReadTwoDistinctObservationsUsingCustomCharset()
    {
        final DistinctErrorLog log = new DistinctErrorLog(buffer, clock, StandardCharsets.UTF_16);
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestampOne = 7;
        final long timestampTwo = 10;
        final RuntimeException errorOne = new RuntimeException("Test Error One: 日本");
        final IllegalStateException errorTwo = new IllegalStateException("Test Error Two: 日本");

        when(clock.time()).thenReturn(timestampOne).thenReturn(timestampTwo);

        log.record(errorOne);
        log.record(errorTwo);

        assertThat(ErrorLogReader.read(buffer, consumer, 0, StandardCharsets.UTF_16), is(2));

        final InOrder inOrder = inOrder(consumer);

        final ArgumentCaptor<String> encodedExceptionCaptor = ArgumentCaptor.forClass(String.class);
        inOrder.verify(consumer).accept(eq(1), eq(timestampOne), eq(timestampOne), encodedExceptionCaptor.capture());
        inOrder.verify(consumer).accept(eq(1), eq(timestampTwo), eq(timestampTwo), encodedExceptionCaptor.capture());

        final List<String> encodedExceptions = encodedExceptionCaptor.getAllValues();
        assertEquals(2, encodedExceptions.size());

        final String exceptionHeader1 = getNormalizedExceptionHeader(encodedExceptions.get(0));
        assertEquals("java.lang.RuntimeException: Test Error One: 日本", exceptionHeader1);

        final String exceptionHeader2 = getNormalizedExceptionHeader(encodedExceptions.get(1));
        assertEquals("java.lang.IllegalStateException: Test Error Two: 日本", exceptionHeader2);
    }

    @Test
    void shouldReadOneObservationSinceTimestamp()
    {
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestampOne = 7;
        final long timestampTwo = 10;
        final RuntimeException errorOne = new RuntimeException("Test Error One");
        final IllegalStateException errorTwo = new IllegalStateException("Test Error Two");

        when(clock.time()).thenReturn(timestampOne).thenReturn(timestampTwo);

        assertFalse(ErrorLogReader.hasErrors(buffer));

        log.record(errorOne);
        log.record(errorTwo);

        assertTrue(ErrorLogReader.hasErrors(buffer));
        assertThat(ErrorLogReader.read(buffer, consumer, timestampTwo), is(1));

        verify(consumer).accept(eq(1), eq(timestampTwo), eq(timestampTwo), any(String.class));
        verifyNoMoreInteractions(consumer);
    }

    @Test
    void shouldReadOneObservationSinceTimestampUsingAscii()
    {
        final DistinctErrorLog log = new DistinctErrorLog(buffer, clock, StandardCharsets.US_ASCII);
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestampOne = 7;
        final long timestampTwo = 10;
        final RuntimeException errorOne = new RuntimeException("Test Error One");
        final IllegalStateException errorTwo = new IllegalStateException("Test Error Two");

        when(clock.time()).thenReturn(timestampOne).thenReturn(timestampTwo);

        assertFalse(ErrorLogReader.hasErrors(buffer));

        log.record(errorOne);
        log.record(errorTwo);

        assertTrue(ErrorLogReader.hasErrors(buffer));
        assertThat(ErrorLogReader.read(buffer, consumer, timestampTwo, StandardCharsets.US_ASCII), is(1));

        final ArgumentCaptor<String> encodedExceptionCaptor = ArgumentCaptor.forClass(String.class);
        verify(consumer).accept(eq(1), eq(timestampTwo), eq(timestampTwo), encodedExceptionCaptor.capture());
        verifyNoMoreInteractions(consumer);

        final String encodedException = encodedExceptionCaptor.getValue();
        final String exceptionHeader = getNormalizedExceptionHeader(encodedException);
        assertEquals("java.lang.IllegalStateException: Test Error Two", exceptionHeader);
    }

    @Test
    void shouldReadOneObservationSinceTimestampUsingCustomCharset()
    {
        final DistinctErrorLog log = new DistinctErrorLog(buffer, clock, StandardCharsets.UTF_16);
        final ErrorConsumer consumer = mock(ErrorConsumer.class);

        final long timestampOne = 7;
        final long timestampTwo = 10;
        final RuntimeException errorOne = new RuntimeException("Test Error One: 日本");
        final IllegalStateException errorTwo = new IllegalStateException("Test Error Two: 日本");

        when(clock.time()).thenReturn(timestampOne).thenReturn(timestampTwo);

        assertFalse(ErrorLogReader.hasErrors(buffer));

        log.record(errorOne);
        log.record(errorTwo);

        assertTrue(ErrorLogReader.hasErrors(buffer));
        assertThat(ErrorLogReader.read(buffer, consumer, timestampTwo, StandardCharsets.UTF_16), is(1));

        final ArgumentCaptor<String> encodedExceptionCaptor = ArgumentCaptor.forClass(String.class);
        verify(consumer).accept(eq(1), eq(timestampTwo), eq(timestampTwo), encodedExceptionCaptor.capture());
        verifyNoMoreInteractions(consumer);

        final String encodedException = encodedExceptionCaptor.getValue();
        final String exceptionHeader = getNormalizedExceptionHeader(encodedException);
        assertEquals("java.lang.IllegalStateException: Test Error Two: 日本", exceptionHeader);
    }

    @Test
    void shouldNotReadIfErrorBufferIsLessThanOneErrorPrefix()
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(new byte[4]);
        assertFalse(ErrorLogReader.hasErrors(buffer));
        final ErrorConsumer errorConsumer = mock(ErrorConsumer.class);
        assertEquals(0, ErrorLogReader.read(buffer, errorConsumer, 0));
    }

    @Test
    void readShouldNotReadIfRemainingSpaceIsLessThanOneErrorPrefix()
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(new byte[64]);
        final long lastTimestamp = 543495734L;
        final long firstTimestamp = lastTimestamp - 1000;
        final int count = 123;
        final int totalLength = 45;
        buffer.putInt(LENGTH_OFFSET, totalLength);
        buffer.putLong(LAST_OBSERVATION_TIMESTAMP_OFFSET, lastTimestamp);
        buffer.putLong(FIRST_OBSERVATION_TIMESTAMP_OFFSET, firstTimestamp);
        buffer.putInt(OBSERVATION_COUNT_OFFSET, count);
        buffer.putStringWithoutLengthAscii(ENCODED_ERROR_OFFSET, "abcdefghijklmnopqrstuvwxyz");
        buffer.putInt(totalLength + LENGTH_OFFSET, 12);
        final ErrorConsumer errorConsumer = mock(ErrorConsumer.class);

        assertEquals(1, ErrorLogReader.read(buffer, errorConsumer, 0));

        verify(errorConsumer).accept(count, firstTimestamp, lastTimestamp, "abcdefghijklmnopqrstu");
    }

    @Test
    void shouldNotExceedEndOfBufferWhenReadingErrorMessage()
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(ByteBuffer.allocateDirect(64));
        buffer.setMemory(0, buffer.capacity(), (byte)'?');
        final long lastTimestamp = 347923749327L;
        final long firstTimestamp = -8530458948593L;
        final int count = 999;
        buffer.putInt(LENGTH_OFFSET, Integer.MAX_VALUE);
        buffer.putLong(LAST_OBSERVATION_TIMESTAMP_OFFSET, lastTimestamp);
        buffer.putLong(FIRST_OBSERVATION_TIMESTAMP_OFFSET, firstTimestamp);
        buffer.putInt(OBSERVATION_COUNT_OFFSET, count);
        buffer.putStringWithoutLengthAscii(ENCODED_ERROR_OFFSET, "test");
        final String expectedErrorString =
            buffer.getStringWithoutLengthAscii(ENCODED_ERROR_OFFSET, buffer.capacity() - ENCODED_ERROR_OFFSET);
        final ErrorConsumer errorConsumer = mock(ErrorConsumer.class);

        assertEquals(1, ErrorLogReader.read(buffer, errorConsumer, 0));

        verify(errorConsumer).accept(count, firstTimestamp, lastTimestamp, expectedErrorString);
    }

    @Test
    void shouldNotReadEntrySmallerThanOneErrorPrefix()
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(new byte[64]);

        final String good = "good";
        buffer.putInt(LENGTH_OFFSET, ENCODED_ERROR_OFFSET + good.length());
        buffer.putLong(LAST_OBSERVATION_TIMESTAMP_OFFSET, 1797449011000L);
        buffer.putLong(FIRST_OBSERVATION_TIMESTAMP_OFFSET, 1797449011000L);
        buffer.putInt(OBSERVATION_COUNT_OFFSET, 1);
        buffer.putStringWithoutLengthAscii(ENCODED_ERROR_OFFSET, good);

        final int secondEntryOffset = align(ENCODED_ERROR_OFFSET + good.length(), RECORD_ALIGNMENT);

        final String bad = "bad";
        buffer.putInt(secondEntryOffset + LENGTH_OFFSET, ENCODED_ERROR_OFFSET - 2);
        buffer.putLong(secondEntryOffset + LAST_OBSERVATION_TIMESTAMP_OFFSET, 1797449011000L);
        buffer.putLong(secondEntryOffset + FIRST_OBSERVATION_TIMESTAMP_OFFSET, 1797449011000L);
        buffer.putInt(secondEntryOffset + OBSERVATION_COUNT_OFFSET, 1);
        buffer.putStringWithoutLengthAscii(secondEntryOffset + ENCODED_ERROR_OFFSET, bad);

        assertTrue(ErrorLogReader.hasErrors(buffer));
        final ErrorConsumer errorConsumer = mock(ErrorConsumer.class);
        assertEquals(1, ErrorLogReader.read(buffer, errorConsumer, 0));
    }

    private static String getNormalizedExceptionHeader(final String exception)
    {
        return exception
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .findFirst()
            .orElseThrow();
    }
}
