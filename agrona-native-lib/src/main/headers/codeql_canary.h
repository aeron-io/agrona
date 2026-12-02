/*
 * Temporary file to test the CodeQL C/C++ scan. It has deliberate issues and must not be merged.
 */
#ifndef CODEQL_CANARY_H
#define CODEQL_CANARY_H

/* Expected: cpp/unsigned-comparison-zero, an unsigned value is never negative. */
static inline int codeql_canary_is_negative(const unsigned int value)
{
    return value < 0;
}

#endif
