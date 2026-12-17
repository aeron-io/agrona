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

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/**
 * Utilities for inspecting the system.
 */
public final class SystemUtil
{
    /**
     * PID value if a process id could not be determined. This value should be equal to a kernel only process
     * id for the platform so that it does not indicate a real process id.
     */
    public static final long PID_NOT_FOUND = 0;

    /**
     * Value a {@link System#getProperties()} can be set to so that {@code null} will be returned as if the property
     * was not set.
     *
     * @see #getProperty(String)
     */
    public static final String NULL_PROPERTY_VALUE = "@null";

    private static final long ONE_GIGABYTE = 1024 * 1024 * 1024;
    private static final long ONE_MEGABYTE = 1024 * 1024;
    private static final long ONE_KILOBYTE = 1024;
    private static final long MAX_G_VALUE = Long.MAX_VALUE / ONE_GIGABYTE;
    private static final long MAX_M_VALUE = Long.MAX_VALUE / ONE_MEGABYTE;
    private static final long MAX_K_VALUE = Long.MAX_VALUE / ONE_KILOBYTE;

    private static final long ONE_MICROSECOND_NS = 1_000L;
    private static final long ONE_MILLISECOND_NS = ONE_MICROSECOND_NS * 1000;
    private static final long ONE_SECOND_NS = ONE_MILLISECOND_NS * 1000;

    private static final String OS_NAME;
    private static final String OS_ARCH;
    private static final long PID;

    static
    {
        OS_NAME = System.getProperty("os.name").toLowerCase();
        OS_ARCH = System.getProperty("os.arch", "unknown");
        PID = ProcessHandle.current().pid();
    }

    private SystemUtil()
    {
    }

    /**
     * Get the name of the operating system as a lower case String.
     * <p>
     * This is what is returned from {@code System.getProperty("os.name").toLowerCase()}.
     *
     * @return the name of the operating system as a lower case String.
     */
    public static String osName()
    {
        return OS_NAME;
    }

    /**
     * Returns the name of the operating system architecture.
     * <p>
     * This is the same a calling the {@code System.getProperty("os.arch", "unknown")}.
     *
     * @return name of the operating system architecture or {@code unknown}.
     */
    public static String osArch()
    {
        return OS_ARCH;
    }

    /**
     * Return the current process id from the OS.
     *
     * @return current process id or {@link #PID_NOT_FOUND} if PID was not found.
     * @see #PID_NOT_FOUND
     */
    public static long getPid()
    {
        return PID;
    }

    /**
     * Is the operating system likely to be Windows based on {@link #osName()}.
     *
     * @return {@code true} if the operating system is likely to be Windows based on {@link #osName()}.
     */
    public static boolean isWindows()
    {
        return OS_NAME.startsWith("win");
    }

    /**
     * Is the operating system likely to be Linux based on {@link #osName()}.
     *
     * @return {@code true} if the operating system is likely to be Linux based on {@link #osName()}.
     */
    public static boolean isLinux()
    {
        return OS_NAME.contains("linux");
    }

    /**
     * Is the operating system likely to be macOS based on {@link #osName()}.
     *
     * @return {@code true} if the operating system is likely to be macOS based on {@link #osName()}.
     */
    public static boolean isMac()
    {
        return OS_NAME.startsWith("mac");
    }

    /**
     * Is the operating system architecture ({@link #osArch()}) represents an x86-based system.
     *
     * @return {@code true} if the operating system architecture represents an x86-based system.
     */
    public static boolean isX64Arch()
    {
        return isX64Arch(OS_ARCH);
    }

