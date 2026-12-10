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

import org.agrona.AbstractMutableDirectBuffer;
import org.agrona.BufferUtil;
import org.agrona.DirectBuffer;
import org.agrona.UnsafeApi;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;

import static org.agrona.BitUtil.*;
import static org.agrona.BufferUtil.*;
import static org.agrona.collections.ArrayUtil.EMPTY_BYTE_ARRAY;

/**
 * Supports regular, byte ordered, and atomic (memory ordered) access to an underlying buffer. The buffer can be a
 * byte[], one of the various {@link ByteBuffer} implementations, or an off Java heap memory address.
 * <p>
 * {@link ByteOrder} of a wrapped buffer is not applied to the {@link UnsafeBuffer}. {@link UnsafeBuffer}s are
 * effectively stateless and can be used concurrently, the wrapping methods are an exception. To control
 * {@link ByteOrder} use the appropriate method with the {@link ByteOrder} overload.
 * <p>
 * <b>Note:</b> This class has a natural ordering that is inconsistent with equals.
 * Types may be different but equal on buffer contents.
 * <p>
 * <b>Note:</b> The wrap methods on this class are not thread safe. Concurrent access should only happen after a
 * successful wrap.
 */
@SuppressWarnings("removal")
public class UnsafeBuffer extends AbstractMutableDirectBuffer implements AtomicBuffer
{
    /**
     * Buffer alignment in bytes to ensure atomic word accesses.
     *
     * @see AtomicBuffer#ALIGNMENT
     */
    public static final int ALIGNMENT = AtomicBuffer.ALIGNMENT;

    /**
     * Should bounds-checks operations be done or not. Controlled by the
     * {@link DirectBuffer#DISABLE_BOUNDS_CHECKS_PROP_NAME} system property.
     *
     * @see DirectBuffer#DISABLE_BOUNDS_CHECKS_PROP_NAME
     */
    public static final String DISABLE_BOUNDS_CHECKS_PROP_NAME = DirectBuffer.DISABLE_BOUNDS_CHECKS_PROP_NAME;

    /**
     * Should bounds-checks operations be done or not. Controlled by the
     * {@link DirectBuffer#DISABLE_BOUNDS_CHECKS_PROP_NAME} system property.
     *
     * @see DirectBuffer#DISABLE_BOUNDS_CHECKS_PROP_NAME
     */
    public static final boolean SHOULD_BOUNDS_CHECK = DirectBuffer.SHOULD_BOUNDS_CHECK;

    private ByteBuffer byteBuffer;
    private int wrapAdjustment;

    /**
     * Empty constructor for a reusable wrapper buffer.
     */
    @SuppressWarnings("this-escape")
    public UnsafeBuffer()
    {
        wrap(EMPTY_BYTE_ARRAY);
    }

    /**
     * Attach a view to a {@code byte[]} for providing direct access.
     *
     * @param buffer to which the view is attached.
     * @see #wrap(byte[])
     */
    @SuppressWarnings("this-escape")
    public UnsafeBuffer(final byte[] buffer)
    {
        wrap(buffer);
    }

    /**
     * Attach a view to a {@code byte[]} for providing direct access.
     *
     * @param buffer to which the view is attached.
     * @param offset in bytes within the buffer to begin.
     * @param length in bytes of the buffer included in the view.
     * @see #wrap(byte[], int, int)
     */
    @SuppressWarnings("this-escape")
    public UnsafeBuffer(final byte[] buffer, final int offset, final int length)
    {
        wrap(buffer, offset, length);
    }

    /**
     * Attach a view to a {@link ByteBuffer} for providing direct access, the {@link ByteBuffer} can be
     * heap based or direct.
     *
     * @param buffer to which the view is attached.
     */
    @SuppressWarnings("this-escape")
    public UnsafeBuffer(final ByteBuffer buffer)
    {
        wrap(buffer);
    }

    /**
     * Attach a view to a {@link ByteBuffer} for providing direct access, the {@link ByteBuffer} can be
     * heap based or direct.
     *
     * @param buffer to which the view is attached.
     * @param offset in bytes within the buffer to begin.
     * @param length in bytes of the buffer included in the view.
     */
    @SuppressWarnings("this-escape")
    public UnsafeBuffer(final ByteBuffer buffer, final int offset, final int length)
    {
        wrap(buffer, offset, length);
    }

    /**
     * Attach a view to an existing {@link DirectBuffer}.
     *
     * @param buffer to which the view is attached.
     */
    @SuppressWarnings("this-escape")
    public UnsafeBuffer(final DirectBuffer buffer)
    {
        wrap(buffer);
    }

    /**
     * Attach a view to an existing {@link DirectBuffer}.
     *
     * @param buffer to which the view is attached.
     * @param offset in bytes within the buffer to begin.
     * @param length in bytes of the buffer included in the view.
     */
    @SuppressWarnings("this-escape")
    public UnsafeBuffer(final DirectBuffer buffer, final int offset, final int length)
    {
        wrap(buffer, offset, length);
    }

