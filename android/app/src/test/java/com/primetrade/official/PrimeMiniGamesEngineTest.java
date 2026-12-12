package com.primetrade.official;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PrimeMiniGamesEngineTest {
    @Test
    public void blockPuzzleHasTwentyCampaignLevelsAndWinsOnItsLineGoal() {
        assertEquals(20, PrimeBlockPuzzleGameView.Engine.levelCount());
        PrimeBlockPuzzleGameView.Engine engine =
                new PrimeBlockPuzzleGameView.Engine(1, 1, 12L);
        for (int col = 0; col < 9; col++) engine.cells[0][col] = 1;
        engine.pieceIds[0] = 0;
        engine.pieceColors[0] = 2;
        assertTrue(engine.place(0, 0, 9));
        assertTrue(engine.won);
        assertFalse(engine.canPlace(0, 1, 1));
    }

    @Test
    public void blockPuzzleSmartAutoFitChoosesAnImmediateLineClear() {
        PrimeBlockPuzzleGameView.Engine engine =
                new PrimeBlockPuzzleGameView.Engine(1, 1, 22L);
        for (int col = 0; col < 9; col++) engine.cells[0][col] = 1;
        engine.pieceIds[0] = 0;
        engine.pieceColors[0] = 3;
        PrimeBlockPuzzleGameView.Hint best = engine.findBestHint();
        assertNotNull(best);
        assertEquals(0, best.trayIndex);
        assertEquals(0, best.row);
        assertEquals(9, best.col);
        assertEquals(1, engine.completedLinesForTest(best));
    }

    @Test
    public void blockPuzzlePlacesScoresAndUndoRestoresBoard() {
        PrimeBlockPuzzleGameView.Engine engine = new PrimeBlockPuzzleGameView.Engine(10L);
        engine.pieceIds[0] = 0; // single-cell piece
        engine.pieceColors[0] = 2;
        assertTrue(engine.canPlace(0, 4, 4));
        assertTrue(engine.place(0, 4, 4));
        assertTrue(engine.cells[4][4] > 0);
        assertEquals(10, engine.score);
        assertTrue(engine.undo());
        assertEquals(0, engine.cells[4][4]);
        assertEquals(0, engine.score);
        assertFalse(engine.isUsed(0));
    }

    @Test
    public void blockPuzzleClearsACompletedRow() {
        PrimeBlockPuzzleGameView.Engine engine = new PrimeBlockPuzzleGameView.Engine(11L);
        for (int col = 0; col < 9; col++) engine.cells[0][col] = 1;
        engine.pieceIds[0] = 0;
        engine.pieceColors[0] = 0;
        assertTrue(engine.place(0, 0, 9));
        assertEquals(1, engine.lines);
        for (int col = 0; col < 10; col++) assertEquals(0, engine.cells[0][col]);
        assertTrue(engine.score >= 110);
    }

    @Test
    public void sortPuzzleHasExactlyTwentyCampaignLevels() {
        assertEquals(20, PrimeSortPuzzleGameView.Engine.levelCount());
        for (int level = 1; level <= PrimeSortPuzzleGameView.Engine.levelCount(); level++) {
            PrimeSortPuzzleGameView.Engine engine =
                    new PrimeSortPuzzleGameView.Engine(level, 50L + level);
            assertEquals("Level " + level + " must keep two empty reserve tubes",
                    engine.colorCount + 2, engine.tubeCount());
        }
    }

    @Test
    public void sortPuzzleDoesNotTreatPartialSingleColourTubesAsSolved() {
        PrimeSortPuzzleGameView.Engine engine = new PrimeSortPuzzleGameView.Engine(
                new int[][]{{1, 1}, {2, 2}, {}, {}});
        assertFalse(engine.won);
        assertFalse(engine.isSolved());
    }

    @Test
    public void sortPuzzleMovesOnlyMatchingTopColourAndUndoWorks() {
        PrimeSortPuzzleGameView.Engine engine = new PrimeSortPuzzleGameView.Engine(
                new int[][]{{1, 1, 2}, {2, 2}, {}});
        assertTrue(engine.tapTube(0));
        assertTrue(engine.tapTube(1));
        assertEquals(2, engine.tubeSize(0));
        assertEquals(3, engine.tubeSize(1));
        assertEquals(1, engine.moves);
        assertTrue(engine.undo());
        assertEquals(3, engine.tubeSize(0));
        assertEquals(2, engine.tubeSize(1));
        assertEquals(0, engine.moves);
    }

    @Test
    public void sortPuzzleRecognisesCompleteTubes() {
        PrimeSortPuzzleGameView.Engine engine = new PrimeSortPuzzleGameView.Engine(
                new int[][]{{1, 1, 1, 1}, {2, 2, 2, 2}, {}});
        assertTrue(engine.won);
        assertTrue(engine.isSolved());
    }

    @Test
    public void everyWordConnectLevelContainsFormableWords() {
        assertEquals(20, PrimeWordConnectGameView.Engine.levelCount());
        for (int level = 1; level <= PrimeWordConnectGameView.Engine.levelCount(); level++) {
            PrimeWordConnectGameView.Engine engine = new PrimeWordConnectGameView.Engine(level, 0, "");
            for (String word : engine.words) {
                assertTrue("Level " + level + " word " + word + " must fit its letters",
                        PrimeWordConnectGameView.Engine.isFormable(engine.sourceLetters, word));
            }
        }
    }

    @Test
    public void wordConnectBuildsAWordByTappingIndividualLetterButtons() {
        PrimeWordConnectGameView.Engine engine = new PrimeWordConnectGameView.Engine(1, 0, "");
        java.util.List<Integer> taps = java.util.Arrays.asList(0, 1, 2, 3, 4, 5);
        assertEquals("PLANET", engine.buildWord(taps));
        assertTrue(engine.submit(engine.buildWord(taps)));
    }

    @Test
    public void wordConnectRejectsInvalidOrRepeatedLetterButtonIndexes() {
        PrimeWordConnectGameView.Engine engine = new PrimeWordConnectGameView.Engine(1, 0, "");
        assertEquals("", engine.buildWord(java.util.Arrays.asList(0, 0, 2)));
        assertEquals("", engine.buildWord(java.util.Arrays.asList(0, 99)));
        assertEquals("", engine.buildWord(java.util.Collections.emptyList()));
    }

    @Test
    public void wordConnectAcceptsValidWordsAndBlocksDuplicates() {
        PrimeWordConnectGameView.Engine engine = new PrimeWordConnectGameView.Engine(1, 0, "");
        assertTrue(engine.submit("planet"));
        assertTrue(engine.found.contains("PLANET"));
        assertFalse(engine.submit("PLANET"));
        assertFalse(engine.submit("ZZZZ"));
        assertTrue(engine.score > 0);
    }
}
