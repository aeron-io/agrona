/*
 * Temporary file to test the CodeQL C/C++ scan. It has deliberate issues and must not be merged.
 */
#include <stdio.h>
#include <string.h>

#include "codeql_canary.h"

int codeql_canary(const unsigned int value)
{
    /* Expected: cpp/unused-local-variable. */
    int unused = 1;
    char buffer[4];

    /* Expected: cpp/static-buffer-overflow, the string is longer than the buffer. */
    strcpy(buffer, "too long");

    /* Expected: cpp/wrong-type-format-argument, %d is given a string. */
    printf("%d\n", "text");

    return codeql_canary_is_negative(value) + buffer[0];
}
