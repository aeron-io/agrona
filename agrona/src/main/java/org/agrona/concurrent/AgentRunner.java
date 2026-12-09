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

import org.agrona.ErrorHandler;
import org.agrona.concurrent.affinity.ThreadAffinity;
import org.agrona.concurrent.status.AtomicCounter;

import java.nio.channels.ClosedByInterruptException;
import java.util.Objects;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Agent runner containing an {@link Agent} which is run on a {@link Thread}.
 * <p>
 * <b>Note:</b> An instance should only be started once and then discarded, it should not be reused.
 */
public class AgentRunner implements Runnable, AutoCloseable
{
    /**
     * Indicates that the runner is being closed.
     */
    @SuppressWarnings("InstantiatingAThreadWithDefaultRunMethod")
    public static final Thread TOMBSTONE = new Thread();

    /**
     * Default retry timeout for closing.
     */
    public static final int RETRY_CLOSE_TIMEOUT_MS = 5000;

    private volatile boolean isRunning = true;
    private volatile boolean isClosed = false;

    private final AtomicCounter errorCounter;
    private final ErrorHandler errorHandler;
    private final IdleStrategy idleStrategy;
    private final Agent agent;
    private final int threadAffinity;
    private final AtomicReference<Thread> thread = new AtomicReference<>();

    /**
     * Create an agent runner and initialise it.
     *
     * @param idleStrategy to use for Agent run loop
     * @param errorHandler to be called if an {@link Throwable} is encountered
     * @param errorCounter to be incremented each time an exception is encountered. This may be null.
     * @param agent        to be run in this thread.
     */
    public AgentRunner(
        final IdleStrategy idleStrategy,
        final ErrorHandler errorHandler,
        final AtomicCounter errorCounter,
        final Agent agent)
    {
        this(idleStrategy, errorHandler, errorCounter, agent, ThreadAffinity.NO_AFFINITY);
    }

    /**
     * Create an agent runner and initialise it.
     *
     * @param idleStrategy   to use for Agent run loop
     * @param errorHandler   to be called if an {@link Throwable} is encountered
     * @param errorCounter   to be incremented each time an exception is encountered. This may be null.
     * @param agent          to be run in this thread.
     * @param threadAffinity CPU core to pin the agent thread to, or {@link ThreadAffinity#NO_AFFINITY}.
     */
    public AgentRunner(
        final IdleStrategy idleStrategy,
        final ErrorHandler errorHandler,
        final AtomicCounter errorCounter,
        final Agent agent,
        final int threadAffinity)
    {
        Objects.requireNonNull(idleStrategy, "idleStrategy");
        Objects.requireNonNull(errorHandler, "errorHandler");
        Objects.requireNonNull(agent, "agent");

        this.idleStrategy = idleStrategy;
        this.errorHandler = errorHandler;
        this.errorCounter = errorCounter;
        this.agent = agent;
        this.threadAffinity = threadAffinity;
    }

    /**
     * Start the given agent runner on a new thread.
     *
     * @param runner the agent runner to start.
     * @return the new thread that has been started.
     */
    public static Thread startOnThread(final AgentRunner runner)
    {
        return startOnThread(runner, Thread::new);
    }

    /**
     * Start the given agent runner on a new thread.
     *
     * @param runner        the agent runner to start.
     * @param threadFactory the factory to use to create the thread.
     * @return the new thread that has been started.
     */
    public static Thread startOnThread(final AgentRunner runner, final ThreadFactory threadFactory)
    {
        final Thread thread = threadFactory.newThread(runner);
        thread.setName(runner.agent().roleName());
        thread.start();

        return thread;
    }

    /**
     * The {@link Agent} which is contained.
     *
     * @return {@link Agent} being contained.
     */
    public Agent agent()
    {
        return agent;
    }

    /**
     * Has the {@link Agent} been running.
     *
     * @return has the {@link Agent} been started successfully and not closed?
     */
    public boolean isRunning()
    {
        return isRunning;
    }

    /**
     * Has the {@link Agent} been closed.
     *
     * @return has the {@link Agent} been closed?
     */
    public boolean isClosed()
    {
        return isClosed;
    }

    /**
     * Get the thread which is running that {@link Agent}.
     * <p>
     * If null then the runner has not been started. If {@link #TOMBSTONE} then the runner is being closed.
     *
     * @return the thread running the {@link Agent}.
     */
    public Thread thread()
    {
        return thread.get();
    }

