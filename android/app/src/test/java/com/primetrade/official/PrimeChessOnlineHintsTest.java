package com.primetrade.official;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PrimeChessOnlineHintsTest {
    private static final String START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";

    @Test
    public void whitePawnTargetsAreLoadedFromServerFen() {
        PrimeChessGameView.Engine engine = new PrimeChessGameView.Engine();
        assertTrue(engine.loadFen(START + " w KQkq - 0 1"));
        assertTrue(engine.isWhiteToMove());

        List<PrimeChessGameView.Move> moves = engine.legalMovesFrom(6, 4);
        assertEquals(2, moves.size());
        assertTrue(hasTarget(moves, 5, 4));
        assertTrue(hasTarget(moves, 4, 4));
        assertTrue(engine.legalMovesFrom(1, 4).isEmpty());
    }

    @Test
    public void blackPawnTargetsAreLoadedFromServerFen() {
        PrimeChessGameView.Engine engine = new PrimeChessGameView.Engine();
        assertTrue(engine.loadFen(START + " b KQkq - 0 1"));
        assertFalse(engine.isWhiteToMove());

        List<PrimeChessGameView.Move> moves = engine.legalMovesFrom(1, 4);
        assertEquals(2, moves.size());
        assertTrue(hasTarget(moves, 2, 4));
        assertTrue(hasTarget(moves, 3, 4));
        assertTrue(engine.legalMovesFrom(6, 4).isEmpty());
    }

    @Test
    public void rejectsMalformedFenWithoutChangingPosition() {
        PrimeChessGameView.Engine engine = new PrimeChessGameView.Engine();
        assertFalse(engine.loadFen("not-a-chess-position"));
        assertTrue(engine.isWhiteToMove());
        assertEquals(2, engine.legalMovesFrom(6, 4).size());
    }

    private static boolean hasTarget(List<PrimeChessGameView.Move> moves, int row, int col) {
        for (PrimeChessGameView.Move move : moves)
            if (move.toRow == row && move.toCol == col) return true;
        return false;
    }
}
