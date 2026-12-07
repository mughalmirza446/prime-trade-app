package com.primetrade.official;

import org.junit.Test;
import java.util.Random;
import static org.junit.Assert.*;

public final class PrimeSnakeGameEngineTest {
    @Test
    public void snakeMovesForwardAndCannotReverseIntoItsBody() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(7));

        game.turn(PrimeSnakeGameView.Direction.LEFT);
        assertEquals(PrimeSnakeGameView.Direction.RIGHT, game.direction());

        game.step();
        assertEquals(10, game.headX());
        assertEquals(9, game.headY());

        game.turn(PrimeSnakeGameView.Direction.UP);
        game.step();
        assertEquals(10, game.headX());
        assertEquals(8, game.headY());
        assertTrue("Eating food may grow the snake during the test.", game.length() >= 4);
    }

    @Test
    public void hittingBoardEdgeEndsTheGame() {
        Random fixedFoodPosition = new Random(11) {
            @Override public int nextInt(int bound) { return 0; }
        };
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(8, 8, fixedFoodPosition);

        int moves = 0;
        while (!game.isGameOver() && moves < 32) {
            game.step();
            moves++;
        }

        assertTrue("The snake must stop when it reaches a wall.", game.isGameOver());
        assertTrue(moves <= 32);
    }

    @Test
    public void acceptsOnlyOneTurnBeforeTheNextMovementTick() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(23));

        game.turn(PrimeSnakeGameView.Direction.UP);
        game.turn(PrimeSnakeGameView.Direction.DOWN);
        game.turn(PrimeSnakeGameView.Direction.LEFT);
        game.step();

        assertEquals(PrimeSnakeGameView.Direction.UP, game.direction());
        assertEquals(9, game.headX());
        assertEquals(8, game.headY());

        game.turn(PrimeSnakeGameView.Direction.LEFT);
        game.step();
        assertEquals(PrimeSnakeGameView.Direction.LEFT, game.direction());
        assertEquals(8, game.headX());
        assertEquals(8, game.headY());
    }

    @Test
    public void resetStartsANewRoundWithZeroScoreAndFourSegments() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(19));

        game.step();
        game.reset();

        assertEquals(0, game.score());
        assertEquals(4, game.length());
        assertFalse(game.isGameOver());
        assertEquals(PrimeSnakeGameView.Direction.RIGHT, game.direction());
    }
}
