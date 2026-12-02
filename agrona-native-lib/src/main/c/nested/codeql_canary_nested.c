/*
 * Temporary file to test the CodeQL C/C++ scan. It has deliberate issues and must not be merged.
 * The Zig build compiles .c files in subfolders, but the CodeQL gcc step only compiles the top level of src/main/c.
 */
#include <stdio.h>

void codeql_canary_nested(void)
{
    /* Expected, once the CodeQL step compiles subfolders: cpp/wrong-type-format-argument. */
    printf("%d\n", "nested");
}
