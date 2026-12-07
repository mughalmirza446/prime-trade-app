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
    @Test
    public void threeFoodsAdvanceTheStageWithoutResettingTotalScore() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(31));

        for (int i = 0; i < 3; i++) {
            game.placeFoodForTest(game.headX() + 1, game.headY());
            game.step();
        }

        assertEquals(3, game.score());
        assertEquals(2, game.level());
        assertEquals(0, game.foodsThisLevel());
        assertTrue(game.consumeLevelAdvanced());
        assertFalse(game.consumeLevelAdvanced());
    }

    @Test
    public void levelSpeedIncreasesGraduallyAndHasASafeMinimum() {
        int levelOne = PrimeSnakeGameView.tickMillisForLevel(1, 175);
        int levelTen = PrimeSnakeGameView.tickMillisForLevel(10, 175);
        int levelTwenty = PrimeSnakeGameView.tickMillisForLevel(20, 175);

        assertEquals(175, levelOne);
        assertTrue(levelTen < levelOne);
        assertTrue(levelTwenty < levelTen);
        assertEquals(76, PrimeSnakeGameView.tickMillisForLevel(99, 175));
    }

    @Test
    public void twentiethLevelFinishesWithVictory() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(37));

        // Keep the test deterministic while exercising the same stage transition rules.
        for (int stage = 1; stage < 20; stage++) {
            for (int food = 0; food < 3; food++) {
                // Reposition the head direction safely through open cells before placing food.
                PrimeSnakeGameView.Direction[] route = {
                        PrimeSnakeGameView.Direction.RIGHT,
                        PrimeSnakeGameView.Direction.DOWN,
                        PrimeSnakeGameView.Direction.LEFT,
                        PrimeSnakeGameView.Direction.UP
                };
                boolean eaten = false;
                for (PrimeSnakeGameView.Direction direction : route) {
                    game.turn(direction);
                    int nextX = game.headX() + (direction == PrimeSnakeGameView.Direction.RIGHT ? 1 :
                            direction == PrimeSnakeGameView.Direction.LEFT ? -1 : 0);
                    int nextY = game.headY() + (direction == PrimeSnakeGameView.Direction.DOWN ? 1 :
                            direction == PrimeSnakeGameView.Direction.UP ? -1 : 0);
                    try {
                        game.placeFoodForTest(nextX, nextY);
                        game.step();
                        eaten = game.score() > (stage - 1) * 3 + food;
                        if (eaten) break;
                    } catch (IllegalArgumentException ignored) {
                        // Try a different open direction for the deterministic test route.
                    }
                }
                assertTrue("Test route should find an open next cell.", eaten);
            }
            if (stage < 19) game.consumeLevelAdvanced();
        }
        assertEquals(20, game.level());
        assertFalse(game.isGameOver());
        for (int food = 0; food < 3 && !game.isGameOver(); food++) {
            boolean eaten = false;
            PrimeSnakeGameView.Direction[] route = {
                    PrimeSnakeGameView.Direction.RIGHT,
                    PrimeSnakeGameView.Direction.DOWN,
                    PrimeSnakeGameView.Direction.LEFT,
                    PrimeSnakeGameView.Direction.UP
            };
            for (PrimeSnakeGameView.Direction direction : route) {
                game.turn(direction);
                int nextX = game.headX() + (direction == PrimeSnakeGameView.Direction.RIGHT ? 1 :
                        direction == PrimeSnakeGameView.Direction.LEFT ? -1 : 0);
                int nextY = game.headY() + (direction == PrimeSnakeGameView.Direction.DOWN ? 1 :
                        direction == PrimeSnakeGameView.Direction.UP ? -1 : 0);
                try {
                    game.placeFoodForTest(nextX, nextY);
                    game.step();
                    eaten = game.isGameOver() || game.score() > 57 + food;
                    if (eaten) break;
                } catch (IllegalArgumentException ignored) { }
            }
            if (!eaten && !game.isGameOver()) fail("Final level test route could not reach food.");
        }
        assertTrue(game.isGameOver());
        assertTrue(game.isVictory());
        assertEquals(60, game.score());
    }

}
