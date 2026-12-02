/*
 * Temporary file to test the CodeQL C/C++ scan. It has deliberate issues and must not be merged.
 * Neither the Zig build nor the CodeQL gcc step compiles .cpp files.
 */
#include <cstdlib>

int codeql_canary_cpp()
{
    int *values = new int[4];
    values[0] = 1;
    const int result = values[0];

    // Expected, once the CodeQL step compiles C++: cpp/new-free-mismatch, memory from new[] released with free.
    std::free(values);

    return result;
}