    /**
     * Is a debugger attached to the JVM.
     *
     * @return {@code true} if attached otherwise false.
     */
    public static boolean isDebuggerAttached()
    {
        final RuntimeMXBean runtimeMXBean = ManagementFactory.getRuntimeMXBean();

        for (final String arg : runtimeMXBean.getInputArguments())
        {
            if (arg.contains("-agentlib:jdwp"))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * The system property for <code>java.io.tmpdir</code> and ensuring a {@link File#separator} is at the end.
     *
     * @return tmp directory for the runtime.
     */
    public static String tmpDirName()
    {
        //codeql[java/local-temp-file-or-directory-information-disclosure]
        String tmpDirName = System.getProperty("java.io.tmpdir");
        if (!tmpDirName.endsWith(File.separator))
        {
            tmpDirName += File.separator;
        }

        return tmpDirName;
    }

    /**
     * Get a formatted dump of all threads with associated state and stack traces.
     *
     * @return a formatted dump of all threads with associated state and stack traces.
     */
    public static String threadDump()
    {
        final StringBuilder sb = new StringBuilder();
        threadDump(sb);

        return sb.toString();
    }

    /**
     * Write a formatted dump of all threads with associated state and stack traces to a provided {@link StringBuilder}.
     *
     * @param sb to write the thread dump to.
     */
    public static void threadDump(final StringBuilder sb)
    {
        final ThreadMXBean mxBean = ManagementFactory.getThreadMXBean();

        for (final ThreadInfo threadInfo : mxBean.getThreadInfo(mxBean.getAllThreadIds(), Integer.MAX_VALUE))
        {
            if (null != threadInfo)
            {
                sb.append('"').append(threadInfo.getThreadName()).append("\": ").append(threadInfo.getThreadState());

                for (final StackTraceElement stackTraceElement : threadInfo.getStackTrace())
                {
                    sb.append("\n    at ").append(stackTraceElement.toString());
                }

                sb.append("\n\n");
            }
        }
    }

    /**
     * Load system properties from a given filename or url with default to {@link PropertyAction#REPLACE}.
     * <p>
     * File is first searched for in resources using the system {@link ClassLoader},
     * then file system, then URL. All are loaded if multiples found.
     *
     * @param filenameOrUrl that holds properties.
     */
    public static void loadPropertiesFile(final String filenameOrUrl)
    {
        loadPropertiesFile(PropertyAction.REPLACE, filenameOrUrl);
    }

    /**
     * Load system properties from a given filename or url.
     * <p>
     * File is first searched for in resources using the system {@link ClassLoader},
     * then file system, then URL. All are loaded if multiples found.
     *
     * @param propertyAction to take with each loaded property.
     * @param filenameOrUrl  that holds properties.
     */
    public static void loadPropertiesFile(final PropertyAction propertyAction, final String filenameOrUrl)
    {
        final URL resource = ClassLoader.getSystemClassLoader().getResource(filenameOrUrl);
        if (null != resource)
        {
            try (InputStream in = resource.openStream())
            {
                loadProperties(propertyAction, in);
            }
            catch (final Exception ignore)
            {
            }
        }

        final File file = new File(filenameOrUrl);
        if (file.exists())
        {
            try (InputStream in = Files.newInputStream(file.toPath()))
            {
                loadProperties(propertyAction, in);
            }
            catch (final Exception ignore)
            {
            }
        }

        try (InputStream in = new URI(filenameOrUrl).toURL().openStream())
        {
            loadProperties(propertyAction, in);
        }
        catch (final Exception ignore)
        {
        }
    }

    /**
     * Load system properties from a given set of filenames or URLs with default to {@link PropertyAction#REPLACE}.
     *
     * @param filenamesOrUrls that holds properties.
     * @see #loadPropertiesFile(String)
     */
    public static void loadPropertiesFiles(final String... filenamesOrUrls)
    {
        loadPropertiesFiles(PropertyAction.REPLACE, filenamesOrUrls);
    }

    /**
     * Load system properties from a given set of filenames or URLs.
     *
     * @param propertyAction  to take with each loaded property.
     * @param filenamesOrUrls that holds properties.
     * @see #loadPropertiesFile(String)
     */
    public static void loadPropertiesFiles(final PropertyAction propertyAction, final String... filenamesOrUrls)
    {
        for (final String filenameOrUrl : filenamesOrUrls)
        {
            loadPropertiesFile(propertyAction, filenameOrUrl);
        }
    }

    /**
     * Get the value of a {@link System#getProperty(String)} with the exception that if the value is
     * {@link #NULL_PROPERTY_VALUE} then return {@code null}.
     *
     * @param propertyName to get the value for.
     * @return the value of a {@link System#getProperty(String)} with the exception that if the value is
     * {@link #NULL_PROPERTY_VALUE} then return {@code null}.
     */
    public static String getProperty(final String propertyName)
    {
        final String propertyValue = System.getProperty(propertyName);
        return getPropertyOrNull(propertyValue);
    }

    /**
     * Get the value of a {@link Properties#getProperty(String)} with the exception that if the value is
     * {@link #NULL_PROPERTY_VALUE} then return {@code null}.
     *
     * @param properties   to look up the value in.
     * @param propertyName to get the value for.
     * @return the value of a {@link Properties#getProperty(String)} with the exception that if the value is
     * {@link #NULL_PROPERTY_VALUE} then return {@code null}.
     */
    public static String getProperty(final Properties properties, final String propertyName)
    {
        final String propertyValue = properties.getProperty(propertyName);
        return getPropertyOrNull(propertyValue);
    }

    private static String getPropertyOrNull(final String propertyValue)
    {
        return NULL_PROPERTY_VALUE.equals(propertyValue) ? null : propertyValue;
    }

    /**
     * Get the value of a {@link System#getProperty(String, String)} with the exception that if the value is
     * {@link #NULL_PROPERTY_VALUE} then return {@code null}, otherwise if the value is not set then return the default
     * value.
     *
     * @param propertyName to get the value for.
     * @param defaultValue to use if the property is not set.
     * @return the value of a {@link System#getProperty(String, String)} with the exception that if the value is
     * {@link #NULL_PROPERTY_VALUE} then return {@code null}, otherwise if the value is not set then return the default
     * value.
     */
    public static String getProperty(final String propertyName, final String defaultValue)
    {
        final String propertyValue = System.getProperty(propertyName);
        return getPropertyOrDefault(propertyValue, defaultValue);
    }

    /**
     * Get the value of a {@link Properties#getProperty(String, String)} with the exception that if the value is
     * {@link #NULL_PROPERTY_VALUE} then return {@code null}, otherwise if the value is not set then return the default
     * value.
     *
     * @param properties   to look up the value in.
     * @param propertyName to get the value for.
     * @param defaultValue to use if the property is not set.
     * @return the value of a {@link Properties#getProperty(String, String)} with the exception that if the value is
     * {@link #NULL_PROPERTY_VALUE} then return {@code null}, otherwise if the value is not set then return the default
     * value.
     */
    public static String getProperty(final Properties properties, final String propertyName, final String defaultValue)
    {
        final String propertyValue = properties.getProperty(propertyName);
        return getPropertyOrDefault(propertyValue, defaultValue);
    }

    private static String getPropertyOrDefault(final String propertyValue, final String defaultValue)
    {
        if (NULL_PROPERTY_VALUE.equals(propertyValue))
        {
            return null;
        }

        return null == propertyValue ? defaultValue : propertyValue;
    }

    /**
     * Get a size value as an int from a system property. Supports a 'g', 'm', and 'k' suffix to indicate
     * gigabytes, megabytes, or kilobytes respectively.
     *
     * @param propertyName to lookup.
     * @param defaultValue to be applied if the system property is not set.
     * @return the int value.
     * @throws NumberFormatException if the value is out of range or mal-formatted.
     */
    public static int getSizeAsInt(final String propertyName, final int defaultValue)
    {
        final String propertyValue = System.getProperty(propertyName);
        return getSizeAsIntOrDefault(propertyName, propertyValue, defaultValue);
    }

    /**
     * Get a size value as an int from properties. Supports a 'g', 'm', and 'k' suffix to indicate
     * gigabytes, megabytes, or kilobytes respectively.
     *
     * @param properties   to look up the value in.
     * @param propertyName to lookup.
     * @param defaultValue to be applied if the system property is not set.
     * @return the int value.
     * @throws NumberFormatException if the value is out of range or mal-formatted.
     */
    public static int getSizeAsInt(final Properties properties, final String propertyName, final int defaultValue)
    {
        final String propertyValue = properties.getProperty(propertyName);
        return getSizeAsIntOrDefault(propertyName, propertyValue, defaultValue);
    }

    private static int getSizeAsIntOrDefault(
        final String propertyName, final String propertyValue, final int defaultValue)
    {
        if (propertyValue != null)
        {
            final long value = parseSize(propertyName, propertyValue);
            if (value < 0 || value > Integer.MAX_VALUE)
            {
                throw new NumberFormatException(
                    propertyName + " must positive and less than Integer.MAX_VALUE: " + value);
            }

            return (int)value;
        }

        return defaultValue;
    }

    /**
     * Get a size value as a long from a system property. Supports a 'g', 'm', and 'k' suffix to indicate
     * gigabytes, megabytes, or kilobytes respectively.
     *
     * @param propertyName to lookup.
     * @param defaultValue to be applied if the system property is not set.
     * @return the long value.
     * @throws NumberFormatException if the value is out of range or mal-formatted.
     */
    public static long getSizeAsLong(final String propertyName, final long defaultValue)
    {
        final String propertyValue = System.getProperty(propertyName);
        return getSizeAsLongOrDefault(propertyName, propertyValue, defaultValue);
    }

    /**
     * Get a size value as a long from properties. Supports a 'g', 'm', and 'k' suffix to indicate
     * gigabytes, megabytes, or kilobytes respectively.
     *
     * @param properties   to look up the value in.
     * @param propertyName to lookup.
     * @param defaultValue to be applied if the system property is not set.
     * @return the long value.
     * @throws NumberFormatException if the value is out of range or mal-formatted.
     */
    public static long getSizeAsLong(final Properties properties, final String propertyName, final long defaultValue)
    {
        final String propertyValue = properties.getProperty(propertyName);
        return getSizeAsLongOrDefault(propertyName, propertyValue, defaultValue);
    }

    private static long getSizeAsLongOrDefault(
        final String propertyName, final String propertyValue, final long defaultValue)
    {
        if (propertyValue != null)
        {
            return parseSize(propertyName, propertyValue);
        }

        return defaultValue;
    }

    /**
     * Parse a string representation of a value with optional suffix of 'g', 'm', and 'k' suffix to indicate
     * gigabytes, megabytes, or kilobytes respectively.
     *
     * @param propertyName  that associated with the size value.
     * @param propertyValue to be parsed.
     * @return the long value.
     * @throws NumberFormatException if the value is out of range or mal-formatted.
     */
    public static long parseSize(final String propertyName, final String propertyValue)
    {
        validateNonNegative(propertyName, propertyValue);

        final int suffixIndex = propertyValue.length() - 1;
        final char lastCharacter = propertyValue.charAt(suffixIndex);
        if (Character.isDigit(lastCharacter))
        {
            return AsciiEncoding.parseLongAscii(propertyValue, 0, propertyValue.length());
        }

        final long value = AsciiEncoding.parseLongAscii(propertyValue, 0, suffixIndex);

        return switch (lastCharacter)
        {
            case 'k', 'K' ->
            {
                if (value > MAX_K_VALUE)
                {
                    throw new NumberFormatException(propertyName + " would overflow a long: " + propertyValue);
                }
                yield value * ONE_KILOBYTE;
            }
            case 'm', 'M' ->
            {
                if (value > MAX_M_VALUE)
                {
                    throw new NumberFormatException(propertyName + " would overflow a long: " + propertyValue);
                }
                yield value * ONE_MEGABYTE;
            }
            case 'g', 'G' ->
            {
                if (value > MAX_G_VALUE)
                {
                    throw new NumberFormatException(propertyName + " would overflow a long: " + propertyValue);
                }
                yield value * ONE_GIGABYTE;
            }
            default -> throw new NumberFormatException(
                propertyName + ": " + propertyValue + " should end with: k, m, or g.");
        };
    }

    /**
     * Format size value as shortest possible String with an optional suffix. For example, {@code 123} will be
     * formatted as {@code 123}, {@code 2048} will be formatted as {@code 2k}.
     *
     * @param size to format.
     * @return formatted value.
     * @throws IllegalArgumentException if {@code size < 0}.
     * @see #parseDuration(String, String)
     * @since 2.4.0
     */
    public static String formatSize(final long size)
    {
        if (size < 0)
        {
            throw new IllegalArgumentException("size must be positive: " + size);
        }

        if (size >= ONE_GIGABYTE)
        {
            final long value = size / ONE_GIGABYTE;
            if (size == value * ONE_GIGABYTE)
            {
                return value + "g";
            }
        }

        if (size >= ONE_MEGABYTE)
        {
            final long value = size / ONE_MEGABYTE;
            if (size == value * ONE_MEGABYTE)
            {
                return value + "m";
            }
        }

        if (size >= ONE_KILOBYTE)
        {
            final long value = size / ONE_KILOBYTE;
            if (size == value * ONE_KILOBYTE)
            {
                return value + "k";
            }
        }

        return Long.toString(size);
    }

    /**
     * Get a string representation of a time duration with an optional suffix of 's', 'ms', 'us', or 'ns' suffix to
     * indicate seconds, milliseconds, microseconds, or nanoseconds respectively.
     * <p>
     * If the resulting duration is greater than {@link Long#MAX_VALUE} then {@link Long#MAX_VALUE} is used.
     *
     * @param propertyName associated with the duration value.
     * @param defaultValue to be used if the property is not present.
     * @return the long value.
     * @throws NumberFormatException if the value is negative or malformed.
     */
    public static long getDurationInNanos(final String propertyName, final long defaultValue)
    {
        final String propertyValue = System.getProperty(propertyName);
        return getDurationInNanosOrDefault(propertyName, propertyValue, defaultValue);
    }

    /**
     * Get a string representation of a time duration with an optional suffix of 's', 'ms', 'us', or 'ns' suffix to
     * indicate seconds, milliseconds, microseconds, or nanoseconds respectively.
     * <p>
     * If the resulting duration is greater than {@link Long#MAX_VALUE} then {@link Long#MAX_VALUE} is used.
     *
     * @param properties   to look up the value in.
     * @param propertyName associated with the duration value.
     * @param defaultValue to be used if the property is not present.
     * @return the long value.
     * @throws NumberFormatException if the value is negative or malformed.
     */
    public static long getDurationInNanos(
        final Properties properties, final String propertyName, final long defaultValue)
    {
        final String propertyValue = properties.getProperty(propertyName);
        return getDurationInNanosOrDefault(propertyName, propertyValue, defaultValue);
    }

    private static long getDurationInNanosOrDefault(
        final String propertyName, final String propertyValue, final long defaultValue)
    {
        if (propertyValue != null)
        {
            return parseDuration(propertyName, propertyValue);
        }

        return defaultValue;
    }

    /**
     * Parse a string representation of a time duration with an optional suffix of 's', 'ms', 'us', or 'ns' to
     * indicate seconds, milliseconds, microseconds, or nanoseconds respectively.
     * <p>
     * If the resulting duration is greater than {@link Long#MAX_VALUE} then {@link Long#MAX_VALUE} is used.
     *
     * @param propertyName  associated with the duration value.
     * @param propertyValue to be parsed.
     * @return the long value.
     * @throws NumberFormatException if the value is negative or malformed.
     */
    public static long parseDuration(final String propertyName, final String propertyValue)
    {
        validateNonNegative(propertyName, propertyValue);

        final int length = propertyValue.length();
        char c = propertyValue.charAt(length - 1);
        if (Character.isDigit(c))
        {
            return AsciiEncoding.parseLongAscii(propertyValue, 0, length);
        }

        int suffixIndex = length - 1;
        char suffixStartChar = c;
        if ((c == 's' || c == 'S') && length > 1)
        {
            c = propertyValue.charAt(length - 2);
            if (!Character.isDigit(c))
            {
                if (--suffixIndex <= 0 || c == 's' || c == 'S')
                {
                    throwInvalidDurationFormat(propertyName, propertyValue);
                }
                suffixStartChar = c;
            }
        }
        else
        {
            throwInvalidDurationFormat(propertyName, propertyValue);
        }

        final long value = AsciiEncoding.parseLongAscii(propertyValue, 0, suffixIndex);

        return switch (suffixStartChar)
        {
            case 'n', 'N' -> value;
            case 'u', 'U' -> TimeUnit.MICROSECONDS.toNanos(value);
            case 'm', 'M' -> TimeUnit.MILLISECONDS.toNanos(value);
            case 's', 'S' -> TimeUnit.SECONDS.toNanos(value);
            default ->
            {
                throwInvalidDurationFormat(propertyName, propertyValue);
                yield -1;
            }
        };
    }

    /**
     * Format duration value as shortest possible String with a suffix. For example, {@code 123} will be
     * formatted as {@code 123ns}, {@code 60'000'000'000} will be formatted as {@code 60s}.
     *
     * @param durationNs value to format.
     * @return formatted value.
     * @throws IllegalArgumentException if {@code duration < 0}.
     * @see #parseDuration(String, String)
     * @since 2.4.0
     */
    public static String formatDuration(final long durationNs)
    {
        if (durationNs < 0)
        {
            throw new IllegalArgumentException("duration must be positive: " + durationNs);
        }

        if (durationNs >= ONE_SECOND_NS)
        {
            final long value = durationNs / ONE_SECOND_NS;
            if (durationNs == value * ONE_SECOND_NS)
            {
                return value + "s";
            }
        }

        if (durationNs >= ONE_MILLISECOND_NS)
        {
            final long value = durationNs / ONE_MILLISECOND_NS;
            if (durationNs == value * ONE_MILLISECOND_NS)
            {
                return value + "ms";
            }
        }

        if (durationNs >= ONE_MICROSECOND_NS)
        {
            final long value = durationNs / ONE_MICROSECOND_NS;
            if (durationNs == value * ONE_MICROSECOND_NS)
            {
                return value + "us";
            }
        }

        return durationNs + "ns";
    }

    /**
     * Get a boolean value from {@link Properties#getProperty(String)}. The result is {@code true} if and only if the
     * value is equal, ignoring case, to the string {@code "true"}.
     *
     * @param properties   to look up the value in.
     * @param propertyName to get the value for.
     * @return the boolean value.
     * @see Boolean#getBoolean(String)
     */
    public static boolean getBoolean(final Properties properties, final String propertyName)
    {
        return Boolean.parseBoolean(properties.getProperty(propertyName));
    }

    /**
     * Get a boolean value from {@link Properties#getProperty(String)}. The result is {@code true} if and only if the
     * value is equal, ignoring case, to the string {@code "true"}. The default value is used if the property is not
     * present or cannot be decoded.
     *
     * @param properties   to look up the value in.
     * @param propertyName to get the value for.
     * @param defaultValue to be used if the property is not present.
     * @return the boolean value.
     * @see Boolean#getBoolean(String)
     */
    public static boolean getBoolean(final Properties properties, final String propertyName, final boolean defaultValue)
    {
        final String propertyValue = properties.getProperty(propertyName);
        if (null != propertyValue)
        {
            return Boolean.parseBoolean(propertyValue);
        }

        return defaultValue;
    }

    /**
     * Get an int value from {@link Properties#getProperty(String)}, or {@code null} if the property is not present or
     * cannot be decoded. The value is decoded as per {@link Integer#decode(String)} so hexadecimal, octal, and decimal
     * representations are all supported.
     *
     * @param properties   to look up the value in.
     * @param propertyName to get the value for.
     * @return the {@link Integer} value which may be {@code null}.
     * @see Integer#getInteger(String)
     */
    public static Integer getInteger(final Properties properties, final String propertyName)
    {
        final String propertyValue = properties.getProperty(propertyName);
        if (null != propertyValue)
        {
            try
            {
                return Integer.decode(propertyValue);
            }
            catch (final NumberFormatException ignore)
            {
            }
        }

        return null;
    }

    /**
     * Get an int value from {@link Properties#getProperty(String)}. The value is decoded as per
     * {@link Integer#decode(String)} so hexadecimal, octal, and decimal representations are all supported. The default
     * value is used if the property is not present or cannot be decoded.
     *
     * @param properties   to look up the value in.
     * @param propertyName to get the value for.
     * @param defaultValue to be used if the property is not present or cannot be decoded.
     * @return the int value.
     * @see Integer#getInteger(String, int)
     */
    public static int getInteger(final Properties properties, final String propertyName, final int defaultValue)
    {
        final String propertyValue = properties.getProperty(propertyName);
        if (null != propertyValue)
        {
            try
            {
                return Integer.decode(propertyValue);
            }
            catch (final NumberFormatException ignore)
            {
            }
        }

        return defaultValue;
    }

    /**
     * Get a long value from {@link Properties#getProperty(String)}, or {@code null} if the property is not present or
     * cannot be decoded. The value is decoded as per {@link Long#decode(String)} so hexadecimal, octal, and decimal
     * representations are all supported.
     *
     * @param properties   to look up the value in.
     * @param propertyName to get the value for.
     * @return the {@link Long} value which may be {@code null}.
     * @see Long#getLong(String)
     */
    public static Long getLong(final Properties properties, final String propertyName)
    {
        final String propertyValue = properties.getProperty(propertyName);
        if (null != propertyValue)
        {
            try
            {
                return Long.decode(propertyValue);
            }
            catch (final NumberFormatException ignore)
            {
            }
        }

        return null;
    }

    /**
     * Get a long value from {@link Properties#getProperty(String)}. The value is decoded as per
     * {@link Long#decode(String)} so hexadecimal, octal, and decimal representations are all supported. The default
     * value is used if the property is not present or cannot be decoded.
     *
     * @param properties   to look up the value in.
     * @param propertyName to get the value for.
     * @param defaultValue to be used if the property is not present or cannot be decoded.
     * @return the long value.
     * @see Long#getLong(String, long)
     */
    public static long getLong(final Properties properties, final String propertyName, final long defaultValue)
    {
        final String propertyValue = properties.getProperty(propertyName);
        if (null != propertyValue)
        {
            try
            {
                return Long.decode(propertyValue);
            }
            catch (final NumberFormatException ignore)
            {
            }
        }

        return defaultValue;
    }

    private static void validateNonNegative(final String propertyName, final String propertyValue)
    {
        if (Strings.isEmpty(propertyValue))
        {
            throw new NumberFormatException(propertyName + " must be non-empty: " + propertyValue);
        }

        if ('-' == propertyValue.charAt(0))
        {
            throw new NumberFormatException(propertyName + " must be positive: " + propertyValue);
        }
    }

    private static void throwInvalidDurationFormat(final String propertyName, final String propertyValue)
    {
        throw new NumberFormatException(propertyName + ": " + propertyValue + " should end with: s, ms, us, or ns.");
    }

    static boolean isX64Arch(final String arch)
    {
        return arch.equals("amd64") || arch.equals("x86_64") || arch.equals("x64");
    }

    private static void loadProperties(final PropertyAction propertyAction, final InputStream in) throws IOException
    {
        final Properties systemProperties = System.getProperties();
        final Properties properties = new Properties();

        properties.load(in);
        properties.forEach(
            (k, v) ->
            {
                switch (propertyAction)
                {
                    case PRESERVE:
                        if (!systemProperties.containsKey(k))
                        {
                            systemProperties.setProperty((String)k, (String)v);
                        }
                        break;

                    case REPLACE:
                    default:
                        systemProperties.setProperty((String)k, (String)v);
                        break;
                }
            });
    }
}
