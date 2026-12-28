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
package org.agrona;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

import static org.agrona.ExpandableRingBuffer.HEADER_ALIGNMENT;
import static org.agrona.ExpandableRingBuffer.HEADER_LENGTH;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ExpandableRingBufferTest
{
    private static final int MSG_LENGTH_ONE = 250;
    private static final int MSG_LENGTH_TWO = 504;
    private static final int MSG_LENGTH_THREE = 700;
    private static final UnsafeBuffer TEST_MSG = new UnsafeBuffer(new byte[MSG_LENGTH_THREE]);

    @Test
    void shouldExceptionForNegativeInitialCapacity()
    {
        assertThrows(IllegalArgumentException.class,
            () -> new ExpandableRingBuffer(-1, 0, true));
    }

    @Test
    void shouldExceptionForOverMaxInitialCapacity()
    {
        assertThrows(IllegalArgumentException.class, () -> new ExpandableRingBuffer(
            ExpandableRingBuffer.MAX_CAPACITY + 1, ExpandableRingBuffer.MAX_CAPACITY, true));
    }

    @Test
    void shouldDefaultDirectMessage()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();
        assertTrue(ringBuffer.isDirect());
        assertTrue(ringBuffer.isEmpty());
        assertEquals(ExpandableRingBuffer.MAX_CAPACITY, ringBuffer.maxCapacity());
        assertEquals(0L, ringBuffer.head());
        assertEquals(0L, ringBuffer.tail());
    }

    @Test
    void shouldAppendMessage()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();
        assertTrue(ringBuffer.isEmpty());

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);
        assertThat(ringBuffer.size(), greaterThan(MSG_LENGTH_ONE));
        assertFalse(ringBuffer.isEmpty());
    }

    @Test
    void shouldAppendMessagesWithinCapacityWithoutExpanding()
    {
        final int initialCapacity = 1024;
        final int maxCapacity = 2048;

        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer(initialCapacity, maxCapacity, false);

        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        assertThat(ringBuffer.capacity(), is(initialCapacity));

        final int messageLength = 32;
        ringBuffer.append(TEST_MSG, 0, messageLength);

        assertThat(ringBuffer.capacity(), is(initialCapacity));
    }

    @Test
    void shouldResetCapacity()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();

        ringBuffer.reset(250);
        assertThat(ringBuffer.capacity(), is(BitUtil.findNextPositivePowerOfTwo(250)));
        assertTrue(ringBuffer.isEmpty());
    }

    @Test
    void shouldResetCapacityToSame()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);

        final int existingCapacity = ringBuffer.capacity();
        ringBuffer.reset(existingCapacity);
        assertThat(ringBuffer.capacity(), is(existingCapacity));
        assertTrue(ringBuffer.isEmpty());
    }

    @Test
    void shouldResetCapacityUpwards()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);

        final int existingCapacity = ringBuffer.capacity();
        ringBuffer.reset(existingCapacity + 1);
        assertThat(ringBuffer.capacity(), greaterThan(existingCapacity));
        assertTrue(ringBuffer.isEmpty());
    }

    @Test
    void shouldResetCapacityDownwards()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);

        final int existingCapacity = ringBuffer.capacity();
        ringBuffer.reset((existingCapacity / 2) - 1);
        assertThat(ringBuffer.capacity(), lessThan(existingCapacity));
        assertTrue(ringBuffer.isEmpty());
    }

    @Test
    void shouldResetCapacityToZero()
    {
        final int maxCapacity = BitUtil.align(MSG_LENGTH_TWO + HEADER_LENGTH, HEADER_ALIGNMENT);
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer(0, maxCapacity, false);

        assertTrue(ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_TWO));

        ringBuffer.reset(0);
        assertThat(ringBuffer.capacity(), is(0));
        assertTrue(ringBuffer.isEmpty());

        assertTrue(ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_TWO));
        assertThat(ringBuffer.capacity(), is(maxCapacity));
    }

    @Test
    void shouldAppendThenConsumeMessage()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();
        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);

        final int bytes = ringBuffer.consume(mockConsumer, Integer.MAX_VALUE);
        assertThat(bytes, is(BitUtil.align(MSG_LENGTH_ONE + HEADER_LENGTH, HEADER_ALIGNMENT)));
        assertTrue(ringBuffer.isEmpty());

        verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_ONE), anyInt());
    }

    @Test
    void shouldAppendThenConsumeMessagesInOrder()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();
        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);
        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_TWO);

        final int bytes = ringBuffer.consume(mockConsumer, Integer.MAX_VALUE);
        final int expectedBytes =
            BitUtil.align(MSG_LENGTH_ONE + HEADER_LENGTH, HEADER_ALIGNMENT) +
            BitUtil.align(MSG_LENGTH_TWO + HEADER_LENGTH, HEADER_ALIGNMENT);

        assertEquals(expectedBytes, bytes);
        assertTrue(ringBuffer.isEmpty());

        final InOrder inOrder = Mockito.inOrder(mockConsumer);
        inOrder.verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_ONE), anyInt());
        inOrder.verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_TWO), anyInt());
    }

    @Test
    void shouldAppendThenIterateMessagesInOrder()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();
        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);
        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_TWO);

        final int existingSize = ringBuffer.size();
        ringBuffer.forEach(mockConsumer, Integer.MAX_VALUE);
        assertFalse(ringBuffer.isEmpty());
        assertThat(ringBuffer.size(), is(existingSize));

        final InOrder inOrder = Mockito.inOrder(mockConsumer);
        inOrder.verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_ONE), anyInt());
        inOrder.verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_TWO), anyInt());
    }

    @Test
    void shouldAppendMessagesWithPaddingWithoutExpanding()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();
        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);
        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_TWO);

        int bytes = ringBuffer.consume(mockConsumer, 1);
        assertThat(bytes, is(BitUtil.align(MSG_LENGTH_ONE + HEADER_LENGTH, HEADER_ALIGNMENT)));

        final int existingCapacity = ringBuffer.capacity();
        final int existingSize = ringBuffer.size();

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);

        assertThat(ringBuffer.capacity(), is(existingCapacity));
        assertThat(ringBuffer.size(), greaterThan(existingSize));

        bytes = ringBuffer.consume(mockConsumer, Integer.MAX_VALUE);
        final int expectedBytes =
            BitUtil.align(MSG_LENGTH_ONE + HEADER_LENGTH, HEADER_ALIGNMENT) +
            BitUtil.align(MSG_LENGTH_TWO + HEADER_LENGTH, HEADER_ALIGNMENT);

        assertThat(bytes, greaterThan(expectedBytes));

        final InOrder inOrder = Mockito.inOrder(mockConsumer);
        inOrder.verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_ONE), anyInt());
        inOrder.verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_TWO), anyInt());
        inOrder.verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_ONE), anyInt());
        inOrder.verifyNoMoreInteractions();
    }

    @Test
    void shouldRefuseMessageThatDoesNotFitBeforeWrapAtMaxCapacity()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer(1024, 1024, false);
        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        // Fifteen 64 byte records leave the tail at 960.
        for (int i = 0; i < 15; i++)
        {
            assertTrue(ringBuffer.append(TEST_MSG, 0, 56));
        }

        // Free the oldest record: 128 bytes free in total, but only 64 of them before the wrap.
        ringBuffer.consume(mockConsumer, 1);
        assertThat(ringBuffer.size(), is(896));

        // A 128 byte record fits in the free space but not contiguously, and the buffer cannot grow.
        assertFalse(ringBuffer.append(TEST_MSG, 0, 120));
        assertThat(ringBuffer.size(), is(896));
    }

    @Test
    void shouldAppendMessageThatFitsWhenEmptyAtMaxCapacity()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer(1024, 1024, false);
        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        // A 512 byte record, once consumed, leaves the buffer empty with the tail at 512.
        assertTrue(ringBuffer.append(TEST_MSG, 0, 504));
        ringBuffer.consume(mockConsumer, 1);
        assertTrue(ringBuffer.isEmpty());

        // A 608 byte record does not fit between the tail and the end, but the empty buffer can hold it.
        assertTrue(ringBuffer.append(TEST_MSG, 0, 600));
        assertThat(ringBuffer.size(), is(608));
        assertThat(ringBuffer.capacity(), is(1024));

        assertThat(ringBuffer.consume(mockConsumer, Integer.MAX_VALUE), is(608));
        verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(600), eq(608));
        assertTrue(ringBuffer.isEmpty());
    }

    @Test
    void shouldNotExpandEmptyBufferForMessageThatFitsCapacity()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer(1024, 4096, false);
        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        assertTrue(ringBuffer.append(TEST_MSG, 0, 504));
        ringBuffer.consume(mockConsumer, 1);

        assertTrue(ringBuffer.append(TEST_MSG, 0, 600));
        assertThat(ringBuffer.capacity(), is(1024));
        assertThat(ringBuffer.size(), is(608));
    }

    @Test
    void shouldExpandToMaxCapacityForMessageLargerThanHalfOfIt()
    {
        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer(512, 1024, false);
        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        // A 320 byte record leaves 704 bytes of the max capacity.
        assertTrue(ringBuffer.append(TEST_MSG, 0, 312));

        // A 712 byte record does not fit, so it is refused without expanding the buffer.
        assertFalse(ringBuffer.append(TEST_MSG, 0, 700));
        assertThat(ringBuffer.capacity(), is(512));

        assertTrue(ringBuffer.append(TEST_MSG, 0, 696));
        assertThat(ringBuffer.capacity(), is(1024));
        assertThat(ringBuffer.size(), is(1024));

        assertThat(ringBuffer.consume(mockConsumer, Integer.MAX_VALUE), is(1024));
        final InOrder inOrder = Mockito.inOrder(mockConsumer);
        inOrder.verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(312), eq(320));
        inOrder.verify(mockConsumer).onMessage(any(MutableDirectBuffer.class), anyInt(), eq(696), eq(1024));
        inOrder.verifyNoMoreInteractions();
    }

    @Test
    void shouldIterateFromOffsetHeadWithExpansionDueToAppend()
    {
        final int alignedLengthOne = BitUtil.align(MSG_LENGTH_ONE + HEADER_LENGTH, HEADER_ALIGNMENT);
        final int alignedLengthTwo = BitUtil.align(MSG_LENGTH_TWO + HEADER_LENGTH, HEADER_ALIGNMENT);
        final int alignedLengthThree = BitUtil.align(MSG_LENGTH_THREE + HEADER_LENGTH, HEADER_ALIGNMENT);

        final ExpandableRingBuffer ringBuffer = new ExpandableRingBuffer();
        final ExpandableRingBuffer.MessageConsumer mockConsumer = mock(ExpandableRingBuffer.MessageConsumer.class);
        when(mockConsumer.onMessage(any(), anyInt(), anyInt(), anyInt())).thenReturn(Boolean.TRUE);

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_ONE);
        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_TWO);

        final int bytes = ringBuffer.consume(mockConsumer, 1);
        assertThat(bytes, is(alignedLengthOne));

        final int bytesTwo = ringBuffer.forEach(0, mockConsumer, 1);
        assertEquals(alignedLengthTwo, bytesTwo);

        ringBuffer.append(TEST_MSG, 0, MSG_LENGTH_THREE);

        final int bytesThree = ringBuffer.forEach(bytesTwo, mockConsumer, Integer.MAX_VALUE);
        assertThat(bytesThree, is(alignedLengthThree));

        final int expectedOffsetThree = bytesTwo + alignedLengthThree;
        final InOrder inOrder = Mockito.inOrder(mockConsumer);
        inOrder.verify(mockConsumer)
            .onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_ONE), eq(alignedLengthOne));
        inOrder.verify(mockConsumer)
            .onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_TWO), eq(alignedLengthTwo));
        inOrder.verify(mockConsumer)
            .onMessage(any(MutableDirectBuffer.class), anyInt(), eq(MSG_LENGTH_THREE), eq(expectedOffsetThree));
        inOrder.verifyNoMoreInteractions();
    }
}
