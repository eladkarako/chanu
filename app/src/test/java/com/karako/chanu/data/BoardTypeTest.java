package com.karako.chanu.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Board codes are stored in preferences and used to build API URLs, so the
 * mapping must stay stable. The enum carries resource ids, but the lookups
 * tested here only read the code strings and flags, so they run on the JVM.
 */
public class BoardTypeTest {

    @Test
    public void virtualBoardCodesAreStable() {
        assertSame(BoardType.POPULAR, BoardType.valueOfBoardCode("popular"));
        assertSame(BoardType.LATEST, BoardType.valueOfBoardCode("latest"));
        assertSame(BoardType.LATEST_IMAGES, BoardType.valueOfBoardCode("images"));
        assertSame(BoardType.ALL_BOARDS, BoardType.valueOfBoardCode("all_boards"));
        assertSame(BoardType.WATCHLIST, BoardType.valueOfBoardCode("watchlist"));
        assertSame(BoardType.FAVORITES, BoardType.valueOfBoardCode("favorites"));
    }

    @Test
    public void unknownBoardCodeReturnsNull() {
        assertNull(BoardType.valueOfBoardCode("g"));
        assertNull(BoardType.valueOfBoardCode(""));
        assertNull(BoardType.valueOfBoardCode(null));
    }

    @Test
    public void everyBoardCodeIsUnique() {
        java.util.Set<String> codes = new java.util.HashSet<>();
        for (BoardType type : BoardType.values()) {
            assertTrue("Duplicate board code: " + type.boardCode(), codes.add(type.boardCode()));
        }
    }

    @Test
    public void virtualBoardsAreNotCategories() {
        assertTrue(BoardType.ALL_BOARDS.isCategory());
        assertFalse(BoardType.POPULAR.isCategory());
        assertFalse(BoardType.LATEST.isCategory());
        assertFalse(BoardType.LATEST_IMAGES.isCategory());
    }

    @Test
    public void sfwFlagsMatchTheBoardGroups() {
        assertTrue(BoardType.POPULAR.isSFW());
        assertTrue(BoardType.JAPANESE_CULTURE.isSFW());
        assertFalse(BoardType.ADULT.isSFW());
        assertFalse(BoardType.MISC.isSFW());
    }

    @Test
    public void latestImagesHasNoDrawableAndIsStillAValidBoard() {
        assertEquals(0, BoardType.LATEST_IMAGES.drawableId());
        assertEquals(0, BoardType.LATEST_IMAGES.darkDrawableId());
        assertEquals("images", BoardType.LATEST_IMAGES.boardCode());
    }
}