    /**
     * Run an {@link Agent}.
     * <p>
     * If thread affinity was specified when this {@link AgentRunner} was created it will be applied
     * <em><strong>after</strong></em> {@link Agent#onStart()} is called, i.e. to ensure that any auxiliary threads
     * started in {@code onStart} do not interfere with the pinned runner thread.
     * <p>
     * This method does not return until the run loop is stopped via {@link #close()}.
     */
    @Override
    public void run()
    {
        if (thread.compareAndSet(null, Thread.currentThread()))
        {
            try
            {
                agent.onStart();
                if (ThreadAffinity.NO_AFFINITY != threadAffinity)
                {
                    ThreadAffinity.setAffinity(ThreadAffinity.CURRENT_THREAD, new int[]{ threadAffinity });
                }
            }
            catch (final Throwable t)
            {
                isRunning = false;
                errorHandler.onError(t);
                if (t instanceof Error)
                {
                    throw (Error)t;
                }
            }

            workLoop(idleStrategy, agent);

            try
            {
                agent.onClose();
            }
            catch (final Throwable t)
            {
                errorHandler.onError(t);
                if (t instanceof Error)
                {
                    throw (Error)t;
                }
            }
            finally
            {
                isClosed = true;
            }
        }
    }

    /**
     * Stop the running Agent and cleanup.
     * <p>
     * This is equivalent to calling {@link AgentRunner#close(int, Consumer)}
     * using the default {@link AgentRunner#RETRY_CLOSE_TIMEOUT_MS} value and a
     * {@code null} action.
     */
    @Override
    public final void close()
    {
        close(RETRY_CLOSE_TIMEOUT_MS, null);
    }

    /**
     * Stop the running Agent and cleanup.
     * <p>
     * This will wait for the work loop to exit. The close timeout parameter
     * controls how long we should wait before retrying to stop the agent by
     * interrupting the thread.
     * <p>
     * <em><strong>NOTE:</strong> if the caller thread is interrupted while invoking this method then the agent thread
     * will be interrupted as well but the loop <strong>will not</strong> exit until the agent thread fully terminates.
     * </em>
     * <p>
     * An optional action can be invoked whenever we time out while waiting
     * which accepts the agent runner thread as the parameter (e.g. to obtain
     * and log a stack trace from the thread). If the action is {@code null}, a message
     * is written to {@code stderr}. Please note that a retry close timeout of zero
     * waits indefinitely, in which case the fail action is only called on interrupt.
     *
     * @param retryCloseTimeoutMs timeout in milliseconds that defines how long to wait before interrupting the agent
     *                            thread.
     * @param closeFailAction     function to invoke before retrying after close timeout.
     */
    public final void close(final int retryCloseTimeoutMs, final Consumer<Thread> closeFailAction)
    {
        if (isClosed)
        {
            return;
        }

        isRunning = false;

        final Thread thread = this.thread.getAndSet(TOMBSTONE);
        if (null == thread)
        {
            try
            {
                agent.onClose();
            }
            catch (final Throwable t)
            {
                errorHandler.onError(t);
                if (t instanceof Error)
                {
                    throw (Error)t;
                }
            }
            finally
            {
                isClosed = true;
            }
        }
        else if (TOMBSTONE != thread)
        {
            boolean wasInterrupted = false;
            try
            {
                while (thread.isAlive())
                {
                    try
                    {
                        if (wasInterrupted && !thread.isInterrupted())
                        {
                            failAction(closeFailAction, thread, "close interrupted");
                            thread.interrupt();
                        }

                        thread.join(retryCloseTimeoutMs);

                        if (thread.isAlive())
                        {
                            failAction(closeFailAction, thread, "timeout");
                            if (!thread.isInterrupted())
                            {
                                thread.interrupt();
                            }
                        }
                    }
                    catch (final InterruptedException ignore)
                    {
                        wasInterrupted = true;
                    }
                }
            }
            finally
            {
                if (wasInterrupted)
                {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private void failAction(final Consumer<Thread> closeFailAction, final Thread thread, final String message)
    {
        if (null == closeFailAction)
        {
            System.err.println(agent.roleName() + " failed to close due to " + message + ", retrying...");
        }
        else
        {
            closeFailAction.accept(thread);
        }
    }

    private void workLoop(final IdleStrategy idleStrategy, final Agent agent)
    {
        while (isRunning)
        {
            doWork(idleStrategy, agent);
        }
    }

    private void doWork(final IdleStrategy idleStrategy, final Agent agent)
    {
        try
        {
            final int workCount = agent.doWork();
            idleStrategy.idle(workCount);
            if (workCount <= 0 && Thread.currentThread().isInterrupted())
            {
                isRunning = false;
            }
        }
        catch (final InterruptedException | ClosedByInterruptException ignore)
        {
            isRunning = false;
            Thread.currentThread().interrupt();
        }
        catch (final AgentTerminationException ex)
        {
            isRunning = false;
            if (!ex.isExpected())
            {
                handleError(ex);
            }
        }
        catch (final Throwable t)
        {
            if (Thread.currentThread().isInterrupted())
            {
                isRunning = false;
            }

            handleError(t);
            if (isRunning && Thread.currentThread().isInterrupted())
            {
                isRunning = false;
            }

            if (t instanceof Error)
            {
                throw (Error)t;
            }
        }
    }

    private void handleError(final Throwable throwable)
    {
        if (null != errorCounter && isRunning && !errorCounter.isClosed())
        {
            errorCounter.increment();
        }

        errorHandler.onError(throwable);
    }
}
