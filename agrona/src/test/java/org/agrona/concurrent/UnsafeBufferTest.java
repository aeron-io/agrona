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

import org.agrona.BufferUtil;
import org.agrona.DirectBuffer;
import org.agrona.ExpandableArrayBuffer;
import org.agrona.ExpandableDirectByteBuffer;
import org.agrona.MutableDirectBuffer;
import org.agrona.MutableDirectBufferTests;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.agrona.BufferUtil.allocateDirectAligned;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UnsafeBufferTest extends MutableDirectBufferTests
{
    private static final byte VALUE = 42;
    private static final int ADJUSTMENT_OFFSET = 3;

    private final byte[] wibbleBytes = "Wibble".getBytes(US_ASCII);
    private final byte[] wobbleBytes = "Wobble".getBytes(US_ASCII);
    private final byte[] wibbleBytes2 = "Wibble2".getBytes(US_ASCII);

    @Override
    protected MutableDirectBuffer newBuffer(final int capacity)
    {
        return new UnsafeBuffer(new byte[capacity]);
    }

    @Test
    void shouldThrowExceptionForAboveCapacity()
    {
        final MutableDirectBuffer buffer = newBuffer(3);
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.checkLimit(4));
    }

    @Test
    void shouldEqualOnInstance()
    {
        final UnsafeBuffer wibbleBuffer = new UnsafeBuffer(wibbleBytes);

        assertThat(wibbleBuffer, is(wibbleBuffer));
    }

    @Test
    void shouldEqualOnContent()
    {
        final UnsafeBuffer wibbleBufferOne = new UnsafeBuffer(wibbleBytes);
        final UnsafeBuffer wibbleBufferTwo = new UnsafeBuffer(wibbleBytes.clone());

        assertThat(wibbleBufferOne, is(wibbleBufferTwo));
    }

    @Test
    void shouldNotEqual()
    {
        final UnsafeBuffer wibbleBuffer = new UnsafeBuffer(wibbleBytes);
        final UnsafeBuffer wobbleBuffer = new UnsafeBuffer(wobbleBytes);

        assertThat(wibbleBuffer, is(not(wobbleBuffer)));
    }

    @Test
    void shouldEqualOnHashCode()
    {
        final UnsafeBuffer wibbleBufferOne = new UnsafeBuffer(wibbleBytes);
        final UnsafeBuffer wibbleBufferTwo = new UnsafeBuffer(wibbleBytes.clone());

        assertThat(wibbleBufferOne.hashCode(), is(wibbleBufferTwo.hashCode()));
    }

    @Test
    void shouldEqualOnCompareContents()
    {
        final UnsafeBuffer wibbleBufferOne = new UnsafeBuffer(wibbleBytes);
        final UnsafeBuffer wibbleBufferTwo = new UnsafeBuffer(wibbleBytes.clone());

        assertThat(wibbleBufferOne.compareTo(wibbleBufferTwo), is(0));
    }

    @Test
    void shouldCompareLessThanOnContents()
    {
        final UnsafeBuffer wibbleBuffer = new UnsafeBuffer(wibbleBytes);
        final UnsafeBuffer wobbleBuffer = new UnsafeBuffer(wobbleBytes);

        assertThat(wibbleBuffer.compareTo(wobbleBuffer), is(lessThan(0)));
    }

    @Test
    void shouldCompareGreaterThanOnContents()
    {
        final UnsafeBuffer wibbleBuffer = new UnsafeBuffer(wibbleBytes);
        final UnsafeBuffer wobbleBuffer = new UnsafeBuffer(wobbleBytes);

        assertThat(wobbleBuffer.compareTo(wibbleBuffer), is(greaterThan(0)));
    }

    @Test
    void shouldCompareLessThanOnContentsOfDifferingCapacity()
    {
        final UnsafeBuffer wibbleBuffer = new UnsafeBuffer(wibbleBytes);
        final UnsafeBuffer wibbleBuffer2 = new UnsafeBuffer(wibbleBytes2);

        assertThat(wibbleBuffer.compareTo(wibbleBuffer2), is(lessThan(0)));
    }

    @Test
    void shouldExposePositionAtWhichByteArrayGetsWrapped()
    {
        final UnsafeBuffer wibbleBuffer = new UnsafeBuffer(
            wibbleBytes, ADJUSTMENT_OFFSET, wibbleBytes.length - ADJUSTMENT_OFFSET);

        wibbleBuffer.putByte(0, VALUE);

        assertEquals(VALUE, wibbleBytes[wibbleBuffer.wrapAdjustment()]);
    }

    @Test
    void shouldExposePositionAtWhichHeapByteBufferGetsWrapped()
    {
        final ByteBuffer wibbleByteBuffer = ByteBuffer.wrap(wibbleBytes);
        shouldExposePositionAtWhichByteBufferGetsWrapped(wibbleByteBuffer);
    }

    @Test
    void shouldExposePositionAtWhichDirectByteBufferGetsWrapped()
    {
        final ByteBuffer wibbleByteBuffer = ByteBuffer.allocateDirect(wibbleBytes.length);
        shouldExposePositionAtWhichByteBufferGetsWrapped(wibbleByteBuffer);
    }

    @Test
    void shouldWrapValidRange()
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(new byte[8]);
        final UnsafeBuffer slice = new UnsafeBuffer();

        slice.wrap(buffer);
        slice.wrap(buffer, 0, 8);
        slice.wrap(buffer, 1, 7);
        slice.wrap(buffer, 2, 6);
        slice.wrap(buffer, 3, 5);
        slice.wrap(buffer, 4, 4);
        slice.wrap(buffer, 5, 3);
        slice.wrap(buffer, 6, 2);
        slice.wrap(buffer, 7, 1);
        slice.wrap(buffer, 8, 0);
    }

    @Test
    void shouldNotWrapInValidRange()
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(new byte[8]);
        final UnsafeBuffer slice = new UnsafeBuffer();

        assertThrows(IndexOutOfBoundsException.class, () -> slice.wrap(buffer, -1, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> slice.wrap(buffer, 0, -1));
        assertThrows(IndexOutOfBoundsException.class, () -> slice.wrap(buffer, 8, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> slice.wrap(buffer, 7, 3));
    }

    @ParameterizedTest
    @ValueSource(ints = { 123, -25 })
    void putIntAsciiShouldBoundsCheckBeforeWritingAnyData(final int value)
    {
        assumeTrue(UnsafeBuffer.SHOULD_BOUNDS_CHECK, "bounds check disabled!");

        final int index = 6;
        final UnsafeBuffer buffer = new UnsafeBuffer(new byte[8]);
        assertEquals(0, buffer.getByte(index));

        final IndexOutOfBoundsException exception =
            assertThrowsExactly(IndexOutOfBoundsException.class, () -> buffer.putIntAscii(index, value));
        assertEquals("Range [6, 6 + 3) out of bounds for length 8", exception.getMessage());

        assertEquals(0, buffer.getByte(index));
    }

    @ParameterizedTest
    @ValueSource(longs = { -251463777, 1234567890 })
    void putLongAsciiShouldBoundsCheckBeforeWritingAnyData(final long value)
    {
        assumeTrue(UnsafeBuffer.SHOULD_BOUNDS_CHECK, "bounds check disabled!");

        final int index = 1;
        final UnsafeBuffer buffer = new UnsafeBuffer(new byte[10]);
        assertEquals(0, buffer.getByte(index));

        final IndexOutOfBoundsException exception =
            assertThrowsExactly(IndexOutOfBoundsException.class, () -> buffer.putLongAscii(index, value));
        assertEquals("Range [1, 1 + 10) out of bounds for length 10", exception.getMessage());

        assertEquals(0, buffer.getByte(index));
    }

    @ParameterizedTest
    @MethodSource("byteOrders")
    void parseIntAsciiIsNotDependentOnTheBufferEndianness(final ByteOrder byteOrder)
    {
        final int index = 13;
        final int value = 1690021;
        final UnsafeBuffer buffer = new UnsafeBuffer(ByteBuffer.allocate(32).order(byteOrder));
        final int length = buffer.putIntAscii(index, value);

        assertEquals(value, buffer.parseIntAscii(index, length));
    }

    @ParameterizedTest
    @MethodSource("byteOrders")
    void parseLongAsciiIsNotDependentOnTheBufferEndianness(final ByteOrder byteOrder)
    {
        final int index = 4;
        final long value = 16900210032L;
        final UnsafeBuffer buffer = new UnsafeBuffer(ByteBuffer.allocate(64).order(byteOrder));
        final int length = buffer.putLongAscii(index, value);

        assertEquals(value, buffer.parseLongAscii(index, length));
    }

    @ParameterizedTest
    @ValueSource(ints = { 1, 2, 4 })
    void verifyAlignmentThrowsIllegalStateExceptionIfBufferCreatedFromImproperlyAlignedDirectByteBuffer(
        final int alignment)
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(allocateDirectAligned(99, alignment));
        assertThrowsExactly(IllegalStateException.class, buffer::verifyAlignment);
    }

    @Test
    void verifyAlignmentThrowsIllegalStateExceptionIfBufferCreatedFromAnUnalignedAddress()
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(1133, 8);
        assertThrowsExactly(IllegalStateException.class, buffer::verifyAlignment);
    }

    @ParameterizedTest
    @ValueSource(ints = { 8, 16, 64, 512 })
    void verifyAlignmentWorksIfDirectBufferAlignedOnEightByteBoundaries(final int alignment)
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(allocateDirectAligned(99, alignment));
        buffer.verifyAlignment();
    }

    @ParameterizedTest
    @MethodSource("directBuffers")
    void wrapDirectBuffer(final DirectBuffer src)
    {
        final UnsafeBuffer buffer = new UnsafeBuffer(src);

        assertSame(src.byteArray(), buffer.byteArray());
        assertSame(src.byteBuffer(), buffer.byteBuffer());
        assertEquals(src.capacity(), buffer.capacity());
        assertEquals(src.addressOffset(), buffer.addressOffset());
        assertEquals(src.wrapAdjustment(), buffer.wrapAdjustment());
    }

    @ParameterizedTest
    @MethodSource("directBuffers")
    void wrapDirectBufferWithOffsetAndLength(final DirectBuffer src)
    {
        final int offset = 3;
        final int length = 17;
        final UnsafeBuffer buffer = new UnsafeBuffer(src, offset, length);

        assertSame(src.byteArray(), buffer.byteArray());
        assertSame(src.byteBuffer(), buffer.byteBuffer());
        assertEquals(length, buffer.capacity());
        assertEquals(src.addressOffset() + offset, buffer.addressOffset());
        assertEquals(src.wrapAdjustment() + offset, buffer.wrapAdjustment());
    }

    private static void shouldExposePositionAtWhichByteBufferGetsWrapped(final ByteBuffer byteBuffer)
    {
        final UnsafeBuffer wibbleBuffer = new UnsafeBuffer(
            byteBuffer, ADJUSTMENT_OFFSET, byteBuffer.capacity() - ADJUSTMENT_OFFSET);

        wibbleBuffer.putByte(0, VALUE);

        assertEquals(VALUE, byteBuffer.get(wibbleBuffer.wrapAdjustment()));
    }

    private static List<ByteOrder> byteOrders()
    {
        return Arrays.asList(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN);
    }

    private static List<DirectBuffer> directBuffers()
    {
        final DirectBuffer mockBuffer = mock(DirectBuffer.class);
        when(mockBuffer.wrapAdjustment()).thenReturn(11);
        when(mockBuffer.capacity()).thenReturn(99);
        final byte[] mockByteArray = new byte[5];
        when(mockBuffer.byteArray()).thenReturn(mockByteArray);
        when(mockBuffer.byteBuffer()).thenReturn(ByteBuffer.allocate(4));
        return Arrays.asList(
            new ExpandableArrayBuffer(64),
            new ExpandableDirectByteBuffer(64),
            new UnsafeBuffer(ByteBuffer.allocate(64)),
            mockBuffer);
    }

    @Test
    public void wrapForRawMemoryAddressShouldResetWrapAdjustment()
    {
        final UnsafeBuffer buffer = new UnsafeBuffer();

        // first we set a non zero wrap adjustment
        final byte[] array = new byte[100];
        buffer.wrap(array, 25, 50);

        // now a wrap is done with a raw memory address which should reset the wrap adjustment.
        final ByteBuffer directBuffer = ByteBuffer.allocateDirect(64);
        final long address = BufferUtil.address(directBuffer);
        buffer.wrap(address, 64);

        assertEquals(0, buffer.wrapAdjustment());
    }

    @Test
    void shouldBoundsCheckPrimitiveAccessAtEndOfBuffer()
    {
        assumeTrue(UnsafeBuffer.SHOULD_BOUNDS_CHECK, "bounds check disabled!");

        final UnsafeBuffer buffer = new UnsafeBuffer(new byte[8]);

        buffer.putLong(0, Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, buffer.getLong(0));
        buffer.putInt(4, Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, buffer.getInt(4));
        buffer.putShort(6, Short.MAX_VALUE);
        assertEquals(Short.MAX_VALUE, buffer.getShort(6));
        buffer.putByte(7, Byte.MAX_VALUE);
        assertEquals(Byte.MAX_VALUE, buffer.getByte(7));

        assertThrows(IndexOutOfBoundsException.class, () -> buffer.getLong(1));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.putLong(1, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.getInt(5));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.putInt(5, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.getShort(7));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.putShort(7, (short)0));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.getByte(8));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.putByte(8, (byte)0));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.getLong(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.getLong(Integer.MAX_VALUE));
    }

    @ParameterizedTest
    @ValueSource(ints = { Integer.MIN_VALUE, -1 })
    void shouldNotWrapWithNegativeLength(final int length)
    {
        assumeTrue(UnsafeBuffer.SHOULD_BOUNDS_CHECK, "bounds check disabled!");

        final UnsafeBuffer buffer = new UnsafeBuffer();
        assertThrowsExactly(IndexOutOfBoundsException.class, () -> buffer.wrap(0, length));
        assertThrowsExactly(IndexOutOfBoundsException.class, () -> new UnsafeBuffer(0, length));

        final DirectBuffer source = mock(DirectBuffer.class);
        when(source.capacity()).thenReturn(length);
        assertThrowsExactly(IndexOutOfBoundsException.class, () -> buffer.wrap(source));
        assertThrowsExactly(IndexOutOfBoundsException.class, () -> new UnsafeBuffer(source));
    }
}