    /**
     * Attach a view to an off-heap memory region by address. This is useful for interacting with native libraries.
     *
     * @param address where the memory begins off-heap.
     * @param length  of the buffer from the given address.
     */
    @SuppressWarnings("this-escape")
    public UnsafeBuffer(final long address, final int length)
    {
        wrap(address, length);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void wrap(final byte[] buffer)
    {
        capacity = buffer.length;
        addressOffset = ARRAY_BASE_OFFSET;
        byteBuffer = null;
        wrapAdjustment = 0;

        if (buffer != byteArray)
        {
            byteArray = buffer;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void wrap(final byte[] buffer, final int offset, final int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(offset, length, buffer.length);
        }

        capacity = length;
        addressOffset = ARRAY_BASE_OFFSET + offset;
        byteBuffer = null;
        wrapAdjustment = offset;

        if (buffer != byteArray)
        {
            byteArray = buffer;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void wrap(final ByteBuffer buffer)
    {
        capacity = buffer.capacity();

        if (buffer != byteBuffer)
        {
            byteBuffer = buffer;
        }

        if (buffer.isDirect())
        {
            byteArray = null;
            addressOffset = address(buffer);
            wrapAdjustment = 0;
        }
        else
        {
            byteArray = BufferUtil.array(buffer);
            final int arrayOffset = arrayOffset(buffer);
            addressOffset = ARRAY_BASE_OFFSET + arrayOffset;
            wrapAdjustment = arrayOffset;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void wrap(final ByteBuffer buffer, final int offset, final int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(offset, length, buffer.capacity());
        }

        capacity = length;

        if (buffer != byteBuffer)
        {
            byteBuffer = buffer;
        }

        if (buffer.isDirect())
        {
            byteArray = null;
            addressOffset = address(buffer) + offset;
            wrapAdjustment = offset;
        }
        else
        {
            byteArray = BufferUtil.array(buffer);
            final int totalOffset = arrayOffset(buffer) + offset;
            addressOffset = ARRAY_BASE_OFFSET + totalOffset;
            wrapAdjustment = totalOffset;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void wrap(final DirectBuffer buffer)
    {
        final int bufferCapacity = buffer.capacity();
        if (SHOULD_BOUNDS_CHECK && bufferCapacity < 0)
        {
            throw new IndexOutOfBoundsException("negative capacity: " + bufferCapacity);
        }

        capacity = bufferCapacity;
        addressOffset = buffer.addressOffset();
        wrapAdjustment = buffer.wrapAdjustment();

        final byte[] array = buffer.byteArray();
        if (array != this.byteArray)
        {
            this.byteArray = array;
        }

        final ByteBuffer byteBuffer = buffer.byteBuffer();
        if (byteBuffer != this.byteBuffer)
        {
            this.byteBuffer = byteBuffer;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void wrap(final DirectBuffer buffer, final int offset, final int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(offset, length, buffer.capacity());
        }

        capacity = length;
        addressOffset = buffer.addressOffset() + offset;
        wrapAdjustment = buffer.wrapAdjustment() + offset;

        final byte[] array = buffer.byteArray();
        if (array != this.byteArray)
        {
            this.byteArray = array;
        }

        final ByteBuffer byteBuffer = buffer.byteBuffer();
        if (byteBuffer != this.byteBuffer)
        {
            this.byteBuffer = byteBuffer;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void wrap(final long address, final int length)
    {
        if (SHOULD_BOUNDS_CHECK && length < 0)
        {
            throw new IndexOutOfBoundsException("negative length: " + length);
        }

        capacity = length;
        addressOffset = address;
        byteArray = null;
        byteBuffer = null;
        wrapAdjustment = 0;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ByteBuffer byteBuffer()
    {
        return byteBuffer;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int wrapAdjustment()
    {
        return wrapAdjustment;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isExpandable()
    {
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void verifyAlignment()
    {
        if (null != byteArray)
        {
            final String msg = "AtomicBuffer was created from a byte[] and is not correctly aligned by " + ALIGNMENT;
            if (STRICT_ALIGNMENT_CHECKS)
            {
                throw new IllegalStateException(msg);
            }
            else
            {
                System.err.println(msg);
            }
        }
        else if (0 != (addressOffset & (ALIGNMENT - 1)))
        {
            throw new IllegalStateException(
                "AtomicBuffer is not correctly aligned: addressOffset=" + addressOffset + " is not divisible by " +
                ALIGNMENT);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long getLongVolatile(final int index)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        return UnsafeApi.getLongVolatile(byteArray, addressOffset + index);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putLongVolatile(final int index, final long value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        UnsafeApi.putLongVolatile(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long getLongAcquire(final int index)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        return UnsafeApi.getLongAcquire(byteArray, addressOffset + index);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putLongOrdered(final int index, final long value)
    {
        putLongRelease(index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putLongRelease(final int index, final long value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        UnsafeApi.putLongRelease(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long addLongOrdered(final int index, final long increment)
    {
        return addLongRelease(index, increment);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long addLongRelease(final int index, final long increment)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        return UnsafeApi.getAndAddLongRelease(byteArray, addressOffset + index, increment);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putLongOpaque(final int index, final long value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        UnsafeApi.putLongOpaque(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long getLongOpaque(final int index)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        return UnsafeApi.getLongOpaque(byteArray, addressOffset + index);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long addLongOpaque(final int index, final long increment)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        final long oldValue = UnsafeApi.getLongOpaque(byteArray, addressOffset + index);
        final long newValue = oldValue + increment;
        UnsafeApi.putLongOpaque(byteArray, addressOffset + index, newValue);
        return oldValue;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean compareAndSetLong(final int index, final long expectedValue, final long updateValue)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        return UnsafeApi.compareAndSetLong(byteArray, addressOffset + index, expectedValue, updateValue);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long compareAndExchangeLong(final int index, final long expectedValue, final long updateValue)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        return UnsafeApi.compareAndExchangeLong(byteArray, addressOffset + index, expectedValue, updateValue);
    }


    /**
     * {@inheritDoc}
     */
    @Override
    public long getAndSetLong(final int index, final long value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        return UnsafeApi.getAndSetLong(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long getAndAddLong(final int index, final long delta)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_LONG);
        }

        return UnsafeApi.getAndAddLong(byteArray, addressOffset + index, delta);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int getIntVolatile(final int index)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        return UnsafeApi.getIntVolatile(byteArray, addressOffset + index);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putIntVolatile(final int index, final int value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        UnsafeApi.putIntVolatile(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int getIntAcquire(final int index)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        return UnsafeApi.getIntAcquire(byteArray, addressOffset + index);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putIntOrdered(final int index, final int value)
    {
        putIntRelease(index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putIntRelease(final int index, final int value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        UnsafeApi.putIntRelease(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int addIntOrdered(final int index, final int increment)
    {
        return addIntRelease(index, increment);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int addIntRelease(final int index, final int increment)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        return UnsafeApi.getAndAddIntRelease(byteArray, addressOffset + index, increment);
    }


    /**
     * {@inheritDoc}
     */
    @Override
    public void putIntOpaque(final int index, final int value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        UnsafeApi.putIntOpaque(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int getIntOpaque(final int index)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        return UnsafeApi.getIntOpaque(byteArray, addressOffset + index);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int addIntOpaque(final int index, final int increment)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        final int oldValue = UnsafeApi.getIntOpaque(byteArray, addressOffset + index);
        final int newValue = oldValue + increment;
        UnsafeApi.putIntOpaque(byteArray, addressOffset + index, newValue);
        return oldValue;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean compareAndSetInt(final int index, final int expectedValue, final int updateValue)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        return UnsafeApi.compareAndSetInt(byteArray, addressOffset + index, expectedValue, updateValue);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int compareAndExchangeInt(final int index, final int expectedValue, final int updateValue)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        return UnsafeApi.compareAndExchangeInt(byteArray, addressOffset + index, expectedValue, updateValue);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int getAndSetInt(final int index, final int value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        return UnsafeApi.getAndSetInt(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int getAndAddInt(final int index, final int delta)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_INT);
        }

        return UnsafeApi.getAndAddInt(byteArray, addressOffset + index, delta);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public short getShortVolatile(final int index)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_SHORT);
        }

        return UnsafeApi.getShortVolatile(byteArray, addressOffset + index);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putShortVolatile(final int index, final short value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_SHORT);
        }

        UnsafeApi.putShortVolatile(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public byte getByteVolatile(final int index)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_BYTE);
        }

        return UnsafeApi.getByteVolatile(byteArray, addressOffset + index);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putByteVolatile(final int index, final byte value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_BYTE);
        }

        UnsafeApi.putByteVolatile(byteArray, addressOffset + index, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public char getCharVolatile(final int index)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_CHAR);
        }

        return UnsafeApi.getCharVolatile(byteArray, addressOffset + index);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void putCharVolatile(final int index, final char value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, SIZE_OF_CHAR);
        }

        UnsafeApi.putCharVolatile(byteArray, addressOffset + index, value);
    }


    /**
     * {@inheritDoc}
     */
    @Override
    public String toString()
    {
        return "UnsafeBuffer{" +
            "addressOffset=" + addressOffset +
            ", capacity=" + capacity +
            ", byteArray=" + (null == byteArray ? "null" : ("byte[" + byteArray.length + "]")) +
            ", byteBuffer=" + byteBuffer +
            '}';
    }

    @Override
    protected final void ensureCapacity(final int index, final int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheck0(index, length);
        }
    }

    @Override
    protected final void ensureCapacityPrimitive(final int index, final int size)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            boundsCheckPrimitive(index, size);
        }
    }
}
