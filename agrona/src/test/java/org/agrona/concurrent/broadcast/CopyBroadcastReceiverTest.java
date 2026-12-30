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
package org.agrona.concurrent.broadcast;

import org.agrona.ExpandableArrayBuffer;
import org.agrona.MutableDirectBuffer;
import org.agrona.concurrent.MessageHandler;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.ByteBuffer;

import static org.agrona.BitUtil.SIZE_OF_INT;
import static org.agrona.BitUtil.SIZE_OF_LONG;
import static org.agrona.concurrent.broadcast.RecordDescriptor.PADDING_MSG_TYPE_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class CopyBroadcastReceiverTest
{
    private static final int MSG_TYPE_ID = 7;
    private static final int CAPACITY = 1024;
    private static final int TAIL_INTENT_COUNTER_INDEX =
        CAPACITY + BroadcastBufferDescriptor.TAIL_INTENT_COUNTER_OFFSET;

    private final LappingBuffer buffer = new LappingBuffer();
    private final BroadcastTransmitter transmitter = new BroadcastTransmitter(buffer);
    private final UnsafeBuffer message = new UnsafeBuffer(new byte[48]);
    private final MessageHandler handler = mock(MessageHandler.class);

    @Test
    void shouldReceiveMessage()
    {
        final MutableDirectBuffer scratchBuffer = new ExpandableArrayBuffer();
        final CopyBroadcastReceiver receiver =
            new CopyBroadcastReceiver(new BroadcastReceiver(buffer), scratchBuffer);
        transmitter.transmit(MSG_TYPE_ID, message, 0, SIZE_OF_LONG);

        assertEquals(1, receiver.receive(handler));
        assertEquals(0, receiver.receive(handler));

        verify(handler).onMessage(eq(MSG_TYPE_ID), any(), eq(0), eq(SIZE_OF_LONG));
    }

    @ParameterizedTest
    @CsvSource({
        "true, 1000000, 1",
        "false, 1000000, 1",
        "true, -1000000, 1",
        "false, -1000000, 1",
        "true, 1000000, " + PADDING_MSG_TYPE_ID,
        "false, 1000000, " + PADDING_MSG_TYPE_ID
    })
    void shouldDetectRecordOverwrittenBeforeItsHeaderIsRead(
        final boolean isExpandable, final int overwrittenLength, final int overwrittenTypeId)
    {
        // The second record does not start at a record boundary once the buffer is lapped.
        transmitter.transmit(MSG_TYPE_ID, message, 0, SIZE_OF_LONG);
        transmitter.transmit(MSG_TYPE_ID, message, 0, SIZE_OF_LONG);

        final MutableDirectBuffer scratchBuffer =
            isExpandable ? new ExpandableArrayBuffer() : new UnsafeBuffer(new byte[4096]);
        final CopyBroadcastReceiver receiver =
            new CopyBroadcastReceiver(new BroadcastReceiver(buffer), scratchBuffer);

        for (int i = 0; i < message.capacity(); i += SIZE_OF_LONG)
        {
            message.putInt(i, overwrittenLength);
            message.putInt(i + SIZE_OF_INT, overwrittenTypeId);
        }
        buffer.lapAfterNextValidation = true;

        final IllegalStateException exception =
            assertThrows(IllegalStateException.class, () -> receiver.receive(handler));
        assertEquals("unable to keep up with broadcast", exception.getMessage());
        verifyNoInteractions(handler);
    }

    @ParameterizedTest
    @CsvSource({
        "1000000, 1",
        "1000000, " + PADDING_MSG_TYPE_ID,
        "1600, 1",
        "2000, " + PADDING_MSG_TYPE_ID
    })
    void shouldKeepReceivingAfterRecordOverwrittenBeforeItsHeaderIsRead(
        final int overwrittenLength, final int overwrittenTypeId)
    {
        transmitter.transmit(MSG_TYPE_ID, message, 0, SIZE_OF_LONG);
        transmitter.transmit(MSG_TYPE_ID, message, 0, SIZE_OF_LONG);

        final CopyBroadcastReceiver receiver =
            new CopyBroadcastReceiver(new BroadcastReceiver(buffer), new ExpandableArrayBuffer());

        for (int i = 0; i < message.capacity(); i += SIZE_OF_LONG)
        {
            message.putInt(i, overwrittenLength);
            message.putInt(i + SIZE_OF_INT, overwrittenTypeId);
        }
        buffer.lapAfterNextValidation = true;
        assertThrows(IllegalStateException.class, () -> receiver.receive(handler));

        // The next call reports the lap and moves on to the latest record.
        transmitter.transmit(MSG_TYPE_ID, message, 0, SIZE_OF_LONG);
        assertThrows(IllegalStateException.class, () -> receiver.receive(handler));
        assertEquals(1, receiver.broadcastReceiver().lappedCount());

        transmitter.transmit(MSG_TYPE_ID, message, 0, SIZE_OF_LONG);
        assertEquals(1, receiver.receive(handler));
    }

    /**
     * Lets the transmitter lap the receiver straight after the receiver has read the tail intent counter.
     */
    private final class LappingBuffer extends UnsafeBuffer
    {
        private boolean lapAfterNextValidation;

        LappingBuffer()
        {
            super(ByteBuffer.allocateDirect(CAPACITY + BroadcastBufferDescriptor.TRAILER_LENGTH));
        }

        @Override
        public long getLongVolatile(final int index)
        {
            final long value = super.getLongVolatile(index);
            if (lapAfterNextValidation && TAIL_INTENT_COUNTER_INDEX == index)
            {
                lapAfterNextValidation = false;
                for (int i = 0; i < 2 * CAPACITY / message.capacity(); i++)
                {
                    transmitter.transmit(MSG_TYPE_ID, message, 0, message.capacity());
                }
            }

            return value;
        }
    }
}
