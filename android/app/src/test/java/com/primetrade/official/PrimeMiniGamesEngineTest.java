package com.primetrade.official;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PrimeMiniGamesEngineTest {
    @Test
    public void chessComputerFindsALegalBlackReplyWithoutMutatingTheLiveBoard(){
        PrimeChessGameView.Engine engine=new PrimeChessGameView.Engine();
        assertTrue(engine.move(6,4,4,4)); // Human opens e2-e4.
        int movesBefore=engine.moveCount();
        PrimeChessGameView.Move computer=PrimeChessGameView.Engine.chooseComputerMove(engine,15);
        assertNotNull("The computer should find a legal reply",computer);
        assertEquals("The live game must remain unchanged during background search",movesBefore,engine.moveCount());
        PrimeChessGameView.Engine replay=engine.copyForSearch();
        assertTrue(replay.move(computer.fromRow,computer.fromCol,computer.toRow,computer.toCol,computer.promotion==0?'Q':computer.promotion));
        assertTrue("The reply must return the turn to the human player",replay.isWhiteToMove());
    }

    @Test
    public void chessLevelsUseSevenNumberedRanksWithIncreasingSearchDepth(){
        assertEquals("STARTER",PrimeChessGameView.Engine.rankName(1));
        assertEquals("INTERMEDIATE",PrimeChessGameView.Engine.rankName(6));
        assertEquals("ADVANCED",PrimeChessGameView.Engine.rankName(11));
        assertEquals("EXPERT",PrimeChessGameView.Engine.rankName(16));
        assertEquals("ULTRA PRO EXPERT",PrimeChessGameView.Engine.rankName(21));
        assertEquals("GRANDMASTER",PrimeChessGameView.Engine.rankName(26));
        assertEquals("ENGINE ELITE",PrimeChessGameView.Engine.rankName(31));
        assertEquals(5,PrimeChessGameView.Engine.searchDepthForLevel(35));
        assertTrue(PrimeChessGameView.Engine.searchDepthForLevel(1)<PrimeChessGameView.Engine.searchDepthForLevel(35));
    }

    @Test
    public void chessStartsWithTwentyLegalMovesAndWhiteMovesFirst() {
        PrimeChessGameView.Engine engine = new PrimeChessGameView.Engine();
        assertTrue(engine.isWhiteToMove());
        assertEquals(20, engine.allLegalMoves().size());
        assertEquals('K', engine.pieceAt(7, 4));
        assertEquals('k', engine.pieceAt(0, 4));
        assertFalse(engine.isFinished());
    }

    @Test
    public void chessAlternatesTurnsAndUndoRestoresThePosition() {
        PrimeChessGameView.Engine engine = new PrimeChessGameView.Engine();
        assertTrue(engine.move(6, 4, 4, 4));
        assertFalse(engine.isWhiteToMove());
        assertEquals('P', engine.pieceAt(4, 4));
        assertTrue(engine.undo());
        assertTrue(engine.isWhiteToMove());
        assertEquals('P', engine.pieceAt(6, 4));
        assertEquals(0, engine.pieceAt(4, 4));
    }

    @Test
    public void chessSupportsEnPassantCapture() {
        PrimeChessGameView.Engine engine = new PrimeChessGameView.Engine();
        assertTrue(engine.move(6, 4, 4, 4)); // e2-e4
        assertTrue(engine.move(1, 0, 2, 0)); // a7-a6
        assertTrue(engine.move(4, 4, 3, 4)); // e4-e5
        assertTrue(engine.move(1, 3, 3, 3)); // d7-d5
        assertTrue(engine.move(3, 4, 2, 3)); // e5xd6 e.p.
        assertEquals('P', engine.pieceAt(2, 3));
        assertEquals(0, engine.pieceAt(3, 3));
    }

    @Test
    public void chessDetectsCheckmateAndUndoReopensTheMatch() {
        PrimeChessGameView.Engine engine = new PrimeChessGameView.Engine();
        assertTrue(engine.move(6, 5, 5, 5)); // f2-f3
        assertTrue(engine.move(1, 4, 3, 4)); // e7-e5
        assertTrue(engine.move(6, 6, 4, 6)); // g2-g4
        assertTrue(engine.move(0, 3, 4, 7)); // Qh4#
        assertTrue(engine.isFinished());
        assertTrue(engine.result().contains("CHECKMATE"));
        assertTrue(engine.result().contains("BLACK WINS"));
        assertTrue(engine.undo());
        assertFalse(engine.isFinished());
        assertFalse(engine.isWhiteToMove());
    }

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
    public void wordConnectRewardedHintDoesNotDeductPoints() {
        PrimeWordConnectGameView.Engine engine = new PrimeWordConnectGameView.Engine(1, 250, "");
        int before = engine.score;
        String word = engine.revealRewardedHint();
        assertNotNull(word);
        assertTrue(engine.found.contains(word));
        assertEquals(before, engine.score);
    }

    @Test
    public void wordConnectStandardHintKeepsItsExistingPointCost() {
        PrimeWordConnectGameView.Engine engine = new PrimeWordConnectGameView.Engine(1, 250, "");
        String word = engine.revealHint();
        assertNotNull(word);
        assertEquals(215, engine.score);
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
