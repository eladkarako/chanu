package com.karako.chanu.component;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

/**
 * The board picker and image gallery sort names with AlphanumComparator, so
 * "file10" must follow "file2" instead of the ASCII order that puts "file10"
 * first. These checks are pure JVM.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class AlphanumComparatorTest {

    private final AlphanumComparator comparator = new AlphanumComparator();

    @Test
    public void numbersSortByValueNotByText() {
        assertTrue(comparator.compare("file2", "file10") < 0);
        assertTrue(comparator.compare("file10", "file2") > 0);
        assertTrue(comparator.compare("file2", "file2") == 0);
    }

    @Test
    public void multipleNumberChunksAreComparedIndependently() {
        assertTrue(comparator.compare("a1b2", "a1b10") < 0);
        assertTrue(comparator.compare("a2b1", "a10b1") < 0);
    }

    @Test
    public void longerNumericChunksSortAfterShorterOnes() {
        // The algorithm compares chunk length before digit values, so a chunk
        // with leading zeroes counts as a larger number.
        assertTrue(comparator.compare("007", "7") > 0);
        assertTrue(comparator.compare("7", "007") < 0);
        assertTrue(comparator.compare("10", "010") < 0);
        assertTrue(comparator.compare("010", "10") > 0);
    }

    @Test
    public void textOnlyNamesUseCaseSensitiveTextOrder() {
        assertTrue(comparator.compare("alpha", "beta") < 0);
        assertTrue(comparator.compare("beta", "alpha") > 0);
    }

    @Test
    public void mixedNamesSortAsExpected() {
        List<String> names = new ArrayList<>(Arrays.asList(
                "thread10", "thread2", "thread1", "alpha", "alpha2"
        ));
        Collections.sort(names, comparator);

        assertEquals(
                Arrays.asList("alpha", "alpha2", "thread1", "thread2", "thread10"),
                names
        );
    }

    @Test
    public void nonStringValuesCompareAsEqual() {
        assertEquals(0, comparator.compare(42, "42"));
        assertEquals(0, comparator.compare(null, "null"));
        assertEquals(0, comparator.compare(null, null));
    }
}
